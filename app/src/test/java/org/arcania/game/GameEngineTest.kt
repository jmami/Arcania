package org.arcania.game

import org.arcania.data.api.Song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GameEngineTest {

    private fun songs(n: Int) = List(n) { Song(id = "s$it", title = "Song $it", year = 1980 + it) }

    private val teams = DEFAULT_TEAMS.take(3)
    private val config = GameConfig(
        teams = teams,
        rounds = listOf(RoundConfig(Challenge.SNIPPET, songs = 2), RoundConfig(Challenge.YEAR, songs = 1)),
    )

    @Test fun dealsSongsPerTeamInTurns() {
        val s = GameEngine.start(config, songs(12))
        assertEquals(listOf(6, 3), s.songs.map { it.size })
        assertEquals(3, s.spares.size)
        assertEquals(9, config.totalSongs)
    }

    @Test fun openModeUsesSongCountAsIs() {
        val open = config.copy(turnMode = TurnMode.OPEN)
        val s = GameEngine.start(open, songs(10))
        assertEquals(listOf(2, 1), s.songs.map { it.size })
        assertNull(s.team)
        assertEquals(listOf(0, 1, 2), s.answering)
    }

    @Test fun turnsRotateAndRoundsStartWithAnotherTeam() {
        var s = GameEngine.beginRound(GameEngine.start(config, songs(9)))
        val order = mutableListOf<Int?>()
        repeat(6) {
            order += s.team
            s = GameEngine.beginTurn(s)
            s = GameEngine.reveal(s)
            s = GameEngine.award(s, emptyMap())
        }
        assertEquals(listOf(0, 1, 2, 0, 1, 2), order)
        assertEquals(Phase.RoundEnd, s.phase)
        s = GameEngine.beginRound(GameEngine.nextRound(s))
        assertEquals(1, s.team)
    }

    @Test fun awardsAddUpAndGameEnds() {
        val small = config.copy(teams = teams.take(2))
        var s = GameEngine.start(small, songs(6))
        fun play(awards: Map<Int, Int>) {
            if (s.phase == Phase.RoundIntro) s = GameEngine.beginRound(s)
            s = GameEngine.beginTurn(s)
            s = GameEngine.reveal(s, multiplier = 0.5f)
            s = GameEngine.award(s, awards)
        }
        play(mapOf(0 to 10)); play(mapOf(1 to 5)); play(mapOf(0 to 3, 1 to 0)); play(emptyMap())
        assertEquals(Phase.RoundEnd, s.phase)
        s = GameEngine.nextRound(s)
        play(mapOf(1 to 15)); play(emptyMap())
        assertEquals(Phase.GameOver, s.phase)
        assertEquals(listOf(13, 20), s.scores)
        assertEquals(listOf(1, 0), s.standings)
        assertEquals(6, s.log.size)
        assertTrue(s.log[2].awards == mapOf(0 to 3))
    }

    @Test fun replaceSongUsesSpares() {
        var s = GameEngine.beginRound(GameEngine.start(config, songs(10)))
        val before = s.song
        s = GameEngine.replaceSong(GameEngine.beginTurn(s))!!
        assertEquals("s9", s.song.id)
        assertTrue(s.song != before)
        assertEquals(Phase.Ready, s.phase)
        assertNull(GameEngine.replaceSong(s))
    }

    @Test fun nextSongCrossesRounds() {
        var s = GameEngine.beginRound(GameEngine.start(config.copy(teams = teams.take(1)), songs(3)))
        assertEquals("s1", s.nextSong?.id)
        s = GameEngine.award(GameEngine.reveal(GameEngine.beginTurn(s)), emptyMap())
        assertEquals("s2", s.nextSong?.id)
    }
}

class TimelineEngineTest {
    private fun song(id: Int, year: Int) = Song(id = "s$id", title = "Song $id", year = year)

    @Test fun startersAndPlacement() {
        val config = GameConfig(
            teams = DEFAULT_TEAMS.take(2),
            turnMode = TurnMode.OPEN,
            rounds = listOf(RoundConfig(Challenge.TIMELINE, songs = 1)),
        )
        // A timeline is personal even when everyone plays at once.
        assertEquals(2 + 2, config.totalSongs)
        var s = GameEngine.start(config, listOf(song(0, 1980), song(1, 2000), song(2, 1990), song(3, 1970)))
        assertEquals(listOf(listOf("s0"), listOf("s1")), s.timelines.map { l -> l.map { it.id } })
        s = GameEngine.beginTurn(GameEngine.beginRound(s))
        assertEquals(0, s.team)
        // 1990 after 1980: fits.
        s = GameEngine.place(s, 1)
        val reveal = s.phase as Phase.Reveal
        assertTrue(reveal.fits)
        s = GameEngine.addToTimeline(s, 0, s.song)
        assertEquals(listOf(1980, 1990), s.timelines[0].map { it.year })
        s = GameEngine.award(s, mapOf(0 to Scoring.TIMELINE_POINTS))
        assertEquals(1, s.team)
        // 1970 after 2000: wrong.
        s = GameEngine.place(GameEngine.beginTurn(s), 1)
        assertTrue(!(s.phase as Phase.Reveal).fits)
    }
}

class StealTest {
    private fun song(id: String, year: Int) = org.arcania.data.api.Song(id = id, title = id, year = year, duration = 200)

    @Test fun stealsAreSpentAndRefilledEachRound() {
        val config = GameConfig(
            teams = DEFAULT_TEAMS.take(2),
            rounds = listOf(RoundConfig(Challenge.TIMELINE, songs = 1, steals = 2)),
        )
        var s = GameEngine.start(config, listOf(listOf(song("a", 1990), song("b", 2000))), listOf(song("s1", 1980), song("s2", 1985)), emptyList())
        s = GameEngine.beginRound(s)
        org.junit.Assert.assertEquals(listOf(2, 2), s.steals)
        val active = s.team!!
        org.junit.Assert.assertNull(GameEngine.spendSteal(s, active))
        val other = 1 - active
        s = GameEngine.spendSteal(s, other)!!
        org.junit.Assert.assertEquals(1, s.steals[other])
        s = GameEngine.beginTurn(s)
        s = GameEngine.place(s, null, listOf(other))
        val r = s.phase as Phase.Reveal
        org.junit.Assert.assertFalse(r.fits)
        org.junit.Assert.assertEquals(listOf(other), r.stealers)
    }

    @Test fun mostAnswersWinTheSteal() {
        org.junit.Assert.assertEquals(2, Scoring.stealWinner(mapOf(1 to 2, 2 to 3)))
        org.junit.Assert.assertNull(Scoring.stealWinner(mapOf(1 to 2, 2 to 2)))
        org.junit.Assert.assertNull(Scoring.stealWinner(mapOf(1 to 0)))
        org.junit.Assert.assertNull(Scoring.stealWinner(emptyMap()))
    }
}
