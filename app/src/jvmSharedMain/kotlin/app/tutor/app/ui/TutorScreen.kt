package app.tutor.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AddComment
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.tutor.app.data.AppState
import app.tutor.app.data.Screen
import app.tutor.app.data.UiMessage
import app.tutor.core.tutor.TutorLanguage

private val suggestions = listOf(
    "Discriminant kya hota hai? Simple mein samjhao",
    "Explain the quadratic formula step by step",
    "द्विघात समीकरण को गुणनखंड से कैसे हल करें?",
    "Give me a tricky word problem",
)

@Composable
fun TutorScreen(state: AppState) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth > 980.dp
        Row(Modifier.fillMaxSize()) {
            Column(Modifier.weight(1f).fillMaxHeight()) {
                ChatHeader(state)
                Box(Modifier.weight(1f)) { ChatList(state) }
                if (!wide) {
                    AnimatedVisibility(state.openWhiteboard != null, enter = fadeIn() + slideInVertically { it / 3 }, exit = fadeOut()) {
                        state.openWhiteboard?.let { scene ->
                            Surface(Modifier.padding(horizontal = 16.dp).fillMaxWidth(), shape = MaterialTheme.shapes.large, tonalElevation = 2.dp) {
                                Column(Modifier.padding(16.dp)) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                        IconButton(onClick = { state.openWhiteboard = null }) { Icon(Icons.Filled.Close, "Close whiteboard") }
                                    }
                                    WhiteboardView(scene)
                                }
                            }
                        }
                    }
                }
                Composer(state)
            }
            if (wide) {
                AnimatedVisibility(state.openWhiteboard != null, enter = fadeIn() + expandHorizontally(), exit = fadeOut() + shrinkHorizontally()) {
                    state.openWhiteboard?.let { scene ->
                        Surface(
                            Modifier.width(520.dp).fillMaxHeight().padding(top = 16.dp, end = 16.dp, bottom = 16.dp),
                            shape = MaterialTheme.shapes.large,
                            color = MaterialTheme.colorScheme.surface,
                            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        ) {
                            Column(Modifier.padding(20.dp).verticalScroll(rememberScrollState())) {
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Filled.Draw, null, tint = MaterialTheme.colorScheme.primary)
                                    Spacer(Modifier.width(8.dp))
                                    Text("Whiteboard", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                                    IconButton(onClick = { state.openWhiteboard = null }) { Icon(Icons.Filled.Close, "Close whiteboard") }
                                }
                                Spacer(Modifier.height(12.dp))
                                WhiteboardView(scene)
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChatHeader(state: AppState) {
    Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, top = 16.dp, bottom = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Your tutor", style = MaterialTheme.typography.headlineSmall)
                Text(
                    buildString {
                        append(state.chapter?.title ?: "Quadratic Equations")
                        append(" · ")
                        append(state.level.label)
                        state.modelName?.let { append(" · runs on this device ($it)") }
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            HandsFreeToggle(state)
            TextButton(onClick = { state.newChat() }) {
                Icon(Icons.Filled.AddComment, null)
                Spacer(Modifier.width(6.dp))
                Text("New chat")
            }
        }
        Spacer(Modifier.height(10.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = state.pinnedLanguage == null, onClick = { state.pinnedLanguage = null }, label = { Text("Auto language") })
            TutorLanguage.entries.forEach { lang ->
                FilterChip(selected = state.pinnedLanguage == lang, onClick = { state.pinnedLanguage = lang }, label = { Text(lang.label) })
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChatList(state: AppState) {
    val list = rememberLazyListState()
    val last = state.messages.lastOrNull()
    LaunchedEffect(state.messages.size, last?.text?.length) {
        if (state.messages.isNotEmpty()) list.animateScrollToItem(state.messages.lastIndex)
    }
    if (state.messages.isEmpty()) {
        Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.size(64.dp)) {
                Box(contentAlignment = Alignment.Center) { Icon(Icons.Filled.AutoAwesome, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(30.dp)) }
            }
            Spacer(Modifier.height(16.dp))
            Text("Ask anything about this chapter", style = MaterialTheme.typography.titleLarge)
            Text("In English, हिन्दी or Hinglish. I'll explain at your level and draw it out when it helps.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(20.dp))
            FlowRow(Modifier.widthIn(max = 640.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                suggestions.forEach { s -> AssistChip(onClick = { state.ask(s) }, label = { Text(s) }) }
            }
            if (!state.modelReady) {
                Spacer(Modifier.height(20.dp))
                PressButton("Set up the AI tutor", { state.screen = Screen.Setup }, icon = Icons.Filled.AutoAwesome)
            }
        }
        return
    }
    LazyColumn(state = list, contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        items(state.messages, key = { it.id }) { m -> Bubble(m, onWhiteboard = { state.openWhiteboard = m.whiteboard }) }
    }
}

@Composable
private fun Bubble(m: UiMessage, onWhiteboard: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    var appeared by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { appeared = true }
    AnimatedVisibility(appeared, enter = fadeIn(tween(220)) + scaleIn(tween(220), initialScale = 0.96f)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = if (m.fromStudent) Arrangement.End else Arrangement.Start) {
            Surface(
                shape = RoundedCornerShape(
                    topStart = 20.dp, topEnd = 20.dp,
                    bottomStart = if (m.fromStudent) 20.dp else 6.dp,
                    bottomEnd = if (m.fromStudent) 6.dp else 20.dp,
                ),
                color = if (m.fromStudent) scheme.primary else scheme.surface,
                contentColor = if (m.fromStudent) scheme.onPrimary else scheme.onSurface,
                border = if (m.fromStudent) null else androidx.compose.foundation.BorderStroke(1.dp, scheme.outlineVariant),
                modifier = Modifier.widthIn(max = 620.dp),
            ) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp).semantics { if (!m.fromStudent) liveRegion = LiveRegionMode.Polite }) {
                    if (m.text.isEmpty() && m.streaming) TypingDots() else RichText(m.text, style = MaterialTheme.typography.bodyLarge)
                    if (m.whiteboard != null) {
                        Spacer(Modifier.height(10.dp))
                        TextButton(onClick = onWhiteboard, contentPadding = PaddingValues(horizontal = 0.dp)) {
                            Icon(Icons.Filled.Draw, null)
                            Spacer(Modifier.width(6.dp))
                            Text("Open whiteboard: ${m.whiteboard.title}")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TypingDots() {
    val tr = rememberInfiniteTransition(label = "dots")
    Row(Modifier.padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        repeat(3) { i ->
            val a by tr.animateFloat(0.3f, 1f, infiniteRepeatable(tween(500, delayMillis = i * 150), RepeatMode.Reverse), label = "dot$i")
            Box(Modifier.size(8.dp).graphicsLayer { alpha = a }.clip(CircleShape).background(MaterialTheme.colorScheme.primary))
        }
    }
}

@Composable
private fun Composer(state: AppState) {
    var text by rememberSaveable { mutableStateOf("") }
    fun send() {
        state.ask(text)
        text = ""
    }
    Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.Bottom) {
        OutlinedTextField(
            value = text,
            onValueChange = { text = it },
            placeholder = { Text("Ask a question or say what's confusing…") },
            label = { Text("Message") },
            shape = MaterialTheme.shapes.medium,
            maxLines = 5,
            modifier = Modifier.weight(1f).onPreviewKeyEvent {
                if (it.type == KeyEventType.KeyDown && it.key == Key.Enter && !it.isShiftPressed) {
                    send(); true
                } else false
            },
        )
        Spacer(Modifier.width(8.dp))
        MicButton(state)
        IconButton(
            onClick = { state.drawOnWhiteboard(text.ifBlank { state.messages.lastOrNull { it.fromStudent }?.text ?: state.chapter?.title.orEmpty() }) },
            enabled = !state.generating && state.modelReady,
            modifier = Modifier.size(56.dp),
        ) { Icon(Icons.Filled.Draw, "Draw it on the whiteboard") }
        if (state.generating) {
            FilledIconButton(onClick = { state.stop() }, modifier = Modifier.size(56.dp)) { Icon(Icons.Filled.Stop, "Stop") }
        } else {
            FilledIconButton(onClick = { send() }, enabled = text.isNotBlank(), modifier = Modifier.size(56.dp)) {
                Icon(Icons.AutoMirrored.Filled.Send, "Send")
            }
        }
    }
}
