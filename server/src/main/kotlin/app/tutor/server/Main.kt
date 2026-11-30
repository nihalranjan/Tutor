package app.tutor.server

import app.tutor.core.api.AttemptRequest
import app.tutor.core.api.Passage
import app.tutor.core.api.QuestionsResponse
import app.tutor.core.model.ModelManifest
import io.ktor.http.HttpStatusCode
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.route
import io.ktor.server.routing.routing
import kotlinx.serialization.json.Json

private val json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
}

fun main() {
    val port = System.getenv("PORT")?.toIntOrNull() ?: 8080
    // Print the addresses a phone on the same Wi‑Fi can use in the app's "Content server" field.
    runCatching {
        java.net.NetworkInterface.getNetworkInterfaces().toList()
            .filter { it.isUp && !it.isLoopback }
            .flatMap { it.inetAddresses.toList() }
            .filterIsInstance<java.net.Inet4Address>()
            .forEach { println("Tutor server: http://${it.hostAddress}:$port") }
    }
    embeddedServer(Netty, port = port, host = "0.0.0.0", module = Application::tutorModule).start(wait = true)
}

fun Application.tutorModule(store: ProgressStore = ProgressStore()) {
    install(ContentNegotiation) { json(json) }

    val manifest: ModelManifest = json.decodeFromString(
        ModelManifest.serializer(),
        Application::class.java.classLoader.getResource("model-manifest.json")!!.readText(),
    )

    routing {
        get("/health") { call.respond(mapOf("status" to "ok")) }

        route("/v1") {
            get("/models/manifest") { call.respond(manifest) }

            get("/chapters") { call.respond(listOf(SampleCatalog.chapter)) }

            get("/chapters/{id}") {
                if (call.parameters["id"] == SampleCatalog.CHAPTER_ID) call.respond(SampleCatalog.chapter)
                else call.respond(HttpStatusCode.NotFound)
            }

            get("/chapters/{id}/questions") {
                if (call.parameters["id"] != SampleCatalog.CHAPTER_ID) return@get call.respond(HttpStatusCode.NotFound)
                call.respond(QuestionsResponse(SampleCatalog.CHAPTER_ID, SampleCatalog.questions))
            }

            // Passages that ground the tutor's answer. Keyword overlap for now; pgvector in Phase 1.
            get("/search") {
                val q = call.request.queryParameters["q"].orEmpty()
                val limit = call.request.queryParameters["limit"]?.toIntOrNull()?.coerceIn(1, 10) ?: 3
                call.respond(searchPassages(q, limit))
            }

            post("/attempts") {
                val req = call.receive<AttemptRequest>()
                val result = store.record(req) ?: return@post call.respond(HttpStatusCode.NotFound)
                call.respond(result)
            }

            get("/students/{id}/progress") {
                val days = call.request.queryParameters["daysToExam"]?.toIntOrNull()
                call.respond(store.progress(call.parameters["id"]!!, days))
            }
        }
    }
}

private val stopWords = setOf("the", "a", "an", "is", "of", "to", "and", "what", "how", "kya", "hai", "ka", "ki", "ke", "in", "for", "me", "mein")

fun searchPassages(query: String, limit: Int): List<Passage> {
    val terms = query.lowercase().split(Regex("[^a-z0-9^]+")).filter { it.length > 1 && it !in stopWords }.toSet()
    if (terms.isEmpty()) return SampleCatalog.passages.take(limit)
    return SampleCatalog.passages
        .map { p -> p to terms.count { t -> t in (p.title + " " + p.text).lowercase() } }
        .filter { it.second > 0 }
        .sortedByDescending { it.second }
        .take(limit)
        .map { it.first }
}
