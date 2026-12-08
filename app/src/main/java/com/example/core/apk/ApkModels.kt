package com.example.core.apk

enum class ApkEntryCategory(val label: String) {
    MANIFEST("Manifest"),
    DEX("DEX Bytecode"),
    RESOURCES("Resources"),
    NATIVE_LIB("Native (.so)"),
    SIGNING("Signing"),
    ASSETS("Assets"),
    OTHER("Lainnya")
}

data class ApkEntryItem(
    val name: String,
    val compressedSize: Long,
    val uncompressedSize: Long,
    val crc: Long,
    val method: Int,
    val isDirectory: Boolean,
    val category: ApkEntryCategory
) {
    val compressionLabel: String
        get() = if (method == java.util.zip.ZipEntry.STORED) "STORED" else "DEFLATED"
}

data class ExtensionPreset(
    val extension: String,
    val label: String,
    val description: String
)

val DEFAULT_EXTENSION_PRESETS = listOf(
    ExtensionPreset(".apk", "APK", "Paket aplikasi Android standar"),
    ExtensionPreset(".zip", "ZIP", "Arsip ZIP universal untuk ekstraksi"),
    ExtensionPreset(".apks", "APKS", "Split APK bundle archive"),
    ExtensionPreset(".xapk", "XAPK", "Paket APK + OBB / split resources"),
    ExtensionPreset(".jar", "JAR", "Arsip Java / kompatibel tool dekode"),
    ExtensionPreset(".bak", "BAK", "Cadangan arsip sebelum modifikasi")
)

data class ApkInspectionSession(
    val sourceFileName: String,
    val baseName: String,
    val currentExtension: String,
    val targetExtension: String,
    val fileSizeBytes: Long,
    val entries: List<ApkEntryItem>,
    val dexFiles: List<String>,
    val hasModifiedManifest: Boolean = false,
    val renamedEntries: Map<String, String> = emptyMap(),
    val removedEntries: Set<String> = emptySet(),
    val isSelfApk: Boolean = false
) {
    val outputFileName: String
        get() {
            val cleanExt = if (targetExtension.startsWith(".")) targetExtension else ".$targetExtension"
            return "$baseName$cleanExt"
        }

    val totalDexCount: Int get() = dexFiles.size
    val totalNativeLibs: Int get() = entries.count { it.category == ApkEntryCategory.NATIVE_LIB }
}
