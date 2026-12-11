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
