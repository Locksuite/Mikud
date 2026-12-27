package org.mikud.app.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import org.mikud.app.diag.DiagLog
import org.mikud.app.service.WatchdogForegroundService
import org.mikud.app.util.ProcessHealth

/**
 * ALARMA DE RESCATE. Ver `util/ProcessHealth.kt`.
 *
 * Mientras Mikud vive, el Watchdog corre esta alarma siempre hacia adelante y NUNCA suena.
 * Si el proceso murió (un ANR con «Cerrar app», falta de memoria…) suena a los 20 min o antes y
 * este receptor vuelve a levantar el Watchdog y la VPN.
 *
 * `ACTION_SENTINEL` es la alarma de 365 días que solo existe para detectar una detención
 * forzada: si alguna vez suena, no hace nada.
 *
 * No es `directBootAware` a propósito: solo corre con el equipo desbloqueado, o sea con el
 * almacenamiento de las políticas disponible. Sin `goAsync` (regla de): solo arranca
 * servicios, que es trabajo de milisegundos.
 */
class ReviveReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        org.mikud.app.util.Safe.guard("ReviveReceiver.onReceive") {
            val action = intent.action
            if (action == BootReceiver.ACTION_BOOT_GATE_TIMEOUT) {
                if (!org.mikud.app.MikudApplication.isStorageUnlocked(context)) return@guard
                org.mikud.app.MikudApplication.ensureUnlockedInit(context, "alarma de arranque protegido")
                org.mikud.app.util.BootGate.healStuckProxy(context, "alarma de seguridad")
                return@guard
            }
            if (action != ProcessHealth.ACTION_REVIVE) return@guard
            if (!org.mikud.app.MikudApplication.isStorageUnlocked(context)) return@guard
            if (org.mikud.app.util.PrefsHelper.getMdmPrefs(context).getBoolean("mikud_purged", false)) {
                ProcessHealth.cancelAll(context)
                return@guard
            }
            DiagLog.firstEntry("alarma de rescate")
            org.mikud.app.MikudApplication.ensureUnlockedInit(context, "alarma de rescate")
            val watchdogAlive = WatchdogForegroundService.isRunning()
            if (watchdogAlive &&
                (org.mikud.app.service.MikudVpnService.isTunnelRunning ||
                    !BootReceiver.shouldVpnBeRunning(context))
            ) {
                ProcessHealth.scheduleRescueIfDue(context, force = true)
                return@guard
            }
            if (!watchdogAlive) {
                try {
                    val watchdog = Intent(context, WatchdogForegroundService::class.java)
                    org.mikud.app.util.ManagedServiceStarter.start(context, watchdog)
                } catch (e: Exception) {
                    android.util.Log.w("ReviveReceiver", "Could not start the Watchdog: ${e.message}")
                }
            }
            BootReceiver.ensureVpnRunning(context)
            // Se vuelve a armar sola: si el Watchdog no llegara a correr, esto sigue vigilando.
            ProcessHealth.scheduleRescueIfDue(context, force = true)
        }
    }
}
