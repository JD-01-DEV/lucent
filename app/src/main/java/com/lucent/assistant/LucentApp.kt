package com.lucent.assistant

import android.app.Application
import android.content.Context
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.lucent.assistant.core.data.ActivityRepository
import com.lucent.assistant.core.data.AttachmentManager
import com.lucent.assistant.core.data.ChatRepository
import com.lucent.assistant.core.data.DataLifecycleManager
import com.lucent.assistant.core.data.PrivacySettingsRepository
import com.lucent.assistant.core.crypto.EncryptedAttachmentStore
import com.lucent.assistant.core.assistant.AssistantInvocationBus
import com.lucent.assistant.core.assistant.ReminderNotifier
import com.lucent.assistant.core.assistant.ReminderRepository
import com.lucent.assistant.core.assistant.ReminderScheduler
import com.lucent.assistant.core.inference.AssistantOrchestrator
import com.lucent.assistant.core.inference.CloudGateway
import com.lucent.assistant.core.inference.ExtractiveOnDeviceEngine
import com.lucent.assistant.core.inference.GeminiNanoEngine
import com.lucent.assistant.core.inference.InferenceRouter
import com.lucent.assistant.core.inference.NetworkMonitor
import com.lucent.assistant.core.privacy.ConsentManager
import com.lucent.assistant.core.privacy.Capability
import com.lucent.assistant.core.screen.ScreenContextProvider
import com.lucent.assistant.core.wake.WakeWordRuntime
import com.lucent.assistant.core.worker.RetentionWorker
import com.lucent.assistant.service.WakeWordService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit

class LucentApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        scheduleRetention()
    }

    private fun scheduleRetention() {
        val request = PeriodicWorkRequestBuilder<RetentionWorker>(1, TimeUnit.DAYS)
            .setInitialDelay(12, TimeUnit.HOURS)
            .build()
        WorkManager.getInstance(this).enqueueUniquePeriodicWork(
            RetentionWorker.UNIQUE_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            request
        )
    }
}

/**
 * Manual dependency wiring. There is no DI framework by design: the graph is
 * small, and keeping it explicit makes privacy-critical construction order easy
 * to audit.
 */
class AppContainer(
    context: Context,
    /**
     * Storage root for every encrypted repository. Instrumented tests pass an
     * isolated cache directory so they can never touch real Lucent data.
     */
    storageRoot: java.io.File = context.filesDir,
    /**
     * Test-only seam for deterministic routing. Production leaves this null and
     * consults the real connectivity state.
     */
    networkOnlineOverride: (() -> Boolean)? = null
) {
    val appContext = context.applicationContext
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val assistantInvocation = AssistantInvocationBus()
    val wakeRuntime = WakeWordRuntime()

    private val _dataDeletionEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 4)
    val dataDeletionEvents = _dataDeletionEvents.asSharedFlow()

    fun notifyDataDeleted() {
        _dataDeletionEvents.tryEmit(Unit)
    }

    val settingsRepository = PrivacySettingsRepository(appContext, storageRoot)
    val chatRepository = ChatRepository(appContext, storageRoot)
    val activityRepository = ActivityRepository(appContext, storageRoot)
    val reminderRepository = ReminderRepository(appContext, storageRoot)
    val reminderScheduler = ReminderScheduler(appContext)

    private val attachmentStore = EncryptedAttachmentStore(appContext, root = storageRoot)
    val attachmentManager = AttachmentManager(appContext, attachmentStore)

    val consentManager = ConsentManager(appContext, settingsRepository)
    private val nano = GeminiNanoEngine(appContext)
    val aicoreDetected: Boolean = nano.aicoreDetected
    private val local = ExtractiveOnDeviceEngine()
    val networkMonitor = NetworkMonitor(appContext)

    private val router = InferenceRouter(
        settingsProvider = { settingsRepository.settings.value },
        onDeviceGenerativeAvailable = { nano.isAvailable() },
        networkOnline = { networkOnlineOverride?.invoke() ?: networkMonitor.isOnline() }
    )
    val orchestrator = AssistantOrchestrator(
        settings = settingsRepository,
        router = router,
        nano = nano,
        local = local,
        cloud = CloudGateway(),
        screen = ScreenContextProvider,
        attachmentLoader = { id -> attachmentManager.prepareCloudImage(id) }
    )

    val dataLifecycle = DataLifecycleManager(
        chats = chatRepository,
        activity = activityRepository,
        settings = settingsRepository,
        attachments = attachmentStore,
        resetConsent = consentManager::reset,
        cancelReminders = reminderScheduler::cancelAll,
        clearReminders = reminderRepository::clear,
        cancelWakeWord = {
            WakeWordService.stop(appContext)
            wakeRuntime.reset()
        }
    )

    init {
        ReminderNotifier.ensureChannel(appContext)
        appScope.launch {
            // Startup is read-only: load settings, consent and reminders, but do
            // not rewrite archives. Retention runs from the UI (and its worker),
            // so an instrumentation-only process cannot mutate user data.
            settingsRepository.load()
            consentManager.initialize()
            activityRepository.load()
            reminderRepository.load()
            // Restore the opt-in wake listener if it was on and consent still
            // holds. If Android blocks a background start, MainActivity retries
            // when the user next opens Lucent.
            if (settingsRepository.settings.value.wakeWordEnabled &&
                consentManager.canUse(Capability.MICROPHONE)
            ) {
                WakeWordService.start(appContext)
            }
        }
    }
}
