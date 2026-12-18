package com.lucent.assistant.service

import android.Manifest
import android.annotation.SuppressLint
import android.app.ActivityOptions
import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.lucent.assistant.LucentApp
import com.lucent.assistant.MainActivity
import com.lucent.assistant.R
import com.lucent.assistant.core.assistant.AssistantEntryPoints
import com.lucent.assistant.core.data.PrivacySettingsRepository
import com.lucent.assistant.core.privacy.Capability
import com.lucent.assistant.core.privacy.ConsentManager
import com.lucent.assistant.core.voice.VoiceSessionBus
import com.lucent.assistant.core.wake.SherpaWakeWordDetector
import com.lucent.assistant.core.wake.WakeGateInput
import com.lucent.assistant.core.wake.WakeGateResult
import com.lucent.assistant.core.wake.WakePauseReason
import com.lucent.assistant.core.wake.WakeTrigger
import com.lucent.assistant.core.wake.WakeWordPolicy
import com.lucent.assistant.core.wake.WakeWordRuntime
import com.lucent.assistant.core.wake.WakeWordSpec
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Opt-in foreground service that listens for “Hey Lucent” using the bundled
 * open-source sherpa-onnx detector. Audio is processed in memory only and is
 * never stored, logged or uploaded.
 *
 * It pauses capture during calls, while another app uses the microphone, while
 * Lucent's assistant is open, and whenever microphone consent/permission is
 * missing. When locked, a wake detection shows “Unlock to continue” and never
 * captures command audio.
 */
class WakeWordService : Service() {

    companion object {
        const val ACTION_START = "com.lucent.assistant.action.START_WAKE"
        const val ACTION_STOP = "com.lucent.assistant.action.STOP_WAKE"
        const val ACTION_DISABLE = "com.lucent.assistant.action.DISABLE_WAKE"

        private const val CHANNEL_ONGOING = "lucent.wake.ongoing"
        private const val CHANNEL_ALERT = "lucent.wake.alert"
        private const val NOTIFICATION_ID = 7302
        private const val ALERT_NOTIFICATION_ID = 7303
        private const val FALLBACK_NOTIFICATION_ID = 7304

        private const val REQUEST_LAUNCH = 7305
        private const val REQUEST_LOCKED_OPEN = 7306
        private const val REQUEST_FALLBACK_OPEN = 7307
        private const val REQUEST_OPEN_APP = 7308
        private const val REQUEST_DISABLE = 7309

        private const val AUDIO_CHANNEL = AudioFormat.CHANNEL_IN_MONO
        private const val AUDIO_ENCODING = AudioFormat.ENCODING_PCM_16BIT
        private const val CHUNK_SAMPLES = 1600 // 100 ms at 16 kHz

        fun start(context: Context) {
            val intent = Intent(context, WakeWordService::class.java).setAction(ACTION_START)
            runCatching { ContextCompat.startForegroundService(context, intent) }
        }

        fun stop(context: Context) {
            runCatching {
                context.stopService(Intent(context, WakeWordService::class.java))
            }
            runCatching {
                val manager = context.getSystemService(NotificationManager::class.java)
                manager?.cancel(ALERT_NOTIFICATION_ID)
                manager?.cancel(FALLBACK_NOTIFICATION_ID)
            }
        }
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private lateinit var settingsRepository: PrivacySettingsRepository
    private lateinit var consentManager: ConsentManager
    private lateinit var runtime: WakeWordRuntime
    private lateinit var detector: SherpaWakeWordDetector
    private lateinit var audioManager: AudioManager
    private lateinit var keyguardManager: KeyguardManager
    private lateinit var notificationManager: NotificationManager

    private var loopJob: Job? = null
    private var captureJob: Job? = null
    private var deliveryJob: Job? = null

    @Volatile
    private var activeRecord: AudioRecord? = null

    @Volatile
    private var ownSessionId: Int = 0

    @Volatile
    private var captureActive: Boolean = false

    @Volatile
    private var wakeLock: PowerManager.WakeLock? = null

    private var foregroundStarted: Boolean = false

    private var suppressUntil: Long = 0L
    private var lastOngoingKey: String? = null

    override fun onCreate() {
        super.onCreate()
        val container = (application as LucentApp).container
        settingsRepository = container.settingsRepository
        consentManager = container.consentManager
        runtime = container.wakeRuntime
        detector = SherpaWakeWordDetector(this)
        audioManager = getSystemService(AudioManager::class.java)
        keyguardManager = getSystemService(KeyguardManager::class.java)
        notificationManager = getSystemService(NotificationManager::class.java)
        createChannels()
        val started = runCatching { startForegroundNow() }.isSuccess
        if (!started) {
            stopSelf()
            return
        }
        foregroundStarted = true
        runtime.setStatus(runtime.status.value.copy(enabled = true, listening = false, pauseReason = null))
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!foregroundStarted) return START_NOT_STICKY
        when (intent?.action) {
            ACTION_STOP -> {
                stopSelf()
                return START_NOT_STICKY
            }

            ACTION_DISABLE -> {
                serviceScope.launch {
                    settingsRepository.update { it.copy(wakeWordEnabled = false) }
                    stopSelf()
                }
                return START_NOT_STICKY
            }

            else -> startLoopIfNeeded()
        }
        return START_STICKY
    }

    private fun startLoopIfNeeded() {
        if (loopJob?.isActive == true) return
        loopJob = serviceScope.launch { runLoop() }
    }

    private suspend fun runLoop() {
        settingsRepository.awaitLoaded()
        // Restore persisted always-grants before checking consent so a process
        // start cannot mistake an unloaded ledger for revoked consent.
        consentManager.initialize()
        var engineAvailable = withContext(Dispatchers.IO) { detector.prepare() }

        while (serviceScope.isActive) {
            val settings = settingsRepository.settings.value
            if (!settings.wakeWordEnabled) {
                stopSelf()
                return
            }
            if (!consentManager.ledger.isGranted(Capability.MICROPHONE) ||
                !consentManager.hasSystemPermission(Capability.MICROPHONE) ||
                !consentManager.hasSystemPermission(Capability.NOTIFICATIONS)
            ) {
                // Consent or a required Android permission (mic or the visible
                // notification) was lost without turning the feature off: fail closed.
                settingsRepository.update { it.copy(wakeWordEnabled = false) }
                stopSelf()
                return
            }

            val input = buildGateInput(settings, engineAvailable)
            val result = WakeWordPolicy.gate(input)
            val locked = keyguardManager.isKeyguardLocked
            if (!locked && runtime.status.value.lockedPrompt) {
                clearLockedPrompt()
            }

            when (result) {
                WakeGateResult.Listening -> {
                    ensureCapture()
                    val listening = captureActive || captureJob?.isActive == true
                    publishStatus(listening, if (listening) null else WakePauseReason.ENGINE)
                }

                is WakeGateResult.Paused -> {
                    stopCapture()
                    publishStatus(false, result.reason)
                }
            }
            delay(250)
        }
    }

    private fun buildGateInput(settings: com.lucent.assistant.core.model.PrivacySettings, engineAvailable: Boolean): WakeGateInput {
        val suppressed = SystemClock.elapsedRealtime() < suppressUntil ||
            runtime.isAssistantVisible() ||
            VoiceSessionBus.state.value.active
        return WakeGateInput(
            featureEnabled = settings.wakeWordEnabled,
            microphoneConsent = consentManager.ledger.isGranted(Capability.MICROPHONE),
            systemPermission = consentManager.hasSystemPermission(Capability.MICROPHONE),
            inCall = isInCall(),
            otherAppRecording = isOtherAppRecording(),
            assistantActive = suppressed,
            engineAvailable = engineAvailable,
            notificationPermission = consentManager.hasSystemPermission(Capability.NOTIFICATIONS)
        )
    }

    private fun publishStatus(listening: Boolean, reason: WakePauseReason?) {
        runtime.setListening(true, listening, reason)
        val key = if (listening) "listening" else "paused:${reason?.name}"
        if (key == lastOngoingKey) return
        lastOngoingKey = key
        val notification = buildOngoingNotification(listening, reason)
        runCatching { notificationManager.notify(NOTIFICATION_ID, notification) }
    }

    private fun isInCall(): Boolean {
        val mode = audioManager.mode
        return mode == AudioManager.MODE_IN_CALL ||
            mode == AudioManager.MODE_IN_COMMUNICATION ||
            mode == AudioManager.MODE_RINGTONE
    }

    @Suppress("DEPRECATION")
    private fun isOtherAppRecording(): Boolean {
        val configs = runCatching { audioManager.activeRecordingConfigurations }.getOrNull() ?: return false
        val own = ownSessionId
        return configs.any { it.clientAudioSessionId != own }
    }

    private fun ensureCapture() {
        if (captureJob?.isActive == true) return
        captureJob = serviceScope.launch(Dispatchers.IO) {
            captureActive = false
            if (!detector.prepare() || !detector.resetStream()) return@launch
            if (ContextCompat.checkSelfPermission(this@WakeWordService, Manifest.permission.RECORD_AUDIO) !=
                PackageManager.PERMISSION_GRANTED
            ) {
                return@launch
            }
            val record = createAudioRecord() ?: return@launch
            activeRecord = record
            ownSessionId = record.audioSessionId
            acquireWakeLock()
            try {
                record.startRecording()
                if (record.recordingState != AudioRecord.RECORDSTATE_RECORDING) return@launch
                captureActive = true
                val buffer = ShortArray(CHUNK_SAMPLES)
                while (isActive) {
                    val read = record.read(buffer, 0, buffer.size)
                    if (read > 0) {
                        val samples = FloatArray(read) { buffer[it] / 32768.0f }
                        if (detector.feed(samples)) {
                            // Evaluate the gate while this AudioRecord is still
                            // active so our own session is never mistaken for
                            // another app recording while it is being torn down.
                            val trigger = computeWakeTrigger()
                            serviceScope.launch { handleWakeDetected(trigger) }
                            break
                        }
                    } else if (read < 0) {
                        break
                    }
                }
            } catch (_: Throwable) {
                // Fail closed; release below.
            } finally {
                captureActive = false
                ownSessionId = 0
                if (activeRecord === record) activeRecord = null
                releaseWakeLock()
                runCatching { record.stop() }
                runCatching { record.release() }
            }
        }
    }

    @SuppressLint("WakelockTimeout")
    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) return
        val lock = getSystemService(PowerManager::class.java)
            ?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Lucent:wakeWord")
            ?.apply { setReferenceCounted(false) }
            ?: return
        runCatching { lock.acquire() }
        wakeLock = lock
    }

    private fun releaseWakeLock() {
        val lock = wakeLock ?: return
        wakeLock = null
        runCatching { if (lock.isHeld) lock.release() }
    }

    private fun createAudioRecord(): AudioRecord? {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return null
        }
        val minBuffer = AudioRecord.getMinBufferSize(
            WakeWordSpec.SAMPLE_RATE,
            AUDIO_CHANNEL,
            AUDIO_ENCODING
        )
        if (minBuffer <= 0) return null
        val byteSize = maxOf(minBuffer, CHUNK_SAMPLES * 2 * 4)
        val sources = intArrayOf(
            MediaRecorder.AudioSource.VOICE_RECOGNITION,
            MediaRecorder.AudioSource.MIC
        )
        for (source in sources) {
            val record = runCatching {
                AudioRecord(source, WakeWordSpec.SAMPLE_RATE, AUDIO_CHANNEL, AUDIO_ENCODING, byteSize)
            }.getOrNull() ?: continue
            if (record.state == AudioRecord.STATE_INITIALIZED) return record
            runCatching { record.release() }
        }
        return null
    }

    private fun stopCapture() {
        captureActive = false
        runCatching { activeRecord?.stop() }
        captureJob?.cancel()
    }

    private fun computeWakeTrigger(): WakeTrigger {
        val settings = settingsRepository.settings.value
        val input = buildGateInput(settings, detector.isReady)
        return WakeWordPolicy.onWake(input, keyguardManager.isKeyguardLocked)
    }

    private suspend fun handleWakeDetected(trigger: WakeTrigger) {
        if (trigger == WakeTrigger.IGNORE) return
        val now = SystemClock.elapsedRealtime()
        if (now < suppressUntil) return
        suppressUntil = now + 2_500L
        stopCapture()

        when (trigger) {
            WakeTrigger.SHOW_UNLOCK -> showUnlockPrompt()
            WakeTrigger.OPEN_AND_LISTEN -> openAssistantForWake(settingsRepository.settings.value)
            WakeTrigger.IGNORE -> Unit
        }
    }

    private fun showUnlockPrompt() {
        if (runtime.status.value.lockedPrompt) return
        runtime.setLockedPrompt(true)
        val notification = Notification.Builder(this, CHANNEL_ALERT)
            .setSmallIcon(R.drawable.ic_stat_wake)
            .setContentTitle("Unlock to continue")
            .setContentText("Lucent heard “Hey Lucent”. No command audio was captured while locked.")
            .setStyle(
                Notification.BigTextStyle().bigText(
                    "Lucent heard “Hey Lucent”. Unlock, then tap here or say “Hey Lucent” again. " +
                        "No command audio was captured while locked."
                )
            )
            .setContentIntent(wakeActivityPendingIntent(REQUEST_LOCKED_OPEN))
            .setAutoCancel(true)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setCategory(Notification.CATEGORY_REMINDER)
            .build()
        runCatching { notificationManager.notify(ALERT_NOTIFICATION_ID, notification) }
    }

    private fun clearLockedPrompt() {
        runtime.setLockedPrompt(false)
        runCatching { notificationManager.cancel(ALERT_NOTIFICATION_ID) }
    }

    private suspend fun openAssistantForWake(settings: com.lucent.assistant.core.model.PrivacySettings) {
        clearLockedPrompt()
        val ackBase = runtime.startAcks.value
        val overlayRequested = settings.assistantOverOtherApps && Settings.canDrawOverlays(this)
        val overlayStarted = if (overlayRequested) {
            runCatching {
                AssistantOverlayService.show(this, wakeListen = true)
                true
            }.getOrDefault(false)
        } else {
            false
        }
        if (!overlayStarted) {
            runCatching { wakeActivityPendingIntent(REQUEST_LAUNCH).send() }
        }
        deliveryJob?.cancel()
        deliveryJob = serviceScope.launch {
            val started = runtime.awaitAssistantStart(ackBase, 2_000L)
            if (started) {
                cancelFallbackPrompt()
                return@launch
            }
            postFallbackPrompt()
            if (runtime.awaitAssistantStart(ackBase, 6_000L)) {
                cancelFallbackPrompt()
            }
        }
    }

    private fun postFallbackPrompt() {
        val notification = Notification.Builder(this, CHANNEL_ALERT)
            .setSmallIcon(R.drawable.ic_stat_wake)
            .setContentTitle("Lucent is ready")
            .setContentText("Tap to speak. On-device listening only.")
            .setContentIntent(wakeActivityPendingIntent(REQUEST_FALLBACK_OPEN))
            .setAutoCancel(true)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .build()
        runCatching { notificationManager.notify(FALLBACK_NOTIFICATION_ID, notification) }
    }

    private fun cancelFallbackPrompt() {
        runCatching { notificationManager.cancel(FALLBACK_NOTIFICATION_ID) }
    }

    private fun createChannels() {
        val ongoing = NotificationChannel(
            CHANNEL_ONGOING,
            "Wake word listening",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Persistent indicator shown while Lucent listens for “Hey Lucent” on this device."
            setShowBadge(false)
            setSound(null, null)
            enableVibration(false)
        }
        val alert = NotificationChannel(
            CHANNEL_ALERT,
            "Wake word prompts",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Prompts when Lucent hears “Hey Lucent” but needs you to unlock or tap."
            setShowBadge(false)
            setSound(null, null)
            enableVibration(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        runCatching {
            notificationManager.createNotificationChannels(listOf(ongoing, alert))
        }
    }

    private fun buildOngoingNotification(listening: Boolean, reason: WakePauseReason?): Notification {
        val title: String
        val text: String
        if (listening) {
            title = "Listening for “Hey Lucent”"
            text = "On-device · screen on and off · audio never stored"
        } else {
            title = "Wake word paused"
            text = when (reason) {
                WakePauseReason.PERMISSION -> "Microphone permission is off."
                WakePauseReason.CALL -> "Paused during a call."
                WakePauseReason.OTHER_APP_MIC -> "Another app is using the microphone."
                WakePauseReason.ASSISTANT -> "Lucent is open."
                WakePauseReason.ENGINE -> "The on-device detector is unavailable."
                WakePauseReason.DISABLED, null -> "Preparing the on-device listener…"
            }
        }
        return Notification.Builder(this, CHANNEL_ONGOING)
            .setSmallIcon(R.drawable.ic_stat_wake)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(
                Notification.BigTextStyle().bigText(
                    "$title. $text Wake-word audio is processed on this device and never stored or sent."
                )
            )
            .setContentIntent(openAppPendingIntent())
            .setOngoing(true)
            .setShowWhen(false)
            .setOnlyAlertOnce(true)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .addAction(
                Notification.Action.Builder(null, "Turn off", disablePendingIntent()).build()
            )
            .build()
    }

    private fun startForegroundNow() {
        val notification = buildOngoingNotification(false, WakePauseReason.DISABLED)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun openAppPendingIntent(): PendingIntent = PendingIntent.getActivity(
        this,
        REQUEST_OPEN_APP,
        Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    private fun disablePendingIntent(): PendingIntent = PendingIntent.getService(
        this,
        REQUEST_DISABLE,
        Intent(this, WakeWordService::class.java).setAction(ACTION_DISABLE),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    private fun wakeActivityPendingIntent(requestCode: Int): PendingIntent {
        val launch = Intent(this, MainActivity::class.java).apply {
            action = AssistantEntryPoints.ACTION_OPEN_ASSISTANT
            putExtra(AssistantEntryPoints.EXTRA_WAKE_LISTEN, true)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        val options = ActivityOptions.makeBasic()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            options.setPendingIntentCreatorBackgroundActivityStartMode(
                ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED
            )
        }
        return PendingIntent.getActivity(
            this,
            requestCode,
            launch,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            options.toBundle()
        )
    }

    override fun onDestroy() {
        deliveryJob?.cancel()
        stopCapture()
        captureActive = false
        serviceScope.cancel()
        activeRecord = null
        releaseWakeLock()
        detector.close()
        runCatching {
            runtime.setStatus(com.lucent.assistant.core.wake.WakeWordStatus())
        }
        runCatching {
            notificationManager.cancel(ALERT_NOTIFICATION_ID)
            notificationManager.cancel(FALLBACK_NOTIFICATION_ID)
        }
        stopForeground(STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }
}
