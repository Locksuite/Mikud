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
    fun aptoideSearchBuilderAndParserFilterBrowsersAndUnsafeIcons() {
        val url = PublicStorePolicy.buildAptoideSearchUrl("Siddur Tfilon", limit = 20)
        assertTrue(url.startsWith("https://ws75.aptoide.com/api/7/apps/search?"))
        assertTrue(url.contains("query=Siddur+Tfilon"))
        assertTrue(url.contains("limit=20"))
        assertTrue(url.contains("mature=false"))

        val json = """
            {
              "info": {"status": "OK"},
              "datalist": {
                "list": [
                  {
                    "package": "tfilon.tfilon",
                    "name": "Siddur Tfilon",
                    "icon": "https://pool.img.aptoide.com/apps/tfilon.png",
                    "developer": {"name": "Tfilon"},
                    "stats": {"rating": {"avg": 4.8}},
                    "file": {"vername": "3.2", "vercode": 32, "filesize": 123456, "malware": {"rank": "TRUSTED"}}
                  },
                  {
                    "package": "com.android.chrome",
                    "name": "Chrome",
                    "icon": "https://pool.img.aptoide.com/apps/chrome.png"
                  },
                  {
                    "package": "com.android.vending",
                    "name": "Google Play",
                    "icon": "https://pool.img.aptoide.com/apps/play.png"
                  },
                  {
                    "package": "org.breezyweather",
                    "name": "Breezy Weather",
                    "icon": "http://evil.example.com/bad.png",
                    "store": {"name": "FDroidMirror"},
                    "file": {"vername": "5.0", "vercode": 500, "filesize": 9000, "malware": {"rank": "UNKNOWN"}}
                  },
                  {
                    "package": "tfilon.tfilon",
                    "name": "Duplicate Siddur",
                    "icon": "https://pool.img.aptoide.com/apps/dup.png"
                  }
                ]
              }
            }
        """.trimIndent()
        val results = PublicStorePolicy.parseAptoideSearchJson(json, limit = 20)
        assertEquals(2, results.size)
        assertEquals("tfilon.tfilon", results[0].packageName)
        assertEquals("Siddur Tfilon", results[0].label)
        assertEquals("3.2", results[0].versionName)
        assertEquals(32L, results[0].versionCode)
        assertEquals("https://pool.img.aptoide.com/apps/tfilon.png", results[0].iconUrl)
        assertEquals("Tfilon", results[0].developer)
        assertEquals(4.8, results[0].reviewStars, 0.01)
        assertTrue(results[0].isTrusted)

        assertEquals("org.breezyweather", results[1].packageName)
        assertEquals("", results[1].iconUrl)
        assertEquals("FDroidMirror", results[1].developer)
        assertFalse(results[1].isTrusted)
    }

    @Test
    fun defaultStoreCatalogExactLeanBundleMembershipsAndExclusions() {
        val seen = HashSet<String>()
        val removed = setOf(
            "com.zzkko",
            "com.alibaba.aliexpresshd",
            "com.vorwerk.cookidoo",
            "air.com.myheritage.mobile",
            "com.spotify.music",
            "com.camerasideas.instashot",
            "com.duolingo",
            "life.channel.accurate.local.weather.forecast",
            "com.tfs.app",
            "com.mercadopago.wallet",
            "com.mercadolibre",
            "com.santander.app",
            "com.zonaprop.app"
        )

        for (meta in DefaultStoreCatalog.CATALOG) {
            val app = meta.app
            assertTrue("invalid pkg: ${app.packageName}", PlayStoreCatalog.isValidPackageName(app.packageName))
            assertTrue("duplicate pkg: ${app.packageName}", seen.add(app.packageName))
            assertFalse("never offered: ${app.packageName}", app.packageName in PlayStoreCatalog.NEVER_OFFERED)
            assertFalse("browser forbidden: ${app.packageName}", app.packageName in PolicyManager.KNOWN_BROWSER_PACKAGES)
            assertFalse("removed/excluded app present: ${app.packageName}", app.packageName in removed)
            assertTrue("valid tier: ${app.tier}", app.tier in 1..3)
            assertEquals("bundle matches meta: ${app.packageName}", meta.bundle, app.bundle)
        }

        assertEquals(
            setOf(
                "tfilon.tfilon",
                "com.lionscribe.hebdate",
                "net.sf.times",
                "org.breezyweather",
                "com.gitlab.mudlej.MjPdfReader",
                "com.google.android.inputmethod.latin",
                "in.krosbits.musicolet",
                "org.chabad.tehillim",
                "ru.zdevs.zarchiver",
                "com.google.android.apps.translate"
            ),
            DefaultStoreCatalog.packagesInBundle(DefaultStoreCatalog.ProfileBundle.KOSHER).toSet()
        )
        assertEquals(
            setOf(
                "com.waze",
                "com.ubercab",
                "com.tranzmate",
                "com.unicell.pangoandroid",
                "com.thetransitapp.droid",
                "com.pcentra.ravkavonlinemobile",
                "co.hopon.client",
                "com.gettaxi.android",
                "air.com.cellogroup.Cellopark"
            ),
            DefaultStoreCatalog.packagesInBundle(DefaultStoreCatalog.ProfileBundle.NIVUT).toSet()
        )
        assertEquals(PlayStoreCatalog.ACCESS_NO_WEB, DefaultStoreCatalog.META_BY_PKG["com.waze"]?.app?.access)
        assertEquals(
            setOf("fm.jewishmusic.application", "com.lomdaat.apps.music", "app.tfs.music"),
            DefaultStoreCatalog.packagesInBundle(DefaultStoreCatalog.ProfileBundle.MUSIC).toSet()
        )
        assertEquals(
            setOf(
                "com.google.android.gm",
                "com.google.android.apps.dynamite",
                "com.google.android.apps.docs",
                "com.google.android.keep",
                "com.google.android.apps.tachyon",
                "com.google.android.apps.adm"
            ),
            DefaultStoreCatalog.packagesInBundle(DefaultStoreCatalog.ProfileBundle.COMPLETE).toSet()
        )
        assertEquals(
            setOf("com.whatsapp"),
            DefaultStoreCatalog.packagesInBundle(DefaultStoreCatalog.ProfileBundle.WHATSAPP).toSet()
        )

        val catalogOnly = DefaultStoreCatalog.packagesInBundle(DefaultStoreCatalog.ProfileBundle.CATALOG_ONLY).toSet()
        assertTrue("com.akylas.documentscanner" in catalogOnly)
        assertTrue("de.ph1b.audiobook" in catalogOnly)
        assertTrue("com.alert.meserhadash" in catalogOnly)
        assertTrue("org.fossify.voicerecorder" in catalogOnly)
        assertTrue("org.fossify.notes" in catalogOnly)
        assertTrue("com.google.android.projection.gearhead" in catalogOnly)
        // Android Auto must NOT be auto-included in any curated mode
        for (mode in listOf(
            PlayStoreCatalog.MODE_KOSHER,
            PlayStoreCatalog.MODE_KOSHER_NIVUT,
            PlayStoreCatalog.MODE_KOSHER_MUSIC,
            PlayStoreCatalog.MODE_KOSHER_NIVUT_MUSIC,
            PlayStoreCatalog.MODE_COMPLETE_NO_WA,
            PlayStoreCatalog.MODE_COMPLETE
        )) {
            val effective = PlayStoreCatalog.effective(mode, DefaultStoreCatalog.APPS, emptyList()).map { it.packageName }
            assertFalse("Android Auto leaked into $mode", "com.google.android.projection.gearhead" in effective)
        }
        assertEquals(10, PlayStoreCatalog.effective(PlayStoreCatalog.MODE_KOSHER, DefaultStoreCatalog.APPS, emptyList()).size)
        assertEquals(19, PlayStoreCatalog.effective(PlayStoreCatalog.MODE_KOSHER_NIVUT, DefaultStoreCatalog.APPS, emptyList()).size)
        assertEquals(13, PlayStoreCatalog.effective(PlayStoreCatalog.MODE_KOSHER_MUSIC, DefaultStoreCatalog.APPS, emptyList()).size)
        assertEquals(22, PlayStoreCatalog.effective(PlayStoreCatalog.MODE_KOSHER_NIVUT_MUSIC, DefaultStoreCatalog.APPS, emptyList()).size)
        assertEquals(28, PlayStoreCatalog.effective(PlayStoreCatalog.MODE_COMPLETE_NO_WA, DefaultStoreCatalog.APPS, emptyList()).size)
        assertEquals(29, PlayStoreCatalog.effective(PlayStoreCatalog.MODE_COMPLETE, DefaultStoreCatalog.APPS, emptyList()).size)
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
