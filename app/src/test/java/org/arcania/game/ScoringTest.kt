package org.arcania.game

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class ScoringTest {

    @Test fun snippetMultiplierDecaysToMinimum() {
        // 10 s of music (8 paid) and 20 s to answer (worth 10): a budget of 18.
        assertEquals(1f, Scoring.snippetMultiplier(0, 0, 10_000, 20_000, 0), 0.001f)
        assertEquals(Scoring.MIN_MULTIPLIER, Scoring.snippetMultiplier(10_000, 20_000, 10_000, 20_000, 0), 0.001f)
        assertEquals(Scoring.MIN_MULTIPLIER, Scoring.snippetMultiplier(10_000, 99_000, 10_000, 20_000, 0), 0.001f)
    }

    @Test fun firstSecondsOfMusicAreFree() {
        assertEquals(1f, Scoring.snippetMultiplier(2_000, 0, 10_000, 20_000, 0), 0.001f)
        assertEquals(1f, Scoring.snippetMultiplier(1_000, 0, 1_000, 10_000, 0), 0.001f)
    }

    @Test fun musicCostsTwiceThinking() {
        val music = 1f - Scoring.snippetMultiplier(5_000, 0, 10_000, 20_000, 0)
        val think = 1f - Scoring.snippetMultiplier(2_000, 3_000, 10_000, 20_000, 0)
        assertEquals(music, think * 2, 0.001f)
    }

    @Test fun extensionsCostPoints() {
        assertEquals(0.75f, Scoring.snippetMultiplier(0, 0, 20_000, 20_000, 1), 0.001f)
        assertEquals(0.5625f, Scoring.snippetMultiplier(0, 0, 30_000, 20_000, 2), 0.001f)
    }

    @Test fun snippetStartStaysInsideTheSong() {
        val duration = 200_000L
        for (p in SnippetPosition.entries) for (r in listOf(0f, 0.5f, 1f)) {
            val start = Scoring.snippetStartMs(p, duration, 5_000, r)
            assertTrue("$p $r", start in 0..duration - 5_000)
        }
        assertEquals(0L, Scoring.snippetStartMs(SnippetPosition.START, duration, 5_000, 0.3f))
        // The end snippet keeps clear of the last seconds.
        assertTrue(Scoring.snippetStartMs(SnippetPosition.END, duration, 5_000, 0f) < duration - 5_000 - 8_000)
    }

    @Test fun slowmoRampsToNormalSpeed() {
        val d = Difficulty.NORMAL
        assertEquals(Scoring.slowmoStartSpeed(d), Scoring.slowmoSpeed(0, d), 0.001f)
        assertEquals(1f, Scoring.slowmoSpeed(Scoring.slowmoRampMs(d), d), 0.001f)
        assertEquals(1f, Scoring.slowmoSpeed(Scoring.slowmoRampMs(d) * 2, d), 0.001f)
        assertEquals(1f, Scoring.slowmoMultiplier(0, d), 0.001f)
        assertEquals(0.5f, Scoring.slowmoMultiplier(Scoring.slowmoRampMs(d), d), 0.001f)
        assertEquals(Scoring.MIN_MULTIPLIER, Scoring.slowmoMultiplier(Scoring.slowmoRampMs(d) + Scoring.SLOWMO_TAIL_MS, d), 0.001f)
    }

    @Test fun yearPointsByDistance() {
        assertEquals(10, Scoring.yearPoints(YearMode.CHOICES, 1984, 1984))
        assertEquals(0, Scoring.yearPoints(YearMode.CHOICES, 1985, 1984))
        assertEquals(15, Scoring.yearPoints(YearMode.DECADE_HINT, 1984, 1984))
        assertEquals(10, Scoring.yearPoints(YearMode.DECADE_HINT, 1983, 1984))
        assertEquals(5, Scoring.yearPoints(YearMode.DECADE_HINT, 1986, 1984))
        assertEquals(0, Scoring.yearPoints(YearMode.DECADE_HINT, 1987, 1984))
        assertEquals(20, Scoring.yearPoints(YearMode.FREE, 1984, 1984))
        assertEquals(5, Scoring.yearPoints(YearMode.FREE, 1979, 1984))
        assertEquals(0, Scoring.yearPoints(YearMode.FREE, 1978, 1984))
    }

    @Test fun yearChoicesContainTheAnswer() {
        repeat(200) { seed ->
            val actual = 1960 + seed % 66
            val choices = Scoring.yearChoices(actual, maxYear = 2026, random = Random(seed))
            assertEquals(4, choices.size)
            assertEquals(4, choices.toSet().size)
            assertTrue(actual in choices)
            assertTrue(choices.all { it <= 2026 })
            assertEquals(choices.sorted(), choices)
        }
    }

    @Test fun pointsRound() {
        assertEquals(7, Scoring.points(10, 0.65f))
        assertEquals(3, Scoring.points(10, 0.3f))
    }
}

class SnippetTimesTest {
    @org.junit.Test fun changesOneLevelOnly() {
        val t = SnippetTimes.DEFAULT.withMusic(Difficulty.NORMAL, 8).withAnswer(Difficulty.HARD, 25)
        org.junit.Assert.assertEquals(8_000L, t.musicMs(Difficulty.NORMAL))
        org.junit.Assert.assertEquals(10_000L, t.musicMs(Difficulty.EASY))
        org.junit.Assert.assertEquals(25_000L, t.answerMs(Difficulty.HARD))
        org.junit.Assert.assertEquals(Scoring.snippetMs(Difficulty.EXPERT), t.musicMs(Difficulty.EXPERT))
        // A broken saved list falls back to the defaults.
        org.junit.Assert.assertEquals(5_000L, SnippetTimes(music = emptyList()).musicMs(Difficulty.NORMAL))
    }
}
