package com.prernamittal.teleprompter.recording

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class FrameMathTest {

    @Test
    fun outputSizesForEveryRatio() {
        assertEquals(FrameSize(1080, 1920), FrameMath.outputSize(FrameResolution.FHD_1080, FrameRatio.PORTRAIT_9_16))
        assertEquals(FrameSize(1920, 1080), FrameMath.outputSize(FrameResolution.FHD_1080, FrameRatio.LANDSCAPE_16_9))
        assertEquals(FrameSize(1080, 1080), FrameMath.outputSize(FrameResolution.FHD_1080, FrameRatio.SQUARE_1_1))
        assertEquals(FrameSize(720, 1280), FrameMath.outputSize(FrameResolution.HD_720, FrameRatio.PORTRAIT_9_16))
        assertEquals(FrameSize(3840, 2160), FrameMath.outputSize(FrameResolution.UHD_4K, FrameRatio.LANDSCAPE_16_9))
    }

    @Test
    fun everyOutputSizeHasEvenSides() {
        for (resolution in FrameResolution.entries) {
            for (ratio in FrameRatio.entries) {
                val size = FrameMath.outputSize(resolution, ratio)
                assertEquals(0, size.width % 2)
                assertEquals(0, size.height % 2)
            }
        }
    }

    @Test
    fun samePictureShapeNeedsNoCrop() {
        val (x, y) = FrameMath.cropScale(1080, 1920, 0, 1080, 1920)
        assertEquals(1f, x, 0.001f)
        assertEquals(1f, y, 0.001f)
    }

    @Test
    fun squareFromAPortraitPictureCropsTopAndBottom() {
        val (x, y) = FrameMath.cropScale(1080, 1920, 0, 1080, 1080)
        assertEquals(1f, x, 0.001f)
        assertEquals(1920f / 1080f, y, 0.001f)
    }

    @Test
    fun landscapeFromAnUprightPhoneCropsTopAndBottom() {
        val (x, y) = FrameMath.cropScale(1080, 1920, 0, 1920, 1080)
        assertEquals(1f, x, 0.001f)
        assertEquals((1920f * 1920f / 1080f) / 1080f, y, 0.001f)
    }

    @Test
    fun aTurnedPhoneFillsALandscapeVideo() {
        val (x, y) = FrameMath.cropScale(1080, 1920, 90, 1920, 1080)
        assertEquals(1f, x, 0.001f)
        assertEquals(1f, y, 0.001f)
    }

    @Test
    fun aFourByThreeCameraIsCroppedAtTheSidesForPortrait() {
        // Upright 3:4 picture into 9:16 output: height fits, the sides are cut
        val (x, y) = FrameMath.cropScale(1200, 1600, 0, 1080, 1920)
        assertEquals(1f, y, 0.001f)
        assertEquals((1200f * 1920f / 1600f) / 1080f, x, 0.001f)
    }

    @Test
    fun badSizesGiveNoScaling() {
        assertEquals(1f to 1f, FrameMath.cropScale(0, 0, 0, 1080, 1920))
    }

    @Test
    fun fitInsideCentresTheLargestRectangle() {
        // 9:16 picture in a taller screen: full width, bars above and below
        assertArrayEquals(intArrayOf(0, 240, 1080, 1920), FrameMath.fitInside(1080, 2400, 9f / 16f))
        // 16:9 picture on the same screen
        assertArrayEquals(intArrayOf(0, 896, 1080, 608), FrameMath.fitInside(1080, 2400, 16f / 9f))
        // Square picture on a landscape screen: full height, bars left and right
        assertArrayEquals(intArrayOf(660, 0, 1080, 1080), FrameMath.fitInside(2400, 1080, 1f))
    }

    @Test
    fun fitInsideWithNoSpaceReturnsTheView() {
        assertArrayEquals(intArrayOf(0, 0, 0, 0), FrameMath.fitInside(0, 0, 1f))
    }
}
