package org.mikud.app.mdm

import android.os.UserManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mikud.app.mdm.EnrollmentProfiles.NetworkMode
import org.mikud.app.mdm.EnrollmentProfiles.Track

/** Pure JVM tests for the 2-track / lean modular selectable profiles (plus non-selectable grace; base_minima excluded). */
class EnrollmentProfilesTest {

    private val p1 get() = EnrollmentProfiles.byId(EnrollmentProfiles.PROFILE_NO_INTERNET)!!
    private val p2 get() = EnrollmentProfiles.byId(EnrollmentProfiles.PROFILE_SELECTED_APPS)!!
    private val p3 get() = EnrollmentProfiles.byId(EnrollmentProfiles.PROFILE_FILTERED_DNS)!!
    private val pKosher get() = EnrollmentProfiles.byId(EnrollmentProfiles.PROFILE_KOSHER)!!
    private val pKosherNivut get() = EnrollmentProfiles.byId(EnrollmentProfiles.PROFILE_KOSHER_NIVUT)!!
    private val pKosherMusic get() = EnrollmentProfiles.byId(EnrollmentProfiles.PROFILE_KOSHER_MUSIC)!!
    private val pKosherNivutMusic get() = EnrollmentProfiles.byId(EnrollmentProfiles.PROFILE_KOSHER_NIVUT_MUSIC)!!
    private val pCompleteNoWa get() = EnrollmentProfiles.byId(EnrollmentProfiles.PROFILE_COMPLETE_NO_WA)!!
    private val pComplete get() = EnrollmentProfiles.byId(EnrollmentProfiles.PROFILE_COMPLETE)!!
    private val pCustom get() = EnrollmentProfiles.byId(EnrollmentProfiles.PROFILE_CUSTOM_STORE)!!
    private val grace get() = EnrollmentProfiles.byId(EnrollmentProfiles.PROFILE_GRACE)!!

    @Test
    fun perfilesElegiblesEnDosTracks_sinBaseMinima_yLaGraciaNoLoEs() {
        assertEquals(
            listOf(
                EnrollmentProfiles.PROFILE_NO_INTERNET,
                EnrollmentProfiles.PROFILE_SELECTED_APPS,
                EnrollmentProfiles.PROFILE_KOSHER,
                EnrollmentProfiles.PROFILE_KOSHER_NIVUT,
                EnrollmentProfiles.PROFILE_KOSHER_MUSIC,
                EnrollmentProfiles.PROFILE_KOSHER_NIVUT_MUSIC,
                EnrollmentProfiles.PROFILE_COMPLETE_NO_WA,
                EnrollmentProfiles.PROFILE_COMPLETE,
                EnrollmentProfiles.PROFILE_CUSTOM_STORE
            ),
            EnrollmentProfiles.SELECTABLE.map { it.id }
        )
        assertEquals(
            listOf(EnrollmentProfiles.PROFILE_NO_INTERNET, EnrollmentProfiles.PROFILE_SELECTED_APPS),
            EnrollmentProfiles.OPEN_INSTALL_PROFILES.map { it.id }
        )
        assertEquals(
            listOf(
                EnrollmentProfiles.PROFILE_KOSHER,
                EnrollmentProfiles.PROFILE_KOSHER_NIVUT,
                EnrollmentProfiles.PROFILE_KOSHER_MUSIC,
                EnrollmentProfiles.PROFILE_KOSHER_NIVUT_MUSIC,
                EnrollmentProfiles.PROFILE_COMPLETE_NO_WA,
                EnrollmentProfiles.PROFILE_COMPLETE,
                EnrollmentProfiles.PROFILE_CUSTOM_STORE
            ),
            EnrollmentProfiles.LOCKED_STORE_PROFILES.map { it.id }
        )
        assertFalse(p3.selectable)
        assertFalse(EnrollmentProfiles.isSelectable(EnrollmentProfiles.PROFILE_FILTERED_DNS))
        assertFalse(grace.selectable)
        assertFalse(EnrollmentProfiles.isSelectable("base_minima"))
        assertEquals(EnrollmentProfiles.ALL.size, EnrollmentProfiles.ALL.map { it.id }.toSet().size)
    }

    @Test
    fun perfilesDeTienda_usanDnsFilterYTrackLockedStore() {
        assertEquals(Track.OPEN_INSTALLS, p1.track)
        assertEquals(Track.OPEN_INSTALLS, p2.track)
        for (p in listOf(p3, pKosher, pKosherNivut, pKosherMusic, pKosherNivutMusic, pCompleteNoWa, pComplete, pCustom)) {
            assertEquals("Track for ${p.id}", Track.LOCKED_STORE, p.track)
            assertEquals("Network for ${p.id}", NetworkMode.DNS_FILTER, p.network)
            assertTrue("Google account for ${p.id}", p.allowGoogleAccount)
        }

        assertEquals(PlayStoreCatalog.MODE_CLOSED, p3.storeMode)
        assertEquals(PlayStoreCatalog.MODE_KOSHER, pKosher.storeMode)
        assertEquals(PlayStoreCatalog.MODE_KOSHER_NIVUT, pKosherNivut.storeMode)
        assertEquals(PlayStoreCatalog.MODE_KOSHER_MUSIC, pKosherMusic.storeMode)
        assertEquals(PlayStoreCatalog.MODE_KOSHER_NIVUT_MUSIC, pKosherNivutMusic.storeMode)
        assertEquals(PlayStoreCatalog.MODE_COMPLETE_NO_WA, pCompleteNoWa.storeMode)
        assertEquals(PlayStoreCatalog.MODE_COMPLETE, pComplete.storeMode)
        assertEquals(PlayStoreCatalog.MODE_CUSTOM, pCustom.storeMode)

        assertEquals(EmbeddedBrowserDetector.MODE_STANDARD, pKosher.iabMode)
        assertEquals(EmbeddedBrowserDetector.MODE_STANDARD, pKosherNivut.iabMode)
        assertEquals(EmbeddedBrowserDetector.MODE_STANDARD, pKosherMusic.iabMode)
        assertEquals(EmbeddedBrowserDetector.MODE_STANDARD, pKosherNivutMusic.iabMode)
        assertEquals(EmbeddedBrowserDetector.MODE_STANDARD, pCompleteNoWa.iabMode)
        assertEquals(EmbeddedBrowserDetector.MODE_STANDARD, pComplete.iabMode)
        assertEquals(EmbeddedBrowserDetector.MODE_STANDARD, pCustom.iabMode)
    }

    @Test
    fun defaultsEstrictosKosher_chromeOff_kioskOff_hageziOn_appBlocksOn_soloWaStatusYChannels() {
        val expectedHagezi = setOf("nsfw", "gambling", "doh-vpn-proxy-bypass", "fake", "pro.mini")
        val expectedPerApp = setOf(
            PerAppInternetBlockPolicy.PULSAR_FREE,
            PerAppInternetBlockPolicy.PULSAR_PRO,
            PerAppInternetBlockPolicy.SUBWAY_SURFERS,
            PerAppInternetBlockPolicy.INSHOT
        )

        for (p in EnrollmentProfiles.ALL) {
            // Chrome policy off, browsers suspended, kiosk off
            assertEquals("chromePolicyEnabled in ${p.id}", false, p.switches["chromePolicyEnabled"])
            assertEquals("chromeWhitelistOnly in ${p.id}", false, p.switches["chromeWhitelistOnly"])
            assertEquals("browsersSuspended in ${p.id}", true, p.switches["browsersSuspended"])
            assertEquals("kioskLockTask in ${p.id}", false, p.switches["kioskLockTask"])

            // WhatsApp: ONLY Status & Channels ON; other 4 OFF
            assertEquals("whatsappBlockStatus in ${p.id}", true, p.switches["whatsappBlockStatus"])
            assertEquals("whatsappBlockChannels in ${p.id}", true, p.switches["whatsappBlockChannels"])
            assertEquals("whatsappBlockMedia in ${p.id}", false, p.switches["whatsappBlockMedia"])
            assertEquals("whatsappBlockGroupLinks in ${p.id}", false, p.switches["whatsappBlockGroupLinks"])
            assertEquals("whatsappBlockVideoGif in ${p.id}", false, p.switches["whatsappBlockVideoGif"])
            assertEquals("whatsappBlockExternalVideoIntents in ${p.id}", false, p.switches["whatsappBlockExternalVideoIntents"])

            // All other specific app blocks ON
            assertEquals("mapsBlockMedia in ${p.id}", true, p.switches["mapsBlockMedia"])
            assertEquals("spotifyBlockMedia in ${p.id}", true, p.switches["spotifyBlockMedia"])
            assertEquals("sheinImagesBlocked in ${p.id}", true, p.switches["sheinImagesBlocked"])
            assertEquals("aliExpressImagesBlocked in ${p.id}", true, p.switches["aliExpressImagesBlocked"])
            assertEquals("cookidooImagesBlocked in ${p.id}", true, p.switches["cookidooImagesBlocked"])
            assertEquals("myHeritageImagesBlocked in ${p.id}", true, p.switches["myHeritageImagesBlocked"])
            assertEquals("geminiMessagesBlocked in ${p.id}", true, p.switches["geminiMessagesBlocked"])
            assertEquals("contactPhotoPickerBlocked in ${p.id}", true, p.switches["contactPhotoPickerBlocked"])
            assertEquals("gifsBlocked in ${p.id}", true, p.switches["gifsBlocked"])
            assertEquals("blockAssistant in ${p.id}", true, p.switches["blockAssistant"])
            assertEquals("googleAccountWebBlocked in ${p.id}", true, p.switches["googleAccountWebBlocked"])
            assertEquals("blockPopularRestricted in ${p.id}", true, p.switches["blockPopularRestricted"])
            assertEquals("adBlockingEnabled in ${p.id}", true, p.switches["adBlockingEnabled"])

            // HaGeZi ON (master + all 5 categories incl. NSFW)
            assertTrue("hageziAutoUpdate in ${p.id}", p.hageziAutoUpdate)
            assertEquals("hageziCategories keys in ${p.id}", expectedHagezi, p.hageziCategories.keys)
            assertTrue("all hagezi categories ON in ${p.id}", p.hageziCategories.values.all { it })

            // Per-app internet blocks & Canva suspended
            assertEquals("perAppInternetBlocked in ${p.id}", expectedPerApp, p.perAppInternetBlocked.toSet())
            assertTrue("Canva suspended in ${p.id}", EnrollmentProfiles.PKG_CANVA in p.suspendedPackages)
        }
    }

    @Test
    fun perfil1_sinInternet_sinCuentaGoogle() {
        assertEquals(NetworkMode.NONE, p1.network)
        assertFalse(p1.allowGoogleAccount)
        assertTrue(p1.blocksInternet)
    }

    @Test
    fun perfil2_lista_conCuentaGoogle_yListaDeFabricaGmailYWaze() {
        assertEquals(NetworkMode.ALLOWLIST, p2.network)
        assertTrue(p2.allowGoogleAccount)
        assertEquals(setOf("com.google.android.gm", "com.waze"), EnrollmentProfiles.DEFAULT_INTERNET_APPS)
        assertEquals(false, p2.restrictions[UserManager.DISALLOW_MODIFY_ACCOUNTS])
    }

    @Test
    fun gracia_abierta() {
        assertEquals(NetworkMode.OPEN, grace.network)
        assertFalse(grace.blocksInternet)
    }

    @Test
    fun reglaFija_navegadoresBloqueadosEnTodosLosPerfilesYEnLaGracia() {
        for (p in EnrollmentProfiles.ALL) {
            assertEquals("browsersSuspended en ${p.id}", true, p.switches["browsersSuspended"])
            assertEquals("iabFinderEnabled en ${p.id}", true, p.switches["iabFinderEnabled"])
            assertEquals("iabFinderSimulation en ${p.id}", false, p.switches["iabFinderSimulation"])
            assertEquals(false, p.switches["systemWebViewSuspended"])
            assertEquals(false, p.switches["internetBlocked"])
        }
        assertEquals(EmbeddedBrowserDetector.MODE_STRICT, p1.iabMode)
        assertEquals(EmbeddedBrowserDetector.MODE_STRICT, p2.iabMode)
        assertEquals(EmbeddedBrowserDetector.MODE_STRICT, p3.iabMode)
        assertEquals(EmbeddedBrowserDetector.MODE_STRICT, grace.iabMode)
    }

    @Test
    fun instalacion_abiertaPorDefectoEnTrack1_ySiempreBloqueadaEnTrack2() {
        assertFalse(EnrollmentProfiles.DEFAULT_OFFLINE_INSTALL_REQUIRES_PIN)
        for (p in EnrollmentProfiles.OPEN_INSTALL_PROFILES) {
            assertFalse("Track 1 ${p.id} default open", EnrollmentProfiles.installRestrictionsBlocked(p, offlineInstallRequiresPin = false))
            assertTrue("Track 1 ${p.id} PIN lock", EnrollmentProfiles.installRestrictionsBlocked(p, offlineInstallRequiresPin = true))
        }
        for (p in EnrollmentProfiles.LOCKED_STORE_PROFILES) {
            assertTrue("Track 2 ${p.id} always locked", EnrollmentProfiles.installRestrictionsBlocked(p, offlineInstallRequiresPin = false))
            assertTrue("Track 2 ${p.id} always locked", EnrollmentProfiles.installRestrictionsBlocked(p, offlineInstallRequiresPin = true))
        }
        assertFalse(EnrollmentProfiles.installRestrictionsBlocked(grace, offlineInstallRequiresPin = true))
        for (p in EnrollmentProfiles.ALL) {
            for (r in EnrollmentProfiles.INSTALL_RESTRICTIONS) assertNull(p.restrictions[r])
        }
    }

    @Test
    fun idsViejos_migranCorrectamente() {
        for (old in listOf("solo_llamadas", "base_minima")) {
            assertEquals(EnrollmentProfiles.PROFILE_NO_INTERNET, EnrollmentProfiles.byId(old)?.id)
        }
        assertEquals(EnrollmentProfiles.PROFILE_KOSHER_NIVUT_MUSIC, EnrollmentProfiles.byId("trabajo")?.id)
        assertEquals(EnrollmentProfiles.PROFILE_COMPLETE, EnrollmentProfiles.byId("lite")?.id)
        assertEquals(EnrollmentProfiles.PROFILE_COMPLETE, EnrollmentProfiles.byId("completo")?.id)
        assertEquals(EnrollmentProfiles.PROFILE_FILTERED_DNS, EnrollmentProfiles.byId("dns_filtrado")?.id)
        assertNull(EnrollmentProfiles.byId("inexistente"))
        assertNull(EnrollmentProfiles.byId(null))
    }

    @Test
    fun altaPorQr_aceptaLosElegiblesYLeyendaVieja_yRechazaBaseMinimaYGracia() {
        assertEquals(EnrollmentProfiles.PROFILE_SELECTED_APPS, EnrollmentProfiles.provisioningProfileFor("apps_con_internet"))
        assertEquals(EnrollmentProfiles.PROFILE_GRACE, EnrollmentProfiles.provisioningProfileFor("internet_filtrado"))
        assertEquals(EnrollmentProfiles.PROFILE_GRACE, EnrollmentProfiles.provisioningProfileFor("dns_filtrado"))
        assertEquals(EnrollmentProfiles.PROFILE_NO_INTERNET, EnrollmentProfiles.provisioningProfileFor("sin_internet"))
        assertEquals(EnrollmentProfiles.PROFILE_KOSHER, EnrollmentProfiles.provisioningProfileFor("kosher_estricto"))
        assertEquals(EnrollmentProfiles.PROFILE_KOSHER_NIVUT, EnrollmentProfiles.provisioningProfileFor("kosher_nivut"))
        assertEquals(EnrollmentProfiles.PROFILE_KOSHER_MUSIC, EnrollmentProfiles.provisioningProfileFor("kosher_musica"))
        assertEquals(EnrollmentProfiles.PROFILE_KOSHER_NIVUT_MUSIC, EnrollmentProfiles.provisioningProfileFor("kosher_nivut_musica"))
        assertEquals(EnrollmentProfiles.PROFILE_KOSHER_NIVUT_MUSIC, EnrollmentProfiles.provisioningProfileFor("trabajo"))
        assertEquals(EnrollmentProfiles.PROFILE_COMPLETE_NO_WA, EnrollmentProfiles.provisioningProfileFor("completo_sin_wa"))
        assertEquals(EnrollmentProfiles.PROFILE_COMPLETE, EnrollmentProfiles.provisioningProfileFor("completo"))
        assertEquals(EnrollmentProfiles.PROFILE_COMPLETE, EnrollmentProfiles.provisioningProfileFor("lite"))
        assertEquals(EnrollmentProfiles.PROFILE_CUSTOM_STORE, EnrollmentProfiles.provisioningProfileFor("tienda_personalizada"))
        assertEquals(EnrollmentProfiles.PROFILE_GRACE, EnrollmentProfiles.provisioningProfileFor("base_minima"))
        assertEquals(EnrollmentProfiles.PROFILE_GRACE, EnrollmentProfiles.provisioningProfileFor("solo_llamadas"))
        assertEquals(EnrollmentProfiles.PROFILE_GRACE, EnrollmentProfiles.provisioningProfileFor(null))
        assertEquals(EnrollmentProfiles.PROFILE_GRACE, EnrollmentProfiles.provisioningProfileFor("gracia"))
    }

    @Test
    fun ningunPerfilBloqueaElAltaPorQr() {
        for (p in EnrollmentProfiles.ALL) assertTrue(EnrollmentProfiles.pendientesDeAlta(p.id).isEmpty())
    }

    @Test
    fun networkMode_claves() {
        for (m in NetworkMode.entries) assertEquals(m, NetworkMode.fromKey(m.key))
        assertNull(NetworkMode.fromKey("x"))
        assertNull(NetworkMode.fromKey(null))
    }
}
