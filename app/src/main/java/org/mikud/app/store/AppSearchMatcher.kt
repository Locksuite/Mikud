package org.mikud.app.store

import org.mikud.app.mdm.PlayStoreCatalog
import java.net.URI
import java.net.URLDecoder
import java.text.Normalizer
import java.util.Locale

/**
 * Pure Kotlin fuzzy & normalized app search matcher and Play Store URL/package extractor.
 * Handles diacritics ("Ualá" -> "uala"), separators ("Mercado Pago" <-> "mercadopago", "Rav-Kav" <-> "ravkav"),
 * multi-token queries ("ajdut kosher"), and pasted Google Play links.
 */
object AppSearchMatcher {

    fun normalize(text: String?): String {
        if (text.isNullOrBlank()) return ""
        val nfd = Normalizer.normalize(text, Normalizer.Form.NFD)
        return nfd
            .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
            .lowercase(Locale.ROOT)
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    fun compact(text: String?): String {
        val norm = normalize(text)
        if (norm.isEmpty()) return ""
        return norm.replace(Regex("[\\s\\-_./:]+"), "")
    }

    fun matches(query: String?, vararg fields: String?): Boolean {
        val normQuery = normalize(query)
        if (normQuery.isEmpty()) return true
        val compactQuery = compact(normQuery)
        val tokens = normQuery.split(" ").filter { it.isNotEmpty() }

        val normFields = fields.mapNotNull { f -> normalize(f).takeIf { it.isNotEmpty() } }
        if (normFields.isEmpty()) return false
        val combined = normFields.joinToString(" ")
        val combinedCompact = compact(combined)

        if (compactQuery.isNotEmpty() && combinedCompact.contains(compactQuery)) return true
        if (tokens.all { tok ->
                val tokCompact = compact(tok)
                combined.contains(tok) || (tokCompact.isNotEmpty() && combinedCompact.contains(tokCompact))
            }
        ) {
            return true
        }
        return false
    }

    /**
     * Extracts a valid Android package name either directly or from a Google Play URL (`?id=<pkg>`).
     * Returns `null` if the input is just a plain name/search query.
     */
    fun extractPackageFromInput(raw: String?): String? {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty()) return null

        if (trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true) ||
            trimmed.contains("play.google.com", ignoreCase = true)
        ) {
            val candidateUrl = if (trimmed.startsWith("http", ignoreCase = true)) trimmed else "https://$trimmed"
            val idParam = try {
                val uri = URI(candidateUrl)
                uri.rawQuery?.split("&")?.firstNotNullOfOrNull { pair ->
                    val parts = pair.split("=", limit = 2)
                    if (parts.size == 2 && parts[0] == "id") {
                        URLDecoder.decode(parts[1], "UTF-8").trim()
                    } else null
                }
            } catch (_: Throwable) {
                Regex("[?&]id=([a-zA-Z0-9._]+)").find(trimmed)?.groupValues?.getOrNull(1)
            }
            return idParam?.takeIf { PlayStoreCatalog.isValidPackageName(it) }
        }

        return trimmed.takeIf { PlayStoreCatalog.isValidPackageName(it) }
    }
}
