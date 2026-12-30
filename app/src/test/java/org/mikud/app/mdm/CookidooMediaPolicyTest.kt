package org.mikud.app.mdm

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CookidooMediaPolicyTest {

    @Test
    fun blocksOnlyMediaHostsOnTmecosys() {
        assertTrue(CookidooMediaPolicy.isBlockedMediaDomain("assets.tmecosys.com"))
        assertTrue(CookidooMediaPolicy.isBlockedMediaDomain("ASSETS.TMECOSYS.COM."))
        assertTrue(CookidooMediaPolicy.isBlockedMediaDomain("cdn.assets.tmecosys.com"))
        assertTrue(CookidooMediaPolicy.isBlockedMediaDomain("media.tmecosys.com"))
        assertTrue(CookidooMediaPolicy.isBlockedMediaDomain("videos.tmecosys.com"))

        assertFalse(CookidooMediaPolicy.isBlockedMediaDomain("tmecosys.com"))
        assertFalse(CookidooMediaPolicy.isBlockedMediaDomain("api.tmecosys.com"))
        assertFalse(CookidooMediaPolicy.isBlockedMediaDomain("cookidoo.intl"))
        assertFalse(CookidooMediaPolicy.isBlockedMediaDomain("fakeassets.tmecosys.com"))
        assertFalse(CookidooMediaPolicy.isBlockedMediaDomain(null))
    }

    @Test
    fun respectsSuspendedAndOfflineRom() {
        assertTrue(CookidooMediaPolicy.isEffectivelyActive(true, false, false))
        assertFalse(CookidooMediaPolicy.isEffectivelyActive(false, false, false))
        assertFalse(CookidooMediaPolicy.isEffectivelyActive(true, true, false))
        assertFalse(CookidooMediaPolicy.isEffectivelyActive(true, false, true))
    }
}
