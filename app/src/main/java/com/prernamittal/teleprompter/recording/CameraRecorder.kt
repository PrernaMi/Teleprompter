package com.prernamittal.teleprompter.recording

import android.graphics.Bitmap
import android.graphics.SurfaceTexture
import android.opengl.EGLSurface
import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.opengl.GLUtils
import android.opengl.Matrix
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.util.Log
import android.view.Surface
import androidx.camera.core.Preview
import androidx.camera.core.SurfaceRequest
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executor
import java.util.concurrent.TimeUnit
import kotlin.math.abs

/** What one recording is made with. */
data class RecordingRequest(
    val file: File,
    val width: Int,
    val height: Int,
    val frameRate: Int,
    /** Drawn into the bottom right corner of every recorded frame; null for none. */
    val watermark: Bitmap? = null
)

/** What came out of a recording. */
data class RecordingResult(
    val file: File,
    val durationMs: Long,
    val width: Int,
    val height: Int,
    val videoFrames: Int,
    val audioBlocks: Int,
    val firstVideoUs: Long,
    val firstAudioUs: Long,
    val videoEndUs: Long,
    val audioEndUs: Long
)

/**
 * Takes camera frames from CameraX and draws each one twice with OpenGL: once to the screen and,
 * while recording, once to the video encoder. Only the camera picture goes to the encoder, so the
 * script that Compose draws above the preview is never part of the video.
 *
 * The sound track comes from the [SharedMicrophone] this is given. The speech recogniser listens on
 * the same microphone object, which is how both get sound without fighting over the microphone.
 */
class CameraRecorder(private val microphone: SharedMicrophone) {

    private val thread = HandlerThread("CameraRecorder").apply { start() }
    private val handler = Handler(thread.looper)
    private val executor = Executor { handler.post(it) }

    private var egl: EglCore? = null
    private var cameraProgram = 0
    private var overlayProgram = 0
    private val quad: FloatBuffer = floatBuffer(floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f))
    private val quadUv: FloatBuffer = floatBuffer(floatArrayOf(0f, 0f, 1f, 0f, 0f, 1f, 1f, 1f))
    private val texMatrix = FloatArray(16)
    private val mvp = FloatArray(16)

    private var input: CameraInput? = null
    private var previewSurface: EGLSurface? = null
    private var previewWidth = 0
    private var previewHeight = 0
    private var session: Session? = null

    // How the picture is framed. Written from the UI thread, read on the GL thread.
    @Volatile private var outWidth = 1080
    @Volatile private var outHeight = 1920
    @Volatile private var screenRotation = 0

    /** Difference between the camera's clock and System.nanoTime(), found on the first frame. */
    private var cameraClockOffsetNanos = Long.MIN_VALUE

    @Volatile var measuredFps = 0f; private set
    private var fpsWindowStart = 0L
    private var fpsWindowFrames = 0

    /** Called on the GL thread when the camera or encoder cannot go on. */
    @Volatile var onError: ((String) -> Unit)? = null

    /** Size of the camera pictures now arriving, 0 x 0 before the first. */
    @Volatile var cameraBufferSize = FrameSize(0, 0); private set

    init {
        handler.post {
            try {
                egl = EglCore()
                cameraProgram = buildProgram(VERTEX_SHADER, CAMERA_FRAGMENT_SHADER)
                overlayProgram = buildProgram(VERTEX_SHADER, OVERLAY_FRAGMENT_SHADER)
            } catch (e: Exception) {
                Log.e(TAG, "OpenGL did not start", e)
                onError?.invoke("The camera picture could not be set up on this phone.")
            }
        }
    }

    // ---------------------------------------------------------------- camera input

    /** Give this to the CameraX Preview use case. Its target rotation must stay Surface.ROTATION_0. */
    val surfaceProvider = Preview.SurfaceProvider { request -> handler.post { acceptCamera(request) } }

    private class CameraInput(val texture: Int, val surfaceTexture: SurfaceTexture, val surface: Surface) {
        var bufferWidth = 0
        var bufferHeight = 0
        /** Turn needed to see the picture upright with the phone held upright. */
        var uprightRotation = 0
        var mirrored = false
    }

    private fun acceptCamera(request: SurfaceRequest) {
        val core = egl
        if (core == null) {
            request.willNotProvideSurface()
            return
        }
        core.makeNothingCurrent()
        val ids = IntArray(1)
        GLES20.glGenTextures(1, ids, 0)
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, ids[0])
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)

        val surfaceTexture = SurfaceTexture(ids[0])
        surfaceTexture.setDefaultBufferSize(request.resolution.width, request.resolution.height)
        val created = CameraInput(ids[0], surfaceTexture, Surface(surfaceTexture))
        created.bufferWidth = request.resolution.width
        created.bufferHeight = request.resolution.height
        cameraBufferSize = FrameSize(created.bufferWidth, created.bufferHeight)
        cameraClockOffsetNanos = Long.MIN_VALUE

        request.setTransformationInfoListener(executor) { info ->
            created.uprightRotation = info.rotationDegrees
            created.mirrored = info.isMirroring
        }
        surfaceTexture.setOnFrameAvailableListener({ onCameraFrame(created) }, handler)
        input = created
        request.provideSurface(created.surface, executor) {
            // CameraX no longer uses this surface
            if (input === created) input = null
            created.surfaceTexture.setOnFrameAvailableListener(null)
            created.surface.release()
            created.surfaceTexture.release()
            egl?.makeNothingCurrent()
            GLES20.glDeleteTextures(1, intArrayOf(created.texture), 0)
        }
    }

    private fun onCameraFrame(source: CameraInput) {
        val core = egl ?: return
        if (source !== input) return
        val preview = previewSurface
        if (preview != null) core.makeCurrent(preview) else core.makeNothingCurrent()
        try {
            source.surfaceTexture.updateTexImage()
        } catch (e: Exception) {
            return
        }
        source.surfaceTexture.getTransformMatrix(texMatrix)
        val frameNanos = toSystemNanos(source.surfaceTexture.timestamp)
        countFrame(frameNanos)

        if (preview != null) {
            GLES20.glViewport(0, 0, previewWidth, previewHeight)
            GLES20.glClearColor(0f, 0f, 0f, 1f)
            GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
            val box = FrameMath.fitInside(previewWidth, previewHeight, outWidth.toFloat() / outHeight)
            // OpenGL counts rows from the bottom
            GLES20.glViewport(box[0], previewHeight - box[1] - box[3], box[2], box[3])
            drawCamera(source, undoMirror = false)
            core.swapBuffers(preview)
        }

        val active = session ?: return
        val timeUs = active.clock.mediaTimeUs(frameNanos)
        if (timeUs < 0) return
        // A camera that runs faster than asked: leave out the frames in between
        if (active.lastFrameUs >= 0 && timeUs - active.lastFrameUs < active.minFrameGapUs) return
        active.lastFrameUs = timeUs
        if (!core.makeCurrent(active.eglSurface)) return
        GLES20.glViewport(0, 0, active.request.width, active.request.height)
        // A selfie preview is mirrored; the recording is not, so writing in the picture reads correctly
        drawCamera(source, undoMirror = source.mirrored)
        if (active.watermarkTexture != 0) drawWatermark(active)
        core.setPresentationTime(active.eglSurface, timeUs * 1000L)
        if (!core.swapBuffers(active.eglSurface)) {
            Log.w(TAG, "Frame not delivered to the encoder")
        }
    }

    /**
     * Camera time stamps count either from boot including sleep, or from boot without sleep,
     * depending on the phone. The microphone clock uses the second, so camera stamps are moved to it.
     */
    private fun toSystemNanos(cameraNanos: Long): Long {
        if (cameraClockOffsetNanos == Long.MIN_VALUE) {
            val monotonic = System.nanoTime()
            val sinceBoot = SystemClock.elapsedRealtimeNanos()
            cameraClockOffsetNanos = when {
                abs(cameraNanos - monotonic) < ONE_SECOND_NANOS &&
                    abs(cameraNanos - monotonic) <= abs(cameraNanos - sinceBoot) -> 0L
                abs(cameraNanos - sinceBoot) < ONE_SECOND_NANOS -> sinceBoot - monotonic
                // A clock of its own: fall back to "this frame is from now"
                else -> cameraNanos - monotonic
            }
        }
        return cameraNanos - cameraClockOffsetNanos
    }

    private fun countFrame(nowNanos: Long) {
        if (fpsWindowStart == 0L) fpsWindowStart = nowNanos
        fpsWindowFrames++
        val span = nowNanos - fpsWindowStart
        if (span >= ONE_SECOND_NANOS) {
            measuredFps = fpsWindowFrames * 1e9f / span
            fpsWindowStart = nowNanos
            fpsWindowFrames = 0
        }
    }

    // ---------------------------------------------------------------- drawing

    private fun drawCamera(source: CameraInput, undoMirror: Boolean) {
        val sideways = source.uprightRotation % 180 != 0
        val uprightWidth = if (sideways) source.bufferHeight else source.bufferWidth
        val uprightHeight = if (sideways) source.bufferWidth else source.bufferHeight
        val rotation = screenRotation
        val (scaleX, scaleY) = FrameMath.cropScale(uprightWidth, uprightHeight, rotation, outWidth, outHeight)

        Matrix.setIdentityM(mvp, 0)
        Matrix.scaleM(mvp, 0, scaleX, scaleY, 1f)
        Matrix.rotateM(mvp, 0, rotation.toFloat(), 0f, 0f, 1f)
        if (undoMirror) Matrix.scaleM(mvp, 0, -1f, 1f, 1f)

        GLES20.glUseProgram(cameraProgram)
        GLES20.glDisable(GLES20.GL_BLEND)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, source.texture)
        drawQuad(cameraProgram, mvp, texMatrix)
    }

    private fun drawWatermark(active: Session) {
        val frameWidth = active.request.width.toFloat()
        val frameHeight = active.request.height.toFloat()
        // A fifth of the shorter side wide, a small margin from the bottom right corner
        val width = minOf(frameWidth, frameHeight) * 0.22f
        val height = width * active.watermarkAspect
        val margin = minOf(frameWidth, frameHeight) * 0.035f
        val centreX = frameWidth - margin - width / 2f
        val centreY = margin + height / 2f

        Matrix.setIdentityM(mvp, 0)
        Matrix.translateM(mvp, 0, centreX / frameWidth * 2f - 1f, centreY / frameHeight * 2f - 1f, 0f)
        Matrix.scaleM(mvp, 0, width / frameWidth, height / frameHeight, 1f)

        GLES20.glUseProgram(overlayProgram)
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_ALPHA)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, active.watermarkTexture)
        drawQuad(overlayProgram, mvp, FLIP_VERTICAL)
        GLES20.glDisable(GLES20.GL_BLEND)
    }

    private fun drawQuad(program: Int, positionMatrix: FloatArray, textureMatrix: FloatArray) {
        val position = GLES20.glGetAttribLocation(program, "aPosition")
        val uv = GLES20.glGetAttribLocation(program, "aUv")
        GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(program, "uMvp"), 1, false, positionMatrix, 0)
        GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(program, "uTex"), 1, false, textureMatrix, 0)
        GLES20.glUniform1i(GLES20.glGetUniformLocation(program, "sTexture"), 0)
        GLES20.glEnableVertexAttribArray(position)
        GLES20.glVertexAttribPointer(position, 2, GLES20.GL_FLOAT, false, 0, quad)
        GLES20.glEnableVertexAttribArray(uv)
        GLES20.glVertexAttribPointer(uv, 2, GLES20.GL_FLOAT, false, 0, quadUv)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        GLES20.glDisableVertexAttribArray(position)
        GLES20.glDisableVertexAttribArray(uv)
    }

    // ---------------------------------------------------------------- preview and framing

    /**
     * Sets the shape of the picture: [width] x [height] is the recorded frame, [rotation] is how far
     * the screen content is turned from the phone's upright position (0, 90, 180 or 270).
     */
    fun setFrame(width: Int, height: Int, rotation: Int) {
        outWidth = width
        outHeight = height
        screenRotation = rotation
    }

    /** Starts drawing the camera picture on [surface]. */
    fun attachPreview(surface: Surface, width: Int, height: Int) {
        handler.post {
            val core = egl ?: return@post
            previewSurface?.let { core.makeNothingCurrent(); core.releaseSurface(it) }
            previewSurface = null
            try {
                val created = core.createWindowSurface(surface)
                core.makeCurrent(created)
                core.disableVsync()
                previewSurface = created
                previewWidth = width
                previewHeight = height
            } catch (e: Exception) {
                Log.w(TAG, "Preview not attached: ${e.message}")
            }
        }
    }

    /** Stops drawing on the preview surface. Returns only when the surface is no longer touched. */
    fun detachPreview() {
        runOnGlThreadAndWait {
            val core = egl ?: return@runOnGlThreadAndWait
            previewSurface?.let { core.makeNothingCurrent(); core.releaseSurface(it) }
            previewSurface = null
        }
    }

    // ---------------------------------------------------------------- recording

    private class Session(
        val request: RecordingRequest,
        val clock: RecordingClock,
        val writer: Mp4Writer,
        val video: VideoTrackEncoder,
        val audio: AudioTrackEncoder,
        val eglSurface: EGLSurface,
        val watermarkTexture: Int,
        val watermarkAspect: Float
    ) {
        val minFrameGapUs = (1_000_000L / request.frameRate) * 6 / 10
        var lastFrameUs = -1L
    }

    val isRecording: Boolean get() = session != null
    val isPaused: Boolean get() = session?.clock?.isPaused == true

    /** Length of the running recording, pauses left out; 0 when not recording. */
    fun elapsedMs(): Long = session?.clock?.elapsedMs(System.nanoTime()) ?: 0L

    /**
     * Starts recording. The microphone must already be running. Returns an error text, or null
     * when the recording has started. Do not call on the main thread.
     */
    fun start(request: RecordingRequest): String? {
        if (session != null) return "Already recording"
        if (!microphone.isRunning) return "The microphone is not available"
        var error: String? = null
        runOnGlThreadAndWait {
            val core = egl
            if (core == null) {
                error = "The camera picture is not ready"
                return@runOnGlThreadAndWait
            }
            var writer: Mp4Writer? = null
            var video: VideoTrackEncoder? = null
            var audio: AudioTrackEncoder? = null
            try {
                request.file.parentFile?.mkdirs()
                writer = Mp4Writer(request.file)
                video = VideoTrackEncoder(request.width, request.height, request.frameRate, writer)
                val clock = RecordingClock(System.nanoTime())
                audio = AudioTrackEncoder(microphone.sampleRate, clock, writer)
                val eglSurface = core.createWindowSurface(video.inputSurface)
                var texture = 0
                var aspect = 1f
                request.watermark?.let { bitmap ->
                    core.makeCurrent(eglSurface)
                    texture = uploadTexture(bitmap)
                    aspect = bitmap.height.toFloat() / bitmap.width
                }
                session = Session(request, clock, writer, video, audio, eglSurface, texture, aspect)
                microphone.addListener(audio)
            } catch (e: Exception) {
                Log.e(TAG, "Recording did not start", e)
                error = "This phone cannot record ${request.width} × ${request.height} at ${request.frameRate} fps."
                runCatching { audio?.finish() }
                runCatching { video?.finish() }
                runCatching { writer?.finish() }
            }
        }
        return error
    }

    fun pause() {
        session?.clock?.pause(System.nanoTime())
    }

    fun resume() {
        val active = session ?: return
        active.video.requestKeyFrame()
        active.clock.resume(System.nanoTime())
    }

    /** Stops and closes the file. Returns null when nothing usable was recorded. Do not call on the main thread. */
    fun stop(): RecordingResult? {
        var ending: Session? = null
        runOnGlThreadAndWait {
            ending = session
            session = null
            val active = ending ?: return@runOnGlThreadAndWait
            val core = egl ?: return@runOnGlThreadAndWait
            core.makeNothingCurrent()
            if (active.watermarkTexture != 0) GLES20.glDeleteTextures(1, intArrayOf(active.watermarkTexture), 0)
            core.releaseSurface(active.eglSurface)
        }
        val active = ending ?: return null
        val durationMs = active.clock.elapsedMs(System.nanoTime())
        microphone.removeListener(active.audio)
        active.audio.finish()
        active.video.finish()
        val writer = active.writer
        if (!writer.finish()) return null
        return RecordingResult(
            file = active.request.file,
            durationMs = maxOf(writer.videoEndUs, writer.audioEndUs).coerceAtLeast(0L) / 1000L,
            width = active.request.width,
            height = active.request.height,
            videoFrames = writer.videoSamples,
            audioBlocks = writer.audioSamples,
            firstVideoUs = writer.firstVideoUs,
            firstAudioUs = writer.firstAudioUs,
            videoEndUs = writer.videoEndUs,
            audioEndUs = writer.audioEndUs
        ).also { Log.i(TAG, "Recorded ${durationMs} ms: $it") }
    }

    /** Frees everything. The object cannot be used afterwards. */
    fun release() {
        if (session != null) stop()
        runOnGlThreadAndWait {
            val core = egl ?: return@runOnGlThreadAndWait
            previewSurface?.let { core.makeNothingCurrent(); core.releaseSurface(it) }
            previewSurface = null
            core.makeNothingCurrent()
            GLES20.glDeleteProgram(cameraProgram)
            GLES20.glDeleteProgram(overlayProgram)
            core.release()
            egl = null
        }
        thread.quitSafely()
    }

    private fun runOnGlThreadAndWait(block: () -> Unit) {
        if (Thread.currentThread() === thread) {
            block()
            return
        }
        if (!thread.isAlive) return
        val done = CountDownLatch(1)
        val posted = handler.post {
            try {
                block()
            } finally {
                done.countDown()
            }
        }
        if (posted) done.await(5, TimeUnit.SECONDS)
    }

    private fun uploadTexture(bitmap: Bitmap): Int {
        val ids = IntArray(1)
        GLES20.glGenTextures(1, ids, 0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, ids[0])
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        // Android bitmaps already hold colour multiplied by alpha, which the blend mode expects
        GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bitmap, 0)
        return ids[0]
    }

    private fun buildProgram(vertexSource: String, fragmentSource: String): Int {
        fun compile(type: Int, source: String): Int {
            val shader = GLES20.glCreateShader(type)
            GLES20.glShaderSource(shader, source)
            GLES20.glCompileShader(shader)
            val status = IntArray(1)
            GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, status, 0)
            check(status[0] != 0) { "Shader error: ${GLES20.glGetShaderInfoLog(shader)}" }
            return shader
        }
        val program = GLES20.glCreateProgram()
        GLES20.glAttachShader(program, compile(GLES20.GL_VERTEX_SHADER, vertexSource))
        GLES20.glAttachShader(program, compile(GLES20.GL_FRAGMENT_SHADER, fragmentSource))
        GLES20.glLinkProgram(program)
        val status = IntArray(1)
        GLES20.glGetProgramiv(program, GLES20.GL_LINK_STATUS, status, 0)
        check(status[0] != 0) { "Program error: ${GLES20.glGetProgramInfoLog(program)}" }
        return program
    }

    private companion object {
        const val TAG = "CameraRecorder"
        const val ONE_SECOND_NANOS = 1_000_000_000L

        /** Bitmaps are stored top row first, OpenGL textures bottom row first. */
        val FLIP_VERTICAL = floatArrayOf(
            1f, 0f, 0f, 0f,
            0f, -1f, 0f, 0f,
            0f, 0f, 1f, 0f,
            0f, 1f, 0f, 1f
        )

        const val VERTEX_SHADER = """
            uniform mat4 uMvp;
            uniform mat4 uTex;
            attribute vec4 aPosition;
            attribute vec4 aUv;
            varying vec2 vUv;
            void main() {
                gl_Position = uMvp * aPosition;
                vUv = (uTex * aUv).xy;
            }
        """

        const val CAMERA_FRAGMENT_SHADER = """
            #extension GL_OES_EGL_image_external : require
            precision mediump float;
            varying vec2 vUv;
            uniform samplerExternalOES sTexture;
            void main() {
                gl_FragColor = texture2D(sTexture, vUv);
            }
        """

        const val OVERLAY_FRAGMENT_SHADER = """
            precision mediump float;
            varying vec2 vUv;
            uniform sampler2D sTexture;
            void main() {
                gl_FragColor = texture2D(sTexture, vUv);
            }
        """

        fun floatBuffer(values: FloatArray): FloatBuffer =
            ByteBuffer.allocateDirect(values.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
                put(values)
                position(0)
            }
    }
}
