package com.lucent.assistant.core.assistant

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/**
 * Deterministic on-device parser for assistant commands. It intentionally covers
 * a small, auditable set of actions instead of sending commands to a cloud model.
 * Anything it does not recognize falls through to the normal privacy router.
 */
sealed interface AssistantAction {
    data class OpenApp(val query: String) : AssistantAction
    data class OpenSettings(val section: SettingsSection) : AssistantAction
    data object OpenCamera : AssistantAction
    data class SetReminder(val text: String, val triggerAt: Long) : AssistantAction
    data class ReminderNeedsTime(val text: String) : AssistantAction
    data class SetAlarm(val hour: Int, val minute: Int, val label: String?) : AssistantAction
    data object AlarmNeedsTime : AssistantAction
    data class SetTimer(val seconds: Int, val label: String?) : AssistantAction
    data object TimerNeedsTime : AssistantAction
    data class WebSearch(val query: String) : AssistantAction
    data class Navigate(val query: String) : AssistantAction
    data class Dial(val query: String) : AssistantAction
    /** Toggle the camera torch directly through Android's CameraManager. */
    data class SetFlashlight(val on: Boolean) : AssistantAction
    /**
     * Wi-Fi, Bluetooth, hotspot, location, mobile data and airplane mode cannot
     * be toggled directly by third-party apps on modern Android. Lucent asks for
     * confirmation, opens the relevant system panel/settings and says plainly
     * that the person must flip the switch themselves.
     */
    data class SetSystemControl(val control: SystemControl, val on: Boolean) : AssistantAction
    data object TellTime : AssistantAction
    data object TellDate : AssistantAction
    data object BatteryStatus : AssistantAction
    data object ShowReminders : AssistantAction
    data class AskAssistant(val query: String) : AssistantAction
}

enum class SystemControl(val label: String, val switchNoun: String) {
    WIFI("Wi-Fi", "Wi-Fi"),
    BLUETOOTH("Bluetooth", "Bluetooth"),
    HOTSPOT("Hotspot", "hotspot"),
    LOCATION("Location", "location"),
    MOBILE_DATA("Mobile data", "mobile data"),
    AIRPLANE_MODE("Airplane mode", "airplane mode")
}

enum class SettingsSection {
    ROOT,
    WIFI,
    BLUETOOTH,
    DISPLAY,
    SOUND,
    BATTERY,
    APPS,
    LOCATION,
    PRIVACY,
    NOTIFICATIONS,
    ACCESSIBILITY,
    DATE_TIME,
    LANGUAGE,
    AIRPLANE,
    ASSISTANT
}

data class ParsedTime(
    val atMillis: Long,
    val ranges: List<IntRange>
)

private val WAKE_PREFIX = Regex("""^(?:hey|ok|okay)\s+lucent[\s,!.:-]*""", RegexOption.IGNORE_CASE)
private val RELATIVE_IN = Regex("""\bin\s+""", RegexOption.IGNORE_CASE)
private val RELATIVE_TIME = Regex(
    """\bin\s+(\d+)\s*(second|sec|minute|min|hour|hr|day|week)s?\b""",
    RegexOption.IGNORE_CASE
)
private val RELATIVE_WORD_TIME = Regex(
    """\bin\s+(?:a|an|one)\s+(second|minute|hour|day|week)\b""",
    RegexOption.IGNORE_CASE
)
private val CLOCK_WITH_AT = Regex(
    """\bat\s+(\d{1,2})(?::(\d{2}))?\s*(am|pm)?\b""",
    RegexOption.IGNORE_CASE
)
private val CLOCK_WITH_COLON = Regex(
    """\b(\d{1,2}):(\d{2})\s*(am|pm)?\b""",
    RegexOption.IGNORE_CASE
)
private val CLOCK_WITH_MERIDIEM = Regex(
    """\b(\d{1,2})\s*(am|pm)\b""",
    RegexOption.IGNORE_CASE
)
private val NOON_OR_MIDNIGHT = Regex(
    """\b(?:at\s+)?(noon|midnight)\b""",
    RegexOption.IGNORE_CASE
)
private val DATE_WORD = Regex("""\b(today|tomorrow|tonight)\b""", RegexOption.IGNORE_CASE)
private val DURATION_PART = Regex(
    """(\d+)\s*(second|sec|minute|min|hour|hr|day|week)s?""",
    RegexOption.IGNORE_CASE
)
private val DURATION_WORD = Regex(
    """(?:a|an|one)\s+(second|minute|hour|day|week)""",
    RegexOption.IGNORE_CASE
)

private val REMINDER = Regex(
    """^(?:please\s+)?(?:remind\s+me(?:\s+(?:to|about))?|set\s+(?:a\s+)?reminder(?:\s+(?:to|for|about))?|remember\s+to|don'?t\s+forget\s+to)\s*(.*)$""",
    RegexOption.IGNORE_CASE
)
private val ALARM = Regex(
    """^(?:please\s+)?(?:set\s+(?:an\s+)?alarm(?:\s+(?:for|at))?|wake\s+me\s+up(?:\s+at)?)\s*(.*)$""",
    RegexOption.IGNORE_CASE
)
private val TIMER = Regex(
    """^(?:please\s+)?(?:set\s+(?:a\s+)?timer(?:\s+for)?|start\s+(?:a\s+)?timer(?:\s+for)?)\s*(.*)$""",
    RegexOption.IGNORE_CASE
)
private val OPEN = Regex("""^(?:open|launch|start)\s+(.+)$""", RegexOption.IGNORE_CASE)
private val SEARCH = Regex(
    """^(?:search(?:\s+the\s+web)?(?:\s+for)?|google|look\s+up|find)\s+(.+)$""",
    RegexOption.IGNORE_CASE
)
private val NAVIGATE = Regex(
    """^(?:navigate\s+to|directions\s+to|take\s+me\s+to|route\s+to)\s+(.+)$""",
    RegexOption.IGNORE_CASE
)
private val DIAL = Regex("""^(?:call|dial)\s+(.+)$""", RegexOption.IGNORE_CASE)
private val POWER_DIRECTION_FIRST = Regex(
    """^(?:turn|switch|put)\s+(on|off)\s+(?:the\s+|my\s+)?(.+)$""",
    RegexOption.IGNORE_CASE
)
private val POWER_DIRECTION_LAST = Regex(
    """^(?:turn|switch|put)\s+(?:the\s+|my\s+)?(.+?)\s+(on|off)$""",
    RegexOption.IGNORE_CASE
)
private val POWER_ENABLE = Regex(
    """^(enable|disable|activate|deactivate)\s+(?:the\s+|my\s+)?(.+)$""",
    RegexOption.IGNORE_CASE
)
private val POWER_BARE = Regex(
    """^(wi-?fi|bluetooth|hotspot|mobile hotspot|personal hotspot|location|gps|airplane mode|mobile data|flashlight|torch)(?:\s+(on|off))?$""",
    RegexOption.IGNORE_CASE
)
private val REMOVE_CONNECTOR = Regex("""^(?:at|by|in|on|to|that|and)\s+""", RegexOption.IGNORE_CASE)
private val TRAILING_CONNECTOR = Regex("""\s+(?:at|by|in|on|to)$""", RegexOption.IGNORE_CASE)
private val WHITESPACE = Regex("""\s+""")

fun parseAssistantCommand(
    input: String,
    now: ZonedDateTime = ZonedDateTime.now()
): AssistantAction {
    val raw = input.trim()
    if (raw.isBlank()) return AssistantAction.AskAssistant(raw)
    val command = raw
        .replaceFirst(WAKE_PREFIX, "")
        .trim()
        .trim(',', '.', '!', '?', ':', ';')

    val lower = command.lowercase(Locale.US)

    if (lower.matches(Regex("""(?:what(?:'s| is)? the time|what time is it|current time|tell me the time)"""))) {
        return AssistantAction.TellTime
    }
    if (lower.matches(Regex("""(?:what(?:'s| is)? the date|what day is it|today'?s date|tell me the date)"""))) {
        return AssistantAction.TellDate
    }
    if (lower.matches(Regex("""(?:battery|battery level|battery status|how much battery|how is the battery)"""))) {
        return AssistantAction.BatteryStatus
    }
    if (lower.matches(Regex("""(?:show|list|what are)?\s*my reminders|reminders"""))) {
        return AssistantAction.ShowReminders
    }

    parseDevicePower(command)?.let { return it }

    REMINDER.matchEntire(command)?.let { match ->
        val body = match.groupValues[1].trim()
        if (body.isBlank()) return AssistantAction.ReminderNeedsTime("")
        val parsed = parseTimeExpression(body, now)
        val text = cleanReminderText(body, parsed?.ranges)
        return if (parsed == null) {
            AssistantAction.ReminderNeedsTime(text.ifBlank { body })
        } else {
            AssistantAction.SetReminder(text.ifBlank { "Reminder" }, parsed.atMillis)
        }
    }

    ALARM.matchEntire(command)?.let { match ->
        val body = match.groupValues[1].trim()
        val parsed = parseTimeExpression(body, now) ?: return AssistantAction.AlarmNeedsTime
        val at = Instant.ofEpochMilli(parsed.atMillis).atZone(now.zone)
        return AssistantAction.SetAlarm(at.hour, at.minute, null)
    }

    TIMER.matchEntire(command)?.let { match ->
        val body = match.groupValues[1].trim()
        val seconds = parseDurationSeconds(body) ?: return AssistantAction.TimerNeedsTime
        return AssistantAction.SetTimer(seconds, null)
    }

    OPEN.matchEntire(command)?.let { match ->
        val query = cleanAppQuery(match.groupValues[1])
        if (query.isBlank()) return AssistantAction.AskAssistant(command)
        settingsSectionFor(query)?.let { return AssistantAction.OpenSettings(it) }
        return when (query.lowercase(Locale.US)) {
            "camera" -> AssistantAction.OpenCamera
            "reminders", "my reminders" -> AssistantAction.ShowReminders
            else -> AssistantAction.OpenApp(query)
        }
    }

    SEARCH.matchEntire(command)?.let { match ->
        val query = match.groupValues[1].trim()
        if (query.isNotBlank()) return AssistantAction.WebSearch(query)
    }

    NAVIGATE.matchEntire(command)?.let { match ->
        val query = match.groupValues[1].trim()
        if (query.isNotBlank()) return AssistantAction.Navigate(query)
    }

    DIAL.matchEntire(command)?.let { match ->
        val query = match.groupValues[1].trim()
        if (query.isNotBlank()) return AssistantAction.Dial(query)
    }

    return AssistantAction.AskAssistant(command)
}

private fun parseDevicePower(input: String): AssistantAction? {
    val lower = input.lowercase(Locale.US)
        .removePrefix("please ")
        .removeSuffix(" please")
        .trim()
    val target: String
    val on: Boolean
    when {
        POWER_DIRECTION_FIRST.matchEntire(lower) != null -> {
            val match = POWER_DIRECTION_FIRST.matchEntire(lower)!!
            on = match.groupValues[1].equals("on", ignoreCase = true)
            target = match.groupValues[2]
        }

        POWER_DIRECTION_LAST.matchEntire(lower) != null -> {
            val match = POWER_DIRECTION_LAST.matchEntire(lower)!!
            target = match.groupValues[1]
            on = match.groupValues[2].equals("on", ignoreCase = true)
        }

        POWER_ENABLE.matchEntire(lower) != null -> {
            val match = POWER_ENABLE.matchEntire(lower)!!
            on = match.groupValues[1].lowercase(Locale.US) in setOf("enable", "activate")
            target = match.groupValues[2]
        }

        POWER_BARE.matchEntire(lower) != null -> {
            val match = POWER_BARE.matchEntire(lower)!!
            target = match.groupValues[1]
            val direction = match.groupValues[2]
            on = when {
                direction.equals("on", ignoreCase = true) -> true
                direction.equals("off", ignoreCase = true) -> false
                else -> true
            }
        }

        else -> return null
    }

    return when (val noun = target.trim().lowercase(Locale.US)) {
        "flashlight", "torch" -> AssistantAction.SetFlashlight(on)
        "wifi", "wi-fi", "wi fi", "wireless" -> AssistantAction.SetSystemControl(SystemControl.WIFI, on)
        "bluetooth" -> AssistantAction.SetSystemControl(SystemControl.BLUETOOTH, on)
        "hotspot", "mobile hotspot", "personal hotspot", "tethering" ->
            AssistantAction.SetSystemControl(SystemControl.HOTSPOT, on)
        "location", "gps", "location services" ->
            AssistantAction.SetSystemControl(SystemControl.LOCATION, on)
        "mobile data", "cellular data", "data" ->
            AssistantAction.SetSystemControl(SystemControl.MOBILE_DATA, on)
        "airplane mode", "aeroplane mode", "flight mode" ->
            AssistantAction.SetSystemControl(SystemControl.AIRPLANE_MODE, on)
        else -> null
    }
}

/**
 * Plain-language note shown before and after a system control opens the
 * relevant Android surface. Wi-Fi and mobile data use system panels; the rest
 * open Settings. None of them claims the app flipped the switch itself.
 */
fun systemControlGuidance(control: SystemControl, on: Boolean): String {
    val direction = if (on) "on" else "off"
    return when (control) {
        SystemControl.WIFI ->
            "Android does not let apps toggle Wi-Fi directly. Lucent opens the Wi-Fi panel; tap the switch to turn Wi-Fi $direction. Nothing was changed automatically."
        SystemControl.MOBILE_DATA ->
            "Android does not let apps toggle mobile data directly. Lucent opens the Internet panel; tap the switch to turn mobile data $direction. Nothing was changed automatically."
        SystemControl.BLUETOOTH ->
            "Android does not let apps toggle Bluetooth directly on this version. Lucent opens Bluetooth settings; tap the switch to turn Bluetooth $direction. Nothing was changed automatically."
        SystemControl.HOTSPOT ->
            "Android does not let apps toggle the hotspot directly. Lucent opens wireless settings; turn the hotspot $direction there. Nothing was changed automatically."
        SystemControl.LOCATION ->
            "Android does not let apps toggle location directly. Lucent opens location settings; tap the switch to turn location $direction. Nothing was changed automatically."
        SystemControl.AIRPLANE_MODE ->
            "Android does not let apps toggle airplane mode directly. Lucent opens airplane mode settings; tap the switch to turn airplane mode $direction. Nothing was changed automatically."
    }
}

/**
 * Parses "in 10 minutes", "at 5pm", "tomorrow at 9", "tonight", "noon" and
 * "17:30" against [now]. Ranges point at the original text so callers can strip
 * the time phrase from a reminder.
 */
fun parseTimeExpression(
    text: String,
    now: ZonedDateTime = ZonedDateTime.now()
): ParsedTime? {
    if (text.isBlank()) return null

    relativeDuration(text)?.let { (seconds, range) ->
        return ParsedTime(
            now.plusSeconds(seconds.toLong()).toInstant().toEpochMilli(),
            listOf(range)
        )
    }

    RELATIVE_TIME.find(text)?.let { match ->
        val amount = match.groupValues[1].toLongOrNull() ?: return@let
        val duration = durationFor(amount, match.groupValues[2]) ?: return@let
        return ParsedTime(now.plus(duration).toInstant().toEpochMilli(), listOf(match.range))
    }
    RELATIVE_WORD_TIME.find(text)?.let { match ->
        val duration = durationFor(1, match.groupValues[1]) ?: return@let
        return ParsedTime(now.plus(duration).toInstant().toEpochMilli(), listOf(match.range))
    }

    val dateWord = DATE_WORD.find(text)
    val dateKind = dateWord?.groupValues?.get(1)?.lowercase(Locale.US)
    val dateRanges = mutableListOf<IntRange>()
    dateWord?.let { dateRanges += it.range }

    NOON_OR_MIDNIGHT.find(text)?.let { match ->
        val kind = match.groupValues[1].lowercase(Locale.US)
        val time = if (kind == "noon") LocalTime.NOON else LocalTime.MIDNIGHT
        val date = baseDate(now, dateKind)
        var candidate = date.atTime(time).atZone(now.zone)
        if (dateKind == null && !candidate.isAfter(now)) {
            candidate = candidate.plusDays(1)
        }
        return ParsedTime(candidate.toInstant().toEpochMilli(), dateRanges + listOf(match.range))
    }

    val clock = CLOCK_WITH_AT.find(text)
        ?: CLOCK_WITH_COLON.find(text)
        ?: CLOCK_WITH_MERIDIEM.find(text)
    if (clock != null) {
        val groups = clock.groupValues
        val hourRaw = groups.getOrNull(1)?.toIntOrNull() ?: return null
        val minute = groups.getOrNull(2)?.toIntOrNull() ?: 0
        val meridiem = groups.getOrNull(3)?.lowercase(Locale.US).orEmpty()
        val hour = resolveHour(hourRaw, meridiem, dateKind) ?: return null
        if (minute !in 0..59) return null

        val date = baseDate(now, dateKind)
        var candidate = date.atTime(hour, minute).atZone(now.zone)
        if (dateKind == null && !candidate.isAfter(now)) {
            candidate = candidate.plusDays(1)
        }
        return ParsedTime(
            candidate.toInstant().toEpochMilli(),
            dateRanges + listOf(clock.range)
        )
    }

    if (dateKind != null) {
        val time = when (dateKind) {
            "tomorrow" -> LocalTime.of(9, 0)
            "tonight" -> LocalTime.of(20, 0)
            else -> return null
        }
        val candidate = baseDate(now, dateKind).atTime(time).atZone(now.zone)
        return ParsedTime(candidate.toInstant().toEpochMilli(), dateRanges)
    }

    return null
}

/**
 * Handles compound relative phrases such as "in 1 hour 30 minutes" and
 * "in a minute 30 seconds". The returned range covers the whole phrase so the
 * reminder text can be cleaned without leaving "30 minutes" behind.
 *
 * The last "in" followed immediately by a duration wins, so reminder text such
 * as "meet in the office in 20 minutes" keeps "meet in the office".
 */
private fun relativeDuration(text: String): Pair<Int, IntRange>? {
    RELATIVE_IN.findAll(text).toList().asReversed().forEach { start ->
        val tailStart = start.range.last + 1
        val tail = text.substring(tailStart)
        val leading = tail.length - tail.trimStart().length
        val trimmed = tail.trimStart()
        val (seconds, localRange) = leadingDuration(trimmed) ?: return@forEach
        val end = tailStart + leading + localRange.last
        return seconds to (start.range.first..end)
    }
    return null
}

/**
 * Parses only the duration phrase at the start of [text], so unrelated numbers
 * later in a reminder sentence do not get added to the trigger time.
 */
private fun leadingDuration(text: String): Pair<Int, IntRange>? {
    var index = 0
    var total = 0L
    var lastEnd = -1
    while (index < text.length) {
        val part = DURATION_PART.matchAt(text, index)
        val word = if (part == null) DURATION_WORD.matchAt(text, index) else null
        val match = part ?: word ?: break
        val duration = if (part != null) {
            val amount = match.groupValues[1].toLongOrNull() ?: break
            durationFor(amount, match.groupValues[2])
        } else {
            durationFor(1, match.groupValues[1])
        } ?: break
        total += duration.seconds
        lastEnd = match.range.last
        index = lastEnd + 1
        while (index < text.length && text[index].isWhitespace()) index++
    }
    if (lastEnd < 0 || total <= 0L) return null
    return total.coerceAtMost(Int.MAX_VALUE.toLong()).toInt() to (0..lastEnd)
}

fun parseDurationSeconds(text: String): Int? {
    var total = 0L
    var found = false
    DURATION_PART.findAll(text).forEach { match ->
        val amount = match.groupValues[1].toLongOrNull() ?: return@forEach
        val duration = durationFor(amount, match.groupValues[2]) ?: return@forEach
        total += duration.seconds
        found = true
    }
    DURATION_WORD.findAll(text).forEach { match ->
        durationFor(1, match.groupValues[1])?.let {
            total += it.seconds
            found = true
        }
    }
    if (!found || total <= 0L) return null
    return total.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
}

fun formatTrigger(
    atMillis: Long,
    zone: ZoneId = ZoneId.systemDefault()
): String = DateTimeFormatter
    .ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
    .withZone(zone)
    .format(Instant.ofEpochMilli(atMillis))

private fun baseDate(now: ZonedDateTime, dateKind: String?): LocalDate =
    when (dateKind) {
        "tomorrow" -> now.toLocalDate().plusDays(1)
        else -> now.toLocalDate()
    }

private fun resolveHour(hourRaw: Int, meridiem: String, dateKind: String?): Int? {
    if (hourRaw !in 0..23) return null
    var hour = when (meridiem) {
        "am" -> if (hourRaw == 12) 0 else hourRaw
        "pm" -> if (hourRaw < 12) hourRaw + 12 else hourRaw
        else -> when {
            hourRaw == 0 -> 0
            hourRaw <= 7 -> hourRaw + 12
            else -> hourRaw
        }
    }
    if (dateKind == "tonight" && hour < 12) hour += 12
    return hour.takeIf { it in 0..23 }
}

private fun durationFor(amount: Long, unit: String): Duration? = when (unit.lowercase(Locale.US)) {
    "second", "sec" -> Duration.ofSeconds(amount)
    "minute", "min" -> Duration.ofMinutes(amount)
    "hour", "hr" -> Duration.ofHours(amount)
    "day" -> Duration.ofDays(amount)
    "week" -> Duration.ofDays(amount * 7)
    else -> null
}

private fun cleanReminderText(text: String, ranges: List<IntRange>?): String {
    var cleaned = text
    ranges
        ?.sortedByDescending { it.first }
        ?.forEach { range ->
            if (range.first >= 0 && range.last < cleaned.length && range.first <= range.last) {
                cleaned = cleaned.removeRange(range.first, range.last + 1)
            }
        }
    cleaned = cleaned.replace(WHITESPACE, " ").trim()
    cleaned = cleaned.replace(REMOVE_CONNECTOR, "").trim()
    cleaned = cleaned.replace(TRAILING_CONNECTOR, "").trim()
    return cleaned.trim(',', '.', ';', ':', '-', '!', '?')
}

private fun cleanAppQuery(raw: String): String =
    raw.trim()
        .removePrefix("the ")
        .removeSuffix(" app")
        .trim()

private fun settingsSectionFor(query: String): SettingsSection? {
    val lower = query.lowercase(Locale.US)
    if (lower == "settings" || lower == "system settings") return SettingsSection.ROOT
    if (!lower.contains("setting") && lower !in setOf(
            "wifi", "wi-fi", "bluetooth", "display", "sound", "battery", "apps",
            "location", "privacy", "notifications", "accessibility", "date",
            "time", "language", "airplane", "assistant"
        )
    ) {
        return null
    }
    return when {
        lower.contains("wi-fi") || lower.contains("wifi") -> SettingsSection.WIFI
        lower.contains("bluetooth") -> SettingsSection.BLUETOOTH
        lower.contains("display") -> SettingsSection.DISPLAY
        lower.contains("sound") -> SettingsSection.SOUND
        lower.contains("battery") -> SettingsSection.BATTERY
        lower.contains("app") -> SettingsSection.APPS
        lower.contains("location") -> SettingsSection.LOCATION
        lower.contains("privacy") -> SettingsSection.PRIVACY
        lower.contains("notification") -> SettingsSection.NOTIFICATIONS
        lower.contains("accessibility") -> SettingsSection.ACCESSIBILITY
        lower.contains("date") || lower.contains("time") -> SettingsSection.DATE_TIME
        lower.contains("language") -> SettingsSection.LANGUAGE
        lower.contains("airplane") -> SettingsSection.AIRPLANE
        lower.contains("assistant") -> SettingsSection.ASSISTANT
        else -> SettingsSection.ROOT
    }
}
