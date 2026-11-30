package app.tutor.core

import app.tutor.core.math.DrawOp
import app.tutor.core.math.GlyphMetrics
import app.tutor.core.math.MathLayout
import app.tutor.core.math.MathNode
import app.tutor.core.math.MathParser
import app.tutor.core.math.MathText
import app.tutor.core.math.TextPart
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class MathTest {
    // Monospace fake: each character is 0.6em wide, 0.8em above and 0.2em below the baseline.
    private val layout = MathLayout { text, size, _ -> GlyphMetrics(text.length * size * 0.6f, size * 0.8f, size * 0.2f) }

    @Test
    fun parsesQuadraticFormula() {
        val n = MathParser.parse("x = \\frac{-b \\pm \\sqrt{b^2 - 4ac}}{2a}")
        assertIs<MathNode.Row>(n)
        val frac = n.items.filterIsInstance<MathNode.Frac>().single()
        val num = frac.num as MathNode.Row
        assertTrue(num.items.any { it is MathNode.Sqrt })
        assertTrue(num.items.any { it == MathNode.Glyph("±", op = true) })
        assertTrue(num.items.first() == MathNode.Glyph("−", op = false)) // unary minus
    }

    @Test
    fun scriptsAndGreekAndFunctions() {
        val n = MathParser.parse("\\sin^2\\theta + x_1^{10}") as MathNode.Row
        val s = n.items[0] as MathNode.Scripts
        assertEquals(MathNode.Word("sin"), s.base)
        assertEquals(MathNode.Glyph("θ", italic = true), n.items[1])
        val x = n.items.last() as MathNode.Scripts
        assertEquals(MathNode.Glyph("10"), x.sup)
        assertEquals(MathNode.Glyph("1"), x.sub)
    }

    @Test
    fun lenientOnBrokenInput() {
        MathParser.parse("\\frac{1}{")
        MathParser.parse("}}x^")
        MathParser.parse("\\unknown{a}")
        MathParser.parse("\\left( \\frac{a}{b}")
    }

    @Test
    fun fractionStacksAroundTheAxis() {
        val box = layout.layout("\\frac{1}{2}", 20f)
        val texts = box.ops.filterIsInstance<DrawOp.Text>()
        val one = texts.first { it.text == "1" }
        val two = texts.first { it.text == "2" }
        val bar = box.ops.filterIsInstance<DrawOp.Line>().single()
        assertTrue(one.baseline < bar.y1 && two.baseline > bar.y1, "numerator above, denominator below the bar")
        assertTrue(box.ascent > 20f && box.descent > 5f)
    }

    @Test
    fun superscriptIsRaisedAndSmaller() {
        val box = layout.layout("x^2", 20f)
        val two = box.ops.filterIsInstance<DrawOp.Text>().first { it.text == "2" }
        assertTrue(two.baseline < 0 && two.sizePx < 20f)
    }

    @Test
    fun sqrtDrawsRadicalOverContent() {
        val box = layout.layout("\\sqrt{x}", 20f)
        val radical = box.ops.filterIsInstance<DrawOp.Polyline>().single()
        val top = radical.points.minOf { it.second }
        assertTrue(top < -16f, "overbar sits above the content's ascent")
        assertTrue(radical.points.last().first >= box.ops.filterIsInstance<DrawOp.Text>().single().x)
    }

    @Test
    fun bracketsStretchToContent() {
        val tall = layout.layout("\\left(\\frac{a}{b}\\right)", 20f)
        val paren = tall.ops.filterIsInstance<DrawOp.Text>().first { it.text == "(" }
        assertTrue(paren.sizePx > 20f)
    }

    @Test
    fun splitsInlineAndDisplayMath() {
        val parts = MathText.split("Roots are \$x = 2\$ and:\n\$\$x = \\frac{-b}{2a}\$\$ done, costs \$5 only")
        assertEquals(TextPart.Plain("Roots are "), parts[0])
        assertEquals(TextPart.Math("x = 2", display = false), parts[1])
        assertEquals(TextPart.Math("x = \\frac{-b}{2a}", display = true), parts[3])
        assertTrue((parts.last() as TextPart.Plain).text.contains("\$5"))
        assertEquals(listOf(TextPart.Plain("no maths")), MathText.split("no maths"))
        assertEquals(TextPart.Math("a+b", false), MathText.split("\\(a+b\\)").single())
    }

    @Test fun leadingAndAfterRelationMinusIsUnary() {
        val row = MathParser.parse("x = -3 - y") as MathNode.Row
        val minuses = row.items.filterIsInstance<MathNode.Glyph>().filter { it.text == "−" }
        assertEquals(listOf(false, true), minuses.map { it.op })
        val lead = MathParser.parse("-12") as MathNode.Row
        assertEquals(false, (lead.items.first() as MathNode.Glyph).op)
    }
}
