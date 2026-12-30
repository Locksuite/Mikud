package org.mikud.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import org.w3c.dom.Node
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Guards against the Android 13 (QEMAY-QM01 / MediaTek) missing launcher icon regression:
 *  - Every `<activity-alias>` must be declared strictly AFTER its `targetActivity`.
 *  - `<application>` and every launcher activity/alias must reference `@mipmap/` icons.
 *  - Adaptive icon XMLs must exist without `<aapt:attr>` gradients, and PNGs must exist in all 5 densities.
 */
class AndroidManifestTest {

    private fun repoRoot(): File {
        val cwd = File(System.getProperty("user.dir") ?: ".")
        return when {
            File(cwd, "app/src/main/AndroidManifest.xml").isFile -> cwd
            File(cwd, "src/main/AndroidManifest.xml").isFile -> cwd.parentFile
            else -> cwd
        }
    }

    @Test
    fun activityAliasesAppearStrictlyAfterTheirTargetActivity() {
        val manifest = File(repoRoot(), "app/src/main/AndroidManifest.xml")
        assertTrue("Manifest not found at ${manifest.absolutePath}", manifest.isFile)
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(manifest)
        val app = doc.getElementsByTagName("application").item(0) as Element

        val seenActivities = HashSet<String>()
        val children = app.childNodes
        var aliasCount = 0
        for (i in 0 until children.length) {
            val node = children.item(i)
            if (node.nodeType != Node.ELEMENT_NODE) continue
            val el = node as Element
            when (el.tagName) {
                "activity" -> seenActivities.add(el.getAttribute("android:name"))
                "activity-alias" -> {
                    aliasCount++
                    val name = el.getAttribute("android:name")
                    val target = el.getAttribute("android:targetActivity")
                    assertTrue(
                        "activity-alias $name must appear AFTER its targetActivity $target in AndroidManifest.xml",
                        target in seenActivities
                    )
                }
            }
        }
        assertTrue("Expected at least 3 activity-alias entries", aliasCount >= 3)
    }

    @Test
    fun applicationAndLauncherAliasesUseMipmapIcons() {
        val manifest = File(repoRoot(), "app/src/main/AndroidManifest.xml")
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(manifest)
        val app = doc.getElementsByTagName("application").item(0) as Element

        assertEquals("@mipmap/ic_launcher", app.getAttribute("android:icon"))
        assertEquals("@mipmap/ic_launcher_round", app.getAttribute("android:roundIcon"))

        val aliases = doc.getElementsByTagName("activity-alias")
        for (i in 0 until aliases.length) {
            val el = aliases.item(i) as Element
            val name = el.getAttribute("android:name")
            val icon = el.getAttribute("android:icon")
            val roundIcon = el.getAttribute("android:roundIcon")
            assertTrue("$name icon must use @mipmap/ (got $icon)", icon.startsWith("@mipmap/"))
            assertTrue("$name roundIcon must use @mipmap/ (got $roundIcon)", roundIcon.startsWith("@mipmap/"))
        }
    }

    @Test
    fun mipmapPngAndAdaptiveIconsExistWithoutGradients() {
        val res = File(repoRoot(), "app/src/main/res")
        val densities = listOf("mipmap-mdpi", "mipmap-hdpi", "mipmap-xhdpi", "mipmap-xxhdpi", "mipmap-xxxhdpi")
        val pngNames = listOf("ic_launcher.png", "ic_launcher_round.png", "ic_store_app.png", "ic_google_verify_app.png")
        for (d in densities) {
            for (name in pngNames) {
                val f = File(res, "$d/$name")
                assertTrue("Missing $d/$name", f.isFile && f.length() > 100L)
            }
            assertFalse("Stale ic_launcher.webp should be removed from $d", File(res, "$d/ic_launcher.webp").exists())
            assertFalse("Stale ic_launcher_round.webp should be removed from $d", File(res, "$d/ic_launcher_round.webp").exists())
        }
        val anydpi = listOf("ic_launcher.xml", "ic_launcher_round.xml", "ic_store_app.xml", "ic_google_verify_app.xml")
        for (name in anydpi) {
            val f = File(res, "mipmap-anydpi-v26/$name")
            assertTrue("Missing mipmap-anydpi-v26/$name", f.isFile)
        }
        val fgFiles = listOf("ic_launcher_background.xml", "ic_launcher_foreground.xml", "ic_launcher_monochrome.xml", "ic_store_app_fg.xml", "ic_google_verify_fg.xml")
        for (name in fgFiles) {
            val text = File(res, "drawable/$name").readText()
            assertFalse("$name must not contain <aapt:attr> gradient", text.contains("aapt:attr"))
        }
    }
}
