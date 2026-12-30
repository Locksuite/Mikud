package org.mikud.app.mdm

import org.junit.Assert.assertEquals
import org.junit.Test
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * Verifies exact canonical JSON + HMAC-SHA256 interoperability with `docs/presets/js/mikud-preset-codec.js`.
 * Both this test and `tools/test_preset_codec.js` assert the exact same digest.
 * Uses plain Kotlin Map/List because Android's `org.json.JSONObject` is stubbed in pure JVM unit tests.
 */
class PresetHmacInteropTest {

    private fun quoteJsonString(value: String): String {
        val sb = StringBuilder(value.length + 2)
        sb.append('"')
        var prev = '\u0000'
        for (c in value) {
            when (c) {
                '\\', '"' -> sb.append('\\').append(c)
                '/' -> {
                    if (prev == '<') sb.append('\\')
                    sb.append(c)
                }
                '\b' -> sb.append("\\b")
                '\t' -> sb.append("\\t")
                '\n' -> sb.append("\\n")
                '\u000c' -> sb.append("\\f")
                '\r' -> sb.append("\\r")
                else -> if (c < ' ') sb.append("\\u%04x".format(c.code)) else sb.append(c)
            }
            prev = c
        }
        sb.append('"')
        return sb.toString()
    }

    private fun canonicalizeJson(value: Any?): String = when (value) {
        null -> "null"
        is Map<*, *> -> {
            val keys = value.keys.map { it.toString() }.sorted()
            val parts = keys.map { key ->
                "${quoteJsonString(key)}:${canonicalizeJson(value[key])}"
            }
            "{" + parts.joinToString(",") + "}"
        }
        is List<*> -> "[" + value.joinToString(",") { canonicalizeJson(it) } + "]"
        is String -> quoteJsonString(value)
        is Number, is Boolean -> value.toString()
        else -> quoteJsonString(value.toString())
    }

    private fun computeHmacSha256(data: String): String {
        val secretKey = "Mikud_Preset_Integrity_Key_2026_v1"
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(secretKey.toByteArray(Charsets.UTF_8), "HmacSHA256"))
        return mac.doFinal(data.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
    }

    @Test
    fun canonicalJsonAndHmacMatchJsCodecVector() {
        val vec = linkedMapOf<String, Any?>(
            "zBool" to true,
            "aNum" to 42,
            "unicode" to "שלום Ualá Mercado Pago",
            "nested" to linkedMapOf<String, Any?>(
                "b" to "two",
                "a" to listOf("x", 1, false)
            ),
            "slash" to "a</b"
        )

        val canonical = canonicalizeJson(vec)
        assertEquals(
            """{"aNum":42,"nested":{"a":["x",1,false],"b":"two"},"slash":"a<\/b","unicode":"שלום Ualá Mercado Pago","zBool":true}""",
            canonical
        )
        assertEquals(
            "d4655cefed6bb5054bb9e4bec5c18373e6585ccc9ca3556d9355e739f1b1a08d",
            computeHmacSha256(canonical)
        )
    }
}
