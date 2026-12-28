package com.prernamittal.teleprompter.features.floating

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.WindowManager
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.core.app.NotificationCompat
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
import com.prernamittal.teleprompter.MainActivity
import com.prernamittal.teleprompter.R
import com.prernamittal.teleprompter.app.TeleprompterApp
import com.prernamittal.teleprompter.core.theme.TeleprompterTheme
import com.prernamittal.teleprompter.data.FloatingSettings
import com.prernamittal.teleprompter.data.RecordingSettings
import com.prernamittal.teleprompter.data.ScriptRepository
import com.prernamittal.teleprompter.data.ScrollMode
import com.prernamittal.teleprompter.features.recording.PrompterState
import com.prernamittal.teleprompter.script.ScriptText
import com.prernamittal.teleprompter.script.ScriptWord
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Shows one script in a box over other apps, so the creator can read it while a camera or
 * meeting app records. It runs as a foreground service with a notification, because the app
 * itself is in the background while the box is in use. Follow my voice is not offered here:
 * the app in front owns the microphone.
 */
class FloatingPrompterService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val container by lazy { (application as TeleprompterApp).container }
    private val windowManager by lazy { getSystemService(WINDOW_SERVICE) as WindowManager }

    private var view: ComposeView? = null
    private var owner: OverlayOwner? = null
    private val params = WindowManager.LayoutParams()

    private val prompter = PrompterState()
    private var title by mutableStateOf("")
    private var text by mutableStateOf("")
    private var words by mutableStateOf<List<ScriptWord>>(emptyList())
    private var shown by mutableStateOf(RecordingSettings())
    private var place = FloatingSettings()

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val scriptId = intent?.getLongExtra(EXTRA_SCRIPT_ID, -1L) ?: -1L
        if (intent?.action == ACTION_STOP || scriptId < 0 || !Settings.canDrawOverlays(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        scope.launch {
            val script = container.scripts.get(scriptId)
            if (script == null || script.text.isBlank()) {
                Toast.makeText(this@FloatingPrompterService, "This script is empty. Write it first.", Toast.LENGTH_LONG).show()
                stopSelf()
                return@launch
            }
            place = container.settings.floatingSettings.first()
            val recording = container.settings.recordingSettings.first()
            shown = recording.copy(
                textSizeSp = place.textSizeSp,
                scrollMode = ScrollMode.FIXED,
                sideMargin = 0.04f,
                // Other apps can be bright and busy, so the box is never lighter than this
                overlayOpacity = recording.overlayOpacity.coerceAtLeast(0.65f)
            )
            title = ScriptRepository.displayTitle(script.title)
            text = script.text
            words = ScriptText.words(script.text)
            prompter.playing = false
            prompter.backToStart()
            showBox()
        }
        return START_NOT_STICKY
    }

    private fun showBox() {
        if (view != null) {
            applyPlace()
            return
        }
        val boxOwner = OverlayOwner()
        val box = ComposeView(this).apply {
            setViewTreeLifecycleOwner(boxOwner)
            setViewTreeViewModelStoreOwner(boxOwner)
            setViewTreeSavedStateRegistryOwner(boxOwner)
            setContent {
                TeleprompterTheme {
                    FloatingBox(
                        title = title,
                        text = text,
                        words = words,
                        prompter = prompter,
                        settings = shown,
                        onSpeedStep = ::changeSpeed,
                        onTextSizeStep = ::changeTextSize,
                        onMove = ::moveBy,
                        onResize = ::resizeBy,
                        onPlaceSettled = ::savePlace,
                        onClose = ::stopSelf
                    )
                }
            }
        }
        @Suppress("DEPRECATION")
        params.type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            WindowManager.LayoutParams.TYPE_PHONE
        }
        // Not focusable: the app underneath keeps the keyboard and the Back key
        params.flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
        params.format = PixelFormat.TRANSLUCENT
        params.gravity = Gravity.TOP or Gravity.START
        placeFromSettings()
        try {
            windowManager.addView(box, params)
        } catch (e: Exception) {
            Toast.makeText(this, "The floating script could not be shown.", Toast.LENGTH_LONG).show()
            stopSelf()
            return
        }
        boxOwner.start()
        view = box
        owner = boxOwner
    }

    private fun screenSize(): Pair<Int, Int> {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = windowManager.currentWindowMetrics.bounds
            return bounds.width() to bounds.height()
        }
        val metrics = resources.displayMetrics
        return metrics.widthPixels to metrics.heightPixels
    }

    private fun smallestSize(): Pair<Int, Int> {
        val density = resources.displayMetrics.density
        val (screenWidth, screenHeight) = screenSize()
        return minOf((MIN_WIDTH_DP * density).roundToInt(), screenWidth) to
            minOf((MIN_HEIGHT_DP * density).roundToInt(), screenHeight)
    }

    /** Turns the saved parts of the screen into pixels for the screen as it is now. */
    private fun placeFromSettings() {
        val (screenWidth, screenHeight) = screenSize()
        val (minWidth, minHeight) = smallestSize()
        params.width = (screenWidth * place.width).roundToInt().coerceIn(minWidth, screenWidth)
        params.height = (screenHeight * place.height).roundToInt().coerceIn(minHeight, screenHeight)
        params.x = ((screenWidth - params.width) * place.x).roundToInt()
        params.y = ((screenHeight - params.height) * place.y).roundToInt()
    }

    private fun applyPlace() {
        val box = view ?: return
        runCatching { windowManager.updateViewLayout(box, params) }
    }

    private fun moveBy(dx: Float, dy: Float) {
        val (screenWidth, screenHeight) = screenSize()
        params.x = (params.x + dx.roundToInt()).coerceIn(0, (screenWidth - params.width).coerceAtLeast(0))
        params.y = (params.y + dy.roundToInt()).coerceIn(0, (screenHeight - params.height).coerceAtLeast(0))
        applyPlace()
    }

    private fun resizeBy(dx: Float, dy: Float) {
        val (screenWidth, screenHeight) = screenSize()
        val (minWidth, minHeight) = smallestSize()
        params.width = (params.width + dx.roundToInt()).coerceIn(minWidth, (screenWidth - params.x).coerceAtLeast(minWidth))
        params.height = (params.height + dy.roundToInt()).coerceIn(minHeight, (screenHeight - params.y).coerceAtLeast(minHeight))
        applyPlace()
    }

    /** Remembers where the box was left, as parts of the screen, so it fits after a rotation too. */
    private fun savePlace() {
        val (screenWidth, screenHeight) = screenSize()
        val freeX = screenWidth - params.width
        val freeY = screenHeight - params.height
        place = place.copy(
            width = params.width.toFloat() / screenWidth,
            height = params.height.toFloat() / screenHeight,
            x = if (freeX > 0) params.x.toFloat() / freeX else 0.5f,
            y = if (freeY > 0) params.y.toFloat() / freeY else 0f
        )
        val saved = place
        scope.launch { container.settings.setFloatingSettings(saved) }
    }

    private fun changeSpeed(step: Int) {
        val speed = (shown.speedWpm + step).coerceIn(ScriptText.MIN_WPM, ScriptText.MAX_WPM)
        shown = shown.copy(speedWpm = speed)
        scope.launch { container.settings.update { it.copy(speedWpm = speed) } }
    }

    private fun changeTextSize(step: Int) {
        val size = (shown.textSizeSp + step).coerceIn(FloatingSettings.TEXT_SIZES)
        shown = shown.copy(textSizeSp = size)
        place = place.copy(textSizeSp = size)
        val saved = place
        scope.launch { container.settings.setFloatingSettings(saved) }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (view != null) {
            placeFromSettings()
            applyPlace()
        }
    }

    override fun onDestroy() {
        view?.let { box -> runCatching { windowManager.removeView(box) } }
        view = null
        owner?.stop()
        owner = null
        scope.cancel()
        super.onDestroy()
    }

    private fun buildNotification(): Notification {
        val manager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Floating script", NotificationManager.IMPORTANCE_LOW)
            )
        }
        val immutable = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), immutable)
        val close = PendingIntent.getService(
            this,
            1,
            Intent(this, FloatingPrompterService::class.java).setAction(ACTION_STOP),
            immutable
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_prompter)
            .setContentTitle("Your script is floating")
            .setContentText("Open your camera or meeting app. Tap here to go back to Teleprompter.")
            .setContentIntent(open)
            .setOngoing(true)
            .addAction(0, "Close", close)
            .build()
    }

    /** The pieces Compose expects from an activity, for a view that lives in a service. */
    private class OverlayOwner : LifecycleOwner, SavedStateRegistryOwner, ViewModelStoreOwner {
        private val registry = LifecycleRegistry(this)
        private val savedState = SavedStateRegistryController.create(this)

        override val lifecycle: Lifecycle get() = registry
        override val savedStateRegistry: SavedStateRegistry get() = savedState.savedStateRegistry
        override val viewModelStore = ViewModelStore()

        init {
            savedState.performRestore(null)
        }

        fun start() {
            registry.currentState = Lifecycle.State.RESUMED
        }

        fun stop() {
            registry.currentState = Lifecycle.State.DESTROYED
            viewModelStore.clear()
        }
    }

    companion object {
        private const val EXTRA_SCRIPT_ID = "script_id"
        private const val ACTION_STOP = "com.prernamittal.teleprompter.floating.STOP"
        private const val CHANNEL_ID = "floating_script"
        private const val NOTIFICATION_ID = 41
        private const val MIN_WIDTH_DP = 300
        private const val MIN_HEIGHT_DP = 150

        /** Shows the script in the floating box. The caller checks the overlay permission first. */
        fun start(context: Context, scriptId: Long) {
            val intent = Intent(context, FloatingPrompterService::class.java).putExtra(EXTRA_SCRIPT_ID, scriptId)
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, FloatingPrompterService::class.java))
        }
    }
}
