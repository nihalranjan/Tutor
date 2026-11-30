package app.tutor.core.math

import kotlin.math.max

data class GlyphMetrics(val width: Float, val ascent: Float, val descent: Float)

/** Measures text in pixels. The app implements it with Compose's TextMeasurer. */
fun interface GlyphMeasurer {
    fun measure(text: String, sizePx: Float, italic: Boolean): GlyphMetrics
}

/** Drawing instructions relative to the box origin: x from the left edge, y from the baseline (up is negative). */
sealed interface DrawOp {
    data class Text(val text: String, val x: Float, val baseline: Float, val sizePx: Float, val italic: Boolean) : DrawOp
    data class Line(val x1: Float, val y1: Float, val x2: Float, val y2: Float, val thickness: Float) : DrawOp
    data class Polyline(val points: List<Pair<Float, Float>>, val thickness: Float) : DrawOp
}

data class MathBox(val width: Float, val ascent: Float, val descent: Float, val ops: List<DrawOp>) {
    val height: Float get() = ascent + descent

    fun shifted(dx: Float, dy: Float): List<DrawOp> = ops.map {
        when (it) {
            is DrawOp.Text -> it.copy(x = it.x + dx, baseline = it.baseline + dy)
            is DrawOp.Line -> it.copy(x1 = it.x1 + dx, y1 = it.y1 + dy, x2 = it.x2 + dx, y2 = it.y2 + dy)
            is DrawOp.Polyline -> it.copy(points = it.points.map { (x, y) -> x + dx to y + dy })
        }
    }
}

/**
 * Lays out a [MathNode] the way a textbook typesets it: stacked fractions on the maths axis,
 * a drawn radical with an overbar, raised and lowered scripts at 70% size, stretchy brackets.
 */
class MathLayout(private val measurer: GlyphMeasurer) {

    fun layout(latex: String, sizePx: Float): MathBox = layout(MathParser.parse(latex), sizePx, sizePx)

    fun layout(node: MathNode, size: Float, base: Float): MathBox = when (node) {
        is MathNode.Row -> row(node.items.map { layout(it, size, base) })
        is MathNode.Glyph -> glyph(node, size)
        is MathNode.Word -> {
            val m = measurer.measure(node.text, size, italic = false)
            val pad = size * 0.08f
            MathBox(m.width + pad, m.ascent, m.descent, listOf(DrawOp.Text(node.text, 0f, 0f, size, false)))
        }
        is MathNode.Space -> MathBox(node.em * size, 0f, 0f, emptyList())
        is MathNode.Frac -> frac(node, size, base)
        is MathNode.Sqrt -> sqrt(node, size, base)
        is MathNode.Scripts -> scripts(node, size, base)
        is MathNode.Fenced -> fenced(node, size, base)
        is MathNode.Over -> over(node, size, base)
    }

    private fun smaller(size: Float, base: Float, factor: Float) = max(size * factor, base * 0.5f)

    private fun glyph(g: MathNode.Glyph, size: Float): MathBox {
        val m = measurer.measure(g.text, size, g.italic)
        val pad = if (g.op) size * 0.2f else 0f
        return MathBox(m.width + 2 * pad, m.ascent, m.descent, listOf(DrawOp.Text(g.text, pad, 0f, size, g.italic)))
    }

    private fun row(boxes: List<MathBox>): MathBox {
        var x = 0f
        var asc = 0f
        var desc = 0f
        val ops = mutableListOf<DrawOp>()
        for (b in boxes) {
            ops += b.shifted(x, 0f)
            x += b.width
            asc = max(asc, b.ascent)
            desc = max(desc, b.descent)
        }
        return MathBox(x, asc, desc, ops)
    }

    private fun frac(f: MathNode.Frac, size: Float, base: Float): MathBox {
        val child = smaller(size, base, if (size >= base * 0.99f) 0.9f else 0.8f)
        val num = layout(f.num, child, base)
        val den = layout(f.den, child, base)
        val t = max(1f, size * 0.06f)
        val gap = size * 0.12f
        val axis = size * 0.28f
        val side = size * 0.1f
        val inner = max(num.width, den.width) + size * 0.15f
        val w = inner + 2 * side
        val numBaseline = -(axis + t / 2 + gap + num.descent)
        val denBaseline = -axis + t / 2 + gap + den.ascent
        val ops = mutableListOf<DrawOp>()
        ops += num.shifted(side + (inner - num.width) / 2, numBaseline)
        ops += den.shifted(side + (inner - den.width) / 2, denBaseline)
        ops += DrawOp.Line(side, -axis, side + inner, -axis, t)
        return MathBox(w, -numBaseline + num.ascent, denBaseline + den.descent, ops)
    }

    private fun sqrt(s: MathNode.Sqrt, size: Float, base: Float): MathBox {
        val c = layout(s.radicand, size, base)
        val t = max(1f, size * 0.06f)
        val gap = size * 0.12f
        val signW = size * 0.6f
        val top = -(c.ascent + gap + t / 2)
        val bottom = c.descent
        val mid = top + (bottom - top) * 0.6f
        val contentX = signW + size * 0.06f
        val end = contentX + c.width + size * 0.08f
        val ops = mutableListOf<DrawOp>()
        var shiftX = 0f
        var extraAsc = 0f
        s.index?.let { idx ->
            val ib = layout(idx, smaller(size, base, 0.55f), base)
            shiftX = max(0f, ib.width - signW * 0.45f)
            val idxBaseline = mid - size * 0.12f
            ops += ib.shifted(0f, idxBaseline)
            extraAsc = max(0f, -(idxBaseline - ib.ascent) - (-top + t))
        }
        ops += DrawOp.Polyline(
            listOf(
                shiftX to mid,
                shiftX + signW * 0.18f to mid - size * 0.06f,
                shiftX + signW * 0.45f to bottom,
                shiftX + signW to top,
                shiftX + end to top,
            ),
            t,
        )
        ops += c.shifted(shiftX + contentX, 0f)
        return MathBox(shiftX + end + size * 0.05f, -top + t + extraAsc, bottom + t, ops)
    }

    private fun scripts(s: MathNode.Scripts, size: Float, base: Float): MathBox {
        val b = layout(s.base, size, base)
        val small = smaller(size, base, 0.7f)
        val sup = s.sup?.let { layout(it, small, base) }
        val sub = s.sub?.let { layout(it, small, base) }
        val x = b.width + size * 0.04f
        val ops = b.ops.toMutableList()
        var asc = b.ascent
        var desc = b.descent
        var w = b.width
        sup?.let {
            val baseline = -max(b.ascent * 0.55f, size * 0.42f)
            ops += it.shifted(x, baseline)
            asc = max(asc, -baseline + it.ascent)
            w = max(w, x + it.width)
        }
        sub?.let {
            val baseline = max(b.descent * 0.6f, size * 0.22f) + (if (sup != null) size * 0.08f else 0f)
            ops += it.shifted(x, baseline)
            desc = max(desc, baseline + it.descent)
            w = max(w, x + it.width)
        }
        return MathBox(w + size * 0.03f, asc, desc, ops)
    }

    private fun fenced(f: MathNode.Fenced, size: Float, base: Float): MathBox {
        val body = layout(f.body, size, base)
        val normal = measurer.measure("(", size, false)
        val scale = max(1f, body.height / (normal.ascent + normal.descent) * 1.08f)
        val dSize = size * scale
        val bodyCenter = (-body.ascent + body.descent) / 2
        val parts = mutableListOf<MathBox>()
        fun delim(text: String): MathBox? {
            if (text.isEmpty()) return null
            val m = measurer.measure(text, dSize, false)
            val glyphCenter = (-m.ascent + m.descent) / 2
            val baseline = bodyCenter - glyphCenter
            val pad = size * 0.04f
            return MathBox(m.width + 2 * pad, -baseline + m.ascent, baseline + m.descent, listOf(DrawOp.Text(text, pad, baseline, dSize, false)))
        }
        delim(f.open)?.let { parts += it }
        parts += body
        delim(f.close)?.let { parts += it }
        return row(parts)
    }

    private fun over(o: MathNode.Over, size: Float, base: Float): MathBox {
        val b = layout(o.base, size, base)
        val t = max(1f, size * 0.06f)
        val y = -(b.ascent + size * 0.1f)
        val ops = b.ops.toMutableList()
        when (o.mark) {
            "→" -> {
                ops += DrawOp.Line(0f, y, b.width, y, t)
                ops += DrawOp.Polyline(listOf(b.width - size * 0.18f to y - size * 0.1f, b.width to y, b.width - size * 0.18f to y + size * 0.1f), t)
            }
            "^" -> ops += DrawOp.Polyline(listOf(b.width * 0.2f to y + size * 0.08f, b.width / 2 to y - size * 0.06f, b.width * 0.8f to y + size * 0.08f), t)
            else -> ops += DrawOp.Line(0f, y, b.width, y, t)
        }
        return MathBox(b.width, -y + size * 0.12f, b.descent, ops)
    }
}
