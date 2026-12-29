package org.mikud.app.ui.emergency

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import org.mikud.app.R
import org.mikud.app.mdm.DeviceRelease
import org.mikud.app.security.LockoutState
import org.mikud.app.security.SosRelease
import org.mikud.app.ui.ltr
import org.mikud.app.ui.theme.MikudCard
import org.mikud.app.ui.theme.MikudIconBadge
import org.mikud.app.ui.theme.MikudM3Theme
import org.mikud.app.ui.theme.MikudTonalCard
import org.mikud.app.ui.theme.mikudColors
import org.mikud.app.ui.theme.mikudTextFieldColors
import org.mikud.app.ui.verification.GoogleQrScannerScreen
import org.mikud.app.util.LocaleManager
import org.mikud.app.util.QrEncoder
import java.util.concurrent.atomic.AtomicBoolean

class EmergencyActivity : ComponentActivity() {

    private val purging = AtomicBoolean(false)

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LocaleManager.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Protect this screen from screenshots and screen recording.
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)

        setContent {
            MikudM3Theme {
                EmergencyScreen(
                    onPurgeSuccess = {
                        executeFullPurge()
                    }
                )
            }
        }
    }

    private fun executeFullPurge() {
        if (!purging.compareAndSet(false, true)) return
        val appCtx = applicationContext

        Toast.makeText(appCtx, appCtx.getString(R.string.ui_emerg_purge_start), Toast.LENGTH_LONG).show()

        Thread({
            val released = try {
                DeviceRelease.releaseAndPrepareUninstall(appCtx, promptUninstall = false)
            } catch (e: Exception) {
                e.printStackTrace()
                false
            }

            runOnUiThread {
                val msg = if (released) {
                    appCtx.getString(R.string.ui_emerg_purge_done)
                } else {
                    appCtx.getString(R.string.ui_emerg_purge_partial)
                }
                Toast.makeText(appCtx, msg, Toast.LENGTH_LONG).show()
                if (!released) {
                    purging.set(false)
                    return@runOnUiThread
                }
                if (!isFinishing && !isDestroyed) {
                    finishAffinity()
                }
            }
        }, "EmergencyPurge").start()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EmergencyScreen(onPurgeSuccess: () -> Unit) {
    val context = LocalContext.current
    val mk = mikudColors()

    val configured = remember { SosRelease.isConfigured() }

    var showScanner by remember { mutableStateOf(false) }
    var showPasteDialog by remember { mutableStateOf(false) }
    var manualResponseInput by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf("") }
    var lockoutTimeRemaining by remember { mutableLongStateOf(0L) }

    // Challenge is persisted while valid; `refresh` forces re-reading after SosRelease.regenerate(context).
    var refresh by remember { mutableIntStateOf(0) }
    val challengeText = remember(configured, refresh) {
        if (configured) SosRelease.challengeText(context) else ""
    }
    val dictation = remember(configured, refresh) {
        if (configured) SosRelease.challengeDictation(context) else ""
    }
    val qr = remember(challengeText) {
        if (challengeText.isNotEmpty()) QrEncoder.encode(challengeText, 640) else null
    }

    fun updateLockoutState() {
        if (!configured) return
        when (val state = SosRelease.lockoutState(context)) {
            is LockoutState.Locked -> {
                lockoutTimeRemaining = state.remainingMs
                errorMessage = context.getString(R.string.ui_entry_blocked_secs, state.remainingMs / 1000)
            }
            LockoutState.Open -> {
                lockoutTimeRemaining = 0
                if (errorMessage.startsWith(context.getString(R.string.ui_entry_blocked))) {
                    errorMessage = ""
                }
            }
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(lifecycleOwner, configured) {
        if (!configured) return@LaunchedEffect
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                updateLockoutState()
                delay(if (lockoutTimeRemaining > 0) 1000L else 3000L)
            }
        }
    }

    fun handleResponse(scanned: String) {
        showScanner = false
        showPasteDialog = false
        when (val r = SosRelease.verifyResponse(context, scanned)) {
            is SosRelease.Result.Success -> onPurgeSuccess()
            is SosRelease.Result.Locked -> {
                lockoutTimeRemaining = r.remainingMs
                errorMessage = context.getString(R.string.ui_entry_blocked_secs, r.remainingMs / 1000)
            }
            is SosRelease.Result.Failed -> {
                errorMessage = context.getString(
                    when (r.reason) {
                        SosRelease.FailReason.BAD_FORMAT -> R.string.ui_emerg_sos_err_format
                        SosRelease.FailReason.NO_CHALLENGE -> R.string.ui_emerg_sos_err_nochallenge
                        SosRelease.FailReason.NONCE_MISMATCH -> R.string.ui_emerg_sos_err_mismatch
                        SosRelease.FailReason.DEVICE_MISMATCH -> R.string.ui_emerg_sos_err_mismatch
                        SosRelease.FailReason.EXPIRED -> R.string.ui_emerg_sos_err_expired
                        SosRelease.FailReason.BAD_SIGNATURE -> R.string.ui_emerg_sos_err_signature
                        SosRelease.FailReason.NOT_CONFIGURED -> R.string.ui_emerg_sos_unavailable
                    }
                )
                if (r.reason == SosRelease.FailReason.EXPIRED) refresh++
            }
        }
    }

    if (showScanner) {
        GoogleQrScannerScreen(
            acceptRawPrefix = SosRelease.RESPONSE_PREFIX,
            onVerificationUrl = { handleResponse(it) },
            onCancel = { showScanner = false }
        )
        return
    }

    if (showPasteDialog) {
        AlertDialog(
            onDismissRequest = { showPasteDialog = false },
            shape = RoundedCornerShape(28.dp),
            containerColor = mk.sheetBg,
            title = {
                Text(
                    text = stringResource(R.string.ui_emerg_sos_paste_title),
                    color = mk.ink,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = stringResource(R.string.ui_emerg_sos_paste_hint),
                        color = mk.muted,
                        fontSize = 13.sp,
                        lineHeight = 18.sp
                    )
                    OutlinedTextField(
                        value = manualResponseInput,
                        onValueChange = { manualResponseInput = it },
                        placeholder = { Text("MSOS1R:...".ltr(), color = mk.muted) },
                        singleLine = false,
                        maxLines = 4,
                        shape = RoundedCornerShape(16.dp),
                        colors = mikudTextFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val trimmed = manualResponseInput.trim()
                        if (trimmed.isNotEmpty()) {
                            manualResponseInput = ""
                            handleResponse(trimmed)
                        }
                    },
                    shape = RoundedCornerShape(999.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = mk.acc,
                        contentColor = mk.onAcc
                    )
                ) {
                    Text(stringResource(R.string.pin_dialog_confirm), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showPasteDialog = false }) {
                    Text(stringResource(R.string.pin_dialog_cancel), color = mk.muted)
                }
            }
        )
    }

    val scrollState = rememberScrollState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(mk.bg)
            .imePadding()
            .verticalScroll(scrollState)
            .padding(horizontal = 20.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Header
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(top = 8.dp)
        ) {
            MikudIconBadge(
                icon = Icons.Rounded.WarningAmber,
                tint = mk.danger,
                containerColor = mk.dangerSoft,
                size = 56.dp,
                iconSize = 28.dp,
                cornerRadius = 18.dp
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = stringResource(R.string.ui_emerg_title),
                color = mk.ink,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
        }

        // Warning banner
        MikudTonalCard(
            containerColor = mk.dangerSoft,
            cornerRadius = 20.dp,
            border = BorderStroke(1.dp, mk.dangerLine)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = stringResource(R.string.ui_emerg_warning_title),
                    color = mk.dangerText,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = stringResource(R.string.ui_emerg_warning),
                    color = mk.dangerText.copy(alpha = 0.9f),
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    textAlign = TextAlign.Center
                )
            }
        }

        if (!configured) {
            MikudCard(cornerRadius = 24.dp) {
                Text(
                    text = stringResource(R.string.ui_emerg_sos_unavailable),
                    color = mk.muted,
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp)
                )
            }
        } else {
            // Step 1: Challenge QR + dictation code
            MikudCard(cornerRadius = 24.dp) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = stringResource(R.string.ui_emerg_sos_instructions),
                        color = mk.muted,
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        textAlign = TextAlign.Center
                    )

                    if (qr != null) {
                        Box(
                            modifier = Modifier
                                .size(236.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(Color.White)
                                .border(1.dp, mk.line, RoundedCornerShape(18.dp))
                                .padding(10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Image(
                                bitmap = qr,
                                contentDescription = stringResource(R.string.ui_emerg_sos_challenge_label),
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }

                    Text(
                        text = stringResource(R.string.ui_emerg_sos_challenge_label),
                        color = mk.acc,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(mk.surfaceSub)
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        SelectionContainer {
                            Text(
                                text = dictation.ltr(),
                                color = mk.ink,
                                fontSize = 13.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Medium,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilledTonalButton(
                            onClick = {
                                try {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    cm?.setPrimaryClip(ClipData.newPlainText("Mikud SOS Challenge", challengeText))
                                    Toast.makeText(context, context.getString(R.string.ui_emerg_sos_copied), Toast.LENGTH_SHORT).show()
                                } catch (_: Exception) {}
                            },
                            shape = RoundedCornerShape(999.dp),
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = mk.surfaceSub,
                                contentColor = mk.ink
                            ),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ContentCopy,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.ui_emerg_sos_copy_challenge),
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 12.sp,
                                maxLines = 1
                            )
                        }

                        FilledTonalButton(
                            onClick = {
                                SosRelease.regenerate(context)
                                errorMessage = ""
                                refresh++
                            },
                            enabled = lockoutTimeRemaining <= 0,
                            shape = RoundedCornerShape(999.dp),
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = mk.accSoft,
                                contentColor = mk.accText,
                                disabledContainerColor = mk.surfaceSub.copy(alpha = 0.6f),
                                disabledContentColor = mk.muted
                            ),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.ui_emerg_sos_regenerate),
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 12.sp,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            if (errorMessage.isNotEmpty()) {
                MikudTonalCard(
                    containerColor = mk.dangerSoft,
                    cornerRadius = 18.dp,
                    border = BorderStroke(1.dp, mk.dangerLine)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = mk.danger,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = errorMessage,
                            color = mk.dangerText,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Step 2: Scan or paste signed response
            MikudCard(cornerRadius = 24.dp) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = { if (lockoutTimeRemaining <= 0) { errorMessage = ""; showScanner = true } },
                        enabled = lockoutTimeRemaining <= 0,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = mk.acc,
                            contentColor = mk.onAcc,
                            disabledContainerColor = mk.switchOffTrack,
                            disabledContentColor = mk.muted
                        ),
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.QrCodeScanner,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.ui_emerg_sos_scan_response),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    OutlinedButton(
                        onClick = { if (lockoutTimeRemaining <= 0) { errorMessage = ""; showPasteDialog = true } },
                        enabled = lockoutTimeRemaining <= 0,
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(1.dp, if (lockoutTimeRemaining <= 0) mk.lineStrong else mk.line),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = mk.ink,
                            disabledContentColor = mk.muted
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.ui_emerg_sos_paste_button),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }

        // Emergency call footer
        TextButton(
            onClick = {
                try {
                    val dialIntent = Intent(Intent.ACTION_DIAL).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(dialIntent)
                } catch (e: Exception) {
                    e.printStackTrace()
                    Toast.makeText(context, context.getString(R.string.ui_open_dialer_error), Toast.LENGTH_SHORT).show()
                }
            },
            shape = RoundedCornerShape(999.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Call,
                contentDescription = null,
                tint = mk.danger,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.ui_emergency_call),
                color = mk.danger,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp
            )
        }

        Spacer(modifier = Modifier.height(8.dp))
    }
}
