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
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(mk.gateBrush)
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = stringResource(if (isZombie) R.string.ui_block_acc_zombie_title else R.string.ui_block_acc_title).uppercase(),
            color = mk.acc,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(20.dp))

        Text(
            text = stringResource(if (isZombie) R.string.ui_block_acc_zombie_desc else R.string.ui_block_acc_desc),
            color = Color.White,
            fontSize = 15.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 8.dp)
        )

        Spacer(modifier = Modifier.height(32.dp))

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
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
        ) {
            Text(
                text = stringResource(R.string.ui_block_acc_btn).uppercase(),
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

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
            }
        ) {
            Text(
                text = "📞 " + stringResource(R.string.ui_emergency_call),
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp
            )
        }
    }
}
