package app.tutor.core

import app.tutor.core.learning.AdaptiveQuiz
import app.tutor.core.learning.ConceptMastery
import app.tutor.core.learning.Level
import app.tutor.core.learning.Mastery
import app.tutor.core.learning.PriorityPlanner
import app.tutor.core.learning.Question
import app.tutor.core.learning.QuestionType
import app.tutor.core.learning.Skill
import app.tutor.core.learning.SkillScores
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class LearningTest {
    @Test
    fun correctAnswersRaiseMasteryAndWrongOnesLowerIt() {
        var m = Mastery.initial("c1")
        repeat(6) { m = Mastery.update(m, correct = true, nowEpochMs = 0) }
        assertTrue(m.probability > 0.9, "six right answers should reach mastery, got ${m.probability}")
        assertEquals(Level.ADVANCED, m.level)
        val after = Mastery.update(m, correct = false, nowEpochMs = 0)
        assertTrue(after.probability < m.probability)
        assertEquals(7, after.attempts)
        assertEquals(6, after.correct)
    }

    @Test
    fun hintedAnswerCountsLessThanUnaided() {
        val start = Mastery.initial("c1")
        val plain = Mastery.update(start, true, 0)
        val hinted = Mastery.update(start, true, 0, hintsUsed = 2)
        assertTrue(hinted.probability < plain.probability)
        assertTrue(hinted.probability > start.probability)
    }

    @Test
    fun levelBands() {
        assertEquals(Level.BEGINNER, Level.fromMastery(0.1))
        assertEquals(Level.STANDARD, Level.fromMastery(0.5))
        assertEquals(Level.MODERATE, Level.fromMastery(0.7))
        assertEquals(Level.ADVANCED, Level.fromMastery(0.85))
    }

    @Test
    fun adaptiveQuizPicksDifficultyNearAbility() {
        val pool = (1..5).map { d -> Question("q$d", "c1", QuestionType.MCQ, "?", listOf("a", "b"), "0", d) }
        val weak = mapOf("c1" to ConceptMastery("c1", 0.1))
        val strong = mapOf("c1" to ConceptMastery("c1", 0.9))
        assertEquals(1, AdaptiveQuiz.next(pool, weak, emptySet())!!.difficulty)
        assertEquals(5, AdaptiveQuiz.next(pool, strong, emptySet())!!.difficulty)
        assertEquals(2, AdaptiveQuiz.next(pool, weak, setOf("q1"))!!.difficulty)
    }

    @Test
    fun numericAnswersAllowTolerance() {
        val q = Question("q", "c", QuestionType.NUMERIC, "?", answer = "3.14", difficulty = 2)
        assertEquals(true, AdaptiveQuiz.check(q, "3.14"))
        assertEquals(true, AdaptiveQuiz.check(q, " 3.15 "))
        assertEquals(false, AdaptiveQuiz.check(q, "3.5"))
        assertEquals(false, AdaptiveQuiz.check(q, "pi"))
    }

    @Test
    fun skillScoresMoveTowardEvidence() {
        val s1 = SkillScores.update(emptyMap(), listOf(Skill.NUMERACY), correct = true, difficulty = 5)
        assertTrue(s1.getValue(Skill.NUMERACY) > 50)
        val s2 = SkillScores.update(emptyMap(), listOf(Skill.CRITICAL_THINKING), correct = false, difficulty = 1)
        assertTrue(s2.getValue(Skill.CRITICAL_THINKING) < 50)
    }

    @Test
    fun plannerPutsWeakHighWeightConceptsFirst() {
        val ranked = PriorityPlanner.rank(
            listOf(
                PriorityPlanner.Candidate("strong", 0.9, 0.2, 1.0),
                PriorityPlanner.Candidate("weak-heavy", 0.2, 0.3, 1.0),
                PriorityPlanner.Candidate("weak-light", 0.2, 0.05, 1.0),
            ),
            daysToExam = 20,
        )
        assertEquals(listOf("weak-heavy", "weak-light", "strong"), ranked.map { it.conceptId })
        assertEquals("Weak area", ranked.first().reason)
    }
}
