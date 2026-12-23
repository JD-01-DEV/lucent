package com.lucent.assistant.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.ActivityOptions
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.OnBackPressedDispatcher
import androidx.activity.OnBackPressedDispatcherOwner
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.lucent.assistant.LucentApp
import com.lucent.assistant.MainActivity
import com.lucent.assistant.R
import com.lucent.assistant.ui.assistant.AssistantOverlayHost
import com.lucent.assistant.core.screen.ScreenCaptureResult
import com.lucent.assistant.core.screen.ScreenContextProvider
import com.lucent.assistant.ui.assistant.AssistantScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * Hosts the assistant sheet in a system overlay window so it can sit over
 * another app. This is the only way a third-party app can render over another
 * task: a translucent activity still brings its own task forward and hides the
 * caller. Gated behind the user's "Display over other apps" permission and the
 * optional over-apps setting.
 *
 * The window is a normal Application overlay with FLAG_SECURE. It never reads
 * the app underneath; screen context stays a separate, explicit opt-in.
 */
class AssistantOverlayService :
    Service(),
    LifecycleOwner,
    ViewModelStoreOwner,
    SavedStateRegistryOwner,
    OnBackPressedDispatcherOwner {

    companion object {
        const val ACTION_SHOW = "com.lucent.assistant.action.SHOW_OVERLAY"
        const val ACTION_HIDE = "com.lucent.assistant.action.HIDE_OVERLAY"
        const val ACTION_IMAGE_RESULT = "com.lucent.assistant.action.IMAGE_RESULT"
        const val ACTION_MIC_RESULT = "com.lucent.assistant.action.MIC_RESULT"
        const val ACTION_NOTIFICATION_RESULT = "com.lucent.assistant.action.NOTIFICATION_RESULT"

        const val EXTRA_URI = "com.lucent.assistant.extra.URI"
        const val EXTRA_GRANTED = "com.lucent.assistant.extra.GRANTED"
        const val EXTRA_WAKE_LISTEN = "com.lucent.assistant.extra.WAKE_LISTEN"

        private const val CHANNEL_ID = "lucent.assistant.overlay"
        private const val NOTIFICATION_ID = 7301

        fun show(context: Context, wakeListen: Boolean = false) {
            val intent = Intent(context, AssistantOverlayService::class.java)
                .setAction(ACTION_SHOW)
                .putExtra(EXTRA_WAKE_LISTEN, wakeListen)
            ContextCompat.startForegroundService(context, intent)
        }

        fun hide(context: Context) {
            val intent = Intent(context, AssistantOverlayService::class.java)
                .setAction(ACTION_HIDE)
            context.startService(intent)
        }
    }

    private val lifecycleRegistry = LifecycleRegistry(this)
    private val assistantViewModelStore = ViewModelStore()
    private val savedStateController = SavedStateRegistryController.create(this)
    private val backDispatcher = OnBackPressedDispatcher()

    override val lifecycle: Lifecycle get() = lifecycleRegistry
    override val viewModelStore: ViewModelStore get() = assistantViewModelStore
    override val savedStateRegistry: SavedStateRegistry get() = savedStateController.savedStateRegistry
    override val onBackPressedDispatcher: OnBackPressedDispatcher get() = backDispatcher

    /**
     * Accessibility only reports a window as capturable when it is not covered.
     * Hiding our own overlay for a moment on an explicit screen question keeps
     * the read on-demand and scoped to the app underneath, so the overlay's
     * controls never end up in the text snapshot.
     */
    private val captureWrapper: suspend (suspend () -> ScreenCaptureResult) -> ScreenCaptureResult = { capture ->
        val view = overlayView
        if (view == null) {
            capture()
        } else {
            withContext(Dispatchers.Main) { view.visibility = View.GONE }
            delay(200)
            try {
                var result = capture()
                var retries = 0
                while (result is ScreenCaptureResult.Unavailable && retries < 3) {
                    delay(150)
                    result = capture()
                    retries++
                }
                result
            } finally {
                withContext(Dispatchers.Main) {
                    view.visibility = View.VISIBLE
                    view.requestFocus()
                }
            }
        }
    }

    private var overlayView: ComposeView? = null
    private var overlayWakeRequest by mutableLongStateOf(0L)
    private var windowManager: WindowManager? = null
    private var pendingImage: ((Uri?) -> Unit)? = null
    private var pendingMic: ((Boolean) -> Unit)? = null
    private var pendingNotification: ((Boolean) -> Unit)? = null

    private val host = object : AssistantOverlayHost {
        override fun pickImage(onResult: (Uri?) -> Unit) {
            pendingImage = onResult
            launchBridge(AssistantBridgeActivity.ACTION_PICK_IMAGE)
        }

        override fun requestMicPermission(onResult: (Boolean) -> Unit) {
            pendingMic = onResult
            launchBridge(AssistantBridgeActivity.ACTION_REQUEST_MIC)
        }

        override fun requestNotificationPermission(onResult: (Boolean) -> Unit) {
            pendingNotification = onResult
            launchBridge(AssistantBridgeActivity.ACTION_REQUEST_NOTIFICATIONS)
        }

        override fun openScreenSettings() {
            dismissOverlay()
            sendActivity(
                Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS),
                requestCode = 11
            )
        }

        override fun openAppSettings() {
            dismissOverlay()
            sendActivity(
                com.lucent.assistant.core.privacy.appSettingsIntent(this@AssistantOverlayService),
                requestCode = 13
            )
        }

        override fun openLucent() {
            dismissOverlay()
            sendActivity(
                Intent(this@AssistantOverlayService, MainActivity::class.java),
                requestCode = 12
            )
        }
    }

    override fun onCreate() {
        super.onCreate()
        // Saved-state restore must run while the lifecycle is still INITIALIZED.
        savedStateController.performRestore(null)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
        createNotificationChannel()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_HIDE -> dismissOverlay()

            ACTION_IMAGE_RESULT -> {
                restoreOverlay()
                val uri = intent.getStringExtra(EXTRA_URI)?.let(Uri::parse)
                pendingImage?.invoke(uri)
                pendingImage = null
            }

            ACTION_MIC_RESULT -> {
                restoreOverlay()
                pendingMic?.invoke(intent.getBooleanExtra(EXTRA_GRANTED, false))
                pendingMic = null
            }

            ACTION_NOTIFICATION_RESULT -> {
                restoreOverlay()
                pendingNotification?.invoke(intent.getBooleanExtra(EXTRA_GRANTED, false))
                pendingNotification = null
            }

            else -> {
                if (intent?.getBooleanExtra(EXTRA_WAKE_LISTEN, false) == true) {
                    overlayWakeRequest += 1
                }
                showOverlay()
            }
        }
        return START_NOT_STICKY
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Assistant over other apps",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Shown while the assistant sheet sits over another app."
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    private fun buildNotification(): Notification {
        val closeIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, AssistantOverlayService::class.java).setAction(ACTION_HIDE),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val openIntent = PendingIntent.getActivity(
            this,
            2,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_tile_assistant)
            .setContentTitle("Lucent assistant")
            .setContentText("Open over your app")
            .setContentIntent(openIntent)
            .setOngoing(true)
            .setShowWhen(false)
            .addAction(Notification.Action.Builder(null, "Close", closeIntent).build())
            .build()
    }

    private fun startForegroundNow() {
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun showOverlay() {
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(
                this,
                "Display over other apps is off. Open Lucent to change this.",
                Toast.LENGTH_LONG
            ).show()
            stopSelf()
            return
        }

        startForegroundNow()

        overlayView?.let {
            it.visibility = View.VISIBLE
            it.requestFocus()
            return
        }

        val manager = getSystemService(WindowManager::class.java) ?: run {
            stopSelf()
            return
        }
        windowManager = manager

        val container = (application as LucentApp).container
        val view = ComposeView(this).apply {
            setViewTreeLifecycleOwner(this@AssistantOverlayService)
            setViewTreeViewModelStoreOwner(this@AssistantOverlayService)
            setViewTreeSavedStateRegistryOwner(this@AssistantOverlayService)
            isFocusable = true
            isFocusableInTouchMode = true
            setOnKeyListener { _, keyCode, event ->
                if (keyCode == KeyEvent.KEYCODE_BACK && event.action == KeyEvent.ACTION_UP) {
                    if (backDispatcher.hasEnabledCallbacks()) {
                        backDispatcher.onBackPressed()
                        true
                    } else {
                        // No sheet-level handler (for example while the IME is
                        // up): let the system close the keyboard.
                        false
                    }
                } else {
                    false
                }
            }
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED or
                WindowManager.LayoutParams.FLAG_SECURE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                fitInsetsTypes = 0
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            }
            title = "Lucent assistant"
        }

        overlayView = view
        view.setContent {
            CompositionLocalProvider(
                LocalOnBackPressedDispatcherOwner provides this@AssistantOverlayService
            ) {
                AssistantScreen(
                    container = container,
                    onClose = { dismissOverlay() },
                    overApps = true,
                    overlayHost = host,
                    wakeRequest = overlayWakeRequest
                )
            }
        }

        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
        ScreenContextProvider.setCaptureWrapper(captureWrapper)
        try {
            manager.addView(view, params)
        } catch (_: Throwable) {
            Toast.makeText(
                this,
                "Android did not allow the assistant overlay.",
                Toast.LENGTH_LONG
            ).show()
            overlayView = null
            dismissOverlay()
            return
        }
        view.requestFocus()
    }

    private fun restoreOverlay() {
        val view = overlayView ?: return
        view.visibility = View.VISIBLE
        view.requestFocus()
    }

    private fun setOverlayHidden() {
        val view = overlayView ?: return
        view.visibility = View.GONE
    }

    private fun launchBridge(action: String) {
        setOverlayHidden()
        val sent = sendActivity(
            Intent(this, AssistantBridgeActivity::class.java)
                .putExtra(AssistantBridgeActivity.EXTRA_ACTION, action),
            requestCode = when (action) {
                AssistantBridgeActivity.ACTION_PICK_IMAGE -> 21
                AssistantBridgeActivity.ACTION_REQUEST_MIC -> 22
                else -> 23
            }
        )
        if (!sent) {
            restoreOverlay()
            pendingImage?.invoke(null)
            pendingMic?.invoke(false)
            pendingNotification?.invoke(false)
            pendingImage = null
            pendingMic = null
            pendingNotification = null
        }
    }

    /**
     * Background activity starts are blocked while only the overlay window is
     * visible, so user-initiated navigation goes through a PendingIntent.
     */
    private fun sendActivity(intent: Intent, requestCode: Int): Boolean {
        val launch = intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val options = ActivityOptions.makeBasic()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            options.setPendingIntentCreatorBackgroundActivityStartMode(
                ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED
            )
        }
        val pending = PendingIntent.getActivity(
            this,
            requestCode,
            launch,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            options.toBundle()
        )
        return runCatching {
            pending.send()
            true
        }.getOrDefault(false)
    }

    private fun dismissOverlay() {
        ScreenContextProvider.setCaptureWrapper(null)
        val view = overlayView
        overlayView = null
        if (view != null) {
            runCatching { windowManager?.removeViewImmediate(view) }
        }
        windowManager = null
        if (lifecycleRegistry.currentState != Lifecycle.State.DESTROYED) {
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        }
        viewModelStore.clear()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        ScreenContextProvider.setCaptureWrapper(null)
        val view = overlayView
        overlayView = null
        if (view != null) {
            runCatching { windowManager?.removeViewImmediate(view) }
        }
        if (lifecycleRegistry.currentState != Lifecycle.State.DESTROYED) {
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        }
        viewModelStore.clear()
        super.onDestroy()
    }
}
