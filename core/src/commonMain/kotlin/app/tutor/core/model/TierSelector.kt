package app.tutor.core.model

import kotlin.math.roundToInt

/** What the app knows about the device before it picks a model. */
data class DeviceProfile(
    val totalRamMb: Int,
    val availableRamMb: Int,
    val cpuCores: Int,
    val freeStorageMb: Long,
    val isMobile: Boolean,
    val hasGpuAcceleration: Boolean = false,
)

/** Result of the on-device speed check run on first launch. */
data class BenchmarkResult(val promptTokensPerSec: Double, val generationTokensPerSec: Double)

data class TierRecommendation(
    val tier: ModelTier,
    val spec: ModelSpec,
    val reason: String,
    /** Tiers this device can run, cheapest first, so the student can change their mind. */
    val allowed: List<ModelTier>,
)

object TierSelector {
    /** Answers slower than this feel broken to a student reading along. */
    const val MIN_GENERATION_TOKENS_PER_SEC = 6.0

    /** Keep this much RAM free for the OS and the UI while the model runs. */
    private const val MOBILE_HEADROOM_MB = 1_600
    private const val DESKTOP_HEADROOM_MB = 2_500

    /** Never fill storage completely: keep 1 GB free after the download. */
    private const val STORAGE_RESERVE_MB = 1_024

    fun recommend(
        device: DeviceProfile,
        manifest: ModelManifest,
        benchmark: BenchmarkResult? = null,
    ): TierRecommendation? {
        val headroom = if (device.isMobile) MOBILE_HEADROOM_MB else DESKTOP_HEADROOM_MB
        val usableRam = device.totalRamMb - headroom

        val fits = ModelTier.entries.mapNotNull { tier ->
            manifest.forTier(tier)?.takeIf { spec ->
                spec.ramNeededMb <= usableRam &&
                    spec.sizeBytes / (1024 * 1024) + STORAGE_RESERVE_MB <= device.freeStorageMb
            }
        }
        if (fits.isEmpty()) return null

        var choice = fits.last()
        var reason = "Largest model that fits in ${device.totalRamMb / 1024} GB of RAM"

        // Mobile phones stay off the Pro tier even when RAM allows it: battery and heat over 3-4 hours.
        if (device.isMobile && choice.tier == ModelTier.PRO && fits.size > 1) {
            choice = fits[fits.size - 2]
            reason = "Pro tier is desktop-only to protect battery life"
        }

        // A slow benchmark on the chosen model steps down one tier.
        if (benchmark != null && benchmark.generationTokensPerSec < MIN_GENERATION_TOKENS_PER_SEC) {
            val idx = fits.indexOf(choice)
            if (idx > 0) {
                choice = fits[idx - 1]
                reason = "Measured ${(benchmark.generationTokensPerSec * 10).roundToInt() / 10.0} tokens/s; " +
                    "a smaller model will answer faster"
            }
        }
        return TierRecommendation(choice.tier, choice, reason, fits.map { it.tier })
    }
}
