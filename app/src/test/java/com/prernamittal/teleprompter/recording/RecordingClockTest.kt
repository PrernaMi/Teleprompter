package com.prernamittal.teleprompter.recording

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RecordingClockTest {
    private val second = 1_000_000_000L

    @Test
    fun timeStartsAtZero() {
        val clock = RecordingClock(startNanos = 50 * second)
        assertEquals(0L, clock.mediaTimeUs(50 * second))
        assertEquals(2_000_000L, clock.mediaTimeUs(52 * second))
        assertEquals(2_000L, clock.elapsedMs(52 * second))
    }

    @Test
    fun samplesFromBeforeTheStartAreDropped() {
        val clock = RecordingClock(startNanos = 50 * second)
        assertEquals(-1L, clock.mediaTimeUs(49 * second))
    }

    @Test
    fun pausedTimeIsLeftOut() {
        val clock = RecordingClock(startNanos = 0)
        clock.pause(10 * second)
        assertTrue(clock.isPaused)
        assertEquals(-1L, clock.mediaTimeUs(12 * second))
        assertEquals(10_000L, clock.elapsedMs(14 * second))
        clock.resume(15 * second)
        assertFalse(clock.isPaused)
        // 16 s on the wall clock is 11 s into the recording: 5 s were paused
        assertEquals(11_000_000L, clock.mediaTimeUs(16 * second))
        assertEquals(11_000L, clock.elapsedMs(16 * second))
    }

    @Test
    fun severalPausesAddUp() {
        val clock = RecordingClock(startNanos = 0)
        clock.pause(2 * second); clock.resume(3 * second)
        clock.pause(5 * second); clock.resume(9 * second)
        assertEquals(5_000L, clock.elapsedMs(10 * second))
    }

    @Test
    fun pausingTwiceKeepsTheFirstPause() {
        val clock = RecordingClock(startNanos = 0)
        clock.pause(2 * second)
        clock.pause(4 * second)
        clock.resume(6 * second)
        assertEquals(2_000L, clock.elapsedMs(6 * second))
    }

    @Test
    fun resumeWithoutPauseChangesNothing() {
        val clock = RecordingClock(startNanos = 0)
        clock.resume(3 * second)
        assertEquals(4_000L, clock.elapsedMs(4 * second))
    }

    @Test
    fun videoAndAudioStampsStayAlignedOverFiveMinutes() {
        val clock = RecordingClock(startNanos = 7 * second)
        val at = 7 * second + 300 * second
        assertEquals(300_000_000L, clock.mediaTimeUs(at))
    }
}
