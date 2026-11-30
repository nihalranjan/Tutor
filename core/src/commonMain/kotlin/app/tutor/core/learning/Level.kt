package app.tutor.core.learning

import kotlinx.serialization.Serializable

/** The four levels from the brief, set per subject and per topic from mastery. */
@Serializable
enum class Level(val label: String) {
    BEGINNER("Beginner"),
    STANDARD("Standard"),
    MODERATE("Moderate"),
    ADVANCED("Advanced");

    companion object {
        /** Bands of average mastery probability (0..1). */
        fun fromMastery(mastery: Double): Level = when {
            mastery < 0.40 -> BEGINNER
            mastery < 0.60 -> STANDARD
            mastery < 0.80 -> MODERATE
            else -> ADVANCED
        }
    }
}

/** Thinking skills tracked alongside subject mastery. Admins can extend the list on the server. */
@Serializable
enum class Skill(val label: String) {
    NUMERACY("Numeracy"),
    CRITICAL_THINKING("Critical thinking"),
    CREATIVE_THINKING("Creative thinking"),
    LOGICAL_REASONING("Logical reasoning"),
    MEMORY_RECALL("Memory and recall"),
}
