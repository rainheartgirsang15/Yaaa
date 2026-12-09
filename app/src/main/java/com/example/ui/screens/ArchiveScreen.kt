package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.RestoreFromTrash
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.apk.ApkEntryCategory
import com.example.core.apk.ApkEntryItem
import com.example.core.apk.DEFAULT_EXTENSION_PRESETS
import com.example.ui.ApkForgeUiState
import com.example.ui.components.MetricPill
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalForgeSyntaxColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ArchiveScreen(
    uiState: ApkForgeUiState,
    onPickFile: () -> Unit,
    onPickDocument: () -> Unit,
    onLoadSelfApk: () -> Unit,
    onDismissFileError: () -> Unit,
    onTargetBaseNameChange: (String) -> Unit,
    onTargetExtensionChange: (String) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onCategorySelected: (ApkEntryCategory?) -> Unit,
    onRenameEntry: (String, String) -> Unit,
    onToggleRemoveEntry: (String) -> Unit,
    onExportArchive: () -> Unit,
    onNavigateToDex: () -> Unit,
    onNavigateToManifest: () -> Unit,
    modifier: Modifier = Modifier
) {
    val syntax = LocalForgeSyntaxColors.current
    var renamingEntry by remember { mutableStateOf<ApkEntryItem?>(null) }

    val session = uiState.session
    val filteredEntries = remember(
        session?.entries,
        uiState.entrySearchQuery,
        uiState.selectedCategory
    ) {
        session?.entries.orEmpty().filter { entry ->
            val matchesCat = uiState.selectedCategory == null || entry.category == uiState.selectedCategory
            val matchesQuery = uiState.entrySearchQuery.isBlank() ||
                entry.name.contains(uiState.entrySearchQuery, ignoreCase = true)
            matchesCat && matchesQuery
        }
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 860.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                HeroFileLoaderCard(
                    uiState = uiState,
                    onPickFile = onPickFile,
                    onPickDocument = onPickDocument,
                    onLoadSelfApk = onLoadSelfApk
                )
            }

            if (uiState.fileError != null) {
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 14.dp, top = 10.dp, bottom = 10.dp, end = 6.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Text(
                                text = uiState.fileError,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = onDismissFileError,
                                modifier = Modifier.testTag("dismiss_file_error_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Tutup pesan error",
                                    tint = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                        }
                    }
                }
            }

            if (session != null) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        MetricPill(
                            label = "Ukuran Arsip",
                            value = formatBytes(session.fileSizeBytes),
                            accent = MaterialTheme.colorScheme.primary
                        )
                        MetricPill(
                            label = "Total Entri",
                            value = "${session.entries.size}",
                            accent = MaterialTheme.colorScheme.secondary
                        )
                        MetricPill(
                            label = "File DEX",
                            value = "${session.totalDexCount}",
                            accent = syntax.badgeDex,
                            modifier = Modifier
                                .clickable(onClick = onNavigateToDex)
                                .testTag("metric_dex_count")
                        )
                        MetricPill(
                            label = "Native (.so)",
                            value = "${session.totalNativeLibs}",
                            accent = syntax.badgeNative
                        )
                    }
                }

                // Extension & Filename Editor Card
                item {
                    ExtensionEditorCard(
                        uiState = uiState,
                        onTargetBaseNameChange = onTargetBaseNameChange,
                        onTargetExtensionChange = onTargetExtensionChange,
                        onExportArchive = onExportArchive,
                        onNavigateToManifest = onNavigateToManifest
                    )
                }

                item {
                    AnimatedVisibility(visible = uiState.exportMessage != null) {
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    text = uiState.exportMessage.orEmpty(),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                        }
                    }
                }

                // Entry search & category filters
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "Isi Paket Arsip (${filteredEntries.size})",
                            style = MaterialTheme.typography.titleMedium
                        )
                        OutlinedTextField(
                            value = uiState.entrySearchQuery,
                            onValueChange = onSearchQueryChange,
                            placeholder = { Text("Cari entri (misal: classes.dex, AndroidManifest.xml)") },
                            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                            singleLine = true,
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("entry_search_input")
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = uiState.selectedCategory == null,
                                onClick = { onCategorySelected(null) },
                                label = { Text("Semua") },
                                modifier = Modifier.testTag("filter_all")
                            )
                            ApkEntryCategory.entries.forEach { cat ->
                                FilterChip(
                                    selected = uiState.selectedCategory == cat,
                                    onClick = {
                                        onCategorySelected(if (uiState.selectedCategory == cat) null else cat)
                                    },
                                    label = { Text(cat.label) },
                                    modifier = Modifier.testTag("filter_${cat.name.lowercase()}")
                                )
                            }
                        }
                    }
                }

                items(
                    items = filteredEntries.take(250),
                    key = { it.name }
                ) { entry ->
                    val renamedTo = uiState.renamedEntries[entry.name]
                    val isRemoved = entry.name in uiState.removedEntries
                    ArchiveEntryRow(
                        entry = entry,
                        renamedTo = renamedTo,
                        isRemoved = isRemoved,
                        onRenameClick = { renamingEntry = entry },
                        onToggleRemoveClick = { onToggleRemoveEntry(entry.name) },
                        onEntryTap = {
                            when (entry.category) {
                                ApkEntryCategory.MANIFEST -> onNavigateToManifest()
                                ApkEntryCategory.DEX -> onNavigateToDex()
                                else -> renamingEntry = entry
                            }
                        }
                    )
                }

                if (filteredEntries.size > 250) {
                    item {
                        Text(
                            text = "Menampilkan 250 dari ${filteredEntries.size} entri. Gunakan pencarian untuk mempersempit hasil.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 8.dp)
                        )
                    }
                }
            }
        }
    }

    renamingEntry?.let { entry ->
        var newName by remember(entry.name) {
            mutableStateOf(uiState.renamedEntries[entry.name] ?: entry.name)
        }
        AlertDialog(
            onDismissRequest = { renamingEntry = null },
            title = { Text("Ubah Nama / Path Entri") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Anda dapat mengubah nama atau ekstensi entri di dalam arsip sebelum diekspor.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it },
                        label = { Text("Path entri baru") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("rename_entry_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRenameEntry(entry.name, newName)
                        renamingEntry = null
                    },
                    modifier = Modifier.testTag("confirm_rename_entry_button")
                ) {
                    Text("Simpan Nama")
                }
            },
            dismissButton = {
                TextButton(onClick = { renamingEntry = null }) {
                    Text("Batal")
                }
            }
        )
    }
}

@Composable
private fun HeroFileLoaderCard(
    uiState: ApkForgeUiState,
    onPickFile: () -> Unit,
    onPickDocument: () -> Unit,
    onLoadSelfApk: () -> Unit
) {
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    Card(
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .drawBehind {
                    drawRect(
                        brush = Brush.linearGradient(
                            colors = listOf(
                                primary.copy(alpha = 0.14f),
                                secondary.copy(alpha = 0.08f),
                                Color.Transparent
                            ),
                            start = Offset(0f, 0f),
                            end = Offset(size.width, size.height)
                        )
                    )
                    val step = 36.dp.toPx()
                    var x = 0f
                    while (x < size.width) {
                        drawLine(
                            color = primary.copy(alpha = 0.06f),
                            start = Offset(x, 0f),
                            end = Offset(x, size.height),
                            strokeWidth = 1f
                        )
                        x += step
                    }
                }
                .padding(20.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(44.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.FolderZip,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = uiState.session?.sourceFileName ?: "APK Forge Workspace",
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (uiState.session != null) {
                                "Siap edit ekstensi, AndroidManifest.xml & dekompilasi DEX"
                            } else {
                                "Buka file .apk, .apks, .xapk, .zip, atau .dex langsung di perangkat"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (uiState.isLoadingFile) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        Text("Membaca struktur arsip & AXML...", style = MaterialTheme.typography.bodyMedium)
                    }
                }

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onPickFile,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("pick_apk_button")
                        ) {
                            Icon(Icons.Rounded.FileOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Pilih File", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = onPickDocument,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("pick_document_button")
                        ) {
                            Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Dokumen", maxLines = 1)
                        }
                    }
                    FilledTonalButton(
                        onClick = onLoadSelfApk,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("load_self_apk_button")
                    ) {
                        Icon(Icons.Rounded.Android, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Inspeksi APK Sendiri (APK Forge)", maxLines = 1)
                    }
                    Text(
                        text = "Tip Samsung/Android 13+: Anda juga bisa membuka File Saya → Bagikan (Share) file APK ke APK Forge.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExtensionEditorCard(
    uiState: ApkForgeUiState,
    onTargetBaseNameChange: (String) -> Unit,
    onTargetExtensionChange: (String) -> Unit,
    onExportArchive: () -> Unit,
    onNavigateToManifest: () -> Unit
) {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.Archive,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.tertiary
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Editor Ekstensi & Ekspor Arsip", style = MaterialTheme.typography.titleMedium)
                }
                if (uiState.pendingModificationCount > 0) {
                    Surface(
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                        shape = MaterialTheme.shapes.extraSmall
                    ) {
                        Text(
                            text = "${uiState.pendingModificationCount} modifikasi",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = uiState.targetBaseName,
                    onValueChange = onTargetBaseNameChange,
                    label = { Text("Nama File") },
                    singleLine = true,
                    modifier = Modifier
                        .weight(2f)
                        .testTag("output_basename_input")
                )
                OutlinedTextField(
                    value = uiState.targetExtension,
                    onValueChange = onTargetExtensionChange,
                    label = { Text("Ekstensi") },
                    placeholder = { Text(".zip") },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("output_extension_input")
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                DEFAULT_EXTENSION_PRESETS.forEach { preset ->
                    val selected = uiState.targetExtension.equals(preset.extension, ignoreCase = true)
                    FilterChip(
                        selected = selected,
                        onClick = { onTargetExtensionChange(preset.extension) },
                        label = { Text(preset.extension) },
                        modifier = Modifier.testTag("ext_preset_${preset.label.lowercase()}")
                    )
                }
            }

            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Output: ${uiState.outputFileName}",
                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFamily),
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (uiState.hasManifestEdits) {
                        Text(
                            text = "Manifes AXML Diubah",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onExportArchive,
                    enabled = !uiState.isExporting,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("export_archive_button")
                ) {
                    if (uiState.isExporting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    } else {
                        Icon(Icons.Rounded.SaveAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.width(8.dp))
                    Text("Simpan (${uiState.targetExtension})")
                }
                if (uiState.manifestDoc != null) {
                    OutlinedButton(
                        onClick = onNavigateToManifest,
                        colors = ButtonDefaults.outlinedButtonColors(),
                        modifier = Modifier.testTag("quick_edit_manifest_button")
                    ) {
                        Icon(Icons.Rounded.Code, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Manifes")
                    }
                }
            }
        }
    }
}

@Composable
private fun ArchiveEntryRow(
    entry: ApkEntryItem,
    renamedTo: String?,
    isRemoved: Boolean,
    onRenameClick: () -> Unit,
    onToggleRemoveClick: () -> Unit,
    onEntryTap: () -> Unit
) {
    val syntax = LocalForgeSyntaxColors.current
    val catColor = when (entry.category) {
        ApkEntryCategory.DEX -> syntax.badgeDex
        ApkEntryCategory.MANIFEST -> syntax.badgeManifest
        ApkEntryCategory.NATIVE_LIB -> syntax.badgeNative
        ApkEntryCategory.ASSETS -> syntax.badgeAsset
        ApkEntryCategory.RESOURCES -> MaterialTheme.colorScheme.primary
        ApkEntryCategory.SIGNING -> MaterialTheme.colorScheme.tertiary
        ApkEntryCategory.OTHER -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(
            containerColor = if (isRemoved) {
                MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.25f)
            } else {
                MaterialTheme.colorScheme.surface
            }
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onEntryTap)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(36.dp)
                    .background(catColor, MaterialTheme.shapes.extraSmall)
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = renamedTo ?: entry.name,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontFamily = JetBrainsMonoFamily,
                        textDecoration = if (isRemoved) TextDecoration.LineThrough else TextDecoration.None
                    ),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(3.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = entry.category.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = catColor
                    )
                    Text(
                        text = "${formatBytes(entry.uncompressedSize)} • ${entry.compressionLabel}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (renamedTo != null) {
                        Text(
                            text = "(Diubah)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                }
            }
            IconButton(
                onClick = onRenameClick,
                modifier = Modifier.testTag("rename_${entry.name.hashCode()}")
            ) {
                Icon(
                    imageVector = Icons.Rounded.DriveFileRenameOutline,
                    contentDescription = "Ubah nama entri",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(
                onClick = onToggleRemoveClick,
                modifier = Modifier.testTag("delete_${entry.name.hashCode()}")
            ) {
                Icon(
                    imageVector = if (isRemoved) Icons.Rounded.RestoreFromTrash else Icons.Rounded.DeleteOutline,
                    contentDescription = if (isRemoved) "Pulihkan entri" else "Hapus entri",
                    tint = if (isRemoved) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

fun formatBytes(bytes: Long): String {
    return when {
        bytes < 1024 -> "$bytes B"
        bytes < 1024 * 1024 -> "${bytes / 1024} KB"
        else -> "%.2f MB".format(bytes / (1024.0 * 1024.0))
    }
}
