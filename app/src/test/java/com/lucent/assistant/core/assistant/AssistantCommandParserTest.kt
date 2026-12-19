package com.lucent.assistant.core.assistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class AssistantCommandParserTest {

    private val now = ZonedDateTime.of(2026, 12, 7, 10, 0, 0, 0, ZoneId.of("UTC"))

    private fun parse(input: String) = parseAssistantCommand(input, now)

    @Test
    fun opensAnApp() {
        assertEquals(AssistantAction.OpenApp("YouTube"), parse("open YouTube"))
    }

    @Test
    fun opensCameraAndSettings() {
        assertEquals(AssistantAction.OpenCamera, parse("open the camera"))
        assertEquals(AssistantAction.OpenSettings(SettingsSection.WIFI), parse("open wifi settings"))
        assertEquals(AssistantAction.OpenSettings(SettingsSection.BLUETOOTH), parse("open bluetooth settings"))
        assertEquals(AssistantAction.OpenSettings(SettingsSection.ROOT), parse("open settings"))
    }

    @Test
    fun createsReminderWithRelativeTime() {
        val action = parse("remind me to drink water in 20 minutes") as AssistantAction.SetReminder
        assertEquals("drink water", action.text)
        assertEquals(now.plusMinutes(20).toInstant().toEpochMilli(), action.triggerAt)
    }

    @Test
    fun createsReminderWithCompoundRelativeTime() {
        val action = parse("remind me to stretch in 1 hour 30 minutes") as AssistantAction.SetReminder
        assertEquals("stretch", action.text)
        assertEquals(now.plusMinutes(90).toInstant().toEpochMilli(), action.triggerAt)
    }

    @Test
    fun keepsTextBeforeTheTimeWhenItContainsIn() {
        val action = parse("remind me to meet in the office in 20 minutes") as AssistantAction.SetReminder
        assertEquals("meet in the office", action.text)
        assertEquals(now.plusMinutes(20).toInstant().toEpochMilli(), action.triggerAt)
    }

    @Test
    fun createsReminderWithWordAndCompoundDuration() {
        val action = parse("remind me to stretch in a minute 30 seconds") as AssistantAction.SetReminder
        assertEquals("stretch", action.text)
        assertEquals(now.plusSeconds(90).toInstant().toEpochMilli(), action.triggerAt)
    }

    @Test
    fun createsReminderWithTomorrowAndClockTime() {
        val action = parse("remind me to call mom tomorrow at 9") as AssistantAction.SetReminder
        assertEquals("call mom", action.text)
        val expected = ZonedDateTime.of(2026, 12, 8, 9, 0, 0, 0, ZoneId.of("UTC"))
            .toInstant()
            .toEpochMilli()
        assertEquals(expected, action.triggerAt)
    }

    @Test
    fun createsReminderAtNoonAndTonight() {
        val noon = parse("remind me to take medicine at noon") as AssistantAction.SetReminder
        assertEquals("take medicine", noon.text)
        assertEquals(
            ZonedDateTime.of(2026, 12, 7, 12, 0, 0, 0, ZoneId.of("UTC")).toInstant().toEpochMilli(),
            noon.triggerAt
        )

        val tonight = parse("remind me to call mom tonight") as AssistantAction.SetReminder
        assertEquals("call mom", tonight.text)
        assertEquals(
            ZonedDateTime.of(2026, 12, 7, 20, 0, 0, 0, ZoneId.of("UTC")).toInstant().toEpochMilli(),
            tonight.triggerAt
        )
    }

    @Test
    fun asksForReminderTimeWhenMissing() {
        assertEquals(
            AssistantAction.ReminderNeedsTime("stretch"),
            parse("remind me to stretch")
        )
    }

    @Test
    fun treatsRememberPhrasingsAsLocalReminders() {
        val remember = parse("remember to call mom tomorrow at 9") as AssistantAction.SetReminder
        assertEquals("call mom", remember.text)

        val forget = parse("don't forget to take out the bins in 30 minutes") as AssistantAction.SetReminder
        assertEquals("take out the bins", forget.text)
        assertEquals(now.plusMinutes(30).toInstant().toEpochMilli(), forget.triggerAt)

        assertEquals(
            AssistantAction.ReminderNeedsTime("water the plants"),
            parse("remember to water the plants")
        )
        // These must never become a cloud prompt just because they did not parse
        // into a time.
        assertTrue(parse("don't forget to renew the passport") is AssistantAction.ReminderNeedsTime)
    }

    @Test
    fun setsAlarm() {
        assertEquals(AssistantAction.SetAlarm(7, 30, null), parse("set an alarm for 7:30 am"))
        assertEquals(AssistantAction.AlarmNeedsTime, parse("set an alarm"))
    }

    @Test
    fun setsTimer() {
        assertEquals(AssistantAction.SetTimer(600, null), parse("set a timer for 10 minutes"))
        assertEquals(AssistantAction.SetTimer(5400, null), parse("set a timer for 1 hour 30 minutes"))
        assertEquals(AssistantAction.TimerNeedsTime, parse("set a timer"))
    }

    @Test
    fun answersSimpleDeviceQuestions() {
        assertEquals(AssistantAction.TellTime, parse("what time is it"))
        assertEquals(AssistantAction.TellDate, parse("what's the date"))
        assertEquals(AssistantAction.BatteryStatus, parse("battery"))
        assertEquals(AssistantAction.ShowReminders, parse("show my reminders"))
    }

    @Test
    fun parsesFlashlightAndSystemControls() {
        assertEquals(AssistantAction.SetFlashlight(true), parse("turn on the flashlight"))
        assertEquals(AssistantAction.SetFlashlight(false), parse("turn the torch off"))
        assertEquals(AssistantAction.SetFlashlight(true), parse("flashlight on"))
        assertEquals(AssistantAction.SetFlashlight(false), parse("flashlight off"))
        assertEquals(AssistantAction.SetFlashlight(true), parse("turn on flashlight"))
        assertEquals(
            AssistantAction.SetSystemControl(SystemControl.WIFI, true),
            parse("turn on Wi-Fi")
        )
        assertEquals(
            AssistantAction.SetSystemControl(SystemControl.WIFI, false),
            parse("disable wifi")
        )
        assertEquals(
            AssistantAction.SetSystemControl(SystemControl.BLUETOOTH, true),
            parse("switch bluetooth on")
        )
        assertEquals(
            AssistantAction.SetSystemControl(SystemControl.BLUETOOTH, false),
            parse("turn off the bluetooth")
        )
        assertEquals(
            AssistantAction.SetSystemControl(SystemControl.HOTSPOT, true),
            parse("turn on the hotspot")
        )
        assertEquals(
            AssistantAction.SetSystemControl(SystemControl.LOCATION, false),
            parse("turn location off")
        )
        assertEquals(
            AssistantAction.SetSystemControl(SystemControl.AIRPLANE_MODE, true),
            parse("enable airplane mode")
        )
        assertEquals(
            AssistantAction.SetSystemControl(SystemControl.MOBILE_DATA, false),
            parse("disable mobile data")
        )
        assertEquals(
            AssistantAction.SetSystemControl(SystemControl.HOTSPOT, true),
            parse("hotspot on")
        )
        assertTrue(parse("turn on the lights") is AssistantAction.AskAssistant)
        assertTrue(parse("turn off notifications") is AssistantAction.AskAssistant)
    }

    @Test
    fun systemControlGuidanceNeverClaimsAutomaticToggle() {
        SystemControl.entries.forEach { control ->
            listOf(true, false).forEach { on ->
                val guidance = systemControlGuidance(control, on)
                val direction = if (on) "on" else "off"
                assertTrue(guidance, guidance.contains(direction))
                assertTrue(guidance, guidance.contains("Nothing was changed automatically"))
            }
        }
    }

    @Test
    fun opensSearchNavigationAndDialer() {
        assertEquals(AssistantAction.WebSearch("kotlin coroutines"), parse("search for kotlin coroutines"))
        assertEquals(AssistantAction.Navigate("central park"), parse("navigate to central park"))
        assertEquals(AssistantAction.Dial("5551234"), parse("call 5551234"))
    }

    @Test
    fun fallsThroughToTheAssistant() {
        assertEquals(AssistantAction.AskAssistant("tell me a joke"), parse("tell me a joke"))
        assertEquals(AssistantAction.AskAssistant("what can you do"), parse("what can you do?"))
    }

    @Test
    fun stripsWakePrefixAndPunctuation() {
        assertEquals(AssistantAction.TellTime, parse("Hey Lucent, what time is it?"))
        assertEquals(AssistantAction.OpenApp("YouTube"), parse("Okay Lucent: open YouTube."))
    }

    @Test
    fun parsesDurations() {
        assertEquals(600, parseDurationSeconds("10 minutes"))
        assertEquals(5400, parseDurationSeconds("1 hour 30 minutes"))
        assertEquals(90, parseDurationSeconds("a minute 30 seconds"))
        assertTrue(parseDurationSeconds("later") == null)
    }
}
