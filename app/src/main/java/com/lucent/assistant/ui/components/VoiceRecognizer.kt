package com.lucent.assistant.ui.components

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import java.util.Locale

/**
 * Small reusable wrapper around Android's default SpeechRecognizer for
 * hands-free turns. It listens to one utterance at a time; the caller restarts
 * it after the reply has been spoken. Audio is never written to disk.
 */
class VoiceRecognizer(context: Context) {

    interface Listener {
        fun onReady() = Unit
        fun onEndOfSpeech() = Unit
        fun onPartial(text: String) = Unit
        fun onFinal(text: String) = Unit
        fun onError(code: Int) = Unit
        fun onRmsChanged(level: Float) = Unit
    }

    companion object {
        /** True only when Android offers a real on-device recognizer on this device. */
        fun isOnDeviceRecognitionAvailable(context: Context): Boolean {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return false
            return runCatching {
                SpeechRecognizer.isOnDeviceRecognitionAvailable(context.applicationContext)
            }.getOrDefault(false)
        }
    }

    private val appContext = context.applicationContext
    private var recognizer: SpeechRecognizer? = null
    private var recognizerOnDevice = false
    private var listening = false

    var listener: Listener? = null

    private val proxy = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {
            listener?.onReady()
        }

        override fun onBeginningOfSpeech() = Unit

        override fun onRmsChanged(rmsdB: Float) {
            listener?.onRmsChanged(rmsdB)
        }

        override fun onBufferReceived(buffer: ByteArray?) = Unit

        override fun onEndOfSpeech() {
            listener?.onEndOfSpeech()
        }

        override fun onError(error: Int) {
            val wasListening = listening
            listening = false
            // cancel() and stop() are programmatic; ignore errors they cause.
            if (wasListening) listener?.onError(error)
        }

        override fun onResults(results: Bundle?) {
            listening = false
            val text = results
                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull()
                .orEmpty()
                .trim()
            listener?.onFinal(text)
        }

        override fun onPartialResults(partialResults: Bundle?) {
            val text = partialResults
                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull()
                .orEmpty()
                .trim()
            if (text.isNotEmpty()) listener?.onPartial(text)
        }

        override fun onEvent(eventType: Int, params: Bundle?) = Unit
    }

    /**
     * Creates the recognizer lazily and starts one listening turn.
     *
     * When [onDeviceOnly] is true (wake-word sessions) the turn uses Android's
     * on-device recognizer exclusively. If no on-device recognizer exists this
     * fails closed with `false` and never falls back to a network service.
     */
    fun start(onDeviceOnly: Boolean = false): Boolean {
        if (onDeviceOnly) {
            if (!isOnDeviceRecognitionAvailable(appContext)) {
                listening = false
                return false
            }
        } else if (!SpeechRecognizer.isRecognitionAvailable(appContext)) {
            listening = false
            return false
        }
        if (listening && recognizerOnDevice != onDeviceOnly) {
            listening = false
            runCatching { recognizer?.cancel() }
            destroy()
        }
        if (recognizer == null || recognizerOnDevice != onDeviceOnly) {
            destroy()
            val created = runCatching {
                val raw = if (onDeviceOnly) {
                    @Suppress("NewApi")
                    SpeechRecognizer.createOnDeviceSpeechRecognizer(appContext)
                } else {
                    SpeechRecognizer.createSpeechRecognizer(appContext)
                }
                raw.also { it.setRecognitionListener(proxy) }
            }.getOrNull() ?: run {
                listening = false
                return false
            }
            recognizer = created
            recognizerOnDevice = onDeviceOnly
        }
        val engine = recognizer ?: return false
        if (listening) return true
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault().toLanguageTag())
            if (onDeviceOnly) {
                putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            }
        }
        return runCatching {
            engine.startListening(intent)
            listening = true
            true
        }.getOrElse {
            listening = false
            false
        }
    }

    /** Asks for the final result, then the caller can start another turn. */
    fun stop() {
        if (!listening) return
        listening = false
        runCatching { recognizer?.stopListening() }
    }

    /** Discards the current utterance without delivering a result. */
    fun cancel() {
        listening = false
        runCatching { recognizer?.cancel() }
    }

    fun destroy() {
        listening = false
        runCatching { recognizer?.destroy() }
        recognizer = null
        recognizerOnDevice = false
    }
}

/**
 * Creates [VoiceRecognizer] with the current Android context and always
 * forwards callbacks to the latest [listener] instance.
 */
@Composable
fun rememberVoiceRecognizer(listener: VoiceRecognizer.Listener): VoiceRecognizer {
    val context = LocalContext.current
    val current = rememberUpdatedState(listener)
    val recognizer = remember(context) {
        VoiceRecognizer(context).apply {
            this.listener = object : VoiceRecognizer.Listener {
                override fun onReady() = current.value.onReady()
                override fun onEndOfSpeech() = current.value.onEndOfSpeech()
                override fun onPartial(text: String) = current.value.onPartial(text)
                override fun onFinal(text: String) = current.value.onFinal(text)
                override fun onError(code: Int) = current.value.onError(code)
                override fun onRmsChanged(level: Float) = current.value.onRmsChanged(level)
            }
        }
    }
    DisposableEffect(recognizer) {
        onDispose { recognizer.destroy() }
    }
    return recognizer
}
