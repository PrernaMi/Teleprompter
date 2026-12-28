package com.prernamittal.teleprompter.script

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Follows a speaker through a script. It keeps a pointer to the next word to be read and moves it
 * forward when the last few recognised words line up with the script just ahead of the pointer.
 *
 * It forgives what speech recognition and real speakers do: misheard words, skipped words and
 * words that are not in the script. The pointer never moves back, and when nothing lines up it
 * stays where it is.
 *
 * [script] must hold words as [ScriptText.normalize] returns them.
 */
class ScriptMatcher(
    private val script: List<String>,
    private val lookAhead: Int = 15,
    private val lookBack: Int = 3
) {
    /** Index of the next word the speaker is expected to say; equals the word count at the end. */
    var position: Int = 0
        private set

    val isFinished: Boolean get() = position >= script.size

    /** Moves the pointer on the user's request, for example after dragging the script. May go back. */
    fun jumpTo(index: Int) {
        position = index.coerceIn(0, script.size)
    }

    /**
     * Takes the most recent recognised words, newest last, and returns the pointer afterwards.
     * The last word may be half a word, because recognition reports while the word is being said.
     */
    fun onHeard(recentWords: List<String>): Int {
        if (isFinished) return position
        val heard = recentWords.map { ScriptText.normalize(it) }.filter { it.isNotEmpty() }.takeLast(TAIL_WORDS)
        if (heard.isEmpty()) return position

        val from = max(0, position - lookBack)
        val to = min(script.size, position + lookAhead)
        val columns = to - from
        val rows = heard.size

        // score[h][s]: best score of lining up some run of heard words that ends at heard word h
        // with a run of script words that ends at script word from + s. matched[h][s] counts the
        // word pairs in that run that agree.
        val score = Array(rows + 1) { FloatArray(columns + 1) }
        val matched = Array(rows + 1) { IntArray(columns + 1) }
        for (h in 1..rows) {
            for (s in 1..columns) {
                val pair = likeness(heard[h - 1], script[from + s - 1], isNewest = h == rows)
                var best = 0f
                var count = 0
                val together = score[h - 1][s - 1] + pair
                if (together > best) {
                    best = together
                    count = matched[h - 1][s - 1] + if (pair > 0f) 1 else 0
                }
                val extraHeard = score[h - 1][s] + EXTRA_HEARD_WORD
                if (extraHeard > best) {
                    best = extraHeard
                    count = matched[h - 1][s]
                }
                val skippedScript = score[h][s - 1] + SKIPPED_SCRIPT_WORD
                if (skippedScript > best) {
                    best = skippedScript
                    count = matched[h][s - 1]
                }
                score[h][s] = best
                matched[h][s] = count
            }
        }

        // The run must end with the newest heard word agreeing with a script word: that word is
        // the only new evidence since the last call.
        var bestIndex = -1
        var bestValue = 0f
        for (s in 1..columns) {
            val index = from + s - 1
            val pair = likeness(heard[rows - 1], script[index], isNewest = true)
            if (pair <= 0f) continue
            val total = score[rows - 1][s - 1] + pair
            val pairs = matched[rows - 1][s - 1] + 1
            val accepted = if (pairs >= 2) {
                total >= TWO_WORD_SCORE
            } else {
                // One word alone only counts where it is expected: the very next word, or the
                // one after it when it is long enough not to be a filler like "a" or "the"
                index == position || (index == position + 1 && pair >= CLOSE && heard[rows - 1].length >= 4)
            }
            if (!accepted) continue
            val value = total - DISTANCE_COST * abs(index - position)
            if (value > bestValue) {
                bestValue = value
                bestIndex = index
            }
        }
        if (bestIndex >= 0 && bestIndex + 1 > position) position = bestIndex + 1
        return position
    }

    companion object {
        private const val TAIL_WORDS = 5
        private const val EXACT = 2f
        private const val CLOSE = 1.5f
        private const val BEGINNING = 1f
        private const val DIFFERENT = -1f
        private const val EXTRA_HEARD_WORD = -0.7f
        private const val SKIPPED_SCRIPT_WORD = -0.5f
        private const val TWO_WORD_SCORE = 2.5f
        private const val DISTANCE_COST = 0.05f

        /** How well a heard word agrees with a script word: above 0 is agreement, below is not. */
        internal fun likeness(heard: String, scripted: String, isNewest: Boolean): Float {
            if (heard == scripted) return EXACT
            val longer = max(heard.length, scripted.length)
            if (longer >= 4) {
                val similarity = 1f - editDistance(heard, scripted).toFloat() / longer
                if (similarity >= 0.74f) return CLOSE
            }
            // The newest word may still be growing: "tele" on its way to "teleprompter"
            if (isNewest && heard.length >= 3 && scripted.length > heard.length && scripted.startsWith(heard)) {
                return BEGINNING
            }
            return DIFFERENT
        }

        /** Number of single-letter changes that turn [a] into [b]. */
        internal fun editDistance(a: String, b: String): Int {
            if (a.isEmpty()) return b.length
            if (b.isEmpty()) return a.length
            var previous = IntArray(b.length + 1) { it }
            var current = IntArray(b.length + 1)
            for (i in 1..a.length) {
                current[0] = i
                for (j in 1..b.length) {
                    val change = if (a[i - 1] == b[j - 1]) 0 else 1
                    current[j] = min(min(current[j - 1] + 1, previous[j] + 1), previous[j - 1] + change)
                }
                val swap = previous
                previous = current
                current = swap
            }
            return previous[b.length]
        }
    }
}
