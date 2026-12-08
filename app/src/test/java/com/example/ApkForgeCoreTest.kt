package com.example

import com.example.core.apk.AxmlAttribute
import com.example.core.apk.AxmlCodec
import com.example.core.apk.AxmlDocument
import com.example.core.apk.AxmlNamespace
import com.example.core.apk.AxmlNode
import com.example.core.dex.DexParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class ApkForgeCoreTest {

    @Test
    fun axmlEncodeParseRoundTrip_preservesAndUpdatesAttributes() {
        val manifestNode = AxmlNode(
            tag = "manifest",
            attributes = mutableListOf(
                AxmlAttribute("", "", "package", null, AxmlAttribute.TYPE_STRING, 0, "com.test.sample"),
                AxmlAttribute(AxmlCodec.ANDROID_NS, "android", "versionName", 0x0101021c, AxmlAttribute.TYPE_STRING, 0, "1.0.0"),
                AxmlAttribute(AxmlCodec.ANDROID_NS, "android", "versionCode", 0x0101021b, AxmlAttribute.TYPE_INT_DEC, 1, "1")
            ),
            children = mutableListOf(
                AxmlNode(
                    tag = "uses-permission",
                    attributes = mutableListOf(
                        AxmlAttribute(AxmlCodec.ANDROID_NS, "android", "name", 0x01010003, AxmlAttribute.TYPE_STRING, 0, "android.permission.INTERNET")
                    )
                ),
                AxmlNode(
                    tag = "application",
                    attributes = mutableListOf(
                        AxmlAttribute(AxmlCodec.ANDROID_NS, "android", "debuggable", 0x0101000f, AxmlAttribute.TYPE_INT_BOOLEAN, 0, "false")
                    )
                )
            )
        )

        val doc = AxmlDocument(
            namespaces = mutableListOf(AxmlNamespace("android", AxmlCodec.ANDROID_NS)),
            root = manifestNode,
            resourceIdMap = mutableMapOf(
                "versionName" to 0x0101021c,
                "versionCode" to 0x0101021b,
                "name" to 0x01010003,
                "debuggable" to 0x0101000f
            ),
            originalResourceIdsOrder = emptyList(),
            originalStringsPrefix = emptyList()
        )

        val encoded = AxmlCodec.encode(doc)
        val parsed = AxmlCodec.parse(encoded)
        val summary = parsed.extractSummary()

        assertEquals("com.test.sample", summary.packageName)
        assertEquals("1.0.0", summary.versionName)
        assertEquals("1", summary.versionCode)
        assertEquals(listOf("android.permission.INTERNET"), summary.permissions)
        assertEquals(false, summary.isDebuggable)
    }

    @Test
    fun dexParser_parsesMinimalValidHeader() {
        val bytes = ByteArray(0x70)
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        buf.put("dex\n035\u0000".toByteArray(Charsets.US_ASCII))
        buf.putInt(0x12345678) // checksum
        buf.position(0x20)
        buf.putInt(0x70) // fileSize
        buf.putInt(0x70) // headerSize
        buf.putInt(0x12345678) // endianTag

        val parsed = DexParser.parse("classes.dex", bytes)
        assertEquals("035", parsed.header.version)
        assertEquals(0x70, parsed.header.fileSize)
        assertTrue(parsed.classes.isEmpty())
    }
}
