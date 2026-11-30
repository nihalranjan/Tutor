package app.tutor.core

import app.tutor.core.llm.LlamaNative
import app.tutor.core.model.DownloadState
import app.tutor.core.model.ModelDownloader
import app.tutor.core.model.ModelSpec
import app.tutor.core.model.ModelTier
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.flow.last
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import java.nio.file.Files
import java.security.MessageDigest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class ModelDownloaderTest {
    private val payload = ByteArray(3 * 1024 * 1024) { (it % 251).toByte() }
    private val sha = MessageDigest.getInstance("SHA-256").digest(payload).joinToString("") { "%02x".format(it) }
    private val spec = ModelSpec("tiny", "Tiny", ModelTier.LITE, "https://cdn.example/tiny.gguf", sha, payload.size.toLong(), 100)

    private fun server(supportRange: Boolean, requests: MutableList<String?> = mutableListOf()) = HttpClient(MockEngine { req ->
        val range = req.headers[HttpHeaders.Range]
        requests += range
        if (range != null && supportRange) {
            val from = range.removePrefix("bytes=").removeSuffix("-").toInt()
            respond(payload.copyOfRange(from, payload.size), HttpStatusCode.PartialContent)
        } else {
            respond(payload, HttpStatusCode.OK, headersOf(HttpHeaders.ContentLength, payload.size.toString()))
        }
    })

    @Test
    fun freshDownloadVerifiesAndInstalls() = runBlocking {
        val dir = Files.createTempDirectory("models").toFile()
        val d = ModelDownloader(server(true), dir)
        val states = d.download(spec).toList()
        assertIs<DownloadState.Done>(states.last())
        assertTrue(states.any { it is DownloadState.Verifying })
        assertTrue(d.isInstalled(spec))
    }

    @Test
    fun resumesFromPartialFileWithRange() = runBlocking {
        val dir = Files.createTempDirectory("models").toFile()
        dir.resolve("tiny.gguf.part").writeBytes(payload.copyOfRange(0, 1_000_000))
        val requests = mutableListOf<String?>()
        val d = ModelDownloader(server(true, requests), dir)
        assertIs<DownloadState.Done>(d.download(spec).last())
        assertEquals(listOf<String?>("bytes=1000000-"), requests)
        assertEquals(payload.size.toLong(), d.finalFile(spec).length())
    }

    @Test
    fun restartsWhenServerIgnoresRange() = runBlocking {
        val dir = Files.createTempDirectory("models").toFile()
        dir.resolve("tiny.gguf.part").writeBytes(payload.copyOfRange(0, 500_000))
        val d = ModelDownloader(server(false), dir)
        assertIs<DownloadState.Done>(d.download(spec).last())
        assertEquals(sha, ModelDownloader.sha256(d.finalFile(spec)))
    }

    @Test
    fun corruptFileIsRejectedAndDeleted() = runBlocking {
        val dir = Files.createTempDirectory("models").toFile()
        val bad = spec.copy(sha256 = "0".repeat(64))
        val d = ModelDownloader(server(true), dir)
        val last = d.download(bad).last()
        assertIs<DownloadState.Failed>(last)
        assertTrue(!dir.resolve("tiny.gguf.part").exists())
        assertTrue(!d.isInstalled(bad))
    }

    /** Runs only when the native library was built: -Dtutor.llama.lib=/path/libtutor_llama.so */
    @Test
    fun nativeLibraryLoadsWhenAvailable() {
        if (System.getProperty("tutor.llama.lib") == null) return
        LlamaNative.ensureLoaded()
        assertTrue(LlamaNative.nativeSystemInfo().isNotBlank())
        assertEquals(0L, LlamaNative.nativeLoad("/nonexistent.gguf", 512, 2, 0))
        // Speech recognition lives in the same library.
        assertEquals(0L, app.tutor.core.voice.WhisperNative.nativeLoad("/nonexistent.bin", 2))
    }
}
