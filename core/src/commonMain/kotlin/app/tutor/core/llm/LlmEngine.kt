package app.tutor.core.llm

import kotlinx.coroutines.flow.Flow

data class EngineConfig(
    val contextLength: Int = 4096,
    val threads: Int = 4,
    /** Layers to offload to the GPU; 0 = CPU only. */
    val gpuLayers: Int = 0,
)

data class GenerationParams(
    val maxTokens: Int = 512,
    val temperature: Float = 0.6f,
    val topP: Float = 0.9f,
    val topK: Int = 40,
    val repeatPenalty: Float = 1.1f,
    /** Optional GBNF grammar: constrains output, e.g. to whiteboard JSON. */
    val grammar: String? = null,
    val seed: Int = 42,
)

data class GenerationStats(val promptTokens: Int, val generatedTokens: Int, val promptMs: Long, val generationMs: Long) {
    val generationTokensPerSec: Double get() = if (generationMs == 0L) 0.0 else generatedTokens * 1000.0 / generationMs
    val promptTokensPerSec: Double get() = if (promptMs == 0L) 0.0 else promptTokens * 1000.0 / promptMs
}

/** A local LLM. The production implementation is llama.cpp over JNI; tests use a fake. */
interface LlmEngine : AutoCloseable {
    val isLoaded: Boolean

    suspend fun load(modelPath: String, config: EngineConfig)

    /** Streams text pieces as they are generated. Cancelling the collector stops generation. */
    fun generate(prompt: String, params: GenerationParams = GenerationParams()): Flow<String>

    /** Stats of the last finished generation, for the benchmark and the tier picker. */
    val lastStats: GenerationStats?
}
