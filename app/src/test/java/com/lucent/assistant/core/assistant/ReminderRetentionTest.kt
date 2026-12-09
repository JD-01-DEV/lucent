package com.lucent.assistant.core.assistant

import org.junit.Assert.assertEquals
import org.junit.Test

class ReminderRetentionTest {

    private val now = 1_800_000_000_000L

    private fun reminder(
        id: String,
        firedAt: Long? = null,
        triggerAt: Long = now
    ) = Reminder(
        id = id,
        text = "test",
        triggerAt = triggerAt,
        createdAt = now - 1_000,
        firedAt = firedAt
    )

    @Test
    fun activeRemindersAreAlwaysKept() {
        val active = reminder("active")
        assertEquals(listOf(active), retainedReminders(listOf(active), now))
    }

    @Test
    fun firedRemindersAreKeptForTwentyFourHours() {
        val recent = reminder("recent", firedAt = now - 60_000)
        val boundary = reminder("boundary", firedAt = now - FIRED_REMINDER_RETENTION_MILLIS)
        assertEquals(
            listOf(recent, boundary),
            retainedReminders(listOf(recent, boundary), now)
        )
    }

    @Test
    fun olderFiredRemindersArePurged() {
        val expired = reminder("expired", firedAt = now - FIRED_REMINDER_RETENTION_MILLIS - 1)
        val active = reminder("active")
        assertEquals(listOf(active), retainedReminders(listOf(expired, active), now))
    }

    @Test
    fun snoozeResetsFiredStateAndMovesTenMinutesAhead() {
        val reminder = reminder("snoozed", firedAt = now - 60_000, triggerAt = now - 60_000)
        val snoozed = snoozedReminder(reminder, now)
        assertEquals(null, snoozed.firedAt)
        assertEquals(now + REMINDER_SNOOZE_MILLIS, snoozed.triggerAt)
        assertEquals(reminder.id, snoozed.id)
        assertEquals(reminder.text, snoozed.text)
    }
}
