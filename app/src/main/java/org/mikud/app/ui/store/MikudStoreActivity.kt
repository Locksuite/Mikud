package org.mikud.app.ui.store

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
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
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.mikud.app.R
import org.mikud.app.mdm.EnrollmentProfiles
import org.mikud.app.mdm.LauncherIconsManager
import org.mikud.app.mdm.PlayStoreCatalog
import org.mikud.app.mdm.PlayStoreManager
import org.mikud.app.mdm.PolicyManager
import org.mikud.app.mdm.WhitelistManager
import org.mikud.app.store.PublicStoreClient
import org.mikud.app.store.PublicStoreInstallManager
import org.mikud.app.store.PublicStorePolicy
import org.mikud.app.store.PublicStorePolicy.AppSourceOverride
import org.mikud.app.store.PublicStorePolicy.GlobalSource
import org.mikud.app.store.PublicStorePolicy.InstalledAppInput
import org.mikud.app.store.PublicStorePolicy.RemoteAppRelease
import org.mikud.app.store.PublicStorePolicy.StoreRowModel
import org.mikud.app.store.PublicStorePolicy.StoreRowStatus
import org.mikud.app.ui.theme.MikudCard
import org.mikud.app.ui.theme.MikudFilterChip
import org.mikud.app.ui.theme.MikudM3Theme
import org.mikud.app.ui.theme.MikudMode
import org.mikud.app.ui.theme.MikudSegmentedBar
import org.mikud.app.ui.theme.MikudStatusPill
import org.mikud.app.ui.theme.mikudColors
import org.mikud.app.ui.theme.mikudSwitchColors
import org.mikud.app.ui.theme.mikudTextFieldColors
import org.mikud.app.util.LocaleManager
import org.mikud.app.util.PlayStoreSurgicalManager

/**
 * Standalone, PIN-free Mikud Store downloading strictly from independent public servers
 * (APKPure, F-Droid, IzzyOnDroid, Aptoide) with optional Safe Google Play Guard fallback.
 */
class MikudStoreActivity : ComponentActivity() {

    companion object {
        @Volatile
        private var lastLaunchedForPlayReturnAtMs: Long = 0L
        private const val PLAY_RETURN_WINDOW_MS = 10L * 60_000L

        fun markLaunchingSafePlay() {
            lastLaunchedForPlayReturnAtMs = System.currentTimeMillis()
        }

        fun shouldReturnToStore(): Boolean {
            val at = lastLaunchedForPlayReturnAtMs
            return at > 0L && (System.currentTimeMillis() - at) in 0..PLAY_RETURN_WINDOW_MS
        }

        fun clearSafePlayReturn() {
            lastLaunchedForPlayReturnAtMs = 0L
        }
    }

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LocaleManager.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MikudM3Theme {
                MikudStoreScreen(onBack = { finish() })
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (shouldReturnToStore() && !PlayStoreSurgicalManager.isActive(this)) {
            clearSafePlayReturn()
        }
    }
}

private enum class StoreFilter { ALL, UPDATES, INSTALLED, AVAILABLE }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MikudStoreScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val mk = mikudColors()
    val scope = rememberCoroutineScope()
    val queueState by PublicStoreInstallManager.state.collectAsState()

    var globalSource by remember { mutableStateOf(PublicStoreClient.getGlobalSource(context)) }
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(StoreFilter.ALL) }
    var checkingUpdates by remember { mutableStateOf(false) }
    var refreshTick by remember { mutableIntStateOf(0) }
    var detailRow by remember { mutableStateOf<StoreRowModel?>(null) }
    var showIconsDialog by remember { mutableStateOf(false) }

    val iconCache = remember { mutableStateMapOf<String, ImageBitmap?>() }
    val remoteCache = remember { mutableStateMapOf<String, RemoteAppRelease>() }
    var installedApps by remember { mutableStateOf<List<InstalledAppInput>>(emptyList()) }
    var offeredApps by remember { mutableStateOf<List<PlayStoreCatalog.StoreApp>>(emptyList()) }
    var blockedPkgs by remember { mutableStateOf<Set<String>>(emptySet()) }
    var overrides by remember { mutableStateOf<Map<String, AppSourceOverride>>(emptyMap()) }
    var storeOpen by remember { mutableStateOf(false) }
    var isNoInternet by remember { mutableStateOf(false) }

    fun launchSafePlay(pkg: String, label: String) {
        MikudStoreActivity.markLaunchingSafePlay()
        val err = PlayStoreSurgicalManager.start(context, pkg, label)
        if (err != null) {
            MikudStoreActivity.clearSafePlayReturn()
            Toast.makeText(context, err, Toast.LENGTH_LONG).show()
        }
    }

    LaunchedEffect(refreshTick, queueState.completedCount) {
        val loaded = withContext(Dispatchers.IO) {
            val policy = PolicyManager(context)
            val noNet = policy.getNetworkMode() == EnrollmentProfiles.NetworkMode.NONE
            val open = PlayStoreManager.isOpen(context)
            val offered = if (open) PlayStoreManager.offered(context) else emptyList()
            val pm = context.packageManager
            val installed = try {
                pm.getInstalledPackages(0).mapNotNull { pi ->
                    val ai = pi.applicationInfo ?: return@mapNotNull null
                    val isSys = (ai.flags and (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP)) != 0
                    val vc = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) pi.longVersionCode
                    else @Suppress("DEPRECATION") pi.versionCode.toLong()
                    val label = try {
                        pm.getApplicationLabel(ai).toString().trim()
                    } catch (_: Throwable) {
                        pi.packageName
                    }
                    InstalledAppInput(
                        packageName = pi.packageName,
                        label = label,
                        versionCode = vc,
                        versionName = pi.versionName.orEmpty(),
                        isSystemApp = isSys
                    )
                }
            } catch (_: Throwable) {
                emptyList()
            }
            val blocked = try {
                WhitelistManager(context).allDecisions()
                    .filterValues { it == WhitelistManager.STATE_BLOCK }
                    .keys
            } catch (_: Throwable) {
                emptySet()
            }
            val ovs = PublicStoreClient.getAllAppSourceOverrides(context)
            val cached = HashMap<String, RemoteAppRelease>()
            for (pkg in (offered.map { it.packageName } + installed.map { it.packageName }).distinct()) {
                PublicStoreClient.readCachedRelease(context, pkg)?.let { cached[pkg] = it }
            }
            Triple(Triple(noNet, open, offered), Triple(installed, blocked, ovs), cached)
        }
        isNoInternet = loaded.first.first
        storeOpen = loaded.first.second
        offeredApps = loaded.first.third
        installedApps = loaded.second.first
        blockedPkgs = loaded.second.second
        overrides = loaded.second.third
        for ((k, v) in loaded.third) remoteCache[k] = v
    }

    val rows = remember(
        storeOpen, offeredApps, installedApps, remoteCache.toMap(),
        blockedPkgs, globalSource, overrides, queueState.tasks
    ) {
        PublicStorePolicy.buildStoreRows(
            storeOpen = storeOpen,
            offeredApps = offeredApps,
            installedApps = installedApps,
            remoteByPkg = remoteCache.toMap(),
            blockedPackages = blockedPkgs,
            globalSource = globalSource,
            overridesByPkg = overrides,
            taskByPkg = queueState.tasks
        )
    }

    fun checkUpdatesNow(force: Boolean) {
        if (checkingUpdates || isNoInternet) return
        checkingUpdates = true
        scope.launch {
            val targets = rows
                .filter { it.effectiveSource == GlobalSource.PUBLIC_SERVERS }
                .take(40)
                .map { it.packageName }
            withContext(Dispatchers.IO) {
                for (pkg in targets) {
                    val found = PublicStoreClient.probeLatest(context, pkg, forceRefresh = force)
                    if (found != null) {
                        withContext(Dispatchers.Main) {
                            remoteCache[pkg] = found
                        }
                    }
                }
            }
            checkingUpdates = false
            Toast.makeText(context, context.getString(R.string.store_refresh_done), Toast.LENGTH_SHORT).show()
        }
    }

    val updateRows = remember(rows) { rows.filter { it.status == StoreRowStatus.UPDATE_AVAILABLE } }
    val filteredRows = remember(rows, query, filter) {
        val q = query.trim().lowercase()
        rows.filter { row ->
            val matchesFilter = when (filter) {
                StoreFilter.ALL -> true
                StoreFilter.UPDATES -> row.status == StoreRowStatus.UPDATE_AVAILABLE
                StoreFilter.INSTALLED -> row.isInstalled
                StoreFilter.AVAILABLE -> !row.isInstalled
            }
            val matchesQuery = q.isEmpty() ||
                row.label.lowercase().contains(q) ||
                row.packageName.lowercase().contains(q)
            matchesFilter && matchesQuery
        }
    }

    if (showIconsDialog) {
        var storeIconOn by remember { mutableStateOf(LauncherIconsManager.isStoreIconUserVisible(context)) }
        var verifyIconOn by remember { mutableStateOf(LauncherIconsManager.isGoogleVerifyIconUserVisible(context)) }
        AlertDialog(
            onDismissRequest = { showIconsDialog = false },
            containerColor = mk.surface,
            shape = RoundedCornerShape(28.dp),
            title = {
                Text(
                    stringResource(R.string.home_icons_title),
                    color = mk.ink,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(stringResource(R.string.store_app_label), color = mk.ink, fontSize = 14.sp, modifier = Modifier.weight(1f))
                        Switch(
                            checked = storeIconOn,
                            onCheckedChange = {
                                storeIconOn = it
                                LauncherIconsManager.setStoreIconUserVisible(context, it)
                            },
                            colors = mikudSwitchColors()
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(stringResource(R.string.widget_verify_label), color = mk.ink, fontSize = 14.sp, modifier = Modifier.weight(1f))
                        Switch(
                            checked = verifyIconOn,
                            onCheckedChange = {
                                verifyIconOn = it
                                LauncherIconsManager.setGoogleVerifyIconUserVisible(context, it)
                            },
                            colors = mikudSwitchColors()
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showIconsDialog = false }) {
                    Text(stringResource(R.string.ui_close), color = mk.acc, fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    queueState.fallbackPrompt?.let { prompt ->
        AlertDialog(
            onDismissRequest = { PublicStoreInstallManager.dismissFallbackPrompt() },
            containerColor = mk.surface,
            shape = RoundedCornerShape(28.dp),
            title = {
                Text(
                    text = prompt.label,
                    color = mk.ink,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = when (prompt.reason) {
                            PublicStoreInstallManager.FallbackReason.PAIRIP ->
                                stringResource(R.string.store_fallback_pairip)
                            PublicStoreInstallManager.FallbackReason.SIGNATURE_MISMATCH ->
                                stringResource(R.string.store_fallback_sig)
                            PublicStoreInstallManager.FallbackReason.MIRROR_UNAVAILABLE ->
                                stringResource(R.string.store_fallback_unavailable)
                            PublicStoreInstallManager.FallbackReason.INSTALL_FAILED ->
                                stringResource(R.string.store_fallback_failed)
                        },
                        color = mk.ink,
                        fontSize = 14.sp
                    )
                    if (prompt.detail.isNotBlank()) {
                        Text(text = prompt.detail, color = mk.muted, fontSize = 12.sp)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        PublicStoreInstallManager.dismissFallbackPrompt()
                        launchSafePlay(prompt.packageName, prompt.label)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = mk.acc, contentColor = mk.onAcc),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text(stringResource(R.string.store_open_safe_play), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { PublicStoreInstallManager.dismissFallbackPrompt() }) {
                    Text(stringResource(R.string.ui_close), color = mk.muted)
                }
            }
        )
    }

    detailRow?.let { row ->
        var rowOverride by remember(row.packageName) { mutableStateOf(row.sourceOverride) }
        AlertDialog(
            onDismissRequest = { detailRow = null },
            containerColor = mk.surface,
            shape = RoundedCornerShape(28.dp),
            title = {
                Column {
                    Text(row.label, color = mk.ink, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    Text(row.packageName, color = mk.muted, fontSize = 11.sp)
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (row.isInstalled) {
                            MikudStatusPill(
                                text = "v${row.installedVersionName.ifBlank { row.installedVersionCode.toString() }}",
                                containerColor = mk.surfaceSub,
                                contentColor = mk.ink
                            )
                        }
                        if (row.access == PlayStoreCatalog.ACCESS_NO_WEB) {
                            MikudStatusPill(
                                text = stringResource(R.string.store_access_noweb),
                                containerColor = mk.warnSoft,
                                contentColor = mk.warn
                            )
                        }
                        row.remote?.let { rel ->
                            MikudStatusPill(
                                text = "${rel.source.displayName} ${rel.versionName.ifBlank { "" }}".trim(),
                                containerColor = mk.accSoft,
                                contentColor = mk.accText
                            )
                        }
                    }

                    Text(
                        stringResource(R.string.store_source_per_app),
                        color = mk.muted,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    val ovLabels = listOf(
                        0 to stringResource(R.string.store_source_default),
                        1 to stringResource(R.string.store_source_public_short),
                        2 to stringResource(R.string.store_source_play_short)
                    )
                    val ovIdx = when (rowOverride) {
                        AppSourceOverride.INHERIT -> 0
                        AppSourceOverride.PUBLIC_SERVERS -> 1
                        AppSourceOverride.SAFE_PLAY_GUARD -> 2
                    }
                    MikudSegmentedBar(
                        options = ovLabels,
                        selected = ovIdx,
                        onSelect = { idx ->
                            val next = when (idx) {
                                1 -> AppSourceOverride.PUBLIC_SERVERS
                                2 -> AppSourceOverride.SAFE_PLAY_GUARD
                                else -> AppSourceOverride.INHERIT
                            }
                            rowOverride = next
                            PublicStoreClient.setAppSourceOverride(context, row.packageName, next)
                            overrides = overrides.toMutableMap().apply {
                                if (next == AppSourceOverride.INHERIT) remove(row.packageName) else put(row.packageName, next)
                            }
                        }
                    )

                    FilledTonalButton(
                        onClick = {
                            scope.launch {
                                val found = withContext(Dispatchers.IO) {
                                    PublicStoreClient.probeLatest(context, row.packageName, forceRefresh = true)
                                }
                                if (found != null) {
                                    remoteCache[row.packageName] = found
                                    Toast.makeText(
                                        context,
                                        "${found.source.displayName}: ${found.versionName.ifBlank { found.versionCode.toString() }}",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                } else {
                                    Toast.makeText(context, context.getString(R.string.store_fallback_unavailable), Toast.LENGTH_SHORT).show()
                                }
                            }
                        },
                        enabled = !isNoInternet,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.store_check_update_now))
                    }

                    OutlinedButton(
                        onClick = {
                            detailRow = null
                            launchSafePlay(row.packageName, row.label)
                        },
                        enabled = !isNoInternet,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.Security, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.store_open_safe_play))
                    }
                }
            },
            confirmButton = {
                if (row.isInstalled) {
                    TextButton(
                        onClick = {
                            detailRow = null
                            try {
                                val intent = context.packageManager.getLaunchIntentForPackage(row.packageName)
                                if (intent != null) context.startActivity(intent)
                            } catch (_: Throwable) {}
                        }
                    ) {
                        Text(stringResource(R.string.store_open_app), color = mk.acc, fontWeight = FontWeight.Bold)
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { detailRow = null }) {
                    Text(stringResource(R.string.ui_close), color = mk.muted)
                }
            }
        )
    }

    Scaffold(
        containerColor = mk.bg,
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.ui_close), tint = mk.ink)
                    }
                },
                title = {
                    Column {
                        Text(
                            stringResource(R.string.store_app_label),
                            color = mk.ink,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 20.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (globalSource == GlobalSource.PUBLIC_SERVERS) {
                                stringResource(R.string.store_mirrors_subtitle)
                            } else {
                                stringResource(R.string.store_source_play_short)
                            },
                            color = mk.muted,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = mk.bg),
                actions = {
                    IconButton(onClick = { showIconsDialog = true }) {
                        Icon(Icons.Rounded.Home, contentDescription = stringResource(R.string.home_icons_title), tint = mk.muted)
                    }
                    IconButton(onClick = { MikudMode.toggle(context) }) {
                        Icon(
                            if (mk.isDark) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                            contentDescription = stringResource(R.string.ui_toggle_theme),
                            tint = mk.muted
                        )
                    }
                    IconButton(onClick = { checkUpdatesNow(force = true) }, enabled = !checkingUpdates && !isNoInternet) {
                        if (checkingUpdates) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = mk.acc)
                        } else {
                            Icon(Icons.Rounded.Refresh, contentDescription = stringResource(R.string.store_check_updates), tint = mk.acc)
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (isNoInternet) {
                item {
                    Surface(
                        color = mk.warnSoft,
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(Icons.Rounded.WifiOff, contentDescription = null, tint = mk.warn)
                            Text(
                                text = stringResource(R.string.store_no_internet_banner),
                                color = mk.warn,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            } else if (!storeOpen) {
                item {
                    Surface(
                        color = mk.surfaceSub,
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(Icons.Rounded.ShoppingBag, contentDescription = null, tint = mk.acc)
                            Text(
                                text = stringResource(R.string.store_closed_updates_only),
                                color = mk.ink,
                                fontSize = 12.sp
                            )
                        }
                    }
                }
            }

            item {
                MikudSegmentedBar(
                    options = listOf(
                        0 to stringResource(R.string.store_source_public),
                        1 to stringResource(R.string.store_source_play_short)
                    ),
                    selected = if (globalSource == GlobalSource.PUBLIC_SERVERS) 0 else 1,
                    onSelect = { idx ->
                        val next = if (idx == 0) GlobalSource.PUBLIC_SERVERS else GlobalSource.SAFE_PLAY_GUARD
                        globalSource = next
                        PublicStoreClient.setGlobalSource(context, next)
                    }
                )
            }

            item {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text(stringResource(R.string.store_search_hint), fontSize = 14.sp) },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = mk.muted) },
                    trailingIcon = if (query.isNotEmpty()) {
                        {
                            IconButton(onClick = { query = "" }) {
                                Icon(Icons.Rounded.Close, contentDescription = null, tint = mk.muted)
                            }
                        }
                    } else null,
                    singleLine = true,
                    shape = RoundedCornerShape(18.dp),
                    colors = mikudTextFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MikudFilterChip(
                        label = stringResource(R.string.store_filter_all, rows.size),
                        selected = filter == StoreFilter.ALL,
                        onClick = { filter = StoreFilter.ALL }
                    )
                    MikudFilterChip(
                        label = stringResource(R.string.store_filter_updates, updateRows.size),
                        selected = filter == StoreFilter.UPDATES,
                        onClick = { filter = StoreFilter.UPDATES }
                    )
                    MikudFilterChip(
                        label = stringResource(R.string.store_filter_installed),
                        selected = filter == StoreFilter.INSTALLED,
                        onClick = { filter = StoreFilter.INSTALLED }
                    )
                    MikudFilterChip(
                        label = stringResource(R.string.store_filter_available),
                        selected = filter == StoreFilter.AVAILABLE,
                        onClick = { filter = StoreFilter.AVAILABLE }
                    )
                }
            }

            if (updateRows.isNotEmpty() && !isNoInternet) {
                item {
                    Button(
                        onClick = {
                            val items = updateRows
                                .filter { it.effectiveSource == GlobalSource.PUBLIC_SERVERS }
                                .map { Triple(it.packageName, it.label, it.remote) }
                            if (items.isNotEmpty()) {
                                PublicStoreInstallManager.enqueueAllUpdates(context, items)
                            } else {
                                updateRows.firstOrNull()?.let { launchSafePlay(it.packageName, it.label) }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = mk.acc, contentColor = mk.onAcc),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.SystemUpdate, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            stringResource(R.string.store_update_all, updateRows.size),
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            if (filteredRows.isEmpty()) {
                item {
                    MikudCard(cornerRadius = 22.dp) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.ShoppingBag, contentDescription = null, tint = mk.muted, modifier = Modifier.size(32.dp))
                            Text(
                                text = stringResource(R.string.store_empty),
                                color = mk.muted,
                                fontSize = 14.sp
                            )
                        }
                    }
                }
            } else {
                items(filteredRows, key = { it.packageName }) { row ->
                    LaunchedEffect(row.packageName, row.isInstalled) {
                        if (row.isInstalled && !iconCache.containsKey(row.packageName)) {
                            iconCache[row.packageName] = withContext(Dispatchers.IO) {
                                loadAppIconBitmap(context, row.packageName)
                            }
                        }
                    }
                    StoreAppRow(
                        row = row,
                        icon = iconCache[row.packageName],
                        isNoInternet = isNoInternet,
                        onRowClick = { detailRow = row },
                        onActionClick = {
                            if (isNoInternet) return@StoreAppRow
                            when (row.status) {
                                StoreRowStatus.INSTALLING, StoreRowStatus.QUEUED -> {
                                    PublicStoreInstallManager.cancel(row.packageName)
                                }
                                StoreRowStatus.NEEDS_PLAY_FALLBACK -> {
                                    launchSafePlay(row.packageName, row.label)
                                }
                                StoreRowStatus.INSTALLED -> {
                                    try {
                                        val intent = context.packageManager.getLaunchIntentForPackage(row.packageName)
                                        if (intent != null) context.startActivity(intent)
                                    } catch (_: Throwable) {}
                                }
                                StoreRowStatus.UPDATE_AVAILABLE, StoreRowStatus.AVAILABLE, StoreRowStatus.FAILED -> {
                                    if (row.effectiveSource == GlobalSource.SAFE_PLAY_GUARD) {
                                        launchSafePlay(row.packageName, row.label)
                                    } else {
                                        PublicStoreInstallManager.enqueue(context, row.packageName, row.label, row.remote)
                                    }
                                }
                            }
                        }
                    )
                }
            }
            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun StoreAppRow(
    row: StoreRowModel,
    icon: ImageBitmap?,
    isNoInternet: Boolean,
    onRowClick: () -> Unit,
    onActionClick: () -> Unit
) {
    val mk = mikudColors()
    MikudCard(
        cornerRadius = 22.dp,
        modifier = Modifier.clickable(onClick = onRowClick)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (icon != null) {
                    Image(
                        bitmap = icon,
                        contentDescription = row.label,
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(mk.accSoft),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = row.label.firstOrNull()?.uppercase() ?: "?",
                            color = mk.accText,
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = row.label,
                        color = mk.ink,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val verLine = buildString {
                        if (row.isInstalled) {
                            append("v")
                            append(row.installedVersionName.ifBlank { row.installedVersionCode.toString() })
                        } else {
                            append(row.packageName)
                        }
                        if (row.remote != null && row.status == StoreRowStatus.UPDATE_AVAILABLE && row.remote.versionName.isNotBlank()) {
                            append(" -> v")
                            append(row.remote.versionName)
                        }
                    }
                    Text(
                        text = verLine,
                        color = mk.muted,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        val badgeText = when {
                            row.effectiveSource == GlobalSource.SAFE_PLAY_GUARD -> stringResource(R.string.store_source_play_short)
                            row.remote != null -> row.remote.source.displayName
                            else -> stringResource(R.string.store_source_public_short)
                        }
                        Text(
                            text = badgeText,
                            color = mk.acc,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(mk.accSoft)
                                .padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                        if (row.access == PlayStoreCatalog.ACCESS_NO_WEB) {
                            Text(
                                text = stringResource(R.string.store_access_noweb),
                                color = mk.warn,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(mk.warnSoft)
                                    .padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                when (row.status) {
                    StoreRowStatus.INSTALLING, StoreRowStatus.QUEUED -> {
                        OutlinedButton(
                            onClick = onActionClick,
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(stringResource(R.string.ui_dash_cancel), fontSize = 12.sp)
                        }
                    }
                    StoreRowStatus.NEEDS_PLAY_FALLBACK -> {
                        Button(
                            onClick = onActionClick,
                            enabled = !isNoInternet,
                            colors = ButtonDefaults.buttonColors(containerColor = mk.warn, contentColor = mk.surface),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(stringResource(R.string.store_btn_play), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    StoreRowStatus.UPDATE_AVAILABLE -> {
                        Button(
                            onClick = onActionClick,
                            enabled = !isNoInternet,
                            colors = ButtonDefaults.buttonColors(containerColor = mk.acc, contentColor = mk.onAcc),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(stringResource(R.string.store_btn_update), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    StoreRowStatus.AVAILABLE, StoreRowStatus.FAILED -> {
                        Button(
                            onClick = onActionClick,
                            enabled = !isNoInternet,
                            colors = ButtonDefaults.buttonColors(containerColor = mk.acc, contentColor = mk.onAcc),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Rounded.CloudDownload, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.store_btn_install), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    StoreRowStatus.INSTALLED -> {
                        FilledTonalButton(
                            onClick = onActionClick,
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(stringResource(R.string.store_open_app), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            if (row.status == StoreRowStatus.INSTALLING || row.status == StoreRowStatus.QUEUED) {
                Spacer(Modifier.height(10.dp))
                if (row.status == StoreRowStatus.INSTALLING) {
                    LinearProgressIndicator(
                        progress = { (row.progressPercent / 100f).coerceIn(0.05f, 1f) },
                        color = mk.acc,
                        trackColor = mk.surfaceSub,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(RoundedCornerShape(999.dp))
                    )
                } else {
                    LinearProgressIndicator(
                        color = mk.acc,
                        trackColor = mk.surfaceSub,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(RoundedCornerShape(999.dp))
                    )
                }
                if (row.statusMessage.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "${row.statusMessage} (${row.progressPercent}%)",
                        color = mk.muted,
                        fontSize = 11.sp
                    )
                }
            } else if (row.status == StoreRowStatus.FAILED && row.statusMessage.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(text = row.statusMessage, color = mk.danger, fontSize = 11.sp)
            }
        }
    }
}

private fun loadAppIconBitmap(context: Context, packageName: String): ImageBitmap? = try {
    val drawable = context.packageManager.getApplicationIcon(packageName)
    drawableToBitmap(drawable)?.asImageBitmap()
} catch (_: Throwable) {
    null
}

private fun drawableToBitmap(drawable: Drawable): Bitmap? = try {
    if (drawable is BitmapDrawable && drawable.bitmap != null) {
        drawable.bitmap
    } else {
        val w = drawable.intrinsicWidth.coerceAtLeast(1).coerceAtMost(144)
        val h = drawable.intrinsicHeight.coerceAtLeast(1).coerceAtMost(144)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        drawable.setBounds(0, 0, canvas.width, canvas.height)
        drawable.draw(canvas)
        bmp
    }
} catch (_: Throwable) {
    null
}
