package app.tutor.core.learning

import kotlinx.serialization.Serializable
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min

/**
 * Bayesian knowledge tracing: the probability that a student has mastered a concept,
 * updated after every answer. Deterministic, cheap, explainable to parents and teachers.
 */
@Serializable
data class BktParams(
    val pInit: Double = 0.25,
    /** Chance of learning the concept from one practice opportunity. */
    val pTransit: Double = 0.12,
    /** Chance of a wrong answer despite mastery. */
    val pSlip: Double = 0.10,
    /** Chance of a right answer without mastery (higher for multiple choice). */
    val pGuess: Double = 0.20,
)

@Serializable
data class ConceptMastery(
    val conceptId: String,
    val probability: Double,
    val attempts: Int = 0,
    val correct: Int = 0,
    val lastSeenEpochMs: Long = 0,
) {
    val level: Level get() = Level.fromMastery(probability)
}

object Mastery {
    fun initial(conceptId: String, params: BktParams = BktParams()) = ConceptMastery(conceptId, params.pInit)

    /**
     * @param hintsUsed each hint counts the answer as partly guided, so it moves mastery less.
     */
    fun update(
        state: ConceptMastery,
        correct: Boolean,
        nowEpochMs: Long,
        params: BktParams = BktParams(),
        hintsUsed: Int = 0,
    ): ConceptMastery {
        val p = state.probability
        val posterior = if (correct) {
            val num = p * (1 - params.pSlip)
            num / (num + (1 - p) * params.pGuess)
        } else {
            val num = p * params.pSlip
            num / (num + (1 - p) * (1 - params.pGuess))
        }
        val learned = posterior + (1 - posterior) * params.pTransit
        // A hinted correct answer is worth less: blend toward the prior.
        val weight = if (correct && hintsUsed > 0) 1.0 / (1 + hintsUsed) else 1.0
        val next = clamp(p + (learned - p) * weight)
        return state.copy(
            probability = next,
            attempts = state.attempts + 1,
            correct = state.correct + if (correct) 1 else 0,
            lastSeenEpochMs = nowEpochMs,
        )
    }

    /** Topic level = band of the average mastery of its concepts. */
    fun topicLevel(concepts: Collection<ConceptMastery>): Level =
        if (concepts.isEmpty()) Level.BEGINNER else Level.fromMastery(concepts.map { it.probability }.average())

    private fun clamp(x: Double) = min(0.995, max(0.005, x))
}

/** Running score (0-100) per thinking skill, an exponential moving average of tagged answers. */
object SkillScores {
    private const val ALPHA = 0.15

    fun update(
        scores: Map<Skill, Double>,
        skillTags: Collection<Skill>,
        correct: Boolean,
        difficulty: Int,
    ): Map<Skill, Double> {
        // Harder questions answered right count for more; easy ones answered wrong cost more.
        val evidence = when {
            correct -> 60.0 + difficulty * 8.0
            else -> 40.0 - (6 - difficulty) * 6.0
        }.coerceIn(0.0, 100.0)
        return scores.toMutableMap().apply {
            for (s in skillTags) {
                val old = this[s] ?: 50.0
                this[s] = old + ALPHA * (evidence - old)
            }
        }
    }
}

/** Ranks what a student should study next. */
object PriorityPlanner {
    data class Candidate(
        val conceptId: String,
        val mastery: Double,
        /** Share of marks this concept carries in the target exam, 0..1. */
        val examWeight: Double,
        val daysSinceSeen: Double,
    )

    data class Priority(val conceptId: String, val score: Double, val reason: String)

    fun rank(candidates: List<Candidate>, daysToExam: Int?): List<Priority> {
        val urgency = if (daysToExam == null) 1.0 else 1.0 + 2.0 * exp(-daysToExam / 30.0)
        return candidates.map { c ->
            val weakness = 1 - c.mastery
            // Forgetting: mastered concepts drift back into the plan when not reviewed.
            val forgetting = 1 - exp(-c.daysSinceSeen / 21.0)
            val score = (weakness * 0.7 + forgetting * c.mastery * 0.3) * (0.5 + c.examWeight) * urgency
            val reason = when {
                weakness > 0.6 -> "Weak area"
                forgetting > 0.5 && c.mastery > 0.6 -> "Due for revision"
                else -> "Strengthen"
            }
            Priority(c.conceptId, score, reason)
        }.sortedByDescending { it.score }
    }
}
