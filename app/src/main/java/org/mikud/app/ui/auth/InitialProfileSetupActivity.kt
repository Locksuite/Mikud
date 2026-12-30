package org.mikud.app.ui.auth

import android.app.admin.DevicePolicyManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import org.mikud.app.mdm.EnrollmentProfiles.Track
import org.mikud.app.mdm.GracePeriodManager
import org.mikud.app.mdm.PlayStoreCatalog
import org.mikud.app.mdm.PlayStoreManager
import org.mikud.app.mdm.PolicyManager
import org.mikud.app.security.SessionManager
import org.mikud.app.ui.dashboard.DashboardActivity
import org.mikud.app.ui.dashboard.DashboardDest
import org.mikud.app.ui.theme.MikudBrandBadge
import org.mikud.app.ui.theme.MikudM3Theme
import org.mikud.app.ui.theme.MikudSegmentedBar
import org.mikud.app.ui.theme.MikudStatusPill
import org.mikud.app.ui.theme.isCompactScreen
import org.mikud.app.ui.theme.mikudColors
import org.mikud.app.util.LocaleManager

/**
 * Easy post-PIN onboarding screen shown after setting the initial admin PIN when no profile
 * or preset has been applied yet. Replaces the old silent auto-start of the 3-day grace period.
 * Tuned cleanly for both standard phones and small screens (e.g. Qin F21 320x426 dp).
 */
class InitialProfileSetupActivity : ComponentActivity() {

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LocaleManager.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)

        if (!SessionManager.isActive()) {
            startActivity(Intent(this, LoginActivity::class.java))
            finish()
            return
        }

        val dpm = getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
        if (dpm.isDeviceOwnerApp(packageName)) {
            onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    // Use explicit Skip button to proceed without applying a profile.
                }
            })
        }

        setContent {
            MikudM3Theme {
                InitialProfileSetupScreen(
                    onFinished = { initialDest ->
                        val intent = Intent(this, DashboardActivity::class.java)
                        if (initialDest != null) {
                            intent.putExtra(DashboardActivity.EXTRA_INITIAL_DEST, initialDest.name)
                        }
                        startActivity(intent)
                        finish()
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun InitialProfileSetupScreen(
    onFinished: (DashboardDest?) -> Unit
) {
    val context = LocalContext.current
    val mk = mikudColors()
    val compact = isCompactScreen()
    val scope = rememberCoroutineScope()
    val policyManager = remember { PolicyManager(context) }

    var selectedTrack by remember { mutableStateOf(Track.LOCKED_STORE) }
    var selectedProfileId by remember { mutableStateOf(EnrollmentProfiles.PROFILE_KOSHER) }
    var kosherPlusNivut by remember { mutableStateOf(true) }
    var kosherPlusMusic by remember { mutableStateOf(false) }
    var completeIncludeWa by remember { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }

    val kosherPlusId = when {
        kosherPlusNivut && kosherPlusMusic -> EnrollmentProfiles.PROFILE_KOSHER_NIVUT_MUSIC
        kosherPlusNivut -> EnrollmentProfiles.PROFILE_KOSHER_NIVUT
        kosherPlusMusic -> EnrollmentProfiles.PROFILE_KOSHER_MUSIC
        else -> EnrollmentProfiles.PROFILE_KOSHER
    }
    val kosherPlusIds = remember {
        setOf(
            EnrollmentProfiles.PROFILE_KOSHER_NIVUT,
            EnrollmentProfiles.PROFILE_KOSHER_MUSIC,
            EnrollmentProfiles.PROFILE_KOSHER_NIVUT_MUSIC
        )
    }
    val completeId = if (completeIncludeWa) {
        EnrollmentProfiles.PROFILE_COMPLETE
    } else {
        EnrollmentProfiles.PROFILE_COMPLETE_NO_WA
    }
    val completeIds = remember {
        setOf(EnrollmentProfiles.PROFILE_COMPLETE, EnrollmentProfiles.PROFILE_COMPLETE_NO_WA)
    }

    val openProfiles = remember { EnrollmentProfiles.OPEN_INSTALL_PROFILES }

    fun applyAndContinue(profileId: String, grace: Boolean = false) {
        if (busy) return
        busy = true
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                if (grace) {
                    policyManager.applyMasterProfile(
                        EnrollmentProfiles.PROFILE_GRACE,
                        graceDurationMs = GracePeriodManager.GRACE_DURATION_MS
                    )
                } else {
                    policyManager.applyMasterProfile(profileId)
                }
            }
            busy = false
            if (ok) {
                Toast.makeText(
                    context,
                    context.getString(R.string.profiles_applied_toast, EnrollmentProfiles.presetNameFor(if (grace) EnrollmentProfiles.PROFILE_GRACE else profileId)),
                    Toast.LENGTH_SHORT
                ).show()
                val dest = if (!grace && profileId == EnrollmentProfiles.PROFILE_CUSTOM_STORE) DashboardDest.STORE else null
                onFinished(dest)
            } else {
                Toast.makeText(context, context.getString(R.string.profiles_apply_failed), Toast.LENGTH_LONG).show()
            }
        }
    }

    val hPad = if (compact) 12.dp else 18.dp

    Scaffold(
        containerColor = mk.bg,
        bottomBar = {
            Surface(
                color = mk.surface,
                shadowElevation = if (mk.isDark) 0.dp else 6.dp
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    HorizontalDivider(color = mk.line, thickness = 0.7.dp)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = hPad, vertical = if (compact) 10.dp else 14.dp)
                    ) {
                        Button(
                            onClick = { applyAndContinue(selectedProfileId) },
                            enabled = !busy,
                            colors = ButtonDefaults.buttonColors(containerColor = mk.acc, contentColor = mk.onAcc),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(if (compact) 46.dp else 52.dp)
                        ) {
                            if (busy) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp,
                                    color = mk.onAcc
                                )
                            } else {
                                Text(
                                    text = stringResource(R.string.init_setup_apply_btn),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = if (compact) 14.sp else 15.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(horizontal = hPad, vertical = if (compact) 12.dp else 18.dp),
            verticalArrangement = Arrangement.spacedBy(if (compact) 10.dp else 12.dp)
        ) {
            item(key = "header") {
                Surface(
                    shape = RoundedCornerShape(if (compact) 22.dp else 26.dp),
                    color = mk.surface,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(mk.heroBrush)
                            .padding(if (compact) 14.dp else 18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(if (compact) 10.dp else 14.dp)
                    ) {
                        MikudBrandBadge(size = if (compact) 40.dp else 48.dp, filled = true)
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = stringResource(R.string.init_setup_title),
                                color = mk.heroInk,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = if (compact) 17.sp else 20.sp,
                                lineHeight = if (compact) 21.sp else 25.sp
                            )
                            Text(
                                text = stringResource(R.string.init_setup_subtitle),
                                color = mk.heroSub,
                                fontSize = if (compact) 11.5.sp else 12.5.sp,
                                lineHeight = if (compact) 15.sp else 17.sp
                            )
                        }
                    }
                }
            }

            item(key = "track_bar") {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    MikudSegmentedBar(
                        options = listOf(
                            Track.LOCKED_STORE to stringResource(R.string.track_locked_store_title),
                            Track.OPEN_INSTALLS to stringResource(R.string.track_open_installs_title),
                        ),
                        selected = selectedTrack,
                        onSelect = { track ->
                            selectedTrack = track
                            selectedProfileId = if (track == Track.LOCKED_STORE) {
                                EnrollmentProfiles.PROFILE_KOSHER
                            } else {
                                EnrollmentProfiles.PROFILE_NO_INTERNET
                            }
                        }
                    )
                    Text(
                        text = stringResource(
                            if (selectedTrack == Track.LOCKED_STORE) R.string.track_locked_store_sub
                            else R.string.track_open_installs_sub
                        ),
                        color = mk.muted,
                        fontSize = if (compact) 11.sp else 12.sp,
                        lineHeight = 15.sp,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                }
            }

            if (selectedTrack == Track.LOCKED_STORE) {
                item(key = "track2_kosher") {
                    EnrollmentProfiles.byId(EnrollmentProfiles.PROFILE_KOSHER)?.let { profile ->
                        SetupProfileChoiceCard(
                            profile = profile,
                            title = stringResource(R.string.profile_kosher_label),
                            summary = stringResource(R.string.profile_kosher_summary),
                            storeCount = remember(profile.id) { PlayStoreManager.countForMode(context, profile.storeMode) },
                            isSelected = selectedProfileId == profile.id,
                            recommended = true,
                            compact = compact,
                            enabled = !busy,
                            onSelect = { selectedProfileId = profile.id }
                        )
                    }
                }
                item(key = "track2_kosher_plus") {
                    EnrollmentProfiles.byId(kosherPlusId)?.let { profile ->
                        val isCardSelected = selectedProfileId in kosherPlusIds
                        SetupProfileChoiceCard(
                            profile = profile,
                            title = stringResource(R.string.profile_card_kosher_plus_title),
                            summary = stringResource(R.string.profile_card_kosher_plus_desc),
                            storeCount = remember(kosherPlusId) { PlayStoreManager.countForMode(context, profile.storeMode) },
                            isSelected = isCardSelected,
                            recommended = false,
                            compact = compact,
                            enabled = !busy,
                            onSelect = { selectedProfileId = kosherPlusId },
                            extraContent = {
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    SetupAddonCheckbox(
                                        label = stringResource(R.string.profile_opt_nivut),
                                        checked = kosherPlusNivut,
                                        enabled = !busy,
                                        onToggle = {
                                            kosherPlusNivut = it
                                            val nextId = when {
                                                it && kosherPlusMusic -> EnrollmentProfiles.PROFILE_KOSHER_NIVUT_MUSIC
                                                it -> EnrollmentProfiles.PROFILE_KOSHER_NIVUT
                                                kosherPlusMusic -> EnrollmentProfiles.PROFILE_KOSHER_MUSIC
                                                else -> EnrollmentProfiles.PROFILE_KOSHER
                                            }
                                            selectedProfileId = nextId
                                        }
                                    )
                                    SetupAddonCheckbox(
                                        label = stringResource(R.string.profile_opt_music),
                                        checked = kosherPlusMusic,
                                        enabled = !busy,
                                        onToggle = {
                                            kosherPlusMusic = it
                                            val nextId = when {
                                                kosherPlusNivut && it -> EnrollmentProfiles.PROFILE_KOSHER_NIVUT_MUSIC
                                                kosherPlusNivut -> EnrollmentProfiles.PROFILE_KOSHER_NIVUT
                                                it -> EnrollmentProfiles.PROFILE_KOSHER_MUSIC
                                                else -> EnrollmentProfiles.PROFILE_KOSHER
                                            }
                                            selectedProfileId = nextId
                                        }
                                    )
                                }
                            }
                        )
                    }
                }
                item(key = "track2_complete") {
                    EnrollmentProfiles.byId(completeId)?.let { profile ->
                        val isCardSelected = selectedProfileId in completeIds
                        SetupProfileChoiceCard(
                            profile = profile,
                            title = stringResource(R.string.profile_card_complete_title),
                            summary = stringResource(R.string.profile_card_complete_desc),
                            storeCount = remember(completeId) { PlayStoreManager.countForMode(context, profile.storeMode) },
                            isSelected = isCardSelected,
                            recommended = false,
                            compact = compact,
                            enabled = !busy,
                            onSelect = { selectedProfileId = completeId },
                            extraContent = {
                                SetupAddonCheckbox(
                                    label = stringResource(R.string.profile_opt_include_wa),
                                    checked = completeIncludeWa,
                                    enabled = !busy,
                                    onToggle = {
                                        completeIncludeWa = it
                                        selectedProfileId = if (it) {
                                            EnrollmentProfiles.PROFILE_COMPLETE
                                        } else {
                                            EnrollmentProfiles.PROFILE_COMPLETE_NO_WA
                                        }
                                    }
                                )
                            }
                        )
                    }
                }
                item(key = "track2_custom") {
                    EnrollmentProfiles.byId(EnrollmentProfiles.PROFILE_CUSTOM_STORE)?.let { profile ->
                        SetupProfileChoiceCard(
                            profile = profile,
                            title = stringResource(R.string.profile_custom_store_label),
                            summary = stringResource(R.string.profile_custom_store_summary),
                            storeCount = 0,
                            isSelected = selectedProfileId == profile.id,
                            recommended = false,
                            compact = compact,
                            enabled = !busy,
                            onSelect = { selectedProfileId = profile.id }
                        )
                    }
                }
            } else {
                items(openProfiles, key = { it.id }) { profile ->
                    SetupProfileChoiceCard(
                        profile = profile,
                        title = profile.label,
                        summary = profile.summary,
                        storeCount = 0,
                        isSelected = selectedProfileId == profile.id,
                        recommended = false,
                        compact = compact,
                        enabled = !busy,
                        onSelect = { selectedProfileId = profile.id }
                    )
                }
            }

            item(key = "secondary_actions") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    OutlinedButton(
                        onClick = { applyAndContinue(EnrollmentProfiles.PROFILE_GRACE, grace = true) },
                        enabled = !busy,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.Schedule, contentDescription = null, modifier = Modifier.size(16.dp), tint = mk.acc)
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.init_setup_grace_opt_in),
                            color = mk.acc,
                            fontSize = if (compact) 11.5.sp else 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    TextButton(
                        onClick = { onFinished(null) },
                        enabled = !busy
                    ) {
                        Text(
                            text = stringResource(R.string.init_setup_skip),
                            color = mk.muted,
                            fontSize = if (compact) 12.sp else 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            item { Spacer(Modifier.height(6.dp)) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SetupProfileChoiceCard(
    profile: EnrollmentProfiles.MasterProfile,
    title: String,
    summary: String,
    storeCount: Int,
    isSelected: Boolean,
    recommended: Boolean,
    compact: Boolean,
    enabled: Boolean,
    onSelect: () -> Unit,
    extraContent: (@Composable () -> Unit)? = null
) {
    val mk = mikudColors()
    Surface(
        shape = RoundedCornerShape(if (compact) 18.dp else 22.dp),
        color = if (isSelected) mk.accSoft else mk.surface,
        border = BorderStroke(if (isSelected) 1.8.dp else 0.8.dp, if (isSelected) mk.acc else mk.line),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(if (compact) 18.dp else 22.dp))
            .clickable(enabled = enabled, onClick = onSelect)
    ) {
        Column(
            modifier = Modifier.padding(if (compact) 12.dp else 15.dp),
            verticalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = if (isSelected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                    contentDescription = null,
                    tint = if (isSelected) mk.acc else mk.muted,
                    modifier = Modifier.size(if (compact) 20.dp else 22.dp)
                )
                Text(
                    text = title,
                    color = if (isSelected) mk.accText else mk.ink,
                    fontWeight = FontWeight.Bold,
                    fontSize = if (compact) 13.5.sp else 14.5.sp,
                    modifier = Modifier.weight(1f)
                )
                if (storeCount > 0) {
                    MikudStatusPill(
                        text = "$storeCount",
                        containerColor = if (isSelected) mk.acc else mk.surfaceSub,
                        contentColor = if (isSelected) mk.onAcc else mk.muted
                    )
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                when (profile.network) {
                    EnrollmentProfiles.NetworkMode.NONE -> MikudStatusPill(
                        text = stringResource(R.string.profile_chip_no_net),
                        containerColor = mk.dangerSoft,
                        contentColor = mk.dangerText
                    )
                    EnrollmentProfiles.NetworkMode.ALLOWLIST -> MikudStatusPill(
                        text = stringResource(R.string.profile_chip_allowlist),
                        containerColor = mk.warnSoft,
                        contentColor = mk.warn
                    )
                    else -> MikudStatusPill(
                        text = stringResource(R.string.profile_chip_dns_filter),
                        containerColor = mk.okSoft,
                        contentColor = mk.okText
                    )
                }
                if (recommended) {
                    MikudStatusPill(
                        text = stringResource(R.string.init_setup_recommended),
                        containerColor = mk.acc,
                        contentColor = mk.onAcc
                    )
                }
            }

            Text(
                text = summary,
                color = if (isSelected) mk.accText.copy(alpha = 0.88f) else mk.muted,
                fontSize = if (compact) 11.5.sp else 12.sp,
                lineHeight = if (compact) 15.sp else 17.sp
            )

            extraContent?.invoke()
        }
    }
}

@Composable
private fun SetupAddonCheckbox(
    label: String,
    checked: Boolean,
    enabled: Boolean,
    onToggle: (Boolean) -> Unit
) {
    val mk = mikudColors()
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(enabled = enabled) { onToggle(!checked) }
            .padding(vertical = 2.dp)
    ) {
        Checkbox(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onToggle,
            colors = CheckboxDefaults.colors(
                checkedColor = mk.acc,
                checkmarkColor = mk.onAcc,
                uncheckedColor = mk.muted
            ),
            modifier = Modifier.size(30.dp)
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = label,
            color = mk.ink,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            lineHeight = 16.sp,
            modifier = Modifier.weight(1f)
        )
    }
}
