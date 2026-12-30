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
import androidx.compose.animation.animateColorAsState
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import org.mikud.app.R
import org.mikud.app.provisioning.RomAutoEnroll
import org.mikud.app.security.PinManager
import org.mikud.app.security.SessionManager
import org.mikud.app.ui.dashboard.DashboardActivity
import org.mikud.app.ui.provisioning.MultimediaProvisioningDialog
import org.mikud.app.ui.theme.MikudBrandBadge
import org.mikud.app.ui.theme.MikudM3Theme
import org.mikud.app.ui.theme.MikudPinDots
import org.mikud.app.ui.theme.MikudPinKeypad
import org.mikud.app.ui.theme.MikudStatusPill
import org.mikud.app.ui.theme.isCompactScreen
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
                        val pm = org.mikud.app.mdm.PolicyManager(this)
                        val needsProfileSetup = pm.getAppliedMasterProfileId().isBlank() &&
                            !org.mikud.app.mdm.GracePeriodManager.isActive(this) &&
                            !RomAutoEnroll.isOfflineRomMode()
                        val next = if (needsProfileSetup) {
                            Intent(this, InitialProfileSetupActivity::class.java)
                        } else {
                            Intent(this, DashboardActivity::class.java)
                        }
                        startActivity(next)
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
    val step = if (isConfirming) 2 else 1
    val headerText = stringResource(if (isConfirming) R.string.ui_setup_pin_confirm else R.string.ui_setup_pin_title)
    val subtext = stringResource(if (isConfirming) R.string.ui_setup_pin_confirm_hint else R.string.ui_setup_pin_hint)
    val pinLengthError = stringResource(R.string.ui_pin_length_error)
    val pinWeakError = stringResource(R.string.ui_pin_weak)
    val pinMismatchError = stringResource(R.string.ui_pin_mismatch)

    val mk = mikudColors()
    val compact = isCompactScreen()
    val scrollState = rememberScrollState()
    val focusRequester = remember { FocusRequester() }

    fun submitCurrentStep() {
        errorMessage = ""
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
    }

    fun appendDigit(digit: String) {
        errorMessage = ""
        if (isConfirming) {
            if (pin2.length < 16) pin2 += digit
        } else {
            if (pin1.length < 16) pin1 += digit
        }
    }

    fun backspace() {
        errorMessage = ""
        if (isConfirming) {
            if (pin2.isNotEmpty()) pin2 = pin2.dropLast(1)
        } else {
            if (pin1.isNotEmpty()) pin1 = pin1.dropLast(1)
        }
    }

    fun clearActive() {
        errorMessage = ""
        if (isConfirming) pin2 = "" else pin1 = ""
    }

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
                    when (keyEvent.key) {
                        Key.Backspace -> {
                            backspace()
                            true
                        }
                        Key.Enter, Key.NumPadEnter -> {
                            submitCurrentStep()
                            true
                        }
                        Key.Escape -> {
                            clearActive()
                            true
                        }
                        else -> {
                            val codePoint = keyEvent.utf16CodePoint
                            if (codePoint > 0) {
                                val char = codePoint.toChar()
                                when {
                                    char.isDigit() -> {
                                        appendDigit(char.toString())
                                        true
                                    }
                                    char == 'c' || char == 'C' -> {
                                        clearActive()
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
        // Top bar: language pill + dialer button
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

        // Center header + step indicator
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = if (compact) 8.dp else 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Two-segment Material You step indicator
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                listOf(1, 2).forEach { n ->
                    val segColor by animateColorAsState(
                        targetValue = if (step >= n) mk.acc else mk.switchOffTrack,
                        label = "setup_step_$n",
                    )
                    Box(
                        modifier = Modifier
                            .height(6.dp)
                            .width(if (step == n) 34.dp else 14.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(segColor),
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            MikudStatusPill(
                text = stringResource(R.string.ui_setup_step_progress, step, 2),
                containerColor = mk.accSoft,
                contentColor = mk.accText,
            )

            Spacer(Modifier.height(if (compact) 14.dp else 20.dp))
            MikudBrandBadge(size = if (compact) 52.dp else 64.dp)
            Spacer(Modifier.height(if (compact) 12.dp else 16.dp))

            Text(
                text = stringResource(R.string.ui_app_name),
                color = mk.acc,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = headerText,
                color = mk.ink,
                fontSize = if (compact) 20.sp else 24.sp,
                fontWeight = FontWeight.ExtraBold,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = subtext,
                color = mk.muted,
                fontSize = 13.sp,
                textAlign = TextAlign.Center,
            )

            if (errorMessage.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                MikudStatusPill(
                    text = errorMessage,
                    containerColor = mk.dangerSoft,
                    contentColor = mk.dangerText,
                    icon = Icons.Rounded.ErrorOutline,
                )
            }

            Spacer(Modifier.height(if (compact) 12.dp else 20.dp))
            MikudPinDots(
                length = activePin.length,
                minSlots = 4,
                onBackspace = { backspace() },
            )
        }

        // Keypad + optional multimedia setup button
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            MikudPinKeypad(
                compact = compact,
                onDigit = { appendDigit(it) },
                onClear = { clearActive() },
                onConfirm = { submitCurrentStep() },
            )

            if (!isDeviceOwner && !isOfflineRom) {
                FilledTonalButton(
                    onClick = { showMultimediaDialog = true },
                    shape = RoundedCornerShape(16.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = mk.surfaceSub,
                        contentColor = mk.accText,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Build,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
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
}
