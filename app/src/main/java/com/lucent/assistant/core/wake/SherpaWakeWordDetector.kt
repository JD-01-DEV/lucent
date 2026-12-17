package com.lucent.assistant.core.wake

import android.content.Context
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.KeywordSpotter
import com.k2fsa.sherpa.onnx.KeywordSpotterConfig
import com.k2fsa.sherpa.onnx.OnlineModelConfig
import com.k2fsa.sherpa.onnx.OnlineStream
import com.k2fsa.sherpa.onnx.OnlineTransducerModelConfig

/**
 * Bundled sherpa-onnx keyword spotter for “Hey Lucent”.
 *
 * Audio is fed as in-memory 16 kHz float samples and forgotten immediately;
 * nothing is written to disk, logged or sent anywhere. Native failures fail
 * closed by returning false from [prepare].
 */
class SherpaWakeWordDetector(context: Context) : AutoCloseable {
    private val appContext = context.applicationContext
    private var spotter: KeywordSpotter? = null
    private var stream: OnlineStream? = null

    val isReady: Boolean get() = spotter != null && stream != null

    @Synchronized
    fun prepare(): Boolean {
        if (isReady) return true
        return runCatching {
            val config = KeywordSpotterConfig(
                featConfig = FeatureConfig(
                    sampleRate = WakeWordSpec.SAMPLE_RATE,
                    featureDim = 80
                ),
                modelConfig = OnlineModelConfig(
                    transducer = OnlineTransducerModelConfig(
                        encoder = WakeWordSpec.ENCODER_ASSET,
                        decoder = WakeWordSpec.DECODER_ASSET,
                        joiner = WakeWordSpec.JOINER_ASSET
                    ),
                    tokens = WakeWordSpec.TOKENS_ASSET,
                    numThreads = 1,
                    debug = false,
                    provider = "cpu",
                    modelType = "zipformer2"
                ),
                keywordsFile = WakeWordSpec.KEYWORDS_ASSET,
                keywordsScore = WakeWordSpec.KEYWORDS_SCORE,
                keywordsThreshold = WakeWordSpec.KEYWORDS_THRESHOLD
            )
            val engine = KeywordSpotter(appContext.assets, config)
            val onlineStream = engine.createStream()
            check(onlineStream.ptr != 0L)
            spotter = engine
            stream = onlineStream
            true
        }.getOrElse {
            releaseLocked()
            false
        }
    }

    @Synchronized
    fun resetStream(): Boolean {
        val engine = spotter ?: return false
        val onlineStream = stream ?: return false
        return runCatching {
            engine.reset(onlineStream)
            true
        }.getOrDefault(false)
    }

    /**
     * Feeds one chunk of 16 kHz mono samples in [-1, 1]. Returns true once the
     * wake keyword is detected and resets the stream for the next phrase.
     */
    @Synchronized
    fun feed(samples: FloatArray): Boolean {
        val engine = spotter ?: return false
        val onlineStream = stream ?: return false
        onlineStream.acceptWaveform(samples, WakeWordSpec.SAMPLE_RATE)
        while (engine.isReady(onlineStream)) {
            engine.decode(onlineStream)
            val result = engine.getResult(onlineStream)
            if (result.keyword.isNotBlank()) {
                engine.reset(onlineStream)
                return true
            }
        }
        return false
    }

    @Synchronized
    override fun close() {
        releaseLocked()
    }

    private fun releaseLocked() {
        stream?.let { runCatching { it.release() } }
        stream = null
        spotter?.let { runCatching { it.release() } }
        spotter = null
    }
}
