package org.mikud.app.ui.dashboard

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.PublicOff
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.mikud.app.R
import org.mikud.app.mdm.AppController
import org.mikud.app.mdm.AppInfoData
import org.mikud.app.mdm.EmbeddedBrowserDetector
import org.mikud.app.mdm.PerAppInternetBlockPolicy
import org.mikud.app.mdm.PlayStoreManager
import org.mikud.app.mdm.PolicyManager
import org.mikud.app.mdm.TempInstallWindowClock
import org.mikud.app.mdm.TempInstallWindowManager
import org.mikud.app.mdm.WebViewBlockManager
import org.mikud.app.mdm.WhitelistManager
import org.mikud.app.ui.ltr
import org.mikud.app.ui.theme.MikudCard
import org.mikud.app.ui.theme.MikudHelpIconButton
import org.mikud.app.ui.theme.MikudIconBadge
import org.mikud.app.ui.theme.MikudSearchField
import org.mikud.app.ui.theme.MikudSectionHeader
import org.mikud.app.ui.theme.MikudStatusPill
import org.mikud.app.ui.theme.MikudTonalCard
import org.mikud.app.ui.theme.mikudColors
import org.mikud.app.ui.theme.mikudSwitchColors
import org.mikud.app.ui.theme.mikudTextFieldColors
import org.mikud.app.util.PrefsHelper
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun AppManagerTabContent(context: Context) {
    val mk = mikudColors()
    val appController = remember { AppController(context) }
    val policyManager = remember { PolicyManager(context) }
    var appsList by remember { mutableStateOf<List<AppInfoData>>(emptyList()) }
    var searchQuery by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(true) }
    var selectedFilter by remember { mutableStateOf("all") }
    var appToUninstall by remember { mutableStateOf<AppInfoData?>(null) }
    var blockPopularState by remember { mutableStateOf(policyManager.isBlockPopularRestrictedEnabled()) }
    var cardRefreshKey by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()

    fun refreshApps() {
        isLoading = true
        scope.launch(Dispatchers.IO) {
            policyManager.healRestrictedEssentialApps()
            val list = appController.getUserApps()
            val popularEnabled = policyManager.isBlockPopularRestrictedEnabled()
            withContext(Dispatchers.Main) {
                appsList = list
                blockPopularState = popularEnabled
                isLoading = false
            }
        }
    }

    fun ensureVpnActiveAfterBlock() {
        try {
            val activity = context as? Activity
            when (policyManager.configureAndStartVpn(activity, 1024, lockAfterOnSuccess = true)) {
                PolicyManager.VpnConfigureOutcome.STARTED_DIRECTLY -> {
                    Toast.makeText(
                        context,
                        context.getString(R.string.ui_dash_vpn_is_on_and_settings),
                        Toast.LENGTH_LONG,
                    ).show()
                }
                PolicyManager.VpnConfigureOutcome.CONSENT_LAUNCHED -> Unit
                PolicyManager.VpnConfigureOutcome.FAILED -> Unit
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    LaunchedEffect(Unit) {
        refreshApps()
    }

    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                refreshApps()
            }
        }
        val filter = IntentFilter("org.mikud.app.ACTION_APP_UNINSTALLED")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            context.registerReceiver(receiver, filter)
        }
        onDispose {
            context.unregisterReceiver(receiver)
        }
    }

    val filteredApps = remember(appsList, searchQuery, selectedFilter) {
        appsList.filter { app ->
            val matchesSearch = org.mikud.app.store.AppSearchMatcher.matches(
                searchQuery,
                app.label,
                app.packageName
            )
            val matchesFilter = when (selectedFilter) {
                "all" -> true
                "blocked" -> app.isHidden || app.isSuspended || app.isWebViewBlocked ||
                    (app.isInternetBlocked && PerAppInternetBlockPolicy.isSupported(app.packageName))
                "user" -> app.appType == "user"
                "system" -> app.appType == "system"
                "preinstalled" -> app.appType == "preinstalled"
                else -> true
            }
            matchesSearch && matchesFilter
        }
    }

    if (appToUninstall != null) {
        AlertDialog(
            onDismissRequest = { appToUninstall = null },
            containerColor = mk.surface,
            shape = RoundedCornerShape(28.dp),
            title = {
                Text(
                    text = context.getString(R.string.ui_dash_uninstall_app),
                    color = mk.ink,
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                Text(
                    text = context.getString(
                        R.string.ui_dash_uninstall_confirm,
                        appToUninstall?.label ?: "",
                        (appToUninstall?.packageName ?: "").ltr(),
                    ),
                    color = mk.muted,
                    fontSize = 13.sp,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        appToUninstall?.let { app ->
                            scope.launch(Dispatchers.IO) {
                                val success = appController.uninstallApp(app.packageName)
                                withContext(Dispatchers.Main) {
                                    Toast.makeText(
                                        context,
                                        context.getString(
                                            if (success) R.string.ui_dash_starting_uninstall
                                            else R.string.ui_dash_could_not_start_the_uninstall
                                        ),
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                }
                            }
                        }
                        appToUninstall = null
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = mk.danger,
                        contentColor = if (mk.isDark) mk.onAcc else Color.White,
                    ),
                ) {
                    Text(context.getString(R.string.ui_dash_uninstall), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { appToUninstall = null }) {
                    Text(context.getString(R.string.ui_dash_cancel), color = mk.muted)
                }
            },
        )
    }

    val cfg = LocalConfiguration.current
    val compact = cfg.screenWidthDp < 360 || cfg.screenHeightDp < 600
    val margin = if (compact) 10.dp else 16.dp
    var isUpdatingPopular by remember { mutableStateOf(false) }
    val normalApps = remember(filteredApps) { filteredApps.filter { !it.isCritical } }
    val criticalApps = remember(filteredApps) { filteredApps.filter { it.isCritical } }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = margin, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // 1. Temporary Install Window
        item(key = "temp_install_window") {
            TempInstallWindowCard(
                refreshKey = cardRefreshKey,
                onChanged = { cardRefreshKey++ },
            )
        }

        // 3. Block popular non-kosher apps master switch
        item(key = "cab_populares") {
            MikudCard(cornerRadius = 22.dp) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    MikudIconBadge(
                        icon = Icons.Rounded.Block,
                        tint = mk.danger,
                        containerColor = mk.dangerSoft,
                        size = 38.dp,
                        cornerRadius = 12.dp,
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                        Text(
                            text = context.getString(R.string.ui_dash_block_popular_non_kosher_apps),
                            color = mk.ink,
                            fontWeight = FontWeight.Bold,
                            fontSize = if (compact) 13.sp else 14.sp,
                        )
                        Text(
                            text = if (compact) {
                                context.getString(R.string.ui_dash_hides_browsers_stores_social_apps)
                            } else {
                                context.getString(R.string.ui_dash_instantly_hides_browsers_non_kosher)
                            },
                            color = mk.muted,
                            fontSize = 11.5.sp,
                            lineHeight = 15.sp,
                        )
                    }
                    if (isUpdatingPopular) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(24.dp),
                            color = mk.acc,
                            strokeWidth = 2.dp,
                        )
                    } else {
                        Switch(
                            checked = blockPopularState,
                            colors = mikudSwitchColors(),
                            onCheckedChange = { checked ->
                                isUpdatingPopular = true
                                scope.launch(Dispatchers.IO) {
                                    val ok = policyManager.setBlockPopularRestricted(checked)
                                    withContext(Dispatchers.Main) {
                                        isUpdatingPopular = false
                                        if (ok) {
                                            blockPopularState = checked
                                            refreshApps()
                                            val msg = if (checked) {
                                                context.getString(R.string.ui_dash_popular_non_kosher_apps_blocked)
                                            } else {
                                                context.getString(R.string.ui_dash_popular_non_kosher_apps_unblocked)
                                            }
                                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                        } else {
                                            Toast.makeText(
                                                context,
                                                context.getString(R.string.ui_dash_error_updating_the_policy),
                                                Toast.LENGTH_SHORT,
                                            ).show()
                                        }
                                    }
                                }
                            },
                        )
                    }
                }
            }
        }

        // 4. Search & Filter chips
        item(key = "cab_buscador") {
            MikudSearchField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = context.getString(R.string.ui_dash_search_app),
            )
        }

        item(key = "cab_filtros") {
            val blockedCount = remember(appsList) {
                appsList.count {
                    it.isHidden || it.isSuspended || it.isWebViewBlocked ||
                        (it.isInternetBlocked && PerAppInternetBlockPolicy.isSupported(it.packageName))
                }
            }
            val filterOptions = remember(blockedCount) {
                listOf(
                    "all" to context.getString(R.string.ui_dash_filter_all),
                    "blocked" to context.getString(R.string.ui_dash_filter_blocked, blockedCount),
                    "user" to context.getString(R.string.ui_dash_filter_user),
                    "system" to context.getString(R.string.ui_dash_filter_system),
                    "preinstalled" to context.getString(R.string.ui_dash_filter_preinstalled),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    filterOptions.forEach { (filterKey, filterLabel) ->
                        val isSelected = selectedFilter == filterKey
                        FilterChip(
                            selected = isSelected,
                            onClick = { selectedFilter = filterKey },
                            label = {
                                Text(
                                    text = filterLabel,
                                    fontSize = 12.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                )
                            },
                            shape = RoundedCornerShape(999.dp),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = mk.acc,
                                selectedLabelColor = mk.onAcc,
                                containerColor = mk.surface,
                                labelColor = mk.muted,
                            ),
                        )
                    }
                }
                MikudHelpIconButton(
                    title = context.getString(R.string.appblocks_webview_help_title),
                    message = context.getString(R.string.appblocks_webview_help_body),
                )
            }
        }

        if (isLoading && appsList.isEmpty()) {
            item(key = "cargando") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(160.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(color = mk.acc)
                }
            }
        } else {
            if (isLoading) {
                item(key = "recargando") {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(999.dp)),
                        color = mk.acc,
                        trackColor = mk.surfaceSub,
                    )
                }
            }

            if (filteredApps.isEmpty()) {
                item(key = "vacia") {
                    MikudTonalCard(cornerRadius = 18.dp) {
                        Text(
                            text = if (searchQuery.isNotBlank() || selectedFilter != "all") {
                                context.getString(R.string.ui_dash_no_apps_match_the_search)
                            } else {
                                context.getString(R.string.ui_dash_no_apps_found)
                            },
                            color = mk.muted,
                            fontSize = 13.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                        )
                    }
                }
            }

            if (normalApps.isNotEmpty()) {
                item(key = "sec_administrables") {
                    MikudSectionHeader(
                        title = context.getString(R.string.ui_dash_manageable_apps, normalApps.size),
                    )
                }
                items(normalApps, key = { it.packageName }) { app ->
                    AppRowItem(
                        app = app,
                        compacto = compact,
                        onHideChange = { hide, onComplete ->
                            scope.launch(Dispatchers.IO) {
                                val success = appController.hideApp(app.packageName, hide)
                                withContext(Dispatchers.Main) {
                                    onComplete(success)
                                    if (success) {
                                        refreshApps()
                                    } else {
                                        Toast.makeText(
                                            context,
                                            context.getString(R.string.ui_dash_could_not_hide_the_app),
                                            Toast.LENGTH_SHORT,
                                        ).show()
                                    }
                                }
                            }
                        },
                        onSuspendChange = { suspend, onComplete ->
                            scope.launch(Dispatchers.IO) {
                                val success = appController.suspendApp(app.packageName, suspend)
                                withContext(Dispatchers.Main) {
                                    onComplete(success)
                                    if (success) {
                                        refreshApps()
                                    } else {
                                        Toast.makeText(
                                            context,
                                            context.getString(R.string.ui_dash_could_not_suspend_the_app),
                                            Toast.LENGTH_SHORT,
                                        ).show()
                                    }
                                }
                            }
                        },
                        onWebViewChange = { block, onComplete ->
                            scope.launch(Dispatchers.IO) {
                                val pkg = app.packageName
                                val prefs = PrefsHelper.getMdmPrefs(context)
                                if (block) {
                                    prefs.edit().remove(PolicyManager.KEY_WEBVIEW_MANUAL_UNBLOCK_PREFIX + pkg).apply()
                                    if (WebViewBlockManager.getAppMode(context, pkg) ==
                                        EmbeddedBrowserDetector.APP_MODE_ALLOW
                                    ) {
                                        WebViewBlockManager.setAppMode(
                                            context, pkg, EmbeddedBrowserDetector.APP_MODE_INHERIT
                                        )
                                    }
                                } else if (pkg in WebViewBlockManager.DEFAULT_PROFILE_BLOCKED_PACKAGES) {
                                    prefs.edit().putBoolean(PolicyManager.KEY_WEBVIEW_MANUAL_UNBLOCK_PREFIX + pkg, true).apply()
                                }
                                val success = WebViewBlockManager.setBlocked(context, pkg, block)
                                if (success && block) {
                                    PlayStoreManager.releaseWebViewOwnership(context, setOf(pkg))
                                    WhitelistManager.releaseNowebOwnership(context, setOf(pkg))
                                } else if (success &&
                                    policyManager.getEmbeddedBrowserMode() == EmbeddedBrowserDetector.MODE_STRICT &&
                                    WebViewBlockManager.getAppMode(context, pkg) ==
                                    EmbeddedBrowserDetector.APP_MODE_INHERIT
                                ) {
                                    WebViewBlockManager.setAppMode(
                                        context, pkg, EmbeddedBrowserDetector.APP_MODE_STANDARD
                                    )
                                }
                                withContext(Dispatchers.Main) {
                                    onComplete(success)
                                    if (success && block) {
                                        ensureVpnActiveAfterBlock()
                                    }
                                    refreshApps()
                                }
                            }
                        },
                        onInternetChange = { block ->
                            scope.launch(Dispatchers.IO) {
                                val success = policyManager.setPerAppInternetBlocked(app.packageName, block)
                                withContext(Dispatchers.Main) {
                                    if (success && block) {
                                        ensureVpnActiveAfterBlock()
                                    }
                                    refreshApps()
                                }
                            }
                        },
                        onWebViewModeChange = { mode, onComplete ->
                            scope.launch(Dispatchers.IO) {
                                val success = policyManager.setAppWebViewMode(app.packageName, mode)
                                withContext(Dispatchers.Main) {
                                    onComplete(success)
                                    if (success) {
                                        refreshApps()
                                    }
                                }
                            }
                        },
                        onUninstallClick = {
                            appToUninstall = app
                        },
                    )
                }
            }

            if (criticalApps.isNotEmpty()) {
                item(key = "sec_criticas") {
                    MikudSectionHeader(
                        title = context.getString(R.string.ui_dash_critical_system_tools_cannot_be),
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
                items(criticalApps, key = { it.packageName }) { app ->
                    AppRowItem(
                        app = app,
                        compacto = compact,
                        onHideChange = { _, onComplete -> onComplete(false) },
                        onSuspendChange = { _, onComplete -> onComplete(false) },
                        onWebViewChange = { _, onComplete -> onComplete(false) },
                        onInternetChange = { _ -> },
                        onWebViewModeChange = { _, onComplete -> onComplete(false) },
                        onUninstallClick = {},
                    )
                }
            }
        }

        item(key = "apps_bottom_spacer") {
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
fun AppRowItem(
    app: AppInfoData,
    compacto: Boolean = false,
    onHideChange: (Boolean, (Boolean) -> Unit) -> Unit,
    onSuspendChange: (Boolean, (Boolean) -> Unit) -> Unit,
    onWebViewChange: (Boolean, (Boolean) -> Unit) -> Unit,
    onInternetChange: (Boolean) -> Unit,
    onWebViewModeChange: (String, (Boolean) -> Unit) -> Unit = { _, onComplete -> onComplete(false) },
    onUninstallClick: () -> Unit,
) {
    val mk = mikudColors()
    var hideState by remember { mutableStateOf(app.isHidden) }
    var suspendState by remember { mutableStateOf(app.isSuspended) }
    var webviewState by remember { mutableStateOf(app.isWebViewBlocked) }
    var perAppNetState by remember { mutableStateOf(app.isInternetBlocked) }
    var webViewModeState by remember { mutableStateOf(app.webViewMode) }
    var expanded by remember { mutableStateOf(false) }
    val supportsInternetBlock = PerAppInternetBlockPolicy.isSupported(app.packageName)
    val context = LocalContext.current

    LaunchedEffect(app) {
        hideState = app.isHidden
        suspendState = app.isSuspended
        webviewState = app.isWebViewBlocked
        perAppNetState = app.isInternetBlocked
        webViewModeState = app.webViewMode
    }

    MikudCard(cornerRadius = 22.dp) {
        val iconDp = if (compacto) 36.dp else 44.dp
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = if (compacto) 10.dp else 14.dp, vertical = if (compacto) 10.dp else 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (app.icon != null) {
                Image(
                    bitmap = app.icon.asImageBitmap(),
                    contentDescription = app.label,
                    modifier = Modifier
                        .size(iconDp)
                        .clip(RoundedCornerShape(12.dp)),
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(iconDp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(mk.surfaceSub),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Info,
                        contentDescription = app.label,
                        tint = mk.muted,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            Spacer(Modifier.width(if (compacto) 10.dp else 12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = app.label,
                    color = mk.ink,
                    fontWeight = FontWeight.Bold,
                    fontSize = if (compacto) 13.5.sp else 14.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = app.packageName.ltr(),
                    color = mk.muted,
                    fontFamily = FontFamily.Monospace,
                    fontSize = if (compacto) 10.sp else 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!app.isCritical && webViewModeState != EmbeddedBrowserDetector.APP_MODE_INHERIT) {
                    val badgeLabel = when (webViewModeState) {
                        EmbeddedBrowserDetector.APP_MODE_ALLOW -> context.getString(R.string.ui_dash_iab_allow)
                        EmbeddedBrowserDetector.APP_MODE_STANDARD -> context.getString(R.string.ui_dash_iab_standard)
                        EmbeddedBrowserDetector.APP_MODE_STRICT -> context.getString(R.string.ui_dash_iab_strict)
                        else -> ""
                    }
                    if (badgeLabel.isNotEmpty()) {
                        Spacer(Modifier.height(4.dp))
                        MikudStatusPill(
                            text = badgeLabel,
                            containerColor = mk.accSoft,
                            contentColor = mk.accText,
                        )
                    }
                }
            }

            if (!app.isCritical) {
                IconButton(
                    onClick = { expanded = !expanded },
                    modifier = Modifier.size(38.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = context.getString(R.string.ui_dash_advanced_settings),
                        tint = if (expanded || perAppNetState || webViewModeState != EmbeddedBrowserDetector.APP_MODE_INHERIT) {
                            mk.acc
                        } else {
                            mk.muted
                        },
                        modifier = Modifier.size(20.dp),
                    )
                }

                IconButton(
                    onClick = onUninstallClick,
                    modifier = Modifier.size(38.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = context.getString(R.string.ui_dash_uninstall),
                        tint = mk.danger.copy(alpha = 0.85f),
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }

        if (!app.isCritical) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        start = if (compacto) 10.dp else 14.dp,
                        end = if (compacto) 10.dp else 14.dp,
                        bottom = 12.dp,
                    ),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                AppTogglePill(
                    label = context.getString(R.string.ui_dash_hide),
                    active = hideState,
                    activeBg = mk.dangerSoft,
                    activeFg = mk.dangerText,
                    icon = Icons.Rounded.VisibilityOff,
                    onClick = {
                        val next = !hideState
                        onHideChange(next) { ok -> hideState = if (ok) next else !next }
                    },
                    modifier = Modifier.weight(1f),
                )
                AppTogglePill(
                    label = context.getString(R.string.ui_dash_suspend),
                    active = suspendState,
                    activeBg = mk.warnSoft,
                    activeFg = mk.warn,
                    icon = Icons.Rounded.Block,
                    onClick = {
                        val next = !suspendState
                        onSuspendChange(next) { ok -> suspendState = if (ok) next else !next }
                    },
                    modifier = Modifier.weight(1f),
                )
                AppTogglePill(
                    label = "WebView",
                    active = webviewState,
                    activeBg = mk.accSoft,
                    activeFg = mk.accText,
                    icon = Icons.Rounded.PublicOff,
                    onClick = {
                        val next = !webviewState
                        onWebViewChange(next) { ok -> webviewState = if (ok) next else !next }
                    },
                    modifier = Modifier.weight(1f),
                )
            }

            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut(),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    HorizontalDivider(color = mk.line, thickness = 0.8.dp)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = context.getString(R.string.ui_dash_webview_iab_mode_this_app),
                            color = mk.ink,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = context.getString(R.string.ui_dash_controls_embedded_browsers_in_this),
                            color = mk.muted,
                            fontSize = 11.5.sp,
                        )
                        if (webviewState) {
                            Text(
                                text = context.getString(R.string.ui_dash_hard_dns_webview_block_is),
                                color = mk.acc,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                        val modeOptions = listOf(
                            EmbeddedBrowserDetector.APP_MODE_INHERIT to context.getString(R.string.ui_dash_per_profile),
                            EmbeddedBrowserDetector.APP_MODE_ALLOW to context.getString(R.string.ui_dash_allow),
                            EmbeddedBrowserDetector.APP_MODE_STANDARD to context.getString(R.string.ui_dash_standard),
                            EmbeddedBrowserDetector.APP_MODE_STRICT to context.getString(R.string.ui_dash_strict),
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            modeOptions.forEach { (modeKey, label) ->
                                val selected = webViewModeState == modeKey
                                FilterChip(
                                    selected = selected,
                                    onClick = {
                                        if (!selected) {
                                            val previous = webViewModeState
                                            webViewModeState = modeKey
                                            onWebViewModeChange(modeKey) { ok ->
                                                if (ok) {
                                                    Toast.makeText(
                                                        context,
                                                        context.getString(R.string.ui_dash_webview_set, app.label, label),
                                                        Toast.LENGTH_SHORT,
                                                    ).show()
                                                } else {
                                                    webViewModeState = previous
                                                    Toast.makeText(
                                                        context,
                                                        context.getString(R.string.ui_dash_could_not_change_the_webview),
                                                        Toast.LENGTH_SHORT,
                                                    ).show()
                                                }
                                            }
                                        }
                                    },
                                    leadingIcon = if (selected) {
                                        { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                    } else {
                                        null
                                    },
                                    label = { Text(label, fontSize = 11.sp) },
                                    shape = RoundedCornerShape(999.dp),
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = mk.acc,
                                        selectedLabelColor = mk.onAcc,
                                        selectedLeadingIconColor = mk.onAcc,
                                        containerColor = mk.surfaceSub,
                                        labelColor = mk.ink,
                                    ),
                                )
                            }
                        }

                        if (supportsInternetBlock) {
                            HorizontalDivider(color = mk.line, thickness = 0.8.dp)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                                    Text(
                                        text = context.getString(R.string.ui_dash_internet_block_by_domain),
                                        color = mk.ink,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    Text(
                                        text = context.getString(R.string.ui_dash_blocks_this_app_s_domains),
                                        color = mk.muted,
                                        fontSize = 11.5.sp,
                                    )
                                }
                                Switch(
                                    checked = perAppNetState,
                                    colors = mikudSwitchColors(),
                                    onCheckedChange = { enabled ->
                                        perAppNetState = enabled
                                        onInternetChange(enabled)
                                        Toast.makeText(
                                            context,
                                            context.getString(
                                                if (enabled) R.string.ui_dash_net_blocked_in else R.string.ui_dash_net_allowed_in,
                                                app.label,
                                            ),
                                            Toast.LENGTH_SHORT,
                                        ).show()
                                    },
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
private fun AppTogglePill(
    label: String,
    active: Boolean,
    activeBg: Color,
    activeFg: Color,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val mk = mikudColors()
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = if (active) activeBg else mk.surfaceSub,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 9.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (active) activeFg else mk.muted,
                modifier = Modifier.size(14.dp),
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = label,
                color = if (active) activeFg else mk.muted,
                fontSize = 11.sp,
                fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TempInstallWindowCard(refreshKey: Int, onChanged: () -> Unit) {
    val context = LocalContext.current
    val mk = mikudColors()
    var status by remember(refreshKey) {
        mutableStateOf(TempInstallWindowManager.statusForSync(context))
    }
    var remainingMs by remember(status.active, status.deadlineWall, refreshKey) {
        mutableLongStateOf(status.remainingMs)
    }
    var expanded by remember(status.active) { mutableStateOf(status.active) }
    var amountText by remember { mutableStateOf("30") }
    var unitMultiplierMs by remember { mutableLongStateOf(60_000L) }

    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(status.active, status.deadlineWall, refreshKey, lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (status.active) {
                val rem = TempInstallWindowManager.remainingMs(context)
                remainingMs = rem
                if (rem <= 0L) {
                    TempInstallWindowManager.checkAndExpire(context)
                    status = TempInstallWindowManager.statusForSync(context)
                    onChanged()
                    break
                }
                delay(1_000L)
            }
        }
    }

    MikudCard(
        containerColor = if (status.active) mk.okSoft else mk.surface,
        cornerRadius = 24.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { expanded = !expanded }
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            MikudIconBadge(
                icon = Icons.Rounded.Timer,
                tint = if (status.active) mk.ok else Color(0xFFD97706),
                containerColor = if (status.active) {
                    mk.surface.copy(alpha = if (mk.isDark) 0.2f else 0.7f)
                } else {
                    Color(0xFFD97706).copy(alpha = 0.14f)
                },
                size = 42.dp,
                cornerRadius = 14.dp,
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (status.active) {
                        context.getString(R.string.ui_dash_temporary_installation_on)
                    } else {
                        context.getString(R.string.ui_dash_allow_installing_apps_temporary)
                    },
                    color = if (status.active) mk.okText else mk.ink,
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = if (status.active) {
                        context.getString(
                            R.string.ui_dash_remaining,
                            TempInstallWindowClock.formatRemaining(remainingMs),
                        )
                    } else {
                        context.getString(R.string.ui_dash_unlocks_play_store_and_lifts)
                    },
                    color = if (status.active) mk.okText.copy(alpha = 0.85f) else mk.muted,
                    fontSize = 12.sp,
                    maxLines = if (expanded) 4 else 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(
                imageVector = if (expanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                contentDescription = null,
                tint = if (status.active) mk.okText else mk.muted,
            )
        }

        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut(),
        ) {
            Column(
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (status.active) {
                    val formattedDeadline = remember(status.deadlineWall) {
                        SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault())
                            .format(Date(status.deadlineWall))
                    }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = mk.surface.copy(alpha = if (mk.isDark) 0.2f else 0.72f),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = context.getString(
                                    R.string.ui_dash_remaining,
                                    TempInstallWindowClock.formatRemaining(remainingMs),
                                ),
                                color = mk.okText,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                            )
                            Text(
                                text = context.getString(R.string.ui_dash_relock_at, formattedDeadline),
                                color = mk.muted,
                                fontSize = 12.sp,
                            )
                        }
                    }
                    Button(
                        onClick = {
                            TempInstallWindowManager.stop(context, "cancelled from the phone")
                            Toast.makeText(
                                context,
                                context.getString(R.string.ui_dash_temporary_installation_closed_restrictions_restored),
                                Toast.LENGTH_SHORT,
                            ).show()
                            onChanged()
                        },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = mk.danger,
                            contentColor = if (mk.isDark) mk.onAcc else Color.White,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(context.getString(R.string.ui_dash_block_now), fontWeight = FontWeight.Bold)
                    }
                } else if (status.lastCloseReason.isNotBlank()) {
                    Text(
                        text = context.getString(R.string.ui_dash_last_close, status.lastCloseReason),
                        color = mk.muted,
                        fontSize = 11.5.sp,
                    )
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    val presets = listOf(
                        Triple(context.getString(R.string.ui_dash_preset_min, 15), "15", 60_000L),
                        Triple(context.getString(R.string.ui_dash_preset_min, 30), "30", 60_000L),
                        Triple(context.getString(R.string.ui_dash_preset_hour, 1), "1", 3_600_000L),
                        Triple(context.getString(R.string.ui_dash_preset_hour, 2), "2", 3_600_000L),
                        Triple(context.getString(R.string.ui_dash_preset_hour, 24), "24", 3_600_000L),
                    )
                    presets.forEach { (label, amt, mult) ->
                        val selected = amountText == amt && unitMultiplierMs == mult
                        FilterChip(
                            selected = selected,
                            onClick = {
                                amountText = amt
                                unitMultiplierMs = mult
                            },
                            label = { Text(label, fontSize = 11.5.sp) },
                            shape = RoundedCornerShape(999.dp),
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = mk.surfaceSub,
                                labelColor = mk.ink,
                                selectedContainerColor = mk.acc,
                                selectedLabelColor = mk.onAcc,
                            ),
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = amountText,
                        onValueChange = { raw ->
                            val digits = raw.filter { it.isDigit() }
                            if (digits.length <= 5) amountText = digits
                        },
                        label = { Text(context.getString(R.string.ui_dash_time), fontSize = 11.sp) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(14.dp),
                        colors = mikudTextFieldColors(),
                        modifier = Modifier.weight(1f),
                    )
                    listOf(
                        context.getString(R.string.ui_dash_min) to 60_000L,
                        context.getString(R.string.ui_dash_hrs) to 3_600_000L,
                        context.getString(R.string.ui_dash_days) to 86_400_000L,
                    ).forEach { (uLabel, mult) ->
                        FilterChip(
                            selected = unitMultiplierMs == mult,
                            onClick = { unitMultiplierMs = mult },
                            label = { Text(uLabel, fontSize = 11.sp) },
                            shape = RoundedCornerShape(999.dp),
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = mk.surfaceSub,
                                labelColor = mk.ink,
                                selectedContainerColor = mk.acc,
                                selectedLabelColor = mk.onAcc,
                            ),
                        )
                    }
                }

                Button(
                    onClick = {
                        val amount = amountText.toLongOrNull() ?: 0L
                        val durationMs = amount * unitMultiplierMs
                        if (!TempInstallWindowClock.validateDuration(durationMs)) {
                            Toast.makeText(
                                context,
                                context.getString(R.string.ui_dash_choose_a_duration_between_1),
                                Toast.LENGTH_LONG,
                            ).show()
                        } else {
                            val ok = TempInstallWindowManager.start(context, durationMs, "phone")
                            if (ok) {
                                Toast.makeText(
                                    context,
                                    context.getString(
                                        R.string.ui_dash_temp_enabled_for,
                                        TempInstallWindowClock.formatRemaining(durationMs),
                                    ),
                                    Toast.LENGTH_LONG,
                                ).show()
                                onChanged()
                            } else {
                                Toast.makeText(
                                    context,
                                    context.getString(R.string.ui_dash_could_not_enable_it_is),
                                    Toast.LENGTH_LONG,
                                ).show()
                            }
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = mk.acc, contentColor = mk.onAcc),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = if (status.active) {
                            context.getString(R.string.ui_dash_restart_with_this_time)
                        } else {
                            context.getString(R.string.ui_dash_allow_installing_apps)
                        },
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}
