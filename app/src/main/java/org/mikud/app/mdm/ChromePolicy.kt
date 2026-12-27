package org.mikud.app.mdm

import java.security.MessageDigest
import java.util.Locale

/**
 * Pure policy for managed Google Chrome configurations applied via Device Owner.
 *
 * Chrome on Android reads its Managed Configurations from
 * `DevicePolicyManager.setApplicationRestrictions(admin, "com.android.chrome", bundle)`.
 *
 * Note: in Android Managed Configurations, `URLBlocklist` and `URLAllowlist` are strings
 * containing a serialized JSON array (e.g. `["*","evil.example"]`), not `String[]`.
 */
object ChromePolicy {

    val CHROME_PACKAGES: List<String> = listOf(
        "com.android.chrome",
        "com.chrome.beta"
    )

    const val SAMSUNG_BROWSER_PACKAGE = "com.sec.android.app.sbrowser"

    const val PREF_ENABLED = "chrome_do_policy_enabled"
    const val FIELD_ENABLED = "chromePolicyEnabled"
    const val DEFAULT_ENABLED = false

    const val PREF_WHITELIST_ONLY = "chrome_do_whitelist_only"
    const val FIELD_WHITELIST_ONLY = "chromeWhitelistOnly"
    const val DEFAULT_WHITELIST_ONLY = false

    const val PREF_SUSPENDED_SBROWSER_BY_CHROME_POLICY = "chrome_suspended_sbrowser"

    const val KEY_FORCE_SAFE_SEARCH = "ForceGoogleSafeSearch"
    const val KEY_FORCE_YOUTUBE_RESTRICT = "ForceYouTubeRestrict"
    const val KEY_DISABLE_SAFE_BROWSING_PROCEED = "DisableSafeBrowsingProceedAnyway"
    const val KEY_SAFE_BROWSING_LEVEL = "SafeBrowsingProtectionLevel"
    const val KEY_INCOGNITO_AVAILABILITY = "IncognitoModeAvailability"
    const val KEY_DNS_OVER_HTTPS_MODE = "DnsOverHttpsMode"
    const val KEY_URL_BLOCKLIST = "URLBlocklist"
    const val KEY_URL_ALLOWLIST = "URLAllowlist"

    const val YOUTUBE_RESTRICT_STRICT = 2
    const val SAFE_BROWSING_STANDARD = 1
    const val INCOGNITO_DISABLED = 1
    const val DOH_MODE_OFF = "off"

    const val MAX_BLOCKLIST_ITEMS = 250
    const val MAX_ALLOWLIST_ITEMS = 400

    private val SAFE_PATTERN_RE = Regex("^[a-z0-9.*:/_-]+$")

    data class Spec(
        val active: Boolean,
        val forceGoogleSafeSearch: Boolean = false,
        val forceYouTubeRestrict: Int = 0,
        val disableSafeBrowsingProceedAnyway: Boolean = false,
        val safeBrowsingProtectionLevel: Int = 0,
        val incognitoModeAvailability: Int = 0,
        val dnsOverHttpsMode: String = "",
        val urlBlocklist: List<String> = emptyList(),
        val urlAllowlist: List<String> = emptyList()
    ) {
        val urlBlocklistJson: String get() = toJsonArray(urlBlocklist)
        val urlAllowlistJson: String get() = toJsonArray(urlAllowlist)
    }

    fun sanitizePattern(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val norm = raw.trim().lowercase(Locale.ROOT)
        if (norm == "*") return "*"
        val stripped = norm
            .removePrefix("https://")
            .removePrefix("http://")
            .trimEnd('.')
        if (stripped.isEmpty() || stripped.length > 200) return null
        if (stripped.contains("..") || stripped.contains('\\')) return null
        if (!SAFE_PATTERN_RE.matches(stripped)) return null
        val hostPart = stripped.substringBefore('/').removePrefix("*.")
        if (hostPart.isEmpty() || (!hostPart.contains('.') && hostPart != "*")) return null
        return stripped
    }

    fun buildPolicySpec(
        enabled: Boolean,
        whitelistOnly: Boolean,
        blockedDomains: Collection<String> = emptyList(),
        forceBlockedDomains: Collection<String> = emptyList(),
        allowedDomains: Collection<String> = emptyList(),
        forceAllowedDomains: Collection<String> = emptyList(),
        whitelistAllowedDomains: Collection<String> = emptyList()
    ): Spec {
        if (!enabled && !whitelistOnly) {
            return Spec(active = false)
        }

        val blocklist = LinkedHashSet<String>()
        if (whitelistOnly) {
            blocklist.add("*")
        }
        for (domain in forceBlockedDomains) {
            if (blocklist.size >= MAX_BLOCKLIST_ITEMS) break
            sanitizePattern(domain)?.let { blocklist.add(it) }
        }
        for (domain in blockedDomains) {
            if (blocklist.size >= MAX_BLOCKLIST_ITEMS) break
            sanitizePattern(domain)?.let { blocklist.add(it) }
        }

        val allowlist = LinkedHashSet<String>()
        for (domain in forceAllowedDomains) {
            if (allowlist.size >= MAX_ALLOWLIST_ITEMS) break
            sanitizePattern(domain)?.let { allowlist.add(it) }
        }
        if (whitelistOnly) {
            for (domain in allowedDomains) {
                if (allowlist.size >= MAX_ALLOWLIST_ITEMS) break
                sanitizePattern(domain)?.let { allowlist.add(it) }
            }
            for (domain in whitelistAllowedDomains) {
                if (allowlist.size >= MAX_ALLOWLIST_ITEMS) break
                sanitizePattern(domain)?.let { allowlist.add(it) }
            }
        }

        return Spec(
            active = true,
            forceGoogleSafeSearch = true,
            forceYouTubeRestrict = YOUTUBE_RESTRICT_STRICT,
            disableSafeBrowsingProceedAnyway = true,
            safeBrowsingProtectionLevel = SAFE_BROWSING_STANDARD,
            incognitoModeAvailability = INCOGNITO_DISABLED,
            dnsOverHttpsMode = DOH_MODE_OFF,
            urlBlocklist = blocklist.toList(),
            urlAllowlist = allowlist.toList()
        )
    }

    fun shouldSuspendSamsungBrowser(
        chromePolicyEnabled: Boolean,
        chromeWhitelistOnly: Boolean,
        mikudSuspended: Boolean
    ): Boolean = (chromePolicyEnabled || chromeWhitelistOnly) && !mikudSuspended

    fun toJsonArray(items: List<String>): String {
        if (items.isEmpty()) return "[]"
        val sb = StringBuilder(items.size * 24 + 2)
        sb.append('[')
        for ((idx, item) in items.withIndex()) {
            if (idx > 0) sb.append(',')
            sb.append('"')
            for (ch in item) {
                when (ch) {
                    '"' -> sb.append("\\\"")
                    '\\' -> sb.append("\\\\")
                    else -> if (ch.code >= 0x20) sb.append(ch)
                }
            }
            sb.append('"')
        }
        sb.append(']')
        return sb.toString()
    }

    fun configFingerprint(spec: Spec): String {
        val canonical = buildString {
            append(spec.active).append('|')
            append(spec.forceGoogleSafeSearch).append('|')
            append(spec.forceYouTubeRestrict).append('|')
            append(spec.disableSafeBrowsingProceedAnyway).append('|')
            append(spec.safeBrowsingProtectionLevel).append('|')
            append(spec.incognitoModeAvailability).append('|')
            append(spec.dnsOverHttpsMode).append('|')
            append(spec.urlBlocklistJson).append('|')
            append(spec.urlAllowlistJson)
        }
        val digest = MessageDigest.getInstance("SHA-256").digest(canonical.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }
}
