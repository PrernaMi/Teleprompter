package com.prernamittal.teleprompter.features.recording

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.prernamittal.teleprompter.data.ScrollMode
import kotlin.math.exp
import kotlin.math.max

/**
 * Where the script is scrolled to and how it moves. [scrollY] is the height in the script that
 * sits on the reading line.
 */
class PrompterState {
    var layout by mutableStateOf<ScriptLayout?>(null)
        private set

    var scrollY by mutableFloatStateOf(0f)
        private set

    /** False while the creator has paused the script with a tap, or before it was started. */
    var playing by mutableStateOf(false)

    /** Word number at the reading line; fractions are "between two words". */
    var wordPosition = 0f
        private set

    /** Called with a word number when the creator drags the script, so voice following can restart from there. */
    var onMovedByHand: ((Int) -> Unit)? = null

    val atEnd: Boolean
        get() = layout?.let { it.wordCount == 0 || wordPosition >= it.wordCount - 0.01f } ?: false

    /** Takes a new layout (other width or text size) and stays on the same word. */
    fun applyLayout(next: ScriptLayout) {
        layout = next
        wordPosition = wordPosition.coerceIn(0f, next.wordCount.toFloat())
        scrollY = next.yOfWord(wordPosition)
    }

    /** Moves the script once per screen frame. [voiceWord] is the next word the speaker is expected to say. */
    fun onFrame(seconds: Float, mode: ScrollMode, wordsPerMinute: Int, voiceWord: Int) {
        val current = layout ?: return
        if (!playing || seconds <= 0f) return
        when (mode) {
            ScrollMode.FIXED -> {
                wordPosition = (wordPosition + wordsPerMinute / 60f * seconds).coerceAtMost(current.wordCount.toFloat())
                scrollY = current.yOfWord(wordPosition)
            }
            ScrollMode.VOICE -> {
                val target = current.yOfWord(voiceWord.toFloat())
                if (target > scrollY) {
                    // Ease towards the spoken word: quick when far behind, gentle when close. Never back.
                    val step = (target - scrollY) * (1f - exp(-seconds / VOICE_EASE_SECONDS))
                    scrollY = max(scrollY, scrollY + step)
                    if (target - scrollY < 0.5f) scrollY = target
                    wordPosition = current.wordAtY(scrollY)
                }
            }
            ScrollMode.MANUAL -> Unit
        }
    }

    /** Moves the script by a finger drag of [pixels] (down is positive). */
    fun dragBy(pixels: Float) {
        val current = layout ?: return
        scrollY = (scrollY - pixels).coerceIn(current.startY, current.endY)
        wordPosition = current.wordAtY(scrollY)
        onMovedByHand?.invoke(wordPosition.toInt())
    }

    fun backToStart() {
        val current = layout
        wordPosition = 0f
        scrollY = current?.startY ?: 0f
        onMovedByHand?.invoke(0)
    }

    private companion object {
        const val VOICE_EASE_SECONDS = 0.35f
    }
}
