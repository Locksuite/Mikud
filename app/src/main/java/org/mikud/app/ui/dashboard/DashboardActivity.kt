package org.mikud.app.ui.dashboard

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.mikud.app.R
import org.mikud.app.mdm.PolicyManager
import org.mikud.app.mdm.StealthModeManager
import org.mikud.app.provisioning.adb.WirelessProvisioningState
import org.mikud.app.security.SessionManager
import org.mikud.app.ui.theme.MikudCard
import org.mikud.app.ui.theme.MikudM3Theme
import org.mikud.app.ui.theme.MikudSwitchRow
import org.mikud.app.ui.theme.MikudTonalCard
import org.mikud.app.ui.theme.isCompactScreen
import org.mikud.app.ui.theme.mikudColors
import org.mikud.app.ui.theme.mikudTextFieldColors
import org.mikud.app.util.LocaleManager

class DashboardActivity : ComponentActivity() {

    companion object {
        const val EXTRA_INITIAL_DEST = "initial_dest"
        private const val INTERNAL_FLOW_TTL_MS = 60_000L

        @Volatile
        private var internalFlowActive: Boolean = false

        @Volatile
        private var internalFlowSetAtElapsedMs: Long = 0L

        var isLaunchingInternalFlow: Boolean
            get() {
                if (!internalFlowActive) return false
                val elapsed = android.os.SystemClock.elapsedRealtime() - internalFlowSetAtElapsedMs
                if (elapsed < 0L || elapsed > INTERNAL_FLOW_TTL_MS) {
                    internalFlowActive = false
                    internalFlowSetAtElapsedMs = 0L
                    StealthModeManager.setLaunchingInternalFlow(false)
                    return false
                }
                return true
            }
            set(value) {
                internalFlowActive = value
                internalFlowSetAtElapsedMs = if (value) android.os.SystemClock.elapsedRealtime() else 0L
                StealthModeManager.setLaunchingInternalFlow(value)
            }
    }

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LocaleManager.wrap(newBase))
    }

    private val vpnUiRefreshTick = mutableIntStateOf(0)

    private fun bumpVpnUiRefresh() {
        vpnUiRefreshTick.intValue++
        try {
            android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(
                { vpnUiRefreshTick.intValue++ },
                850L
            )
        } catch (_: Exception) { }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        org.mikud.app.diag.DiagLog.firstEntry("DashboardActivity screen")

        // Block screenshots and screen recordings of this activity
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)

        if (!SessionManager.isActive()) {
            finish()
            return
        }

        val initialDest = intent?.getStringExtra(EXTRA_INITIAL_DEST)
            ?.let { raw -> DashboardDest.entries.firstOrNull { it.name == raw } }
            ?: DashboardDest.HOME

        setContent {
            MikudM3Theme {
                DashboardScreen(
                    initialDest = initialDest,
                    vpnRefreshTick = vpnUiRefreshTick.intValue,
                    onBumpVpnRefresh = { bumpVpnUiRefresh() },
                    onLogout = {
                        SessionManager.closeSession()
                        finish()
                    }
                )
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val powerManager = getSystemService(Context.POWER_SERVICE) as android.os.PowerManager
            if (!powerManager.isIgnoringBatteryOptimizations(packageName)) {
                try {
                    isLaunchingInternalFlow = true
                    @Suppress("BatteryLife")
                    val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                        data = Uri.parse("package:$packageName")
                    }
                    startActivity(intent)
                } catch (e: Exception) {
                    isLaunchingInternalFlow = false
                    e.printStackTrace()
                }
            }
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 1024) {
            try {
                val policyManager = PolicyManager(this)
                val granted = resultCode == Activity.RESULT_OK
                policyManager.finishTemporaryVpnUnlock(granted = granted, lockAfterOnSuccess = true)
                bumpVpnUiRefresh()

                if (granted) {
                    Toast.makeText(
                        this,
                        getString(R.string.ui_dash_vpn_is_on_and_network),
                        Toast.LENGTH_LONG
                    ).show()
                } else if (policyManager.isRestrictionEnabled(android.os.UserManager.DISALLOW_CONFIG_VPN)) {
                    Toast.makeText(
                        this,
                        getString(R.string.ui_dash_vpn_permission_cancelled_the_vpn),
                        Toast.LENGTH_SHORT
                    ).show()
                }
            } catch (e: Exception) {
                e.printStackTrace()
                Toast.makeText(this, getString(R.string.ui_dash_vpn_error, e.message ?: ""), Toast.LENGTH_SHORT).show()
            }
        }
    }

    override fun onStart() {
        super.onStart()
        StealthModeManager.setDashboardForeground(this, true)
    }

    override fun onResume() {
        super.onResume()
        isLaunchingInternalFlow = false
        StealthModeManager.setDashboardForeground(this, true)
        try {
            val pm = PolicyManager(this)
            pm.restoreTemporaryVpnUnlockIfPending()
            if (!WirelessProvisioningState.current().serviceRunning) {
                pm.restoreTemporaryDebuggingUnlockIfPending()
            }
        } catch (_: Exception) { }
        bumpVpnUiRefresh()
        if (!SessionManager.isActive()) {
            finish()
        } else {
            SessionManager.updateInteraction()
        }
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) {
            StealthModeManager.setDashboardForeground(this, false)
        }
    }

    override fun onUserInteraction() {
        super.onUserInteraction()
        SessionManager.updateInteraction()
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (isLaunchingInternalFlow) {
            // Clear the DashboardActivity leave-hint bypass without clearing StealthModeManager's
            // internal-flow flag before the imminent onStop() so internal pickers don't hide the icon.
            internalFlowActive = false
            internalFlowSetAtElapsedMs = 0L
            return
        }
        if (!isChangingConfigurations) {
            SessionManager.closeSession()
            finish()
        }
    }
}

enum class DashboardDest(@param:StringRes val labelRes: Int, val icon: ImageVector) {
    HOME(R.string.ui_dash_tab_home, Icons.Rounded.Shield),
    STORE(R.string.ui_dash_tab_store, Icons.Rounded.ShoppingBag),
    APPS(R.string.ui_dash_tab_apps, Icons.Rounded.GridView),
    FILTERS(R.string.ui_nav_filters, Icons.Rounded.Tune),
    SYSTEM(R.string.ui_settings_system, Icons.Rounded.Settings),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    initialDest: DashboardDest = DashboardDest.HOME,
    vpnRefreshTick: Int = 0,
    onBumpVpnRefresh: () -> Unit = {},
    onLogout: () -> Unit,
) {
    val context = LocalContext.current
    val mk = mikudColors()
    val compact = isCompactScreen()
    val initialWhitelistOn = remember { PolicyManager(context).isWhitelistModeEnabled() }
    var whitelistModeEnabled by remember { mutableStateOf(initialWhitelistOn) }
    var selectedDest by remember { mutableStateOf(initialDest) }
    var appsSubTab by remember { mutableIntStateOf(0) } // 0 = App Blocks, 1 = Installed
    var filtersSubTab by remember { mutableIntStateOf(0) } // 0 = Profiles, 1 = Policies
    var autoOpenVpnAppsTick by remember { mutableIntStateOf(0) }

    val wirelessState by WirelessProvisioningState.snapshot.collectAsState()
    var dismissedGrantError by remember { mutableStateOf<String?>(null) }
    val grantErrorText = if (
        wirelessState.mode == WirelessProvisioningState.Mode.GRANT_PRIVILEGED_PERMISSIONS &&
        wirelessState.phase == WirelessProvisioningState.Phase.ERROR &&
        !wirelessState.errorMessage.isNullOrBlank()
    ) {
        wirelessState.errorMessage
    } else {
        null
    }

    val dashboardScope = rememberCoroutineScope()
    var showReauthDialogForPermissions by remember { mutableStateOf(false) }
    var showReauthDialogForUninstall by remember { mutableStateOf(false) }
    var reauthPinInput by remember { mutableStateOf("") }
    var reauthError by remember { mutableStateOf("") }
    var reauthBusy by remember { mutableStateOf(false) }

    if (showReauthDialogForPermissions || showReauthDialogForUninstall) {
        val reauthPrompt = context.getString(
            if (showReauthDialogForPermissions) R.string.ui_dash_reauth_revoke else R.string.ui_dash_reauth_uninstall
        )
        AlertDialog(
            onDismissRequest = {
                if (!reauthBusy) {
                    showReauthDialogForPermissions = false
                    showReauthDialogForUninstall = false
                    reauthPinInput = ""
                    reauthError = ""
                }
            },
            containerColor = mk.surface,
            shape = RoundedCornerShape(28.dp),
            title = {
                Text(
                    text = context.getString(R.string.ui_dash_re_authentication_required),
                    color = mk.ink,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = reauthPrompt,
                        color = mk.muted,
                        fontSize = 13.sp,
                    )
                    OutlinedTextField(
                        value = reauthPinInput,
                        onValueChange = {
                            reauthPinInput = it
                            reauthError = ""
                        },
                        enabled = !reauthBusy,
                        label = { Text(context.getString(R.string.ui_dash_admin_pin)) },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        colors = mikudTextFieldColors(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (reauthError.isNotEmpty()) {
                        Text(
                            text = reauthError,
                            color = mk.danger,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = !reauthBusy,
                    shape = RoundedCornerShape(14.dp),
                    onClick = {
                        if (org.mikud.app.security.PinManager.verifyPin(context, reauthPinInput)) {
                            org.mikud.app.security.PinManager.resetAttempts(context)
                            val isRevokeOnly = showReauthDialogForPermissions
                            val isUninstall = showReauthDialogForUninstall
                            val appCtx = context.applicationContext
                            reauthPinInput = ""
                            reauthBusy = true
                            dashboardScope.launch {
                                try {
                                    val released = withContext(Dispatchers.IO) {
                                        org.mikud.app.mdm.DeviceRelease.releaseAndPrepareUninstall(
                                            context = appCtx,
                                            promptUninstall = isUninstall,
                                        )
                                    }
                                    reauthBusy = false
                                    showReauthDialogForPermissions = false
                                    showReauthDialogForUninstall = false
                                    if (isRevokeOnly) {
                                        val msg = if (released) {
                                            context.getString(R.string.ui_dash_mdm_permissions_revoked_successfully)
                                        } else {
                                            context.getString(R.string.ui_dash_restrictions_lifted_check_the_device)
                                        }
                                        Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                        (context as? Activity)?.finishAffinity()
                                    } else if (isUninstall) {
                                        (context as? Activity)?.finish()
                                    }
                                } catch (e: Exception) {
                                    reauthBusy = false
                                    reauthError = context.getString(
                                        R.string.ui_error_fmt,
                                        e.message ?: e.javaClass.simpleName,
                                    )
                                }
                            }
                        } else {
                            reauthPinInput = ""
                            when (val status = org.mikud.app.security.PinManager.recordFailedAttempt(context)) {
                                is org.mikud.app.security.LockoutStatus.LockedOut -> {
                                    showReauthDialogForPermissions = false
                                    showReauthDialogForUninstall = false
                                    SessionManager.closeSession()
                                    (context as? Activity)?.finish()
                                }
                                is org.mikud.app.security.LockoutStatus.Warning -> {
                                    reauthError = context.getString(
                                        R.string.ui_dash_pin_wrong,
                                        status.remainingAttempts,
                                    )
                                }
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = mk.danger,
                        contentColor = if (mk.isDark) mk.onAcc else androidx.compose.ui.graphics.Color.White,
                    ),
                ) {
                    Text(context.getString(R.string.ui_dash_confirm), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showReauthDialogForPermissions = false
                        showReauthDialogForUninstall = false
                        reauthPinInput = ""
                        reauthError = ""
                    }
                ) {
                    Text(context.getString(R.string.ui_dash_cancel), color = mk.muted)
                }
            },
        )
    }

    Scaffold(
        containerColor = mk.bg,
        topBar = {
            TopAppBar(
                title = {
                    val titleText = if (selectedDest == DashboardDest.HOME) {
                        stringResource(R.string.ui_app_name)
                    } else {
                        stringResource(selectedDest.labelRes)
                    }
                    Text(
                        text = titleText,
                        color = mk.ink,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 22.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = mk.bg,
                    titleContentColor = mk.ink,
                ),
                actions = {
                    IconButton(
                        onClick = { org.mikud.app.ui.theme.MikudMode.toggle(context) },
                        modifier = Modifier
                            .padding(end = 6.dp)
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(mk.surfaceSub),
                    ) {
                        Icon(
                            imageVector = if (mk.isDark) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                            contentDescription = stringResource(R.string.ui_toggle_theme),
                            tint = mk.acc,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                    val isHe = LocaleManager.isCurrentlyHebrew(context)
                    Surface(
                        onClick = {
                            DashboardActivity.isLaunchingInternalFlow = true
                            LocaleManager.setLanguageOverride(
                                context,
                                if (isHe) LocaleManager.LANG_EN else LocaleManager.LANG_HE,
                            )
                            (context as? Activity)?.recreate()
                        },
                        shape = RoundedCornerShape(999.dp),
                        color = mk.surfaceSub,
                        modifier = Modifier.padding(end = 6.dp),
                    ) {
                        Text(
                            text = if (isHe) "EN" else "עברית",
                            color = mk.accText,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        )
                    }
                    IconButton(
                        onClick = onLogout,
                        modifier = Modifier
                            .padding(end = 8.dp)
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(mk.surfaceSub),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = stringResource(R.string.ui_dash_sign_out),
                            tint = mk.acc,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                },
            )
        },
        bottomBar = {
            NavigationBar(
                containerColor = mk.navBg,
                tonalElevation = 0.dp,
            ) {
                DashboardDest.entries.forEach { dest ->
                    val selected = selectedDest == dest
                    NavigationBarItem(
                        selected = selected,
                        onClick = { selectedDest = dest },
                        icon = {
                            Icon(
                                imageVector = dest.icon,
                                contentDescription = stringResource(dest.labelRes),
                            )
                        },
                        label = {
                            Text(
                                text = stringResource(dest.labelRes),
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                                fontSize = if (compact) 9.5.sp else 11.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            )
                        },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = mk.accText,
                            selectedTextColor = mk.acc,
                            indicatorColor = mk.accSoft,
                            unselectedIconColor = mk.muted,
                            unselectedTextColor = mk.muted,
                        ),
                    )
                }
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            if (!grantErrorText.isNullOrBlank() && dismissedGrantError != grantErrorText) {
                MikudTonalCard(
                    containerColor = mk.dangerSoft,
                    cornerRadius = 18.dp,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Warning,
                            contentDescription = null,
                            tint = mk.danger,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = grantErrorText,
                            color = mk.dangerText,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(
                            onClick = { dismissedGrantError = grantErrorText },
                            modifier = Modifier.size(28.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.ui_close),
                                tint = mk.dangerText,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }

            when (selectedDest) {
                DashboardDest.HOME -> HomeTabContent(
                    context = context,
                    whitelistModeEnabled = whitelistModeEnabled,
                    onNavigate = { dest, subTab ->
                        when (dest) {
                            DashboardDest.APPS -> if (subTab != null) appsSubTab = subTab
                            DashboardDest.FILTERS -> if (subTab != null) filtersSubTab = subTab.coerceIn(0, 1)
                            else -> Unit
                        }
                        selectedDest = dest
                    },
                    onOpenInternetApps = {
                        selectedDest = DashboardDest.STORE
                        autoOpenVpnAppsTick++
                    },
                )
                DashboardDest.STORE -> StoreAdminTabContent(
                    context = context,
                    autoOpenVpnAppsTick = autoOpenVpnAppsTick,
                )
                DashboardDest.APPS -> Column(modifier = Modifier.fillMaxSize()) {
                    org.mikud.app.ui.theme.MikudSegmentedBar(
                        options = listOf(
                            0 to stringResource(R.string.ui_dash_apps_sub_blocks),
                            1 to stringResource(R.string.ui_dash_apps_sub_installed),
                        ),
                        selected = appsSubTab,
                        onSelect = { appsSubTab = it },
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                    )
                    if (appsSubTab == 0) {
                        AppBlocksTabContent(context = context)
                    } else {
                        AppManagerTabContent(context = context)
                    }
                }
                DashboardDest.FILTERS -> FiltersTabContent(
                    context = context,
                    subTab = filtersSubTab.coerceIn(0, 1),
                    onSubTabChange = { filtersSubTab = it.coerceIn(0, 1) },
                    whitelistModeEnabled = whitelistModeEnabled,
                    onWhitelistModeChanged = { enabled -> whitelistModeEnabled = enabled },
                    onOpenAppBlocks = {
                        appsSubTab = 0
                        selectedDest = DashboardDest.APPS
                    },
                    onOpenStoreCustomizer = {
                        selectedDest = DashboardDest.STORE
                    },
                )
                DashboardDest.SYSTEM -> SystemTabContent(
                    context = context,
                    vpnRefreshTick = vpnRefreshTick,
                    onBumpVpnRefresh = onBumpVpnRefresh,
                    onTriggerPermissionsReauth = { showReauthDialogForPermissions = true },
                    onTriggerUninstallReauth = { showReauthDialogForUninstall = true },
                )
            }
        }
    }
}

/** Compatibility wrapper delegating to [MikudCard]. */
@Composable
fun PolicyGroupCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    val mk = mikudColors()
    MikudCard(cornerRadius = 24.dp) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = title,
                color = mk.acc,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(bottom = 10.dp),
            )
            content()
        }
    }
}

/** Compatibility wrapper delegating to [MikudSwitchRow]. */
@Composable
fun PolicySwitchRow(
    label: String,
    isChecked: Boolean,
    subtitle: String? = null,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Boolean,
) {
    MikudSwitchRow(
        label = label,
        isChecked = isChecked,
        subtitle = subtitle,
        enabled = enabled,
        onCheckedChange = onCheckedChange,
    )
}
