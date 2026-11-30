package app.tutor.core.api

import app.tutor.core.learning.ConceptMastery
import app.tutor.core.learning.Level
import app.tutor.core.learning.Question
import app.tutor.core.learning.Skill
import app.tutor.core.whiteboard.WhiteboardScene
import kotlinx.serialization.Serializable

/** Data shapes shared by the app and the backend, so both sides always agree. */

@Serializable
data class Concept(val id: String, val name: String, val examWeight: Double = 0.1)

@Serializable
data class Chapter(
    val id: String,
    val board: String,
    val grade: String,
    val subject: String,
    val number: Int,
    val title: String,
    val summary: String,
    val concepts: List<Concept>,
)

@Serializable
data class Passage(
    val id: String,
    val chapterId: String,
    val conceptId: String,
    val title: String,
    val text: String,
    /** Optional pre-authored diagram from the content team, shown before the AI draws its own. */
    val diagram: WhiteboardScene? = null,
)

@Serializable
data class QuestionsResponse(val chapterId: String, val questions: List<Question>)

@Serializable
data class AttemptRequest(
    val studentId: String,
    val questionId: String,
    val response: String,
    /** For short answers graded on-device by the model. Ignored for MCQ and numeric. */
    val modelGradedCorrect: Boolean? = null,
    val hintsUsed: Int = 0,
    val timeTakenMs: Long = 0,
)

@Serializable
data class AttemptResult(
    val correct: Boolean,
    val mastery: ConceptMastery,
    val topicLevel: Level,
    val skills: Map<Skill, Double>,
    val solutionSteps: List<String>,
)

@Serializable
data class PriorityItem(val conceptId: String, val conceptName: String, val score: Double, val reason: String)

@Serializable
data class StudentProgress(
    val studentId: String,
    val chapterId: String,
    val level: Level,
    val mastery: List<ConceptMastery>,
    val skills: Map<Skill, Double>,
    val strengths: List<String>,
    val weaknesses: List<String>,
    val plan: List<PriorityItem>,
)
