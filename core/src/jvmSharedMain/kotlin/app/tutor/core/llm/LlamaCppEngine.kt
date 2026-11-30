package app.tutor.core.llm

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean

/** [LlmEngine] backed by llama.cpp through JNI. One generation at a time per engine. */
class LlamaCppEngine : LlmEngine {
    private var handle = 0L
    private val lock = Mutex()

    override val isLoaded: Boolean get() = handle != 0L
    override var lastStats: GenerationStats? = null
        private set

    override suspend fun load(modelPath: String, config: EngineConfig) = withContext(Dispatchers.IO) {
        lock.withLock {
            LlamaNative.ensureLoaded()
            if (handle != 0L) LlamaNative.nativeFree(handle)
            handle = LlamaNative.nativeLoad(modelPath, config.contextLength, config.threads, config.gpuLayers)
            check(handle != 0L) { "Could not load model at $modelPath" }
        }
    }

    override fun generate(prompt: String, params: GenerationParams): Flow<String> = callbackFlow {
        val stop = AtomicBoolean(false)
        val job = launch(Dispatchers.IO) {
            lock.withLock {
                check(handle != 0L) { "Model not loaded" }
                val stats = LlamaNative.nativeGenerate(
                    handle, prompt, params.maxTokens, params.temperature, params.topP, params.topK,
                    params.repeatPenalty, params.seed, params.grammar,
                ) { piece ->
                    if (stop.get() || !isActive) return@nativeGenerate false
                    trySend(piece)
                    true
                }
                if (stats != null) lastStats = GenerationStats(stats[0].toInt(), stats[1].toInt(), stats[2], stats[3])
            }
        }
        job.invokeOnCompletion { cause -> if (cause == null) channel.close() else close(cause) }
        awaitClose { stop.set(true) }
    }.flowOn(Dispatchers.IO)

    override fun close() {
        if (handle != 0L) {
            LlamaNative.nativeFree(handle)
            handle = 0
        }
    }
}
