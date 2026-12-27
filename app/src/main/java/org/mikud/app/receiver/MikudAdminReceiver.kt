package org.mikud.app.receiver

import android.app.admin.DeviceAdminReceiver
import android.app.admin.DevicePolicyManager
import android.content.Context
import android.content.Intent
import android.os.PersistableBundle
import android.widget.Toast

class MikudAdminReceiver : DeviceAdminReceiver() {

    override fun onEnabled(context: Context, intent: Intent) {
        super.onEnabled(context, intent)
        Toast.makeText(context, context.getString(org.mikud.app.R.string.admin_enabled_toast), Toast.LENGTH_SHORT).show()
        val appCtx = context.applicationContext
        try {
            val watchdog = Intent(appCtx, org.mikud.app.service.WatchdogForegroundService::class.java)
            org.mikud.app.util.ManagedServiceStarter.start(appCtx, watchdog)
        } catch (e: Exception) {
            android.util.Log.w("MikudAdminReceiver", "onEnabled: could not start the Watchdog: ${e.message}")
        }
        Thread({
            try {
                if (org.mikud.app.MikudApplication.isStorageUnlocked(appCtx)) {
                    if (org.mikud.app.provisioning.RomAutoEnroll.isRomBuild()) {
                        org.mikud.app.provisioning.RomAutoEnroll.applyIfNeeded(
                            appCtx,
                            "MikudAdminReceiver.onEnabled"
                        )
                    } else {
                        org.mikud.app.mdm.PolicyManager(appCtx).ensureInitialAutoProvisioning(activateVpnBlock = true)
                    }
                }
            } catch (e: Exception) {
                android.util.Log.w("MikudAdminReceiver", "onEnabled auto-provision: ${e.message}")
            }
        }, "MikudAutoProvision").apply { isDaemon = false }.start()
    }

    override fun onDisableRequested(context: Context, intent: Intent): CharSequence {
        return context.getString(org.mikud.app.R.string.admin_disable_requested)
    }

    override fun onDisabled(context: Context, intent: Intent) {
        super.onDisabled(context, intent)
        Toast.makeText(context, context.getString(org.mikud.app.R.string.admin_disabled_toast), Toast.LENGTH_SHORT).show()
    }

    /**
     * ALTA POR QR: el equipo terminó de aprovisionarse.
     *
     * Android llama acá cuando Mikud quedó instalada como Device Owner por el flujo
     * de aprovisionamiento (los seis toques en la pantalla de bienvenida + el QR). El
     * QR trae, dentro de `PROVISIONING_ADMIN_EXTRAS_BUNDLE`, el nivel de perfil que el
     * administrador eligió en el panel; acá se lee y se aplica.
     *
     * ─────────────────────────────────────────────────────────────────────────
     * ⚠️ EL PERFIL SE APLICA RECORTADO, Y ESE ES EL PUNTO MÁS FÁCIL DE EMBARRAR
     * ─────────────────────────────────────────────────────────────────────────
     *
     * En este momento **todavía no hay cuenta de Google en el equipo** y el idioma
     * puede no ser el definitivo: el instalador hace las dos cosas después. El Nivel 1
     * bloquea `DISALLOW_MODIFY_ACCOUNTS` y `DISALLOW_CONFIG_LOCALE`, así que aplicarlo
     * entero acá **deja un equipo que no se puede terminar de dar de alta**.
     *
     * Es el mismo error de razonamiento que ya costó punto 3 y: Mikud se
     * instala con el equipo SIN cuenta, así que "todavía no hay cuenta" es el ESTADO DE
     * FÁBRICA del procedimiento, no un caso raro.
     *
     * Por eso `applyMasterProfile(..., incluirPostAlta = false)`: se aplica todo el
     * perfil menos esas dos, el equipo queda protegido desde el minuto cero con el piso
     * anti-manipulación entero, y el panel muestra un botón **"Terminar alta"** que
     * aplica el resto cuando la cuenta ya está puesta. Ver `EnrollmentProfiles.POST_ALTA`.
     *
     * Nada de acá puede lanzar hacia afuera: una excepción en el receptor de
     * aprovisionamiento deja el equipo a medio enrolar y sin forma de reintentarlo.
     * Es la misma regla que `MikudApplication` tuvo que aprender en.
     */
    override fun onProfileProvisioningComplete(context: Context, intent: Intent) {
        super.onProfileProvisioningComplete(context, intent)
        try {
            val extras: PersistableBundle? =
                intent.getParcelableExtra(DevicePolicyManager.EXTRA_PROVISIONING_ADMIN_EXTRAS_BUNDLE)
            val nivel = extras?.getString(EXTRA_NIVEL_PERFIL)

            val appCtx = context.applicationContext
            try {
                val watchdog = Intent(appCtx, org.mikud.app.service.WatchdogForegroundService::class.java)
                org.mikud.app.util.ManagedServiceStarter.start(appCtx, watchdog)
            } catch (e: Exception) {
                android.util.Log.w("MikudAdminReceiver", "Could not start the Watchdog during provisioning: ${e.message}")
            }

            if (nivel.isNullOrBlank()) {
                // Sin nivel en el QR el equipo queda enrolado y sin perfil, pero igualmente se
                // auto-activan permisos, protección de accesibilidad y filtro VPN inicial.
                android.util.Log.w(
                    "MikudAdminReceiver",
                    "QR provisioning without a profile level: the device is enrolled with basic initial protection."
                )
                Thread({
                    try {
                        org.mikud.app.mdm.PolicyManager(appCtx)
                            .ensureInitialAutoProvisioning(activateVpnBlock = true)
                    } catch (e: Exception) {
                        android.util.Log.w("MikudAdminReceiver", "QR provisioning without a profile, auto-provision failed: ${e.message}")
                    }
                }, "MikudProvisioningBase").apply { isDaemon = false }.start()
                Toast.makeText(
                    context,
                    context.getString(org.mikud.app.R.string.provision_base_toast),
                    Toast.LENGTH_LONG
                ).show()
                return
            }

            // : ya NO se retiene el broadcast con goAsync. Android no
            // amplía el plazo por usarlo (10 s en primer plano, 60 s en segundo plano) y
            // applyMasterProfile puede tardar bastante más en un equipo lento: ANR en pleno
            // alta por QR. Lo que mantiene vivo el proceso mientras trabaja el hilo es el
            // Watchdog (servicio en primer plano), que se arranca antes de soltar el broadcast.
            Thread({
                try {
                    val pm = org.mikud.app.mdm.PolicyManager(appCtx)
                    pm.ensureInitialAutoProvisioning(activateVpnBlock = false)
                    // Primera configuración: si el QR pide un perfil NUEVO elegible se aplica;
                    // cualquier otra cosa (ids de versiones viejas) arranca la gracia de 3 días.
                    val perfil = org.mikud.app.mdm.EnrollmentProfiles.provisioningProfileFor(nivel)
                    val ok = if (perfil == org.mikud.app.mdm.EnrollmentProfiles.PROFILE_GRACE) {
                        pm.applyMasterProfile(
                            perfil,
                            graceDurationMs = org.mikud.app.mdm.GracePeriodManager.GRACE_DURATION_MS,
                            incluirPostAlta = false
                        )
                    } else {
                        pm.applyMasterProfile(perfil, incluirPostAlta = false)
                    }
                    val pendientes = org.mikud.app.mdm.EnrollmentProfiles.pendientesDeAlta(perfil)

                    android.util.Log.i(
                        "MikudAdminReceiver",
                        "QR provisioning: profile=$nivel applied=$ok pending=${pendientes.size}"
                    )
                    android.os.Handler(android.os.Looper.getMainLooper()).post {
                        try {
                            val profileLabel =
                                org.mikud.app.mdm.EnrollmentProfiles.byId(perfil)?.label ?: nivel
                            Toast.makeText(
                                appCtx,
                                if (!ok) {
                                    appCtx.getString(org.mikud.app.R.string.provision_profile_failed_toast, profileLabel)
                                } else if (pendientes.isNotEmpty()) {
                                    appCtx.getString(org.mikud.app.R.string.provision_profile_pending_toast)
                                } else {
                                    appCtx.getString(org.mikud.app.R.string.provision_profile_done_toast, profileLabel)
                                },
                                Toast.LENGTH_LONG
                            ).show()
                        } catch (_: Exception) {}
                    }
                } catch (e: Exception) {
                    android.util.Log.e(
                        "MikudAdminReceiver",
                        "QR provisioning: applyMasterProfile failed: ${e.message}", e
                    )
                }
            }, "MikudProvisioning").apply { isDaemon = false }.start()
        } catch (e: Exception) {
            android.util.Log.e(
                "MikudAdminReceiver",
                "QR provisioning: onProfileProvisioningComplete failed: ${e.message}", e
            )
        }
    }

    companion object {
        /**
         * Clave del nivel de perfil dentro de `PROVISIONING_ADMIN_EXTRAS_BUNDLE`.
         *
         * ⚠️ Tiene que coincidir EXACTA con la que escribe el panel al armar el QR
         * (`admin-backend/public/app.js`). Una clave desalineada acá no da error en
         * ningún lado: el equipo se enrola, no encuentra el nivel, y queda sin
         * configurar — la forma exacta del bug de `no_apps_control`. Por eso
         * `tools/check_profile_sync.py` compara las dos.
         */
        const val EXTRA_NIVEL_PERFIL = "org.mikud.app.PROFILE_LEVEL"
    }
}
