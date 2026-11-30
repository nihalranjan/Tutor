package app.tutor.android

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import app.tutor.app.TutorApp
import app.tutor.app.data.AndroidContext
import app.tutor.app.data.AndroidMicPermission
import app.tutor.app.data.AndroidModelPicker
import app.tutor.app.data.ApiClient
import app.tutor.app.data.AppState
import app.tutor.app.data.Platform
import app.tutor.core.model.ModelDownloader

class MainActivity : ComponentActivity() {
    private val state by lazy {
        val http = Platform.httpClient()
        AppState(ApiClient(http, Platform.defaultApiBaseUrl()), ModelDownloader(http, Platform.modelsDir()))
    }

    private val openModel = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        AndroidModelPicker.onResult(uri)
    }

    private val micPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        AndroidMicPermission.onResult(granted)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        AndroidContext.app = applicationContext
        // GGUF has no registered MIME type, so allow any file and check the name after picking.
        AndroidModelPicker.launch = { openModel.launch(arrayOf("*/*")) }
        AndroidMicPermission.launch = { micPermission.launch(android.Manifest.permission.RECORD_AUDIO) }
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { TutorApp(state) }
    }
}
