package app.tutor.core.voice

import app.tutor.core.llm.LlamaNative
import app.tutor.core.tutor.TutorLanguage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** JNI bindings in native/src/tutor_whisper.cpp; lives in the same library as the LLM. */
object WhisperNative {
    fun ensureLoaded() = LlamaNative.ensureLoaded()

    /** @return a handle, or 0 if the model failed to load. */
    @JvmStatic external fun nativeLoad(path: String, threads: Int): Long
    @JvmStatic external fun nativeTranscribe(handle: Long, pcm: FloatArray, language: String, prompt: String): String?
    @JvmStatic external fun nativeFree(handle: Long)
}

/** Offline speech recognition with whisper.cpp. */
class WhisperRecognizer : SpeechRecognizer {
    @Volatile private var handle = 0L
    private var threads = 4

    override val isReady: Boolean get() = handle != 0L

    override suspend fun load(path: String, threads: Int) = withContext(Dispatchers.IO) {
        WhisperNative.ensureLoaded()
        close()
        val h = WhisperNative.nativeLoad(path, threads)
        check(h != 0L) { "Couldn't open the voice model file. It may be incomplete; try downloading it again." }
        handle = h
        this@WhisperRecognizer.threads = threads
    }

    override suspend fun transcribe(pcm: FloatArray, hint: TutorLanguage?): String = withContext(Dispatchers.Default) {
        val h = handle
        check(h != 0L) { "Voice model not loaded" }
        // Whisper works on at least one second of audio; pad short replies like "B" with silence.
        val padded = if (pcm.size < SAMPLE_RATE) pcm.copyOf(SAMPLE_RATE + SAMPLE_RATE / 4) else pcm
        val (lang, prompt) = VoiceModels.languageHint(hint)
        WhisperNative.nativeTranscribe(h, padded, lang, prompt)?.trim().orEmpty()
    }

    override fun close() {
        val h = handle
        handle = 0
        if (h != 0L) WhisperNative.nativeFree(h)
    }
}
