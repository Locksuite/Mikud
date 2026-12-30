package org.mikud.app.ui.dashboard

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.VpnLock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.mikud.app.R
import org.mikud.app.mdm.DefaultStoreCatalog
import org.mikud.app.mdm.DefaultStoreCatalog.Category
import org.mikud.app.mdm.DefaultStoreCatalog.ProfileBundle
import org.mikud.app.mdm.EnrollmentProfiles
import org.mikud.app.mdm.LauncherIconsManager
import org.mikud.app.mdm.PlayStoreCatalog
import org.mikud.app.mdm.PlayStoreManager
import org.mikud.app.mdm.PolicyManager
import org.mikud.app.mdm.StealthModeManager
import org.mikud.app.store.AppSearchMatcher
import org.mikud.app.store.LocalStoreApkRepository
import org.mikud.app.store.PublicStoreClient
import org.mikud.app.store.PublicStorePolicy
import org.mikud.app.store.StoreAppIcon
import org.mikud.app.ui.ltr
import org.mikud.app.ui.store.MikudStoreActivity
import org.mikud.app.ui.store.categoryLabel
import org.mikud.app.ui.theme.MikudCard
import org.mikud.app.ui.theme.MikudFilterChip
import org.mikud.app.ui.theme.MikudHelpIconButton
import org.mikud.app.ui.theme.MikudIconBadge
import org.mikud.app.ui.theme.MikudResponsiveDialog
import org.mikud.app.ui.theme.MikudSearchField
import org.mikud.app.ui.theme.MikudSectionHeader
import org.mikud.app.ui.theme.MikudStatusPill
import org.mikud.app.ui.theme.MikudSwitchRow
import org.mikud.app.ui.theme.MikudTonalCard
import org.mikud.app.ui.theme.isCompactScreen
import org.mikud.app.ui.theme.isVeryCompactScreen
import org.mikud.app.ui.theme.mikudColors
import org.mikud.app.ui.theme.mikudSwitchColors
import org.mikud.app.ui.theme.mikudTextFieldColors
import java.util.Locale

private data class CustomizerItem(
    val packageName: String,
    val label: String,
    val bundle: ProfileBundle,
    val category: Category,
    val access: String,
    val isCustomExtra: Boolean,
    val localMode: LocalStoreApkRepository.Mode? = null
)

private fun formatApkSize(bytes: Long): String {
    if (bytes <= 0L) return ""
    val mb = bytes / (1024.0 * 1024.0)
    return if (mb >= 1.0) String.format(Locale.US, "%.1f MB", mb)
    else "${(bytes / 1024L).coerceAtLeast(1L)} KB"
}

private fun resolveAppDisplayLabel(context: Context, pkg: String): String {
    DefaultStoreCatalog.META_BY_PKG[pkg]?.app?.label?.takeIf { it.isNotBlank() }?.let { return it }
    PlayStoreManager.installedLabel(context, pkg)?.takeIf { it.isNotBlank() }?.let { return it }
    return pkg
}

@Composable
private fun bundleBadgeLabel(
    bundle: ProfileBundle,
    isCustomExtra: Boolean,
    localMode: LocalStoreApkRepository.Mode?
): String = when (localMode) {
    LocalStoreApkRepository.Mode.HOSTED_FILE -> stringResource(R.string.store_upload_local_badge_hosted)
    LocalStoreApkRepository.Mode.ALLOW_ONLY -> stringResource(R.string.store_upload_local_badge_allow)
    null -> if (isCustomExtra) {
        stringResource(R.string.store_mode_custom_short)
    } else {
        when (bundle) {
            ProfileBundle.KOSHER -> stringResource(R.string.store_mode_kosher_short)
            ProfileBundle.NIVUT -> stringResource(R.string.store_cat_transport)
            ProfileBundle.MUSIC -> stringResource(R.string.store_cat_media)
            ProfileBundle.COMPLETE -> stringResource(R.string.store_mode_lite_short)
            ProfileBundle.WHATSAPP -> "WhatsApp"
            ProfileBundle.CATALOG_ONLY -> stringResource(R.string.store_mode_custom_short)
        }
    }
}

/**
 * Admin Store management tab inside Dashboard:
 *  - VPN track allowed-apps summary card when `NetworkMode.ALLOWLIST` is active
 *  - Modular Store profile modes (Kosher, +Nivut, +Music, +Nivut+Music, Complete no WA, Complete, Custom, Closed)
 *  - Visual searchable Store App Customizer with bundle badges and whole-category Add/Remove
 *  - Online mirror search + manual package Add dialog
 *  - Local APK upload / allow-only manager with `OpenDocument` picker
 *  - Pinned home-screen shortcut buttons (replacing legacy launcher activity-aliases)
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StoreAdminTabContent(
    context: Context,
    onOpenInternetApps: (() -> Unit)? = null,
    autoOpenVpnAppsTick: Int = 0
) {
    val mk = mikudColors()
    val policyManager = remember { PolicyManager(context) }
    val scope = rememberCoroutineScope()

    var refreshKey by remember { mutableIntStateOf(0) }
    var showAddDialog by remember { mutableStateOf(false) }
    var showUploadApkDialog by remember { mutableStateOf(false) }
    var showSavePresetDialog by remember { mutableStateOf(false) }
    var showVpnAppsDialog by remember { mutableStateOf(false) }
    LaunchedEffect(autoOpenVpnAppsTick) {
        if (autoOpenVpnAppsTick > 0) showVpnAppsDialog = true
    }
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf<Category?>(null) }

    var pendingUploadLabel by remember { mutableStateOf("") }
    var isUploadingApk by remember { mutableStateOf(false) }

    val networkMode = remember(refreshKey) { policyManager.getNetworkMode() }
    val vpnAllowedApps = remember(refreshKey) { policyManager.getInternetAllowedApps().toList().sorted() }
    val currentMode = remember(refreshKey) { PlayStoreManager.mode(context) }
    val extras = remember(refreshKey) { PlayStoreManager.extraApps(context) }
    val offeredPkgs = remember(refreshKey) { PlayStoreManager.offeredPackages(context) }
    val overrideCount = remember(refreshKey) { PlayStoreManager.countCustomOverrides(context) }
    val localEntries = remember(refreshKey) { PlayStoreManager.localStoreEntries(context) }
    val localByPkg = remember(localEntries) { localEntries.associateBy { it.packageName } }
    val pinSupported = remember { LauncherIconsManager.isRequestPinShortcutSupported(context) }

    val hostApkPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        DashboardActivity.isLaunchingInternalFlow = false
        StealthModeManager.setLaunchingInternalFlow(false)
        if (uri == null) return@rememberLauncherForActivityResult
        isUploadingApk = true
        val labelOverride = pendingUploadLabel.trim().ifBlank { null }
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                LocalStoreApkRepository.addHostedFile(context, uri, labelOverride = labelOverride)
            }
            isUploadingApk = false
            when (result) {
                is LocalStoreApkRepository.AddResult.Success -> {
                    pendingUploadLabel = ""
                    refreshKey++
                    Toast.makeText(
                        context,
                        context.getString(R.string.store_upload_added_toast, result.entry.label),
                        Toast.LENGTH_SHORT
                    ).show()
                }
                is LocalStoreApkRepository.AddResult.Error -> {
                    Toast.makeText(
                        context,
                        context.getString(R.string.store_upload_error_toast, result.message),
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }
    }

    val modeCards = remember {
        listOf(
            Triple(PlayStoreCatalog.MODE_KOSHER, R.string.store_mode_kosher_title, R.string.store_mode_kosher_sub),
            Triple(PlayStoreCatalog.MODE_KOSHER_NIVUT, R.string.store_mode_kosher_nivut, R.string.profile_kosher_nivut_summary),
            Triple(PlayStoreCatalog.MODE_KOSHER_MUSIC, R.string.store_mode_kosher_music, R.string.profile_kosher_music_summary),
            Triple(PlayStoreCatalog.MODE_KOSHER_NIVUT_MUSIC, R.string.store_mode_kosher_nivut_music, R.string.profile_kosher_nivut_music_summary),
            Triple(PlayStoreCatalog.MODE_COMPLETE_NO_WA, R.string.store_mode_complete_no_wa, R.string.profile_complete_no_wa_summary),
            Triple(PlayStoreCatalog.MODE_COMPLETE, R.string.store_mode_complete, R.string.profile_card_complete_desc),
            Triple(PlayStoreCatalog.MODE_CUSTOM, R.string.store_mode_custom_title, R.string.store_mode_custom_sub),
            Triple(PlayStoreCatalog.MODE_CLOSED, R.string.store_mode_closed_title, R.string.store_mode_closed_sub),
        )
    }

    val seedPresets = remember {
        listOf(
            PlayStoreCatalog.MODE_KOSHER to R.string.store_mode_kosher_short,
            PlayStoreCatalog.MODE_KOSHER_NIVUT to R.string.store_mode_kosher_nivut,
            PlayStoreCatalog.MODE_KOSHER_MUSIC to R.string.store_mode_kosher_music,
            PlayStoreCatalog.MODE_KOSHER_NIVUT_MUSIC to R.string.store_mode_kosher_nivut_music,
            PlayStoreCatalog.MODE_COMPLETE_NO_WA to R.string.store_mode_complete_no_wa,
            PlayStoreCatalog.MODE_COMPLETE to R.string.store_mode_complete,
        )
    }

    val allCatalogItems = remember(extras, localEntries) {
        val base = DefaultStoreCatalog.CATALOG.map { meta ->
            CustomizerItem(
                packageName = meta.app.packageName,
                label = meta.app.label,
                bundle = meta.bundle,
                category = meta.category,
                access = meta.app.access,
                isCustomExtra = false,
                localMode = localByPkg[meta.app.packageName]?.mode
            )
        }
        val basePkgs = base.map { it.packageName }.toSet()
        val localOnly = localEntries.filter { it.packageName !in basePkgs }.map { entry ->
            CustomizerItem(
                packageName = entry.packageName,
                label = entry.label,
                bundle = ProfileBundle.CATALOG_ONLY,
                category = Category.UTILITIES,
                access = PlayStoreCatalog.ACCESS_FULL,
                isCustomExtra = true,
                localMode = entry.mode
            )
        }
        val localOnlyPkgs = localOnly.map { it.packageName }.toSet()
        val extraOnly = extras.filter { it.packageName !in basePkgs && it.packageName !in localOnlyPkgs }.map { ex ->
            CustomizerItem(
                packageName = ex.packageName,
                label = ex.label,
                bundle = DefaultStoreCatalog.bundleOf(ex.packageName),
                category = Category.UTILITIES,
                access = ex.access,
                isCustomExtra = true,
                localMode = localByPkg[ex.packageName]?.mode
            )
        }
        localOnly + extraOnly + base
    }

    val filteredItems = remember(allCatalogItems, searchQuery, selectedCategory) {
        allCatalogItems.filter { item ->
            val matchCat = selectedCategory == null || item.category == selectedCategory
            val meta = DefaultStoreCatalog.META_BY_PKG[item.packageName]
            val matchQ = AppSearchMatcher.matches(
                searchQuery,
                item.label,
                item.packageName,
                meta?.summaryEn,
                meta?.summaryHe
            )
            matchCat && matchQ
        }
    }

    if (showSavePresetDialog) {
        SaveFullPresetDialog(
            policyManager = policyManager,
            onDismiss = { showSavePresetDialog = false }
        )
    }

    if (showVpnAppsDialog) {
        VpnAllowedAppsDialog(
            context = context,
            policyManager = policyManager,
            allowedApps = vpnAllowedApps,
            onChanged = { refreshKey++ },
            onDismiss = { showVpnAppsDialog = false }
        )
    }

    if (showAddDialog) {
        AddStoreAppDialog(
            context = context,
            offeredPkgs = offeredPkgs,
            onAdded = { refreshKey++ },
            onDismiss = { showAddDialog = false }
        )
    }

    if (showUploadApkDialog) {
        LocalApkUploadDialog(
            context = context,
            entries = localEntries,
            pendingUploadLabel = pendingUploadLabel,
            onPendingUploadLabelChange = { pendingUploadLabel = it },
            isUploading = isUploadingApk,
            onPickHostedApk = {
                DashboardActivity.isLaunchingInternalFlow = true
                StealthModeManager.setLaunchingInternalFlow(true)
                try {
                    hostApkPicker.launch(
                        arrayOf(
                            "application/vnd.android.package-archive",
                            "application/octet-stream",
                            "application/zip",
                            "*/*"
                        )
                    )
                } catch (t: Throwable) {
                    DashboardActivity.isLaunchingInternalFlow = false
                    StealthModeManager.setLaunchingInternalFlow(false)
                    Toast.makeText(
                        context,
                        context.getString(R.string.store_upload_error_toast, t.message ?: "Error"),
                        Toast.LENGTH_SHORT
                    ).show()
                }
            },
            onChanged = { refreshKey++ },
            onDismiss = { showUploadApkDialog = false }
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // VPN track allowed-apps summary card at TOP when ALLOWLIST mode is active
        if (networkMode == EnrollmentProfiles.NetworkMode.ALLOWLIST) {
            item(key = "vpn_allowed_card") {
                MikudTonalCard(containerColor = mk.accSoft, cornerRadius = 22.dp) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            MikudIconBadge(
                                icon = Icons.Rounded.VpnLock,
                                tint = mk.acc,
                                containerColor = mk.surface.copy(alpha = if (mk.isDark) 0.28f else 0.85f),
                                size = 40.dp,
                                iconSize = 20.dp,
                                cornerRadius = 13.dp
                            )
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = stringResource(R.string.store_vpn_allowed_title),
                                    color = mk.accText,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp
                                )
                                Text(
                                    text = stringResource(R.string.store_vpn_allowed_sub),
                                    color = mk.accText.copy(alpha = 0.82f),
                                    fontSize = 11.5.sp,
                                    lineHeight = 15.sp
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            MikudStatusPill(
                                text = stringResource(R.string.store_vpn_allowed_count, vpnAllowedApps.size),
                                containerColor = mk.surface.copy(alpha = if (mk.isDark) 0.30f else 0.9f),
                                contentColor = mk.accText
                            )
                            FilledTonalButton(
                                onClick = {
                                    if (onOpenInternetApps != null) onOpenInternetApps()
                                    else showVpnAppsDialog = true
                                },
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = mk.acc,
                                    contentColor = mk.onAcc
                                ),
                                shape = RoundedCornerShape(999.dp),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.store_vpn_allowed_manage),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        if (vpnAllowedApps.isEmpty()) {
                            Text(
                                text = stringResource(R.string.store_vpn_allowed_empty),
                                color = mk.accText.copy(alpha = 0.78f),
                                fontSize = 11.5.sp
                            )
                        } else {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                vpnAllowedApps.take(5).forEach { pkg ->
                                    MikudStatusPill(
                                        text = resolveAppDisplayLabel(context, pkg),
                                        containerColor = mk.surface.copy(alpha = if (mk.isDark) 0.25f else 0.78f),
                                        contentColor = mk.ink
                                    )
                                }
                                if (vpnAllowedApps.size > 5) {
                                    MikudStatusPill(
                                        text = "+${vpnAllowedApps.size - 5}",
                                        containerColor = mk.surface.copy(alpha = if (mk.isDark) 0.25f else 0.78f),
                                        contentColor = mk.muted
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Hero card to open standalone Mikud Store
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(26.dp),
                color = mk.surface,
                shadowElevation = if (mk.isDark) 0.dp else 1.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(mk.heroBrush)
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        MikudIconBadge(
                            icon = Icons.Rounded.ShoppingBag,
                            tint = mk.acc,
                            containerColor = mk.surface.copy(alpha = if (mk.isDark) 0.25f else 0.8f),
                            size = 48.dp,
                            iconSize = 24.dp,
                            cornerRadius = 16.dp
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                stringResource(R.string.store_app_label),
                                color = mk.heroInk,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 19.sp
                            )
                            Text(
                                stringResource(R.string.store_mirrors_subtitle),
                                color = mk.heroSub,
                                fontSize = 12.sp
                            )
                        }
                        MikudStatusPill(
                            text = "${PlayStoreManager.countForMode(context, currentMode)}",
                            containerColor = mk.acc,
                            contentColor = mk.onAcc
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                DashboardActivity.isLaunchingInternalFlow = true
                                context.startActivity(Intent(context, MikudStoreActivity::class.java))
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = mk.acc, contentColor = mk.onAcc),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                stringResource(R.string.store_admin_open_cta),
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        FilledTonalButton(
                            onClick = { showUploadApkDialog = true },
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = mk.surface.copy(alpha = if (mk.isDark) 0.25f else 0.85f),
                                contentColor = mk.heroInk
                            ),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Icon(
                                Icons.Rounded.UploadFile,
                                contentDescription = stringResource(R.string.store_upload_apk_btn),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        FilledTonalButton(
                            onClick = { showSavePresetDialog = true },
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = mk.surface.copy(alpha = if (mk.isDark) 0.25f else 0.85f),
                                contentColor = mk.heroInk
                            ),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Icon(
                                Icons.Rounded.Save,
                                contentDescription = stringResource(R.string.store_save_preset_btn),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }

        // Modular Store profile modes
        item {
            MikudSectionHeader(title = stringResource(R.string.store_mode_header))
        }
        items(modeCards, key = { it.first }) { (modeId, titleRes, subRes) ->
            val selected = currentMode == modeId
            val count = PlayStoreManager.countForMode(context, modeId)
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        PlayStoreManager.setMode(context, modeId)
                        refreshKey++
                    },
                shape = RoundedCornerShape(20.dp),
                color = if (selected) mk.accSoft else mk.surface,
                border = if (selected) BorderStroke(1.5.dp, mk.acc) else null
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = if (selected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                        contentDescription = null,
                        tint = if (selected) mk.acc else mk.muted
                    )
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = stringResource(titleRes),
                                color = if (selected) mk.accText else mk.ink,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp
                            )
                            if (selected && overrideCount > 0 && modeId != PlayStoreCatalog.MODE_CUSTOM && modeId != PlayStoreCatalog.MODE_CLOSED) {
                                MikudStatusPill(
                                    text = stringResource(R.string.store_customized_badge, overrideCount),
                                    containerColor = mk.warnSoft,
                                    contentColor = mk.warn
                                )
                            }
                        }
                        Text(
                            text = stringResource(subRes),
                            color = if (selected) mk.accText.copy(alpha = 0.85f) else mk.muted,
                            fontSize = 12.sp
                        )
                    }
                    MikudStatusPill(
                        text = "$count",
                        containerColor = if (selected) mk.acc else mk.surfaceSub,
                        contentColor = if (selected) mk.onAcc else mk.muted
                    )
                }
            }
        }

        // Visual Store App Customizer
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val compactHeader = isCompactScreen()
                MikudSectionHeader(
                    title = stringResource(R.string.store_customize_title),
                    trailing = if (!compactHeader) {
                        {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                TextButton(
                                    onClick = { showUploadApkDialog = true },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp), tint = mk.acc)
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        stringResource(R.string.store_upload_apk_btn),
                                        color = mk.acc,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1
                                    )
                                }
                                TextButton(
                                    onClick = { showAddDialog = true },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp), tint = mk.acc)
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        stringResource(R.string.store_admin_add_short),
                                        color = mk.acc,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    } else null
                )
                if (compactHeader) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { showUploadApkDialog = true },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(15.dp), tint = mk.acc)
                            Spacer(Modifier.width(4.dp))
                            Text(
                                stringResource(R.string.store_upload_apk_btn),
                                color = mk.acc,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        FilledTonalButton(
                            onClick = { showAddDialog = true },
                            colors = ButtonDefaults.filledTonalButtonColors(containerColor = mk.accSoft, contentColor = mk.accText),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                stringResource(R.string.store_admin_add_short),
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                Text(
                    stringResource(R.string.store_customize_sub),
                    color = mk.muted,
                    fontSize = 12.sp,
                    lineHeight = 16.sp
                )

                if (currentMode == PlayStoreCatalog.MODE_CUSTOM) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        seedPresets.forEach { (sourceMode, labelRes) ->
                            OutlinedButton(
                                onClick = {
                                    PlayStoreManager.seedCustomFromTier(context, sourceMode)
                                    refreshKey++
                                },
                                shape = RoundedCornerShape(999.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    stringResource(R.string.store_seed_from, stringResource(labelRes)),
                                    fontSize = 11.5.sp,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                } else if (overrideCount > 0) {
                    TextButton(
                        onClick = {
                            PlayStoreManager.clearExtras(context)
                            refreshKey++
                        }
                    ) {
                        Icon(Icons.Rounded.Restore, contentDescription = null, tint = mk.acc, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            stringResource(R.string.store_reset_overrides),
                            color = mk.acc,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                MikudSearchField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = stringResource(R.string.store_search_hint)
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    MikudFilterChip(
                        label = stringResource(R.string.store_cat_all),
                        selected = selectedCategory == null,
                        onClick = { selectedCategory = null }
                    )
                    Category.entries.forEach { cat ->
                        MikudFilterChip(
                            label = categoryLabel(cat),
                            selected = selectedCategory == cat,
                            onClick = { selectedCategory = if (selectedCategory == cat) null else cat }
                        )
                    }
                }

                // Whole-category Add / Remove buttons
                selectedCategory?.let { cat ->
                    val catCount = remember(cat) { DefaultStoreCatalog.packagesInCategory(cat).size }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilledTonalButton(
                            onClick = {
                                val ok = PlayStoreManager.setCategoryEnabled(context, cat, true)
                                refreshKey++
                                if (ok) {
                                    Toast.makeText(
                                        context,
                                        context.getString(R.string.store_cat_enabled_toast, catCount),
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            },
                            enabled = currentMode != PlayStoreCatalog.MODE_CLOSED,
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = mk.accSoft,
                                contentColor = mk.accText
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = stringResource(R.string.store_cat_add_all),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                val ok = PlayStoreManager.setCategoryEnabled(context, cat, false)
                                refreshKey++
                                if (ok) {
                                    Toast.makeText(
                                        context,
                                        context.getString(R.string.store_cat_disabled_toast, catCount),
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            },
                            enabled = currentMode != PlayStoreCatalog.MODE_CLOSED,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp), tint = mk.danger)
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = stringResource(R.string.store_cat_remove_all),
                                color = mk.danger,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        items(filteredItems, key = { "cust_${it.packageName}" }) { item ->
            val enabled = item.packageName in offeredPkgs
            val badgeText = bundleBadgeLabel(
                bundle = item.bundle,
                isCustomExtra = item.isCustomExtra,
                localMode = item.localMode
            )
            MikudCard(cornerRadius = 18.dp) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    StoreAppIcon(
                        packageName = item.packageName,
                        label = item.label,
                        category = item.category,
                        isInstalled = PlayStoreManager.isInstalled(context, item.packageName),
                        allowNetwork = true,
                        size = 40.dp,
                        cornerRadius = 12.dp
                    )
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            item.label,
                            color = mk.ink,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(categoryLabel(item.category), color = mk.muted, fontSize = 11.sp)
                            if (badgeText.isNotBlank()) {
                                MikudStatusPill(
                                    text = badgeText,
                                    containerColor = if (item.localMode != null) mk.accSoft else mk.surfaceSub,
                                    contentColor = if (item.localMode != null) mk.accText else mk.muted
                                )
                            }
                            if (item.access == PlayStoreCatalog.ACCESS_NO_WEB) {
                                MikudStatusPill(
                                    text = stringResource(R.string.store_access_noweb),
                                    containerColor = mk.warnSoft,
                                    contentColor = mk.warn
                                )
                            }
                        }
                    }
                    if (item.localMode != null) {
                        IconButton(
                            onClick = {
                                scope.launch {
                                    val removed = withContext(Dispatchers.IO) {
                                        LocalStoreApkRepository.remove(context, item.packageName)
                                    }
                                    if (removed) {
                                        refreshKey++
                                        Toast.makeText(
                                            context,
                                            context.getString(R.string.store_upload_removed_toast, item.label),
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                }
                            }
                        ) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = mk.danger)
                        }
                    } else if (item.isCustomExtra) {
                        IconButton(
                            onClick = {
                                PlayStoreManager.removeExtraApp(context, item.packageName)
                                refreshKey++
                            }
                        ) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = mk.danger)
                        }
                    }
                    Switch(
                        checked = enabled,
                        enabled = currentMode != PlayStoreCatalog.MODE_CLOSED && item.localMode == null,
                        onCheckedChange = { checked ->
                            PlayStoreManager.setCatalogAppEnabled(context, item.packageName, checked)
                            refreshKey++
                        },
                        colors = mikudSwitchColors()
                    )
                }
            }
        }

        // Home screen pinned shortcuts (replaces legacy launcher aliases)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                MikudSectionHeader(title = stringResource(R.string.home_icons_title))
                MikudCard(cornerRadius = 22.dp) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        PinnedShortcutRow(
                            title = stringResource(R.string.store_shortcut_pin_store),
                            subtitle = stringResource(R.string.store_shortcut_pin_store_sub),
                            enabled = pinSupported && LauncherIconsManager.canPinStoreShortcut(context),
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
                            }
                        )
                        HorizontalDivider(color = mk.line, thickness = 0.8.dp)
                        PinnedShortcutRow(
                            title = stringResource(R.string.store_shortcut_pin_verify),
                            subtitle = stringResource(R.string.store_shortcut_pin_verify_sub),
                            enabled = pinSupported && LauncherIconsManager.canPinGoogleVerifyShortcut(context),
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
                            }
                        )
                        if (!pinSupported) {
                            Text(
                                text = stringResource(R.string.store_shortcut_unsupported),
                                color = mk.muted,
                                fontSize = 11.5.sp
                            )
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun PinnedShortcutRow(
    title: String,
    subtitle: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val mk = mikudColors()
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, color = mk.ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Text(subtitle, color = mk.muted, fontSize = 11.5.sp, lineHeight = 15.sp)
        }
        FilledTonalButton(
            onClick = onClick,
            enabled = enabled,
            colors = ButtonDefaults.filledTonalButtonColors(
                containerColor = mk.accSoft,
                contentColor = mk.accText
            ),
            shape = RoundedCornerShape(14.dp),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
        ) {
            Icon(Icons.Rounded.PushPin, contentDescription = null, modifier = Modifier.size(16.dp))
        }
    }
}

@Composable
private fun AddStoreAppDialog(
    context: Context,
    offeredPkgs: Set<String>,
    onAdded: () -> Unit,
    onDismiss: () -> Unit
) {
    val mk = mikudColors()
    val scope = rememberCoroutineScope()
    var activeTab by remember { mutableIntStateOf(0) } // 0 = search & add, 1 = manual pkg

    // Search state
    var onlineQuery by remember { mutableStateOf("") }
    var searching by remember { mutableStateOf(false) }
    var searchError by remember { mutableStateOf(false) }
    var searchedOnce by remember { mutableStateOf(false) }
    var results by remember { mutableStateOf<List<PublicStorePolicy.SearchResult>>(emptyList()) }
    var addedPkgs by remember { mutableStateOf<Set<String>>(emptySet()) }

    // Manual package state
    var pkg by remember { mutableStateOf("") }
    var label by remember { mutableStateOf("") }
    var noWeb by remember { mutableStateOf(false) }

    val extractedPkg = remember(onlineQuery) {
        AppSearchMatcher.extractPackageFromInput(onlineQuery)
    }

    val catalogMatches = remember(onlineQuery) {
        val q = onlineQuery.trim()
        if (q.isEmpty()) {
            emptyList()
        } else {
            DefaultStoreCatalog.CATALOG.filter { meta ->
                AppSearchMatcher.matches(
                    q,
                    meta.app.label,
                    meta.app.packageName,
                    meta.summaryEn,
                    meta.summaryHe,
                    meta.category.name
                )
            }.take(12)
        }
    }

    val catalogPkgSet = remember(catalogMatches) {
        catalogMatches.map { it.app.packageName }.toSet()
    }

    suspend fun executeOnlineSearch(querySnapshot: String) {
        val q = querySnapshot.trim()
        if (q.length < 2) {
            results = emptyList()
            searching = false
            searchError = false
            searchedOnce = false
            return
        }
        val searchTerm = AppSearchMatcher.extractPackageFromInput(q) ?: q
        searching = true
        searchError = false
        searchedOnce = true
        val outcome = withContext(Dispatchers.IO) {
            try {
                Result.success(PublicStoreClient.searchAppsByName(searchTerm, 20))
            } catch (t: Throwable) {
                Result.failure(t)
            }
        }
        if (onlineQuery.trim() != q) return
        searching = false
        outcome.onSuccess { list ->
            results = list
        }.onFailure {
            results = emptyList()
            searchError = true
        }
    }

    LaunchedEffect(onlineQuery, activeTab) {
        if (activeTab != 0) return@LaunchedEffect
        val q = onlineQuery.trim()
        if (q.length < 3) {
            if (q.isEmpty()) {
                results = emptyList()
                searchError = false
                searchedOnce = false
            }
            return@LaunchedEffect
        }
        delay(450L)
        executeOnlineSearch(q)
    }

    fun runSearch() {
        val q = onlineQuery.trim()
        if (q.length < 2) return
        scope.launch { executeOnlineSearch(q) }
    }

    fun quickAdd(packageName: String, displayLabel: String) {
        val access = if (noWeb) PlayStoreCatalog.ACCESS_NO_WEB else PlayStoreCatalog.ACCESS_FULL
        val ok = PlayStoreManager.addExtraApp(context, packageName, displayLabel, access)
        if (ok) {
            addedPkgs = addedPkgs + packageName
            onAdded()
            Toast.makeText(
                context,
                context.getString(R.string.store_upload_added_toast, displayLabel),
                Toast.LENGTH_SHORT
            ).show()
        } else {
            Toast.makeText(
                context,
                context.getString(R.string.store_admin_invalid_pkg),
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    MikudResponsiveDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                stringResource(R.string.store_admin_add_app),
                color = mk.ink,
                fontWeight = FontWeight.Bold,
                fontSize = 17.sp
            )
        },
        dismissButton = if (activeTab == 1) {
            {
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.ui_dash_cancel), color = mk.muted)
                }
            }
        } else null,
        confirmButton = {
            if (activeTab == 1) {
                Button(
                    onClick = {
                        val cleanPkg = AppSearchMatcher.extractPackageFromInput(pkg) ?: pkg.trim()
                        val access = if (noWeb) PlayStoreCatalog.ACCESS_NO_WEB else PlayStoreCatalog.ACCESS_FULL
                        val ok = PlayStoreManager.addExtraApp(context, cleanPkg, label, access)
                        if (ok) {
                            onAdded()
                            onDismiss()
                        } else {
                            Toast.makeText(
                                context,
                                context.getString(R.string.store_admin_invalid_pkg),
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = mk.acc, contentColor = mk.onAcc),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text(stringResource(R.string.store_admin_save), fontWeight = FontWeight.Bold)
                }
            } else {
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.ui_close), color = mk.acc, fontWeight = FontWeight.Bold)
                }
            }
        }
    ) {
        // Segmented tab selector
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = mk.surfaceSub,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                val tabs = listOf(
                    0 to stringResource(R.string.store_search_online_tab),
                    1 to stringResource(R.string.store_manual_pkg_tab)
                )
                tabs.forEach { (idx, title) ->
                    val selected = activeTab == idx
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (selected) mk.surface else mk.surfaceSub,
                        shadowElevation = if (selected && !mk.isDark) 1.dp else 0.dp,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { activeTab = idx }
                    ) {
                        Text(
                            text = title,
                            color = if (selected) mk.accText else mk.muted,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp)
                        )
                    }
                }
            }
        }

        if (activeTab == 0) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                OutlinedTextField(
                    value = onlineQuery,
                    onValueChange = { onlineQuery = it },
                    placeholder = {
                        Text(
                            stringResource(R.string.store_search_online_hint),
                            fontSize = 12.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = mikudTextFieldColors(),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { runSearch() }),
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = { runSearch() },
                    enabled = onlineQuery.trim().length >= 2 && !searching,
                    colors = ButtonDefaults.buttonColors(containerColor = mk.acc, contentColor = mk.onAcc),
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 14.dp)
                ) {
                    Icon(Icons.Rounded.Search, contentDescription = stringResource(R.string.store_search_online_btn), modifier = Modifier.size(18.dp))
                }
            }

            MikudSwitchRow(
                label = stringResource(R.string.store_access_noweb),
                isChecked = noWeb,
                onCheckedChange = { noWeb = it; true }
            )

            val filteredOnline = results.filter { it.packageName !in catalogPkgSet }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .heightIn(max = 290.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Play Store URL / direct package quick-add
                if (extractedPkg != null && extractedPkg !in catalogPkgSet) {
                    val alreadyAdded = extractedPkg in offeredPkgs || extractedPkg in addedPkgs
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = mk.accSoft,
                        border = BorderStroke(1.dp, mk.acc.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = stringResource(R.string.store_quick_add_pkg_title),
                                    color = mk.accText,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = extractedPkg.ltr(),
                                    color = mk.accText.copy(alpha = 0.85f),
                                    fontSize = 10.5.sp,
                                    fontFamily = FontFamily.Monospace,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Button(
                                onClick = { quickAdd(extractedPkg, extractedPkg) },
                                enabled = !alreadyAdded,
                                colors = ButtonDefaults.buttonColors(containerColor = mk.acc, contentColor = mk.onAcc),
                                shape = RoundedCornerShape(999.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                if (alreadyAdded) {
                                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                } else {
                                    Text(stringResource(R.string.store_add_btn), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }

                // Instant local catalog matches (works offline, fixes Mercado Pago / Ajdut Kosher / Ualá)
                if (catalogMatches.isNotEmpty()) {
                    Text(
                        text = stringResource(R.string.store_catalog_matches_title),
                        color = mk.muted,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                    catalogMatches.forEach { meta ->
                        val p = meta.app.packageName
                        val alreadyAdded = p in offeredPkgs || p in addedPkgs
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = mk.surfaceSub,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                StoreAppIcon(
                                    packageName = p,
                                    label = meta.app.label,
                                    category = meta.category,
                                    isInstalled = PlayStoreManager.isInstalled(context, p),
                                    allowNetwork = false,
                                    size = 36.dp,
                                    cornerRadius = 10.dp
                                )
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                    Text(
                                        text = meta.app.label,
                                        color = mk.ink,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = categoryLabel(meta.category),
                                        color = mk.muted,
                                        fontSize = 10.5.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Button(
                                    onClick = { quickAdd(p, meta.app.label) },
                                    enabled = !alreadyAdded,
                                    colors = ButtonDefaults.buttonColors(containerColor = mk.acc, contentColor = mk.onAcc),
                                    shape = RoundedCornerShape(999.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    if (alreadyAdded) {
                                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                    } else {
                                        Text(stringResource(R.string.store_add_btn), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }

                // Online Aptoide v7 results
                if (searching) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = mk.acc)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.store_search_online_loading), color = mk.muted, fontSize = 12.sp)
                    }
                } else if (searchError && catalogMatches.isEmpty()) {
                    Text(
                        text = stringResource(R.string.store_search_online_error),
                        color = mk.danger,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(vertical = 6.dp)
                    )
                } else if (searchedOnce && filteredOnline.isEmpty() && catalogMatches.isEmpty() && extractedPkg == null) {
                    Text(
                        text = stringResource(R.string.store_search_online_empty),
                        color = mk.muted,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(vertical = 6.dp)
                    )
                } else if (filteredOnline.isNotEmpty()) {
                    Text(
                        text = stringResource(R.string.store_online_matches_title),
                        color = mk.muted,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                    filteredOnline.forEach { res ->
                        val alreadyAdded = res.packageName in offeredPkgs || res.packageName in addedPkgs
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = mk.surfaceSub,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                StoreAppIcon(
                                    packageName = res.packageName,
                                    label = res.label,
                                    category = DefaultStoreCatalog.categoryOf(res.packageName),
                                    isInstalled = PlayStoreManager.isInstalled(context, res.packageName),
                                    iconUrl = res.iconUrl.ifBlank { null },
                                    allowNetwork = true,
                                    size = 36.dp,
                                    cornerRadius = 10.dp
                                )
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                    Text(
                                        text = res.label,
                                        color = mk.ink,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = res.packageName.ltr(),
                                        color = mk.muted,
                                        fontSize = 10.sp,
                                        fontFamily = FontFamily.Monospace,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (res.versionName.isNotBlank()) {
                                        Text(
                                            text = "v${res.versionName}",
                                            color = mk.muted.copy(alpha = 0.8f),
                                            fontSize = 10.sp,
                                            maxLines = 1
                                        )
                                    }
                                }
                                Button(
                                    onClick = { quickAdd(res.packageName, res.label) },
                                    enabled = !alreadyAdded,
                                    colors = ButtonDefaults.buttonColors(containerColor = mk.acc, contentColor = mk.onAcc),
                                    shape = RoundedCornerShape(999.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    if (alreadyAdded) {
                                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                    } else {
                                        Text(stringResource(R.string.store_add_btn), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            OutlinedTextField(
                value = pkg,
                onValueChange = { pkg = it },
                label = { Text(stringResource(R.string.store_admin_pkg_hint)) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = mikudTextFieldColors(),
                modifier = Modifier.fillMaxWidth()
            )
            val parsedManual = AppSearchMatcher.extractPackageFromInput(pkg)
            if (parsedManual != null && parsedManual != pkg.trim()) {
                Text(
                    text = "→ $parsedManual".ltr(),
                    color = mk.accText,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
            OutlinedTextField(
                value = label,
                onValueChange = { label = it },
                label = { Text(stringResource(R.string.store_admin_label_hint)) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = mikudTextFieldColors(),
                modifier = Modifier.fillMaxWidth()
            )
            MikudSwitchRow(
                label = stringResource(R.string.store_access_noweb),
                isChecked = noWeb,
                onCheckedChange = { noWeb = it; true }
            )
        }
    }
}

@Composable
private fun LocalApkUploadDialog(
    context: Context,
    entries: List<LocalStoreApkRepository.LocalApkEntry>,
    pendingUploadLabel: String,
    onPendingUploadLabelChange: (String) -> Unit,
    isUploading: Boolean,
    onPickHostedApk: () -> Unit,
    onChanged: () -> Unit,
    onDismiss: () -> Unit
) {
    val mk = mikudColors()
    val scope = rememberCoroutineScope()
    var mode by remember { mutableStateOf(LocalStoreApkRepository.Mode.ALLOW_ONLY) }
    var allowPkg by remember { mutableStateOf("") }
    var allowLabel by remember { mutableStateOf("") }
    var savingAllow by remember { mutableStateOf(false) }

    MikudResponsiveDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.store_upload_apk_title),
                    color = mk.ink,
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp,
                    modifier = Modifier.weight(1f)
                )
                MikudHelpIconButton(
                    title = stringResource(R.string.store_upload_help_title),
                    message = stringResource(R.string.store_upload_help_body)
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.ui_close), color = mk.acc, fontWeight = FontWeight.Bold)
            }
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .heightIn(max = 420.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
                // Mode selector
                val modes = listOf(
                    Triple(
                        LocalStoreApkRepository.Mode.ALLOW_ONLY,
                        R.string.store_upload_mode_allow_only,
                        R.string.store_upload_mode_allow_only_sub
                    ),
                    Triple(
                        LocalStoreApkRepository.Mode.HOSTED_FILE,
                        R.string.store_upload_mode_hosted,
                        R.string.store_upload_mode_hosted_sub
                    )
                )
                modes.forEach { (m, titleRes, subRes) ->
                    val selected = mode == m
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (selected) mk.accSoft else mk.surfaceSub,
                        border = if (selected) BorderStroke(1.2.dp, mk.acc) else null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { mode = m }
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = if (selected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                contentDescription = null,
                                tint = if (selected) mk.acc else mk.muted,
                                modifier = Modifier.size(19.dp)
                            )
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                Text(
                                    stringResource(titleRes),
                                    color = if (selected) mk.accText else mk.ink,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.5.sp
                                )
                                Text(
                                    stringResource(subRes),
                                    color = if (selected) mk.accText.copy(alpha = 0.8f) else mk.muted,
                                    fontSize = 11.sp,
                                    lineHeight = 14.sp
                                )
                            }
                        }
                    }
                }

                if (mode == LocalStoreApkRepository.Mode.ALLOW_ONLY) {
                    OutlinedTextField(
                        value = allowPkg,
                        onValueChange = { allowPkg = it },
                        label = { Text(stringResource(R.string.store_upload_pkg_label)) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = mikudTextFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = allowLabel,
                        onValueChange = { allowLabel = it },
                        label = { Text(stringResource(R.string.store_upload_name_label)) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = mikudTextFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = {
                            if (savingAllow) return@Button
                            savingAllow = true
                            val pkgSnapshot = allowPkg.trim()
                            val labelSnapshot = allowLabel.trim().ifBlank { pkgSnapshot }
                            scope.launch {
                                val res = withContext(Dispatchers.IO) {
                                    LocalStoreApkRepository.addAllowOnly(context, pkgSnapshot, labelSnapshot)
                                }
                                savingAllow = false
                                when (res) {
                                    is LocalStoreApkRepository.AddResult.Success -> {
                                        allowPkg = ""
                                        allowLabel = ""
                                        onChanged()
                                        Toast.makeText(
                                            context,
                                            context.getString(R.string.store_upload_added_toast, res.entry.label),
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                    is LocalStoreApkRepository.AddResult.Error -> {
                                        Toast.makeText(
                                            context,
                                            context.getString(R.string.store_upload_error_toast, res.message),
                                            Toast.LENGTH_LONG
                                        ).show()
                                    }
                                }
                            }
                        },
                        enabled = allowPkg.trim().isNotEmpty() && !savingAllow,
                        colors = ButtonDefaults.buttonColors(containerColor = mk.acc, contentColor = mk.onAcc),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (savingAllow) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = mk.onAcc)
                        } else {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.store_add_btn), fontWeight = FontWeight.Bold)
                        }
                    }
                } else {
                    OutlinedTextField(
                        value = pendingUploadLabel,
                        onValueChange = onPendingUploadLabelChange,
                        label = { Text(stringResource(R.string.store_upload_name_label)) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = mikudTextFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = onPickHostedApk,
                        enabled = !isUploading,
                        colors = ButtonDefaults.buttonColors(containerColor = mk.acc, contentColor = mk.onAcc),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (isUploading) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = mk.onAcc)
                        } else {
                            Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.store_upload_pick_apk), fontWeight = FontWeight.Bold)
                        }
                    }
                }

                if (entries.isNotEmpty()) {
                    HorizontalDivider(color = mk.line, thickness = 0.8.dp)
                    entries.forEach { entry ->
                        val isHosted = entry.mode == LocalStoreApkRepository.Mode.HOSTED_FILE
                        val badge = if (isHosted) {
                            stringResource(R.string.store_upload_local_badge_hosted)
                        } else {
                            stringResource(R.string.store_upload_local_badge_allow)
                        }
                        val sizeText = if (isHosted) formatApkSize(entry.fileSize) else ""
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = mk.surfaceSub,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                StoreAppIcon(
                                    packageName = entry.packageName,
                                    label = entry.label,
                                    category = Category.UTILITIES,
                                    isInstalled = PlayStoreManager.isInstalled(context, entry.packageName),
                                    allowNetwork = false,
                                    size = 34.dp,
                                    cornerRadius = 10.dp
                                )
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        entry.label,
                                        color = mk.ink,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 13.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        entry.packageName.ltr(),
                                        color = mk.muted,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 10.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        MikudStatusPill(
                                            text = badge,
                                            containerColor = mk.accSoft,
                                            contentColor = mk.accText
                                        )
                                        if (sizeText.isNotBlank()) {
                                            MikudStatusPill(
                                                text = sizeText,
                                                containerColor = mk.surface,
                                                contentColor = mk.muted
                                            )
                                        }
                                    }
                                }
                                IconButton(
                                    onClick = {
                                        scope.launch {
                                            val removed = withContext(Dispatchers.IO) {
                                                LocalStoreApkRepository.remove(context, entry.packageName)
                                            }
                                            if (removed) {
                                                onChanged()
                                                Toast.makeText(
                                                    context,
                                                    context.getString(R.string.store_upload_removed_toast, entry.label),
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            }
                                        }
                                    }
                                ) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = mk.danger)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

@Composable
private fun VpnAllowedAppsDialog(
    context: Context,
    policyManager: PolicyManager,
    allowedApps: List<String>,
    onChanged: () -> Unit,
    onDismiss: () -> Unit
) {
    val mk = mikudColors()
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    val allowedSet = remember(allowedApps) { allowedApps.toSet() }
    val catalogCandidates = remember(query, allowedSet) {
        DefaultStoreCatalog.CATALOG
            .filter { policyManager.canHaveInternet(it.app.packageName) }
            .filter { meta ->
                AppSearchMatcher.matches(
                    query,
                    meta.app.label,
                    meta.app.packageName,
                    meta.summaryEn,
                    meta.summaryHe
                )
            }
    }

    MikudResponsiveDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                stringResource(R.string.store_vpn_allowed_title),
                color = mk.ink,
                fontWeight = FontWeight.Bold,
                fontSize = 17.sp
            )
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.ui_close), color = mk.acc, fontWeight = FontWeight.Bold)
            }
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .heightIn(max = 400.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                stringResource(R.string.internet_list_filter_warning),
                color = mk.warn,
                fontSize = 11.5.sp,
                    lineHeight = 15.sp
                )
                MikudSearchField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = stringResource(R.string.internet_list_search)
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (allowedApps.isNotEmpty() && query.isBlank()) {
                        allowedApps.forEach { pkg ->
                            val label = resolveAppDisplayLabel(context, pkg)
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = mk.accSoft,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    StoreAppIcon(
                                        packageName = pkg,
                                        label = label,
                                        category = DefaultStoreCatalog.categoryOf(pkg),
                                        isInstalled = PlayStoreManager.isInstalled(context, pkg),
                                        allowNetwork = false,
                                        size = 32.dp,
                                        cornerRadius = 10.dp
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(label, color = mk.accText, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(pkg.ltr(), color = mk.accText.copy(alpha = 0.75f), fontFamily = FontFamily.Monospace, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    TextButton(
                                        onClick = {
                                            scope.launch {
                                                withContext(Dispatchers.IO) { policyManager.removeInternetAllowedApp(pkg) }
                                                onChanged()
                                                Toast.makeText(context, context.getString(R.string.internet_list_removed, label), Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    ) {
                                        Text(stringResource(R.string.internet_list_remove), color = mk.danger, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                        HorizontalDivider(color = mk.line, thickness = 0.8.dp)
                    }

                    catalogCandidates.filter { it.app.packageName !in allowedSet }.take(25).forEach { meta ->
                        val pkg = meta.app.packageName
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = mk.surfaceSub,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                StoreAppIcon(
                                    packageName = pkg,
                                    label = meta.app.label,
                                    category = meta.category,
                                    isInstalled = PlayStoreManager.isInstalled(context, pkg),
                                    allowNetwork = false,
                                    size = 32.dp,
                                    cornerRadius = 10.dp
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(meta.app.label, color = mk.ink, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(pkg.ltr(), color = mk.muted, fontFamily = FontFamily.Monospace, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                Button(
                                    onClick = {
                                        scope.launch {
                                            val ok = withContext(Dispatchers.IO) { policyManager.addInternetAllowedApp(pkg) }
                                            onChanged()
                                            Toast.makeText(
                                                context,
                                                if (ok) context.getString(R.string.internet_list_added, meta.app.label)
                                                else context.getString(R.string.internet_list_forbidden),
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = mk.acc, contentColor = mk.onAcc),
                                    shape = RoundedCornerShape(999.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    Text(stringResource(R.string.store_add_btn), fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
