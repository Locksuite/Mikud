package org.mikud.app.mdm

import java.util.Locale

/**
 * Pure Layer 3 policy for blocking Google Assistant, Gemini, Circle to Search,
 * Google Lens, and Bixby overlays without breaking Google sign-in or permissions.
 *
 * Complements `UserManager.DISALLOW_CONTENT_CAPTURE` (Android 10+) and
 * `no_assist_content` / `DISALLOW_ASSIST_CONTENT` (Android 15+) so gesture/home-button
 * web search cannot bypass browser or IAB restrictions.
 */
object AssistantBlockPolicy {

    const val PREF_KEY = "block_assistant"
    const val FIELD_NAME = "blockAssistant"
    const val DEFAULT_ENABLED = false

    const val PKG_GOOGLE_SEARCH = "com.google.android.googlequicksearchbox"

    val ALWAYS_BLOCKED_PACKAGES: Set<String> = setOf(
        "com.google.android.apps.bard",             // Gemini standalone
        "com.google.android.apps.googleassistant",  // Google Assistant standalone
        "com.samsung.android.bixby.agent",          // Bixby
        "com.samsung.android.visionintelligence"    // Bixby Vision
    )

    val CANDIDATE_PACKAGES: Set<String> = ALWAYS_BLOCKED_PACKAGES + PKG_GOOGLE_SEARCH

    // Safe exclusions inside googlequicksearchbox (never break sign-in or permissions).
    private val SAFE_CLASS_TOKENS: List<String> = listOf(
        "account",
        "signin",
        "sign_in",
        "login",
        "permission",
        "oauth",
        "auth",
        "credential",
        "grantpermissions"
    )

    // Search, Assistant, Circle to Search, Gemini, and Lens screens/overlays.
    private val BLOCKED_GOOGLE_APP_TOKENS: List<String> = listOf(
        "omnient",          // Circle to Search
        "opa",              // Google Assistant overlay
        "robin",            // Gemini inside Google app
        "assistant",
        "bard",
        "lens",
        "voiceinteraction",
        "search.googleapp",
        "searchactivity",
        "velvet.ui.velvetactivity",
        "discover",
        "feed",
        "nowoverlay"
    )

    fun isCandidatePackage(pkg: String?): Boolean =
        pkg != null && pkg in CANDIDATE_PACKAGES

    fun shouldBlock(pkg: String?, activityClass: String?): Boolean {
        if (pkg.isNullOrBlank()) return false
        if (pkg in ALWAYS_BLOCKED_PACKAGES) return true
        if (pkg != PKG_GOOGLE_SEARCH) return false

        val cls = activityClass?.trim()?.lowercase(Locale.ROOT).orEmpty()
        if (cls.isEmpty()) return false

        if (cls.startsWith("android.widget.") ||
            cls.startsWith("android.view.") ||
            cls.startsWith("androidx.")
        ) {
            return false
        }

        if (SAFE_CLASS_TOKENS.any { cls.contains(it) }) {
            return false
        }

        return BLOCKED_GOOGLE_APP_TOKENS.any { cls.contains(it) }
    }
}
