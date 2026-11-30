package app.tutor.core.voice

import app.tutor.core.model.ModelSpec
import app.tutor.core.model.ModelTier
import app.tutor.core.tutor.TutorLanguage
import kotlinx.coroutines.flow.Flow

/** Microphone audio: 16 kHz mono float PCM in short frames (about 30 ms each). */
interface AudioSource {
    /** Cold flow: collecting starts the microphone, cancelling stops it. */
    fun frames(): Flow<FloatArray>
}

/** Offline speech to text. */
interface SpeechRecognizer {
    val isReady: Boolean
    suspend fun load(path: String, threads: Int)
    /** [hint] steers the recogniser: Hindi in Devanagari, English, or Hinglish in Latin letters. */
    suspend fun transcribe(pcm: FloatArray, hint: TutorLanguage?): String
    fun close()
}

/** Offline text to speech, using the voices that ship with the device. */
interface SpeechSynthesizer {
    val available: Boolean
    /** Suspends until the sentence has been spoken, or [stop] is called. */
    suspend fun speak(text: String, language: TutorLanguage)
    fun stop()
}

const val SAMPLE_RATE = 16_000

/**
 * Speech recognition models (whisper.cpp, multilingual). Fetched straight from the public
 * whisper.cpp model repository, so size and checksum are taken from the server (unpinned).
 */
object VoiceModels {
    private const val BASE = "https://huggingface.co/ggerganov/whisper.cpp/resolve/main"

    /** Good Hindi and Hinglish accuracy; about 190 MB. The default. */
    val SMALL = ModelSpec(
        id = "whisper-small-q5_1", displayName = "Voice (Whisper small)", tier = ModelTier.STANDARD,
        url = "$BASE/ggml-small-q5_1.bin", sha256 = "", sizeBytes = 0, ramNeededMb = 500,
    )

    /** Faster, for low-memory phones; weaker on Hindi. About 60 MB. */
    val BASE_MODEL = ModelSpec(
        id = "whisper-base-q5_1", displayName = "Voice (Whisper base)", tier = ModelTier.LITE,
        url = "$BASE/ggml-base-q5_1.bin", sha256 = "", sizeBytes = 0, ramNeededMb = 250,
    )

    fun forDevice(totalRamMb: Int): ModelSpec = if (totalRamMb >= 4000) SMALL else BASE_MODEL

    /** whisper language code and a priming prompt that nudges the script and vocabulary. */
    fun languageHint(lang: TutorLanguage?): Pair<String, String> = when (lang) {
        TutorLanguage.HINDI -> "hi" to "द्विघात समीकरण, विविक्तकर, मूल, अगला सवाल।"
        TutorLanguage.HINGLISH -> "en" to "Discriminant kya hota hai? Agla question, hint do, option B."
        TutorLanguage.ENGLISH -> "en" to "Quadratic equations, discriminant, roots. Next question, option B."
        null -> "auto" to "Quadratic equations, discriminant. Agla question, hint do."
    }
}
