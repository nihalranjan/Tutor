package app.tutor.app

import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import app.tutor.app.data.ApiClient
import app.tutor.app.data.AppState
import app.tutor.app.data.Platform
import app.tutor.core.model.ModelDownloader

fun main() = application {
    val http = Platform.httpClient()
    val state = AppState(
        api = ApiClient(http, Platform.defaultApiBaseUrl()),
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
