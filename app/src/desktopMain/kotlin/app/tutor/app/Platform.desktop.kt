package app.tutor.app.data

import app.tutor.core.model.DeviceProfile
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import java.io.File
import java.lang.management.ManagementFactory
import javax.swing.JFileChooser
import javax.swing.filechooser.FileNameExtensionFilter

actual object Platform {
    actual val name: String = System.getProperty("os.name")
    actual val isMobile: Boolean = false

    actual fun deviceProfile(modelsDir: File): DeviceProfile {
        val os = ManagementFactory.getOperatingSystemMXBean() as com.sun.management.OperatingSystemMXBean
        modelsDir.mkdirs()
        return DeviceProfile(
            totalRamMb = (os.totalMemorySize / (1024 * 1024)).toInt(),
            availableRamMb = (os.freeMemorySize / (1024 * 1024)).toInt(),
            cpuCores = Runtime.getRuntime().availableProcessors(),
            freeStorageMb = modelsDir.usableSpace / (1024 * 1024),
            isMobile = false,
        )
    }

    actual fun modelsDir(): File {
        val home = System.getProperty("user.home")
        val base = when {
            name.startsWith("Windows") -> File(System.getenv("LOCALAPPDATA") ?: "$home/AppData/Local", "Tutor")
            name.startsWith("Mac") -> File(home, "Library/Application Support/Tutor")
            else -> File(System.getenv("XDG_DATA_HOME") ?: "$home/.local/share", "tutor")
        }
        return File(base, "models").apply { mkdirs() }
    }

    actual fun httpClient(): HttpClient = HttpClient(OkHttp)

    actual fun defaultApiBaseUrl(): String = System.getProperty("tutor.api") ?: System.getenv("TUTOR_API") ?: "http://localhost:8080"

    actual val pickModelFile: (suspend () -> File?)? = {
        val chooser = JFileChooser().apply {
            dialogTitle = "Choose a model file"
            fileFilter = FileNameExtensionFilter("Model files (.gguf, .bin)", "gguf", "bin")
        }
        if (chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) chooser.selectedFile else null
    }

    /** Leave a couple of cores for the UI; llama.cpp gains little past physical cores. */
    /** Physical cores: llama.cpp and whisper.cpp get slower, not faster, on hyper-threads. */
    actual fun recommendedThreads(): Int = (Runtime.getRuntime().availableProcessors() / 2).coerceIn(2, 8)

    /** Bundled Noto Sans Devanagari (OFL) so Hindi renders on any desktop; Latin falls back to the system font. */
    actual fun uiFontFamily(): androidx.compose.ui.text.font.FontFamily? = runCatching {
        androidx.compose.ui.text.font.FontFamily(
            androidx.compose.ui.text.platform.Font("fonts/NotoSansDevanagari.ttf", androidx.compose.ui.text.font.FontWeight.Normal),
            androidx.compose.ui.text.platform.Font("fonts/NotoSansDevanagari.ttf", androidx.compose.ui.text.font.FontWeight.Bold),
        )
    }.getOrNull()

    actual fun audioSource(): app.tutor.core.voice.AudioSource? = app.tutor.app.voice.JavaSoundAudioSource()
    actual fun speechSynthesizer(): app.tutor.core.voice.SpeechSynthesizer? =
        app.tutor.app.voice.DesktopSpeech().takeIf { it.available }
    actual suspend fun requestMicPermission(): Boolean = true
}
