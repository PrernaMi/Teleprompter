package com.prernamittal.teleprompter.script

import java.util.Locale

/** One word of a script: [text] is the simplified form used for comparing, [start] and [end] are its place in the script. */
data class ScriptWord(val text: String, val start: Int, val end: Int)

/** Splitting a script into words, counting them and estimating how long it takes to read. */
object ScriptText {
    const val MIN_WPM = 60
    const val MAX_WPM = 300
    const val DEFAULT_WPM = 140

    /**
     * The words of [text] in order. Punctuation on its own is not a word. Chinese and Japanese
     * have no spaces, so each of their characters counts as a word.
     */
    fun words(text: String): List<ScriptWord> {
        val result = ArrayList<ScriptWord>(text.length / 5 + 1)
        var wordStart = -1
        var index = 0
        fun close(end: Int) {
            if (wordStart >= 0) {
                val simple = normalize(text.substring(wordStart, end))
                if (simple.isNotEmpty()) result.add(ScriptWord(simple, wordStart, end))
                wordStart = -1
            }
        }
        while (index < text.length) {
            val code = text.codePointAt(index)
            val width = Character.charCount(code)
            when {
                Character.isWhitespace(code) -> close(index)
                standsAlone(code) -> {
                    close(index)
                    result.add(ScriptWord(String(Character.toChars(code)), index, index + width))
                }
                wordStart < 0 -> wordStart = index
            }
            index += width
        }
        close(text.length)
        return result
    }

    fun wordCount(text: String): Int = words(text).size

    /** Lower case, with everything but letters, digits and vowel marks removed: "Don't!" becomes "dont". */
    fun normalize(word: String): String {
        val builder = StringBuilder(word.length)
        var index = 0
        while (index < word.length) {
            val code = word.codePointAt(index)
            val type = Character.getType(code)
            val keep = Character.isLetterOrDigit(code) ||
                type == Character.NON_SPACING_MARK.toInt() ||
                type == Character.COMBINING_SPACING_MARK.toInt()
            if (keep) builder.appendCodePoint(Character.toLowerCase(code))
            index += Character.charCount(code)
        }
        return builder.toString().lowercase(Locale.ROOT)
    }

    /** Milliseconds needed to read [wordCount] words at [wordsPerMinute]. */
    fun readTimeMs(wordCount: Int, wordsPerMinute: Int): Long {
        if (wordCount <= 0 || wordsPerMinute <= 0) return 0L
        return wordCount * 60_000L / wordsPerMinute
    }

    /** "45 s", "3 min" or "3 min 20 s". Seconds are rounded up, so a short script is never "0 s". */
    fun formatReadTime(ms: Long): String {
        if (ms <= 0) return "0 s"
        val totalSeconds = (ms + 999) / 1000
        val minutes = totalSeconds / 60
        val seconds = totalSeconds % 60
        return when {
            minutes == 0L -> "$seconds s"
            seconds == 0L -> "$minutes min"
            else -> "$minutes min $seconds s"
        }
    }

    fun formatWordCount(count: Int): String = if (count == 1) "1 word" else "$count words"

    /** First line of the script that has text in it, for list rows. */
    fun firstLine(text: String): String =
        text.lineSequence().map { it.trim() }.firstOrNull { it.isNotEmpty() }.orEmpty()

    private fun standsAlone(code: Int): Boolean {
        if (code < 0x2E80) return false
        return when (Character.UnicodeScript.of(code)) {
            Character.UnicodeScript.HAN,
            Character.UnicodeScript.HIRAGANA,
            Character.UnicodeScript.KATAKANA -> true
            else -> false
        }
    }
}
