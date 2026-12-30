package org.mikud.app.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.util.Log
import android.widget.Toast

class PackageInstallStatusReceiver : BroadcastReceiver() {

    companion object {
        /**
         * El paquete que se está instalando, puesto en el PendingIntent por quien abre la
         * sesión de PackageInstaller. `EXTRA_PACKAGE_NAME` no viene siempre en las fallas.
         */
        const val EXTRA_LS_PACKAGE = "org.mikud.app.extra.INSTALL_PACKAGE"
        const val EXTRA_SILENT = "org.mikud.app.extra.INSTALL_SILENT"
        const val EXTRA_AA_STUB = "org.mikud.app.extra.AA_STUB"
        const val EXTRA_SELF_UPDATE = "org.mikud.app.extra.SELF_UPDATE"
    }

    override fun onReceive(context: Context, intent: Intent) {
        // : onReceive corre en el hilo principal; una excepción acá mataba el proceso.
        org.mikud.app.util.Safe.guard("PackageInstallStatusReceiver.onReceive") {
            val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
            val message = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)
            val packageName = intent.getStringExtra(PackageInstaller.EXTRA_PACKAGE_NAME)
                ?: intent.getStringExtra(EXTRA_LS_PACKAGE)
            val silent = intent.getBooleanExtra(EXTRA_SILENT, false)
            val isAaStub = intent.getBooleanExtra(EXTRA_AA_STUB, false)
            val isSelfUpdate = intent.getBooleanExtra(EXTRA_SELF_UPDATE, false)

            if (isAaStub) {
                org.mikud.app.mdm.AndroidAutoStubInstaller.onStubInstallResult(context, packageName, status, message)
                return
            }

            if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
                val confirmIntent = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_INTENT)
                }
                if (confirmIntent != null) {
                    confirmIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    try {
                        context.startActivity(confirmIntent)
                        if (isSelfUpdate) {
                            org.mikud.app.diag.DiagLog.i("update", "Launched confirmation prompt for self-update")
                        }
                    } catch (e: Exception) {
                        Log.w("PackageInstallStatus", "Failed to start pending install action: ${e.message}")
                    }
                }
                return
            }

            // Restaurar restricciones de instalación del MDM tras completar o fallar el proceso
            // (solo si no hay un flujo de Play Store en curso, para no cortarle permisos a mitad)
            try {
                if (!org.mikud.app.util.UpdateFlowManager.isRunning(context)) {
                    val policyManager = org.mikud.app.mdm.PolicyManager(context)
                    policyManager.restoreInstallRestrictions()
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }

            // Cancelar alarma de timeout de seguridad
            try {
                val safetyIntent = Intent(context, PackageReceiver::class.java).apply {
                    action = "INSTALL_SAFETY_TIMEOUT"
                }
                val flags = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                    android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE
                } else {
                    android.app.PendingIntent.FLAG_UPDATE_CURRENT
                }
                val pendingIntent = android.app.PendingIntent.getBroadcast(context, 9922, safetyIntent, flags)
                val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as android.app.AlarmManager
                alarmManager.cancel(pendingIntent)
            } catch (e: Exception) {
                e.printStackTrace()
            }




            if (!isAaStub && !isSelfUpdate) {
                try {
                    org.mikud.app.store.PublicStoreInstallManager.onInstallSessionResult(
                        context = context,
                        packageName = packageName,
                        status = status,
                        message = message
                    )
                } catch (_: Throwable) {}
            }

            if (status == PackageInstaller.STATUS_SUCCESS) {
                Log.i("PackageInstallStatus", "Install succeeded for $packageName")
                org.mikud.app.diag.DiagLog.i(
                    "store",
                    "System confirmed install of ${packageName ?: "?"}"
                )
                if (!silent) {
                    Toast.makeText(context, context.getString(org.mikud.app.R.string.toast_install_ok), Toast.LENGTH_LONG).show()
                }
            } else {
                Log.e("PackageInstallStatus", "Error al instalar $packageName: $message (status=$status)")
                org.mikud.app.diag.DiagLog.w(
                    "store",
                    "System rejected install of ${packageName ?: "?"} (status=$status): ${message ?: "no detail"}"
                )
                if (!silent) {
                    val detail = message ?: context.getString(org.mikud.app.R.string.toast_install_failed_default)
                    Toast.makeText(context, context.getString(org.mikud.app.R.string.toast_install_failed, detail), Toast.LENGTH_LONG).show()
                }
            }
        }
    }
}
