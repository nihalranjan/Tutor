package app.tutor.app

import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import app.tutor.app.data.ApiClient
import app.tutor.app.data.AppState
import app.tutor.app.data.Platform
import app.tutor.core.model.ModelDownloader
import app.tutor.server.tutorModule
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import java.net.HttpURLConnection
import java.net.ServerSocket
import java.net.URI

fun main() {
    val apiUrl = resolveApi()
    application {
        val http = Platform.httpClient()
        val state = AppState(
            api = ApiClient(http, apiUrl),
            downloader = ModelDownloader(http, Platform.modelsDir()),
        )
        Window(
            onCloseRequest = ::exitApplication,
            title = "Tutor",
            state = rememberWindowState(width = 1280.dp, height = 820.dp),
        ) {
            TutorApp(state)
        }
    }
}

/**
 * Uses the configured Tutor server when one answers. Otherwise starts the built-in lessons server
 * (sample CBSE Class 10 content) so the desktop app works on its own, on port 8080 when free so a
 * phone on the same Wi-Fi can connect to this computer.
 */
private fun resolveApi(): String {
    val configured = Platform.defaultApiBaseUrl()
    val explicit = System.getProperty("tutor.api") != null || System.getenv("TUTOR_API") != null
    if (explicit || healthy(configured)) return configured
    val port = if (portFree(8080)) 8080 else ServerSocket(0).use { it.localPort }
    return runCatching {
        embeddedServer(Netty, port = port, host = "0.0.0.0") { tutorModule() }.start(wait = false)
        "http://localhost:$port"
    }.getOrElse { configured }
}

private fun healthy(base: String): Boolean = runCatching {
    val c = URI("$base/health").toURL().openConnection() as HttpURLConnection
    c.connectTimeout = 700
    c.readTimeout = 700
    c.responseCode in 200..299
}.getOrDefault(false)

private fun portFree(port: Int): Boolean = runCatching { ServerSocket(port).close(); true }.getOrDefault(false)
