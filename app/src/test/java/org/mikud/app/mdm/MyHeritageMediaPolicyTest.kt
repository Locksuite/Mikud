package org.mikud.app.mdm

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MyHeritageMediaPolicyTest {

    @Test
    fun blocksMediaHostsWhilePreservingCfMhcacheAndRoot() {
        assertTrue(MyHeritageMediaPolicy.isBlockedMediaDomain("sites-cf.mhcache.com"))
        assertTrue(MyHeritageMediaPolicy.isBlockedMediaDomain("a.sites-cf.mhcache.com"))
        assertTrue(MyHeritageMediaPolicy.isBlockedMediaDomain("myheritageimages.com"))
        assertTrue(MyHeritageMediaPolicy.isBlockedMediaDomain("CDN.MYHERITAGEIMAGES.COM."))
        assertTrue(MyHeritageMediaPolicy.isBlockedMediaDomain("media.myheritage.com"))
        assertTrue(MyHeritageMediaPolicy.isBlockedMediaDomain("photos.myheritage.com"))
        assertTrue(MyHeritageMediaPolicy.isBlockedMediaDomain("mh-site-files-5c53d6a9947c.s3.amazonaws.com"))

        // Critical web assets MUST remain allowed
        assertFalse(MyHeritageMediaPolicy.isBlockedMediaDomain("cf.mhcache.com"))
        assertFalse(MyHeritageMediaPolicy.isBlockedMediaDomain("sub.cf.mhcache.com"))
        assertFalse(MyHeritageMediaPolicy.isBlockedMediaDomain("mhcache.com"))
        assertFalse(MyHeritageMediaPolicy.isBlockedMediaDomain("www.myheritage.com"))
        assertFalse(MyHeritageMediaPolicy.isBlockedMediaDomain(null))
    }

    @Test
    fun respectsSuspendedAndOfflineRom() {
        assertTrue(MyHeritageMediaPolicy.isEffectivelyActive(true, false, false))
        assertFalse(MyHeritageMediaPolicy.isEffectivelyActive(false, false, false))
        assertFalse(MyHeritageMediaPolicy.isEffectivelyActive(true, true, false))
        assertFalse(MyHeritageMediaPolicy.isEffectivelyActive(true, false, true))
    }
}
