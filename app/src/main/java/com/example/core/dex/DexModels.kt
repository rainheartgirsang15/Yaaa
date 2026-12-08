package com.example.core.dex

data class DexHeaderInfo(
    val magic: String,
    val version: String,
    val checksum: String,
    val sha1SignatureHex: String,
    val fileSize: Int,
    val stringCount: Int,
    val typeCount: Int,
    val protoCount: Int,
    val fieldCount: Int,
    val methodCount: Int,
    val classCount: Int,
    val dataSize: Int
)

data class DexFieldItem(
    val name: String,
    val typeDescriptor: String,
    val javaType: String,
    val accessFlags: Int
)

data class DexMethodItem(
    val methodIdx: Int,
    val name: String,
    val returnType: String,
    val parameterTypes: List<String>,
    val accessFlags: Int,
    val isDirect: Boolean,
    val registersSize: Int,
    val insSize: Int,
    val outsSize: Int,
    val insns: ShortArray
) {
    val signatureLabel: String
        get() = "$name(${parameterTypes.joinToString(", ") { DexTypeHelper.toJavaType(it) }}): ${DexTypeHelper.toJavaType(returnType)}"
}

data class DexClassSummary(
    val classIdx: Int,
    val descriptor: String,
    val javaName: String,
    val simpleName: String,
    val packageName: String,
    val superDescriptor: String?,
    val interfaceDescriptors: List<String>,
    val accessFlags: Int,
    val sourceFile: String?,
    val classDataOffset: Int
)

data class DexClassDetail(
    val summary: DexClassSummary,
    val staticFields: List<DexFieldItem>,
    val instanceFields: List<DexFieldItem>,
    val directMethods: List<DexMethodItem>,
    val virtualMethods: List<DexMethodItem>,
    val smaliCode: String,
    val pseudoJavaCode: String
)

object DexTypeHelper {
    fun toJavaType(descriptor: String): String {
        if (descriptor.isEmpty()) return "void"
        var arrayDims = 0
        var i = 0
        while (i < descriptor.length && descriptor[i] == '[') {
            arrayDims++
            i++
        }
        val base = when (descriptor.getOrNull(i)) {
            'V' -> "void"
            'Z' -> "boolean"
            'B' -> "byte"
            'S' -> "short"
            'C' -> "char"
            'I' -> "int"
            'J' -> "long"
            'F' -> "float"
            'D' -> "double"
            'L' -> {
                val end = descriptor.indexOf(';', i + 1)
                val raw = if (end > i) descriptor.substring(i + 1, end) else descriptor.substring(i + 1)
                raw.replace('/', '.')
            }
            else -> descriptor
        }
        return if (arrayDims == 0) base else base + "[]".repeat(arrayDims)
    }

    fun shortJavaType(descriptor: String): String {
        val full = toJavaType(descriptor)
        val dot = full.lastIndexOf('.')
        return if (dot >= 0) full.substring(dot + 1) else full
    }

    fun formatAccessFlags(flags: Int, isMethod: Boolean = false): String {
        val parts = mutableListOf<String>()
        if ((flags and 0x0001) != 0) parts.add("public")
        if ((flags and 0x0002) != 0) parts.add("private")
        if ((flags and 0x0004) != 0) parts.add("protected")
        if ((flags and 0x0008) != 0) parts.add("static")
        if ((flags and 0x0010) != 0) parts.add("final")
        if ((flags and 0x0020) != 0 && isMethod) parts.add("synchronized")
        if ((flags and 0x0040) != 0 && !isMethod) parts.add("volatile")
        if ((flags and 0x0080) != 0 && !isMethod) parts.add("transient")
        if ((flags and 0x0100) != 0 && isMethod) parts.add("native")
        if ((flags and 0x0200) != 0 && !isMethod) parts.add("interface")
        if ((flags and 0x0400) != 0) parts.add("abstract")
        if ((flags and 0x4000) != 0 && !isMethod) parts.add("enum")
        if ((flags and 0x1000) != 0) parts.add("synthetic")
        return parts.joinToString(" ")
    }
}
