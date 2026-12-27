package org.mikud.app.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import org.mikud.app.MikudApplication
import org.mikud.app.ui.auth.LoginActivity
import org.mikud.app.ui.emergency.EmergencyActivity
import org.mikud.app.util.PrefsHelper
import org.mikud.app.util.Safe

class SecretCodeReceiver : BroadcastReceiver() {

    companion object {
        private const val ACTION_LEGACY = "android.provider.Telephony.SECRET_CODE"
        private const val ACTION_MODERN = "android.telephony.action.SECRET_CODE"
        private const val RATE_LIMIT_MS = 2_000L

        @Volatile
        private var lastHandledAtMs: Long = 0L
    }

    override fun onReceive(context: Context, intent: Intent) {
        Safe.guard("SecretCodeReceiver.onReceive") {
            val action = intent.action ?: return@guard
            if (action != ACTION_LEGACY && action != ACTION_MODERN) return@guard
            if (!MikudApplication.isStorageUnlocked(context)) return@guard

            val purged = try {
                PrefsHelper.getMdmPrefs(context).getBoolean("mikud_purged", false)
            } catch (_: Throwable) {
                false
            }
            if (purged) return@guard

            val now = SystemClock.elapsedRealtime()
            if (lastHandledAtMs != 0L && now - lastHandledAtMs < RATE_LIMIT_MS) return@guard

            val host = intent.data?.host ?: return@guard
            when (host) {
                "64583" -> {
                    lastHandledAtMs = now
                    val appIntent = Intent(context, LoginActivity::class.java).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                    }
                    context.startActivity(appIntent)
                }
                "76700" -> {
                    lastHandledAtMs = now
                    val emergencyIntent = Intent(context, EmergencyActivity::class.java).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                    }
                    context.startActivity(emergencyIntent)
                }
            }
        }
    }
}
