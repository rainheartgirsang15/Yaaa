package com.example.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.ai.AiAnalysisMode
import com.example.core.ai.AiResponseState
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalForgeSyntaxColors

@Composable
fun MetricPill(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.small,
        color = accent.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.3f))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontFamily = JetBrainsMonoFamily,
                    fontWeight = FontWeight.Bold
                ),
                color = accent
            )
        }
    }
}

@Composable
fun SyntaxCodeViewer(
    code: String,
    isXml: Boolean,
    isSmali: Boolean,
    modifier: Modifier = Modifier
) {
    val syntax = LocalForgeSyntaxColors.current
    val clipboard = LocalClipboardManager.current
    val hScroll = rememberScrollState()
    val vScroll = rememberScrollState()

    val highlighted = remember(code, isXml, isSmali, syntax) {
        highlightCode(code, isXml, isSmali, syntax)
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = syntax.codeBackground,
        border = BorderStroke(1.dp, syntax.codeBorder)
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = when {
                        isXml -> "XML • UTF-8"
                        isSmali -> "DALVIK SMALI"
                        else -> "PSEUDO-JAVA"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                IconButton(
                    onClick = { clipboard.setText(AnnotatedString(code)) },
                    modifier = Modifier
                        .size(36.dp)
                        .testTag("copy_code_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ContentCopy,
                        contentDescription = "Salin kode",
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }

            SelectionContainer {
                Text(
                    text = highlighted,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 12.sp,
                        lineHeight = 18.sp
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(vScroll)
                        .horizontalScroll(hScroll)
                        .padding(12.dp)
                )
            }
        }
    }
}

private fun highlightCode(
    code: String,
    isXml: Boolean,
    isSmali: Boolean,
    syntax: com.example.ui.theme.ForgeSyntaxColors
): AnnotatedString {
    val lines = code.lines()
    val maxLines = 600
    val shown = if (lines.size > maxLines) lines.take(maxLines) else lines
    return buildAnnotatedString {
        shown.forEachIndexed { idx, line ->
            val trimmed = line.trimStart()
            when {
                trimmed.startsWith("//") || trimmed.startsWith("#") || trimmed.startsWith("<!--") -> {
                    withStyle(SpanStyle(color = syntax.comment)) { append(line) }
                }
                isXml -> {
                    val eqIdx = line.indexOf('=')
                    when {
                        trimmed.startsWith("<") -> {
                            withStyle(SpanStyle(color = syntax.xmlTag, fontWeight = FontWeight.SemiBold)) {
                                append(line)
                            }
                        }
                        eqIdx > 0 -> {
                            withStyle(SpanStyle(color = syntax.xmlAttr)) { append(line.substring(0, eqIdx)) }
                            append("=")
                            withStyle(SpanStyle(color = syntax.xmlValue)) { append(line.substring(eqIdx + 1)) }
                        }
                        else -> append(line)
                    }
                }
                isSmali -> {
                    when {
                        trimmed.startsWith(".") -> {
                            withStyle(SpanStyle(color = syntax.typeColor, fontWeight = FontWeight.SemiBold)) {
                                append(line)
                            }
                        }
                        trimmed.startsWith(":") -> {
                            withStyle(SpanStyle(color = syntax.register)) { append(line) }
                        }
                        else -> {
                            val firstSpace = trimmed.indexOf(' ')
                            if (firstSpace > 0) {
                                val indentLen = line.length - trimmed.length
                                append(line.substring(0, indentLen))
                                withStyle(SpanStyle(color = syntax.opcode, fontWeight = FontWeight.Medium)) {
                                    append(trimmed.substring(0, firstSpace))
                                }
                                withStyle(SpanStyle(color = syntax.xmlValue)) {
                                    append(trimmed.substring(firstSpace))
                                }
                            } else {
                                withStyle(SpanStyle(color = syntax.opcode)) { append(line) }
                            }
                        }
                    }
                }
                else -> {
                    when {
                        trimmed.startsWith("package ") || trimmed.startsWith("public ") ||
                            trimmed.startsWith("private ") || trimmed.startsWith("protected ") ||
                            trimmed.startsWith("class ") || trimmed.startsWith("interface ") -> {
                            withStyle(SpanStyle(color = syntax.typeColor, fontWeight = FontWeight.SemiBold)) {
                                append(line)
                            }
                        }
                        trimmed.startsWith("return") || trimmed.startsWith("if ") ||
                            trimmed.startsWith("throw ") || trimmed.startsWith("goto ") -> {
                            withStyle(SpanStyle(color = syntax.opcode)) { append(line) }
                        }
                        else -> append(line)
                    }
                }
            }
            if (idx < shown.lastIndex) append("\n")
        }
        if (lines.size > maxLines) {
            append("\n// ... (${lines.size - maxLines} baris berikutnya disembunyikan demi performa)")
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiInspectorBottomSheet(
    title: String,
    aiState: AiResponseState,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val clipboard = LocalClipboardManager.current

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            val mode = when (aiState) {
                is AiResponseState.Loading -> aiState.mode
                is AiResponseState.Streaming -> aiState.mode
                is AiResponseState.Success -> aiState.mode
                is AiResponseState.Error -> aiState.mode
                AiResponseState.Idle -> AiAnalysisMode.GENERAL
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    val icon = when (mode) {
                        AiAnalysisMode.HIGH_THINKING -> Icons.Rounded.Psychology
                        AiAnalysisMode.LOW_LATENCY -> Icons.Rounded.Bolt
                        AiAnalysisMode.GENERAL -> Icons.Rounded.AutoAwesome
                    }
                    val badgeColor = when (mode) {
                        AiAnalysisMode.HIGH_THINKING -> MaterialTheme.colorScheme.tertiary
                        AiAnalysisMode.LOW_LATENCY -> MaterialTheme.colorScheme.secondary
                        AiAnalysisMode.GENERAL -> MaterialTheme.colorScheme.primary
                    }
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(badgeColor.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = mode.label,
                            tint = badgeColor
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = mode.modelTag,
                            style = MaterialTheme.typography.labelSmall,
                            color = badgeColor
                        )
                    }
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("close_ai_sheet_button")
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "Tutup panel AI")
                }
            }

            Spacer(Modifier.height(14.dp))

            when (aiState) {
                is AiResponseState.Loading -> {
                    val pulse by rememberInfiniteTransition(label = "pulse").animateFloat(
                        initialValue = 0.4f,
                        targetValue = 1f,
                        animationSpec = infiniteRepeatable(tween(750), RepeatMode.Reverse),
                        label = "alpha"
                    )
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth(),
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.height(16.dp))
                    Text(
                        text = if (aiState.mode == AiAnalysisMode.HIGH_THINKING) {
                            "Sedang berpikir mendalam dengan ${aiState.mode.modelTag}..."
                        } else {
                            "Memproses analisis dengan ${aiState.mode.modelTag}..."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.alpha(pulse)
                    )
                }
                is AiResponseState.Streaming -> {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(12.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 420.dp)
                            .verticalScroll(rememberScrollState())
                    ) {
                        SelectionContainer {
                            Text(
                                text = aiState.text,
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                }
                is AiResponseState.Success -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 420.dp)
                            .verticalScroll(rememberScrollState())
                    ) {
                        SelectionContainer {
                            Text(
                                text = aiState.text,
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        Button(
                            onClick = { clipboard.setText(AnnotatedString(aiState.text)) },
                            modifier = Modifier.testTag("copy_ai_output_button")
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Salin Hasil AI")
                        }
                    }
                }
                is AiResponseState.Error -> {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ErrorOutline,
                                contentDescription = "Kesalahan AI",
                                tint = MaterialTheme.colorScheme.onErrorContainer
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = aiState.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }
                }
                AiResponseState.Idle -> Unit
            }
        }
    }
}
