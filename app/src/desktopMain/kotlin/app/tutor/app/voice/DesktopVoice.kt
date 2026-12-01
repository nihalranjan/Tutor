package app.tutor.app.voice

import app.tutor.core.tutor.TutorLanguage
import app.tutor.core.voice.AudioSource
import app.tutor.core.voice.SAMPLE_RATE
import app.tutor.core.voice.SpeechSynthesizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.runInterruptible
import java.io.File
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.TargetDataLine

/** Microphone through Java Sound. Asks for 16 kHz; falls back to 48 kHz and downsamples. */
class JavaSoundAudioSource : AudioSource {
    override fun frames(): Flow<FloatArray> = flow {
        val (line, factor) = open()
        line.start()
        try {
            val samplesPerFrame = SAMPLE_RATE * 30 / 1000 * factor
            val buf = ByteArray(samplesPerFrame * 2)
            while (currentCoroutineContext().isActive) {
                val n = line.read(buf, 0, buf.size)
                if (n <= 0) continue
                val count = n / 2
                val out = FloatArray(count / factor)
                for (i in out.indices) {
                    var acc = 0f
                    for (k in 0 until factor) {
                        val j = (i * factor + k) * 2
                        acc += ((buf[j].toInt() and 0xff) or (buf[j + 1].toInt() shl 8)).toShort() / 32768f
                    }
                    out[i] = acc / factor
                }
                emit(out)
            }
        } finally {
            line.stop()
            line.close()
        }
    }.flowOn(Dispatchers.IO)

    private fun open(): Pair<TargetDataLine, Int> {
        for (factor in listOf(1, 3)) {
            val fmt = AudioFormat(SAMPLE_RATE.toFloat() * factor, 16, 1, true, false)
            val line = runCatching { AudioSystem.getTargetDataLine(fmt).apply { open(fmt, (SAMPLE_RATE * factor) / 2 * 2) } }.getOrNull()
            if (line != null) return line to factor
        }
        error("No microphone found. Plug one in or check the system's sound settings.")
    }
}

/**
 * Speaks with the voices already on the computer: `say` on macOS, Windows' built-in speech
 * (System.Speech) and espeak-ng / spd-say on Linux. Text goes in on stdin, so quotes and
 * Devanagari need no escaping.
 */
class DesktopSpeech : SpeechSynthesizer {
    private val os = System.getProperty("os.name").lowercase()
    @Volatile private var process: Process? = null

    override val available: Boolean = when {
        "mac" in os || "win" in os -> true
        else -> linuxEngine() != null
    }

    private fun linuxEngine(): String? = listOf("espeak-ng", "espeak", "spd-say").firstOrNull { exe ->
        System.getenv("PATH").orEmpty().split(File.pathSeparator).any { File(it, exe).canExecute() }
    }

    private fun command(language: TutorLanguage, text: String, withVoice: Boolean): Pair<List<String>, Boolean> {
        val hindi = language == TutorLanguage.HINDI
        return when {
            "mac" in os -> (listOf("say") + if (withVoice && hindi) listOf("-v", "Lekha") else emptyList()) to true
            "win" in os -> {
                val culture = if (hindi) "hi-IN" else "en-IN"
                val script = "[Console]::InputEncoding=[Text.Encoding]::UTF8; Add-Type -AssemblyName System.Speech; " +
                    "\$s=New-Object System.Speech.Synthesis.SpeechSynthesizer; " +
                    "\$v=\$s.GetInstalledVoices()|Where-Object{\$_.VoiceInfo.Culture.Name -eq '$culture'}|Select-Object -First 1; " +
                    "if(\$v){\$s.SelectVoice(\$v.VoiceInfo.Name)}; \$s.Rate=0; \$s.Speak([Console]::In.ReadToEnd())"
                listOf("powershell", "-NoProfile", "-NonInteractive", "-Command", script) to true
            }
            else -> when (val e = linuxEngine()) {
                "spd-say" -> listOf("spd-say", "-w", "-l", if (hindi) "hi" else "en", text) to false
                null -> emptyList<String>() to false
                else -> listOf(e, "-v", if (hindi) "hi" else "en-us", "-s", "160", "--stdin") to true
            }
        }
    }

    override suspend fun speak(text: String, language: TutorLanguage) {
        if (text.isBlank()) return
        if ("win" in os) return windows.speak(text, language)
        val ok = run(language, text, withVoice = true)
        // macOS without the Hindi voice installed: fall back to the default voice.
        if (!ok && "mac" in os && language == TutorLanguage.HINDI) run(language, text, withVoice = false)
    }

    private suspend fun run(language: TutorLanguage, text: String, withVoice: Boolean): Boolean {
        val (cmd, stdin) = command(language, text, withVoice)
        if (cmd.isEmpty()) return true
        val p = ProcessBuilder(cmd).redirectErrorStream(true).start()
        process = p
        try {
            if (stdin) p.outputStream.use { it.write(text.toByteArray(Charsets.UTF_8)) } else p.outputStream.close()
            p.inputStream.close()
            return runInterruptible(Dispatchers.IO) { p.waitFor() } == 0
        } finally {
            if (p.isAlive) p.destroy()
            process = null
        }
    }

    override fun stop() {
        process?.destroy()
        if ("win" in os) windows.stop()
    }

    private val windows = WindowsSpeech()
}

/**
 * Windows speech through one long-lived PowerShell process: starting PowerShell and loading
 * System.Speech takes a second or two, far too slow to pay for every sentence. Each request is
 * one line "culture<TAB>text"; the process answers "done" when it has finished speaking.
 */
private class WindowsSpeech {
    private var process: Process? = null
    private var writer: java.io.BufferedWriter? = null
    private var reader: java.io.BufferedReader? = null
    private val lock = Any()

    private val script = "[Console]::InputEncoding=[Text.Encoding]::UTF8; [Console]::OutputEncoding=[Text.Encoding]::UTF8; " +
        "Add-Type -AssemblyName System.Speech; \$s=New-Object System.Speech.Synthesis.SpeechSynthesizer; " +
        "\$all=\$s.GetInstalledVoices(); [Console]::Out.WriteLine('ready'); " +
        "while((\$line=[Console]::In.ReadLine()) -ne \$null){ \$p=\$line.Split([char]9,2); " +
        "\$v=\$all|Where-Object{\$_.VoiceInfo.Culture.Name -eq \$p[0]}|Select-Object -First 1; " +
        "if(-not \$v){\$v=\$all|Where-Object{\$_.VoiceInfo.Culture.Name -like 'en-*'}|Select-Object -First 1}; " +
        "if(\$v){\$s.SelectVoice(\$v.VoiceInfo.Name)}; \$s.Speak(\$p[1]); [Console]::Out.WriteLine('done') }"

    private fun ensure() {
        if (process?.isAlive == true) return
        val p = ProcessBuilder("powershell", "-NoProfile", "-NonInteractive", "-Command", script).redirectErrorStream(true).start()
        process = p
        writer = p.outputStream.bufferedWriter(Charsets.UTF_8)
        reader = p.inputStream.bufferedReader(Charsets.UTF_8)
        while (true) { val l = reader!!.readLine() ?: break; if (l.trim() == "ready") break }
    }

    suspend fun speak(text: String, language: TutorLanguage) = runInterruptible(Dispatchers.IO) {
        synchronized(lock) {
            ensure()
            val culture = if (language == TutorLanguage.HINDI) "hi-IN" else "en-IN"
            val line = text.replace('\n', ' ').replace('\t', ' ').replace('\r', ' ')
            writer!!.write("$culture\t$line\n")
            writer!!.flush()
            while (true) { val l = reader!!.readLine() ?: break; if (l.trim() == "done") break }
        }
    }

    /** Stops mid-sentence by ending the process; the next sentence starts a new one. */
    fun stop() {
        process?.destroy()
        process = null
    }
}
