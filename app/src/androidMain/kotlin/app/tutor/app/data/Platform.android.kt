package app.tutor.app.data

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import app.tutor.core.model.DeviceProfile
import io.ktor.client.HttpClient
import io.ktor.client.engine.android.Android
import java.io.File

/** Set once from the Application/Activity before the UI starts. */
object AndroidContext {
    lateinit var app: Context
}

actual object Platform {
    actual val name: String = "Android ${Build.VERSION.RELEASE}"
    actual val isMobile: Boolean = true

    actual fun deviceProfile(modelsDir: File): DeviceProfile {
        val am = AndroidContext.app.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val mem = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
        return DeviceProfile(
            totalRamMb = (mem.totalMem / (1024 * 1024)).toInt(),
            availableRamMb = (mem.availMem / (1024 * 1024)).toInt(),
            cpuCores = Runtime.getRuntime().availableProcessors(),
            freeStorageMb = modelsDir.usableSpace / (1024 * 1024),
            isMobile = true,
        )
    }

    /** App-private external storage: not counted in the APK size, removed on uninstall. */
    actual fun modelsDir(): File =
        File(AndroidContext.app.getExternalFilesDir(null) ?: AndroidContext.app.filesDir, "models").apply { mkdirs() }

    actual fun httpClient(): HttpClient = HttpClient(Android) {
        engine {
            connectTimeout = 15_000
            socketTimeout = 60_000
        }
    }

    /** 10.0.2.2 is the host computer from the Android emulator. Replaced by the real API URL per build. */
    actual fun defaultApiBaseUrl(): String = "http://10.0.2.2:8080"

    actual val pickModelFile: (() -> File?)? = null

    /** Big cores only: on phones, small cores slow llama.cpp down. */
    actual fun recommendedThreads(): Int = (Runtime.getRuntime().availableProcessors() / 2).coerceIn(2, 4)

    /** Android ships Noto Devanagari as a system fallback font. */
    actual fun uiFontFamily(): androidx.compose.ui.text.font.FontFamily? = null
}
