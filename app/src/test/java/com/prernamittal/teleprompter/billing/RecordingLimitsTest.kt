package com.prernamittal.teleprompter.billing

import com.prernamittal.teleprompter.recording.FrameResolution
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RecordingLimitsTest {

    @Test
    fun freeRecordingsAreLimitedToTwoMinutes() {
        assertEquals(120_000L, RecordingLimits.maxDurationMs(isPro = false))
        assertNull(RecordingLimits.maxDurationMs(isPro = true))
    }

    @Test
    fun remainingTimeCountsDownAndStopsAtZero() {
        assertEquals(120_000L, RecordingLimits.remainingMs(false, 0))
        assertEquals(30_000L, RecordingLimits.remainingMs(false, 90_000))
        assertEquals(0L, RecordingLimits.remainingMs(false, 120_000))
        assertEquals(0L, RecordingLimits.remainingMs(false, 500_000))
        assertNull(RecordingLimits.remainingMs(true, 500_000))
    }

    @Test
    fun freeRecordingMustStopExactlyAtTheLimit() {
        assertFalse(RecordingLimits.mustStop(false, 0))
        assertFalse(RecordingLimits.mustStop(false, 119_999))
        assertTrue(RecordingLimits.mustStop(false, 120_000))
        assertTrue(RecordingLimits.mustStop(false, 120_001))
    }

    @Test
    fun proRecordingNeverHasToStop() {
        assertFalse(RecordingLimits.mustStop(true, 120_000))
        assertFalse(RecordingLimits.mustStop(true, 10 * 60 * 60_000L))
    }

    @Test
    fun endingNoticeShowsInTheLastFifteenSeconds() {
        assertFalse(RecordingLimits.isEnding(false, 0))
        assertFalse(RecordingLimits.isEnding(false, 104_999))
        assertTrue(RecordingLimits.isEnding(false, 105_000))
        assertTrue(RecordingLimits.isEnding(false, 120_000))
        assertFalse(RecordingLimits.isEnding(true, 119_000))
    }

    @Test
    fun onlyFreeVideosCarryTheWatermark() {
        assertTrue(RecordingLimits.hasWatermark(isPro = false))
        assertFalse(RecordingLimits.hasWatermark(isPro = true))
    }

    @Test
    fun fourKNeedsPro() {
        assertTrue(RecordingLimits.isResolutionAllowed(false, FrameResolution.HD_720))
        assertTrue(RecordingLimits.isResolutionAllowed(false, FrameResolution.FHD_1080))
        assertFalse(RecordingLimits.isResolutionAllowed(false, FrameResolution.UHD_4K))
        assertTrue(RecordingLimits.isResolutionAllowed(true, FrameResolution.UHD_4K))
    }

    @Test
    fun sixtyFramesNeedPro() {
        assertTrue(RecordingLimits.isFrameRateAllowed(false, 30))
        assertFalse(RecordingLimits.isFrameRateAllowed(false, 60))
        assertTrue(RecordingLimits.isFrameRateAllowed(true, 60))
    }

    @Test
    fun aChoiceThatNeedsProFallsBackForFreeUsers() {
        assertEquals(FrameResolution.FHD_1080, RecordingLimits.allowedResolution(false, FrameResolution.UHD_4K))
        assertEquals(FrameResolution.HD_720, RecordingLimits.allowedResolution(false, FrameResolution.HD_720))
        assertEquals(FrameResolution.UHD_4K, RecordingLimits.allowedResolution(true, FrameResolution.UHD_4K))
        assertEquals(30, RecordingLimits.allowedFrameRate(false, 60))
        assertEquals(60, RecordingLimits.allowedFrameRate(true, 60))
        assertEquals(30, RecordingLimits.allowedFrameRate(false, 30))
    }
}
