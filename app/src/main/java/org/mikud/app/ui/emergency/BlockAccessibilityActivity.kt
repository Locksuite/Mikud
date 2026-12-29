package org.mikud.app.ui.emergency

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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
import org.mikud.app.mdm.PolicyManager
import org.mikud.app.service.WatchdogForegroundService
import org.mikud.app.ui.theme.MikudCard
import org.mikud.app.ui.theme.MikudIconBadge
import org.mikud.app.ui.theme.MikudM3Theme
import org.mikud.app.ui.theme.mikudColors
import org.mikud.app.util.AccessibilityEnforcer
import org.mikud.app.util.LocaleManager
import org.mikud.app.util.PrefsHelper

class BlockAccessibilityActivity : ComponentActivity() {

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LocaleManager.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        DiagLog.firstEntry("screen BlockAccessibilityActivity")

        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                // Keep screen locked while Accessibility protection is required and disabled.
            }
        })

        setContent {
            MikudM3Theme {
                BlockAccessibilityScreen()
            }
        }
    }
}

@Composable
fun BlockAccessibilityScreen() {
    val context = LocalContext.current
    val mk = mikudColors()
    var isZombie by remember { mutableStateOf(AccessibilityEnforcer.isZombie(context)) }

    fun isAccessibilityServiceEnabled(ctx: Context): Boolean {
        return try {
            AccessibilityEnforcer.isServiceRunning(ctx)
        } catch (_: Exception) {
            val enabledServices = Settings.Secure.getString(
                ctx.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ) ?: ""
            val shortId = "org.mikud.app/.service.MikudAccessibilityService"
            val longId = "org.mikud.app/org.mikud.app.service.MikudAccessibilityService"
            enabledServices.contains(shortId) || enabledServices.contains(longId)
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                if (isAccessibilityServiceEnabled(context)) {
                    withContext(Dispatchers.IO) {
                        try {
                            val policyManager = PolicyManager(context)
                            val prefs = PrefsHelper.getMdmPrefs(context)
                            if (prefs.getBoolean("browsers_suspended_by_watchdog", false)) {
                                if (!prefs.getBoolean("browsers_suspended", true)) {
                                    policyManager.setBrowsersSuspended(false)
                                }
                                prefs.edit().remove("browsers_suspended_by_watchdog").apply()
                            }
                        } catch (_: Throwable) {}
                    }
                    Toast.makeText(context, context.getString(R.string.ui_block_acc_enabled), Toast.LENGTH_SHORT).show()
                    (context as? Activity)?.finish()
                    break
                } else {
                    isZombie = AccessibilityEnforcer.isZombie(context)
                }
                delay(1000L)
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(mk.gateBrush)
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        MikudCard(
            modifier = Modifier.widthIn(max = 420.dp),
            containerColor = mk.surface,
            cornerRadius = 28.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                MikudIconBadge(
                    icon = Icons.Rounded.AccessibilityNew,
                    tint = if (isZombie) mk.warn else mk.acc,
                    containerColor = if (isZombie) mk.warnSoft else mk.accSoft,
                    size = 64.dp,
                    iconSize = 32.dp,
                    cornerRadius = 20.dp
                )

                Text(
                    text = stringResource(
                        if (isZombie) R.string.ui_block_acc_zombie_title else R.string.ui_block_acc_title
                    ),
                    color = mk.ink,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )

                Text(
                    text = stringResource(
                        if (isZombie) R.string.ui_block_acc_zombie_desc else R.string.ui_block_acc_desc
                    ),
                    color = mk.muted,
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(6.dp))

                Button(
                    onClick = {
                        WatchdogForegroundService.temporaryPauseUntil =
                            SystemClock.elapsedRealtime() + 60_000L
                        try {
                            val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            context.startActivity(intent)
                        } catch (e: Exception) {
                            e.printStackTrace()
                            Toast.makeText(context, context.getString(R.string.ui_open_settings_error), Toast.LENGTH_SHORT).show()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = mk.acc,
                        contentColor = mk.onAcc
                    ),
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = null,
                        modifier = Modifier.size(19.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.ui_block_acc_btn),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                TextButton(
                    onClick = {
                        WatchdogForegroundService.temporaryPauseUntil =
                            SystemClock.elapsedRealtime() + 120_000L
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
            }
        }
    }
}
