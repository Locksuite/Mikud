package org.mikud.app.mdm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SplitApkBundleTest {

    @Test
    fun zipEntrySafetyRejectsZipSlip() {
        assertTrue(SplitApkBundle.isSafeZipEntryName("base.apk"))
        assertTrue(SplitApkBundle.isSafeZipEntryName("splits/config.arm64_v8a.apk"))
        assertFalse(SplitApkBundle.isSafeZipEntryName("../evil.apk"))
        assertFalse(SplitApkBundle.isSafeZipEntryName("/etc/passwd"))
        assertFalse(SplitApkBundle.isSafeZipEntryName("dir\\file.apk"))
        assertFalse(SplitApkBundle.isSafeZipEntryName(""))
    }

    @Test
    fun sessionSplitNameIsFlatAndSafe() {
        val name = SplitApkBundle.sessionSplitName(0, "splits/config.arm64_v8a.apk")
        assertTrue(name.startsWith("00_"))
        assertTrue(name.endsWith(".apk"))
        assertFalse(name.contains("/"))
    }

    @Test
    fun selectSplitsFiltersCompatibleAbiAndDensity() {
        val base = SplitApkBundle.SplitEntryInfo(
            "base.apk",
            10_000L,
            BinaryManifestParser.ManifestInfo("org.example.app", null, null, false, 100L, "1.0", 24),
            emptySet()
        )
        val arm64 = SplitApkBundle.SplitEntryInfo(
            "config.arm64_v8a.apk",
            2_000L,
            BinaryManifestParser.ManifestInfo("org.example.app", "config.arm64_v8a", null, false, 100L, "1.0", 24),
            setOf("arm64-v8a")
        )
        val x86 = SplitApkBundle.SplitEntryInfo(
            "config.x86_64.apk",
            2_000L,
            BinaryManifestParser.ManifestInfo("org.example.app", "config.x86_64", null, false, 100L, "1.0", 24),
            setOf("x86_64")
        )
        val sel = SplitApkBundle.selectSplits(
            entries = listOf(base, arm64, x86),
            expectedPackageName = "org.example.app",
            deviceAbis = listOf("arm64-v8a"),
            deviceDensityDpi = 480,
            deviceLocales = listOf("he-IL"),
            deviceSdk = 34
        )
        assertTrue(sel is SplitApkBundle.SelectionResult.Selected)
        val picked = (sel as SplitApkBundle.SelectionResult.Selected).splits.map { it.entryName }
        assertTrue("base.apk" in picked)
        assertTrue("config.arm64_v8a.apk" in picked)
        assertEquals(false, "config.x86_64.apk" in picked)
    }
}
