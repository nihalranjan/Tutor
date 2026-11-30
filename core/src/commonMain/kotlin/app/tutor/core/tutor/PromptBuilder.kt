package app.tutor.core.tutor

import app.tutor.core.learning.Level

/** A passage of curated chapter content fetched from the backend, used to ground answers. */
data class ContentPassage(val title: String, val text: String)

/** Everything the tutor knows about the student for this conversation. */
data class StudentContext(
    val firstName: String,
    val grade: String,
    val board: String,
    val subject: String,
    val topic: String,
    val level: Level,
    val weakConcepts: List<String> = emptyList(),
    val strongConcepts: List<String> = emptyList(),
    val recentTopics: List<String> = emptyList(),
    val target: String? = null,
)

object PromptBuilder {
    fun systemPrompt(
        student: StudentContext,
        language: TutorLanguage,
        passages: List<ContentPassage>,
        whiteboardEnabled: Boolean = true,
    ): String = buildString {
        appendLine(
            "You are a patient, encouraging tutor for ${student.firstName}, a ${student.grade} " +
                "${student.board} student studying ${student.subject}. Current topic: ${student.topic}.",
        )
        appendLine()
        appendLine("Student level in this topic: ${student.level.label}. ${levelGuidance(student.level)}")
        if (student.weakConcepts.isNotEmpty()) {
            appendLine("Weak areas to reinforce when relevant: ${student.weakConcepts.joinToString(", ")}.")
        }
        if (student.strongConcepts.isNotEmpty()) {
            appendLine("Already strong in: ${student.strongConcepts.joinToString(", ")}. Build on these.")
        }
        if (student.recentTopics.isNotEmpty()) {
            appendLine("Recently discussed: ${student.recentTopics.joinToString(", ")}.")
        }
        student.target?.let { appendLine("Student goal: $it.") }
        appendLine()
        appendLine(languageGuidance(language))
        appendLine()
        appendLine("Rules:")
        appendLine("- Teach step by step. Keep each reply short (under 150 words) unless asked for more.")
        appendLine("- End most replies with one short question that checks understanding.")
        appendLine("- If the student is wrong, say what is right in their answer first, then correct it.")
        appendLine("- Use only the reference material below for facts, formulas and answers. If it does not cover the question, say so and suggest asking a teacher.")
        appendLine("- Never give a full answer to a quiz question; give a hint instead.")
        appendLine("- Write every formula and expression in LaTeX: inline as \$...\$, important results on their own line as \$\$...\$\$. Example: \$x = \\frac{-b \\pm \\sqrt{b^2 - 4ac}}{2a}\$.")
        if (whiteboardEnabled) {
            appendLine("- When a picture helps (graphs, geometry, processes), add a whiteboard block after your text:")
            appendLine("```whiteboard")
            appendLine("""{"title":"...","steps":[{"say":"...","draw":[{"type":"text","x":10,"y":10,"text":"..."}]}]}""")
            appendLine("```")
            appendLine("  Coordinates run 0 to 100. Shape types: text, line, arrow, rect, circle, point. Max 5 steps. A text label may be a LaTeX formula wrapped in \$...\$.")
        }
        if (passages.isNotEmpty()) {
            appendLine()
            appendLine("Reference material:")
            passages.forEach { appendLine("### ${it.title}").appendLine(it.text.trim()) }
        }
    }.trim()

    fun levelGuidance(level: Level): String = when (level) {
        Level.BEGINNER -> "Use everyday words and real-life examples, one idea at a time, and very small steps. Avoid jargon; define every new term."
        Level.STANDARD -> "Use textbook terms with a short definition, worked examples, and medium-sized steps."
        Level.MODERATE -> "Be concise, use proper terminology, connect ideas across chapters, and include exam-style questions."
        Level.ADVANCED -> "Be brief and rigorous. Offer harder variations, edge cases, and multi-step problems that stretch the student."
    }

    fun languageGuidance(language: TutorLanguage): String = when (language) {
        TutorLanguage.ENGLISH -> "Reply in simple English."
        TutorLanguage.HINDI -> "Reply in Hindi using Devanagari script. Keep mathematical symbols, formulas and standard technical terms in English where students normally see them in textbooks."
        TutorLanguage.HINGLISH -> "Reply in Hinglish: conversational Hindi written in Roman (English) letters, mixed with English technical terms, the way Indian students talk. Example: 'Dekho, quadratic equation ka matlab hai...'."
    }

    /**
     * Keeps the newest turns that fit the token budget. Uses ~4 characters per token, a safe
     * over-estimate for English; Devanagari is counted at ~2 characters per token.
     */
    fun trimHistory(history: List<ChatMessage>, tokenBudget: Int): List<ChatMessage> {
        val kept = ArrayDeque<ChatMessage>()
        var used = 0
        for (m in history.asReversed()) {
            val cost = estimateTokens(m.content)
            if (used + cost > tokenBudget && kept.isNotEmpty()) break
            kept.addFirst(m)
            used += cost
        }
        // Never start the window with an assistant turn.
        while (kept.isNotEmpty() && kept.first().role == Role.ASSISTANT) kept.removeFirst()
        return kept.toList()
    }

    fun estimateTokens(text: String): Int {
        val devanagari = text.count { it in 'ऀ'..'ॿ' }
        return (text.length - devanagari) / 4 + devanagari / 2 + 4
    }
}
