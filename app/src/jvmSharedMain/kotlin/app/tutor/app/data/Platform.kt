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
    /** Font family able to render Hindi, when the platform lacks one. */
    fun uiFontFamily(): androidx.compose.ui.text.font.FontFamily?
}
