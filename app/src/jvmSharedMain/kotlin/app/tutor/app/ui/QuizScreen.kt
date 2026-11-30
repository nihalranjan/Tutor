package app.tutor.app.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.tutor.app.data.AppState
import app.tutor.app.data.QuizFeedback
import app.tutor.app.data.Screen
import app.tutor.app.theme.LocalTutorColors
import app.tutor.app.theme.Motion
import app.tutor.core.learning.Question
import app.tutor.core.learning.QuestionType

@Composable
fun QuizScreen(state: AppState) {
    val q = state.currentQuestion
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier.widthIn(max = 760.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            QuizHeader(state)
            if (q == null) {
                Finished(state)
                return@Column
            }
            AnimatedContent(
                targetState = q,
                transitionSpec = {
                    (fadeIn(tween(280)) + slideInHorizontally(tween(280)) { it / 8 }) togetherWith
                        (fadeOut(tween(160)) + slideOutHorizontally(tween(160)) { -it / 8 })
                },
                label = "question",
            ) { question -> QuestionCard(state, question) }
        }
    }
}

@Composable
private fun QuizHeader(state: AppState) {
    val t = LocalTutorColors.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("Practice", style = MaterialTheme.typography.headlineSmall)
            Text(
                "Questions adapt to you: ${state.level.label.lowercase()} level right now",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (state.voice.modelReady) HandsFreeToggle(state)
        AnimatedVisibility(state.quizStreak >= 2, enter = fadeIn() + slideInVertically { -it }) {
            val pop = remember { Animatable(0.6f) }
            LaunchedEffect(state.quizStreak) {
                pop.snapTo(0.6f)
                pop.animateTo(1f, Motion.press())
            }
            Row(Modifier.scale(pop.value), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.LocalFireDepartment, null, tint = t.accent)
                Spacer(Modifier.width(4.dp))
                Text("${state.quizStreak} in a row", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QuestionCard(state: AppState, q: Question) {
    val t = LocalTutorColors.current
    val conceptName = state.chapter?.concepts?.firstOrNull { it.id == q.conceptId }?.name ?: q.conceptId
    val checked = state.feedback as? QuizFeedback.Checked
    Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
        SectionCard {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Pill(conceptName, MaterialTheme.colorScheme.primary)
                Pill("Difficulty ${q.difficulty} of 5", t.accent)
                q.skills.take(2).forEach { Pill(it.label, t.muted) }
            }
            Spacer(Modifier.height(16.dp))
            RichText(q.prompt, style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(18.dp))
            when (q.type) {
                QuestionType.MCQ -> Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    q.options.forEachIndexed { i, opt -> OptionRow(state, q, i, opt, checked != null) }
                }
                else -> OutlinedTextField(
                    value = state.answer,
                    onValueChange = { if (checked == null) state.answer = it },
                    label = { Text("Your answer") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth(),
                    readOnly = checked != null,
                )
            }
            AnimatedVisibility(state.hintsShown > 0 && q.hint != null) {
                Row(Modifier.padding(top = 14.dp), verticalAlignment = Alignment.Top) {
                    Icon(Icons.Filled.Lightbulb, null, tint = t.accent)
                    Spacer(Modifier.width(8.dp))
                    RichText(q.hint.orEmpty(), style = MaterialTheme.typography.bodyLarge)
                }
            }
        }

        if (checked == null) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                PressButton("Check answer", { state.submitAnswer() }, enabled = state.answer.isNotBlank() && !state.submitting)
                if (state.voice.modelReady) MicButton(state)
                if (q.hint != null && state.hintsShown == 0) {
                    TextButton(onClick = { state.hintsShown = 1 }) {
                        Icon(Icons.Filled.Lightbulb, null)
                        Spacer(Modifier.width(6.dp))
                        Text("Show a hint")
                    }
                }
            }
        } else {
            Feedback(state, checked)
        }
    }
}

@Composable
private fun OptionRow(state: AppState, q: Question, index: Int, text: String, locked: Boolean) {
    val t = LocalTutorColors.current
    val scheme = MaterialTheme.colorScheme
    val selected = state.answer == index.toString()
    val isRight = q.answer == index.toString()
    val target = when {
        locked && isRight -> t.good
        locked && selected -> t.bad
        selected -> scheme.primary
        else -> scheme.outlineVariant
    }
    val border by animateColorAsState(target, label = "option")
    Card(
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
            .selectable(selected = selected, enabled = !locked, role = Role.RadioButton) { state.answer = index.toString() },
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(if (selected || (locked && isRight)) 2.dp else 1.dp, border),
        colors = CardDefaults.cardColors(containerColor = if (selected && !locked) scheme.primaryContainer.copy(alpha = 0.4f) else scheme.surface),
    ) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            RadioButton(selected = selected, onClick = null)
            Spacer(Modifier.width(8.dp))
            RichText(text, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            if (locked && isRight) Icon(Icons.Filled.CheckCircle, "Correct answer", tint = t.good)
            if (locked && selected && !isRight) Icon(Icons.Filled.Cancel, "Your answer", tint = t.bad)
        }
    }
}

@Composable
private fun Feedback(state: AppState, checked: QuizFeedback.Checked) {
    val t = LocalTutorColors.current
    val r = checked.result
    val pop = remember { Animatable(0.85f) }
    LaunchedEffect(r) { pop.animateTo(1f, Motion.press()) }
    val color = if (r.correct) t.good else t.bad
    SectionCard(Modifier.scale(pop.value)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive }) {
            Icon(if (r.correct) Icons.Filled.CheckCircle else Icons.Filled.Cancel, null, tint = color, modifier = Modifier.size(32.dp))
            Spacer(Modifier.width(12.dp))
            Column {
                Text(if (r.correct) "Correct, well done" else "Not quite, let's see why", style = MaterialTheme.typography.titleLarge)
                Text(
                    "Mastery of this concept: ${(r.mastery.probability * 100).toInt()}% · level ${r.topicLevel.label}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (r.solutionSteps.isNotEmpty()) {
            Spacer(Modifier.height(16.dp))
            Text("How to solve it", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            r.solutionSteps.forEachIndexed { i, s ->
                var shown by remember(r) { mutableStateOf(false) }
                LaunchedEffect(r) { kotlinx.coroutines.delay(120L * i); shown = true }
                AnimatedVisibility(shown, enter = fadeIn(tween(240)) + slideInVertically(tween(240)) { it / 3 }) {
                    Row(Modifier.padding(vertical = 4.dp)) {
                        Text("${i + 1}.", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.width(28.dp))
                        RichText(s, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        }
        Spacer(Modifier.height(18.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            PressButton("Next question", { state.nextQuestion() }, icon = Icons.AutoMirrored.Filled.ArrowForward)
            if (!r.correct) {
                TextButton(onClick = { if (state.modelReady) state.explainCurrentQuestion() else state.screen = Screen.Setup }) {
                    Icon(Icons.Filled.AutoAwesome, null)
                    Spacer(Modifier.width(6.dp))
                    Text("Explain it with the tutor")
                }
            }
        }
    }
}

@Composable
private fun Finished(state: AppState) {
    SectionCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.EmojiEvents, null, tint = LocalTutorColors.current.accent, modifier = Modifier.size(36.dp))
            Spacer(Modifier.width(12.dp))
            Column {
                Text("Practice set complete", style = MaterialTheme.typography.titleLarge)
                Text("Your plan on the home screen has been updated.", style = MaterialTheme.typography.bodyMedium)
            }
        }
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            PressButton("Back to home", { state.screen = Screen.Home })
            TextButton(onClick = { state.startQuiz() }) { Text("Practise again") }
        }
    }
}
