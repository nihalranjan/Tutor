package app.tutor.app.data

import app.tutor.core.model.DeviceProfile
import io.ktor.client.HttpClient
import java.io.File

/** Things only the platform knows. */
expect object Platform {
    val name: String
    val isMobile: Boolean
    fun deviceProfile(modelsDir: File): DeviceProfile
    fun modelsDir(): File
    fun httpClient(): HttpClient
    fun defaultApiBaseUrl(): String
    /** Lets a tester point the app at a GGUF already on the device. Null if unsupported. */
    val pickModelFile: (suspend () -> File?)?
    fun recommendedThreads(): Int
    /** Microphone at 16 kHz mono, or null when the platform has none. */
    fun audioSource(): app.tutor.core.voice.AudioSource?
    /** The device's own offline text-to-speech voices, or null when none are installed. */
    fun speechSynthesizer(): app.tutor.core.voice.SpeechSynthesizer?
    /** Asks for microphone access where the OS requires it. */
    suspend fun requestMicPermission(): Boolean
    /** Font family able to render Hindi, when the platform lacks one. */
    fun uiFontFamily(): androidx.compose.ui.text.font.FontFamily?
}
