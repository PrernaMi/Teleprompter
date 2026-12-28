package com.prernamittal.teleprompter.recording

import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.util.Log
import java.nio.ByteOrder

/**
 * Encodes microphone samples to AAC for the video file. It listens on the [SharedMicrophone], so it
 * runs on the microphone thread; AAC encoding is light enough for that.
 */
class AudioTrackEncoder(
    private val sampleRate: Int,
    private val clock: RecordingClock,
    private val writer: Mp4Writer
) : SharedMicrophone.Listener {

    private val codec: MediaCodec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
    private val info = MediaCodec.BufferInfo()
    private val lock = Any()
    private var finished = false
    private var lastQueuedUs = -1L

    init {
        val format = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, sampleRate, 1).apply {
            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            setInteger(MediaFormat.KEY_BIT_RATE, 128_000)
            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16_384)
        }
        codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        codec.start()
    }

    override fun onSamples(samples: ShortArray, count: Int, captureNanos: Long) {
        synchronized(lock) { encode(samples, count, captureNanos) }
    }

    private fun encode(samples: ShortArray, count: Int, captureNanos: Long) {
        if (finished) return
        val startUs = clock.mediaTimeUs(captureNanos)
        if (startUs < 0) return // before the start, or paused
        var offset = 0
        var attempts = 0
        while (offset < count && attempts < 50) {
            val index = codec.dequeueInputBuffer(10_000)
            if (index < 0) {
                attempts++
                drain(false)
                continue
            }
            val buffer = codec.getInputBuffer(index) ?: continue
            buffer.clear()
            buffer.order(ByteOrder.nativeOrder())
            val shorts = buffer.asShortBuffer()
            val part = minOf(count - offset, shorts.remaining())
            shorts.put(samples, offset, part)
            var timeUs = startUs + offset * 1_000_000L / sampleRate
            if (timeUs <= lastQueuedUs) timeUs = lastQueuedUs + 1
            lastQueuedUs = timeUs
            codec.queueInputBuffer(index, 0, part * 2, timeUs, 0)
            offset += part
        }
        drain(false)
    }

    private fun drain(untilEnd: Boolean) {
        var idleRounds = 0
        while (true) {
            val index = codec.dequeueOutputBuffer(info, if (untilEnd) 10_000 else 0)
            when {
                index == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                    if (!untilEnd || ++idleRounds > 200) return
                }
                index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> writer.setAudioFormat(codec.outputFormat)
                index >= 0 -> {
                    val data = codec.getOutputBuffer(index)
                    val isConfig = info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0
                    if (data != null && !isConfig && info.size > 0) writer.writeAudio(data, info)
                    codec.releaseOutputBuffer(index, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return
                }
            }
        }
    }

    /** Flushes what is still inside the encoder and frees it. */
    fun finish() {
        synchronized(lock) { finishLocked() }
    }

    private fun finishLocked() {
        if (finished) return
        finished = true
        try {
            var index = -1
            var attempts = 0
            while (index < 0 && attempts++ < 100) index = codec.dequeueInputBuffer(10_000)
            if (index >= 0) {
                codec.queueInputBuffer(index, 0, 0, lastQueuedUs + 1, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                drain(true)
            }
        } catch (e: Exception) {
            Log.w("AudioTrackEncoder", "Sound track not flushed: ${e.message}")
        }
        runCatching { codec.stop() }
        codec.release()
    }
}
