package org.mikud.app.mdm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LauncherIconsPolicyTest {

    @Test
    fun staticAndPinnedShortcutIdsAreDistinct() {
        assertNotEquals(LauncherIconsPolicy.SHORTCUT_ID_STORE_STATIC, LauncherIconsPolicy.SHORTCUT_ID_STORE_PINNED)
        assertNotEquals(LauncherIconsPolicy.SHORTCUT_ID_GOOGLE_VERIFY_STATIC, LauncherIconsPolicy.SHORTCUT_ID_GOOGLE_VERIFY_PINNED)
    }

    @Test
    fun pinShortcutEligibilityRules() {
        assertTrue(LauncherIconsPolicy.canPinStoreShortcut(storeOpen = true, purged = false, offlineRom = false, pinSupported = true))
        assertFalse(LauncherIconsPolicy.canPinStoreShortcut(storeOpen = false, purged = false, offlineRom = false, pinSupported = true))
        assertFalse(LauncherIconsPolicy.canPinStoreShortcut(storeOpen = true, purged = true, offlineRom = false, pinSupported = true))
        assertFalse(LauncherIconsPolicy.canPinStoreShortcut(storeOpen = true, purged = false, offlineRom = true, pinSupported = true))
        assertFalse(LauncherIconsPolicy.canPinStoreShortcut(storeOpen = true, purged = false, offlineRom = false, pinSupported = false))

        assertTrue(LauncherIconsPolicy.canPinGoogleVerifyShortcut(purged = false, offlineRom = false, pinSupported = true))
        assertFalse(LauncherIconsPolicy.canPinGoogleVerifyShortcut(purged = true, offlineRom = false, pinSupported = true))
        assertFalse(LauncherIconsPolicy.canPinGoogleVerifyShortcut(purged = false, offlineRom = true, pinSupported = true))
        assertFalse(LauncherIconsPolicy.canPinGoogleVerifyShortcut(purged = false, offlineRom = false, pinSupported = false))
    }

    @Test
    fun exposeShortcutRules() {
        assertTrue(LauncherIconsPolicy.shouldExposeGoogleVerifyShortcut(userVisible = true, purged = false, offlineRom = false))
        assertFalse(LauncherIconsPolicy.shouldExposeGoogleVerifyShortcut(userVisible = false, purged = false, offlineRom = false))
        assertFalse(LauncherIconsPolicy.shouldExposeGoogleVerifyShortcut(userVisible = true, purged = true, offlineRom = false))
        assertFalse(LauncherIconsPolicy.shouldExposeGoogleVerifyShortcut(userVisible = true, purged = false, offlineRom = true))

        assertTrue(LauncherIconsPolicy.shouldExposeStoreShortcut(storeOpen = true, userVisible = true, purged = false, offlineRom = false))
        assertFalse(LauncherIconsPolicy.shouldExposeStoreShortcut(storeOpen = false, userVisible = true, purged = false, offlineRom = false))
        assertFalse(LauncherIconsPolicy.shouldExposeStoreShortcut(storeOpen = true, userVisible = false, purged = false, offlineRom = false))
        assertFalse(LauncherIconsPolicy.shouldExposeStoreShortcut(storeOpen = true, userVisible = true, purged = true, offlineRom = false))
        assertFalse(LauncherIconsPolicy.shouldExposeStoreShortcut(storeOpen = true, userVisible = true, purged = false, offlineRom = true))
    }

    @Test
    fun pinnedShortcutPartitioning() {
        assertEquals(
            listOf(LauncherIconsPolicy.SHORTCUT_ID_STORE_PINNED),
            LauncherIconsPolicy.pinnedShortcutsToDisable(
                storeOpen = false,
                storeUserVisible = true,
                verifyUserVisible = true,
                purged = false,
                offlineRom = false
            )
        )
        assertEquals(
            listOf(LauncherIconsPolicy.SHORTCUT_ID_GOOGLE_VERIFY_PINNED),
            LauncherIconsPolicy.pinnedShortcutsToEnable(
                storeOpen = false,
                storeUserVisible = true,
                verifyUserVisible = true,
                purged = false,
                offlineRom = false
            )
        )
        assertEquals(
            LauncherIconsPolicy.PINNED_SHORTCUT_IDS,
            LauncherIconsPolicy.pinnedShortcutsToDisable(
                storeOpen = true,
                storeUserVisible = true,
                verifyUserVisible = true,
                purged = true,
                offlineRom = false
            )
        )
        assertTrue(
            LauncherIconsPolicy.pinnedShortcutsToEnable(
                storeOpen = true,
                storeUserVisible = true,
                verifyUserVisible = true,
                purged = true,
                offlineRom = false
            ).isEmpty()
        )
    }
}
