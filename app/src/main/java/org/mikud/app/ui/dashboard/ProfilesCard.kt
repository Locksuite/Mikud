package org.mikud.app.ui.dashboard

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.mikud.app.R
import org.mikud.app.mdm.DefaultStoreCatalog
import org.mikud.app.mdm.EnrollmentProfiles
import org.mikud.app.mdm.EnrollmentProfiles.Track
import org.mikud.app.mdm.GracePeriodManager
import org.mikud.app.mdm.IsraeliAppCatalog
import org.mikud.app.mdm.PlayStoreCatalog
import org.mikud.app.mdm.PlayStoreManager
import org.mikud.app.mdm.PolicyManager
import org.mikud.app.mdm.ProfileNotifier
import org.mikud.app.security.LockoutStatus
import org.mikud.app.security.PinGatePolicy
import org.mikud.app.security.PinManager
import org.mikud.app.security.SessionManager
import org.mikud.app.store.StoreAppIcon
import org.mikud.app.ui.ltr
import org.mikud.app.ui.store.categoryLabel
import org.mikud.app.ui.theme.MikudCard
import org.mikud.app.ui.theme.MikudFilterChip
import org.mikud.app.ui.theme.MikudIconBadge
import org.mikud.app.ui.theme.MikudSearchField
import org.mikud.app.ui.theme.MikudSegmentedBar
import org.mikud.app.ui.theme.MikudStatusPill
import org.mikud.app.ui.theme.MikudTonalCard
import org.mikud.app.ui.theme.mikudColors
import org.mikud.app.ui.theme.mikudSwitchColors
import org.mikud.app.ui.theme.mikudTextFieldColors

@Composable
fun PinConfirmDialog(message: String, onDismiss: () -> Unit, onConfirmed: () -> Unit) {
    val context = LocalContext.current
    val mk = mikudColors()
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = mk.surface,
        shape = RoundedCornerShape(28.dp),
        icon = {
            MikudIconBadge(
                icon = Icons.Rounded.Lock,
                tint = mk.acc,
                containerColor = mk.accSoft,
                size = 44.dp,
                cornerRadius = 16.dp,
            )
        },
        title = {
            Text(stringResource(R.string.pin_dialog_title), color = mk.ink, fontWeight = FontWeight.Bold, fontSize = 18.sp)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(message, color = mk.muted, fontSize = 13.sp)
                OutlinedTextField(
                    value = pin,
                    onValueChange = { pin = it; error = "" },
                    label = { Text(stringResource(R.string.pin_dialog_label)) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    shape = RoundedCornerShape(16.dp),
                    colors = mikudTextFieldColors(),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (error.isNotEmpty()) {
                    Text(error, color = mk.danger, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (PinManager.verifyPin(context, pin)) {
                        PinManager.resetAttempts(context)
                        pin = ""
                        onConfirmed()
                    } else {
                        pin = ""
                        when (val st = PinManager.recordFailedAttempt(context)) {
                            is LockoutStatus.LockedOut -> {
                                Toast.makeText(context, context.getString(R.string.pin_dialog_locked), Toast.LENGTH_LONG).show()
                                SessionManager.closeSession()
                                (context as? Activity)?.finish()
                            }
                            is LockoutStatus.Warning -> {
                                error = context.getString(R.string.pin_dialog_wrong, st.remainingAttempts)
                            }
                        }
                    }
                },
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = mk.acc, contentColor = mk.onAcc),
            ) {
                Text(stringResource(R.string.pin_dialog_confirm), fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.pin_dialog_cancel), color = mk.muted)
            }
        },
    )
}

private class PendingPin(val message: String, val action: () -> Unit)

@Composable
internal fun SaveFullPresetDialog(
    policyManager: PolicyManager,
    onDismiss: () -> Unit,
    onSaved: () -> Unit = {}
) {
    val context = LocalContext.current
    val mk = mikudColors()
    val scope = rememberCoroutineScope()
    var presetName by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = mk.surface,
        shape = RoundedCornerShape(28.dp),
        icon = {
            MikudIconBadge(icon = Icons.Rounded.Save, tint = mk.acc, containerColor = mk.accSoft, size = 44.dp, cornerRadius = 16.dp)
        },
        title = {
            Text(stringResource(R.string.store_save_preset_title), color = mk.ink, fontWeight = FontWeight.Bold, fontSize = 18.sp)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(stringResource(R.string.ui_dash_saves_all_active_policies_and), color = mk.muted, fontSize = 12.sp, lineHeight = 17.sp)
                OutlinedTextField(
                    value = presetName,
                    onValueChange = { presetName = it },
                    label = { Text(stringResource(R.string.ui_dash_e_g_strong_block_a)) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = mikudTextFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val clean = presetName.trim()
                    if (clean.isEmpty()) {
                        Toast.makeText(context, context.getString(R.string.ui_dash_enter_a_name_for_the), Toast.LENGTH_SHORT).show()
                        return@Button
                    }
                    scope.launch {
                        withContext(Dispatchers.IO) {
                            val json = policyManager.exportPolicyPresetJson(clean)
                            policyManager.saveLocalPreset(clean, json)
                        }
                        Toast.makeText(context, context.getString(R.string.store_save_preset_saved, clean), Toast.LENGTH_LONG).show()
                        onSaved()
                        onDismiss()
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = mk.acc, contentColor = mk.onAcc),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text(stringResource(R.string.store_admin_save), fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.ui_dash_cancel), color = mk.muted)
            }
        }
    )
}

@Composable
fun MasterProfilesCard(
    policyManager: PolicyManager,
    onApplied: () -> Unit,
    onOpenStoreCustomizer: () -> Unit = {},
) {
    val context = LocalContext.current
    val mk = mikudColors()
    val scope = rememberCoroutineScope()
    var tick by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var pending by remember { mutableStateOf<PendingPin?>(null) }
    var showEndGraceChooser by remember { mutableStateOf(false) }
    var showSavePresetDialog by remember { mutableStateOf(false) }

    val appliedId = remember(tick) { EnrollmentProfiles.canonicalId(policyManager.getAppliedMasterProfileId()) }
    val appliedProfile = remember(appliedId) { EnrollmentProfiles.byId(appliedId) }
    val graceActive = remember(tick) { GracePeriodManager.isActive(context) }
    val graceRemaining = remember(tick) { GracePeriodManager.remainingMs(context) }
    val graceTarget = remember(tick) {
        if (GracePeriodManager.isTargetChosen(context)) GracePeriodManager.targetProfile(context) else null
    }
    val choicePending = remember(tick) { GracePeriodManager.isChoicePending(context) }
    val installPinRequired = remember(tick) { policyManager.isOfflineInstallPinRequired() }
    val customOverridesCount = remember(tick) { PlayStoreManager.countCustomOverrides(context) }

    var selectedTrack by remember {
        mutableStateOf(
            if (appliedProfile?.track == Track.OPEN_INSTALLS) Track.OPEN_INSTALLS
            else Track.LOCKED_STORE
        )
    }

    fun requirePin(action: PinGatePolicy.Action, message: String, block: () -> Unit) {
        val needs = PinGatePolicy.requiresPin(action, installPinRequired, graceActive)
        if (needs) pending = PendingPin(message, block) else block()
    }

    fun applyProfile(id: String) {
        busy = true
        scope.launch {
            val ok = withContext(Dispatchers.IO) { policyManager.applyMasterProfile(id) }
            busy = false
            tick++
            if (ok) {
                onApplied()
                Toast.makeText(
                    context,
                    context.getString(R.string.profiles_applied_toast, EnrollmentProfiles.presetNameFor(id)),
                    Toast.LENGTH_LONG,
                ).show()
            } else {
                Toast.makeText(context, context.getString(R.string.profiles_apply_failed), Toast.LENGTH_LONG).show()
            }
        }
    }

    if (showSavePresetDialog) {
        SaveFullPresetDialog(
            policyManager = policyManager,
            onDismiss = { showSavePresetDialog = false }
        )
    }

    MikudCard(cornerRadius = 24.dp) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(stringResource(R.string.profiles_card_title), color = mk.ink, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                Text(stringResource(R.string.profiles_card_subtitle), color = mk.muted, fontSize = 12.sp)
            }

            if (choicePending) {
                ProfileNoticeBanner(stringResource(R.string.profiles_choice_pending), mk.warnSoft, mk.warn)
            }
            if (graceActive) {
                ProfileNoticeBanner(
                    stringResource(R.string.grace_active, ProfileNotifier.formatRemaining(graceRemaining)),
                    mk.accSoft,
                    mk.accText,
                )
                OutlinedButton(
                    onClick = {
                        requirePin(PinGatePolicy.Action.END_GRACE_NOW, context.getString(R.string.grace_end_now)) {
                            showEndGraceChooser = true
                        }
                    },
                    enabled = !busy,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Rounded.Schedule, contentDescription = null, modifier = Modifier.size(16.dp), tint = mk.acc)
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.grace_end_now), color = mk.acc, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }

            // 2-Track ("Maslulim") Selector
            MikudSegmentedBar(
                options = listOf(
                    Track.OPEN_INSTALLS to stringResource(R.string.track_open_installs_title),
                    Track.LOCKED_STORE to stringResource(R.string.track_locked_store_title),
                ),
                selected = selectedTrack,
                onSelect = { selectedTrack = it }
            )

            ProfileNoticeBanner(
                text = stringResource(
                    if (selectedTrack == Track.OPEN_INSTALLS) R.string.track_open_installs_sub
                    else R.string.track_locked_store_sub
                ),
                bg = if (selectedTrack == Track.OPEN_INSTALLS) mk.warnSoft.copy(alpha = 0.7f) else mk.accSoft.copy(alpha = 0.7f),
                fg = if (selectedTrack == Track.OPEN_INSTALLS) mk.warn else mk.accText
            )

            val trackProfiles = if (selectedTrack == Track.OPEN_INSTALLS) {
                EnrollmentProfiles.OPEN_INSTALL_PROFILES
            } else {
                EnrollmentProfiles.LOCKED_STORE_PROFILES
            }

            trackProfiles.forEach { profile ->
                val isApplied = !graceActive && profile.id == appliedId
                val isTarget = graceActive && profile.id == graceTarget
                val highlighted = isApplied || isTarget
                val storeCount = remember(profile.id, tick) {
                    if (profile.storeMode != null && PlayStoreCatalog.isOpen(profile.storeMode)) {
                        PlayStoreManager.countForMode(context, profile.storeMode)
                    } else 0
                }

                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = if (highlighted) mk.accSoft else mk.surfaceSub.copy(alpha = 0.55f),
                    border = if (highlighted) BorderStroke(1.5.dp, mk.acc) else null,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = if (highlighted) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                contentDescription = null,
                                tint = if (highlighted) mk.acc else mk.muted,
                                modifier = Modifier.size(22.dp),
                            )
                            Text(
                                text = profile.label,
                                color = if (highlighted) mk.accText else mk.ink,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                modifier = Modifier.weight(1f),
                            )
                            if (storeCount > 0) {
                                MikudStatusPill(
                                    text = "$storeCount",
                                    containerColor = if (highlighted) mk.acc else mk.surface,
                                    contentColor = if (highlighted) mk.onAcc else mk.ink
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            when (profile.network) {
                                EnrollmentProfiles.NetworkMode.NONE -> MikudStatusPill(
                                    text = stringResource(R.string.profile_chip_no_net),
                                    containerColor = mk.dangerSoft,
                                    contentColor = mk.dangerText,
                                )
                                EnrollmentProfiles.NetworkMode.ALLOWLIST -> MikudStatusPill(
                                    text = stringResource(R.string.profile_chip_allowlist),
                                    containerColor = mk.warnSoft,
                                    contentColor = mk.warn,
                                )
                                else -> MikudStatusPill(
                                    text = stringResource(R.string.profile_chip_dns_filter),
                                    containerColor = mk.okSoft,
                                    contentColor = mk.okText,
                                )
                            }
                            if (isApplied && customOverridesCount > 0 && profile.track == Track.LOCKED_STORE && profile.id != EnrollmentProfiles.PROFILE_CUSTOM_STORE) {
                                MikudStatusPill(
                                    text = stringResource(R.string.store_customized_badge, customOverridesCount),
                                    containerColor = mk.warnSoft,
                                    contentColor = mk.warn
                                )
                            }
                            if (isApplied) {
                                MikudStatusPill(
                                    text = stringResource(R.string.profiles_applied),
                                    containerColor = mk.acc,
                                    contentColor = mk.onAcc,
                                )
                            }
                            if (isTarget) {
                                MikudStatusPill(
                                    text = stringResource(R.string.profiles_chosen_for_grace),
                                    containerColor = mk.okSoft,
                                    contentColor = mk.okText,
                                )
                            }
                        }

                        Text(
                            text = profile.summary,
                            color = if (highlighted) mk.accText.copy(alpha = 0.88f) else mk.muted,
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                        )
                        profile.warning?.let { warn ->
                            Surface(shape = RoundedCornerShape(12.dp), color = mk.warnSoft.copy(alpha = 0.75f)) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.Top,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(Icons.Rounded.Warning, contentDescription = null, tint = mk.warn, modifier = Modifier.size(14.dp).padding(top = 1.dp))
                                    Text(warn, color = mk.warn, fontSize = 11.sp, lineHeight = 15.sp)
                                }
                            }
                        }

                        if (!isApplied) {
                            Button(
                                onClick = {
                                    requirePin(PinGatePolicy.Action.CHOOSE_PROFILE, profile.label) {
                                        if (graceActive) {
                                            GracePeriodManager.chooseTarget(context, profile.id)
                                            tick++
                                            Toast.makeText(context, context.getString(R.string.grace_choose_target_toast, profile.label), Toast.LENGTH_LONG).show()
                                        } else {
                                            applyProfile(profile.id)
                                        }
                                    }
                                },
                                enabled = !busy,
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = mk.acc, contentColor = mk.onAcc),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = stringResource(if (graceActive) R.string.profiles_choose else R.string.profiles_apply_now),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                )
                            }
                        }
                    }
                }
            }

            if (selectedTrack == Track.OPEN_INSTALLS) {
                InternetAllowlistSection(
                    policyManager = policyManager,
                    profileUsesList = graceActive ||
                        appliedId == EnrollmentProfiles.PROFILE_SELECTED_APPS ||
                        graceTarget == EnrollmentProfiles.PROFILE_SELECTED_APPS,
                    tick = tick,
                    onChanged = { tick++ },
                    requirePin = { action, msg, block -> requirePin(action, msg, block) },
                )

                MikudTonalCard(cornerRadius = 18.dp) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = stringResource(R.string.install_pin_switch_title),
                                color = mk.ink,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                modifier = Modifier.weight(1f).padding(end = 8.dp),
                            )
                            Switch(
                                checked = installPinRequired,
                                enabled = !busy,
                                colors = mikudSwitchColors(),
                                onCheckedChange = { wanted ->
                                    requirePin(
                                        PinGatePolicy.Action.TOGGLE_INSTALL_PIN_SWITCH,
                                        context.getString(R.string.install_pin_switch_title),
                                    ) {
                                        scope.launch {
                                            withContext(Dispatchers.IO) { policyManager.setOfflineInstallPinRequired(wanted) }
                                            tick++
                                        }
                                    }
                                },
                            )
                        }
                        Text(
                            text = stringResource(if (installPinRequired) R.string.install_pin_switch_on else R.string.install_pin_switch_off),
                            color = mk.muted,
                            fontSize = 11.sp,
                        )
                    }
                }
            } else {
                ProfileNoticeBanner(stringResource(R.string.track_locked_banner), mk.surfaceSub, mk.ink)
                FilledTonalButton(
                    onClick = onOpenStoreCustomizer,
                    colors = ButtonDefaults.filledTonalButtonColors(containerColor = mk.accSoft, contentColor = mk.accText),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.Tune, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.store_customize_btn), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
            }

            // Save full setup (track + store profile + custom apps + allowlist + policies) as Preset
            OutlinedButton(
                onClick = { showSavePresetDialog = true },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Rounded.Save, contentDescription = null, tint = mk.acc, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.store_save_preset_btn), color = mk.acc, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            }
        }
    }

    pending?.let { p ->
        PinConfirmDialog(
            message = p.message,
            onDismiss = { pending = null },
            onConfirmed = {
                pending = null
                p.action()
            },
        )
    }

    if (showEndGraceChooser) {
        AlertDialog(
            onDismissRequest = { showEndGraceChooser = false },
            containerColor = mk.surface,
            shape = RoundedCornerShape(28.dp),
            title = {
                Text(stringResource(R.string.grace_end_now_dialog_title), color = mk.ink, fontWeight = FontWeight.Bold)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.grace_end_now_dialog_text), color = mk.muted, fontSize = 13.sp)
                    EnrollmentProfiles.SELECTABLE.forEach { profile ->
                        Button(
                            onClick = {
                                showEndGraceChooser = false
                                applyProfile(profile.id)
                            },
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = mk.acc, contentColor = mk.onAcc),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(profile.label, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showEndGraceChooser = false }) {
                    Text(stringResource(R.string.pin_dialog_cancel), color = mk.muted)
                }
            },
        )
    }
}

@Composable
private fun ProfileNoticeBanner(text: String, bg: Color, fg: Color) {
    Surface(shape = RoundedCornerShape(14.dp), color = bg, modifier = Modifier.fillMaxWidth()) {
        Text(
            text = text,
            color = fg,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            lineHeight = 16.sp,
            modifier = Modifier.padding(12.dp),
        )
    }
}

private data class InstalledApp(val packageName: String, val label: String)

private fun launchableApps(context: Context): List<InstalledApp> = try {
    val pm = context.packageManager
    val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    @Suppress("DEPRECATION")
    pm.queryIntentActivities(intent, PackageManager.MATCH_ALL)
        .map { InstalledApp(it.activityInfo.packageName, it.loadLabel(pm).toString()) }
        .distinctBy { it.packageName }
        .sortedBy { it.label.lowercase() }
} catch (_: Exception) {
    emptyList()
}

private fun isInstalled(context: Context, pkg: String): Boolean = try {
    context.packageManager.getApplicationInfo(pkg, 0)
    true
} catch (_: Exception) {
    false
}

private fun labelOf(context: Context, pkg: String): String = try {
    val pm = context.packageManager
    pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
} catch (_: Exception) {
    DefaultStoreCatalog.META_BY_PKG[pkg]?.app?.label
        ?: IsraeliAppCatalog.byPackage(pkg)?.label
        ?: pkg
}

@Composable
private fun InternetAllowlistSection(
    policyManager: PolicyManager,
    profileUsesList: Boolean,
    tick: Int,
    onChanged: () -> Unit,
    requirePin: (PinGatePolicy.Action, String, () -> Unit) -> Unit,
) {
    val context = LocalContext.current
    val mk = mikudColors()
    val scope = rememberCoroutineScope()
    val list = remember(tick) { policyManager.getInternetAllowedApps().toList() }
    var showCatalogPicker by remember { mutableStateOf(false) }
    var showInstalledPicker by remember { mutableStateOf(false) }

    fun add(pkg: String) {
        val label = labelOf(context, pkg)
        requirePin(PinGatePolicy.Action.ADD_INTERNET_APP, "+ $label") {
            scope.launch {
                val ok = withContext(Dispatchers.IO) { policyManager.addInternetAllowedApp(pkg) }
                onChanged()
                Toast.makeText(
                    context,
                    if (ok) context.getString(R.string.internet_list_added, label)
                    else context.getString(R.string.internet_list_forbidden),
                    Toast.LENGTH_SHORT,
                ).show()
            }
        }
    }

    MikudTonalCard(cornerRadius = 20.dp) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.internet_list_title), color = mk.ink, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Text(stringResource(R.string.internet_list_subtitle), color = mk.muted, fontSize = 11.5.sp, lineHeight = 16.sp)
            ProfileNoticeBanner(stringResource(R.string.internet_list_filter_warning), mk.warnSoft, mk.warn)
            if (!profileUsesList) {
                Text(stringResource(R.string.internet_list_inactive), color = mk.acc, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
            }
            if (list.isEmpty()) {
                Text(stringResource(R.string.internet_list_empty), color = mk.muted, fontSize = 12.sp)
            } else {
                list.forEach { pkg ->
                    val label = labelOf(context, pkg)
                    val inst = remember(pkg, tick) { isInstalled(context, pkg) }
                    Surface(shape = RoundedCornerShape(14.dp), color = mk.surface, modifier = Modifier.fillMaxWidth()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth().padding(start = 10.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                        ) {
                            StoreAppIcon(
                                packageName = pkg,
                                label = label,
                                category = DefaultStoreCatalog.categoryOf(pkg),
                                isInstalled = inst,
                                allowNetwork = false,
                                size = 34.dp,
                                cornerRadius = 10.dp
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(label, color = mk.ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(pkg.ltr(), color = mk.muted, fontFamily = FontFamily.Monospace, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            TextButton(
                                onClick = {
                                    requirePin(PinGatePolicy.Action.REMOVE_INTERNET_APP, "− $label") {
                                        scope.launch {
                                            withContext(Dispatchers.IO) { policyManager.removeInternetAllowedApp(pkg) }
                                            onChanged()
                                            Toast.makeText(context, context.getString(R.string.internet_list_removed, label), Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                },
                            ) {
                                Text(stringResource(R.string.internet_list_remove), color = mk.danger, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(
                    onClick = { showCatalogPicker = true },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(containerColor = mk.accSoft, contentColor = mk.accText),
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp)
                ) {
                    Icon(Icons.Rounded.ShoppingBag, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(5.dp))
                    Text(stringResource(R.string.internet_list_pick_catalog), fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                OutlinedButton(
                    onClick = { showInstalledPicker = true },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp), tint = mk.acc)
                    Spacer(Modifier.width(5.dp))
                    Text(stringResource(R.string.internet_list_pick_installed), color = mk.acc, fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }

    if (showCatalogPicker) {
        var query by remember { mutableStateOf("") }
        var catFilter by remember { mutableStateOf<DefaultStoreCatalog.Category?>(null) }
        val catalogItems = remember {
            DefaultStoreCatalog.CATALOG.filter { policyManager.canHaveInternet(it.app.packageName) }
        }
        AlertDialog(
            onDismissRequest = { showCatalogPicker = false },
            containerColor = mk.surface,
            shape = RoundedCornerShape(28.dp),
            title = { Text(stringResource(R.string.internet_list_pick_catalog), color = mk.ink, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    MikudSearchField(value = query, onValueChange = { query = it }, placeholder = stringResource(R.string.internet_list_search))
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        MikudFilterChip(
                            label = stringResource(R.string.store_cat_all),
                            selected = catFilter == null,
                            onClick = { catFilter = null }
                        )
                        catalogItems.map { it.category }.distinct().forEach { cat ->
                            MikudFilterChip(
                                label = categoryLabel(cat),
                                selected = catFilter == cat,
                                onClick = { catFilter = if (catFilter == cat) null else cat }
                            )
                        }
                    }
                    val q = query.trim().lowercase()
                    val filtered = catalogItems.filter {
                        it.app.packageName !in list &&
                            (catFilter == null || it.category == catFilter) &&
                            (q.isEmpty() || it.app.label.lowercase().contains(q) || it.app.packageName.contains(q))
                    }
                    LazyColumn(modifier = Modifier.heightIn(max = 320.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(filtered, key = { it.app.packageName }) { meta ->
                            val inst = remember(meta.app.packageName) { isInstalled(context, meta.app.packageName) }
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = mk.surfaceSub,
                                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable {
                                    showCatalogPicker = false
                                    add(meta.app.packageName)
                                }
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.padding(10.dp)
                                ) {
                                    StoreAppIcon(
                                        packageName = meta.app.packageName,
                                        label = meta.app.label,
                                        category = meta.category,
                                        isInstalled = inst,
                                        allowNetwork = false,
                                        size = 36.dp,
                                        cornerRadius = 11.dp
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(meta.app.label, color = mk.ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(categoryLabel(meta.category), color = mk.muted, fontSize = 10.5.sp)
                                    }
                                    if (!inst) {
                                        Text(stringResource(R.string.internet_list_not_installed), color = mk.muted, fontSize = 10.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showCatalogPicker = false }) {
                    Text(stringResource(R.string.pin_dialog_cancel), color = mk.muted)
                }
            }
        )
    }

    if (showInstalledPicker) {
        var query by remember { mutableStateOf("") }
        val apps = remember { launchableApps(context).filter { policyManager.canHaveInternet(it.packageName) } }
        AlertDialog(
            onDismissRequest = { showInstalledPicker = false },
            containerColor = mk.surface,
            shape = RoundedCornerShape(28.dp),
            title = { Text(stringResource(R.string.internet_list_pick_title), color = mk.ink, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    MikudSearchField(value = query, onValueChange = { query = it }, placeholder = stringResource(R.string.internet_list_search))
                    val q = query.trim().lowercase()
                    val filtered = apps.filter {
                        it.packageName !in list &&
                            (q.isEmpty() || it.label.lowercase().contains(q) || it.packageName.contains(q))
                    }
                    LazyColumn(modifier = Modifier.heightIn(max = 360.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(filtered, key = { it.packageName }) { app ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = mk.surfaceSub,
                                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable {
                                    showInstalledPicker = false
                                    add(app.packageName)
                                },
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.padding(10.dp)
                                ) {
                                    StoreAppIcon(
                                        packageName = app.packageName,
                                        label = app.label,
                                        category = DefaultStoreCatalog.categoryOf(app.packageName),
                                        isInstalled = true,
                                        allowNetwork = false,
                                        size = 36.dp,
                                        cornerRadius = 11.dp
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(app.label, color = mk.ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(app.packageName.ltr(), color = mk.muted, fontFamily = FontFamily.Monospace, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showInstalledPicker = false }) {
                    Text(stringResource(R.string.pin_dialog_cancel), color = mk.muted)
                }
            },
        )
    }
}
