package org.mikud.app.mdm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChromePolicyTest {

    @Test
    fun `disabled returns inactive spec`() {
        val spec = ChromePolicy.buildPolicySpec(
            enabled = false,
            whitelistOnly = false
        )
        assertFalse(spec.active)
        assertTrue(spec.urlBlocklist.isEmpty())
        assertTrue(spec.urlAllowlist.isEmpty())
        assertEquals("[]", spec.urlBlocklistJson)
        assertEquals("[]", spec.urlAllowlistJson)
    }

    @Test
    fun `safe mode enables SafeSearch strict YouTube no incognito DoH off`() {
        val spec = ChromePolicy.buildPolicySpec(
            enabled = true,
            whitelistOnly = false,
            blockedDomains = listOf("evil.example"),
            forceAllowedDomains = listOf("gov.il")
        )
        assertTrue(spec.active)
        assertTrue(spec.forceGoogleSafeSearch)
        assertEquals(2, spec.forceYouTubeRestrict)
        assertTrue(spec.disableSafeBrowsingProceedAnyway)
        assertEquals(1, spec.safeBrowsingProtectionLevel)
        assertEquals(1, spec.incognitoModeAvailability)
        assertEquals("off", spec.dnsOverHttpsMode)

        assertTrue(spec.urlBlocklist.contains("evil.example"))
        val blockJson = spec.urlBlocklistJson
        assertTrue(blockJson.startsWith("[") && blockJson.endsWith("]"))
        assertTrue(blockJson.contains("\"evil.example\""))

        assertTrue(spec.urlAllowlist.contains("gov.il"))
        assertEquals("[\"gov.il\"]", spec.urlAllowlistJson)
    }

    @Test
    fun `whitelist only mode blocks wildcard and allows authorized domains`() {
        val spec = ChromePolicy.buildPolicySpec(
            enabled = true,
            whitelistOnly = true,
            allowedDomains = listOf("bankleumi.co.il"),
            whitelistAllowedDomains = listOf("gov.il")
        )
        assertEquals("*", spec.urlBlocklist.first())
        assertTrue(spec.urlAllowlist.contains("bankleumi.co.il"))
        assertTrue(spec.urlAllowlist.contains("gov.il"))
    }

    @Test
    fun `sanitizePattern rejects traversal and malformed hosts`() {
        assertNull(ChromePolicy.sanitizePattern("example.com/../x"))
        assertNull(ChromePolicy.sanitizePattern("localhost"))
        assertEquals("example.co.il/path*", ChromePolicy.sanitizePattern("https://example.co.il/path*"))
    }

    @Test
    fun `configFingerprint changes when rules change`() {
        val a = ChromePolicy.configFingerprint(ChromePolicy.buildPolicySpec(true, false))
        val b = ChromePolicy.configFingerprint(ChromePolicy.buildPolicySpec(true, true))
        assertNotEquals(a, b)
        assertTrue(ChromePolicy.shouldSuspendSamsungBrowser(true, false, false))
        assertFalse(ChromePolicy.shouldSuspendSamsungBrowser(true, false, true))
    }
}
