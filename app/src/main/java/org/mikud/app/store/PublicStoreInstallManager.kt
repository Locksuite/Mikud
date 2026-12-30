package org.mikud.app.store

import android.content.Context
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.mikud.app.mdm.BinaryManifestParser
import org.mikud.app.mdm.EnrollmentProfiles
import org.mikud.app.mdm.PlayStoreCatalog
import org.mikud.app.mdm.PlayStoreManager
import org.mikud.app.mdm.PolicyManager
import org.mikud.app.mdm.SplitApkBundle
import org.mikud.app.mdm.WhitelistManager
import org.mikud.app.receiver.PackageReceiver
import org.mikud.app.store.PublicStorePolicy.ActiveTaskState
import org.mikud.app.store.PublicStorePolicy.RemoteAppRelease
import org.mikud.app.store.PublicStorePolicy.StoreRowStatus
import org.mikud.app.util.ApkSignatureVerifier
import org.mikud.app.util.InstallAccessWindow
import org.mikud.app.util.SplitApkInstaller
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.zip.ZipFile

/**
 * Single-threaded FIFO download + verify + install queue for Mikud's public-server App Store.
 *
 * Security checks before EVERY install:
 *  - Rejects when Profile 1 (`NetworkMode.NONE`) is active.
 *  - Rejects `NEVER_OFFERED`, known browsers, admin-blocked/suspended apps, and Whitelist-blocked apps.
 *  - New installs (not already on device) require `PlayStoreManager.isOpen(ctx)` and `PlayStoreManager.isOffered(ctx, pkg)`.
 *  - Inspects AXML manifest / split bundle for exact package match, `minSdk`, ABI, anti-downgrade, and `com.pairip.licensecheck`.
 *  - Updates verify signing cert via [ApkSignatureVerifier]; mismatch or PairIP transitions to `NEEDS_PLAY_FALLBACK`
 *    so the UI offers a 1-tap launch into Safe Google Play Guard.
 *  - Calls `PackageReceiver.markStoreInstall` and `InstallAccessWindow.prepareTemporaryInstallAccess`
 *    before committing the `PackageInstaller` session.
 */
object PublicStoreInstallManager {

    private const val TAG = "PublicStoreInstall"
    private const val TMP_DIR_NAME = "mikud_store_tmp"
    private const val PAIRIP_NEEDLE = "com.pairip.licensecheck"

    enum class FallbackReason {
        PAIRIP,
        SIGNATURE_MISMATCH,
        MIRROR_UNAVAILABLE,
        INSTALL_FAILED
    }

    data class FallbackPrompt(
        val packageName: String,
        val label: String,
        val reason: FallbackReason,
        val detail: String
    )

    data class StoreQueueState(
        val tasks: Map<String, ActiveTaskState> = emptyMap(),
        val activePackage: String? = null,
        val fallbackPrompt: FallbackPrompt? = null,
        val completedCount: Int = 0
    )

    private val lock = Any()
    private val executor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "MikudStoreInstaller").apply { isDaemon = true }
    }
    private val queue = ArrayDeque<Pair<String, String>>() // pkg to label
    private val cancelledPackages = HashSet<String>()
    private val activeCancelled = AtomicBoolean(false)
    private val pendingNewInstalls = HashSet<String>()
    @Volatile private var activePkg: String? = null
    @Volatile private var workerRunning = false

    private val _state = MutableStateFlow(StoreQueueState())
    val state: StateFlow<StoreQueueState> = _state.asStateFlow()

    fun enqueue(context: Context, packageName: String, label: String, preResolved: RemoteAppRelease? = null) {
        val ctx = context.applicationContext
        val cleanPkg = packageName.trim()
        if (cleanPkg.isEmpty()) return

        synchronized(lock) {
            if (activePkg == cleanPkg || queue.any { it.first == cleanPkg }) return
            cancelledPackages.remove(cleanPkg)
            queue.addLast(cleanPkg to label)
            val updated = _state.value.tasks.toMutableMap()
            updated[cleanPkg] = ActiveTaskState(StoreRowStatus.QUEUED, 0, "")
            _state.value = _state.value.copy(tasks = updated)
            if (!workerRunning) {
                workerRunning = true
                executor.execute { processQueue(ctx, preResolvedMap = preResolved?.let { mapOf(cleanPkg to it) }.orEmpty()) }
            }
        }
    }

    fun enqueueAllUpdates(context: Context, items: List<Triple<String, String, RemoteAppRelease?>>) {
        val ctx = context.applicationContext
        val map = HashMap<String, RemoteAppRelease>()
        synchronized(lock) {
            val updated = _state.value.tasks.toMutableMap()
            for ((pkg, label, rel) in items) {
                if (activePkg == pkg || queue.any { it.first == pkg }) continue
                cancelledPackages.remove(pkg)
                queue.addLast(pkg to label)
                updated[pkg] = ActiveTaskState(StoreRowStatus.QUEUED, 0, "")
                if (rel != null) map[pkg] = rel
            }
            _state.value = _state.value.copy(tasks = updated)
            if (queue.isNotEmpty() && !workerRunning) {
                workerRunning = true
                executor.execute { processQueue(ctx, map) }
            }
        }
    }

    fun cancel(packageName: String) {
        synchronized(lock) {
            cancelledPackages.add(packageName)
            queue.removeAll { it.first == packageName }
            if (activePkg == packageName) {
                activeCancelled.set(true)
            }
            val updated = _state.value.tasks.toMutableMap()
            updated.remove(packageName)
            _state.value = _state.value.copy(tasks = updated)
        }
    }

    fun dismissFallbackPrompt() {
        _state.value = _state.value.copy(fallbackPrompt = null)
    }

    fun clearTask(packageName: String) {
        val updated = _state.value.tasks.toMutableMap()
        updated.remove(packageName)
        _state.value = _state.value.copy(tasks = updated)
    }

    private fun processQueue(ctx: Context, preResolvedMap: Map<String, RemoteAppRelease>) {
        while (true) {
            val next = synchronized(lock) {
                if (queue.isEmpty()) {
                    workerRunning = false
                    activePkg = null
                    _state.value = _state.value.copy(activePackage = null)
                    null
                } else {
                    val item = queue.removeFirst()
                    activePkg = item.first
                    activeCancelled.set(item.first in cancelledPackages)
                    _state.value = _state.value.copy(activePackage = item.first)
                    item
                }
            } ?: return

            val (pkg, label) = next
            try {
                installSingleItem(ctx, pkg, label, preResolvedMap[pkg])
            } catch (t: Throwable) {
                Log.w(TAG, "Install pipeline failed for $pkg: ${t.message}")
                val isCancel = activeCancelled.get() || t.message == "Cancelled"
                if (!isCancel) {
                    markFallback(pkg, label, FallbackReason.INSTALL_FAILED, t.message ?: "Error")
                }
            } finally {
                cleanTempDir(ctx, pkg)
                synchronized(lock) {
                    cancelledPackages.remove(pkg)
                    if (activePkg == pkg) activePkg = null
                }
            }
        }
    }

    private fun installSingleItem(
        ctx: Context,
        pkg: String,
        label: String,
        preResolved: RemoteAppRelease?
    ) {
        // 1. Policy & security gate
        val policy = PolicyManager(ctx)
        if (policy.getNetworkMode() == EnrollmentProfiles.NetworkMode.NONE) {
            markFailed(pkg, "No internet profile active")
            return
        }
        if (pkg in PlayStoreCatalog.NEVER_OFFERED || pkg in PolicyManager.KNOWN_BROWSER_PACKAGES) {
            markFailed(pkg, "Package is not allowed")
            return
        }
        val wlDecision = try {
            WhitelistManager(ctx).allDecisions()[pkg]
        } catch (_: Throwable) {
            null
        }
        if (wlDecision == WhitelistManager.STATE_BLOCK) {
            markFailed(pkg, "Blocked by whitelist policy")
            return
        }
        val isInstalled = PlayStoreManager.isInstalled(ctx, pkg)
        if (!isInstalled && (!PlayStoreManager.isOpen(ctx) || !PlayStoreManager.isOffered(ctx, pkg))) {
            markFailed(pkg, "Store is closed or app is not offered")
            return
        }

        // 2. Resolve from public mirrors
        updateTask(pkg, StoreRowStatus.INSTALLING, 5, "Checking public servers...")
        val release = preResolved ?: PublicStoreClient.probeLatest(ctx, pkg, forceRefresh = false)
        if (release == null) {
            markFallback(pkg, label, FallbackReason.MIRROR_UNAVAILABLE, "Not found on APKPure, F-Droid or Aptoide")
            return
        }
        if (activeCancelled.get()) return

        val installedVc = installedVersionCode(ctx, pkg)
        if (isInstalled && release.versionCode > 0L && release.versionCode < installedVc) {
            markFailed(pkg, "Available version is older than installed")
            return
        }

        // 3. Download
        updateTask(pkg, StoreRowStatus.INSTALLING, 10, release.source.displayName)
        val tmpDir = File(ctx.cacheDir, "$TMP_DIR_NAME/$pkg")
        if (tmpDir.exists()) tmpDir.deleteRecursively()
        tmpDir.mkdirs()

        val downloadedFiles = PublicStoreClient.downloadRelease(
            release = release,
            destDir = tmpDir,
            onProgress = { pct ->
                val mapped = 10 + ((pct * 75) / 100)
                updateTask(pkg, StoreRowStatus.INSTALLING, mapped, release.source.displayName)
            },
            isCancelled = { activeCancelled.get() }
        )
        if (activeCancelled.get()) return

        // 4. Verify & install
        updateTask(pkg, StoreRowStatus.INSTALLING, 88, "Verifying package...")
        if (downloadedFiles.size == 1) {
            val file = downloadedFiles[0].second
            when (val prep = SplitApkInstaller.prepareForInstall(ctx, file, pkg)) {
                is SplitApkInstaller.PrepareResult.Error -> {
                    markFallback(pkg, label, FallbackReason.INSTALL_FAILED, prep.message)
                    return
                }
                SplitApkInstaller.PrepareResult.SingleApk -> {
                    if (!verifySingleApk(ctx, file, pkg, label, isInstalled, installedVc)) return
                    commitProtectedInstall(ctx, pkg, isInstalled) {
                        SplitApkInstaller.commitApkFiles(
                            context = ctx,
                            packageName = pkg,
                            apkFiles = listOf("base.apk" to file),
                            isCancelled = { activeCancelled.get() },
                            silent = true
                        )
                    }
                }
                is SplitApkInstaller.PrepareResult.ReadySplits -> {
                    val baseTmp = File(tmpDir, "verify_base.apk")
                    SplitApkInstaller.extractEntryToTempFile(file, prep.base.entryName, baseTmp)
                    val ok = verifySingleApk(ctx, baseTmp, pkg, label, isInstalled, installedVc)
                    try { baseTmp.delete() } catch (_: Throwable) {}
                    if (!ok) return
                    commitProtectedInstall(ctx, pkg, isInstalled) {
                        SplitApkInstaller.commitSplitSession(
                            context = ctx,
                            bundleFile = file,
                            packageName = pkg,
                            splits = prep.splits,
                            totalBytes = prep.totalBytes,
                            isCancelled = { activeCancelled.get() },
                            silent = true
                        )
                    }
                }
            }
        } else {
            val baseFile = downloadedFiles.firstOrNull { it.first == "base.apk" }?.second
                ?: downloadedFiles.first().second
            if (!verifySingleApk(ctx, baseFile, pkg, label, isInstalled, installedVc)) return
            commitProtectedInstall(ctx, pkg, isInstalled) {
                SplitApkInstaller.commitApkFiles(
                    context = ctx,
                    packageName = pkg,
                    apkFiles = downloadedFiles,
                    isCancelled = { activeCancelled.get() },
                    silent = true
                )
            }
        }
        updateTask(pkg, StoreRowStatus.INSTALLING, 96, "Installing...")
    }

    private fun verifySingleApk(
        ctx: Context,
        apkFile: File,
        pkg: String,
        label: String,
        isInstalled: Boolean,
        installedVc: Long
    ): Boolean {
        val manifestBytes = readManifestBytes(apkFile) ?: run {
            markFallback(pkg, label, FallbackReason.INSTALL_FAILED, "Unreadable AndroidManifest.xml")
            return false
        }
        val manifest = BinaryManifestParser.parse(manifestBytes) ?: run {
            markFallback(pkg, label, FallbackReason.INSTALL_FAILED, "Invalid binary manifest")
            return false
        }
        if (manifest.packageName != pkg) {
            markFailed(pkg, "Package mismatch (${manifest.packageName})")
            return false
        }
        if (manifest.minSdkVersion > Build.VERSION.SDK_INT) {
            markFailed(pkg, "Requires Android API ${manifest.minSdkVersion}")
            return false
        }
        if (isInstalled && manifest.versionCode > 0L && manifest.versionCode < installedVc) {
            markFailed(pkg, "Cannot downgrade installed version")
            return false
        }
        if (BinaryManifestParser.containsString(manifestBytes, PAIRIP_NEEDLE)) {
            markFallback(
                pkg,
                label,
                FallbackReason.PAIRIP,
                "App requires Google Play license verification (PairIP)"
            )
            return false
        }
        if (isInstalled) {
            when (val sig = ApkSignatureVerifier.verify(ctx, apkFile.absolutePath, pkg)) {
                is ApkSignatureVerifier.Result.Mismatch -> {
                    markFallback(
                        pkg,
                        label,
                        FallbackReason.SIGNATURE_MISMATCH,
                        "Mirror signature differs from installed app"
                    )
                    return false
                }
                is ApkSignatureVerifier.Result.Unknown -> {
                    markFallback(pkg, label, FallbackReason.SIGNATURE_MISMATCH, sig.reason)
                    return false
                }
                ApkSignatureVerifier.Result.Match, ApkSignatureVerifier.Result.NotInstalled -> Unit
            }
        }
        return true
    }

    private fun commitProtectedInstall(
        ctx: Context,
        pkg: String,
        wasInstalled: Boolean,
        block: () -> Unit
    ) {
        if (!wasInstalled) {
            synchronized(lock) { pendingNewInstalls.add(pkg) }
        }
        PackageReceiver.markStoreInstall(ctx, pkg)
        val granted = InstallAccessWindow.prepareTemporaryInstallAccess(ctx)
        if (!granted) {
            throw IllegalStateException("Could not open temporary install window")
        }
        block()
    }

    /**
     * Called by `PackageInstallStatusReceiver` when a `PackageInstaller` session finishes.
     */
    fun onInstallSessionResult(
        context: Context,
        packageName: String?,
        status: Int,
        message: String?
    ) {
        if (packageName.isNullOrBlank()) return
        val wasTracked = _state.value.tasks.containsKey(packageName)
        if (!wasTracked) return

        val wasNew = synchronized(lock) { pendingNewInstalls.remove(packageName) }
        if (status == PackageInstaller.STATUS_SUCCESS) {
            if (wasNew) {
                try {
                    PlayStoreManager.claimInstalledByStore(context, packageName)
                } catch (_: Throwable) {}
            }
            val updated = _state.value.tasks.toMutableMap()
            updated.remove(packageName)
            _state.value = _state.value.copy(
                tasks = updated,
                completedCount = _state.value.completedCount + 1
            )
        } else {
            val detail = message?.takeIf { it.isNotBlank() } ?: "Install failed ($status)"
            val label = try {
                PlayStoreManager.installedLabel(context, packageName) ?: packageName
            } catch (_: Throwable) {
                packageName
            }
            markFallback(packageName, label, FallbackReason.INSTALL_FAILED, detail)
        }
    }

    private fun readManifestBytes(apkFile: File): ByteArray? = try {
        ZipFile(apkFile).use { zip ->
            val entry = zip.getEntry("AndroidManifest.xml") ?: return null
            zip.getInputStream(entry).use { input ->
                val baos = ByteArrayOutputStream()
                val buf = ByteArray(8192)
                var total = 0
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    total += n
                    if (total > SplitApkBundle.MAX_MANIFEST_BYTES) return null
                    baos.write(buf, 0, n)
                }
                baos.toByteArray()
            }
        }
    } catch (_: Throwable) {
        null
    }

    private fun installedVersionCode(ctx: Context, pkg: String): Long = try {
        val info = ctx.packageManager.getPackageInfo(pkg, 0)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.longVersionCode
        else @Suppress("DEPRECATION") info.versionCode.toLong()
    } catch (_: PackageManager.NameNotFoundException) {
        0L
    } catch (_: Throwable) {
        0L
    }

    private fun updateTask(pkg: String, status: StoreRowStatus, progress: Int, message: String) {
        val updated = _state.value.tasks.toMutableMap()
        updated[pkg] = ActiveTaskState(status, progress.coerceIn(0, 100), message)
        _state.value = _state.value.copy(tasks = updated)
    }

    private fun markFailed(pkg: String, message: String) {
        val updated = _state.value.tasks.toMutableMap()
        updated[pkg] = ActiveTaskState(StoreRowStatus.FAILED, 0, message)
        _state.value = _state.value.copy(tasks = updated)
    }

    private fun markFallback(pkg: String, label: String, reason: FallbackReason, detail: String) {
        val updated = _state.value.tasks.toMutableMap()
        updated[pkg] = ActiveTaskState(StoreRowStatus.NEEDS_PLAY_FALLBACK, 0, detail)
        _state.value = _state.value.copy(
            tasks = updated,
            fallbackPrompt = FallbackPrompt(pkg, label, reason, detail)
        )
    }

    private fun cleanTempDir(ctx: Context, pkg: String) {
        try {
            File(ctx.cacheDir, "$TMP_DIR_NAME/$pkg").deleteRecursively()
        } catch (_: Throwable) {}
    }
}
