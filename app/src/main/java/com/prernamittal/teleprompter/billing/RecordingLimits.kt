package com.prernamittal.teleprompter.billing

import com.prernamittal.teleprompter.recording.FrameResolution

/** What the free version allows and what needs Pro. Pure rules, so they can be unit tested. */
object RecordingLimits {
    /** Longest recording in the free version. */
    const val FREE_MAX_MS = 2 * 60_000L

    /** The time-left notice shows this long before a free recording is stopped. */
    const val WARNING_BEFORE_END_MS = 15_000L

    /** Longest recording allowed, or null for no limit. */
    fun maxDurationMs(isPro: Boolean): Long? = if (isPro) null else FREE_MAX_MS

    /** Time left before the recording is stopped, or null when there is no limit. */
    fun remainingMs(isPro: Boolean, elapsedMs: Long): Long? =
        maxDurationMs(isPro)?.let { (it - elapsedMs).coerceAtLeast(0L) }

    /** True once a recording has to be stopped. */
    fun mustStop(isPro: Boolean, elapsedMs: Long): Boolean = remainingMs(isPro, elapsedMs) == 0L

    /** True in the last seconds of a free recording, when the time-left notice is shown. */
    fun isEnding(isPro: Boolean, elapsedMs: Long): Boolean {
        val left = remainingMs(isPro, elapsedMs) ?: return false
        return left <= WARNING_BEFORE_END_MS
    }

    fun hasWatermark(isPro: Boolean): Boolean = !isPro

    fun isResolutionAllowed(isPro: Boolean, resolution: FrameResolution): Boolean =
        isPro || resolution != FrameResolution.UHD_4K

    fun isFrameRateAllowed(isPro: Boolean, frameRate: Int): Boolean = isPro || frameRate <= 30

    /** The resolution to record with: the chosen one, or 1080p when the choice needs Pro. */
    fun allowedResolution(isPro: Boolean, chosen: FrameResolution): FrameResolution =
        if (isResolutionAllowed(isPro, chosen)) chosen else FrameResolution.FHD_1080

    /** The frame rate to record with: the chosen one, or 30 when the choice needs Pro. */
    fun allowedFrameRate(isPro: Boolean, chosen: Int): Int = if (isFrameRateAllowed(isPro, chosen)) chosen else 30
}
