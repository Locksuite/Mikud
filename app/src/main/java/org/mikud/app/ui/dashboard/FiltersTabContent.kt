package org.mikud.app.ui.dashboard

import android.content.Context
import android.os.Build
import android.os.SystemClock
import android.os.UserManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Policy
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.mikud.app.MikudApplication
import org.mikud.app.R
import org.mikud.app.dns.DomainActivitySummary
import org.mikud.app.dns.DomainRuleIo
import org.mikud.app.dns.DomainRuleManager
import org.mikud.app.dns.ParsedDomainRules
import org.mikud.app.dns.RuleType
import org.mikud.app.mdm.EmbeddedBrowserDetector
import org.mikud.app.mdm.EnrollmentProfiles
import org.mikud.app.mdm.PolicyManager
import org.mikud.app.mdm.PolicySpec
import org.mikud.app.mdm.StealthModeManager
import org.mikud.app.ui.ltr
import org.mikud.app.ui.theme.MikudCard
import org.mikud.app.ui.theme.MikudExpandableGroupCard
import org.mikud.app.ui.theme.MikudFilterChip
import org.mikud.app.ui.theme.MikudIconBadge
import org.mikud.app.ui.theme.MikudSearchField
import org.mikud.app.ui.theme.MikudSectionHeader
import org.mikud.app.ui.theme.MikudSegmentedBar
import org.mikud.app.ui.theme.MikudStatusPill
import org.mikud.app.ui.theme.MikudSwitchRow
import org.mikud.app.ui.theme.MikudTonalCard
import org.mikud.app.ui.theme.mikudColors
import org.mikud.app.ui.theme.mikudSwitchColors
import org.mikud.app.ui.theme.mikudTextFieldColors
import org.mikud.app.update.HageziListManager
import java.text.Normalizer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun FiltersTabContent(
    context: Context,
    subTab: Int,
    onSubTabChange: (Int) -> Unit,
    whitelistModeEnabled: Boolean,
    onWhitelistModeChanged: (Boolean) -> Unit,
    onOpenAppBlocks: () -> Unit = {},
    onOpenStoreCustomizer: () -> Unit = {},
) {
    val policyManager = remember { PolicyManager(context) }
    val safeSubTab = if (subTab == 1) 1 else 0

    Column(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
        ) {
            MikudSegmentedBar(
                options = listOf(
                    0 to stringResource(R.string.ui_dash_tab_profiles),
                    1 to stringResource(R.string.ui_dash_tab_policies),
                ),
                selected = safeSubTab,
                onSelect = { onSubTabChange(if (it == 1) 1 else 0) },
            )
        }

        when (safeSubTab) {
            0 -> {
                var profileTick by remember { mutableIntStateOf(0) }
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    item(key = "profiles_only_${profileTick}") {
                        MasterProfilesCard(
                            policyManager = policyManager,
                            onApplied = { profileTick++ },
                            onOpenStoreCustomizer = onOpenStoreCustomizer,
                        )
                    }
                    item { Spacer(Modifier.height(16.dp)) }
                }
            }
            else -> PoliciesTabContent(
                context = context,
                onOpenAppBlocks = onOpenAppBlocks,
                whitelistModeEnabled = whitelistModeEnabled,
                onWhitelistModeChanged = onWhitelistModeChanged,
            )
        }
    }
}

private data class PolicySwitchItem(
    val key: String,
    val label: String,
    val isChecked: Boolean,
    val subtitle: String? = null,
    val enabled: Boolean = true,
    val onCheckedChange: (Boolean) -> Boolean,
)

private data class PolicyCategory(
    val id: String,
    val title: String,
    val icon: ImageVector,
    val iconTint: Color,
    val defaultExpanded: Boolean = false,
    val items: List<PolicySwitchItem>,
)

private fun normalizePolicySearch(text: String): String {
    val nfd = Normalizer.normalize(text, Normalizer.Form.NFD)
    return nfd.replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
        .lowercase(Locale.ROOT)
}

@Composable
fun PoliciesTabContent(
    context: Context,
    onOpenAppBlocks: () -> Unit = {},
    whitelistModeEnabled: Boolean = false,
    onWhitelistModeChanged: (Boolean) -> Unit = {},
) {
    val mk = mikudColors()
    val policyManager = remember { PolicyManager(context) }
    val lifecycleOwner = LocalLifecycleOwner.current
    var refreshKey by remember { mutableIntStateOf(0) }
    var pendingIabEnforceConfirm by remember { mutableStateOf(false) }
    var policySearchQuery by rememberSaveable { mutableStateOf("") }
    var onlyEnabledPolicies by rememberSaveable { mutableStateOf(false) }
    var expandedCategories by rememberSaveable {
        mutableStateOf(listOf("browsing_iab"))
    }
    var hageziExpanded by rememberSaveable { mutableStateOf(false) }
    var showAdvancedDns by rememberSaveable { mutableStateOf(false) }
    var dnsInnerTab by rememberSaveable { mutableIntStateOf(0) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshKey++
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val networkMode = remember(refreshKey) { policyManager.getNetworkMode() }
    val isDnsTrack = networkMode == EnrollmentProfiles.NetworkMode.DNS_FILTER ||
        networkMode == EnrollmentProfiles.NetworkMode.OPEN

    LaunchedEffect(isDnsTrack) {
        if (!isDnsTrack && showAdvancedDns) {
            showAdvancedDns = false
        }
    }

    if (showAdvancedDns && isDnsTrack) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = { showAdvancedDns = false }) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = null,
                        tint = mk.ink,
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.dns_advanced_title),
                        color = mk.ink,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = stringResource(R.string.dns_advanced_sub),
                        color = mk.muted,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MikudFilterChip(
                    label = stringResource(R.string.ui_dash_tab_dns),
                    selected = dnsInnerTab == 0,
                    onClick = { dnsInnerTab = 0 },
                )
                MikudFilterChip(
                    label = stringResource(R.string.ui_dash_tab_whitelist),
                    selected = dnsInnerTab == 1,
                    onClick = { dnsInnerTab = 1 },
                )
            }
            if (dnsInnerTab == 0) {
                DnsActivityTabContent(context = context)
            } else if (whitelistModeEnabled) {
                WhitelistTabContent(
                    context = context,
                    onDisableWhitelist = {
                        policyManager.setWhitelistModeEnabled(false)
                        onWhitelistModeChanged(false)
                    },
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    item {
                        MikudCard(cornerRadius = 24.dp) {
                            Column(
                                modifier = Modifier.padding(20.dp),
                                verticalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    MikudIconBadge(
                                        icon = Icons.Rounded.Policy,
                                        tint = mk.acc,
                                        containerColor = mk.accSoft,
                                        size = 46.dp,
                                        cornerRadius = 16.dp,
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = stringResource(R.string.ui_dash_turn_on_whitelist_mode),
                                            color = mk.ink,
                                            fontSize = 16.sp,
                                            fontWeight = FontWeight.Bold,
                                        )
                                        Text(
                                            text = stringResource(R.string.ui_dash_off_the_phone_works_in),
                                            color = mk.muted,
                                            fontSize = 12.sp,
                                        )
                                    }
                                    Switch(
                                        checked = false,
                                        colors = mikudSwitchColors(),
                                        onCheckedChange = { enabled ->
                                            if (enabled) {
                                                policyManager.setWhitelistModeEnabled(true)
                                                onWhitelistModeChanged(true)
                                            }
                                        },
                                    )
                                }
                                MikudTonalCard(cornerRadius = 16.dp) {
                                    Text(
                                        text = stringResource(R.string.ui_wl_enable_prompt),
                                        color = mk.muted,
                                        fontSize = 12.5.sp,
                                        lineHeight = 18.sp,
                                        modifier = Modifier.padding(14.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        return
    }

    val allCategories = remember(refreshKey) {
        listOf(
            // 1. Embedded browsers & WebView (no Chrome policy/whitelist or Assistant/Gemini switches)
            PolicyCategory(
                id = "browsing_iab",
                title = context.getString(R.string.ui_dash_embedded_browser_detector_iab),
                icon = Icons.Rounded.Shield,
                iconTint = Color(0xFF7C3AED),
                defaultExpanded = true,
                items = listOf(
                    PolicySwitchItem(
                        key = "browsersSuspended",
                        label = context.getString(R.string.ui_dash_disable_web_browsers_chrome_firefox),
                        isChecked = policyManager.areBrowsersSuspended(),
                        onCheckedChange = { policyManager.setBrowsersSuspended(it).also { refreshKey++ } },
                    ),
                    PolicySwitchItem(
                        key = "iabFinderEnabled",
                        label = context.getString(R.string.ui_dash_embedded_browser_detector_iab),
                        isChecked = policyManager.isEmbeddedBrowserFinderEnabled(),
                        onCheckedChange = { policyManager.setEmbeddedBrowserFinder(it).also { refreshKey++ } },
                    ),
                    PolicySwitchItem(
                        key = "iabFinderStrict",
                        label = context.getString(R.string.ui_dash_strict_mode_block_large_webviews),
                        isChecked = policyManager.getEmbeddedBrowserMode() == EmbeddedBrowserDetector.MODE_STRICT,
                        onCheckedChange = { strict ->
                            val m = if (strict) EmbeddedBrowserDetector.MODE_STRICT else EmbeddedBrowserDetector.MODE_STANDARD
                            policyManager.setEmbeddedBrowserMode(m).also { refreshKey++ }
                        },
                    ),
                    PolicySwitchItem(
                        key = "iabFinderEnforce",
                        label = context.getString(R.string.ui_dash_really_block_embedded_browsers_off),
                        isChecked = !policyManager.isEmbeddedBrowserSimulation(),
                        onCheckedChange = { enforce ->
                            if (enforce) {
                                pendingIabEnforceConfirm = true
                                false
                            } else {
                                policyManager.setEmbeddedBrowserSimulation(true).also { refreshKey++ }
                            }
                        },
                    ),
                    PolicySwitchItem(
                        key = "systemWebViewSuspended",
                        label = context.getString(R.string.ui_dash_disable_the_system_webview_global),
                        isChecked = policyManager.isSystemWebViewSuspended(),
                        onCheckedChange = { policyManager.setSystemWebViewSuspended(it).also { refreshKey++ } },
                    ),
                ),
            ),
            // 2. Connectivity (5 switches)
            PolicyCategory(
                id = "connectivity",
                title = context.getString(R.string.ui_settings_connectivity),
                icon = Icons.Rounded.Wifi,
                iconTint = Color(0xFF2563EB),
                items = listOf(
                    PolicySwitchItem(
                        key = "internetBlocked",
                        label = context.getString(R.string.ui_dash_block_all_internet_wi_fi),
                        subtitle = context.getString(R.string.ui_dash_sub_internet),
                        isChecked = policyManager.isInternetBlocked(),
                        onCheckedChange = { policyManager.setInternetBlocked(it).also { refreshKey++ } },
                    ),
                    PolicySwitchItem(
                        key = "bluetoothBlocked",
                        label = context.getString(R.string.ui_dash_block_bluetooth),
                        isChecked = policyManager.isRestrictionEnabled(UserManager.DISALLOW_BLUETOOTH),
                        onCheckedChange = { policyManager.setBluetoothBlocked(it).also { refreshKey++ } },
                    ),
                    PolicySwitchItem(
                        key = "bluetoothSharingBlocked",
                        label = context.getString(R.string.ui_dash_block_bluetooth_file_sharing),
                        isChecked = policyManager.isRestrictionEnabled(UserManager.DISALLOW_BLUETOOTH_SHARING),
                        onCheckedChange = { policyManager.setBluetoothSharingBlocked(it).also { refreshKey++ } },
                    ),
                    PolicySwitchItem(
                        key = "externalMediaBlocked",
                        label = context.getString(R.string.ui_dash_block_external_storage_mounting_usb),
                        isChecked = policyManager.isRestrictionEnabled(UserManager.DISALLOW_MOUNT_PHYSICAL_MEDIA),
                        onCheckedChange = { policyManager.setExternalMediaBlocked(it).also { refreshKey++ } },
                    ),
                    PolicySwitchItem(
                        key = "tetheringBlocked",
                        label = context.getString(R.string.ui_dash_block_hotspot_tethering),
                        isChecked = policyManager.isRestrictionEnabled(UserManager.DISALLOW_CONFIG_TETHERING),
                        onCheckedChange = { policyManager.setTetheringBlocked(it).also { refreshKey++ } },
                    ),
                ),
            ),
            // 3. Hardware & screen control (6 switches)
            PolicyCategory(
                id = "hardware",
                title = context.getString(R.string.ui_dash_hardware_and_screen_control),
                icon = Icons.Rounded.PhoneAndroid,
                iconTint = Color(0xFFD97706),
                items = listOf(
                    PolicySwitchItem(
                        key = "cameraDisabled",
                        label = context.getString(R.string.ui_dash_disable_the_camera),
                        isChecked = policyManager.isCameraDisabled(),
                        onCheckedChange = { policyManager.setCameraDisabled(it).also { refreshKey++ } },
                    ),
                    PolicySwitchItem(
                        key = "screenCaptureBlocked",
                        label = context.getString(R.string.ui_dash_block_screenshots),
                        isChecked = policyManager.isScreenCaptureBlocked(),
                        onCheckedChange = { policyManager.setScreenCaptureBlocked(it).also { refreshKey++ } },
                    ),
                    PolicySwitchItem(
                        key = "dateTimeConfigBlocked",
                        label = context.getString(R.string.ui_dash_block_date_time_change),
                        isChecked = policyManager.isDateTimeConfigBlocked(),
                        onCheckedChange = { policyManager.setDateTimeConfigBlocked(it).also { refreshKey++ } },
                    ),
                    PolicySwitchItem(
                        key = "statusBarDisabled",
                        label = context.getString(R.string.ui_dash_block_the_notification_bar_android),
                        isChecked = policyManager.isStatusBarDisabled(),
                        onCheckedChange = { policyManager.setStatusBarDisabled(it).also { refreshKey++ } },
                    ),
                    PolicySwitchItem(
                        key = "persistentNotificationsEnabled",
                        label = context.getString(R.string.ui_dash_persistent_status_bar_notifications_vpn),
                        isChecked = policyManager.isPersistentNotificationsEnabled(),
                        onCheckedChange = { policyManager.setPersistentNotificationsEnabled(it).also { refreshKey++ } },
                    ),
                    PolicySwitchItem(
                        key = "keyguardDisabled",
                        label = context.getString(R.string.ui_dash_disable_the_screen_lock_keyguard),
                        isChecked = policyManager.isKeyguardDisabled(),
                        onCheckedChange = { policyManager.setKeyguardDisabled(it).also { refreshKey++ } },
                    ),
                ),
            ),
            // 4. Accessibility protections (duplicated app-block switches moved to AppBlocks)
            PolicyCategory(
                id = "accessibility",
                title = context.getString(R.string.ui_dash_accessibility_protections),
                icon = Icons.Rounded.AccessibilityNew,
                iconTint = Color(0xFF059669),
                items = listOf(
                    PolicySwitchItem(
                        key = "captivePortalGuard",
                        label = context.getString(R.string.ui_dash_watch_the_wi_fi_sign),
                        isChecked = policyManager.isCaptivePortalGuardEnabled(),
                        onCheckedChange = { policyManager.setCaptivePortalGuard(it).also { refreshKey++ } },
                    ),
                    PolicySwitchItem(
                        key = "captivePortalCoverImages",
                        label = context.getString(R.string.ui_dash_cover_images_in_the_captive),
                        isChecked = policyManager.isCaptivePortalCoverImagesEnabled(),
                        onCheckedChange = { policyManager.setCaptivePortalCoverImages(it).also { refreshKey++ } },
                    ),
                    PolicySwitchItem(
                        key = "localeChangeBlocked",
                        label = context.getString(R.string.ui_dash_block_system_language_changes),
                        isChecked = policyManager.isLocaleChangeBlocked(),
                        onCheckedChange = { policyManager.setLocaleChangeBlocked(it).also { refreshKey++ } },
                    ),
                    PolicySwitchItem(
                        key = "settingsEvasionEnabled",
                        label = context.getString(R.string.ui_dash_auto_evade_in_settings),
                        isChecked = policyManager.isSettingsEvasionEnabled(),
                        onCheckedChange = { policyManager.setSettingsEvasionEnabled(it).also { refreshKey++ } },
                    ),
                    PolicySwitchItem(
                        key = "accBounceSettings",
                        label = context.getString(R.string.ui_dash_bounce_out_of_the_accessibility),
                        isChecked = policyManager.isAccBounceSettingsEnabled(),
                        onCheckedChange = { policyManager.setAccBounceSettings(it).also { refreshKey++ } },
                    ),
                    PolicySwitchItem(
                        key = "accNag",
                        label = context.getString(R.string.ui_dash_repeated_alert_every_18_s),
                        isChecked = policyManager.isAccNagEnabled(),
                        onCheckedChange = { policyManager.setAccNag(it).also { refreshKey++ } },
                    ),
                    PolicySwitchItem(
                        key = "accSuspendAll",
                        label = context.getString(R.string.ui_dash_suspend_all_apps_while_it),
                        isChecked = policyManager.isAccSuspendAllEnabled(),
                        onCheckedChange = { policyManager.setAccSuspendAll(it).also { refreshKey++ } },
                    ),
                    PolicySwitchItem(
                        key = "bootGateWaitAccessibility",
                        label = context.getString(R.string.ui_dash_protected_boot_also_wait_for),
                        isChecked = policyManager.isBootGateWaitAccessibilityEnabled(),
                        onCheckedChange = { policyManager.setBootGateWaitAccessibility(it).also { refreshKey++ } },
                    ),
                ),
            ),
            // 5. System policies (Device Owner) — Kiosk & Stealth moved out
            PolicyCategory(
                id = "system_do",
                title = context.getString(R.string.ui_dash_system_policies_device_owner),
                icon = Icons.Rounded.AdminPanelSettings,
                iconTint = Color(0xFF4F46E5),
                items = listOf(
                    PolicySwitchItem(
                        key = "factoryResetBlocked",
                        label = context.getString(R.string.ui_dash_block_factory_reset),
                        subtitle = context.getString(R.string.ui_dash_sub_factory),
                        isChecked = policyManager.isRestrictionEnabled(UserManager.DISALLOW_FACTORY_RESET),
                        onCheckedChange = { policyManager.setFactoryResetBlocked(it).also { refreshKey++ } },
                    ),
                    PolicySwitchItem(
                        key = "frpEnabled",
                        label = context.getString(R.string.ui_dash_reset_protection_frp),
                        isChecked = policyManager.isFrpEnabled(),
                        onCheckedChange = {
                            policyManager.setFrpPolicy(
                                policyManager.getFrpAccounts(),
                                policyManager.useDefaultFrp(),
                                it,
                            ).also { refreshKey++ }
                        },
                    ),
                    PolicySwitchItem(
                        key = "installAppsBlocked",
                        label = context.getString(R.string.ui_dash_block_app_installation),
                        isChecked = policyManager.isInstallAppsBlocked(),
                        onCheckedChange = { policyManager.setInstallAppsBlocked(it).also { refreshKey++ } },
                    ),
                    PolicySwitchItem(
                        key = "uninstallAppsBlocked",
                        label = context.getString(R.string.ui_dash_block_app_uninstallation),
                        isChecked = policyManager.isRestrictionEnabled(UserManager.DISALLOW_UNINSTALL_APPS),
                        onCheckedChange = { policyManager.setUninstallAppsBlocked(it).also { refreshKey++ } },
                    ),
                    PolicySwitchItem(
                        key = "adbBlocked",
                        label = context.getString(R.string.ui_dash_block_adb_and_developer_options),
                        isChecked = policyManager.isRestrictionEnabled(UserManager.DISALLOW_DEBUGGING_FEATURES),
                        onCheckedChange = { policyManager.setDebuggingFeaturesBlocked(it).also { refreshKey++ } },
                    ),
                    PolicySwitchItem(
                        key = "userSwitchBlocked",
                        label = context.getString(R.string.ui_dash_block_user_switching),
                        isChecked = policyManager.isRestrictionEnabled(UserManager.DISALLOW_USER_SWITCH),
                        onCheckedChange = { policyManager.setUserSwitchBlocked(it).also { refreshKey++ } },
                    ),
                    PolicySwitchItem(
                        key = "modifyAccountsBlocked",
                        label = context.getString(R.string.ui_dash_block_account_changes),
                        isChecked = policyManager.isRestrictionEnabled(UserManager.DISALLOW_MODIFY_ACCOUNTS),
                        onCheckedChange = { policyManager.setModifyAccountsBlocked(it).also { refreshKey++ } },
                    ),
                    PolicySwitchItem(
                        key = "safeBootBlocked",
                        label = context.getString(R.string.ui_dash_block_safe_boot),
                        isChecked = policyManager.isRestrictionEnabled(UserManager.DISALLOW_SAFE_BOOT),
                        onCheckedChange = { policyManager.setSafeBootBlocked(it).also { refreshKey++ } },
                    ),
                    PolicySwitchItem(
                        key = "unknownSourcesBlocked",
                        label = context.getString(R.string.ui_dash_block_unknown_sources_apk),
                        isChecked = policyManager.isRestrictionEnabled(UserManager.DISALLOW_INSTALL_UNKNOWN_SOURCES),
                        onCheckedChange = { policyManager.setUnknownSourcesBlocked(it).also { refreshKey++ } },
                    ),
                    PolicySwitchItem(
                        key = "wifiBlocked",
                        label = context.getString(R.string.ui_dash_block_network_wi_fi_data),
                        isChecked = policyManager.isRestrictionEnabled(UserManager.DISALLOW_CONFIG_WIFI),
                        onCheckedChange = { policyManager.setWifiConfigBlocked(it).also { refreshKey++ } },
                    ),
                    PolicySwitchItem(
                        key = "vpnBlocked",
                        label = context.getString(R.string.ui_dash_block_vpn_settings),
                        isChecked = policyManager.isRestrictionEnabled(UserManager.DISALLOW_CONFIG_VPN),
                        onCheckedChange = { policyManager.setVpnConfigBlocked(it).also { refreshKey++ } },
                    ),
                    PolicySwitchItem(
                        key = "appsControlBlocked",
                        label = context.getString(R.string.ui_dash_block_app_control),
                        isChecked = policyManager.isRestrictionEnabled(UserManager.DISALLOW_APPS_CONTROL),
                        onCheckedChange = { policyManager.setAppsControlBlocked(it).also { refreshKey++ } },
                    ),
                    PolicySwitchItem(
                        key = "adjustVolumeBlocked",
                        label = context.getString(R.string.ui_dash_block_volume_changes),
                        isChecked = policyManager.isRestrictionEnabled(UserManager.DISALLOW_ADJUST_VOLUME),
                        onCheckedChange = { policyManager.setAdjustVolumeBlocked(it).also { refreshKey++ } },
                    ),
                    PolicySwitchItem(
                        key = "accessibilityProtected",
                        label = context.getString(R.string.ui_dash_protect_the_accessibility_service),
                        isChecked = policyManager.isAccessibilityProtectionEnabled(),
                        onCheckedChange = { policyManager.setAccessibilityProtection(it).also { refreshKey++ } },
                    ),
                    PolicySwitchItem(
                        key = "bootGateEnabled",
                        label = context.getString(R.string.ui_dash_protected_boot_close_the_network),
                        subtitle = context.getString(R.string.ui_dash_sub_bootgate),
                        isChecked = policyManager.isBootGateEnabled(),
                        onCheckedChange = { policyManager.setBootGateEnabled(it).also { refreshKey++ } },
                    ),
                ),
            ),
            // 6. Additional restrictions (all PolicySpec.EXTRA_RESTRICTIONS)
            PolicyCategory(
                id = "extra_restrictions",
                title = context.getString(R.string.ui_dash_additional_restrictions),
                icon = Icons.Rounded.Lock,
                iconTint = Color(0xFF64748B),
                items = PolicySpec.EXTRA_RESTRICTIONS.map { spec ->
                    PolicySwitchItem(
                        key = spec.reportField,
                        label = spec.label,
                        subtitle = if (spec.supportedHere) spec.description
                        else context.getString(R.string.ui_dash_unsupported_android, Build.VERSION.RELEASE, spec.minSdk),
                        isChecked = policyManager.isExtraRestrictionEnabled(spec),
                        enabled = spec.supportedHere,
                        onCheckedChange = { enabled ->
                            policyManager.setExtraRestriction(spec, enabled).also { refreshKey++ }
                        },
                    )
                },
            ),
        )
    }

    val hageziMasterEnabled = remember(refreshKey) { HageziListManager.isMasterEnabled(context) }
    val hageziItems = remember(refreshKey, hageziMasterEnabled) {
        listOf(
            PolicySwitchItem(
                key = "adBlockingEnabled",
                label = context.getString(R.string.ui_dash_dns_ad_filter_adblock),
                isChecked = policyManager.isAdBlockingEnabled(),
                onCheckedChange = { policyManager.setAdBlockingEnabled(it).also { refreshKey++ } },
            ),
            PolicySwitchItem(
                key = "hageziAutoUpdate",
                label = context.getString(R.string.ui_dash_hagezi_auto_update),
                subtitle = context.getString(R.string.ui_dash_hagezi_auto_update_sub),
                isChecked = hageziMasterEnabled,
                onCheckedChange = {
                    HageziListManager.setMasterEnabled(context, it)
                    refreshKey++
                    true
                },
            ),
            PolicySwitchItem(
                key = "hageziNsfw",
                label = context.getString(R.string.ui_dash_hagezi_cat_nsfw),
                isChecked = HageziListManager.isCategoryEnabled(context, HageziListManager.Category.NSFW),
                enabled = hageziMasterEnabled,
                onCheckedChange = {
                    HageziListManager.setCategoryEnabled(context, HageziListManager.Category.NSFW, it)
                    refreshKey++
                    true
                },
            ),
            PolicySwitchItem(
                key = "hageziGambling",
                label = context.getString(R.string.ui_dash_hagezi_cat_gambling),
                isChecked = HageziListManager.isCategoryEnabled(context, HageziListManager.Category.GAMBLING),
                enabled = hageziMasterEnabled,
                onCheckedChange = {
                    HageziListManager.setCategoryEnabled(context, HageziListManager.Category.GAMBLING, it)
                    refreshKey++
                    true
                },
            ),
            PolicySwitchItem(
                key = "hageziVpnBypass",
                label = context.getString(R.string.ui_dash_hagezi_cat_vpn_bypass),
                isChecked = HageziListManager.isCategoryEnabled(context, HageziListManager.Category.VPN_PROXY_BYPASS),
                enabled = hageziMasterEnabled,
                onCheckedChange = {
                    HageziListManager.setCategoryEnabled(context, HageziListManager.Category.VPN_PROXY_BYPASS, it)
                    refreshKey++
                    true
                },
            ),
            PolicySwitchItem(
                key = "hageziFake",
                label = context.getString(R.string.ui_dash_hagezi_cat_fake),
                isChecked = HageziListManager.isCategoryEnabled(context, HageziListManager.Category.FAKE),
                enabled = hageziMasterEnabled,
                onCheckedChange = {
                    HageziListManager.setCategoryEnabled(context, HageziListManager.Category.FAKE, it)
                    refreshKey++
                    true
                },
            ),
            PolicySwitchItem(
                key = "hageziProMini",
                label = context.getString(R.string.ui_dash_hagezi_cat_pro_mini),
                isChecked = HageziListManager.isCategoryEnabled(context, HageziListManager.Category.PRO_MINI),
                enabled = hageziMasterEnabled,
                onCheckedChange = {
                    HageziListManager.setCategoryEnabled(context, HageziListManager.Category.PRO_MINI, it)
                    refreshKey++
                    true
                },
            ),
        )
    }
    val hageziCategoryTotal = HageziListManager.Category.entries.size
    val hageziActiveCats = remember(refreshKey) {
        HageziListManager.Category.entries.count { HageziListManager.isCategoryEnabled(context, it) }
    }

    val normalizedQuery = normalizePolicySearch(policySearchQuery.trim())
    val activeCount = allCategories.sumOf { cat -> cat.items.count { it.isChecked } }
    val totalCount = allCategories.sumOf { it.items.size }
    val isFiltering = normalizedQuery.isNotBlank() || onlyEnabledPolicies

    val filteredCategories = remember(allCategories, normalizedQuery, onlyEnabledPolicies) {
        allCategories.mapNotNull { cat ->
            val catMatches = normalizedQuery.isNotBlank() &&
                normalizePolicySearch(cat.title).contains(normalizedQuery)
            val matchingItems = cat.items.filter { item ->
                val matchesEnabled = !onlyEnabledPolicies || item.isChecked
                val matchesQuery = normalizedQuery.isBlank() ||
                    catMatches ||
                    normalizePolicySearch(item.label).contains(normalizedQuery) ||
                    normalizePolicySearch(item.subtitle.orEmpty()).contains(normalizedQuery) ||
                    normalizePolicySearch(item.key).contains(normalizedQuery)
                matchesEnabled && matchesQuery
            }
            if (matchingItems.isEmpty()) null else cat.copy(items = matchingItems)
        }
    }

    val filteredHageziItems = remember(hageziItems, normalizedQuery, onlyEnabledPolicies) {
        val sectionTitle = normalizePolicySearch(context.getString(R.string.hagezi_section_title))
        val sectionMatches = normalizedQuery.isNotBlank() && sectionTitle.contains(normalizedQuery)
        hageziItems.filter { item ->
            val matchesEnabled = !onlyEnabledPolicies || item.isChecked
            val matchesQuery = normalizedQuery.isBlank() ||
                sectionMatches ||
                normalizePolicySearch(item.label).contains(normalizedQuery) ||
                normalizePolicySearch(item.subtitle.orEmpty()).contains(normalizedQuery) ||
                normalizePolicySearch(item.key).contains(normalizedQuery)
            matchesEnabled && matchesQuery
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "policy_search_bar") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                MikudSearchField(
                    value = policySearchQuery,
                    onValueChange = { policySearchQuery = it },
                    placeholder = context.getString(R.string.ui_dash_search_policy),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FilterChip(
                        selected = onlyEnabledPolicies,
                        onClick = { onlyEnabledPolicies = !onlyEnabledPolicies },
                        leadingIcon = if (onlyEnabledPolicies) {
                            { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                        } else {
                            null
                        },
                        label = { Text(context.getString(R.string.ui_dash_only_on), fontSize = 12.sp) },
                        shape = RoundedCornerShape(999.dp),
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = mk.surface,
                            labelColor = mk.muted,
                            selectedContainerColor = mk.acc,
                            selectedLabelColor = mk.onAcc,
                            selectedLeadingIconColor = mk.onAcc,
                        ),
                    )
                    MikudStatusPill(
                        text = context.getString(R.string.ui_dash_active_count, activeCount, totalCount),
                        containerColor = mk.accSoft,
                        contentColor = mk.accText,
                    )
                }
            }
        }

        if (!isFiltering) {
            item(key = "app_blocks_jump_banner") {
                MikudTonalCard(
                    cornerRadius = 20.dp,
                    containerColor = mk.accSoft,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.ui_pol_app_blocks_banner_title),
                                color = mk.accText,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                            )
                            Text(
                                text = stringResource(R.string.ui_pol_app_blocks_banner_sub),
                                color = mk.accText.copy(alpha = 0.85f),
                                fontSize = 11.sp,
                            )
                        }
                        FilledTonalButton(
                            onClick = onOpenAppBlocks,
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Text(stringResource(R.string.ui_pol_open_app_blocks), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        if (filteredCategories.isEmpty() && filteredHageziItems.isEmpty()) {
            item(key = "policy_empty_state") {
                MikudTonalCard(cornerRadius = 18.dp) {
                    Text(
                        text = context.getString(R.string.ui_dash_no_policy_matches),
                        color = mk.muted,
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                    )
                }
            }
        } else {
            items(filteredCategories, key = { it.id }) { category ->
                val isExpanded = isFiltering || category.id in expandedCategories
                val catActive = category.items.count { it.isChecked }
                MikudExpandableGroupCard(
                    title = category.title,
                    icon = category.icon,
                    iconTint = category.iconTint,
                    activeCount = catActive,
                    totalCount = category.items.size,
                    expanded = isExpanded,
                    onToggle = {
                        expandedCategories = if (category.id in expandedCategories) {
                            expandedCategories - category.id
                        } else {
                            expandedCategories + category.id
                        }
                    },
                ) {
                    category.items.forEachIndexed { idx, switchItem ->
                        if (idx > 0) {
                            HorizontalDivider(color = mk.line.copy(alpha = 0.7f), thickness = 0.6.dp)
                        }
                        key(switchItem.key) {
                            MikudSwitchRow(
                                label = switchItem.label,
                                isChecked = switchItem.isChecked,
                                subtitle = switchItem.subtitle,
                                enabled = switchItem.enabled,
                                onCheckedChange = switchItem.onCheckedChange,
                            )
                        }
                    }
                }
            }
        }

        // Discreet collapsed HaGeZi block lists card at the bottom (default ON)
        if (!isFiltering || filteredHageziItems.isNotEmpty()) {
            item(key = "hagezi_collapsed_section") {
                val hageziSubtitle = if (hageziMasterEnabled) {
                    stringResource(
                        R.string.hagezi_section_sub_on,
                        "$hageziActiveCats/$hageziCategoryTotal",
                    )
                } else {
                    stringResource(R.string.ui_dash_off)
                }
                MikudExpandableGroupCard(
                    title = stringResource(R.string.hagezi_section_title),
                    subtitle = hageziSubtitle,
                    icon = Icons.Rounded.FilterList,
                    iconTint = Color(0xFF0F766E),
                    activeCount = if (hageziMasterEnabled) hageziActiveCats else 0,
                    totalCount = hageziCategoryTotal,
                    expanded = isFiltering || hageziExpanded,
                    onToggle = { hageziExpanded = !hageziExpanded },
                ) {
                    val itemsToShow = if (isFiltering) filteredHageziItems else hageziItems
                    itemsToShow.forEachIndexed { idx, switchItem ->
                        if (idx > 0) {
                            HorizontalDivider(color = mk.line.copy(alpha = 0.7f), thickness = 0.6.dp)
                        }
                        key(switchItem.key) {
                            MikudSwitchRow(
                                label = switchItem.label,
                                isChecked = switchItem.isChecked,
                                subtitle = switchItem.subtitle,
                                enabled = switchItem.enabled,
                                onCheckedChange = switchItem.onCheckedChange,
                            )
                        }
                    }
                }
            }
        }

        // Discreet "Advanced: DNS Domain Configuration" card — ONLY shown on DNS track
        if (isDnsTrack && !isFiltering) {
            item(key = "dns_advanced_card") {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = mk.surface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .clickable {
                            dnsInnerTab = 0
                            showAdvancedDns = true
                        },
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        MikudIconBadge(
                            icon = Icons.Rounded.Dns,
                            tint = mk.muted,
                            containerColor = mk.surfaceSub,
                            size = 38.dp,
                            iconSize = 20.dp,
                            cornerRadius = 12.dp,
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.dns_advanced_title),
                                color = mk.ink,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.sp,
                            )
                            Text(
                                text = stringResource(R.string.dns_advanced_sub),
                                color = mk.muted,
                                fontSize = 11.5.sp,
                                lineHeight = 15.sp,
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = null,
                            tint = mk.muted,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }

        item(key = "policies_bottom_spacer") {
            Spacer(Modifier.height(12.dp))
        }
    }

    if (pendingIabEnforceConfirm) {
        AlertDialog(
            onDismissRequest = { pendingIabEnforceConfirm = false },
            containerColor = mk.surface,
            shape = RoundedCornerShape(28.dp),
            title = {
                Text(
                    context.getString(R.string.ui_dash_block_embedded_browsers),
                    color = mk.ink,
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                Text(
                    context.getString(R.string.ui_dash_from_now_on_the_embedded) +
                        context.getString(R.string.ui_dash_if_you_have_been_testing),
                    color = mk.muted,
                    fontSize = 13.sp,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingIabEnforceConfirm = false
                        policyManager.setEmbeddedBrowserSimulation(false)
                        refreshKey++
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = mk.warn, contentColor = Color.White),
                ) {
                    Text(context.getString(R.string.ui_dash_yes_block), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingIabEnforceConfirm = false }) {
                    Text(context.getString(R.string.ui_dash_cancel), color = mk.muted)
                }
            },
        )
    }
}

@Composable
fun DnsActivityTabContent(context: Context) {
    val mk = mikudColors()
    val engine = remember { MikudApplication.domainRuleEngine }
    val buffer = remember { MikudApplication.dnsActivityBuffer }
    val ruleManager = remember { MikudApplication.domainRuleManager }
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    var windowMinutes by remember { mutableIntStateOf(5) }
    var refreshKey by remember { mutableIntStateOf(0) }
    var searchQuery by remember { mutableStateOf("") }
    var newDomainText by remember { mutableStateOf("") }
    var pendingImport by remember { mutableStateOf<ParsedDomainRules?>(null) }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain"),
    ) { uri ->
        DashboardActivity.isLaunchingInternalFlow = false
        StealthModeManager.setLaunchingInternalFlow(false)
        uri ?: return@rememberLauncherForActivityResult
        scope.launch {
            try {
                val (allowedCount, blockedCount) = withContext(Dispatchers.IO) {
                    val exported = DomainRuleManager.exportRules(context)
                    val parsed = DomainRuleIo.parse(exported)
                    context.contentResolver.openOutputStream(uri)?.use { stream ->
                        stream.write(exported.toByteArray(Charsets.UTF_8))
                    } ?: error("Output stream unavailable")
                    parsed.allowed.size to parsed.blocked.size
                }
                Toast.makeText(
                    context,
                    context.getString(R.string.dns_export_ok, allowedCount, blockedCount),
                    Toast.LENGTH_LONG,
                ).show()
            } catch (t: Throwable) {
                Toast.makeText(
                    context,
                    context.getString(R.string.dns_import_err, t.message ?: "error"),
                    Toast.LENGTH_LONG,
                ).show()
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        DashboardActivity.isLaunchingInternalFlow = false
        StealthModeManager.setLaunchingInternalFlow(false)
        uri ?: return@rememberLauncherForActivityResult
        scope.launch {
            try {
                val parsed = withContext(Dispatchers.IO) {
                    val content = context.contentResolver.openInputStream(uri)
                        ?.bufferedReader(Charsets.UTF_8)
                        ?.use { it.readText() }
                        ?: error("Input stream unavailable")
                    DomainRuleIo.parse(content)
                }
                pendingImport = parsed
            } catch (t: Throwable) {
                Toast.makeText(
                    context,
                    context.getString(R.string.dns_import_err, t.message ?: "error"),
                    Toast.LENGTH_LONG,
                ).show()
            }
        }
    }

    LaunchedEffect(windowMinutes, lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                delay(2000)
                refreshKey++
            }
        }
    }

    LaunchedEffect(lifecycleOwner) {
        var lastBumpMs = 0L
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            buffer.events.collect {
                val now = SystemClock.elapsedRealtime()
                if (now - lastBumpMs >= 750L) {
                    lastBumpMs = now
                    refreshKey++
                }
            }
        }
    }

    val allRules = remember(refreshKey) {
        ruleManager.getAllRules().entries.sortedBy { it.key }
    }
    val allowedRules = remember(allRules) {
        allRules.filter { it.value == RuleType.ALLOW || it.value == RuleType.FORCE_ALLOW }
    }
    val blockedRules = remember(allRules) {
        allRules.filter { it.value == RuleType.BLOCK || it.value == RuleType.FORCE_BLOCK }
    }

    val activity = remember(refreshKey, windowMinutes, searchQuery) {
        val snapshot = buffer.snapshot(windowMinutes * 60_000L)
        val filtered = if (searchQuery.isBlank()) snapshot
        else snapshot.filter { it.domain.contains(searchQuery, ignoreCase = true) }
        filtered.groupBy { it.domain }
            .map { (domain, hits) ->
                val sorted = hits.sortedBy { it.timestampMillis }
                DomainActivitySummary(
                    domain = domain,
                    firstSeenMillis = sorted.first().timestampMillis,
                    lastSeenMillis = sorted.last().timestampMillis,
                    hitCount = sorted.size,
                    lastAction = sorted.last().action,
                    explicitRule = engine.explicitRule(domain),
                    effectiveRule = engine.effectiveRule(domain),
                )
            }
            .sortedByDescending { it.lastSeenMillis }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Short intro + Export/Import + Manual add domain card
        item(key = "dns_header_card") {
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
                            icon = Icons.Rounded.Dns,
                            tint = mk.acc,
                            containerColor = mk.accSoft,
                            size = 38.dp,
                            cornerRadius = 12.dp,
                        )
                        Text(
                            text = stringResource(R.string.dns_intro_short),
                            color = mk.muted,
                            fontSize = 12.sp,
                            lineHeight = 17.sp,
                            modifier = Modifier.weight(1f),
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = {
                                DashboardActivity.isLaunchingInternalFlow = true
                                StealthModeManager.setLaunchingInternalFlow(true)
                                try {
                                    exportLauncher.launch("mikud-dns-rules.txt")
                                } catch (t: Throwable) {
                                    DashboardActivity.isLaunchingInternalFlow = false
                                    StealthModeManager.setLaunchingInternalFlow(false)
                                    Toast.makeText(
                                        context,
                                        context.getString(R.string.dns_import_err, t.message ?: "error"),
                                        Toast.LENGTH_LONG,
                                    ).show()
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        ) {
                            Icon(Icons.Rounded.Upload, contentDescription = null, modifier = Modifier.size(16.dp), tint = mk.acc)
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.dns_export_btn),
                                color = mk.acc,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                DashboardActivity.isLaunchingInternalFlow = true
                                StealthModeManager.setLaunchingInternalFlow(true)
                                try {
                                    importLauncher.launch(arrayOf("text/plain", "*/*"))
                                } catch (t: Throwable) {
                                    DashboardActivity.isLaunchingInternalFlow = false
                                    StealthModeManager.setLaunchingInternalFlow(false)
                                    Toast.makeText(
                                        context,
                                        context.getString(R.string.dns_import_err, t.message ?: "error"),
                                        Toast.LENGTH_LONG,
                                    ).show()
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp), tint = mk.acc)
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.dns_import_btn),
                                color = mk.acc,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    OutlinedTextField(
                        value = newDomainText,
                        onValueChange = { newDomainText = it },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text(context.getString(R.string.ui_dash_e_g_example_com)) },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        colors = mikudTextFieldColors(),
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = {
                                val d = newDomainText.trim()
                                if (d.isNotEmpty()) {
                                    ruleManager.setRule(d, RuleType.FORCE_ALLOW)
                                    newDomainText = ""
                                    refreshKey++
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = mk.ok,
                                contentColor = if (mk.isDark) mk.onAcc else Color.White,
                            ),
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 9.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.dns_action_allow),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        Button(
                            onClick = {
                                val d = newDomainText.trim()
                                if (d.isNotEmpty()) {
                                    ruleManager.setRule(d, RuleType.FORCE_BLOCK)
                                    newDomainText = ""
                                    refreshKey++
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = mk.danger,
                                contentColor = if (mk.isDark) mk.onAcc else Color.White,
                            ),
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 9.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.dns_action_block),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }
        }

        // Section 1: Allowed Domains
        item(key = "dns_allowed_section") {
            DnsRuleSectionCard(
                title = stringResource(R.string.dns_section_allowed),
                dotColor = mk.ok,
                pillContainerColor = mk.okSoft,
                pillContentColor = mk.okText,
                rules = allowedRules,
                onRemove = { domain ->
                    ruleManager.clearRule(domain)
                    refreshKey++
                },
            )
        }

        // Section 2: Blocked Domains
        item(key = "dns_blocked_section") {
            DnsRuleSectionCard(
                title = stringResource(R.string.dns_section_blocked),
                dotColor = mk.danger,
                pillContainerColor = mk.dangerSoft,
                pillContentColor = mk.dangerText,
                rules = blockedRules,
                onRemove = { domain ->
                    ruleManager.clearRule(domain)
                    refreshKey++
                },
            )
        }

        // Section 3: Recent Domains
        item(key = "dns_activity_header") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                MikudSectionHeader(
                    title = stringResource(R.string.dns_section_recent),
                    trailing = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(mk.ok),
                            )
                            Text(
                                text = context.getString(R.string.ui_dash_domains_in_window, activity.size, windowMinutes),
                                color = mk.muted,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    },
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    listOf(1, 5, 15, 30, 60).forEach { minutes ->
                        FilterChip(
                            selected = minutes == windowMinutes,
                            onClick = { windowMinutes = minutes; refreshKey++ },
                            label = {
                                Text(
                                    if (minutes == 60) context.getString(R.string.ui_dash_preset_hour, 1)
                                    else context.getString(R.string.ui_dash_preset_min, minutes),
                                    fontSize = 11.5.sp,
                                )
                            },
                            shape = RoundedCornerShape(999.dp),
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = mk.surface,
                                labelColor = mk.muted,
                                selectedContainerColor = mk.acc,
                                selectedLabelColor = mk.onAcc,
                            ),
                        )
                    }
                }
                MikudSearchField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = context.getString(R.string.ui_dash_search_domain),
                )
            }
        }

        if (activity.isEmpty()) {
            item(key = "dns_empty") {
                MikudTonalCard(cornerRadius = 18.dp) {
                    Text(
                        text = context.getString(R.string.ui_dash_no_dns_activity_in_this) +
                            context.getString(R.string.ui_dash_open_an_app_and_come),
                        textAlign = TextAlign.Center,
                        color = mk.muted,
                        fontSize = 13.sp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                    )
                }
            }
        } else {
            items(activity, key = { "act_" + it.domain }) { summary ->
                DnsActivityRow(
                    summary = summary,
                    onAllow = {
                        ruleManager.setRule(summary.domain, RuleType.FORCE_ALLOW)
                        refreshKey++
                    },
                    onBlock = {
                        ruleManager.setRule(summary.domain, RuleType.FORCE_BLOCK)
                        refreshKey++
                    },
                )
            }
        }

        item(key = "dns_bottom_spacer") {
            Spacer(Modifier.height(12.dp))
        }
    }

    pendingImport?.let { parsed ->
        fun executeImport(replace: Boolean) {
            pendingImport = null
            scope.launch {
                try {
                    val result = withContext(Dispatchers.IO) {
                        DomainRuleManager.importRules(
                            context = context,
                            allowed = parsed.allowed,
                            blocked = parsed.blocked,
                            replace = replace,
                        )
                    }
                    refreshKey++
                    val totalSkipped = parsed.skippedLines + result.skipped
                    Toast.makeText(
                        context,
                        context.getString(
                            R.string.dns_import_ok,
                            result.addedAllowed,
                            result.addedBlocked,
                            totalSkipped,
                        ),
                        Toast.LENGTH_LONG,
                    ).show()
                } catch (t: Throwable) {
                    Toast.makeText(
                        context,
                        context.getString(R.string.dns_import_err, t.message ?: "error"),
                        Toast.LENGTH_LONG,
                    ).show()
                }
            }
        }

        AlertDialog(
            onDismissRequest = { pendingImport = null },
            containerColor = mk.surface,
            shape = RoundedCornerShape(28.dp),
            title = {
                Text(
                    text = stringResource(R.string.dns_import_replace_title),
                    color = mk.ink,
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.dns_import_replace_msg),
                        color = mk.muted,
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                    )
                    Text(
                        text = "${stringResource(R.string.dns_section_allowed)}: ${parsed.allowed.size}  ·  ${stringResource(R.string.dns_section_blocked)}: ${parsed.blocked.size}",
                        color = mk.ink,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = { executeImport(replace = false) },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = mk.acc, contentColor = mk.onAcc),
                ) {
                    Text(stringResource(R.string.dns_import_merge_btn), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = { executeImport(replace = true) }) {
                        Text(
                            text = stringResource(R.string.dns_import_replace_btn),
                            color = mk.danger,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    TextButton(onClick = { pendingImport = null }) {
                        Text(context.getString(R.string.ui_dash_cancel), color = mk.muted)
                    }
                }
            },
        )
    }
}

@Composable
private fun DnsRuleSectionCard(
    title: String,
    dotColor: Color,
    pillContainerColor: Color,
    pillContentColor: Color,
    rules: List<Map.Entry<String, RuleType>>,
    onRemove: (String) -> Unit,
) {
    val mk = mikudColors()
    MikudCard(cornerRadius = 20.dp) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(9.dp)
                        .clip(CircleShape)
                        .background(dotColor),
                )
                Text(
                    text = title,
                    color = mk.ink,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    modifier = Modifier.weight(1f),
                )
                MikudStatusPill(
                    text = rules.size.toString(),
                    containerColor = pillContainerColor,
                    contentColor = pillContentColor,
                )
            }
            if (rules.isEmpty()) {
                Text(
                    text = stringResource(R.string.ui_dash_no_saved_rules_yet),
                    color = mk.muted,
                    fontSize = 12.sp,
                )
            } else {
                rules.forEach { entry ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = mk.surfaceSub,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = entry.key.ltr(),
                                fontWeight = FontWeight.SemiBold,
                                fontFamily = FontFamily.Monospace,
                                color = mk.ink,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(
                                onClick = { onRemove(entry.key) },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.dns_action_remove),
                                    color = mk.danger,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DnsActivityRow(
    summary: DomainActivitySummary,
    onAllow: () -> Unit,
    onBlock: () -> Unit,
) {
    val mk = mikudColors()
    val context = androidx.compose.ui.platform.LocalContext.current
    val fmt = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }

    val indicatorColor = when (summary.effectiveRule) {
        RuleType.BLOCK, RuleType.FORCE_BLOCK -> mk.danger
        RuleType.ALLOW, RuleType.FORCE_ALLOW -> mk.ok
        else -> mk.acc
    }

    MikudCard(cornerRadius = 18.dp) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Box(
                    modifier = Modifier
                        .size(9.dp)
                        .clip(CircleShape)
                        .background(indicatorColor),
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = summary.domain.ltr(),
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = FontFamily.Monospace,
                        color = mk.ink,
                        fontSize = 12.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val range = if (summary.firstSeenMillis == summary.lastSeenMillis) {
                        fmt.format(Date(summary.lastSeenMillis))
                    } else {
                        "${fmt.format(Date(summary.firstSeenMillis))} → ${fmt.format(Date(summary.lastSeenMillis))}"
                    }
                    Text(
                        text = "$range  ·  ${summary.hitCount}x",
                        fontSize = 11.sp,
                        color = mk.muted,
                    )
                    val (label, color) = when {
                        summary.effectiveRule == RuleType.FORCE_BLOCK ->
                            context.getString(R.string.ui_dash_force_blocked) to mk.danger
                        summary.effectiveRule == RuleType.FORCE_ALLOW ->
                            context.getString(R.string.ui_dash_force_allowed) to mk.ok
                        summary.effectiveRule == RuleType.BLOCK && summary.explicitRule == null ->
                            context.getString(R.string.ui_dash_blocked_inherited) to mk.danger
                        summary.effectiveRule == RuleType.BLOCK ->
                            context.getString(R.string.ui_dash_blocked_normal) to mk.danger
                        summary.effectiveRule == RuleType.ALLOW ->
                            context.getString(R.string.ui_dash_allowed_normal) to mk.ok
                        else -> "" to Color.Transparent
                    }
                    if (label.isNotEmpty()) {
                        Text(label, color = color, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilledTonalButton(
                    onClick = onAllow,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = mk.okSoft,
                        contentColor = mk.okText,
                    ),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        text = stringResource(R.string.dns_action_allow),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
                FilledTonalButton(
                    onClick = onBlock,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = mk.dangerSoft,
                        contentColor = mk.dangerText,
                    ),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        text = stringResource(R.string.dns_action_block),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}
