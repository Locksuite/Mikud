package org.mikud.app.ui.dashboard

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.mikud.app.R
import org.mikud.app.mdm.IsraeliAppCatalog
import org.mikud.app.mdm.PolicyManager
import org.mikud.app.ui.ltr
import org.mikud.app.ui.theme.mikudColors
import org.mikud.app.util.PlayStoreSurgicalManager

private data class SafePlayAppOption(
    val packageName: String,
    val label: String,
    val installed: Boolean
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

    // 1. User's Internet Allowlist apps (Gmail, Waze, etc.)
    for (pkg in policyManager.getInternetAllowedApps()) {
        if (!policyManager.canHaveInternet(pkg)) continue
        val catalogLabel = IsraeliAppCatalog.byPackage(pkg)?.label ?: pkg
        val inst = isInstalled(pkg)
        map[pkg] = SafePlayAppOption(pkg, resolveLabel(pkg, catalogLabel), inst)
    }

    // 2. Full verified Israeli App Catalog (banks, health, transit, government)
    for (s in IsraeliAppCatalog.SUGGESTIONS) {
        if (s.packageName in map) continue
        val inst = isInstalled(s.packageName)
        map[s.packageName] = SafePlayAppOption(s.packageName, resolveLabel(s.packageName, s.label), inst)
    }

    // 3. Installed launchable apps that are allowed (not browsers / WebView / Mikud)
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
    } catch (_: Exception) {
    }

    return map.values.sortedWith(
        compareBy<SafePlayAppOption> { it.installed }.thenBy { it.label.lowercase() }
    )
}

/**
 * Offline Safe Google Play Guard & Approved-App Launcher card.
 *
 * Replaces the old multi-tier store mode selector (which depended on a removed remote store)
 * with a working, 100% offline single-app Google Play Guard:
 *  - Opens ONLY the selected app's listing in Google Play with zero images/icons (blocked via DNS).
 *  - Automatically exits and re-locks Google Play if the user navigates away, taps search/tabs,
 *    or scrolls past the app header.
 *  - Temporarily grants DNS-filtered connectivity even in Profile 1 / Profile 2 and immediately
 *    re-locks the firewall when the install or update finishes.
 */
@Composable
fun PlayStoreModeGroup(refreshKey: Int, onChanged: () -> Unit) {
    val context = LocalContext.current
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

    PolicyGroupCard(title = stringResource(R.string.ui_ps_title)) {
        Text(
            text = stringResource(R.string.ui_ps_safe_guard_explain),
            color = mikudColors().muted,
            fontSize = 12.sp,
            modifier = Modifier.padding(bottom = 10.dp)
        )

        if (surgicalState.active) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(mikudColors().accSoft)
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val activeLabel = surgicalState.appLabel ?: surgicalState.packageName.orEmpty()
                val pctSuffix = surgicalState.progress?.let { " ($it%)" }.orEmpty()
                Text(
                    text = stringResource(R.string.ui_ps_active_session, activeLabel + pctSuffix),
                    color = mikudColors().ink,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
                OutlinedButton(
                    onClick = {
                        PlayStoreSurgicalManager.cancel(context, returnToStore = false)
                        onChanged()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(stringResource(R.string.ui_ps_cancel_session), color = mikudColors().danger, fontSize = 12.sp)
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
        }

        Button(
            onClick = { showAppPicker = true },
            colors = ButtonDefaults.buttonColors(
                containerColor = mikudColors().acc,
                contentColor = mikudColors().onAcc
            ),
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(10.dp)
        ) {
            Text(
                text = stringResource(R.string.ui_ps_open_approved_btn),
                fontWeight = FontWeight.Bold,
                fontSize = 13.5.sp
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = customPkg,
                onValueChange = { customPkg = it },
                label = { Text(stringResource(R.string.ui_ps_custom_pkg_hint), fontSize = 12.sp) },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            OutlinedButton(
                onClick = {
                    val pkg = customPkg.trim()
                    if (pkg.isNotEmpty()) {
                        val lbl = IsraeliAppCatalog.byPackage(pkg)?.label ?: pkg
                        launchSafeListing(pkg, lbl)
                    }
                }
            ) {
                Text(stringResource(R.string.ui_ps_open_pkg_short), color = mikudColors().acc, fontWeight = FontWeight.Bold)
            }
        }
    }

    if (showAppPicker) {
        var query by remember { mutableStateOf("") }
        val options = remember(refreshKey) { buildSafePlayOptions(context, policyManager) }
        AlertDialog(
            onDismissRequest = { showAppPicker = false },
            containerColor = mikudColors().surface,
            title = {
                Text(
                    stringResource(R.string.ui_ps_picker_title),
                    color = mikudColors().acc,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        label = { Text(stringResource(R.string.internet_list_search)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    val q = query.trim().lowercase()
                    val filtered = options.filter {
                        q.isEmpty() || it.label.lowercase().contains(q) || it.packageName.lowercase().contains(q)
                    }
                    LazyColumn(modifier = Modifier.heightIn(max = 360.dp)) {
                        items(filtered, key = { it.packageName }) { item ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        showAppPicker = false
                                        launchSafeListing(item.packageName, item.label)
                                    }
                                    .padding(vertical = 8.dp, horizontal = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(item.label, color = mikudColors().ink, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
                                    Text(item.packageName.ltr(), color = mikudColors().muted, fontSize = 10.5.sp)
                                }
                                Text(
                                    text = stringResource(
                                        if (item.installed) R.string.ui_ps_badge_update else R.string.ui_ps_badge_install
                                    ),
                                    color = if (item.installed) mikudColors().ok else mikudColors().acc,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showAppPicker = false }) {
                    Text(stringResource(R.string.ui_cancel), color = mikudColors().muted)
                }
            }
        )
    }
}
