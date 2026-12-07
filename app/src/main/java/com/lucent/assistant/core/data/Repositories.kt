package com.lucent.assistant.core.data

import android.content.Context
import com.lucent.assistant.core.crypto.EncryptedJsonStore
import com.lucent.assistant.core.model.ActivityArchive
import com.lucent.assistant.core.model.ActivityEntry
import com.lucent.assistant.core.model.ChatArchive
import com.lucent.assistant.core.model.PrivacySettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import java.time.Instant
import java.time.ZoneOffset

/**
 * Calendar-month cutoff in UTC. [Instant] itself only supports fixed-duration
 * units, so months must be applied through a zoned date-time.
 */
internal fun retentionCutoffMillis(months: Int, now: Instant = Instant.now()): Long {
    require(months > 0) { "months must be positive" }
    return now.atZone(ZoneOffset.UTC)
        .minusMonths(months.toLong())
        .toInstant()
        .toEpochMilli()
}

class PrivacySettingsRepository(context: Context) {
    private val store = EncryptedJsonStore(
        context = context.applicationContext,
        fileName = "privacy-settings.enc",
        serializer = PrivacySettings.serializer()
    )

    private val _settings = MutableStateFlow(PrivacySettings())
    val settings: StateFlow<PrivacySettings> = _settings.asStateFlow()

    private val _loaded = MutableStateFlow(false)
    val loaded: StateFlow<Boolean> = _loaded.asStateFlow()

    suspend fun load() {
        val stored = store.read()
        if (stored != null) _settings.value = stored
        _loaded.value = true
    }

    suspend fun awaitLoaded(): PrivacySettings {
        loaded.first { it }
        return settings.value
    }

    suspend fun update(transform: (PrivacySettings) -> PrivacySettings): PrivacySettings {
        val next = transform(_settings.value)
        _settings.value = next
        store.write(next)
        return next
    }

    /** Removes the encrypted settings file and restores first-run defaults. */
    suspend fun wipe() {
        store.delete()
        _settings.value = PrivacySettings()
        _loaded.value = true
    }

    suspend fun resetForTests() = wipe()
}

internal interface RetentionStore {
    suspend fun load()
    suspend fun purgeOlderThan(months: Int): Int
}

class ChatRepository(context: Context) : RetentionStore {
    private val store = EncryptedJsonStore(
        context = context.applicationContext,
        fileName = "chats.enc",
        serializer = ChatArchive.serializer()
    )

    private val _archive = MutableStateFlow(ChatArchive())
    val archive: StateFlow<ChatArchive> = _archive.asStateFlow()

    override suspend fun load() {
        _archive.value = store.read() ?: ChatArchive()
    }

    suspend fun mutate(transform: (ChatArchive) -> ChatArchive) {
        val next = transform(_archive.value)
        _archive.value = next
        store.write(next)
    }

    suspend fun deleteAll() {
        _archive.value = ChatArchive()
        store.delete()
    }

    override suspend fun purgeOlderThan(months: Int): Int {
        if (months <= 0) return 0
        val cutoff = retentionCutoffMillis(months)
        var removed = 0
        mutate { archive ->
            val kept = archive.threads.filter { it.updatedAt >= cutoff }
            val removedIds = archive.threads.map { it.id }.toSet() - kept.map { it.id }.toSet()
            removed = removedIds.size
            archive.copy(
                threads = kept,
                activeThreadId = archive.activeThreadId?.takeIf { it in kept.map { thread -> thread.id } }
            )
        }
        return removed
    }
}

class ActivityRepository(context: Context) : RetentionStore {
    private val store = EncryptedJsonStore(
        context = context.applicationContext,
        fileName = "activity.enc",
        serializer = ActivityArchive.serializer()
    )

    private val _archive = MutableStateFlow(ActivityArchive())
    val archive: StateFlow<ActivityArchive> = _archive.asStateFlow()

    override suspend fun load() {
        _archive.value = store.read() ?: ActivityArchive()
    }

    suspend fun add(entry: ActivityEntry) {
        mutate { current ->
            val entries = (listOf(entry) + current.entries).take(MAX_ENTRIES)
            ActivityArchive(entries)
        }
    }

    suspend fun mutate(transform: (ActivityArchive) -> ActivityArchive) {
        val next = transform(_archive.value)
        _archive.value = next
        store.write(next)
    }

    suspend fun clear() {
        _archive.value = ActivityArchive()
        store.delete()
    }

    override suspend fun purgeOlderThan(months: Int): Int {
        if (months <= 0) return 0
        val cutoff = retentionCutoffMillis(months)
        var removed = 0
        mutate { current ->
            val kept = current.entries.filter { it.createdAt >= cutoff }
            removed = current.entries.size - kept.size
            ActivityArchive(kept)
        }
        return removed
    }

    private companion object {
        const val MAX_ENTRIES = 500
    }
}

class DataLifecycleManager(
    private val chats: ChatRepository,
    private val activity: ActivityRepository,
    private val settings: PrivacySettingsRepository,
    private val attachments: com.lucent.assistant.core.crypto.EncryptedAttachmentStore,
    /** Clears the in-memory consent ledger after the settings file is wiped. */
    private val resetConsent: () -> Unit,
    /** Cancels scheduled reminder work before its encrypted store is removed. */
    private val cancelReminders: () -> Unit,
    private val clearReminders: suspend () -> Unit
) {
    suspend fun applyRetentionPolicy(): Int {
        val current = settings.awaitLoaded()
        return applyRetention(chats, activity, current.autoDeleteMonths)
    }

    suspend fun deleteAllData() {
        // "All local data" includes the consent ledger and relay configuration,
        // not just conversation content. Wiping settings returns the app to
        // first-run onboarding on the next frame.
        cancelReminders()
        chats.deleteAll()
        activity.clear()
        attachments.deleteAll()
        clearReminders()
        settings.wipe()
        resetConsent()
    }

    suspend fun deleteChats() {
        chats.deleteAll()
        attachments.deleteAll()
    }

    suspend fun deleteActivity() {
        activity.clear()
    }
}

/**
 * Retention can run before any UI exists (app startup and the daily worker).
 * Always hydrate both archives before purging: rewriting an unloaded
 * repository would persist an empty archive and destroy history.
 */
internal suspend fun applyRetention(
    chats: RetentionStore,
    activity: RetentionStore,
    months: Int
): Int {
    chats.load()
    activity.load()
    return chats.purgeOlderThan(months) + activity.purgeOlderThan(months)
}
