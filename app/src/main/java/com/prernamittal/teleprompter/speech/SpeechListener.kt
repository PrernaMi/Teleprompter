package com.prernamittal.teleprompter.speech

import android.util.Log
import com.prernamittal.teleprompter.recording.SharedMicrophone
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.TimeUnit

/**
 * Listens on the [SharedMicrophone] and reports the last few words the speaker said, a few times a
 * second. Recognition is too slow for the microphone thread, so sound is handed to a worker thread;
 * if that falls more than two seconds behind, the oldest sound is skipped.
 */
class SpeechListener(
    private val files: SpeechModelFiles,
    microphoneRate: Int,
    private val onWords: (recentWords: List<String>) -> Unit
) : SharedMicrophone.Listener {

    private val downsampler = Downsampler(microphoneRate)
    private val queue = ArrayBlockingQueue<FloatArray>(QUEUE_BLOCKS)
    @Volatile private var running = true
    private val worker = Thread(::work, "SpeechListener").apply { start() }

    /** Blocks of sound thrown away because recognition could not keep up. */
    @Volatile var skippedBlocks = 0; private set
    /** Seconds of sound recognised and seconds of computing that took. Their ratio is the load. */
    @Volatile var soundSeconds = 0.0; private set
    @Volatile var computeSeconds = 0.0; private set
    @Volatile var failure: String? = null; private set
    /** Everything recognised since the start, for diagnostics. */
    @Volatile var transcript = ""; private set

    override fun onSamples(samples: ShortArray, count: Int, captureNanos: Long) {
        if (!running) return
        val block = downsampler.process(samples, count)
        if (block.isEmpty()) return
        while (!queue.offer(block)) {
            queue.poll()
            skippedBlocks++
        }
    }

    private fun work() {
        val recognizer = try {
            StreamingRecognizer(files)
        } catch (e: Throwable) {
            Log.e(TAG, "Speech model did not load", e)
            failure = "The speech model could not be loaded."
            running = false
            return
        }
        // Words of sentences that already ended, newest last
        var earlier = emptyList<String>()
        var lastText = ""
        val finished = StringBuilder()
        try {
            while (running) {
                val block = queue.poll(200, TimeUnit.MILLISECONDS) ?: continue
                val started = System.nanoTime()
                val text = recognizer.accept(block)
                val ended = recognizer.sentenceEnded()
                computeSeconds += (System.nanoTime() - started) / 1e9
                soundSeconds += block.size / StreamingRecognizer.SAMPLE_RATE.toDouble()

                if (text != lastText) {
                    lastText = text
                    val words = splitWords(text)
                    if (words.isNotEmpty()) onWords((earlier + words).takeLast(KEEP_WORDS))
                    transcript = finished.toString() + text
                }
                if (ended) {
                    if (lastText.isNotBlank()) {
                        earlier = (earlier + splitWords(lastText)).takeLast(KEEP_WORDS)
                        finished.append(lastText).append(' ')
                        if (finished.length > 4000) finished.delete(0, finished.length - 4000)
                    }
                    lastText = ""
                    recognizer.startNewSentence()
                }
            }
        } catch (e: InterruptedException) {
            // Closing
        } catch (e: Throwable) {
            Log.e(TAG, "Speech recognition stopped", e)
            failure = "Speech recognition stopped."
        } finally {
            recognizer.release()
        }
    }

    /** Stops recognition and frees the model. Remove this listener from the microphone first. */
    fun close() {
        running = false
        worker.interrupt()
        runCatching { worker.join(2000) }
    }

    companion object {
        private const val TAG = "SpeechListener"
        private const val QUEUE_BLOCKS = 100 // two seconds of 20 ms blocks
        private const val KEEP_WORDS = 8

        fun splitWords(text: String): List<String> = text.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    }
}
