package app.tutor.core.tutor

import kotlinx.serialization.Serializable

@Serializable
enum class TutorLanguage(val label: String) {
    ENGLISH("English"),
    HINDI("हिन्दी"),
    HINGLISH("Hinglish"),
}

/**
 * Picks the reply language from what the student typed, so a student who switches to Hindi or
 * Hinglish mid-conversation gets answered the same way.
 */
object LanguageDetector {
    // Common romanised Hindi words. Two or more hits in a latin-script message means Hinglish.
    private val hinglishMarkers = setOf(
        "kya", "hai", "hain", "nahi", "nahin", "kaise", "kyun", "kyon", "mujhe", "samajh", "samjha",
        "samjhao", "batao", "bata", "kaun", "kab", "kahan", "aur", "lekin", "matlab", "accha", "acha",
        "theek", "thik", "yeh", "ye", "woh", "wo", "karo", "karna", "kar", "hota", "hoti", "kuch",
        "sawal", "jawab", "padhai", "bhi", "toh", "to", "mein", "ka", "ki", "ke", "se", "par", "ho",
    )
    private val strongMarkers = setOf(
        "kya", "hai", "nahi", "nahin", "kaise", "kyun", "kyon", "mujhe", "samajh", "samjhao", "batao",
        "matlab", "accha", "acha", "theek", "padhai", "sawal", "jawab", "karo", "hota",
    )

    fun detect(text: String, fallback: TutorLanguage = TutorLanguage.ENGLISH): TutorLanguage {
        val letters = text.filter { it.isLetter() }
        if (letters.isEmpty()) return fallback
        val devanagari = letters.count { it in 'ऀ'..'ॿ' }
        if (devanagari * 2 >= letters.length) return TutorLanguage.HINDI

        val words = text.lowercase().split(Regex("[^a-z]+")).filter { it.isNotEmpty() }
        val hits = words.count { it in hinglishMarkers }
        val strong = words.count { it in strongMarkers }
        return when {
            strong >= 1 && hits >= 2 -> TutorLanguage.HINGLISH
            words.size <= 3 && strong >= 1 -> TutorLanguage.HINGLISH
            else -> TutorLanguage.ENGLISH
        }
    }
}
