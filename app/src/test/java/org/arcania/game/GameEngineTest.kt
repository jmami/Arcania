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
