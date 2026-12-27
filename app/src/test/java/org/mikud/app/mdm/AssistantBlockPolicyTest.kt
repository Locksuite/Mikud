package org.mikud.app.mdm

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AssistantBlockPolicyTest {

    @Test
    fun `blocks standalone Gemini Assistant and Bixby apps`() {
        assertTrue(AssistantBlockPolicy.shouldBlock("com.google.android.apps.bard", null))
        assertTrue(AssistantBlockPolicy.shouldBlock("com.google.android.apps.googleassistant", "Main"))
        assertTrue(AssistantBlockPolicy.shouldBlock("com.samsung.android.bixby.agent", "BixbyHome"))
        assertTrue(AssistantBlockPolicy.shouldBlock("com.samsung.android.visionintelligence", "Vision"))
    }

    @Test
    fun `blocks Circle to Search Assistant Gemini and Lens overlays in googlequicksearchbox`() {
        val pkg = AssistantBlockPolicy.PKG_GOOGLE_SEARCH
        assertTrue(AssistantBlockPolicy.shouldBlock(pkg, "com.google.android.apps.search.omnient.host.OmnientActivity"))
        assertTrue(AssistantBlockPolicy.shouldBlock(pkg, "com.google.android.apps.gsa.staticplugins.opa.OpaActivity"))
        assertTrue(AssistantBlockPolicy.shouldBlock(pkg, "com.google.android.apps.search.assistant.surfaces.voice.robin.RobinActivity"))
        assertTrue(AssistantBlockPolicy.shouldBlock(pkg, "com.google.android.apps.lens.LensActivity"))
        assertTrue(AssistantBlockPolicy.shouldBlock(pkg, "com.google.android.apps.search.googleapp.activity.GoogleAppActivity"))
    }

    @Test
    fun `allows sign-in permissions and unrelated apps`() {
        val pkg = AssistantBlockPolicy.PKG_GOOGLE_SEARCH
        assertFalse(AssistantBlockPolicy.shouldBlock(pkg, "com.google.android.apps.gsa.account.AccountPickerActivity"))
        assertFalse(AssistantBlockPolicy.shouldBlock(pkg, "com.google.android.apps.gsa.permissions.GrantPermissionsActivity"))
        assertFalse(AssistantBlockPolicy.shouldBlock(pkg, "android.widget.FrameLayout"))
        assertFalse(AssistantBlockPolicy.shouldBlock(pkg, ""))
        assertFalse(AssistantBlockPolicy.shouldBlock("com.whatsapp", "com.whatsapp.HomeActivity"))
    }
}
