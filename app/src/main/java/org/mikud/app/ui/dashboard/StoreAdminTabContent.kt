package org.mikud.app.ui.dashboard

import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.mikud.app.R
import org.mikud.app.mdm.DefaultStoreCatalog
import org.mikud.app.mdm.DefaultStoreCatalog.Category
import org.mikud.app.mdm.LauncherIconsManager
import org.mikud.app.mdm.PlayStoreCatalog
import org.mikud.app.mdm.PlayStoreManager
import org.mikud.app.mdm.PolicyManager
import org.mikud.app.store.StoreAppIcon
import org.mikud.app.ui.store.MikudStoreActivity
import org.mikud.app.ui.store.categoryLabel
import org.mikud.app.ui.theme.MikudCard
import org.mikud.app.ui.theme.MikudFilterChip
import org.mikud.app.ui.theme.MikudIconBadge
import org.mikud.app.ui.theme.MikudSearchField
import org.mikud.app.ui.theme.MikudSectionHeader
import org.mikud.app.ui.theme.MikudStatusPill
import org.mikud.app.ui.theme.MikudSwitchRow
import org.mikud.app.ui.theme.mikudColors
import org.mikud.app.ui.theme.mikudSwitchColors
import org.mikud.app.ui.theme.mikudTextFieldColors
import java.util.Locale

private data class CustomizerItem(
    val packageName: String,
    val label: String,
    val tier: Int,
    val category: Category,
    val access: String,
    val isCustomExtra: Boolean
)

/**
 * Admin Store management tab inside Dashboard:
 *  - 5 Store profile modes (Kosher, Work, Complete, Custom, Closed) with live counts
 *  - Visual searchable Store App Customizer (real icons + category chips + per-app switches)
 *  - Save full Store & profile setup as a reusable Preset
 *  - Home screen icons management
 *  - ZERO Google Play direct downloads
 */
@Composable
fun StoreAdminTabContent(context: Context) {
    val mk = mikudColors()
    val policyManager = remember { PolicyManager(context) }
    var refreshKey by remember { mutableIntStateOf(0) }
    var showAddDialog by remember { mutableStateOf(false) }
    var showSavePresetDialog by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf<Category?>(null) }

    val currentMode = remember(refreshKey) { PlayStoreManager.mode(context) }
    val extras = remember(refreshKey) { PlayStoreManager.extraApps(context) }
    val offeredPkgs = remember(refreshKey) { PlayStoreManager.offeredPackages(context) }
    val overrideCount = remember(refreshKey) { PlayStoreManager.countCustomOverrides(context) }
    val storeIconVisible = remember(refreshKey) { LauncherIconsManager.isStoreIconUserVisible(context) }
    val verifyIconVisible = remember(refreshKey) { LauncherIconsManager.isGoogleVerifyIconUserVisible(context) }

    val modeCards = remember {
        listOf(
            Triple(PlayStoreCatalog.MODE_KOSHER, R.string.store_mode_kosher_title, R.string.store_mode_kosher_sub),
            Triple(PlayStoreCatalog.MODE_WORK, R.string.store_mode_work_title, R.string.store_mode_work_sub),
            Triple(PlayStoreCatalog.MODE_LITE, R.string.store_mode_lite_title, R.string.store_mode_lite_sub),
            Triple(PlayStoreCatalog.MODE_CUSTOM, R.string.store_mode_custom_title, R.string.store_mode_custom_sub),
            Triple(PlayStoreCatalog.MODE_CLOSED, R.string.store_mode_closed_title, R.string.store_mode_closed_sub),
        )
    }

    val allCatalogItems = remember(extras) {
        val base = DefaultStoreCatalog.CATALOG.map { meta ->
            CustomizerItem(
                packageName = meta.app.packageName,
                label = meta.app.label,
                tier = meta.app.tier,
                category = meta.category,
                access = meta.app.access,
                isCustomExtra = false
            )
        }
        val basePkgs = base.map { it.packageName }.toSet()
        val extraOnly = extras.filter { it.packageName !in basePkgs }.map { ex ->
            CustomizerItem(
                packageName = ex.packageName,
                label = ex.label,
                tier = 0,
                category = Category.UTILITIES,
                access = ex.access,
                isCustomExtra = true
            )
        }
        extraOnly + base
    }

    val filteredItems = remember(allCatalogItems, searchQuery, selectedCategory) {
        val q = searchQuery.trim().lowercase(Locale.ROOT)
        allCatalogItems.filter { item ->
            val matchCat = selectedCategory == null || item.category == selectedCategory
            val matchQ = q.isEmpty() ||
                item.label.lowercase(Locale.ROOT).contains(q) ||
                item.packageName.lowercase(Locale.ROOT).contains(q)
            matchCat && matchQ
        }
    }

    if (showSavePresetDialog) {
        SaveFullPresetDialog(
            policyManager = policyManager,
            onDismiss = { showSavePresetDialog = false }
        )
    }

    if (showAddDialog) {
        var pkg by remember { mutableStateOf("") }
        var label by remember { mutableStateOf("") }
        var noWeb by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            containerColor = mk.surface,
            shape = RoundedCornerShape(28.dp),
            title = { Text(stringResource(R.string.store_admin_add_app), color = mk.ink, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = pkg,
                        onValueChange = { pkg = it },
                        label = { Text(stringResource(R.string.store_admin_pkg_hint)) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = mikudTextFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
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
            },
            confirmButton = {
                Button(
                    onClick = {
                        val access = if (noWeb) PlayStoreCatalog.ACCESS_NO_WEB else PlayStoreCatalog.ACCESS_FULL
                        val ok = PlayStoreManager.addExtraApp(context, pkg, label, access)
                        if (ok) {
                            showAddDialog = false
                            refreshKey++
                        } else {
                            Toast.makeText(context, context.getString(R.string.store_admin_invalid_pkg), Toast.LENGTH_SHORT).show()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = mk.acc, contentColor = mk.onAcc),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text(stringResource(R.string.store_admin_save), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) {
                    Text(stringResource(R.string.ui_dash_cancel), color = mk.muted)
                }
            }
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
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
                            Text(stringResource(R.string.store_app_label), color = mk.heroInk, fontWeight = FontWeight.ExtraBold, fontSize = 19.sp)
                            Text(stringResource(R.string.store_mirrors_subtitle), color = mk.heroSub, fontSize = 12.sp)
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
                            Text(stringResource(R.string.store_admin_open_cta), fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1)
                        }
                        FilledTonalButton(
                            onClick = { showSavePresetDialog = true },
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = mk.surface.copy(alpha = if (mk.isDark) 0.25f else 0.85f),
                                contentColor = mk.heroInk
                            ),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Icon(Icons.Rounded.Save, contentDescription = stringResource(R.string.store_save_preset_btn), modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }

        // 5 Store profile modes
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
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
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
                MikudSectionHeader(
                    title = stringResource(R.string.store_customize_title),
                    trailing = {
                        TextButton(onClick = { showAddDialog = true }) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp), tint = mk.acc)
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.store_admin_add_short), color = mk.acc, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                )
                Text(stringResource(R.string.store_customize_sub), color = mk.muted, fontSize = 12.sp, lineHeight = 16.sp)

                if (currentMode == PlayStoreCatalog.MODE_CUSTOM) {
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedButton(
                            onClick = { PlayStoreManager.seedCustomFromTier(context, PlayStoreCatalog.MODE_KOSHER); refreshKey++ },
                            shape = RoundedCornerShape(999.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                        ) {
                            Text(stringResource(R.string.store_seed_from, stringResource(R.string.store_mode_kosher_short)), fontSize = 11.5.sp)
                        }
                        OutlinedButton(
                            onClick = { PlayStoreManager.seedCustomFromTier(context, PlayStoreCatalog.MODE_WORK); refreshKey++ },
                            shape = RoundedCornerShape(999.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                        ) {
                            Text(stringResource(R.string.store_seed_from, stringResource(R.string.store_mode_work_short)), fontSize = 11.5.sp)
                        }
                        OutlinedButton(
                            onClick = { PlayStoreManager.seedCustomFromTier(context, PlayStoreCatalog.MODE_LITE); refreshKey++ },
                            shape = RoundedCornerShape(999.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                        ) {
                            Text(stringResource(R.string.store_seed_from, stringResource(R.string.store_mode_lite_short)), fontSize = 11.5.sp)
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
                        Text(stringResource(R.string.store_reset_overrides), color = mk.acc, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }

                MikudSearchField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = stringResource(R.string.store_search_hint)
                )

                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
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
            }
        }

        items(filteredItems, key = { "cust_${it.packageName}" }) { item ->
            val enabled = item.packageName in offeredPkgs
            val tierText = when {
                item.isCustomExtra -> stringResource(R.string.store_mode_custom_short)
                item.tier == PlayStoreCatalog.TIER_KOSHER -> stringResource(R.string.store_mode_kosher_short)
                item.tier == PlayStoreCatalog.TIER_WORK -> stringResource(R.string.store_mode_work_short)
                item.tier == PlayStoreCatalog.TIER_LITE -> stringResource(R.string.store_mode_lite_short)
                else -> ""
            }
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
                        Text(item.label, color = mk.ink, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(categoryLabel(item.category), color = mk.muted, fontSize = 11.sp)
                            if (tierText.isNotBlank()) {
                                MikudStatusPill(
                                    text = tierText,
                                    containerColor = mk.surfaceSub,
                                    contentColor = mk.muted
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
                    if (item.isCustomExtra) {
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
                        enabled = currentMode != PlayStoreCatalog.MODE_CLOSED,
                        onCheckedChange = { checked ->
                            PlayStoreManager.setCatalogAppEnabled(context, item.packageName, checked)
                            refreshKey++
                        },
                        colors = mikudSwitchColors()
                    )
                }
            }
        }

        // Home screen icons
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                MikudSectionHeader(title = stringResource(R.string.home_icons_title))
                MikudCard(cornerRadius = 22.dp) {
                    Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) {
                        MikudSwitchRow(
                            label = stringResource(R.string.store_app_label),
                            subtitle = stringResource(R.string.store_icon_sub),
                            isChecked = storeIconVisible,
                            onCheckedChange = {
                                LauncherIconsManager.setStoreIconUserVisible(context, it)
                                refreshKey++
                                true
                            }
                        )
                        HorizontalDivider(color = mk.line, thickness = 0.8.dp)
                        MikudSwitchRow(
                            label = stringResource(R.string.widget_verify_label),
                            subtitle = stringResource(R.string.verify_icon_sub),
                            isChecked = verifyIconVisible,
                            onCheckedChange = {
                                LauncherIconsManager.setGoogleVerifyIconUserVisible(context, it)
                                refreshKey++
                                true
                            }
                        )
                    }
                }
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }
}
