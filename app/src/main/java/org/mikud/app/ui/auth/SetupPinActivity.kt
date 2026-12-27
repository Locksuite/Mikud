package org.mikud.app.ui.auth

import android.app.Activity
import android.app.admin.DevicePolicyManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import org.mikud.app.R
import org.mikud.app.provisioning.RomAutoEnroll
import org.mikud.app.security.PinManager
import org.mikud.app.security.SessionManager
import org.mikud.app.ui.dashboard.DashboardActivity
import org.mikud.app.ui.provisioning.MultimediaProvisioningDialog
import org.mikud.app.ui.theme.MikudM3Theme
import org.mikud.app.ui.theme.mikudColors
import org.mikud.app.util.LocaleManager

class SetupPinActivity : ComponentActivity() {

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LocaleManager.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)

        RomAutoEnroll.seedPinIfNeeded(this)

        if (PinManager.isPinConfigured(this)) {
            startActivity(Intent(this, LoginActivity::class.java))
            finish()
            return
        }

        val dpm = getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
        if (dpm.isDeviceOwnerApp(packageName)) {
            onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    // Managed device must finish choosing an administrator PIN first.
                }
            })
        }

        setContent {
            MikudM3Theme {
                SetupPinScreen(
                    onPinSet = { pin ->
                        PinManager.saveAdminPin(this, pin)
                        Toast.makeText(this, getString(R.string.ui_setup_pin_set), Toast.LENGTH_SHORT).show()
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
fun SetupPinScreen(onPinSet: (String) -> Unit) {
    val context = LocalContext.current
    var isDeviceOwner by remember {
        val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
        mutableStateOf(dpm.isDeviceOwnerApp(context.packageName))
    }
    val isOfflineRom = remember { RomAutoEnroll.isOfflineRomMode() }
    var showMultimediaDialog by remember { mutableStateOf(false) }

    var pin1 by remember { mutableStateOf("") }
    var pin2 by remember { mutableStateOf("") }
    var isConfirming by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf("") }

    val activePin = if (isConfirming) pin2 else pin1
    val headerText = stringResource(if (isConfirming) R.string.ui_setup_pin_confirm else R.string.ui_setup_pin_title)
    val subtext = stringResource(if (isConfirming) R.string.ui_setup_pin_confirm_hint else R.string.ui_setup_pin_hint)
    val pinLengthError = stringResource(R.string.ui_pin_length_error)
    val pinWeakError = stringResource(R.string.ui_pin_weak)
    val pinMismatchError = stringResource(R.string.ui_pin_mismatch)

    val mk = mikudColors()
    val compact = LocalConfiguration.current.let { it.screenWidthDp < 360 || it.screenHeightDp < 600 }

    val scrollState = rememberScrollState()
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        delay(100L)
        try {
            focusRequester.requestFocus()
        } catch (_: Exception) {}
    }

    BackHandler(enabled = isConfirming) {
        isConfirming = false
        pin2 = ""
        errorMessage = ""
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(mk.bg)
            .verticalScroll(scrollState)
            .focusRequester(focusRequester)
            .focusable()
            .onKeyEvent { keyEvent ->
                if (keyEvent.type == KeyEventType.KeyDown) {
                    errorMessage = ""
                    when (keyEvent.key) {
                        Key.Backspace -> {
                            if (isConfirming) {
                                if (pin2.isNotEmpty()) pin2 = pin2.dropLast(1)
                            } else {
                                if (pin1.isNotEmpty()) pin1 = pin1.dropLast(1)
                            }
                            true
                        }
                        Key.Enter, Key.NumPadEnter -> {
                            if (!isConfirming) {
                                if (pin1.length !in 4..16) {
                                    errorMessage = pinLengthError
                                } else if (PinManager.isTrivialPin(pin1)) {
                                    errorMessage = pinWeakError
                                } else {
                                    isConfirming = true
                                }
                            } else {
                                if (pin1 == pin2) {
                                    onPinSet(pin1)
                                } else {
                                    errorMessage = pinMismatchError
                                    isConfirming = false
                                    pin1 = ""
                                    pin2 = ""
                                }
                            }
                            true
                        }
                        Key.Escape -> {
                            if (isConfirming) pin2 = "" else pin1 = ""
                            true
                        }
                        else -> {
                            val codePoint = keyEvent.utf16CodePoint
                            if (codePoint > 0) {
                                val char = codePoint.toChar()
                                if (char.isDigit()) {
                                    if (isConfirming) {
                                        if (pin2.length < 16) pin2 += char
                                    } else {
                                        if (pin1.length < 16) pin1 += char
                                    }
                                    true
                                } else if (char == 'c' || char == 'C') {
                                    if (isConfirming) pin2 = "" else pin1 = ""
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
        verticalArrangement = Arrangement.spacedBy(if (compact) 12.dp else 22.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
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
                        .background(mk.surface.copy(alpha = 0.5f), shape = CircleShape)
                ) {
                    Text("📞", fontSize = 16.sp)
                }
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = stringResource(R.string.ui_app_name),
                color = mk.acc,
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = headerText,
                color = mk.ink,
                fontSize = 20.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = subtext,
                color = mk.muted,
                fontSize = 14.sp,
                textAlign = TextAlign.Center
            )
            if (errorMessage.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = errorMessage,
                    color = mk.danger,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            val length = activePin.length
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
                modifier = Modifier.padding(bottom = 12.dp),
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
                            Button(
                                onClick = {
                                    errorMessage = ""
                                    when (key) {
                                        "C" -> {
                                            if (isConfirming) pin2 = "" else pin1 = ""
                                        }
                                        "OK" -> {
                                            if (!isConfirming) {
                                                if (pin1.length in 4..16) {
                                                    if (PinManager.isTrivialPin(pin1)) {
                                                        errorMessage = pinWeakError
                                                    } else {
                                                        isConfirming = true
                                                    }
                                                } else {
                                                    errorMessage = pinLengthError
                                                }
                                            } else {
                                                if (pin1 == pin2) {
                                                    onPinSet(pin1)
                                                } else {
                                                    errorMessage = pinMismatchError
                                                    isConfirming = false
                                                    pin1 = ""
                                                    pin2 = ""
                                                }
                                            }
                                        }
                                        else -> {
                                            val current = if (isConfirming) pin2 else pin1
                                            if (current.length < 16) {
                                                if (isConfirming) pin2 += key else pin1 += key
                                            }
                                        }
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (key == "OK") mk.acc else mk.surface,
                                    contentColor = if (key == "OK") mk.onAcc else mk.ink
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

        if (!isDeviceOwner && !isOfflineRom) {
            OutlinedButton(
                onClick = { showMultimediaDialog = true },
                colors = ButtonDefaults.outlinedButtonColors(contentColor = mk.acc),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = stringResource(R.string.ui_setup_easy_install),
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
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
    }
}
