package org.mikud.app.security

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

class PinManagerPrehashTest {

    private fun b64(len: Int, fill: Byte = 0x42): String =
        Base64.getEncoder().encodeToString(ByteArray(len) { fill })

    @Test
    fun acceptsValidPbkdf2AndLegacySha256Prehashes() {
        val validPbkdf2 = "pbkdf2:sha256:120000:${b64(32)}"
        assertTrue(PinManager.isValidPrehashedPin(validPbkdf2, b64(16)))
        assertTrue(PinManager.isValidPrehashedPin("pbkdf2:sha256:100000:${b64(32)}", b64(24)))
        assertTrue(PinManager.isValidPrehashedPin("pbkdf2:sha256:500000:${b64(32)}", b64(32)))

        // Legacy SHA-256 (32-byte digest + >=8-byte salt)
        assertTrue(PinManager.isValidPrehashedPin(b64(32), b64(8)))
        assertTrue(PinManager.isValidPrehashedPin(b64(32), b64(16)))
    }

    @Test
    fun rejectsWeakMalformedOrPlaintextPins() {
        // Low / excessive iterations
        assertFalse(PinManager.isValidPrehashedPin("pbkdf2:sha256:50000:${b64(32)}", b64(16)))
        assertFalse(PinManager.isValidPrehashedPin("pbkdf2:sha256:99999:${b64(32)}", b64(16)))
        assertFalse(PinManager.isValidPrehashedPin("pbkdf2:sha256:500001:${b64(32)}", b64(16)))
        assertFalse(PinManager.isValidPrehashedPin("pbkdf2:sha256:notnum:${b64(32)}", b64(16)))

        // Short salt
        assertFalse(PinManager.isValidPrehashedPin("pbkdf2:sha256:120000:${b64(32)}", b64(15)))
        assertFalse(PinManager.isValidPrehashedPin(b64(32), b64(7)))

        // Wrong digest byte length
        assertFalse(PinManager.isValidPrehashedPin("pbkdf2:sha256:120000:${b64(16)}", b64(16)))
        assertFalse(PinManager.isValidPrehashedPin(b64(20), b64(16)))

        // Invalid base64 / plaintext
        assertFalse(PinManager.isValidPrehashedPin("4829", b64(16)))
        assertFalse(PinManager.isValidPrehashedPin("", b64(16)))
        assertFalse(PinManager.isValidPrehashedPin("pbkdf2:sha256:120000:!!!bad!!!", b64(16)))
        assertFalse(PinManager.isValidPrehashedPin("pbkdf2:sha512:120000:${b64(32)}", b64(16)))
    }
}
