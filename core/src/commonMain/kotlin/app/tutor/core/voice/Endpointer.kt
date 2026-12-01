package app.tutor.core.voice

import kotlin.math.max
import kotlin.math.sqrt

/**
 * Decides when the student has started and finished speaking, from loudness alone. Learns the
 * room's noise level in the first few frames, so it works in a quiet bedroom and a noisy hall.
 */
class Endpointer(
    private val sampleRate: Int = SAMPLE_RATE,
    private val endSilenceMs: Int = 700,
    private val minSpeechMs: Int = 250,
    private val maxSpeechMs: Int = 20_000,
    private val noSpeechTimeoutMs: Int = 8_000,
    private val prerollMs: Int = 300,
) {
    enum class Event { STARTED, ENDED, TIMEOUT }

    private val audio = ArrayList<FloatArray>()
    private var noiseFloor = -1f
    private var elapsedMs = 0
    private var speechMs = 0
    private var silenceMs = 0
    private var started = false
    var lastLevel = 0f
        private set

    /** 0..1 loudness for the UI meter. */
    fun level(): Float = (lastLevel * 8f).coerceIn(0f, 1f)

    fun feed(frame: FloatArray): Event? {
        val ms = frame.size * 1000 / sampleRate
        elapsedMs += ms
        val rms = rms(frame)
        lastLevel = rms
        audio += frame

        if (noiseFloor < 0) noiseFloor = rms
        val threshold = max(noiseFloor * 3f, 0.012f)
        val loud = rms > threshold
        if (!started && !loud) {
            // Slowly track the background so a fan or traffic doesn't count as speech.
            noiseFloor = if (rms < noiseFloor) rms else noiseFloor * 0.95f + rms * 0.05f
        }

        if (!started) {
            // Keep only the last moments before speech, so the first syllable isn't cut.
            trimTo(prerollMs)
            if (loud) {
                speechMs += ms
                if (speechMs >= minSpeechMs) { started = true; silenceMs = 0; return Event.STARTED }
            } else {
                speechMs = 0
            }
            return if (elapsedMs >= noSpeechTimeoutMs) Event.TIMEOUT else null
        }
        speechMs += ms
        silenceMs = if (loud) 0 else silenceMs + ms
        return if (silenceMs >= endSilenceMs || speechMs >= maxSpeechMs) Event.ENDED else null
    }

    /** Everything heard, from just before the speech started. */
    fun utterance(): FloatArray {
        val n = audio.sumOf { it.size }
        val out = FloatArray(n)
        var o = 0
        for (f in audio) { f.copyInto(out, o); o += f.size }
        return out
    }

    private fun trimTo(ms: Int) {
        val keep = sampleRate * ms / 1000
        var total = audio.sumOf { it.size }
        while (audio.size > 1 && total - audio[0].size >= keep) { total -= audio[0].size; audio.removeAt(0) }
    }

    companion object {
        fun rms(frame: FloatArray): Float {
            if (frame.isEmpty()) return 0f
            var s = 0.0
            for (v in frame) s += v * v
            return sqrt(s / frame.size).toFloat()
        }
    }
}
