package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.theme.JetBrainsMonoFamily

private data class DexGuideTopic(
    val title: String,
    val badge: String,
    val summary: String,
    val details: String
)

private val DEX_TOPICS = listOf(
    DexGuideTopic(
        title = "1. Apa Fungsi Utama File .dex?",
        badge = "INTI",
        summary = "Menyimpan seluruh bytecode aplikasi Android yang dieksekusi oleh ART / Dalvik VM.",
        details = "DEX (Dalvik Executable) adalah format file biner terkompilasi di dalam APK (biasanya bernama classes.dex). Ketika Anda menulis kode Kotlin atau Java, kompiler mengubahnya menjadi file .class (JVM bytecode), lalu compiler D8/R8 menggabungkan dan mengoptimalkannya menjadi file .dex agar bisa dijalankan secara efisien oleh Android Runtime (ART) pada perangkat seluler."
    ),
    DexGuideTopic(
        title = "2. Mengapa Tidak Memakai .class Java Biasa?",
        badge = "EFISIENSI",
        summary = "Arsitektur register-based & constant pool tunggal menghemat RAM dan baterai.",
        details = "JVM desktop memakai arsitektur stack-based dengan banyak file .class terpisah yang punya duplikasi string/konstanta. Sebaliknya, file .dex menggabungkan ribuan kelas ke satu tabel string, tipe, dan metode bersama (shared constant pool), serta memakai instruksi register-based sehingga jumlah instruksi lebih sedikit dan eksekusi lebih hemat memori."
    ),
    DexGuideTopic(
        title = "3. Struktur Anatomi File DEX",
        badge = "BINER",
        summary = "Header, String IDs, Type IDs, Proto IDs, Field & Method IDs, Class Defs, dan Code Item.",
        details = "• Header (0x70 byte): magic 'dex\\n035', checksum Adler32, hash SHA-1, dan offset semua tabel.\n• String & Type IDs: daftar seluruh teks dan tipe data (mis. Ljava/lang/String;).\n• Proto, Field & Method IDs: tanda tangan parameter/return dan referensi metode.\n• Class Defs & Data: definisi kelas serta instruksi bytecode Dalvik (insns) di dalam code_item."
    ),
    DexGuideTopic(
        title = "4. Mengapa Ada classes.dex, classes2.dex (Multi-DEX)?",
        badge = "64K LIMIT",
        summary = "Batas indeks 16-bit membatasi satu file DEX maksimal 65.536 referensi metode.",
        details = "Setiap instruksi invoke-* pada format DEX standar menggunakan indeks 16-bit (maksimal 65.536 method). Jika aplikasi + library (seperti Jetpack Compose & Firebase) melampaui batas tersebut, Gradle/D8 otomatis memecah bytecode menjadi classes.dex, classes2.dex, classes3.dex, dan seterusnya."
    ),
    DexGuideTopic(
        title = "5. Dekompilasi DEX: Smali vs Pseudo-Java",
        badge = "ANALISIS",
        summary = "Smali merepresentasikan bytecode Dalvik secara 1-to-1; Pseudo-Java merekonstruksi logika.",
        details = "Saat file .dex didekompilasi, bytecode biner diterjemahkan menjadi mnemonic Smali (misalnya const-string, invoke-virtual, return-void) yang 100% akurat terhadap instruksi mesin virtual Dalvik. Selanjutnya dekompiler tingkat tinggi (dan AI seperti Gemini) merekonstruksi alur register menjadi kode Java/Kotlin yang mudah dibaca manusia."
    )
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DexGuideScreen(
    onAskAi: (question: String, deepThinking: Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    var expandedIndex by remember { mutableStateOf(0) }
    var questionText by remember { mutableStateOf("") }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 860.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.Memory,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Fungsi File DEX di Android",
                                style = MaterialTheme.typography.titleLarge
                            )
                        }
                        Text(
                            text = "File .dex (Dalvik Executable) adalah jantung eksekusi aplikasi Android. Tanpa file .dex di dalam APK, Android Runtime (ART) tidak memiliki instruksi program untuk dijalankan.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        DexPipelineDiagram(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(110.dp)
                        )
                    }
                }
            }

            itemsIndexed(DEX_TOPICS) { index, topic ->
                val isExpanded = expandedIndex == index
                Card(
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(
                        1.dp,
                        if (isExpanded) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { expandedIndex = if (isExpanded) -1 else index }
                        .testTag("dex_guide_topic_$index")
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Surface(
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    shape = MaterialTheme.shapes.extraSmall
                                ) {
                                    Text(
                                        text = topic.badge,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                                Spacer(Modifier.height(6.dp))
                                Text(topic.title, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = topic.summary,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Icon(
                                imageVector = if (isExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                contentDescription = if (isExpanded) "Tutup detail" else "Buka detail"
                            )
                        }
                        AnimatedVisibility(visible = isExpanded) {
                            Column {
                                Spacer(Modifier.height(10.dp))
                                Text(
                                    text = topic.details,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        }
                    }
                }
            }

            // Interactive Gemini Q&A Card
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
                        Text("Tanya Gemini Tentang DEX & Bytecode", style = MaterialTheme.typography.titleMedium)

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            val quickPrompts = listOf(
                                "Perbedaan ART, Dalvik, dan file .odex/.vdex",
                                "Bagaimana R8 mengecilkan ukuran classes.dex?",
                                "Cara kerja instruksi invoke-virtual di Smali"
                            )
                            quickPrompts.forEachIndexed { idx, qp ->
                                AssistChip(
                                    onClick = { questionText = qp },
                                    label = { Text(qp, maxLines = 1) },
                                    modifier = Modifier.testTag("dex_quick_prompt_$idx")
                                )
                            }
                        }

                        OutlinedTextField(
                            value = questionText,
                            onValueChange = { questionText = it },
                            label = { Text("Pertanyaan Anda tentang DEX / APK") },
                            placeholder = { Text("Contoh: Apa bedanya classes.dex dan resources.arsc?") },
                            minLines = 2,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("dex_question_input")
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            FilledTonalButton(
                                onClick = { onAskAi(questionText, false) },
                                enabled = questionText.isNotBlank(),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("dex_ask_fast_button")
                            ) {
                                Icon(Icons.Rounded.Bolt, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Kilat (Flash-Lite)", maxLines = 1)
                            }
                            Button(
                                onClick = { onAskAi(questionText, true) },
                                enabled = questionText.isNotBlank(),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("dex_ask_deep_button")
                            ) {
                                Icon(Icons.Rounded.Psychology, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Deep (Carbon)", maxLines = 1)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DexPipelineDiagram(modifier: Modifier = Modifier) {
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val tertiary = MaterialTheme.colorScheme.tertiary
    val outline = MaterialTheme.colorScheme.outline

    Column(modifier = modifier, verticalArrangement = Arrangement.Center) {
        Box(modifier = Modifier.fillMaxWidth().height(64.dp)) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val stages = listOf(primary, tertiary, secondary, primary)
                val count = stages.size
                val gap = 16.dp.toPx()
                val boxW = (size.width - gap * (count - 1)) / count
                val boxH = size.height * 0.85f
                val topY = (size.height - boxH) / 2f

                for (i in 0 until count) {
                    val left = i * (boxW + gap)
                    drawRoundRect(
                        color = stages[i].copy(alpha = 0.16f),
                        topLeft = Offset(left, topY),
                        size = Size(boxW, boxH),
                        cornerRadius = CornerRadius(12.dp.toPx(), 12.dp.toPx())
                    )
                    drawRoundRect(
                        color = stages[i],
                        topLeft = Offset(left, topY),
                        size = Size(boxW, boxH),
                        cornerRadius = CornerRadius(12.dp.toPx(), 12.dp.toPx()),
                        style = Stroke(width = 1.5.dp.toPx())
                    )
                    if (i < count - 1) {
                        val lineStart = Offset(left + boxW + 2.dp.toPx(), size.height / 2f)
                        val lineEnd = Offset(left + boxW + gap - 2.dp.toPx(), size.height / 2f)
                        drawLine(
                            color = outline,
                            start = lineStart,
                            end = lineEnd,
                            strokeWidth = 2.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 4f))
                        )
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PipelineLabel(".kt / .java", "Sumber", primary, Modifier.weight(1f))
                PipelineLabel("kotlinc / .class", "JVM Bytecode", tertiary, Modifier.weight(1f))
                PipelineLabel("D8 -> .dex", "Dalvik Exec", secondary, Modifier.weight(1f))
                PipelineLabel("ART Runtime", "OAT / JIT", primary, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun PipelineLabel(
    title: String,
    subtitle: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.padding(horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = JetBrainsMonoFamily,
                fontWeight = FontWeight.Bold
            ),
            color = color,
            maxLines = 1
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
    }
}
