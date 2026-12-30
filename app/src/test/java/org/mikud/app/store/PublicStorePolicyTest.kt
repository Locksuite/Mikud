package org.mikud.app.store

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mikud.app.mdm.DefaultStoreCatalog
import org.mikud.app.mdm.PlayStoreCatalog
import org.mikud.app.mdm.PolicyManager
import org.mikud.app.store.PublicStorePolicy.InstalledAppInput
import org.mikud.app.store.PublicStorePolicy.MirrorSource
import org.mikud.app.store.PublicStorePolicy.StoreRowStatus
import java.util.Base64

class PublicStorePolicyTest {

    @Test
    fun httpsAllowlistBlocksUnsafeAndPrivateHosts() {
        assertTrue(PublicStorePolicy.validateHttpsUrl("https://tapi.pureapk.com/v3/get_app_his_version?package_name=com.waze"))
        assertTrue(PublicStorePolicy.validateHttpsUrl("https://d.winudf.com/b/APK/abc"))
        assertTrue(PublicStorePolicy.validateHttpsUrl("https://f-droid.org/repo/org.example_1.apk"))
        assertTrue(PublicStorePolicy.validateHttpsUrl("https://apt.izzysoft.de/fdroid/repo/org.example_1.apk"))
        assertTrue(PublicStorePolicy.validateHttpsUrl("https://pool.apk.aptoide.com/app/test.apk"))

        assertFalse(PublicStorePolicy.validateHttpsUrl("http://d.apkpure.com/b/APK/com.waze"))
        assertFalse(PublicStorePolicy.validateHttpsUrl("https://user:pass@d.apkpure.com/b/APK/com.waze"))
        assertFalse(PublicStorePolicy.validateHttpsUrl("https://d.apkpure.com:8443/b/APK/com.waze"))
        assertFalse(PublicStorePolicy.validateHttpsUrl("https://evil.example.com/app.apk"))
        assertFalse(PublicStorePolicy.validateHttpsUrl("https://firebasestorage.googleapis.com/v0/b/x/o/app.apk"))
        assertFalse(PublicStorePolicy.validateHttpsUrl("https://storage.googleapis.com/locksuite/app.apk"))
    }

    @Test
    fun iconUrlAllowlistAllowsPublicMirrorCdnsOnly() {
        assertTrue(PublicStorePolicy.validateIconUrl("https://image.winudf.com/v2/image1/abc/icon.png?w=100"))
        assertTrue(PublicStorePolicy.validateIconUrl("https://pool.img.aptoide.com/appupdater/abc_icon.png"))
        assertTrue(PublicStorePolicy.validateIconUrl("https://f-droid.org/repo/org.videolan.vlc/en-US/icon.png"))
        assertTrue(PublicStorePolicy.validateIconUrl("https://apt.izzysoft.de/fdroid/repo/org.example/en-US/icon.png"))
        assertFalse(PublicStorePolicy.validateIconUrl("http://image.winudf.com/icon.png"))
        assertFalse(PublicStorePolicy.validateIconUrl("https://evil.example.com/icon.png"))
    }

    @Test
    fun parsesApkPureTapiMetadataIconAndRejectsBetaOrIncompatibleAbi() {
        val sha = "a".repeat(64)
        val json = """
            {
              "version_list": [
                {
                  "version_code": 500,
                  "version_name": "5.0.0",
                  "is_beta": true,
                  "sdk_version": 24,
                  "native_code": ["arm64-v8a"],
                  "asset": {"url": "https://d.winudf.com/b/APK/beta", "file_sha256": "$sha", "size": 1024}
                },
                {
                  "version_code": 400,
                  "version_name": "4.0.0",
                  "is_beta": false,
                  "sdk_version": 24,
                  "native_code": ["x86_64"],
                  "asset": {"url": "https://d.winudf.com/b/APK/x86", "file_sha256": "$sha", "size": 1024}
                },
                {
                  "version_code": 300,
                  "version_name": "3.0.0",
                  "is_beta": false,
                  "sdk_version": 24,
                  "native_code": ["arm64-v8a"],
                  "title": "Waze",
                  "developer": "Waze",
                  "review_stars": 4.4,
                  "description_short": "Live GPS navigation",
                  "icon": {"thumbnail": {"url": "https://image.winudf.com/v2/waze/icon.png?w=100"}},
                  "asset": {"url": "https://d.winudf.com/b/XAPK/good", "file_sha256": "$sha", "size": 2048, "type": "XAPK"}
                }
              ]
            }
        """.trimIndent()
        val rel = PublicStorePolicy.parseApkPureTapiJson(json, "com.waze", listOf("arm64-v8a"), 34)
        assertNotNull(rel)
        assertEquals(300L, rel!!.versionCode)
        assertEquals("3.0.0", rel.versionName)
        assertEquals(MirrorSource.APKPURE, rel.source)
        assertEquals(sha, rel.sha256Hex)
        assertTrue(rel.isBundle)
        assertEquals("Waze", rel.developer)
        assertEquals("Live GPS navigation", rel.descriptionShort)
        assertEquals(4.4, rel.reviewStars, 0.01)
        assertEquals("https://image.winudf.com/v2/waze/icon.png?w=100", rel.iconUrl)
    }

    @Test
    fun parsesApkPureWinudfRedirect() {
        val seg = Base64.getUrlEncoder().withoutPadding().encodeToString("com.waze_1022090_deadbeef".toByteArray())
        val rel = PublicStorePolicy.parseApkPureRedirectUrl(
            "https://d.winudf.com/b/XAPK/$seg",
            "com.waze",
            """attachment; filename="Waze_4.99.0_APKPure.xapk"""",
            123456L
        )
        assertNotNull(rel)
        assertEquals(1022090L, rel!!.versionCode)
        assertEquals("4.99.0", rel.versionName)
        assertTrue(rel.isBundle)
    }

    @Test
    fun parsesFdroidAndIzzyRepos() {
        val json = """{"suggestedVersionCode": 42, "packages": [{"versionCode": 41, "versionName": "1.0"}, {"versionCode": 42, "versionName": "1.1"}]}"""
        val fd = PublicStorePolicy.parseFdroidApiV1Json(json, "https://f-droid.org", MirrorSource.FDROID, "org.example.app")
        assertNotNull(fd)
        assertEquals(42L, fd!!.versionCode)
        assertEquals("https://f-droid.org/repo/org.example.app_42.apk", fd.downloadUrl)

        val izzy = PublicStorePolicy.parseFdroidApiV1Json(json, "https://apt.izzysoft.de/fdroid", MirrorSource.IZZYONDROID, "org.example.app")
        assertNotNull(izzy)
        assertEquals(MirrorSource.IZZYONDROID, izzy!!.source)
    }

    @Test
    fun aptoideExtractsIconDeveloperAndRejectsUntrustedBogusX86AndStale() {
        val md5 = "b".repeat(32)
        val nowMs = 1_798_000_000_000L
        val good = """
            {"info":{"status":"OK"},"data":{"package":"org.example.app","name":"Example","icon":"https://pool.img.aptoide.com/app/ex.png","developer":{"name":"Dev Co"},"file":{"vercode":100,"vername":"2.0","md5sum":"$md5","filesize":5000,"added":"2026-06-01 12:00:00","path":"https://pool.apk.aptoide.com/app/example.apk","malware":{"rank":"TRUSTED"},"hardware":{"cpus":["arm64-v8a"]}}}}
        """.trimIndent()
        val parsed = PublicStorePolicy.parseAptoideGetMetaJson(good, "org.example.app", listOf("arm64-v8a"), nowMs)
        assertNotNull(parsed)
        assertEquals(100L, parsed!!.versionCode)
        assertEquals(md5, parsed.md5Hex)
        assertEquals("https://pool.img.aptoide.com/app/ex.png", parsed.iconUrl)
        assertEquals("Dev Co", parsed.developer)
        assertEquals("https://pool.img.aptoide.com/app/ex.png", PublicStorePolicy.parseAptoideIconUrl(good))

        val untrusted = good.replace("TRUSTED", "UNKNOWN")
        assertNull(PublicStorePolicy.parseAptoideGetMetaJson(untrusted, "org.example.app", listOf("arm64-v8a"), nowMs))

        val x86 = good.replace("arm64-v8a", "x86_64")
        assertNull(PublicStorePolicy.parseAptoideGetMetaJson(x86, "org.example.app", listOf("arm64-v8a"), nowMs))

        val stale = good.replace("2026-06-01", "2020-01-01")
        assertNull(PublicStorePolicy.parseAptoideGetMetaJson(stale, "org.example.app", listOf("arm64-v8a"), nowMs))

        val bogus = good.replace("100", "999999999")
        assertNull(PublicStorePolicy.parseAptoideGetMetaJson(bogus, "org.example.app", listOf("arm64-v8a"), nowMs))
    }

    @Test
    fun defaultStoreCatalogTiersMatchKosherWorkAndMessagingOnlyComplete() {
        val seen = HashSet<String>()
        val forbidden = setOf("com.mercadopago.wallet", "com.mercadolibre", "com.santander.app", "com.zonaprop.app")
        val messagingPkgs = setOf("com.whatsapp", "com.whatsapp.w4b", "com.google.android.gm", "com.microsoft.office.outlook", "org.thoughtcrime.securesms")

        for (meta in DefaultStoreCatalog.CATALOG) {
            val app = meta.app
            assertTrue("invalid pkg: ${app.packageName}", PlayStoreCatalog.isValidPackageName(app.packageName))
            assertTrue("duplicate pkg: ${app.packageName}", seen.add(app.packageName))
            assertFalse("never offered: ${app.packageName}", app.packageName in PlayStoreCatalog.NEVER_OFFERED)
            assertFalse("browser forbidden: ${app.packageName}", app.packageName in PolicyManager.KNOWN_BROWSER_PACKAGES)
            assertFalse("regional app excluded: ${app.packageName}", app.packageName in forbidden)
            assertTrue("valid tier: ${app.tier}", app.tier in 1..3)

            if (app.packageName in messagingPkgs) {
                assertEquals("Messaging/mail must live ONLY in Tier 3 (Complete): ${app.packageName}", PlayStoreCatalog.TIER_LITE, app.tier)
            }
            if (app.tier == PlayStoreCatalog.TIER_LITE) {
                assertEquals("Tier 3 (Complete) must contain ONLY messaging/mail: ${app.packageName}", DefaultStoreCatalog.Category.MESSAGING, meta.category)
            }
        }
        // Core LockSuite kosher apps must be in Tier 1
        val tier1 = DefaultStoreCatalog.APPS.filter { it.tier == PlayStoreCatalog.TIER_KOSHER }.map { it.packageName }.toSet()
        assertTrue("com.waze" in tier1)
        assertTrue("tfilon.tfilon" in tier1)
        assertTrue("net.sf.times" in tier1)
        assertTrue("com.lionscribe.hebdate" in tier1)
        assertTrue("com.ubercab" in tier1)
        assertTrue("com.thetransitapp.droid" in tier1)
    }

    @Test
    fun buildStoreRowsOrdersUpdatesFirstIncludesCategoriesAndRespectsClosedStore() {
        val offered = listOf(
            DefaultStoreCatalog.APPS.first { it.packageName == "com.waze" },
            DefaultStoreCatalog.APPS.first { it.packageName == "com.whatsapp" }
        )
        val installed = listOf(
            InstalledAppInput("com.waze", "Waze", 10L, "1.0", false)
        )
        val remote = mapOf(
            "com.waze" to PublicStorePolicy.RemoteAppRelease(
                packageName = "com.waze",
                versionCode = 20L,
                versionName = "2.0",
                downloadUrl = "https://d.winudf.com/b/APK/waze",
                source = MirrorSource.APKPURE,
                iconUrl = "https://image.winudf.com/waze.png",
                developer = "Waze",
                reviewStars = 4.4
            )
        )
        val openRows = PublicStorePolicy.buildStoreRows(
            storeOpen = true,
            offeredApps = offered,
            installedApps = installed,
            remoteByPkg = remote,
            blockedPackages = emptySet(),
            taskByPkg = emptyMap(),
            isHebrew = false
        )
        assertEquals(2, openRows.size)
        assertEquals("com.waze", openRows[0].packageName)
        assertEquals(StoreRowStatus.UPDATE_AVAILABLE, openRows[0].status)
        assertEquals(DefaultStoreCatalog.Category.TRANSPORT, openRows[0].category)
        assertEquals("https://image.winudf.com/waze.png", openRows[0].iconUrl)
        assertEquals(4.4, openRows[0].reviewStars, 0.01)
        assertEquals("com.whatsapp", openRows[1].packageName)
        assertEquals(StoreRowStatus.AVAILABLE, openRows[1].status)
        assertEquals(DefaultStoreCatalog.Category.MESSAGING, openRows[1].category)

        val closedRows = PublicStorePolicy.buildStoreRows(
            storeOpen = false,
            offeredApps = offered,
            installedApps = installed,
            remoteByPkg = remote,
            blockedPackages = emptySet(),
            taskByPkg = emptyMap(),
            isHebrew = false
        )
        assertEquals(listOf("com.waze"), closedRows.map { it.packageName })
    }
}
