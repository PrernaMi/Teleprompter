package com.prernamittal.teleprompter.script

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScriptMatcherTest {

    private val text = "Hello and welcome to my channel. Today I want to show you how a teleprompter " +
        "helps you speak clearly on camera. First, write down what you want to say. Keep your " +
        "sentences short and simple. Then place the phone at eye level and look at the lens."
    private val script = ScriptText.words(text).map { it.text }

    private fun matcher() = ScriptMatcher(script)

    /** Feeds words one at a time the way recognition reports them: always the last few words so far. */
    private fun ScriptMatcher.say(sentence: String, before: List<String> = emptyList()): Int {
        val said = before.toMutableList()
        for (word in sentence.split(" ")) {
            said.add(word)
            onHeard(said.takeLast(8))
        }
        return position
    }

    @Test
    fun startsAtTheFirstWord() {
        assertEquals(0, matcher().position)
    }

    @Test
    fun followsWordForWord() {
        val matcher = matcher()
        assertEquals(6, matcher.say("hello and welcome to my channel"))
    }

    @Test
    fun readingTheWholeScriptReachesTheEnd() {
        val matcher = matcher()
        matcher.say(script.joinToString(" "))
        assertEquals(script.size, matcher.position)
        assertTrue(matcher.isFinished)
    }

    @Test
    fun ignoresCaseAndPunctuation() {
        val matcher = matcher()
        assertEquals(3, matcher.say("Hello, AND Welcome!"))
    }

    @Test
    fun forgivesAMisheardWord() {
        val matcher = matcher()
        // "welcome" was heard as "well come", "channel" as "chanel"
        assertEquals(6, matcher.say("hello and well come to my chanel"))
    }

    @Test
    fun forgivesSkippedWords() {
        val matcher = matcher()
        matcher.say("hello and welcome to my channel")
        // The speaker leaves out "I want to"
        val position = matcher.say("today show you how", before = listOf("my", "channel"))
        assertEquals(script.indexOf("how") + 1, position)
    }

    @Test
    fun holdsDuringAnAdLibAndPicksUpAfterwards() {
        val matcher = matcher()
        matcher.say("hello and welcome to my channel")
        val held = matcher.say("by the way thanks everybody for subscribing", before = listOf("my", "channel"))
        assertEquals("an ad-lib must not move the script", 6, held)
        val resumed = matcher.say("today i want to show", before = listOf("for", "subscribing"))
        assertEquals(script.indexOf("show") + 1, resumed)
    }

    @Test
    fun neverMovesBackwards() {
        val matcher = matcher()
        matcher.say("hello and welcome to my channel today i want to show you")
        val reached = matcher.position
        // Words from earlier in the script are said again
        matcher.say("hello and welcome to my channel", before = listOf("show", "you"))
        assertEquals(reached, matcher.position)
    }

    @Test
    fun positionOnlyGrowsWhateverIsHeard() {
        val matcher = matcher()
        val noise = "you the a to and what phone lens hello camera say short keep simple level".split(" ")
        var last = 0
        val said = ArrayList<String>()
        repeat(200) { step ->
            said.add(noise[(step * 7 + step / 3) % noise.size])
            val now = matcher.onHeard(said.takeLast(8))
            assertTrue(now >= last)
            last = now
        }
    }

    @Test
    fun aSingleCommonWordFarAheadDoesNotJump() {
        val matcher = matcher()
        // "you" is in the script several words ahead, but one small word is not proof
        assertEquals(0, matcher.onHeard(listOf("you")))
        assertEquals(0, matcher.onHeard(listOf("to")))
    }

    @Test
    fun doesNotJumpBeyondTheLookAheadWindow() {
        val matcher = matcher()
        // These words are in the script, but more than 15 words ahead of the start
        assertEquals(0, matcher.say("keep your sentences short and simple"))
    }

    @Test
    fun acceptsAHalfSpokenNewestWord() {
        val matcher = matcher()
        // Recognition reports "tele" while "teleprompter" is still being said
        matcher.say("hello and welcome to my channel today i want to show you how a")
        val before = matcher.position
        matcher.onHeard(listOf("you", "how", "a", "telepromp"))
        assertEquals(before + 1, matcher.position)
    }

    @Test
    fun emptyInputChangesNothing() {
        val matcher = matcher()
        assertEquals(0, matcher.onHeard(emptyList()))
        assertEquals(0, matcher.onHeard(listOf("", "...", "?")))
    }

    @Test
    fun emptyScriptIsFinishedAtOnce() {
        val matcher = ScriptMatcher(emptyList())
        assertTrue(matcher.isFinished)
        assertEquals(0, matcher.onHeard(listOf("hello")))
    }

    @Test
    fun jumpToMovesThePointerBothWaysAndStaysInRange() {
        val matcher = matcher()
        matcher.jumpTo(20)
        assertEquals(20, matcher.position)
        matcher.jumpTo(4)
        assertEquals(4, matcher.position)
        matcher.jumpTo(-3)
        assertEquals(0, matcher.position)
        matcher.jumpTo(100_000)
        assertEquals(script.size, matcher.position)
    }

    @Test
    fun followsAfterAJump() {
        val matcher = matcher()
        val from = script.indexOf("first")
        matcher.jumpTo(from)
        assertEquals(from + 4, matcher.say("first write down what"))
        assertFalse(matcher.isFinished)
    }

    @Test
    fun aLongScriptIsFollowedQuickly() {
        val long = List(12_000) { index -> "word$index" }
        val matcher = ScriptMatcher(long)
        val said = ArrayList<String>()
        val start = System.nanoTime()
        for (word in long.take(3_000)) {
            said.add(word)
            matcher.onHeard(said.takeLast(8))
        }
        val ms = (System.nanoTime() - start) / 1_000_000
        assertEquals(3_000, matcher.position)
        assertTrue("3000 words took $ms ms", ms < 2_000)
    }
}
