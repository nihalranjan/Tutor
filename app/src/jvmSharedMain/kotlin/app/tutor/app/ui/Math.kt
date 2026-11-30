package app.tutor.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.unit.sp
import app.tutor.core.math.DrawOp
import app.tutor.core.math.GlyphMetrics
import app.tutor.core.math.MathBox
import app.tutor.core.math.MathLayout
import app.tutor.core.math.MathText
import app.tutor.core.math.TextPart

/** Bridges the core typesetter to Compose: measures glyphs with the current font. */
internal class ComposeMath(private val measurer: TextMeasurer, private val base: TextStyle, private val density: Density) {
    private fun style(sizePx: Float, italic: Boolean): TextStyle = with(density) {
        base.copy(fontSize = (sizePx / fontScale / this.density).sp, fontStyle = if (italic) FontStyle.Italic else FontStyle.Normal, lineHeight = androidx.compose.ui.unit.TextUnit.Unspecified)
    }

    val layout = MathLayout { text, sizePx, italic ->
        val r = measurer.measure(text, style(sizePx, italic))
        GlyphMetrics(r.size.width.toFloat(), r.firstBaseline, r.size.height - r.firstBaseline)
    }

    fun draw(scope: DrawScope, box: MathBox, origin: Offset, color: Color) = with(scope) {
        for (op in box.ops) when (op) {
            is DrawOp.Text -> {
                val r = measurer.measure(op.text, style(op.sizePx, op.italic))
                drawText(r, color = color, topLeft = Offset(origin.x + op.x, origin.y + op.baseline - r.firstBaseline))
            }
            is DrawOp.Line -> drawLine(color, Offset(origin.x + op.x1, origin.y + op.y1), Offset(origin.x + op.x2, origin.y + op.y2), op.thickness, StrokeCap.Square)
            is DrawOp.Polyline -> {
                val p = Path()
                op.points.forEachIndexed { i, (x, y) -> if (i == 0) p.moveTo(origin.x + x, origin.y + y) else p.lineTo(origin.x + x, origin.y + y) }
                drawPath(p, color, style = Stroke(op.thickness, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }
    }
}

/** A formula typeset from LaTeX, sized to its content. */
@Composable
fun MathFormula(latex: String, modifier: Modifier = Modifier, style: TextStyle = LocalTextStyle.current, color: Color = Color.Unspecified, scale: Float = 1f) {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val ink = if (color != Color.Unspecified) color else style.color.takeIf { it != Color.Unspecified } ?: LocalContentColor.current
    val sizePx = with(density) { (if (style.fontSize.isSpecified) style.fontSize else 16.sp).toPx() } * scale
    val math = remember(measurer, style, density) { ComposeMath(measurer, style, density) }
    val box = remember(latex, sizePx, math) { math.layout.layout(latex, sizePx) }
    with(density) {
        Canvas(modifier.size(box.width.toDp(), box.height.toDp()).semantics { contentDescription = latex }) {
            math.draw(this, box, Offset(0f, box.ascent), ink)
        }
    }
}

/**
 * Text with maths: plain text flows normally, `$...$` is typeset inline, `$$...$$` gets its own
 * centred line. Used for tutor replies, questions, options, hints and worked solutions.
 */
@Composable
fun RichText(text: String, modifier: Modifier = Modifier, style: TextStyle = LocalTextStyle.current, color: Color = Color.Unspecified) {
    if (!MathText.hasMath(text)) {
        Text(text, modifier, style = style, color = color)
        return
    }
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val ink = if (color != Color.Unspecified) color else style.color.takeIf { it != Color.Unspecified } ?: LocalContentColor.current
    val math = remember(measurer, style, density) { ComposeMath(measurer, style, density) }
    val sizePx = with(density) { (if (style.fontSize.isSpecified) style.fontSize else 16.sp).toPx() }

    // Group into paragraphs: runs of plain + inline maths, separated by display maths.
    val parts = remember(text) { MathText.split(text) }
    val blocks = remember(parts) {
        val out = mutableListOf<List<TextPart>>()
        var cur = mutableListOf<TextPart>()
        for (p in parts) {
            if (p is TextPart.Math && p.display) {
                if (cur.isNotEmpty()) out += cur
                out += listOf(p)
                cur = mutableListOf()
            } else cur += p
        }
        if (cur.isNotEmpty()) out += cur
        out
    }

    Column(modifier) {
        for (block in blocks) {
            val single = block.singleOrNull()
            if (single is TextPart.Math && single.display) {
                Box(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 6.dp), contentAlignment = Alignment.Center) {
                    MathFormula(single.latex, style = style, color = ink, scale = 1.15f)
                }
                continue
            }
            val inline = mutableMapOf<String, InlineTextContent>()
            val annotated = buildAnnotatedString {
                block.forEachIndexed { i, p ->
                    when (p) {
                        is TextPart.Plain -> append(p.text.trim('\n').let { if (i == 0) it.trimStart() else it })
                        is TextPart.Math -> {
                            val id = "m$i"
                            val box = math.layout.layout(p.latex, sizePx)
                            with(density) {
                                inline[id] = InlineTextContent(
                                    Placeholder(box.width.toSp(), (box.height).toSp(), PlaceholderVerticalAlign.TextCenter),
                                ) {
                                    Canvas(Modifier.size(box.width.toDp(), box.height.toDp())) { math.draw(this, box, Offset(0f, box.ascent), ink) }
                                }
                            }
                            appendInlineContent(id, p.latex)
                        }
                    }
                }
            }
            if (annotated.text.isNotBlank()) Text(annotated, inlineContent = inline, style = style, color = color)
        }
    }
}
