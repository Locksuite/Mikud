package org.mikud.app.mdm

import android.os.UserManager
import androidx.annotation.StringRes
import org.json.JSONObject
import org.mikud.app.R
import org.mikud.app.util.AppText

/**
 * EnrollmentProfiles — PERFILES DE USO DE MIKUD.
 *
 * Dos perfiles elegibles por el usuario (con PIN) y un perfil interno de gracia:
 *
 *  · **Perfil 1 — "Sin internet"** ([PROFILE_NO_INTERNET]): ninguna app tiene internet
 *    (ni Wi-Fi ni datos). Llamadas y SMS funcionan. Se pueden instalar APK sin conexión.
 *  · **Perfil 2 — "Apps seleccionadas con internet"** ([PROFILE_SELECTED_APPS]): igual
 *    que el 1, pero Gmail, Waze y las apps que el usuario agregue (con PIN) tienen
 *    internet. Además se permite agregar una cuenta de Google y sincronizarla.
 *  · **Gracia** ([PROFILE_GRACE], no elegible): los primeros 3 días desde la primera
 *    configuración. Internet abierto (con el filtro DNS) para instalar y configurar apps.
 *    Al vencer, se aplica el perfil elegido; si no se eligió, el Perfil 1.
 *
 * **Regla fija en todos los perfiles y en la gracia:** los navegadores web quedan
 * siempre bloqueados, incluidos los escondidos dentro de apps (Custom Tabs, enlaces
 * abiertos en WebView, anuncios). Se bloquea la NAVEGACIÓN, no el renderizado: el
 * cuerpo de un mail en Gmail o el mapa de Waze siguen funcionando.
 *
 * Para agregar un perfil: sumar un [MasterProfile] a [ALL] (marcado `selectable` si el
 * usuario lo puede elegir) con su [NetworkMode]. Nada más depende de cuántos haya.
 *
 * Este archivo es puro (sin `Context`): quien aplica es
 * `PolicyManager.applyMasterProfile`, que firma el objeto y lo pasa a
 * `importPolicyPresetJson` — un solo camino de aplicación, probado en la JVM.
 * ⚠️ Las claves de abajo tienen que existir en `importPolicyPresetJson`.
 */
object EnrollmentProfiles {

    /** Perfil 1: ninguna app con internet. */
    const val PROFILE_NO_INTERNET = "sin_internet"

    /** Perfil 2: solo las apps de la lista (Gmail, Waze y las que agregue el usuario). */
    const val PROFILE_SELECTED_APPS = "apps_con_internet"

    /** Profile 3: all apps have internet through Mikud's DNS content & media filter (Store closed). */
    const val PROFILE_FILTERED_DNS = "internet_filtrado"

    /** Profile 4: filtered DNS internet + Kosher Store (Level 1). */
    const val PROFILE_KOSHER = "kosher_estricto"

    /** Profile 5: filtered DNS internet + Work Store (Levels 1–2). */
    const val PROFILE_WORK = "trabajo"

    /** Profile 6: filtered DNS internet + Complete Store (Levels 1–3: adds only WhatsApp/Mail/Messaging). */
    const val PROFILE_LITE = "lite"

    /** UI-facing alias for [PROFILE_LITE] ("Complete / מלא"). */
    const val PROFILE_COMPLETE = PROFILE_LITE

    /** Profile 7: filtered DNS internet + manually selected Custom Store apps. */
    const val PROFILE_CUSTOM_STORE = "tienda_personalizada"

    /** Período de gracia de la primera configuración. No es elegible por el usuario. */
    const val PROFILE_GRACE = "gracia"

    const val PKG_GMAIL = "com.google.android.gm"
    const val PKG_WAZE = "com.waze"

    /** Lista de internet por omisión del Perfil 2: solo Gmail y Waze. */
    val DEFAULT_INTERNET_APPS: Set<String> = linkedSetOf(PKG_GMAIL, PKG_WAZE)

    /**
     * Retired ids from older versions. `base_minima` (Level 3 — no content filters) is
     * intentionally excluded and migrates safely to Profile 1 (No Internet).
     */
    private val LEGACY_IDS: Map<String, String> = mapOf(
        "solo_llamadas" to PROFILE_NO_INTERNET,
        "base_minima" to PROFILE_NO_INTERNET,
        "completo" to PROFILE_LITE
    )

    /** Two distinct operating tracks ("maslulim"): Open Installs vs Locked Store Profiles. */
    enum class Track {
        /** Open for offline APK installs; internet is OFF or limited to explicit apps. */
        OPEN_INSTALLS,
        /** Sideloading blocked; filtered DNS internet with curated or custom Store profiles. */
        LOCKED_STORE
    }

    /** Cómo se reparte internet entre las apps. Ver `InternetAccessPolicy`. */
    enum class NetworkMode(val key: String) {
        /** Todas las apps con internet, pasando por el filtro DNS (gracia). */
        OPEN("abierto"),
        /** Ninguna app con internet. */
        NONE("ninguna"),
        /** Solo las apps de la lista del usuario (más lo técnico que necesiten). */
        ALLOWLIST("lista"),
        /** All apps pass through Mikud's DNS content, media, and whitelist filter. */
        DNS_FILTER("dns_filtrado");

        companion object {
            /** Valor desconocido o ausente = `null`. */
            fun fromKey(raw: String?): NetworkMode? = entries.firstOrNull { it.key == raw }
        }
    }

    /**
     * @param restrictions  Restricciones `DISALLOW_*` fijas (las de instalación se agregan
     *                      en [buildData] según el track y el interruptor de PIN para APK).
     * @param switches      Interruptores con las claves EXACTAS de `importPolicyPresetJson`.
     * @param network       Reparto de internet.
     * @param allowGoogleAccount Deja internet a Play services (gms/gsf) para agregar una
     *                      cuenta de Google y sincronizar.
     * @param selectable    Si el usuario lo puede elegir en el selector.
     * @param track         Operating track (Open Installs vs Locked Store).
     */
    data class MasterProfile(
        val id: String,
        @StringRes val labelRes: Int,
        @StringRes val summaryRes: Int,
        @StringRes val warningRes: Int?,
        val restrictions: Map<String, Boolean>,
        val switches: Map<String, Boolean>,
        val storeMode: String? = null,
        val iabMode: String? = null,
        val network: NetworkMode,
        val allowGoogleAccount: Boolean,
        val selectable: Boolean,
        val track: Track = Track.LOCKED_STORE
    ) {
        /** Localized texts, resolved against the current system language. */
        val label: String get() = AppText.get(labelRes)
        val summary: String get() = AppText.get(summaryRes)
        val warning: String? get() = warningRes?.let { AppText.get(it) }

        /** Restricciones en `true` que no se pueden aplicar durante el alta por QR. */
        val postAlta: Set<String> get() = restrictions.filterValues { it }.keys.intersect(POST_ALTA)

        /** True when this profile uses a full-tunnel network firewall (NONE / ALLOWLIST). */
        val blocksInternet: Boolean get() = network == NetworkMode.NONE || network == NetworkMode.ALLOWLIST
    }

    /**
     * Restricciones que impedirían terminar el alta por QR (agregar la cuenta de Google,
     * fijar el idioma). Ningún perfil actual las pone en `true`.
     */
    val POST_ALTA: Set<String> = setOf(
        UserManager.DISALLOW_MODIFY_ACCOUNTS,
        UserManager.DISALLOW_CONFIG_LOCALE
    )

    /** Piso anti-manipulación de todos los perfiles. */
    private val ANTI_TAMPER: Map<String, Boolean> = mapOf(
        UserManager.DISALLOW_FACTORY_RESET to true,
        UserManager.DISALLOW_SAFE_BOOT to true,
        UserManager.DISALLOW_DEBUGGING_FEATURES to true,
        // Mikud está protegido como Device Owner; el usuario puede desinstalar apps normales.
        UserManager.DISALLOW_UNINSTALL_APPS to false,
        UserManager.DISALLOW_USER_SWITCH to true,
        UserManager.DISALLOW_CONFIG_VPN to true,
        UserManager.DISALLOW_CONFIG_PRIVATE_DNS to true,
        // La zona Wi-Fi / anclaje la reenvía el sistema SIN pasar por la VPN: una laptop
        // conectada al celular tendría internet completo. Bloqueada siempre.
        UserManager.DISALLOW_CONFIG_TETHERING to true,
        PolicySpec.RESTRICTION_ADD_CLONE_PROFILE to true,
        PolicySpec.RESTRICTION_ADD_PRIVATE_SPACE to true,
        UserManager.DISALLOW_SET_WALLPAPER to false,
        UserManager.DISALLOW_CONFIG_LOCALE to false,
        // El Perfil 2 necesita poder agregar la cuenta de Google desde Ajustes > Cuentas.
        UserManager.DISALLOW_MODIFY_ACCOUNTS to false,
        UserManager.DISALLOW_APPS_CONTROL to false,
        UserManager.DISALLOW_MOUNT_PHYSICAL_MEDIA to false
    )

    /** Restricciones de instalación que controla el interruptor "PIN para instalar APK". */
    val INSTALL_RESTRICTIONS: List<String> = listOf(
        UserManager.DISALLOW_INSTALL_APPS,
        UserManager.DISALLOW_INSTALL_UNKNOWN_SOURCES
    )

    /**
     * Interruptores comunes. Incluye la REGLA FIJA de navegadores: `browsersSuspended` +
     * bloqueo inteligente de WebView/IAB encendido sin simulación (modo estricto).
     * `systemWebViewSuspended` queda en `false` a propósito: suspender el proveedor de
     * WebView rompería el RENDERIZADO (el cuerpo de los mails de Gmail).
     */
    private val COMMON_SWITCHES: Map<String, Boolean> = mapOf(
        "browsersSuspended" to true,
        "systemWebViewSuspended" to false,
        "iabFinderEnabled" to true,
        "iabFinderSimulation" to false,
        "playStoreAppBlocked" to true,
        "playStoreAccessibilityBlocked" to true,
        "playStoreOpenNoImages" to false,
        "adBlockingEnabled" to true,
        "gifsBlocked" to true,
        "whatsappBlockStatus" to true,
        "whatsappBlockChannels" to true,
        "blockPopularRestricted" to true,
        "googleAccountWebBlocked" to true,
        "captivePortalGuard" to true,
        "captivePortalCoverImages" to true,
        "contactPhotoPickerBlocked" to true,
        "geminiMessagesBlocked" to true,
        "blockAssistant" to true,
        "hideSuspendedApps" to true,
        "accessibilityProtection" to true,
        "accBounceSettings" to true,
        "accNag" to true,
        "bootGateEnabled" to true,
        "bootGateWaitAccessibility" to true,
        "accSuspendAll" to true,
        "kioskLockTask" to false,
        // El corte de internet NO usa el proxy global (rompería a las apps permitidas):
        // lo hace la VPN según `networkMode`. Ver InternetAccessPolicy.
        "internetBlocked" to false,
        "cameraDisabled" to false,
        "screenCaptureBlocked" to false,
        "statusBarDisabled" to false,
        "persistentNotificationsEnabled" to false,
        "keyguardDisabled" to false
    )

    /**
     * En los perfiles que cortan internet, Play services sale sin filtro DNS (Perfil 2)
     * y aloja "Gestionar tu cuenta de Google" con el historial adentro: el modo ESTRICTO
     * rebota esa pantalla entera por Accesibilidad. El alta de cuenta (MinuteMaid,
     * signin, authzen = verificación en 2 pasos) queda exceptuada. Ver GoogleAccountWebPolicy.
     */
    private val OFFLINE_SWITCHES: Map<String, Boolean> = COMMON_SWITCHES + mapOf(
        "googleAccountBlockStrict" to true
    )

    /** En la gracia todo pasa por el filtro DNS: alcanza con el modo normal. */
    private val GRACE_SWITCHES: Map<String, Boolean> = COMMON_SWITCHES + mapOf(
        "googleAccountBlockStrict" to false
    )

    /** Filtered DNS + Store profiles: enable upgraded Maps photo blocking and Chrome hardening. */
    private val FILTERED_SWITCHES: Map<String, Boolean> = GRACE_SWITCHES + mapOf(
        "mapsBlockMedia" to true,
        "chromePolicyEnabled" to true
    )

    private val NO_INTERNET = MasterProfile(
        id = PROFILE_NO_INTERNET,
        labelRes = R.string.profile_1_label,
        summaryRes = R.string.profile_1_summary,
        warningRes = R.string.profile_1_warning,
        restrictions = ANTI_TAMPER,
        switches = OFFLINE_SWITCHES,
        storeMode = PlayStoreCatalog.MODE_CLOSED,
        iabMode = EmbeddedBrowserDetector.MODE_STRICT,
        network = NetworkMode.NONE,
        allowGoogleAccount = false,
        selectable = true,
        track = Track.OPEN_INSTALLS
    )

    private val SELECTED_APPS = MasterProfile(
        id = PROFILE_SELECTED_APPS,
        labelRes = R.string.profile_2_label,
        summaryRes = R.string.profile_2_summary,
        warningRes = R.string.profile_2_warning,
        restrictions = ANTI_TAMPER,
        switches = OFFLINE_SWITCHES,
        storeMode = PlayStoreCatalog.MODE_CLOSED,
        iabMode = EmbeddedBrowserDetector.MODE_STRICT,
        network = NetworkMode.ALLOWLIST,
        allowGoogleAccount = true,
        selectable = true,
        track = Track.OPEN_INSTALLS
    )

    private val KOSHER = MasterProfile(
        id = PROFILE_KOSHER,
        labelRes = R.string.profile_kosher_label,
        summaryRes = R.string.profile_kosher_summary,
        warningRes = null,
        restrictions = ANTI_TAMPER,
        switches = FILTERED_SWITCHES,
        storeMode = PlayStoreCatalog.MODE_KOSHER,
        iabMode = EmbeddedBrowserDetector.MODE_STANDARD,
        network = NetworkMode.DNS_FILTER,
        allowGoogleAccount = true,
        selectable = true,
        track = Track.LOCKED_STORE
    )

    private val WORK = MasterProfile(
        id = PROFILE_WORK,
        labelRes = R.string.profile_work_label,
        summaryRes = R.string.profile_work_summary,
        warningRes = null,
        restrictions = ANTI_TAMPER,
        switches = FILTERED_SWITCHES,
        storeMode = PlayStoreCatalog.MODE_WORK,
        iabMode = EmbeddedBrowserDetector.MODE_STANDARD,
        network = NetworkMode.DNS_FILTER,
        allowGoogleAccount = true,
        selectable = true,
        track = Track.LOCKED_STORE
    )

    private val LITE = MasterProfile(
        id = PROFILE_LITE,
        labelRes = R.string.profile_lite_label,
        summaryRes = R.string.profile_lite_summary,
        warningRes = null,
        restrictions = ANTI_TAMPER,
        switches = FILTERED_SWITCHES,
        storeMode = PlayStoreCatalog.MODE_LITE,
        iabMode = EmbeddedBrowserDetector.MODE_STANDARD,
        network = NetworkMode.DNS_FILTER,
        allowGoogleAccount = true,
        selectable = true,
        track = Track.LOCKED_STORE
    )

    private val CUSTOM_STORE = MasterProfile(
        id = PROFILE_CUSTOM_STORE,
        labelRes = R.string.profile_custom_store_label,
        summaryRes = R.string.profile_custom_store_summary,
        warningRes = null,
        restrictions = ANTI_TAMPER,
        switches = FILTERED_SWITCHES,
        storeMode = PlayStoreCatalog.MODE_CUSTOM,
        iabMode = EmbeddedBrowserDetector.MODE_STANDARD,
        network = NetworkMode.DNS_FILTER,
        allowGoogleAccount = true,
        selectable = true,
        track = Track.LOCKED_STORE
    )

    private val FILTERED_DNS = MasterProfile(
        id = PROFILE_FILTERED_DNS,
        labelRes = R.string.profile_3_label,
        summaryRes = R.string.profile_3_summary,
        warningRes = R.string.profile_3_warning,
        restrictions = ANTI_TAMPER,
        switches = FILTERED_SWITCHES,
        storeMode = PlayStoreCatalog.MODE_CLOSED,
        iabMode = EmbeddedBrowserDetector.MODE_STRICT,
        network = NetworkMode.DNS_FILTER,
        allowGoogleAccount = true,
        selectable = true,
        track = Track.LOCKED_STORE
    )

    private val GRACE = MasterProfile(
        id = PROFILE_GRACE,
        labelRes = R.string.profile_grace_label,
        summaryRes = R.string.profile_grace_summary,
        warningRes = null,
        restrictions = ANTI_TAMPER,
        switches = FILTERED_SWITCHES,
        storeMode = PlayStoreCatalog.MODE_LITE,
        iabMode = EmbeddedBrowserDetector.MODE_STRICT,
        network = NetworkMode.OPEN,
        allowGoogleAccount = true,
        selectable = false,
        track = Track.OPEN_INSTALLS
    )

    /** All profiles ordered by Track: Open Installs -> Locked Store Profiles -> Grace. */
    val ALL: List<MasterProfile> = listOf(
        NO_INTERNET,
        SELECTED_APPS,
        KOSHER,
        WORK,
        LITE,
        CUSTOM_STORE,
        FILTERED_DNS,
        GRACE
    )

    /** Profiles selectable by the user (with PIN). */
    val SELECTABLE: List<MasterProfile> = ALL.filter { it.selectable }

    /** Track 1 selectable profiles (Open Installs). */
    val OPEN_INSTALL_PROFILES: List<MasterProfile> = SELECTABLE.filter { it.track == Track.OPEN_INSTALLS }

    /** Track 2 selectable profiles (Locked Installs + Store Profiles). */
    val LOCKED_STORE_PROFILES: List<MasterProfile> = SELECTABLE.filter { it.track == Track.LOCKED_STORE }

    /** Normaliza un id guardado o recibido: los ids viejos se migran ([LEGACY_IDS]). */
    fun canonicalId(id: String?): String? {
        if (id.isNullOrBlank()) return null
        return LEGACY_IDS[id] ?: id
    }

    fun byId(id: String?): MasterProfile? {
        val canonical = canonicalId(id) ?: return null
        return ALL.firstOrNull { it.id == canonical }
    }

    fun isSelectable(id: String?): Boolean = !id.isNullOrBlank() && SELECTABLE.any { it.id == id }

    /**
     * Perfil que aplica el alta por QR: el que pida el QR si es uno elegible;
     * `completo` se normaliza a `lite`; `base_minima`, `gracia`, ausente o desconocido arrancan gracia.
     */
    fun provisioningProfileFor(requested: String?): String {
        val normalized = if (requested == "completo") PROFILE_LITE else requested
        return if (!normalized.isNullOrBlank() && SELECTABLE.any { it.id == normalized }) normalized
        else PROFILE_GRACE
    }

    /**
     * Default value of "Require PIN for offline APK installs" on Track 1 (Open Installs): **NO**.
     * Track 2 (Locked Store) always blocks external APK installs regardless of this switch.
     */
    const val DEFAULT_OFFLINE_INSTALL_REQUIRES_PIN = false

    /**
     * Are Android install restrictions (`DISALLOW_INSTALL_APPS` / `DISALLOW_INSTALL_UNKNOWN_SOURCES`) blocked?
     *  - Grace: never (setup window).
     *  - Track 2 (`LOCKED_STORE`): ALWAYS blocked (installs happen only via Mikud Store).
     *  - Track 1 (`OPEN_INSTALLS`): follows the user's optional PIN toggle.
     */
    fun installRestrictionsBlocked(profile: MasterProfile, offlineInstallRequiresPin: Boolean): Boolean = when {
        profile.id == PROFILE_GRACE -> false
        profile.track == Track.LOCKED_STORE -> true
        else -> offlineInstallRequiresPin
    }

    /**
     * Builds the `data` JSON payload for `importPolicyPresetJson`. Pure function.
     */
    @JvmOverloads
    fun buildData(
        profileId: String?,
        incluirPostAlta: Boolean = true,
        offlineInstallRequiresPin: Boolean = DEFAULT_OFFLINE_INSTALL_REQUIRES_PIN
    ): JSONObject? {
        val profile = byId(profileId) ?: return null
        val data = JSONObject()

        val restrictionsObj = JSONObject()
        for ((key, value) in profile.restrictions) {
            if (!incluirPostAlta && value && key in POST_ALTA) continue
            restrictionsObj.put(key, value)
        }
        val installBlocked = installRestrictionsBlocked(profile, offlineInstallRequiresPin)
        for (key in INSTALL_RESTRICTIONS) restrictionsObj.put(key, installBlocked)
        data.put("restrictions", restrictionsObj)

        for ((key, value) in profile.switches) data.put(key, value)
        profile.storeMode?.let { data.put("playStoreMode", it) }
        if (profile.id != PROFILE_CUSTOM_STORE && profile.id != PROFILE_GRACE) {
            data.put("clearStoreOverrides", true)
        }
        profile.iabMode?.let { data.put("iabFinderMode", it) }
        data.put("networkMode", profile.network.key)
        data.put("googleAccountInternet", profile.allowGoogleAccount)
        return data
    }

    fun pendientesDeAlta(profileId: String?): Set<String> =
        byId(profileId)?.postAlta ?: emptySet()

    fun presetNameFor(profileId: String?): String =
        byId(profileId)?.label ?: AppText.get(R.string.profile_default_name)
}
