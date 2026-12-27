package org.mikud.app.mdm

import java.util.Locale

/**
 * Pure DNS policy (zero Android dependencies) for blocking images and videos
 * in the native **SHEIN** and **AliExpress** apps.
 *
 * Blocks only subdomains dedicated exclusively to product photos and videos,
 * keeping HTML, JS, CSS, font, and API hosts intact so browsing, searching,
 * cart, and checkout continue working without collateral breakage.
 */
object ShopAppsNoImagesPolicy {

    const val PREF_SHEIN = "shein_images_blocked"
    const val FIELD_SHEIN = "sheinImagesBlocked"
    const val DEFAULT_SHEIN = false

    const val PREF_ALIEXPRESS = "aliexpress_images_blocked"
    const val FIELD_ALIEXPRESS = "aliExpressImagesBlocked"
    const val DEFAULT_ALIEXPRESS = false

    /**
     * SHEIN subdomains used exclusively for images and videos.
     * Excludes `m/il/us/www/api-service.shein.com` and `common/cjs/sheinm/sheinh5/shein/sheinsz/sc/armor.ltwebstatic.com`.
     */
    val SHEIN_BLOCKED_MEDIA_DOMAINS: List<String> = listOf(
        "img.ltwebstatic.com",
        "video.ltwebstatic.com",
        "imgholder.ltwebstatic.com",
        "img.shein.com",
        "video.shein.com"
    )

    /**
     * AliExpress subdomains used exclusively for images and videos.
     * Excludes `assets.aliexpress-media.com`, `pdp.aliexpress-media.com`,
     * `assets/g/at.alicdn.com`, and root domains (`aliexpress-media.com`, `alicdn.com`).
     */
    val ALIEXPRESS_BLOCKED_MEDIA_DOMAINS: List<String> = listOf(
        "ae-pic-a1.aliexpress-media.com",
        "ae-pic-a2.aliexpress-media.com",
        "ae-pic-a3.aliexpress-media.com",
        "ae-pic-a4.aliexpress-media.com",
        "video.aliexpress-media.com",
        "ae01.alicdn.com",
        "ae02.alicdn.com",
        "ae03.alicdn.com",
        "ae04.alicdn.com",
        "ae05.alicdn.com",
        "img.alicdn.com",
        "gw.alicdn.com",
        "sc01.alicdn.com",
        "sc02.alicdn.com",
        "sc03.alicdn.com",
        "sc04.alicdn.com",
        "cbu01.alicdn.com",
        "cloud.video.taobao.com",
        "video.alibaba.com"
    )

    private val SHEIN_SET: Set<String> = SHEIN_BLOCKED_MEDIA_DOMAINS.toHashSet()
    private val SHEIN_SUFFIXES: List<String> = SHEIN_BLOCKED_MEDIA_DOMAINS.map { ".$it" }

    private val ALIEXPRESS_SET: Set<String> = ALIEXPRESS_BLOCKED_MEDIA_DOMAINS.toHashSet()
    private val ALIEXPRESS_SUFFIXES: List<String> = ALIEXPRESS_BLOCKED_MEDIA_DOMAINS.map { ".$it" }

    fun isEffectivelyActive(
        switchEnabled: Boolean,
        mikudSuspended: Boolean = false,
        isRomOffline: Boolean = false
    ): Boolean = switchEnabled && !mikudSuspended && !isRomOffline

    fun isSheinBlockedMediaDomain(domain: String?): Boolean {
        if (domain.isNullOrEmpty()) return false
        val norm = domain.trim().lowercase(Locale.ROOT).trimEnd('.')
        if (norm.isEmpty()) return false
        if (!norm.endsWith("ltwebstatic.com") && !norm.endsWith("shein.com")) return false
        if (norm in SHEIN_SET) return true
        for (i in SHEIN_SUFFIXES.indices) {
            if (norm.endsWith(SHEIN_SUFFIXES[i])) return true
        }
        if (norm.endsWith(".ltwebstatic.com")) {
            val sub = norm.removeSuffix(".ltwebstatic.com").substringAfterLast('.')
            if (sub.startsWith("video") || sub.startsWith("img")) return true
        }
        return false
    }

    fun isAliExpressBlockedMediaDomain(domain: String?): Boolean {
        if (domain.isNullOrEmpty()) return false
        val norm = domain.trim().lowercase(Locale.ROOT).trimEnd('.')
        if (norm.isEmpty()) return false
        if (!norm.endsWith("aliexpress-media.com") &&
            !norm.endsWith("alicdn.com") &&
            !norm.endsWith("taobao.com") &&
            !norm.endsWith("alibaba.com")
        ) {
            return false
        }
        if (norm in ALIEXPRESS_SET) return true
        for (i in ALIEXPRESS_SUFFIXES.indices) {
            if (norm.endsWith(ALIEXPRESS_SUFFIXES[i])) return true
        }
        if (norm.endsWith(".aliexpress-media.com")) {
            val sub = norm.removeSuffix(".aliexpress-media.com").substringAfterLast('.')
            if (sub.startsWith("ae-pic-") || sub.startsWith("video")) return true
        }
        return false
    }
}
