package app.tutor.core.whiteboard

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * A whiteboard explanation: a sequence of steps, each with narration and shapes to draw.
 * Coordinates are on a 0..100 grid so the same scene renders on a phone or a 4K monitor.
 */
@Serializable
data class WhiteboardScene(
    val title: String = "",
    val steps: List<WhiteboardStep> = emptyList(),
)

@Serializable
data class WhiteboardStep(
    val say: String = "",
    val draw: List<Shape> = emptyList(),
)

@Serializable
enum class ShapeType {
    @SerialName("text") TEXT,
    @SerialName("line") LINE,
    @SerialName("arrow") ARROW,
    @SerialName("rect") RECT,
    @SerialName("circle") CIRCLE,
    @SerialName("point") POINT,
}

@Serializable
data class Shape(
    val type: ShapeType,
    val x: Double = 0.0,
    val y: Double = 0.0,
    val x2: Double? = null,
    val y2: Double? = null,
    val w: Double? = null,
    val h: Double? = null,
    val r: Double? = null,
    val text: String? = null,
    /** Named colour from the app theme: primary, accent, muted, good, bad. */
    val color: String? = null,
)

object WhiteboardParser {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    private val fence = Regex("```whiteboard\\s*(\\{.*?})\\s*```", RegexOption.DOT_MATCHES_ALL)

    /** Splits a tutor reply into the text to show and an optional whiteboard scene. */
    fun split(reply: String): Pair<String, WhiteboardScene?> {
        val match = fence.find(reply) ?: return reply.trim() to null
        val text = reply.removeRange(match.range).trim()
        return text to parse(match.groupValues[1])
    }

    /** Parses scene JSON; returns null instead of throwing, and drops shapes off the grid. */
    fun parse(raw: String): WhiteboardScene? = runCatching {
        val scene = json.decodeFromString(WhiteboardScene.serializer(), raw)
        scene.copy(
            steps = scene.steps.take(MAX_STEPS).map { step ->
                step.copy(draw = step.draw.filter { it.onGrid() }.take(MAX_SHAPES_PER_STEP))
            },
        ).takeIf { it.steps.isNotEmpty() }
    }.getOrNull()

    private fun Shape.onGrid(): Boolean {
        fun ok(v: Double?) = v == null || v in -5.0..105.0
        return ok(x) && ok(y) && ok(x2) && ok(y2)
    }

    const val MAX_STEPS = 6
    const val MAX_SHAPES_PER_STEP = 12
}

/**
 * GBNF grammar for llama.cpp that forces the model to emit a valid [WhiteboardScene].
 * Small models drift off-format without it; with it, every output parses.
 */
object WhiteboardGrammar {
    val GBNF: String = """
root      ::= "{" ws "\"title\"" ws ":" ws string ws "," ws "\"steps\"" ws ":" ws "[" ws step (ws "," ws step){0,5} ws "]" ws "}"
step      ::= "{" ws "\"say\"" ws ":" ws string ws "," ws "\"draw\"" ws ":" ws "[" ws (shape (ws "," ws shape){0,11})? ws "]" ws "}"
shape     ::= "{" ws "\"type\"" ws ":" ws shapetype (ws "," ws kv){0,9} ws "}"
shapetype ::= "\"text\"" | "\"line\"" | "\"arrow\"" | "\"rect\"" | "\"circle\"" | "\"point\""
kv        ::= numkey ws ":" ws number | strkey ws ":" ws string
numkey    ::= "\"x\"" | "\"y\"" | "\"x2\"" | "\"y2\"" | "\"w\"" | "\"h\"" | "\"r\""
strkey    ::= "\"text\"" | "\"color\""
number    ::= "-"? [0-9] [0-9]? [0-9]? ("." [0-9] [0-9]?)?
string    ::= "\"" ( [^"\\\x7F\x00-\x1F] | "\\" ["\\/bfnrt] ){0,200} "\""
ws        ::= [ \t\n]{0,2}
""".trim()
}
