package com.prernamittal.teleprompter.recording

import android.media.MediaCodec
import android.media.MediaFormat
import android.media.MediaMuxer
import android.util.Log
import java.io.File
import java.nio.ByteBuffer

/**
 * Writes one video and one audio track into an MP4 file. The two encoders run on their own threads
 * and call in here; samples that arrive before both tracks are known are held and written once the
 * file is started.
 */
class Mp4Writer(private val file: File) {
    private val muxer = MediaMuxer(file.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
    private val lock = Any()
    private var videoTrack = -1
    private var audioTrack = -1
    private var started = false
    private var released = false
    private val waiting = ArrayList<Held>()

    private var lastVideoUs = -1L
    private var lastAudioUs = -1L

    var firstVideoUs = -1L; private set
    var firstAudioUs = -1L; private set
    var videoSamples = 0; private set
    var audioSamples = 0; private set
    val videoEndUs: Long get() = lastVideoUs
    val audioEndUs: Long get() = lastAudioUs

    private class Held(val video: Boolean, val data: ByteBuffer, val info: MediaCodec.BufferInfo)

    fun setVideoFormat(format: MediaFormat) {
        synchronized(lock) {
            if (released || videoTrack >= 0) return
            videoTrack = muxer.addTrack(format)
            startIfReady()
        }
    }

    fun setAudioFormat(format: MediaFormat) {
        synchronized(lock) {
            if (released || audioTrack >= 0) return
            audioTrack = muxer.addTrack(format)
            startIfReady()
        }
    }

    private fun startIfReady() {
        if (started || videoTrack < 0 || audioTrack < 0) return
        muxer.start()
        started = true
        waiting.forEach { write(it.video, it.data, it.info) }
        waiting.clear()
    }

    fun writeVideo(data: ByteBuffer, info: MediaCodec.BufferInfo) = submit(true, data, info)

    fun writeAudio(data: ByteBuffer, info: MediaCodec.BufferInfo) = submit(false, data, info)

    private fun submit(video: Boolean, data: ByteBuffer, info: MediaCodec.BufferInfo) {
        synchronized(lock) { submitLocked(video, data, info) }
    }

    private fun submitLocked(video: Boolean, data: ByteBuffer, info: MediaCodec.BufferInfo) {
        if (released || info.size <= 0) return
        if (started) {
            write(video, data, info)
        } else {
            val copy = ByteBuffer.allocate(info.size)
            data.position(info.offset)
            data.limit(info.offset + info.size)
            copy.put(data)
            copy.flip()
            val copyInfo = MediaCodec.BufferInfo()
            copyInfo.set(0, info.size, info.presentationTimeUs, info.flags)
            waiting.add(Held(video, copy, copyInfo))
        }
    }

    private fun write(video: Boolean, data: ByteBuffer, info: MediaCodec.BufferInfo) {
        // The file format needs rising time stamps on each track
        val last = if (video) lastVideoUs else lastAudioUs
        if (info.presentationTimeUs <= last) info.presentationTimeUs = last + 1
        try {
            muxer.writeSampleData(if (video) videoTrack else audioTrack, data, info)
        } catch (e: Exception) {
            Log.w(TAG, "Sample not written: ${e.message}")
            return
        }
        if (video) {
            if (firstVideoUs < 0) firstVideoUs = info.presentationTimeUs
            lastVideoUs = info.presentationTimeUs
            videoSamples++
        } else {
            if (firstAudioUs < 0) firstAudioUs = info.presentationTimeUs
            lastAudioUs = info.presentationTimeUs
            audioSamples++
        }
    }

    /** Closes the file. Returns false, and deletes the file, when nothing playable was written. */
    fun finish(): Boolean = synchronized(lock) { finishLocked() }

    private fun finishLocked(): Boolean {
        if (released) return false
        released = true
        var ok = started && videoSamples > 0
        try {
            if (started) muxer.stop()
        } catch (e: Exception) {
            Log.w(TAG, "File not closed cleanly: ${e.message}")
            ok = false
        }
        runCatching { muxer.release() }
        if (!ok) file.delete()
        return ok
    }

    private companion object {
        const val TAG = "Mp4Writer"
    }
}
