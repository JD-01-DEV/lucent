package com.lucent.assistant.core.data

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.lucent.assistant.TestStorage
import com.lucent.assistant.core.crypto.EncryptedAttachmentStore
import com.lucent.assistant.core.model.ActivityEntry
import com.lucent.assistant.core.model.ActivityEventType
import com.lucent.assistant.core.model.ChatArchive
import com.lucent.assistant.core.model.ChatThread
import com.lucent.assistant.core.model.PrivacySettings
import com.lucent.assistant.core.model.Secret
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.time.Instant
import java.time.ZoneOffset
import java.util.concurrent.atomic.AtomicBoolean

@RunWith(AndroidJUnit4::class)
class DataLifecycleInstrumentedTest {

    private lateinit var context: Context
    private lateinit var storage: TestStorage
    private lateinit var chats: ChatRepository
    private lateinit var activity: ActivityRepository
    private lateinit var settings: PrivacySettingsRepository
    private lateinit var attachments: EncryptedAttachmentStore

    @Before
    fun setUp() = runBlocking {
        context = InstrumentationRegistry.getInstrumentation().targetContext
        storage = TestStorage(context)
        chats = ChatRepository(context, storage.root)
        activity = ActivityRepository(context, storage.root)
        settings = PrivacySettingsRepository(context, storage.root)
        attachments = EncryptedAttachmentStore(context, storage.alias("attachments"), storage.root)
        settings.load()
    }

    @After
    fun tearDown() {
        storage.cleanup()
    }

    @Test
    fun deleteAllDataRemovesArchivesAttachmentsAndSettings() = runBlocking {
        val thread = ChatThread(title = "private conversation")
        chats.mutate { ChatArchive(activeThreadId = thread.id, threads = listOf(thread)) }
        activity.add(
            ActivityEntry(type = ActivityEventType.CHAT, label = "local chat")
        )
        val attachmentId = "b".repeat(32)
        assertTrue(attachments.write(attachmentId, "private image".toByteArray()))

        val consentReset = AtomicBoolean(false)
        val remindersCancelled = AtomicBoolean(false)
        val wakeCancelled = AtomicBoolean(false)
        var remindersCleared = false
        val manager = DataLifecycleManager(
            chats = chats,
            activity = activity,
            settings = settings,
            attachments = attachments,
            resetConsent = { consentReset.set(true) },
            cancelReminders = { remindersCancelled.set(true) },
            clearReminders = { remindersCleared = true },
            cancelWakeWord = { wakeCancelled.set(true) }
        )

        manager.deleteAllData()

        assertTrue(chats.archive.value.threads.isEmpty())
        assertTrue(activity.archive.value.entries.isEmpty())
        assertNull(attachments.read(attachmentId))
        assertEquals(PrivacySettings(), settings.settings.value)
        assertTrue(consentReset.get())
        assertTrue(remindersCancelled.get())
        assertTrue(remindersCleared)
        assertTrue(wakeCancelled.get())
        assertFalse(File(storage.root, "chats.enc").exists())
        assertFalse(File(storage.root, "activity.enc").exists())
        assertFalse(File(storage.root, "privacy-settings.enc").exists())
    }

    @Test
    fun retentionRemovesOldThreadsAndEntriesOnly() = runBlocking {
        val old = Instant.now().atZone(ZoneOffset.UTC).minusMonths(4).toInstant().toEpochMilli()
        val recent = Instant.now().toEpochMilli()
        chats.mutate {
            ChatArchive(
                threads = listOf(
                    ChatThread(title = "old", updatedAt = old),
                    ChatThread(title = "recent", updatedAt = recent)
                )
            )
        }
        activity.add(ActivityEntry(type = ActivityEventType.CHAT, label = "old", createdAt = old))
        activity.add(ActivityEntry(type = ActivityEventType.CHAT, label = "recent", createdAt = recent))
        settings.update { it.copy(autoDeleteMonths = 3) }

        val manager = lifecycleManager()
        val removed = manager.applyRetentionPolicy()

        assertEquals(2, removed)
        assertEquals(listOf("recent"), chats.archive.value.threads.map { it.title })
        assertEquals(listOf("recent"), activity.archive.value.entries.map { it.label })
    }

    @Test
    fun retentionWithNothingExpiredDoesNotRewriteArchives() = runBlocking {
        chats.mutate { ChatArchive(threads = listOf(ChatThread(title = "recent"))) }
        activity.add(ActivityEntry(type = ActivityEventType.CHAT, label = "recent"))
        settings.update { it.copy(autoDeleteMonths = 3) }
        val chatsBefore = File(storage.root, "chats.enc").readBytes()
        val activityBefore = File(storage.root, "activity.enc").readBytes()

        assertEquals(0, lifecycleManager().applyRetentionPolicy())

        assertArrayEquals(chatsBefore, File(storage.root, "chats.enc").readBytes())
        assertArrayEquals(activityBefore, File(storage.root, "activity.enc").readBytes())
    }

    @Test
    fun relayTokenIsEncryptedAtRestAndSurvivesReload() = runBlocking {
        val token = "relay-token-marker-${"z".repeat(40)}"
        settings.update {
            it.copy(
                relayBaseUrl = "https://relay.example.com",
                relayAuthToken = Secret(token)
            )
        }

        val file = File(storage.root, "privacy-settings.enc")
        assertTrue(file.exists())
        assertFalse(file.readBytes().toString(Charsets.ISO_8859_1).contains(token))
        assertFalse(file.readBytes().toString(Charsets.ISO_8859_1).contains("relay.example.com"))

        val reloaded = PrivacySettingsRepository(context, storage.root)
        reloaded.load()
        assertEquals("https://relay.example.com", reloaded.settings.value.relayBaseUrl)
        assertEquals(token, reloaded.settings.value.relayAuthToken.value)
        assertFalse(reloaded.settings.value.toString().contains(token))
    }

    @Test
    fun retentionHydratesArchivesBeforePurging() = runBlocking {
        val thread = ChatThread(title = "must survive")
        chats.mutate { ChatArchive(threads = listOf(thread)) }
        activity.add(ActivityEntry(type = ActivityEventType.CHAT, label = "must survive"))
        settings.update { it.copy(autoDeleteMonths = 36) }

        // Fresh, unloaded repositories simulate startup and the daily worker. A
        // purge that skipped load() would persist empty archives and lose data.
        val unloadedChats = ChatRepository(context, storage.root)
        val unloadedActivity = ActivityRepository(context, storage.root)
        val manager = DataLifecycleManager(
            chats = unloadedChats,
            activity = unloadedActivity,
            settings = settings,
            attachments = attachments,
            resetConsent = {},
            cancelReminders = {},
            clearReminders = {}
        )

        assertEquals(0, manager.applyRetentionPolicy())

        val reloaded = ChatRepository(context, storage.root)
        reloaded.load()
        assertEquals(listOf("must survive"), reloaded.archive.value.threads.map { it.title })
    }

    private fun lifecycleManager(): DataLifecycleManager = DataLifecycleManager(
        chats = chats,
        activity = activity,
        settings = settings,
        attachments = attachments,
        resetConsent = {},
        cancelReminders = {},
        clearReminders = {}
    )
}
