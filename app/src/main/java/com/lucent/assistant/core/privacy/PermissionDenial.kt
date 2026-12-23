package com.lucent.assistant.core.privacy

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

/**
 * Intent for this app's Android permission page. Used both by the in-app
 * surfaces and by the overlay service (which launches it through a
 * PendingIntent) so a denied permission can be re-enabled from the notice.
 */
fun appSettingsIntent(context: Context): Intent =
    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
        data = Uri.fromParts("package", context.packageName, null)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

/** Opens this app's Android permission page. Never throws if no handler exists. */
fun openAppSettings(context: Context): Boolean = runCatching {
    context.startActivity(appSettingsIntent(context))
    true
}.getOrDefault(false)

/**
 * Android only shows a runtime permission prompt a limited number of times.
 * Once `shouldShowRequestPermissionRationale` is false for a still-denied
 * permission, the only fix is Android Settings. Advisory UI copy only; this
 * never grants access and returns false when no Activity context is available.
 */
fun isPermissionPermanentlyDenied(context: Context, permission: String): Boolean {
    val granted = ContextCompat.checkSelfPermission(context, permission) ==
        PackageManager.PERMISSION_GRANTED
    if (granted) return false
    val activity = context.findActivity() ?: return false
    return !ActivityCompat.shouldShowRequestPermissionRationale(activity, permission)
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/**
 * Permission-denial notices are plain strings across Chat, Live, Assistant,
 * Settings and Privacy Hub. This keeps the dedicated **Open settings** action
 * scoped to notices that are actually about Android permissions.
 */
fun permissionNoticeOffersSettings(message: String?): Boolean {
    if (message.isNullOrBlank()) return false
    val normalized = message.lowercase()
    return PERMISSION_NOTICE_MARKERS.any { normalized.contains(it) }
}

private val PERMISSION_NOTICE_MARKERS = listOf(
    "permission was not granted",
    "permission was denied",
    "permission was revoked",
    "permission is not active",
    "permission was not active",
    "permission is required",
    "permission is needed",
    "permission are needed",
    "permission is unavailable",
    "microphone access is off",
    "wake word needs microphone"
)
