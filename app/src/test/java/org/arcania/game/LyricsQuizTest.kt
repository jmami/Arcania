package org.arcania.game

import org.arcania.data.api.LyricLine
import org.arcania.data.api.StructuredLyrics
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class LyricsQuizTest {

    private fun lyrics(vararg lines: String, synced: Boolean = false) = StructuredLyrics(
        synced = synced,
        line = lines.mapIndexed { i, v -> LyricLine(if (synced) i * 4000L else null, v) },
    )

    private val song = lyrics(
        "[Verse 1]",
        "I walked along the empty road",
        "The night was cold and grey",
        "",
        "[Chorus]",
        "Don't stop me now",
        "I'm having such a good time",
        "Don't stop me now",
        "I'm having such a good time",
        "The lights went down",
        "And then the morning came",
        synced = true,
    )

    @Test fun masksTitleWords() {
        val words = LyricsQuiz.titleWords("Don't Stop Me Now (Remastered)")
        assertEquals(setOf("dont", "stop", "now"), words)
        assertEquals("＿＿＿ ＿＿＿ me ＿＿＿!", LyricsQuiz.mask("Don't stop me now!", words))
        assertEquals("Corazón ＿＿＿", LyricsQuiz.mask("Corazón partío", LyricsQuiz.titleWords("Partío")))
    }

    @Test fun dropsLinesThatAreNotSung() {
        val sung = LyricsQuiz.sungLines(song.line).map { it.value }
        assertFalse(sung.any { it.startsWith("[") || it.isBlank() })
        assertEquals(8, sung.size)
    }

    @Test fun picksConsecutiveMaskedVerses() {
        repeat(20) { seed ->
            val clue = LyricsQuiz.pick(song, "Don't Stop Me Now", Difficulty.NORMAL, Random(seed))!!
            assertEquals(LyricsQuiz.MAX_LINES, clue.lines.size)
            assertTrue(clue.lines.none { it.contains("stop", ignoreCase = true) })
            assertTrue(clue.startMs != null)
        }
    }

    @Test fun hardAvoidsTheChorus() {
        repeat(20) { seed ->
            val clue = LyricsQuiz.pick(song, "Don't Stop Me Now", Difficulty.HARD, Random(seed))!!
            assertFalse(clue.lines.first().contains("＿＿＿"))
        }
    }

    @Test fun shortLyricsAreRejected() {
        assertNull(LyricsQuiz.pick(lyrics("one", "two", "three"), "x", Difficulty.EASY))
    }

    @Test fun moreVersesCostPoints() {
        assertEquals(1f, LyricsQuiz.multiplier(1, 1), 0.001f)
        assertEquals(0.8f, LyricsQuiz.multiplier(2, 1), 0.001f)
        assertEquals(Scoring.MIN_MULTIPLIER, LyricsQuiz.multiplier(6, 1), 0.001f)
        assertEquals(1f, LyricsQuiz.multiplier(2, 2), 0.001f)
    }
}
