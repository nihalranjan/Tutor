package app.tutor.core.voice

import app.tutor.core.math.MathNode
import app.tutor.core.math.MathParser
import app.tutor.core.math.MathText
import app.tutor.core.math.TextPart
import app.tutor.core.tutor.TutorLanguage

/**
 * Prepares tutor text for a voice: maths is read the way a teacher says it ("x squared minus
 * five x plus six equals zero"), markdown and whiteboard blocks are dropped, and the text is split
 * into sentences so speaking can start quickly and stop cleanly.
 */
object SpokenText {
    fun forSpeech(text: String, language: TutorLanguage): String {
        var t = text
            .replace(Regex("```[\\s\\S]*?(```|$)"), " ")
            .replace(Regex("""\*\*|__|`|#+ """), "")
            .replace(Regex("""^\s*[•\-*]\s+""", RegexOption.MULTILINE), "")
        val hindi = language == TutorLanguage.HINDI
        t = MathText.split(t).joinToString("") { p ->
            when (p) {
                is TextPart.Plain -> p.text
                is TextPart.Math -> " " + speakMath(p.latex, hindi) + " "
            }
        }
        return t.replace(Regex("[ \\t]+"), " ").replace(Regex(" ([,.?!:।])"), "$1").trim()
    }

    /** Sentences, so the first one can be spoken while later ones are still being prepared. */
    fun sentences(text: String): List<String> =
        text.split(Regex("(?<=[.?!।])\\s+|\\n+")).map { it.trim() }.filter { it.any(Char::isLetterOrDigit) }

    /**
     * How much of a reply that is still being written can be spoken now: up to the last finished
     * sentence that is not inside a maths span or a code/whiteboard block.
     */
    fun speakableLength(text: String): Int {
        var best = 0
        var dollars = 0
        var fences = 0
        var i = 0
        while (i < text.length) {
            val c = text[i]
            if (text.startsWith("```", i)) { fences++; i += 3; continue }
            if (fences % 2 == 1) { i++; continue }
            if (c == '\\' ) { i += 2; continue }
            if (c == '$') dollars++
            val end = c == '.' || c == '?' || c == '!' || c == '।' || c == '\n'
            if (end && dollars % 2 == 0) {
                val next = text.getOrNull(i + 1)
                // "2.5" is not a sentence end; a sentence ends before a space, newline or end.
                if (c == '\n' || next == ' ' || next == '\n') best = i + 1
            }
            i++
        }
        // Never split inside an unfinished code block.
        if (fences % 2 == 1) best = minOf(best, text.lastIndexOf("```").coerceAtLeast(0))
        return best
    }

    fun speakMath(latex: String, hindi: Boolean): String =
        MathSpeaker(hindi).say(MathParser.parse(latex)).replace(Regex("\\s+"), " ").trim()
}

private class MathSpeaker(private val hi: Boolean) {
    private fun w(en: String, hiWord: String) = if (hi) hiWord else en

    private val ops: Map<String, Pair<String, String>> = mapOf(
        "+" to ("plus" to "प्लस"), "−" to ("minus" to "माइनस"), "=" to ("equals" to "बराबर"),
        "±" to ("plus or minus" to "प्लस माइनस"), "∓" to ("minus or plus" to "माइनस प्लस"),
        "×" to ("times" to "गुणा"), "·" to ("times" to "गुणा"), "÷" to ("divided by" to "भाग"),
        "<" to ("is less than" to "से कम"), ">" to ("is greater than" to "से ज़्यादा"),
        "≤" to ("is less than or equal to" to "से कम या बराबर"), "≥" to ("is greater than or equal to" to "से ज़्यादा या बराबर"),
        "≠" to ("is not equal to" to "बराबर नहीं"), "≈" to ("is approximately" to "लगभग"),
        "→" to ("tends to" to "की ओर"), "⇒" to ("implies" to "इसलिए"), "⟹" to ("implies" to "इसलिए"),
        "∴" to ("therefore" to "इसलिए"), "∈" to ("belongs to" to "का सदस्य"), "∞" to ("infinity" to "अनंत"),
        "π" to ("pi" to "पाई"), "θ" to ("theta" to "थीटा"), "α" to ("alpha" to "अल्फ़ा"), "β" to ("beta" to "बीटा"),
        "Δ" to ("delta" to "डेल्टा"), "δ" to ("delta" to "डेल्टा"), "λ" to ("lambda" to "लैम्ब्डा"), "μ" to ("mu" to "म्यू"),
        "σ" to ("sigma" to "सिग्मा"), "ω" to ("omega" to "ओमेगा"), "φ" to ("phi" to "फाई"), "°" to ("degrees" to "डिग्री"),
        "∠" to ("angle" to "कोण"), "△" to ("triangle" to "त्रिभुज"), "∥" to ("is parallel to" to "समांतर है"),
        "⊥" to ("is perpendicular to" to "लंब है"), "%" to ("percent" to "प्रतिशत"), "," to ("," to ","),
        "∑" to ("the sum of" to "योग"), "∫" to ("the integral of" to "समाकलन"),
    )
    private val functions = mapOf(
        "sin" to "sine", "cos" to "cos", "tan" to "tan", "cot" to "cot", "sec" to "sec", "cosec" to "cosec", "csc" to "cosec",
        "log" to "log", "ln" to "natural log", "lim" to "the limit", "max" to "max", "min" to "min",
    )

    fun say(n: MathNode): String = when (n) {
        is MathNode.Row -> n.items.joinToString(" ") { say(it) }
        is MathNode.Glyph -> glyph(n.text)
        is MathNode.Word -> functions[n.text] ?: n.text
        is MathNode.Space -> " "
        is MathNode.Frac -> frac(n)
        is MathNode.Sqrt -> sqrt(n)
        is MathNode.Scripts -> scripts(n)
        is MathNode.Fenced -> say(n.body)
        is MathNode.Over -> say(n.base) + when (n.mark) {
            "→", "⃗" -> w(" vector", " सदिश")
            else -> w(" bar", " बार")
        }
    }

    private fun glyph(t: String): String {
        ops[t]?.let { return if (hi) it.second else it.first }
        if (t in setOf("(", ")", "[", "]", "{", "}", "|")) return " "
        return t
    }

    private fun simple(n: MathNode) = n is MathNode.Glyph || (n is MathNode.Row && n.items.size <= 1)

    private fun frac(n: MathNode.Frac): String {
        val num = say(n.num)
        val den = say(n.den)
        return if (simple(n.num) && simple(n.den)) {
            if (hi) "$num बटा $den" else "$num over $den"
        } else {
            if (hi) "$num, बटा, $den," else "the fraction $num, over $den,"
        }
    }

    private fun sqrt(n: MathNode.Sqrt): String {
        val body = say(n.radicand)
        val idx = n.index?.let { say(it) }
        return when {
            idx == "3" -> if (hi) "$body का घनमूल" else "the cube root of $body,"
            idx != null -> if (hi) "$body का $idx वाँ मूल" else "the $idx-th root of $body,"
            simple(n.radicand) -> if (hi) "$body का वर्गमूल" else "root $body"
            else -> if (hi) "$body, का वर्गमूल," else "the square root of $body,"
        }
    }

    private fun scripts(n: MathNode.Scripts): String {
        val base = say(n.base)
        val sub = n.sub?.let { " " + say(it) } ?: ""
        val sup = n.sup ?: return base + sub
        val power = say(sup)
        val tail = when (power) {
            "2" -> w(" squared", " का वर्ग")
            "3" -> w(" cubed", " का घन")
            "∘", "°" -> w(" degrees", " डिग्री")
            else -> if (hi) " की घात $power" else " to the power $power,"
        }
        return base + sub + tail
    }
}
