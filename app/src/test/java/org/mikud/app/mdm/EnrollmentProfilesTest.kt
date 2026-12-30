package org.mikud.app.mdm

import android.os.UserManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mikud.app.mdm.EnrollmentProfiles.NetworkMode

/** Pure JVM tests for the 6 selectable profiles (plus non-selectable grace; base_minima excluded). */
class EnrollmentProfilesTest {

    private val p1 get() = EnrollmentProfiles.byId(EnrollmentProfiles.PROFILE_NO_INTERNET)!!
    private val p2 get() = EnrollmentProfiles.byId(EnrollmentProfiles.PROFILE_SELECTED_APPS)!!
    private val p3 get() = EnrollmentProfiles.byId(EnrollmentProfiles.PROFILE_FILTERED_DNS)!!
    private val pKosher get() = EnrollmentProfiles.byId(EnrollmentProfiles.PROFILE_KOSHER)!!
    private val pWork get() = EnrollmentProfiles.byId(EnrollmentProfiles.PROFILE_WORK)!!
    private val pLite get() = EnrollmentProfiles.byId(EnrollmentProfiles.PROFILE_LITE)!!
    private val grace get() = EnrollmentProfiles.byId(EnrollmentProfiles.PROFILE_GRACE)!!

    @Test
    fun haySeisPerfilesElegibles_sinBaseMinima_yLaGraciaNoLoEs() {
        assertEquals(
            listOf(
                EnrollmentProfiles.PROFILE_NO_INTERNET,
                EnrollmentProfiles.PROFILE_SELECTED_APPS,
                EnrollmentProfiles.PROFILE_FILTERED_DNS,
                EnrollmentProfiles.PROFILE_KOSHER,
                EnrollmentProfiles.PROFILE_WORK,
                EnrollmentProfiles.PROFILE_LITE
            ),
            EnrollmentProfiles.SELECTABLE.map { it.id }
        )
        assertFalse(grace.selectable)
        assertFalse(EnrollmentProfiles.isSelectable("base_minima"))
        assertEquals(EnrollmentProfiles.ALL.size, EnrollmentProfiles.ALL.map { it.id }.toSet().size)
    }

    @Test
    fun perfilesDeTienda_usanDnsFilterYSuModoDeTiendaCorrespondiente() {
        assertEquals(NetworkMode.DNS_FILTER, p3.network)
        assertEquals(PlayStoreCatalog.MODE_CLOSED, p3.storeMode)

        assertEquals(NetworkMode.DNS_FILTER, pKosher.network)
        assertEquals(PlayStoreCatalog.MODE_KOSHER, pKosher.storeMode)
        assertEquals(EmbeddedBrowserDetector.MODE_STANDARD, pKosher.iabMode)
        assertTrue(pKosher.allowGoogleAccount)

        assertEquals(NetworkMode.DNS_FILTER, pWork.network)
        assertEquals(PlayStoreCatalog.MODE_WORK, pWork.storeMode)
        assertEquals(EmbeddedBrowserDetector.MODE_STANDARD, pWork.iabMode)

        assertEquals(NetworkMode.DNS_FILTER, pLite.network)
        assertEquals(PlayStoreCatalog.MODE_LITE, pLite.storeMode)
        assertEquals(EmbeddedBrowserDetector.MODE_STANDARD, pLite.iabMode)

        for (p in listOf(p3, pKosher, pWork, pLite, grace)) {
            assertEquals(true, p.switches["mapsBlockMedia"])
            assertEquals(true, p.switches["chromePolicyEnabled"])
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
    fun cuentaGoogle_modoEstrictoEnLosPerfilesQueCortanInternet() {
        assertEquals(true, p1.switches["googleAccountBlockStrict"])
        assertEquals(true, p2.switches["googleAccountBlockStrict"])
        assertEquals(false, grace.switches["googleAccountBlockStrict"])
        for (p in EnrollmentProfiles.ALL) assertEquals(true, p.switches["googleAccountWebBlocked"])
    }

    @Test
    fun anclaje_yVpn_bloqueadosSiempre() {
        for (p in EnrollmentProfiles.ALL) {
            assertEquals(true, p.restrictions[UserManager.DISALLOW_CONFIG_TETHERING])
            assertEquals(true, p.restrictions[UserManager.DISALLOW_CONFIG_VPN])
            assertEquals(true, p.restrictions[UserManager.DISALLOW_FACTORY_RESET])
        }
    }

    @Test
    fun instalacion_segunInterruptorDePin_yLibreEnLaGracia() {
        for (p in EnrollmentProfiles.SELECTABLE) {
            assertTrue(EnrollmentProfiles.installRestrictionsBlocked(p, offlineInstallRequiresPin = true))
            assertFalse(EnrollmentProfiles.installRestrictionsBlocked(p, offlineInstallRequiresPin = false))
        }
        assertFalse(EnrollmentProfiles.installRestrictionsBlocked(grace, offlineInstallRequiresPin = true))
        assertTrue(EnrollmentProfiles.DEFAULT_OFFLINE_INSTALL_REQUIRES_PIN)
        for (p in EnrollmentProfiles.ALL) {
            for (r in EnrollmentProfiles.INSTALL_RESTRICTIONS) assertNull(p.restrictions[r])
        }
    }

    @Test
    fun idsViejos_soloLlamadasYBaseMinima_migranAPerfil1() {
        for (old in listOf("solo_llamadas", "base_minima")) {
            assertEquals(EnrollmentProfiles.PROFILE_NO_INTERNET, EnrollmentProfiles.byId(old)?.id)
        }
        assertNull(EnrollmentProfiles.byId("inexistente"))
        assertNull(EnrollmentProfiles.byId(null))
    }

    @Test
    fun altaPorQr_aceptaLosSeisElegibles_yRechazaBaseMinimaYGracia() {
        assertEquals(EnrollmentProfiles.PROFILE_SELECTED_APPS, EnrollmentProfiles.provisioningProfileFor("apps_con_internet"))
        assertEquals(EnrollmentProfiles.PROFILE_FILTERED_DNS, EnrollmentProfiles.provisioningProfileFor("internet_filtrado"))
        assertEquals(EnrollmentProfiles.PROFILE_NO_INTERNET, EnrollmentProfiles.provisioningProfileFor("sin_internet"))
        assertEquals(EnrollmentProfiles.PROFILE_KOSHER, EnrollmentProfiles.provisioningProfileFor("kosher_estricto"))
        assertEquals(EnrollmentProfiles.PROFILE_WORK, EnrollmentProfiles.provisioningProfileFor("trabajo"))
        assertEquals(EnrollmentProfiles.PROFILE_LITE, EnrollmentProfiles.provisioningProfileFor("lite"))
        assertEquals(EnrollmentProfiles.PROFILE_GRACE, EnrollmentProfiles.provisioningProfileFor("base_minima"))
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
