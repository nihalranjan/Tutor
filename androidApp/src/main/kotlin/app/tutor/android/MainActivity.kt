package app.tutor.android

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import app.tutor.app.TutorApp
import app.tutor.app.data.AndroidContext
import app.tutor.app.data.ApiClient
import app.tutor.app.data.AppState
import app.tutor.app.data.Platform
import app.tutor.core.model.ModelDownloader

class MainActivity : ComponentActivity() {
    private val state by lazy {
        val http = Platform.httpClient()
        AppState(ApiClient(http, Platform.defaultApiBaseUrl()), ModelDownloader(http, Platform.modelsDir()))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        AndroidContext.app = applicationContext
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { TutorApp(state) }
    }
}
