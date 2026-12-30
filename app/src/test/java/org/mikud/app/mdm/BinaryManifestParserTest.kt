package org.mikud.app.mdm

import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

class BinaryManifestParserTest {

    @Test
    fun rejectsEmptyAndInvalidBytes() {
        assertNull(BinaryManifestParser.parse(null))
        assertNull(BinaryManifestParser.parse(ByteArray(0)))
        assertNull(BinaryManifestParser.parse("not-axml".toByteArray()))
        assertFalse(BinaryManifestParser.containsString(null, "com.pairip.licensecheck"))
    }

    @Test
    fun detectsPairipInUtf8StringPool() {
        val needle = "com.pairip.licensecheck.LicenseActivity"
        val utf8 = needle.toByteArray(Charsets.UTF_8)
        val poolPayload = ByteArrayOutputStream().apply {
            write(utf8.size) // charCount
            write(utf8.size) // byteCount
            write(utf8)
            write(0)
        }.toByteArray()
        val paddedLen = (poolPayload.size + 3) and 3.inv()
        val stringsOffset = 28 + 4
        val poolChunkSize = stringsOffset + paddedLen
        val totalSize = 8 + poolChunkSize

        val bb = ByteBuffer.allocate(totalSize).order(ByteOrder.LITTLE_ENDIAN)
        bb.putShort(0x0003.toShort()) // RES_XML_TYPE
        bb.putShort(8.toShort())
        bb.putInt(totalSize)

        bb.putShort(0x0001.toShort()) // RES_STRING_POOL_TYPE
        bb.putShort(28.toShort())
        bb.putInt(poolChunkSize)
        bb.putInt(1) // stringCount
        bb.putInt(0) // styleCount
        bb.putInt(0x100) // UTF8_FLAG
        bb.putInt(stringsOffset)
        bb.putInt(0) // stylesStart
        bb.putInt(0) // offset[0]
        bb.put(poolPayload)

        val bytes = bb.array()
        assertTrue(BinaryManifestParser.containsString(bytes, "com.pairip.licensecheck"))
        assertFalse(BinaryManifestParser.containsString(bytes, "org.example.missing"))
    }
}
