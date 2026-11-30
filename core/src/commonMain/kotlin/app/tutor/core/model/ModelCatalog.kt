package app.tutor.core.model

import kotlinx.serialization.Serializable

/** Device tiers from the architecture plan. Each tier maps to one downloadable model. */
@Serializable
enum class ModelTier(val label: String) {
    LITE("Lite"),
    STANDARD("Standard"),
    PLUS("Plus"),
    PRO("Pro"),
}

/** Prompt format the model was trained with. */
@Serializable
enum class ChatFormat { CHATML_QWEN3, GEMMA }

/**
 * One downloadable model file. Served by the backend in a [ModelManifest] so the model for a tier
 * can be changed (for example Qwen3 to Gemma 3 after the Hindi/Hinglish evaluation) without an app update.
 */
@Serializable
data class ModelSpec(
    val id: String,
    val displayName: String,
    val tier: ModelTier,
    val url: String,
    val sha256: String,
    val sizeBytes: Long,
    /** RAM the model needs while running, including the context cache. */
    val ramNeededMb: Int,
    val contextLength: Int = 4096,
    val chatFormat: ChatFormat = ChatFormat.CHATML_QWEN3,
    val languages: List<String> = listOf("en", "hi", "hinglish"),
    /** Where the file was taken from before it was re-hosted on our CDN (provenance). */
    val sourceUrl: String? = null,
    /** False until the file is uploaded to the CDN and its sha256/size are filled in. */
    val available: Boolean = true,
)

@Serializable
data class ModelManifest(
    val version: Int,
    val models: List<ModelSpec>,
) {
    fun forTier(tier: ModelTier): ModelSpec? = models.firstOrNull { it.tier == tier && it.available }
}
