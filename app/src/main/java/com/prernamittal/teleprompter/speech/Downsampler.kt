package com.prernamittal.teleprompter.speech

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Turns microphone sound (48 kHz, 16-bit) into what the speech model wants (16 kHz, floats from
 * -1 to 1). It low-pass filters first, so high tones do not fold down into the speech range.
 * Blocks can be any length; what is left over is kept for the next call.
 */
class Downsampler(inputRate: Int, outputRate: Int = 16_000) {
    private val factor: Int = inputRate / outputRate
    private val taps: FloatArray
    private var pending = FloatArray(4096)
    private var pendingCount = 0

    init {
        require(factor >= 1 && inputRate % outputRate == 0) {
            "Input rate must be a whole multiple of $outputRate Hz"
        }
        taps = lowPass(factor)
    }

    fun process(input: ShortArray, count: Int): FloatArray {
        if (pendingCount + count > pending.size) {
            pending = pending.copyOf(maxOf(pending.size * 2, pendingCount + count))
        }
        for (i in 0 until count) pending[pendingCount + i] = input[i] / 32768f
        pendingCount += count

        val width = taps.size
        if (pendingCount < width) return EMPTY
        val output = FloatArray((pendingCount - width) / factor + 1)
        var position = 0
        for (index in output.indices) {
            var sum = 0f
            for (k in 0 until width) sum += taps[k] * pending[position + k]
            output[index] = sum
            position += factor
        }
        System.arraycopy(pending, position, pending, 0, pendingCount - position)
        pendingCount -= position
        return output
    }

    private companion object {
        val EMPTY = FloatArray(0)

        /** Windowed-sinc filter that passes everything below 90% of the new half sample rate. */
        fun lowPass(factor: Int): FloatArray {
            if (factor == 1) return floatArrayOf(1f)
            val size = 16 * factor + 1
            val cutoff = 0.45 / factor // in cycles per input sample
            val middle = (size - 1) / 2.0
            val taps = FloatArray(size)
            var total = 0.0
            for (i in 0 until size) {
                val x = i - middle
                val sinc = if (x == 0.0) 2 * cutoff else sin(2 * PI * cutoff * x) / (PI * x)
                val window = 0.54 - 0.46 * cos(2 * PI * i / (size - 1))
                taps[i] = (sinc * window).toFloat()
                total += taps[i]
            }
            for (i in 0 until size) taps[i] = (taps[i] / total).toFloat()
            return taps
        }
    }
}
