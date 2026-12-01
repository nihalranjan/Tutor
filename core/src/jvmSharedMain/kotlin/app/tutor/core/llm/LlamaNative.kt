package app.tutor.core.llm

/** Receives generated text pieces from native code. Return false to stop generation. */
fun interface TokenSink {
    fun onPiece(piece: String): Boolean
}

/**
 * JNI bindings to native/tutor_llama.cpp. The library is built by CMake: by the Android Gradle
 * plugin for Android, and by the `:app:buildNative` task for desktop.
 */
object LlamaNative {
    @Volatile private var loaded = false

    @Synchronized
    fun ensureLoaded() {
        if (loaded) return
        val explicit = System.getProperty("tutor.llama.lib")
        // Installed desktop app: the library sits in Compose's app resources folder.
        val bundled = System.getProperty("compose.application.resources.dir")?.let { dir ->
            listOf("tutor_llama.dll", "libtutor_llama.so", "libtutor_llama.dylib")
                .map { java.io.File(dir, it) }
                .firstOrNull { it.exists() }
        }
        when {
            explicit != null -> System.load(explicit)
            bundled != null -> System.load(bundled.absolutePath)
            else -> System.loadLibrary("tutor_llama")
        }
        nativeInit()
        loaded = true
    }

    @JvmStatic external fun nativeInit()

    /** @return a handle, or 0 if the model failed to load. */
    @JvmStatic external fun nativeLoad(path: String, nCtx: Int, nThreads: Int, nGpuLayers: Int): Long

    /**
     * Runs one generation. Long array result: [promptTokens, generatedTokens, promptMs, genMs],
     * or null on error.
     */
    @JvmStatic external fun nativeGenerate(
        handle: Long,
        prompt: String,
        maxTokens: Int,
        temperature: Float,
        topP: Float,
        topK: Int,
        repeatPenalty: Float,
        seed: Int,
        grammar: String?,
        sink: TokenSink,
    ): LongArray?

    @JvmStatic external fun nativeFree(handle: Long)

    @JvmStatic external fun nativeSystemInfo(): String
}
