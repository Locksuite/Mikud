package org.mikud.app.ui.dashboard

import android.app.admin.DevicePolicyManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.GppMaybe
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.PauseCircle
import androidx.compose.material.icons.rounded.Policy
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.mikud.app.R
import org.mikud.app.mdm.EnrollmentProfiles
import org.mikud.app.mdm.GracePeriodManager
import org.mikud.app.mdm.PlayStoreCatalog
import org.mikud.app.mdm.PolicyManager
import org.mikud.app.mdm.ProfileNotifier
import org.mikud.app.mdm.TempInstallWindowClock
import org.mikud.app.mdm.TempInstallWindowManager
import org.mikud.app.mdm.TempSuspendManager
import org.mikud.app.mdm.WatermarkConfig
import org.mikud.app.service.MikudVpnService
import org.mikud.app.service.WatermarkService
import org.mikud.app.ui.provisioning.MultimediaProvisioningDialog
import org.mikud.app.ui.theme.MikudCard
import org.mikud.app.ui.theme.MikudIconBadge
import org.mikud.app.ui.theme.MikudSectionHeader
import org.mikud.app.ui.theme.MikudStatusPill
import org.mikud.app.ui.theme.MikudTonalCard
import org.mikud.app.ui.theme.mikudColors
import org.mikud.app.util.AccessibilityEnforcer
import org.mikud.app.util.PlayStoreSurgicalManager
import org.mikud.app.util.PrefsHelper

private data class HealthAlert(
    val color: Color,
    val softColor: Color,
    val title: String,
    val detail: String,
    val targetDest: DashboardDest,
    val targetSubTab: Int? = null,
)

@Composable
fun HomeTabContent(
    context: Context,
    whitelistModeEnabled: Boolean,
    onNavigate: (DashboardDest, Int?) -> Unit,
    onOpenInternetApps: () -> Unit = { onNavigate(DashboardDest.APPS, 1) },
) {
    val policyManager = remember { PolicyManager(context) }
    val prefs = remember { PrefsHelper.getMdmPrefs(context) }
    val scope = rememberCoroutineScope()
    var refreshKey by remember { mutableIntStateOf(0) }
    var showMultimediaDialog by remember { mutableStateOf(false) }

    val mk = mikudColors()

    val isDeviceOwner = remember(refreshKey) {
        try {
            val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
            dpm.isDeviceOwnerApp(context.packageName)
        } catch (_: Throwable) {
            false
        }
    }
    val suspended = remember(refreshKey) {
        try { policyManager.isMikudSuspended() } catch (_: Throwable) { false }
    }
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
    LaunchedEffect(timedSuspendActive) {
        while (timedSuspendActive) {
            delay(15_000L)
            val stillActive = try { TempSuspendManager.isActive(context) } catch (_: Throwable) { false }
            if (!stillActive) {
                refreshKey++
                break
            }
            timedRemainingMin = try { TempSuspendManager.remainingMinutesCeil(context) } catch (_: Throwable) { 0 }
        }
    }
    val networkMode = remember(refreshKey) {
        try { policyManager.getNetworkMode() } catch (_: Throwable) { EnrollmentProfiles.NetworkMode.OPEN }
    }
    val allowedInternetCount = remember(refreshKey, networkMode) {
        if (networkMode == EnrollmentProfiles.NetworkMode.ALLOWLIST) {
            try { policyManager.getInternetAllowedApps().size } catch (_: Throwable) { 0 }
        } else {
            0
        }
    }
    val accessibilityOk = remember(refreshKey) {
        try { AccessibilityEnforcer.isServiceRunning(context) } catch (_: Throwable) { true }
    }
    val tunnelHealth = remember(refreshKey) {
        try { MikudVpnService.tunnelHealth(context) } catch (_: Throwable) { MikudVpnService.HEALTH_UNKNOWN }
    }
    val simulatingWhitelist = remember(refreshKey, whitelistModeEnabled) {
        try { policyManager.isWhitelistSimulation() } catch (_: Throwable) { false }
    }
    val graceActive = remember(refreshKey) {
        try { GracePeriodManager.isActive(context) } catch (_: Throwable) { false }
    }
    val graceRemainingMs = remember(refreshKey) {
        try { GracePeriodManager.remainingMs(context) } catch (_: Throwable) { 0L }
    }
    val appliedProfileId = remember(refreshKey) {
        try { EnrollmentProfiles.canonicalId(policyManager.getAppliedMasterProfileId()) } catch (_: Throwable) { null }
    }
    val deviceName = remember(refreshKey) { prefs.getString("device_name", "") ?: "" }
    val tempInstallStatus = remember(refreshKey) {
        try { TempInstallWindowManager.statusForSync(context) } catch (_: Throwable) { null }
    }

    val vpnHealthy = tunnelHealth != MikudVpnService.HEALTH_OFF &&
        tunnelHealth != MikudVpnService.HEALTH_NO_CAPTURE &&
        tunnelHealth != MikudVpnService.HEALTH_NO_UPSTREAM

    val alerts = buildList {
        if (suspended) {
            add(
                HealthAlert(
                    color = mk.danger,
                    softColor = mk.dangerSoft,
                    title = context.getString(R.string.ui_dash_mikud_is_suspended),
                    detail = context.getString(R.string.ui_dash_no_protection_is_active_the),
                    targetDest = DashboardDest.SYSTEM,
                )
            )
        }
        if (!accessibilityOk) {
            add(
                HealthAlert(
                    color = mk.danger,
                    softColor = mk.dangerSoft,
                    title = context.getString(R.string.ui_dash_the_visual_filter_is_down),
                    detail = context.getString(R.string.ui_dash_the_accessibility_service_is_not),
                    targetDest = DashboardDest.SYSTEM,
                )
            )
        }
        if (tunnelHealth == MikudVpnService.HEALTH_OFF) {
            add(
                HealthAlert(
                    color = mk.danger,
                    softColor = mk.dangerSoft,
                    title = context.getString(R.string.ui_dash_the_dns_tunnel_is_off),
                    detail = context.getString(R.string.ui_dash_no_domain_is_being_filtered),
                    targetDest = DashboardDest.SYSTEM,
                )
            )
        } else if (tunnelHealth == MikudVpnService.HEALTH_NO_CAPTURE ||
            tunnelHealth == MikudVpnService.HEALTH_NO_UPSTREAM
        ) {
            add(
                HealthAlert(
                    color = mk.warn,
                    softColor = mk.warnSoft,
                    title = context.getString(R.string.ui_dash_tunnel_reports, tunnelHealth),
                    detail = context.getString(R.string.ui_dash_domain_filtering_may_not_be),
                    targetDest = DashboardDest.SYSTEM,
                )
            )
        }
        if (whitelistModeEnabled && simulatingWhitelist) {
            add(
                HealthAlert(
                    color = mk.warn,
                    softColor = mk.warnSoft,
                    title = context.getString(R.string.ui_dash_the_whitelist_is_in_simulation),
                    detail = context.getString(R.string.ui_dash_it_records_what_would_be),
                    targetDest = DashboardDest.FILTERS,
                    targetSubTab = 1,
                )
            )
        }
    }

    val allGood = isDeviceOwner && !suspended && accessibilityOk && vpnHealthy
    val activeProfileTitle = when {
        graceActive -> EnrollmentProfiles.byId(EnrollmentProfiles.PROFILE_GRACE)?.label
            ?: stringResource(R.string.ui_home_no_profile)
        appliedProfileId != null -> EnrollmentProfiles.byId(appliedProfileId)?.label
            ?: stringResource(R.string.ui_home_no_profile)
        else -> stringResource(R.string.ui_home_no_profile)
    }
    val storeModeNow = remember(refreshKey) {
        try { org.mikud.app.mdm.PlayStoreManager.mode(context) } catch (_: Throwable) { PlayStoreCatalog.MODE_CLOSED }
    }
    val storeModeLabel = when (storeModeNow) {
        PlayStoreCatalog.MODE_KOSHER -> stringResource(R.string.store_mode_kosher_short)
        PlayStoreCatalog.MODE_KOSHER_NIVUT -> stringResource(R.string.store_mode_kosher_nivut)
        PlayStoreCatalog.MODE_KOSHER_MUSIC -> stringResource(R.string.store_mode_kosher_music)
        PlayStoreCatalog.MODE_KOSHER_NIVUT_MUSIC -> stringResource(R.string.store_mode_kosher_nivut_music)
        PlayStoreCatalog.MODE_COMPLETE_NO_WA -> stringResource(R.string.store_mode_complete_no_wa)
        PlayStoreCatalog.MODE_COMPLETE -> stringResource(R.string.store_mode_complete)
        PlayStoreCatalog.MODE_CUSTOM -> stringResource(R.string.store_mode_custom_short)
        else -> stringResource(R.string.store_mode_closed_short)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // 1. Hero Protection Card
        item(key = "home_hero") {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(28.dp),
                color = mk.surface,
                shadowElevation = if (mk.isDark) 0.dp else 1.dp,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(mk.heroBrush)
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        MikudIconBadge(
                            icon = if (allGood) Icons.Rounded.VerifiedUser else Icons.Rounded.GppMaybe,
                            tint = when {
                                suspended || !accessibilityOk -> mk.danger
                                !isDeviceOwner || !vpnHealthy -> mk.warn
                                else -> mk.acc
                            },
                            containerColor = when {
                                suspended || !accessibilityOk -> mk.dangerSoft
                                !isDeviceOwner || !vpnHealthy -> mk.warnSoft
                                else -> mk.surface.copy(alpha = if (mk.isDark) 0.25f else 0.72f)
                            },
                            size = 52.dp,
                            iconSize = 28.dp,
                            cornerRadius = 18.dp,
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = when {
                                    suspended -> stringResource(R.string.ui_dash_mikud_is_suspended)
                                    allGood -> stringResource(R.string.ui_home_protected)
                                    else -> stringResource(R.string.ui_home_attention)
                                },
                                color = mk.heroInk,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = if (deviceName.isNotBlank()) deviceName else stringResource(R.string.ui_dash_this_phone),
                                color = mk.heroSub,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        MikudStatusPill(
                            text = when {
                                suspended -> stringResource(R.string.ui_dash_off)
                                allGood -> stringResource(R.string.ui_dash_active)
                                else -> stringResource(R.string.ui_dash_pending)
                            },
                            containerColor = when {
                                suspended -> mk.dangerSoft
                                allGood -> mk.okSoft
                                else -> mk.warnSoft
                            },
                            contentColor = when {
                                suspended -> mk.dangerText
                                allGood -> mk.okText
                                else -> mk.warn
                            },
                        )
                    }

                    HorizontalDivider(color = mk.heroInk.copy(alpha = 0.12f))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.ui_home_active_profile),
                                color = mk.heroSub,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = activeProfileTitle,
                                color = mk.heroInk,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(Modifier.height(4.dp))
                            MikudStatusPill(
                                text = stringResource(R.string.ui_home_store_mode_fmt, storeModeLabel),
                                containerColor = mk.surface.copy(alpha = if (mk.isDark) 0.25f else 0.72f),
                                contentColor = mk.heroInk,
                            )
                        }
                        Button(
                            onClick = { onNavigate(DashboardDest.FILTERS, 0) },
                            shape = RoundedCornerShape(999.dp),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = mk.acc,
                                contentColor = mk.onAcc,
                            ),
                        ) {
                            Text(
                                text = stringResource(R.string.ui_home_change_profile),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                }
            }
        }

        // 1b. Timed Suspend Countdown Banner (only when active)
        if (timedSuspendActive) {
            item(key = "home_timed_suspend") {
                MikudTonalCard(containerColor = mk.dangerSoft, cornerRadius = 22.dp) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        MikudIconBadge(
                            icon = Icons.Rounded.PauseCircle,
                            tint = mk.danger,
                            containerColor = mk.surface.copy(alpha = if (mk.isDark) 0.2f else 0.7f),
                            size = 40.dp,
                            cornerRadius = 14.dp,
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.suspend_timed_active_badge, timedRemainingMin.coerceAtLeast(1)),
                                color = mk.dangerText,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                            )
                            Text(
                                text = stringResource(R.string.suspend_timed_sub),
                                color = mk.ink,
                                fontSize = 12.sp,
                                lineHeight = 16.sp,
                            )
                        }
                        TextButton(
                            onClick = {
                                scope.launch {
                                    withContext(Dispatchers.IO + NonCancellable) {
                                        TempSuspendManager.cancel(context.applicationContext)
                                    }
                                    WatermarkService.refresh(context.applicationContext)
                                    Toast.makeText(
                                        context,
                                        context.getString(R.string.suspend_timed_ended_toast),
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                    refreshKey++
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.suspend_timed_resume_now),
                                color = mk.danger,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }

        // 2. Grace Period Banner (only when active)
        if (graceActive) {
            item(key = "home_grace") {
                MikudTonalCard(containerColor = mk.warnSoft, cornerRadius = 22.dp) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        MikudIconBadge(
                            icon = Icons.Rounded.Schedule,
                            tint = mk.warn,
                            containerColor = mk.surface.copy(alpha = if (mk.isDark) 0.2f else 0.7f),
                            size = 40.dp,
                            cornerRadius = 14.dp,
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.ui_dash_setup_period_is_active),
                                color = mk.warn,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                            )
                            Text(
                                text = stringResource(
                                    R.string.grace_active,
                                    ProfileNotifier.formatRemaining(graceRemainingMs),
                                ),
                                color = mk.ink,
                                fontSize = 12.sp,
                                lineHeight = 16.sp,
                            )
                        }
                    }
                }
            }
        }

        // 3. Not Device Owner Warning (only when not DO)
        if (!isDeviceOwner) {
            item(key = "home_no_do") {
                MikudTonalCard(containerColor = mk.dangerSoft, cornerRadius = 22.dp) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Warning,
                                contentDescription = null,
                                tint = mk.danger,
                            )
                            Text(
                                text = stringResource(R.string.ui_dash_warning_the_app_is_not),
                                color = mk.dangerText,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        Button(
                            onClick = { showMultimediaDialog = true },
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = mk.acc,
                                contentColor = mk.onAcc,
                            ),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(Icons.Rounded.Build, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.ui_dash_enable_device_owner_without_a),
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                            )
                        }
                    }
                }
            }
        }

        // 4. Active Alerts (only shown when something needs attention)
        if (alerts.isNotEmpty()) {
            item(key = "home_alerts") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    MikudSectionHeader(
                        title = stringResource(R.string.ui_dash_status),
                        trailing = {
                            TextButton(
                                onClick = { refreshKey++ },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            ) {
                                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp), tint = mk.acc)
                                Spacer(Modifier.width(4.dp))
                                Text(stringResource(R.string.ui_dash_check_again), fontSize = 12.sp, color = mk.acc)
                            }
                        },
                    )
                    MikudCard(cornerRadius = 22.dp) {
                        alerts.forEachIndexed { idx, alert ->
                            if (idx > 0) HorizontalDivider(color = mk.line, thickness = 0.8.dp)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onNavigate(alert.targetDest, alert.targetSubTab) }
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                MikudIconBadge(
                                    icon = Icons.Rounded.Warning,
                                    tint = alert.color,
                                    containerColor = alert.softColor,
                                    size = 36.dp,
                                    iconSize = 18.dp,
                                    cornerRadius = 12.dp,
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = alert.title,
                                        color = mk.ink,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    Text(
                                        text = alert.detail,
                                        color = mk.muted,
                                        fontSize = 12.sp,
                                        lineHeight = 16.sp,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 5. The 3 Protection Layers
        item(key = "home_layers") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                MikudSectionHeader(
                    title = stringResource(R.string.ui_home_layers_title),
                    trailing = {
                        if (alerts.isEmpty()) {
                            TextButton(
                                onClick = { refreshKey++ },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            ) {
                                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp), tint = mk.acc)
                                Spacer(Modifier.width(4.dp))
                                Text(stringResource(R.string.ui_dash_check_again), fontSize = 12.sp, color = mk.acc)
                            }
                        }
                    },
                )
                MikudCard(cornerRadius = 24.dp) {
                    LayerStatusRow(
                        title = stringResource(R.string.ui_home_layer_os),
                        subtitle = stringResource(R.string.ui_home_layer_os_sub),
                        icon = Icons.Rounded.Memory,
                        iconTint = Color(0xFF4F46E5),
                        ok = isDeviceOwner && !suspended,
                        onClick = { onNavigate(DashboardDest.SYSTEM, null) },
                    )
                    HorizontalDivider(color = mk.line, thickness = 0.8.dp)
                    LayerStatusRow(
                        title = stringResource(R.string.ui_home_layer_vpn),
                        subtitle = stringResource(R.string.ui_home_layer_vpn_sub),
                        icon = Icons.Rounded.Shield,
                        iconTint = Color(0xFF0284C7),
                        ok = vpnHealthy && !suspended,
                        onClick = { onNavigate(DashboardDest.SYSTEM, null) },
                    )
                    HorizontalDivider(color = mk.line, thickness = 0.8.dp)
                    LayerStatusRow(
                        title = stringResource(R.string.ui_home_layer_visual),
                        subtitle = stringResource(R.string.ui_home_layer_visual_sub),
                        icon = Icons.Rounded.Visibility,
                        iconTint = Color(0xFF059669),
                        ok = accessibilityOk && !suspended,
                        onClick = { onNavigate(DashboardDest.SYSTEM, null) },
                    )
                }
            }
        }

        // 6. Quick Actions 2x2 Grid (100% real features)
        item(key = "home_quick_actions") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                MikudSectionHeader(title = stringResource(R.string.ui_home_quick_actions))
                val tempActive = tempInstallStatus?.active == true
                val tempBadge = if (tempInstallStatus != null && tempInstallStatus.active) {
                    TempInstallWindowClock.formatRemaining(tempInstallStatus.remainingMs)
                } else {
                    stringResource(R.string.ui_dash_off)
                }
                val wlBadge = when {
                    whitelistModeEnabled && simulatingWhitelist -> stringResource(R.string.ui_dash_pending)
                    whitelistModeEnabled -> stringResource(R.string.ui_dash_on)
                    else -> stringResource(R.string.ui_dash_off)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    QuickActionTile(
                        title = stringResource(R.string.store_app_label),
                        status = storeModeLabel,
                        icon = Icons.Rounded.ShoppingBag,
                        iconTint = Color(0xFF0284C7),
                        highlighted = storeModeNow != PlayStoreCatalog.MODE_CLOSED,
                        onClick = {
                            DashboardActivity.isLaunchingInternalFlow = true
                            context.startActivity(
                                android.content.Intent(context, org.mikud.app.ui.store.MikudStoreActivity::class.java)
                            )
                        },
                        modifier = Modifier.weight(1f),
                    )
                    QuickActionTile(
                        title = stringResource(R.string.ui_dash_apps_sub_blocks),
                        status = stringResource(R.string.ab_quick_status),
                        icon = Icons.Rounded.Shield,
                        iconTint = Color(0xFF0F766E),
                        highlighted = false,
                        onClick = { onNavigate(DashboardDest.APPS, 0) },
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    QuickActionTile(
                        title = stringResource(R.string.ui_dash_allow_installing_apps_temporary),
                        status = tempBadge,
                        icon = Icons.Rounded.Timer,
                        iconTint = Color(0xFFD97706),
                        highlighted = tempActive,
                        onClick = { onNavigate(DashboardDest.APPS, 1) },
                        modifier = Modifier.weight(1f),
                    )
                    if (networkMode == EnrollmentProfiles.NetworkMode.ALLOWLIST) {
                        val internetStatus = if (allowedInternetCount > 0) {
                            "$allowedInternetCount · ${stringResource(R.string.ui_dash_active)}"
                        } else {
                            stringResource(R.string.ui_dash_off)
                        }
                        QuickActionTile(
                            title = stringResource(R.string.home_quick_internet_apps),
                            status = internetStatus,
                            icon = Icons.Rounded.Wifi,
                            iconTint = Color(0xFF7C3AED),
                            highlighted = allowedInternetCount > 0,
                            onClick = onOpenInternetApps,
                            modifier = Modifier.weight(1f),
                        )
                    } else {
                        QuickActionTile(
                            title = stringResource(R.string.ui_dash_whitelist),
                            status = wlBadge,
                            icon = Icons.Rounded.Policy,
                            iconTint = Color(0xFF7C3AED),
                            highlighted = whitelistModeEnabled,
                            onClick = { onNavigate(DashboardDest.FILTERS, 1) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }

        item(key = "home_bottom_spacer") {
            Spacer(Modifier.height(12.dp))
        }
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
private fun LayerStatusRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    iconTint: Color,
    ok: Boolean,
    onClick: () -> Unit,
) {
    val mk = mikudColors()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        MikudIconBadge(
            icon = icon,
            tint = iconTint,
            containerColor = iconTint.copy(alpha = 0.14f),
            size = 40.dp,
            iconSize = 20.dp,
            cornerRadius = 14.dp,
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = mk.ink,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                color = mk.muted,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        MikudStatusPill(
            text = stringResource(if (ok) R.string.ui_dash_active else R.string.ui_dash_inactive),
            containerColor = if (ok) mk.okSoft else mk.dangerSoft,
            contentColor = if (ok) mk.okText else mk.dangerText,
            icon = if (ok) Icons.Rounded.CheckCircle else Icons.Rounded.Warning,
        )
    }
}

@Composable
private fun QuickActionTile(
    title: String,
    status: String,
    icon: ImageVector,
    iconTint: Color,
    highlighted: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val mk = mikudColors()
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(22.dp),
        color = if (highlighted) mk.accSoft else mk.surface,
        shadowElevation = if (!mk.isDark && !highlighted) 1.dp else 0.dp,
        onClick = onClick,
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            MikudIconBadge(
                icon = icon,
                tint = iconTint,
                containerColor = iconTint.copy(alpha = 0.14f),
                size = 38.dp,
                iconSize = 20.dp,
                cornerRadius = 12.dp,
            )
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    color = if (highlighted) mk.accText else mk.ink,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    lineHeight = 16.sp,
                )
                Text(
                    text = status,
                    color = if (highlighted) mk.acc else mk.muted,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
