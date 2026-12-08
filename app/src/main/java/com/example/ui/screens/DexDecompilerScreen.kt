package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Class
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.dex.DexClassSummary
import com.example.core.dex.DexHeaderInfo
import com.example.ui.ApkForgeUiState
import com.example.ui.DexCodeViewMode
import com.example.ui.components.MetricPill
import com.example.ui.components.SyntaxCodeViewer
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalForgeSyntaxColors

@Composable
fun DexDecompilerScreen(
    uiState: ApkForgeUiState,
    onLoadSelfApk: () -> Unit,
    onSelectDexFile: (String) -> Unit,
    onSearchChange: (String) -> Unit,
    onSelectClass: (DexClassSummary) -> Unit,
    onClearSelectedClass: () -> Unit,
    onSelectViewMode: (DexCodeViewMode) -> Unit,
    onDecompileWithAi: (deepThinking: Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val session = uiState.session
    if (session == null || session.dexFiles.isEmpty()) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.widthIn(max = 420.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Memory,
                    contentDescription = null,
                    modifier = Modifier.size(56.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
                Text("Belum Ada File DEX", style = MaterialTheme.typography.titleLarge)
                Text(
                    text = "Muat file .apk atau .dex dari tab Arsip, atau inspeksi APK aplikasi ini untuk mencoba dekompilasi Dalvik bytecode.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(
                    onClick = onLoadSelfApk,
                    modifier = Modifier.testTag("dex_empty_load_self")
                ) {
                    Text("Muat APK Sendiri")
                }
            }
        }
        return
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isExpanded = maxWidth >= 760.dp

        if (!isExpanded && uiState.selectedClassSummary != null) {
            BackHandler(onBack = onClearSelectedClass)
            DexDetailPane(
                uiState = uiState,
                showBackButton = true,
                onBack = onClearSelectedClass,
                onSelectViewMode = onSelectViewMode,
                onDecompileWithAi = onDecompileWithAi,
                modifier = Modifier.fillMaxSize()
            )
        } else if (isExpanded) {
            Row(modifier = Modifier.fillMaxSize()) {
                DexListPane(
                    uiState = uiState,
                    onSelectDexFile = onSelectDexFile,
                    onSearchChange = onSearchChange,
                    onSelectClass = onSelectClass,
                    modifier = Modifier
                        .weight(0.42f)
                        .fillMaxHeight()
                )
                Box(
                    modifier = Modifier
                        .weight(0.58f)
                        .fillMaxHeight()
                        .padding(end = 12.dp, top = 12.dp, bottom = 12.dp)
                ) {
                    if (uiState.selectedClassSummary != null) {
                        DexDetailPane(
                            uiState = uiState,
                            showBackButton = false,
                            onBack = onClearSelectedClass,
                            onSelectViewMode = onSelectViewMode,
                            onDecompileWithAi = onDecompileWithAi,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(
                                text = "Pilih kelas DEX di panel kiri untuk mendekompilasi Smali & Pseudo-Java.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        } else {
            DexListPane(
                uiState = uiState,
                onSelectDexFile = onSelectDexFile,
                onSearchChange = onSearchChange,
                onSelectClass = onSelectClass,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Composable
private fun DexListPane(
    uiState: ApkForgeUiState,
    onSelectDexFile: (String) -> Unit,
    onSearchChange: (String) -> Unit,
    onSelectClass: (DexClassSummary) -> Unit,
    modifier: Modifier = Modifier
) {
    val syntax = LocalForgeSyntaxColors.current
    val dexFiles = uiState.session?.dexFiles.orEmpty()
    val parsedDex = uiState.parsedDex

    val filteredClasses = remember(parsedDex, uiState.dexClassSearch) {
        val all = parsedDex?.classes.orEmpty()
        if (uiState.dexClassSearch.isBlank()) {
            all
        } else {
            all.filter {
                it.javaName.contains(uiState.dexClassSearch, ignoreCase = true) ||
                    it.descriptor.contains(uiState.dexClassSearch, ignoreCase = true)
            }
        }
    }

    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (dexFiles.size > 1) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    dexFiles.forEach { name ->
                        FilterChip(
                            selected = uiState.selectedDexName == name,
                            onClick = { onSelectDexFile(name) },
                            label = { Text(name) },
                            modifier = Modifier.testTag("dex_chip_${name.hashCode()}")
                        )
                    }
                }
            }
        }

        if (uiState.isLoadingDex) {
            item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(vertical = 12.dp)
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                    Text("Mem-parsing tabel string, method & class DEX...", style = MaterialTheme.typography.bodyMedium)
                }
            }
        }

        if (uiState.dexError != null) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = uiState.dexError,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }
        }

        if (parsedDex != null) {
            item {
                val h = parsedDex.header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MetricPill("Versi DEX", h.version, syntax.badgeDex)
                    MetricPill("Kelas", "${h.classCount}", MaterialTheme.colorScheme.primary)
                    MetricPill("Method", "${h.methodCount}", MaterialTheme.colorScheme.secondary)
                    MetricPill("String", "${h.stringCount}", MaterialTheme.colorScheme.tertiary)
                }
            }

            item {
                OutlinedTextField(
                    value = uiState.dexClassSearch,
                    onValueChange = onSearchChange,
                    placeholder = { Text("Cari kelas / package (misal: MainActivity, Axml)") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dex_class_search_input")
                )
            }

            item {
                Text(
                    text = "Daftar Kelas (${filteredClasses.size})",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            items(
                items = filteredClasses.take(250),
                key = { it.classIdx }
            ) { cls ->
                val isSelected = uiState.selectedClassSummary?.classIdx == cls.classIdx
                Card(
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(
                        containerColor = if (isSelected) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                        } else {
                            MaterialTheme.colorScheme.surface
                        }
                    ),
                    border = BorderStroke(
                        1.dp,
                        if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelectClass(cls) }
                        .testTag("dex_class_${cls.classIdx}")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Class,
                            contentDescription = null,
                            tint = syntax.badgeDex,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = cls.simpleName,
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontFamily = JetBrainsMonoFamily,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = cls.packageName,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            if (filteredClasses.size > 250) {
                item {
                    Text(
                        text = "Menampilkan 250 kelas pertama. Gunakan pencarian untuk menemukan kelas spesifik.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun DexDetailPane(
    uiState: ApkForgeUiState,
    showBackButton: Boolean,
    onBack: () -> Unit,
    onSelectViewMode: (DexCodeViewMode) -> Unit,
    onDecompileWithAi: (deepThinking: Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val summary = uiState.selectedClassSummary ?: return
    val detail = uiState.selectedClassDetail

    Column(
        modifier = modifier.padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (showBackButton) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("dex_detail_back_button")
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Kembali ke daftar kelas")
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = summary.simpleName,
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = summary.javaName,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            DexCodeViewMode.entries.forEachIndexed { idx, mode ->
                SegmentedButton(
                    selected = uiState.dexViewMode == mode,
                    onClick = { onSelectViewMode(mode) },
                    shape = SegmentedButtonDefaults.itemShape(idx, DexCodeViewMode.entries.size),
                    modifier = Modifier.testTag("dex_view_mode_${mode.name.lowercase()}")
                ) {
                    Text(mode.label, maxLines = 1)
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            FilledTonalButton(
                onClick = { onDecompileWithAi(false) },
                enabled = detail != null,
                modifier = Modifier
                    .weight(1f)
                    .testTag("dex_ai_summary_button")
            ) {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Ringkas AI", maxLines = 1)
            }
            Button(
                onClick = { onDecompileWithAi(true) },
                enabled = detail != null,
                modifier = Modifier
                    .weight(1f)
                    .testTag("dex_ai_deep_decompile_button")
            ) {
                Icon(Icons.Rounded.Psychology, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Rekonstruksi AI", maxLines = 1)
            }
        }

        if (uiState.isDecodingClass || detail == null) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
        } else {
            when (uiState.dexViewMode) {
                DexCodeViewMode.PSEUDO_JAVA -> {
                    SyntaxCodeViewer(
                        code = detail.pseudoJavaCode,
                        isXml = false,
                        isSmali = false,
                        modifier = Modifier.weight(1f)
                    )
                }
                DexCodeViewMode.SMALI -> {
                    SyntaxCodeViewer(
                        code = detail.smaliCode,
                        isXml = false,
                        isSmali = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                DexCodeViewMode.HEADER -> {
                    val header = uiState.parsedDex?.header
                    if (header != null) {
                        DexHeaderInfoCard(
                            header = header,
                            summary = summary,
                            methodCount = detail.directMethods.size + detail.virtualMethods.size,
                            fieldCount = detail.staticFields.size + detail.instanceFields.size,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DexHeaderInfoCard(
    header: DexHeaderInfo,
    summary: DexClassSummary,
    methodCount: Int,
    fieldCount: Int,
    modifier: Modifier = Modifier
) {
    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("Metadata Kelas & Header DEX", style = MaterialTheme.typography.titleMedium)
            InfoRow("Descriptor", summary.descriptor)
            InfoRow("Superclass", summary.superDescriptor ?: "-")
            InfoRow("Source File", summary.sourceFile ?: "(tidak disertakan)")
            InfoRow("Fields / Methods", "$fieldCount field • $methodCount method")
            Spacer(Modifier.height(6.dp))
            Text("Header ${uiStateSafeMagic(header.magic)}", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            InfoRow("DEX Version", header.version)
            InfoRow("Checksum Adler32", header.checksum)
            InfoRow("SHA-1 Signature", header.sha1SignatureHex)
            InfoRow("Ukuran DEX", formatBytes(header.fileSize.toLong()))
            InfoRow("Total Method IDs", "${header.methodCount}")
            InfoRow("Total String IDs", "${header.stringCount}")
        }
    }
}

private fun uiStateSafeMagic(magic: String): String = magic.ifBlank { "dex\\n035" }

@Composable
private fun InfoRow(label: String, value: String) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily)
        )
    }
}
