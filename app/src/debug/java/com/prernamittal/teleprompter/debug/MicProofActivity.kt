package com.prernamittal.teleprompter.debug

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.util.Range
import android.util.Size
import android.view.Surface
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat
import com.prernamittal.teleprompter.recording.CameraRecorder
import com.prernamittal.teleprompter.recording.RecordingRequest
import com.prernamittal.teleprompter.recording.SharedMicrophone
import com.prernamittal.teleprompter.speech.SpeechListener
import com.prernamittal.teleprompter.speech.SpeechModelFiles
import java.io.File
import java.io.FileOutputStream
import kotlin.concurrent.thread

/**
 * Debug builds only. Records for a set time with ONE microphone reader feeding both the video's
 * sound track and the speech model, then reads the file back and logs what is in it.
 *
 *   adb shell am start -n com.prernamittal.teleprompter/.debug.MicProofActivity \
 *       --ei seconds 300 --ez front true --ei width 1080 --ei height 1920 --ei fps 30
 *   adb logcat -s MicProof
 *
 * The speech model is read from Android/data/<package>/files/proof-model if it is there.
 */
class MicProofActivity : ComponentActivity() {
    private val microphone by lazy {
        SharedMicrophone(sources = intArrayOf(intent.getIntExtra("source", android.media.MediaRecorder.AudioSource.CAMCORDER)))
    }
    private lateinit var recorder: CameraRecorder
    private var speech: SpeechListener? = null
    private val main = Handler(Looper.getMainLooper())
    private var volumeBefore = -1
    private var player: android.media.MediaPlayer? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val granted = listOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO).all {
            ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED
        }
        if (!granted) {
            Log.e(TAG, "Grant CAMERA and RECORD_AUDIO first (adb shell pm grant)")
            finish()
            return
        }
        val seconds = intent.getIntExtra("seconds", 20)
        val front = intent.getBooleanExtra("front", true)
        val width = intent.getIntExtra("width", 1080)
        val height = intent.getIntExtra("height", 1920)
        val fps = intent.getIntExtra("fps", 30)
        val rotation = intent.getIntExtra("rotation", 0)

        File(getExternalFilesDir(null), "proof-log.txt").delete()
        recorder = CameraRecorder(microphone)
        recorder.onError = { Log.e(TAG, "Recorder error: $it") }
        recorder.setFrame(width, height, rotation)

        val view = SurfaceView(this)
        setContentView(view)
        view.holder.addCallback(object : SurfaceHolder.Callback {
            override fun surfaceCreated(holder: SurfaceHolder) = Unit
            override fun surfaceChanged(holder: SurfaceHolder, format: Int, w: Int, h: Int) {
                recorder.attachPreview(holder.surface, w, h)
            }
            override fun surfaceDestroyed(holder: SurfaceHolder) = recorder.detachPreview()
        })

        val providerFuture = ProcessCameraProvider.getInstance(this)
        providerFuture.addListener({
            val provider = providerFuture.get()
            val longSide = maxOf(width, height)
            val shortSide = minOf(width, height)
            val preview = Preview.Builder()
                .setTargetRotation(Surface.ROTATION_0)
                .setTargetFrameRate(Range(fps, fps))
                .setResolutionSelector(
                    ResolutionSelector.Builder()
                        .setAspectRatioStrategy(AspectRatioStrategy.RATIO_16_9_FALLBACK_AUTO_STRATEGY)
                        .setResolutionStrategy(
                            ResolutionStrategy(
                                Size(longSide.coerceAtLeast(shortSide * 16 / 9), shortSide),
                                ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER
                            )
                        )
                        .build()
                )
                .build()
            preview.surfaceProvider = recorder.surfaceProvider
            provider.unbindAll()
            provider.bindToLifecycle(
                this,
                if (front) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA,
                preview
            )
            main.postDelayed({ begin(seconds, width, height, fps) }, 1500)
        }, ContextCompat.getMainExecutor(this))
    }

    private fun begin(seconds: Int, width: Int, height: Int, fps: Int) {
        if (!microphone.start()) {
            Log.e(TAG, "Microphone: ${microphone.lastError}")
            return
        }
        val modelDir = File(getExternalFilesDir(null), "proof-model")
        val files = SpeechModelFiles(
            File(modelDir, "encoder.onnx"), File(modelDir, "decoder.onnx"),
            File(modelDir, "joiner.onnx"), File(modelDir, "tokens.txt")
        )
        if (files.allPresent) {
            speech = SpeechListener(files, microphone.sampleRate) { words ->
                note("heard: ${words.joinToString(" ")}")
            }.also { microphone.addListener(it) }
            note("Speech model attached to the same microphone")
        } else {
            note("No speech model in $modelDir: recording without recognition")
        }

        // Loudest sample heard, to show the microphone is live
        var peak = 0
        microphone.addListener { samples, count, _ ->
            for (i in 0 until count) peak = maxOf(peak, kotlin.math.abs(samples[i].toInt()))
        }
        // Optional: play a spoken test file through the phone's own speaker, so the microphone hears speech
        val spoken = File(getExternalFilesDir(null), "speech.wav")
        if (spoken.isFile && intent.getBooleanExtra("play", true)) {
            // Media volume to 60% for the test, put back when the screen closes
            val audio = getSystemService(AUDIO_SERVICE) as android.media.AudioManager
            volumeBefore = audio.getStreamVolume(android.media.AudioManager.STREAM_MUSIC)
            note("Media volume was $volumeBefore of ${audio.getStreamMaxVolume(android.media.AudioManager.STREAM_MUSIC)}")
            audio.setStreamVolume(
                android.media.AudioManager.STREAM_MUSIC,
                audio.getStreamMaxVolume(android.media.AudioManager.STREAM_MUSIC) * 6 / 10, 0
            )
            main.postDelayed({
                runCatching {
                    player = android.media.MediaPlayer().apply {
                        setDataSource(spoken.absolutePath)
                        prepare()
                        start()
                    }
                }.onFailure { note("Could not play the test speech: ${it.message}") }
            }, 3000)
        }

        val file = File(getExternalFilesDir(null), "proof.mp4")
        thread {
            val error = recorder.start(RecordingRequest(file, width, height, fps, makeWatermark()))
            if (error != null) {
                Log.e(TAG, "Start failed: $error")
                return@thread
            }
            note("Recording $seconds s, camera pictures ${recorder.cameraBufferSize}")
            var waited = 0
            while (waited < seconds) {
                Thread.sleep(1000)
                waited++
                if (waited % 30 == 0) {
                    note(
                        "t=$waited s fps=${"%.1f".format(recorder.measuredFps)} " +
                            "audioDrift=${"%.2f".format(microphone.maxDriftMs)} ms resyncs=${microphone.resyncCount} " +
                            "speechLoad=${loadText()} skipped=${speech?.skippedBlocks}"
                    )
                }
            }
            val result = recorder.stop()
            speech?.let { microphone.removeListener(it); it.close() }
            microphone.stop()
            note("RESULT $result")
            note(
                "MIC maxDrift=${"%.2f".format(microphone.maxDriftMs)} ms resyncs=${microphone.resyncCount} " +
                    "error=${microphone.lastError}"
            )
            note(
                "SPEECH load=${loadText()} sound=${"%.1f".format(speech?.soundSeconds ?: 0.0)} s " +
                    "skippedBlocks=${speech?.skippedBlocks} failure=${speech?.failure}"
            )
            note("TRANSCRIPT ${speech?.transcript}")
            note("MIC peak=$peak of 32767")
            if (spoken.isFile && files.allPresent) recogniseFile(spoken, files)
            if (result != null) inspect(result.file)
            note("DONE")
            main.post { finish() }
        }
    }

    /** Sends a 48 kHz mono WAV file through the recogniser as if it came from the microphone. */
    private fun recogniseFile(wav: File, files: SpeechModelFiles) {
        val bytes = wav.readBytes()
        var start = 12
        while (start + 8 < bytes.size && String(bytes, start, 4) != "data") {
            val size = java.nio.ByteBuffer.wrap(bytes, start + 4, 4).order(java.nio.ByteOrder.LITTLE_ENDIAN).int
            start += 8 + size
        }
        start += 8
        val shorts = java.nio.ByteBuffer.wrap(bytes, start, bytes.size - start)
            .order(java.nio.ByteOrder.LITTLE_ENDIAN).asShortBuffer()
        val listener = SpeechListener(files, 48_000) { }
        val block = ShortArray(960)
        while (shorts.remaining() >= block.size) {
            shorts.get(block)
            listener.onSamples(block, block.size, 0L)
            Thread.sleep(2) // ten times faster than speech, without overflowing the queue
        }
        repeat(100) { listener.onSamples(ShortArray(960), 960, 0L); Thread.sleep(2) }
        Thread.sleep(1500)
        note("TRANSCRIPT_FROM_FILE ${listener.transcript}")
        listener.close()
    }

    /** Some phones hide ordinary log lines, so everything also goes to proof-log.txt. */
    private fun note(text: String) {
        Log.i(TAG, text)
        runCatching { File(getExternalFilesDir(null), "proof-log.txt").appendText(text + "\n") }
    }

    private fun loadText(): String {
        val listener = speech ?: return "none"
        if (listener.soundSeconds <= 0) return "0"
        return "%.2f".format(listener.computeSeconds / listener.soundSeconds)
    }

    private fun makeWatermark(): Bitmap {
        val bitmap = Bitmap.createBitmap(400, 100, Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bitmap)
        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xCCFFFFFF.toInt()
            textSize = 56f
        }
        canvas.drawText("Teleprompter", 10f, 70f, paint)
        return bitmap
    }

    /** Reads the finished file back the way a player would and logs each track's timing. */
    private fun inspect(file: File) {
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(file.absolutePath)
            for (track in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(track)
                val mime = format.getString(MediaFormat.KEY_MIME)
                extractor.selectTrack(track)
                var count = 0
                var first = -1L
                var last = -1L
                var maxGap = 0L
                while (true) {
                    val time = extractor.sampleTime
                    if (time < 0) break
                    if (first < 0) first = time
                    if (last >= 0) maxGap = maxOf(maxGap, time - last)
                    last = time
                    count++
                    if (!extractor.advance()) break
                }
                extractor.unselectTrack(track)
                note(
                    "TRACK $mime samples=$count firstUs=$first lastUs=$last maxGapUs=$maxGap " +
                        "durationUs=${if (format.containsKey(MediaFormat.KEY_DURATION)) format.getLong(MediaFormat.KEY_DURATION) else -1} " +
                        "format=$format"
                )
            }
            note("FILE ${file.absolutePath} bytes=${file.length()}")
        } catch (e: Exception) {
            Log.e(TAG, "Could not read the file back", e)
        } finally {
            extractor.release()
        }
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(file.absolutePath)
            retriever.getFrameAtTime(2_000_000L)?.let { frame ->
                FileOutputStream(File(getExternalFilesDir(null), "proof-frame.jpg")).use {
                    frame.compress(Bitmap.CompressFormat.JPEG, 80, it)
                }
                note("FRAME ${frame.width} x ${frame.height}")
            }
        } catch (e: Exception) {
            Log.e(TAG, "No frame", e)
        } finally {
            retriever.release()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        player?.release()
        if (volumeBefore >= 0) {
            (getSystemService(AUDIO_SERVICE) as android.media.AudioManager)
                .setStreamVolume(android.media.AudioManager.STREAM_MUSIC, volumeBefore, 0)
        }
        if (::recorder.isInitialized) recorder.release()
        microphone.stop()
    }

    private companion object {
        const val TAG = "MicProof"
    }
}
