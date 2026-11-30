package app.tutor.server

import app.tutor.core.api.AttemptRequest
import app.tutor.core.api.AttemptResult
import app.tutor.core.api.PriorityItem
import app.tutor.core.api.StudentProgress
import app.tutor.core.learning.AdaptiveQuiz
import app.tutor.core.learning.ConceptMastery
import app.tutor.core.learning.Mastery
import app.tutor.core.learning.PriorityPlanner
import app.tutor.core.learning.Skill
import app.tutor.core.learning.SkillScores
import java.util.concurrent.ConcurrentHashMap

/**
 * In-memory student progress for Phase 0. Phase 1 replaces this with Postgres tables
 * (mastery, skill_score, quiz_attempt) behind the same functions.
 */
class ProgressStore(private val clock: () -> Long = System::currentTimeMillis) {
    private data class StudentState(
        val mastery: MutableMap<String, ConceptMastery> = mutableMapOf(),
        var skills: Map<Skill, Double> = emptyMap(),
    )

    private val students = ConcurrentHashMap<String, StudentState>()

    fun record(req: AttemptRequest): AttemptResult? {
        val q = SampleCatalog.questions.firstOrNull { it.id == req.questionId } ?: return null
        val correct = AdaptiveQuiz.check(q, req.response) ?: (req.modelGradedCorrect ?: false)
        val state = students.getOrPut(req.studentId) { StudentState() }
        synchronized(state) {
            val before = state.mastery[q.conceptId] ?: Mastery.initial(q.conceptId)
            val after = Mastery.update(before, correct, clock(), hintsUsed = req.hintsUsed)
            state.mastery[q.conceptId] = after
            state.skills = SkillScores.update(state.skills, q.skills, correct, q.difficulty)
            return AttemptResult(correct, after, Mastery.topicLevel(allConcepts(state)), state.skills, q.solutionSteps)
        }
    }

    fun progress(studentId: String, daysToExam: Int? = null): StudentProgress {
        val state = students.getOrPut(studentId) { StudentState() }
        synchronized(state) {
            val all = allConcepts(state)
            val now = clock()
            val plan = PriorityPlanner.rank(
                all.map { m ->
                    val weight = SampleCatalog.chapter.concepts.first { it.id == m.conceptId }.examWeight
                    val days = if (m.lastSeenEpochMs == 0L) 30.0 else (now - m.lastSeenEpochMs) / 86_400_000.0
                    PriorityPlanner.Candidate(m.conceptId, m.probability, weight, days)
                },
                daysToExam,
            ).map {
                val untouched = all.first { m -> m.conceptId == it.conceptId }.attempts == 0
                PriorityItem(it.conceptId, SampleCatalog.conceptName(it.conceptId), it.score, if (untouched) "Not started" else it.reason)
            }
            val seen = all.filter { it.attempts > 0 }
            return StudentProgress(
                studentId = studentId,
                chapterId = SampleCatalog.CHAPTER_ID,
                level = Mastery.topicLevel(all),
                mastery = all,
                skills = state.skills,
                strengths = seen.filter { it.probability >= 0.7 }.map { SampleCatalog.conceptName(it.conceptId) },
                weaknesses = seen.filter { it.probability < 0.4 }.map { SampleCatalog.conceptName(it.conceptId) },
                plan = plan,
            )
        }
    }

    private fun allConcepts(state: StudentState) =
        SampleCatalog.chapter.concepts.map { state.mastery[it.id] ?: Mastery.initial(it.id) }
}
