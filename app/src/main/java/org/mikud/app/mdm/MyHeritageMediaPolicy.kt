package org.mikud.app.mdm

import java.util.Locale

/**
 * Pure DNS policy (no Android dependencies) to block family tree photos, historical scans,
 * AI galleries, and user-uploaded media in **MyHeritage** (`air.com.myheritage.mobile`).
 *
 * Intentionally preserves `cf.mhcache.com`, root `mhcache.com`, and `www.myheritage.com`
 * because they serve JS/CSS required for family tree records, login, and navigation.
 */
object MyHeritageMediaPolicy {

    const val PREF_KEY = "myheritage_images_blocked"
    const val PACKAGE_NAME = "air.com.myheritage.mobile"
    const val DEFAULT_ENABLED = false

    val BLOCKED_DOMAINS: Set<String> = setOf(
        "sites-cf.mhcache.com",
        "myheritageimages.com",
        "media.myheritage.com",
        "photos.myheritage.com",
        "mh-site-files-5c53d6a9947c.s3.amazonaws.com"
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
        if (norm.isEmpty()) return false
        if (norm == "cf.mhcache.com" || norm.endsWith(".cf.mhcache.com") || norm == "mhcache.com") {
            return false
        }
        if (norm in BLOCKED_DOMAINS) return true
        for (i in BLOCKED_SUFFIXES.indices) {
            if (norm.endsWith(BLOCKED_SUFFIXES[i])) return true
        }
        return false
    }
}
