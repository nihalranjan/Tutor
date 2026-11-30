package app.tutor.app.data

import app.tutor.core.api.AttemptRequest
import app.tutor.core.api.AttemptResult
import app.tutor.core.api.Chapter
import app.tutor.core.api.Passage
import app.tutor.core.api.QuestionsResponse
import app.tutor.core.api.StudentProgress
import app.tutor.core.model.ModelManifest
import app.tutor.core.tutor.ContentPassage
import app.tutor.core.tutor.ContentSource
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json

/** Online calls to the tutor backend: content, questions, progress. Small JSON, cheap. */
class ApiClient(base: HttpClient, @Volatile var baseUrl: String) : ContentSource {
    private val http = base.config {
        install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
    }

    suspend fun manifest(): ModelManifest = http.get("$baseUrl/v1/models/manifest").body()
    suspend fun chapters(): List<Chapter> = http.get("$baseUrl/v1/chapters").body()
    suspend fun questions(chapterId: String): QuestionsResponse = http.get("$baseUrl/v1/chapters/$chapterId/questions").body()
    suspend fun search(q: String, limit: Int): List<Passage> =
        http.get("$baseUrl/v1/search") { parameter("q", q); parameter("limit", limit) }.body()

    suspend fun submit(attempt: AttemptRequest): AttemptResult = http.post("$baseUrl/v1/attempts") {
        contentType(ContentType.Application.Json)
        setBody(attempt)
    }.body()

    suspend fun progress(studentId: String, daysToExam: Int? = null): StudentProgress =
        http.get("$baseUrl/v1/students/$studentId/progress") { daysToExam?.let { parameter("daysToExam", it) } }.body()

    override suspend fun passagesFor(subject: String, topic: String, question: String, limit: Int): List<ContentPassage> =
        search("$topic $question", limit).map { ContentPassage(it.title, it.text) }
}
