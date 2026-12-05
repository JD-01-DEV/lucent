package com.lucent.assistant.core.data

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant

class RetentionCutoffTest {
    @Test
    fun `three months subtracts calendar months in UTC`() {
        val now = Instant.parse("2026-12-05T10:00:00Z")
        assertEquals(
            Instant.parse("2026-09-05T10:00:00Z").toEpochMilli(),
            retentionCutoffMillis(3, now)
        )
    }

    @Test
    fun `month-end dates clamp to the last valid day`() {
        val now = Instant.parse("2026-05-31T23:30:00Z")
        assertEquals(
            Instant.parse("2026-02-28T23:30:00Z").toEpochMilli(),
            retentionCutoffMillis(3, now)
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun `zero months is rejected`() {
        retentionCutoffMillis(0)
    }
}
