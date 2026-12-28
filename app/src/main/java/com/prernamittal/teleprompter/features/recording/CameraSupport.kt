package com.prernamittal.teleprompter.features.recording

import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.graphics.SurfaceTexture
import android.hardware.camera2.CameraCharacteristics
import android.hardware.display.DisplayManager
import android.util.Range
import android.util.Size
import android.view.Surface
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.WindowManager
import androidx.annotation.OptIn
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.CameraInfo
import androidx.camera.core.CameraSelector
import androidx.camera.core.CameraState
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.prernamittal.teleprompter.recording.CameraRecorder
import com.prernamittal.teleprompter.recording.FrameResolution
import com.prernamittal.teleprompter.recording.VideoTrackEncoder
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

fun Context.findActivity(): Activity? {
    var current: Context? = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return null
}

/** The surface the camera picture is drawn on. The script is drawn above it by Compose. */
@Composable
fun CameraPreview(recorder: CameraRecorder, modifier: Modifier = Modifier) {
    AndroidView(
        modifier = modifier,
        factory = { context ->
            SurfaceView(context).apply {
                holder.addCallback(object : SurfaceHolder.Callback {
                    override fun surfaceCreated(holder: SurfaceHolder) = Unit

                    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
                        recorder.attachPreview(holder.surface, width, height)
                    }

                    override fun surfaceDestroyed(holder: SurfaceHolder) {
                        recorder.detachPreview()
                    }
                })
            }
        }
    )
}

/** How far the screen content is turned from the phone's upright position: 0, 90, 180 or 270. */
@Composable
fun rememberScreenRotation(): Int {
    val view = LocalView.current
    val context = LocalContext.current
    fun read(): Int = when (view.display?.rotation ?: Surface.ROTATION_0) {
        Surface.ROTATION_90 -> 90
        Surface.ROTATION_180 -> 180
        Surface.ROTATION_270 -> 270
        else -> 0
    }
    var rotation by remember { mutableIntStateOf(read()) }
    DisposableEffect(view) {
        val manager = context.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
        // Also fires when the phone is turned upside down, which is not a configuration change
        val listener = object : DisplayManager.DisplayListener {
            override fun onDisplayAdded(displayId: Int) = Unit
            override fun onDisplayRemoved(displayId: Int) = Unit
            override fun onDisplayChanged(displayId: Int) {
                rotation = read()
            }
        }
        manager.registerDisplayListener(listener, null)
        rotation = read()
        onDispose { manager.unregisterDisplayListener(listener) }
    }
    return rotation
}

/**
 * While this is on screen: the display stays on, the system bars are hidden, and the screen may turn with the phone unless
 * [lockRotation] is set (during a recording, so the picture does not flip half way).
 */
@Composable
fun RecordingWindowMode(lockRotation: Boolean) {
    val activity = LocalContext.current.findActivity()
    DisposableEffect(activity) {
        val window = activity?.window
        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        // The camera gets the whole screen; a swipe from the edge brings the system bars back for a moment
        val bars = window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        bars?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        bars?.hide(WindowInsetsCompat.Type.systemBars())
        onDispose {
            bars?.show(WindowInsetsCompat.Type.systemBars())
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }
    }
    LaunchedEffect(activity, lockRotation) {
        activity?.requestedOrientation = if (lockRotation) {
            ActivityInfo.SCREEN_ORIENTATION_LOCKED
        } else {
            ActivityInfo.SCREEN_ORIENTATION_FULL_USER
        }
    }
}

/**
 * Opens the camera and sends its pictures to [recorder] for as long as this is on screen and the
 * app is in the foreground. [onProblem] gets a text when the camera cannot be used, or null when
 * it works again; [retryKey] opens the camera again when it changes.
 */
@Composable
fun CameraBinding(
    recorder: CameraRecorder,
    frontCamera: Boolean,
    resolution: FrameResolution,
    frameRate: Int,
    retryKey: Int,
    onAbilities: (CameraAbilities) -> Unit,
    onProblem: (String?) -> Unit,
    onCameraLost: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val reportAbilities by rememberUpdatedState(onAbilities)
    val reportProblem by rememberUpdatedState(onProblem)
    val reportLost by rememberUpdatedState(onCameraLost)

    LaunchedEffect(frontCamera, resolution, frameRate, retryKey, lifecycleOwner) {
        val provider = try {
            awaitCameraProvider(context)
        } catch (e: Exception) {
            reportProblem("The camera could not be started on this phone.")
            return@LaunchedEffect
        }
        val wanted = if (frontCamera) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
        val other = if (frontCamera) CameraSelector.DEFAULT_BACK_CAMERA else CameraSelector.DEFAULT_FRONT_CAMERA
        val selector = when {
            runCatching { provider.hasCamera(wanted) }.getOrDefault(false) -> wanted
            runCatching { provider.hasCamera(other) }.getOrDefault(false) -> other
            else -> {
                reportProblem("This phone has no camera the app can use.")
                return@LaunchedEffect
            }
        }
        val longSide = resolution.shortSide * 16 / 9
        val preview = Preview.Builder()
            // Fixed on purpose: the recorder turns the picture itself, see CameraRecorder.setFrame
            .setTargetRotation(Surface.ROTATION_0)
            .setTargetFrameRate(Range(frameRate, frameRate))
            .setResolutionSelector(
                ResolutionSelector.Builder()
                    .setAspectRatioStrategy(AspectRatioStrategy.RATIO_16_9_FALLBACK_AUTO_STRATEGY)
                    .setResolutionStrategy(
                        ResolutionStrategy(
                            Size(longSide, resolution.shortSide),
                            ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER
                        )
                    )
                    .build()
            )
            .build()
        preview.surfaceProvider = recorder.surfaceProvider
        try {
            provider.unbindAll()
            val camera = provider.bindToLifecycle(lifecycleOwner, selector, preview)
            reportAbilities(abilitiesOf(camera.cameraInfo))
            reportProblem(null)
            camera.cameraInfo.cameraState.observe(lifecycleOwner) { state ->
                val error = state.error
                if (error != null) {
                    reportProblem(cameraErrorText(error.code))
                    if (error.type == CameraState.ErrorType.CRITICAL) reportLost()
                } else if (state.type == CameraState.Type.OPEN) {
                    reportProblem(null)
                }
            }
        } catch (e: Exception) {
            reportProblem("The camera could not be opened. Close other camera apps and try again.")
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { ProcessCameraProvider.getInstance(context).get().unbindAll() }
        }
    }
}

private suspend fun awaitCameraProvider(context: Context): ProcessCameraProvider =
    suspendCancellableCoroutine { continuation ->
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({
            try {
                continuation.resume(future.get())
            } catch (e: Exception) {
                continuation.cancel(e)
            }
        }, ContextCompat.getMainExecutor(context))
    }

@OptIn(ExperimentalCamera2Interop::class)
private fun abilitiesOf(info: CameraInfo): CameraAbilities {
    val sizes = try {
        Camera2CameraInfo.from(info)
            .getCameraCharacteristic(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
            ?.getOutputSizes(SurfaceTexture::class.java)
            ?.toList()
            .orEmpty()
    } catch (e: Exception) {
        emptyList()
    }
    val has4k = sizes.any { it.width >= 3840 && it.height >= 2160 } && VideoTrackEncoder.canEncode(3840, 2160, 30)
    val has60 = runCatching { info.supportedFrameRateRanges.any { it.lower >= 60 } }.getOrDefault(false) &&
        VideoTrackEncoder.canEncode(1920, 1080, 60)
    return CameraAbilities(supports4k = has4k, supports60fps = has60)
}

private fun cameraErrorText(code: Int): String = when (code) {
    CameraState.ERROR_CAMERA_IN_USE, CameraState.ERROR_MAX_CAMERAS_IN_USE ->
        "The camera is in use by another app. Close that app and try again."
    CameraState.ERROR_CAMERA_DISABLED ->
        "The camera is turned off on this phone, for example by a work policy or a privacy switch."
    CameraState.ERROR_DO_NOT_DISTURB_MODE_ENABLED ->
        "The camera cannot be used while Do Not Disturb is on."
    else -> "The camera stopped working. Try again."
}
