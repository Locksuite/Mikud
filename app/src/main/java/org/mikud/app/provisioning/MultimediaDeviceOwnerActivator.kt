package org.mikud.app.provisioning

import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.mikud.app.R
import org.mikud.app.diag.DiagLog
import org.mikud.app.mdm.EnrollmentProfiles
import org.mikud.app.mdm.PolicyManager
import org.mikud.app.provisioning.adb.AuthenticatorPauseScript
import org.mikud.app.provisioning.adb.ClassicAdbChannelOpener
import org.mikud.app.provisioning.adb.LocalAdbClient
import org.mikud.app.provisioning.adb.SetupStateBypassScript
import org.mikud.app.receiver.MikudAdminReceiver
import org.mikud.app.util.AppText
import java.util.concurrent.TimeUnit

object MultimediaDeviceOwnerActivator {
    private const val TAG = "WirelessAdb"
    private const val PREFS_NAME = "mikud_multimedia_provisioning"
    private const val KEY_PENDING_RESTORE = "pending_restore_packages"
    private const val SETUP_HELPER_ASSET = "setup-helper.dex"

    sealed class Outcome {
        data class Activated(
            val channel: String,
            val temporarilyDisabledPackages: List<String>,
            val failedToReenablePackages: List<String>
        ) : Outcome()

        data class Failed(
            val reason: String,
            val technicalDetail: String = "",
            val failedToReenablePackages: List<String> = emptyList(),
            /** True when the ADB channel itself could not be reached (callers may retry with a fresh port). */
            val connectFailed: Boolean = false
        ) : Outcome()
    }

    sealed class PrivilegedGrantOutcome {
        data object Granted : PrivilegedGrantOutcome()
        data class Failed(
            val reason: String,
            val technicalDetail: String = "",
            val connectFailed: Boolean = false
        ) : PrivilegedGrantOutcome()
    }

    fun getPendingRestorePackages(context: Context): Set<String> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getStringSet(KEY_PENDING_RESTORE, emptySet()) ?: emptySet()
    }

    private fun savePendingRestorePackages(context: Context, packages: Collection<String>) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (packages.isEmpty()) {
            prefs.edit().remove(KEY_PENDING_RESTORE).apply()
        } else {
            prefs.edit().putStringSet(KEY_PENDING_RESTORE, packages.toSet()).apply()
        }
    }

    private fun hasDeviceAdminFeature(context: Context): Boolean {
        return try {
            context.packageManager.hasSystemFeature(PackageManager.FEATURE_DEVICE_ADMIN)
        } catch (_: Exception) {
            true
        }
    }

    private fun loadSetupHelperDexBytes(context: Context): ByteArray? {
        return try {
            context.assets.open(SETUP_HELPER_ASSET).use { it.readBytes() }.takeIf { it.isNotEmpty() }
        } catch (e: Exception) {
            DiagLog.w(TAG, "Could not read asset $SETUP_HELPER_ASSET: ${e.message}")
            null
        }
    }

    suspend fun activate(
        context: Context,
        preferredAdbPort: Int? = null,
        onAdbAuthPrompt: (() -> Unit)? = null
    ): Outcome = withContext(Dispatchers.IO) {
        val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
        val pkg = context.packageName
        val adminComponent = ComponentName(context, MikudAdminReceiver::class.java).flattenToString()

        if (dpm.isDeviceOwnerApp(pkg)) {
            applyDefaultPostActivationProtection(context)
            return@withContext Outcome.Activated(
                channel = AppText.get(R.string.adb_channel_already_active),
                temporarilyDisabledPackages = emptyList(),
                failedToReenablePackages = emptyList()
            )
        }

        val appCtx = context.applicationContext
        if (!hasDeviceAdminFeature(appCtx)) {
            return@withContext Outcome.Failed(
                reason = "This firmware (e.g. stripped Android Go) does not declare device administration support (FEATURE_DEVICE_ADMIN).",
                technicalDetail = "PackageManager.hasSystemFeature(FEATURE_DEVICE_ADMIN) == false"
            )
        }

        val probe = LocalProvisioningProbe.run(appCtx)
        var portForCleanup: Int? = preferredAdbPort
            ?: probe.adbOpenPort
            ?: probe.adbConfiguredPort
        var level3Started = false
        var restorationDone = false

        try {
            // 1. Try root (su) if available.
            if (probe.rootAvailable) {
                return@withContext runThreeLevelCascade(
                    appCtx = appCtx,
                    pkg = pkg,
                    adminComponent = adminComponent,
                    dpm = dpm,
                    channelBase = "Root (su)",
                    portForCleanup = portForCleanup,
                    preferRoot = true,
                    useTlsShutdown = false,
                    tlsHostForCleanup = null,
                    execShell = { cmd ->
                        runRootShell(cmd) ?: throw IllegalStateException("su returned null")
                    },
                    onLevel3Started = { level3Started = true },
                    onRestorationDone = { restorationDone = true }
                )
            }

            // 2. Try local ADB (127.0.0.1:port).
            val port = preferredAdbPort
                ?: probe.adbOpenPort
                ?: probe.adbConfiguredPort
                ?: ClassicAdbChannelOpener.DEFAULT_PORT
            portForCleanup = port

            if (!ClassicAdbChannelOpener.isLocalPortOpen(port, 500)) {
                return@withContext Outcome.Failed(
                    reason = AppText.get(R.string.adb_err_port_closed, port),
                    technicalDetail = AppText.get(R.string.adb_err_port_closed_hint)
                )
            }

            try {
                return@withContext LocalAdbClient(appCtx, "127.0.0.1", port).withSession(
                    listener = { onAdbAuthPrompt?.invoke() }
                ) { session ->
                    runThreeLevelCascade(
                        appCtx = appCtx,
                        pkg = pkg,
                        adminComponent = adminComponent,
                        dpm = dpm,
                        channelBase = "Local ADB (127.0.0.1:$port)",
                        portForCleanup = port,
                        preferRoot = false,
                        useTlsShutdown = false,
                        tlsHostForCleanup = null,
                        execShell = { cmd -> session.run(cmd) },
                        onLevel3Started = { level3Started = true },
                        onRestorationDone = { restorationDone = true }
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val pendingAfterFail = if (level3Started) {
                    try {
                        restoreAccounts(appCtx, port)
                    } catch (_: Exception) {
                        getPendingRestorePackages(appCtx).toList()
                    }
                } else {
                    getPendingRestorePackages(appCtx).toList()
                }
                restorationDone = true
                return@withContext Outcome.Failed(
                    reason = AppText.get(R.string.adb_err_local_connect, port),
                    technicalDetail = e.message ?: e.javaClass.simpleName,
                    failedToReenablePackages = pendingAfterFail,
                    connectFailed = true
                )
            }
        } finally {
            if (level3Started && !restorationDone) {
                withContext(NonCancellable) {
                    try {
                        restoreAccounts(appCtx, portForCleanup)
                    } catch (_: Exception) {
                    }
                }
            }
        }
    }

    /**
     * Activates Device Owner without a PC or root through the already-paired TLS 1.3 channel of
     * Wireless debugging (`_adb-tls-connect._tcp`), running a 3-tier activation cascade:
     * 1) Direct `dpm set-device-owner` (touches no apps).
     * 2) Atomic `Setup-State` bypass (`forceUpdateUserSetupComplete`, Android 12–17, non-destructive).
     * 3) Temporary authenticator pause (`pm disable-user`, only when `CVE-2025-48633` is not patched).
     */
    suspend fun activateOverTls(
        context: Context,
        host: String,
        connectPort: Int
    ): Outcome = withContext(Dispatchers.IO) {
        val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
        val pkg = context.packageName
        val adminComponent = ComponentName(context, MikudAdminReceiver::class.java).flattenToString()
        val appCtx = context.applicationContext

        if (dpm.isDeviceOwnerApp(pkg)) {
            applyDefaultPostActivationProtection(appCtx)
            return@withContext Outcome.Activated(
                channel = AppText.get(R.string.adb_channel_already_active),
                temporarilyDisabledPackages = emptyList(),
                failedToReenablePackages = emptyList()
            )
        }

        if (!hasDeviceAdminFeature(appCtx)) {
            return@withContext Outcome.Failed(
                reason = "This firmware (e.g. stripped Android Go) does not declare device administration support (FEATURE_DEVICE_ADMIN).",
                technicalDetail = "PackageManager.hasSystemFeature(FEATURE_DEVICE_ADMIN) == false"
            )
        }

        var level3Started = false
        var restorationDone = false

        try {
            return@withContext withTlsSessionFallback(appCtx, candidateLocalHosts(host), connectPort) { usedHost, session ->
                runThreeLevelCascade(
                    appCtx = appCtx,
                    pkg = pkg,
                    adminComponent = adminComponent,
                    dpm = dpm,
                    channelBase = "Wireless ADB TLS ($usedHost:$connectPort)",
                    portForCleanup = connectPort,
                    preferRoot = false,
                    useTlsShutdown = true,
                    tlsHostForCleanup = usedHost,
                    execShell = { cmd -> session.run(cmd) },
                    onLevel3Started = { level3Started = true },
                    onRestorationDone = { restorationDone = true }
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            DiagLog.w(TAG, "activateOverTls failed ($host:$connectPort): ${e.message}", e)
            val pendingAfterFail = if (level3Started) {
                try {
                    restoreAccounts(
                        context = appCtx,
                        preferredAdbPort = connectPort,
                        preferredAdbHost = host,
                        preferTls = true
                    )
                } catch (_: Exception) {
                    getPendingRestorePackages(appCtx).toList()
                }
            } else {
                getPendingRestorePackages(appCtx).toList()
            }
            restorationDone = true
            Outcome.Failed(
                reason = AppText.get(R.string.adb_err_tls_connect, connectPort),
                technicalDetail = e.message ?: e.javaClass.simpleName,
                failedToReenablePackages = pendingAfterFail,
                connectFailed = true
            )
        } finally {
            if (level3Started && !restorationDone) {
                withContext(NonCancellable) {
                    try {
                        restoreAccounts(
                            context = appCtx,
                            preferredAdbPort = connectPort,
                            preferredAdbHost = host,
                            preferTls = true
                        )
                    } catch (_: Exception) {
                    }
                }
            }
        }
    }

    private suspend fun runThreeLevelCascade(
        appCtx: Context,
        pkg: String,
        adminComponent: String,
        dpm: DevicePolicyManager,
        channelBase: String,
        portForCleanup: Int?,
        preferRoot: Boolean,
        useTlsShutdown: Boolean,
        tlsHostForCleanup: String?,
        execShell: (String) -> String,
        onLevel3Started: () -> Unit,
        onRestorationDone: () -> Unit
    ): Outcome {
        // --- TIER 1: Direct attempt without disabling any apps ---
        val directScript = AuthenticatorPauseScript.buildDirectDpmAttempt(pkg, adminComponent)
        val directRaw = execShell(directScript)
        val directParsed = AuthenticatorPauseScript.parse(directRaw)
        val directKind = SetupStateBypassScript.classifyDpmError(directParsed.dpmOutput)
        DiagLog.i(TAG, "Tier 1 ($channelBase): rc=${directParsed.dpmExitCode} kind=$directKind")

        if (directParsed.multiUserCount != null && directParsed.multiUserCount > 1) {
            onRestorationDone()
            return Outcome.Failed(
                reason = AppText.get(R.string.adb_err_multiuser, directParsed.multiUserCount),
                technicalDetail = directParsed.dpmOutput.ifEmpty { directRaw.take(400) }
            )
        }

        if (directKind == SetupStateBypassScript.DpmErrorKind.UNSUPPORTED_DEVICE) {
            onRestorationDone()
            return Outcome.Failed(
                reason = "This firmware does not allow activating Device Owner (e.g. Android Go without device_admin support).",
                technicalDetail = directParsed.dpmOutput.ifEmpty { directRaw.take(400) }
            )
        }

        if (waitUntilDeviceOwner(dpm, pkg)) {
            onRestorationDone()
            closeWirelessAdbSafely(appCtx, portForCleanup, preferRoot, useTlsShutdown, tlsHostForCleanup)
            applyDefaultPostActivationProtection(appCtx)
            return Outcome.Activated(
                channel = "$channelBase · direct",
                temporarilyDisabledPackages = emptyList(),
                failedToReenablePackages = emptyList()
            )
        }

        if (directParsed.disableAbortedBeforeDpm) {
            onRestorationDone()
            return Outcome.Failed(
                reason = "Account packages from a previous attempt could not be re-enabled.",
                technicalDetail = directParsed.dpmOutput.ifEmpty { directRaw.take(400) },
                failedToReenablePackages = directParsed.failedToReenablePackages
            )
        }

        val shouldTryBypass = directKind == SetupStateBypassScript.DpmErrorKind.ACCOUNTS_PRESENT ||
            directKind == SetupStateBypassScript.DpmErrorKind.CANT_SET_OWNER ||
            directKind == SetupStateBypassScript.DpmErrorKind.SECURITY_RESTRICTION ||
            directKind == SetupStateBypassScript.DpmErrorKind.UNKNOWN

        if (!shouldTryBypass) {
            onRestorationDone()
            return Outcome.Failed(
                reason = mapNonAccountDpmFailure(directKind),
                technicalDetail = directParsed.dpmOutput.ifEmpty { directRaw.take(400) }
            )
        }

        // --- TIER 2: Atomic Setup-State bypass (Android 12–17, API 31+, non-destructive) ---
        var setupDetail = ""
        if (SetupStateBypassScript.canUseSetupStateBypass(Build.VERSION.SDK_INT)) {
            val dexBytes = loadSetupHelperDexBytes(appCtx)
            if (dexBytes != null) {
                var setupOrig = "1"
                var setupRestoredClean = true
                try {
                    val uploadCmds = SetupStateBypassScript.buildDexUploadCommands(dexBytes)
                    var uploadOk = true
                    for ((idx, cmd) in uploadCmds.withIndex()) {
                        val out = execShell(cmd)
                        if (idx == uploadCmds.lastIndex && !out.contains(SetupStateBypassScript.MARKER_DEX_OK)) {
                            uploadOk = false
                            setupDetail = "Failed to upload SetupHelper DEX: ${out.trim().take(200)}"
                        }
                    }

                    if (uploadOk) {
                        val bypassCmd = SetupStateBypassScript.buildAtomicSetupBypassCommand(
                            packageName = pkg,
                            adminComponent = adminComponent
                        )
                        val bypassRaw = execShell(bypassCmd)
                        val parsedBypass = SetupStateBypassScript.parseAtomicSetupBypassOutput(bypassRaw)
                        setupOrig = parsedBypass.orig
                        setupRestoredClean = parsedBypass.restoredOk
                        DiagLog.i(
                            TAG,
                            "Tier 2 Setup-State: stage=${parsedBypass.stage} f1Ok=${parsedBypass.f1Ok} " +
                                "dpmKind=${parsedBypass.dpmKind} restored=${parsedBypass.restoredOk}"
                        )

                        if (!parsedBypass.restoredOk) {
                            try {
                                execShell(
                                    SetupStateBypassScript.buildEmergencySetupRestoreCommand(origValue = setupOrig)
                                )
                                setupRestoredClean = true
                            } catch (e: Exception) {
                                DiagLog.w(TAG, "Failed to restore user_setup_complete: ${e.message}")
                            }
                        }

                        if (parsedBypass.isXiaomiSecurityBlock) {
                            onRestorationDone()
                            return Outcome.Failed(
                                reason = "On Xiaomi/HyperOS, enable \"USB debugging (Security settings)\" in Developer options and try again.",
                                technicalDetail = parsedBypass.put0.ifEmpty { parsedBypass.rawOutput.take(300) }
                            )
                        }

                        if (parsedBypass.dpmKind == SetupStateBypassScript.DpmErrorKind.UNSUPPORTED_DEVICE) {
                            onRestorationDone()
                            return Outcome.Failed(
                                reason = "This firmware does not allow activating Device Owner (e.g. Android Go without device_admin support).",
                                technicalDetail = parsedBypass.dpmOutput.ifEmpty { parsedBypass.rawOutput.take(400) }
                            )
                        }

                        if (waitUntilDeviceOwner(dpm, pkg)) {
                            try {
                                execShell(AuthenticatorPauseScript.buildPrivilegedGrantOnly(pkg))
                            } catch (e: Exception) {
                                DiagLog.w(TAG, "Post Setup-State grant failed: ${e.message}")
                            }
                            onRestorationDone()
                            closeWirelessAdbSafely(appCtx, portForCleanup, preferRoot, useTlsShutdown, tlsHostForCleanup)
                            applyDefaultPostActivationProtection(appCtx)
                            return Outcome.Activated(
                                channel = "$channelBase · Setup-State",
                                temporarilyDisabledPackages = emptyList(),
                                failedToReenablePackages = emptyList()
                            )
                        }

                        setupDetail = buildString {
                            append("Setup-State [${parsedBypass.stage}]")
                            if (parsedBypass.dpmOutput.isNotBlank()) {
                                append(": ").append(parsedBypass.dpmOutput.take(260))
                            } else if (parsedBypass.f1.isNotBlank()) {
                                append(": ").append(parsedBypass.f1.take(200))
                            } else if (parsedBypass.put0.isNotBlank()) {
                                append(": ").append(parsedBypass.put0.take(200))
                            } else if (parsedBypass.rawOutput.isNotBlank()) {
                                append(": ").append(parsedBypass.rawOutput.take(200))
                            }
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    setupDetail = "Setup-State error: ${e.message ?: e.javaClass.simpleName}"
                    DiagLog.w(TAG, setupDetail, e)
                } finally {
                    if (!setupRestoredClean) {
                        try {
                            execShell(
                                SetupStateBypassScript.buildEmergencySetupRestoreCommand(origValue = setupOrig)
                            )
                        } catch (_: Exception) {
                        }
                    }
                }
            } else {
                setupDetail = "Asset $SETUP_HELPER_ASSET unavailable"
            }
        }

        // --- TIER 3: Temporary authenticator pause (only when CVE-2025-48633 is NOT patched) ---
        val cvePatched = SetupStateBypassScript.isCve202548633Patched(
            sdkInt = Build.VERSION.SDK_INT,
            securityPatch = Build.VERSION.SECURITY_PATCH ?: ""
        )
        if (cvePatched) {
            onRestorationDone()
            val detailCombined = listOf(setupDetail, directParsed.dpmOutput)
                .filter { it.isNotBlank() }
                .joinToString(" | ")
                .ifEmpty { directRaw.take(400) }
            return Outcome.Failed(
                reason = "This device includes the CVE-2025-48633 security patch (or Android 16+) and blocked the fast Setup-State bypass. Temporarily remove accounts in Settings → Accounts (or use QR after factory reset) and try again.",
                technicalDetail = detailCombined
            )
        }

        onLevel3Started()
        val gateScript = AuthenticatorPauseScript.buildActivation(pkg, adminComponent)
        val rawOutput = execShell(gateScript)
        return finalizeActivationOutput(
            appCtx = appCtx,
            pkg = pkg,
            dpm = dpm,
            rawOutput = rawOutput,
            channelUsed = channelBase,
            portForCleanup = portForCleanup,
            preferRoot = preferRoot,
            useTlsShutdown = useTlsShutdown,
            tlsHostForCleanup = tlsHostForCleanup,
            extraDetailPrefix = setupDetail
        ) {
            onRestorationDone()
        }
    }

    private fun mapNonAccountDpmFailure(kind: SetupStateBypassScript.DpmErrorKind): String = when (kind) {
        SetupStateBypassScript.DpmErrorKind.MULTIPLE_USERS ->
            "There are multiple users or profiles on this device. Remove secondary users, guests, or Secure Folder/Dual Messenger and try again."
        SetupStateBypassScript.DpmErrorKind.UNKNOWN_ADMIN ->
            "Android did not recognize Mikud's device admin receiver."
        SetupStateBypassScript.DpmErrorKind.UNSUPPORTED_DEVICE ->
            "This firmware does not allow activating Device Owner (e.g. Android Go without device_admin support)."
        else ->
            AppText.get(R.string.adb_err_dpm_refused)
    }

    private suspend fun waitUntilDeviceOwner(dpm: DevicePolicyManager, pkg: String): Boolean {
        for (i in 0 until 10) {
            if (dpm.isDeviceOwnerApp(pkg)) return true
            delay(200)
        }
        return false
    }

    /**
     * Grants privileged permissions (`WRITE_SECURE_SETTINGS`, `ACTIVATE_VPN`, accessibility)
     * on devices that are already Device Owner (e.g. enrolled by QR) over wireless ADB TLS.
     */
    suspend fun grantPrivilegedPermissionsOverTls(
        context: Context,
        host: String,
        connectPort: Int
    ): PrivilegedGrantOutcome = withContext(Dispatchers.IO) {
        val appCtx = context.applicationContext
        val pm = PolicyManager(appCtx)
        val script = AuthenticatorPauseScript.buildPrivilegedGrantOnly(appCtx.packageName)

        val (usedHost, rawOutput) = try {
            executeShellTlsWithFallback(appCtx, candidateLocalHosts(host), connectPort, script)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return@withContext PrivilegedGrantOutcome.Failed(
                reason = AppText.get(R.string.adb_err_wireless_connect, connectPort),
                technicalDetail = e.message ?: e.javaClass.simpleName,
                connectFailed = true
            )
        }

        val hasGrant = LocalProvisioningProbe.hasWriteSecureSettings(appCtx) ||
            rawOutput.contains(AuthenticatorPauseScript.MARKER_PRIV_GRANT_DONE)

        closeWirelessAdbSafely(
            context = appCtx,
            adbPort = connectPort,
            preferRoot = false,
            useTlsShutdown = true,
            tlsHost = usedHost
        )
        pm.finishTemporaryDebuggingUnlock()
        try {
            pm.reapplyAllRestrictions()
        } catch (_: Exception) {
        }

        if (hasGrant) {
            PrivilegedGrantOutcome.Granted
        } else {
            PrivilegedGrantOutcome.Failed(
                reason = AppText.get(R.string.adb_err_grant_unconfirmed),
                technicalDetail = rawOutput.take(300)
            )
        }
    }

    private suspend fun finalizeActivationOutput(
        appCtx: Context,
        pkg: String,
        dpm: DevicePolicyManager,
        rawOutput: String,
        channelUsed: String,
        portForCleanup: Int?,
        preferRoot: Boolean,
        useTlsShutdown: Boolean,
        tlsHostForCleanup: String?,
        extraDetailPrefix: String = "",
        onRestorationComplete: () -> Unit
    ): Outcome {
        val parsed = AuthenticatorPauseScript.parse(rawOutput)

        val stillDisabled = parsed.failedToReenablePackages.toMutableSet()
        for (p in parsed.disabledPackages) {
            if (!parsed.reenabledPackages.contains(p)) {
                stillDisabled.add(p)
            }
        }
        if (stillDisabled.isNotEmpty()) {
            savePendingRestorePackages(appCtx, stillDisabled)
            val retryResult = restoreAccounts(
                context = appCtx,
                preferredAdbPort = portForCleanup,
                preferredAdbHost = tlsHostForCleanup,
                preferTls = useTlsShutdown
            )
            stillDisabled.clear()
            stillDisabled.addAll(retryResult)
        } else {
            savePendingRestorePackages(appCtx, emptyList())
        }
        onRestorationComplete()

        if (waitUntilDeviceOwner(dpm, pkg)) {
            closeWirelessAdbSafely(
                context = appCtx,
                adbPort = portForCleanup,
                preferRoot = preferRoot,
                useTlsShutdown = useTlsShutdown,
                tlsHost = tlsHostForCleanup
            )
            applyDefaultPostActivationProtection(appCtx)
            return Outcome.Activated(
                channel = channelUsed,
                temporarilyDisabledPackages = parsed.disabledPackages,
                failedToReenablePackages = stillDisabled.toList()
            )
        }

        val kind = SetupStateBypassScript.classifyDpmError(parsed.dpmOutput)
        val reason = when {
            parsed.multiUserCount != null && parsed.multiUserCount > 1 ->
                AppText.get(R.string.adb_err_multiuser, parsed.multiUserCount)
            parsed.disableAbortedBeforeDpm ->
                AppText.get(R.string.adb_err_disable_blocked)
            kind == SetupStateBypassScript.DpmErrorKind.UNSUPPORTED_DEVICE ->
                "This firmware does not allow activating Device Owner (e.g. Android Go without device_admin support)."
            parsed.dpmOutput.contains("Not allowed to set the device owner", ignoreCase = true) ||
                kind == SetupStateBypassScript.DpmErrorKind.ACCOUNTS_PRESENT -> {
                val skippedHint = if (parsed.skippedDisablePackages.isNotEmpty()) {
                    " " + AppText.get(R.string.adb_err_skipped_hint, parsed.skippedDisablePackages.joinToString(", "))
                } else {
                    ""
                }
                AppText.get(R.string.adb_err_accounts_detected, skippedHint)
            }
            else ->
                AppText.get(R.string.adb_err_dpm_refused)
        }

        val baseDetail = parsed.dpmOutput.ifEmpty { rawOutput.take(400) }
        val technicalDetail = if (extraDetailPrefix.isNotBlank()) {
            "$extraDetailPrefix | $baseDetail"
        } else {
            baseDetail
        }
        return Outcome.Failed(
            reason = reason,
            technicalDetail = technicalDetail,
            failedToReenablePackages = stillDisabled.toList()
        )
    }

    internal fun candidateLocalHosts(primaryHost: String?): List<String> {
        val clean = primaryHost?.trim()?.takeIf { it.isNotEmpty() }
        return buildList {
            // Loopback first avoids Wi-Fi client isolation (AP isolation); if adbd does not bind on loopback, fall back to the resolved host.
            add("127.0.0.1")
            if (clean != null && clean != "127.0.0.1" && clean != "::1") {
                add(clean)
            }
        }
    }

    private suspend fun <T> withTlsSessionFallback(
        context: Context,
        hosts: List<String>,
        port: Int,
        block: suspend (String, LocalAdbClient.ShellSession) -> T
    ): T {
        var lastError: Exception? = null
        var openedHost: String? = null
        var openedSession: LocalAdbClient.ShellSession? = null
        for (candidate in hosts.distinct()) {
            try {
                openedSession = LocalAdbClient(context, candidate, port).openTlsSession()
                openedHost = candidate
                break
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lastError = e
            }
        }
        val session = openedSession
            ?: throw (lastError ?: IllegalStateException("No candidate host for ADB TLS"))
        val host = openedHost ?: hosts.first()
        return session.use { block(host, it) }
    }

    private suspend fun executeShellTlsWithFallback(
        context: Context,
        hosts: List<String>,
        port: Int,
        script: String
    ): Pair<String, String> {
        return withTlsSessionFallback(context, hosts, port) { candidate, session ->
            candidate to session.run(script)
        }
    }

    suspend fun restoreAccounts(
        context: Context,
        preferredAdbPort: Int? = null,
        preferredAdbHost: String? = null,
        preferTls: Boolean = false
    ): List<String> = withContext(Dispatchers.IO) {
        val appCtx = context.applicationContext
        val pending = getPendingRestorePackages(appCtx)
        val script = AuthenticatorPauseScript.buildRestoration(pending)
        val probe = LocalProvisioningProbe.run(appCtx)

        var raw = ""
        if (probe.rootAvailable) {
            raw = runRootShell(script) ?: ""
        }
        if (raw.isEmpty() && preferTls && preferredAdbPort != null) {
            try {
                raw = executeShellTlsWithFallback(
                    appCtx,
                    candidateLocalHosts(preferredAdbHost),
                    preferredAdbPort,
                    script
                ).second
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
            }
        }
        if (raw.isEmpty()) {
            val port = preferredAdbPort
                ?: probe.adbOpenPort
                ?: probe.adbConfiguredPort
                ?: ClassicAdbChannelOpener.DEFAULT_PORT
            if (ClassicAdbChannelOpener.isLocalPortOpen(port, 500)) {
                try {
                    raw = LocalAdbClient(appCtx, "127.0.0.1", port).executeShell(script)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                }
            }
        }

        if (raw.isBlank()) {
            return@withContext pending.toList()
        }

        val parsed = AuthenticatorPauseScript.parse(raw)
        val remaining = LinkedHashSet<String>(parsed.failedToReenablePackages)
        for (p in pending) {
            if (!parsed.reenabledPackages.contains(p)) {
                remaining.add(p)
            }
        }
        val remainingList = remaining.toList()
        savePendingRestorePackages(appCtx, remainingList)
        remainingList
    }

    private suspend fun closeWirelessAdbSafely(
        context: Context,
        adbPort: Int?,
        preferRoot: Boolean,
        useTlsShutdown: Boolean = false,
        tlsHost: String? = null
    ) {
        val resetScript =
            "setprop service.adb.tcp.port -1 >/dev/null 2>&1 || true; " +
                "setprop persist.adb.tcp.port -1 >/dev/null 2>&1 || true; " +
                "settings put global adb_wifi_enabled 0 >/dev/null 2>&1 || true; " +
                "settings put global adb_enabled 0 >/dev/null 2>&1 || true; " +
                "stop adbd >/dev/null 2>&1 || true"
        var clearedViaShell = false
        if (preferRoot) {
            if (runRootShell(resetScript) != null) {
                clearedViaShell = true
            }
        }
        if (!clearedViaShell && useTlsShutdown && adbPort != null) {
            try {
                // `adb_wifi_enabled 0` shuts adbd down mid-command, so the socket disconnect is expected.
                LocalAdbClient(context, tlsHost ?: "127.0.0.1", adbPort).executeShellOverTls(
                    command = resetScript,
                    connectTimeoutMs = 1_500,
                    authTimeoutMs = 5_000,
                    commandTimeoutMs = 3_000
                )
                clearedViaShell = true
            } catch (_: Exception) {
            }
        }
        if (!clearedViaShell) {
            val port = adbPort ?: ClassicAdbChannelOpener.DEFAULT_PORT
            if (ClassicAdbChannelOpener.isLocalPortOpen(port, 250)) {
                try {
                    LocalAdbClient(context, "127.0.0.1", port).executeShell(
                        command = resetScript,
                        connectTimeoutMs = 1_500,
                        authTimeoutMs = 5_000,
                        commandTimeoutMs = 3_000
                    )
                } catch (_: Exception) {
                }
            }
        }
        try {
            android.provider.Settings.Global.putInt(context.contentResolver, "adb_wifi_enabled", 0)
        } catch (_: Exception) {
        }
        try {
            android.provider.Settings.Global.putInt(
                context.contentResolver,
                android.provider.Settings.Global.ADB_ENABLED,
                0
            )
        } catch (_: Exception) {
        }
    }

    private fun applyDefaultPostActivationProtection(context: Context) {
        try {
            val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
            if (dpm.isDeviceOwnerApp(context.packageName)) {
                // First setup: starts the 3-day grace period (filtered internet to install and
                // configure). When it ends, Profile 1 or 2 is chosen.
                val pm = PolicyManager(context)
                pm.applyMasterProfile(
                    profileId = EnrollmentProfiles.PROFILE_GRACE,
                    graceDurationMs = org.mikud.app.mdm.GracePeriodManager.GRACE_DURATION_MS,
                    incluirPostAlta = false
                )
            }
        } catch (_: Exception) {
        }
    }

    private fun runRootShell(script: String): String? {
        return try {
            val proc = ProcessBuilder("su", "-c", script)
                .redirectErrorStream(true)
                .start()
            val finished = proc.waitFor(25_000L, TimeUnit.MILLISECONDS)
            if (!finished) {
                proc.destroyForcibly()
                null
            } else {
                proc.inputStream.bufferedReader().readText()
            }
        } catch (_: Exception) {
            null
        }
    }
}
