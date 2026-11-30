package app.tutor.core.math

/** Parsed LaTeX maths. A small subset that covers school mathematics (classes 6 to 12). */
sealed interface MathNode {
    data class Row(val items: List<MathNode>) : MathNode
    /** One symbol or run of digits. [italic] for variables, [op] for binary operators/relations (get spacing). */
    data class Glyph(val text: String, val italic: Boolean = false, val op: Boolean = false) : MathNode
    /** Upright text: \text{...}, \mathrm, function names like sin and log. */
    data class Word(val text: String) : MathNode
    data class Frac(val num: MathNode, val den: MathNode) : MathNode
    data class Sqrt(val radicand: MathNode, val index: MathNode? = null) : MathNode
    data class Scripts(val base: MathNode, val sup: MathNode?, val sub: MathNode?) : MathNode
    /** \left( ... \right): delimiters stretch to the content's height. */
    data class Fenced(val open: String, val body: MathNode, val close: String) : MathNode
    data class Space(val em: Float) : MathNode
    /** Accent over the base: \overline, \vec, \hat, \bar. */
    data class Over(val base: MathNode, val mark: String) : MathNode
}

/**
 * LaTeX to [MathNode]. Lenient: unknown commands render as their name, unbalanced braces are
 * closed, so a slightly wrong formula from the on-device model still shows something readable.
 */
class MathParser private constructor(private val src: String) {
    private var i = 0

    companion object {
        fun parse(latex: String): MathNode = MathParser(latex.trim()).parseRow(stopAt = null)

        val symbols = mapOf(
            "pm" to "±", "mp" to "∓", "times" to "×", "cdot" to "·", "div" to "÷", "ast" to "∗",
            "le" to "≤", "leq" to "≤", "ge" to "≥", "geq" to "≥", "ne" to "≠", "neq" to "≠",
            "approx" to "≈", "equiv" to "≡", "sim" to "∼", "propto" to "∝",
            "lt" to "<", "gt" to ">",
            "to" to "→", "rightarrow" to "→", "leftarrow" to "←", "Rightarrow" to "⇒", "implies" to "⟹",
            "Leftrightarrow" to "⇔", "iff" to "⟺", "therefore" to "∴", "because" to "∵",
            "in" to "∈", "notin" to "∉", "subset" to "⊂", "subseteq" to "⊆", "cup" to "∪", "cap" to "∩",
            "forall" to "∀", "exists" to "∃", "emptyset" to "∅", "infty" to "∞",
            "angle" to "∠", "triangle" to "△", "parallel" to "∥", "perp" to "⊥", "circ" to "∘", "degree" to "°",
            "sum" to "∑", "prod" to "∏", "int" to "∫", "partial" to "∂", "nabla" to "∇",
            "ldots" to "…", "cdots" to "⋯", "dots" to "…",
            "alpha" to "α", "beta" to "β", "gamma" to "γ", "delta" to "δ", "epsilon" to "ε", "varepsilon" to "ε",
            "zeta" to "ζ", "eta" to "η", "theta" to "θ", "iota" to "ι", "kappa" to "κ", "lambda" to "λ", "mu" to "μ",
            "nu" to "ν", "xi" to "ξ", "pi" to "π", "rho" to "ρ", "sigma" to "σ", "tau" to "τ", "phi" to "φ",
            "varphi" to "φ", "chi" to "χ", "psi" to "ψ", "omega" to "ω",
            "Gamma" to "Γ", "Delta" to "Δ", "Theta" to "Θ", "Lambda" to "Λ", "Pi" to "Π", "Sigma" to "Σ",
            "Phi" to "Φ", "Psi" to "Ψ", "Omega" to "Ω",
            "{" to "{", "}" to "}", "%" to "%", "$" to "$", "&" to "&", "#" to "#", "_" to "_",
            "lbrace" to "{", "rbrace" to "}", "langle" to "⟨", "rangle" to "⟩", "vert" to "|", "mid" to "|",
        )
        private val relationsAndOps = setOf(
            "+", "−", "=", "<", ">", "±", "∓", "×", "·", "÷", "≤", "≥", "≠", "≈", "≡", "∼", "∝",
            "→", "←", "⇒", "⟹", "⇔", "⟺", "∈", "∉", "⊂", "⊆", "∪", "∩",
        )
        private val functions = setOf(
            "sin", "cos", "tan", "cot", "sec", "csc", "cosec", "log", "ln", "exp", "lim", "max", "min",
            "sinh", "cosh", "tanh", "arcsin", "arccos", "arctan", "gcd", "lcm", "det", "deg", "mod",
        )
        private val spaces = mapOf("," to 0.17f, ":" to 0.22f, ";" to 0.28f, "quad" to 1f, "qquad" to 2f, " " to 0.25f, "!" to -0.1f)
        private val greekLower = setOf("α", "β", "γ", "δ", "ε", "ζ", "η", "θ", "ι", "κ", "λ", "μ", "ν", "ξ", "π", "ρ", "σ", "τ", "φ", "χ", "ψ", "ω")

        internal fun isOp(s: String) = s in relationsAndOps
    }

    private fun peek(): Char? = src.getOrNull(i)

    private fun parseRow(stopAt: Char?): MathNode {
        val items = mutableListOf<MathNode>()
        while (i < src.length) {
            val c = src[i]
            if (stopAt != null && c == stopAt) break
            if (c == '}' && stopAt == null) { i++; continue } // stray brace
            if (src.startsWith("\\right", i)) break
            val atom = parseAtom() ?: continue
            items += attachScripts(atom)
        }
        unarySigns(items)
        return if (items.size == 1) items[0] else MathNode.Row(items)
    }

    private fun attachScripts(base: MathNode): MathNode {
        var sup: MathNode? = null
        var sub: MathNode? = null
        while (true) {
            skipWs()
            when (peek()) {
                '^' -> { i++; sup = parseArg() }
                '_' -> { i++; sub = parseArg() }
                '\'' -> { i++; sup = MathNode.Glyph("′") }
                else -> break
            }
        }
        return if (sup == null && sub == null) base else MathNode.Scripts(base, sup, sub)
    }

    private fun skipWs() {
        while (i < src.length && src[i].isWhitespace()) i++
    }

    /** One argument: {group} or a single token. */
    private fun parseArg(): MathNode {
        skipWs()
        return when (peek()) {
            null -> MathNode.Row(emptyList())
            '{' -> parseGroup()
            '\\' -> parseCommand()
            else -> glyphFor(src[i++])
        }
    }

    private fun parseGroup(): MathNode {
        i++ // {
        val row = parseRow(stopAt = '}')
        if (peek() == '}') i++
        return row
    }

    /** A sign at the start, or after an operator, opening bracket or comma, is unary: no operator spacing. */
    private val unaryCandidates = setOf("−", "+", "±", "∓")
    private val openers = setOf("(", "[", "{", ",")

    private fun unarySigns(items: MutableList<MathNode>) {
        for (k in items.indices) {
            val g = items[k] as? MathNode.Glyph ?: continue
            if (!g.op || g.text !in unaryCandidates) continue
            val prev = items.getOrNull(k - 1)
            val unary = prev == null ||
                (prev is MathNode.Glyph && (prev.op || prev.text in openers)) ||
                (prev is MathNode.Row && (prev.items.firstOrNull() as? MathNode.Glyph)?.text == ",")
            if (unary) items[k] = g.copy(op = false)
        }
    }

    private fun parseAtom(): MathNode? {
        val c = src[i]
        return when {
            c.isWhitespace() -> { i++; null }
            c == '{' -> parseGroup()
            c == '\\' -> parseCommand()
            c.isDigit() || (c == '.' && src.getOrNull(i + 1)?.isDigit() == true) -> {
                val start = i
                while (i < src.length && (src[i].isDigit() || (src[i] == '.' && src.getOrNull(i + 1)?.isDigit() == true))) i++
                MathNode.Glyph(src.substring(start, i))
            }
            c == '^' || c == '_' -> { i++; null }
            else -> glyphFor(src[i++])
        }
    }

    private fun glyphFor(c: Char): MathNode = when {
        c == '-' -> MathNode.Glyph("−", op = true)
        c == '*' -> MathNode.Glyph("×", op = true)
        c.isLetter() -> MathNode.Glyph(c.toString(), italic = true)
        isOp(c.toString()) -> MathNode.Glyph(c.toString(), op = true)
        c == ',' -> MathNode.Row(listOf(MathNode.Glyph(","), MathNode.Space(0.17f)))
        else -> MathNode.Glyph(c.toString())
    }

    private fun readName(): String {
        i++ // backslash
        if (i >= src.length) return ""
        if (!src[i].isLetter()) return src[i++].toString()
        val start = i
        while (i < src.length && src[i].isLetter()) i++
        return src.substring(start, i)
    }

    private fun readRawGroup(): String {
        skipWs()
        if (peek() != '{') return ""
        var depth = 0
        val start = i + 1
        while (i < src.length) {
            when (src[i]) {
                '{' -> depth++
                '}' -> { depth--; if (depth == 0) { i++; return src.substring(start, i - 1) } }
            }
            i++
        }
        return src.substring(start)
    }

    private fun readDelimiter(): String {
        skipWs()
        val c = peek() ?: return ""
        if (c == '\\') {
            val name = readName()
            return symbols[name] ?: when (name) { "|" -> "‖"; else -> "" }
        }
        i++
        return if (c == '.') "" else c.toString()
    }

    private fun parseCommand(): MathNode {
        val name = readName()
        return when (name) {
            "frac", "dfrac", "tfrac", "cfrac" -> MathNode.Frac(parseArg(), parseArg())
            "binom" -> MathNode.Fenced("(", MathNode.Frac(parseArg(), parseArg()).let { MathNode.Row(listOf(it)) }, ")")
            "sqrt" -> {
                skipWs()
                val index = if (peek() == '[') {
                    i++
                    parseRow(stopAt = ']').also { if (peek() == ']') i++ }
                } else null
                MathNode.Sqrt(parseArg(), index)
            }
            "left" -> {
                val open = readDelimiter()
                val body = parseRow(stopAt = null)
                val close = if (src.startsWith("\\right", i)) { i += 6; readDelimiter() } else ""
                MathNode.Fenced(open, body, close)
            }
            "right" -> MathNode.Row(emptyList())
            "text", "mathrm", "textrm", "textbf", "mathbf", "operatorname", "mbox" -> MathNode.Word(readRawGroup())
            "overline", "bar" -> MathNode.Over(parseArg(), "‾")
            "vec", "overrightarrow" -> MathNode.Over(parseArg(), "→")
            "hat", "widehat" -> MathNode.Over(parseArg(), "^")
            "displaystyle", "textstyle", "limits", "nolimits", "big", "Big", "bigg", "Bigg" -> MathNode.Row(emptyList())
            in spaces -> MathNode.Space(spaces.getValue(name))
            in functions -> MathNode.Word(name)
            else -> {
                val sym = symbols[name]
                when {
                    sym == null -> MathNode.Word(name)
                    sym in greekLower -> MathNode.Glyph(sym, italic = true)
                    else -> MathNode.Glyph(sym, op = isOp(sym))
                }
            }
        }
    }
}

/** A piece of a message: plain text, inline maths, or display maths on its own line. */
sealed interface TextPart {
    data class Plain(val text: String) : TextPart
    data class Math(val latex: String, val display: Boolean) : TextPart
}

object MathText {
    private val delimiters = Regex("""\$\$(.+?)\$\$|\\\[(.+?)\\]|\\\((.+?)\\\)|\$([^$\n]+?)\$""", RegexOption.DOT_MATCHES_ALL)

    /** Splits text with $...$, $$...$$, \(...\) and \[...\] into parts. A lone price like "$5" stays text. */
    fun split(text: String): List<TextPart> {
        val parts = mutableListOf<TextPart>()
        var last = 0
        for (m in delimiters.findAll(text)) {
            if (m.range.first > last) parts += TextPart.Plain(text.substring(last, m.range.first))
            val (dd, db, ip, id) = m.destructured
            parts += when {
                dd.isNotEmpty() -> TextPart.Math(dd.trim(), display = true)
                db.isNotEmpty() -> TextPart.Math(db.trim(), display = true)
                ip.isNotEmpty() -> TextPart.Math(ip.trim(), display = false)
                else -> TextPart.Math(id.trim(), display = false)
            }
            last = m.range.last + 1
        }
        if (last < text.length) parts += TextPart.Plain(text.substring(last))
        return parts
    }

    fun hasMath(text: String) = delimiters.containsMatchIn(text)
}
