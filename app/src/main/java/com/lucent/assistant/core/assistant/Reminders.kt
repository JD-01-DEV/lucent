package com.lucent.assistant.core.assistant

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.lucent.assistant.LucentApp
import com.lucent.assistant.MainActivity
import com.lucent.assistant.R
import com.lucent.assistant.core.crypto.EncryptedJsonStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import java.util.UUID
import java.util.concurrent.TimeUnit

@Serializable
data class Reminder(
    val id: String = UUID.randomUUID().toString(),
    val text: String,
    val triggerAt: Long,
    val createdAt: Long = System.currentTimeMillis(),
    val firedAt: Long? = null
)

@Serializable
data class ReminderArchive(
    val reminders: List<Reminder> = emptyList()
)

/** How long a delivered reminder is kept so Done/Snooze survive a restart. */
internal const val FIRED_REMINDER_RETENTION_MILLIS = 24 * 60 * 60 * 1000L
internal const val REMINDER_SNOOZE_MILLIS = 10 * 60 * 1000L

internal fun retainedReminders(
    reminders: List<Reminder>,
    now: Long = System.currentTimeMillis()
): List<Reminder> {
    val cutoff = now - FIRED_REMINDER_RETENTION_MILLIS
    return reminders.filter { it.firedAt == null || it.firedAt >= cutoff }
}

internal fun snoozedReminder(
    reminder: Reminder,
    now: Long = System.currentTimeMillis()
): Reminder = reminder.copy(
    triggerAt = now + REMINDER_SNOOZE_MILLIS,
    firedAt = null
)

/**
 * Reminder text can contain health, relationship, or work information, so it is
 * kept in the same AES-GCM envelope as chats. Only an opaque id is handed to
 * WorkManager; the worker reads the text from this encrypted store.
 */
class ReminderRepository(context: Context, root: java.io.File = context.filesDir) {
    private val store = EncryptedJsonStore(
        context = context,
        fileName = "reminders.enc",
        serializer = ReminderArchive.serializer(),
        root = root
    )
    private val mutex = Mutex()
    private val _reminders = MutableStateFlow<List<Reminder>>(emptyList())
    val reminders: StateFlow<List<Reminder>> = _reminders.asStateFlow()

    suspend fun load() = mutex.withLock {
        val stored = store.read() ?: ReminderArchive()
        // Delivered reminders stay briefly so a notification action can still
        // find them after a process restart. After 24 hours their text is
        // purged rather than kept forever.
        val retained = retainedReminders(stored.reminders)
        if (retained.size != stored.reminders.size) {
            store.write(ReminderArchive(retained))
        }
        _reminders.value = retained.sortedBy { it.triggerAt }
    }

    suspend fun add(reminder: Reminder) = mutex.withLock {
        val updated = (_reminders.value + reminder).sortedBy { it.triggerAt }
        store.write(ReminderArchive(updated))
        _reminders.value = updated
    }

    suspend fun remove(id: String) = mutex.withLock {
        val updated = _reminders.value.filterNot { it.id == id }
        store.write(ReminderArchive(updated))
        _reminders.value = updated
    }

    suspend fun markFired(id: String, atMillis: Long = System.currentTimeMillis()) = mutex.withLock {
        val updated = _reminders.value.map {
            // Do not overwrite a snooze that happened while the notification was
            // being posted: the snoozed trigger is later than this delivery.
            if (it.id == id && it.triggerAt <= atMillis) it.copy(firedAt = atMillis) else it
        }.sortedBy { it.triggerAt }
        store.write(ReminderArchive(updated))
        _reminders.value = updated
    }

    suspend fun snooze(id: String, triggerAt: Long) = mutex.withLock {
        val updated = _reminders.value.map {
            if (it.id == id) it.copy(triggerAt = triggerAt, firedAt = null) else it
        }.sortedBy { it.triggerAt }
        store.write(ReminderArchive(updated))
        _reminders.value = updated
    }

    suspend fun upcoming(now: Long = System.currentTimeMillis()): List<Reminder> =
        _reminders.value.filter { it.firedAt == null && it.triggerAt >= now }

    suspend fun clear() = mutex.withLock {
        store.delete()
        _reminders.value = emptyList()
    }
}

class ReminderScheduler(private val context: Context) {
    fun schedule(reminder: Reminder) {
        val delay = (reminder.triggerAt - System.currentTimeMillis()).coerceAtLeast(0L)
        val request = OneTimeWorkRequestBuilder<ReminderWorker>()
            .setInitialDelay(delay, TimeUnit.MILLISECONDS)
            .setInputData(Data.Builder().putString(ReminderWorker.KEY_ID, reminder.id).build())
            .addTag(TAG)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            workName(reminder.id),
            ExistingWorkPolicy.REPLACE,
            request
        )
    }

    fun cancel(id: String) {
        WorkManager.getInstance(context).cancelUniqueWork(workName(id))
    }

    fun cancelAll() {
        WorkManager.getInstance(context).cancelAllWorkByTag(TAG)
    }

    private fun workName(id: String) = "lucent-reminder-$id"

    private companion object {
        const val TAG = "lucent-reminder"
    }
}

/**
 * WorkManager is used instead of an exact alarm so Lucent does not need the
 * SCHEDULE_EXACT_ALARM special permission. A reminder may be a few minutes late
 * under Doze; the UI says so rather than pretending to be an alarm clock.
 */
class ReminderWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val id = inputData.getString(KEY_ID) ?: return Result.failure()
        val app = applicationContext as? LucentApp ?: return Result.failure()
        val repository = app.container.reminderRepository
        repository.load()
        val reminder = repository.reminders.value.firstOrNull { it.id == id }
            ?: return Result.success()
        if (reminder.firedAt != null) return Result.success()

        val shown = ReminderNotifier.show(applicationContext, reminder)
        if (shown) repository.markFired(reminder.id)
        return Result.success()
    }

    companion object {
        const val KEY_ID = "reminder_id"
    }
}

object ReminderNotifier {
    const val CHANNEL_ID = "lucent_reminders"
    private const val NOTIFICATION_ID_BASE = 7_200

    fun ensureChannel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Reminders",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Reminders you create with Lucent. No marketing notifications."
            setShowBadge(true)
        }
        manager.createNotificationChannel(channel)
    }

    fun show(context: Context, reminder: Reminder): Boolean {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return false
        }
        ensureChannel(context)

        val open = Intent(context, MainActivity::class.java).apply {
            action = Intent.ACTION_ASSIST
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        val pending = PendingIntent.getActivity(
            context,
            requestCode(reminder.id, 0),
            open,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        // The lock screen gets only a generic line; the reminder text is shown
        // after the device is unlocked.
        val publicVersion = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_reminder)
            .setContentTitle("Reminder")
            .setContentText("Unlock to view")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .build()

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_reminder)
            .setContentTitle("Reminder")
            .setContentText(reminder.text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(reminder.text))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(publicVersion)
            .setAutoCancel(true)
            .setContentIntent(pending)
            .addAction(
                R.drawable.ic_notification_done,
                "Done",
                actionPendingIntent(context, reminder.id, ReminderActionReceiver.ACTION_DONE, 1)
            )
            .addAction(
                R.drawable.ic_notification_snooze,
                "Snooze 10 min",
                actionPendingIntent(context, reminder.id, ReminderActionReceiver.ACTION_SNOOZE, 2)
            )
            .build()
        return runCatching {
            NotificationManagerCompat.from(context)
                .notify(notificationId(reminder.id), notification)
        }.isSuccess
    }

    fun cancel(context: Context, reminderId: String) {
        NotificationManagerCompat.from(context).cancel(notificationId(reminderId))
    }

    private fun actionPendingIntent(
        context: Context,
        reminderId: String,
        action: String,
        slot: Int
    ): PendingIntent {
        val intent = Intent(context, ReminderActionReceiver::class.java).apply {
            this.action = action
            putExtra(ReminderActionReceiver.EXTRA_REMINDER_ID, reminderId)
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode(reminderId, slot),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun notificationId(reminderId: String): Int =
        NOTIFICATION_ID_BASE + (reminderId.hashCode() and 0x0FFF)

    private fun requestCode(reminderId: String, slot: Int): Int =
        (reminderId.hashCode() * 31 + slot) and 0x7FFFFFFF
}

/**
 * Handles notification actions without opening the app. Work is done through
 * the application scope because the reminder store and WorkManager are async.
 */
class ReminderActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getStringExtra(EXTRA_REMINDER_ID) ?: return
        val app = context.applicationContext as? LucentApp ?: return
        val pending = goAsync()
        app.container.appScope.launch {
            try {
                val repository = app.container.reminderRepository
                // The process may have been started by this broadcast, so the
                // in-memory list can still be empty. Never mutate it before the
                // encrypted archive has been hydrated.
                repository.load()
                when (intent.action) {
                    ACTION_DONE -> {
                        app.container.reminderScheduler.cancel(id)
                        repository.remove(id)
                        ReminderNotifier.cancel(context, id)
                    }

                    ACTION_SNOOZE -> {
                        val reminder = repository.reminders.value.firstOrNull { it.id == id }
                        if (reminder != null) {
                            val snoozed = snoozedReminder(reminder)
                            repository.snooze(id, snoozed.triggerAt)
                            app.container.reminderScheduler.cancel(id)
                            app.container.reminderScheduler.schedule(snoozed)
                            ReminderNotifier.cancel(context, id)
                        }
                    }
                }
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_DONE = "com.lucent.assistant.action.REMINDER_DONE"
        const val ACTION_SNOOZE = "com.lucent.assistant.action.REMINDER_SNOOZE"
        const val EXTRA_REMINDER_ID = "com.lucent.assistant.extra.REMINDER_ID"
    }
}
