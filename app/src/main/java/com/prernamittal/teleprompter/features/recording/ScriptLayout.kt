package com.prernamittal.teleprompter.features.recording

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Constraints
import com.prernamittal.teleprompter.script.ScriptWord
import kotlinx.coroutines.yield

/**
 * A script laid out for the prompter at one width and text size. It is cut into paragraphs, so
 * only the few on screen are drawn; that is what keeps a 10,000 word script scrolling smoothly.
 *
 * It also knows where every word sits, which lets "words per minute" and "the word just spoken"
 * be turned into a scroll position.
 */
class ScriptLayout private constructor(
    val paragraphs: List<Paragraph>,
    /** Height of the reading position of each word, measured from the top of the script; one extra entry for "past the last word". */
    private val wordY: FloatArray,
    val height: Float
) {
    class Paragraph(val top: Float, val bottom: Float, val layout: TextLayoutResult?)

    val wordCount: Int get() = (wordY.size - 1).coerceAtLeast(0)

    /** Scroll position of the first word and of the end of the script. */
    val startY: Float get() = if (wordY.isEmpty()) 0f else wordY.first()
    val endY: Float get() = if (wordY.isEmpty()) 0f else wordY.last()

    /** Where the reading line should be for word number [position]; fractions move smoothly between words. */
    fun yOfWord(position: Float): Float {
        if (wordY.isEmpty()) return 0f
        val clamped = position.coerceIn(0f, (wordY.size - 1).toFloat())
        val index = clamped.toInt().coerceAtMost(wordY.size - 2).coerceAtLeast(0)
        if (wordY.size == 1) return wordY[0]
        val part = clamped - index
        return wordY[index] + (wordY[index + 1] - wordY[index]) * part
    }

    /** The opposite of [yOfWord]: the word number being read when the reading line is at [y]. */
    fun wordAtY(y: Float): Float {
        if (wordY.size < 2) return 0f
        if (y <= wordY.first()) return 0f
        if (y >= wordY.last()) return (wordY.size - 1).toFloat()
        var low = 0
        var high = wordY.size - 1
        while (high - low > 1) {
            val middle = (low + high) ushr 1
            if (wordY[middle] <= y) low = middle else high = middle
        }
        val span = wordY[high] - wordY[low]
        return low + if (span > 0f) (y - wordY[low]) / span else 0f
    }

    /** Index of the first paragraph whose bottom edge is below [y]. */
    fun firstParagraphBelow(y: Float): Int {
        var low = 0
        var high = paragraphs.size
        while (low < high) {
            val middle = (low + high) ushr 1
            if (paragraphs[middle].bottom <= y) low = middle + 1 else high = middle
        }
        return low
    }

    companion object {
        /** Very long paragraphs are cut at a sentence end, so no single piece is slow to measure or draw. */
        private const val MAX_PARAGRAPH_CHARS = 4000

        /**
         * Measures [text] for a column [widthPx] wide. Call on the main thread; it gives other
         * work a turn between paragraphs, so a long script does not freeze the screen.
         */
        suspend fun build(
            text: String,
            words: List<ScriptWord>,
            measurer: TextMeasurer,
            style: TextStyle,
            widthPx: Int,
            lineHeightPx: Float
        ): ScriptLayout {
            val paragraphs = ArrayList<Paragraph>()
            val wordY = FloatArray(words.size + 1)
            val constraints = Constraints(maxWidth = widthPx.coerceAtLeast(1))
            var top = 0f
            var wordIndex = 0
            var measured = 0

            for ((start, end) in pieces(text)) {
                if (start == end) {
                    // An empty line in the script: a little air between paragraphs
                    val gap = lineHeightPx * 0.6f
                    paragraphs.add(Paragraph(top, top + gap, null))
                    top += gap
                    continue
                }
                val layout = measurer.measure(AnnotatedString(text.substring(start, end)), style, constraints = constraints)
                val bottom = top + layout.size.height
                paragraphs.add(Paragraph(top, bottom, layout))

                // Words of this paragraph, line by line: the reading position moves evenly across each line
                while (wordIndex < words.size && words[wordIndex].start < end) {
                    val line = layout.getLineForOffset((words[wordIndex].start - start).coerceIn(0, end - start))
                    var lastOnLine = wordIndex
                    while (
                        lastOnLine + 1 < words.size && words[lastOnLine + 1].start < end &&
                        layout.getLineForOffset((words[lastOnLine + 1].start - start).coerceIn(0, end - start)) == line
                    ) lastOnLine++
                    val count = lastOnLine - wordIndex + 1
                    val lineTop = top + layout.getLineTop(line)
                    val lineHeight = layout.getLineBottom(line) - layout.getLineTop(line)
                    for (i in 0 until count) {
                        wordY[wordIndex + i] = lineTop + lineHeight * ((i + 0.5f) / count)
                    }
                    wordIndex = lastOnLine + 1
                }
                top = bottom
                if (++measured % 12 == 0) yield()
            }
            // Words that somehow fell outside every paragraph, and the "past the end" entry
            for (i in wordIndex until words.size) wordY[i] = top
            wordY[words.size] = if (words.isEmpty()) 0f else top
            return ScriptLayout(paragraphs, wordY, top)
        }

        /** Start and end of each paragraph of [text]. */
        private fun pieces(text: String): List<Pair<Int, Int>> {
            val result = ArrayList<Pair<Int, Int>>()
            var start = 0
            while (start <= text.length) {
                var end = text.indexOf('\n', start)
                if (end < 0) end = text.length
                var from = start
                while (end - from > MAX_PARAGRAPH_CHARS) {
                    val limit = from + MAX_PARAGRAPH_CHARS
                    var cut = text.lastIndexOf(". ", limit).let { if (it > from + MAX_PARAGRAPH_CHARS / 2) it + 2 else -1 }
                    if (cut < 0) cut = text.lastIndexOf(' ', limit).let { if (it > from) it + 1 else limit }
                    result.add(from to cut)
                    from = cut
                }
                result.add(from to end)
                start = end + 1
            }
            // A trailing newline should not add a gap at the very end
            if (result.size > 1 && result.last().let { it.first == it.second }) result.removeAt(result.size - 1)
            return result
        }
    }
}
