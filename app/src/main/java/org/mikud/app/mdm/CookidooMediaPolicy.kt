package org.mikud.app.mdm

import java.util.Locale

/**
 * Pure DNS policy (no Android dependencies) to block recipe photos and videos in
 * **Cookidoo / Thermomix** (`com.vorwerk.cookidoo`).
 *
 * Recipe text, ingredients, steps, JS/CSS/fonts, and API hosts (`cookidoo.*`,
 * `*.tmmobile.vorwerk-digital.com`) remain intact.
 */
object CookidooMediaPolicy {

    const val PREF_KEY = "cookidoo_images_blocked"
    const val PACKAGE_NAME = "com.vorwerk.cookidoo"
    const val DEFAULT_ENABLED = false

    val BLOCKED_DOMAINS: Set<String> = setOf(
        "assets.tmecosys.com",
        "media.tmecosys.com",
        "videos.tmecosys.com"
    )

    private val BLOCKED_SUFFIXES: List<String> = BLOCKED_DOMAINS.map { ".$it" }

    fun isEffectivelyActive(
        enabled: Boolean,
        mikudSuspended: Boolean = false,
        offlineRomMode: Boolean = false
    ): Boolean = enabled && !mikudSuspended && !offlineRomMode

    fun isBlockedMediaDomain(domain: String?): Boolean {
        if (domain.isNullOrBlank()) return false
        val norm = domain.trim().lowercase(Locale.ROOT).trimEnd('.')
        if (norm.isEmpty() || !norm.endsWith("tmecosys.com")) return false
        if (norm in BLOCKED_DOMAINS) return true
        for (i in BLOCKED_SUFFIXES.indices) {
            if (norm.endsWith(BLOCKED_SUFFIXES[i])) return true
        }
        return false
    }
}
