package com.lucent.assistant.core.inference

import com.lucent.assistant.core.model.DataCategory
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalEngineTest {

    @Test
    fun `classifier labels sensitive requests`() {
        assertTrue(DataCategory.HEALTH in SensitivityClassifier.classify("My medical test results"))
        assertTrue(DataCategory.FINANCE in SensitivityClassifier.classify("Check my bank balance"))
        assertTrue(DataCategory.MESSAGES in SensitivityClassifier.classify("Draft an email to Sam"))
        assertFalse(SensitivityClassifier.isSensitive(SensitivityClassifier.classify("Explain photosynthesis")))
    }

    @Test
    fun `medication prompts are classified as health`() {
        assertTrue(DataCategory.HEALTH in SensitivityClassifier.classify("I take metformin. What side effects should I watch for?"))
        assertTrue(DataCategory.HEALTH in SensitivityClassifier.classify("What dose of ibuprofen is safe?"))
        assertTrue(DataCategory.HEALTH in SensitivityClassifier.classify("My blood pressure is high"))
    }

    @Test
    fun `general prompt stays non-sensitive`() {
        assertTrue(SensitivityClassifier.classify("Explain photosynthesis").isEmpty())
        assertTrue(SensitivityClassifier.classify("Explain why Spain is sunny").isEmpty())
        assertTrue(SensitivityClassifier.classify("Describe my pillow").isEmpty())
    }

    @Test
    fun `screen content is never considered cloud safe`() {
        val categories = SensitivityClassifier.classify("Explain this button") + DataCategory.SCREEN_CONTENT
        assertTrue(SensitivityClassifier.isSensitive(categories))
    }

    @Test
    fun `local summarizer produces key points`() = runBlocking {
        val engine = ExtractiveOnDeviceEngine()
        val text = "The project uses end-to-end encryption for every local note. " +
            "Keys are generated inside the Android Keystore and never leave the device. " +
            "Screen context is processed in memory and is excluded from cloud requests. " +
            "Users can revoke microphone access at any time from the privacy dashboard. " +
            "Auto-delete removes old conversations after the selected retention period."
        val summary = engine.summarize(text)
        assertNotNull(summary)
        requireNotNull(summary)
        assertTrue(summary.keyPoints.isNotEmpty())
        assertTrue(summary.summary.isNotBlank())
    }

    @Test
    fun `local quiz generator builds playable questions`() = runBlocking {
        val engine = ExtractiveOnDeviceEngine()
        val text = "Android Keystore stores cryptographic keys inside a hardware-backed security module. " +
            "The accessibility service reads visible interface elements only when the person requests screen context. " +
            "A privacy router decides whether each request remains local or requires explicit cloud consent. " +
            "Retention workers delete encrypted conversation files after the configured period expires."
        val questions = engine.makeQuiz(text, 3)
        assertTrue(questions.isNotEmpty())
        questions.forEach { question ->
            assertEquals(4, question.options.size)
            assertTrue(question.answerIndex in question.options.indices)
        }
    }
}
