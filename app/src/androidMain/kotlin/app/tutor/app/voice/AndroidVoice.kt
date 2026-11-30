package app.tutor.app.voice

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import app.tutor.core.tutor.TutorLanguage
import app.tutor.core.voice.AudioSource
import app.tutor.core.voice.SAMPLE_RATE
import app.tutor.core.voice.SpeechSynthesizer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/** Microphone via AudioRecord, tuned for speech (VOICE_RECOGNITION applies the phone's noise handling). */
class AndroidAudioSource : AudioSource {
    @SuppressLint("MissingPermission") // AppState asks for RECORD_AUDIO before listening.
    override fun frames(): Flow<FloatArray> = flow {
        val min = AudioRecord.getMinBufferSize(SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val rec = AudioRecord(
            MediaRecorder.AudioSource.VOICE_RECOGNITION, SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(min, SAMPLE_RATE * 2),
        )
        check(rec.state == AudioRecord.STATE_INITIALIZED) { "The microphone is busy or unavailable." }
        rec.startRecording()
        try {
            val buf = ShortArray(SAMPLE_RATE * 30 / 1000)
            while (currentCoroutineContext().isActive) {
                val n = rec.read(buf, 0, buf.size)
                if (n > 0) emit(FloatArray(n) { buf[it] / 32768f })
            }
        } finally {
            rec.stop()
            rec.release()
        }
    }.flowOn(Dispatchers.IO)
}

/**
 * Android's own text-to-speech. Google's engine ships offline voices for Hindi (hi-IN) and
 * Indian English (en-IN); Hinglish is read with the Indian English voice.
 */
class AndroidSpeech(context: Context) : SpeechSynthesizer {
    private val ready = CompletableDeferred<Boolean>()
    private val pending = ConcurrentHashMap<String, CompletableDeferred<Unit>>()
    private val tts = TextToSpeech(context.applicationContext) { status -> ready.complete(status == TextToSpeech.SUCCESS) }

    init {
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {}
            override fun onDone(utteranceId: String?) { finish(utteranceId) }
            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) { finish(utteranceId) }
            override fun onError(utteranceId: String?, errorCode: Int) { finish(utteranceId) }
            override fun onStop(utteranceId: String?, interrupted: Boolean) { finish(utteranceId) }
        })
    }

    private fun finish(id: String?) { id?.let { pending.remove(it)?.complete(Unit) } }

    override val available: Boolean = true

    override suspend fun speak(text: String, language: TutorLanguage) {
        if (text.isBlank() || !ready.await()) return
        val wanted = if (language == TutorLanguage.HINDI) Locale.forLanguageTag("hi-IN") else Locale.forLanguageTag("en-IN")
        tts.language = if (tts.isLanguageAvailable(wanted) >= TextToSpeech.LANG_AVAILABLE) wanted else Locale.ENGLISH
        val id = UUID.randomUUID().toString()
        val done = CompletableDeferred<Unit>()
        pending[id] = done
        tts.speak(text, TextToSpeech.QUEUE_ADD, null, id)
        try {
            done.await()
        } catch (c: CancellationException) {
            tts.stop()
            throw c
        }
    }

    override fun stop() {
        tts.stop()
        pending.values.forEach { it.complete(Unit) }
        pending.clear()
    }
}
