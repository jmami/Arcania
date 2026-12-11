package org.arcania.game

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AnswerMatcherTest {

    @Test fun normalizesExtras() {
        assertEquals("bohemian rhapsody", AnswerMatcher.normalize("Bohemian Rhapsody (Remastered 2011)"))
        assertEquals("cancion", AnswerMatcher.normalize("La Canción - Live at Wembley"))
        assertEquals("despacito", AnswerMatcher.normalize("Despacito feat. Justin Bieber"))
        assertEquals("the the", AnswerMatcher.normalize("The The"))
        assertEquals("bailando con lobos", AnswerMatcher.normalize("Bailando con lobos"))
    }

    @Test fun acceptsTyposAndAccents() {
        assertTrue(AnswerMatcher.matches("el alma al aire", "El alma al aire"))
        assertTrue(AnswerMatcher.matches("alma al aire", "El alma al aire"))
        assertTrue(AnswerMatcher.matches("bohemian rapsody", "Bohemian Rhapsody"))
        assertTrue(AnswerMatcher.matches("corazon partio", "Corazón partío"))
        assertTrue(AnswerMatcher.matches("rockdj", "Rock DJ"))
        assertTrue(AnswerMatcher.matches("too good at goodbye", "Too Good at Goodbyes"))
    }

    @Test fun rejectsWrongOrPartialAnswers() {
        assertFalse(AnswerMatcher.matches("bohemian", "Bohemian Rhapsody"))
        assertFalse(AnswerMatcher.matches("yesterday", "Let It Be"))
        assertFalse(AnswerMatcher.matches("", "Let It Be"))
        assertFalse(AnswerMatcher.matches("the", "The Final Countdown"))
    }

    @Test fun artistAcceptsAnyCredited() {
        assertTrue(AnswerMatcher.matchesArtist("alejandro sanz", "Alejandro Sanz"))
        assertTrue(AnswerMatcher.matchesArtist("shakira", "Shakira & Alejandro Sanz"))
        assertTrue(AnswerMatcher.matchesArtist("beatles", "The Beatles"))
        assertFalse(AnswerMatcher.matchesArtist("bieber", "Luis Fonsi", listOf("Justin Bieber")))
        assertTrue(AnswerMatcher.matchesArtist("justin bieber", "Luis Fonsi", listOf("Justin Bieber")))
        assertFalse(AnswerMatcher.matchesArtist("madonna", "Alejandro Sanz"))
    }

    @Test fun timelineFit() {
        val years = listOf(1975, 1990, 2005)
        assertTrue(Scoring.fitsTimeline(years, 0, 1960))
        assertTrue(Scoring.fitsTimeline(years, 0, 1975))
        assertFalse(Scoring.fitsTimeline(years, 0, 1980))
        assertTrue(Scoring.fitsTimeline(years, 2, 1999))
        assertTrue(Scoring.fitsTimeline(years, 3, 2020))
        assertFalse(Scoring.fitsTimeline(years, 3, 2000))
        assertTrue(Scoring.fitsTimeline(emptyList(), 0, 1984))
    }
}

class SpokenAnswerTest {
    @Test fun findsTheTitleInASentence() {
        assertTrue(AnswerMatcher.mentions("es bohemian rhapsody de queen", "Bohemian Rhapsody"))
        assertTrue(AnswerMatcher.mentions("creo que es el alma al aire", "El alma al aire"))
        assertTrue(AnswerMatcher.mentions("bohemian rapsodi", "Bohemian Rhapsody"))
        assertTrue(AnswerMatcher.mentionsArtist("es bohemian rhapsody de queen", "Queen"))
        assertTrue(AnswerMatcher.mentionsArtist("la de alejandro sanz", "Alejandro Sanz"))
        assertFalse(AnswerMatcher.mentions("ni idea", "Bohemian Rhapsody"))
        assertFalse(AnswerMatcher.mentionsArtist("es de madonna", "Queen"))
    }
}

class CoverScoringTest {
    @Test fun sharpensStepByStep() {
        val d = Difficulty.NORMAL
        assertTrue(Scoring.coverStep(0, d) == 1)
        assertTrue(Scoring.coverStep(Scoring.coverStepMs(d), d) == 2)
        assertTrue(Scoring.coverStep(Long.MAX_VALUE / 2, d) == Scoring.COVER_STEPS.lastIndex)
        assertTrue(Scoring.coverMultiplier(0, d) > 0.99f)
        assertTrue(Scoring.coverMultiplier(Scoring.coverStepMs(d) * 2, d) < Scoring.coverMultiplier(Scoring.coverStepMs(d), d))
        assertTrue(Scoring.coverMultiplier(Scoring.coverWindowMs(d), d) >= Scoring.MIN_MULTIPLIER)
    }
}
