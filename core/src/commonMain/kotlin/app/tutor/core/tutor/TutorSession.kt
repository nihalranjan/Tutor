package app.tutor.core.tutor

import app.tutor.core.llm.GenerationParams
import app.tutor.core.llm.LlmEngine
import app.tutor.core.model.ChatFormat
import app.tutor.core.whiteboard.WhiteboardGrammar
import app.tutor.core.whiteboard.WhiteboardParser
import app.tutor.core.whiteboard.WhiteboardScene
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/** Source of curated content. In the app this calls the backend API online. */
interface ContentSource {
    /** Returns the chapter passages most relevant to the question (server-side search). */
    suspend fun passagesFor(subject: String, topic: String, question: String, limit: Int = 3): List<ContentPassage>
}

/** One streamed update of a tutor reply. */
sealed interface TutorEvent {
    data class Token(val textSoFar: String) : TutorEvent
    data class Done(val text: String, val whiteboard: WhiteboardScene?, val language: TutorLanguage) : TutorEvent
}

/**
 * One conversation between a student and the on-device tutor: grounds every turn on fetched
 * content, adapts to level and language, and keeps the prompt inside the model's context window.
 */
class TutorSession(
    private val engine: LlmEngine,
    private val content: ContentSource,
    private val chatFormat: ChatFormat,
    var student: StudentContext,
    private val contextLength: Int = 4096,
    private val maxReplyTokens: Int = 400,
) {
    private val history = mutableListOf<ChatMessage>()
    var language: TutorLanguage = TutorLanguage.ENGLISH
        private set
    /** When true, the student picked a language and detection is off. */
    var languagePinned: Boolean = false

    val transcript: List<ChatMessage> get() = history.toList()

    fun pinLanguage(lang: TutorLanguage?) {
        languagePinned = lang != null
        if (lang != null) language = lang
    }

    fun ask(question: String): Flow<TutorEvent> = flow {
        if (!languagePinned) language = LanguageDetector.detect(question, fallback = language)
        val passages = runCatching { content.passagesFor(student.subject, student.topic, question) }
            .getOrDefault(emptyList())

        val system = PromptBuilder.systemPrompt(student, language, passages)
        val budget = contextLength - maxReplyTokens - PromptBuilder.estimateTokens(system) - 64
        history += ChatMessage(Role.USER, question)
        val window = PromptBuilder.trimHistory(history, budget.coerceAtLeast(256))
        val prompt = ChatTemplate.render(chatFormat, listOf(ChatMessage(Role.SYSTEM, system)) + window)

        val sb = StringBuilder()
        engine.generate(prompt, GenerationParams(maxTokens = maxReplyTokens)).collect { piece ->
            sb.append(piece)
            emit(TutorEvent.Token(visibleText(sb.toString())))
        }
        val (text, scene) = WhiteboardParser.split(sb.toString())
        history += ChatMessage(Role.ASSISTANT, sb.toString())
        emit(TutorEvent.Done(text, scene, language))
    }

    /** Asks the model for a whiteboard scene with grammar-constrained output, so it always parses. */
    suspend fun drawWhiteboard(about: String): WhiteboardScene? {
        val system = "You draw clear whiteboard explanations for a ${student.level.label.lowercase()} " +
            "${student.grade} student. Output only JSON. Coordinates 0-100, origin top-left. " +
            "Use 2 to 5 steps; each step adds a few shapes and one short sentence in 'say'. " +
            "A text shape may hold a LaTeX formula wrapped in dollar signs, e.g. \$x^2 + 1\$. " +
            PromptBuilder.languageGuidance(language)
        val prompt = ChatTemplate.render(
            chatFormat,
            listOf(ChatMessage(Role.SYSTEM, system), ChatMessage(Role.USER, "Explain on the whiteboard: $about")),
        )
        val sb = StringBuilder()
        engine.generate(prompt, GenerationParams(maxTokens = 700, temperature = 0.3f, grammar = WhiteboardGrammar.GBNF))
            .collect { sb.append(it) }
        return WhiteboardParser.parse(sb.toString())
    }

    fun reset() = history.clear()

    /** Hides a whiteboard block while it is still streaming in. */
    private fun visibleText(raw: String): String {
        val i = raw.indexOf("```whiteboard")
        return (if (i >= 0) raw.substring(0, i) else raw).trimEnd()
    }
}
