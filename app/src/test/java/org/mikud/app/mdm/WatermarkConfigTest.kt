package org.mikud.app.mdm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mikud.app.mdm.EnrollmentProfiles.NetworkMode
import org.mikud.app.mdm.WatermarkConfig.Reason
import org.mikud.app.mdm.WatermarkConfig.Size

class WatermarkConfigTest {

    @Test
    fun `Size enum scales and fromId fallback`() {
        assertEquals(0.80f, Size.SMALL.scale, 0.0001f)
        assertEquals(1.0f, Size.MEDIUM.scale, 0.0001f)
        assertEquals(1.30f, Size.LARGE.scale, 0.0001f)

        assertEquals(Size.SMALL, Size.fromId("small"))
        assertEquals(Size.SMALL, Size.fromId("SMALL"))
        assertEquals(Size.MEDIUM, Size.fromId("medium"))
        assertEquals(Size.LARGE, Size.fromId("large"))
        assertEquals(Size.MEDIUM, Size.fromId(null))
        assertEquals(Size.MEDIUM, Size.fromId(""))
        assertEquals(Size.MEDIUM, Size.fromId("unknown"))
    }

    @Test
    fun `evaluateEligibility allows fully locked device`() {
        val res = WatermarkConfig.evaluateEligibility(
            isDeviceOwner = true,
            suspended = false,
            browsersSuspended = true,
            tempInstallActive = false,
            networkMode = NetworkMode.ALLOWLIST,
            installAppsBlocked = true,
            unknownSourcesBlocked = true
        )
        assertTrue(res.allowed)
        assertEquals(Reason.OK, res.reason)
    }

    @Test
    fun `evaluateEligibility allows NONE networkMode even without install blocks`() {
        val res = WatermarkConfig.evaluateEligibility(
            isDeviceOwner = true,
            suspended = false,
            browsersSuspended = true,
            tempInstallActive = false,
            networkMode = NetworkMode.NONE,
            installAppsBlocked = false,
            unknownSourcesBlocked = false
        )
        assertTrue(res.allowed)
        assertEquals(Reason.OK, res.reason)
    }

    @Test
    fun `evaluateEligibility rejects each ineligible condition with exact reason`() {
        assertEquals(
            Reason.NOT_DEVICE_OWNER,
            WatermarkConfig.evaluateEligibility(false, false, true, false, NetworkMode.NONE, true, true).reason
        )
        assertEquals(
            Reason.SUSPENDED,
            WatermarkConfig.evaluateEligibility(true, true, true, false, NetworkMode.NONE, true, true).reason
        )
        assertEquals(
            Reason.BROWSERS_NOT_SUSPENDED,
            WatermarkConfig.evaluateEligibility(true, false, false, false, NetworkMode.NONE, true, true).reason
        )
        assertEquals(
            Reason.TEMP_INSTALL_ACTIVE,
            WatermarkConfig.evaluateEligibility(true, false, true, true, NetworkMode.NONE, true, true).reason
        )
        assertEquals(
            Reason.INSTALL_NOT_BLOCKED,
            WatermarkConfig.evaluateEligibility(true, false, true, false, NetworkMode.OPEN, false, true).reason
        )
        assertEquals(
            Reason.UNKNOWN_SOURCES_NOT_BLOCKED,
            WatermarkConfig.evaluateEligibility(true, false, true, false, NetworkMode.DNS_FILTER, true, false).reason
        )
        assertFalse(
            WatermarkConfig.evaluateEligibility(true, false, true, false, NetworkMode.ALLOWLIST, true, false).allowed
        )
    }
}
