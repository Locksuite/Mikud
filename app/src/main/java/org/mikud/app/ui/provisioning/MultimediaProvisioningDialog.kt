package org.mikud.app.ui.provisioning

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.InstallMobile
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.mikud.app.R
import org.mikud.app.provisioning.LocalProvisioningProbe
import org.mikud.app.provisioning.MultimediaDeviceOwnerActivator
import org.mikud.app.provisioning.adb.AdbPairingNotificationService
import org.mikud.app.provisioning.adb.ClassicAdbChannelOpener
import org.mikud.app.provisioning.adb.WirelessDebugLocator
import org.mikud.app.provisioning.adb.WirelessProvisioningState
import org.mikud.app.ui.ltr
import org.mikud.app.ui.theme.MikudCard
import org.mikud.app.ui.theme.MikudIconBadge
import org.mikud.app.ui.theme.MikudTonalCard
import org.mikud.app.ui.theme.mikudColors
import org.mikud.app.ui.theme.mikudTextFieldColors
import java.util.concurrent.atomic.AtomicBoolean

private val provisioningScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

@Composable
fun MultimediaProvisioningDialog(
    onDismiss: () -> Unit,
    onActivated: () -> Unit
) {
    val context = LocalContext.current
    val appContext = remember(context) { context.applicationContext }
    val scope = rememberCoroutineScope()
    val dialogAlive = remember { AtomicBoolean(true) }
    val currentOnActivated by rememberUpdatedState(onActivated)

    DisposableEffect(Unit) {
        onDispose { dialogAlive.set(false) }
    }

    var probeReport by remember { mutableStateOf<LocalProvisioningProbe.Report?>(null) }
    var isBusy by remember { mutableStateOf(false) }
    var isWaitingForToggle by remember { mutableStateOf(false) }
    var showAuthPromptNotice by remember { mutableStateOf(false) }
    var statusTitle by remember { mutableStateOf(context.getString(R.string.ui_mm_analyzing)) }
    var statusDetail by remember { mutableStateOf("") }
    var errorDetail by remember { mutableStateOf("") }
    var pendingRestore by remember {
        mutableStateOf(MultimediaDeviceOwnerActivator.getPendingRestorePackages(context))
    }
    val wirelessState by WirelessProvisioningState.snapshot.collectAsState()
    var manualCodeInput by remember { mutableStateOf("") }
    var manualPortInput by remember { mutableStateOf("") }
    var lastAutoFilledPort by remember { mutableStateOf<String?>(null) }

    fun launchWirelessPairingFlow() {
        AdbPairingNotificationService.start(
            appContext,
            WirelessProvisioningState.Mode.ACTIVATE_DEVICE_OWNER
        )
        AdbPairingNotificationService.openDeveloperSettings(context)
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        // Even if the user denies notifications, start the service and offer manual entry in this dialog.
        launchWirelessPairingFlow()
    }

    val mk = mikudColors()

    fun refreshProbe() {
        scope.launch {
            isBusy = true
            val rep = LocalProvisioningProbe.run(context)
            probeReport = rep
            pendingRestore = MultimediaDeviceOwnerActivator.getPendingRestorePackages(context)
            statusTitle = when (rep.recommendedPath) {
                LocalProvisioningProbe.RecommendedPath.ALREADY_ACTIVE ->
                    context.getString(R.string.ui_mm_already_owner)
                LocalProvisioningProbe.RecommendedPath.ROOT_SU ->
                    context.getString(R.string.ui_mm_root)
                LocalProvisioningProbe.RecommendedPath.LOCAL_ADB_READY ->
                    context.getString(R.string.ui_mm_adb_ready, rep.adbOpenPort)
                LocalProvisioningProbe.RecommendedPath.NEEDS_ADB_SETUP ->
                    context.getString(R.string.ui_mm_needs_adb)
            }
            isBusy = false
            if (rep.isAlreadyDeviceOwner) {
                currentOnActivated()
            }
        }
    }

    fun runActivation(port: Int? = null) {
        provisioningScope.launch {
            withContext(Dispatchers.Main) {
                if (!dialogAlive.get()) return@withContext
                isBusy = true
                errorDetail = ""
                showAuthPromptNotice = false
                statusTitle = context.getString(R.string.ui_mm_activating)
                statusDetail = context.getString(R.string.ui_mm_activating_detail)
            }

            val outcome = MultimediaDeviceOwnerActivator.activate(
                context = appContext,
                preferredAdbPort = port,
                onAdbAuthPrompt = {
                    if (dialogAlive.get()) {
                        showAuthPromptNotice = true
                    }
                }
            )
            val refreshedPending = MultimediaDeviceOwnerActivator.getPendingRestorePackages(appContext)
            withContext(Dispatchers.Main) {
                if (!dialogAlive.get()) return@withContext
                pendingRestore = refreshedPending
                when (outcome) {
                    is MultimediaDeviceOwnerActivator.Outcome.Activated -> {
                        statusTitle = context.getString(R.string.ui_mm_activated, outcome.channel)
                        statusDetail = if (outcome.temporarilyDisabledPackages.isEmpty()) {
                            context.getString(R.string.ui_mm_owner_active)
                        } else {
                            context.getString(R.string.ui_mm_owner_active_restored, outcome.temporarilyDisabledPackages.size)
                        }
                        isBusy = false
                        currentOnActivated()
                    }
                    is MultimediaDeviceOwnerActivator.Outcome.Failed -> {
                        statusTitle = context.getString(R.string.ui_mm_failed)
                        statusDetail = outcome.reason
                        errorDetail = outcome.technicalDetail
                        isBusy = false
                    }
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        refreshProbe()
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    var skippedInitialResume by remember { mutableStateOf(false) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                if (!skippedInitialResume) {
                    skippedInitialResume = true
                } else if (!isBusy && !isWaitingForToggle) {
                    refreshProbe()
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(wirelessState.pairingPort) {
        val detectedPort = wirelessState.pairingPort?.toString()
        if (detectedPort != null && (manualPortInput.isBlank() || manualPortInput == lastAutoFilledPort)) {
            manualPortInput = detectedPort
            lastAutoFilledPort = detectedPort
        } else if (detectedPort == null && manualPortInput == lastAutoFilledPort) {
            manualPortInput = ""
            lastAutoFilledPort = null
        }
    }

    LaunchedEffect(wirelessState.phase) {
        if (wirelessState.phase == WirelessProvisioningState.Phase.SUCCEEDED &&
            wirelessState.mode == WirelessProvisioningState.Mode.ACTIVATE_DEVICE_OWNER
        ) {
            refreshProbe()
        }
    }

    Dialog(
        onDismissRequest = { if (!isBusy) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .wrapContentHeight(),
            shape = RoundedCornerShape(28.dp),
            color = mk.bg
        ) {
            Column(
                modifier = Modifier
                    .padding(20.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Header
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    MikudIconBadge(
                        icon = Icons.Rounded.InstallMobile,
                        tint = mk.acc,
                        containerColor = mk.accSoft,
                        size = 44.dp,
                        iconSize = 22.dp,
                        cornerRadius = 14.dp
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.ui_setup_easy_install),
                            color = mk.ink,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = stringResource(R.string.ui_mm_intro),
                            color = mk.muted,
                            fontSize = 12.sp,
                            lineHeight = 17.sp
                        )
                    }
                }

                // Current status card
                MikudCard(cornerRadius = 22.dp) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = statusTitle,
                            color = mk.ink,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
                        if (statusDetail.isNotEmpty()) {
                            Text(
                                text = statusDetail,
                                color = mk.muted,
                                fontSize = 13.sp,
                                lineHeight = 18.sp
                            )
                        }
                        if (showAuthPromptNotice) {
                            Text(
                                text = stringResource(R.string.ui_mm_auth_notice),
                                color = mk.acc,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
                        }
                        if (errorDetail.isNotEmpty()) {
                            Text(
                                text = stringResource(R.string.ui_mm_tech_detail, errorDetail),
                                color = mk.danger,
                                fontSize = 12.sp
                            )
                        }
                        val rep = probeReport
                        if (rep != null) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(mk.surfaceSub)
                                    .padding(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    text = stringResource(
                                        R.string.ui_mm_probe_summary,
                                        stringResource(if (rep.rootAvailable) R.string.ui_yes else R.string.ui_no),
                                        rep.adbOpenPort?.toString() ?: stringResource(R.string.ui_mm_port_closed),
                                        stringResource(
                                            if (!rep.wirelessDebugSupported) R.string.ui_mm_wireless_old
                                            else if (rep.wirelessDebugEnabled) R.string.ui_mm_wireless_on
                                            else R.string.ui_mm_wireless_off
                                        )
                                    ),
                                    color = mk.muted,
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }
                }

                // Warning banners for missing Wi-Fi or missing Device Admin feature (B.172)
                val currentRep = probeReport
                if (currentRep != null && !currentRep.wifiConnected) {
                    MikudTonalCard(
                        containerColor = mk.warnSoft,
                        cornerRadius = 18.dp,
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.WifiOff,
                                contentDescription = null,
                                tint = mk.warn,
                                modifier = Modifier.size(20.dp),
                            )
                            Text(
                                text = stringResource(R.string.adb_wifi_disconnected_warning),
                                color = mk.ink,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                lineHeight = 16.sp,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
                if (currentRep != null && !currentRep.deviceAdminSupported) {
                    MikudTonalCard(
                        containerColor = mk.dangerSoft,
                        cornerRadius = 18.dp,
                        border = BorderStroke(1.dp, mk.dangerLine),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.WarningAmber,
                                contentDescription = null,
                                tint = mk.danger,
                                modifier = Modifier.size(20.dp),
                            )
                            Text(
                                text = stringResource(R.string.adb_device_admin_unsupported),
                                color = mk.dangerText,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                lineHeight = 16.sp,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }

                // Security alert if any account package is still pending restoration
                if (pendingRestore.isNotEmpty()) {
                    MikudTonalCard(
                        containerColor = mk.dangerSoft,
                        cornerRadius = 20.dp,
                        border = BorderStroke(1.dp, mk.dangerLine)
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.WarningAmber,
                                    contentDescription = null,
                                    tint = mk.danger,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = stringResource(R.string.ui_mm_restore_pending, pendingRestore.size),
                                    color = mk.dangerText,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Button(
                                onClick = {
                                    provisioningScope.launch {
                                        withContext(Dispatchers.Main) {
                                            if (dialogAlive.get()) isBusy = true
                                        }
                                        val rem = MultimediaDeviceOwnerActivator.restoreAccounts(appContext)
                                        withContext(Dispatchers.Main) {
                                            if (!dialogAlive.get()) return@withContext
                                            pendingRestore = rem.toSet()
                                            isBusy = false
                                        }
                                    }
                                },
                                enabled = !isBusy,
                                shape = RoundedCornerShape(999.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = mk.danger,
                                    contentColor = if (mk.isDark) Color(0xFF690005) else Color.White
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Restore,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.ui_mm_restore_btn), fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                if (isBusy) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(
                            color = mk.acc,
                            strokeWidth = 3.dp,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = stringResource(
                                if (isWaitingForToggle) R.string.ui_mm_waiting_toggle else R.string.ui_mm_processing
                            ),
                            color = mk.ink,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }

                val activateButtonContent: @Composable () -> Unit = {
                    Button(
                        onClick = { runActivation() },
                        enabled = !isBusy,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = mk.acc,
                            contentColor = mk.onAcc,
                            disabledContainerColor = mk.switchOffTrack,
                            disabledContentColor = mk.muted
                        ),
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.ui_mm_activate_btn),
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp
                        )
                    }
                }

                val wirelessPairingCardContent: @Composable () -> Unit = {
                    MikudCard(cornerRadius = 22.dp) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                MikudIconBadge(
                                    icon = Icons.Rounded.Wifi,
                                    tint = mk.acc,
                                    containerColor = mk.accSoft,
                                    size = 36.dp,
                                    iconSize = 18.dp,
                                    cornerRadius = 11.dp
                                )
                                Text(
                                    text = stringResource(R.string.ui_mm_wireless_title),
                                    color = mk.ink,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp
                                )
                            }
                            Text(
                                text = stringResource(R.string.ui_mm_wireless_steps),
                                color = mk.muted,
                                fontSize = 12.sp,
                                lineHeight = 17.sp
                            )

                            if (wirelessState.statusMessage.isNotBlank() &&
                                wirelessState.mode == WirelessProvisioningState.Mode.ACTIVATE_DEVICE_OWNER
                            ) {
                                val (bg, fg) = when (wirelessState.phase) {
                                    WirelessProvisioningState.Phase.SUCCEEDED -> mk.okSoft to mk.okText
                                    WirelessProvisioningState.Phase.ERROR -> mk.dangerSoft to mk.dangerText
                                    else -> mk.surfaceSub to mk.ink
                                }
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(bg)
                                        .padding(horizontal = 12.dp, vertical = 8.dp)
                                ) {
                                    Text(
                                        text = wirelessState.statusMessage,
                                        color = fg,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 12.sp
                                    )
                                }
                            }
                            if (!wirelessState.errorMessage.isNullOrBlank() &&
                                wirelessState.mode == WirelessProvisioningState.Mode.ACTIVATE_DEVICE_OWNER
                            ) {
                                Text(
                                    text = wirelessState.errorMessage!!,
                                    color = mk.danger,
                                    fontSize = 11.sp
                                )
                            }

                            FilledTonalButton(
                                onClick = {
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                        ContextCompat.checkSelfPermission(
                                            context,
                                            Manifest.permission.POST_NOTIFICATIONS
                                        ) != PackageManager.PERMISSION_GRANTED
                                    ) {
                                        notificationPermissionLauncher.launch(
                                            Manifest.permission.POST_NOTIFICATIONS
                                        )
                                    } else {
                                        launchWirelessPairingFlow()
                                    }
                                },
                                enabled = !isBusy,
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = mk.accSoft,
                                    contentColor = mk.accText,
                                    disabledContainerColor = mk.surfaceSub,
                                    disabledContentColor = mk.muted
                                ),
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = stringResource(R.string.ui_mm_pair_start),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp
                                )
                            }

                            if (wirelessState.serviceRunning &&
                                wirelessState.mode == WirelessProvisioningState.Mode.ACTIVATE_DEVICE_OWNER
                            ) {
                                Text(
                                    text = stringResource(R.string.ui_mm_split_alt),
                                    color = mk.muted,
                                    fontSize = 11.sp
                                )
                                Text(
                                    text = stringResource(R.string.adb_pair_input_hint_port_code),
                                    color = mk.muted,
                                    fontSize = 11.sp,
                                    lineHeight = 15.sp
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedTextField(
                                        value = manualCodeInput,
                                        onValueChange = { value ->
                                            if (value.length <= 6 && value.all { it.isDigit() }) {
                                                manualCodeInput = value
                                            }
                                        },
                                        label = { Text(stringResource(R.string.ui_mm_code_label), fontSize = 11.sp) },
                                        singleLine = true,
                                        shape = RoundedCornerShape(14.dp),
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        colors = mikudTextFieldColors(),
                                        modifier = Modifier.weight(1.2f)
                                    )
                                    OutlinedTextField(
                                        value = manualPortInput,
                                        onValueChange = { value ->
                                            if (value.length <= 5 && value.all { it.isDigit() }) {
                                                manualPortInput = value
                                            }
                                        },
                                        label = { Text(stringResource(R.string.ui_mm_port_label), fontSize = 11.sp) },
                                        singleLine = true,
                                        shape = RoundedCornerShape(14.dp),
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        colors = mikudTextFieldColors(),
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Button(
                                        onClick = {
                                            val parsedPort = manualPortInput.toIntOrNull()
                                            AdbPairingNotificationService.submitCode(
                                                context = appContext,
                                                code = manualCodeInput,
                                                manualPort = parsedPort,
                                                mode = WirelessProvisioningState.Mode.ACTIVATE_DEVICE_OWNER
                                            )
                                        },
                                        enabled = manualCodeInput.isNotBlank(),
                                        shape = RoundedCornerShape(999.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = mk.ok,
                                            contentColor = if (mk.isDark) Color(0xFF003915) else Color.White
                                        ),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text(
                                            stringResource(R.string.ui_mm_pair_and_activate),
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    TextButton(
                                        onClick = { AdbPairingNotificationService.stop(appContext) }
                                    ) {
                                        Text(stringResource(R.string.ui_mm_stop), color = mk.danger, fontSize = 12.sp)
                                    }
                                }
                                if (wirelessState.connectPort != null) {
                                    TextButton(
                                        onClick = {
                                            AdbPairingNotificationService.connectExisting(
                                                context = appContext,
                                                mode = WirelessProvisioningState.Mode.ACTIVATE_DEVICE_OWNER
                                            )
                                        },
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            stringResource(R.string.ui_mm_connect_existing, wirelessState.connectPort!!).ltr(),
                                            color = mk.acc,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Prioritize Wireless Debugging pairing above manual Activate when root and loopback ADB are unavailable
                val prioritizeWireless = WirelessDebugLocator.isSupported() &&
                    probeReport?.rootAvailable != true &&
                    probeReport?.adbOpenPort == null

                if (prioritizeWireless) {
                    wirelessPairingCardContent()
                    activateButtonContent()
                } else {
                    activateButtonContent()
                    if (WirelessDebugLocator.isSupported()) {
                        wirelessPairingCardContent()
                    }
                }

                // Guided step to open port 5555 without a PC
                MikudCard(cornerRadius = 22.dp) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            MikudIconBadge(
                                icon = Icons.Rounded.Usb,
                                tint = mk.muted,
                                containerColor = mk.surfaceSub,
                                size = 36.dp,
                                iconSize = 18.dp,
                                cornerRadius = 11.dp
                            )
                            Text(
                                text = stringResource(R.string.ui_mm_port_help_title),
                                color = mk.ink,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp
                            )
                        }
                        Text(
                            text = stringResource(R.string.ui_mm_port_help_steps),
                            color = mk.muted,
                            fontSize = 12.sp,
                            lineHeight = 17.sp
                        )
                        FilledTonalButton(
                            onClick = {
                                provisioningScope.launch {
                                    withContext(Dispatchers.Main) {
                                        if (!dialogAlive.get()) return@withContext
                                        isBusy = true
                                        isWaitingForToggle = true
                                        statusTitle = context.getString(R.string.ui_mm_preparing_tcp)
                                    }
                                    when (val prep = ClassicAdbChannelOpener.prepareClassicPort(appContext, 5555)) {
                                        is ClassicAdbChannelOpener.PrepOutcome.AlreadyOpen -> {
                                            withContext(Dispatchers.Main) {
                                                if (dialogAlive.get()) isWaitingForToggle = false
                                            }
                                            runActivation(prep.port)
                                        }
                                        is ClassicAdbChannelOpener.PrepOutcome.OpenedViaRoot -> {
                                            withContext(Dispatchers.Main) {
                                                if (dialogAlive.get()) isWaitingForToggle = false
                                            }
                                            runActivation(prep.port)
                                        }
                                        is ClassicAdbChannelOpener.PrepOutcome.WaitingForUsbDebuggingToggle -> {
                                            withContext(Dispatchers.Main) {
                                                if (!dialogAlive.get()) return@withContext
                                                statusTitle = context.getString(R.string.ui_mm_toggle_title)
                                                statusDetail = context.getString(R.string.ui_mm_toggle_detail)
                                                AdbPairingNotificationService.openDeveloperSettings(context)
                                            }
                                            val opened = ClassicAdbChannelOpener.waitForLoopbackPort(
                                                port = prep.port,
                                                timeoutMs = 300_000L
                                            )
                                            withContext(Dispatchers.Main) {
                                                if (dialogAlive.get()) isWaitingForToggle = false
                                            }
                                            if (opened) {
                                                runActivation(prep.port)
                                            } else {
                                                withContext(Dispatchers.Main) {
                                                    if (!dialogAlive.get()) return@withContext
                                                    statusTitle = context.getString(R.string.ui_mm_timeout)
                                                    statusDetail = context.getString(R.string.ui_mm_timeout_detail)
                                                    isBusy = false
                                                }
                                            }
                                        }
                                    }
                                }
                            },
                            enabled = !isBusy,
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = mk.surfaceSub,
                                contentColor = mk.ink
                            ),
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = stringResource(R.string.ui_mm_prepare_btn),
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp
                            )
                        }
                    }
                }

                // Bottom button row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = { refreshProbe() },
                        enabled = !isBusy
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = null,
                            tint = if (!isBusy) mk.acc else mk.muted,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            stringResource(R.string.ui_mm_recheck),
                            color = if (!isBusy) mk.acc else mk.muted,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    TextButton(
                        onClick = onDismiss,
                        enabled = !isBusy
                    ) {
                        Text(stringResource(R.string.ui_close), color = mk.muted)
                    }
                }
            }
        }
    }
}
