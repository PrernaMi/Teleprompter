package com.prernamittal.teleprompter.recording

/**
 * Turns "time since the phone booted" stamps of camera frames and microphone samples into
 * "time since the recording started, not counting pauses". Video and audio both use this one clock,
 * which is what keeps them in sync.
 */
class RecordingClock(private val startNanos: Long) {
    @Volatile private var pausedAtNanos = 0L
    @Volatile private var pausedTotalNanos = 0L

    val isPaused: Boolean get() = pausedAtNanos != 0L

    fun pause(nowNanos: Long) {
        if (pausedAtNanos == 0L) pausedAtNanos = nowNanos
    }

    fun resume(nowNanos: Long) {
        val since = pausedAtNanos
        if (since != 0L) {
            pausedTotalNanos += (nowNanos - since).coerceAtLeast(0L)
            pausedAtNanos = 0L
        }
    }

    /** Microseconds into the recording for a sample taken at [sourceNanos], or -1 to drop it. */
    fun mediaTimeUs(sourceNanos: Long): Long {
        if (isPaused) return -1L
        val nanos = sourceNanos - startNanos - pausedTotalNanos
        return if (nanos < 0L) -1L else nanos / 1000L
    }

    /** Length of the recording so far, pauses left out. */
    fun elapsedMs(nowNanos: Long): Long {
        val end = if (pausedAtNanos != 0L) pausedAtNanos else nowNanos
        return ((end - startNanos - pausedTotalNanos) / 1_000_000L).coerceAtLeast(0L)
    }
}
