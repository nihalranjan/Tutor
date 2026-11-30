package app.tutor.core

import app.tutor.core.learning.Level
import app.tutor.core.llm.EngineConfig
import app.tutor.core.llm.GenerationParams
import app.tutor.core.llm.GenerationStats
import app.tutor.core.llm.LlmEngine
import app.tutor.core.model.ChatFormat
import app.tutor.core.model.DeviceProfile
import app.tutor.core.model.BenchmarkResult
import app.tutor.core.model.ModelManifest
import app.tutor.core.model.ModelSpec
import app.tutor.core.model.ModelTier
import app.tutor.core.model.TierSelector
import app.tutor.core.tutor.ChatMessage
import app.tutor.core.tutor.ChatTemplate
import app.tutor.core.tutor.ContentPassage
import app.tutor.core.tutor.ContentSource
import app.tutor.core.tutor.LanguageDetector
import app.tutor.core.tutor.PromptBuilder
import app.tutor.core.tutor.Role
import app.tutor.core.tutor.StudentContext
import app.tutor.core.tutor.TutorEvent
import app.tutor.core.tutor.TutorLanguage
import app.tutor.core.tutor.TutorSession
import app.tutor.core.whiteboard.ShapeType
import app.tutor.core.whiteboard.WhiteboardParser
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.asFlow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FakeEngine(private val reply: String) : LlmEngine {
    var lastPrompt = ""
    var lastParams: GenerationParams? = null
    override val isLoaded = true
    override val lastStats: GenerationStats? = null
    override suspend fun load(modelPath: String, config: EngineConfig) {}
    override fun generate(prompt: String, params: GenerationParams): Flow<String> {
        lastPrompt = prompt
        lastParams = params
        return reply.chunked(7).asFlow()
    }
    override fun close() {}
}

class TutorTest {
    private val student = StudentContext(
        firstName = "Asha", grade = "Class 10", board = "CBSE", subject = "Maths",
        topic = "Quadratic equations", level = Level.BEGINNER, weakConcepts = listOf("discriminant"),
    )

    private val content = object : ContentSource {
        override suspend fun passagesFor(subject: String, topic: String, question: String, limit: Int) =
            listOf(ContentPassage("Discriminant", "For ax^2+bx+c=0, D = b^2 - 4ac."))
    }

    @Test
    fun detectsHindiHinglishAndEnglish() {
        assertEquals(TutorLanguage.HINDI, LanguageDetector.detect("द्विघात समीकरण क्या है?"))
        assertEquals(TutorLanguage.HINGLISH, LanguageDetector.detect("discriminant kya hota hai, samjhao"))
        assertEquals(TutorLanguage.HINGLISH, LanguageDetector.detect("samajh nahi aaya"))
        assertEquals(TutorLanguage.ENGLISH, LanguageDetector.detect("What is the discriminant of a quadratic?"))
        assertEquals(TutorLanguage.ENGLISH, LanguageDetector.detect("Go to the next one"))
    }

    @Test
    fun systemPromptCarriesLevelLanguageAndContent() {
        val p = PromptBuilder.systemPrompt(student, TutorLanguage.HINGLISH, listOf(ContentPassage("T", "D = b^2 - 4ac")))
        assertContains(p, "Beginner")
        assertContains(p, "Hinglish")
        assertContains(p, "discriminant")
        assertContains(p, "D = b^2 - 4ac")
    }

    @Test
    fun chatMlDisablesThinkingAndGemmaFoldsSystem() {
        val msgs = listOf(ChatMessage(Role.SYSTEM, "sys"), ChatMessage(Role.USER, "hi"))
        val q = ChatTemplate.render(ChatFormat.CHATML_QWEN3, msgs)
        assertTrue(q.endsWith("<|im_start|>assistant\n<think>\n\n</think>\n\n"))
        val g = ChatTemplate.render(ChatFormat.GEMMA, msgs)
        assertEquals("<start_of_turn>user\nsys\n\nhi<end_of_turn>\n<start_of_turn>model\n", g)
    }

    @Test
    fun historyTrimKeepsNewestTurns() {
        val long = "x".repeat(400)
        val history = (1..10).flatMap { listOf(ChatMessage(Role.USER, "$it $long"), ChatMessage(Role.ASSISTANT, long)) }
        val kept = PromptBuilder.trimHistory(history, tokenBudget = 350)
        assertTrue(kept.size in 2..4)
        assertEquals(Role.USER, kept.first().role)
        assertTrue(kept.first().content.startsWith("9 ") || kept.first().content.startsWith("10 "))
    }

    @Test
    fun sessionStreamsAndSplitsWhiteboard() = runTest {
        val reply = "Dekho, D = b^2 - 4ac.\n```whiteboard\n{\"title\":\"D\",\"steps\":[{\"say\":\"Formula\",\"draw\":[{\"type\":\"text\",\"x\":10,\"y\":20,\"text\":\"D = b^2 - 4ac\"}]}]}\n```"
        val engine = FakeEngine(reply)
        val session = TutorSession(engine, content, ChatFormat.CHATML_QWEN3, student)
        val events = session.ask("discriminant kya hai?").toList()
        val done = events.last() as TutorEvent.Done
        assertEquals("Dekho, D = b^2 - 4ac.", done.text)
        assertEquals(TutorLanguage.HINGLISH, done.language)
        assertNotNull(done.whiteboard)
        assertEquals(ShapeType.TEXT, done.whiteboard!!.steps[0].draw[0].type)
        // The whiteboard JSON never shows in the streamed text.
        events.filterIsInstance<TutorEvent.Token>().forEach { assertTrue("{" !in it.textSoFar) }
        assertContains(engine.lastPrompt, "D = b^2 - 4ac.")
        assertEquals(2, session.transcript.size)
    }

    @Test
    fun drawWhiteboardUsesGrammar() = runTest {
        val engine = FakeEngine("""{"title":"Parabola","steps":[{"say":"Axis","draw":[{"type":"line","x":0,"y":50,"x2":100,"y2":50}]}]}""")
        val session = TutorSession(engine, content, ChatFormat.CHATML_QWEN3, student)
        val scene = session.drawWhiteboard("y = x^2")
        assertNotNull(scene)
        assertNotNull(engine.lastParams?.grammar)
    }

    @Test
    fun parserRejectsGarbageAndOffGridShapes() {
        assertNull(WhiteboardParser.parse("not json"))
        val s = WhiteboardParser.parse("""{"title":"t","steps":[{"say":"s","draw":[{"type":"point","x":500,"y":1},{"type":"point","x":5,"y":5}]}]}""")
        assertEquals(1, s!!.steps[0].draw.size)
    }

    private fun spec(tier: ModelTier, ram: Int, sizeMb: Long) =
        ModelSpec("m-$tier", "M", tier, "https://x/$tier", "00", sizeMb * 1024 * 1024, ram)

    private val manifest = ModelManifest(
        1,
        listOf(spec(ModelTier.LITE, 800, 400), spec(ModelTier.STANDARD, 1600, 1100), spec(ModelTier.PLUS, 3200, 2500), spec(ModelTier.PRO, 6000, 5000)),
    )

    @Test
    fun tierSelection() {
        fun phone(ram: Int) = DeviceProfile(ram, ram / 2, 8, 20_000, isMobile = true)
        assertEquals(ModelTier.LITE, TierSelector.recommend(phone(3 * 1024), manifest)!!.tier)
        assertEquals(ModelTier.STANDARD, TierSelector.recommend(phone(4 * 1024), manifest)!!.tier)
        assertEquals(ModelTier.PLUS, TierSelector.recommend(phone(12 * 1024), manifest)!!.tier)
        val desktop = DeviceProfile(16 * 1024, 8 * 1024, 8, 50_000, isMobile = false)
        assertEquals(ModelTier.PRO, TierSelector.recommend(desktop, manifest)!!.tier)
        // Slow benchmark steps down one tier.
        assertEquals(ModelTier.PLUS, TierSelector.recommend(desktop, manifest, BenchmarkResult(50.0, 3.0))!!.tier)
        // Not enough storage for anything.
        assertNull(TierSelector.recommend(phone(4 * 1024).copy(freeStorageMb = 500), manifest))
    }
}
