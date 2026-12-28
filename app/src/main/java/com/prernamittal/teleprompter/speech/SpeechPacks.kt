package com.prernamittal.teleprompter.speech

/**
 * A downloadable speech model for one spoken language. All of them are streaming Zipformer
 * transducer models published for Sherpa-ONNX; the smallest good one per language was picked.
 */
data class SpeechPack(
    /** Language code, also the folder name on disk. */
    val code: String,
    /** Language name in English. */
    val name: String,
    /** Language name in the language itself. */
    val nativeName: String,
    private val repository: String,
    private val encoder: String,
    private val decoder: String,
    private val joiner: String,
    /** Download size of all files together. */
    val bytes: Long
) {
    /** File name on disk to download address. */
    val downloads: List<Pair<String, String>>
        get() = listOf(
            ENCODER to "$HOST/$repository/resolve/main/$encoder",
            DECODER to "$HOST/$repository/resolve/main/$decoder",
            JOINER to "$HOST/$repository/resolve/main/$joiner",
            TOKENS to "$HOST/$repository/resolve/main/tokens.txt"
        )

    val sizeLabel: String get() = "${(bytes + 500_000) / 1_000_000} MB"

    companion object {
        private const val HOST = "https://huggingface.co"
        const val ENCODER = "encoder.onnx"
        const val DECODER = "decoder.onnx"
        const val JOINER = "joiner.onnx"
        const val TOKENS = "tokens.txt"
    }
}

object SpeechPacks {
    private const val PREFIX = "sherpa-onnx-streaming-zipformer"

    val all: List<SpeechPack> = listOf(
        SpeechPack(
            "en", "English", "English",
            "csukuangfj/$PREFIX-en-20M-2023-02-17",
            "encoder-epoch-99-avg-1.int8.onnx", "decoder-epoch-99-avg-1.int8.onnx", "joiner-epoch-99-avg-1.int8.onnx",
            43_649_301
        ),
        SpeechPack(
            "es", "Spanish", "Español",
            "csukuangfj/$PREFIX-es-kroko-2025-08-06",
            "encoder.onnx", "decoder.onnx", "joiner.onnx",
            155_838_792
        ),
        SpeechPack(
            "fr", "French", "Français",
            "csukuangfj/$PREFIX-fr-kroko-2025-08-06",
            "encoder.onnx", "decoder.onnx", "joiner.onnx",
            71_052_319
        ),
        SpeechPack(
            "de", "German", "Deutsch",
            "csukuangfj/$PREFIX-de-kroko-2025-08-06",
            "encoder.onnx", "decoder.onnx", "joiner.onnx",
            71_051_469
        ),
        SpeechPack(
            "ru", "Russian", "Русский",
            "csukuangfj/$PREFIX-small-ru-vosk-int8-2025-08-16",
            "encoder.int8.onnx", "decoder.onnx", "joiner.int8.onnx",
            28_572_945
        ),
        SpeechPack(
            "bn", "Bengali", "বাংলা",
            "csukuangfj2/$PREFIX-bn-vosk-2026-02-09",
            "encoder.onnx", "decoder.onnx", "joiner.onnx",
            94_119_939
        ),
        SpeechPack(
            "ko", "Korean", "한국어",
            "k2-fsa/$PREFIX-korean-2024-06-16",
            "encoder-epoch-99-avg-1.int8.onnx", "decoder-epoch-99-avg-1.int8.onnx", "joiner-epoch-99-avg-1.int8.onnx",
            132_455_211
        ),
        SpeechPack(
            "zh", "Chinese", "中文",
            "csukuangfj/$PREFIX-zh-14M-2023-02-23",
            "encoder-epoch-99-avg-1.int8.onnx", "decoder-epoch-99-avg-1.int8.onnx", "joiner-epoch-99-avg-1.int8.onnx",
            25_354_625
        )
    )

    fun byCode(code: String?): SpeechPack? = all.firstOrNull { it.code == code }
}
