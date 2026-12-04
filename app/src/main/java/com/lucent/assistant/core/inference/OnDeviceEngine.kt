package com.lucent.assistant.core.inference

import android.content.Context
import com.lucent.assistant.core.model.DataCategory
import com.lucent.assistant.core.model.QuizQuestion
import java.util.Locale
import kotlin.random.Random

data class LocalSummary(
    val summary: String,
    val keyPoints: List<String>
)

/**
 * The on-device seam. A production build can bind this to ML Kit GenAI / AICore
 * (Prompt API and AgentRunner) without touching the router, UI, or privacy
 * controls. Until that binding is compiled in, [GeminiNanoEngine] truthfully
 * reports itself unavailable rather than pretending to be Nano.
 */
interface OnDeviceEngine {
    val displayName: String
    val kind: OnDeviceKind
    fun isAvailable(): Boolean
    fun canGenerate(): Boolean
    suspend fun generate(prompt: String, categories: Set<DataCategory>): String?
    suspend fun summarize(text: String): LocalSummary?
    suspend fun makeQuiz(text: String, count: Int): List<QuizQuestion>
}

enum class OnDeviceKind { GEMINI_NANO, EXTRACTIVE_FALLBACK }

/**
 * Deterministic extractive summarizer and cloze-quiz generator. It performs real
 * work locally with no network and no model download, and is the default
 * fallback when AICore has no downloadable Nano model. It is not a generative
 * model and the UI labels it as such.
 */
class ExtractiveOnDeviceEngine : OnDeviceEngine {
    override val displayName = "On-device extractive engine"
    override val kind = OnDeviceKind.EXTRACTIVE_FALLBACK
    override fun isAvailable(): Boolean = true
    override fun canGenerate(): Boolean = false

    override suspend fun generate(prompt: String, categories: Set<DataCategory>): String? = null

    override suspend fun summarize(text: String): LocalSummary? {
        val clean = text.trim().take(20_000)
        if (clean.length < 40) return null
        val sentences = clean
            .replace(Regex("\\s+"), " ")
            .split(Regex("(?<=[.!?])\\s+"))
            .map { it.trim() }
            .filter { it.split(" ").size >= 6 }
            .take(80)
        if (sentences.isEmpty()) return null

        val stopwords = STOP_WORDS
        val frequencies = mutableMapOf<String, Int>()
        sentences.forEach { sentence ->
            words(sentence).filter { it.length > 3 && it !in stopwords }
                .forEach { frequencies[it] = (frequencies[it] ?: 0) + 1 }
        }
        val scored = sentences.mapIndexed { index, sentence ->
            val tokens = words(sentence)
            val score = tokens.sumOf { frequencies[it]?.toDouble() ?: 0.0 } /
                (tokens.size.coerceAtLeast(1) * 1.0)
            Triple(index, sentence, score)
        }.sortedByDescending { it.third }.take(5).sortedBy { it.first }

        val keyPoints = scored.map { it.second }
        val summary = keyPoints.joinToString(" ")
        return LocalSummary(summary = summary, keyPoints = keyPoints)
    }

    override suspend fun makeQuiz(text: String, count: Int): List<QuizQuestion> {
        val sentences = text.trim()
            .replace(Regex("\\s+"), " ")
            .split(Regex("(?<=[.!?])\\s+"))
            .map { it.trim() }
            .filter { it.split(" ").size in 8..42 }
            .take(40)
        if (sentences.size < 2) return emptyList()

        val allWords = sentences.flatMap { words(it) }
            .filter { it.length > 5 && it !in STOP_WORDS }
            .distinct()
        if (allWords.size < 4) return emptyList()

        return sentences.shuffled().take(count.coerceIn(1, 5)).mapNotNull { sentence ->
            val candidates = words(sentence)
                .filter { it.length > 5 && it !in STOP_WORDS }
                .distinct()
            val correct = candidates.maxByOrNull { it.length } ?: return@mapNotNull null
            val distractors = allWords.filter { it != correct }
                .shuffled(Random(sentence.hashCode()))
                .take(3)
            if (distractors.size < 3) return@mapNotNull null
            val blanked = Regex("\\b${Regex.escape(correct)}\\b", RegexOption.IGNORE_CASE)
                .replaceFirst(sentence, "_____")
            val options = (distractors + correct).shuffled(Random(sentence.hashCode()))
            QuizQuestion(
                question = "Fill in the blank: $blanked",
                options = options,
                answerIndex = options.indexOf(correct).coerceAtLeast(0)
            )
        }
    }

    private fun words(text: String): List<String> =
        text.lowercase(Locale.US)
            .replace(Regex("[^a-z0-9' ]"), " ")
            .split(" ")
            .filter { it.isNotBlank() }

    private companion object {
        val STOP_WORDS = setOf(
            "this", "that", "with", "from", "have", "will", "your", "they", "their",
            "there", "which", "about", "would", "could", "should", "into", "than",
            "then", "when", "what", "where", "were", "been", "being", "also", "more",
            "most", "some", "such", "only", "over", "under", "after", "before",
            "these", "those", "because", "while", "through", "between", "during"
        )
    }
}

/**
 * Adapter placeholder for Gemini Nano via AICore / ML Kit GenAI.
 *
 * Integration notes:
 *  - Bind the Prompt API here for custom generation and AgentRunner for
 *    multi-step tool calls, using a pinned preview SDK.
 *  - Pass only the minimum prompt; do not include screen content unless the
 *    on-device path was explicitly selected.
 *  - AICore does not persist request/response data, but this app must also avoid
 *    logging prompts or outputs.
 *  - Keep a deterministic fallback so sensitive tasks fail closed, never
 *    silently escalate to cloud.
 */
class GeminiNanoEngine(context: Context) : OnDeviceEngine {
    private val appContext = context.applicationContext
    override val displayName = "Gemini Nano (AICore)"
    override val kind = OnDeviceKind.GEMINI_NANO

    val aicoreDetected: Boolean = runCatching {
        appContext.packageManager.getPackageInfo("com.google.android.aicore", 0)
    }.isSuccess

    /**
     * No preview SDK is pinned in this scaffold, so the adapter is unavailable.
     * This prevents the UI from claiming on-device Nano inference that is not
     * actually compiled into the APK.
     */
    override fun isAvailable(): Boolean = false
    override fun canGenerate(): Boolean = false

    override suspend fun generate(prompt: String, categories: Set<DataCategory>): String? = null
    override suspend fun summarize(text: String): LocalSummary? = null
    override suspend fun makeQuiz(text: String, count: Int): List<QuizQuestion> = emptyList()
}
