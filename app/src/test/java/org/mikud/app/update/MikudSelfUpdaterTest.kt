package org.mikud.app.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MikudSelfUpdaterTest {

    private val validSha = "480c7fea3a491fa32661b65232b557857c0095b272e9c74a471392f3e93ee8e8"
    private val otherSha = "04cf3d6d9656df679ebbd2da1d81306c7e826d63e220c14800f8f599c1f2b3d1"

    @Test
    fun isTrustedDownloadUrl_acceptsAllowedHttpsHosts() {
        assertTrue(MikudSelfUpdater.isTrustedDownloadUrl("https://github.com/Locksuite/Mikud/releases/download/v1.1.0/mikud.apk"))
        assertTrue(MikudSelfUpdater.isTrustedDownloadUrl("https://objects.githubusercontent.com/abc/mikud.apk"))
        assertTrue(MikudSelfUpdater.isTrustedDownloadUrl("https://release-assets.githubusercontent.com/abc/mikud.apk"))
        assertTrue(MikudSelfUpdater.isTrustedDownloadUrl("https://github-releases.githubusercontent.com/abc/mikud.apk"))
        assertTrue(MikudSelfUpdater.isTrustedDownloadUrl("https://locksuite.github.io/Mikud/installer/downloads/mikud.apk"))
    }

    @Test
    fun isTrustedDownloadUrl_rejectsHttpForeignHostsUserInfoAndMalformed() {
        assertFalse(MikudSelfUpdater.isTrustedDownloadUrl("http://github.com/Locksuite/Mikud/releases/download/v1.1.0/mikud.apk"))
        assertFalse(MikudSelfUpdater.isTrustedDownloadUrl("https://evil.example.com/mikud.apk"))
        assertFalse(MikudSelfUpdater.isTrustedDownloadUrl("https://github.com.evil.com/mikud.apk"))
        assertFalse(MikudSelfUpdater.isTrustedDownloadUrl("https://user:pass@github.com/Locksuite/Mikud/mikud.apk"))
        assertFalse(MikudSelfUpdater.isTrustedDownloadUrl(""))
        assertFalse(MikudSelfUpdater.isTrustedDownloadUrl("not a url"))
    }

    @Test
    fun parseSha256Asset_handlesSha256SumAndRawHex() {
        assertEquals(validSha, MikudSelfUpdater.parseSha256Asset("$validSha  mikud.apk\n"))
        assertEquals(validSha, MikudSelfUpdater.parseSha256Asset(validSha.uppercase()))
        assertNull(MikudSelfUpdater.parseSha256Asset("   "))
        assertNull(MikudSelfUpdater.parseSha256Asset("abcd1234  mikud.apk"))
        assertNull(MikudSelfUpdater.parseSha256Asset("zzzz" + "0".repeat(60) + "  mikud.apk"))
    }

    @Test
    fun parseReleaseJson_parsesBothAssets() {
        val json = """
            {
              "tag_name": "v1.1.0",
              "assets": [
                {
                  "name": "mikud.apk",
                  "size": 5700000,
                  "browser_download_url": "https://github.com/Locksuite/Mikud/releases/download/v1.1.0/mikud.apk"
                },
                {
                  "name": "mikud.apk.sha256",
                  "size": 76,
                  "browser_download_url": "https://github.com/Locksuite/Mikud/releases/download/v1.1.0/mikud.apk.sha256"
                }
              ]
            }
        """.trimIndent()
        val info = MikudSelfUpdater.parseReleaseJson(json)
        assertNotNull(info)
        assertEquals("v1.1.0", info!!.tag)
        assertEquals(5700000L, info.apkSize)
        assertEquals("https://github.com/Locksuite/Mikud/releases/download/v1.1.0/mikud.apk", info.apkUrl)
        assertEquals("https://github.com/Locksuite/Mikud/releases/download/v1.1.0/mikud.apk.sha256", info.sha256Url)
    }

    @Test
    fun parseReleaseJson_acceptsApkOnly() {
        val json = """
            {
              "tag_name": "v1.2.0",
              "assets": [
                {
                  "name": "mikud.apk",
                  "size": 1234,
                  "browser_download_url": "https://github.com/Locksuite/Mikud/releases/download/v1.2.0/mikud.apk"
                }
              ]
            }
        """.trimIndent()
        val info = MikudSelfUpdater.parseReleaseJson(json)
        assertNotNull(info)
        assertNull(info!!.sha256Url)
    }

    @Test
    fun parseReleaseJson_rejectsMissingApkUntrustedUrlAndBadTag() {
        val noApk = """{"tag_name":"v1.1.0","assets":[{"name":"notes.txt","browser_download_url":"https://github.com/a"}]}"""
        assertNull(MikudSelfUpdater.parseReleaseJson(noApk))

        val untrusted = """{"tag_name":"v1.1.0","assets":[{"name":"mikud.apk","browser_download_url":"https://evil.com/mikud.apk"}]}"""
        assertNull(MikudSelfUpdater.parseReleaseJson(untrusted))

        val badTag = """{"tag_name":"nightly","assets":[{"name":"mikud.apk","browser_download_url":"https://github.com/Locksuite/Mikud/mikud.apk"}]}"""
        assertNull(MikudSelfUpdater.parseReleaseJson(badTag))
    }

    @Test
    fun verifyApkMetadata_enforcesPackageSignatureAndNoDowngrade() {
        assertEquals(
            MikudSelfUpdater.VerifyOutcome.Ok,
            MikudSelfUpdater.verifyApkMetadata("org.mikud.app", 2L, setOf(otherSha), "org.mikud.app", 3L, setOf(otherSha.uppercase()))
        )
        assertEquals(
            MikudSelfUpdater.VerifyOutcome.Ok,
            MikudSelfUpdater.verifyApkMetadata("org.mikud.app", 3L, setOf(otherSha), "org.mikud.app", 3L, setOf(otherSha))
        )
        assertEquals(
            MikudSelfUpdater.VerifyOutcome.WrongPackage,
            MikudSelfUpdater.verifyApkMetadata("org.mikud.app", 2L, setOf(otherSha), "com.evil.app", 9L, setOf(otherSha))
        )
        assertEquals(
            MikudSelfUpdater.VerifyOutcome.SignatureMismatch,
            MikudSelfUpdater.verifyApkMetadata("org.mikud.app", 2L, setOf(otherSha), "org.mikud.app", 3L, setOf(validSha))
        )
        assertEquals(
            MikudSelfUpdater.VerifyOutcome.SignatureMismatch,
            MikudSelfUpdater.verifyApkMetadata("org.mikud.app", 2L, emptySet(), "org.mikud.app", 3L, emptySet())
        )
        assertEquals(
            MikudSelfUpdater.VerifyOutcome.DowngradeNotAllowed,
            MikudSelfUpdater.verifyApkMetadata("org.mikud.app", 3L, setOf(otherSha), "org.mikud.app", 2L, setOf(otherSha))
        )
    }
}
