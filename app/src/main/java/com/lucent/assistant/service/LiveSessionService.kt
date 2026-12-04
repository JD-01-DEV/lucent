package com.lucent.assistant.service

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.lucent.assistant.MainActivity
import com.lucent.assistant.R
import com.lucent.assistant.core.live.LiveSessionBus
import com.lucent.assistant.core.live.LiveSessionState
import com.lucent.assistant.core.live.LiveStatus
import com.lucent.assistant.core.privacy.RelayUrlPolicy
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import okio.ByteString.Companion.toByteString
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import kotlin.math.max

/**
 * Live voice transport. It streams ephemeral PCM audio to the self-hosted relay
 * and renders returned status/transcript events. Raw audio is never written to
 * disk or uploaded directly to a model vendor. Camera and screen sharing are
 * intentionally not enabled in this alpha.
 */
class LiveSessionService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var webSocket: WebSocket? = null
    private var captureJob: Job? = null
    @Volatile private var audioRecord: AudioRecord? = null
    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .pingInterval(20, TimeUnit.SECONDS)
        .build()

    override fun onCreate() {
        super.onCreate()
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopSession()
                return START_NOT_STICKY
            }
            ACTION_START -> {
                val base = intent.getStringExtra(EXTRA_RELAY_BASE).orEmpty()
                startSession(base)
                return START_NOT_STICKY
            }
        }
        return START_NOT_STICKY
    }

    private fun startSession(relayBase: String) {
        if (webSocket != null || captureJob != null) return
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            fail("Microphone permission is not active. Start Live from Lucent and allow the microphone.")
            return
        }
        val endpoint = runCatching { RelayUrlPolicy.liveEndpoint(relayBase) }.getOrElse {
            fail("Live relay is not configured. Add an HTTPS relay in Settings.")
            return
        }

        LiveSessionBus.update(
            LiveSessionState(
                status = LiveStatus.CONNECTING,
                message = "Connecting to the relay…",
                microphoneActive = false
            )
        )
        startForegroundWithIndicator()

        val request = Request.Builder()
            .url(endpoint)
            .header("User-Agent", "Lucent-Android-Live")
            .build()

        webSocket = client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                LiveSessionBus.update(
                    LiveSessionState(
                        status = LiveStatus.CONNECTED,
                        message = "Relay connected. Streaming microphone audio.",
                        microphoneActive = true
                    )
                )
                val hello = JSONObject().apply {
                    put("type", "start")
                    put("encoding", "pcm16")
                    put("sampleRate", 16_000)
                    put("channels", 1)
                }
                webSocket.send(hello.toString())
                startMicrophone(webSocket)
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                handleRelayEvent(text)
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                fail("Live connection ended: ${t.javaClass.simpleName}. No audio was saved.")
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                stopSession()
            }
        })
    }

    private fun startMicrophone(socket: WebSocket) {
        captureJob = scope.launch {
            var recorder: AudioRecord? = null
            try {
                val minBuffer = AudioRecord.getMinBufferSize(
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT
                )
                if (minBuffer <= 0) {
                    fail("The microphone could not be initialised on this device.")
                    return@launch
                }
                recorder = AudioRecord(
                    MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    max(minBuffer * 2, 4_096)
                )
                audioRecord = recorder
                if (recorder.state != AudioRecord.STATE_INITIALIZED) {
                    fail("The microphone is unavailable. Stop other audio apps and try again.")
                    return@launch
                }
                recorder.startRecording()
                val buffer = ShortArray(1_600) // 100 ms at 16 kHz
                while (isActive) {
                    val read = recorder.read(buffer, 0, buffer.size)
                    if (read > 0) {
                        val bytes = ByteArray(read * 2)
                        var index = 0
                        for (sample in 0 until read) {
                            val value = buffer[sample].toInt()
                            bytes[index++] = (value and 0xFF).toByte()
                            bytes[index++] = ((value shr 8) and 0xFF).toByte()
                        }
                        socket.send(bytes.toByteString())
                    }
                }
            } catch (_: SecurityException) {
                fail("Microphone access was revoked. The Live session was stopped.")
            } catch (_: Throwable) {
                fail("Microphone capture stopped unexpectedly. No audio was saved.")
            } finally {
                runCatching { recorder?.stop() }
                runCatching { recorder?.release() }
                audioRecord = null
            }
        }
    }

    private fun handleRelayEvent(text: String) {
        val event = runCatching { JSONObject(text) }.getOrNull() ?: return
        when (event.optString("type")) {
            "status" -> {
                val message = event.optString("message").take(220)
                if (message.isNotBlank()) {
                    LiveSessionBus.update(
                        LiveSessionBus.state.value.copy(message = message)
                    )
                }
            }
            "transcript" -> {
                val message = event.optString("text").take(500)
                val fromUser = event.optBoolean("fromUser", false)
                LiveSessionBus.addLine(message, fromUser)
            }
            "error" -> {
                val message = event.optString("message").ifBlank { "The relay reported an error." }
                fail(message.take(240))
            }
        }
    }

    private fun startForegroundWithIndicator() {
        val openIntent = PendingIntent.getActivity(
            this,
            10,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = PendingIntent.getService(
            this,
            11,
            Intent(this, LiveSessionService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_live)
            .setContentTitle("Lucent Live is listening")
            .setContentText("Microphone is active for this session. Tap to return.")
            .setContentIntent(openIntent)
            .addAction(0, "Stop", stopIntent)
            .setOngoing(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
        if (Build.VERSION.SDK_INT >= 30) {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            )
        } else {
            // API 29 has no microphone foreground-service type; the plain
            // overload keeps the persistent microphone indicator without
            // passing a type constant the platform does not know.
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun fail(message: String) {
        LiveSessionBus.update(
            LiveSessionState(
                status = LiveStatus.ERROR,
                message = message,
                microphoneActive = false
            )
        )
        stopSession(keepError = true)
    }

    private fun stopSession(keepError: Boolean = false) {
        captureJob?.cancel()
        captureJob = null
        runCatching { audioRecord?.stop() }
        runCatching { audioRecord?.release() }
        audioRecord = null
        webSocket?.close(1000, "Session ended")
        webSocket = null
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        if (!keepError) {
            LiveSessionBus.update(
                LiveSessionState(
                    status = LiveStatus.STOPPED,
                    message = "Live session ended. No audio or transcript was saved.",
                    microphoneActive = false
                )
            )
            // Keep transcript lines visible until the screen is opened again, then clear.
        } else {
            LiveSessionBus.update(LiveSessionBus.state.value.copy(microphoneActive = false))
        }
        stopSelf()
    }

    override fun onDestroy() {
        captureJob?.cancel()
        runCatching { audioRecord?.stop() }
        runCatching { audioRecord?.release() }
        audioRecord = null
        webSocket?.close(1000, "Service destroyed")
        webSocket = null
        scope.cancel()
        if (LiveSessionBus.state.value.status == LiveStatus.CONNECTED ||
            LiveSessionBus.state.value.status == LiveStatus.CONNECTING
        ) {
            LiveSessionBus.update(
                LiveSessionState(
                    status = LiveStatus.STOPPED,
                    message = "Live session ended.",
                    microphoneActive = false
                )
            )
        }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun createChannel() {
        val manager = getSystemService(NotificationManager::class.java)
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Live sessions",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Required microphone-session indicator. No marketing."
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    companion object {
        const val ACTION_START = "com.lucent.assistant.action.LIVE_START"
        const val ACTION_STOP = "com.lucent.assistant.action.LIVE_STOP"
        const val EXTRA_RELAY_BASE = "relay_base"
        private const val CHANNEL_ID = "lucent_live"
        private const val NOTIFICATION_ID = 4041
        private const val SAMPLE_RATE = 16_000

        fun start(context: Context, relayBase: String) {
            val intent = Intent(context, LiveSessionService::class.java)
                .setAction(ACTION_START)
                .putExtra(EXTRA_RELAY_BASE, relayBase)
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            context.startService(
                Intent(context, LiveSessionService::class.java).setAction(ACTION_STOP)
            )
        }
    }
}
