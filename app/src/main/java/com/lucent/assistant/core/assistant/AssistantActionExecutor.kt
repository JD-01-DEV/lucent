package com.lucent.assistant.core.assistant

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.camera2.CameraAccessException
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.net.Uri
import android.os.BatteryManager
import android.provider.AlarmClock
import android.provider.MediaStore
import android.provider.Settings
import android.app.SearchManager
import androidx.core.app.NotificationManagerCompat
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

data class AssistantActionResult(
    val ok: Boolean,
    val title: String,
    val detail: String,
    val reminders: List<Reminder> = emptyList(),
    val appChoices: List<LaunchableApp> = emptyList()
)

/**
 * Executes the deliberately small set of commands understood by the on-device
 * parser. Nothing here contacts a model or the network. Intents are launched
 * with the application context and no extra permissions are requested.
 */
class AssistantActionExecutor(
    private val context: Context,
    private val reminders: ReminderRepository,
    private val scheduler: ReminderScheduler
) {

    suspend fun execute(action: AssistantAction): AssistantActionResult = when (action) {
        is AssistantAction.OpenApp -> openApp(action.query)
        is AssistantAction.OpenSettings -> openSettings(action.section)
        AssistantAction.OpenCamera -> openCamera()
        is AssistantAction.SetReminder -> setReminder(action)
        is AssistantAction.SetAlarm -> setAlarm(action)
        is AssistantAction.SetTimer -> setTimer(action)
        is AssistantAction.WebSearch -> webSearch(action.query)
        is AssistantAction.Navigate -> navigate(action.query)
        is AssistantAction.Dial -> dial(action.query)
        is AssistantAction.SetFlashlight -> setFlashlight(action.on)
        is AssistantAction.SetSystemControl -> setSystemControl(action.control, action.on)
        AssistantAction.TellTime -> tellTime()
        AssistantAction.TellDate -> tellDate()
        AssistantAction.BatteryStatus -> batteryStatus()
        AssistantAction.ShowReminders -> showReminders()
        is AssistantAction.ReminderNeedsTime,
        AssistantAction.AlarmNeedsTime,
        AssistantAction.TimerNeedsTime,
        is AssistantAction.AskAssistant -> AssistantActionResult(
            ok = false,
            title = "More detail needed",
            detail = "That command needs a little more information before it can run."
        )
    }

    suspend fun deleteReminder(id: String) {
        scheduler.cancel(id)
        ReminderNotifier.cancel(context, id)
        reminders.remove(id)
    }

    private fun openApp(query: String): AssistantActionResult {
        val apps = launchableApps()
        if (query.isBlank()) {
            return AssistantActionResult(false, "Which app?", "Tell me the name of the app to open.")
        }
        return when (val match = matchApps(apps, query)) {
            is AppMatch.Found -> launchApp(match.app)
            is AppMatch.Ambiguous -> AssistantActionResult(
                ok = true,
                title = "Which app?",
                detail = "I found ${match.options.size} installed apps that match \"$query\". " +
                    "Choose one below; Lucent will not guess.",
                appChoices = match.options
            )
            AppMatch.NotFound -> AssistantActionResult(
                false,
                "App not found",
                "I couldn't find an installed app named \"$query\". Try the full name as it appears in your app drawer."
            )
        }
    }

    fun openAppChoice(app: LaunchableApp): AssistantActionResult = launchApp(app)

    private fun launchApp(app: LaunchableApp): AssistantActionResult {
        val launch = context.packageManager.getLaunchIntentForPackage(app.packageName)
            ?: return AssistantActionResult(false, "App not available", "${app.label} has no launchable screen.")
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return launchIntent(launch, "Opened ${app.label}", "The app was launched on this device.")
    }

    private fun openSettings(section: SettingsSection): AssistantActionResult {
        val action = when (section) {
            SettingsSection.ROOT -> Settings.ACTION_SETTINGS
            SettingsSection.WIFI -> Settings.ACTION_WIFI_SETTINGS
            SettingsSection.BLUETOOTH -> Settings.ACTION_BLUETOOTH_SETTINGS
            SettingsSection.DISPLAY -> Settings.ACTION_DISPLAY_SETTINGS
            SettingsSection.SOUND -> Settings.ACTION_SOUND_SETTINGS
            SettingsSection.BATTERY -> Settings.ACTION_BATTERY_SAVER_SETTINGS
            SettingsSection.APPS -> Settings.ACTION_APPLICATION_SETTINGS
            SettingsSection.LOCATION -> Settings.ACTION_LOCATION_SOURCE_SETTINGS
            SettingsSection.PRIVACY -> if (android.os.Build.VERSION.SDK_INT >= 31) {
                Settings.ACTION_PRIVACY_SETTINGS
            } else {
                Settings.ACTION_SECURITY_SETTINGS
            }
            SettingsSection.NOTIFICATIONS -> Settings.ACTION_APP_NOTIFICATION_SETTINGS
            SettingsSection.ACCESSIBILITY -> Settings.ACTION_ACCESSIBILITY_SETTINGS
            SettingsSection.DATE_TIME -> Settings.ACTION_DATE_SETTINGS
            SettingsSection.LANGUAGE -> Settings.ACTION_LOCALE_SETTINGS
            SettingsSection.AIRPLANE -> Settings.ACTION_AIRPLANE_MODE_SETTINGS
            SettingsSection.ASSISTANT -> Settings.ACTION_VOICE_INPUT_SETTINGS
        }
        val intent = Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (action == Settings.ACTION_APP_NOTIFICATION_SETTINGS) {
            intent.putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        }
        return launchIntent(intent, "Opened settings", "Android Settings is now in the foreground.")
    }

    private fun openCamera(): AssistantActionResult {
        val intent = Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return launchIntent(intent, "Camera opened", "The camera preview is ready. Lucent does not capture anything by itself.")
    }

    private suspend fun setReminder(action: AssistantAction.SetReminder): AssistantActionResult {
        if (action.triggerAt <= System.currentTimeMillis()) {
            return AssistantActionResult(
                ok = false,
                title = "That time has passed",
                detail = "Choose a future time for the reminder. Nothing was saved."
            )
        }
        val reminder = Reminder(text = action.text, triggerAt = action.triggerAt)
        reminders.add(reminder)
        scheduler.schedule(reminder)
        val notificationNote = if (NotificationManagerCompat.from(context).areNotificationsEnabled()) {
            "A notification will appear at that time. WorkManager may delay it slightly while the device is idle."
        } else {
            "Notifications are off, so this reminder is saved in Lucent. Turn on notifications to be alerted at that time."
        }
        return AssistantActionResult(
            ok = true,
            title = "Reminder set",
            detail = "${action.text} · ${formatTrigger(action.triggerAt)}. $notificationNote",
            reminders = reminders.upcoming()
        )
    }

    private fun setAlarm(action: AssistantAction.SetAlarm): AssistantActionResult {
        val intent = Intent(AlarmClock.ACTION_SET_ALARM)
            .putExtra(AlarmClock.EXTRA_HOUR, action.hour)
            .putExtra(AlarmClock.EXTRA_MINUTES, action.minute)
            .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        action.label?.let { intent.putExtra(AlarmClock.EXTRA_MESSAGE, it) }
        val time = LocalTime.of(action.hour, action.minute)
            .format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT))
        return launchIntent(
            intent,
            "Alarm set for $time",
            "Your clock app created it directly after Lucent's confirmation. Lucent uses Android's alarm API and does not run a background alarm itself."
        )
    }

    private fun setTimer(action: AssistantAction.SetTimer): AssistantActionResult {
        val intent = Intent(AlarmClock.ACTION_SET_TIMER)
            .putExtra(AlarmClock.EXTRA_LENGTH, action.seconds)
            .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        action.label?.let { intent.putExtra(AlarmClock.EXTRA_MESSAGE, it) }
        return launchIntent(
            intent,
            "Timer started",
            "Your clock app started it directly after Lucent's confirmation. The timer is owned by Android, not by a Lucent background service."
        )
    }

    private fun webSearch(query: String): AssistantActionResult {
        val intent = Intent(Intent.ACTION_WEB_SEARCH)
            .putExtra(SearchManager.QUERY, query)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val fallback = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("https://duckduckgo.com/?q=${Uri.encode(query)}")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return launchWithFallback(
            primary = intent,
            fallback = fallback,
            title = "Search opened",
            detail = "The search left Lucent for your browser. Lucent did not send the query to a model."
        )
    }

    private fun navigate(query: String): AssistantActionResult {
        val intent = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("geo:0,0?q=${Uri.encode(query)}")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return launchIntent(
            intent,
            "Maps opened",
            "Choose a route in your maps app. Lucent does not request location access."
        )
    }

    /**
     * Torch is one of the few system toggles Android exposes to apps without
     * privileged permissions. It is performed only after Lucent's confirmation
     * card and reports camera-in-use/missing-flash failures honestly.
     */
    private fun setFlashlight(on: Boolean): AssistantActionResult {
        if (!context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_FLASH)) {
            return AssistantActionResult(
                false,
                "No flashlight",
                "This device reports no camera flash, so no torch was changed."
            )
        }
        val manager = context.getSystemService(CameraManager::class.java)
            ?: return AssistantActionResult(
                false,
                "Flashlight unavailable",
                "Android's camera service is unavailable, so no torch was changed."
            )
        return try {
            val ids = manager.cameraIdList.toList()
            fun hasFlash(id: String): Boolean = runCatching {
                manager.getCameraCharacteristics(id)
                    .get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }.getOrDefault(false)

            fun facesBack(id: String): Boolean = runCatching {
                manager.getCameraCharacteristics(id)
                    .get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
            }.getOrDefault(false)

            val target = ids.firstOrNull { facesBack(it) && hasFlash(it) }
                ?: ids.firstOrNull(::hasFlash)
                ?: return AssistantActionResult(
                    false,
                    "No flashlight",
                    "No camera on this device reports a usable flash unit."
                )
            manager.setTorchMode(target, on)
            AssistantActionResult(
                true,
                if (on) "Flashlight on" else "Flashlight off",
                "Android's camera torch was turned ${if (on) "on" else "off"}. No camera preview, photo or permission prompt was involved."
            )
        } catch (_: CameraAccessException) {
            AssistantActionResult(
                false,
                "Flashlight unavailable",
                "The camera is in use or Android blocked torch control. Nothing was changed."
            )
        } catch (_: SecurityException) {
            AssistantActionResult(
                false,
                "Flashlight blocked",
                "Android did not allow torch control for Lucent. Nothing was changed."
            )
        } catch (_: IllegalArgumentException) {
            AssistantActionResult(
                false,
                "Flashlight unavailable",
                "The flash unit is no longer available. Nothing was changed."
            )
        }
    }

    /**
     * Modern Android reserves Wi-Fi/Bluetooth/hotspot/location/airplane/data
     * switches for the system. Lucent opens the closest official panel or
     * Settings page and states that the person still has to tap the switch.
     */
    private fun setSystemControl(control: SystemControl, on: Boolean): AssistantActionResult {
        val settingsIntent = when (control) {
            SystemControl.WIFI -> Intent(Settings.ACTION_WIFI_SETTINGS)
            SystemControl.BLUETOOTH -> Intent(Settings.ACTION_BLUETOOTH_SETTINGS)
            SystemControl.HOTSPOT -> Intent(Settings.ACTION_WIRELESS_SETTINGS)
            SystemControl.LOCATION -> Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)
            SystemControl.MOBILE_DATA -> Intent(Settings.ACTION_DATA_USAGE_SETTINGS)
            SystemControl.AIRPLANE_MODE -> Intent(Settings.ACTION_AIRPLANE_MODE_SETTINGS)
        }.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val panelIntent = when (control) {
            SystemControl.WIFI -> Intent(Settings.Panel.ACTION_WIFI)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            SystemControl.MOBILE_DATA -> Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            else -> null
        }
        val primary = panelIntent?.takeIf { it.resolveActivity(context.packageManager) != null }
        val intent = primary ?: settingsIntent
        val title = when {
            primary != null && control == SystemControl.WIFI -> "Wi-Fi panel opened"
            primary != null && control == SystemControl.MOBILE_DATA -> "Internet panel opened"
            else -> "${control.label} settings opened"
        }
        val detail = systemControlGuidance(control, on)
        return launchIntent(intent, title, detail)
    }

    private fun dial(query: String): AssistantActionResult {
        val number = query.filter { it.isDigit() || it == '+' || it == '*' || it == '#' }
        if (number.isBlank()) {
            return AssistantActionResult(
                false,
                "Number needed",
                "I can open the dialer with a phone number, but I don't have a contacts integration to look up \"$query\"."
            )
        }
        val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${Uri.encode(number)}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return launchIntent(
            intent,
            "Dialer opened",
            "The number is filled in. Lucent does not place calls; you stay in control of the call button."
        )
    }

    private fun tellTime(): AssistantActionResult {
        val now = LocalTime.now().format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT))
        return AssistantActionResult(true, "It's $now", "Read from this device's clock. No network request was made.")
    }

    private fun tellDate(): AssistantActionResult {
        val today = java.time.LocalDate.now()
            .format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL))
        return AssistantActionResult(true, today, "Read from this device's calendar. No network request was made.")
    }

    private fun batteryStatus(): AssistantActionResult {
        val battery = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = battery?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = battery?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        if (level < 0 || scale <= 0) {
            return AssistantActionResult(false, "Battery unavailable", "This device did not report a battery level.")
        }
        val percent = (level * 100 / scale)
        val status = battery?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
        return AssistantActionResult(
            true,
            "Battery is $percent%",
            if (charging) "The device reports that it is charging." else "The device reports that it is not charging."
        )
    }

    private suspend fun showReminders(): AssistantActionResult {
        val now = System.currentTimeMillis()
        val items = reminders.reminders.value
            .filter { it.firedAt == null }
            .sortedBy { it.triggerAt }
        val pastDue = items.count { it.triggerAt < now }
        val detail = if (pastDue > 0) {
            "Stored encrypted on this device. $pastDue past-due reminder" +
                (if (pastDue == 1) " has" else "s have") +
                " not been delivered. Check notification permission and battery restrictions."
        } else {
            "Stored encrypted on this device."
        }
        return if (items.isEmpty()) {
            AssistantActionResult(
                true,
                "No reminders",
                "You have no reminders. Say \"remind me to…\" to create one."
            )
        } else {
            AssistantActionResult(
                true,
                "${items.size} reminder${if (items.size == 1) "" else "s"}",
                detail,
                reminders = items
            )
        }
    }

    private fun launchableApps(): List<LaunchableApp> {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return context.packageManager.queryIntentActivities(intent, 0)
            .mapNotNull { info ->
                val activity = info.activityInfo ?: return@mapNotNull null
                LaunchableApp(
                    label = activity.loadLabel(context.packageManager).toString(),
                    packageName = activity.packageName
                )
            }
            .distinctBy { it.packageName }
            .sortedBy { it.label.lowercase(Locale.US) }
    }

    private fun launchIntent(intent: Intent, title: String, detail: String): AssistantActionResult =
        runCatching { context.startActivity(intent) }
            .fold(
                onSuccess = { AssistantActionResult(true, title, detail) },
                onFailure = { error ->
                    AssistantActionResult(
                        false,
                        "Could not open that",
                        when (error) {
                            is ActivityNotFoundException -> "This device has no app that handles that request."
                            is SecurityException -> "Android blocked that request. Nothing was changed."
                            else -> "The action could not be completed. Nothing was retried."
                        }
                    )
                }
            )

    private fun launchWithFallback(
        primary: Intent,
        fallback: Intent,
        title: String,
        detail: String
    ): AssistantActionResult {
        val resolved = primary.resolveActivity(context.packageManager)
        val intent = if (resolved != null) primary else fallback
        return launchIntent(intent, title, detail)
    }
}
