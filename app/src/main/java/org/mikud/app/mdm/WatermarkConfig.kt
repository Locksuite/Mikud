package org.mikud.app.mdm

import android.app.admin.DevicePolicyManager
import android.content.Context
import org.mikud.app.MikudApplication
import org.mikud.app.util.PrefsHelper

/**
 * Configuración de la marca de agua ("סימן מים") y sus reglas.
 *
 * Reglas del logo (definidas con el usuario):
 *  1. Solo se puede **activar** si la protección está activa ([isProtectionActive]).
 *  2. Muestra qué **perfil** está puesto ([getProfileLabel]).
 *  3. Si la protección se **apaga**, el servicio pinta un aviso en vez del sello
 *     (lo decide el servicio comparando [isEnabled] con [isProtectionActive]).
 *  4. Solo el administrador con PIN la cambia: por eso la UI vive en el panel
 *     (Dashboard), ya protegido por PIN. Esta clase solo lee/escribe las prefs MDM.
 */
object WatermarkConfig {

    const val KEY_ENABLED = "watermark_enabled"
    const val KEY_STYLE = "watermark_style"
    const val KEY_OPACITY = "watermark_opacity"   // 0..100
    const val KEY_POSITION = "watermark_position"
    const val KEY_SIZE = "watermark_size"

    const val DEFAULT_OPACITY = 70
    const val MIN_OPACITY = 15

    /** Las tres formas visuales configurables. */
    enum class Style {
        CIRCLE,  // sello circular "מוגן" (el clásico)
        LABEL,   // etiqueta de texto "מוגן · <perfil>"
        LOGO;    // insignia con el ícono de la app + "מוגן"

        companion object {
            fun from(raw: String?): Style = entries.firstOrNull { it.name == raw } ?: CIRCLE
        }
    }

    /** Las cuatro esquinas. START/END respetan RTL (START = derecha en hebreo). */
    enum class Position {
        TOP_START, TOP_END, BOTTOM_START, BOTTOM_END;

        companion object {
            fun from(raw: String?): Position = entries.firstOrNull { it.name == raw } ?: BOTTOM_END
        }
    }

    /** Escalas de tamaño del sello. */
    enum class Size(val scale: Float, val id: String) {
        SMALL(0.80f, "small"),
        MEDIUM(1.0f, "medium"),
        LARGE(1.30f, "large");

        companion object {
            fun fromId(raw: String?): Size {
                if (raw.isNullOrBlank()) return MEDIUM
                val normalized = raw.trim()
                return entries.firstOrNull {
                    it.id.equals(normalized, ignoreCase = true) ||
                        it.name.equals(normalized, ignoreCase = true)
                } ?: MEDIUM
            }
        }
    }

    /** Motivos de la evaluación pura de elegibilidad kosher del sello. */
    enum class Reason {
        OK,
        NOT_DEVICE_OWNER,
        SUSPENDED,
        BROWSERS_NOT_SUSPENDED,
        TEMP_INSTALL_ACTIVE,
        INSTALL_NOT_BLOCKED,
        UNKNOWN_SOURCES_NOT_BLOCKED
    }

    data class Eligibility(val allowed: Boolean, val reason: Reason)

    /**
     * Pure JVM kosher eligibility gate for the watermark seal.
     *
     * Rule: `isDeviceOwner && !suspended && browsersSuspended && !tempInstallActive &&
     * (networkMode == NONE || (installAppsBlocked && unknownSourcesBlocked))`.
     */
    fun evaluateEligibility(
        isDeviceOwner: Boolean,
        suspended: Boolean,
        browsersSuspended: Boolean,
        tempInstallActive: Boolean,
        networkMode: EnrollmentProfiles.NetworkMode,
        installAppsBlocked: Boolean,
        unknownSourcesBlocked: Boolean
    ): Eligibility = when {
        !isDeviceOwner -> Eligibility(false, Reason.NOT_DEVICE_OWNER)
        suspended -> Eligibility(false, Reason.SUSPENDED)
        !browsersSuspended -> Eligibility(false, Reason.BROWSERS_NOT_SUSPENDED)
        tempInstallActive -> Eligibility(false, Reason.TEMP_INSTALL_ACTIVE)
        networkMode != EnrollmentProfiles.NetworkMode.NONE && !installAppsBlocked ->
            Eligibility(false, Reason.INSTALL_NOT_BLOCKED)
        networkMode != EnrollmentProfiles.NetworkMode.NONE && !unknownSourcesBlocked ->
            Eligibility(false, Reason.UNKNOWN_SOURCES_NOT_BLOCKED)
        else -> Eligibility(true, Reason.OK)
    }

    private fun prefs(context: Context) = PrefsHelper.getMdmPrefs(context)

    fun isEnabled(context: Context): Boolean = try {
        MikudApplication.isStorageUnlocked(context) && prefs(context).getBoolean(KEY_ENABLED, false)
    } catch (_: Throwable) {
        false
    }

    fun setEnabled(context: Context, value: Boolean) {
        try { prefs(context).edit().putBoolean(KEY_ENABLED, value).apply() } catch (_: Throwable) {}
    }

    fun getStyle(context: Context): Style =
        Style.from(try { prefs(context).getString(KEY_STYLE, null) } catch (_: Throwable) { null })

    fun setStyle(context: Context, style: Style) {
        try { prefs(context).edit().putString(KEY_STYLE, style.name).apply() } catch (_: Throwable) {}
    }

    fun getPosition(context: Context): Position =
        Position.from(try { prefs(context).getString(KEY_POSITION, null) } catch (_: Throwable) { null })

    fun setPosition(context: Context, position: Position) {
        try { prefs(context).edit().putString(KEY_POSITION, position.name).apply() } catch (_: Throwable) {}
    }

    fun getSize(context: Context): Size =
        Size.fromId(try { prefs(context).getString(KEY_SIZE, null) } catch (_: Throwable) { null })

    fun setSize(context: Context, size: Size) {
        try { prefs(context).edit().putString(KEY_SIZE, size.id).apply() } catch (_: Throwable) {}
    }

    fun getOpacity(context: Context): Int = try {
        prefs(context).getInt(KEY_OPACITY, DEFAULT_OPACITY).coerceIn(MIN_OPACITY, 100)
    } catch (_: Throwable) {
        DEFAULT_OPACITY
    }

    fun setOpacity(context: Context, pct: Int) {
        try { prefs(context).edit().putInt(KEY_OPACITY, pct.coerceIn(MIN_OPACITY, 100)).apply() } catch (_: Throwable) {}
    }

    /** Evaluates current device state against the kosher watermark eligibility rule. */
    fun checkEligibility(context: Context): Eligibility = try {
        val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
        val p = prefs(context)
        val pm = PolicyManager(context)
        evaluateEligibility(
            isDeviceOwner = dpm.isDeviceOwnerApp(context.packageName),
            suspended = p.getBoolean("mikud_suspended", false),
            browsersSuspended = pm.areBrowsersSuspended(),
            tempInstallActive = TempInstallWindowManager.isActive(context),
            networkMode = pm.getNetworkMode(),
            installAppsBlocked = pm.isInstallAppsBlocked(),
            unknownSourcesBlocked = pm.isRestrictionEnabled(android.os.UserManager.DISALLOW_INSTALL_UNKNOWN_SOURCES)
        )
    } catch (_: Throwable) {
        Eligibility(false, Reason.NOT_DEVICE_OWNER)
    }

    /**
     * Protección activa = el equipo cumple la compuerta de elegibilidad kosher ([checkEligibility]).
     * Regla 1 (gating del interruptor) y regla 3 (aviso rojo si se apaga o deja de cumplir).
     */
    fun isProtectionActive(context: Context): Boolean = checkEligibility(context).allowed

    /** Nombre mostrable del perfil activo (regla 2). Vacío si no se puede resolver. */
    fun getProfileLabel(context: Context): String = try {
        val id = PolicyManager(context).getAppliedMasterProfileId()
        EnrollmentProfiles.byId(id)?.label ?: ""
    } catch (_: Throwable) {
        ""
    }
}
