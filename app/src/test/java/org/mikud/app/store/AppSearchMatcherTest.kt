package org.mikud.app.store

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppSearchMatcherTest {

    @Test
    fun matchesHandlesDiacriticsSpacingAndMultiToken() {
        assertTrue(AppSearchMatcher.matches("uala", "Ualá", "ar.com.bancar.uala"))
        assertTrue(AppSearchMatcher.matches("mercadopago", "Mercado Pago", "com.mercadopago.wallet"))
        assertTrue(AppSearchMatcher.matches("mercado pago", "MercadoPago", "com.mercadopago.wallet"))
        assertTrue(AppSearchMatcher.matches("ravkav", "Rav-Kav Online", "com.hopon.ravkavonline"))
        assertTrue(AppSearchMatcher.matches("ajdut kosher", "Ajdut Kosher", "com.beatmobile.ak"))
        assertTrue(AppSearchMatcher.matches("kosher ajdut", "Ajdut Kosher", "com.beatmobile.ak"))
        assertTrue(AppSearchMatcher.matches("ארגנטינה", "Mercado Pago", "com.mercadopago.wallet", "ארגנטינה"))
        assertFalse(AppSearchMatcher.matches("telegram", "Mercado Pago", "com.mercadopago.wallet"))
    }

    @Test
    fun extractPackageFromInputHandlesPlayUrlsAndBarePackages() {
        assertEquals(
            "com.mercadopago.wallet",
            AppSearchMatcher.extractPackageFromInput("https://play.google.com/store/apps/details?id=com.mercadopago.wallet&hl=es")
        )
        assertEquals(
            "com.beatmobile.ak",
            AppSearchMatcher.extractPackageFromInput("play.google.com/store/apps/details?id=com.beatmobile.ak")
        )
        assertEquals(
            "ar.com.bancar.uala",
            AppSearchMatcher.extractPackageFromInput("  ar.com.bancar.uala  ")
        )
        assertNull(AppSearchMatcher.extractPackageFromInput("Mercado Pago"))
        assertNull(AppSearchMatcher.extractPackageFromInput("ajdut kosher"))
        assertNull(AppSearchMatcher.extractPackageFromInput("https://example.com/not-play"))
    }

    @Test
    fun parseAptoideSearchJsonFiltersUnsafeAndSortsTrustedFirst() {
        val rawJson = """
            {
              "datalist": {
                "list": [
                  {
                    "package": "com.android.chrome",
                    "name": "Chrome",
                    "icon": "https://pool.img.aptoide.com/a/chrome.png",
                    "developer": {"name": "Google"},
                    "file": {"malware": {"rank": "TRUSTED"}}
                  },
                  {
                    "package": "org.mikud.app",
                    "name": "Mikud",
                    "icon": "https://pool.img.aptoide.com/a/mikud.png",
                    "file": {"malware": {"rank": "TRUSTED"}}
                  },
                  {
                    "package": "com.evil.badapp",
                    "name": "Bad App",
                    "icon": "https://pool.img.aptoide.com/a/bad.png",
                    "file": {"malware": {"rank": "CRITICAL"}}
                  },
                  {
                    "package": "com.warn.app",
                    "name": "Warn App",
                    "icon": "https://pool.img.aptoide.com/a/warn.png",
                    "file": {"malware": {"rank": "WARNING"}}
                  },
                  {
                    "package": "com.unknown.safe",
                    "name": "Unknown Safe",
                    "icon": "http://insecure.example.com/icon.png",
                    "developer": {"name": "Other"},
                    "file": {"malware": {"rank": "UNKNOWN"}}
                  },
                  {
                    "package": "com.mercadopago.wallet",
                    "name": "Mercado Pago",
                    "icon": "https://pool.img.aptoide.com/mp/icon.png",
                    "developer": {"name": "Mercado Libre"},
                    "file": {"malware": {"rank": "TRUSTED"}}
                  }
                ]
              }
            }
        """.trimIndent()

        val hits = PublicStorePolicy.parseAptoideSearchJson(rawJson)
        val byPkg = hits.associateBy { it.packageName }
        assertFalse("com.android.chrome" in byPkg)
        assertFalse("org.mikud.app" in byPkg)
        val mp = byPkg["com.mercadopago.wallet"]
        assertTrue(mp != null && mp.isTrusted)
        assertEquals("https://pool.img.aptoide.com/mp/icon.png", mp?.iconUrl)
        val unk = byPkg["com.unknown.safe"]
        assertTrue(unk != null && !unk.isTrusted)
        assertEquals("", unk?.iconUrl)
    }
}
