package org.mikud.app.mdm

/**
 * Pure rules (no Android dependencies) for optional launcher shortcuts:
 *  - Mikud Store (`MikudStoreActivity`)
 *  - Google Verification (`GoogleVerificationActivity`)
 *
 * Secondary `<activity-alias>` entries are no longer used (disabling them causes Android launchers
 * to rewrite them to the default launch intent, producing duplicate Mikud icons). Instead, static
 * shortcuts live in `res/xml/shortcuts.xml` and optional home-screen icons are pinned with
 * `ShortcutManagerCompat.requestPinShortcut`.
 *
 * Note: Static (manifest) and pinned (mutable) shortcut IDs are intentionally distinct so
 * `ShortcutManagerCompat.disableShortcuts` / `enableShortcuts` can safely manage pinned shortcuts
 * without ever throwing on immutable manifest shortcuts.
 */
object LauncherIconsPolicy {

    const val PREF_GOOGLE_VERIFY_ICON_VISIBLE = "user_google_verify_icon_visible"
    const val PREF_STORE_ICON_VISIBLE = "user_store_icon_visible"

    const val DEFAULT_GOOGLE_VERIFY_ICON_VISIBLE = true
    const val DEFAULT_STORE_ICON_VISIBLE = true

    const val SHORTCUT_ID_STORE_STATIC = "mikud_store_static"
    const val SHORTCUT_ID_GOOGLE_VERIFY_STATIC = "google_verify_static"

    const val SHORTCUT_ID_STORE_PINNED = "mikud_store_pinned"
    const val SHORTCUT_ID_GOOGLE_VERIFY_PINNED = "google_verify_pinned"

    val PINNED_SHORTCUT_IDS: List<String> = listOf(
        SHORTCUT_ID_STORE_PINNED,
        SHORTCUT_ID_GOOGLE_VERIFY_PINNED
    )

    fun canPinStoreShortcut(
        storeOpen: Boolean,
        purged: Boolean,
        offlineRom: Boolean,
        pinSupported: Boolean
    ): Boolean = !purged && !offlineRom && storeOpen && pinSupported

    fun canPinGoogleVerifyShortcut(
        purged: Boolean,
        offlineRom: Boolean,
        pinSupported: Boolean
    ): Boolean = !purged && !offlineRom && pinSupported

    fun shouldExposeStoreShortcut(
        storeOpen: Boolean,
        userVisible: Boolean,
        purged: Boolean,
        offlineRom: Boolean
    ): Boolean = !purged && !offlineRom && storeOpen && userVisible

    fun shouldExposeGoogleVerifyShortcut(
        userVisible: Boolean,
        purged: Boolean,
        offlineRom: Boolean
    ): Boolean = !purged && !offlineRom && userVisible

    fun pinnedShortcutsToDisable(
        storeOpen: Boolean,
        storeUserVisible: Boolean,
        verifyUserVisible: Boolean,
        purged: Boolean,
        offlineRom: Boolean
    ): List<String> = buildList {
        if (!shouldExposeStoreShortcut(storeOpen, storeUserVisible, purged, offlineRom)) {
            add(SHORTCUT_ID_STORE_PINNED)
        }
        if (!shouldExposeGoogleVerifyShortcut(verifyUserVisible, purged, offlineRom)) {
            add(SHORTCUT_ID_GOOGLE_VERIFY_PINNED)
        }
    }

    fun pinnedShortcutsToEnable(
        storeOpen: Boolean,
        storeUserVisible: Boolean,
        verifyUserVisible: Boolean,
        purged: Boolean,
        offlineRom: Boolean
    ): List<String> = buildList {
        if (shouldExposeStoreShortcut(storeOpen, storeUserVisible, purged, offlineRom)) {
            add(SHORTCUT_ID_STORE_PINNED)
        }
        if (shouldExposeGoogleVerifyShortcut(verifyUserVisible, purged, offlineRom)) {
            add(SHORTCUT_ID_GOOGLE_VERIFY_PINNED)
        }
    }
}
