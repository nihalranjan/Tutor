package app.tutor.app.data

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import app.tutor.core.model.DeviceProfile
import io.ktor.client.HttpClient
import io.ktor.client.engine.android.Android
import java.io.File
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Set once from the Application/Activity before the UI starts. */
object AndroidContext {
    lateinit var app: Context
}

/** Bridges the runtime microphone permission prompt (owned by the Activity) to suspend code. */
object AndroidMicPermission {
    var launch: (() -> Unit)? = null
    private var pending: CompletableDeferred<Boolean>? = null

    fun onResult(granted: Boolean) {
        pending?.complete(granted)
        pending = null
    }

    internal suspend fun request(): Boolean {
        if (AndroidContext.app.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED) return true
        val start = launch ?: return false
        val d = CompletableDeferred<Boolean>()
        pending?.complete(false)
        pending = d
        start()
        return d.await()
    }
}

/**
 * Bridges the system file picker (owned by the Activity) to suspend code. MainActivity sets
 * [launch] and reports the chosen document through [onResult].
 */
object AndroidModelPicker {
    var launch: (() -> Unit)? = null
    private var pending: CompletableDeferred<Uri?>? = null

    fun onResult(uri: Uri?) {
        pending?.complete(uri)
        pending = null
    }

    internal suspend fun pick(): Uri? {
        val start = launch ?: return null
        val d = CompletableDeferred<Uri?>()
        pending?.complete(null)
        pending = d
        start()
        return d.await()
    }

    /** llama.cpp needs a real file path, so copy the picked document into the models folder. */
    internal suspend fun importModel(uri: Uri, into: File): File = withContext(Dispatchers.IO) {
        val resolver = AndroidContext.app.contentResolver
        val name = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        } ?: "model.gguf"
        require(name.endsWith(".gguf", ignoreCase = true) || name.endsWith(".bin", ignoreCase = true)) { "Please choose a .gguf or .bin model file (you picked $name)." }
        val target = File(into, name)
        val size = resolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: -1L
        if (target.exists() && size > 0 && target.length() == size) return@withContext target
        val tmp = File(into, "$name.part")
        resolver.openInputStream(uri).use { input ->
            requireNotNull(input) { "Couldn't read $name." }
            tmp.outputStream().use { input.copyTo(it, 1 shl 20) }
        }
        tmp.renameTo(target)
        target
    }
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

    /** 10.0.2.2 is the host computer from the Android emulator. On a real phone, set the PC's address in the app. */
    actual fun defaultApiBaseUrl(): String = "http://10.0.2.2:8080"

    actual val pickModelFile: (suspend () -> File?)? = {
        AndroidModelPicker.pick()?.let { AndroidModelPicker.importModel(it, modelsDir()) }
    }

    /** Big cores only: on phones, small cores slow llama.cpp down. */
    actual fun recommendedThreads(): Int = (Runtime.getRuntime().availableProcessors() / 2).coerceIn(2, 4)

    /** Android ships Noto Devanagari as a system fallback font. */
    actual fun uiFontFamily(): androidx.compose.ui.text.font.FontFamily? = null

    actual fun audioSource(): app.tutor.core.voice.AudioSource? = app.tutor.app.voice.AndroidAudioSource()
    private val speech by lazy { app.tutor.app.voice.AndroidSpeech(AndroidContext.app) }
    actual fun speechSynthesizer(): app.tutor.core.voice.SpeechSynthesizer? = speech
    actual suspend fun requestMicPermission(): Boolean = AndroidMicPermission.request()
}
