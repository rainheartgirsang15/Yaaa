package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.ApkForgeUiState
import com.example.ui.components.SyntaxCodeViewer
import com.example.ui.theme.JetBrainsMonoFamily

@Composable
fun ManifestScreen(
    uiState: ApkForgeUiState,
    onLoadSelfApk: () -> Unit,
    onUpdateCoreFields: (
        packageName: String,
        versionName: String,
        versionCode: String,
        minSdk: String,
        targetSdk: String,
        appLabel: String,
        isDebuggable: Boolean,
        allowBackup: Boolean
    ) -> Unit,
    onAddPermission: (String) -> Unit,
    onRemovePermission: (String) -> Unit,
    onExplainPermissionFast: (String) -> Unit,
    onAnalyzeManifestAi: (deepThinking: Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val summary = uiState.manifestSummary
    var tabMode by remember { mutableIntStateOf(0) } // 0 = Visual Editor, 1 = Raw Decoded XML
    var showAddPermDialog by remember { mutableStateOf(false) }

    if (summary == null && uiState.manifestXmlPreview.isBlank()) {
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
                    imageVector = Icons.Rounded.Description,
                    contentDescription = null,
                    modifier = Modifier.size(56.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
                Text("Belum Ada AndroidManifest.xml", style = MaterialTheme.typography.titleLarge)
                Text(
                    text = "Muat file .apk terlebih dahulu dari tab Arsip, atau inspeksi APK aplikasi ini secara instan.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(
                    onClick = onLoadSelfApk,
                    modifier = Modifier.testTag("manifest_empty_load_self")
                ) {
                    Text("Muat APK Sendiri")
                }
            }
        }
        return
    }

    // Editable local form fields synced when manifest changes
    var packageName by remember(summary) { mutableStateOf(summary?.packageName.orEmpty()) }
    var versionName by remember(summary) { mutableStateOf(summary?.versionName.orEmpty()) }
    var versionCode by remember(summary) { mutableStateOf(summary?.versionCode.orEmpty()) }
    var minSdk by remember(summary) { mutableStateOf(summary?.minSdkVersion.orEmpty()) }
    var targetSdk by remember(summary) { mutableStateOf(summary?.targetSdkVersion.orEmpty()) }
    var appLabel by remember(summary) { mutableStateOf(summary?.appLabel.orEmpty()) }
    var isDebuggable by remember(summary) { mutableStateOf(summary?.isDebuggable ?: false) }
    var allowBackup by remember(summary) { mutableStateOf(summary?.allowBackup ?: true) }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 860.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.weight(1f)) {
                        SegmentedButton(
                            selected = tabMode == 0,
                            onClick = { tabMode = 0 },
                            shape = SegmentedButtonDefaults.itemShape(0, 2),
                            icon = { Icon(Icons.Rounded.Build, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            modifier = Modifier.testTag("manifest_mode_visual")
                        ) {
                            Text("Editor Visual")
                        }
                        SegmentedButton(
                            selected = tabMode == 1,
                            onClick = { tabMode = 1 },
                            shape = SegmentedButtonDefaults.itemShape(1, 2),
                            icon = { Icon(Icons.Rounded.Code, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            modifier = Modifier.testTag("manifest_mode_xml")
                        ) {
                            Text("Kode XML")
                        }
                    }
                }
            }

            // Gemini AI Audit Bar
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    FilledTonalButton(
                        onClick = { onAnalyzeManifestAi(false) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("manifest_ai_general_button")
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Audit AI", maxLines = 1)
                    }
                    Button(
                        onClick = { onAnalyzeManifestAi(true) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("manifest_ai_deep_button")
                    ) {
                        Icon(Icons.Rounded.Psychology, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Deep Audit", maxLines = 1)
                    }
                }
            }

            item {
                AnimatedVisibility(visible = uiState.manifestStatusMessage != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = uiState.manifestStatusMessage.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }
                }
            }

            if (tabMode == 1) {
                item {
                    SyntaxCodeViewer(
                        code = uiState.manifestXmlPreview,
                        isXml = true,
                        isSmali = false,
                        modifier = Modifier.height(520.dp)
                    )
                }
            } else if (summary != null) {
                // Core Identity Editor
                item {
                    Card(
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text("Identitas & Versi Paket (AXML)", style = MaterialTheme.typography.titleMedium)

                            OutlinedTextField(
                                value = packageName,
                                onValueChange = { packageName = it },
                                label = { Text("Package Name") },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("manifest_package_input")
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedTextField(
                                    value = versionName,
                                    onValueChange = { versionName = it },
                                    label = { Text("versionName") },
                                    singleLine = true,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("manifest_version_name_input")
                                )
                                OutlinedTextField(
                                    value = versionCode,
                                    onValueChange = { versionCode = it },
                                    label = { Text("versionCode") },
                                    singleLine = true,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("manifest_version_code_input")
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedTextField(
                                    value = minSdk,
                                    onValueChange = { minSdk = it },
                                    label = { Text("minSdkVersion") },
                                    singleLine = true,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("manifest_min_sdk_input")
                                )
                                OutlinedTextField(
                                    value = targetSdk,
                                    onValueChange = { targetSdk = it },
                                    label = { Text("targetSdkVersion") },
                                    singleLine = true,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("manifest_target_sdk_input")
                                )
                            }

                            OutlinedTextField(
                                value = appLabel,
                                onValueChange = { appLabel = it },
                                label = { Text("android:label (string / ref)") },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("manifest_label_input")
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("android:debuggable", style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        "Aktifkan mode debug di binary manifest",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = isDebuggable,
                                    onCheckedChange = { isDebuggable = it },
                                    modifier = Modifier.testTag("manifest_debuggable_switch")
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("android:allowBackup", style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        "Izinkan pencadangan data aplikasi",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = allowBackup,
                                    onCheckedChange = { allowBackup = it },
                                    modifier = Modifier.testTag("manifest_backup_switch")
                                )
                            }

                            Button(
                                onClick = {
                                    onUpdateCoreFields(
                                        packageName,
                                        versionName,
                                        versionCode,
                                        minSdk,
                                        targetSdk,
                                        appLabel,
                                        isDebuggable,
                                        allowBackup
                                    )
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("apply_manifest_changes_button")
                            ) {
                                Text("Terapkan Perubahan ke Binary AXML")
                            }
                        }
                    }
                }

                // Permissions Section
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.Security,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Uses-Permission (${summary.permissions.size})",
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                        OutlinedButton(
                            onClick = { showAddPermDialog = true },
                            modifier = Modifier.testTag("add_permission_button")
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Tambah")
                        }
                    }
                }

                items(summary.permissions, key = { it }) { perm ->
                    Card(
                        shape = MaterialTheme.shapes.medium,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = perm.removePrefix("android.permission."),
                                style = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFamily),
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            IconButton(
                                onClick = { onExplainPermissionFast(perm) },
                                modifier = Modifier.testTag("explain_perm_${perm.hashCode()}")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Bolt,
                                    contentDescription = "Penjelasan kilat AI",
                                    tint = MaterialTheme.colorScheme.secondary
                                )
                            }
                            IconButton(
                                onClick = { onRemovePermission(perm) },
                                modifier = Modifier.testTag("remove_perm_${perm.hashCode()}")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = "Hapus izin",
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }

                // Components Overview
                item {
                    Card(
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("Komponen Terdaftar", style = MaterialTheme.typography.titleMedium)
                            ComponentGroupList("Activities", summary.activities)
                            ComponentGroupList("Services", summary.services)
                            ComponentGroupList("Receivers", summary.receivers)
                            ComponentGroupList("Providers", summary.providers)
                        }
                    }
                }
            }
        }
    }

    if (showAddPermDialog) {
        var permText by remember { mutableStateOf("android.permission.INTERNET") }
        AlertDialog(
            onDismissRequest = { showAddPermDialog = false },
            title = { Text("Tambah Uses-Permission") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = permText,
                        onValueChange = { permText = it },
                        label = { Text("Nama Permission Android") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("new_permission_input")
                    )
                    Text(
                        text = "Contoh: android.permission.CAMERA atau android.permission.VIBRATE",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onAddPermission(permText)
                        showAddPermDialog = false
                    },
                    modifier = Modifier.testTag("confirm_add_permission_button")
                ) {
                    Text("Tambahkan")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddPermDialog = false }) {
                    Text("Batal")
                }
            }
        )
    }
}

@Composable
private fun ComponentGroupList(title: String, items: List<String>) {
    Text(
        text = "$title (${items.size})",
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary
    )
    if (items.isEmpty()) {
        Text(
            text = "• Tidak ada",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    } else {
        items.take(12).forEach { name ->
            Text(
                text = "• $name",
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (items.size > 12) {
            Text(
                text = "... +${items.size - 12} lainnya",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
