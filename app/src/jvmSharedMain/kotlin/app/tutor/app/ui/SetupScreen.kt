package app.tutor.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Button
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.tutor.app.data.AppState
import app.tutor.app.data.Platform
import app.tutor.app.data.Screen
import app.tutor.app.theme.LocalTutorColors
import app.tutor.app.theme.Motion
import app.tutor.core.model.DownloadState
import app.tutor.core.model.ModelSpec
import app.tutor.core.model.ModelTier

private fun gb(bytes: Long) = "%.1f GB".format(bytes / 1_000_000_000.0)

@Composable
fun SetupScreen(state: AppState) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier.widthIn(max = 720.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Spacer(Modifier.height(12.dp))
            Text("Set up your AI tutor", style = MaterialTheme.typography.headlineMedium)
            Text(
                "Your tutor runs on this ${if (Platform.isMobile) "phone" else "computer"}, so you can learn for hours with no per-question cost. " +
                    "It needs a one-time download. Lessons and quizzes still come from the internet.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            state.device?.let { d ->
                SectionCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Memory, null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.size(12.dp))
                        Column {
                            Text("This device", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "${d.totalRamMb / 1024} GB memory · ${d.cpuCores} cores · ${d.freeStorageMb / 1024} GB free",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            ServerCard(state)

            val manifest = state.manifest
            if (manifest != null) {
                Text("Choose a model", style = MaterialTheme.typography.titleLarge)
                val allowed = state.recommendation?.allowed.orEmpty()
                ModelTier.entries.forEach { tier ->
                    val spec = manifest.models.firstOrNull { it.tier == tier } ?: return@forEach
                    TierCard(
                        spec = spec,
                        recommended = state.recommendation?.tier == tier,
                        selected = state.selectedTier == tier,
                        fits = tier in allowed,
                        onSelect = { state.selectedTier = tier },
                    )
                }
                state.recommendation?.let {
                    Text(it.reason, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            DownloadPanel(state)

            if (Platform.pickModelFile != null) {
                TextButton(onClick = { state.useLocalModelFile() }, modifier = Modifier.align(Alignment.Start)) {
                    Icon(Icons.Filled.FolderOpen, null)
                    Spacer(Modifier.size(8.dp))
                    Text(if (Platform.isMobile) "Use a model file already on this phone (.gguf)" else "Use a model file already on this computer (.gguf)")
                }
            }
            VoiceSetupCard(state)
            TextButton(onClick = { state.screen = Screen.Home }) { Text("Skip for now: practice quizzes work without the AI") }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun TierCard(spec: ModelSpec, recommended: Boolean, selected: Boolean, fits: Boolean, onSelect: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val border by animateColorAsState(if (selected) scheme.primary else scheme.outlineVariant, label = "border")
    val lift by animateFloatAsState(if (selected) 1f else 0f, Motion.settle(), label = "lift")
    Card(
        modifier = Modifier.fillMaxWidth()
            .selectable(selected = selected, enabled = fits && spec.available, role = Role.RadioButton, onClick = onSelect),
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(if (selected) 2.dp else 1.dp, border),
        colors = CardDefaults.cardColors(containerColor = if (selected) scheme.primaryContainer.copy(alpha = 0.35f + 0.15f * lift) else scheme.surface),
    ) {
        Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(spec.tier.label, style = MaterialTheme.typography.titleMedium)
                    if (recommended) {
                        Spacer(Modifier.size(10.dp))
                        Pill("Recommended", LocalTutorColors.current.good)
                    }
                }
                Text(
                    "${spec.displayName} · ${gb(spec.sizeBytes)} download · needs ${"%.1f".format(spec.ramNeededMb / 1024.0)} GB memory",
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant,
                )
                when {
                    !spec.available -> Text("Coming soon", style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
                    !fits -> Text("Too large for this device", style = MaterialTheme.typography.labelMedium, color = LocalTutorColors.current.bad)
                }
            }
            if (selected) Icon(Icons.Filled.CheckCircle, "Selected", tint = scheme.primary)
        }
    }
}

@Composable
private fun DownloadPanel(state: AppState) {
    val spec = state.selectedTier?.let { state.manifest?.forTier(it) }
    when (val d = state.download) {
        is DownloadState.Progress -> SectionCard {
            Text("Downloading ${spec?.displayName ?: "model"}", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(12.dp))
            LinearProgressIndicator(progress = { d.fraction }, modifier = Modifier.fillMaxWidth().height(8.dp))
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("${gb(d.downloadedBytes)} of ${gb(d.totalBytes)} · resumes if your connection drops", style = MaterialTheme.typography.bodyMedium)
                TextButton(onClick = { state.cancelDownload() }) { Text("Pause") }
            }
        }
        DownloadState.Verifying -> SectionCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 3.dp)
                Spacer(Modifier.size(12.dp))
                Text("Checking the file is complete and safe…", style = MaterialTheme.typography.bodyLarge)
            }
        }
        is DownloadState.Failed -> SectionCard {
            Text(d.message, style = MaterialTheme.typography.bodyLarge, color = LocalTutorColors.current.bad)
            if (d.retryable && spec != null) PressButton("Try again", { state.startDownload(spec) })
        }
        else -> {
            AnimatedVisibility(state.modelLoading) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 3.dp)
                    Spacer(Modifier.size(12.dp))
                    Text("Starting the tutor…", style = MaterialTheme.typography.bodyLarge)
                }
            }
            if (spec == null && state.manifest?.models?.none { it.available } == true) {
                Text(
                    "Model downloads open once the files are hosted on the Tutor CDN. For now, load a .gguf file you already have.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (spec != null && !state.modelLoading) {
                PressButton(
                    "Download ${spec.displayName} (${gb(spec.sizeBytes)})",
                    { state.startDownload(spec) },
                    icon = Icons.Filled.CloudDownload,
                    accent = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text("Wi-Fi recommended. You can keep using the app while it downloads.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** Shows whether lessons can load, and lets a tester point the app at another server (e.g. a PC on the same Wi‑Fi). */
@Composable
private fun ServerCard(state: AppState) {
    var editing by remember { mutableStateOf(!state.online) }
    var draft by remember(state.serverUrl) { mutableStateOf(state.serverUrl) }
    SectionCard {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    if (state.online) Icons.Filled.CheckCircle else Icons.Filled.WifiOff, null,
                    tint = if (state.online) LocalTutorColors.current.good else LocalTutorColors.current.bad,
                )
                Spacer(Modifier.size(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(if (state.online) "Lessons connected" else "Can't reach the lessons server", style = MaterialTheme.typography.titleMedium)
                    Text(state.serverUrl, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                TextButton(onClick = { if (state.online) editing = !editing else state.retryOnline() }) {
                    Text(if (state.online) (if (editing) "Close" else "Change") else "Retry")
                }
            }
            if (editing || !state.online) {
                Text(
                    "Testing on a phone? Run the server on your PC, then type the address it prints, like 192.168.1.5:8080. Phone and PC must be on the same Wi‑Fi.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = draft,
                        onValueChange = { draft = it },
                        label = { Text("Server address") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.size(12.dp))
                    Button(onClick = { state.changeServer(draft); editing = false }) { Text("Connect") }
                }
            }
        }
    }
}
