package app.tutor.core.voice

import app.tutor.core.tutor.TutorLanguage

/** What the student wants, worked out from one spoken sentence. */
sealed interface VoiceIntent {
    data object Next : VoiceIntent
    data object Hint : VoiceIntent
    data object Check : VoiceIntent
    data object Repeat : VoiceIntent
    data object StopSpeaking : VoiceIntent
    data object HandsFreeOff : VoiceIntent
    data object OpenWhiteboard : VoiceIntent
    data object CloseWhiteboard : VoiceIntent
    data object NewChat : VoiceIntent
    data object ExplainWithTutor : VoiceIntent
    data class Choose(val index: Int) : VoiceIntent
    data class Answer(val value: String) : VoiceIntent
    data class Go(val place: Place) : VoiceIntent
    data class SwitchLanguage(val language: TutorLanguage) : VoiceIntent
    /** Not a command: a question or message for the tutor. */
    data class Ask(val text: String) : VoiceIntent
    /** Heard nothing usable. */
    data object Nothing : VoiceIntent

    enum class Place { HOME, TUTOR, PRACTICE, SETUP }
}

/** Where the student is, which changes how a short reply like "three" is read. */
enum class VoiceContext { TUTOR, QUIZ_OPTIONS, QUIZ_NUMBER, QUIZ_FEEDBACK, OTHER }

/**
 * Turns a transcript into a [VoiceIntent]. Works for English, Hindi (Devanagari) and Hinglish.
 * Commands only match short sentences, so "what is the next step?" still goes to the tutor.
 */
object VoiceCommands {
    private val filler = setOf(
        "please", "plz", "pls", "ok", "okay", "now", "the", "a", "an", "just", "can", "you", "could", "will",
        "karo", "kar", "kariye", "kijiye", "karke", "do", "de", "dijiye", "dikhao", "batao", "ji", "na", "zara", "jara", "abhi",
        "करो", "कर", "करिए", "कीजिए", "दो", "दीजिए", "दिखाओ", "बताओ", "जी", "ना", "ज़रा", "जरा", "अभी", "प्लीज",
        "hey", "tutor", "हे", "ट्यूटर",
    )

    private fun phrases(vararg p: String) = p.map { ph -> norm(ph).filter { it !in filler }.joinToString(" ") }.toSet()

    private val next = phrases(
        "next", "next question", "next one", "skip", "move on", "another question", "new question",
        "agla", "agla question", "agla sawal", "aage", "aage badho", "dusra question", "doosra sawal",
        "अगला", "अगला सवाल", "अगला प्रश्न", "आगे", "आगे बढ़ो", "दूसरा सवाल", "नेक्स्ट", "नेक्स्ट क्वेश्चन",
    )
    private val hint = phrases(
        "hint", "give me a hint", "a hint", "help", "help me", "clue", "i need a hint",
        "hint do", "madad", "madad karo", "help karo", "संकेत", "हिंट", "मदद", "हेल्प",
    )
    private val check = phrases(
        "check", "check answer", "check my answer", "submit", "done", "that's my answer", "final answer",
        "check karo", "jaanch", "jaancho", "submit karo", "चेक", "चेक करो", "जांचो", "जाँचो", "सबमिट",
    )
    private val repeat = phrases(
        "repeat", "say again", "say that again", "again", "repeat that", "read again", "read the question",
        "phir se", "fir se", "dobara", "dubara", "ek baar aur", "फिर से", "दोबारा", "दुबारा", "एक बार और", "रिपीट",
    )
    private val stop = phrases(
        "stop", "stop talking", "quiet", "be quiet", "enough", "shh", "pause",
        "ruko", "ruk jao", "bas", "chup", "chup raho", "रुको", "रुक जाओ", "बस", "चुप", "स्टॉप",
    )
    private val handsFreeOff = phrases(
        "stop listening", "hands free off", "turn off hands free", "voice off", "mic off", "goodbye", "bye",
        "sunna band karo", "band karo", "सुनना बंद करो", "बंद करो", "बाय",
    )
    private val openBoard = phrases(
        "open whiteboard", "show whiteboard", "whiteboard", "show the diagram", "draw it", "draw", "show me",
        "board dikhao", "whiteboard dikhao", "diagram dikhao", "draw karo", "बोर्ड", "व्हाइटबोर्ड", "बोर्ड दिखाओ", "चित्र दिखाओ",
    )
    private val closeBoard = phrases(
        "close whiteboard", "close", "close the board", "hide whiteboard", "board band karo", "बोर्ड बंद करो",
    )
    private val newChat = phrases("new chat", "start over", "new topic", "naya chat", "नई बात", "नया चैट")
    private val explain = phrases(
        "explain", "explain it", "explain this", "explain with tutor", "why", "samjhao", "samjha do", "kyun",
        "समझाओ", "समझा दो", "क्यों",
    )
    private val places = mapOf(
        VoiceIntent.Place.HOME to phrases("home", "go home", "go to home", "home page", "ghar", "होम", "होम पर जाओ"),
        VoiceIntent.Place.PRACTICE to phrases(
            "practice", "go to practice", "quiz", "start quiz", "start practice", "take a quiz", "test me",
            "quiz shuru karo", "practice shuru karo", "quiz lo", "प्रैक्टिस", "क्विज़", "क्विज", "अभ्यास", "क्विज़ शुरू करो",
        ),
        VoiceIntent.Place.TUTOR to phrases("tutor", "go to tutor", "open tutor", "chat", "ask tutor", "ट्यूटर खोलो"),
        VoiceIntent.Place.SETUP to phrases("settings", "ai model", "setup", "सेटिंग", "सेटिंग्स"),
    )
    private val languageWords = listOf(
        TutorLanguage.HINGLISH to listOf("hinglish", "हिंग्लिश"),
        TutorLanguage.HINDI to listOf("hindi", "हिंदी", "हिन्दी"),
        TutorLanguage.ENGLISH to listOf("english", "angrezi", "इंग्लिश", "अंग्रेजी", "अंग्रेज़ी"),
    )
    private val languageCue = setOf(
        "in", "mein", "me", "main", "में", "speak", "talk", "bolo", "बोलो", "explain", "samjhao", "समझाओ", "switch", "to", "language",
    )

    private val optionWords = mapOf(
        "a" to 0, "b" to 1, "c" to 2, "d" to 3, "bee" to 1, "be" to 1, "see" to 2, "sea" to 2, "dee" to 3, "ay" to 0,
        "first" to 0, "second" to 1, "third" to 2, "fourth" to 3, "one" to 0, "two" to 1, "three" to 2, "four" to 3,
        "pehla" to 0, "pahla" to 0, "doosra" to 1, "dusra" to 1, "teesra" to 2, "tisra" to 2, "chautha" to 3, "chotha" to 3,
        "ए" to 0, "बी" to 1, "सी" to 2, "डी" to 3, "पहला" to 0, "दूसरा" to 1, "तीसरा" to 2, "चौथा" to 3,
        "1" to 0, "2" to 1, "3" to 2, "4" to 3,
    )
    private val optionLead = setOf("option", "options", "choice", "answer", "ऑप्शन", "विकल्प", "jawab", "जवाब", "is", "hai", "है", "my", "mera", "मेरा", "number")

    fun parse(transcript: String, context: VoiceContext): VoiceIntent {
        val raw = cleanTranscript(transcript)
        if (raw.isBlank()) return VoiceIntent.Nothing
        val words = norm(raw)
        val core = words.filter { it !in filler }
        val key = core.joinToString(" ")
        val short = core.size <= 6

        if (short) {
            when (key) {
                in stop -> return VoiceIntent.StopSpeaking
                in handsFreeOff -> return VoiceIntent.HandsFreeOff
                in repeat -> return VoiceIntent.Repeat
            }
            languageSwitch(core)?.let { return VoiceIntent.SwitchLanguage(it) }
        }

        if (context == VoiceContext.QUIZ_OPTIONS || context == VoiceContext.QUIZ_NUMBER) {
            if (short) {
                when (key) {
                    in hint -> return VoiceIntent.Hint
                    in check -> return VoiceIntent.Check
                    in next -> return VoiceIntent.Next
                }
            }
            if (context == VoiceContext.QUIZ_OPTIONS) option(words.filter { it !in filler || it == "a" })?.let { return VoiceIntent.Choose(it) }
            if (context == VoiceContext.QUIZ_NUMBER) SpokenNumber.find(words)?.let { return VoiceIntent.Answer(it) }
        }
        if (context == VoiceContext.QUIZ_FEEDBACK && short) {
            when (key) {
                in next -> return VoiceIntent.Next
                in explain -> return VoiceIntent.ExplainWithTutor
            }
        }
        if (short) {
            for ((place, set) in places) if (key in set) return VoiceIntent.Go(place)
            if (context == VoiceContext.TUTOR) {
                when (key) {
                    in openBoard -> return VoiceIntent.OpenWhiteboard
                    in closeBoard -> return VoiceIntent.CloseWhiteboard
                    in newChat -> return VoiceIntent.NewChat
                }
            }
            if (context != VoiceContext.TUTOR && key in next) return VoiceIntent.Next
        }
        return if (context == VoiceContext.TUTOR || context == VoiceContext.OTHER) VoiceIntent.Ask(raw) else VoiceIntent.Nothing
    }

    private fun languageSwitch(core: List<String>): TutorLanguage? {
        for ((lang, names) in languageWords) {
            val hit = core.any { it in names }
            if (!hit) continue
            val rest = core.filter { it !in names }
            if (rest.isEmpty() || rest.all { it in languageCue }) return lang
        }
        return null
    }

    private fun option(core: List<String>): Int? {
        val rest = core.filter { it !in optionLead }
        if (rest.size == 1) return optionWords[rest[0]]
        // "option b", "b option", "the second one"
        if (rest.size == 2 && rest[1] in setOf("one", "wala", "वाला")) return optionWords[rest[0]]
        return null
    }

    /** Whisper marks noise as [BLANK_AUDIO], (music) and so on; drop those. */
    fun cleanTranscript(t: String): String =
        t.replace(Regex("""\[[^\]]*]|\([^)]*\)|\*[^*]*\*"""), " ").replace(Regex("\\s+"), " ").trim()

    internal fun norm(s: String): List<String> =
        s.lowercase()
            .replace("’", "'")
            .replace(Regex("""(?<!\d)[.,](?!\d)|[!?;:।"“”]"""), " ")
            .split(' ')
            .map { it.trim('\'', '-') }
            .filter { it.isNotBlank() }
}

/** Reads a spoken number: "minus three", "2.5", "तीन", "माइनस डेढ़"... Returns it as text the quiz can check. */
object SpokenNumber {
    private val units = mapOf(
        "zero" to 0, "oh" to 0, "one" to 1, "two" to 2, "three" to 3, "four" to 4, "five" to 5, "six" to 6, "seven" to 7,
        "eight" to 8, "nine" to 9, "ten" to 10, "eleven" to 11, "twelve" to 12, "thirteen" to 13, "fourteen" to 14,
        "fifteen" to 15, "sixteen" to 16, "seventeen" to 17, "eighteen" to 18, "nineteen" to 19, "twenty" to 20,
        "thirty" to 30, "forty" to 40, "fifty" to 50, "hundred" to 100,
        "shunya" to 0, "ek" to 1, "do" to 2, "teen" to 3, "char" to 4, "chaar" to 4, "paanch" to 5, "panch" to 5, "chhe" to 6, "che" to 6,
        "saat" to 7, "aath" to 8, "nau" to 9, "das" to 10, "gyarah" to 11, "barah" to 12, "baarah" to 12, "bees" to 20,
        "शून्य" to 0, "एक" to 1, "दो" to 2, "तीन" to 3, "चार" to 4, "पांच" to 5, "पाँच" to 5, "छह" to 6, "छः" to 6, "सात" to 7,
        "आठ" to 8, "नौ" to 9, "दस" to 10, "ग्यारह" to 11, "बारह" to 12, "तेरह" to 13, "चौदह" to 14, "पंद्रह" to 15,
        "सोलह" to 16, "सत्रह" to 17, "अठारह" to 18, "उन्नीस" to 19, "बीस" to 20,
    )
    private val minus = setOf("minus", "negative", "माइनस", "ऋण", "negative", "−", "-")
    private val halves = mapOf("half" to "0.5", "dedh" to "1.5", "dhai" to "2.5", "आधा" to "0.5", "डेढ़" to "1.5", "ढाई" to "2.5")
    private val point = setOf("point", "dot", "दशमलव", "पॉइंट")
    private val devanagariDigits = "०१२३४५६७८९"

    fun find(words: List<String>): String? {
        var negative = false
        val digits = StringBuilder()
        var seenPoint = false
        var any = false
        var i = 0
        while (i < words.size) {
            var w = words[i].map { c -> devanagariDigits.indexOf(c).let { if (it >= 0) '0' + it else c } }.joinToString("")
            if (w.startsWith("−") || (w.startsWith("-") && w.length > 1)) { negative = true; w = w.drop(1) }
            when {
                w in minus -> negative = true
                w in point -> { if (!seenPoint) { digits.append('.'); seenPoint = true } }
                w in halves && !any -> return (if (negative) "-" else "") + halves.getValue(w)
                w.toDoubleOrNull() != null -> { digits.append(w); any = true }
                w in units -> {
                    val v = units.getValue(w)
                    // "twenty five" -> 25
                    val nextUnit = words.getOrNull(i + 1)?.let { units[it] }
                    if (v in 20..90 && v % 10 == 0 && nextUnit != null && nextUnit in 1..9) { digits.append(v + nextUnit); i++ }
                    else digits.append(v)
                    any = true
                }
                any -> break
            }
            i++
        }
        if (!any) return null
        val s = digits.toString().trimEnd('.')
        return (if (negative) "-" else "") + s
    }
}
