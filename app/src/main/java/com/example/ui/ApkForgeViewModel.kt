package com.example.ui

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.ai.AiAnalysisMode
import com.example.core.ai.AiResponseState
import com.example.core.ai.GeminiInspectorService
import com.example.core.apk.ApkArchiveManager
import com.example.core.apk.ApkEntryCategory
import com.example.core.apk.ApkInspectionSession
import com.example.core.apk.AxmlAttribute
import com.example.core.apk.AxmlCodec
import com.example.core.apk.AxmlDocument
import com.example.core.apk.AxmlNode
import com.example.core.apk.LoadedApkWorkspace
import com.example.core.apk.ManifestSummary
import com.example.core.dex.DexClassDetail
import com.example.core.dex.DexClassSummary
import com.example.core.dex.DexParser
import com.example.core.dex.ParsedDexFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class DexCodeViewMode(val label: String) {
    PSEUDO_JAVA("Pseudo-Java"),
    SMALI("Smali Bytecode"),
    HEADER("Header DEX")
}

data class ApkForgeUiState(
    val workspace: LoadedApkWorkspace? = null,
    val session: ApkInspectionSession? = null,
    val isLoadingFile: Boolean = false,
    val fileError: String? = null,
    val targetBaseName: String = "",
    val targetExtension: String = ".apk",
    val entrySearchQuery: String = "",
    val selectedCategory: ApkEntryCategory? = null,
    val renamedEntries: Map<String, String> = emptyMap(),
    val removedEntries: Set<String> = emptySet(),
    val manifestDoc: AxmlDocument? = null,
    val manifestSummary: ManifestSummary? = null,
    val manifestXmlPreview: String = "",
    val editedManifestBytes: ByteArray? = null,
    val hasManifestEdits: Boolean = false,
    val manifestStatusMessage: String? = null,
    val selectedDexName: String? = null,
    val parsedDex: ParsedDexFile? = null,
    val isLoadingDex: Boolean = false,
    val dexError: String? = null,
    val dexClassSearch: String = "",
    val selectedClassSummary: DexClassSummary? = null,
    val selectedClassDetail: DexClassDetail? = null,
    val isDecodingClass: Boolean = false,
    val dexViewMode: DexCodeViewMode = DexCodeViewMode.PSEUDO_JAVA,
    val isExporting: Boolean = false,
    val exportMessage: String? = null,
    val showAiSheet: Boolean = false,
    val aiSheetTitle: String = "",
    val aiState: AiResponseState = AiResponseState.Idle
) {
    val outputFileName: String
        get() {
            val base = targetBaseName.ifBlank { session?.baseName ?: "modified" }
            val ext = targetExtension.trim().let {
                if (it.isEmpty()) ".apk" else if (it.startsWith(".")) it else ".$it"
            }
            return "$base$ext"
        }

    val pendingModificationCount: Int
        get() = (if (hasManifestEdits) 1 else 0) + renamedEntries.size + removedEntries.size
}

class ApkForgeViewModel : ViewModel() {

    private val aiService = GeminiInspectorService()
    private val _uiState = MutableStateFlow(ApkForgeUiState())
    val uiState: StateFlow<ApkForgeUiState> = _uiState.asStateFlow()

    private var aiJob: Job? = null

    fun openUri(context: Context, uri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingFile = true, fileError = null, exportMessage = null) }
            try {
                val loaded = ApkArchiveManager.loadFromUri(context, uri)
                applyLoadedWorkspace(loaded)
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isLoadingFile = false,
                        fileError = e.localizedMessage ?: "Gagal memuat file APK/DEX."
                    )
                }
            }
        }
    }

    fun loadSelfApk(context: Context) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingFile = true, fileError = null, exportMessage = null) }
            try {
                val loaded = ApkArchiveManager.loadSelfApk(context)
                applyLoadedWorkspace(loaded)
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isLoadingFile = false,
                        fileError = e.localizedMessage ?: "Gagal memuat APK aplikasi ini."
                    )
                }
            }
        }
    }

    fun dismissFileError() {
        _uiState.update { it.copy(fileError = null) }
    }

    private fun applyLoadedWorkspace(loaded: LoadedApkWorkspace) {
        val doc = loaded.manifestDocument
        val firstDex = loaded.session.dexFiles.firstOrNull()
        _uiState.update {
            it.copy(
                workspace = loaded,
                session = loaded.session,
                isLoadingFile = false,
                fileError = null,
                targetBaseName = loaded.session.baseName,
                targetExtension = loaded.session.currentExtension,
                entrySearchQuery = "",
                selectedCategory = null,
                renamedEntries = emptyMap(),
                removedEntries = emptySet(),
                manifestDoc = doc,
                manifestSummary = doc?.extractSummary(),
                manifestXmlPreview = loaded.manifestPlainXml.orEmpty(),
                editedManifestBytes = null,
                hasManifestEdits = false,
                manifestStatusMessage = null,
                selectedDexName = firstDex,
                parsedDex = null,
                dexError = null,
                dexClassSearch = "",
                selectedClassSummary = null,
                selectedClassDetail = null,
                exportMessage = null
            )
        }
        if (firstDex != null) {
            loadDexFile(firstDex)
        }
    }

    fun updateTargetBaseName(name: String) {
        _uiState.update { it.copy(targetBaseName = name) }
    }

    fun updateTargetExtension(ext: String) {
        _uiState.update { it.copy(targetExtension = ext) }
    }

    fun updateEntrySearch(query: String) {
        _uiState.update { it.copy(entrySearchQuery = query) }
    }

    fun selectCategoryFilter(category: ApkEntryCategory?) {
        _uiState.update { it.copy(selectedCategory = category) }
    }

    fun renameEntry(originalName: String, newName: String) {
        val trimmed = newName.trim()
        if (trimmed.isEmpty() || trimmed == originalName) return
        _uiState.update { state ->
            state.copy(renamedEntries = state.renamedEntries + (originalName to trimmed))
        }
    }

    fun toggleRemoveEntry(entryName: String) {
        _uiState.update { state ->
            val updated = if (entryName in state.removedEntries) {
                state.removedEntries - entryName
            } else {
                state.removedEntries + entryName
            }
            state.copy(removedEntries = updated)
        }
    }

    fun updateManifestCoreFields(
        packageName: String,
        versionName: String,
        versionCode: String,
        minSdk: String,
        targetSdk: String,
        appLabel: String,
        isDebuggable: Boolean,
        allowBackup: Boolean
    ) {
        val doc = _uiState.value.manifestDoc ?: return
        viewModelScope.launch {
            try {
                // Update root <manifest> attributes
                upsertAttr(doc.root, "", "", "package", null, AxmlAttribute.TYPE_STRING, packageName.trim())
                upsertAttr(
                    doc.root,
                    AxmlCodec.ANDROID_NS,
                    "android",
                    "versionName",
                    AxmlCodec.KNOWN_ANDROID_ATTR_IDS["versionName"],
                    AxmlAttribute.TYPE_STRING,
                    versionName.trim()
                )
                versionCode.trim().toIntOrNull()?.let { vCodeInt ->
                    upsertAttr(
                        doc.root,
                        AxmlCodec.ANDROID_NS,
                        "android",
                        "versionCode",
                        AxmlCodec.KNOWN_ANDROID_ATTR_IDS["versionCode"],
                        AxmlAttribute.TYPE_INT_DEC,
                        vCodeInt.toString(),
                        rawData = vCodeInt
                    )
                }

                // Update or create <uses-sdk>
                val usesSdkNode = doc.root.children.firstOrNull { it.tag == "uses-sdk" }
                    ?: AxmlNode("uses-sdk").also { doc.root.children.add(0, it) }
                minSdk.trim().toIntOrNull()?.let { minInt ->
                    upsertAttr(
                        usesSdkNode,
                        AxmlCodec.ANDROID_NS,
                        "android",
                        "minSdkVersion",
                        AxmlCodec.KNOWN_ANDROID_ATTR_IDS["minSdkVersion"],
                        AxmlAttribute.TYPE_INT_DEC,
                        minInt.toString(),
                        rawData = minInt
                    )
                }
                targetSdk.trim().toIntOrNull()?.let { targetInt ->
                    upsertAttr(
                        usesSdkNode,
                        AxmlCodec.ANDROID_NS,
                        "android",
                        "targetSdkVersion",
                        AxmlCodec.KNOWN_ANDROID_ATTR_IDS["targetSdkVersion"],
                        AxmlAttribute.TYPE_INT_DEC,
                        targetInt.toString(),
                        rawData = targetInt
                    )
                }

                // Update <application>
                val appNode = doc.root.children.firstOrNull { it.tag == "application" }
                if (appNode != null) {
                    if (appLabel.isNotBlank() && !appLabel.startsWith("@0x")) {
                        upsertAttr(
                            appNode,
                            AxmlCodec.ANDROID_NS,
                            "android",
                            "label",
                            AxmlCodec.KNOWN_ANDROID_ATTR_IDS["label"],
                            AxmlAttribute.TYPE_STRING,
                            appLabel.trim()
                        )
                    }
                    upsertAttr(
                        appNode,
                        AxmlCodec.ANDROID_NS,
                        "android",
                        "debuggable",
                        AxmlCodec.KNOWN_ANDROID_ATTR_IDS["debuggable"],
                        AxmlAttribute.TYPE_INT_BOOLEAN,
                        if (isDebuggable) "true" else "false",
                        rawData = if (isDebuggable) -1 else 0
                    )
                    upsertAttr(
                        appNode,
                        AxmlCodec.ANDROID_NS,
                        "android",
                        "allowBackup",
                        AxmlCodec.KNOWN_ANDROID_ATTR_IDS["allowBackup"],
                        AxmlAttribute.TYPE_INT_BOOLEAN,
                        if (allowBackup) "true" else "false",
                        rawData = if (allowBackup) -1 else 0
                    )
                }

                reencodeManifest(doc, "Perubahan manifes berhasil dikompilasi ke Binary AXML.")
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(manifestStatusMessage = "Gagal memperbarui AXML: ${e.localizedMessage}")
                }
            }
        }
    }

    fun addManifestPermission(permissionName: String) {
        val doc = _uiState.value.manifestDoc ?: return
        val clean = permissionName.trim()
        if (clean.isEmpty()) return
        val alreadyExists = doc.root.children.any {
            it.tag == "uses-permission" &&
                it.attributes.any { a -> a.name == "name" && a.displayValue == clean }
        }
        if (alreadyExists) return

        viewModelScope.launch {
            val permNode = AxmlNode(
                tag = "uses-permission",
                attributes = mutableListOf(
                    AxmlAttribute(
                        namespaceUri = AxmlCodec.ANDROID_NS,
                        prefix = "android",
                        name = "name",
                        resourceId = AxmlCodec.KNOWN_ANDROID_ATTR_IDS["name"],
                        dataType = AxmlAttribute.TYPE_STRING,
                        rawData = 0,
                        displayValue = clean
                    )
                )
            )
            doc.root.children.add(0, permNode)
            reencodeManifest(doc, "Izin $clean ditambahkan ke Binary AXML.")
        }
    }

    fun removeManifestPermission(permissionName: String) {
        val doc = _uiState.value.manifestDoc ?: return
        viewModelScope.launch {
            doc.root.children.removeAll { node ->
                (node.tag == "uses-permission" || node.tag == "uses-permission-sdk-23") &&
                    node.attributes.any { it.name == "name" && it.displayValue == permissionName }
            }
            reencodeManifest(doc, "Izin $permissionName dihapus dari Binary AXML.")
        }
    }

    fun toggleComponentExported(componentTag: String, componentName: String, exported: Boolean) {
        val doc = _uiState.value.manifestDoc ?: return
        val appNode = doc.root.children.firstOrNull { it.tag == "application" } ?: return
        val targetNode = appNode.children.firstOrNull { node ->
            node.tag == componentTag && node.attributes.any { it.name == "name" && it.displayValue == componentName }
        } ?: return

        viewModelScope.launch {
            upsertAttr(
                targetNode,
                AxmlCodec.ANDROID_NS,
                "android",
                "exported",
                AxmlCodec.KNOWN_ANDROID_ATTR_IDS["exported"],
                AxmlAttribute.TYPE_INT_BOOLEAN,
                if (exported) "true" else "false",
                rawData = if (exported) -1 else 0
            )
            reencodeManifest(doc, "android:exported=$exported pada $componentName diperbarui.")
        }
    }

    private suspend fun reencodeManifest(doc: AxmlDocument, statusMsg: String) {
        val encoded = withContext(Dispatchers.Default) { AxmlCodec.encode(doc) }
        val reparsed = withContext(Dispatchers.Default) { AxmlCodec.parse(encoded) }
        _uiState.update {
            it.copy(
                manifestDoc = reparsed,
                manifestSummary = reparsed.extractSummary(),
                manifestXmlPreview = reparsed.toXmlString(),
                editedManifestBytes = encoded,
                hasManifestEdits = true,
                manifestStatusMessage = statusMsg
            )
        }
    }

    private fun upsertAttr(
        node: AxmlNode,
        nsUri: String,
        prefix: String,
        name: String,
        resId: Int?,
        dataType: Int,
        displayValue: String,
        rawData: Int = 0
    ) {
        val idx = node.attributes.indexOfFirst { it.name == name && it.namespaceUri == nsUri }
        val newAttr = AxmlAttribute(
            namespaceUri = nsUri,
            prefix = prefix,
            name = name,
            resourceId = resId,
            dataType = dataType,
            rawData = rawData,
            displayValue = displayValue
        )
        if (idx >= 0) {
            node.attributes[idx] = newAttr
        } else {
            node.attributes.add(newAttr)
        }
    }

    fun loadDexFile(dexName: String) {
        val workspace = _uiState.value.workspace ?: return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    selectedDexName = dexName,
                    isLoadingDex = true,
                    dexError = null,
                    selectedClassSummary = null,
                    selectedClassDetail = null
                )
            }
            try {
                val dexBytes = ApkArchiveManager.readEntryBytes(workspace, dexName)
                    ?: error("File $dexName tidak ditemukan di arsip.")
                val parsed = withContext(Dispatchers.Default) {
                    DexParser.parse(dexName, dexBytes)
                }
                _uiState.update {
                    it.copy(
                        parsedDex = parsed,
                        isLoadingDex = false,
                        dexError = null
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isLoadingDex = false,
                        dexError = e.localizedMessage ?: "Gagal mendekode file DEX."
                    )
                }
            }
        }
    }

    fun updateDexClassSearch(query: String) {
        _uiState.update { it.copy(dexClassSearch = query) }
    }

    fun selectDexViewMode(mode: DexCodeViewMode) {
        _uiState.update { it.copy(dexViewMode = mode) }
    }

    fun selectDexClass(summary: DexClassSummary) {
        val parsed = _uiState.value.parsedDex ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(selectedClassSummary = summary, isDecodingClass = true) }
            val detail = withContext(Dispatchers.Default) {
                parsed.decodeClassDetail(summary)
            }
            _uiState.update {
                it.copy(selectedClassDetail = detail, isDecodingClass = false)
            }
        }
    }

    fun clearSelectedClass() {
        _uiState.update { it.copy(selectedClassSummary = null, selectedClassDetail = null) }
    }

    fun exportModifiedArchive(context: Context, destinationUri: Uri) {
        val state = _uiState.value
        val workspace = state.workspace ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isExporting = true, exportMessage = null) }
            try {
                val bytesWritten = ApkArchiveManager.exportArchive(
                    context = context,
                    workspace = workspace,
                    destinationUri = destinationUri,
                    updatedManifestBytes = state.editedManifestBytes,
                    renamedEntries = state.renamedEntries,
                    removedEntries = state.removedEntries
                )
                val kb = bytesWritten / 1024
                _uiState.update {
                    it.copy(
                        isExporting = false,
                        exportMessage = "Berhasil mengekspor ${state.outputFileName} ($kb KB). Catatan: jika APK dimodifikasi, lakukan re-signing sebelum instalasi Android."
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isExporting = false,
                        exportMessage = "Gagal mengekspor: ${e.localizedMessage}"
                    )
                }
            }
        }
    }

    fun analyzeManifestWithAi(deepThinking: Boolean) {
        val xml = _uiState.value.manifestXmlPreview
        if (xml.isBlank()) return
        val trimmedXml = if (xml.length > 12000) xml.take(12000) + "\n<!-- ... dipotong ... -->" else xml
        val mode = if (deepThinking) AiAnalysisMode.HIGH_THINKING else AiAnalysisMode.GENERAL
        val title = if (deepThinking) "Deep Audit Manifes (Carbon High Thinking)" else "Ringkasan Manifes AI"
        val prompt = """
            Analisis AndroidManifest.xml berikut secara terstruktur:
            1. Ringkasan identitas aplikasi (package, SDK target, komponen utama).
            2. Evaluasi keamanan: cek `debuggable`, `allowBackup`, komponen `exported="true"`, dan izin sensitif.
            3. Rekomendasi perbaikan konkret untuk produksi.

            ```xml
            $trimmedXml
            ```
        """.trimIndent()
        runAiStream(title, mode, prompt)
    }

    fun explainPermissionFast(permission: String) {
        val prompt = """
            Jelaskan secara singkat dan padat (maksimal 4 poin) fungsi izin Android berikut:
            `$permission`
            Sertakan tingkat risiko (Normal / Runtime Berbahaya / Khusus) dan kapan izin ini dibutuhkan.
        """.trimIndent()
        runAiStream("Penjelasan Kilat Izin", AiAnalysisMode.LOW_LATENCY, prompt)
    }

    fun decompileClassWithAi(deepThinking: Boolean) {
        val detail = _uiState.value.selectedClassDetail ?: return
        val snippet = detail.smaliCode.take(10000)
        val mode = if (deepThinking) AiAnalysisMode.HIGH_THINKING else AiAnalysisMode.GENERAL
        val title = if (deepThinking) {
            "Rekonstruksi Kotlin/Java (${detail.summary.simpleName})"
        } else {
            "Ringkasan Kelas DEX (${detail.summary.simpleName})"
        }
        val prompt = if (deepThinking) {
            """
            Berikut adalah hasil disassembler Smali dari file DEX untuk kelas `${detail.summary.javaName}`.
            Lakukan penalaran mendalam untuk merekonstruksi kelas ini menjadi kode Kotlin atau Java yang bersih,
            lalu jelaskan alur logika utama, ketergantungan metode, dan potensi edge-case-nya.

            ```smali
            $snippet
            ```
            """.trimIndent()
        } else {
            """
            Ringkas secara jelas apa fungsi kelas `${detail.summary.javaName}` berdasarkan Smali berikut,
            termasuk field dan method utamanya:

            ```smali
            $snippet
            ```
            """.trimIndent()
        }
        runAiStream(title, mode, prompt)
    }

    fun askAboutDexGuide(question: String, deepThinking: Boolean) {
        if (question.isBlank()) return
        val mode = if (deepThinking) AiAnalysisMode.HIGH_THINKING else AiAnalysisMode.LOW_LATENCY
        val title = if (deepThinking) "Analisis Mendalam DEX" else "Jawaban Kilat DEX"
        val prompt = """
            Pertanyaan pengguna mengenai file DEX (Dalvik Executable) di Android:
            "$question"
            Berikan jawaban yang jelas, akurat secara teknis, dan mudah dipahami pengembang Android.
        """.trimIndent()
        runAiStream(title, mode, prompt)
    }

    fun dismissAiSheet() {
        aiJob?.cancel()
        _uiState.update { it.copy(showAiSheet = false) }
    }

    private fun runAiStream(title: String, mode: AiAnalysisMode, prompt: String) {
        aiJob?.cancel()
        aiJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    showAiSheet = true,
                    aiSheetTitle = title,
                    aiState = AiResponseState.Loading(mode)
                )
            }
            aiService.streamAnalysis(mode, prompt).collect { state ->
                _uiState.update { it.copy(aiState = state) }
            }
        }
    }
}
