package org.mikud.app.ui.dashboard

import android.Manifest
import android.app.Activity
import android.app.ActivityManager
import android.app.admin.DevicePolicyManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.HealthAndSafety
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PauseCircle
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Support
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.rounded.WifiProtectedSetup
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.mikud.app.BuildConfig
import org.mikud.app.R
import org.mikud.app.mdm.PolicyManager
import org.mikud.app.mdm.StealthModeManager
import org.mikud.app.mdm.TempSuspendManager
import org.mikud.app.mdm.WatermarkConfig
import org.mikud.app.provisioning.LocalProvisioningProbe
import org.mikud.app.provisioning.adb.AdbPairingNotificationService
import org.mikud.app.provisioning.adb.WirelessDebugLocator
import org.mikud.app.provisioning.adb.WirelessProvisioningState
import org.mikud.app.security.PinManager
import org.mikud.app.security.SosRelease
import org.mikud.app.service.MikudVpnService
import org.mikud.app.service.WatchdogForegroundService
import org.mikud.app.service.WatermarkService
import org.mikud.app.ui.emergency.EmergencyActivity
import org.mikud.app.ui.ltr
import org.mikud.app.ui.provisioning.MultimediaProvisioningDialog
import org.mikud.app.ui.theme.MikudBrandBadge
import org.mikud.app.ui.theme.MikudCard
import org.mikud.app.ui.theme.MikudExpandableGroupCard
import org.mikud.app.ui.theme.MikudFilterChip
import org.mikud.app.ui.theme.MikudHelpIconButton
import org.mikud.app.ui.theme.MikudIconBadge
import org.mikud.app.ui.theme.MikudMode
import org.mikud.app.ui.theme.MikudNavRow
import org.mikud.app.ui.theme.MikudSectionHeader
import org.mikud.app.ui.theme.MikudSegmentedBar
import org.mikud.app.ui.theme.MikudStatusPill
import org.mikud.app.ui.theme.MikudSwitchRow
import org.mikud.app.ui.theme.MikudTonalCard
import org.mikud.app.ui.theme.mikudColors
import org.mikud.app.ui.theme.mikudSwitchColors
import org.mikud.app.ui.theme.mikudTextFieldColors
import org.mikud.app.update.GitHubReleaseChecker
import org.mikud.app.update.MikudSelfUpdater
import org.mikud.app.util.AccessibilityEnforcer
import org.mikud.app.util.PrefsHelper
import java.net.NetworkInterface
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SystemTabContent(
    context: Context,
    vpnRefreshTick: Int = 0,
    onBumpVpnRefresh: () -> Unit = {},
    onTriggerPermissionsReauth: () -> Unit,
    onTriggerUninstallReauth: () -> Unit,
) {
    val mk = mikudColors()
    val policyManager = remember { PolicyManager(context) }
    val prefs = remember { PrefsHelper.getMdmPrefs(context) }
    val scope = rememberCoroutineScope()
    var refreshKey by remember { mutableIntStateOf(0) }

    var deviceNameInput by remember { mutableStateOf(prefs.getString("device_name", "") ?: "") }
    var showChangePinDialog by remember { mutableStateOf(false) }
    var showMultimediaDialog by remember { mutableStateOf(false) }

    // Suspension state
    val isSuspendedNow = remember(refreshKey) { policyManager.isMikudSuspended() }
    val suspendedSince = remember(refreshKey) { policyManager.getMikudSuspendedAt() }
    var suspendBusy by remember { mutableStateOf(false) }
    var suspendSwitchSyncKey by remember { mutableIntStateOf(0) }
    var pendingSuspendConfirm by remember { mutableStateOf(false) }
    val timedSuspendActive = remember(refreshKey) {
        try { TempSuspendManager.isActive(context) } catch (_: Throwable) { false }
    }
    var timedRemainingMin by remember(refreshKey, timedSuspendActive) {
        mutableIntStateOf(
            if (timedSuspendActive) {
                try { TempSuspendManager.remainingMinutesCeil(context) } catch (_: Throwable) { 0 }
            } else {
                0
            }
        )
    }
    var selectedTimedPresetMin by remember { mutableStateOf<Int?>(TempSuspendManager.DURATION_PRESETS_MIN.firstOrNull()) }
    var customTimedMinutesInput by remember { mutableStateOf("") }
    LaunchedEffect(timedSuspendActive) {
        while (timedSuspendActive) {
            delay(15_000L)
            val stillActive = try { TempSuspendManager.isActive(context) } catch (_: Throwable) { false }
            if (!stillActive) {
                suspendSwitchSyncKey++
                refreshKey++
                break
            }
            timedRemainingMin = try { TempSuspendManager.remainingMinutesCeil(context) } catch (_: Throwable) { 0 }
        }
    }

    // Collapsible sections
    var backupsExpanded by rememberSaveable { mutableStateOf(false) }
    var frpExpanded by rememberSaveable { mutableStateOf(false) }

    // Presets / backup state
    var presetNameInput by remember { mutableStateOf("") }
    val presetsMap = remember(refreshKey) { policyManager.getLocalPresets() }
    var pendingExportJson by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingExportName by rememberSaveable { mutableStateOf("") }

    // Self-updater state (only inside PIN-protected System tab)
    var updateBusy by remember { mutableStateOf(false) }
    var updateStatusText by remember { mutableStateOf<String?>(null) }
    var updateStatusError by remember { mutableStateOf(false) }
    var updateAvailable by remember { mutableStateOf<MikudSelfUpdater.ReleaseInfo?>(null) }
    var updateStage by remember { mutableStateOf<MikudSelfUpdater.InstallStage?>(null) }
    var updateProgressPct by remember { mutableIntStateOf(0) }

    fun mapUpdateError(result: MikudSelfUpdater.InstallResult.Error): String = when (result.kind) {
        MikudSelfUpdater.ErrorKind.WRONG_PACKAGE -> context.getString(R.string.ui_upd_err_wrong_pkg)
        MikudSelfUpdater.ErrorKind.SIGNATURE_MISMATCH -> context.getString(R.string.ui_upd_err_signature)
        MikudSelfUpdater.ErrorKind.DOWNGRADE -> context.getString(R.string.ui_upd_err_downgrade)
        MikudSelfUpdater.ErrorKind.SHA256_MISMATCH -> context.getString(R.string.ui_upd_err_sha)
        MikudSelfUpdater.ErrorKind.INVALID_APK -> context.getString(R.string.ui_upd_err_invalid_apk)
        MikudSelfUpdater.ErrorKind.NETWORK -> context.getString(R.string.ui_upd_err_network, result.detail)
        MikudSelfUpdater.ErrorKind.INSTALL_FAILED -> context.getString(R.string.ui_upd_err_network, result.detail)
    }

    val localApkUpdateLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        DashboardActivity.isLaunchingInternalFlow = false
        uri ?: return@rememberLauncherForActivityResult
        scope.launch {
            updateBusy = true
            updateStatusError = false
            updateStage = MikudSelfUpdater.InstallStage.VERIFYING
            updateProgressPct = 10
            updateStatusText = context.getString(R.string.ui_upd_stage_verify)
            val result = withContext(Dispatchers.IO) {
                MikudSelfUpdater.installFromUri(context, uri) { stage, pct ->
                    scope.launch(Dispatchers.Main) {
                        updateStage = stage
                        updateProgressPct = pct
                    }
                }
            }
            updateBusy = false
            updateStage = null
            when (result) {
                MikudSelfUpdater.InstallResult.Committed -> {
                    updateStatusError = false
                    updateStatusText = context.getString(R.string.ui_upd_committed)
                }
                is MikudSelfUpdater.InstallResult.Error -> {
                    updateStatusError = true
                    updateStatusText = mapUpdateError(result)
                }
            }
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri: Uri? ->
        DashboardActivity.isLaunchingInternalFlow = false
        uri?.let { targetUri ->
            val jsonToWrite = pendingExportJson
            val exportName = pendingExportName
            if (!jsonToWrite.isNullOrEmpty()) {
                scope.launch {
                    try {
                        withContext(Dispatchers.IO) {
                            context.contentResolver.openOutputStream(targetUri)?.use { outputStream ->
                                outputStream.bufferedWriter().use { writer ->
                                    writer.write(jsonToWrite)
                                }
                            }
                        }
                        Toast.makeText(
                            context,
                            context.getString(R.string.ui_dash_profile_exported, exportName),
                            Toast.LENGTH_LONG,
                        ).show()
                    } catch (e: Exception) {
                        Toast.makeText(
                            context,
                            context.getString(R.string.ui_dash_profile_export_error, e.message ?: ""),
                            Toast.LENGTH_LONG,
                        ).show()
                    }
                }
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        DashboardActivity.isLaunchingInternalFlow = false
        uri?.let {
            scope.launch {
                try {
                    val jsonString = withContext(Dispatchers.IO) {
                        context.contentResolver.openInputStream(it)
                            ?.bufferedReader()?.use { reader -> reader.readText() } ?: ""
                    }
                    if (jsonString.isNotEmpty()) {
                        val success = withContext(Dispatchers.IO) {
                            policyManager.importPolicyPresetJson(jsonString)
                        }
                        if (success) {
                            val importedName = try {
                                JSONObject(jsonString).optString(
                                    "presetName",
                                    context.getString(R.string.ui_dash_imported_profile),
                                )
                            } catch (_: Exception) {
                                context.getString(R.string.ui_dash_imported_profile)
                            }
                            withContext(Dispatchers.IO) {
                                policyManager.saveLocalPreset(importedName, jsonString)
                            }
                            Toast.makeText(
                                context,
                                context.getString(R.string.ui_dash_backup_mikud_imported_saved_and),
                                Toast.LENGTH_LONG,
                            ).show()
                            refreshKey++
                        } else {
                            Toast.makeText(
                                context,
                                context.getString(R.string.ui_dash_error_applying_the_backup),
                                Toast.LENGTH_LONG,
                            ).show()
                        }
                    }
                } catch (e: SecurityException) {
                    Toast.makeText(context, context.getString(R.string.ui_dash_alert, e.message ?: ""), Toast.LENGTH_LONG).show()
                } catch (e: Exception) {
                    Toast.makeText(context, context.getString(R.string.ui_dash_file_read_error, e.message ?: ""), Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    val isDeviceOwner = remember(refreshKey, vpnRefreshTick) {
        try {
            (context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager)
                .isDeviceOwnerApp(context.packageName)
        } catch (_: Exception) {
            false
        }
    }
    val isWatchdogRunning = try {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        @Suppress("DEPRECATION")
        am.getRunningServices(Int.MAX_VALUE).any {
            it.service.className == WatchdogForegroundService::class.java.name
        }
    } catch (_: Exception) {
        false
    }
    val hasWriteSecure = remember(vpnRefreshTick, refreshKey) {
        LocalProvisioningProbe.hasWriteSecureSettings(context)
    }

    val wirelessState by WirelessProvisioningState.snapshot.collectAsState()
    val appCtx = remember(context) { context.applicationContext }

    fun launchQrPrivilegedGrant() {
        DashboardActivity.isLaunchingInternalFlow = true
        try {
            PolicyManager(appCtx).beginTemporaryDebuggingUnlock()
        } catch (_: Exception) { }
        AdbPairingNotificationService.start(
            appCtx,
            WirelessProvisioningState.Mode.GRANT_PRIVILEGED_PERMISSIONS,
        )
        AdbPairingNotificationService.openDeveloperSettings(context)
    }

    val notifLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        launchQrPrivilegedGrant()
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Not Device Owner Warning
        if (!isDeviceOwner) {
            item(key = "sys_no_do") {
                MikudTonalCard(containerColor = mk.dangerSoft, cornerRadius = 22.dp) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(Icons.Rounded.Warning, contentDescription = null, tint = mk.danger)
                            Text(
                                text = context.getString(R.string.ui_dash_warning_the_app_is_not),
                                color = mk.dangerText,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        Button(
                            onClick = { showMultimediaDialog = true },
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = mk.acc, contentColor = mk.onAcc),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(Icons.Rounded.Build, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(context.getString(R.string.ui_dash_enable_device_owner_without_a), fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // 1. Device & Display
        item(key = "sys_device_display") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                MikudSectionHeader(title = stringResource(R.string.ui_dash_device_identification))
                MikudCard(cornerRadius = 24.dp) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedTextField(
                                value = deviceNameInput,
                                onValueChange = { deviceNameInput = it },
                                placeholder = { Text(context.getString(R.string.ui_dash_device_name)) },
                                singleLine = true,
                                leadingIcon = {
                                    Icon(Icons.Rounded.PhoneAndroid, contentDescription = null, tint = mk.muted)
                                },
                                shape = RoundedCornerShape(16.dp),
                                colors = mikudTextFieldColors(),
                                modifier = Modifier.weight(1f),
                            )
                            FilledTonalButton(
                                onClick = {
                                    prefs.edit().putString("device_name", deviceNameInput.trim()).apply()
                                    Toast.makeText(
                                        context,
                                        context.getString(R.string.ui_dash_name_saved_successfully),
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                },
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = mk.accSoft,
                                    contentColor = mk.accText,
                                ),
                            ) {
                                Text(context.getString(R.string.ui_dash_save), fontWeight = FontWeight.Bold)
                            }
                        }

                        HorizontalDivider(color = mk.line.copy(alpha = 0.7f), thickness = 0.6.dp)

                        MikudSwitchRow(
                            label = context.getString(R.string.ui_settings_theme_dark),
                            subtitle = context.getString(R.string.ui_settings_theme_dark_desc),
                            icon = Icons.Rounded.DarkMode,
                            iconTint = Color(0xFF4F46E5),
                            isChecked = MikudMode.isDark,
                            onCheckedChange = { want ->
                                MikudMode.set(context, want)
                                refreshKey++
                                true
                            },
                        )

                        HorizontalDivider(color = mk.line.copy(alpha = 0.7f), thickness = 0.6.dp)

                        MikudSwitchRow(
                            label = context.getString(R.string.ui_dash_hidden_mode_stealth),
                            subtitle = context.getString(R.string.ui_dash_sub_stealth),
                            icon = Icons.Rounded.VisibilityOff,
                            iconTint = Color(0xFF64748B),
                            helpTitle = context.getString(R.string.stealth_help_title),
                            helpMessage = context.getString(R.string.stealth_help_body),
                            isChecked = remember(refreshKey) { StealthModeManager.isStealthEnabled(context) },
                            onCheckedChange = { enabled ->
                                val ok = StealthModeManager.setStealthEnabled(context, enabled)
                                if (ok && enabled) {
                                    Toast.makeText(
                                        context,
                                        context.getString(R.string.stealth_applies_on_exit),
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                }
                                refreshKey++
                                ok
                            },
                        )
                    }
                }
            }
        }

        // 2. Protection Seal (Watermark)
        item(key = "sys_watermark") {
            val wmEnabled = WatermarkConfig.isEnabled(context)
            val eligibility = remember(refreshKey, isSuspendedNow) {
                WatermarkConfig.checkEligibility(context)
            }
            val gateReasonText = when (eligibility.reason) {
                WatermarkConfig.Reason.OK -> ""
                WatermarkConfig.Reason.NOT_DEVICE_OWNER -> context.getString(R.string.watermark_gate_not_do)
                WatermarkConfig.Reason.SUSPENDED -> context.getString(R.string.watermark_gate_suspended)
                WatermarkConfig.Reason.BROWSERS_NOT_SUSPENDED -> context.getString(R.string.watermark_gate_browsers)
                WatermarkConfig.Reason.TEMP_INSTALL_ACTIVE -> context.getString(R.string.watermark_gate_temp_install)
                WatermarkConfig.Reason.INSTALL_NOT_BLOCKED -> context.getString(R.string.watermark_gate_install)
                WatermarkConfig.Reason.UNKNOWN_SOURCES_NOT_BLOCKED -> context.getString(R.string.watermark_gate_unknown_sources)
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                MikudSectionHeader(
                    title = context.getString(R.string.ui_dash_watermark_title),
                    trailing = {
                        MikudHelpIconButton(
                            title = context.getString(R.string.watermark_help_title),
                            message = context.getString(R.string.watermark_help_body),
                        )
                    },
                )
                MikudCard(cornerRadius = 24.dp) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        MikudSwitchRow(
                            label = context.getString(R.string.ui_dash_watermark_enable),
                            subtitle = if (!eligibility.allowed && !wmEnabled) {
                                gateReasonText.ifBlank {
                                    context.getString(R.string.ui_dash_watermark_needs_protection)
                                }
                            } else {
                                context.getString(R.string.ui_dash_watermark_desc)
                            },
                            icon = Icons.Rounded.Badge,
                            iconTint = Color(0xFF7C3AED),
                            isChecked = wmEnabled,
                            enabled = wmEnabled || eligibility.allowed,
                            onCheckedChange = { want ->
                                if (want && !eligibility.allowed) {
                                    Toast.makeText(
                                        context,
                                        gateReasonText.ifBlank {
                                            context.getString(R.string.ui_dash_watermark_needs_protection)
                                        },
                                        Toast.LENGTH_LONG,
                                    ).show()
                                    false
                                } else {
                                    WatermarkConfig.setEnabled(context, want)
                                    WatermarkService.refresh(context)
                                    refreshKey++
                                    true
                                }
                            },
                        )

                        if (!eligibility.allowed && gateReasonText.isNotBlank()) {
                            MikudTonalCard(containerColor = mk.warnSoft, cornerRadius = 14.dp) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Warning,
                                        contentDescription = null,
                                        tint = mk.warn,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Text(
                                        text = gateReasonText,
                                        color = mk.ink,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        lineHeight = 16.sp,
                                    )
                                }
                            }
                        }

                        AnimatedVisibility(visible = wmEnabled) {
                            val curStyle = WatermarkConfig.getStyle(context)
                            val curPos = WatermarkConfig.getPosition(context)
                            val curSize = WatermarkConfig.getSize(context)
                            var opacityDraft by remember(refreshKey) {
                                mutableFloatStateOf(WatermarkConfig.getOpacity(context).toFloat())
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                // Live preview strip
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = mk.surfaceSub,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Text(
                                            text = context.getString(R.string.ui_dash_watermark_style),
                                            color = mk.muted,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                        val sealBg = if (isSuspendedNow) mk.danger else mk.acc
                                        val sealFg = if (isSuspendedNow && !mk.isDark) Color.White else mk.onAcc
                                        Surface(
                                            shape = RoundedCornerShape(999.dp),
                                            color = sealBg,
                                            modifier = Modifier
                                                .scale(curSize.scale)
                                                .alpha((opacityDraft / 100f).coerceIn(0.15f, 1f)),
                                        ) {
                                            when (curStyle) {
                                                WatermarkConfig.Style.CIRCLE -> Box(
                                                    modifier = Modifier.size(26.dp),
                                                    contentAlignment = Alignment.Center,
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.Shield,
                                                        contentDescription = null,
                                                        tint = sealFg,
                                                        modifier = Modifier.size(14.dp),
                                                    )
                                                }
                                                WatermarkConfig.Style.LOGO -> Row(
                                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                                ) {
                                                    MikudBrandBadge(size = 16.dp, filled = true)
                                                    Text(
                                                        text = stringResource(R.string.ui_app_name),
                                                        color = sealFg,
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.Bold,
                                                    )
                                                }
                                                WatermarkConfig.Style.LABEL -> Row(
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.Shield,
                                                        contentDescription = null,
                                                        tint = sealFg,
                                                        modifier = Modifier.size(12.dp),
                                                    )
                                                    Text(
                                                        text = stringResource(
                                                            if (isSuspendedNow) R.string.watermark_unprotected
                                                            else R.string.watermark_protected
                                                        ),
                                                        color = sealFg,
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.Bold,
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                MikudSegmentedBar(
                                    options = listOf(
                                        WatermarkConfig.Style.CIRCLE to context.getString(R.string.ui_dash_watermark_style_circle),
                                        WatermarkConfig.Style.LABEL to context.getString(R.string.ui_dash_watermark_style_label),
                                        WatermarkConfig.Style.LOGO to context.getString(R.string.ui_dash_watermark_style_logo),
                                    ),
                                    selected = curStyle,
                                    onSelect = { style ->
                                        WatermarkConfig.setStyle(context, style)
                                        WatermarkService.refresh(context)
                                        refreshKey++
                                    },
                                )

                                Text(
                                    text = context.getString(R.string.watermark_size_label),
                                    color = mk.ink,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                MikudSegmentedBar(
                                    options = listOf(
                                        WatermarkConfig.Size.SMALL to context.getString(R.string.watermark_size_small),
                                        WatermarkConfig.Size.MEDIUM to context.getString(R.string.watermark_size_medium),
                                        WatermarkConfig.Size.LARGE to context.getString(R.string.watermark_size_large),
                                    ),
                                    selected = curSize,
                                    onSelect = { size ->
                                        WatermarkConfig.setSize(context, size)
                                        WatermarkService.refresh(context)
                                        refreshKey++
                                    },
                                )

                                Text(
                                    text = context.getString(R.string.ui_dash_watermark_position),
                                    color = mk.ink,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    CornerPill(
                                        label = context.getString(R.string.ui_dash_watermark_pos_top_start),
                                        selected = curPos == WatermarkConfig.Position.TOP_START,
                                        onClick = {
                                            WatermarkConfig.setPosition(context, WatermarkConfig.Position.TOP_START)
                                            WatermarkService.refresh(context)
                                            refreshKey++
                                        },
                                        modifier = Modifier.weight(1f),
                                    )
                                    CornerPill(
                                        label = context.getString(R.string.ui_dash_watermark_pos_top_end),
                                        selected = curPos == WatermarkConfig.Position.TOP_END,
                                        onClick = {
                                            WatermarkConfig.setPosition(context, WatermarkConfig.Position.TOP_END)
                                            WatermarkService.refresh(context)
                                            refreshKey++
                                        },
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    CornerPill(
                                        label = context.getString(R.string.ui_dash_watermark_pos_bottom_start),
                                        selected = curPos == WatermarkConfig.Position.BOTTOM_START,
                                        onClick = {
                                            WatermarkConfig.setPosition(context, WatermarkConfig.Position.BOTTOM_START)
                                            WatermarkService.refresh(context)
                                            refreshKey++
                                        },
                                        modifier = Modifier.weight(1f),
                                    )
                                    CornerPill(
                                        label = context.getString(R.string.ui_dash_watermark_pos_bottom_end),
                                        selected = curPos == WatermarkConfig.Position.BOTTOM_END,
                                        onClick = {
                                            WatermarkConfig.setPosition(context, WatermarkConfig.Position.BOTTOM_END)
                                            WatermarkService.refresh(context)
                                            refreshKey++
                                        },
                                        modifier = Modifier.weight(1f),
                                    )
                                }

                                Column {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Text(
                                            text = context.getString(R.string.ui_dash_watermark_opacity),
                                            color = mk.muted,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                        Text(
                                            text = "${opacityDraft.toInt()}%",
                                            color = mk.ink,
                                            fontFamily = FontFamily.Monospace,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                        )
                                    }
                                    Slider(
                                        value = opacityDraft,
                                        onValueChange = { opacityDraft = it },
                                        onValueChangeFinished = {
                                            WatermarkConfig.setOpacity(context, opacityDraft.toInt())
                                            WatermarkService.refresh(context)
                                        },
                                        valueRange = 15f..100f,
                                        colors = SliderDefaults.colors(
                                            thumbColor = mk.acc,
                                            activeTrackColor = mk.acc,
                                            inactiveTrackColor = mk.switchOffTrack,
                                        ),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 3. Services Health & Permissions
        item(key = "sys_health") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                MikudSectionHeader(title = context.getString(R.string.ui_dash_mikud_status))
                MikudCard(cornerRadius = 24.dp) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        ServiceStatusRow(
                            label = context.getString(R.string.ui_dash_owner_license_device_owner),
                            value = context.getString(if (isDeviceOwner) R.string.ui_dash_active_system_security else R.string.ui_dash_inactive),
                            ok = isDeviceOwner,
                        )
                        HorizontalDivider(color = mk.line.copy(alpha = 0.7f), thickness = 0.6.dp)
                        ServiceStatusRow(
                            label = context.getString(R.string.ui_dash_watchdog_service_persistence),
                            value = context.getString(if (isWatchdogRunning) R.string.ui_dash_active_foreground_service else R.string.ui_dash_inactive_reopen_the_app_to),
                            ok = isWatchdogRunning,
                        )
                        HorizontalDivider(color = mk.line.copy(alpha = 0.7f), thickness = 0.6.dp)
                        ServiceStatusRow(
                            label = context.getString(R.string.ui_dash_administration),
                            value = context.getString(R.string.ui_dash_100_local_no_server_or),
                            ok = true,
                        )

                        HorizontalDivider(color = mk.line.copy(alpha = 0.7f), thickness = 0.6.dp)

                        // Accessibility service row
                        val accRunning = AccessibilityEnforcer.isServiceRunning(context)
                        val accZombie = !accRunning && AccessibilityEnforcer.isZombie(context)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            MikudIconBadge(
                                icon = Icons.Rounded.AccessibilityNew,
                                tint = when {
                                    accRunning -> mk.ok
                                    accZombie -> mk.warn
                                    else -> mk.danger
                                },
                                containerColor = when {
                                    accRunning -> mk.okSoft
                                    accZombie -> mk.warnSoft
                                    else -> mk.dangerSoft
                                },
                                size = 38.dp,
                                cornerRadius = 12.dp,
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = context.getString(R.string.ui_dash_accessibility_service),
                                    color = mk.ink,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    text = context.getString(
                                        when {
                                            accRunning -> R.string.ui_dash_active
                                            accZombie -> R.string.ui_dash_stuck_zombie
                                            else -> R.string.ui_dash_inactive
                                        }
                                    ),
                                    color = when {
                                        accRunning -> mk.ok
                                        accZombie -> mk.warn
                                        else -> mk.danger
                                    },
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text = context.getString(R.string.ui_dash_required_to_block_webviews_and),
                                    color = mk.muted,
                                    fontSize = 11.sp,
                                    lineHeight = 14.sp,
                                )
                            }
                            FilledTonalButton(
                                onClick = {
                                    try {
                                        DashboardActivity.isLaunchingInternalFlow = true
                                        context.startActivity(
                                            Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        )
                                    } catch (_: Exception) {
                                        DashboardActivity.isLaunchingInternalFlow = false
                                        Toast.makeText(
                                            context,
                                            context.getString(R.string.ui_dash_could_not_open_the_accessibility),
                                            Toast.LENGTH_LONG,
                                        ).show()
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = mk.accSoft,
                                    contentColor = mk.accText,
                                ),
                            ) {
                                Text(context.getString(R.string.ui_dash_configure), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }

                        HorizontalDivider(color = mk.line.copy(alpha = 0.7f), thickness = 0.6.dp)

                        // VPN DNS service row
                        val vpnActive = remember(vpnRefreshTick) {
                            var isVpnOn = MikudVpnService.isTunnelRunning
                            if (!isVpnOn) {
                                try {
                                    val nis = NetworkInterface.getNetworkInterfaces()
                                    if (nis != null) {
                                        for (ni in nis) {
                                            if (ni.isUp && (ni.name.contains("tun") || ni.name.contains("ppp") || ni.name.contains("p2p"))) {
                                                isVpnOn = true
                                                break
                                            }
                                        }
                                    }
                                } catch (_: Exception) { }
                            }
                            isVpnOn
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            MikudIconBadge(
                                icon = Icons.Rounded.HealthAndSafety,
                                tint = if (vpnActive) mk.ok else mk.danger,
                                containerColor = if (vpnActive) mk.okSoft else mk.dangerSoft,
                                size = 38.dp,
                                cornerRadius = 12.dp,
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = context.getString(R.string.ui_dash_network_filtering_vpn_dns),
                                    color = mk.ink,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    text = context.getString(if (vpnActive) R.string.ui_dash_active else R.string.ui_dash_inactive),
                                    color = if (vpnActive) mk.ok else mk.danger,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text = context.getString(R.string.ui_dash_dns_filter_that_blocks_non),
                                    color = mk.muted,
                                    fontSize = 11.sp,
                                    lineHeight = 14.sp,
                                )
                            }
                            FilledTonalButton(
                                onClick = {
                                    val activity = context as? Activity
                                    when (policyManager.configureAndStartVpn(activity, 1024, lockAfterOnSuccess = false)) {
                                        PolicyManager.VpnConfigureOutcome.STARTED_DIRECTLY -> {
                                            onBumpVpnRefresh()
                                            Toast.makeText(
                                                context,
                                                context.getString(R.string.ui_dash_vpn_dns_filter_turned_on),
                                                Toast.LENGTH_SHORT,
                                            ).show()
                                        }
                                        PolicyManager.VpnConfigureOutcome.CONSENT_LAUNCHED -> Unit
                                        PolicyManager.VpnConfigureOutcome.FAILED -> {
                                            onBumpVpnRefresh()
                                            Toast.makeText(
                                                context,
                                                context.getString(R.string.ui_dash_error_preparing_or_starting_the),
                                                Toast.LENGTH_SHORT,
                                            ).show()
                                        }
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = mk.accSoft,
                                    contentColor = mk.accText,
                                ),
                            ) {
                                Text(context.getString(R.string.ui_dash_configure), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }

                        // Missing WRITE_SECURE_SETTINGS Wireless Debugging grant
                        if (isDeviceOwner && WirelessDebugLocator.isSupported() && !hasWriteSecure) {
                            HorizontalDivider(color = mk.line.copy(alpha = 0.7f), thickness = 0.6.dp)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                MikudIconBadge(
                                    icon = Icons.Rounded.WifiProtectedSetup,
                                    tint = mk.warn,
                                    containerColor = mk.warnSoft,
                                    size = 38.dp,
                                    cornerRadius = 12.dp,
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = context.getString(R.string.ui_dash_mdm_permissions_qr_no_pc),
                                        color = mk.ink,
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    val isGrantMode = wirelessState.mode == WirelessProvisioningState.Mode.GRANT_PRIVILEGED_PERMISSIONS
                                    val isGrantError = isGrantMode &&
                                        wirelessState.phase == WirelessProvisioningState.Phase.ERROR &&
                                        !wirelessState.errorMessage.isNullOrBlank()
                                    val desc = when {
                                        isGrantError -> wirelessState.errorMessage!!
                                        wirelessState.serviceRunning && isGrantMode && wirelessState.statusMessage.isNotBlank() ->
                                            wirelessState.statusMessage
                                        else -> context.getString(R.string.ui_dash_write_secure_settings_is_missing)
                                    }
                                    Text(
                                        text = desc,
                                        color = if (isGrantError) mk.danger else mk.muted,
                                        fontSize = 11.sp,
                                        lineHeight = 14.sp,
                                    )
                                }
                                FilledTonalButton(
                                    onClick = {
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                            ContextCompat.checkSelfPermission(
                                                context,
                                                Manifest.permission.POST_NOTIFICATIONS,
                                            ) != PackageManager.PERMISSION_GRANTED
                                        ) {
                                            DashboardActivity.isLaunchingInternalFlow = true
                                            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                        } else {
                                            launchQrPrivilegedGrant()
                                        }
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    colors = ButtonDefaults.filledTonalButtonColors(
                                        containerColor = mk.warnSoft,
                                        contentColor = mk.warn,
                                    ),
                                ) {
                                    Text(context.getString(R.string.ui_dash_grant), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                    }
                }
            }
        }

        // 3b. Mikud self-updates (PIN-protected, admin-initiated)
        item(key = "sys_updates") {
            val installedInfo = remember {
                try {
                    context.packageManager.getPackageInfo(context.packageName, 0)
                } catch (_: Exception) {
                    null
                }
            }
            val curVerName = installedInfo?.versionName ?: BuildConfig.VERSION_NAME
            val curVerCode = if (installedInfo != null) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) installedInfo.longVersionCode.toInt()
                else @Suppress("DEPRECATION") installedInfo.versionCode
            } else {
                BuildConfig.VERSION_CODE
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                MikudSectionHeader(title = stringResource(R.string.ui_upd_card_title))
                MikudCard(cornerRadius = 24.dp) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            MikudIconBadge(
                                icon = Icons.Rounded.SystemUpdate,
                                tint = mk.acc,
                                containerColor = mk.accSoft,
                                size = 40.dp,
                                cornerRadius = 12.dp,
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.ui_upd_card_title),
                                    color = mk.ink,
                                    fontSize = 14.5.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    text = stringResource(R.string.ui_upd_current_ver, curVerName, curVerCode),
                                    color = mk.muted,
                                    fontSize = 12.sp,
                                )
                            }
                            MikudStatusPill(
                                text = "v$curVerName".ltr(),
                                containerColor = mk.surfaceSub,
                                contentColor = mk.ink,
                            )
                        }

                        if (updateBusy) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                val progressLabel = when (updateStage) {
                                    MikudSelfUpdater.InstallStage.DOWNLOADING ->
                                        stringResource(R.string.ui_upd_stage_download, updateProgressPct)
                                    MikudSelfUpdater.InstallStage.VERIFYING ->
                                        stringResource(R.string.ui_upd_stage_verify)
                                    MikudSelfUpdater.InstallStage.INSTALLING ->
                                        stringResource(R.string.ui_upd_stage_install)
                                    null -> stringResource(R.string.ui_upd_checking)
                                }
                                Text(
                                    text = progressLabel,
                                    color = mk.acc,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                if (updateStage == MikudSelfUpdater.InstallStage.DOWNLOADING) {
                                    LinearProgressIndicator(
                                        progress = { (updateProgressPct / 100f).coerceIn(0f, 1f) },
                                        color = mk.acc,
                                        trackColor = mk.surfaceSub,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(6.dp)
                                            .clip(RoundedCornerShape(999.dp)),
                                    )
                                } else {
                                    LinearProgressIndicator(
                                        color = mk.acc,
                                        trackColor = mk.surfaceSub,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(6.dp)
                                            .clip(RoundedCornerShape(999.dp)),
                                    )
                                }
                            }
                        } else if (!updateStatusText.isNullOrBlank()) {
                            val bannerBg = when {
                                updateStatusError -> mk.dangerSoft
                                updateAvailable != null -> mk.accSoft
                                else -> mk.okSoft
                            }
                            val bannerFg = when {
                                updateStatusError -> mk.dangerText
                                updateAvailable != null -> mk.accText
                                else -> mk.okText
                            }
                            val bannerIcon = when {
                                updateStatusError -> Icons.Rounded.ErrorOutline
                                updateAvailable != null -> Icons.Rounded.SystemUpdate
                                else -> Icons.Rounded.CheckCircle
                            }
                            MikudTonalCard(containerColor = bannerBg, cornerRadius = 14.dp) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(
                                        imageVector = bannerIcon,
                                        contentDescription = null,
                                        tint = bannerFg,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Text(
                                        text = updateStatusText!!,
                                        color = bannerFg,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Medium,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                        }

                        val available = updateAvailable
                        if (available != null) {
                            Button(
                                onClick = {
                                    if (updateBusy) return@Button
                                    scope.launch {
                                        updateBusy = true
                                        updateStatusError = false
                                        updateStage = MikudSelfUpdater.InstallStage.DOWNLOADING
                                        updateProgressPct = 0
                                        updateStatusText = null
                                        val result = withContext(Dispatchers.IO) {
                                            MikudSelfUpdater.downloadAndInstall(context, available) { stage, pct ->
                                                scope.launch(Dispatchers.Main) {
                                                    updateStage = stage
                                                    updateProgressPct = pct
                                                }
                                            }
                                        }
                                        updateBusy = false
                                        updateStage = null
                                        when (result) {
                                            MikudSelfUpdater.InstallResult.Committed -> {
                                                updateStatusError = false
                                                updateStatusText = context.getString(R.string.ui_upd_committed)
                                            }
                                            is MikudSelfUpdater.InstallResult.Error -> {
                                                updateStatusError = true
                                                updateStatusText = mapUpdateError(result)
                                            }
                                        }
                                    }
                                },
                                enabled = !updateBusy,
                                shape = RoundedCornerShape(999.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = mk.acc,
                                    contentColor = mk.onAcc,
                                ),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = stringResource(R.string.ui_upd_download_install) + " (${available.tag})".ltr(),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }

                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            FilledTonalButton(
                                onClick = {
                                    if (updateBusy) return@FilledTonalButton
                                    scope.launch {
                                        updateBusy = true
                                        updateStage = null
                                        updateStatusError = false
                                        updateStatusText = null
                                        updateAvailable = null
                                        val check = withContext(Dispatchers.IO) {
                                            MikudSelfUpdater.checkForUpdate(context)
                                        }
                                        updateBusy = false
                                        when (check) {
                                            MikudSelfUpdater.CheckResult.NotConfigured -> {
                                                updateStatusError = true
                                                updateStatusText = context.getString(R.string.ui_upd_err_not_configured)
                                            }
                                            is MikudSelfUpdater.CheckResult.UpToDate -> {
                                                updateStatusError = false
                                                updateStatusText = context.getString(R.string.ui_upd_up_to_date, check.latestTag)
                                            }
                                            is MikudSelfUpdater.CheckResult.UpdateAvailable -> {
                                                updateStatusError = false
                                                updateAvailable = check.release
                                                updateStatusText = context.getString(R.string.ui_upd_available, check.release.tag)
                                            }
                                            is MikudSelfUpdater.CheckResult.Error -> {
                                                updateStatusError = true
                                                updateStatusText = context.getString(R.string.ui_upd_err_network, check.detail)
                                            }
                                        }
                                    }
                                },
                                enabled = !updateBusy,
                                shape = RoundedCornerShape(999.dp),
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = mk.accSoft,
                                    contentColor = mk.accText,
                                ),
                            ) {
                                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.ui_upd_check_btn),
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }

                            OutlinedButton(
                                onClick = {
                                    if (updateBusy) return@OutlinedButton
                                    try {
                                        DashboardActivity.isLaunchingInternalFlow = true
                                        localApkUpdateLauncher.launch(
                                            arrayOf(
                                                "application/vnd.android.package-archive",
                                                "application/octet-stream",
                                                "*/*",
                                            )
                                        )
                                    } catch (e: Exception) {
                                        DashboardActivity.isLaunchingInternalFlow = false
                                        Toast.makeText(
                                            context,
                                            context.getString(R.string.ui_dash_picker_error, e.message ?: ""),
                                            Toast.LENGTH_SHORT,
                                        ).show()
                                    }
                                },
                                enabled = !updateBusy,
                                shape = RoundedCornerShape(999.dp),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = mk.ink),
                            ) {
                                Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.ui_upd_install_local),
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }

                        HorizontalDivider(color = mk.line.copy(alpha = 0.7f), thickness = 0.6.dp)

                        // Optional daily GitHub release notification check (OFF by default)
                        var releaseCheckOn by remember { mutableStateOf(GitHubReleaseChecker.isEnabled(context)) }
                        MikudSwitchRow(
                            label = context.getString(R.string.ui_dash_notify_about_new_versions),
                            subtitle = context.getString(R.string.ui_dash_once_a_day_it_checks),
                            isChecked = releaseCheckOn,
                            onCheckedChange = {
                                releaseCheckOn = it
                                GitHubReleaseChecker.setEnabled(context, it)
                                true
                            },
                        )
                    }
                }
            }
        }

        // 4. Saved Profiles & Backups (.mikud)
        item(key = "sys_backups") {
            MikudExpandableGroupCard(
                title = stringResource(R.string.ui_sys_backups_title),
                subtitle = context.getString(R.string.ui_dash_export_and_import_this_device),
                icon = Icons.Rounded.Backup,
                iconTint = Color(0xFF0F766E),
                activeCount = presetsMap.size,
                totalCount = presetsMap.size,
                expanded = backupsExpanded,
                onToggle = { backupsExpanded = !backupsExpanded },
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = context.getString(R.string.ui_dash_saves_all_active_policies_and),
                        color = mk.muted,
                        fontSize = 12.sp,
                    )
                    OutlinedTextField(
                        value = presetNameInput,
                        onValueChange = { presetNameInput = it },
                        placeholder = { Text(context.getString(R.string.ui_dash_e_g_strong_block_a)) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = mikudTextFieldColors(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = {
                                if (presetNameInput.isBlank()) {
                                    Toast.makeText(
                                        context,
                                        context.getString(R.string.ui_dash_enter_a_name_for_the),
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                    return@Button
                                }
                                val nameToSave = presetNameInput.trim()
                                scope.launch {
                                    withContext(Dispatchers.IO) {
                                        val jsonStr = policyManager.exportPolicyPresetJson(nameToSave)
                                        policyManager.saveLocalPreset(nameToSave, jsonStr)
                                    }
                                    presetNameInput = ""
                                    refreshKey++
                                    Toast.makeText(
                                        context,
                                        context.getString(R.string.ui_dash_profile_saved_successfully),
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = mk.acc, contentColor = mk.onAcc),
                        ) {
                            Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(context.getString(R.string.ui_dash_save_on_device), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                        FilledTonalButton(
                            onClick = {
                                val name = if (presetNameInput.isNotBlank()) presetNameInput.trim() else "Mikud_profile"
                                scope.launch {
                                    val jsonStr = withContext(Dispatchers.IO) {
                                        policyManager.exportPolicyPresetJson(name)
                                    }
                                    pendingExportJson = jsonStr
                                    pendingExportName = name
                                    try {
                                        DashboardActivity.isLaunchingInternalFlow = true
                                        exportLauncher.launch("${name.replace("\\s+".toRegex(), "_")}.mikud")
                                    } catch (e: Exception) {
                                        DashboardActivity.isLaunchingInternalFlow = false
                                        Toast.makeText(
                                            context,
                                            context.getString(R.string.ui_dash_picker_error, e.message ?: ""),
                                            Toast.LENGTH_SHORT,
                                        ).show()
                                    }
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = mk.accSoft,
                                contentColor = mk.accText,
                            ),
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(context.getString(R.string.ui_dash_export_to_file), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = {
                                try {
                                    DashboardActivity.isLaunchingInternalFlow = true
                                    importLauncher.launch("*/*")
                                } catch (e: Exception) {
                                    DashboardActivity.isLaunchingInternalFlow = false
                                    Toast.makeText(context, context.getString(R.string.ui_error_fmt, e.message ?: ""), Toast.LENGTH_SHORT).show()
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Icon(Icons.Rounded.Upload, contentDescription = null, modifier = Modifier.size(16.dp), tint = mk.acc)
                            Spacer(Modifier.width(6.dp))
                            Text(context.getString(R.string.ui_dash_load_mikud_file), fontSize = 12.sp, color = mk.acc, fontWeight = FontWeight.Bold)
                        }
                    }

                    Text(
                        text = context.getString(R.string.ui_dash_select_a_mikud_backup_file),
                        color = mk.muted,
                        fontSize = 11.sp,
                        lineHeight = 15.sp,
                    )

                    HorizontalDivider(color = mk.line.copy(alpha = 0.7f), thickness = 0.6.dp)
                    Text(
                        text = context.getString(R.string.ui_dash_profiles_saved_on_the_device),
                        color = mk.ink,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    if (presetsMap.isEmpty()) {
                        Text(
                            text = context.getString(R.string.ui_dash_no_saved_profiles_yet),
                            color = mk.muted,
                            fontSize = 12.sp,
                        )
                    } else {
                        presetsMap.forEach { (name, jsonStr) ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = mk.surfaceSub,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(name, color = mk.ink, fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        FilledTonalButton(
                                            onClick = {
                                                scope.launch {
                                                    try {
                                                        val ok = withContext(Dispatchers.IO) {
                                                            policyManager.importPolicyPresetJson(jsonStr)
                                                        }
                                                        Toast.makeText(
                                                            context,
                                                            context.getString(
                                                                if (ok) R.string.ui_dash_profile_applied
                                                                else R.string.ui_dash_profile_apply_error,
                                                                name,
                                                            ),
                                                            if (ok) Toast.LENGTH_SHORT else Toast.LENGTH_LONG,
                                                        ).show()
                                                    } catch (e: SecurityException) {
                                                        Toast.makeText(
                                                            context,
                                                            context.getString(R.string.ui_dash_alert, e.message ?: ""),
                                                            Toast.LENGTH_LONG,
                                                        ).show()
                                                    }
                                                }
                                            },
                                            shape = RoundedCornerShape(10.dp),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                            colors = ButtonDefaults.filledTonalButtonColors(
                                                containerColor = mk.okSoft,
                                                contentColor = mk.okText,
                                            ),
                                        ) { Text(context.getString(R.string.ui_dash_apply), fontSize = 11.sp, fontWeight = FontWeight.Bold) }

                                        OutlinedButton(
                                            onClick = {
                                                pendingExportJson = jsonStr
                                                pendingExportName = name
                                                try {
                                                    DashboardActivity.isLaunchingInternalFlow = true
                                                    exportLauncher.launch("${name.replace("\\s+".toRegex(), "_")}.mikud")
                                                } catch (e: Exception) {
                                                    DashboardActivity.isLaunchingInternalFlow = false
                                                    Toast.makeText(
                                                        context,
                                                        context.getString(R.string.ui_dash_export_error, e.message ?: ""),
                                                        Toast.LENGTH_SHORT,
                                                    ).show()
                                                }
                                            },
                                            shape = RoundedCornerShape(10.dp),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                        ) { Text(context.getString(R.string.ui_dash_export), fontSize = 11.sp, color = mk.ink) }

                                        TextButton(
                                            onClick = {
                                                policyManager.deleteLocalPreset(name)
                                                refreshKey++
                                                Toast.makeText(
                                                    context,
                                                    context.getString(R.string.ui_dash_profile_deleted),
                                                    Toast.LENGTH_SHORT,
                                                ).show()
                                            },
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                        ) { Text(context.getString(R.string.ui_dash_delete), fontSize = 11.sp, color = mk.danger, fontWeight = FontWeight.Bold) }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 5. Factory Reset Protection (FRP)
        item(key = "sys_frp") {
            var frpEnabled by remember(refreshKey) { mutableStateOf(policyManager.isFrpEnabled()) }
            var useDefaultFrp by remember(refreshKey) { mutableStateOf(policyManager.useDefaultFrp()) }
            var frpAccountsText by remember(refreshKey) {
                mutableStateOf(policyManager.getFrpAccounts().joinToString(", "))
            }
            MikudExpandableGroupCard(
                title = context.getString(R.string.ui_dash_reset_protection_frp),
                subtitle = context.getString(R.string.ui_dash_if_the_device_is_factory),
                icon = Icons.Rounded.Key,
                iconTint = Color(0xFFD97706),
                activeCount = if (frpEnabled) 1 else 0,
                totalCount = 1,
                expanded = frpExpanded,
                onToggle = { frpExpanded = !frpExpanded },
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = context.getString(R.string.ui_dash_turn_on_frp_lock),
                            color = mk.ink,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.weight(1f),
                        )
                        Switch(
                            checked = frpEnabled,
                            colors = mikudSwitchColors(),
                            onCheckedChange = { enabled ->
                                val accountsList = if (useDefaultFrp) emptyList() else frpAccountsText.split(",")
                                    .map { it.trim() }
                                    .filter { it.length == 21 && it.all { c -> c.isDigit() } }
                                if (enabled && !useDefaultFrp && accountsList.isEmpty()) {
                                    Toast.makeText(
                                        context,
                                        context.getString(R.string.ui_dash_enter_at_least_one_valid),
                                        Toast.LENGTH_LONG,
                                    ).show()
                                } else {
                                    val ok = policyManager.setFrpPolicy(accountsList, useDefaultFrp, enabled)
                                    if (ok) {
                                        frpEnabled = enabled
                                        Toast.makeText(
                                            context,
                                            context.getString(if (enabled) R.string.ui_dash_frp_turned_on else R.string.ui_dash_frp_turned_off),
                                            Toast.LENGTH_SHORT,
                                        ).show()
                                    } else {
                                        Toast.makeText(context, context.getString(R.string.ui_dash_error_configuring_frp), Toast.LENGTH_LONG).show()
                                    }
                                }
                            },
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                            Text(
                                text = context.getString(R.string.ui_dash_use_the_default_administrator_id),
                                color = mk.ink,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                            )
                            Text(
                                text = context.getString(R.string.ui_dash_keeps_the_default_id_protected),
                                color = mk.muted,
                                fontSize = 11.5.sp,
                            )
                        }
                        Switch(
                            checked = useDefaultFrp,
                            colors = mikudSwitchColors(),
                            onCheckedChange = { useDefaultFrp = it },
                        )
                    }

                    if (useDefaultFrp) {
                        MikudTonalCard(cornerRadius = 14.dp) {
                            Text(
                                text = context.getString(R.string.ui_dash_active_account_protected_and_hidden),
                                color = mk.accText,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(12.dp),
                            )
                        }
                    } else {
                        OutlinedTextField(
                            value = frpAccountsText,
                            onValueChange = { frpAccountsText = it },
                            label = { Text(context.getString(R.string.ui_dash_custom_google_ids_21_digits)) },
                            placeholder = { Text(context.getString(R.string.ui_dash_e_g_id_1_id)) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            colors = mikudTextFieldColors(),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Text(
                            text = context.getString(R.string.ui_dash_frp_how_to_get_id),
                            color = mk.muted,
                            fontSize = 11.sp,
                            lineHeight = 15.sp,
                        )
                    }

                    Button(
                        onClick = {
                            val accountsList = if (useDefaultFrp) emptyList() else frpAccountsText.split(",")
                                .map { it.trim() }
                                .filter { it.length == 21 && it.all { c -> c.isDigit() } }
                            if (!useDefaultFrp && accountsList.isEmpty()) {
                                Toast.makeText(
                                    context,
                                    context.getString(R.string.ui_dash_enter_at_least_one_valid),
                                    Toast.LENGTH_LONG,
                                ).show()
                            } else {
                                val ok = policyManager.setFrpPolicy(accountsList, useDefaultFrp, frpEnabled)
                                Toast.makeText(
                                    context,
                                    context.getString(
                                        if (ok) R.string.ui_dash_frp_settings_saved
                                        else R.string.ui_dash_error_saving_the_frp_settings
                                    ),
                                    if (ok) Toast.LENGTH_SHORT else Toast.LENGTH_LONG,
                                ).show()
                            }
                        },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = mk.acc, contentColor = mk.onAcc),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(context.getString(R.string.ui_dash_save_frp_settings), fontWeight = FontWeight.Bold)
                    }

                    Text(
                        text = context.getString(R.string.ui_dash_note_google_requires_the_account),
                        color = mk.muted,
                        fontSize = 11.sp,
                        lineHeight = 15.sp,
                    )
                }
            }
        }

        // 6. Security & Release
        item(key = "sys_security_release") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                MikudSectionHeader(title = stringResource(R.string.ui_sys_security_release))
                MikudCard(cornerRadius = 24.dp) {
                    MikudNavRow(
                        title = context.getString(R.string.ui_dash_change_admin_pin),
                        subtitle = context.getString(R.string.ui_dash_the_new_pin_must_have),
                        icon = Icons.Rounded.Lock,
                        iconTint = Color(0xFF0284C7),
                        onClick = { showChangePinDialog = true },
                    )
                    if (SosRelease.isConfigured()) {
                        HorizontalDivider(color = mk.line.copy(alpha = 0.7f), thickness = 0.6.dp)
                        MikudNavRow(
                            title = stringResource(R.string.ui_sys_sos_open),
                            icon = Icons.Rounded.Support,
                            iconTint = mk.danger,
                            titleColor = mk.danger,
                            onClick = {
                                DashboardActivity.isLaunchingInternalFlow = true
                                context.startActivity(Intent(context, EmergencyActivity::class.java))
                            },
                        )
                    }
                }
            }
        }

        // 7. Suspend Mikud (explicit caution card)
        item(key = "sys_suspend") {
            MikudCard(
                containerColor = if (isSuspendedNow || timedSuspendActive) mk.dangerSoft else mk.surface,
                cornerRadius = 24.dp,
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        MikudIconBadge(
                            icon = Icons.Rounded.PauseCircle,
                            tint = if (isSuspendedNow || timedSuspendActive) mk.danger else mk.warn,
                            containerColor = if (isSuspendedNow || timedSuspendActive) {
                                mk.surface.copy(alpha = if (mk.isDark) 0.2f else 0.7f)
                            } else {
                                mk.warnSoft
                            },
                            size = 40.dp,
                            cornerRadius = 14.dp,
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = context.getString(
                                    if (isSuspendedNow || timedSuspendActive) R.string.ui_dash_mikud_suspended
                                    else R.string.ui_dash_suspend_mikud
                                ),
                                color = if (isSuspendedNow || timedSuspendActive) mk.dangerText else mk.ink,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                            )
                            if (isSuspendedNow && suspendedSince > 0L) {
                                Text(
                                    text = context.getString(
                                        R.string.ui_dash_suspended_since,
                                        SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault())
                                            .format(Date(suspendedSince)),
                                    ),
                                    color = mk.dangerText.copy(alpha = 0.85f),
                                    fontSize = 11.5.sp,
                                )
                            }
                        }
                    }

                    Text(
                        text = context.getString(
                            if (isSuspendedNow || timedSuspendActive) R.string.ui_dash_all_restrictions_are_lifted_and
                            else R.string.ui_dash_temporarily_lifts_all_restrictions_and
                        ),
                        color = if (isSuspendedNow || timedSuspendActive) mk.dangerText else mk.muted,
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                    )

                    androidx.compose.runtime.key(suspendSwitchSyncKey) {
                        MikudSwitchRow(
                            label = context.getString(
                                if (suspendBusy) R.string.ui_dash_suspension_on_applying
                                else R.string.ui_dash_suspension_on
                            ),
                            isChecked = isSuspendedNow,
                            enabled = !suspendBusy,
                            onCheckedChange = { wantSuspend ->
                                if (suspendBusy) {
                                    false
                                } else if (wantSuspend) {
                                    pendingSuspendConfirm = true
                                    false
                                } else {
                                    suspendBusy = true
                                    scope.launch {
                                        val ok = try {
                                            withContext(Dispatchers.IO + NonCancellable) {
                                                if (TempSuspendManager.isActive(context.applicationContext)) {
                                                    TempSuspendManager.cancel(context.applicationContext)
                                                    true
                                                } else {
                                                    policyManager.setMikudSuspended(false)
                                                }
                                            }
                                        } finally {
                                            suspendBusy = false
                                        }
                                        WatermarkService.refresh(context.applicationContext)
                                        Toast.makeText(
                                            context,
                                            context.getString(
                                                if (ok) R.string.ui_dash_suspension_turned_off_restrictions_restored
                                                else R.string.ui_dash_could_not_turn_the_suspension
                                            ),
                                            Toast.LENGTH_LONG,
                                        ).show()
                                        suspendSwitchSyncKey++
                                        refreshKey++
                                    }
                                    true
                                }
                            },
                        )
                    }

                    HorizontalDivider(color = mk.line.copy(alpha = 0.7f), thickness = 0.6.dp)

                    // Timed Mikud Suspend section
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Timer,
                            contentDescription = null,
                            tint = if (timedSuspendActive) mk.danger else mk.warn,
                            modifier = Modifier.size(18.dp),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = context.getString(R.string.suspend_timed_title),
                                color = if (timedSuspendActive) mk.dangerText else mk.ink,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = context.getString(R.string.suspend_timed_sub),
                                color = if (timedSuspendActive) mk.dangerText.copy(alpha = 0.85f) else mk.muted,
                                fontSize = 11.5.sp,
                                lineHeight = 15.sp,
                            )
                        }
                        MikudHelpIconButton(
                            title = context.getString(R.string.suspend_timed_help_title),
                            message = context.getString(R.string.suspend_timed_help_body),
                        )
                    }

                    if (timedSuspendActive) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            MikudStatusPill(
                                text = context.getString(
                                    R.string.suspend_timed_active_badge,
                                    timedRemainingMin.coerceAtLeast(1),
                                ),
                                containerColor = mk.surface.copy(alpha = if (mk.isDark) 0.25f else 0.78f),
                                contentColor = mk.dangerText,
                            )
                            Button(
                                enabled = !suspendBusy,
                                onClick = {
                                    suspendBusy = true
                                    scope.launch {
                                        try {
                                            withContext(Dispatchers.IO + NonCancellable) {
                                                TempSuspendManager.cancel(context.applicationContext)
                                            }
                                            WatermarkService.refresh(context.applicationContext)
                                            Toast.makeText(
                                                context,
                                                context.getString(R.string.suspend_timed_ended_toast),
                                                Toast.LENGTH_LONG,
                                            ).show()
                                        } finally {
                                            suspendBusy = false
                                        }
                                        suspendSwitchSyncKey++
                                        refreshKey++
                                    }
                                },
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = mk.danger,
                                    contentColor = if (mk.isDark) mk.onAcc else Color.White,
                                ),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = context.getString(R.string.suspend_timed_resume_now),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    } else if (!isSuspendedNow) {
                        val hoursShort = context.getString(R.string.suspend_timed_hours_short)
                        val minsShort = context.getString(R.string.suspend_timed_mins_short)
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            TempSuspendManager.DURATION_PRESETS_MIN.forEach { presetMin ->
                                val label = if (presetMin >= 60 && presetMin % 60 == 0) {
                                    "${presetMin / 60}$hoursShort"
                                } else {
                                    "$presetMin$minsShort"
                                }
                                MikudFilterChip(
                                    label = label,
                                    selected = selectedTimedPresetMin == presetMin && customTimedMinutesInput.isBlank(),
                                    onClick = {
                                        selectedTimedPresetMin = presetMin
                                        customTimedMinutesInput = ""
                                    },
                                )
                            }
                        }
                        val effectiveMinutes = customTimedMinutesInput.toIntOrNull() ?: selectedTimedPresetMin
                        val validMinutes = effectiveMinutes != null &&
                            effectiveMinutes in TempSuspendManager.MIN_DURATION_MIN..TempSuspendManager.MAX_DURATION_MIN
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedTextField(
                                value = customTimedMinutesInput,
                                onValueChange = { raw ->
                                    if (raw.length <= 5 && raw.all { it.isDigit() }) {
                                        customTimedMinutesInput = raw
                                    }
                                },
                                placeholder = {
                                    Text(
                                        text = context.getString(R.string.suspend_timed_custom_hint),
                                        fontSize = 12.sp,
                                    )
                                },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                shape = RoundedCornerShape(14.dp),
                                colors = mikudTextFieldColors(),
                                modifier = Modifier.weight(1f),
                            )
                            Button(
                                enabled = !suspendBusy && validMinutes,
                                onClick = {
                                    val mins = effectiveMinutes ?: return@Button
                                    suspendBusy = true
                                    scope.launch {
                                        val deadline = try {
                                            withContext(Dispatchers.IO + NonCancellable) {
                                                TempSuspendManager.start(context.applicationContext, mins)
                                            }
                                        } finally {
                                            suspendBusy = false
                                        }
                                        if (deadline > 0L) {
                                            WatermarkService.refresh(context.applicationContext)
                                            customTimedMinutesInput = ""
                                            Toast.makeText(
                                                context,
                                                context.getString(R.string.suspend_timed_started_toast, mins),
                                                Toast.LENGTH_LONG,
                                            ).show()
                                            suspendSwitchSyncKey++
                                            refreshKey++
                                        }
                                    }
                                },
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = mk.warn,
                                    contentColor = if (mk.isDark) mk.onAcc else Color.White,
                                ),
                            ) {
                                Text(
                                    text = context.getString(R.string.suspend_timed_start_btn),
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }
                }
            }
        }

        // 8. Uninstall / permission control (danger zone)
        item(key = "sys_release_zone") {
            MikudCard(cornerRadius = 24.dp) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        MikudIconBadge(
                            icon = Icons.Rounded.DeleteForever,
                            tint = mk.danger,
                            containerColor = mk.dangerSoft,
                            size = 38.dp,
                            cornerRadius = 12.dp,
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = context.getString(R.string.ui_dash_uninstall_permission_control),
                                color = mk.danger,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = context.getString(R.string.ui_dash_warning_these_actions_cannot_be),
                                color = mk.muted,
                                fontSize = 11.5.sp,
                                lineHeight = 15.sp,
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = onTriggerPermissionsReauth,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(
                                text = context.getString(R.string.ui_dash_remove_permissions),
                                color = mk.warn,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                textAlign = TextAlign.Center,
                            )
                        }
                        Button(
                            onClick = onTriggerUninstallReauth,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = mk.danger,
                                contentColor = if (mk.isDark) mk.onAcc else Color.White,
                            ),
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(
                                text = context.getString(R.string.ui_dash_uninstall_app_2),
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
            }
        }

        item(key = "sys_bottom_spacer") {
            Spacer(Modifier.height(12.dp))
        }
    }

    if (showChangePinDialog) {
        var newPin by remember { mutableStateOf("") }
        var confirmPin by remember { mutableStateOf("") }
        var errorMsg by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showChangePinDialog = false },
            containerColor = mk.surface,
            shape = RoundedCornerShape(28.dp),
            title = {
                Text(
                    text = context.getString(R.string.ui_dash_change_admin_pin),
                    color = mk.ink,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = context.getString(R.string.ui_dash_the_new_pin_must_have),
                        color = mk.muted,
                        fontSize = 13.sp,
                    )
                    OutlinedTextField(
                        value = newPin,
                        onValueChange = { if (it.all { c -> c.isDigit() }) newPin = it },
                        label = { Text(context.getString(R.string.ui_dash_new_pin)) },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        colors = mikudTextFieldColors(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = confirmPin,
                        onValueChange = { if (it.all { c -> c.isDigit() }) confirmPin = it },
                        label = { Text(context.getString(R.string.ui_dash_confirm_pin)) },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        colors = mikudTextFieldColors(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (errorMsg.isNotEmpty()) {
                        Text(errorMsg, color = mk.danger, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        when {
                            newPin.length < 4 || newPin.length > 16 ->
                                errorMsg = context.getString(R.string.ui_dash_the_pin_must_have_4)
                            PinManager.isTrivialPin(newPin) ->
                                errorMsg = context.getString(R.string.ui_dash_pin_too_weak_avoid_sequences)
                            newPin != confirmPin ->
                                errorMsg = context.getString(R.string.ui_dash_the_pins_do_not_match)
                            else -> {
                                try {
                                    PinManager.saveAdminPin(context, newPin)
                                    Toast.makeText(
                                        context,
                                        context.getString(R.string.ui_dash_admin_pin_changed_successfully),
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                    showChangePinDialog = false
                                } catch (e: Exception) {
                                    errorMsg = context.getString(R.string.ui_dash_pin_save_error, e.message ?: "")
                                }
                            }
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = mk.acc, contentColor = mk.onAcc),
                ) {
                    Text(context.getString(R.string.ui_dash_save), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showChangePinDialog = false }) {
                    Text(context.getString(R.string.ui_dash_cancel), color = mk.muted)
                }
            },
        )
    }

    if (pendingSuspendConfirm) {
        AlertDialog(
            onDismissRequest = { pendingSuspendConfirm = false },
            containerColor = mk.surface,
            shape = RoundedCornerShape(28.dp),
            title = {
                Text(
                    text = context.getString(R.string.ui_dash_suspend_mikud_2),
                    color = mk.ink,
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                Text(
                    text = context.getString(R.string.ui_dash_all_restrictions_will_be_lifted) +
                        context.getString(R.string.ui_dash_while_the_suspension_lasts_the),
                    color = mk.muted,
                    fontSize = 13.sp,
                )
            },
            confirmButton = {
                Button(
                    enabled = !suspendBusy,
                    onClick = {
                        pendingSuspendConfirm = false
                        suspendBusy = true
                        scope.launch {
                            val ok = try {
                                withContext(Dispatchers.IO + NonCancellable) {
                                    policyManager.setMikudSuspended(true)
                                }
                            } finally {
                                suspendBusy = false
                            }
                            Toast.makeText(
                                context,
                                context.getString(
                                    if (ok) R.string.ui_dash_mikud_suspended_the_device_has
                                    else R.string.ui_dash_could_not_suspend_mikud
                                ),
                                Toast.LENGTH_LONG,
                            ).show()
                            suspendSwitchSyncKey++
                            refreshKey++
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = mk.danger,
                        contentColor = if (mk.isDark) mk.onAcc else Color.White,
                    ),
                ) {
                    Text(context.getString(R.string.ui_dash_yes_suspend), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingSuspendConfirm = false }) {
                    Text(context.getString(R.string.ui_dash_cancel), color = mk.muted)
                }
            },
        )
    }

    if (showMultimediaDialog) {
        MultimediaProvisioningDialog(
            onDismiss = { showMultimediaDialog = false },
            onActivated = {
                showMultimediaDialog = false
                refreshKey++
                Toast.makeText(
                    context,
                    context.getString(R.string.ui_dash_device_owner_enabled_successfully),
                    Toast.LENGTH_LONG,
                ).show()
            },
        )
    }
}

@Composable
private fun ServiceStatusRow(label: String, value: String, ok: Boolean) {
    val mk = mikudColors()
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(label, color = mk.muted, fontSize = 11.5.sp)
            Text(value, color = mk.ink, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
        }
        MikudStatusPill(
            text = if (ok) "OK" else "!",
            containerColor = if (ok) mk.okSoft else mk.warnSoft,
            contentColor = if (ok) mk.okText else mk.warn,
        )
    }
}

@Composable
private fun CornerPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val mk = mikudColors()
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = if (selected) mk.accSoft else mk.surfaceSub,
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                color = if (selected) mk.accText else mk.muted,
                fontSize = 12.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            )
        }
    }
}
