package org.mikud.app.ui.dashboard

import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Policy
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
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
import org.mikud.app.dns.DomainSafety
import org.mikud.app.mdm.AppController
import org.mikud.app.mdm.AppInfoData
import org.mikud.app.mdm.WhitelistBackupStore
import org.mikud.app.mdm.WhitelistCatalogIo
import org.mikud.app.mdm.WhitelistCatalogIo.DeviceWhitelistCatalog
import org.mikud.app.mdm.WhitelistCatalogIo.WhitelistAppEntry
import org.mikud.app.mdm.WhitelistManager
import org.mikud.app.ui.ltr
import org.mikud.app.ui.theme.MikudCard
import org.mikud.app.ui.theme.MikudIconBadge
import org.mikud.app.ui.theme.MikudSearchField
import org.mikud.app.ui.theme.MikudStatusPill
import org.mikud.app.ui.theme.MikudTonalCard
import org.mikud.app.ui.theme.mikudColors
import org.mikud.app.ui.theme.mikudSwitchColors
import org.mikud.app.ui.theme.mikudTextFieldColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Per-device Whitelist management view, restyled in Google Material You.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WhitelistTabContent(
    context: Context,
    onDisableWhitelist: () -> Unit = {},
) {
    val mk = mikudColors()
    val scope = rememberCoroutineScope()
    val wl = remember { WhitelistManager(context) }
    val backupStore = remember { WhitelistBackupStore(context) }

    var simulation by remember { mutableStateOf(wl.isSimulation()) }
    var sharedCdn by remember { mutableStateOf(wl.isSharedCdnAllowed()) }
    var catalog by remember { mutableStateOf(wl.getDeviceCatalog()) }
    var hasCustomCatalog by remember { mutableStateOf(wl.hasSavedDeviceCatalog()) }
    var domainCount by remember { mutableIntStateOf(wl.ruleCount()) }
    var audit by remember { mutableStateOf(WhitelistManager.auditSnapshot()) }

    var innerTab by remember { mutableIntStateOf(0) } // 0 = Apps, 1 = Phone, 2 = Blocked
    var searchQuery by remember { mutableStateOf("") }
    var appFilter by remember { mutableStateOf("all") }
    var expandedApps by remember { mutableStateOf(setOf<String>()) }

    var globalAllowSearch by remember { mutableStateOf("") }
    var globalBlockSearch by remember { mutableStateOf("") }
    var globalAllowInput by remember { mutableStateOf("") }
    var globalBlockInput by remember { mutableStateOf("") }
    var auditSearch by remember { mutableStateOf("") }

    var editingApp by remember { mutableStateOf<WhitelistAppEntry?>(null) }
    var isCreatingApp by remember { mutableStateOf(false) }
    var showBackupsDialog by remember { mutableStateOf(false) }
    var confirmStrictDialog by remember { mutableStateOf(false) }
    var confirmResetDialog by remember { mutableStateOf(false) }
    var confirmDisableDialog by remember { mutableStateOf(false) }
    var auditPickAppDomain by remember { mutableStateOf<String?>(null) }
    var pendingCatalogImport by remember { mutableStateOf<WhitelistCatalogIo.CatalogParseResult?>(null) }
    var pendingListImport by remember { mutableStateOf<Pair<Boolean, WhitelistCatalogIo.DomainListParseResult>?>(null) }

    val installedApps = remember {
        try {
            AppController(context).getUserApps(loadIcon = false)
                .sortedBy { it.label.lowercase(Locale.ROOT) }
        } catch (_: Exception) {
            emptyList()
        }
    }
    val installedPkgs = remember(installedApps) { installedApps.map { it.packageName }.toSet() }

    fun refreshLocalState() {
        catalog = wl.getDeviceCatalog()
        hasCustomCatalog = wl.hasSavedDeviceCatalog()
        domainCount = wl.ruleCount()
        simulation = wl.isSimulation()
        sharedCdn = wl.isSharedCdnAllowed()
        audit = WhitelistManager.auditSnapshot()
    }

    fun persistCatalog(next: DeviceWhitelistCatalog, reason: String, toastMsg: String) {
        scope.launch {
            withContext(Dispatchers.IO) {
                wl.saveDeviceCatalog(next, reason = reason, createBackup = true)
            }
            refreshLocalState()
            Toast.makeText(context, toastMsg, Toast.LENGTH_SHORT).show()
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                audit = WhitelistManager.auditSnapshot()
                delay(3000)
            }
        }
    }

    fun readUriText(uri: Uri): String {
        val name = uri.toString().lowercase(Locale.ROOT)
        val mime = context.contentResolver.getType(uri)?.lowercase(Locale.ROOT) ?: ""
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: ByteArray(0)
        val isDocx = name.endsWith(".docx") || mime.contains("wordprocessingml") ||
            (bytes.size >= 4 && bytes[0] == 0x50.toByte() && bytes[1] == 0x4B.toByte())
        return if (isDocx) WhitelistCatalogIo.extractTextFromDocx(bytes) else bytes.toString(Charsets.UTF_8)
    }

    val importCatalogLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        DashboardActivity.isLaunchingInternalFlow = false
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val res = withContext(Dispatchers.IO) {
                try {
                    WhitelistCatalogIo.parseCatalogText(readUriText(uri))
                } catch (e: Exception) {
                    WhitelistCatalogIo.CatalogParseResult(false, null, error = e.message ?: context.getString(R.string.ui_wl_read_file_error))
                }
            }
            if (!res.ok || res.catalog == null) {
                Toast.makeText(context, res.error ?: context.getString(R.string.ui_wl_read_catalog_failed), Toast.LENGTH_LONG).show()
            } else {
                pendingCatalogImport = res
            }
        }
    }

    val exportCatalogLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        DashboardActivity.isLaunchingInternalFlow = false
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                try {
                    val txt = WhitelistCatalogIo.formatCatalogText(catalog, reason = "Exported from Mikud")
                    context.contentResolver.openOutputStream(uri)?.use { it.write(txt.toByteArray(Charsets.UTF_8)) }
                    true
                } catch (_: Exception) {
                    false
                }
            }
            Toast.makeText(context, if (ok) context.getString(R.string.ui_wl_catalog_downloaded) else context.getString(R.string.ui_wl_save_file_error), Toast.LENGTH_SHORT).show()
        }
    }

    val importGlobalAllowLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        DashboardActivity.isLaunchingInternalFlow = false
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val res = withContext(Dispatchers.IO) {
                try {
                    WhitelistCatalogIo.parseDomainListText(readUriText(uri), isAllow = true)
                } catch (_: Exception) {
                    null
                }
            }
            if (res == null) {
                Toast.makeText(context, context.getString(R.string.ui_wl_read_file_failed), Toast.LENGTH_LONG).show()
            } else {
                pendingListImport = true to res
            }
        }
    }

    val importGlobalBlockLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        DashboardActivity.isLaunchingInternalFlow = false
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val res = withContext(Dispatchers.IO) {
                try {
                    WhitelistCatalogIo.parseDomainListText(readUriText(uri), isAllow = false)
                } catch (_: Exception) {
                    null
                }
            }
            if (res == null) {
                Toast.makeText(context, context.getString(R.string.ui_wl_read_file_failed), Toast.LENGTH_LONG).show()
            } else {
                pendingListImport = false to res
            }
        }
    }

    val exportGlobalAllowLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        DashboardActivity.isLaunchingInternalFlow = false
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            withContext(Dispatchers.IO) {
                val txt = WhitelistCatalogIo.formatDomainListText(catalog.globalAllow, "Allowed for the whole phone")
                context.contentResolver.openOutputStream(uri)?.use { it.write(txt.toByteArray(Charsets.UTF_8)) }
            }
            Toast.makeText(context, context.getString(R.string.ui_wl_list_exported), Toast.LENGTH_SHORT).show()
        }
    }

    val exportGlobalBlockLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        DashboardActivity.isLaunchingInternalFlow = false
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            withContext(Dispatchers.IO) {
                val txt = WhitelistCatalogIo.formatDomainListText(catalog.globalBlock, "Blocked for the whole phone")
                context.contentResolver.openOutputStream(uri)?.use { it.write(txt.toByteArray(Charsets.UTF_8)) }
            }
            Toast.makeText(context, context.getString(R.string.ui_wl_list_exported), Toast.LENGTH_SHORT).show()
        }
    }

    // ── Dialogs ──

    if (confirmStrictDialog) {
        AlertDialog(
            onDismissRequest = { confirmStrictDialog = false },
            containerColor = mk.surface,
            shape = RoundedCornerShape(28.dp),
            title = { Text(stringResource(R.string.ui_wl_strict_title), color = mk.ink, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    stringResource(R.string.ui_wl_strict_text) + "\n\n" +
                        if (audit.isEmpty()) stringResource(R.string.ui_wl_strict_no_audit)
                        else stringResource(R.string.ui_wl_strict_audit, audit.size),
                    color = mk.muted,
                    fontSize = 13.sp,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        confirmStrictDialog = false
                        simulation = false
                        wl.setSimulation(false)
                        domainCount = wl.ruleCount()
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = mk.danger,
                        contentColor = if (mk.isDark) mk.onAcc else Color.White,
                    ),
                ) { Text(stringResource(R.string.ui_wl_strict_confirm), fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { confirmStrictDialog = false }) {
                    Text(stringResource(R.string.ui_cancel), color = mk.muted)
                }
            },
        )
    }

    if (confirmDisableDialog) {
        AlertDialog(
            onDismissRequest = { confirmDisableDialog = false },
            containerColor = mk.surface,
            shape = RoundedCornerShape(28.dp),
            title = { Text(stringResource(R.string.ui_wl_off_title), color = mk.ink, fontWeight = FontWeight.Bold) },
            text = { Text(stringResource(R.string.ui_wl_off_text), color = mk.muted, fontSize = 13.sp) },
            confirmButton = {
                Button(
                    onClick = {
                        confirmDisableDialog = false
                        onDisableWhitelist()
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = mk.acc, contentColor = mk.onAcc),
                ) { Text(stringResource(R.string.ui_wl_off_confirm), fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDisableDialog = false }) {
                    Text(stringResource(R.string.ui_cancel), color = mk.muted)
                }
            },
        )
    }

    if (confirmResetDialog) {
        AlertDialog(
            onDismissRequest = { confirmResetDialog = false },
            containerColor = mk.surface,
            shape = RoundedCornerShape(28.dp),
            title = { Text(stringResource(R.string.ui_wl_reset_title), color = mk.ink, fontWeight = FontWeight.Bold) },
            text = { Text(stringResource(R.string.ui_wl_reset_text), color = mk.muted, fontSize = 13.sp) },
            confirmButton = {
                Button(
                    onClick = {
                        confirmResetDialog = false
                        scope.launch {
                            withContext(Dispatchers.IO) { wl.resetDeviceCatalogToDefault() }
                            refreshLocalState()
                            Toast.makeText(context, context.getString(R.string.ui_wl_reset_done), Toast.LENGTH_SHORT).show()
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = mk.acc, contentColor = mk.onAcc),
                ) { Text(stringResource(R.string.ui_wl_reset_confirm), fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { confirmResetDialog = false }) {
                    Text(stringResource(R.string.ui_cancel), color = mk.muted)
                }
            },
        )
    }

    pendingCatalogImport?.let { imp ->
        val c = imp.catalog!!
        val st = WhitelistCatalogIo.stats(c)
        AlertDialog(
            onDismissRequest = { pendingCatalogImport = null },
            containerColor = mk.surface,
            shape = RoundedCornerShape(28.dp),
            title = { Text(stringResource(R.string.ui_wl_import_title), color = mk.ink, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        stringResource(
                            R.string.ui_wl_import_text,
                            st.appCount, st.appAllow, st.appBlock, st.globalAllow, st.globalBlock,
                        ),
                        color = mk.muted,
                        fontSize = 13.sp,
                    )
                    if (imp.warnings.isNotEmpty()) {
                        Text(
                            stringResource(R.string.ui_wl_import_warnings, imp.warnings.size, imp.warnings.take(4).joinToString(", ")),
                            color = mk.warn,
                            fontSize = 11.sp,
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingCatalogImport = null
                        persistCatalog(c, "import_txt_docx", context.getString(R.string.ui_wl_import_done))
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = mk.acc, contentColor = mk.onAcc),
                ) { Text(stringResource(R.string.ui_replace), fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { pendingCatalogImport = null }) {
                    Text(stringResource(R.string.ui_cancel), color = mk.muted)
                }
            },
        )
    }

    pendingListImport?.let { (isAllow, res) ->
        AlertDialog(
            onDismissRequest = { pendingListImport = null },
            containerColor = mk.surface,
            shape = RoundedCornerShape(28.dp),
            title = {
                Text(
                    stringResource(if (isAllow) R.string.ui_wl_replace_allowed_title else R.string.ui_wl_replace_blocked_title),
                    color = mk.ink,
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(stringResource(R.string.ui_wl_replace_text, res.domains.size), color = mk.muted, fontSize = 13.sp)
                    if (res.rejected.isNotEmpty()) {
                        Text(
                            stringResource(R.string.ui_wl_replace_rejected, res.rejected.size, res.rejected.take(4).joinToString { "${it.first} (${it.second})" }),
                            color = mk.warn,
                            fontSize = 11.sp,
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingListImport = null
                        val next = if (isAllow) catalog.copy(globalAllow = res.domains) else catalog.copy(globalBlock = res.domains)
                        persistCatalog(next, if (isAllow) "import_global_allow" else "import_global_block", context.getString(R.string.ui_wl_list_replaced))
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = mk.acc, contentColor = mk.onAcc),
                ) { Text(stringResource(R.string.ui_replace), fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { pendingListImport = null }) {
                    Text(stringResource(R.string.ui_cancel), color = mk.muted)
                }
            },
        )
    }

    editingApp?.let { target ->
        AppWhitelistEditorDialog(
            initial = target,
            isNew = isCreatingApp,
            installedApps = installedApps,
            onDismiss = {
                editingApp = null
                isCreatingApp = false
            },
            onDelete = if (isCreatingApp) null else {
                {
                    editingApp = null
                    val next = catalog.copy(apps = catalog.apps.filterNot { it.packageName == target.packageName })
                    persistCatalog(next, "delete_app_${target.packageName}", context.getString(R.string.ui_wl_app_removed))
                }
            },
            onSave = { updatedApp, rejectedMsgs ->
                editingApp = null
                isCreatingApp = false
                val others = catalog.apps.filterNot { it.packageName == updatedApp.packageName }
                val next = catalog.copy(apps = others + updatedApp)
                persistCatalog(next, "edit_app_${updatedApp.packageName}", context.getString(R.string.ui_wl_app_saved))
                if (rejectedMsgs.isNotEmpty()) {
                    Toast.makeText(context, context.getString(R.string.ui_wl_skipped_security, rejectedMsgs.take(3).joinToString()), Toast.LENGTH_LONG).show()
                }
            },
        )
    }

    if (showBackupsDialog) {
        WhitelistBackupsDialog(
            backupStore = backupStore,
            currentCatalog = catalog,
            onDismiss = { showBackupsDialog = false },
            onRestore = { restoredCat, meta ->
                showBackupsDialog = false
                persistCatalog(restoredCat, "restore_${meta.id}", context.getString(R.string.ui_wl_backup_restored))
            },
            onToast = { Toast.makeText(context, it, Toast.LENGTH_SHORT).show() },
        )
    }

    auditPickAppDomain?.let { domToAssign ->
        AuditPickAppDialog(
            domain = domToAssign,
            apps = catalog.apps,
            onDismiss = { auditPickAppDomain = null },
            onSelectApp = { app ->
                auditPickAppDomain = null
                val (clean, why) = DomainSafety.cleanAndValidateAllow(domToAssign)
                if (clean == null) {
                    Toast.makeText(context, context.getString(R.string.ui_wl_cannot_allow, why), Toast.LENGTH_LONG).show()
                    return@AuditPickAppDialog
                }
                val updatedApp = app.copy(
                    status = WhitelistCatalogIo.STATUS_ENABLED,
                    allow = (app.allow + clean).distinct().sorted(),
                    block = app.block.filterNot { it == clean },
                )
                val next = catalog.copy(apps = catalog.apps.map { if (it.packageName == app.packageName) updatedApp else it })
                persistCatalog(next, "audit_add_${app.packageName}", context.getString(R.string.ui_wl_added_to, app.label))
            },
        )
    }

    // ── Main content ──

    val catStats = WhitelistCatalogIo.stats(catalog)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Control card
        item {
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
                            icon = Icons.Rounded.Policy,
                            tint = mk.acc,
                            containerColor = mk.accSoft,
                            size = 40.dp,
                            cornerRadius = 14.dp,
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.ui_wl_title),
                                color = mk.ink,
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp,
                            )
                            Text(
                                text = stringResource(
                                    R.string.ui_wl_summary,
                                    catStats.enabledAppCount, catStats.appCount,
                                    catStats.globalAllow, catStats.globalBlock, domainCount,
                                ),
                                color = mk.muted,
                                fontSize = 11.5.sp,
                            )
                            Text(
                                text = stringResource(if (hasCustomCatalog) R.string.ui_wl_custom else R.string.ui_wl_default_catalog),
                                color = mk.muted,
                                fontSize = 11.sp,
                            )
                        }
                        TextButton(onClick = { confirmDisableDialog = true }) {
                            Text(stringResource(R.string.ui_wl_turn_off), color = mk.danger, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    HorizontalDivider(color = mk.line.copy(alpha = 0.7f), thickness = 0.6.dp)

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text(
                                text = stringResource(if (simulation) R.string.ui_wl_sim_on else R.string.ui_wl_strict_on),
                                color = if (simulation) mk.warn else mk.danger,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                            )
                            Text(
                                text = stringResource(if (simulation) R.string.ui_wl_sim_desc else R.string.ui_wl_strict_desc),
                                color = mk.muted,
                                fontSize = 11.5.sp,
                            )
                        }
                        Switch(
                            checked = !simulation,
                            colors = mikudSwitchColors(),
                            onCheckedChange = { wantStrict ->
                                if (wantStrict) {
                                    confirmStrictDialog = true
                                } else {
                                    simulation = true
                                    wl.setSimulation(true)
                                }
                            },
                        )
                    }

                    HorizontalDivider(color = mk.line.copy(alpha = 0.7f), thickness = 0.6.dp)

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text(stringResource(R.string.ui_wl_cdn), color = mk.ink, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                            Text(stringResource(R.string.ui_wl_cdn_desc), color = mk.muted, fontSize = 11.5.sp)
                        }
                        Switch(
                            checked = sharedCdn,
                            colors = mikudSwitchColors(),
                            onCheckedChange = {
                                sharedCdn = it
                                wl.setSharedCdnAllowed(it)
                                domainCount = wl.ruleCount()
                            },
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = {
                                isCreatingApp = true
                                editingApp = WhitelistAppEntry(packageName = "", label = "")
                            },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = mk.acc, contentColor = mk.onAcc),
                        ) {
                            Text(stringResource(R.string.ui_wl_new_app), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                        FilledTonalButton(
                            onClick = { showBackupsDialog = true },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.filledTonalButtonColors(containerColor = mk.surfaceSub, contentColor = mk.ink),
                        ) {
                            Text(stringResource(R.string.ui_wl_backups_btn), fontSize = 12.sp)
                        }
                        OutlinedButton(
                            onClick = {
                                DashboardActivity.isLaunchingInternalFlow = true
                                importCatalogLauncher.launch(arrayOf("text/plain", "application/vnd.openxmlformats-officedocument.wordprocessingml.document", "*/*"))
                            },
                            shape = RoundedCornerShape(12.dp),
                        ) { Text(stringResource(R.string.ui_wl_upload), color = mk.ink, fontSize = 12.sp) }

                        OutlinedButton(
                            onClick = {
                                DashboardActivity.isLaunchingInternalFlow = true
                                val ts = SimpleDateFormat("yyyy-MM-dd_HH-mm", Locale.US).format(Date())
                                exportCatalogLauncher.launch("mikud-domains-$ts.txt")
                            },
                            shape = RoundedCornerShape(12.dp),
                        ) { Text(stringResource(R.string.ui_wl_download), color = mk.ink, fontSize = 12.sp) }

                        OutlinedButton(
                            onClick = { confirmResetDialog = true },
                            shape = RoundedCornerShape(12.dp),
                        ) { Text(stringResource(R.string.ui_wl_default_btn), color = mk.ink, fontSize = 12.sp) }
                    }
                }
            }
        }

        // Inner sub-tabs (Apps / Whole phone / Blocked)
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(
                    0 to stringResource(R.string.ui_wl_tab_apps, catalog.apps.size),
                    1 to stringResource(R.string.ui_wl_tab_phone, catalog.globalAllow.size, catalog.globalBlock.size),
                    2 to stringResource(R.string.ui_wl_tab_blocked, audit.size),
                ).forEach { (idx, title) ->
                    val sel = innerTab == idx
                    FilterChip(
                        selected = sel,
                        onClick = { innerTab = idx },
                        label = { Text(title, fontSize = 12.sp, fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium) },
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
        }

        if (innerTab == 0) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    MikudSearchField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = stringResource(R.string.ui_wl_search),
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        listOf(
                            "all" to stringResource(R.string.ui_wl_filter_all),
                            "enabled" to stringResource(R.string.ui_wl_filter_enabled),
                            "disabled" to stringResource(R.string.ui_wl_filter_disabled),
                            "noweb" to stringResource(R.string.ui_wl_filter_noweb),
                            "installed" to stringResource(R.string.ui_wl_filter_installed),
                        ).forEach { (id, lbl) ->
                            val sel = appFilter == id
                            FilterChip(
                                selected = sel,
                                onClick = { appFilter = id },
                                label = { Text(lbl, fontSize = 11.5.sp) },
                                shape = RoundedCornerShape(999.dp),
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = mk.surface,
                                    labelColor = mk.muted,
                                    selectedContainerColor = mk.accSoft,
                                    selectedLabelColor = mk.accText,
                                ),
                            )
                        }
                    }
                }
            }

            val q = searchQuery.trim().lowercase(Locale.ROOT)
            val filteredApps = catalog.apps.filter { app ->
                val matchesSearch = q.isEmpty() ||
                    app.label.lowercase(Locale.ROOT).contains(q) ||
                    app.packageName.lowercase(Locale.ROOT).contains(q) ||
                    app.allow.any { it.contains(q) } ||
                    app.block.any { it.contains(q) }
                val matchesFilter = when (appFilter) {
                    "enabled" -> app.status == WhitelistCatalogIo.STATUS_ENABLED
                    "disabled" -> app.status != WhitelistCatalogIo.STATUS_ENABLED
                    "noweb" -> app.access == WhitelistCatalogIo.ACCESS_NOWEB
                    "installed" -> app.packageName in installedPkgs
                    else -> true
                }
                matchesSearch && matchesFilter
            }.sortedWith(compareBy<WhitelistAppEntry> { it.label.lowercase(Locale.ROOT) }.thenBy { it.packageName })

            if (filteredApps.isEmpty()) {
                item {
                    MikudTonalCard(cornerRadius = 18.dp) {
                        Text(
                            stringResource(R.string.ui_wl_no_match),
                            color = mk.muted,
                            fontSize = 13.sp,
                            modifier = Modifier.padding(18.dp),
                        )
                    }
                }
            } else {
                items(filteredApps, key = { it.packageName }) { app ->
                    val isExp = app.packageName in expandedApps
                    val isEnabled = app.status == WhitelistCatalogIo.STATUS_ENABLED
                    val isInstalled = app.packageName in installedPkgs
                    MikudCard(cornerRadius = 20.dp) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                    Text(app.label, color = mk.ink, fontWeight = FontWeight.Bold, fontSize = 14.5.sp)
                                    Text(
                                        app.packageName.ltr(),
                                        color = mk.muted,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 11.sp,
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        MikudStatusPill(
                                            text = stringResource(if (isEnabled) R.string.ui_wl_status_enabled else R.string.ui_wl_status_disabled),
                                            containerColor = if (isEnabled) mk.okSoft else mk.dangerSoft,
                                            contentColor = if (isEnabled) mk.okText else mk.dangerText,
                                        )
                                        if (app.access == WhitelistCatalogIo.ACCESS_NOWEB) {
                                            MikudStatusPill(
                                                text = stringResource(R.string.ui_wl_noweb_badge),
                                                containerColor = mk.warnSoft,
                                                contentColor = mk.warn,
                                            )
                                        }
                                        if (isInstalled) {
                                            MikudStatusPill(
                                                text = stringResource(R.string.ui_wl_installed_badge),
                                                containerColor = mk.surfaceSub,
                                                contentColor = mk.muted,
                                            )
                                        }
                                    }
                                }
                                Switch(
                                    checked = isEnabled,
                                    colors = mikudSwitchColors(),
                                    onCheckedChange = { checked ->
                                        val nextStatus = if (checked) WhitelistCatalogIo.STATUS_ENABLED else WhitelistCatalogIo.STATUS_DISABLED
                                        val next = catalog.copy(apps = catalog.apps.map {
                                            if (it.packageName == app.packageName) it.copy(status = nextStatus) else it
                                        })
                                        persistCatalog(
                                            next,
                                            "toggle_${app.packageName}",
                                            context.getString(if (checked) R.string.ui_wl_app_enabled_toast else R.string.ui_wl_app_disabled_toast),
                                        )
                                    },
                                )
                            }

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    stringResource(R.string.ui_wl_counts, app.allow.size, app.block.size),
                                    color = mk.muted,
                                    fontSize = 11.5.sp,
                                    modifier = Modifier.weight(1f),
                                )
                                TextButton(onClick = {
                                    expandedApps = if (isExp) expandedApps - app.packageName else expandedApps + app.packageName
                                }) {
                                    Text(stringResource(if (isExp) R.string.ui_wl_hide else R.string.ui_wl_domains), color = mk.muted, fontSize = 12.sp)
                                }
                                TextButton(onClick = {
                                    isCreatingApp = false
                                    editingApp = app
                                }) {
                                    Text(stringResource(R.string.ui_wl_edit), color = mk.acc, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }

                            AnimatedVisibility(visible = isExp) {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    if (app.allow.isNotEmpty()) {
                                        Text(stringResource(R.string.ui_wl_allowed_label), color = mk.ok, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                        Text(
                                            app.allow.joinToString(", "),
                                            color = mk.muted,
                                            fontFamily = FontFamily.Monospace,
                                            fontSize = 11.sp,
                                        )
                                    }
                                    if (app.block.isNotEmpty()) {
                                        Text(stringResource(R.string.ui_wl_blocked_label), color = mk.danger, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                        Text(
                                            app.block.joinToString(", "),
                                            color = mk.muted,
                                            fontFamily = FontFamily.Monospace,
                                            fontSize = 11.sp,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else if (innerTab == 1) {
            item {
                GlobalDomainBoxCard(
                    title = stringResource(R.string.ui_wl_global_allow_title, catalog.globalAllow.size),
                    hint = stringResource(R.string.ui_wl_global_allow_hint),
                    accentColor = mk.ok,
                    domains = catalog.globalAllow,
                    inputValue = globalAllowInput,
                    onInputChange = { globalAllowInput = it },
                    searchValue = globalAllowSearch,
                    onSearchChange = { globalAllowSearch = it },
                    onAdd = {
                        val res = WhitelistCatalogIo.parseDomainListText(globalAllowInput, isAllow = true)
                        if (res.domains.isEmpty()) {
                            val why = res.rejected.firstOrNull()?.let { "${it.first}: ${it.second}" } ?: context.getString(R.string.ui_wl_enter_domain)
                            Toast.makeText(context, why, Toast.LENGTH_LONG).show()
                        } else {
                            val added = res.domains
                            val next = catalog.copy(
                                globalAllow = (catalog.globalAllow + added).distinct().sorted(),
                                globalBlock = catalog.globalBlock.filterNot { it in added },
                            )
                            globalAllowInput = ""
                            persistCatalog(next, "add_global_allow", context.getString(R.string.ui_wl_domains_allowed_toast, added.size))
                            if (res.rejected.isNotEmpty()) {
                                Toast.makeText(context, context.getString(R.string.ui_wl_skipped, res.rejected.joinToString { it.first }), Toast.LENGTH_LONG).show()
                            }
                        }
                    },
                    onRemove = { dom ->
                        val next = catalog.copy(globalAllow = catalog.globalAllow.filterNot { it == dom })
                        persistCatalog(next, "remove_global_allow", context.getString(R.string.ui_wl_removed, dom))
                    },
                    onImportFile = {
                        DashboardActivity.isLaunchingInternalFlow = true
                        importGlobalAllowLauncher.launch(arrayOf("text/plain", "application/vnd.openxmlformats-officedocument.wordprocessingml.document", "*/*"))
                    },
                    onExportFile = {
                        DashboardActivity.isLaunchingInternalFlow = true
                        exportGlobalAllowLauncher.launch("mikud-allowed-phone.txt")
                    },
                )
            }
            item {
                GlobalDomainBoxCard(
                    title = stringResource(R.string.ui_wl_global_block_title, catalog.globalBlock.size),
                    hint = stringResource(R.string.ui_wl_global_block_hint),
                    accentColor = mk.danger,
                    domains = catalog.globalBlock,
                    inputValue = globalBlockInput,
                    onInputChange = { globalBlockInput = it },
                    searchValue = globalBlockSearch,
                    onSearchChange = { globalBlockSearch = it },
                    onAdd = {
                        val res = WhitelistCatalogIo.parseDomainListText(globalBlockInput, isAllow = false)
                        if (res.domains.isEmpty()) {
                            Toast.makeText(context, context.getString(R.string.ui_wl_enter_domain), Toast.LENGTH_SHORT).show()
                        } else {
                            val added = res.domains
                            val next = catalog.copy(
                                globalBlock = (catalog.globalBlock + added).distinct().sorted(),
                                globalAllow = catalog.globalAllow.filterNot { it in added },
                            )
                            globalBlockInput = ""
                            persistCatalog(next, "add_global_block", context.getString(R.string.ui_wl_domains_blocked_toast, added.size))
                        }
                    },
                    onRemove = { dom ->
                        val next = catalog.copy(globalBlock = catalog.globalBlock.filterNot { it == dom })
                        persistCatalog(next, "remove_global_block", context.getString(R.string.ui_wl_removed, dom))
                    },
                    onImportFile = {
                        DashboardActivity.isLaunchingInternalFlow = true
                        importGlobalBlockLauncher.launch(arrayOf("text/plain", "application/vnd.openxmlformats-officedocument.wordprocessingml.document", "*/*"))
                    },
                    onExportFile = {
                        DashboardActivity.isLaunchingInternalFlow = true
                        exportGlobalBlockLauncher.launch("mikud-blocked-phone.txt")
                    },
                )
            }
        } else {
            item {
                MikudCard(cornerRadius = 20.dp) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = stringResource(if (simulation) R.string.ui_wl_audit_sim else R.string.ui_wl_audit_title, audit.size),
                                color = mk.ink,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(onClick = {
                                WhitelistManager.clearAudit()
                                audit = emptyList()
                            }) { Text(stringResource(R.string.ui_wl_clear), color = mk.danger, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                        }
                        MikudSearchField(
                            value = auditSearch,
                            onValueChange = { auditSearch = it },
                            placeholder = stringResource(R.string.ui_wl_filter_domain),
                        )
                    }
                }
            }

            val aq = auditSearch.trim().lowercase(Locale.ROOT)
            val filteredAudit = audit.filter { aq.isEmpty() || it.first.contains(aq) }
            if (filteredAudit.isEmpty()) {
                item {
                    MikudTonalCard(cornerRadius = 18.dp) {
                        Text(
                            stringResource(R.string.ui_wl_audit_empty),
                            color = mk.muted,
                            fontSize = 13.sp,
                            modifier = Modifier.padding(18.dp),
                        )
                    }
                }
            } else {
                items(filteredAudit.take(150), key = { it.first }) { (dom, hits) ->
                    MikudCard(cornerRadius = 18.dp) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                dom.ltr(),
                                color = mk.ink,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(stringResource(R.string.ui_wl_attempts, hits), color = mk.muted, fontSize = 11.sp)
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                FilledTonalButton(
                                    onClick = { auditPickAppDomain = dom },
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    colors = ButtonDefaults.filledTonalButtonColors(containerColor = mk.accSoft, contentColor = mk.accText),
                                ) { Text(stringResource(R.string.ui_wl_plus_app), fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                                FilledTonalButton(
                                    onClick = {
                                        val (clean, why) = DomainSafety.cleanAndValidateAllow(dom)
                                        if (clean == null) {
                                            Toast.makeText(context, context.getString(R.string.ui_wl_cannot_allow, why), Toast.LENGTH_LONG).show()
                                        } else {
                                            val next = catalog.copy(
                                                globalAllow = (catalog.globalAllow + clean).distinct().sorted(),
                                                globalBlock = catalog.globalBlock.filterNot { it == clean },
                                            )
                                            persistCatalog(next, "audit_global_allow", context.getString(R.string.ui_wl_allowed_toast, clean))
                                        }
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    colors = ButtonDefaults.filledTonalButtonColors(containerColor = mk.okSoft, contentColor = mk.okText),
                                ) { Text(stringResource(R.string.ui_wl_allow_phone), fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                                FilledTonalButton(
                                    onClick = {
                                        val next = catalog.copy(
                                            globalBlock = (catalog.globalBlock + dom).distinct().sorted(),
                                            globalAllow = catalog.globalAllow.filterNot { it == dom },
                                        )
                                        persistCatalog(next, "audit_global_block", context.getString(R.string.ui_wl_blocked_toast, dom))
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    colors = ButtonDefaults.filledTonalButtonColors(containerColor = mk.dangerSoft, contentColor = mk.dangerText),
                                ) { Text(stringResource(R.string.ui_wl_forbid), fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(12.dp)) }
    }
}

@Composable
private fun GlobalDomainBoxCard(
    title: String,
    hint: String,
    accentColor: Color,
    domains: List<String>,
    inputValue: String,
    onInputChange: (String) -> Unit,
    searchValue: String,
    onSearchChange: (String) -> Unit,
    onAdd: () -> Unit,
    onRemove: (String) -> Unit,
    onImportFile: () -> Unit,
    onExportFile: () -> Unit,
) {
    val mk = mikudColors()
    val q = searchValue.trim().lowercase(Locale.ROOT)
    val visible = remember(domains, q) {
        if (q.isEmpty()) domains else domains.filter { it.contains(q) }
    }

    MikudCard(cornerRadius = 22.dp) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(title, color = accentColor, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            Text(hint, color = mk.muted, fontSize = 11.5.sp)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = inputValue,
                    onValueChange = onInputChange,
                    placeholder = { Text(stringResource(R.string.ui_wl_domain_placeholder)) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = mikudTextFieldColors(),
                    modifier = Modifier.weight(1f),
                )
                Button(
                    onClick = onAdd,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = accentColor,
                        contentColor = if (mk.isDark) mk.onAcc else Color.White,
                    ),
                ) { Icon(Icons.Rounded.Add, contentDescription = null) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onImportFile,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f),
                ) { Text(stringResource(R.string.ui_wl_upload), color = mk.ink, fontSize = 11.sp) }
                OutlinedButton(
                    onClick = onExportFile,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f),
                ) { Text(stringResource(R.string.ui_wl_export_txt), color = mk.ink, fontSize = 11.sp) }
            }
            MikudSearchField(
                value = searchValue,
                onValueChange = onSearchChange,
                placeholder = stringResource(R.string.ui_wl_search_list),
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 220.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                visible.take(150).forEach { dom ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(mk.surfaceSub, RoundedCornerShape(12.dp))
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(dom.ltr(), color = mk.ink, fontFamily = FontFamily.Monospace, fontSize = 12.sp, modifier = Modifier.weight(1f))
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = null,
                            tint = mk.danger,
                            modifier = Modifier
                                .size(22.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .clickable { onRemove(dom) }
                                .padding(2.dp),
                        )
                    }
                }
                if (visible.size > 150) {
                    Text(stringResource(R.string.ui_wl_more, visible.size - 150), color = mk.muted, fontSize = 11.sp)
                }
            }
        }
    }
}

@Composable
private fun AppWhitelistEditorDialog(
    initial: WhitelistAppEntry,
    isNew: Boolean,
    installedApps: List<AppInfoData>,
    onDismiss: () -> Unit,
    onDelete: (() -> Unit)?,
    onSave: (WhitelistAppEntry, List<String>) -> Unit,
) {
    val mk = mikudColors()
    var label by remember { mutableStateOf(initial.label) }
    var pkg by remember { mutableStateOf(initial.packageName) }
    var enabled by remember { mutableStateOf(initial.status == WhitelistCatalogIo.STATUS_ENABLED) }
    var noWeb by remember { mutableStateOf(initial.access == WhitelistCatalogIo.ACCESS_NOWEB) }
    var allowText by remember { mutableStateOf(initial.allow.joinToString("\n")) }
    var blockText by remember { mutableStateOf(initial.block.joinToString("\n")) }
    var errorMsg by remember { mutableStateOf("") }
    var pickInstalledMenu by remember { mutableStateOf(false) }
    val packageInvalidText = stringResource(R.string.ui_wl_package_invalid)

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = mk.surface,
        shape = RoundedCornerShape(28.dp),
        title = {
            Text(
                if (isNew) stringResource(R.string.ui_wl_editor_new) else stringResource(R.string.ui_wl_editor_edit, initial.label),
                color = mk.ink,
                fontWeight = FontWeight.Bold,
                fontSize = 17.sp,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (isNew && installedApps.isNotEmpty()) {
                    OutlinedButton(
                        onClick = { pickInstalledMenu = true },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(stringResource(R.string.ui_wl_pick_installed), color = mk.ink, fontSize = 12.sp)
                    }
                    DropdownMenu(
                        expanded = pickInstalledMenu,
                        onDismissRequest = { pickInstalledMenu = false },
                        modifier = Modifier
                            .background(mk.surface)
                            .heightIn(max = 280.dp),
                    ) {
                        installedApps.take(80).forEach { ia ->
                            DropdownMenuItem(
                                text = { Text("${ia.label} (${ia.packageName.ltr()})", color = mk.ink, fontSize = 12.sp) },
                                onClick = {
                                    pickInstalledMenu = false
                                    pkg = ia.packageName
                                    if (label.isBlank()) label = ia.label
                                },
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    label = { Text(stringResource(R.string.ui_wl_name)) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = mikudTextFieldColors(),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = pkg,
                    onValueChange = { pkg = it },
                    enabled = isNew,
                    label = { Text(stringResource(R.string.ui_wl_package_label)) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = mikudTextFieldColors(),
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = enabled,
                        onCheckedChange = { enabled = it },
                        colors = CheckboxDefaults.colors(checkedColor = mk.acc, checkmarkColor = mk.onAcc),
                    )
                    Text(stringResource(R.string.ui_wl_enabled_check), color = mk.ink, fontSize = 12.sp)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = noWeb,
                        onCheckedChange = { noWeb = it },
                        colors = CheckboxDefaults.colors(checkedColor = mk.acc, checkmarkColor = mk.onAcc),
                    )
                    Text(stringResource(R.string.ui_wl_noweb_check), color = mk.ink, fontSize = 12.sp)
                }
                OutlinedTextField(
                    value = allowText,
                    onValueChange = { allowText = it },
                    label = { Text(stringResource(R.string.ui_wl_allow_domains), color = mk.ok) },
                    minLines = 3,
                    maxLines = 6,
                    shape = RoundedCornerShape(14.dp),
                    colors = mikudTextFieldColors(),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = blockText,
                    onValueChange = { blockText = it },
                    label = { Text(stringResource(R.string.ui_wl_block_domains), color = mk.danger) },
                    minLines = 2,
                    maxLines = 5,
                    shape = RoundedCornerShape(14.dp),
                    colors = mikudTextFieldColors(),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (errorMsg.isNotEmpty()) {
                    Text(errorMsg, color = mk.danger, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
                if (onDelete != null) {
                    TextButton(onClick = onDelete) {
                        Text(stringResource(R.string.ui_wl_remove_app), color = mk.danger, fontSize = 12.sp)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanPkg = pkg.trim()
                    if (!Regex("^[a-zA-Z0-9_.]+$").matches(cleanPkg) || '.' !in cleanPkg) {
                        errorMsg = packageInvalidText
                        return@Button
                    }
                    val allowRes = WhitelistCatalogIo.parseDomainListText(allowText, isAllow = true)
                    val blockRes = WhitelistCatalogIo.parseDomainListText(blockText, isAllow = false)
                    val entry = WhitelistAppEntry(
                        packageName = cleanPkg,
                        label = label.trim().ifEmpty { cleanPkg },
                        status = if (enabled) WhitelistCatalogIo.STATUS_ENABLED else WhitelistCatalogIo.STATUS_DISABLED,
                        access = if (noWeb) WhitelistCatalogIo.ACCESS_NOWEB else WhitelistCatalogIo.ACCESS_DOMAINS,
                        allow = allowRes.domains,
                        block = blockRes.domains,
                    )
                    onSave(entry, allowRes.rejected.map { "${it.first} (${it.second})" })
                },
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = mk.acc, contentColor = mk.onAcc),
            ) { Text(stringResource(R.string.ui_save), fontWeight = FontWeight.Bold) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.ui_cancel), color = mk.muted) }
        },
    )
}

@Composable
private fun WhitelistBackupsDialog(
    backupStore: WhitelistBackupStore,
    currentCatalog: DeviceWhitelistCatalog,
    onDismiss: () -> Unit,
    onRestore: (DeviceWhitelistCatalog, WhitelistBackupStore.BackupMeta) -> Unit,
    onToast: (String) -> Unit,
) {
    val mk = mikudColors()
    var backups by remember { mutableStateOf(backupStore.list()) }
    var onlyFavs by remember { mutableStateOf(false) }
    val backupSavedText = stringResource(R.string.ui_wl_backup_saved)
    val backupUnreadableText = stringResource(R.string.ui_wl_backup_unreadable)
    var noteEditing by remember { mutableStateOf<WhitelistBackupStore.BackupMeta?>(null) }
    var noteDraft by remember { mutableStateOf("") }
    val sdf = remember { SimpleDateFormat("dd/MM/yy HH:mm", Locale.getDefault()) }

    if (noteEditing != null) {
        AlertDialog(
            onDismissRequest = { noteEditing = null },
            containerColor = mk.surface,
            shape = RoundedCornerShape(28.dp),
            title = { Text(stringResource(R.string.ui_wl_backup_note_title), color = mk.ink, fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = noteDraft,
                    onValueChange = { noteDraft = it },
                    placeholder = { Text(stringResource(R.string.ui_wl_backup_note_hint)) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = mikudTextFieldColors(),
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val m = noteEditing!!
                        backupStore.setNote(m.id, noteDraft)
                        backups = backupStore.list()
                        noteEditing = null
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = mk.acc, contentColor = mk.onAcc),
                ) { Text(stringResource(R.string.ui_save), fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { noteEditing = null }) {
                    Text(stringResource(R.string.ui_cancel), color = mk.muted)
                }
            },
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = mk.surface,
        shape = RoundedCornerShape(28.dp),
        title = {
            Text(stringResource(R.string.ui_wl_backups_title), color = mk.ink, fontWeight = FontWeight.Bold, fontSize = 17.sp)
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        onClick = {
                            backupStore.saveSnapshot(currentCatalog, reason = "manual")
                            backups = backupStore.list()
                            onToast(backupSavedText)
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = mk.acc, contentColor = mk.onAcc),
                    ) { Text(stringResource(R.string.ui_wl_backup_save_now), fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.clickable { onlyFavs = !onlyFavs },
                    ) {
                        Checkbox(
                            checked = onlyFavs,
                            onCheckedChange = { onlyFavs = it },
                            colors = CheckboxDefaults.colors(checkedColor = mk.acc, checkmarkColor = mk.onAcc),
                        )
                        Text(stringResource(R.string.ui_wl_favs), color = mk.ink, fontSize = 12.sp)
                    }
                }
                val visible = if (onlyFavs) backups.filter { it.favorite } else backups
                if (visible.isEmpty()) {
                    Text(stringResource(R.string.ui_wl_backups_empty), color = mk.muted, fontSize = 12.sp)
                } else {
                    Column(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        visible.forEach { m ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = mk.surfaceSub,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Text(
                                        "${sdf.format(Date(m.createdAt))} · ${m.reason}",
                                        color = mk.ink,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp,
                                    )
                                    Text(
                                        stringResource(R.string.ui_wl_backup_counts, m.appCount, m.globalAllow, m.globalBlock),
                                        color = mk.muted,
                                        fontSize = 11.sp,
                                    )
                                    if (m.note.isNotBlank()) {
                                        Text("📝 ${m.note}", color = mk.acc, fontSize = 11.sp)
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        TextButton(onClick = {
                                            backupStore.setFavorite(m.id, !m.favorite)
                                            backups = backupStore.list()
                                        }) { Text(if (m.favorite) "⭐" else "☆", fontSize = 14.sp) }
                                        TextButton(onClick = {
                                            noteDraft = m.note
                                            noteEditing = m
                                        }) { Text("📝", fontSize = 12.sp) }
                                        TextButton(onClick = {
                                            val raw = backupStore.readText(m.id) ?: ""
                                            val parsed = WhitelistCatalogIo.parseCatalogText(raw)
                                            if (parsed.ok && parsed.catalog != null) onRestore(parsed.catalog, m)
                                            else onToast(backupUnreadableText)
                                        }) { Text(stringResource(R.string.ui_wl_restore_btn), color = mk.ok, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                                        TextButton(onClick = {
                                            backupStore.delete(m.id)
                                            backups = backupStore.list()
                                        }) { Text("🗑️", fontSize = 12.sp) }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.ui_close), color = mk.acc, fontWeight = FontWeight.Bold)
            }
        },
    )
}

@Composable
private fun AuditPickAppDialog(
    domain: String,
    apps: List<WhitelistAppEntry>,
    onDismiss: () -> Unit,
    onSelectApp: (WhitelistAppEntry) -> Unit,
) {
    val mk = mikudColors()
    var q by remember { mutableStateOf("") }
    val filtered = apps.filter {
        q.isBlank() || it.label.contains(q, ignoreCase = true) || it.packageName.contains(q, ignoreCase = true)
    }.sortedBy { it.label.lowercase(Locale.ROOT) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = mk.surface,
        shape = RoundedCornerShape(28.dp),
        title = {
            Text(
                stringResource(R.string.ui_wl_add_to_app, domain.ltr()),
                color = mk.ink,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MikudSearchField(
                    value = q,
                    onValueChange = { q = it },
                    placeholder = stringResource(R.string.ui_search_app),
                )
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    filtered.forEach { app ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = mk.surfaceSub,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { onSelectApp(app) },
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(app.label, color = mk.ink, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                Text(app.packageName.ltr(), color = mk.muted, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.ui_cancel), color = mk.muted)
            }
        },
    )
}
