package com.prernamittal.teleprompter.core.ui

import android.text.format.DateUtils
import java.util.Locale

/** "1:05" or "1:02:05". */
fun formatClock(ms: Long): String {
    val totalSeconds = (ms / 1000).coerceAtLeast(0)
    val hours = totalSeconds / 3600
    val minutes = totalSeconds % 3600 / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%d:%02d", minutes, seconds)
    }
}

fun formatMegabytes(bytes: Long): String = String.format(Locale.US, "%.1f MB", bytes / 1_000_000.0)

/** "Just now", "5 min. ago", "Yesterday": how long ago [timeMs] was. */
fun formatAgo(timeMs: Long, nowMs: Long = System.currentTimeMillis()): String {
    if (nowMs - timeMs < DateUtils.MINUTE_IN_MILLIS) return "Just now"
    return DateUtils.getRelativeTimeSpanString(
        timeMs, nowMs, DateUtils.MINUTE_IN_MILLIS, DateUtils.FORMAT_ABBREV_RELATIVE
    ).toString()
}
