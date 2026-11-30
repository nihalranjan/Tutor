package app.tutor.core.tutor

import app.tutor.core.model.ChatFormat

enum class Role { SYSTEM, USER, ASSISTANT }

data class ChatMessage(val role: Role, val content: String)

/** Turns a conversation into the raw prompt string a model was trained on. */
object ChatTemplate {
    fun render(format: ChatFormat, messages: List<ChatMessage>): String = when (format) {
        ChatFormat.CHATML_QWEN3 -> chatMl(messages)
        ChatFormat.GEMMA -> gemma(messages)
    }

    private fun chatMl(messages: List<ChatMessage>) = buildString {
        for (m in messages) {
            val role = when (m.role) {
                Role.SYSTEM -> "system"
                Role.USER -> "user"
                Role.ASSISTANT -> "assistant"
            }
            append("<|im_start|>").append(role).append('\n').append(m.content).append("<|im_end|>\n")
        }
        // An empty think block switches Qwen3 to direct answers: faster, which matters on phones.
        append("<|im_start|>assistant\n<think>\n\n</think>\n\n")
    }

    /** Gemma has no system role: the system text is prefixed to the first user turn. */
    private fun gemma(messages: List<ChatMessage>) = buildString {
        val system = messages.filter { it.role == Role.SYSTEM }.joinToString("\n\n") { it.content }
        var systemPending = system.isNotEmpty()
        for (m in messages.filter { it.role != Role.SYSTEM }) {
            val role = if (m.role == Role.USER) "user" else "model"
            append("<start_of_turn>").append(role).append('\n')
            if (systemPending && m.role == Role.USER) {
                append(system).append("\n\n")
                systemPending = false
            }
            append(m.content).append("<end_of_turn>\n")
        }
        append("<start_of_turn>model\n")
    }
}
