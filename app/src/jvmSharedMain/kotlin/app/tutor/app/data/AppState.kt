package app.tutor.app.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.tutor.core.api.AttemptRequest
import app.tutor.core.api.AttemptResult
import app.tutor.core.api.Chapter
import app.tutor.core.api.StudentProgress
import app.tutor.core.learning.AdaptiveQuiz
import app.tutor.core.learning.ConceptMastery
import app.tutor.core.learning.Level
import app.tutor.core.learning.Question
import app.tutor.core.llm.EngineConfig
import app.tutor.core.llm.LlamaCppEngine
import app.tutor.core.llm.LlmEngine
import app.tutor.core.model.ChatFormat
import app.tutor.core.model.DeviceProfile
import app.tutor.core.model.DownloadState
import app.tutor.core.model.ModelDownloader
import app.tutor.core.model.ModelManifest
import app.tutor.core.model.ModelSpec
import app.tutor.core.model.ModelTier
import app.tutor.core.model.TierRecommendation
import app.tutor.core.model.TierSelector
import app.tutor.core.tutor.StudentContext
import app.tutor.core.tutor.TutorEvent
import app.tutor.core.tutor.TutorLanguage
import app.tutor.core.tutor.TutorSession
import app.tutor.core.whiteboard.WhiteboardScene
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File
import java.util.Properties

enum class Screen { Setup, Home, Tutor, Quiz }

data class UiMessage(
    val id: Long,
    val fromStudent: Boolean,
    val text: String,
    val whiteboard: WhiteboardScene? = null,
    val streaming: Boolean = false,
    val language: TutorLanguage? = null,
)

sealed interface QuizFeedback {
    data object None : QuizFeedback
    data class Checked(val result: AttemptResult) : QuizFeedback
}

/**
 * The app's single state holder. Plain Compose state, no DI framework, so the flow from tap to
 * model to backend stays easy to follow while Phase 0 settles.
 */
class AppState(
    private val api: ApiClient,
    private val downloader: ModelDownloader,
    private val engine: LlmEngine = LlamaCppEngine(),
    val studentId: String = "demo-student",
    dispatcher: kotlinx.coroutines.CoroutineDispatcher = Dispatchers.Main,
    recognizer: app.tutor.core.voice.SpeechRecognizer? = app.tutor.core.voice.WhisperRecognizer(),
    synth: app.tutor.core.voice.SpeechSynthesizer? = runCatching { Platform.speechSynthesizer() }.getOrNull(),
    audio: app.tutor.core.voice.AudioSource? = runCatching { Platform.audioSource() }.getOrNull(),
) {
    private val scope = CoroutineScope(SupervisorJob() + dispatcher)
    private val settingsFile = File(Platform.modelsDir().parentFile, "tutor.properties")
    private val settings = Properties().apply { if (settingsFile.exists()) settingsFile.inputStream().use { load(it) } }

    /** Where lessons, questions and progress come from. Editable so a phone can reach a PC on the same Wi‑Fi. */
    var serverUrl by mutableStateOf(settings.getProperty("serverUrl") ?: api.baseUrl)
        private set

    init { api.baseUrl = serverUrl }

    /** Hands-free voice: listening, commands and spoken replies. */
    val voice = VoiceAssistant(
        app = this, scope = scope, recognizer = recognizer, synth = synth, audio = audio, downloader = downloader,
        setting = { settings.getProperty(it) },
        saveSetting = { k, v -> settings.setProperty(k, v); saveSettings() },
    )

    var screen by mutableStateOf(Screen.Setup)
    var online by mutableStateOf(true)
    var banner by mutableStateOf<String?>(null)

    // ---- Model setup --------------------------------------------------------------------------
    var device by mutableStateOf<DeviceProfile?>(null)
    var manifest by mutableStateOf<ModelManifest?>(null)
    var recommendation by mutableStateOf<TierRecommendation?>(null)
    var selectedTier by mutableStateOf<ModelTier?>(null)
    var download by mutableStateOf<DownloadState?>(null)
    var modelName by mutableStateOf<String?>(null)
    var modelLoading by mutableStateOf(false)
    private var chatFormat = ChatFormat.CHATML_QWEN3
    private var contextLength = 4096
    private var downloadJob: Job? = null

    // ---- Learning -----------------------------------------------------------------------------
    var chapter by mutableStateOf<Chapter?>(null)
    var progress by mutableStateOf<StudentProgress?>(null)
    val level: Level get() = progress?.level ?: Level.BEGINNER

    // ---- Tutor chat ---------------------------------------------------------------------------
    val messages = mutableStateListOf<UiMessage>()
    var generating by mutableStateOf(false)
    var pinnedLanguage by mutableStateOf<TutorLanguage?>(null)
    var activeLanguage by mutableStateOf(TutorLanguage.ENGLISH)
    var openWhiteboard by mutableStateOf<WhiteboardScene?>(null)
    private var session: TutorSession? = null
    private var askJob: Job? = null
    private var nextId = 0L

    // ---- Quiz ---------------------------------------------------------------------------------
    var questions by mutableStateOf<List<Question>>(emptyList())
    var currentQuestion by mutableStateOf<Question?>(null)
    var answer by mutableStateOf("")
    var hintsShown by mutableStateOf(0)
    var feedback by mutableStateOf<QuizFeedback>(QuizFeedback.None)
    var submitting by mutableStateOf(false)
    var quizStreak by mutableStateOf(0)
    private val asked = mutableSetOf<String>()

    fun start() {
        scope.launch {
            device = runCatching { Platform.deviceProfile(Platform.modelsDir()) }.getOrNull()
            refreshOnline()
            runCatching { voice.restore() }
            settings.getProperty("modelPath")?.let { path ->
                val f = File(path)
                if (f.exists()) {
                    loadModel(f, settings.getProperty("modelName") ?: f.nameWithoutExtension, ChatFormat.valueOf(settings.getProperty("chatFormat") ?: "CHATML_QWEN3"))
                }
            }
        }
    }

    private suspend fun refreshOnline() {
        try {
            manifest = api.manifest()
            chapter = api.chapters().firstOrNull()
            questions = chapter?.let { api.questions(it.id).questions }.orEmpty()
            progress = api.progress(studentId, daysToExam = 60)
            online = true
            val d = device
            val m = manifest
            if (d != null && m != null) {
                recommendation = TierSelector.recommend(d, m)
                selectedTier = recommendation?.tier
            }
        } catch (e: Exception) {
            online = false
            banner = "Can't reach the Tutor server at $serverUrl. Lessons and quizzes need it; the AI itself runs on this device."
        }
    }

    fun retryOnline() = scope.launch { refreshOnline() }

    /** Accepts "192.168.1.5", "192.168.1.5:8080" or a full URL; saves it and reconnects. */
    fun changeServer(input: String) {
        var url = input.trim().trimEnd('/')
        if (url.isEmpty()) return
        if (!url.startsWith("http://") && !url.startsWith("https://")) url = "http://$url"
        val hostPart = url.substringAfter("://")
        if (url.startsWith("http://") && ':' !in hostPart.substringBefore('/')) url = url.replaceFirst(hostPart.substringBefore('/'), hostPart.substringBefore('/') + ":8080")
        serverUrl = url
        api.baseUrl = url
        settings.setProperty("serverUrl", url)
        saveSettings()
        retryOnline()
    }

    private fun saveSettings() {
        runCatching {
            settingsFile.parentFile.mkdirs()
            settingsFile.outputStream().use { settings.store(it, "Tutor settings") }
        }
    }

    fun startDownload(spec: ModelSpec) {
        downloadJob?.cancel()
        downloadJob = scope.launch {
            downloader.download(spec).collect { state ->
                download = state
                if (state is DownloadState.Done) loadModel(state.file, spec.displayName, spec.chatFormat, spec.contextLength)
            }
        }
    }

    fun cancelDownload() {
        downloadJob?.cancel()
        download = null
    }

    fun useLocalModelFile() {
        val pick = Platform.pickModelFile ?: return
        scope.launch {
            modelLoading = true
            val f = try {
                pick()
            } catch (e: Exception) {
                banner = e.message ?: "Couldn't open that file."
                null
            } finally {
                modelLoading = false
            }
            if (f == null) return@launch
            val format = if (f.name.contains("gemma", ignoreCase = true)) ChatFormat.GEMMA else ChatFormat.CHATML_QWEN3
            loadModel(f, f.nameWithoutExtension, format)
        }
    }

    private suspend fun loadModel(file: File, name: String, format: ChatFormat, ctx: Int = 4096) {
        modelLoading = true
        try {
            engine.load(file.absolutePath, EngineConfig(contextLength = ctx, threads = Platform.recommendedThreads()))
            chatFormat = format
            contextLength = ctx
            modelName = name
            modelReady = true
            session = null
            settings.setProperty("modelPath", file.absolutePath)
            settings.setProperty("modelName", name)
            settings.setProperty("chatFormat", format.name)
            saveSettings()
            if (screen == Screen.Setup) screen = Screen.Home
        } catch (e: Throwable) {
            banner = "Could not load the model: ${e.message}"
        } finally {
            modelLoading = false
        }
    }

    /** Observable copy of engine.isLoaded so screens update when the model finishes loading. */
    var modelReady by mutableStateOf(engine.isLoaded)
        private set

    fun studentContext(): StudentContext {
        val p = progress
        val names = chapter?.concepts?.associate { it.id to it.name }.orEmpty()
        return StudentContext(
            firstName = "Asha",
            grade = chapter?.grade ?: "Class 10",
            board = chapter?.board ?: "CBSE",
            subject = chapter?.subject ?: "Maths",
            topic = chapter?.title ?: "Quadratic Equations",
            level = level,
            weakConcepts = p?.weaknesses.orEmpty(),
            strongConcepts = p?.strengths.orEmpty(),
            recentTopics = messages.filter { it.fromStudent }.takeLast(3).map { it.text.take(40) },
            target = "Score 90%+ in CBSE board exam",
        ).let { ctx -> if (ctx.weakConcepts.isEmpty()) ctx.copy(weakConcepts = p?.plan?.take(2)?.map { names[it.conceptId] ?: it.conceptName }.orEmpty()) else ctx }
    }

    private fun tutorSession(): TutorSession =
        session ?: TutorSession(engine, api, chatFormat, studentContext(), contextLength).also { session = it }

    fun ask(text: String) {
        if (text.isBlank() || generating) return
        if (!engine.isLoaded) {
            banner = "Set up the AI model first."
            screen = Screen.Setup
            return
        }
        val s = tutorSession().apply { student = studentContext(); pinLanguage(pinnedLanguage) }
        messages += UiMessage(nextId++, true, text.trim())
        val replyId = nextId++
        messages += UiMessage(replyId, false, "", streaming = true)
        generating = true
        askJob = scope.launch {
            try {
                s.ask(text.trim()).collect { ev ->
                    val i = messages.indexOfFirst { it.id == replyId }
                    if (i < 0) return@collect
                    when (ev) {
                        is TutorEvent.Token -> messages[i] = messages[i].copy(text = ev.textSoFar)
                        is TutorEvent.Done -> {
                            messages[i] = messages[i].copy(text = ev.text, whiteboard = ev.whiteboard, streaming = false, language = ev.language)
                            activeLanguage = ev.language
                            if (ev.whiteboard != null) openWhiteboard = ev.whiteboard
                        }
                    }
                }
            } catch (e: Exception) {
                val i = messages.indexOfFirst { it.id == replyId }
                if (i >= 0) messages[i] = messages[i].copy(text = "Something went wrong: ${e.message}", streaming = false)
            } finally {
                val i = messages.indexOfFirst { it.id == replyId }
                if (i >= 0 && messages[i].streaming) messages[i] = messages[i].copy(streaming = false)
                generating = false
            }
        }
    }

    fun stop() {
        askJob?.cancel()
    }

    fun drawOnWhiteboard(about: String) {
        if (generating || !engine.isLoaded) return
        generating = true
        scope.launch {
            try {
                tutorSession().drawWhiteboard(about)?.let { openWhiteboard = it }
                    ?: run { banner = "The tutor couldn't draw that one. Try asking in a different way." }
            } finally {
                generating = false
            }
        }
    }

    fun newChat() {
        messages.clear()
        session?.reset()
        openWhiteboard = null
    }

    // ---- Quiz ---------------------------------------------------------------------------------
    fun startQuiz() {
        asked.clear()
        quizStreak = 0
        screen = Screen.Quiz
        nextQuestion()
    }

    fun nextQuestion() {
        val mastery: Map<String, ConceptMastery> = progress?.mastery?.associateBy { it.conceptId }.orEmpty()
        val focus = progress?.plan?.take(2)?.map { it.conceptId }.orEmpty()
        currentQuestion = AdaptiveQuiz.next(questions.filter { it.type != app.tutor.core.learning.QuestionType.SHORT_ANSWER }, mastery, asked, focus)
        currentQuestion?.let { asked += it.id }
        answer = ""
        hintsShown = 0
        feedback = QuizFeedback.None
    }

    fun submitAnswer() {
        val q = currentQuestion ?: return
        if (answer.isBlank() || submitting) return
        submitting = true
        scope.launch {
            try {
                val res = api.submit(AttemptRequest(studentId, q.id, answer, hintsUsed = hintsShown))
                feedback = QuizFeedback.Checked(res)
                quizStreak = if (res.correct) quizStreak + 1 else 0
                progress = api.progress(studentId, daysToExam = 60)
            } catch (e: Exception) {
                banner = "Couldn't save your answer. Check your internet and try again."
            } finally {
                submitting = false
            }
        }
    }

    /** From a wrong quiz answer straight into the tutor, with the question as context. */
    fun explainCurrentQuestion() {
        val q = currentQuestion ?: return
        screen = Screen.Tutor
        val chosen = if (q.options.isNotEmpty()) answer.toIntOrNull()?.let { q.options.getOrNull(it) } ?: answer else answer
        ask("I answered \"$chosen\" for this question and got it wrong: ${q.prompt} Can you explain where I went wrong, step by step?")
    }
}
