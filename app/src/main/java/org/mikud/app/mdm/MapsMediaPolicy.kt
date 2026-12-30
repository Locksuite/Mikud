package org.mikud.app.mdm

import android.content.Context
import org.mikud.app.MikudApplication
import org.mikud.app.util.PrefsHelper
import java.util.Locale

/**
 * Network (DNS) blocking of **Google Maps photos, thumbnails, and Street View**, without breaking
 * the map itself, streets, satellite tiles, routing, GPS, search, or business hours.
 *
 * Blocks ONLY specific photo/panorama subdomains, leaving intact `maps.google.com`,
 * `maps.googleapis.com`, `maps.gstatic.com`, `mt*.google.com`, `mts*.google.com`,
 * `khm*.google.com`, `khms*.google.com`, `places.googleapis.com`, `directions.googleapis.com`,
 * as well as `googleusercontent.com`, `ggpht.com`, `play-lh.googleusercontent.com`, Drive/Docs,
 * and Gmail inline attachments.
 *
 * In `MikudVpnService.handleDnsQuery()` this runs AFTER custom `FORCE_BLOCK` / `FORCE_ALLOW`
 * rules and BEFORE `WhitelistCatalog.INFRASTRUCTURE`.
 */
object MapsMediaPolicy {

    const val KEY_ENABLED = "maps_block_photos"

    /**
     * 101 exact Google/partner CDN subdomains serving ONLY Maps photos, thumbnails, Street View
     * panoramas, and hotel search photos.
     */
    val BLOCK_DOMAINS: List<String> = listOf(
        // 1. Place, business, review, avatar, and video photos in Google Maps (54 hosts)
        "lh0.googleusercontent.com",
        "lh1.googleusercontent.com",
        "lh2.googleusercontent.com",
        "lh3.googleusercontent.com",
        "lh4.googleusercontent.com",
        "lh5.googleusercontent.com",
        "lh6.googleusercontent.com",
        "lh7.googleusercontent.com",
        "lh8.googleusercontent.com",
        "lh9.googleusercontent.com",
        "lh1.ggpht.com",
        "lh2.ggpht.com",
        "lh3.ggpht.com",
        "lh4.ggpht.com",
        "lh5.ggpht.com",
        "lh6.ggpht.com",
        "lh1.google.com",
        "lh2.google.com",
        "lh3.google.com",
        "lh4.google.com",
        "lh5.google.com",
        "lh6.google.com",
        "gp0.googleusercontent.com",
        "gp1.googleusercontent.com",
        "gp2.googleusercontent.com",
        "gp3.googleusercontent.com",
        "gp4.googleusercontent.com",
        "gp5.googleusercontent.com",
        "gp6.googleusercontent.com",
        "gp3.ggpht.com",
        "gp4.ggpht.com",
        "gp5.ggpht.com",
        "gp6.ggpht.com",
        "gm1.ggpht.com",
        "gm2.ggpht.com",
        "gm3.ggpht.com",
        "gm4.ggpht.com",
        "gm1.googleusercontent.com",
        "gm2.googleusercontent.com",
        "gm3.googleusercontent.com",
        "gm4.googleusercontent.com",
        "geo0.ggpht.com",
        "geo1.ggpht.com",
        "geo2.ggpht.com",
        "geo3.ggpht.com",
        "geo0.googleusercontent.com",
        "geo1.googleusercontent.com",
        "geo2.googleusercontent.com",
        "geo3.googleusercontent.com",
        "gz0.googleusercontent.com",
        "gz1.googleusercontent.com",
        "gz2.googleusercontent.com",
        "photos-ugc.l.googleusercontent.com",
        "fife.usercontent.google.com",
        // 2. Street View, 360 panoramas, and Immersive View 3D (31 hosts)
        "streetviewpixels-pa.googleapis.com",
        "streetviewpixels.googleapis.com",
        "streetviewpixels-pa.clients6.google.com",
        "streetviewpixels.clients6.google.com",
        "cbks0.google.com",
        "cbks1.google.com",
        "cbks2.google.com",
        "cbks3.google.com",
        "cbk0.google.com",
        "cbk1.google.com",
        "cbk2.google.com",
        "cbk3.google.com",
        "cbks0.googleapis.com",
        "cbks1.googleapis.com",
        "cbks2.googleapis.com",
        "cbks3.googleapis.com",
        "cbk0.googleapis.com",
        "cbk1.googleapis.com",
        "cbk2.googleapis.com",
        "cbk3.googleapis.com",
        "cbks0.clients6.google.com",
        "cbks1.clients6.google.com",
        "cbks2.clients6.google.com",
        "cbks3.clients6.google.com",
        "cbk0.clients6.google.com",
        "cbk1.clients6.google.com",
        "cbk2.clients6.google.com",
        "cbk3.clients6.google.com",
        "mw1.google.com",
        "mw2.google.com",
        "arvr.google.com",
        // 3. Licensed thumbnails / Knowledge Graph / videos in Maps (12 hosts)
        "t0.gstatic.com",
        "t1.gstatic.com",
        "t2.gstatic.com",
        "t3.gstatic.com",
        "encrypted-tbn0.gstatic.com",
        "encrypted-tbn1.gstatic.com",
        "encrypted-tbn2.gstatic.com",
        "encrypted-tbn3.gstatic.com",
        "encrypted-vtbn0.gstatic.com",
        "encrypted-vtbn1.gstatic.com",
        "encrypted-vtbn2.gstatic.com",
        "encrypted-vtbn3.gstatic.com",
        // 4. Photo-only hotel partner CDNs returned in Google Maps searches (4 hosts)
        "xx.bstatic.com",
        "q-xx.bstatic.com",
        "images.trvl-media.com",
        "static.cupid.travel"
    )

    private val BLOCKED_IMAGE_DOMAIN_SET: Set<String> = BLOCK_DOMAINS.toHashSet()

    fun isEffectivelyActive(
        enabled: Boolean,
        mikudSuspended: Boolean = false,
        offlineRomMode: Boolean = false
    ): Boolean = enabled && !mikudSuspended && !offlineRomMode

    fun isBlockedImageDomain(domain: String?): Boolean {
        if (domain.isNullOrEmpty()) return false
        val norm = domain.trim().lowercase(Locale.ROOT).trimEnd('.')
        if (norm.isEmpty()) return false
        if (norm in BLOCKED_IMAGE_DOMAIN_SET) return true
        var dot = norm.indexOf('.')
        while (dot >= 0 && dot + 1 < norm.length) {
            if (norm.substring(dot + 1) in BLOCKED_IMAGE_DOMAIN_SET) return true
            dot = norm.indexOf('.', dot + 1)
        }
        return false
    }

    fun isEnabled(context: Context): Boolean = try {
        MikudApplication.isStorageUnlocked(context) &&
            PrefsHelper.getMdmPrefs(context).getBoolean(KEY_ENABLED, false)
    } catch (_: Throwable) {
        false
    }

    fun setEnabled(context: Context, value: Boolean) {
        try {
            PrefsHelper.getMdmPrefs(context).edit().putBoolean(KEY_ENABLED, value).apply()
        } catch (_: Throwable) {}
    }
}
