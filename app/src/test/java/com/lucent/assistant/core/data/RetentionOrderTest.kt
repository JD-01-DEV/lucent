package com.lucent.assistant.core.data

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RetentionOrderTest {
    private class FakeStore(private val removed: Int) : RetentionStore {
        var loaded = false
        var purged = false

        override suspend fun load() {
            loaded = true
        }

        override suspend fun purgeOlderThan(months: Int): Int {
            assertTrue("archive must be loaded before purge", loaded)
            purged = true
            return removed
        }
    }

    @Test
    fun `loads both archives before purging`() = runBlocking {
        val chats = FakeStore(removed = 2)
        val activity = FakeStore(removed = 3)

        val removed = applyRetention(chats, activity, months = 3)

        assertEquals(5, removed)
        assertTrue(chats.loaded && activity.loaded)
        assertTrue(chats.purged && activity.purged)
    }

    @Test
    fun `manual retention still hydrates archives`() = runBlocking {
        val chats = FakeStore(removed = 0)
        val activity = FakeStore(removed = 0)

        assertEquals(0, applyRetention(chats, activity, months = 0))
        assertTrue(chats.loaded && activity.loaded)
    }
}
