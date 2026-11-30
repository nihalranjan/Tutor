package app.tutor.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Headset
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.VoiceOverOff
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.tutor.app.data.AppState
import app.tutor.app.data.Platform
import app.tutor.app.data.VoicePhase
import app.tutor.core.model.DownloadState
import app.tutor.core.voice.VoiceModels
import app.tutor.app.theme.LocalTutorColors
import app.tutor.app.theme.Motion
import kotlin.math.sin

private fun VoicePhase.label(handsFree: Boolean) = when (this) {
    VoicePhase.LISTENING -> "Listening…"
    VoicePhase.TRANSCRIBING -> "Understanding…"
    VoicePhase.THINKING -> "Thinking…"
    VoicePhase.SPEAKING -> "Speaking…"
    VoicePhase.IDLE -> if (handsFree) "Hands-free on" else "Tap the mic to talk"
}

/** Round mic button. Glows with the student's voice while listening; tap again to stop. */
@Composable
fun MicButton(state: AppState, modifier: Modifier = Modifier) {
    val v = state.voice
    if (!v.supported) return
    val active = v.phase != VoicePhase.IDLE
    val scheme = MaterialTheme.colorScheme
    val bg by animateColorAsState(if (active) scheme.primary else scheme.secondaryContainer, label = "micBg")
    val ring by animateFloatAsState(if (v.phase == VoicePhase.LISTENING) 1f + v.level * 0.35f else 1f, Motion.settle(), label = "ring")
    Box(modifier.size(56.dp), contentAlignment = Alignment.Center) {
        if (v.phase == VoicePhase.LISTENING) {
            Box(Modifier.size(56.dp).scale(ring).clip(CircleShape).background(scheme.primary.copy(alpha = 0.18f)))
        }
        IconButton(
            onClick = { v.tapMic() },
            modifier = Modifier.size(48.dp).clip(CircleShape).background(bg)
                .semantics { contentDescription = if (active) "Stop listening" else "Talk to your tutor" },
        ) {
            when (v.phase) {
                VoicePhase.TRANSCRIBING, VoicePhase.THINKING ->
                    CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.5.dp, color = scheme.onPrimary)
                VoicePhase.SPEAKING -> Icon(Icons.Filled.VoiceOverOff, null, tint = scheme.onPrimary)
                else -> Icon(Icons.Filled.Mic, null, tint = if (active) scheme.onPrimary else scheme.onSecondaryContainer)
            }
        }
    }
}

/** Toggle for hands-free mode, used in screen headers. */
@Composable
fun HandsFreeToggle(state: AppState) {
    val v = state.voice
    if (!v.supported) return
    val on = v.handsFree
    val scheme = MaterialTheme.colorScheme
    FilledTonalButton(
        onClick = { v.toggleHandsFree() },
        colors = androidx.compose.material3.ButtonDefaults.filledTonalButtonColors(
            containerColor = if (on) scheme.primary else scheme.secondaryContainer,
            contentColor = if (on) scheme.onPrimary else scheme.onSecondaryContainer,
        ),
    ) {
        Icon(Icons.Filled.Headset, null, Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(if (on) "Hands-free on" else "Hands-free")
    }
}

/**
 * Floating status for voice: what the tutor is doing (listening, thinking, speaking), a live
 * level meter, and what it heard. Shown on every screen while voice is active.
 */
@Composable
fun VoiceDock(state: AppState, modifier: Modifier = Modifier) {
    val v = state.voice
    val visible = v.supported && (v.handsFree || v.phase != VoicePhase.IDLE)
    AnimatedVisibility(visible, modifier, enter = fadeIn() + scaleIn(initialScale = 0.9f), exit = fadeOut() + scaleOut(targetScale = 0.9f)) {
        val scheme = MaterialTheme.colorScheme
        Card(
            shape = MaterialTheme.shapes.extraLarge,
            colors = CardDefaults.cardColors(containerColor = scheme.inverseSurface, contentColor = scheme.inverseOnSurface),
            elevation = CardDefaults.cardElevation(defaultElevation = 6.dp),
            modifier = Modifier.widthIn(max = 520.dp).semantics { liveRegion = LiveRegionMode.Polite },
        ) {
            Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                VoiceOrb(v.phase, v.level)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f, fill = false).widthIn(min = 120.dp)) {
                    Text(v.phase.label(v.handsFree), style = MaterialTheme.typography.titleSmall)
                    v.heard?.let {
                        Text("“$it”", style = MaterialTheme.typography.bodyMedium, color = scheme.inverseOnSurface.copy(alpha = 0.75f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
                Spacer(Modifier.width(8.dp))
                if (v.phase == VoicePhase.SPEAKING) {
                    IconButton(onClick = { v.stopSpeaking() }) { Icon(Icons.Filled.Stop, "Stop speaking", tint = scheme.inverseOnSurface) }
                }
                if (v.handsFree) {
                    IconButton(onClick = { v.toggleHandsFree() }) { Icon(Icons.Filled.Close, "Turn hands-free off", tint = scheme.inverseOnSurface) }
                }
            }
        }
    }
}

/** Five bars that follow the microphone level while listening, and breathe while speaking. */
@Composable
private fun VoiceOrb(phase: VoicePhase, level: Float) {
    val scheme = MaterialTheme.colorScheme
    val t by rememberInfiniteTransition(label = "orb").animateFloat(
        0f, (2 * Math.PI).toFloat(), infiniteRepeatable(tween(1100), RepeatMode.Restart), label = "phase",
    )
    val color = when (phase) {
        VoicePhase.LISTENING -> LocalTutorColors.current.good
        VoicePhase.SPEAKING -> scheme.inversePrimary
        else -> scheme.inverseOnSurface.copy(alpha = 0.6f)
    }
    Box(Modifier.size(40.dp).clip(CircleShape).background(scheme.inverseOnSurface.copy(alpha = 0.08f)), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(24.dp)) {
            val bars = 5
            val gap = size.width / (bars * 2 - 1)
            for (i in 0 until bars) {
                val wobble = (sin(t + i * 0.9f) + 1f) / 2f
                val amp = when (phase) {
                    VoicePhase.LISTENING -> 0.2f + level * (0.5f + 0.5f * wobble)
                    VoicePhase.SPEAKING -> 0.3f + 0.6f * wobble
                    VoicePhase.TRANSCRIBING, VoicePhase.THINKING -> 0.2f + 0.25f * wobble
                    VoicePhase.IDLE -> 0.18f
                }.coerceIn(0.12f, 1f)
                val x = gap * (i * 2) + gap / 2
                val h = size.height * amp
                drawLine(color, Offset(x, (size.height - h) / 2), Offset(x, (size.height + h) / 2), strokeWidth = gap, cap = StrokeCap.Round)
            }
        }
    }
}

/** Setup card for the speech model on the AI model screen. */
@Composable
fun VoiceSetupCard(state: AppState) {
    val v = state.voice
    if (!v.supported) return
    val spec = v.recommendedModel
    val size = if (spec == VoiceModels.SMALL) "about 190 MB" else "about 60 MB"
    SectionCard {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    if (v.modelReady) Icons.Filled.CheckCircle else Icons.Filled.RecordVoiceOver, null,
                    tint = if (v.modelReady) LocalTutorColors.current.good else MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.size(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(if (v.modelReady) "Voice is ready" else "Talk to your tutor, hands-free", style = MaterialTheme.typography.titleMedium)
                    Text(
                        if (v.modelReady) "${v.modelName} · understands English, Hindi and Hinglish, on this device"
                        else "Ask questions and answer quizzes by voice in English, Hindi or Hinglish. Works offline; your voice never leaves this device.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (v.modelReady) HandsFreeToggle(state)
            }
            if (!v.canSpeak) {
                Text(
                    "This device has no text-to-speech voice installed, so the tutor will listen but reply in text only.",
                    style = MaterialTheme.typography.bodySmall,
                    color = LocalTutorColors.current.accent,
                )
            }
            when (val d = v.download) {
                is DownloadState.Progress -> {
                    val f = if (d.totalBytes > 0) d.downloadedBytes.toFloat() / d.totalBytes else 0f
                    LinearProgressIndicator(progress = { f }, modifier = Modifier.fillMaxWidth())
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Downloading voice model… ${(f * 100).toInt()}%", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        TextButton(onClick = { v.cancelDownload() }) { Text("Cancel") }
                    }
                }
                DownloadState.Verifying -> Text("Finishing…", style = MaterialTheme.typography.bodyMedium)
                is DownloadState.Failed -> {
                    Text(d.message, style = MaterialTheme.typography.bodyMedium, color = LocalTutorColors.current.bad)
                    PressButton("Try again", { v.startDownload() })
                }
                else -> if (!v.modelReady) {
                    if (v.loading) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.5.dp)
                            Spacer(Modifier.size(10.dp))
                            Text("Starting voice…", style = MaterialTheme.typography.bodyMedium)
                        }
                    } else {
                        PressButton("Download voice ($size)", { v.startDownload() }, icon = Icons.Filled.CloudDownload, modifier = Modifier.fillMaxWidth())
                        if (Platform.pickModelFile != null) {
                            TextButton(onClick = { v.useFile() }) {
                                Icon(Icons.Filled.FolderOpen, null)
                                Spacer(Modifier.size(8.dp))
                                Text("Use a voice model file I already have (.bin)")
                            }
                        }
                    }
                }
            }
        }
    }
}
