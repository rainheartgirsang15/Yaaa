package com.example.core.ai

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout

enum class AiAnalysisMode(val label: String, val modelTag: String) {
    HIGH_THINKING("Deep Thinking", "gemini-4-carbon • HIGH"),
    GENERAL("Analisis Standar", "gemini-4-hydrogen • LOW"),
    LOW_LATENCY("Respon Kilat", "gemini-3.1-flash-lite • MINIMAL")
}

sealed interface AiResponseState {
    data object Idle : AiResponseState
    data class Loading(val mode: AiAnalysisMode) : AiResponseState
    data class Streaming(val mode: AiAnalysisMode, val text: String) : AiResponseState
    data class Success(val mode: AiAnalysisMode, val text: String) : AiResponseState
    data class Error(val mode: AiAnalysisMode, val message: String) : AiResponseState
}

/**
 * Firebase AI Logic service implementing:
 * - High Thinking (`gemini-4-carbon`, `ThinkingLevel.HIGH`, no `maxOutputTokens`)
 * - General Analysis (`gemini-4-hydrogen`, `ThinkingLevel.LOW` + `gemini-3.5-flash-lite` failover)
 * - Low-Latency Quick Explain (`gemini-3.1-flash-lite`, `ThinkingLevel.MINIMAL` + `gemini-3.5-flash-lite` failover)
 */
class GeminiInspectorService {
    companion object {
        private const val TAG = "GeminiInspectorService"
        private const val PRIMARY_TIMEOUT_MS = 25_000L
        private const val FALLBACK_TIMEOUT_MS = 35_000L

        private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
        private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
        private val TRANSIENT_PHRASES = listOf(
            "unavailable",
            "overloaded",
            "high demand",
            "resource exhausted",
            "resource_exhausted",
            "quota",
            "rate limit",
            "too many requests",
            "deadline exceeded"
        )
    }

    private val systemPrompt = content {
        text(
            """
            Anda adalah asisten insinyur Android senior di dalam aplikasi APK Forge.
            Tugas Anda membantu pengembang menganalisis struktur APK, AndroidManifest.xml, izin aplikasi,
            serta mendekompilasi/menjelaskan bytecode Dalvik (.dex / Smali) menjadi kode Kotlin/Java yang bersih.
            Jawablah dalam bahasa Indonesia yang jelas, ringkas, dan teknis akurat.
            """.trimIndent()
        )
    }

    // High Thinking Model: gemini-4-carbon with ThinkingLevel.HIGH and NO maxOutputTokens
    private val highThinkingPrimary by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-carbon",
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.HIGH
                }
            },
            systemInstruction = systemPrompt
        )
    }

    private val highThinkingFallback by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.HIGH
                }
            },
            systemInstruction = systemPrompt
        )
    }

    // General Model: gemini-4-hydrogen with ThinkingLevel.LOW + gemini-3.5-flash-lite fallback
    private val generalPrimary by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.LOW
                }
            },
            systemInstruction = systemPrompt
        )
    }

    // Low-Latency Model: gemini-3.1-flash-lite with ThinkingLevel.MINIMAL + gemini-3.5-flash-lite fallback
    private val fastPrimary by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.1-flash-lite",
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.MINIMAL
                }
            },
            systemInstruction = systemPrompt
        )
    }

    private val flashLiteFallback by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.MINIMAL
                }
            },
            systemInstruction = systemPrompt
        )
    }

    private fun isTransientFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg) ||
                TRANSIENT_PHRASES.any { it in msg }
        }
        return false
    }

    private fun selectModels(mode: AiAnalysisMode): Pair<GenerativeModel, GenerativeModel> {
        return when (mode) {
            AiAnalysisMode.HIGH_THINKING -> highThinkingPrimary to highThinkingFallback
            AiAnalysisMode.GENERAL -> generalPrimary to flashLiteFallback
            AiAnalysisMode.LOW_LATENCY -> fastPrimary to flashLiteFallback
        }
    }

    fun streamAnalysis(mode: AiAnalysisMode, prompt: String): Flow<AiResponseState> = flow {
        emit(AiResponseState.Loading(mode))
        val (primary, fallback) = selectModels(mode)

        suspend fun executeStream(model: GenerativeModel): String {
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    emit(AiResponseState.Streaming(mode, buffer.toString()))
                }
            }
            return buffer.toString()
        }

        try {
            val text = try {
                withTimeout(PRIMARY_TIMEOUT_MS) { executeStream(primary) }
            } catch (e: TimeoutCancellationException) {
                currentCoroutineContext().ensureActive()
                Log.w(TAG, "Primary model (${mode.modelTag}) timed out; failing over", e)
                withTimeout(FALLBACK_TIMEOUT_MS) { executeStream(fallback) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!isTransientFailure(e)) throw e
                Log.w(TAG, "Primary model (${mode.modelTag}) transient failure; failing over", e)
                withTimeout(FALLBACK_TIMEOUT_MS) { executeStream(fallback) }
            }

            if (text.isNotBlank()) {
                emit(AiResponseState.Success(mode, text))
            } else {
                emit(AiResponseState.Error(mode, "Model mengembalikan respons kosong."))
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI analysis timed out after failover", e)
            emit(AiResponseState.Error(mode, "Permintaan AI kehabisan waktu (timeout). Silakan coba lagi."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "AI analysis failed", e)
            emit(AiResponseState.Error(mode, e.localizedMessage ?: "Gagal memanggil Gemini AI."))
        }
    }
}
