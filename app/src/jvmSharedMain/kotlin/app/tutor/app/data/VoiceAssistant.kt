package app.tutor.app.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import app.tutor.core.model.DownloadState
import app.tutor.core.model.ModelDownloader
import app.tutor.core.model.ModelSpec
import app.tutor.core.tutor.LanguageDetector
import app.tutor.core.tutor.TutorLanguage
import app.tutor.core.voice.AudioSource
import app.tutor.core.voice.Endpointer
import app.tutor.core.voice.SpeechRecognizer
import app.tutor.core.voice.SpeechSynthesizer
import app.tutor.core.voice.SpokenText
import app.tutor.core.voice.VoiceCommands
import app.tutor.core.voice.VoiceContext
import app.tutor.core.voice.VoiceIntent
import app.tutor.core.voice.VoiceModels
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.takeWhile
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

enum class VoicePhase { IDLE, LISTENING, TRANSCRIBING, THINKING, SPEAKING }

/**
 * Hands-free mode: listen, work out what the student wants, act on it, speak the answer, listen
 * again. Everything runs on the device; audio is never stored or uploaded.
 */
class VoiceAssistant(
    private val app: AppState,
    private val scope: CoroutineScope,
    private val recognizer: SpeechRecognizer?,
    private val synth: SpeechSynthesizer?,
    private val audio: AudioSource?,
    private val downloader: ModelDownloader,
    private val setting: (String) -> String?,
    private val saveSetting: (String, String) -> Unit,
) {
    val supported: Boolean get() = recognizer != null && audio != null
    val canSpeak: Boolean get() = synth?.available == true

    var phase by mutableStateOf(VoicePhase.IDLE)
        private set
    var handsFree by mutableStateOf(false)
        private set
    /** 0..1 microphone level, for the meter. */
    var level by mutableStateOf(0f)
        private set
    /** What the tutor heard last, shown as a caption so the student can see it understood. */
    var heard by mutableStateOf<String?>(null)
        private set
    var modelReady by mutableStateOf(false)
        private set
    var modelName by mutableStateOf<String?>(null)
        private set
    var download by mutableStateOf<DownloadState?>(null)
        private set
    var loading by mutableStateOf(false)
        private set

    val recommendedModel: ModelSpec
        get() = VoiceModels.forDevice(app.device?.totalRamMb ?: 4096)

    private var job: Job? = null
    private var downloadJob: Job? = null
    private var lastSpoken: Pair<String, TutorLanguage>? = null

    // ---- Model ---------------------------------------------------------------------------------
    suspend fun restore() {
        val path = setting("voiceModelPath") ?: return
        if (File(path).exists()) load(File(path), setting("voiceModelName") ?: File(path).nameWithoutExtension)
    }

    fun startDownload(spec: ModelSpec = recommendedModel) {
        downloadJob?.cancel()
        downloadJob = scope.launch {
            downloader.download(spec).collect { s ->
                download = s
                if (s is DownloadState.Done) load(s.file, spec.displayName)
            }
        }
    }

    fun cancelDownload() {
        downloadJob?.cancel()
        download = null
    }

    fun useFile() {
        val pick = Platform.pickModelFile ?: return
        scope.launch {
            val f = runCatching { pick() }.onFailure { app.banner = it.message }.getOrNull() ?: return@launch
            load(f, f.nameWithoutExtension)
        }
    }

    private suspend fun load(file: File, name: String) {
        val r = recognizer ?: return
        loading = true
        try {
            r.load(file.absolutePath, Platform.recommendedThreads())
            modelReady = true
            modelName = name
            download = null
            saveSetting("voiceModelPath", file.absolutePath)
            saveSetting("voiceModelName", name)
        } catch (e: Throwable) {
            app.banner = e.message ?: "Couldn't load the voice model."
        } finally {
            loading = false
        }
    }

    /** Puts the UI into a given voice state without a microphone; for design screenshots only. */
    internal fun previewForScreenshots(phase: VoicePhase, heard: String?, handsFree: Boolean, level: Float = 0f) {
        modelReady = true
        modelName = "Voice (Whisper small)"
        this.phase = phase
        this.heard = heard
        this.handsFree = handsFree
        this.level = level
    }

    // ---- Controls ------------------------------------------------------------------------------
    fun toggleHandsFree() {
        if (handsFree) {
            handsFree = false
            cancel()
            return
        }
        if (!ensureReady()) return
        handsFree = true
        job?.cancel()
        job = scope.launch {
            say(phrase("Hands-free is on. Ask me anything, or say start quiz.", "हैंड्स-फ़्री चालू है। कुछ भी पूछिए।", "Hands-free on hai. Kuch bhi poocho, ya bolo start quiz."))
            var misses = 0
            while (isActive && handsFree) {
                val heardSomething = turn()
                misses = if (heardSomething) 0 else misses + 1
                // Long silence: stop listening to save battery, and say so.
                if (misses >= 4) {
                    handsFree = false
                    say(phrase("I'll stop listening now. Tap hands-free when you're back.", "अब मैं सुनना बंद कर रहा हूँ।", "Main ab sunna band kar raha hoon. Wapas aao to hands-free dabao."))
                }
            }
            phase = VoicePhase.IDLE
        }
    }

    /** Mic button: one question or answer, then stop. Tapping while busy stops listening or speaking. */
    fun tapMic() {
        if (phase != VoicePhase.IDLE) {
            cancel()
            return
        }
        if (!ensureReady()) return
        job?.cancel()
        job = scope.launch { turn(); phase = VoicePhase.IDLE }
    }

    fun stopSpeaking() {
        synth?.stop()
    }

    private fun cancel() {
        synth?.stop()
        job?.cancel()
        job = null
        phase = VoicePhase.IDLE
        level = 0f
    }

    private fun ensureReady(): Boolean {
        if (!supported) {
            app.banner = "Voice isn't available on this device."
            return false
        }
        if (!modelReady) {
            app.banner = "Set up the voice model first (about ${if (recommendedModel == VoiceModels.SMALL) "190" else "60"} MB, one time)."
            app.screen = Screen.Setup
            return false
        }
        return true
    }

    /** One listen-act-speak cycle. Returns false when nothing was heard. */
    private suspend fun turn(): Boolean {
        if (!Platform.requestMicPermission()) {
            app.banner = "Allow microphone access to talk to your tutor."
            handsFree = false
            return false
        }
        phase = VoicePhase.LISTENING
        val pcm = try {
            capture()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            app.banner = e.message ?: "Couldn't use the microphone."
            handsFree = false
            null
        }
        level = 0f
        if (pcm == null) {
            phase = VoicePhase.IDLE
            return false
        }
        phase = VoicePhase.TRANSCRIBING
        val text = try {
            recognizer!!.transcribe(pcm, app.pinnedLanguage)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            app.banner = "Couldn't understand the audio: ${e.message}"
            ""
        }
        val clean = VoiceCommands.cleanTranscript(text)
        if (clean.isBlank()) {
            phase = VoicePhase.IDLE
            return false
        }
        heard = clean
        act(VoiceCommands.parse(clean, context()))
        phase = VoicePhase.IDLE
        return true
    }

    private suspend fun capture(): FloatArray? {
        val src = audio ?: return null
        val ep = Endpointer()
        var result: FloatArray? = null
        src.frames().takeWhile { frame ->
            val e = ep.feed(frame)
            level = ep.level()
            when (e) {
                Endpointer.Event.ENDED -> { result = ep.utterance(); false }
                Endpointer.Event.TIMEOUT -> false
                else -> true
            }
        }.collect()
        return result
    }

    private fun context(): VoiceContext = when (app.screen) {
        Screen.Tutor -> VoiceContext.TUTOR
        Screen.Quiz -> when {
            app.feedback is QuizFeedback.Checked -> VoiceContext.QUIZ_FEEDBACK
            app.currentQuestion?.options?.isNotEmpty() == true -> VoiceContext.QUIZ_OPTIONS
            app.currentQuestion != null -> VoiceContext.QUIZ_NUMBER
            else -> VoiceContext.OTHER
        }
        else -> VoiceContext.OTHER
    }

    // ---- Acting on what was said ---------------------------------------------------------------
    private suspend fun act(intent: VoiceIntent) {
        when (intent) {
            is VoiceIntent.Ask -> askTutor(intent.text)
            VoiceIntent.Next -> { if (app.screen != Screen.Quiz) app.startQuiz() else app.nextQuestion(); readQuestion() }
            is VoiceIntent.Choose -> {
                val q = app.currentQuestion ?: return
                if (intent.index !in q.options.indices) {
                    say(phrase("There are only ${q.options.size} options.", "सिर्फ़ ${q.options.size} विकल्प हैं।", "Sirf ${q.options.size} options hain."))
                    return
                }
                app.answer = intent.index.toString()
                submitAndSpeak()
            }
            is VoiceIntent.Answer -> { app.answer = intent.value; submitAndSpeak() }
            VoiceIntent.Check -> if (app.answer.isNotBlank()) submitAndSpeak() else say(phrase("Say your answer first.", "पहले अपना जवाब बोलिए।", "Pehle apna answer bolo."))
            VoiceIntent.Hint -> {
                val hint = app.currentQuestion?.hint
                if (hint == null) say(phrase("There's no hint for this one. Try your best guess.", "इसका कोई संकेत नहीं है।", "Iska koi hint nahi hai. Best guess try karo."))
                else { app.hintsShown = 1; sayContent(phrase("Hint: ", "संकेत: ", "Hint: ") + hint) }
            }
            VoiceIntent.Repeat -> { val last = lastSpoken; if (last != null) speakNow(last.first, last.second) else readQuestion() }
            VoiceIntent.StopSpeaking -> { synth?.stop() }
            VoiceIntent.HandsFreeOff -> { handsFree = false; say(phrase("Okay, hands-free is off.", "ठीक है, हैंड्स-फ़्री बंद।", "Theek hai, hands-free off.")) }
            VoiceIntent.OpenWhiteboard -> {
                val board = app.messages.lastOrNull { it.whiteboard != null }?.whiteboard
                if (board != null) app.openWhiteboard = board
                else app.messages.lastOrNull { it.fromStudent }?.let { app.drawOnWhiteboard(it.text) }
            }
            VoiceIntent.CloseWhiteboard -> { app.openWhiteboard = null }
            VoiceIntent.NewChat -> { app.newChat(); say(phrase("New chat. What shall we learn?", "नई बातचीत। क्या सीखें?", "Naya chat. Kya seekhna hai?")) }
            VoiceIntent.ExplainWithTutor -> { app.explainCurrentQuestion(); speakLatestReply() }
            is VoiceIntent.Go -> when (intent.place) {
                VoiceIntent.Place.PRACTICE -> { app.startQuiz(); readQuestion() }
                VoiceIntent.Place.HOME -> { app.screen = Screen.Home; say(phrase("Home.", "होम।", "Home.")) }
                VoiceIntent.Place.TUTOR -> { app.screen = Screen.Tutor; say(phrase("I'm listening. Ask your question.", "पूछिए, मैं सुन रहा हूँ।", "Poochho, main sun raha hoon.")) }
                VoiceIntent.Place.SETUP -> { app.screen = Screen.Setup }
            }
            is VoiceIntent.SwitchLanguage -> {
                app.pinnedLanguage = intent.language
                val hadReply = app.screen == Screen.Tutor && app.messages.any { !it.fromStudent }
                if (hadReply) {
                    askTutor(
                        when (intent.language) {
                            TutorLanguage.HINDI -> "यही बात हिंदी में समझाइए।"
                            TutorLanguage.HINGLISH -> "Yahi cheez Hinglish mein samjhao."
                            TutorLanguage.ENGLISH -> "Please explain that again in English."
                        },
                    )
                } else {
                    say(phrase("Okay, English from now on.", "ठीक है, अब से हिंदी में।", "Theek hai, ab se Hinglish mein."))
                }
            }
            VoiceIntent.Nothing -> if (app.screen == Screen.Quiz && app.feedback !is QuizFeedback.Checked) {
                say(phrase("Say your answer, or say hint.", "अपना जवाब बोलिए, या संकेत बोलिए।", "Apna answer bolo, ya hint bolo."))
            }
        }
    }

    private suspend fun askTutor(text: String) {
        if (!app.modelReady) {
            say(phrase("The AI model isn't set up yet. Open AI model to add it.", "AI मॉडल अभी सेट नहीं है।", "AI model abhi set nahi hai."))
            return
        }
        if (app.screen != Screen.Tutor) app.screen = Screen.Tutor
        app.ask(text)
        speakLatestReply()
    }

    /**
     * Speaks the tutor's reply while it is still being written: each finished sentence is read
     * out as soon as it appears, so the student hears the answer start within a second or two.
     */
    private suspend fun speakLatestReply() {
        phase = VoicePhase.THINKING
        val reply = app.messages.lastOrNull { !it.fromStudent } ?: return
        val id = reply.id
        val question = app.messages.lastOrNull { it.fromStudent }?.text.orEmpty()
        var lang = app.pinnedLanguage ?: LanguageDetector.detect(question, app.activeLanguage)
        var spoken = 0
        while (true) {
            val msg = app.messages.firstOrNull { it.id == id } ?: return
            val done = !msg.streaming
            msg.language?.let { lang = it }
            val upTo = if (done) msg.text.length else SpokenText.speakableLength(msg.text)
            if (upTo > spoken) {
                val chunk = msg.text.substring(spoken, upTo)
                spoken = upTo
                speakNow(SpokenText.forSpeech(chunk, lang), lang)
                if (!done) phase = VoicePhase.THINKING
                continue
            }
            if (done) break
            // Wait for more text (or the end of the reply) before looking again.
            snapshotFlow { app.messages.firstOrNull { it.id == id }?.let { it.text.length to it.streaming } }
                .first { it == null || it.first != msg.text.length || !it.second }
        }
        val finished = app.messages.firstOrNull { it.id == id }
        if (finished?.whiteboard != null && handsFree) {
            say(phrase("I've drawn it on the whiteboard.", "मैंने व्हाइटबोर्ड पर बनाया है।", "Maine whiteboard par bana diya hai."))
        }
    }

    private suspend fun submitAndSpeak() {
        app.submitAnswer()
        snapshotFlow { app.submitting }.first { !it }
        val res = (app.feedback as? QuizFeedback.Checked)?.result ?: return
        val q = app.currentQuestion
        if (res.correct) {
            say(phrase("Correct! Well done. Say next question.", "सही जवाब! शाबाश। अगला सवाल बोलिए।", "Sahi jawab! Shabaash. Agla question bolo."))
        } else {
            val right = q?.let { if (it.options.isNotEmpty()) it.answer.toIntOrNull()?.let { i -> "option ${'A' + i}, " + (it.options.getOrNull(i) ?: "") } else it.answer }
            sayContent(phrase("Not quite. The answer is ", "सही जवाब है ", "Sahi answer hai ") + (right ?: "") + ".")
            res.solutionSteps.forEach { sayContent(it) }
            say(phrase("Say next question, or explain, to go through it with me.", "अगला सवाल बोलिए, या समझाओ बोलिए।", "Agla question bolo, ya samjhao bolo."))
        }
    }

    private suspend fun readQuestion() {
        delay(150)
        val q = app.currentQuestion ?: return
        val sb = StringBuilder(q.prompt)
        q.options.forEachIndexed { i, o -> sb.append("\nOption ${'A' + i}: ").append(o).append('.') }
        sayContent(sb.toString())
    }

    // ---- Speaking --------------------------------------------------------------------------------
    private fun spokenLanguage() = app.pinnedLanguage ?: app.activeLanguage

    private fun phrase(en: String, hi: String, hinglish: String) = when (spokenLanguage()) {
        TutorLanguage.HINDI -> hi
        TutorLanguage.HINGLISH -> hinglish
        TutorLanguage.ENGLISH -> en
    }

    /** Questions and solutions are written in English: read them with the English voice. */
    private suspend fun sayContent(text: String) = speakNow(SpokenText.forSpeech(text, TutorLanguage.ENGLISH), TutorLanguage.ENGLISH)

    private suspend fun say(text: String) = speakNow(text, spokenLanguage())

    private suspend fun speakNow(text: String, language: TutorLanguage) {
        lastSpoken = text to language
        val s = synth ?: return
        if (!s.available || text.isBlank()) return
        phase = VoicePhase.SPEAKING
        try {
            for (sentence in SpokenText.sentences(text)) s.speak(sentence, language)
        } finally {
            phase = VoicePhase.IDLE
        }
    }
}
