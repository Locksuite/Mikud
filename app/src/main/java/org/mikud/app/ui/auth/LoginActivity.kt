package org.mikud.app.ui.auth

import android.app.Activity
import android.app.admin.DevicePolicyManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.GppMaybe
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.utf16CodePoint
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.mikud.app.R
import org.mikud.app.diag.DiagLog
import org.mikud.app.mdm.AppController
import org.mikud.app.mdm.AppInfoData
import org.mikud.app.mdm.EnrollmentProfiles
import org.mikud.app.mdm.GracePeriodManager
import org.mikud.app.mdm.PolicyManager
import org.mikud.app.provisioning.RomAutoEnroll
import org.mikud.app.security.LockoutState
import org.mikud.app.security.LockoutStatus
import org.mikud.app.security.PinManager
import org.mikud.app.security.SessionManager
import org.mikud.app.security.SosRelease
import org.mikud.app.service.MikudAccessibilityService
import org.mikud.app.ui.dashboard.DashboardActivity
import org.mikud.app.ui.emergency.EmergencyActivity
import org.mikud.app.ui.ltr
import org.mikud.app.ui.provisioning.MultimediaProvisioningDialog
import org.mikud.app.ui.theme.MikudBrandBadge
import org.mikud.app.ui.theme.MikudM3Theme
import org.mikud.app.ui.theme.MikudPinDots
import org.mikud.app.ui.theme.MikudPinKeypad
import org.mikud.app.ui.theme.MikudSearchField
import org.mikud.app.ui.theme.MikudStatusPill
import org.mikud.app.ui.theme.MikudTonalCard
import org.mikud.app.ui.theme.isCompactScreen
import org.mikud.app.ui.theme.mikudColors
import org.mikud.app.util.LocaleManager
import org.mikud.app.util.UpdateFlowManager

class LoginActivity : ComponentActivity() {

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LocaleManager.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        DiagLog.firstEntry("screen LoginActivity")

        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)

        RomAutoEnroll.seedPinIfNeeded(this)

        if (!PinManager.isPinConfigured(this)) {
            startActivity(Intent(this, SetupPinActivity::class.java))
            finish()
            return
        }

        if (SessionManager.isActive()) {
            startActivity(Intent(this, DashboardActivity::class.java))
            finish()
            return
        }

        setContent {
            MikudM3Theme {
                LoginScreen(
                    onLoginSuccess = {
                        SessionManager.openSession()
                        startActivity(Intent(this, DashboardActivity::class.java))
                        finish()
                    }
                )
            }
        }
    }
}

@Composable
fun LoginScreen(
    onLoginSuccess: () -> Unit
) {
    val context = LocalContext.current
    var showPinInput by remember { mutableStateOf(false) }
    var inputPin by remember { mutableStateOf("") }
    var lockoutTimeRemaining by remember { mutableLongStateOf(0L) }
    var warningText by remember { mutableStateOf("") }

    var showAppUpdateDialog by remember { mutableStateOf(false) }
    var updatableApps by remember { mutableStateOf<List<AppInfoData>>(emptyList()) }
    var isUpdatableLoading by remember { mutableStateOf(false) }
    var appUpdateSearch by remember { mutableStateOf("") }
    var accessibilityReady by remember { mutableStateOf(false) }
    val isOfflineRom = remember { RomAutoEnroll.isOfflineRomMode() }

    var isDeviceOwner by remember {
        val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
        mutableStateOf(dpm.isDeviceOwnerApp(context.packageName))
    }
    var isSuspended by remember {
        mutableStateOf(try { PolicyManager(context).isMikudSuspended() } catch (_: Throwable) { false })
    }
    var activeProfileLabel by remember {
        mutableStateOf(resolveActiveProfileLabel(context))
    }
    var showMultimediaDialog by remember { mutableStateOf(false) }

    fun closePinInput() {
        showPinInput = false
        inputPin = ""
        warningText = ""
    }

    fun updateLockoutState() {
        when (val state = PinManager.getLockoutState(context)) {
            is LockoutState.Locked -> {
                lockoutTimeRemaining = state.remainingMs
                warningText = context.getString(R.string.ui_entry_blocked)
            }
            LockoutState.Open -> {
                lockoutTimeRemaining = 0
                if (warningText == context.getString(R.string.ui_entry_blocked)) {
                    warningText = ""
                }
            }
        }
    }

    fun submitPin() {
        if (lockoutTimeRemaining > 0 || inputPin.isEmpty()) return
        if (PinManager.verifyPin(context, inputPin)) {
            PinManager.resetAttempts(context)
            onLoginSuccess()
        } else {
            inputPin = ""
            when (val status = PinManager.recordFailedAttempt(context)) {
                LockoutStatus.LockedOut -> {
                    updateLockoutState()
                    Toast.makeText(context, context.getString(R.string.ui_login_locked_5m), Toast.LENGTH_LONG).show()
                }
                is LockoutStatus.Warning -> {
                    warningText = context.getString(R.string.ui_incorrect_pin_attempts, status.remainingAttempts)
                }
            }
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                updateLockoutState()
                try {
                    val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
                    isDeviceOwner = dpm.isDeviceOwnerApp(context.packageName)
                    isSuspended = PolicyManager(context).isMikudSuspended()
                    activeProfileLabel = resolveActiveProfileLabel(context)
                } catch (_: Throwable) {}
                delay(if (lockoutTimeRemaining > 0) 1000L else 3000L)
            }
        }
    }

    val mk = mikudColors()
    val compact = isCompactScreen()
    val scrollState = rememberScrollState()
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(showPinInput) {
        if (showPinInput) {
            delay(100L)
            try {
                focusRequester.requestFocus()
            } catch (_: Exception) {}
        }
    }

    BackHandler(enabled = showPinInput) {
        closePinInput()
    }

    val isProtected = isDeviceOwner && !isSuspended
    val statusText = when {
        !isDeviceOwner -> stringResource(R.string.ui_login_setup_needed)
        isSuspended -> stringResource(R.string.ui_login_protection_paused)
        else -> stringResource(R.string.ui_login_active_protection)
    }

    if (!showPinInput) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(mk.bg)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            // Top bar: language pill + dialer + admin gear
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val isEn = LocaleManager.effectiveLanguageCode(context) == LocaleManager.LANG_EN
                Surface(
                    onClick = {
                        LocaleManager.toggleHebrewEnglish(context)
                        (context as? Activity)?.recreate()
                    },
                    shape = RoundedCornerShape(999.dp),
                    color = mk.surfaceSub,
                ) {
                    Text(
                        text = if (isEn) "עברית" else "English",
                        color = mk.accText,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (!isOfflineRom) {
                        IconButton(
                            onClick = {
                                try {
                                    val dialIntent = Intent(Intent.ACTION_DIAL).apply {
                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    }
                                    context.startActivity(dialIntent)
                                } catch (_: Exception) {}
                            },
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(mk.surfaceSub),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Call,
                                contentDescription = stringResource(R.string.ui_emergency_call),
                                tint = mk.ink,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }

                    IconButton(
                        onClick = { showPinInput = true },
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(mk.surfaceSub),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = stringResource(R.string.ui_settings_title),
                            tint = mk.acc,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }

            Spacer(Modifier.height(if (compact) 16.dp else 28.dp))

            // Material You Hero Status Card
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(28.dp),
                color = mk.surface,
                shadowElevation = if (mk.isDark) 0.dp else 1.dp,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(mk.heroBrush)
                        .padding(horizontal = 24.dp, vertical = if (compact) 24.dp else 32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    MikudBrandBadge(size = if (compact) 68.dp else 84.dp)
                    Spacer(Modifier.height(if (compact) 14.dp else 20.dp))
                    Text(
                        text = stringResource(R.string.ui_app_name),
                        color = mk.heroInk,
                        fontSize = if (compact) 26.sp else 32.sp,
                        fontWeight = FontWeight.ExtraBold,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(10.dp))
                    MikudStatusPill(
                        text = statusText,
                        containerColor = when {
                            !isDeviceOwner -> mk.warnSoft
                            isSuspended -> mk.dangerSoft
                            else -> mk.okSoft
                        },
                        contentColor = when {
                            !isDeviceOwner -> mk.warn
                            isSuspended -> mk.dangerText
                            else -> mk.okText
                        },
                        icon = when {
                            isProtected -> Icons.Rounded.VerifiedUser
                            else -> Icons.Rounded.GppMaybe
                        },
                    )
                    if (isDeviceOwner && activeProfileLabel.isNotBlank()) {
                        Spacer(Modifier.height(14.dp))
                        HorizontalDivider(color = mk.heroInk.copy(alpha = 0.12f))
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = activeProfileLabel,
                            color = mk.heroSub,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }

            Spacer(Modifier.height(if (compact) 20.dp else 32.dp))

            // Primary actions + version
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Button(
                    onClick = { showPinInput = true },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = mk.acc,
                        contentColor = mk.onAcc,
                    ),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        modifier = Modifier.size(19.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.ui_settings_title),
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                    )
                }

                if (!isOfflineRom && isDeviceOwner) {
                    FilledTonalButton(
                        onClick = {
                            context.startActivity(
                                Intent(context, org.mikud.app.ui.store.MikudStoreActivity::class.java)
                            )
                        },
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = mk.accSoft,
                            contentColor = mk.accText,
                        ),
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ShoppingBag,
                            contentDescription = null,
                            modifier = Modifier.size(19.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.ui_login_store_and_updates),
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        androidx.compose.material3.OutlinedButton(
                            onClick = { showAppUpdateDialog = true },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SystemUpdate,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = stringResource(R.string.store_source_play_short),
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        androidx.compose.material3.OutlinedButton(
                            onClick = {
                                try {
                                    context.startActivity(
                                        Intent(context, org.mikud.app.ui.verification.GoogleVerificationActivity::class.java)
                                    )
                                } catch (_: Exception) {}
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.VerifiedUser,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = stringResource(R.string.widget_verify_label),
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                if (!isDeviceOwner && !isOfflineRom) {
                    FilledTonalButton(
                        onClick = { showMultimediaDialog = true },
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = mk.surfaceSub,
                            contentColor = mk.accText,
                        ),
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Build,
                            contentDescription = null,
                            modifier = Modifier.size(19.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.ui_setup_easy_install),
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            textAlign = TextAlign.Center,
                        )
                    }
                }

                Spacer(Modifier.height(4.dp))

                val pInfo = remember {
                    try {
                        context.packageManager.getPackageInfo(context.packageName, 0)
                    } catch (_: Exception) {
                        null
                    }
                }
                val currentVersionName = pInfo?.versionName ?: org.mikud.app.BuildConfig.VERSION_NAME
                val currentVersionCode = if (pInfo != null) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        pInfo.longVersionCode.toInt()
                    } else {
                        @Suppress("DEPRECATION")
                        pInfo.versionCode
                    }
                } else {
                    0
                }
                Text(
                    text = "${stringResource(R.string.ui_app_name)} " + "v$currentVersionName ($currentVersionCode)".ltr(),
                    color = mk.muted,
                    fontSize = 12.sp,
                    textAlign = TextAlign.Center,
                )
            }
        }
    } else {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(mk.bg)
                .verticalScroll(scrollState)
                .focusRequester(focusRequester)
                .focusable()
                .onKeyEvent { keyEvent ->
                    if (keyEvent.type == KeyEventType.KeyDown) {
                        if (lockoutTimeRemaining > 0) return@onKeyEvent false
                        when (keyEvent.key) {
                            Key.Backspace -> {
                                if (inputPin.isNotEmpty()) inputPin = inputPin.dropLast(1)
                                true
                            }
                            Key.Enter, Key.NumPadEnter -> {
                                submitPin()
                                true
                            }
                            Key.Escape -> {
                                inputPin = ""
                                true
                            }
                            else -> {
                                val codePoint = keyEvent.utf16CodePoint
                                if (codePoint > 0) {
                                    val char = codePoint.toChar()
                                    when {
                                        char.isDigit() -> {
                                            if (inputPin.length < 16) inputPin += char
                                            true
                                        }
                                        char == 'c' || char == 'C' -> {
                                            inputPin = ""
                                            true
                                        }
                                        else -> false
                                    }
                                } else {
                                    false
                                }
                            }
                        }
                    } else {
                        false
                    }
                }
                .padding(horizontal = 20.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            // Top bar: back + dialer
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = { closePinInput() },
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(mk.surfaceSub),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.ui_back),
                        tint = mk.ink,
                        modifier = Modifier.size(20.dp),
                    )
                }

                if (!isOfflineRom) {
                    IconButton(
                        onClick = {
                            try {
                                val dialIntent = Intent(Intent.ACTION_DIAL).apply {
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                                context.startActivity(dialIntent)
                            } catch (_: Exception) {}
                        },
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(mk.surfaceSub),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Call,
                            contentDescription = stringResource(R.string.ui_emergency_call),
                            tint = mk.ink,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }

            // Center title, status badge & dots
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = if (compact) 8.dp else 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                MikudBrandBadge(size = if (compact) 52.dp else 64.dp)
                Spacer(Modifier.height(if (compact) 10.dp else 14.dp))
                Text(
                    text = stringResource(R.string.ui_login_enter_pin),
                    color = mk.ink,
                    fontSize = if (compact) 20.sp else 24.sp,
                    fontWeight = FontWeight.ExtraBold,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(8.dp))
                MikudStatusPill(
                    text = statusText,
                    containerColor = when {
                        !isDeviceOwner -> mk.warnSoft
                        isSuspended -> mk.dangerSoft
                        else -> mk.okSoft
                    },
                    contentColor = when {
                        !isDeviceOwner -> mk.warn
                        isSuspended -> mk.dangerText
                        else -> mk.okText
                    },
                    icon = if (isProtected) Icons.Rounded.CheckCircle else Icons.Rounded.GppMaybe,
                )

                if (lockoutTimeRemaining > 0) {
                    Spacer(Modifier.height(10.dp))
                    val sec = (lockoutTimeRemaining / 1000) % 60
                    val min = (lockoutTimeRemaining / 1000 / 60)
                    MikudStatusPill(
                        text = stringResource(R.string.ui_login_try_again_in, "%02d:%02d".format(min, sec)),
                        containerColor = mk.dangerSoft,
                        contentColor = mk.dangerText,
                    )
                } else if (warningText.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    MikudStatusPill(
                        text = warningText,
                        containerColor = mk.dangerSoft,
                        contentColor = mk.dangerText,
                    )
                }

                Spacer(Modifier.height(if (compact) 14.dp else 22.dp))
                MikudPinDots(
                    length = inputPin.length,
                    minSlots = 4,
                    onBackspace = {
                        if (lockoutTimeRemaining <= 0 && inputPin.isNotEmpty()) {
                            inputPin = inputPin.dropLast(1)
                        }
                    },
                )
            }

            // Keypad + SOS link
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MikudPinKeypad(
                    compact = compact,
                    enabled = lockoutTimeRemaining <= 0,
                    onDigit = { digit ->
                        if (inputPin.length < 16) inputPin += digit
                    },
                    onClear = { inputPin = "" },
                    onConfirm = { submitPin() },
                )

                if (SosRelease.isConfigured()) {
                    TextButton(
                        onClick = {
                            context.startActivity(Intent(context, EmergencyActivity::class.java))
                        },
                    ) {
                        Text(
                            text = stringResource(R.string.ui_login_forgot_pin_sos),
                            color = mk.acc,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp,
                        )
                    }
                }
            }
        }
    }

    if (showMultimediaDialog) {
        MultimediaProvisioningDialog(
            onDismiss = { showMultimediaDialog = false },
            onActivated = {
                isDeviceOwner = true
                showMultimediaDialog = false
                Toast.makeText(context, context.getString(R.string.ui_setup_device_owner_ok), Toast.LENGTH_LONG).show()
            },
        )
    }

    LaunchedEffect(showAppUpdateDialog) {
        if (!showAppUpdateDialog) {
            appUpdateSearch = ""
            return@LaunchedEffect
        }
        isUpdatableLoading = true
        updatableApps = withContext(Dispatchers.IO) {
            try {
                AppController(context)
                    .getUserApps(loadIcon = false)
                    .filter { !it.isCritical && it.appType != "system" }
            } catch (_: Exception) {
                emptyList()
            }
        }
        isUpdatableLoading = false

        while (true) {
            accessibilityReady = MikudAccessibilityService.instance != null
            delay(1500L)
        }
    }

    if (showAppUpdateDialog) {
        val filtered = remember(updatableApps, appUpdateSearch) {
            val q = appUpdateSearch.trim().lowercase()
            if (q.isEmpty()) updatableApps
            else updatableApps.filter {
                it.label.lowercase().contains(q) || it.packageName.lowercase().contains(q)
            }
        }

        AlertDialog(
            onDismissRequest = { showAppUpdateDialog = false },
            containerColor = mk.surface,
            shape = RoundedCornerShape(28.dp),
            title = {
                Text(
                    text = stringResource(R.string.ui_login_update_apps),
                    color = mk.ink,
                    fontWeight = FontWeight.Bold,
                    fontSize = 20.sp,
                )
            },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = stringResource(R.string.ui_login_update_desc),
                        color = mk.muted,
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                    )

                    if (!accessibilityReady) {
                        MikudTonalCard(
                            containerColor = mk.warnSoft,
                            cornerRadius = 14.dp,
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Warning,
                                    contentDescription = null,
                                    tint = mk.warn,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    text = stringResource(R.string.ui_login_update_no_a11y),
                                    color = mk.warn,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }

                    MikudSearchField(
                        value = appUpdateSearch,
                        onValueChange = { appUpdateSearch = it },
                        placeholder = stringResource(R.string.ui_search_app),
                    )

                    val updateListMaxHeight = (LocalConfiguration.current.screenHeightDp * 0.42f)
                        .dp
                        .coerceIn(120.dp, 300.dp)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 120.dp, max = updateListMaxHeight),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (isUpdatableLoading) {
                            CircularProgressIndicator(color = mk.acc)
                        } else if (filtered.isEmpty()) {
                            Text(
                                text = stringResource(R.string.ui_no_apps_found),
                                color = mk.muted,
                                textAlign = TextAlign.Center,
                            )
                        } else {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                items(filtered.size) { index ->
                                    val app = filtered[index]
                                    Surface(
                                        shape = RoundedCornerShape(16.dp),
                                        color = mk.surfaceSub,
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 12.dp, vertical = 10.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                                Text(
                                                    text = app.label,
                                                    color = mk.ink,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 14.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                Text(
                                                    text = app.packageName.ltr(),
                                                    color = mk.muted,
                                                    fontFamily = FontFamily.Monospace,
                                                    fontSize = 11.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                            Button(
                                                onClick = {
                                                    val error = UpdateFlowManager.start(
                                                        context = context,
                                                        packageName = app.packageName,
                                                        source = UpdateFlowManager.SOURCE_LOCAL,
                                                        cancelable = true,
                                                    )
                                                    if (error != null) {
                                                        Toast.makeText(context, error, Toast.LENGTH_LONG).show()
                                                    } else {
                                                        showAppUpdateDialog = false
                                                    }
                                                },
                                                enabled = accessibilityReady,
                                                colors = ButtonDefaults.buttonColors(
                                                    containerColor = mk.acc,
                                                    contentColor = mk.onAcc,
                                                    disabledContainerColor = mk.switchOffTrack,
                                                    disabledContentColor = mk.muted,
                                                ),
                                                shape = RoundedCornerShape(12.dp),
                                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                            ) {
                                                Text(
                                                    text = stringResource(R.string.ui_update),
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Bold,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAppUpdateDialog = false }) {
                    Text(
                        text = stringResource(R.string.ui_close),
                        color = mk.acc,
                        fontWeight = FontWeight.Bold,
                    )
                }
            },
        )
    }
}

private fun resolveActiveProfileLabel(context: Context): String = try {
    if (GracePeriodManager.isActive(context)) {
        EnrollmentProfiles.byId(EnrollmentProfiles.PROFILE_GRACE)?.label.orEmpty()
    } else {
        val applied = PolicyManager(context).getAppliedMasterProfileId()
        EnrollmentProfiles.byId(applied)?.label.orEmpty()
    }
} catch (_: Throwable) {
    ""
}
