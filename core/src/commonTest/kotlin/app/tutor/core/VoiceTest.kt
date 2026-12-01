package app.tutor.core

import app.tutor.core.tutor.TutorLanguage
import app.tutor.core.voice.Endpointer
import app.tutor.core.voice.SpokenText
import app.tutor.core.voice.VoiceCommands
import app.tutor.core.voice.VoiceContext
import app.tutor.core.voice.VoiceIntent
import kotlin.math.PI
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class VoiceTest {
    private fun p(t: String, c: VoiceContext) = VoiceCommands.parse(t, c)

    @Test fun quizCommandsInThreeLanguages() {
        assertEquals(VoiceIntent.Next, p("Next question, please.", VoiceContext.QUIZ_OPTIONS))
        assertEquals(VoiceIntent.Next, p("Agla sawal", VoiceContext.QUIZ_NUMBER))
        assertEquals(VoiceIntent.Next, p("अगला सवाल।", VoiceContext.QUIZ_NUMBER))
        assertEquals(VoiceIntent.Hint, p("hint do", VoiceContext.QUIZ_NUMBER))
        assertEquals(VoiceIntent.Hint, p("संकेत दो", VoiceContext.QUIZ_OPTIONS))
        assertEquals(VoiceIntent.Check, p("Check my answer.", VoiceContext.QUIZ_NUMBER))
        assertEquals(VoiceIntent.Repeat, p("phir se", VoiceContext.QUIZ_OPTIONS))
    }

    @Test fun optionsAndNumbers() {
        assertEquals(VoiceIntent.Choose(1), p("Option B.", VoiceContext.QUIZ_OPTIONS))
        assertEquals(VoiceIntent.Choose(0), p("a", VoiceContext.QUIZ_OPTIONS))
        assertEquals(VoiceIntent.Choose(2), p("third one", VoiceContext.QUIZ_OPTIONS))
        assertEquals(VoiceIntent.Choose(3), p("विकल्प डी", VoiceContext.QUIZ_OPTIONS))
        assertEquals(VoiceIntent.Answer("3"), p("My answer is three.", VoiceContext.QUIZ_NUMBER))
        assertEquals(VoiceIntent.Answer("-1.5"), p("minus 1.5", VoiceContext.QUIZ_NUMBER))
        assertEquals(VoiceIntent.Answer("-1.5"), p("माइनस डेढ़", VoiceContext.QUIZ_NUMBER))
        assertEquals(VoiceIntent.Answer("25"), p("twenty five", VoiceContext.QUIZ_NUMBER))
        assertEquals(VoiceIntent.Answer("4"), p("जवाब ४ है", VoiceContext.QUIZ_NUMBER))
    }

    @Test fun tutorQuestionsAreNotMistakenForCommands() {
        assertIs<VoiceIntent.Ask>(p("What is the next step after finding the discriminant?", VoiceContext.TUTOR))
        assertIs<VoiceIntent.Ask>(p("Discriminant kya hota hai?", VoiceContext.TUTOR))
        assertEquals(VoiceIntent.OpenWhiteboard, p("Board dikhao", VoiceContext.TUTOR))
        assertEquals(VoiceIntent.Go(VoiceIntent.Place.PRACTICE), p("Start quiz", VoiceContext.TUTOR))
        assertEquals(VoiceIntent.SwitchLanguage(TutorLanguage.HINDI), p("Hindi mein samjhao", VoiceContext.TUTOR))
        assertEquals(VoiceIntent.SwitchLanguage(TutorLanguage.HINGLISH), p("Hinglish", VoiceContext.TUTOR))
        assertEquals(VoiceIntent.StopSpeaking, p("ruko", VoiceContext.TUTOR))
        assertEquals(VoiceIntent.Nothing, p("[BLANK_AUDIO]", VoiceContext.TUTOR))
    }

    @Test fun mathIsReadLikeATeacher() {
        assertEquals(
            "Solve x squared minus 5 x plus 6 equals 0.",
            SpokenText.forSpeech("Solve \$x^2 - 5x + 6 = 0\$.", TutorLanguage.ENGLISH),
        )
        val formula = SpokenText.speakMath("x = \\frac{-b \\pm \\sqrt{b^2 - 4ac}}{2a}", hindi = false)
        assertTrue("the square root of b squared minus 4 a c" in formula, formula)
        assertTrue("over 2 a" in formula, formula)
        assertEquals("b का वर्ग माइनस 4 a c", SpokenText.speakMath("b^2 - 4ac", hindi = true))
        assertEquals("3 over 2", SpokenText.speakMath("\\frac{3}{2}", hindi = false))
    }

    @Test fun speechDropsMarkdownAndWhiteboard() {
        val s = SpokenText.forSpeech("**Dekho**, yeh simple hai.\n• \$D > 0\$: do roots\n```whiteboard\n{\"title\":\"x\"}\n```", TutorLanguage.HINGLISH)
        assertTrue("whiteboard" !in s && "**" !in s && "•" !in s, s)
        assertTrue("D is greater than 0" in s, s)
        assertEquals(2, SpokenText.sentences("Pehla. Doosra?").size)
    }

    @Test fun endpointerFindsStartAndEndOfSpeech() {
        val ep = Endpointer()
        val frame = 480 // 30 ms
        fun silence() = FloatArray(frame) { 0.002f * sin(it.toFloat()) }
        fun speech(t: Int) = FloatArray(frame) { 0.2f * sin(2 * PI * 220 * (t * frame + it) / 16000).toFloat() }
        val events = mutableListOf<Endpointer.Event>()
        repeat(20) { ep.feed(silence())?.let(events::add) }
        repeat(40) { ep.feed(speech(it))?.let(events::add) }
        repeat(40) { ep.feed(silence())?.let { e -> events.add(e) } }
        assertEquals(listOf(Endpointer.Event.STARTED, Endpointer.Event.ENDED), events.distinct())
        val seconds = ep.utterance().size / 16000f
        assertTrue(seconds in 1.2f..2.5f, "utterance $seconds s")
    }

    @Test fun endpointerTimesOutWhenNobodySpeaks() {
        val ep = Endpointer(noSpeechTimeoutMs = 1000)
        var e: Endpointer.Event? = null
        repeat(60) { if (e == null) e = ep.feed(FloatArray(480)) }
        assertEquals(Endpointer.Event.TIMEOUT, e)
    }

    @Test fun streamingSpeechWaitsForWholeSentences() {
        val t = "Dekho, D = 2.5 hai. Formula \$x = \\frac{1}{2}.\$ hai"
        // Speak "Dekho, D = 2.5 hai." now; the maths sentence is not finished yet.
        assertEquals("Dekho, D = 2.5 hai.".length, SpokenText.speakableLength(t))
        assertEquals(0, SpokenText.speakableLength("Still writing"))
        val board = "Done. ```whiteboard\n{\"title\": \"a. b\"} "
        assertEquals("Done.".length, SpokenText.speakableLength(board))
    }
}
