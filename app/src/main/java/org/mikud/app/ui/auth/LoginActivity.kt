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
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.*
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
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
import org.mikud.app.ui.theme.MikudM3Theme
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

    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                updateLockoutState()
                try {
                    val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
                    isDeviceOwner = dpm.isDeviceOwnerApp(context.packageName)
                    isSuspended = PolicyManager(context).isMikudSuspended()
                } catch (_: Throwable) {}
                delay(if (lockoutTimeRemaining > 0) 1000L else 3000L)
            }
        }
    }

    val mk = mikudColors()
    val compact = LocalConfiguration.current.let { it.screenWidthDp < 360 || it.screenHeightDp < 600 }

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

    if (!showPinInput) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(mk.bg)
                .padding(24.dp)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top bar: language switch + emergency dialer + admin gear
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = {
                        LocaleManager.toggleHebrewEnglish(context)
                        (context as? Activity)?.recreate()
                    }
                ) {
                    val isEn = LocaleManager.effectiveLanguageCode(context) == LocaleManager.LANG_EN
                    Text(
                        text = if (isEn) "עברית" else "English",
                        color = mk.acc,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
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
                                .size(48.dp)
                                .background(mk.surface.copy(alpha = 0.5f), shape = CircleShape)
                        ) {
                            Text("📞", fontSize = 18.sp)
                        }

                        Spacer(modifier = Modifier.width(8.dp))
                    }

                    IconButton(
                        onClick = { showPinInput = true },
                        modifier = Modifier
                            .size(48.dp)
                            .background(mk.surface.copy(alpha = 0.5f), shape = CircleShape)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = stringResource(R.string.ui_settings_title),
                            tint = mk.ink
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Center logo and honest live status
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_logo),
                    contentDescription = stringResource(R.string.ui_logo_cd),
                    modifier = Modifier
                        .size(if (compact) 84.dp else 132.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .background(mk.surface)
                        .padding(20.dp)
                )
                Spacer(modifier = Modifier.height(24.dp))
                Text(
                    text = stringResource(R.string.ui_app_name),
                    color = mk.ink,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(8.dp))
                val statusText = when {
                    !isDeviceOwner -> stringResource(R.string.ui_login_setup_needed)
                    isSuspended -> stringResource(R.string.ui_login_protection_paused)
                    else -> stringResource(R.string.ui_login_active_protection)
                }
                val statusColor = if (isDeviceOwner && !isSuspended) mk.ok else mk.warn
                Text(
                    text = statusText,
                    color = statusColor,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center
                )
            }

            Spacer(modifier = Modifier.height(36.dp))

            // Bottom action buttons and version
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val pInfo = try {
                    context.packageManager.getPackageInfo(context.packageName, 0)
                } catch (_: Exception) {
                    null
                }
                val currentVersionName = pInfo?.versionName ?: "1.0.0"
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

                Button(
                    onClick = { showPinInput = true },
                    colors = ButtonDefaults.buttonColors(containerColor = mk.acc, contentColor = mk.onAcc),
                    modifier = Modifier.fillMaxWidth(0.85f),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(
                        text = stringResource(R.string.ui_settings_title),
                        fontWeight = FontWeight.Bold
                    )
                }

                if (!isOfflineRom && isDeviceOwner) {
                    OutlinedButton(
                        onClick = { showAppUpdateDialog = true },
                        modifier = Modifier.fillMaxWidth(0.85f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.ui_login_update_apps),
                            color = mk.acc,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                if (!isDeviceOwner && !isOfflineRom) {
                    Button(
                        onClick = { showMultimediaDialog = true },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = mk.surfaceSub,
                            contentColor = mk.acc
                        ),
                        modifier = Modifier.fillMaxWidth(0.85f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.ui_setup_easy_install),
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                    }
                }

                if (showMultimediaDialog) {
                    MultimediaProvisioningDialog(
                        onDismiss = { showMultimediaDialog = false },
                        onActivated = {
                            isDeviceOwner = true
                            showMultimediaDialog = false
                            Toast.makeText(context, context.getString(R.string.ui_setup_device_owner_ok), Toast.LENGTH_LONG).show()
                        }
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = "${stringResource(R.string.ui_app_name)} " + "v$currentVersionName ($currentVersionCode)".ltr(),
                    color = mk.muted,
                    fontSize = 12.sp,
                    textAlign = TextAlign.Center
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
                        val isLocked = lockoutTimeRemaining > 0
                        if (isLocked) return@onKeyEvent false

                        when (keyEvent.key) {
                            Key.Backspace -> {
                                if (inputPin.isNotEmpty()) {
                                    inputPin = inputPin.dropLast(1)
                                }
                                true
                            }
                            Key.Enter, Key.NumPadEnter -> {
                                if (inputPin.isNotEmpty()) {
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
                                    if (char.isDigit()) {
                                        if (inputPin.length < 16) {
                                            inputPin += char
                                        }
                                        true
                                    } else if (char == 'c' || char == 'C') {
                                        inputPin = ""
                                        true
                                    } else {
                                        false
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
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(if (compact) 12.dp else 24.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = { closePinInput() },
                    modifier = Modifier
                        .size(48.dp)
                        .background(mk.surface.copy(alpha = 0.5f), shape = CircleShape)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.ui_back),
                        tint = mk.ink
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
                            .size(48.dp)
                            .background(mk.surface.copy(alpha = 0.5f), shape = CircleShape)
                    ) {
                        Text("📞", fontSize = 18.sp)
                    }
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(top = 12.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_logo),
                    contentDescription = stringResource(R.string.ui_logo_cd),
                    modifier = Modifier
                        .size(if (compact) 64.dp else 88.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(mk.surface)
                        .padding(12.dp)
                )

                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = stringResource(R.string.ui_app_name),
                    color = mk.ink,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(6.dp))

                if (lockoutTimeRemaining > 0) {
                    val sec = (lockoutTimeRemaining / 1000) % 60
                    val min = (lockoutTimeRemaining / 1000 / 60)
                    Text(
                        text = stringResource(R.string.ui_login_try_again_in, "%02d:%02d".format(min, sec)),
                        color = mk.danger,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                } else {
                    Text(
                        text = stringResource(R.string.ui_login_enter_pin),
                        color = mk.muted,
                        fontSize = 16.sp,
                        textAlign = TextAlign.Center
                    )
                }

                if (warningText.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = warningText,
                        color = if (lockoutTimeRemaining > 0) mk.danger else mk.acc,
                        fontSize = 14.sp,
                        textAlign = TextAlign.Center
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val length = inputPin.length
                val displayLength = if (length > 4) length else 4
                val dotSize = if (displayLength > 8) 10.dp else 14.dp
                val dotMargin = if (displayLength > 8) 2.dp else 4.dp
                for (i in 0 until displayLength) {
                    val filled = i < length
                    Box(
                        modifier = Modifier
                            .padding(horizontal = dotMargin)
                            .size(dotSize)
                            .clip(CircleShape)
                            .background(if (filled) mk.acc else mk.surfaceSub)
                    )
                }
            }

            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Column(
                    modifier = Modifier.padding(bottom = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    val keys = listOf(
                        listOf("1", "2", "3"),
                        listOf("4", "5", "6"),
                        listOf("7", "8", "9"),
                        listOf("C", "0", "OK")
                    )

                    keys.forEach { row ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            row.forEach { key ->
                                val isLocked = lockoutTimeRemaining > 0
                                Button(
                                    onClick = {
                                        if (isLocked) return@Button
                                        when (key) {
                                            "C" -> inputPin = ""
                                            "OK" -> {
                                                if (inputPin.isNotEmpty()) {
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
                                            }
                                            else -> {
                                                if (inputPin.length < 16) {
                                                    inputPin += key
                                                }
                                            }
                                        }
                                    },
                                    enabled = !isLocked,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (key == "OK") mk.acc else mk.surface,
                                        contentColor = if (key == "OK") mk.onAcc else mk.ink,
                                        disabledContainerColor = mk.surface.copy(alpha = 0.3f),
                                        disabledContentColor = mk.muted
                                    ),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .size(if (compact) 58.dp else 72.dp)
                                        .padding(4.dp)
                                ) {
                                    Text(
                                        text = key,
                                        fontSize = 18.sp,
                                        fontWeight = FontWeight.Bold,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                }
            }

            if (SosRelease.isConfigured()) {
                TextButton(
                    onClick = {
                        context.startActivity(Intent(context, EmergencyActivity::class.java))
                    }
                ) {
                    Text(
                        text = stringResource(R.string.ui_login_forgot_pin_sos),
                        color = mk.muted,
                        fontSize = 13.sp
                    )
                }
            }
        }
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
            title = {
                Text(
                    text = stringResource(R.string.ui_login_update_apps),
                    color = mk.ink,
                    fontWeight = FontWeight.Bold,
                    fontSize = 20.sp
                )
            },
            text = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = stringResource(R.string.ui_login_update_desc),
                        color = mk.muted,
                        fontSize = 12.sp
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    if (!accessibilityReady) {
                        Text(
                            text = stringResource(R.string.ui_login_update_no_a11y),
                            color = mk.warn,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                    }

                    OutlinedTextField(
                        value = appUpdateSearch,
                        onValueChange = { appUpdateSearch = it },
                        singleLine = true,
                        placeholder = {
                            Text(
                                stringResource(R.string.ui_search_app),
                                color = mk.muted
                            )
                        },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = mk.acc,
                            unfocusedBorderColor = mk.line,
                            focusedTextColor = mk.ink,
                            unfocusedTextColor = mk.ink
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    val updateListMaxHeight = (LocalConfiguration.current.screenHeightDp * 0.42f)
                        .dp
                        .coerceIn(120.dp, 300.dp)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 120.dp, max = updateListMaxHeight),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isUpdatableLoading) {
                            CircularProgressIndicator(color = mk.acc)
                        } else if (filtered.isEmpty()) {
                            Text(
                                text = stringResource(R.string.ui_no_apps_found),
                                color = mk.muted,
                                textAlign = TextAlign.Center
                            )
                        } else {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                items(filtered.size) { index ->
                                    val app = filtered[index]
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(mk.surface.copy(alpha = 0.5f), shape = RoundedCornerShape(12.dp))
                                            .padding(12.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(app.label, color = mk.ink, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                            Spacer(modifier = Modifier.height(2.dp))
                                            Text(app.packageName.ltr(), color = mk.muted, fontSize = 11.sp)
                                        }
                                        Button(
                                            onClick = {
                                                val error = UpdateFlowManager.start(
                                                    context = context,
                                                    packageName = app.packageName,
                                                    source = UpdateFlowManager.SOURCE_LOCAL,
                                                    cancelable = true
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
                                                disabledContainerColor = mk.surfaceSub,
                                                disabledContentColor = mk.muted
                                            ),
                                            shape = RoundedCornerShape(8.dp),
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                        ) {
                                            Text(
                                                text = stringResource(R.string.ui_update),
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold
                                            )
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
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            containerColor = mk.bg,
            shape = RoundedCornerShape(18.dp)
        )
    }
}
