package app.tutor.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.tutor.app.data.AppState
import app.tutor.app.data.Screen
import app.tutor.app.theme.LocalTutorColors
import app.tutor.app.theme.Motion
import app.tutor.core.learning.Skill

/** Staggered entrance: each block rises in once, 60 ms after the one before. */
@Composable
private fun Enter(index: Int, content: @Composable () -> Unit) {
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    AnimatedVisibility(
        visible = shown,
        enter = fadeIn(tween(Motion.ENTER_MS, delayMillis = index * Motion.STAGGER_MS)) +
            slideInVertically(tween(Motion.ENTER_MS, delayMillis = index * Motion.STAGGER_MS)) { it / 6 },
    ) { content() }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(state: AppState) {
    val p = state.progress
    val chapter = state.chapter
    val t = LocalTutorColors.current
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth > 820.dp
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = if (wide) 40.dp else 20.dp, vertical = 28.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Enter(0) {
                androidx.compose.foundation.layout.Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Namaste, Asha", style = MaterialTheme.typography.displaySmall)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            if (p == null) "Loading your progress…" else "${chapter?.subject ?: ""} · ${chapter?.grade ?: ""} · ${chapter?.board ?: ""}",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (state.voice.modelReady) HandsFreeToggle(state)
                }
            }

            val hero: @Composable () -> Unit = {
                SectionCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val avg = p?.mastery?.map { it.probability }?.average()?.toFloat() ?: 0f
                        MasteryRing(avg, label = "mastery")
                        Spacer(Modifier.width(20.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Chapter ${chapter?.number ?: ""}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(chapter?.title ?: "—", style = MaterialTheme.typography.headlineSmall)
                            Spacer(Modifier.height(8.dp))
                            LevelChip(state.level)
                        }
                    }
                    Spacer(Modifier.height(20.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        PressButton("Ask your tutor", { state.screen = Screen.Tutor }, icon = Icons.Filled.AutoAwesome)
                        PressButton("Practice quiz", { state.startQuiz() }, icon = Icons.Filled.Quiz, accent = true)
                    }
                    if (!state.modelReady) {
                        Spacer(Modifier.height(12.dp))
                        Text(
                            "The AI tutor isn't set up yet. Quizzes work now; set up the tutor to ask questions.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            val plan: @Composable () -> Unit = {
                SectionCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Bolt, null, tint = t.accent)
                        Spacer(Modifier.width(8.dp))
                        Text("Today's focus", style = MaterialTheme.typography.titleLarge)
                    }
                    Spacer(Modifier.height(4.dp))
                    Text("Ranked by how weak each area is and how many marks it carries.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(12.dp))
                    p?.plan?.take(4)?.forEachIndexed { i, item ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("${i + 1}", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary, modifier = Modifier.width(28.dp))
                            Text(item.conceptName, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                            Pill(item.reason, when (item.reason) { "Weak area" -> t.bad; "Not started" -> t.muted; else -> MaterialTheme.colorScheme.primary })
                        }
                    }
                }
            }

            val skills: @Composable () -> Unit = {
                SectionCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.AutoMirrored.Filled.TrendingUp, null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text("Thinking skills", style = MaterialTheme.typography.titleLarge)
                    }
                    Spacer(Modifier.height(16.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Skill.entries.forEach { s ->
                            SkillBar(s.label, ((p?.skills?.get(s) ?: 50.0) / 100.0).toFloat())
                        }
                    }
                }
            }

            val strengths: @Composable () -> Unit = {
                SectionCard {
                    Text("Strengths and weak spots", style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.height(12.dp))
                    val strong = p?.strengths.orEmpty()
                    val weak = p?.weaknesses.orEmpty()
                    if (strong.isEmpty() && weak.isEmpty()) {
                        Text("Answer a few quiz questions and your strengths and weak spots will show here.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        strong.forEach { Pill("Strong: $it", t.good) }
                        weak.forEach { Pill("Needs work: $it", t.bad) }
                    }
                }
            }

            if (wide) {
                Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                    Column(Modifier.weight(1.2f), verticalArrangement = Arrangement.spacedBy(20.dp)) {
                        Enter(1) { hero() }
                        Enter(3) { strengths() }
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(20.dp)) {
                        Enter(2) { plan() }
                        Enter(4) { skills() }
                    }
                }
            } else {
                Enter(1) { hero() }
                Enter(2) { plan() }
                Enter(3) { strengths() }
                Enter(4) { skills() }
            }
            Box(Modifier.height(24.dp).widthIn(1.dp))
        }
    }
}
