package org.mikud.app.mdm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Guards the upgraded 101-host Google Maps photo/Street View DNS blocking policy.
 */
class MapsMediaPolicyTest {

    private val hostRegex =
        Regex("^[a-z0-9](?:[a-z0-9-]*[a-z0-9])?(?:\\.[a-z0-9](?:[a-z0-9-]*[a-z0-9])?)+$")

    private val sharedParents = setOf(
        "googleusercontent.com",
        "googleapis.com",
        "ggpht.com",
        "google.com",
        "gstatic.com",
        "clients6.google.com",
        "bstatic.com",
        "trvl-media.com",
        "com"
    )

    @Test
    fun `block list has 101 exact hosts with no duplicates`() {
        val list = MapsMediaPolicy.BLOCK_DOMAINS
        assertEquals(101, list.size)
        assertEquals(list.size, list.toSet().size)
    }

    @Test
    fun `every entry is a valid lowercase multi-label subdomain`() {
        for (d in MapsMediaPolicy.BLOCK_DOMAINS) {
            assertEquals("must be lowercase: $d", d.lowercase(), d)
            assertTrue("invalid host: $d", hostRegex.matches(d))
            assertTrue("must be a subdomain: $d", d.count { it == '.' } >= 2)
            assertFalse("must not block shared parent $d", d in sharedParents)
        }
    }

    @Test
    fun `blocks photos and street view while preserving navigation and tiles`() {
        assertTrue(MapsMediaPolicy.isBlockedImageDomain("lh3.googleusercontent.com"))
        assertTrue(MapsMediaPolicy.isBlockedImageDomain("LH5.GGPHT.COM."))
        assertTrue(MapsMediaPolicy.isBlockedImageDomain("streetviewpixels-pa.googleapis.com"))
        assertTrue(MapsMediaPolicy.isBlockedImageDomain("cbks0.google.com"))
        assertTrue(MapsMediaPolicy.isBlockedImageDomain("sub.geo1.ggpht.com"))
        assertTrue(MapsMediaPolicy.isBlockedImageDomain("encrypted-tbn0.gstatic.com"))
        assertTrue(MapsMediaPolicy.isBlockedImageDomain("xx.bstatic.com"))

        // Core Maps navigation/tiles/APIs MUST stay open
        assertFalse(MapsMediaPolicy.isBlockedImageDomain("maps.google.com"))
        assertFalse(MapsMediaPolicy.isBlockedImageDomain("maps.googleapis.com"))
        assertFalse(MapsMediaPolicy.isBlockedImageDomain("maps.gstatic.com"))
        assertFalse(MapsMediaPolicy.isBlockedImageDomain("mt0.google.com"))
        assertFalse(MapsMediaPolicy.isBlockedImageDomain("khms0.google.com"))
        assertFalse(MapsMediaPolicy.isBlockedImageDomain("places.googleapis.com"))
        assertFalse(MapsMediaPolicy.isBlockedImageDomain("directions.googleapis.com"))
        assertFalse(MapsMediaPolicy.isBlockedImageDomain("play-lh.googleusercontent.com"))
        assertFalse(MapsMediaPolicy.isBlockedImageDomain("googleusercontent.com"))
    }

    @Test
    fun `isEffectivelyActive respects suspension and offline rom`() {
        assertTrue(MapsMediaPolicy.isEffectivelyActive(enabled = true, mikudSuspended = false, offlineRomMode = false))
        assertFalse(MapsMediaPolicy.isEffectivelyActive(enabled = false, mikudSuspended = false, offlineRomMode = false))
        assertFalse(MapsMediaPolicy.isEffectivelyActive(enabled = true, mikudSuspended = true, offlineRomMode = false))
        assertFalse(MapsMediaPolicy.isEffectivelyActive(enabled = true, mikudSuspended = false, offlineRomMode = true))
    }
}
