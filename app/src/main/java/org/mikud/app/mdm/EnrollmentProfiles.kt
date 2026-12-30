package org.mikud.app.mdm

import android.os.UserManager
import androidx.annotation.StringRes
import org.json.JSONArray
import org.json.JSONObject
import org.mikud.app.R
import org.mikud.app.util.AppText

/**
 * EnrollmentProfiles — MASTER PROFILES FOR MIKUD.
 *
 * Track 1 ([Track.OPEN_INSTALLS]): Offline APK installs allowed; internet is off or allowlisted.
 *  - [PROFILE_NO_INTERNET]: No app has internet. Calls and SMS work.
 *  - [PROFILE_SELECTED_APPS]: Only Gmail, Waze, and PIN-added apps have internet.
 *
 * Track 2 ([Track.LOCKED_STORE]): Sideloading blocked; filtered DNS internet with lean modular
 * Store bundles:
 *  - [PROFILE_KOSHER]: Kosher bundle (10 apps).
 *  - [PROFILE_KOSHER_NIVUT]: Kosher + Nivut (19 apps).
 *  - [PROFILE_KOSHER_MUSIC]: Kosher + Music (13 apps).
 *  - [PROFILE_KOSHER_NIVUT_MUSIC]: Kosher + Nivut + Music (22 apps).
 *  - [PROFILE_COMPLETE_NO_WA]: Kosher + Nivut + Music + Complete (28 apps, no WhatsApp).
 *  - [PROFILE_COMPLETE]: Kosher + Nivut + Music + Complete + WhatsApp (29 apps).
 *  - [PROFILE_CUSTOM_STORE]: Manually curated Store selection.
 *  - [PROFILE_FILTERED_DNS]: Filtered DNS internet with Store closed.
 *
 * Non-selectable setup window:
 *  - [PROFILE_GRACE]: 3-day initial setup window.
 *
 * Strict kosher defaults across profiles:
 *  - `chromePolicyEnabled = false`, `chromeWhitelistOnly = false`
 *  - `browsersSuspended = true`, `kioskLockTask = false`
 *  - HaGeZi master + all 5 categories (incl. NSFW) ON by default
 *  - ALL specific app blocks ON by default (Maps, Spotify, SHEIN, AliExpress, Cookidoo,
 *    MyHeritage, Gemini Messages, Contact Photo Picker, Gboard GIFs, Assistant, Google Account Web,
 *    per-app internet block for InShot/Pulsar/Subway Surfers, Canva suspended)
 *  - WhatsApp exception: ONLY Status and Channels ON; the other 4 WhatsApp blocks default to `false`
 */
object EnrollmentProfiles {

    // ── Track 1: Open Installs ──────────────────────────────────────────────

    /** Profile 1: no app has internet. */
    const val PROFILE_NO_INTERNET = "sin_internet"

    /** Profile 2: only allowlisted apps (Gmail, Waze, PIN-added apps) have internet. */
    const val PROFILE_SELECTED_APPS = "apps_con_internet"

    // ── Track 2: Locked Store Profiles ──────────────────────────────────────

    /** Filtered DNS internet with Store closed. */
    const val PROFILE_FILTERED_DNS = "internet_filtrado"

    /** Kosher bundle only (10 apps). */
    const val PROFILE_KOSHER = "kosher_estricto"

    /** Kosher + Nivut bundles (19 apps). */
    const val PROFILE_KOSHER_NIVUT = "kosher_nivut"

    /** Kosher + Music bundles (13 apps). */
    const val PROFILE_KOSHER_MUSIC = "kosher_musica"

    /** Kosher + Nivut + Music bundles (22 apps). */
    const val PROFILE_KOSHER_NIVUT_MUSIC = "kosher_nivut_musica"

    /** Complete bundle without WhatsApp (28 apps). */
    const val PROFILE_COMPLETE_NO_WA = "completo_sin_wa"

    /** Complete bundle WITH WhatsApp (29 apps). */
    const val PROFILE_COMPLETE = "completo"

    /** Manually selected Custom Store apps. */
    const val PROFILE_CUSTOM_STORE = "tienda_personalizada"

    /** Backward-compatible constant aliases for callers pending Wave 2 migration. */
    const val PROFILE_WORK = PROFILE_KOSHER_NIVUT_MUSIC
    const val PROFILE_LITE = PROFILE_COMPLETE

    /** Initial 3-day grace window (not user-selectable). */
    const val PROFILE_GRACE = "gracia"

    const val PKG_GMAIL = "com.google.android.gm"
    const val PKG_WAZE = "com.waze"
    const val PKG_CANVA = "com.canva.editor"

    /** Default allowlist for Profile 2: only Gmail and Waze. */
    val DEFAULT_INTERNET_APPS: Set<String> = linkedSetOf(PKG_GMAIL, PKG_WAZE)

    /** Default HaGeZi categories (all 5 ON, including NSFW). */
    val DEFAULT_HAGEZI_CATEGORIES: Map<String, Boolean> = linkedMapOf(
        "nsfw" to true,
        "gambling" to true,
        "doh-vpn-proxy-bypass" to true,
        "fake" to true,
        "pro.mini" to true
    )

    /** Default per-app internet blocks (Pulsar free/pro, Subway Surfers, InShot). */
    val DEFAULT_PER_APP_INTERNET_BLOCKED: List<String> = listOf(
        PerAppInternetBlockPolicy.PULSAR_FREE,
        PerAppInternetBlockPolicy.PULSAR_PRO,
        PerAppInternetBlockPolicy.SUBWAY_SURFERS,
        PerAppInternetBlockPolicy.INSHOT
    )

    /** Default suspended app packages (Canva). */
    val DEFAULT_SUSPENDED_PACKAGES: List<String> = listOf(PKG_CANVA)

    /** Retired / legacy profile IDs migrated safely to current canonical IDs. */
    private val LEGACY_IDS: Map<String, String> = mapOf(
        "solo_llamadas" to PROFILE_NO_INTERNET,
        "base_minima" to PROFILE_NO_INTERNET,
        "trabajo" to PROFILE_KOSHER_NIVUT_MUSIC,
        "lite" to PROFILE_COMPLETE,
        "kosher_music" to PROFILE_KOSHER_MUSIC,
        "kosher_nivut_music" to PROFILE_KOSHER_NIVUT_MUSIC,
        "complete_no_wa" to PROFILE_COMPLETE_NO_WA,
        "dns_filtrado" to PROFILE_FILTERED_DNS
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
     * @param restrictions       Restricciones `DISALLOW_*` fijas (las de instalación se agregan
     *                           en [buildData] según el track y el interruptor de PIN para APK).
     * @param switches           Interruptores con las claves EXACTAS de `importPolicyPresetJson`.
     * @param network            Reparto de internet.
     * @param allowGoogleAccount Deja internet a Play services (gms/gsf) para agregar una
     *                           cuenta de Google y sincronizar.
     * @param selectable         Si el usuario lo puede elegir en el selector.
     * @param track              Operating track (Open Installs vs Locked Store).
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
        val track: Track = Track.LOCKED_STORE,
        val hageziAutoUpdate: Boolean = true,
        val hageziCategories: Map<String, Boolean> = DEFAULT_HAGEZI_CATEGORIES,
        val perAppInternetBlocked: List<String> = DEFAULT_PER_APP_INTERNET_BLOCKED,
        val suspendedPackages: List<String> = DEFAULT_SUSPENDED_PACKAGES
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
        UserManager.DISALLOW_UNINSTALL_APPS to false,
        UserManager.DISALLOW_USER_SWITCH to true,
        UserManager.DISALLOW_CONFIG_VPN to true,
        UserManager.DISALLOW_CONFIG_PRIVATE_DNS to true,
        UserManager.DISALLOW_CONFIG_TETHERING to true,
        PolicySpec.RESTRICTION_ADD_CLONE_PROFILE to true,
        PolicySpec.RESTRICTION_ADD_PRIVATE_SPACE to true,
        UserManager.DISALLOW_SET_WALLPAPER to false,
        UserManager.DISALLOW_CONFIG_LOCALE to false,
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
     * Common strict kosher switches across all profiles.
     * Note:
     *  - `chromePolicyEnabled = false`, `chromeWhitelistOnly = false`, `browsersSuspended = true`
     *  - `kioskLockTask = false`
     *  - All specific app blocks ON
     *  - WhatsApp ONLY Status + Channels ON; remaining 4 WhatsApp blocks OFF
     */
    private val COMMON_SWITCHES: Map<String, Boolean> = mapOf(
        "browsersSuspended" to true,
        "systemWebViewSuspended" to false,
        "chromePolicyEnabled" to false,
        "chromeWhitelistOnly" to false,
        "iabFinderEnabled" to true,
        "iabFinderSimulation" to false,
        "playStoreAppBlocked" to true,
        "playStoreAccessibilityBlocked" to true,
        "playStoreOpenNoImages" to false,
        "adBlockingEnabled" to true,
        "gifsBlocked" to true,
        // WhatsApp: ONLY Status & Channels ON by default
        "whatsappBlockStatus" to true,
        "whatsappBlockChannels" to true,
        "whatsappBlockMedia" to false,
        "whatsappBlockGroupLinks" to false,
        "whatsappBlockVideoGif" to false,
        "whatsappBlockExternalVideoIntents" to false,
        // All other specific app blocks ON by default
        "mapsBlockMedia" to true,
        "spotifyBlockMedia" to true,
        "sheinImagesBlocked" to true,
        "aliExpressImagesBlocked" to true,
        "cookidooImagesBlocked" to true,
        "myHeritageImagesBlocked" to true,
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
        "internetBlocked" to false,
        "cameraDisabled" to false,
        "screenCaptureBlocked" to false,
        "statusBarDisabled" to false,
        "persistentNotificationsEnabled" to false,
        "keyguardDisabled" to false
    )

    private val OFFLINE_SWITCHES: Map<String, Boolean> = COMMON_SWITCHES + mapOf(
        "googleAccountBlockStrict" to true
    )

    private val GRACE_SWITCHES: Map<String, Boolean> = COMMON_SWITCHES + mapOf(
        "googleAccountBlockStrict" to false
    )

    private val FILTERED_SWITCHES: Map<String, Boolean> = GRACE_SWITCHES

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

    private val KOSHER_NIVUT = MasterProfile(
        id = PROFILE_KOSHER_NIVUT,
        labelRes = R.string.profile_kosher_nivut_label,
        summaryRes = R.string.profile_kosher_nivut_summary,
        warningRes = null,
        restrictions = ANTI_TAMPER,
        switches = FILTERED_SWITCHES,
        storeMode = PlayStoreCatalog.MODE_KOSHER_NIVUT,
        iabMode = EmbeddedBrowserDetector.MODE_STANDARD,
        network = NetworkMode.DNS_FILTER,
        allowGoogleAccount = true,
        selectable = true,
        track = Track.LOCKED_STORE
    )

    private val KOSHER_MUSIC = MasterProfile(
        id = PROFILE_KOSHER_MUSIC,
        labelRes = R.string.profile_kosher_music_label,
        summaryRes = R.string.profile_kosher_music_summary,
        warningRes = null,
        restrictions = ANTI_TAMPER,
        switches = FILTERED_SWITCHES,
        storeMode = PlayStoreCatalog.MODE_KOSHER_MUSIC,
        iabMode = EmbeddedBrowserDetector.MODE_STANDARD,
        network = NetworkMode.DNS_FILTER,
        allowGoogleAccount = true,
        selectable = true,
        track = Track.LOCKED_STORE
    )

    private val KOSHER_NIVUT_MUSIC = MasterProfile(
        id = PROFILE_KOSHER_NIVUT_MUSIC,
        labelRes = R.string.profile_kosher_nivut_music_label,
        summaryRes = R.string.profile_kosher_nivut_music_summary,
        warningRes = null,
        restrictions = ANTI_TAMPER,
        switches = FILTERED_SWITCHES,
        storeMode = PlayStoreCatalog.MODE_KOSHER_NIVUT_MUSIC,
        iabMode = EmbeddedBrowserDetector.MODE_STANDARD,
        network = NetworkMode.DNS_FILTER,
        allowGoogleAccount = true,
        selectable = true,
        track = Track.LOCKED_STORE
    )

    private val COMPLETE_NO_WA = MasterProfile(
        id = PROFILE_COMPLETE_NO_WA,
        labelRes = R.string.profile_complete_no_wa_label,
        summaryRes = R.string.profile_complete_no_wa_summary,
        warningRes = null,
        restrictions = ANTI_TAMPER,
        switches = FILTERED_SWITCHES,
        storeMode = PlayStoreCatalog.MODE_COMPLETE_NO_WA,
        iabMode = EmbeddedBrowserDetector.MODE_STANDARD,
        network = NetworkMode.DNS_FILTER,
        allowGoogleAccount = true,
        selectable = true,
        track = Track.LOCKED_STORE
    )

    private val COMPLETE = MasterProfile(
        id = PROFILE_COMPLETE,
        labelRes = R.string.profile_lite_label,
        summaryRes = R.string.profile_lite_summary,
        warningRes = null,
        restrictions = ANTI_TAMPER,
        switches = FILTERED_SWITCHES,
        storeMode = PlayStoreCatalog.MODE_COMPLETE,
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
        selectable = false,
        track = Track.LOCKED_STORE
    )

    private val GRACE = MasterProfile(
        id = PROFILE_GRACE,
        labelRes = R.string.profile_grace_label,
        summaryRes = R.string.profile_grace_summary,
        warningRes = null,
        restrictions = ANTI_TAMPER,
        switches = GRACE_SWITCHES,
        storeMode = PlayStoreCatalog.MODE_COMPLETE,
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
        KOSHER_NIVUT,
        KOSHER_MUSIC,
        KOSHER_NIVUT_MUSIC,
        COMPLETE_NO_WA,
        COMPLETE,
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
     * Profile applied by QR enrollment: accepts any selectable profile (migrating legacy aliases
     * such as `trabajo` and `lite`); rejects `base_minima`, `solo_llamadas`, `gracia`, absent, or
     * unknown values by falling back to [PROFILE_GRACE].
     */
    fun provisioningProfileFor(requested: String?): String {
        if (requested.isNullOrBlank() ||
            requested == "base_minima" ||
            requested == "solo_llamadas" ||
            requested == PROFILE_GRACE
        ) {
            return PROFILE_GRACE
        }
        val normalized = canonicalId(requested) ?: return PROFILE_GRACE
        return if (SELECTABLE.any { it.id == normalized }) normalized else PROFILE_GRACE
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

        // HaGeZi ON by default (master + all 5 categories incl. NSFW)
        data.put("hageziAutoUpdate", profile.hageziAutoUpdate)
        val hageziObj = JSONObject()
        for ((catId, enabled) in profile.hageziCategories) hageziObj.put(catId, enabled)
        data.put("hageziCategories", hageziObj)

        // Per-app internet blocks (Pulsar free/pro, Subway Surfers, InShot)
        val perAppArr = JSONArray()
        for (pkg in profile.perAppInternetBlocked) perAppArr.put(pkg)
        data.put("perAppInternetBlocked", perAppArr)

        // Default suspended packages (Canva)
        val suspendedArr = JSONArray()
        for (pkg in profile.suspendedPackages) suspendedArr.put(pkg)
        data.put("suspendedPackages", suspendedArr)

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
