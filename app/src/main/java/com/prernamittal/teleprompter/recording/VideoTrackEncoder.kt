package com.prernamittal.teleprompter.recording

import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaFormat
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.util.Log
import android.view.Surface
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * H.264 encoder that takes its frames from a [Surface]. The renderer draws each camera frame onto
 * [inputSurface]; the encoded frames go to the [Mp4Writer] from the encoder's own thread.
 */
class VideoTrackEncoder(
    width: Int,
    height: Int,
    frameRate: Int,
    private val writer: Mp4Writer
) {
    private val thread = HandlerThread("VideoTrackEncoder").apply { start() }
    private val codec: MediaCodec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
    private val ended = CountDownLatch(1)
    val inputSurface: Surface

    init {
        val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE, bitRateFor(width, height, frameRate))
            setInteger(MediaFormat.KEY_FRAME_RATE, frameRate)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
        }
        codec.setCallback(object : MediaCodec.Callback() {
            override fun onInputBufferAvailable(codec: MediaCodec, index: Int) = Unit

            override fun onOutputBufferAvailable(codec: MediaCodec, index: Int, info: MediaCodec.BufferInfo) {
                try {
                    val data = codec.getOutputBuffer(index)
                    val isConfig = info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0
                    if (data != null && !isConfig && info.size > 0) writer.writeVideo(data, info)
                    codec.releaseOutputBuffer(index, false)
                } catch (e: IllegalStateException) {
                    // The encoder was stopped while this frame was on its way
                }
                if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) ended.countDown()
            }

            override fun onOutputFormatChanged(codec: MediaCodec, format: MediaFormat) {
                writer.setVideoFormat(format)
            }

            override fun onError(codec: MediaCodec, e: MediaCodec.CodecException) {
                Log.e(TAG, "Video encoder failed: ${e.diagnosticInfo}")
                ended.countDown()
            }
        }, Handler(thread.looper))
        codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        inputSurface = codec.createInputSurface()
        codec.start()
    }

    /** Asks for a full picture next, so playback is clean right after a pause. */
    fun requestKeyFrame() {
        runCatching {
            codec.setParameters(Bundle().apply { putInt(MediaCodec.PARAMETER_KEY_REQUEST_SYNC_FRAME, 0) })
        }
    }

    /** Lets the last frames out, then frees the encoder. Call after drawing to [inputSurface] has stopped. */
    fun finish() {
        try {
            codec.signalEndOfInputStream()
            if (!ended.await(4, TimeUnit.SECONDS)) Log.w(TAG, "Encoder did not report its end in time")
        } catch (e: Exception) {
            Log.w(TAG, "Video track not flushed: ${e.message}")
        }
        runCatching { codec.stop() }
        codec.release()
        inputSurface.release()
        thread.quitSafely()
    }

    companion object {
        private const val TAG = "VideoTrackEncoder"

        /** About 0.1 bit per pixel per frame at 30 fps, and half as much again for 60 fps. */
        fun bitRateFor(width: Int, height: Int, frameRate: Int): Int {
            val base = width.toLong() * height * 30 / 10 * 2
            val scaled = if (frameRate > 30) base * 3 / 2 else base
            return scaled.coerceIn(2_000_000L, 60_000_000L).toInt()
        }

        /** Whether some H.264 encoder on this phone can produce this size at this frame rate. */
        fun canEncode(width: Int, height: Int, frameRate: Int): Boolean {
            return try {
                MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.any { codec ->
                    if (!codec.isEncoder || MediaFormat.MIMETYPE_VIDEO_AVC !in codec.supportedTypes.map { it.lowercase() }) {
                        return@any false
                    }
                    val video = codec.getCapabilitiesForType(MediaFormat.MIMETYPE_VIDEO_AVC).videoCapabilities
                    runCatching { video.areSizeAndRateSupported(width, height, frameRate.toDouble()) }.getOrDefault(false)
                }
            } catch (e: Exception) {
                false
            }
        }
    }
}
