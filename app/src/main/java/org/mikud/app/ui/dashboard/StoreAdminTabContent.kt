package org.mikud.app.ui.dashboard

import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import org.mikud.app.mdm.LauncherIconsManager
import org.mikud.app.mdm.PlayStoreCatalog
import org.mikud.app.mdm.PlayStoreManager
import org.mikud.app.store.PublicStoreClient
import org.mikud.app.store.PublicStorePolicy.GlobalSource
import org.mikud.app.ui.store.MikudStoreActivity
import org.mikud.app.ui.theme.MikudCard
import org.mikud.app.ui.theme.MikudIconBadge
import org.mikud.app.ui.theme.MikudSectionHeader
import org.mikud.app.ui.theme.MikudSegmentedBar
import org.mikud.app.ui.theme.MikudStatusPill
import org.mikud.app.ui.theme.MikudSwitchRow
import org.mikud.app.ui.theme.mikudColors
import org.mikud.app.ui.theme.mikudTextFieldColors

/**
 * Admin Store management tab inside Dashboard: Store mode cards (Closed/Kosher/Work/Lite),
 * direct launcher for Mikud Store, default download source, home-screen icons, and local extras.
 */
@Composable
fun StoreAdminTabContent(context: Context) {
    val mk = mikudColors()
    var refreshKey by remember { mutableIntStateOf(0) }
    var showAddDialog by remember { mutableStateOf(false) }

    val currentMode = remember(refreshKey) { PlayStoreManager.mode(context) }
    val globalSource = remember(refreshKey) { PublicStoreClient.getGlobalSource(context) }
    val extras = remember(refreshKey) { PlayStoreManager.extraApps(context) }
    val storeIconVisible = remember(refreshKey) { LauncherIconsManager.isStoreIconUserVisible(context) }
    val verifyIconVisible = remember(refreshKey) { LauncherIconsManager.isGoogleVerifyIconUserVisible(context) }

    val modeCards = remember(refreshKey) {
        listOf(
            Triple(PlayStoreCatalog.MODE_CLOSED, R.string.store_mode_closed_title, R.string.store_mode_closed_sub),
            Triple(PlayStoreCatalog.MODE_KOSHER, R.string.store_mode_kosher_title, R.string.store_mode_kosher_sub),
            Triple(PlayStoreCatalog.MODE_WORK, R.string.store_mode_work_title, R.string.store_mode_work_sub),
            Triple(PlayStoreCatalog.MODE_LITE, R.string.store_mode_lite_title, R.string.store_mode_lite_sub),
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
                            Text(
                                text = stringResource(R.string.store_app_label),
                                color = mk.heroInk,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 19.sp
                            )
                            Text(
                                text = stringResource(R.string.store_mirrors_subtitle),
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
                    Button(
                        onClick = {
                            DashboardActivity.isLaunchingInternalFlow = true
                            context.startActivity(Intent(context, MikudStoreActivity::class.java))
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = mk.acc, contentColor = mk.onAcc),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.store_admin_open_cta), fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Download Source
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                MikudSectionHeader(title = stringResource(R.string.store_source_header))
                MikudCard(cornerRadius = 22.dp) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MikudSegmentedBar(
                            options = listOf(
                                0 to stringResource(R.string.store_source_public),
                                1 to stringResource(R.string.store_source_play_short)
                            ),
                            selected = if (globalSource == GlobalSource.PUBLIC_SERVERS) 0 else 1,
                            onSelect = { idx ->
                                val next = if (idx == 0) GlobalSource.PUBLIC_SERVERS else GlobalSource.SAFE_PLAY_GUARD
                                PublicStoreClient.setGlobalSource(context, next)
                                refreshKey++
                            }
                        )
                        Text(
                            text = stringResource(R.string.store_source_explain),
                            color = mk.muted,
                            fontSize = 12.sp,
                            lineHeight = 16.sp
                        )
                    }
                }
            }
        }

        // 4 Store modes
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
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(titleRes),
                            color = if (selected) mk.accText else mk.ink,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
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

        // Local custom apps
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                MikudSectionHeader(
                    title = stringResource(R.string.store_admin_extras_title),
                    trailing = {
                        TextButton(onClick = { showAddDialog = true }) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp), tint = mk.acc)
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.store_admin_add_short), color = mk.acc, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                )
                MikudCard(cornerRadius = 22.dp) {
                    if (extras.isEmpty()) {
                        Text(
                            text = stringResource(R.string.store_admin_extras_empty),
                            color = mk.muted,
                            fontSize = 13.sp,
                            modifier = Modifier.padding(16.dp)
                        )
                    } else {
                        extras.forEachIndexed { idx, app ->
                            if (idx > 0) HorizontalDivider(color = mk.line, thickness = 0.8.dp)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = app.label,
                                        color = mk.ink,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 14.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = app.packageName,
                                        color = mk.muted,
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (app.access == PlayStoreCatalog.ACCESS_NO_WEB) {
                                    MikudStatusPill(
                                        text = stringResource(R.string.store_access_noweb),
                                        containerColor = mk.warnSoft,
                                        contentColor = mk.warn
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        PlayStoreManager.removeExtraApp(context, app.packageName)
                                        refreshKey++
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

        // Legacy Safe Google Play Guard card inside Store tab
        item {
            PlayStoreModeGroup(
                refreshKey = refreshKey,
                onChanged = { refreshKey++ }
            )
        }

        item { Spacer(Modifier.height(16.dp)) }
    }
}
