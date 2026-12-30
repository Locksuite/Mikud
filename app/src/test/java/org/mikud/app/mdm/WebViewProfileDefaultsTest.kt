package org.mikud.app.mdm

import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WebViewProfileDefaultsTest {

    @Test
    fun defaultProfileBlockedPackagesIncluyeWazeConReglasCore() {
        val pkgs = WebViewPolicy.DEFAULT_PROFILE_BLOCKED_PACKAGES
        assertTrue(pkgs.contains("com.waze"))
        for (pkg in pkgs) {
            assertNotNull("Falta CORE_DOMAINS en WebViewPolicy para $pkg", WebViewPolicy.getCoreDomainsFor(pkg))
        }
    }

    @Test
    fun liberarPropiedadEnTiendasConservaBloqueoWaze() {
        val waze = "com.waze"
        val ownedAfterRelease = emptySet<String>()
        val currentlyBlocked = setOf(waze)

        // Cuando ninguna tienda tiene ownership sobre Waze, reconciliar sin pedir "noweb"
        // jamás desbloquea Waze.
        val playPlan = PlayStoreCatalog.planWebBlocks(
            desired = emptySet(),
            currentlyBlocked = currentlyBlocked,
            owned = ownedAfterRelease
        )
        assertFalse(playPlan.toUnblock.contains(waze))
    }

    @Test
    fun exactAllowedGoogleHosts_permiteSoloHostsExactosSinAbrirPortales() {
        assertTrue(WebViewPolicy.EXACT_ALLOWED_GOOGLE_HOSTS == setOf("google.com", "www.google.com"))
        assertFalse(WebViewPolicy.isGloballyBlacklisted("google.com"))
        assertFalse(WebViewPolicy.isGloballyBlacklisted("www.google.com"))
        for (portal in listOf(
            "images.google.com", "news.google.com", "translate.google.com",
            "video.google.com", "discover.google.com", "lens.google.com",
            "gemini.google.com", "search.google.com", "sites.google.com",
            "script.google.com", "books.google.com", "shopping.google.com",
            "scholar.google.com", "trends.google.com", "bard.google.com"
        )) {
            assertTrue("Portal $portal debe seguir bloqueado", WebViewPolicy.isGloballyBlacklisted(portal))
        }
    }
}
