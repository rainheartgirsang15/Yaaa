package com.example.core.apk

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class LoadedApkWorkspace(
    val session: ApkInspectionSession,
    val workingFile: File,
    val manifestDocument: AxmlDocument?,
    val manifestRawBytes: ByteArray?,
    val manifestPlainXml: String?,
    val standaloneDexBytes: ByteArray? = null
)

object ApkArchiveManager {

    suspend fun loadFromUri(context: Context, uri: Uri): LoadedApkWorkspace = withContext(Dispatchers.IO) {
        val displayName = runCatching { resolveDisplayName(context, uri) }.getOrNull() ?: "package.apk"
        val cacheDir = File(context.cacheDir, "apk_workspace").apply { mkdirs() }
        val tempFile = File(cacheDir, "active_workspace.bin")

        try {
            var copied = context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(tempFile).use { output -> input.copyTo(output) }
                true
            } ?: false

            if (!copied) {
                copied = context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                    FileInputStream(pfd.fileDescriptor).use { input ->
                        FileOutputStream(tempFile).use { output -> input.copyTo(output) }
                    }
                    true
                } ?: false
            }

            if (!copied) {
                context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { afd ->
                    afd.createInputStream().use { input ->
                        FileOutputStream(tempFile).use { output -> input.copyTo(output) }
                    }
                    copied = true
                }
            }

            if (!copied) {
                error("Gagal membuka berkas dari URI: $uri")
            }
        } catch (e: SecurityException) {
            val msg = e.message.orEmpty()
            if (msg.contains("has no access to content://media/") || msg.contains("externalstorage")) {
                error(
                    "Pemilih sistem Android memblokir URI MediaStore ($msg). " +
                        "Solusi: Buka aplikasi 'File Saya' (My Files) → tekan lama file APK → pilih 'Bagikan / Share' → pilih APK Forge, " +
                        "atau pilih file langsung lewat folder Penyimpanan Internal / Download (bukan tab Terbaru)."
                )
            }
            throw e
        } catch (e: Exception) {
            val msg = e.message.orEmpty()
            if (msg.contains("has no access to content://media/")) {
                error(
                    "Pemilih sistem Android memblokir URI MediaStore tersebut. " +
                        "Solusi: Buka 'File Saya' (My Files) → Bagikan (Share) file APK ke APK Forge, " +
                        "atau pilih file dari folder Penyimpanan Internal / Download."
                )
            }
            throw e
        }

        parseWorkspaceFile(tempFile, displayName, isSelfApk = false)
    }

    suspend fun loadSelfApk(context: Context): LoadedApkWorkspace = withContext(Dispatchers.IO) {
        val sourceApk = File(context.applicationInfo.sourceDir)
        val cacheDir = File(context.cacheDir, "apk_workspace").apply { mkdirs() }
        val tempFile = File(cacheDir, "active_workspace.bin")
        FileInputStream(sourceApk).use { input ->
            FileOutputStream(tempFile).use { output ->
                input.copyTo(output)
            }
        }
        parseWorkspaceFile(tempFile, "APKForge-Self.apk", isSelfApk = true)
    }

    private fun parseWorkspaceFile(
        file: File,
        displayName: String,
        isSelfApk: Boolean
    ): LoadedApkWorkspace {
        val dotIndex = displayName.lastIndexOf('.')
        val baseName = if (dotIndex > 0) displayName.substring(0, dotIndex) else displayName
        val ext = if (dotIndex > 0) displayName.substring(dotIndex) else ".apk"

        // Check if user opened a raw .dex file directly
        val header = ByteArray(4)
        FileInputStream(file).use { it.read(header) }
        val isRawDex = header[0] == 'd'.code.toByte() &&
            header[1] == 'e'.code.toByte() &&
            header[2] == 'x'.code.toByte() &&
            header[3] == '\n'.code.toByte()

        if (isRawDex) {
            val dexBytes = file.readBytes()
            val entry = ApkEntryItem(
                name = displayName,
                compressedSize = file.length(),
                uncompressedSize = file.length(),
                crc = 0L,
                method = ZipEntry.STORED,
                isDirectory = false,
                category = ApkEntryCategory.DEX
            )
            return LoadedApkWorkspace(
                session = ApkInspectionSession(
                    sourceFileName = displayName,
                    baseName = baseName,
                    currentExtension = ext,
                    targetExtension = ext,
                    fileSizeBytes = file.length(),
                    entries = listOf(entry),
                    dexFiles = listOf(displayName),
                    isSelfApk = false
                ),
                workingFile = file,
                manifestDocument = null,
                manifestRawBytes = null,
                manifestPlainXml = null,
                standaloneDexBytes = dexBytes
            )
        }

        val entries = mutableListOf<ApkEntryItem>()
        val dexFiles = mutableListOf<String>()
        var manifestBytes: ByteArray? = null

        ZipFile(file).use { zip ->
            val enumeration = zip.entries()
            while (enumeration.hasMoreElements()) {
                val entry = enumeration.nextElement()
                val category = categorizeEntry(entry.name)
                if (category == ApkEntryCategory.DEX && !entry.isDirectory) {
                    dexFiles.add(entry.name)
                }
                if (entry.name == "AndroidManifest.xml" && !entry.isDirectory) {
                    manifestBytes = zip.getInputStream(entry).use { it.readBytes() }
                }
                entries.add(
                    ApkEntryItem(
                        name = entry.name,
                        compressedSize = entry.compressedSize.coerceAtLeast(0L),
                        uncompressedSize = entry.size.coerceAtLeast(0L),
                        crc = entry.crc.coerceAtLeast(0L),
                        method = entry.method,
                        isDirectory = entry.isDirectory,
                        category = category
                    )
                )
            }
        }

        val sortedDex = dexFiles.sortedWith(compareBy<String> { it.length }.thenBy { it })
        var parsedManifest: AxmlDocument? = null
        var manifestPlainXml: String? = null
        manifestBytes?.let { raw ->
            val isPlainXml = raw.size > 5 && raw[0] == '<'.code.toByte()
            if (isPlainXml) {
                manifestPlainXml = raw.toString(Charsets.UTF_8)
            } else {
                parsedManifest = runCatching { AxmlCodec.parse(raw) }.getOrNull()
                manifestPlainXml = parsedManifest?.toXmlString()
            }
        }

        return LoadedApkWorkspace(
            session = ApkInspectionSession(
                sourceFileName = displayName,
                baseName = baseName,
                currentExtension = ext,
                targetExtension = ext,
                fileSizeBytes = file.length(),
                entries = entries.sortedBy { it.name },
                dexFiles = sortedDex,
                isSelfApk = isSelfApk
            ),
            workingFile = file,
            manifestDocument = parsedManifest,
            manifestRawBytes = manifestBytes,
            manifestPlainXml = manifestPlainXml
        )
    }

    suspend fun readEntryBytes(workspace: LoadedApkWorkspace, entryName: String): ByteArray? =
        withContext(Dispatchers.IO) {
            if (workspace.standaloneDexBytes != null) {
                return@withContext workspace.standaloneDexBytes
            }
            ZipFile(workspace.workingFile).use { zip ->
                val entry = zip.getEntry(entryName) ?: return@withContext null
                zip.getInputStream(entry).use { it.readBytes() }
            }
        }

    /**
     * Exports the archive (or standalone DEX) to [destinationUri], applying:
     * - Modified binary AndroidManifest.xml (if edited)
     * - Entry renames / deletions
     * - User-selected output extension (handled by CreateDocument filename)
     */
    suspend fun exportArchive(
        context: Context,
        workspace: LoadedApkWorkspace,
        destinationUri: Uri,
        updatedManifestBytes: ByteArray?,
        renamedEntries: Map<String, String>,
        removedEntries: Set<String>
    ): Long = withContext(Dispatchers.IO) {
        var totalWritten = 0L
        context.contentResolver.openOutputStream(destinationUri)?.use { rawOut ->
            if (workspace.standaloneDexBytes != null) {
                rawOut.write(workspace.standaloneDexBytes)
                rawOut.flush()
                return@withContext workspace.standaloneDexBytes.size.toLong()
            }

            ZipOutputStream(rawOut).use { zos ->
                ZipInputStream(FileInputStream(workspace.workingFile)).use { zis ->
                    var entry = zis.nextEntry
                    while (entry != null) {
                        val originalName = entry.name
                        if (originalName !in removedEntries) {
                            val finalName = renamedEntries[originalName] ?: originalName
                            val entryBytes = if (originalName == "AndroidManifest.xml" && updatedManifestBytes != null) {
                                updatedManifestBytes
                            } else {
                                val baos = ByteArrayOutputStream()
                                zis.copyTo(baos)
                                baos.toByteArray()
                            }

                            val newEntry = ZipEntry(finalName)
                            if (entry.method == ZipEntry.STORED || finalName == "resources.arsc") {
                                val crc = CRC32().apply { update(entryBytes) }.value
                                newEntry.method = ZipEntry.STORED
                                newEntry.size = entryBytes.size.toLong()
                                newEntry.compressedSize = entryBytes.size.toLong()
                                newEntry.crc = crc
                            } else {
                                newEntry.method = ZipEntry.DEFLATED
                            }

                            zos.putNextEntry(newEntry)
                            if (!entry.isDirectory) {
                                zos.write(entryBytes)
                                totalWritten += entryBytes.size
                            }
                            zos.closeEntry()
                        }
                        zis.closeEntry()
                        entry = zis.nextEntry
                    }
                }
            }
        } ?: error("Tidak dapat membuka stream output untuk menyimpan file.")
        totalWritten
    }

    private fun categorizeEntry(name: String): ApkEntryCategory {
        return when {
            name == "AndroidManifest.xml" -> ApkEntryCategory.MANIFEST
            name.endsWith(".dex", ignoreCase = true) -> ApkEntryCategory.DEX
            name == "resources.arsc" || name.startsWith("res/") -> ApkEntryCategory.RESOURCES
            name.startsWith("lib/") && name.endsWith(".so") -> ApkEntryCategory.NATIVE_LIB
            name.startsWith("META-INF/") -> ApkEntryCategory.SIGNING
            name.startsWith("assets/") -> ApkEntryCategory.ASSETS
            else -> ApkEntryCategory.OTHER
        }
    }

    private fun resolveDisplayName(context: Context, uri: Uri): String? {
        if (uri.scheme == "content") {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) return cursor.getString(idx)
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/')
    }
}
