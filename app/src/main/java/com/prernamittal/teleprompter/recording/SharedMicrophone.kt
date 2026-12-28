package com.prernamittal.teleprompter.recording

import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTimestamp
import android.media.MediaRecorder
import android.os.Process
import android.util.Log
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.math.abs

/**
 * The app's only microphone reader. Android does not let two recorders share the microphone
 * reliably, so the video's sound track and the speech recogniser both listen here instead of
 * opening the microphone themselves.
 *
 * Every block of samples is stamped with the time it was captured, on the same clock the camera
 * frames use, see [RecordingClock].
 */
class SharedMicrophone(
    val sampleRate: Int = 48_000,
    private val sources: IntArray = intArrayOf(MediaRecorder.AudioSource.CAMCORDER, MediaRecorder.AudioSource.MIC),
    /**
     * For testing only: a WAV file (mono, 16-bit, [sampleRate]) that is played to the listeners in
     * place of the microphone, followed by silence. Lets voice following be tested without sound.
     */
    private val testSound: File? = null
) {

    fun interface Listener {
        /** [samples] is reused after this returns: copy what must be kept. Called on the mic thread. */
        fun onSamples(samples: ShortArray, count: Int, captureNanos: Long)
    }

    private val listeners = CopyOnWriteArrayList<Listener>()
    private val lock = Any()
    private var thread: Thread? = null
    @Volatile private var running = false

    /** Largest gap seen between the sample counter and the system clock, in milliseconds. */
    @Volatile var maxDriftMs = 0.0; private set
    /** Times the sample clock had to be set again because it had moved too far from the system clock. */
    @Volatile var resyncCount = 0; private set
    @Volatile var lastError: String? = null; private set

    val isRunning: Boolean get() = running

    fun addListener(listener: Listener) {
        listeners.addIfAbsent(listener)
    }

    fun removeListener(listener: Listener) {
        listeners.remove(listener)
    }

    /** Starts reading. Needs the RECORD_AUDIO permission. Returns false when the microphone is not available. */
    @SuppressLint("MissingPermission")
    fun start(): Boolean = synchronized(lock) { startLocked() }

    @SuppressLint("MissingPermission")
    private fun startLocked(): Boolean {
        if (running) return true
        if (testSound != null && testSound.isFile) {
            running = true
            lastError = null
            thread = Thread({ playFileLoop(testSound) }, "SharedMicrophoneTest").also { it.start() }
            return true
        }
        val minBytes = AudioRecord.getMinBufferSize(sampleRate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        if (minBytes <= 0) {
            lastError = "This phone cannot record at $sampleRate Hz"
            return false
        }
        // Room for about 200 ms, so a short stall of the reading thread loses nothing
        val bufferBytes = maxOf(minBytes * 2, sampleRate * 2 / 5)
        val record = openRecorder(bufferBytes) ?: return false
        try {
            record.startRecording()
        } catch (e: Exception) {
            record.release()
            lastError = "Microphone did not start: ${e.message}"
            return false
        }
        if (record.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
            record.release()
            lastError = "The microphone is in use by another app"
            return false
        }
        running = true
        maxDriftMs = 0.0
        resyncCount = 0
        lastError = null
        thread = Thread({ readLoop(record) }, "SharedMicrophone").also { it.start() }
        return true
    }

    fun stop() {
        val toJoin: Thread?
        synchronized(lock) {
            if (!running) return
            running = false
            toJoin = thread
            thread = null
        }
        runCatching { toJoin?.join(1500) }
    }

    @SuppressLint("MissingPermission")
    private fun openRecorder(bufferBytes: Int): AudioRecord? {
        // CAMCORDER picks the microphone that points the same way as the camera; MIC is the fallback
        for (source in sources) {
            val record = try {
                AudioRecord(source, sampleRate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, bufferBytes)
            } catch (e: Exception) {
                null
            }
            if (record != null && record.state == AudioRecord.STATE_INITIALIZED) return record
            record?.release()
        }
        lastError = "Microphone could not be opened"
        return null
    }

    /** Sends the test file to the listeners at the speed a microphone would, then silence. */
    private fun playFileLoop(file: File) {
        val bytes = runCatching { file.readBytes() }.getOrDefault(ByteArray(0))
        // The samples start after the "data" chunk header
        var offset = 12
        var dataStart = bytes.size
        while (offset + 8 <= bytes.size) {
            val name = String(bytes, offset, 4, Charsets.US_ASCII)
            val size = ByteBuffer.wrap(bytes, offset + 4, 4).order(ByteOrder.LITTLE_ENDIAN).int
            if (name == "data") {
                dataStart = offset + 8
                break
            }
            offset += 8 + size + (size and 1)
        }
        val block = ShortArray(sampleRate / 50)
        val nanosPerBlock = 20_000_000L
        val started = System.nanoTime()
        var blockIndex = 0L
        var position = dataStart
        try {
            while (running) {
                for (i in block.indices) {
                    block[i] = if (position + 1 < bytes.size) {
                        ((bytes[position + 1].toInt() shl 8) or (bytes[position].toInt() and 0xFF)).toShort()
                    } else {
                        0
                    }
                    position += 2
                }
                val captureNanos = started + blockIndex * nanosPerBlock
                for (listener in listeners) runCatching { listener.onSamples(block, block.size, captureNanos) }
                blockIndex++
                val waitNanos = started + blockIndex * nanosPerBlock - System.nanoTime()
                if (waitNanos > 0) Thread.sleep(waitNanos / 1_000_000, (waitNanos % 1_000_000).toInt())
            }
        } catch (e: InterruptedException) {
            // Stopping
        } finally {
            running = false
        }
    }

    private fun readLoop(record: AudioRecord) {
        Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO)
        val block = ShortArray(sampleRate / 50) // 20 ms
        val stamp = AudioTimestamp()
        val nanosPerFrame = 1_000_000_000.0 / sampleRate

        var framesRead = 0L
        // The clock model: frame number [anchorFrame] was captured at [anchorNanos]
        var anchorFrame = 0L
        var anchorNanos = 0L
        var anchored = false
        var blocksSinceCheck = 0

        try {
            while (running) {
                val count = record.read(block, 0, block.size)
                if (count <= 0) {
                    if (count == AudioRecord.ERROR_DEAD_OBJECT || count == AudioRecord.ERROR_INVALID_OPERATION) {
                        lastError = "Microphone stopped (code $count)"
                        break
                    }
                    continue
                }
                val firstFrame = framesRead
                framesRead += count

                // About once a second, compare the sample counter with the system clock
                if (!anchored || ++blocksSinceCheck >= 50) {
                    blocksSinceCheck = 0
                    val measured = if (
                        record.getTimestamp(stamp, AudioTimestamp.TIMEBASE_MONOTONIC) == AudioRecord.SUCCESS &&
                        stamp.nanoTime > 0
                    ) {
                        stamp.nanoTime + ((firstFrame - stamp.framePosition) * nanosPerFrame).toLong()
                    } else if (!anchored) {
                        // No hardware time stamp: the block ended about now
                        System.nanoTime() - (count * nanosPerFrame).toLong()
                    } else {
                        -1L
                    }
                    if (measured >= 0) {
                        if (!anchored) {
                            anchorFrame = firstFrame
                            anchorNanos = measured
                            anchored = true
                        } else {
                            val modelled = anchorNanos + ((firstFrame - anchorFrame) * nanosPerFrame).toLong()
                            val driftMs = (measured - modelled) / 1_000_000.0
                            if (abs(driftMs) > abs(maxDriftMs)) maxDriftMs = driftMs
                            if (abs(driftMs) > RESYNC_ABOVE_MS) {
                                // Samples were lost or the audio clock runs off: follow the system clock
                                anchorFrame = firstFrame
                                anchorNanos = measured
                                resyncCount++
                                Log.w(TAG, "Audio clock moved ${"%.1f".format(driftMs)} ms, set again")
                            }
                        }
                    }
                }

                val captureNanos = anchorNanos + ((firstFrame - anchorFrame) * nanosPerFrame).toLong()
                for (listener in listeners) {
                    try {
                        listener.onSamples(block, count, captureNanos)
                    } catch (e: Exception) {
                        Log.w(TAG, "A microphone listener failed: ${e.message}")
                    }
                }
            }
        } finally {
            running = false
            runCatching { record.stop() }
            record.release()
        }
    }

    private companion object {
        const val TAG = "SharedMicrophone"
        const val RESYNC_ABOVE_MS = 40.0
    }
}
