package org.mikud.app.mdm

/**
 * Pure rules (no Android dependencies) for optional standalone launcher icons:
 *  - Google Verification (`.GoogleVerifyLauncherAlias`, enabled by default in Manifest).
 *  - Mikud Store (`.StoreLauncherAlias`, disabled by default in Manifest; shown when
 *    enabled by the user or automatically when Store is open and user hasn't hidden it).
 */
object LauncherIconsPolicy {

    const val PREF_GOOGLE_VERIFY_ICON_VISIBLE = "user_google_verify_icon_visible"
    const val PREF_STORE_ICON_VISIBLE = "user_store_icon_visible"

    const val DEFAULT_GOOGLE_VERIFY_ICON_VISIBLE = true
    const val DEFAULT_STORE_ICON_VISIBLE = true

    const val GOOGLE_VERIFY_ALIAS = "org.mikud.app.GoogleVerifyLauncherAlias"
    const val STORE_ALIAS = "org.mikud.app.StoreLauncherAlias"

    // Exact equivalents to PackageManager.COMPONENT_ENABLED_STATE_*
    const val STATE_DEFAULT = 0
    const val STATE_ENABLED = 1
    const val STATE_DISABLED = 2

    fun shouldEnableGoogleVerifyIcon(
        userVisible: Boolean,
        purged: Boolean,
        offlineRom: Boolean
    ): Boolean = !purged && !offlineRom && userVisible

    fun shouldEnableStoreIcon(
        storeOpen: Boolean,
        userVisible: Boolean,
        purged: Boolean,
        offlineRom: Boolean
    ): Boolean = !purged && !offlineRom && storeOpen && userVisible

    fun isComponentCurrentlyEnabled(
        currentSetting: Int,
        manifestDefaultEnabled: Boolean
    ): Boolean = when (currentSetting) {
        STATE_ENABLED -> true
        STATE_DISABLED -> false
        else -> manifestDefaultEnabled
    }

    fun needsComponentStateChange(
        currentSetting: Int,
        targetEnabled: Boolean,
        manifestDefaultEnabled: Boolean
    ): Boolean = isComponentCurrentlyEnabled(currentSetting, manifestDefaultEnabled) != targetEnabled
}
