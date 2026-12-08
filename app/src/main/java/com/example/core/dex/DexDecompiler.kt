package com.example.core.dex

/**
 * Dalvik Bytecode Disassembler (Smali) and Pseudo-Java Decompiler.
 */
object DexDecompiler {

    private data class DecodedInstruction(
        val offset: Int,
        val sizeInUnits: Int,
        val opcodeName: String,
        val smaliText: String,
        val pseudoJava: String?
    )

    fun buildSmali(
        dex: ParsedDexFile,
        summary: DexClassSummary,
        staticFields: List<DexFieldItem>,
        instanceFields: List<DexFieldItem>,
        directMethods: List<DexMethodItem>,
        virtualMethods: List<DexMethodItem>
    ): String {
        val sb = StringBuilder()
        val flags = DexTypeHelper.formatAccessFlags(summary.accessFlags)
        sb.append(".class ").append(flags).append(if (flags.isNotEmpty()) " " else "")
            .append(summary.descriptor).append("\n")
        summary.superDescriptor?.let {
            sb.append(".super ").append(it).append("\n")
        }
        summary.sourceFile?.let {
            sb.append(".source \"").append(it).append("\"\n")
        }
        summary.interfaceDescriptors.forEach {
            sb.append(".implements ").append(it).append("\n")
        }

        if (staticFields.isNotEmpty()) {
            sb.append("\n# static fields\n")
            staticFields.forEach { f ->
                val fFlags = DexTypeHelper.formatAccessFlags(f.accessFlags)
                sb.append(".field ").append(fFlags).append(if (fFlags.isNotEmpty()) " " else "")
                    .append(f.name).append(":").append(f.typeDescriptor).append("\n")
            }
        }

        if (instanceFields.isNotEmpty()) {
            sb.append("\n# instance fields\n")
            instanceFields.forEach { f ->
                val fFlags = DexTypeHelper.formatAccessFlags(f.accessFlags)
                sb.append(".field ").append(fFlags).append(if (fFlags.isNotEmpty()) " " else "")
                    .append(f.name).append(":").append(f.typeDescriptor).append("\n")
            }
        }

        val allMethods = directMethods + virtualMethods
        allMethods.forEach { m ->
            sb.append("\n# ").append(if (m.isDirect) "direct method" else "virtual method").append("\n")
            val mFlags = DexTypeHelper.formatAccessFlags(m.accessFlags, isMethod = true)
            sb.append(".method ").append(mFlags).append(if (mFlags.isNotEmpty()) " " else "")
                .append(m.name).append("(").append(m.parameterTypes.joinToString("")).append(")")
                .append(m.returnType).append("\n")
            if (m.insns.isNotEmpty()) {
                sb.append("    .registers ").append(m.registersSize).append("\n")
                val instructions = disassembleMethod(dex, m)
                instructions.forEach { ins ->
                    sb.append("    ").append(ins.smaliText).append("\n")
                }
            }
            sb.append(".end method\n")
        }
        return sb.toString()
    }

    fun buildPseudoJava(
        dex: ParsedDexFile,
        summary: DexClassSummary,
        staticFields: List<DexFieldItem>,
        instanceFields: List<DexFieldItem>,
        directMethods: List<DexMethodItem>,
        virtualMethods: List<DexMethodItem>
    ): String {
        val sb = StringBuilder()
        if (summary.packageName != "(default)") {
            sb.append("package ").append(summary.packageName).append(";\n\n")
        }
        summary.sourceFile?.let {
            sb.append("// Source: ").append(it).append("\n")
        }
        val flags = DexTypeHelper.formatAccessFlags(summary.accessFlags).ifEmpty { "class" }
        val kind = if (flags.contains("interface")) "" else if (flags.contains("enum")) "" else "class "
        sb.append(flags).append(" ").append(kind).append(summary.simpleName)
        summary.superDescriptor?.takeIf { it != "Ljava/lang/Object;" }?.let {
            sb.append(" extends ").append(DexTypeHelper.shortJavaType(it))
        }
        if (summary.interfaceDescriptors.isNotEmpty()) {
            sb.append(" implements ")
                .append(summary.interfaceDescriptors.joinToString(", ") { DexTypeHelper.shortJavaType(it) })
        }
        sb.append(" {\n")

        (staticFields + instanceFields).forEach { f ->
            val fFlags = DexTypeHelper.formatAccessFlags(f.accessFlags)
            sb.append("    ").append(fFlags).append(if (fFlags.isNotEmpty()) " " else "")
                .append(DexTypeHelper.shortJavaType(f.typeDescriptor)).append(" ")
                .append(f.name).append(";\n")
        }

        (directMethods + virtualMethods).forEach { m ->
            sb.append("\n")
            val mFlags = DexTypeHelper.formatAccessFlags(m.accessFlags, isMethod = true)
            val paramOffset = (m.registersSize - m.insSize).coerceAtLeast(0)
            val isStatic = (m.accessFlags and 0x0008) != 0
            val paramsStr = m.parameterTypes.mapIndexed { idx, pDesc ->
                val regNum = paramOffset + (if (isStatic) 0 else 1) + idx
                "${DexTypeHelper.shortJavaType(pDesc)} p$idx /* v$regNum */"
            }.joinToString(", ")

            val retStr = if (m.name == "<init>") "" else "${DexTypeHelper.shortJavaType(m.returnType)} "
            val displayName = if (m.name == "<init>") summary.simpleName else m.name
            sb.append("    ").append(mFlags).append(if (mFlags.isNotEmpty()) " " else "")
                .append(retStr).append(displayName).append("(").append(paramsStr).append(")")

            if (m.insns.isEmpty()) {
                sb.append(";\n")
            } else {
                sb.append(" {\n")
                val decoded = disassembleMethod(dex, m)
                val maxLines = 180
                decoded.take(maxLines).forEach { ins ->
                    val line = ins.pseudoJava
                    if (!line.isNullOrBlank()) {
                        sb.append("        ").append(line).append("\n")
                    }
                }
                if (decoded.size > maxLines) {
                    sb.append("        // ... ${decoded.size - maxLines} instruksi bytecode lainnya (lihat tab Smali)\n")
                }
                sb.append("    }\n")
            }
        }
        sb.append("}\n")
        return sb.toString()
    }

    private fun disassembleMethod(dex: ParsedDexFile, method: DexMethodItem): List<DecodedInstruction> {
        val code = method.insns
        val result = mutableListOf<DecodedInstruction>()
        var i = 0
        val regState = mutableMapOf<Int, String>()

        while (i < code.size) {
            val unit0 = code[i].toInt() and 0xFFFF
            val op = unit0 and 0xFF
            val hi = (unit0 ushr 8) and 0xFF

            // Handle payload tables if encountered in code stream
            if (unit0 == 0x0100 && i + 1 < code.size) {
                val size = code[i + 1].toInt() and 0xFFFF
                val units = 4 + size * 2
                result.add(DecodedInstruction(i, units, "packed-switch-data", ":pswitch_data_${i.toString(16)}", null))
                i += units.coerceAtLeast(1)
                continue
            }
            if (unit0 == 0x0200 && i + 1 < code.size) {
                val size = code[i + 1].toInt() and 0xFFFF
                val units = 2 + size * 4
                result.add(DecodedInstruction(i, units, "sparse-switch-data", ":sswitch_data_${i.toString(16)}", null))
                i += units.coerceAtLeast(1)
                continue
            }
            if (unit0 == 0x0300 && i + 3 < code.size) {
                val elemWidth = code[i + 1].toInt() and 0xFFFF
                val count = ((code[i + 3].toInt() and 0xFFFF) shl 16) or (code[i + 2].toInt() and 0xFFFF)
                val units = 4 + ((count * elemWidth + 1) / 2)
                result.add(DecodedInstruction(i, units, "fill-array-data", ":array_${i.toString(16)}", null))
                i += units.coerceAtLeast(1)
                continue
            }

            val ins = decodeOpcode(dex, code, i, op, hi, regState)
            result.add(ins)
            i += ins.sizeInUnits.coerceAtLeast(1)
        }
        return result
    }

    private fun decodeOpcode(
        dex: ParsedDexFile,
        code: ShortArray,
        pos: Int,
        op: Int,
        hi: Int,
        regs: MutableMap<Int, String>
    ): DecodedInstruction {
        fun u16(offset: Int): Int = if (pos + offset < code.size) code[pos + offset].toInt() and 0xFFFF else 0
        fun s16(offset: Int): Int = if (pos + offset < code.size) code[pos + offset].toInt() else 0
        fun s32(offset: Int): Int = (u16(offset) or (s16(offset + 1) shl 16))
        fun s8hi(): Int = hi.toByte().toInt()
        fun regA4(): Int = hi and 0x0F
        fun regB4(): Int = (hi ushr 4) and 0x0F
        fun esc(s: String): String = s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n")

        return when (op) {
            0x00 -> DecodedInstruction(pos, 1, "nop", "nop", null)
            0x01 -> {
                val a = regA4(); val b = regB4()
                regs[a] = regs[b] ?: "v$b"
                DecodedInstruction(pos, 1, "move", "move v$a, v$b", "v$a = ${regs[a]};")
            }
            0x02 -> {
                val b = u16(1)
                regs[hi] = regs[b] ?: "v$b"
                DecodedInstruction(pos, 2, "move/from16", "move/from16 v$hi, v$b", "v$hi = ${regs[hi]};")
            }
            0x07 -> {
                val a = regA4(); val b = regB4()
                regs[a] = regs[b] ?: "v$b"
                DecodedInstruction(pos, 1, "move-object", "move-object v$a, v$b", "v$a = ${regs[a]};")
            }
            0x08 -> {
                val b = u16(1)
                regs[hi] = regs[b] ?: "v$b"
                DecodedInstruction(pos, 2, "move-object/from16", "move-object/from16 v$hi, v$b", "v$hi = ${regs[hi]};")
            }
            0x0A, 0x0B, 0x0C -> {
                val name = when (op) { 0x0A -> "move-result"; 0x0B -> "move-result-wide"; else -> "move-result-object" }
                val lastCall = regs[-1] ?: "result"
                regs[hi] = lastCall
                DecodedInstruction(pos, 1, name, "$name v$hi", "var v$hi = $lastCall;")
            }
            0x0D -> DecodedInstruction(pos, 1, "move-exception", "move-exception v$hi", "catch (Exception v$hi)")
            0x0E -> DecodedInstruction(pos, 1, "return-void", "return-void", "return;")
            0x0F, 0x10, 0x11 -> {
                val name = when (op) { 0x0F -> "return"; 0x10 -> "return-wide"; else -> "return-object" }
                val v = regs[hi] ?: "v$hi"
                DecodedInstruction(pos, 1, name, "$name v$hi", "return $v;")
            }
            0x12 -> {
                val a = regA4()
                val lit = (s8hi() shr 4)
                regs[a] = lit.toString()
                DecodedInstruction(pos, 1, "const/4", "const/4 v$a, #int $lit", "int v$a = $lit;")
            }
            0x13 -> {
                val lit = s16(1)
                regs[hi] = lit.toString()
                DecodedInstruction(pos, 2, "const/16", "const/16 v$hi, #int $lit", "int v$hi = $lit;")
            }
            0x14 -> {
                val lit = s32(1)
                regs[hi] = lit.toString()
                DecodedInstruction(pos, 3, "const", "const v$hi, #int $lit", "int v$hi = $lit;")
            }
            0x15 -> {
                val lit = s16(1) shl 16
                regs[hi] = "0x${lit.toUInt().toString(16)}"
                DecodedInstruction(pos, 2, "const/high16", "const/high16 v$hi, #int ${regs[hi]}", "int v$hi = ${regs[hi]};")
            }
            0x16 -> {
                val lit = s16(1).toLong()
                regs[hi] = "${lit}L"
                DecodedInstruction(pos, 2, "const-wide/16", "const-wide/16 v$hi, #long $lit", "long v$hi = ${lit}L;")
            }
            0x17 -> {
                val lit = s32(1).toLong()
                regs[hi] = "${lit}L"
                DecodedInstruction(pos, 3, "const-wide/32", "const-wide/32 v$hi, #long $lit", "long v$hi = ${lit}L;")
            }
            0x1A -> {
                val strIdx = u16(1)
                val strVal = dex.strings.getOrNull(strIdx) ?: "?"
                val quoted = "\"${esc(strVal)}\""
                regs[hi] = quoted
                DecodedInstruction(pos, 2, "const-string", "const-string v$hi, $quoted", "String v$hi = $quoted;")
            }
            0x1B -> {
                val strIdx = s32(1)
                val strVal = dex.strings.getOrNull(strIdx) ?: "?"
                val quoted = "\"${esc(strVal)}\""
                regs[hi] = quoted
                DecodedInstruction(pos, 3, "const-string/jumbo", "const-string/jumbo v$hi, $quoted", "String v$hi = $quoted;")
            }
            0x1C -> {
                val typeDesc = dex.getTypeDescriptor(u16(1))
                val javaType = DexTypeHelper.shortJavaType(typeDesc)
                regs[hi] = "$javaType.class"
                DecodedInstruction(pos, 2, "const-class", "const-class v$hi, $typeDesc", "Class<?> v$hi = $javaType.class;")
            }
            0x1F -> {
                val typeDesc = dex.getTypeDescriptor(u16(1))
                val javaType = DexTypeHelper.shortJavaType(typeDesc)
                DecodedInstruction(pos, 2, "check-cast", "check-cast v$hi, $typeDesc", "v$hi = ($javaType) v$hi;")
            }
            0x20 -> {
                val a = regA4(); val b = regB4()
                val typeDesc = dex.getTypeDescriptor(u16(1))
                val javaType = DexTypeHelper.shortJavaType(typeDesc)
                DecodedInstruction(pos, 2, "instance-of", "instance-of v$a, v$b, $typeDesc", "boolean v$a = v$b instanceof $javaType;")
            }
            0x21 -> {
                val a = regA4(); val b = regB4()
                DecodedInstruction(pos, 1, "array-length", "array-length v$a, v$b", "int v$a = v$b.length;")
            }
            0x22 -> {
                val typeDesc = dex.getTypeDescriptor(u16(1))
                val javaType = DexTypeHelper.shortJavaType(typeDesc)
                regs[hi] = "new $javaType"
                DecodedInstruction(pos, 2, "new-instance", "new-instance v$hi, $typeDesc", "$javaType v$hi = new $javaType();")
            }
            0x23 -> {
                val a = regA4(); val b = regB4()
                val typeDesc = dex.getTypeDescriptor(u16(1))
                val javaType = DexTypeHelper.shortJavaType(typeDesc).removeSuffix("[]")
                DecodedInstruction(pos, 2, "new-array", "new-array v$a, v$b, $typeDesc", "var v$a = new $javaType[v$b];")
            }
            0x27 -> DecodedInstruction(pos, 1, "throw", "throw v$hi", "throw v$hi;")
            0x28 -> {
                val target = pos + s8hi()
                DecodedInstruction(pos, 1, "goto", "goto :loc_${target.toString(16)}", "goto loc_${target.toString(16)};")
            }
            0x29 -> {
                val target = pos + s16(1)
                DecodedInstruction(pos, 2, "goto/16", "goto/16 :loc_${target.toString(16)}", "goto loc_${target.toString(16)};")
            }
            0x2A -> {
                val target = pos + s32(1)
                DecodedInstruction(pos, 3, "goto/32", "goto/32 :loc_${target.toString(16)}", "goto loc_${target.toString(16)};")
            }
            in 0x32..0x37 -> {
                val a = regA4(); val b = regB4()
                val target = pos + s16(1)
                val ops = arrayOf("if-eq", "if-ne", "if-lt", "if-ge", "if-gt", "if-le")
                val syms = arrayOf("==", "!=", "<", ">=", ">", "<=")
                val idx = op - 0x32
                DecodedInstruction(pos, 2, ops[idx], "${ops[idx]} v$a, v$b, :loc_${target.toString(16)}", "if (v$a ${syms[idx]} v$b) goto loc_${target.toString(16)};")
            }
            in 0x38..0x3D -> {
                val target = pos + s16(1)
                val ops = arrayOf("if-eqz", "if-nez", "if-ltz", "if-gez", "if-gtz", "if-lez")
                val syms = arrayOf("== 0", "!= 0", "< 0", ">= 0", "> 0", "<= 0")
                val idx = op - 0x38
                DecodedInstruction(pos, 2, ops[idx], "${ops[idx]} v$hi, :loc_${target.toString(16)}", "if (v$hi ${syms[idx]}) goto loc_${target.toString(16)};")
            }
            in 0x52..0x5F -> {
                val a = regA4(); val b = regB4()
                val (cls, name, typeDesc) = dex.getFieldDescriptor(u16(1))
                val isPut = op >= 0x59
                val opName = when (op) {
                    0x52 -> "iget"; 0x53 -> "iget-wide"; 0x54 -> "iget-object"; 0x55 -> "iget-boolean"
                    0x56 -> "iget-byte"; 0x57 -> "iget-char"; 0x58 -> "iget-short"
                    0x59 -> "iput"; 0x5A -> "iput-wide"; 0x5B -> "iput-object"; 0x5C -> "iput-boolean"
                    0x5D -> "iput-byte"; 0x5E -> "iput-char"; else -> "iput-short"
                }
                val javaLine = if (isPut) "v$b.$name = ${regs[a] ?: "v$a"};" else "var v$a = v$b.$name;"
                if (!isPut) regs[a] = "v$b.$name"
                DecodedInstruction(pos, 2, opName, "$opName v$a, v$b, $cls->$name:$typeDesc", javaLine)
            }
            in 0x60..0x6D -> {
                val (cls, name, typeDesc) = dex.getFieldDescriptor(u16(1))
                val shortCls = DexTypeHelper.shortJavaType(cls)
                val isPut = op >= 0x67
                val opName = when (op) {
                    0x60 -> "sget"; 0x61 -> "sget-wide"; 0x62 -> "sget-object"; 0x63 -> "sget-boolean"
                    0x64 -> "sget-byte"; 0x65 -> "sget-char"; 0x66 -> "sget-short"
                    0x67 -> "sput"; 0x68 -> "sput-wide"; 0x69 -> "sput-object"; 0x6A -> "sput-boolean"
                    0x6B -> "sput-byte"; 0x6C -> "sput-char"; else -> "sput-short"
                }
                val javaLine = if (isPut) "$shortCls.$name = ${regs[hi] ?: "v$hi"};" else "var v$hi = $shortCls.$name;"
                if (!isPut) regs[hi] = "$shortCls.$name"
                DecodedInstruction(pos, 2, opName, "$opName v$hi, $cls->$name:$typeDesc", javaLine)
            }
            in 0x6E..0x72 -> {
                val count = (hi ushr 4) and 0x0F
                val methodIdx = u16(1)
                val regWord = u16(2)
                val argRegs = mutableListOf<Int>()
                if (count >= 1) argRegs.add(regWord and 0x0F)
                if (count >= 2) argRegs.add((regWord ushr 4) and 0x0F)
                if (count >= 3) argRegs.add((regWord ushr 8) and 0x0F)
                if (count >= 4) argRegs.add((regWord ushr 12) and 0x0F)
                if (count >= 5) argRegs.add(hi and 0x0F)

                val ref = dex.getMethodSignature(methodIdx)
                val opName = when (op) {
                    0x6E -> "invoke-virtual"
                    0x6F -> "invoke-super"
                    0x70 -> "invoke-direct"
                    0x71 -> "invoke-static"
                    else -> "invoke-interface"
                }
                val regListStr = argRegs.joinToString(", ") { "v$it" }
                val sigStr = "${ref.classDescriptor}->${ref.name}(${ref.parameterTypes.joinToString("")})${ref.returnType}"
                val isStatic = op == 0x71
                val shortCls = DexTypeHelper.shortJavaType(ref.classDescriptor)
                val callArgs = (if (isStatic) argRegs else argRegs.drop(1))
                    .joinToString(", ") { regs[it] ?: "v$it" }
                val receiver = if (isStatic) shortCls else (argRegs.firstOrNull()?.let { "v$it" } ?: shortCls)
                val callExpr = if (ref.name == "<init>") "new $shortCls($callArgs)" else "$receiver.${ref.name}($callArgs)"
                if (ref.returnType != "V") regs[-1] = callExpr
                DecodedInstruction(pos, 3, opName, "$opName {$regListStr}, $sigStr", "$callExpr;")
            }
            in 0x74..0x78 -> {
                val count = hi
                val methodIdx = u16(1)
                val firstReg = u16(2)
                val ref = dex.getMethodSignature(methodIdx)
                val opName = when (op) {
                    0x74 -> "invoke-virtual/range"
                    0x75 -> "invoke-super/range"
                    0x76 -> "invoke-direct/range"
                    0x77 -> "invoke-static/range"
                    else -> "invoke-interface/range"
                }
                val endReg = (firstReg + count - 1).coerceAtLeast(firstReg)
                val sigStr = "${ref.classDescriptor}->${ref.name}(${ref.parameterTypes.joinToString("")})${ref.returnType}"
                val shortCls = DexTypeHelper.shortJavaType(ref.classDescriptor)
                val expr = "$shortCls.${ref.name}(v$firstReg..v$endReg)"
                if (ref.returnType != "V") regs[-1] = expr
                DecodedInstruction(pos, 3, opName, "$opName {v$firstReg .. v$endReg}, $sigStr", "$expr;")
            }
            in 0x90..0x9B -> {
                val dest = hi
                val pair = u16(1)
                val b = pair and 0xFF
                val c = (pair ushr 8) and 0xFF
                val names = arrayOf("add-int", "sub-int", "mul-int", "div-int", "rem-int", "and-int", "or-int", "xor-int", "shl-int", "shr-int", "ushr-int", "add-long")
                val syms = arrayOf("+", "-", "*", "/", "%", "&", "|", "^", "<<", ">>", ">>>", "+")
                val idx = op - 0x90
                DecodedInstruction(pos, 2, names[idx], "${names[idx]} v$dest, v$b, v$c", "v$dest = v$b ${syms[idx]} v$c;")
            }
            in 0xB0..0xBF -> {
                val a = regA4(); val b = regB4()
                DecodedInstruction(pos, 1, "binop/2addr", "binop/2addr_${op.toString(16)} v$a, v$b", "v$a /* op_${op.toString(16)} */= v$b;")
            }
            else -> {
                val units = opcodeSizeInUnits(op)
                val hexOp = op.toString(16).padStart(2, '0')
                DecodedInstruction(pos, units, "op_0x$hexOp", "op_0x$hexOp v$hi // +${units - 1}w", "// opcode 0x$hexOp")
            }
        }
    }

    private fun opcodeSizeInUnits(op: Int): Int {
        return when (op) {
            in 0x00..0x01, 0x04, 0x07, in 0x0A..0x12, in 0x1D..0x1E, 0x21, in 0x27..0x28, in 0x3E..0x43,
            in 0x7B..0x8F, in 0xB0..0xCF -> 1
            in 0x02..0x03, in 0x05..0x06, in 0x08..0x09, 0x13, in 0x15..0x16, in 0x19..0x1A, 0x1C, in 0x1F..0x20,
            in 0x22..0x23, 0x29, in 0x32..0x3D, in 0x44..0x6D, in 0x90..0xAF, in 0xD0..0xE2 -> 2
            0x14, 0x17, 0x1B, in 0x24..0x26, in 0x2A..0x2C, in 0x2D..0x31, in 0x6E..0x78, in 0xFA..0xFE -> 3
            0x18 -> 5
            else -> 1
        }
    }
}
