package com.prernamittal.teleprompter.speech

import com.k2fsa.sherpa.onnx.EndpointConfig
import com.k2fsa.sherpa.onnx.EndpointRule
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OnlineModelConfig
import com.k2fsa.sherpa.onnx.OnlineRecognizer
import com.k2fsa.sherpa.onnx.OnlineRecognizerConfig
import com.k2fsa.sherpa.onnx.OnlineStream
import com.k2fsa.sherpa.onnx.OnlineTransducerModelConfig
import java.io.File

/** The four files of a streaming Sherpa-ONNX transducer model. */
data class SpeechModelFiles(
    val encoder: File,
    val decoder: File,
    val joiner: File,
    val tokens: File
) {
    val allPresent: Boolean
        get() = listOf(encoder, decoder, joiner, tokens).all { it.isFile && it.length() > 0 }
}

/**
 * Speech to text that gives words while the person is still speaking. A thin cover over
 * Sherpa-ONNX's streaming recogniser; use it from one thread.
 */
class StreamingRecognizer(files: SpeechModelFiles, threads: Int = 2) {
    private val recognizer: OnlineRecognizer
    private var stream: OnlineStream

    init {
        val config = OnlineRecognizerConfig(
            featConfig = FeatureConfig(sampleRate = SAMPLE_RATE, featureDim = 80),
            modelConfig = OnlineModelConfig(
                transducer = OnlineTransducerModelConfig(
                    encoder = files.encoder.absolutePath,
                    decoder = files.decoder.absolutePath,
                    joiner = files.joiner.absolutePath
                ),
                tokens = files.tokens.absolutePath,
                numThreads = threads,
                provider = "cpu"
            ),
            // A sentence ends after 1.2 s of silence, or 0.8 s once something was said
            endpointConfig = EndpointConfig(
                rule1 = EndpointRule(false, 1.2f, 0f),
                rule2 = EndpointRule(true, 0.8f, 0f),
                rule3 = EndpointRule(false, 0f, 20f)
            ),
            enableEndpoint = true,
            decodingMethod = "greedy_search"
        )
        recognizer = OnlineRecognizer(assetManager = null, config = config)
        stream = recognizer.createStream("")
    }

    /** Feeds 16 kHz sound and returns everything recognised in the current sentence so far. */
    fun accept(samples: FloatArray): String {
        if (samples.isNotEmpty()) stream.acceptWaveform(samples, SAMPLE_RATE)
        while (recognizer.isReady(stream)) recognizer.decode(stream)
        return recognizer.getResult(stream).text
    }

    /** True when the speaker has paused long enough for the sentence to count as finished. */
    fun sentenceEnded(): Boolean = recognizer.isEndpoint(stream)

    fun startNewSentence() {
        recognizer.reset(stream)
    }

    fun release() {
        stream.release()
        recognizer.release()
    }

    companion object {
        const val SAMPLE_RATE = 16_000
    }
}
