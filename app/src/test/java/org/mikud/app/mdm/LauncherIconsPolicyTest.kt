package org.mikud.app.mdm

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LauncherIconsPolicyTest {

    @Test
    fun googleVerifyIconRules() {
        assertTrue(LauncherIconsPolicy.shouldEnableGoogleVerifyIcon(userVisible = true, purged = false, offlineRom = false))
        assertFalse(LauncherIconsPolicy.shouldEnableGoogleVerifyIcon(userVisible = false, purged = false, offlineRom = false))
        assertFalse(LauncherIconsPolicy.shouldEnableGoogleVerifyIcon(userVisible = true, purged = true, offlineRom = false))
        assertFalse(LauncherIconsPolicy.shouldEnableGoogleVerifyIcon(userVisible = true, purged = false, offlineRom = true))
    }

    @Test
    fun storeIconRules() {
        assertTrue(LauncherIconsPolicy.shouldEnableStoreIcon(storeOpen = true, userVisible = true, purged = false, offlineRom = false))
        assertFalse(LauncherIconsPolicy.shouldEnableStoreIcon(storeOpen = false, userVisible = true, purged = false, offlineRom = false))
        assertFalse(LauncherIconsPolicy.shouldEnableStoreIcon(storeOpen = true, userVisible = false, purged = false, offlineRom = false))
        assertFalse(LauncherIconsPolicy.shouldEnableStoreIcon(storeOpen = true, userVisible = true, purged = true, offlineRom = false))
        assertFalse(LauncherIconsPolicy.shouldEnableStoreIcon(storeOpen = true, userVisible = true, purged = false, offlineRom = true))
    }

    @Test
    fun componentStateDiffing() {
        assertFalse(LauncherIconsPolicy.needsComponentStateChange(LauncherIconsPolicy.STATE_DEFAULT, targetEnabled = true, manifestDefaultEnabled = true))
        assertTrue(LauncherIconsPolicy.needsComponentStateChange(LauncherIconsPolicy.STATE_DEFAULT, targetEnabled = false, manifestDefaultEnabled = true))
        assertFalse(LauncherIconsPolicy.needsComponentStateChange(LauncherIconsPolicy.STATE_DEFAULT, targetEnabled = false, manifestDefaultEnabled = false))
        assertTrue(LauncherIconsPolicy.needsComponentStateChange(LauncherIconsPolicy.STATE_DISABLED, targetEnabled = true, manifestDefaultEnabled = false))
    }
}
