package org.mikud.app.dns

import java.util.Locale

/**
 * Result of parsing an imported DNS domain rules `.txt` file.
 */
data class ParsedDomainRules(
    val allowed: Set<String>,
    val blocked: Set<String>,
    val skippedLines: Int,
    val warnings: List<String> = emptyList()
)

/**
 * Pure JVM serializer/parser for custom DNS allow/block rules (`.txt`).
 *
 * Supported format:
 * ```
 * # Mikud DNS rules
 *
 * [ALLOW]
 * example.com
 *
 * [BLOCK]
 * blocked.example.org
 * ```
 * Also accepts inline prefixes (`allow:example.com`, `block:example.com`, `allow example.com`,
 * `block example.com`, `+example.com`, `-example.com`), UTF-8 BOM, comments (`#`, `//`, `;`),
 * blank lines, mixed case, URLs (scheme/path/query/fragment/port stripped), and deduplicates.
 *
 * Safety rules:
 *  - Wildcards (`*`) and invalid hostnames are skipped and counted in [ParsedDomainRules.skippedLines].
 *  - Allowed hosts are validated via [DomainSafety.cleanAndValidateExactOrSafeAllow] (rejects
 *    multi-tenant hosting/CDN bases while allowing exact `google.com` / `www.google.com`).
 *  - If the same domain appears in both allow and block, block wins (fail-closed).
 */
object DomainRuleIo {

    const val HEADER = "# Mikud DNS rules"
    const val SECTION_ALLOW = "[ALLOW]"
    const val SECTION_BLOCK = "[BLOCK]"

    private val DOMAIN_LABEL_REGEX =
        Regex("^[a-z0-9](?:[a-z0-9-]*[a-z0-9])?(?:\\.[a-z0-9](?:[a-z0-9-]*[a-z0-9])?)+$")

    private enum class Section { NONE, ALLOW, BLOCK }

    /** Exports [allowed] and [blocked] sets into a deterministic, human-readable `.txt` string. */
    fun export(allowed: Set<String>, blocked: Set<String>): String {
        val cleanAllowed = allowed.mapNotNull(::cleanHostForExport).toSortedSet()
        val cleanBlocked = blocked.mapNotNull(::cleanHostForExport).toSortedSet()
        // If both sets somehow contain the same domain, keep it only in [BLOCK].
        cleanAllowed.removeAll(cleanBlocked)

        return buildString {
            append(HEADER).append('\n')
            append('\n')
            append(SECTION_ALLOW).append('\n')
            for (domain in cleanAllowed) {
                append(domain).append('\n')
            }
            append('\n')
            append(SECTION_BLOCK).append('\n')
            for (domain in cleanBlocked) {
                append(domain).append('\n')
            }
        }
    }

    /** Parses a `.txt` rules document, validating hosts and returning skipped count + warnings. */
    fun parse(text: String): ParsedDomainRules {
        val withoutBom = text.removePrefix("\uFEFF")
        val allowed = LinkedHashSet<String>()
        val blocked = LinkedHashSet<String>()
        val warnings = mutableListOf<String>()
        var skipped = 0
        var section = Section.NONE

        withoutBom.lineSequence().forEachIndexed { idx, rawLine ->
            val lineNum = idx + 1
            val stripped = stripInlineComment(rawLine).trim()
            if (stripped.isEmpty()) return@forEachIndexed

            when (stripped.lowercase(Locale.ROOT)) {
                "[allow]", "[allowed]", "allow:" -> {
                    section = Section.ALLOW
                    return@forEachIndexed
                }
                "[block]", "[blocked]", "block:" -> {
                    section = Section.BLOCK
                    return@forEachIndexed
                }
            }

            // Detect explicit line prefix overriding the current section.
            val (targetSection, rawValue) = parsePrefix(stripped, section)
            if (targetSection == Section.NONE) {
                skipped++
                warnings.add("Line $lineNum: missing [ALLOW]/[BLOCK] section or allow:/block: prefix")
                return@forEachIndexed
            }

            if (rawValue.isEmpty()) {
                skipped++
                warnings.add("Line $lineNum: empty domain")
                return@forEachIndexed
            }

            when (targetSection) {
                Section.ALLOW -> {
                    val validated = validateAllowHost(rawValue)
                    if (validated == null) {
                        skipped++
                        warnings.add("Line $lineNum: rejected allow host '$rawValue'")
                    } else {
                        allowed.add(validated)
                    }
                }
                Section.BLOCK -> {
                    val validated = validateBlockHost(rawValue)
                    if (validated == null) {
                        skipped++
                        warnings.add("Line $lineNum: invalid block host '$rawValue'")
                    } else {
                        blocked.add(validated)
                    }
                }
                Section.NONE -> {
                    skipped++
                }
            }
        }

        // Conflict resolution: block always wins over allow.
        val conflicts = allowed.intersect(blocked)
        if (conflicts.isNotEmpty()) {
            allowed.removeAll(conflicts)
            for (host in conflicts.sorted()) {
                warnings.add("Conflict: '$host' appeared in both ALLOW and BLOCK; kept in BLOCK")
            }
        }

        return ParsedDomainRules(
            allowed = allowed,
            blocked = blocked,
            skippedLines = skipped,
            warnings = warnings
        )
    }

    internal fun validateAllowHost(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty() || trimmed.contains('*')) return null
        val cleaned = cleanUrlOrHost(trimmed) ?: return null
        val (safe, _) = DomainSafety.cleanAndValidateExactOrSafeAllow(cleaned)
        if (safe == null) return null
        return if (isValidHostname(safe)) safe else null
    }

    internal fun validateBlockHost(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty() || trimmed.contains('*')) return null
        val cleaned = cleanUrlOrHost(trimmed) ?: return null
        return if (isValidHostname(cleaned)) cleaned else null
    }

    private fun isValidHostname(host: String): Boolean {
        if (host.length < 4 || host.length > 253) return false
        if (!DOMAIN_LABEL_REGEX.matches(host)) return false
        val tld = host.substringAfterLast('.')
        return tld.any { it in 'a'..'z' }
    }

    private fun cleanHostForExport(raw: String): String? {
        val cleaned = cleanUrlOrHost(raw) ?: return null
        return if (isValidHostname(cleaned)) cleaned else null
    }

    private fun cleanUrlOrHost(raw: String): String? {
        var d = raw.trim().lowercase(Locale.ROOT)
        if (d.isEmpty() || d.contains('*')) return null
        val schemeIdx = d.indexOf("://")
        if (schemeIdx >= 0) d = d.substring(schemeIdx + 3)
        d = d.substringBefore('/').substringBefore('?').substringBefore('#')
        if ('@' in d) d = d.substringAfterLast('@')
        d = d.substringBefore(':')
        while (d.startsWith('.')) d = d.substring(1)
        d = d.trimEnd('.')
        if (d.isEmpty()) return null
        return d
    }

    private fun stripInlineComment(line: String): String {
        val trimmed = line.trimStart()
        if (trimmed.startsWith("#") || trimmed.startsWith(";") || trimmed.startsWith("//")) {
            return ""
        }
        var out = line
        val hashIdx = out.indexOf('#')
        if (hashIdx >= 0) {
            // Treat `#` as comment start when preceded by whitespace or at start.
            if (hashIdx == 0 || out[hashIdx - 1].isWhitespace()) {
                out = out.substring(0, hashIdx)
            }
        }
        val slashIdx = out.indexOf(" //")
        if (slashIdx >= 0) {
            out = out.substring(0, slashIdx)
        }
        val tabSlashIdx = out.indexOf("\t//")
        if (tabSlashIdx >= 0) {
            out = out.substring(0, tabSlashIdx)
        }
        return out
    }

    private fun parsePrefix(line: String, currentSection: Section): Pair<Section, String> {
        val lower = line.lowercase(Locale.ROOT)
        return when {
            lower.startsWith("allow:") -> Section.ALLOW to line.substring(6).trim()
            lower.startsWith("block:") -> Section.BLOCK to line.substring(6).trim()
            lower.startsWith("allow ") || lower.startsWith("allow\t") ->
                Section.ALLOW to line.substring(5).trim()
            lower.startsWith("block ") || lower.startsWith("block\t") ->
                Section.BLOCK to line.substring(5).trim()
            line.startsWith("+") && line.length > 1 && !line[1].isWhitespace() ->
                Section.ALLOW to line.substring(1).trim()
            line.startsWith("-") && line.length > 1 && !line[1].isWhitespace() ->
                Section.BLOCK to line.substring(1).trim()
            else -> currentSection to line
        }
    }
}
