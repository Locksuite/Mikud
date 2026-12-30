package org.mikud.app.dns

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DomainRuleIoTest {

    @Test
    fun `export and parse round-trip preserves normalized sorted rules`() {
        val text = DomainRuleIo.export(
            allowed = setOf("Example.COM.", "api.transitapp.com", "https://www.google.com/maps"),
            blocked = setOf("ADS.example.org", "bad.example.net")
        )
        assertTrue(text.startsWith(DomainRuleIo.HEADER))
        assertTrue(text.contains(DomainRuleIo.SECTION_ALLOW))
        assertTrue(text.contains(DomainRuleIo.SECTION_BLOCK))

        val parsed = DomainRuleIo.parse(text)
        assertEquals(0, parsed.skippedLines)
        assertEquals(setOf("api.transitapp.com", "example.com", "www.google.com"), parsed.allowed)
        assertEquals(setOf("ads.example.org", "bad.example.net"), parsed.blocked)
    }

    @Test
    fun `parse handles BOM, comments, blank lines, prefixes, dedup and URL stripping`() {
        val input = "\uFEFF" + """
            # header comment
            // slash comment
            ; semicolon comment

            allow:https://Example.COM/path?q=1#frag
            allow:example.com
            +sub.example.com # inline comment
            block:Evil.ORG:443/login
            -another.bad.org

            [ALLOW]
            google.com
            www.google.com
            safe.example.com

            [BLOCK]
            tracker.example.com
            TRACKER.example.com
        """.trimIndent()

        val parsed = DomainRuleIo.parse(input)
        assertEquals(0, parsed.skippedLines)
        assertEquals(
            setOf("example.com", "sub.example.com", "google.com", "www.google.com", "safe.example.com"),
            parsed.allowed
        )
        assertEquals(setOf("evil.org", "another.bad.org", "tracker.example.com"), parsed.blocked)
    }

    @Test
    fun `parse rejects invalid hosts, wildcards, unsafe hosting bases and orphan lines`() {
        val input = """
            orphan.example.com
            [ALLOW]
            *.example.com
            cloudfront.net
            sites.google.com
            script.google.com
            localhost
            127.0.0.1
            not a domain
            valid.example.com
            [BLOCK]
            *.bad.com
            invalid_label.com
            blocked.example.com
        """.trimIndent()

        val parsed = DomainRuleIo.parse(input)
        assertEquals(setOf("valid.example.com"), parsed.allowed)
        assertEquals(setOf("blocked.example.com"), parsed.blocked)
        // orphan + *.example.com + cloudfront.net + sites.google.com + script.google.com
        // + localhost + 127.0.0.1 + "not a domain" + *.bad.com + invalid_label.com = 10
        assertEquals(10, parsed.skippedLines)
        assertTrue(parsed.warnings.isNotEmpty())
    }

    @Test
    fun `block wins when same host appears in both allow and block`() {
        val input = """
            [ALLOW]
            conflict.example.com
            only-allow.example.com
            [BLOCK]
            CONFLICT.example.com
        """.trimIndent()

        val parsed = DomainRuleIo.parse(input)
        assertEquals(setOf("only-allow.example.com"), parsed.allowed)
        assertEquals(setOf("conflict.example.com"), parsed.blocked)
        assertTrue(parsed.warnings.any { it.contains("conflict.example.com") })

        val exported = DomainRuleIo.export(
            allowed = setOf("conflict.example.com", "only-allow.example.com"),
            blocked = setOf("conflict.example.com")
        )
        val reParsed = DomainRuleIo.parse(exported)
        assertFalse(reParsed.allowed.contains("conflict.example.com"))
        assertTrue(reParsed.blocked.contains("conflict.example.com"))
    }
}
