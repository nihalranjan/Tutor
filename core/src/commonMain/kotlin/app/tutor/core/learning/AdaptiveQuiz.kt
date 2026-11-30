package app.tutor.core.learning

import kotlinx.serialization.Serializable
import kotlin.math.abs

@Serializable
enum class QuestionType { MCQ, NUMERIC, SHORT_ANSWER }

/** A question as stored in the backend question bank. The model never invents these. */
@Serializable
data class Question(
    val id: String,
    val conceptId: String,
    val type: QuestionType,
    val prompt: String,
    val options: List<String> = emptyList(),
    /** MCQ: index of the right option. NUMERIC: the value. SHORT_ANSWER: model answer for grading. */
    val answer: String,
    /** 1 (easy) to 5 (hard). */
    val difficulty: Int,
    val skills: List<Skill> = emptyList(),
    val hint: String? = null,
    val solutionSteps: List<String> = emptyList(),
    val tolerance: Double = 0.01,
)

/**
 * Chooses the next question so the student succeeds about 70% of the time: hard enough to
 * learn from, easy enough to keep going.
 */
object AdaptiveQuiz {
    const val TARGET_SUCCESS = 0.70

    /** Maps mastery (0..1) to the difficulty (1..5) the student should get right ~70% of the time. */
    fun targetDifficulty(mastery: Double): Double = 1.0 + 4.0 * mastery.coerceIn(0.0, 1.0)

    fun next(
        pool: List<Question>,
        mastery: Map<String, ConceptMastery>,
        alreadyAsked: Set<String>,
        focusConcepts: List<String> = emptyList(),
    ): Question? {
        val fresh = pool.filter { it.id !in alreadyAsked }
        if (fresh.isEmpty()) return null
        return fresh.minByOrNull { q ->
            val m = mastery[q.conceptId]?.probability ?: BktParams().pInit
            val distance = abs(q.difficulty - targetDifficulty(m))
            val focusBonus = if (q.conceptId in focusConcepts) -0.75 else 0.0
            // Prefer the weakest concepts slightly, so practice goes where it helps most.
            distance + focusBonus + m * 0.5
        }
    }

    /** Checks MCQ and numeric answers exactly. Short answers return null: the model grades them against [Question.answer]. */
    fun check(question: Question, response: String): Boolean? = when (question.type) {
        QuestionType.MCQ -> response.trim() == question.answer.trim()
        QuestionType.NUMERIC -> {
            val expected = question.answer.toDoubleOrNull()
            val given = response.trim().replace(",", "").toDoubleOrNull()
            if (expected == null || given == null) false
            else abs(expected - given) <= question.tolerance * maxOf(1.0, abs(expected))
        }
        QuestionType.SHORT_ANSWER -> null
    }
}
