package org.mikud.app.ui.store

import android.content.Context
import android.content.pm.ApplicationInfo
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.mikud.app.R
import org.mikud.app.mdm.DefaultStoreCatalog.Category
import org.mikud.app.mdm.EnrollmentProfiles
import org.mikud.app.mdm.LauncherIconsManager
import org.mikud.app.mdm.PlayStoreCatalog
import org.mikud.app.mdm.PlayStoreManager
import org.mikud.app.mdm.PolicyManager
import org.mikud.app.mdm.WhitelistManager
import org.mikud.app.store.LocalStoreApkRepository
import org.mikud.app.store.PublicStoreClient
import org.mikud.app.store.PublicStoreInstallManager
import org.mikud.app.store.PublicStorePolicy
import org.mikud.app.store.PublicStorePolicy.InstalledAppInput
import org.mikud.app.store.PublicStorePolicy.RemoteAppRelease
import org.mikud.app.store.PublicStorePolicy.StoreErrorKind
import org.mikud.app.store.PublicStorePolicy.StoreRowModel
import org.mikud.app.store.PublicStorePolicy.StoreRowStatus
import org.mikud.app.store.StoreAppIcon
import org.mikud.app.ui.theme.MikudCard
import org.mikud.app.ui.theme.MikudFilterChip
import org.mikud.app.ui.theme.MikudM3Theme
import org.mikud.app.ui.theme.MikudMode
import org.mikud.app.ui.theme.MikudStatusPill
import org.mikud.app.ui.theme.MikudTonalCard
import org.mikud.app.ui.theme.mikudColors
import org.mikud.app.ui.theme.mikudTextFieldColors
import org.mikud.app.util.LocaleManager
import java.util.Locale

/**
 * Standalone, PIN-free Mikud Storefront downloading strictly from independent public servers
 * (APKPure, F-Droid, IzzyOnDroid, Aptoide) with real app icons, categories, featured carousel,
 * and zero Google Play direct downloads.
 */
class MikudStoreActivity : ComponentActivity() {

    companion object {
        // Kept for callers referencing these hooks safely.
        fun shouldReturnToStore(): Boolean = false
        fun clearSafePlayReturn() {}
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
}

private enum class StoreFilter { ALL, UPDATES, INSTALLED }

@Composable
internal fun categoryLabel(cat: Category): String = when (cat) {
    Category.TRANSPORT -> stringResource(R.string.store_cat_transport)
    Category.BANKING -> stringResource(R.string.store_cat_banking)
    Category.HEALTH -> stringResource(R.string.store_cat_health)
    Category.GOVERNMENT -> stringResource(R.string.store_cat_gov)
    Category.JEWISH -> stringResource(R.string.store_cat_jewish)
    Category.UTILITIES -> stringResource(R.string.store_cat_utilities)
    Category.WORK -> stringResource(R.string.store_cat_work)
    Category.MEDIA -> stringResource(R.string.store_cat_media)
    Category.SHOPPING -> stringResource(R.string.store_cat_shopping)
    Category.MESSAGING -> stringResource(R.string.store_cat_messaging)
}

@Composable
private fun localizedStoreError(kind: StoreErrorKind, fallback: String): String = when (kind) {
    StoreErrorKind.PAIRIP -> stringResource(R.string.store_err_pairip)
    StoreErrorKind.SIGNATURE_MISMATCH -> stringResource(R.string.store_err_sig)
    StoreErrorKind.NOT_FOUND -> stringResource(R.string.store_err_not_found)
    StoreErrorKind.NO_INTERNET -> stringResource(R.string.store_no_internet_banner)
    StoreErrorKind.DOWNGRADE -> stringResource(R.string.store_err_downgrade)
    StoreErrorKind.POLICY_BLOCKED -> stringResource(R.string.store_err_policy)
    StoreErrorKind.INSTALL_FAILED -> fallback.ifBlank { stringResource(R.string.store_err_failed) }
    StoreErrorKind.NONE -> fallback
}

private fun formatFileSizeMb(bytes: Long): String {
    if (bytes <= 0L) return ""
    val mb = bytes / (1024.0 * 1024.0)
    return if (mb >= 1.0) String.format(Locale.US, "%.1f MB", mb)
    else "${(bytes / 1024L).coerceAtLeast(1L)} KB"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MikudStoreScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val mk = mikudColors()
    val scope = rememberCoroutineScope()
    val queueState by PublicStoreInstallManager.state.collectAsState()
    val isHebrew = remember { LocaleManager.effectiveLanguageCode(context) != LocaleManager.LANG_EN }

    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(StoreFilter.ALL) }
    var selectedCategory by remember { mutableStateOf<Category?>(null) }
    var checkingUpdates by remember { mutableStateOf(false) }
    var refreshTick by remember { mutableIntStateOf(0) }
    var detailRow by remember { mutableStateOf<StoreRowModel?>(null) }
    var showIconsDialog by remember { mutableStateOf(false) }

    val remoteCache = remember { mutableStateMapOf<String, RemoteAppRelease>() }
    var installedApps by remember { mutableStateOf<List<InstalledAppInput>>(emptyList()) }
    var offeredApps by remember { mutableStateOf<List<PlayStoreCatalog.StoreApp>>(emptyList()) }
    var localEntriesByPkg by remember { mutableStateOf<Map<String, LocalStoreApkRepository.LocalApkEntry>>(emptyMap()) }
    var pendingVerifyEntry by remember { mutableStateOf<LocalStoreApkRepository.LocalApkEntry?>(null) }
    var blockedPkgs by remember { mutableStateOf<Set<String>>(emptySet()) }
    var storeOpen by remember { mutableStateOf(false) }
    var storeMode by remember { mutableStateOf(PlayStoreCatalog.MODE_CLOSED) }
    var isNoInternet by remember { mutableStateOf(false) }

    val verifyApkPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        val entry = pendingVerifyEntry
        pendingVerifyEntry = null
        if (uri == null || entry == null) return@rememberLauncherForActivityResult
        scope.launch {
            val verified = withContext(Dispatchers.IO) {
                LocalStoreApkRepository.verifyAndPrepareFile(context, entry.packageName, uri)
            }
            when (verified) {
                is LocalStoreApkRepository.VerifyResult.Ready -> {
                    PublicStoreInstallManager.installLocalFile(
                        context = context,
                        packageName = entry.packageName,
                        label = entry.label,
                        file = verified.preparedFile,
                        deleteAfter = true
                    )
                }
                is LocalStoreApkRepository.VerifyResult.Error -> {
                    Toast.makeText(
                        context,
                        context.getString(R.string.store_upload_error_toast, verified.message),
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }
    }

    fun handleLocalInstallAction(entry: LocalStoreApkRepository.LocalApkEntry) {
        when (entry.mode) {
            LocalStoreApkRepository.Mode.HOSTED_FILE -> {
                scope.launch {
                    val file = withContext(Dispatchers.IO) {
                        LocalStoreApkRepository.getHostedFile(context, entry.packageName)
                    }
                    if (file != null) {
                        PublicStoreInstallManager.installLocalFile(
                            context = context,
                            packageName = entry.packageName,
                            label = entry.label,
                            file = file,
                            deleteAfter = false
                        )
                    } else {
                        Toast.makeText(
                            context,
                            context.getString(R.string.store_upload_error_toast, context.getString(R.string.store_err_not_found)),
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            }
            LocalStoreApkRepository.Mode.ALLOW_ONLY -> {
                pendingVerifyEntry = entry
                try {
                    verifyApkPicker.launch(
                        arrayOf(
                            "application/vnd.android.package-archive",
                            "application/octet-stream",
                            "application/zip",
                            "*/*"
                        )
                    )
                } catch (t: Throwable) {
                    pendingVerifyEntry = null
                    Toast.makeText(
                        context,
                        context.getString(R.string.store_upload_error_toast, t.message ?: "Error"),
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
    }

    LaunchedEffect(refreshTick, queueState.completedCount) {
        val loaded = withContext(Dispatchers.IO) {
            val policy = PolicyManager(context)
            val noNet = policy.getNetworkMode() == EnrollmentProfiles.NetworkMode.NONE
            val mode = PlayStoreManager.mode(context)
            val open = PlayStoreCatalog.isOpen(mode)
            val offered = if (open) PlayStoreManager.offered(context) else emptyList()
            val localMap = offered
                .filter { PlayStoreManager.isLocalStoreApk(context, it.packageName) }
                .mapNotNull { app -> LocalStoreApkRepository.get(context, app.packageName)?.let { app.packageName to it } }
                .toMap()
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
            val cached = HashMap<String, RemoteAppRelease>()
            for (pkg in (offered.map { it.packageName } + installed.map { it.packageName }).distinct()) {
                PublicStoreClient.readCachedRelease(context, pkg)?.let { cached[pkg] = it }
            }
            Pair(
                Triple(Triple(noNet, mode, open), Triple(offered, installed, blocked), cached),
                localMap
            )
        }
        val main = loaded.first
        isNoInternet = main.first.first
        storeMode = main.first.second
        storeOpen = main.first.third
        offeredApps = main.second.first
        installedApps = main.second.second
        blockedPkgs = main.second.third
        localEntriesByPkg = loaded.second
        for ((k, v) in main.third) remoteCache[k] = v
    }

    val rows = remember(storeOpen, offeredApps, installedApps, remoteCache.toMap(), blockedPkgs, queueState.tasks, isHebrew) {
        PublicStorePolicy.buildStoreRows(
            storeOpen = storeOpen,
            offeredApps = offeredApps,
            installedApps = installedApps,
            remoteByPkg = remoteCache.toMap(),
            blockedPackages = blockedPkgs,
            taskByPkg = queueState.tasks,
            isHebrew = isHebrew
        )
    }

    val availableCategories = remember(rows) {
        rows.map { it.category }.distinct()
    }

    fun checkUpdatesNow(force: Boolean) {
        if (checkingUpdates || isNoInternet) return
        checkingUpdates = true
        scope.launch {
            val targets = rows
                .filter { localEntriesByPkg[it.packageName]?.mode != LocalStoreApkRepository.Mode.HOSTED_FILE }
                .take(40)
                .map { it.packageName }
            withContext(Dispatchers.IO) {
                for (pkg in targets) {
                    val found = PublicStoreClient.probeLatest(context, pkg, forceRefresh = force)
                    if (found != null) {
                        withContext(Dispatchers.Main) { remoteCache[pkg] = found }
                    }
                }
            }
            checkingUpdates = false
            Toast.makeText(context, context.getString(R.string.store_refresh_done), Toast.LENGTH_SHORT).show()
        }
    }

    val updateRows = remember(rows) { rows.filter { it.status == StoreRowStatus.UPDATE_AVAILABLE } }
    val featuredRows = remember(rows) {
        rows.filter { it.status == StoreRowStatus.AVAILABLE }.take(12)
    }

    val filteredRows = remember(rows, query, filter, selectedCategory) {
        val q = query.trim().lowercase(Locale.ROOT)
        rows.filter { row ->
            val matchesFilter = when (filter) {
                StoreFilter.ALL -> true
                StoreFilter.UPDATES -> row.status == StoreRowStatus.UPDATE_AVAILABLE
                StoreFilter.INSTALLED -> row.isInstalled
            }
            val matchesCat = selectedCategory == null || row.category == selectedCategory
            val matchesQuery = q.isEmpty() ||
                row.label.lowercase(Locale.ROOT).contains(q) ||
                row.developer.lowercase(Locale.ROOT).contains(q) ||
                row.packageName.lowercase(Locale.ROOT).contains(q)
            matchesFilter && matchesCat && matchesQuery
        }
    }

    val modePillLabel = when (storeMode) {
        PlayStoreCatalog.MODE_KOSHER -> stringResource(R.string.store_mode_kosher_short)
        PlayStoreCatalog.MODE_KOSHER_NIVUT -> stringResource(R.string.store_mode_kosher_nivut)
        PlayStoreCatalog.MODE_KOSHER_MUSIC -> stringResource(R.string.store_mode_kosher_music)
        PlayStoreCatalog.MODE_KOSHER_NIVUT_MUSIC -> stringResource(R.string.store_mode_kosher_nivut_music)
        PlayStoreCatalog.MODE_COMPLETE_NO_WA -> stringResource(R.string.store_mode_complete_no_wa)
        PlayStoreCatalog.MODE_COMPLETE -> stringResource(R.string.store_mode_complete)
        PlayStoreCatalog.MODE_CUSTOM -> stringResource(R.string.store_mode_custom_short)
        else -> stringResource(R.string.store_mode_closed_short)
    }

    if (showIconsDialog) {
        val pinSupported = remember { LauncherIconsManager.isRequestPinShortcutSupported(context) }
        AlertDialog(
            onDismissRequest = { showIconsDialog = false },
            containerColor = mk.surface,
            shape = RoundedCornerShape(28.dp),
            title = {
                Text(stringResource(R.string.home_icons_title), color = mk.ink, fontWeight = FontWeight.Bold, fontSize = 18.sp)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(stringResource(R.string.store_shortcut_pin_store), color = mk.ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            Text(stringResource(R.string.store_shortcut_pin_store_sub), color = mk.muted, fontSize = 11.5.sp, lineHeight = 15.sp)
                        }
                        FilledTonalButton(
                            onClick = {
                                if (!LauncherIconsManager.isRequestPinShortcutSupported(context)) {
                                    Toast.makeText(context, context.getString(R.string.store_shortcut_unsupported), Toast.LENGTH_SHORT).show()
                                } else {
                                    val ok = LauncherIconsManager.requestPinStoreShortcut(context)
                                    Toast.makeText(
                                        context,
                                        context.getString(if (ok) R.string.store_shortcut_pinned_toast else R.string.store_shortcut_unsupported),
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            },
                            enabled = pinSupported && LauncherIconsManager.canPinStoreShortcut(context),
                            colors = ButtonDefaults.filledTonalButtonColors(containerColor = mk.accSoft, contentColor = mk.accText),
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Rounded.PushPin, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                    }
                    HorizontalDivider(color = mk.line, thickness = 0.8.dp)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(stringResource(R.string.store_shortcut_pin_verify), color = mk.ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            Text(stringResource(R.string.store_shortcut_pin_verify_sub), color = mk.muted, fontSize = 11.5.sp, lineHeight = 15.sp)
                        }
                        FilledTonalButton(
                            onClick = {
                                if (!LauncherIconsManager.isRequestPinShortcutSupported(context)) {
                                    Toast.makeText(context, context.getString(R.string.store_shortcut_unsupported), Toast.LENGTH_SHORT).show()
                                } else {
                                    val ok = LauncherIconsManager.requestPinGoogleVerifyShortcut(context)
                                    Toast.makeText(
                                        context,
                                        context.getString(if (ok) R.string.store_shortcut_pinned_toast else R.string.store_shortcut_unsupported),
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            },
                            enabled = pinSupported && LauncherIconsManager.canPinGoogleVerifyShortcut(context),
                            colors = ButtonDefaults.filledTonalButtonColors(containerColor = mk.accSoft, contentColor = mk.accText),
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Rounded.PushPin, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                    }
                    if (!pinSupported) {
                        Text(
                            text = stringResource(R.string.store_shortcut_unsupported),
                            color = mk.muted,
                            fontSize = 11.5.sp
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

    detailRow?.let { row ->
        val localEntry = localEntriesByPkg[row.packageName]
        AlertDialog(
            onDismissRequest = { detailRow = null },
            containerColor = mk.surface,
            shape = RoundedCornerShape(28.dp),
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    StoreAppIcon(
                        packageName = row.packageName,
                        label = row.label,
                        category = row.category,
                        isInstalled = row.isInstalled,
                        iconUrl = row.iconUrl,
                        allowNetwork = !isNoInternet,
                        size = 64.dp,
                        cornerRadius = 18.dp
                    )
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(row.label, color = mk.ink, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        if (row.developer.isNotBlank()) {
                            Text(row.developer, color = mk.acc, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Text(categoryLabel(row.category), color = mk.muted, fontSize = 11.sp)
                    }
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (row.reviewStars > 0.0) {
                            MikudStatusPill(
                                text = String.format(Locale.US, "★ %.1f", row.reviewStars),
                                containerColor = mk.warnSoft,
                                contentColor = mk.warn
                            )
                        }
                        val sizeText = formatFileSizeMb(row.fileSize)
                        if (sizeText.isNotBlank()) {
                            MikudStatusPill(text = sizeText, containerColor = mk.surfaceSub, contentColor = mk.ink)
                        }
                        if (row.isInstalled) {
                            MikudStatusPill(
                                text = "v${row.installedVersionName.ifBlank { row.installedVersionCode.toString() }}",
                                containerColor = mk.okSoft,
                                contentColor = mk.okText
                            )
                        }
                        localEntry?.let { entry ->
                            MikudStatusPill(
                                text = stringResource(
                                    if (entry.mode == LocalStoreApkRepository.Mode.HOSTED_FILE) {
                                        R.string.store_upload_local_badge_hosted
                                    } else {
                                        R.string.store_upload_local_badge_allow
                                    }
                                ),
                                containerColor = mk.accSoft,
                                contentColor = mk.accText
                            )
                        }
                        row.remote?.let { rel ->
                            MikudStatusPill(
                                text = "${rel.source.displayName} ${rel.versionName}".trim(),
                                containerColor = mk.accSoft,
                                contentColor = mk.accText
                            )
                        }
                        if (row.access == PlayStoreCatalog.ACCESS_NO_WEB) {
                            MikudStatusPill(
                                text = stringResource(R.string.store_access_noweb),
                                containerColor = mk.warnSoft,
                                contentColor = mk.warn
                            )
                        }
                    }

                    if (row.description.isNotBlank()) {
                        Text(row.description, color = mk.ink, fontSize = 13.sp, lineHeight = 18.sp)
                    }

                    if (row.status == StoreRowStatus.FAILED) {
                        MikudTonalCard(containerColor = mk.dangerSoft, cornerRadius = 14.dp) {
                            Text(
                                text = localizedStoreError(row.errorKind, row.statusMessage),
                                color = mk.dangerText,
                                fontSize = 12.sp,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    FilledTonalButton(
                        onClick = {
                            scope.launch {
                                val found = withContext(Dispatchers.IO) {
                                    PublicStoreClient.probeLatest(context, row.packageName, forceRefresh = true)
                                }
                                if (found != null) {
                                    remoteCache[row.packageName] = found
                                    detailRow = rows.firstOrNull { it.packageName == row.packageName } ?: detailRow
                                    Toast.makeText(
                                        context,
                                        "${found.source.displayName}: ${found.versionName.ifBlank { found.versionCode.toString() }}",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                } else {
                                    Toast.makeText(context, context.getString(R.string.store_err_not_found), Toast.LENGTH_SHORT).show()
                                }
                            }
                        },
                        enabled = !isNoInternet && localEntry?.mode != LocalStoreApkRepository.Mode.HOSTED_FILE,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.store_check_update_now))
                    }

                    Text(
                        text = row.packageName,
                        color = mk.muted.copy(alpha = 0.7f),
                        fontSize = 10.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        detailRow = null
                        if (row.status == StoreRowStatus.INSTALLED) {
                            try {
                                val intent = context.packageManager.getLaunchIntentForPackage(row.packageName)
                                if (intent != null) context.startActivity(intent)
                            } catch (_: Throwable) {}
                        } else if (localEntry != null) {
                            handleLocalInstallAction(localEntry)
                        } else if (!isNoInternet) {
                            PublicStoreInstallManager.enqueue(context, row.packageName, row.label, row.remote)
                        }
                    },
                    enabled = row.status == StoreRowStatus.INSTALLED || localEntry != null || !isNoInternet,
                    colors = ButtonDefaults.buttonColors(containerColor = mk.acc, contentColor = mk.onAcc),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text(
                        text = when {
                            row.status == StoreRowStatus.INSTALLED -> stringResource(R.string.store_open_app)
                            localEntry?.mode == LocalStoreApkRepository.Mode.HOSTED_FILE -> stringResource(R.string.store_upload_install_now)
                            localEntry?.mode == LocalStoreApkRepository.Mode.ALLOW_ONLY -> stringResource(R.string.store_upload_verify_pick)
                            row.status == StoreRowStatus.UPDATE_AVAILABLE -> stringResource(R.string.store_btn_update)
                            row.status == StoreRowStatus.FAILED -> stringResource(R.string.store_btn_retry)
                            else -> stringResource(R.string.store_btn_install)
                        },
                        fontWeight = FontWeight.Bold
                    )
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
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(11.dp))
                                .background(mk.accSoft),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.ShoppingBag, contentDescription = null, tint = mk.acc, modifier = Modifier.size(19.dp))
                        }
                        Column {
                            Text(
                                stringResource(R.string.store_app_label),
                                color = mk.ink,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 18.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "$modePillLabel · ${stringResource(R.string.store_mirrors_subtitle)}",
                                color = mk.muted,
                                fontSize = 10.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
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
                            CircularProgressIndicator(modifier = Modifier.size(19.dp), strokeWidth = 2.dp, color = mk.acc)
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
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (isNoInternet) {
                item {
                    Surface(color = mk.warnSoft, shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(Icons.Rounded.WifiOff, contentDescription = null, tint = mk.warn)
                            Text(stringResource(R.string.store_no_internet_banner), color = mk.warn, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                }
            } else if (!storeOpen) {
                item {
                    Surface(color = mk.surfaceSub, shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(Icons.Rounded.ShoppingBag, contentDescription = null, tint = mk.acc)
                            Text(stringResource(R.string.store_closed_updates_only), color = mk.ink, fontSize = 12.sp)
                        }
                    }
                }
            }

            // Pill Search Bar (App Store look)
            item {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text(stringResource(R.string.store_search_hint), fontSize = 14.sp, maxLines = 1) },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = mk.muted) },
                    trailingIcon = if (query.isNotEmpty()) {
                        {
                            IconButton(onClick = { query = "" }) {
                                Icon(Icons.Rounded.Close, contentDescription = null, tint = mk.muted)
                            }
                        }
                    } else null,
                    singleLine = true,
                    shape = RoundedCornerShape(999.dp),
                    colors = mikudTextFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // Updates Available Banner with mini icons + Update All button
            if (updateRows.isNotEmpty() && !isNoInternet) {
                item {
                    MikudTonalCard(containerColor = mk.accSoft, cornerRadius = 22.dp) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(modifier = Modifier.width((28 + (updateRows.take(4).size - 1) * 18).dp).height(34.dp)) {
                                    updateRows.take(4).forEachIndexed { idx, up ->
                                        StoreAppIcon(
                                            packageName = up.packageName,
                                            label = up.label,
                                            category = up.category,
                                            isInstalled = true,
                                            iconUrl = up.iconUrl,
                                            allowNetwork = false,
                                            size = 32.dp,
                                            cornerRadius = 10.dp,
                                            modifier = Modifier.offset(x = (idx * 18).dp)
                                        )
                                    }
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.store_filter_updates, updateRows.size),
                                        color = mk.accText,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 14.sp
                                    )
                                    Text(
                                        text = stringResource(R.string.store_mirrors_subtitle),
                                        color = mk.accText.copy(alpha = 0.78f),
                                        fontSize = 11.sp
                                    )
                                }
                                Button(
                                    onClick = {
                                        val items = updateRows.map { Triple(it.packageName, it.label, it.remote) }
                                        PublicStoreInstallManager.enqueueAllUpdates(context, items)
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = mk.acc, contentColor = mk.onAcc),
                                    shape = RoundedCornerShape(999.dp),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                                ) {
                                    Icon(Icons.Rounded.SystemUpdate, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(5.dp))
                                    Text(stringResource(R.string.store_update_all, updateRows.size), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }

            // Status & Category filter chips
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MikudFilterChip(
                        label = stringResource(R.string.store_filter_all, rows.size),
                        selected = filter == StoreFilter.ALL && selectedCategory == null,
                        onClick = { filter = StoreFilter.ALL; selectedCategory = null }
                    )
                    if (updateRows.isNotEmpty()) {
                        MikudFilterChip(
                            label = stringResource(R.string.store_filter_updates, updateRows.size),
                            selected = filter == StoreFilter.UPDATES,
                            onClick = {
                                filter = if (filter == StoreFilter.UPDATES) StoreFilter.ALL else StoreFilter.UPDATES
                                selectedCategory = null
                            }
                        )
                    }
                    MikudFilterChip(
                        label = stringResource(R.string.store_filter_installed),
                        selected = filter == StoreFilter.INSTALLED,
                        onClick = {
                            filter = if (filter == StoreFilter.INSTALLED) StoreFilter.ALL else StoreFilter.INSTALLED
                            selectedCategory = null
                        }
                    )
                    availableCategories.forEach { cat ->
                        MikudFilterChip(
                            label = categoryLabel(cat),
                            selected = selectedCategory == cat,
                            onClick = {
                                filter = StoreFilter.ALL
                                selectedCategory = if (selectedCategory == cat) null else cat
                            }
                        )
                    }
                }
            }

            // Featured Horizontal Storefront Carousel
            if (query.isBlank() && filter == StoreFilter.ALL && selectedCategory == null && featuredRows.isNotEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = stringResource(R.string.store_featured_title),
                            color = mk.ink,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 16.sp,
                            modifier = Modifier.padding(top = 4.dp, start = 2.dp)
                        )
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            contentPadding = PaddingValues(end = 6.dp)
                        ) {
                            items(featuredRows, key = { "feat_${it.packageName}" }) { row ->
                                val localEntry = localEntriesByPkg[row.packageName]
                                FeaturedStoreCard(
                                    row = row,
                                    isNoInternet = isNoInternet,
                                    localMode = localEntry?.mode,
                                    onCardClick = { detailRow = row },
                                    onInstallClick = {
                                        if (localEntry != null) {
                                            handleLocalInstallAction(localEntry)
                                        } else if (!isNoInternet) {
                                            PublicStoreInstallManager.enqueue(context, row.packageName, row.label, row.remote)
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }

            // Section header before list
            item {
                Text(
                    text = if (selectedCategory != null) categoryLabel(selectedCategory!!)
                    else when (filter) {
                        StoreFilter.UPDATES -> stringResource(R.string.store_filter_updates, filteredRows.size)
                        StoreFilter.INSTALLED -> stringResource(R.string.store_filter_installed)
                        StoreFilter.ALL -> stringResource(R.string.store_filter_all, filteredRows.size)
                    },
                    color = mk.ink,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 16.sp,
                    modifier = Modifier.padding(top = 6.dp, start = 2.dp)
                )
            }

            if (filteredRows.isEmpty()) {
                item {
                    MikudCard(cornerRadius = 22.dp) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.ShoppingBag, contentDescription = null, tint = mk.muted, modifier = Modifier.size(34.dp))
                            Text(stringResource(R.string.store_empty), color = mk.muted, fontSize = 14.sp)
                        }
                    }
                }
            } else {
                items(filteredRows, key = { it.packageName }) { row ->
                    val localEntry = localEntriesByPkg[row.packageName]
                    StoreAppRow(
                        row = row,
                        isNoInternet = isNoInternet,
                        localMode = localEntry?.mode,
                        onRowClick = { detailRow = row },
                        onActionClick = {
                            if (isNoInternet && localEntry == null && row.status != StoreRowStatus.INSTALLED) return@StoreAppRow
                            when (row.status) {
                                StoreRowStatus.INSTALLING, StoreRowStatus.QUEUED -> {
                                    PublicStoreInstallManager.cancel(row.packageName)
                                }
                                StoreRowStatus.INSTALLED -> {
                                    try {
                                        val intent = context.packageManager.getLaunchIntentForPackage(row.packageName)
                                        if (intent != null) context.startActivity(intent)
                                    } catch (_: Throwable) {}
                                }
                                StoreRowStatus.UPDATE_AVAILABLE, StoreRowStatus.AVAILABLE, StoreRowStatus.FAILED -> {
                                    if (localEntry != null) {
                                        handleLocalInstallAction(localEntry)
                                    } else {
                                        PublicStoreInstallManager.enqueue(context, row.packageName, row.label, row.remote)
                                    }
                                }
                            }
                        }
                    )
                }
            }
            item { Spacer(Modifier.height(18.dp)) }
        }
    }
}

@Composable
private fun FeaturedStoreCard(
    row: StoreRowModel,
    isNoInternet: Boolean,
    localMode: LocalStoreApkRepository.Mode?,
    onCardClick: () -> Unit,
    onInstallClick: () -> Unit
) {
    val mk = mikudColors()
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = mk.surface,
        shadowElevation = if (mk.isDark) 0.dp else 1.dp,
        modifier = Modifier
            .width(142.dp)
            .clip(RoundedCornerShape(22.dp))
            .clickable(onClick = onCardClick)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            StoreAppIcon(
                packageName = row.packageName,
                label = row.label,
                category = row.category,
                isInstalled = row.isInstalled,
                iconUrl = row.iconUrl,
                allowNetwork = !isNoInternet,
                size = 64.dp,
                cornerRadius = 18.dp
            )
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = row.label,
                    color = mk.ink,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = row.developer.ifBlank { categoryLabel(row.category) },
                    color = mk.muted,
                    fontSize = 10.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
            }
            if (row.reviewStars > 0.0) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Icon(Icons.Rounded.Star, contentDescription = null, tint = Color(0xFFF59E0B), modifier = Modifier.size(12.dp))
                    Text(String.format(Locale.US, "%.1f", row.reviewStars), color = mk.muted, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold)
                }
            }
            Button(
                onClick = onInstallClick,
                enabled = !isNoInternet || localMode != null,
                colors = ButtonDefaults.buttonColors(containerColor = mk.accSoft, contentColor = mk.accText),
                shape = RoundedCornerShape(999.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                modifier = Modifier.fillMaxWidth().height(32.dp)
            ) {
                val btnText = when (localMode) {
                    LocalStoreApkRepository.Mode.HOSTED_FILE -> stringResource(R.string.store_upload_install_now)
                    LocalStoreApkRepository.Mode.ALLOW_ONLY -> stringResource(R.string.store_upload_verify_pick)
                    null -> stringResource(R.string.store_btn_install)
                }
                Text(btnText, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun StoreAppRow(
    row: StoreRowModel,
    isNoInternet: Boolean,
    localMode: LocalStoreApkRepository.Mode?,
    onRowClick: () -> Unit,
    onActionClick: () -> Unit
) {
    val mk = mikudColors()
    val actionEnabled = !isNoInternet || localMode != null
    MikudCard(
        cornerRadius = 22.dp,
        modifier = Modifier.clickable(onClick = onRowClick)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                StoreAppIcon(
                    packageName = row.packageName,
                    label = row.label,
                    category = row.category,
                    isInstalled = row.isInstalled,
                    iconUrl = row.iconUrl,
                    allowNetwork = !isNoInternet,
                    size = 56.dp,
                    cornerRadius = 15.dp
                )

                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = row.label,
                        color = mk.ink,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val metaParts = buildList {
                        add(row.developer.ifBlank { categoryLabel(row.category) })
                        if (row.isInstalled) {
                            add("v${row.installedVersionName.ifBlank { row.installedVersionCode.toString() }}")
                        }
                        val sz = formatFileSizeMb(row.fileSize)
                        if (sz.isNotBlank()) add(sz)
                    }
                    Text(
                        text = metaParts.joinToString(" · "),
                        color = mk.muted,
                        fontSize = 11.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(top = 1.dp)
                    ) {
                        if (row.reviewStars > 0.0) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                Icon(Icons.Rounded.Star, contentDescription = null, tint = Color(0xFFF59E0B), modifier = Modifier.size(12.dp))
                                Text(String.format(Locale.US, "%.1f", row.reviewStars), color = mk.ink, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                        localMode?.let { mode ->
                            Text(
                                text = stringResource(
                                    if (mode == LocalStoreApkRepository.Mode.HOSTED_FILE) {
                                        R.string.store_upload_local_badge_hosted
                                    } else {
                                        R.string.store_upload_local_badge_allow
                                    }
                                ),
                                color = mk.accText,
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(mk.accSoft)
                                    .padding(horizontal = 7.dp, vertical = 1.5.dp)
                            )
                        }
                        row.remote?.let { rel ->
                            Text(
                                text = rel.source.displayName,
                                color = mk.acc,
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(mk.accSoft)
                                    .padding(horizontal = 7.dp, vertical = 1.5.dp)
                            )
                        }
                        if (row.access == PlayStoreCatalog.ACCESS_NO_WEB) {
                            Text(
                                text = stringResource(R.string.store_access_noweb),
                                color = mk.warn,
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(mk.warnSoft)
                                    .padding(horizontal = 7.dp, vertical = 1.5.dp)
                            )
                        }
                    }
                }

                when (row.status) {
                    StoreRowStatus.INSTALLING, StoreRowStatus.QUEUED -> {
                        OutlinedButton(
                            onClick = onActionClick,
                            shape = RoundedCornerShape(999.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(stringResource(R.string.ui_dash_cancel), fontSize = 11.5.sp, maxLines = 1)
                        }
                    }
                    StoreRowStatus.UPDATE_AVAILABLE -> {
                        Button(
                            onClick = onActionClick,
                            enabled = actionEnabled,
                            colors = ButtonDefaults.buttonColors(containerColor = mk.acc, contentColor = mk.onAcc),
                            shape = RoundedCornerShape(999.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                        ) {
                            val label = when (localMode) {
                                LocalStoreApkRepository.Mode.HOSTED_FILE -> stringResource(R.string.store_upload_install_now)
                                LocalStoreApkRepository.Mode.ALLOW_ONLY -> stringResource(R.string.store_upload_verify_pick)
                                null -> stringResource(R.string.store_btn_update)
                            }
                            Text(label, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                    }
                    StoreRowStatus.FAILED -> {
                        Button(
                            onClick = onActionClick,
                            enabled = actionEnabled,
                            colors = ButtonDefaults.buttonColors(containerColor = mk.dangerSoft, contentColor = mk.dangerText),
                            shape = RoundedCornerShape(999.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            val label = when (localMode) {
                                LocalStoreApkRepository.Mode.HOSTED_FILE -> stringResource(R.string.store_upload_install_now)
                                LocalStoreApkRepository.Mode.ALLOW_ONLY -> stringResource(R.string.store_upload_verify_pick)
                                null -> stringResource(R.string.store_btn_retry)
                            }
                            Text(label, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                    }
                    StoreRowStatus.AVAILABLE -> {
                        Button(
                            onClick = onActionClick,
                            enabled = actionEnabled,
                            colors = ButtonDefaults.buttonColors(containerColor = mk.acc, contentColor = mk.onAcc),
                            shape = RoundedCornerShape(999.dp),
                            contentPadding = PaddingValues(horizontal = 13.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Rounded.CloudDownload, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            val label = when (localMode) {
                                LocalStoreApkRepository.Mode.HOSTED_FILE -> stringResource(R.string.store_upload_install_now)
                                LocalStoreApkRepository.Mode.ALLOW_ONLY -> stringResource(R.string.store_upload_verify_pick)
                                null -> stringResource(R.string.store_btn_install)
                            }
                            Text(label, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                    }
                    StoreRowStatus.INSTALLED -> {
                        FilledTonalButton(
                            onClick = onActionClick,
                            shape = RoundedCornerShape(999.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                        ) {
                            Text(stringResource(R.string.store_open_app), fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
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
                    Text("${row.statusMessage} (${row.progressPercent}%)", color = mk.muted, fontSize = 10.5.sp)
                }
            } else if (row.status == StoreRowStatus.FAILED) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = localizedStoreError(row.errorKind, row.statusMessage),
                    color = mk.danger,
                    fontSize = 11.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
