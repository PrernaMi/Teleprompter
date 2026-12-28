package com.prernamittal.teleprompter.speech

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt

class DownsamplerTest {

    private fun tone(frequency: Double, samples: Int, rate: Int = 48_000): ShortArray =
        ShortArray(samples) { (sin(2 * PI * frequency * it / rate) * 16_000).toInt().toShort() }

    private fun loudness(samples: FloatArray, skip: Int = 100): Double {
        val body = samples.drop(skip)
        return sqrt(body.sumOf { it.toDouble() * it } / body.size)
    }

    @Test
    fun givesOneSampleForEveryThreeOnceTheFilterIsFull() {
        val downsampler = Downsampler(48_000)
        // The filter is 49 samples wide, so the very first block comes out 16 samples short
        assertEquals(304, downsampler.process(ShortArray(960), 960).size)
        assertEquals(320, downsampler.process(ShortArray(960), 960).size)
        assertEquals(320, downsampler.process(ShortArray(960), 960).size)
    }

    @Test
    fun blocksOfAnySizeLoseNoSamples() {
        val downsampler = Downsampler(48_000)
        val sizes = listOf(960, 961, 959, 1000, 7, 913, 2, 1, 4_000)
        var total = 0
        for (size in sizes) total += downsampler.process(ShortArray(size), size).size
        // Same count as one block of all the samples: one output for each filter position, 3 apart
        assertEquals((sizes.sum() - 49) / 3 + 1, total)
    }

    @Test
    fun speechFrequenciesPassThrough() {
        val out = Downsampler(48_000).process(tone(1_000.0, 48_000), 48_000)
        // A full-scale sine has loudness 0.707 of its peak; the tone peaks at 16000 / 32768
        val expected = 16_000 / 32_768.0 / sqrt(2.0)
        assertEquals(expected, loudness(out), expected * 0.1)
    }

    @Test
    fun soundAboveTheNewRangeIsRemoved() {
        // 12 kHz cannot exist at 16 kHz sampling; unfiltered it would come out as a false 4 kHz tone
        val out = Downsampler(48_000).process(tone(12_000.0, 48_000), 48_000)
        assertTrue("loudness ${loudness(out)}", loudness(out) < 0.02)
    }

    @Test
    fun outputStaysInRange() {
        val loud = ShortArray(4_800) { if (it % 2 == 0) Short.MAX_VALUE else Short.MIN_VALUE }
        val out = Downsampler(48_000).process(loud, loud.size)
        assertTrue(out.all { abs(it) <= 1.0f })
    }

    @Test
    fun sixteenKilohertzInputIsOnlyScaled() {
        val out = Downsampler(16_000).process(shortArrayOf(0, 16_384, -16_384), 3)
        assertEquals(3, out.size)
        assertEquals(0.5f, out[1], 0.001f)
        assertEquals(-0.5f, out[2], 0.001f)
    }
}
