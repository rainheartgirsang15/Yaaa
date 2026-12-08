package com.example.core.dex

import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Pure Kotlin Dalvik Executable (.dex) binary parser.
 * Parses header, string pool (MUTF-8), type_ids, proto_ids, field_ids, method_ids, class_defs,
 * and decodes class_data_item + code_item bytecode on demand.
 */
class ParsedDexFile(
    val fileName: String,
    val rawBytes: ByteArray,
    val header: DexHeaderInfo,
    val strings: Array<String>,
    val typeStringIndices: IntArray,
    val protoShortyIndices: IntArray,
    val protoReturnTypeIndices: IntArray,
    val protoParamTypeIndices: Array<IntArray>,
    val fieldClassIndices: IntArray,
    val fieldTypeIndices: IntArray,
    val fieldNameIndices: IntArray,
    val methodClassIndices: IntArray,
    val methodProtoIndices: IntArray,
    val methodNameIndices: IntArray,
    val classes: List<DexClassSummary>
) {
    fun getTypeDescriptor(typeIdx: Int): String {
        val strIdx = typeStringIndices.getOrNull(typeIdx) ?: return "?"
        return strings.getOrNull(strIdx) ?: "?"
    }

    fun getFieldDescriptor(fieldIdx: Int): Triple<String, String, String> {
        val cls = getTypeDescriptor(fieldClassIndices.getOrNull(fieldIdx) ?: -1)
        val type = getTypeDescriptor(fieldTypeIndices.getOrNull(fieldIdx) ?: -1)
        val name = strings.getOrNull(fieldNameIndices.getOrNull(fieldIdx) ?: -1) ?: "?"
        return Triple(cls, name, type)
    }

    fun getMethodSignature(methodIdx: Int): QuadMethodRef {
        val cls = getTypeDescriptor(methodClassIndices.getOrNull(methodIdx) ?: -1)
        val name = strings.getOrNull(methodNameIndices.getOrNull(methodIdx) ?: -1) ?: "?"
        val protoIdx = methodProtoIndices.getOrNull(methodIdx) ?: -1
        val ret = if (protoIdx >= 0) getTypeDescriptor(protoReturnTypeIndices.getOrNull(protoIdx) ?: -1) else "V"
        val params = if (protoIdx >= 0) {
            protoParamTypeIndices.getOrNull(protoIdx)?.map { getTypeDescriptor(it) }.orEmpty()
        } else emptyList()
        return QuadMethodRef(cls, name, params, ret)
    }

    fun decodeClassDetail(summary: DexClassSummary): DexClassDetail {
        if (summary.classDataOffset <= 0 || summary.classDataOffset >= rawBytes.size) {
            val smali = DexDecompiler.buildSmali(this, summary, emptyList(), emptyList(), emptyList(), emptyList())
            val javaCode = DexDecompiler.buildPseudoJava(this, summary, emptyList(), emptyList(), emptyList(), emptyList())
            return DexClassDetail(summary, emptyList(), emptyList(), emptyList(), emptyList(), smali, javaCode)
        }

        val reader = DexCursor(rawBytes, summary.classDataOffset)
        val staticFieldsSize = reader.readUleb128()
        val instanceFieldsSize = reader.readUleb128()
        val directMethodsSize = reader.readUleb128()
        val virtualMethodsSize = reader.readUleb128()

        val staticFields = readEncodedFields(reader, staticFieldsSize)
        val instanceFields = readEncodedFields(reader, instanceFieldsSize)
        val directMethods = readEncodedMethods(reader, directMethodsSize, isDirect = true)
        val virtualMethods = readEncodedMethods(reader, virtualMethodsSize, isDirect = false)

        val smali = DexDecompiler.buildSmali(this, summary, staticFields, instanceFields, directMethods, virtualMethods)
        val javaCode = DexDecompiler.buildPseudoJava(this, summary, staticFields, instanceFields, directMethods, virtualMethods)

        return DexClassDetail(
            summary = summary,
            staticFields = staticFields,
            instanceFields = instanceFields,
            directMethods = directMethods,
            virtualMethods = virtualMethods,
            smaliCode = smali,
            pseudoJavaCode = javaCode
        )
    }

    private fun readEncodedFields(cursor: DexCursor, count: Int): List<DexFieldItem> {
        val list = ArrayList<DexFieldItem>(count)
        var fieldIdx = 0
        repeat(count) {
            fieldIdx += cursor.readUleb128()
            val accessFlags = cursor.readUleb128()
            val (_, name, typeDesc) = getFieldDescriptor(fieldIdx)
            list.add(
                DexFieldItem(
                    name = name,
                    typeDescriptor = typeDesc,
                    javaType = DexTypeHelper.toJavaType(typeDesc),
                    accessFlags = accessFlags
                )
            )
        }
        return list
    }

    private fun readEncodedMethods(cursor: DexCursor, count: Int, isDirect: Boolean): List<DexMethodItem> {
        val list = ArrayList<DexMethodItem>(count)
        var methodIdx = 0
        val buf = ByteBuffer.wrap(rawBytes).order(ByteOrder.LITTLE_ENDIAN)
        repeat(count) {
            methodIdx += cursor.readUleb128()
            val accessFlags = cursor.readUleb128()
            val codeOffset = cursor.readUleb128()
            val ref = getMethodSignature(methodIdx)

            var registersSize = 0
            var insSize = 0
            var outsSize = 0
            var insns = ShortArray(0)

            if (codeOffset in 1 until rawBytes.size - 16) {
                buf.position(codeOffset)
                registersSize = buf.short.toInt() and 0xFFFF
                insSize = buf.short.toInt() and 0xFFFF
                outsSize = buf.short.toInt() and 0xFFFF
                buf.short // triesSize
                buf.int // debugInfoOff
                val insnsSize = buf.int
                if (insnsSize > 0 && codeOffset + 16 + insnsSize * 2 <= rawBytes.size) {
                    insns = ShortArray(insnsSize) { buf.short }
                }
            }

            list.add(
                DexMethodItem(
                    methodIdx = methodIdx,
                    name = ref.name,
                    returnType = ref.returnType,
                    parameterTypes = ref.parameterTypes,
                    accessFlags = accessFlags,
                    isDirect = isDirect,
                    registersSize = registersSize,
                    insSize = insSize,
                    outsSize = outsSize,
                    insns = insns
                )
            )
        }
        return list
    }
}

data class QuadMethodRef(
    val classDescriptor: String,
    val name: String,
    val parameterTypes: List<String>,
    val returnType: String
)

class DexCursor(private val data: ByteArray, var pos: Int) {
    fun readUleb128(): Int {
        var result = 0
        var shift = 0
        while (pos < data.size) {
            val b = data[pos++].toInt() and 0xFF
            result = result or ((b and 0x7F) shl shift)
            if ((b and 0x80) == 0) break
            shift += 7
        }
        return result
    }
}

object DexParser {
    fun parse(fileName: String, bytes: ByteArray): ParsedDexFile {
        require(bytes.size >= 0x70) { "Ukuran file DEX terlalu kecil (${bytes.size} byte)." }
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val magicBytes = ByteArray(8)
        buf.get(magicBytes)
        val magicStr = String(magicBytes, Charsets.US_ASCII)
        require(magicStr.startsWith("dex\n")) {
            "Header DEX tidak valid (magic='$magicStr')."
        }
        val version = magicStr.substring(4, 7)

        val checksum = buf.int
        val signature = ByteArray(20)
        buf.get(signature)
        val sha1Hex = signature.joinToString("") { "%02x".format(it) }

        val fileSize = buf.int
        val headerSize = buf.int
        val endianTag = buf.int
        require(endianTag == 0x12345678) { "Endian tag DEX tidak didukung: 0x${endianTag.toString(16)}" }

        buf.int // linkSize
        buf.int // linkOff
        buf.int // mapOff
        val stringIdsSize = buf.int
        val stringIdsOff = buf.int
        val typeIdsSize = buf.int
        val typeIdsOff = buf.int
        val protoIdsSize = buf.int
        val protoIdsOff = buf.int
        val fieldIdsSize = buf.int
        val fieldIdsOff = buf.int
        val methodIdsSize = buf.int
        val methodIdsOff = buf.int
        val classDefsSize = buf.int
        val classDefsOff = buf.int
        val dataSize = buf.int
        buf.int // dataOff

        // 1. Parse strings
        val strings = Array(stringIdsSize) { "" }
        if (stringIdsSize > 0 && stringIdsOff > 0) {
            buf.position(stringIdsOff)
            val strDataOffsets = IntArray(stringIdsSize) { buf.int }
            for (i in 0 until stringIdsSize) {
                strings[i] = readMutf8String(bytes, strDataOffsets[i])
            }
        }

        // 2. Parse typeIds
        val typeStringIndices = IntArray(typeIdsSize)
        if (typeIdsSize > 0 && typeIdsOff > 0) {
            buf.position(typeIdsOff)
            for (i in 0 until typeIdsSize) {
                typeStringIndices[i] = buf.int
            }
        }

        // 3. Parse protoIds
        val protoShorty = IntArray(protoIdsSize)
        val protoRet = IntArray(protoIdsSize)
        val protoParams = Array(protoIdsSize) { IntArray(0) }
        if (protoIdsSize > 0 && protoIdsOff > 0) {
            buf.position(protoIdsOff)
            val paramOffsets = IntArray(protoIdsSize)
            for (i in 0 until protoIdsSize) {
                protoShorty[i] = buf.int
                protoRet[i] = buf.int
                paramOffsets[i] = buf.int
            }
            for (i in 0 until protoIdsSize) {
                val pOff = paramOffsets[i]
                if (pOff > 0 && pOff + 4 <= bytes.size) {
                    buf.position(pOff)
                    val count = buf.int.coerceIn(0, 256)
                    if (pOff + 4 + count * 2 <= bytes.size) {
                        protoParams[i] = IntArray(count) { buf.short.toInt() and 0xFFFF }
                    }
                }
            }
        }

        // 4. Parse fieldIds
        val fieldCls = IntArray(fieldIdsSize)
        val fieldType = IntArray(fieldIdsSize)
        val fieldName = IntArray(fieldIdsSize)
        if (fieldIdsSize > 0 && fieldIdsOff > 0) {
            buf.position(fieldIdsOff)
            for (i in 0 until fieldIdsSize) {
                fieldCls[i] = buf.short.toInt() and 0xFFFF
                fieldType[i] = buf.short.toInt() and 0xFFFF
                fieldName[i] = buf.int
            }
        }

        // 5. Parse methodIds
        val methodCls = IntArray(methodIdsSize)
        val methodProto = IntArray(methodIdsSize)
        val methodName = IntArray(methodIdsSize)
        if (methodIdsSize > 0 && methodIdsOff > 0) {
            buf.position(methodIdsOff)
            for (i in 0 until methodIdsSize) {
                methodCls[i] = buf.short.toInt() and 0xFFFF
                methodProto[i] = buf.short.toInt() and 0xFFFF
                methodName[i] = buf.int
            }
        }

        // 6. Parse classDefs
        val classList = ArrayList<DexClassSummary>(classDefsSize)
        if (classDefsSize > 0 && classDefsOff > 0) {
            for (i in 0 until classDefsSize) {
                val off = classDefsOff + i * 32
                if (off + 32 > bytes.size) break
                buf.position(off)
                val classIdx = buf.int
                val accessFlags = buf.int
                val superIdx = buf.int
                val interfacesOff = buf.int
                val sourceFileIdx = buf.int
                buf.int // annotationsOff
                val classDataOff = buf.int
                buf.int // staticValuesOff

                val desc = strings.getOrNull(typeStringIndices.getOrNull(classIdx) ?: -1) ?: "Ljava/lang/Object;"
                val javaName = DexTypeHelper.toJavaType(desc)
                val lastDot = javaName.lastIndexOf('.')
                val pkg = if (lastDot > 0) javaName.substring(0, lastDot) else "(default)"
                val simple = if (lastDot >= 0) javaName.substring(lastDot + 1) else javaName

                val superDesc = if (superIdx >= 0) {
                    strings.getOrNull(typeStringIndices.getOrNull(superIdx) ?: -1)
                } else null

                val interfaces = if (interfacesOff > 0 && interfacesOff + 4 <= bytes.size) {
                    buf.position(interfacesOff)
                    val ifCount = buf.int.coerceIn(0, 128)
                    List(ifCount) {
                        val tIdx = buf.short.toInt() and 0xFFFF
                        strings.getOrNull(typeStringIndices.getOrNull(tIdx) ?: -1) ?: "?"
                    }
                } else emptyList()

                val sourceFile = if (sourceFileIdx >= 0) strings.getOrNull(sourceFileIdx) else null

                classList.add(
                    DexClassSummary(
                        classIdx = classIdx,
                        descriptor = desc,
                        javaName = javaName,
                        simpleName = simple,
                        packageName = pkg,
                        superDescriptor = superDesc,
                        interfaceDescriptors = interfaces,
                        accessFlags = accessFlags,
                        sourceFile = sourceFile,
                        classDataOffset = classDataOff
                    )
                )
            }
        }

        val headerInfo = DexHeaderInfo(
            magic = magicStr.replace("\n", "\\n").trimEnd('\u0000'),
            version = version,
            checksum = "0x${checksum.toUInt().toString(16).padStart(8, '0')}",
            sha1SignatureHex = sha1Hex,
            fileSize = if (fileSize > 0) fileSize else bytes.size,
            stringCount = stringIdsSize,
            typeCount = typeIdsSize,
            protoCount = protoIdsSize,
            fieldCount = fieldIdsSize,
            methodCount = methodIdsSize,
            classCount = classDefsSize,
            dataSize = dataSize
        )

        return ParsedDexFile(
            fileName = fileName,
            rawBytes = bytes,
            header = headerInfo,
            strings = strings,
            typeStringIndices = typeStringIndices,
            protoShortyIndices = protoShorty,
            protoReturnTypeIndices = protoRet,
            protoParamTypeIndices = protoParams,
            fieldClassIndices = fieldCls,
            fieldTypeIndices = fieldType,
            fieldNameIndices = fieldName,
            methodClassIndices = methodCls,
            methodProtoIndices = methodProto,
            methodNameIndices = methodName,
            classes = classList.sortedBy { it.javaName }
        )
    }

    private fun readMutf8String(bytes: ByteArray, offset: Int): String {
        if (offset < 0 || offset >= bytes.size) return ""
        val cursor = DexCursor(bytes, offset)
        val utf16Len = cursor.readUleb128()
        if (utf16Len == 0) return ""
        val out = CharArray(utf16Len.coerceAtMost(65536))
        var outIdx = 0
        var p = cursor.pos
        while (p < bytes.size && outIdx < out.size) {
            val a = bytes[p++].toInt() and 0xFF
            if (a == 0) break
            if (a < 0x80) {
                out[outIdx++] = a.toChar()
            } else if ((a and 0xE0) == 0xC0) {
                if (p >= bytes.size) break
                val b = bytes[p++].toInt() and 0xFF
                out[outIdx++] = (((a and 0x1F) shl 6) or (b and 0x3F)).toChar()
            } else if ((a and 0xF0) == 0xE0) {
                if (p + 1 >= bytes.size) break
                val b = bytes[p++].toInt() and 0xFF
                val c = bytes[p++].toInt() and 0xFF
                out[outIdx++] = (((a and 0x0F) shl 12) or ((b and 0x3F) shl 6) or (c and 0x3F)).toChar()
            } else {
                break
            }
        }
        return String(out, 0, outIdx)
    }
}
