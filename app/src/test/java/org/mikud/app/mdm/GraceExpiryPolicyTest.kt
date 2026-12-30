package org.mikud.app.mdm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Grace period closing rules: respect any of the 6 selectable profiles, fallback to Profile 1 otherwise. */
class GraceExpiryPolicyTest {

    @Test
    fun duraTresDias() {
        assertEquals(3L * 24 * 60 * 60 * 1000, GracePeriodManager.GRACE_DURATION_MS)
    }

    @Test
    fun sinEleccion_caeAlPerfil1_comoOmision() {
        val r = GracePeriodManager.resolveExpiryTarget(null)
        assertEquals(EnrollmentProfiles.PROFILE_NO_INTERNET, r.profileId)
        assertTrue(r.isFallback)
    }

    @Test
    fun eleccionValida_seRespeta() {
        for (id in listOf(
            EnrollmentProfiles.PROFILE_NO_INTERNET,
            EnrollmentProfiles.PROFILE_SELECTED_APPS,
            EnrollmentProfiles.PROFILE_KOSHER,
            EnrollmentProfiles.PROFILE_WORK,
            EnrollmentProfiles.PROFILE_LITE,
            EnrollmentProfiles.PROFILE_CUSTOM_STORE
        )) {
            val r = GracePeriodManager.resolveExpiryTarget(id)
            assertEquals(id, r.profileId)
            assertFalse(r.isFallback)
        }
    }

    @Test
    fun eleccionInvalida_gracia_internetFiltrado_baseMinima_oDesconocido_caeAlPerfil1() {
        for (bad in listOf(EnrollmentProfiles.PROFILE_GRACE, EnrollmentProfiles.PROFILE_FILTERED_DNS, "base_minima", "solo_llamadas", "x", "")) {
            val r = GracePeriodManager.resolveExpiryTarget(bad)
            assertEquals(bad, EnrollmentProfiles.PROFILE_NO_INTERNET, r.profileId)
            assertTrue(bad, r.isFallback)
        }
    }

    @Test
    fun recordatorio_unaSolaVez_enLasUltimas24h_ySoloSiNoEligio() {
        val h = 60L * 60 * 1000
        assertTrue(GracePeriodManager.shouldRemindChoice(23 * h, chosen = false, alreadyReminded = false))
        assertFalse(GracePeriodManager.shouldRemindChoice(25 * h, chosen = false, alreadyReminded = false))
        assertFalse(GracePeriodManager.shouldRemindChoice(23 * h, chosen = true, alreadyReminded = false))
        assertFalse(GracePeriodManager.shouldRemindChoice(23 * h, chosen = false, alreadyReminded = true))
        assertFalse(GracePeriodManager.shouldRemindChoice(0L, chosen = false, alreadyReminded = false))
    }

    @Test
    fun graciaDePrimeraConfiguracion_cuandoArranca() {
        assertTrue(GracePeriodManager.shouldStartFirstSetupGrace(false, null, isDeviceOwner = true))
        assertTrue(GracePeriodManager.shouldStartFirstSetupGrace(false, "", isDeviceOwner = true))
        assertTrue(GracePeriodManager.shouldStartFirstSetupGrace(false, "base_minima", isDeviceOwner = true))
        assertFalse(GracePeriodManager.shouldStartFirstSetupGrace(false, "kosher_estricto", isDeviceOwner = true))
        assertFalse(GracePeriodManager.shouldStartFirstSetupGrace(true, null, isDeviceOwner = true))
        assertFalse(GracePeriodManager.shouldStartFirstSetupGrace(false, null, isDeviceOwner = false))
        assertFalse(GracePeriodManager.shouldStartFirstSetupGrace(false, EnrollmentProfiles.PROFILE_NO_INTERNET, true))
        assertFalse(GracePeriodManager.shouldStartFirstSetupGrace(false, EnrollmentProfiles.PROFILE_SELECTED_APPS, true))
    }

    @Test
    fun formatoDelTiempoRestante() {
        val m = 60_000L
        assertEquals("2 d 3 h", ProfileNotifier.formatRemaining((2 * 1440 + 3 * 60) * m))
        assertEquals("5 h 10 min", ProfileNotifier.formatRemaining((5 * 60 + 10) * m))
        assertEquals("12 min", ProfileNotifier.formatRemaining(12 * m))
        assertEquals("0 min", ProfileNotifier.formatRemaining(-5))
    }
}
