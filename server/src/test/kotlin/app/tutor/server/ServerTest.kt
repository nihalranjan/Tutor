package app.tutor.server

import app.tutor.core.api.AttemptRequest
import app.tutor.core.api.AttemptResult
import app.tutor.core.api.Passage
import app.tutor.core.api.StudentProgress
import app.tutor.core.learning.AdaptiveQuiz
import app.tutor.core.learning.QuestionType
import app.tutor.core.model.ModelManifest
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.server.testing.testApplication
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ServerTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun manifestServesFourTiers() = testApplication {
        application { tutorModule() }
        val m = json.decodeFromString(ModelManifest.serializer(), client.get("/v1/models/manifest").bodyAsText())
        assertEquals(4, m.models.size)
    }

    @Test
    fun searchFindsDiscriminantPassage() = testApplication {
        application { tutorModule() }
        val body = client.get("/v1/search?q=discriminant%20kya%20hai").bodyAsText()
        val hits = json.decodeFromString(ListSerializer(Passage.serializer()), body)
        assertEquals("qe-discriminant", hits.first().conceptId)
    }

    @Test
    fun attemptsUpdateProgress() = testApplication {
        application { tutorModule() }
        repeat(3) {
            val res = client.post("/v1/attempts") {
                contentType(ContentType.Application.Json)
                setBody(json.encodeToString(AttemptRequest.serializer(), AttemptRequest("s1", "q3", "3")))
            }
            assertEquals(HttpStatusCode.OK, res.status)
            assertTrue(json.decodeFromString(AttemptResult.serializer(), res.bodyAsText()).correct)
        }
        client.post("/v1/attempts") {
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(AttemptRequest.serializer(), AttemptRequest("s1", "q7", "8")))
        }
        val p = json.decodeFromString(StudentProgress.serializer(), client.get("/v1/students/s1/progress?daysToExam=30").bodyAsText())
        assertTrue("Solving by factorisation" in p.strengths)
        assertTrue("Discriminant and nature of roots" in p.weaknesses)
        val order = p.plan.map { it.conceptId }
        assertTrue(order.indexOf("qe-discriminant") < order.indexOf("qe-factorisation"))
        assertEquals("qe-factorisation", order.last())
    }

    /** Guards the seed content: every MCQ and numeric answer must pass its own checker. */
    @Test
    fun seedAnswersAreSelfConsistent() {
        for (q in SampleCatalog.questions) {
            when (q.type) {
                QuestionType.MCQ -> assertTrue(q.answer.toInt() in q.options.indices, q.id)
                QuestionType.NUMERIC -> assertEquals(true, AdaptiveQuiz.check(q, q.answer), q.id)
                QuestionType.SHORT_ANSWER -> assertTrue(q.answer.isNotBlank())
            }
            assertTrue(q.conceptId in SampleCatalog.chapter.concepts.map { it.id }, q.id)
        }
    }
}
