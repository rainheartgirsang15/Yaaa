package com.example.core.apk

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets

/**
 * Typed representation of an Android Binary XML (AXML) attribute.
 */
data class AxmlAttribute(
    val namespaceUri: String,
    val prefix: String,
    val name: String,
    val resourceId: Int?,
    val dataType: Int,
    val rawData: Int,
    val displayValue: String
) {
    companion object {
        const val TYPE_NULL = 0x00
        const val TYPE_REFERENCE = 0x01
        const val TYPE_ATTRIBUTE = 0x02
        const val TYPE_STRING = 0x03
        const val TYPE_FLOAT = 0x04
        const val TYPE_DIMENSION = 0x05
        const val TYPE_FRACTION = 0x06
        const val TYPE_INT_DEC = 0x10
        const val TYPE_INT_HEX = 0x11
        const val TYPE_INT_BOOLEAN = 0x12
    }

    val fullName: String
        get() = if (prefix.isNotEmpty()) "$prefix:$name" else name
}

data class AxmlNode(
    val tag: String,
    val namespaceUri: String = "",
    val lineNumber: Int = 1,
    val attributes: MutableList<AxmlAttribute> = mutableListOf(),
    val children: MutableList<AxmlNode> = mutableListOf()
)

data class AxmlNamespace(
    val prefix: String,
    val uri: String,
    val lineNumber: Int = 1
)

data class ManifestSummary(
    val packageName: String,
    val versionCode: String,
    val versionName: String,
    val minSdkVersion: String,
    val targetSdkVersion: String,
    val appLabel: String,
    val isDebuggable: Boolean,
    val allowBackup: Boolean,
    val permissions: List<String>,
    val activities: List<String>,
    val services: List<String>,
    val receivers: List<String>,
    val providers: List<String>
)

data class AxmlDocument(
    val namespaces: MutableList<AxmlNamespace>,
    val root: AxmlNode,
    val resourceIdMap: MutableMap<String, Int>,
    val originalResourceIdsOrder: List<Int>,
    val originalStringsPrefix: List<String>
) {
    fun toXmlString(): String {
        val sb = StringBuilder()
        sb.append("<?xml version=\"1.0\" encoding=\"utf-8\"?>\n")
        appendNode(sb, root, 0, includeNamespaces = true)
        return sb.toString()
    }

    private fun appendNode(sb: StringBuilder, node: AxmlNode, depth: Int, includeNamespaces: Boolean) {
        val indent = "    ".repeat(depth)
        sb.append(indent).append("<").append(node.tag)
        if (includeNamespaces) {
            namespaces.forEach { ns ->
                if (ns.prefix.isNotEmpty()) {
                    sb.append("\n").append(indent).append("    xmlns:")
                        .append(ns.prefix).append("=\"").append(escapeXml(ns.uri)).append("\"")
                }
            }
        }
        node.attributes.forEach { attr ->
            sb.append("\n").append(indent).append("    ")
                .append(attr.fullName).append("=\"")
                .append(escapeXml(attr.displayValue)).append("\"")
        }
        if (node.children.isEmpty()) {
            sb.append(" />")
        } else {
            sb.append(">\n")
            node.children.forEachIndexed { idx, child ->
                appendNode(sb, child, depth + 1, includeNamespaces = false)
                if (idx < node.children.lastIndex) sb.append("\n")
            }
            sb.append("\n").append(indent).append("</").append(node.tag).append(">")
        }
    }

    private fun escapeXml(value: String): String {
        return value
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
    }

    fun extractSummary(): ManifestSummary {
        val pkg = root.attributes.firstOrNull { it.name == "package" }?.displayValue.orEmpty()
        val vCode = root.attributes.firstOrNull { it.name == "versionCode" }?.displayValue.orEmpty()
        val vName = root.attributes.firstOrNull { it.name == "versionName" }?.displayValue.orEmpty()

        val usesSdk = root.children.firstOrNull { it.tag == "uses-sdk" }
        val minSdk = usesSdk?.attributes?.firstOrNull { it.name == "minSdkVersion" }?.displayValue.orEmpty()
        val targetSdk = usesSdk?.attributes?.firstOrNull { it.name == "targetSdkVersion" }?.displayValue.orEmpty()

        val appNode = root.children.firstOrNull { it.tag == "application" }
        val appLabel = appNode?.attributes?.firstOrNull { it.name == "label" }?.displayValue.orEmpty()
        val debuggable = appNode?.attributes?.firstOrNull { it.name == "debuggable" }?.displayValue == "true"
        val allowBackup = appNode?.attributes?.firstOrNull { it.name == "allowBackup" }?.displayValue != "false"

        val permissions = root.children
            .filter { it.tag == "uses-permission" || it.tag == "uses-permission-sdk-23" }
            .mapNotNull { it.attributes.firstOrNull { a -> a.name == "name" }?.displayValue }

        val activities = appNode?.children?.filter { it.tag == "activity" || it.tag == "activity-alias" }
            ?.mapNotNull { it.attributes.firstOrNull { a -> a.name == "name" }?.displayValue }.orEmpty()
        val services = appNode?.children?.filter { it.tag == "service" }
            ?.mapNotNull { it.attributes.firstOrNull { a -> a.name == "name" }?.displayValue }.orEmpty()
        val receivers = appNode?.children?.filter { it.tag == "receiver" }
            ?.mapNotNull { it.attributes.firstOrNull { a -> a.name == "name" }?.displayValue }.orEmpty()
        val providers = appNode?.children?.filter { it.tag == "provider" }
            ?.mapNotNull { it.attributes.firstOrNull { a -> a.name == "name" }?.displayValue }.orEmpty()

        return ManifestSummary(
            packageName = pkg,
            versionCode = vCode,
            versionName = vName,
            minSdkVersion = minSdk,
            targetSdkVersion = targetSdk,
            appLabel = appLabel,
            isDebuggable = debuggable,
            allowBackup = allowBackup,
            permissions = permissions,
            activities = activities,
            services = services,
            receivers = receivers,
            providers = providers
        )
    }
}

/**
 * Pure Kotlin Android Binary XML (AXML) Parser & Encoder.
 * Supports parsing AndroidManifest.xml directly from APK bytes and rebuilding valid binary AXML after edits.
 */
object AxmlCodec {
    private const val RES_XML_TYPE = 0x0003
    private const val RES_STRING_POOL_TYPE = 0x0001
    private const val RES_XML_RESOURCE_MAP_TYPE = 0x0180
    private const val RES_XML_START_NAMESPACE_TYPE = 0x0100
    private const val RES_XML_END_NAMESPACE_TYPE = 0x0101
    private const val RES_XML_START_ELEMENT_TYPE = 0x0102
    private const val RES_XML_END_ELEMENT_TYPE = 0x0103
    private const val RES_XML_CDATA_TYPE = 0x0104
    private const val UTF8_FLAG = 0x00000100

    const val ANDROID_NS = "http://schemas.android.com/apk/res/android"

    val KNOWN_ANDROID_ATTR_IDS = mapOf(
        "theme" to 0x01010000,
        "label" to 0x01010001,
        "icon" to 0x01010002,
        "name" to 0x01010003,
        "permission" to 0x01010006,
        "process" to 0x01010011,
        "enabled" to 0x0101000e,
        "debuggable" to 0x0101000f,
        "exported" to 0x01010010,
        "launchMode" to 0x0101001d,
        "screenOrientation" to 0x0101001e,
        "configChanges" to 0x0101001f,
        "minSdkVersion" to 0x0101020c,
        "versionCode" to 0x0101021b,
        "versionName" to 0x0101021c,
        "targetSdkVersion" to 0x01010270,
        "allowBackup" to 0x01010280,
        "supportsRtl" to 0x010103af,
        "roundIcon" to 0x0101052c,
        "compileSdkVersion" to 0x01010572,
        "compileSdkVersionCodename" to 0x01010573
    )

    fun parse(bytes: ByteArray): AxmlDocument {
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val fileType = buf.short.toInt() and 0xFFFF
        require(fileType == RES_XML_TYPE) {
            "Bukan format Binary AXML yang valid (header=0x${fileType.toString(16)})."
        }
        val headerSize = buf.short.toInt() and 0xFFFF
        val fileSize = buf.int
        buf.position(headerSize)

        var strings = emptyList<String>()
        var resourceIds = emptyList<Int>()
        val namespaces = mutableListOf<AxmlNamespace>()
        val nsUriToPrefix = mutableMapOf<String, String>()
        val nodeStack = ArrayDeque<AxmlNode>()
        var rootNode: AxmlNode? = null

        val limit = minOf(bytes.size, fileSize)
        while (buf.position() + 8 <= limit) {
            val chunkStart = buf.position()
            val chunkType = buf.short.toInt() and 0xFFFF
            val chunkHeaderSize = buf.short.toInt() and 0xFFFF
            val chunkSize = buf.int
            if (chunkSize < 8 || chunkStart + chunkSize > limit) break

            when (chunkType) {
                RES_STRING_POOL_TYPE -> {
                    strings = parseStringPool(buf, chunkStart, chunkHeaderSize)
                }
                RES_XML_RESOURCE_MAP_TYPE -> {
                    val count = (chunkSize - chunkHeaderSize) / 4
                    buf.position(chunkStart + chunkHeaderSize)
                    resourceIds = List(count) { buf.int }
                }
                RES_XML_START_NAMESPACE_TYPE -> {
                    buf.position(chunkStart + 8)
                    val lineNumber = buf.int
                    buf.int // comment
                    val prefixIdx = buf.int
                    val uriIdx = buf.int
                    val prefix = strings.getOrNull(prefixIdx).orEmpty()
                    val uri = strings.getOrNull(uriIdx).orEmpty()
                    if (uri.isNotEmpty()) {
                        nsUriToPrefix[uri] = prefix
                        if (namespaces.none { it.uri == uri && it.prefix == prefix }) {
                            namespaces.add(AxmlNamespace(prefix, uri, lineNumber))
                        }
                    }
                }
                RES_XML_END_NAMESPACE_TYPE -> {
                    // Handled via namespace list
                }
                RES_XML_START_ELEMENT_TYPE -> {
                    buf.position(chunkStart + 8)
                    val lineNumber = buf.int
                    buf.int // comment
                    val nsIdx = buf.int
                    val nameIdx = buf.int
                    val attrStart = buf.short.toInt() and 0xFFFF
                    val attrSize = buf.short.toInt() and 0xFFFF
                    val attrCount = buf.short.toInt() and 0xFFFF
                    buf.short; buf.short; buf.short // idIndex, classIndex, styleIndex

                    val tag = strings.getOrNull(nameIdx).orEmpty()
                    val nsUri = if (nsIdx >= 0) strings.getOrNull(nsIdx).orEmpty() else ""

                    val attrs = mutableListOf<AxmlAttribute>()
                    val attrsBase = chunkStart + chunkHeaderSize + attrStart
                    for (i in 0 until attrCount) {
                        val attrPos = attrsBase + i * attrSize
                        if (attrPos + 20 > chunkStart + chunkSize) break
                        buf.position(attrPos)
                        val aNsIdx = buf.int
                        val aNameIdx = buf.int
                        val aRawValIdx = buf.int
                        buf.short // valueSize
                        buf.get() // res0
                        val dataType = buf.get().toInt() and 0xFF
                        val data = buf.int

                        val aNsUri = if (aNsIdx >= 0) strings.getOrNull(aNsIdx).orEmpty() else ""
                        val aPrefix = nsUriToPrefix[aNsUri].orEmpty()
                        val aName = strings.getOrNull(aNameIdx).orEmpty()
                        val resId = resourceIds.getOrNull(aNameIdx)
                        val display = formatAttrValue(dataType, data, aRawValIdx, strings)
                        attrs.add(
                            AxmlAttribute(
                                namespaceUri = aNsUri,
                                prefix = aPrefix,
                                name = aName,
                                resourceId = resId,
                                dataType = dataType,
                                rawData = data,
                                displayValue = display
                            )
                        )
                    }

                    val node = AxmlNode(
                        tag = tag,
                        namespaceUri = nsUri,
                        lineNumber = lineNumber,
                        attributes = attrs
                    )
                    if (nodeStack.isEmpty()) {
                        rootNode = node
                    } else {
                        nodeStack.last().children.add(node)
                    }
                    nodeStack.addLast(node)
                }
                RES_XML_END_ELEMENT_TYPE -> {
                    if (nodeStack.isNotEmpty()) {
                        nodeStack.removeLast()
                    }
                }
            }
            buf.position(chunkStart + chunkSize)
        }

        val root = requireNotNull(rootNode) { "Manifest tidak memiliki elemen root." }
        val resMap = mutableMapOf<String, Int>()
        resourceIds.forEachIndexed { idx, resId ->
            val str = strings.getOrNull(idx)
            if (!str.isNullOrEmpty() && resId != 0) {
                resMap[str] = resId
            }
        }
        return AxmlDocument(
            namespaces = namespaces,
            root = root,
            resourceIdMap = resMap,
            originalResourceIdsOrder = resourceIds,
            originalStringsPrefix = strings.take(resourceIds.size)
        )
    }

    private fun parseStringPool(buf: ByteBuffer, chunkStart: Int, headerSize: Int): List<String> {
        buf.position(chunkStart + 8)
        val stringCount = buf.int
        val styleCount = buf.int
        val flags = buf.int
        val stringsStart = buf.int
        buf.int // stylesStart

        val isUtf8 = (flags and UTF8_FLAG) != 0
        buf.position(chunkStart + headerSize)
        val offsets = IntArray(stringCount) { buf.int }
        // Skip style offsets
        repeat(styleCount) { buf.int }

        val dataBase = chunkStart + stringsStart
        val result = ArrayList<String>(stringCount)
        for (i in 0 until stringCount) {
            val pos = dataBase + offsets[i]
            if (pos < 0 || pos >= buf.limit()) {
                result.add("")
                continue
            }
            buf.position(pos)
            val str = if (isUtf8) readUtf8String(buf) else readUtf16String(buf)
            result.add(str)
        }
        return result
    }

    private fun readUtf8String(buf: ByteBuffer): String {
        // char length (1 or 2 bytes)
        val len1 = buf.get().toInt() and 0xFF
        if ((len1 and 0x80) != 0) {
            buf.get() // skip second length byte
        }
        // byte length (1 or 2 bytes)
        var byteLen = buf.get().toInt() and 0xFF
        if ((byteLen and 0x80) != 0) {
            val low = buf.get().toInt() and 0xFF
            byteLen = ((byteLen and 0x7F) shl 8) or low
        }
        if (byteLen <= 0 || buf.remaining() < byteLen) return ""
        val raw = ByteArray(byteLen)
        buf.get(raw)
        return String(raw, StandardCharsets.UTF_8)
    }

    private fun readUtf16String(buf: ByteBuffer): String {
        var charLen = buf.short.toInt() and 0xFFFF
        if ((charLen and 0x8000) != 0) {
            val low = buf.short.toInt() and 0xFFFF
            charLen = ((charLen and 0x7FFF) shl 16) or low
        }
        val byteLen = charLen * 2
        if (byteLen <= 0 || buf.remaining() < byteLen) return ""
        val raw = ByteArray(byteLen)
        buf.get(raw)
        return String(raw, StandardCharsets.UTF_16LE)
    }

    private fun formatAttrValue(
        dataType: Int,
        data: Int,
        rawValIdx: Int,
        strings: List<String>
    ): String {
        return when (dataType) {
            AxmlAttribute.TYPE_STRING -> {
                strings.getOrNull(data)
                    ?: strings.getOrNull(rawValIdx)
                    ?: ""
            }
            AxmlAttribute.TYPE_REFERENCE -> "@0x${data.toUInt().toString(16).padStart(8, '0')}"
            AxmlAttribute.TYPE_ATTRIBUTE -> "?0x${data.toUInt().toString(16).padStart(8, '0')}"
            AxmlAttribute.TYPE_INT_DEC -> data.toString()
            AxmlAttribute.TYPE_INT_HEX -> "0x${data.toUInt().toString(16)}"
            AxmlAttribute.TYPE_INT_BOOLEAN -> if (data != 0) "true" else "false"
            AxmlAttribute.TYPE_FLOAT -> java.lang.Float.intBitsToFloat(data).toString()
            else -> if (rawValIdx >= 0) strings.getOrNull(rawValIdx).orEmpty() else "0x${data.toUInt().toString(16)}"
        }
    }

    /**
     * Encodes an [AxmlDocument] back into valid Android Binary XML (AXML) bytes.
     * Preserves resource ID slots for existing and known android:* attributes.
     */
    fun encode(doc: AxmlDocument): ByteArray {
        val stringList = mutableListOf<String>()
        val stringIndexMap = mutableMapOf<String, Int>()
        val resourceIds = mutableListOf<Int>()

        // 1. Collect all attributes that have resource IDs first (Android AXML invariant:
        // resourceIds[i] corresponds to stringList[i]).
        fun registerAttrNameWithResId(attr: AxmlAttribute) {
            if (attr.namespaceUri == ANDROID_NS) {
                val resId = attr.resourceId ?: KNOWN_ANDROID_ATTR_IDS[attr.name]
                if (resId != null && !stringIndexMap.containsKey(attr.name)) {
                    val idx = stringList.size
                    stringList.add(attr.name)
                    stringIndexMap[attr.name] = idx
                    resourceIds.add(resId)
                }
            }
        }

        // Preserve original resourceId ordering first so indices stay clean
        doc.originalResourceIdsOrder.forEachIndexed { idx, resId ->
            val str = doc.originalStringsPrefix.getOrNull(idx)
            if (str != null && !stringIndexMap.containsKey(str)) {
                stringIndexMap[str] = stringList.size
                stringList.add(str)
                resourceIds.add(resId)
            }
        }

        fun scanNodeForResIds(node: AxmlNode) {
            node.attributes.forEach { registerAttrNameWithResId(it) }
            node.children.forEach { scanNodeForResIds(it) }
        }
        scanNodeForResIds(doc.root)

        fun internString(s: String): Int {
            return stringIndexMap.getOrPut(s) {
                val idx = stringList.size
                stringList.add(s)
                idx
            }
        }

        // 2. Intern namespaces, tags, attribute names, and string values
        doc.namespaces.forEach {
            internString(it.prefix)
            internString(it.uri)
        }

        fun internNodeStrings(node: AxmlNode) {
            if (node.namespaceUri.isNotEmpty()) internString(node.namespaceUri)
            internString(node.tag)
            node.attributes.forEach { attr ->
                if (attr.namespaceUri.isNotEmpty()) internString(attr.namespaceUri)
                internString(attr.name)
                if (attr.dataType == AxmlAttribute.TYPE_STRING) {
                    internString(attr.displayValue)
                }
            }
            node.children.forEach { internNodeStrings(it) }
        }
        internNodeStrings(doc.root)

        // 3. Serialize chunks
        val stringPoolChunk = encodeStringPoolUtf16(stringList)
        val resMapChunk = encodeResourceMap(resourceIds)
        val bodyBaos = ByteArrayOutputStream()

        doc.namespaces.forEach { ns ->
            bodyBaos.write(encodeNamespaceChunk(RES_XML_START_NAMESPACE_TYPE, ns.lineNumber, internString(ns.prefix), internString(ns.uri)))
        }
        writeNodeChunks(bodyBaos, doc.root, ::internString)
        doc.namespaces.asReversed().forEach { ns ->
            bodyBaos.write(encodeNamespaceChunk(RES_XML_END_NAMESPACE_TYPE, ns.lineNumber, internString(ns.prefix), internString(ns.uri)))
        }

        val bodyBytes = bodyBaos.toByteArray()
        val totalSize = 8 + stringPoolChunk.size + resMapChunk.size + bodyBytes.size
        val out = ByteBuffer.allocate(totalSize).order(ByteOrder.LITTLE_ENDIAN)
        out.putShort(RES_XML_TYPE.toShort())
        out.putShort(8.toShort())
        out.putInt(totalSize)
        out.put(stringPoolChunk)
        out.put(resMapChunk)
        out.put(bodyBytes)
        return out.array()
    }

    private fun encodeStringPoolUtf16(strings: List<String>): ByteArray {
        val dataBaos = ByteArrayOutputStream()
        val offsets = IntArray(strings.size)
        strings.forEachIndexed { idx, s ->
            offsets[idx] = dataBaos.size()
            val len = s.length
            val lenBuf = ByteBuffer.allocate(if (len >= 0x8000) 4 else 2).order(ByteOrder.LITTLE_ENDIAN)
            if (len >= 0x8000) {
                lenBuf.putShort((((len ushr 16) and 0x7FFF) or 0x8000).toShort())
                lenBuf.putShort((len and 0xFFFF).toShort())
            } else {
                lenBuf.putShort(len.toShort())
            }
            dataBaos.write(lenBuf.array())
            dataBaos.write(s.toByteArray(StandardCharsets.UTF_16LE))
            dataBaos.write(byteArrayOf(0, 0))
        }
        // Pad string data to 4-byte boundary
        while (dataBaos.size() % 4 != 0) {
            dataBaos.write(0)
        }
        val stringData = dataBaos.toByteArray()
        val headerSize = 28
        val stringsStart = headerSize + strings.size * 4
        val chunkSize = stringsStart + stringData.size

        val buf = ByteBuffer.allocate(chunkSize).order(ByteOrder.LITTLE_ENDIAN)
        buf.putShort(RES_STRING_POOL_TYPE.toShort())
        buf.putShort(headerSize.toShort())
        buf.putInt(chunkSize)
        buf.putInt(strings.size)
        buf.putInt(0) // styleCount
        buf.putInt(0) // flags = UTF-16LE
        buf.putInt(stringsStart)
        buf.putInt(0) // stylesStart
        offsets.forEach { buf.putInt(it) }
        buf.put(stringData)
        return buf.array()
    }

    private fun encodeResourceMap(resourceIds: List<Int>): ByteArray {
        val chunkSize = 8 + resourceIds.size * 4
        val buf = ByteBuffer.allocate(chunkSize).order(ByteOrder.LITTLE_ENDIAN)
        buf.putShort(RES_XML_RESOURCE_MAP_TYPE.toShort())
        buf.putShort(8.toShort())
        buf.putInt(chunkSize)
        resourceIds.forEach { buf.putInt(it) }
        return buf.array()
    }

    private fun encodeNamespaceChunk(type: Int, lineNumber: Int, prefixIdx: Int, uriIdx: Int): ByteArray {
        val buf = ByteBuffer.allocate(24).order(ByteOrder.LITTLE_ENDIAN)
        buf.putShort(type.toShort())
        buf.putShort(16.toShort())
        buf.putInt(24)
        buf.putInt(lineNumber)
        buf.putInt(-1)
        buf.putInt(prefixIdx)
        buf.putInt(uriIdx)
        return buf.array()
    }

    private fun writeNodeChunks(out: ByteArrayOutputStream, node: AxmlNode, intern: (String) -> Int) {
        val attrCount = node.attributes.size
        val startChunkSize = 16 + 20 + attrCount * 20
        val startBuf = ByteBuffer.allocate(startChunkSize).order(ByteOrder.LITTLE_ENDIAN)
        startBuf.putShort(RES_XML_START_ELEMENT_TYPE.toShort())
        startBuf.putShort(16.toShort())
        startBuf.putInt(startChunkSize)
        startBuf.putInt(node.lineNumber)
        startBuf.putInt(-1) // comment
        startBuf.putInt(if (node.namespaceUri.isEmpty()) -1 else intern(node.namespaceUri))
        startBuf.putInt(intern(node.tag))
        startBuf.putShort(20.toShort()) // attributeStart
        startBuf.putShort(20.toShort()) // attributeSize
        startBuf.putShort(attrCount.toShort())
        startBuf.putShort(0.toShort()) // idIndex
        startBuf.putShort(0.toShort()) // classIndex
        startBuf.putShort(0.toShort()) // styleIndex

        node.attributes.forEach { attr ->
            val nsIdx = if (attr.namespaceUri.isEmpty()) -1 else intern(attr.namespaceUri)
            val nameIdx = intern(attr.name)
            val data = when (attr.dataType) {
                AxmlAttribute.TYPE_STRING -> intern(attr.displayValue)
                AxmlAttribute.TYPE_INT_DEC -> attr.displayValue.toIntOrNull() ?: attr.rawData
                AxmlAttribute.TYPE_INT_BOOLEAN -> if (attr.displayValue.equals("true", ignoreCase = true)) -1 else 0
                else -> attr.rawData
            }
            val rawValIdx = if (attr.dataType == AxmlAttribute.TYPE_STRING) data else -1
            startBuf.putInt(nsIdx)
            startBuf.putInt(nameIdx)
            startBuf.putInt(rawValIdx)
            startBuf.putShort(8.toShort())
            startBuf.put(0.toByte())
            startBuf.put(attr.dataType.toByte())
            startBuf.putInt(data)
        }
        out.write(startBuf.array())

        node.children.forEach { child ->
            writeNodeChunks(out, child, intern)
        }

        val endBuf = ByteBuffer.allocate(24).order(ByteOrder.LITTLE_ENDIAN)
        endBuf.putShort(RES_XML_END_ELEMENT_TYPE.toShort())
        endBuf.putShort(16.toShort())
        endBuf.putInt(24)
        endBuf.putInt(node.lineNumber)
        endBuf.putInt(-1)
        endBuf.putInt(if (node.namespaceUri.isEmpty()) -1 else intern(node.namespaceUri))
        endBuf.putInt(intern(node.tag))
        out.write(endBuf.array())
    }
}
