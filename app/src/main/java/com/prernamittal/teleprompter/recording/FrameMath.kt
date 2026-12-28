package com.prernamittal.teleprompter.recording

import kotlin.math.max
import kotlin.math.roundToInt

/** Shape of the recorded picture. */
enum class FrameRatio(val label: String) {
    PORTRAIT_9_16("9:16"),
    LANDSCAPE_16_9("16:9"),
    SQUARE_1_1("1:1")
}

/** Size of the recorded picture, named by its shorter side. */
enum class FrameResolution(val label: String, val shortSide: Int) {
    HD_720("720p", 720),
    FHD_1080("1080p", 1080),
    UHD_4K("4K", 2160)
}

data class FrameSize(val width: Int, val height: Int) {
    val aspect: Float get() = width.toFloat() / height
}

/** Sizes and scale factors of the camera picture. No Android classes, so it can be unit tested. */
object FrameMath {

    /** Pixel size of a recording with this ratio and resolution. Both sides are even numbers. */
    fun outputSize(resolution: FrameResolution, ratio: FrameRatio): FrameSize {
        val short = resolution.shortSide
        val long = even(short * 16f / 9f)
        return when (ratio) {
            FrameRatio.PORTRAIT_9_16 -> FrameSize(short, long)
            FrameRatio.LANDSCAPE_16_9 -> FrameSize(long, short)
            FrameRatio.SQUARE_1_1 -> FrameSize(short, short)
        }
    }

    /**
     * How much the camera picture must be stretched on each axis so that it fills an output of
     * [outWidth] x [outHeight] without distortion; whatever does not fit is cropped evenly.
     *
     * [uprightWidth] x [uprightHeight] is the camera picture as seen with the phone held upright,
     * and [screenRotation] (0, 90, 180, 270) is how far the screen content is turned from that.
     * 1 means "exactly fills the axis"; larger than 1 means that axis is cropped.
     */
    fun cropScale(
        uprightWidth: Int,
        uprightHeight: Int,
        screenRotation: Int,
        outWidth: Int,
        outHeight: Int
    ): Pair<Float, Float> {
        val turned = screenRotation % 180 != 0
        val imageWidth = if (turned) uprightHeight else uprightWidth
        val imageHeight = if (turned) uprightWidth else uprightHeight
        if (imageWidth <= 0 || imageHeight <= 0 || outWidth <= 0 || outHeight <= 0) return 1f to 1f
        val scale = max(outWidth.toFloat() / imageWidth, outHeight.toFloat() / imageHeight)
        return (imageWidth * scale / outWidth) to (imageHeight * scale / outHeight)
    }

    /** Largest rectangle with [aspect] (width / height) that fits in the view, centred: left, top, width, height. */
    fun fitInside(viewWidth: Int, viewHeight: Int, aspect: Float): IntArray {
        if (viewWidth <= 0 || viewHeight <= 0 || aspect <= 0f) return intArrayOf(0, 0, viewWidth, viewHeight)
        var width = viewWidth
        var height = (viewWidth / aspect).roundToInt()
        if (height > viewHeight) {
            height = viewHeight
            width = (viewHeight * aspect).roundToInt()
        }
        return intArrayOf((viewWidth - width) / 2, (viewHeight - height) / 2, width, height)
    }

    private fun even(value: Float): Int {
        val rounded = value.roundToInt()
        return if (rounded % 2 == 0) rounded else rounded + 1
    }
}
