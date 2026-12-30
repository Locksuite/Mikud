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
 * Guards launcher icon, stealth mode, and Android 13 (QEMAY-QM01 / MediaTek) invariants:
 *  - Strictly ONE `<activity-alias>` (`.LauncherAlias`), declared strictly AFTER `LoginActivity`.
 *  - No secondary launcher aliases (`.GoogleVerifyLauncherAlias`, `.StoreLauncherAlias`).
 *  - `.LauncherAlias` references `@xml/shortcuts` and `res/xml/shortcuts.xml` exists and is valid.
 *  - `DashboardActivity` declares its own `android:taskAffinity` so hiding `.LauncherAlias` never kills it.
 *  - `<application>` and `.LauncherAlias` reference `@mipmap/` icons.
 *  - Adaptive icon and logo XMLs contain no `<aapt:attr>` gradients, and PNGs exist in all 5 densities.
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
    fun singleLauncherAliasAppearsStrictlyAfterLoginActivityWithShortcuts() {
        val manifest = File(repoRoot(), "app/src/main/AndroidManifest.xml")
        assertTrue("Manifest not found at ${manifest.absolutePath}", manifest.isFile)
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(manifest)
        val app = doc.getElementsByTagName("application").item(0) as Element

        val seenActivities = HashSet<String>()
        val aliases = mutableListOf<Element>()
        val children = app.childNodes
        for (i in 0 until children.length) {
            val node = children.item(i)
            if (node.nodeType != Node.ELEMENT_NODE) continue
            val el = node as Element
            when (el.tagName) {
                "activity" -> seenActivities.add(el.getAttribute("android:name"))
                "activity-alias" -> {
                    val name = el.getAttribute("android:name")
                    val target = el.getAttribute("android:targetActivity")
                    assertTrue(
                        "activity-alias $name must appear AFTER its targetActivity $target in AndroidManifest.xml",
                        target in seenActivities
                    )
                    aliases.add(el)
                }
            }
        }
        assertEquals("Expected strictly 1 activity-alias entry", 1, aliases.size)
        val launcherAlias = aliases.single()
        assertEquals(".LauncherAlias", launcherAlias.getAttribute("android:name"))
        assertEquals(".ui.auth.LoginActivity", launcherAlias.getAttribute("android:targetActivity"))

        val metaNodes = launcherAlias.getElementsByTagName("meta-data")
        var hasShortcutsMeta = false
        for (i in 0 until metaNodes.length) {
            val meta = metaNodes.item(i) as Element
            if (meta.getAttribute("android:name") == "android.app.shortcuts" &&
                meta.getAttribute("android:resource") == "@xml/shortcuts"
            ) {
                hasShortcutsMeta = true
            }
        }
        assertTrue(".LauncherAlias must declare android.app.shortcuts -> @xml/shortcuts", hasShortcutsMeta)

        val rawManifest = manifest.readText()
        assertFalse("Removed alias .GoogleVerifyLauncherAlias must not appear", rawManifest.contains(".GoogleVerifyLauncherAlias"))
        assertFalse("Removed alias .StoreLauncherAlias must not appear", rawManifest.contains(".StoreLauncherAlias"))
    }

    @Test
    fun dashboardActivityHasDedicatedTaskAffinity() {
        val manifest = File(repoRoot(), "app/src/main/AndroidManifest.xml")
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(manifest)
        val activities = doc.getElementsByTagName("activity")
        var dashboardAffinity: String? = null
        for (i in 0 until activities.length) {
            val el = activities.item(i) as Element
            if (el.getAttribute("android:name") == ".ui.dashboard.DashboardActivity") {
                dashboardAffinity = el.getAttribute("android:taskAffinity")
            }
        }
        assertEquals("org.mikud.app.dashboard", dashboardAffinity)
    }

    @Test
    fun staticShortcutsXmlDeclaresStoreAndGoogleVerify() {
        val shortcutsFile = File(repoRoot(), "app/src/main/res/xml/shortcuts.xml")
        assertTrue("Missing res/xml/shortcuts.xml", shortcutsFile.isFile)
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(shortcutsFile)
        val shortcuts = doc.getElementsByTagName("shortcut")
        val ids = mutableSetOf<String>()
        for (i in 0 until shortcuts.length) {
            val el = shortcuts.item(i) as Element
            ids.add(el.getAttribute("android:shortcutId"))
        }
        assertTrue("shortcuts.xml must include mikud_store_static", "mikud_store_static" in ids)
        assertTrue("shortcuts.xml must include google_verify_static", "google_verify_static" in ids)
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
        val drawables = listOf(
            "ic_launcher_background.xml",
            "ic_launcher_foreground.xml",
            "ic_launcher_monochrome.xml",
            "ic_logo.xml",
            "ic_store_app_fg.xml",
            "ic_google_verify_fg.xml"
        )
        for (name in drawables) {
            val text = File(res, "drawable/$name").readText()
            assertFalse("$name must not contain <aapt:attr> gradient", text.contains("aapt:attr"))
        }
    }
}
