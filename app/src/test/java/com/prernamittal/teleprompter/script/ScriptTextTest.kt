package com.prernamittal.teleprompter.script

import org.junit.Assert.assertEquals
import org.junit.Test

class ScriptTextTest {

    @Test
    fun countsWordsSeparatedByAnyWhiteSpace() {
        assertEquals(0, ScriptText.wordCount(""))
        assertEquals(0, ScriptText.wordCount("   \n\t "))
        assertEquals(1, ScriptText.wordCount("Hello"))
        assertEquals(5, ScriptText.wordCount("  One two\nthree\t four\n\n five "))
    }

    @Test
    fun punctuationAloneIsNotAWord() {
        assertEquals(2, ScriptText.wordCount("Hello - world !"))
        assertEquals(3, ScriptText.wordCount("Wait... what? Really!"))
    }

    @Test
    fun wordsKeepTheirPlaceInTheText() {
        val text = "Hi,  there friend"
        val words = ScriptText.words(text)
        assertEquals(listOf("hi", "there", "friend"), words.map { it.text })
        assertEquals("Hi,", text.substring(words[0].start, words[0].end))
        assertEquals("there", text.substring(words[1].start, words[1].end))
        assertEquals("friend", text.substring(words[2].start, words[2].end))
    }

    @Test
    fun normalizeDropsPunctuationAndCase() {
        assertEquals("dont", ScriptText.normalize("Don't!"))
        assertEquals("hello", ScriptText.normalize("\"HELLO,\""))
        assertEquals("2024", ScriptText.normalize("(2024)"))
        assertEquals("", ScriptText.normalize("?!"))
    }

    @Test
    fun normalizeKeepsLettersOfOtherLanguages() {
        assertEquals("привет", ScriptText.normalize("Привет!"))
        assertEquals("añoño", ScriptText.normalize("Añoño."))
        // Bengali vowel signs are marks, not letters, and must stay in the word
        assertEquals("বাংলা", ScriptText.normalize("বাংলা।"))
    }

    @Test
    fun chineseCharactersCountOneEach() {
        assertEquals(4, ScriptText.wordCount("你好世界"))
        assertEquals(5, ScriptText.wordCount("你好 world 世界"))
    }

    @Test
    fun readTimeFollowsWordsPerMinute() {
        assertEquals(60_000L, ScriptText.readTimeMs(140, 140))
        assertEquals(30_000L, ScriptText.readTimeMs(70, 140))
        assertEquals(120_000L, ScriptText.readTimeMs(140, 70))
        assertEquals(600_000L, ScriptText.readTimeMs(1_500, 150))
    }

    @Test
    fun readTimeOfNothingIsZero() {
        assertEquals(0L, ScriptText.readTimeMs(0, 140))
        assertEquals(0L, ScriptText.readTimeMs(-5, 140))
        assertEquals(0L, ScriptText.readTimeMs(100, 0))
    }

    @Test
    fun readTimeOfAVeryLongScriptDoesNotOverflow() {
        assertEquals(60_000_000L, ScriptText.readTimeMs(100_000, 100))
    }

    @Test
    fun formatsReadTime() {
        assertEquals("0 s", ScriptText.formatReadTime(0))
        assertEquals("1 s", ScriptText.formatReadTime(1))
        assertEquals("45 s", ScriptText.formatReadTime(45_000))
        assertEquals("1 min", ScriptText.formatReadTime(60_000))
        assertEquals("3 min 20 s", ScriptText.formatReadTime(200_000))
        assertEquals("1 min 21 s", ScriptText.formatReadTime(ScriptText.readTimeMs(189, 140)))
    }

    @Test
    fun formatsWordCount() {
        assertEquals("0 words", ScriptText.formatWordCount(0))
        assertEquals("1 word", ScriptText.formatWordCount(1))
        assertEquals("250 words", ScriptText.formatWordCount(250))
    }

    @Test
    fun firstLineSkipsEmptyLines() {
        assertEquals("Hello there", ScriptText.firstLine("\n\n   Hello there  \nSecond line"))
        assertEquals("", ScriptText.firstLine(" \n "))
    }

    @Test
    fun aTenThousandWordScriptIsSplitCorrectly() {
        val text = (1..10_000).joinToString(" ") { "word$it" }
        val words = ScriptText.words(text)
        assertEquals(10_000, words.size)
        assertEquals("word10000", words.last().text)
    }
}
