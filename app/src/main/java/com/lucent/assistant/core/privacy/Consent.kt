package com.lucent.assistant.core.privacy

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.lucent.assistant.BuildConfig
import com.lucent.assistant.core.data.PrivacySettingsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import java.net.URI
enum class Capability(
    val key: String,
    val label: String,
    val rationale: String,
    val permission: String?
) {
    MICROPHONE(
        key = "microphone",
        label = "Microphone",
        rationale = "Used while you dictate a message, hold a Live voice session, or run the opt-in wake-word listener shown in the ongoing notification. Audio is processed in memory only and is not stored.",
        permission = Manifest.permission.RECORD_AUDIO
    ),
    CAMERA(
        key = "camera",
        label = "Camera",
        rationale = "Used only when you take a photo or open the Live camera preview. " +
            "Preview frames stay on screen; a single still frame is captured only when you tap " +
            "\"Ask what camera sees\" and can be sent to your configured cloud model only after a " +
            "separate one-time approval card. Frames are never recorded, stored, or streamed in the background.",
        permission = Manifest.permission.CAMERA
    ),
    NOTIFICATIONS(
        key = "notifications",
        label = "Notifications",
        rationale = "Used for reminder and assistant notifications you choose to enable. " +
            "Lucent sends no marketing notifications.",
        permission = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.POST_NOTIFICATIONS else null
    )
}

enum class GrantScope(val label: String, val explanation: String) {
    ONCE("Allow once", "Ends after this single use."),
    SESSION("Allow for this chat", "Ends when you start a new chat or end the session."),
    ALWAYS("Allow always", "Kept until you revoke it in Privacy Hub or Android Settings.")
}

class ConsentLedger {
    private val _grants = MutableStateFlow<Map<Capability, GrantScope>>(emptyMap())
    val grants: StateFlow<Map<Capability, GrantScope>> = _grants.asStateFlow()

    fun grant(capability: Capability, scope: GrantScope) {
        _grants.value = _grants.value + (capability to scope)
    }

    fun revoke(capability: Capability) {
        _grants.value = _grants.value - capability
    }

    fun isGranted(capability: Capability): Boolean = capability in _grants.value

    fun scopeOf(capability: Capability): GrantScope? = _grants.value[capability]

    /** One-shot grants are consumed as soon as the protected work starts. */
    fun consumeOnce(capability: Capability) {
        if (_grants.value[capability] == GrantScope.ONCE) revoke(capability)
    }

    fun endSession() {
        val remaining = _grants.value.filterValues { it == GrantScope.ALWAYS }
        _grants.value = remaining
    }

    fun restoreAlways(capabilities: Set<String>) {
        val restored = capabilities.mapNotNull { key ->
            Capability.entries.firstOrNull { it.key == key }
        }.associateWith { GrantScope.ALWAYS }
        _grants.value = _grants.value + restored
    }

    fun clear() {
        _grants.value = emptyMap()
    }

    fun alwaysGranted(): Set<String> =
        _grants.value.filterValues { it == GrantScope.ALWAYS }.keys.map { it.key }.toSet()
}

/**
 * Enforces a second, app-level consent layer on top of Android runtime
 * permissions. Revoking in Lucent never requires an OS round-trip; revoking in
 * Android Settings also causes this layer to fail closed.
 */
class ConsentManager(
    context: Context,
    private val settings: PrivacySettingsRepository,
    /**
     * Test-only seam for deterministic fail-closed checks. Production builds
     * always leave this null and consult the real Android permission state.
     */
    private val permissionOverride: ((Capability) -> Boolean)? = null
) {
    private val appContext = context.applicationContext
    val ledger = ConsentLedger()

    suspend fun initialize() {
        val current = settings.awaitLoaded()
        ledger.restoreAlways(current.alwaysGrantedCapabilities)
    }

    suspend fun grant(capability: Capability, scope: GrantScope) {
        ledger.grant(capability, scope)
        persistAlways()
    }

    suspend fun revoke(capability: Capability) {
        ledger.revoke(capability)
        persistAlways()
        if (capability == Capability.MICROPHONE) {
            // Always-on wake listening requires microphone consent. Revoking it
            // turns the feature off instead of leaving a paused listener behind.
            settings.update { it.copy(wakeWordEnabled = false) }
        }
    }

    suspend fun endSession() {
        ledger.endSession()
        persistAlways()
    }

    /** Clears in-memory grants after the settings file has been wiped. */
    fun reset() {
        ledger.clear()
    }

    fun canUse(capability: Capability): Boolean {
        if (!ledger.isGranted(capability)) return false
        return isSystemPermissionGranted(capability)
    }

    fun consumeOnce(capability: Capability) = ledger.consumeOnce(capability)

    fun isSystemPermissionGranted(capability: Capability): Boolean {
        permissionOverride?.let { return it(capability) }
        val permission = when (capability) {
            Capability.NOTIFICATIONS ->
                if (Build.VERSION.SDK_INT >= 33) Manifest.permission.POST_NOTIFICATIONS else null
            else -> capability.permission
        } ?: return true
        return ContextCompat.checkSelfPermission(appContext, permission) == PackageManager.PERMISSION_GRANTED
    }

    fun hasSystemPermission(capability: Capability): Boolean =
        isSystemPermissionGranted(capability)

    private suspend fun persistAlways() {
        val always = ledger.alwaysGranted()
        settings.update { it.copy(alwaysGrantedCapabilities = always) }
    }
}

/**
 * Transport policy for the relay. TLS is the default; cleartext is accepted for
 * debug loopback hosts or when the user explicitly allows insecure HTTP in
 * Cloud AI settings.
 */
object RelayUrlPolicy {
    fun normalizeBase(input: String, allowInsecureHttp: Boolean = false): Result<String> {
        val trimmed = input.trim().trimEnd('/')
        if (trimmed.isBlank()) return Result.failure(IllegalArgumentException("Relay URL is empty"))
        val uri = runCatching { URI(trimmed) }
            .getOrElse { return Result.failure(IllegalArgumentException("Relay URL is invalid.", it)) }
        val scheme = uri.scheme?.lowercase()
        val host = uri.host?.lowercase()
        if (scheme != "https") {
            val localDebug = BuildConfig.DEBUG &&
                (host == "localhost" || host == "127.0.0.1" || host == "10.0.2.2")
            if (!(scheme == "http" && (localDebug || allowInsecureHttp))) {
                return Result.failure(
                    IllegalArgumentException(
                        "Relay must use an HTTPS origin. Turn on \"Allow insecure HTTP\" in Cloud AI settings for a trusted local relay."
                    )
                )
            }
        }
        if (host.isNullOrBlank()) return Result.failure(IllegalArgumentException("Relay host is missing."))
        if (!uri.userInfo.isNullOrBlank()) {
            return Result.failure(IllegalArgumentException("Do not put credentials in the relay URL."))
        }
        if (!uri.query.isNullOrBlank() || !uri.fragment.isNullOrBlank()) {
            return Result.failure(IllegalArgumentException("Relay URL must not contain a query or fragment."))
        }
        return Result.success(trimmed)
    }

    fun chatEndpoint(base: String, allowInsecureHttp: Boolean = false): String =
        "${normalizeBase(base, allowInsecureHttp).getOrThrow()}/v1/chat"

    fun liveEndpoint(base: String, allowInsecureHttp: Boolean = false): String {
        val normalized = normalizeBase(base, allowInsecureHttp).getOrThrow()
        return when {
            normalized.startsWith("https://") -> normalized.replaceFirst("https://", "wss://") + "/v1/live"
            normalized.startsWith("http://") -> normalized.replaceFirst("http://", "ws://") + "/v1/live"
            else -> normalized + "/v1/live"
        }
    }
}
