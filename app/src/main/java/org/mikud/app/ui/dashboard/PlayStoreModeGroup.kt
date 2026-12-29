package org.mikud.app.ui.dashboard

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.mikud.app.R
import org.mikud.app.mdm.IsraeliAppCatalog
import org.mikud.app.mdm.PolicyManager
import org.mikud.app.ui.ltr
import org.mikud.app.ui.theme.MikudCard
import org.mikud.app.ui.theme.MikudIconBadge
import org.mikud.app.ui.theme.MikudSearchField
import org.mikud.app.ui.theme.MikudStatusPill
import org.mikud.app.ui.theme.MikudTonalCard
import org.mikud.app.ui.theme.mikudColors
import org.mikud.app.ui.theme.mikudTextFieldColors
import org.mikud.app.util.PlayStoreSurgicalManager

private data class SafePlayAppOption(
    val packageName: String,
    val label: String,
    val installed: Boolean,
)

private val SAFE_PLAY_PKG_REGEX = Regex("^[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z0-9_]+)+$")

private fun buildSafePlayOptions(context: Context, policyManager: PolicyManager): List<SafePlayAppOption> {
    val pm = context.packageManager
    val map = LinkedHashMap<String, SafePlayAppOption>()

    fun isInstalled(pkg: String): Boolean = try {
        pm.getApplicationInfo(pkg, 0)
        true
    } catch (_: Exception) {
        false
    }

    fun resolveLabel(pkg: String, fallback: String): String = try {
        pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString().ifBlank { fallback }
    } catch (_: Exception) {
        fallback
    }

    for (pkg in policyManager.getInternetAllowedApps()) {
        if (!policyManager.canHaveInternet(pkg)) continue
        val catalogLabel = IsraeliAppCatalog.byPackage(pkg)?.label ?: pkg
        map[pkg] = SafePlayAppOption(pkg, resolveLabel(pkg, catalogLabel), isInstalled(pkg))
    }

    for (s in IsraeliAppCatalog.SUGGESTIONS) {
        if (s.packageName in map) continue
        map[s.packageName] = SafePlayAppOption(s.packageName, resolveLabel(s.packageName, s.label), isInstalled(s.packageName))
    }

    try {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        @Suppress("DEPRECATION")
        val resolved = pm.queryIntentActivities(intent, PackageManager.MATCH_ALL)
        for (ri in resolved) {
            val pkg = ri.activityInfo.packageName
            if (pkg in map || !policyManager.canHaveInternet(pkg)) continue
            val lbl = try { ri.loadLabel(pm).toString() } catch (_: Exception) { pkg }
            map[pkg] = SafePlayAppOption(pkg, lbl, installed = true)
        }
    } catch (_: Exception) { }

    return map.values.sortedWith(
        compareBy<SafePlayAppOption> { it.installed }.thenBy { it.label.lowercase() }
    )
}

/**
 * Offline Safe Google Play Guard & Approved-App Launcher card.
 */
@Composable
fun PlayStoreModeGroup(refreshKey: Int, onChanged: () -> Unit) {
    val context = LocalContext.current
    val mk = mikudColors()
    val policyManager = remember { PolicyManager(context) }
    val surgicalState by PlayStoreSurgicalManager.state.collectAsState()
    var showAppPicker by remember { mutableStateOf(false) }
    var customPkg by remember { mutableStateOf("") }

    fun launchSafeListing(pkg: String, label: String) {
        val cleanPkg = pkg.trim()
        if (!SAFE_PLAY_PKG_REGEX.matches(cleanPkg) || !policyManager.canHaveInternet(cleanPkg)) {
            Toast.makeText(context, context.getString(R.string.ui_ps_invalid_pkg), Toast.LENGTH_LONG).show()
            return
        }
        DashboardActivity.isLaunchingInternalFlow = true
        val err = PlayStoreSurgicalManager.start(context, cleanPkg, label.ifBlank { cleanPkg })
        if (err != null) {
            DashboardActivity.isLaunchingInternalFlow = false
            Toast.makeText(context, err, Toast.LENGTH_LONG).show()
        } else {
            onChanged()
        }
    }

    MikudCard(cornerRadius = 24.dp) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                MikudIconBadge(
                    icon = Icons.Rounded.ShoppingBag,
                    tint = Color(0xFF0284C7),
                    containerColor = Color(0xFF0284C7).copy(alpha = 0.14f),
                    size = 42.dp,
                    cornerRadius = 14.dp,
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.ui_ps_title),
                        color = mk.ink,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = stringResource(R.string.ui_ps_safe_guard_explain),
                        color = mk.muted,
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                    )
                }
            }

            if (surgicalState.active) {
                MikudTonalCard(containerColor = mk.accSoft, cornerRadius = 16.dp) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        val activeLabel = surgicalState.appLabel ?: surgicalState.packageName.orEmpty()
                        val pctSuffix = surgicalState.progress?.let { " ($it%)" }.orEmpty()
                        Text(
                            text = stringResource(R.string.ui_ps_active_session, activeLabel + pctSuffix),
                            color = mk.accText,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        OutlinedButton(
                            onClick = {
                                PlayStoreSurgicalManager.cancel(context, returnToStore = false)
                                onChanged()
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = stringResource(R.string.ui_ps_cancel_session),
                                color = mk.danger,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                            )
                        }
                    }
                }
            }

            Button(
                onClick = { showAppPicker = true },
                colors = ButtonDefaults.buttonColors(
                    containerColor = mk.acc,
                    contentColor = mk.onAcc,
                ),
                shape = RoundedCornerShape(16.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.ui_ps_open_approved_btn),
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = customPkg,
                    onValueChange = { customPkg = it },
                    label = { Text(stringResource(R.string.ui_ps_custom_pkg_hint), fontSize = 12.sp) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = mikudTextFieldColors(),
                    modifier = Modifier.weight(1f),
                )
                FilledTonalButton(
                    onClick = {
                        val pkg = customPkg.trim()
                        if (pkg.isNotEmpty()) {
                            val lbl = IsraeliAppCatalog.byPackage(pkg)?.label ?: pkg
                            launchSafeListing(pkg, lbl)
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = mk.accSoft,
                        contentColor = mk.accText,
                    ),
                ) {
                    Text(
                        text = stringResource(R.string.ui_ps_open_pkg_short),
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }

    if (showAppPicker) {
        var query by remember { mutableStateOf("") }
        val options = remember(refreshKey) { buildSafePlayOptions(context, policyManager) }
        AlertDialog(
            onDismissRequest = { showAppPicker = false },
            containerColor = mk.surface,
            shape = RoundedCornerShape(28.dp),
            title = {
                Text(
                    text = stringResource(R.string.ui_ps_picker_title),
                    color = mk.ink,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    MikudSearchField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = stringResource(R.string.internet_list_search),
                    )
                    val q = query.trim().lowercase()
                    val filtered = options.filter {
                        q.isEmpty() || it.label.lowercase().contains(q) || it.packageName.lowercase().contains(q)
                    }
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 360.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        items(filtered, key = { it.packageName }) { item ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = mk.surfaceSub,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable {
                                        showAppPicker = false
                                        launchSafeListing(item.packageName, item.label)
                                    },
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = item.label,
                                            color = mk.ink,
                                            fontSize = 13.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = item.packageName.ltr(),
                                            color = mk.muted,
                                            fontFamily = FontFamily.Monospace,
                                            fontSize = 10.5.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    MikudStatusPill(
                                        text = stringResource(
                                            if (item.installed) R.string.ui_ps_badge_update else R.string.ui_ps_badge_install
                                        ),
                                        containerColor = if (item.installed) mk.okSoft else mk.accSoft,
                                        contentColor = if (item.installed) mk.okText else mk.accText,
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showAppPicker = false }) {
                    Text(stringResource(R.string.ui_cancel), color = mk.muted)
                }
            },
        )
    }
}
