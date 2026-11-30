package app.tutor.app

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.tutor.app.data.AppState
import app.tutor.app.data.Screen
import app.tutor.app.theme.TutorTheme
import app.tutor.app.ui.HomeScreen
import app.tutor.app.ui.QuizScreen
import app.tutor.app.ui.SetupScreen
import app.tutor.app.ui.TutorScreen
import app.tutor.app.ui.VoiceDock

private data class Dest(val screen: Screen, val label: String, val icon: ImageVector)

private val destinations = listOf(
    Dest(Screen.Home, "Home", Icons.Filled.Home),
    Dest(Screen.Tutor, "Tutor", Icons.Filled.AutoAwesome),
    Dest(Screen.Quiz, "Practice", Icons.Filled.Quiz),
    Dest(Screen.Setup, "AI model", Icons.Filled.Settings),
)

@Composable
fun TutorApp(state: AppState, dark: Boolean? = null) {
    LaunchedEffect(Unit) { state.start() }
    val content: @Composable () -> Unit = {
        val snackbar = remember { SnackbarHostState() }
        LaunchedEffect(state.banner) {
            state.banner?.let {
                snackbar.showSnackbar(it)
                state.banner = null
            }
        }
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val wide = maxWidth > 720.dp
            fun go(s: Screen) {
                if (s == Screen.Quiz && state.currentQuestion == null) state.startQuiz() else state.screen = s
            }
            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                snackbarHost = { SnackbarHost(snackbar) },
                bottomBar = {
                    if (!wide) NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                        destinations.forEach { d ->
                            NavigationBarItem(
                                selected = state.screen == d.screen, onClick = { go(d.screen) },
                                icon = { Icon(d.icon, null) }, label = { Text(d.label) },
                                colors = androidx.compose.material3.NavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                ),
                            )
                        }
                    }
                },
            ) { pad ->
                Row(Modifier.fillMaxSize().padding(pad)) {
                    if (wide) {
                        NavigationRail(containerColor = MaterialTheme.colorScheme.surface) {
                            Spacer(Modifier.height(12.dp))
                            Text("Tutor", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.height(20.dp))
                            destinations.forEach { d ->
                                NavigationRailItem(
                                    selected = state.screen == d.screen, onClick = { go(d.screen) },
                                    icon = { Icon(d.icon, null) }, label = { Text(d.label) },
                                    colors = androidx.compose.material3.NavigationRailItemDefaults.colors(
                                        selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                        selectedTextColor = MaterialTheme.colorScheme.primary,
                                        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    ),
                                )
                            }
                        }
                    }
                    Box(Modifier.weight(1f).fillMaxSize()) {
                        AnimatedContent(
                            targetState = state.screen,
                            transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(120)) },
                            label = "screen",
                        ) { s ->
                            when (s) {
                                Screen.Setup -> SetupScreen(state)
                                Screen.Home -> HomeScreen(state)
                                Screen.Tutor -> TutorScreen(state)
                                Screen.Quiz -> QuizScreen(state)
                            }
                        }
                        VoiceDock(
                            state,
                            Modifier.align(androidx.compose.ui.Alignment.BottomCenter)
                                .padding(start = 16.dp, end = 16.dp, bottom = if (state.screen == Screen.Tutor) 96.dp else 20.dp),
                        )
                    }
                }
            }
        }
    }
    val font = remember { app.tutor.app.data.Platform.uiFontFamily() }
    if (dark == null) TutorTheme(fontFamily = font) { Surface { content() } } else TutorTheme(dark, font) { Surface { content() } }
}
