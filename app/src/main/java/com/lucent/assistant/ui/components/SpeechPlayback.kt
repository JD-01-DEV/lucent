package com.lucent.assistant.ui.components

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import java.util.Locale

/**
 * Thin wrapper around Android's default TextToSpeech engine. One instance per
 * screen; text is only spoken on an explicit tap and is never written to disk.
 */
@Stable
class SpeechPlayback internal constructor(context: Context) {
    private val appContext = context.applicationContext
    private val main = Handler(Looper.getMainLooper())
    private var engine: TextToSpeech? = null
    private var released = false
    private var lastUtteranceId: String? = null
    private var activeBaseId: String? = null
    private var completion: ((Boolean) -> Unit)? = null

    var available by mutableStateOf(false)
        private set
    var speakingId by mutableStateOf<String?>(null)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    init {
        engine = TextToSpeech(appContext) { status -> onInitialized(status) }
    }

    private fun onInitialized(status: Int) {
        main.post {
            if (released) return@post
            val tts = engine
            if (status != TextToSpeech.SUCCESS || tts == null) {
                available = false
                error = "Speech output is unavailable on this device."
                return@post
            }
            val language = tts.setLanguage(Locale.getDefault())
            if (language == TextToSpeech.LANG_MISSING_DATA ||
                language == TextToSpeech.LANG_NOT_SUPPORTED
            ) {
                available = false
                error = "Speech output does not support this language."
            } else {
                available = true
                error = null
            }
            tts.setSpeechRate(1f)
            tts.setPitch(1f)
            tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) = Unit

                override fun onDone(utteranceId: String?) {
                    main.post {
                        if (released) return@post
                        if (utteranceId == null || utteranceId != lastUtteranceId) return@post
                        speakingId = null
                        lastUtteranceId = null
                        activeBaseId = null
                        val callback = completion
                        completion = null
                        callback?.invoke(true)
                    }
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    main.post {
                        if (released) return@post
                        val baseId = activeBaseId ?: return@post
                        // Ignore stale failures from a stopped or replaced utterance.
                        if (utteranceId != null &&
                            utteranceId != baseId &&
                            !utteranceId.startsWith("$baseId#")
                        ) {
                            return@post
                        }
                        speakingId = null
                        lastUtteranceId = null
                        activeBaseId = null
                        val callback = completion
                        completion = null
                        error = "Speech output stopped unexpectedly."
                        callback?.invoke(false)
                    }
                }

                override fun onError(utteranceId: String?, errorCode: Int) {
                    onError(utteranceId)
                }
            })
        }
    }

    /** Toggles playback for [id]; returns false when speech cannot start. */
    fun toggle(text: String, id: String): Boolean {
        if (speakingId == id) {
            stop()
            return true
        }
        return speak(text, id)
    }

    /**
     * Speaks [text] and optionally reports completion. [onComplete] receives
     * true when the last chunk finishes and false if the engine reports an
     * error. Stopping playback cancels the callback.
     */
    fun speak(
        text: String,
        id: String,
        onComplete: ((Boolean) -> Unit)? = null
    ): Boolean {
        val tts = engine
        if (!available || tts == null) {
            error = "Speech output is unavailable on this device."
            return false
        }
        stop()
        val chunks = chunkForSpeech(speechText(text))
        if (chunks.isEmpty()) {
            error = "Speech output could not start."
            return false
        }

        error = null
        completion = onComplete
        activeBaseId = id
        lastUtteranceId = "$id#${chunks.lastIndex}"
        speakingId = id
        chunks.forEachIndexed { index, chunk ->
            val result = tts.speak(
                chunk,
                if (index == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD,
                null,
                "$id#$index"
            )
            if (result != TextToSpeech.SUCCESS) {
                runCatching { tts.stop() }
                speakingId = null
                lastUtteranceId = null
                activeBaseId = null
                completion = null
                error = "Speech output could not start."
                return false
            }
        }
        return true
    }

    fun stop() {
        completion = null
        runCatching { engine?.stop() }
        speakingId = null
        lastUtteranceId = null
        activeBaseId = null
    }

    fun shutdown() {
        released = true
        completion = null
        speakingId = null
        lastUtteranceId = null
        activeBaseId = null
        runCatching { engine?.stop() }
        runCatching { engine?.shutdown() }
        engine = null
    }
}

@Composable
fun rememberSpeechPlayback(): SpeechPlayback {
    val context = LocalContext.current
    val playback = remember(context) { SpeechPlayback(context) }
    DisposableEffect(playback) {
        onDispose { playback.shutdown() }
    }
    return playback
}
