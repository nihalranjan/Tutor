package app.tutor.app.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.tutor.app.theme.LocalTutorColors
import app.tutor.core.whiteboard.Shape
import app.tutor.core.whiteboard.ShapeType
import app.tutor.core.whiteboard.WhiteboardScene
import kotlinx.coroutines.delay
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/**
 * Animated whiteboard. Earlier steps stay on the board; the current step's shapes draw in
 * (lines extend, circles sweep, text fades) while its narration shows below.
 */
@Composable
fun WhiteboardView(scene: WhiteboardScene, modifier: Modifier = Modifier, autoPlay: Boolean = true) {
    var step by remember(scene) { mutableIntStateOf(0) }
    var playing by remember(scene) { mutableStateOf(autoPlay) }
    val reveal = remember(scene) { Animatable(0f) }
    val t = LocalTutorColors.current
    val scheme = MaterialTheme.colorScheme
    val measurer = rememberTextMeasurer()
    val density = androidx.compose.ui.platform.LocalDensity.current
    val boardStyle = TextStyle(fontSize = 18.sp, fontWeight = FontWeight.SemiBold, fontFamily = MaterialTheme.typography.bodyLarge.fontFamily)
    val math = remember(measurer, density) { ComposeMath(measurer, boardStyle, density) }

    LaunchedEffect(scene, step) {
        reveal.snapTo(0f)
        reveal.animateTo(1f, tween(900, easing = FastOutSlowInEasing))
    }
    LaunchedEffect(scene, playing, step) {
        if (playing && step < scene.steps.lastIndex) {
            delay(2600)
            step++
        } else if (step >= scene.steps.lastIndex) playing = false
    }

    fun colorOf(name: String?): Color = when (name) {
        "primary" -> scheme.primary
        "accent" -> t.accent
        "good" -> t.good
        "bad" -> t.bad
        "muted" -> t.muted
        else -> t.boardInk
    }

    Column(modifier) {
        if (scene.title.isNotBlank()) {
            Text(scene.title, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(10.dp))
        }
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 10f)
                .clip(MaterialTheme.shapes.medium)
                .background(t.board)
                .border(1.dp, scheme.outlineVariant, MaterialTheme.shapes.medium)
                .semantics { contentDescription = "Whiteboard: ${scene.title}. Step ${step + 1}: ${scene.steps.getOrNull(step)?.say.orEmpty()}" },
        ) {
            val gridColor = scheme.outlineVariant.copy(alpha = 0.5f)
            Canvas(Modifier.matchParentSize().padding(12.dp)) {
                // Faint grid, like squared paper.
                val stepPx = size.width / 20
                var x = 0f
                while (x <= size.width) { drawLine(gridColor, Offset(x, 0f), Offset(x, size.height), 1f); x += stepPx }
                var y = 0f
                while (y <= size.height) { drawLine(gridColor, Offset(0f, y), Offset(size.width, y), 1f); y += stepPx }

                scene.steps.forEachIndexed { i, s ->
                    if (i > step) return@forEachIndexed
                    val p = if (i == step) reveal.value else 1f
                    s.draw.forEach { shape -> drawShape(shape, p, colorOf(shape.color), measurer, math) }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        AnimatedContent(
            targetState = step,
            transitionSpec = { (fadeIn(tween(250)) + slideInVertically { it / 4 }) togetherWith fadeOut(tween(150)) },
            label = "narration",
        ) { s ->
            Text(
                scene.steps.getOrNull(s)?.say.orEmpty(),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.fillMaxWidth().height(56.dp),
            )
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                scene.steps.indices.forEach { i ->
                    Box(
                        Modifier.size(if (i == step) 22.dp else 8.dp, 8.dp).clip(CircleShape)
                            .background(if (i <= step) scheme.primary else scheme.outlineVariant),
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { playing = false; if (step > 0) step-- }, enabled = step > 0) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "Previous step")
                }
                FilledTonalIconButton(onClick = {
                    if (step >= scene.steps.lastIndex) { step = 0; playing = true } else playing = !playing
                }) {
                    Icon(
                        when {
                            step >= scene.steps.lastIndex -> Icons.Filled.Replay
                            playing -> Icons.Filled.Pause
                            else -> Icons.Filled.PlayArrow
                        },
                        contentDescription = if (playing) "Pause" else "Play",
                    )
                }
                IconButton(onClick = { playing = false; if (step < scene.steps.lastIndex) step++ }, enabled = step < scene.steps.lastIndex) {
                    Icon(Icons.AutoMirrored.Filled.ArrowForward, "Next step")
                }
                Spacer(Modifier.width(4.dp))
            }
        }
    }
}

private fun DrawScope.drawShape(s: Shape, p: Float, color: Color, measurer: androidx.compose.ui.text.TextMeasurer, math: ComposeMath) {
    fun px(v: Double) = (v / 100.0 * size.width).toFloat()
    fun py(v: Double) = (v / 100.0 * size.height).toFloat()
    val stroke = 3.dp.toPx()
    when (s.type) {
        ShapeType.LINE, ShapeType.ARROW -> {
            val a = Offset(px(s.x), py(s.y))
            val b0 = Offset(px(s.x2 ?: s.x), py(s.y2 ?: s.y))
            val b = a + (b0 - a) * p
            drawLine(color, a, b, stroke, StrokeCap.Round)
            if (s.type == ShapeType.ARROW && p > 0.95f) {
                val ang = atan2(b0.y - a.y, b0.x - a.x)
                val len = 12.dp.toPx()
                for (d in listOf(2.6, -2.6)) {
                    val end = Offset(b0.x + len * cos(ang + d).toFloat(), b0.y + len * sin(ang + d).toFloat())
                    drawLine(color, b0, end, stroke, StrokeCap.Round)
                }
            }
        }
        ShapeType.RECT -> {
            val w = px(s.w ?: 10.0) * p
            val h = py(s.h ?: 10.0)
            drawRoundRect(color, Offset(px(s.x), py(s.y)), Size(w, h), androidx.compose.ui.geometry.CornerRadius(6f), style = Stroke(stroke))
        }
        ShapeType.CIRCLE -> {
            val r = px(s.r ?: 5.0)
            drawArc(color, -90f, 360f * p, false, Offset(px(s.x) - r, py(s.y) - r), Size(2 * r, 2 * r), style = Stroke(stroke, cap = StrokeCap.Round))
        }
        ShapeType.POINT -> drawCircle(color, radius = 6.dp.toPx() * p, center = Offset(px(s.x), py(s.y)))
        ShapeType.TEXT -> {
            val text = s.text.orEmpty()
            val latex = app.tutor.core.math.MathText.split(text).singleOrNull() as? app.tutor.core.math.TextPart.Math
            if (latex != null) {
                // A whole-label formula, e.g. "$\\frac{-b}{2a}$", is typeset like a textbook.
                val box = math.layout.layout(latex.latex, 20.sp.toPx())
                val x = px(s.x).coerceIn(0f, (size.width - box.width).coerceAtLeast(0f))
                val y = py(s.y).coerceIn(0f, (size.height - box.height).coerceAtLeast(0f))
                math.draw(this, box, Offset(x, y + box.ascent), color.copy(alpha = p))
            } else if (text.isNotEmpty()) {
                val style = TextStyle(color = color.copy(alpha = p), fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                val layout = measurer.measure(text, style)
                val x = px(s.x).coerceIn(0f, (size.width - layout.size.width).coerceAtLeast(0f))
                val y = py(s.y).coerceIn(0f, (size.height - layout.size.height).coerceAtLeast(0f))
                drawText(layout, topLeft = Offset(x, y))
            }
        }
    }
}
