package app.tutor.app

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import app.tutor.app.data.ApiClient
import app.tutor.app.data.AppState
import app.tutor.app.data.Screen
import app.tutor.core.llm.EngineConfig
import app.tutor.core.llm.GenerationParams
import app.tutor.core.llm.GenerationStats
import app.tutor.core.llm.LlmEngine
import app.tutor.core.model.ModelDownloader
import app.tutor.server.tutorModule
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import java.net.ServerSocket
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertTrue

private object SilentSynth : app.tutor.core.voice.SpeechSynthesizer {
    override val available = true
    override suspend fun speak(text: String, language: app.tutor.core.tutor.TutorLanguage) {}
    override fun stop() {}
}

private object SilentMic : app.tutor.core.voice.AudioSource {
    override fun frames() = kotlinx.coroutines.flow.flowOf(FloatArray(480))
}

/** Scripted engine for UI tests only: replays a fixed tutor reply with a whiteboard. */
private class ScriptedEngine : LlmEngine {
    override val isLoaded = true
    override val lastStats: GenerationStats? = null
    override suspend fun load(modelPath: String, config: EngineConfig) {}
    override fun generate(prompt: String, params: GenerationParams): Flow<String> = flow {
        val reply = "Dekho, discriminant batata hai ki roots kaise honge:\n\n" +
            "\$\$D = b^2 - 4ac, \\quad x = \\frac{-b \\pm \\sqrt{D}}{2a}\$\$\n\n" +
            "• \$D > 0\$: do alag real roots\n• \$D = 0\$: dono roots barabar\n• \$D < 0\$: koi real root nahi\n\n" +
            "Chalo check karte hain: \$x^2 - 6x + 9 = 0\$ ka \$D\$ kya hoga?\n" +
            "```whiteboard\n{\"title\":\"Discriminant and the parabola\",\"steps\":[" +
            "{\"say\":\"Yeh x-axis hai.\",\"draw\":[{\"type\":\"arrow\",\"x\":5,\"y\":70,\"x2\":95,\"y2\":70,\"color\":\"muted\"}]}," +
            "{\"say\":\"D > 0: parabola axis ko do jagah kaatta hai.\",\"draw\":[{\"type\":\"point\",\"x\":22,\"y\":70,\"color\":\"good\"},{\"type\":\"point\",\"x\":42,\"y\":70,\"color\":\"good\"},{\"type\":\"text\",\"x\":20,\"y\":15,\"text\":\"\$D > 0\$\",\"color\":\"primary\"}]}," +
            "{\"say\":\"D = 0: sirf ek jagah chhoota hai.\",\"draw\":[{\"type\":\"point\",\"x\":64,\"y\":70,\"color\":\"accent\"},{\"type\":\"text\",\"x\":56,\"y\":15,\"text\":\"\$D = 0\$\",\"color\":\"primary\"}]}" +
            "]}\n```"
        for (piece in reply.chunked(6)) emit(piece)
    }
    override fun close() {}
}

@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
class ScreenshotTest {
    private lateinit var out: File
    private var server: io.ktor.server.engine.EmbeddedServer<*, *>? = null
    private var port = 0

    @BeforeTest
    fun setUp() {
        out = File(System.getProperty("tutor.screenshots") ?: "build/screenshots").apply { mkdirs() }
        port = ServerSocket(0).use { it.localPort }
        server = embeddedServer(Netty, port = port) { tutorModule() }.start(wait = false)
        System.setProperty("user.home", Files.createTempDirectory("home").toString())
    }

    @AfterTest
    fun tearDown() {
        server?.stop(100, 500)
    }

    private fun newState(server: String = "http://localhost:$port"): AppState {
        val http = HttpClient(OkHttp)
        return AppState(
            ApiClient(http, server),
            ModelDownloader(http, Files.createTempDirectory("models").toFile()),
            engine = ScriptedEngine(),
            dispatcher = Dispatchers.Default,
            synth = SilentSynth,
            audio = SilentMic,
        )
    }

    private fun shoot(name: String, state: AppState, width: Int, height: Int, dark: Boolean = false, settleMs: Long = 2500, before: (AppState) -> Unit = {}) {
        val scene = ImageComposeScene(width, height, Density(if (width < 600) 2.5f else 1.5f)) { TutorApp(state, dark) }
        try {
            val start = System.nanoTime()
            var t = 0L
            var acted = false
            while (t < settleMs * 1_000_000) {
                androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications()
                scene.render(t)
                Thread.sleep(16)
                t = System.nanoTime() - start
                if (!acted && t > 600_000_000) {
                    before(state)
                    acted = true
                }
            }
            androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications()
            scene.render(t + 16_000_000)
            val img = scene.render(t + 32_000_000)
            val png = img.encodeToData(EncodedImageFormat.PNG)!!.bytes
            File(out, "$name.png").writeBytes(png)
        } finally {
            scene.close()
        }
    }

    @Test
    fun renderScreens() {
        // Desktop
        shoot("desktop-home", newState(), 1440, 900) { it.screen = Screen.Home }
        shoot("desktop-setup", newState(), 1440, 900) { it.screen = Screen.Setup }
        shoot("desktop-tutor", newState(), 1440, 900, settleMs = 6000) {
            it.screen = Screen.Tutor
            it.ask("Discriminant kya hota hai? Simple mein samjhao")
        }
        shoot("desktop-tutor-hindi-chips", newState(), 1440, 900) { it.screen = Screen.Tutor }
        shoot("desktop-quiz", newState(), 1440, 900, settleMs = 4000) { it.startQuiz() }
        shoot("desktop-quiz-wrong", newState(), 1440, 900, settleMs = 5000) { s ->
            s.startQuiz()
            Thread.sleep(300)
            s.answer = if (s.currentQuestion?.options?.isNotEmpty() == true) "3" else "999"
            s.submitAnswer()
        }
        shoot("desktop-whiteboard", newState(), 1440, 900, settleMs = 9000) { s ->
            s.screen = Screen.Tutor
            s.ask("Discriminant kya hota hai? Simple mein samjhao")
            Thread {
                Thread.sleep(3000)
                s.openWhiteboard = s.messages.lastOrNull { it.whiteboard != null }?.whiteboard
            }.start()
        }
        shoot("desktop-voice-tutor", newState(), 1440, 900, settleMs = 7000) { s ->
            s.screen = Screen.Tutor
            s.ask("Discriminant kya hota hai? Simple mein samjhao")
            Thread {
                Thread.sleep(3500)
                s.openWhiteboard = null
                s.voice.previewForScreenshots(app.tutor.app.data.VoicePhase.SPEAKING, "Discriminant kya hota hai? Simple mein samjhao", handsFree = true)
            }.start()
        }
        shoot("desktop-home-dark", newState(), 1440, 900, dark = true) { it.screen = Screen.Home }
        // Phone (portrait, 412x915 dp at 2.5x)
        shoot("phone-setup", newState(), 1030, 2288) { it.screen = Screen.Setup }
        // A phone that can't reach the server yet: the address field is shown.
        shoot("phone-setup-offline", newState("http://127.0.0.1:1"), 1030, 2288) { it.screen = Screen.Setup }
        shoot("phone-home", newState(), 1030, 2288) { it.screen = Screen.Home }
        shoot("phone-voice-quiz", newState(), 1030, 2288, settleMs = 4000) { s ->
            s.startQuiz()
            s.voice.previewForScreenshots(app.tutor.app.data.VoicePhase.LISTENING, "Option B", handsFree = true, level = 0.7f)
        }
        shoot("phone-tutor", newState(), 1030, 2288, settleMs = 6000) {
            it.screen = Screen.Tutor
            it.ask("Discriminant kya hota hai? Simple mein samjhao")
        }
        shoot("phone-quiz", newState(), 1030, 2288, settleMs = 4000) { it.startQuiz() }
        shoot("phone-quiz-wrong", newState(), 1030, 2288, settleMs = 5000) { s ->
            s.startQuiz()
            Thread.sleep(300)
            s.answer = if (s.currentQuestion?.options?.isNotEmpty() == true) "3" else "999"
            s.submitAnswer()
        }
        assertTrue(out.listFiles()!!.count { it.extension == "png" } >= 9)
    }
}
