package org.arcania.game

import org.arcania.data.api.Song

/*
 * Music quiz: the flow of a game as immutable state plus pure transitions.
 * Timers, audio and screens live elsewhere; this only knows whose turn it is,
 * which song is up and how many points everybody has.
 */

sealed interface Phase {
    /** The card that introduces a round and its rules. */
    data object RoundIntro : Phase
    /** A turn is up: shows whose it is and waits for "play". */
    data object Ready : Phase
    /** The song is playing and the teams are guessing. */
    data object Question : Phase
    /** The answer is shown; the judge awards points. */
    data class Reveal(
        /** Share of the title/artist points still on offer when the answer was called. */
        val multiplier: Float = 1f,
        /** Year rounds: each team's guess. */
        val yearGuesses: Map<Int, Int> = emptyMap(),
    ) : Phase
    /** Standings between rounds. */
    data object RoundEnd : Phase
    data object GameOver : Phase
}

data class TurnResult(val round: Int, val song: Song, val team: Int?, val awards: Map<Int, Int>)

data class GameState(
    val config: GameConfig,
    /** The songs of each round, in order. */
    val songs: List<List<Song>>,
    /** Songs held back to replace one that cannot be used. */
    val spares: List<Song> = emptyList(),
    val round: Int = 0,
    val turn: Int = 0,
    val phase: Phase = Phase.RoundIntro,
    val scores: List<Int> = List(config.teams.size) { 0 },
    val log: List<TurnResult> = emptyList(),
) {
    val roundConfig: RoundConfig get() = config.rounds[round]
    val roundSongs: List<Song> get() = songs[round]
    val song: Song get() = roundSongs[turn]
    val isLastRound: Boolean get() = round == config.rounds.lastIndex

    /** The team whose turn it is, or null when every team plays at once. */
    val team: Int?
        get() = if (config.turnMode == TurnMode.OPEN || config.teams.isEmpty()) null
        // Each round starts with a different team so nobody always goes first.
        else (turn + round) % config.teams.size

    /** Teams that answer the current turn: the one whose turn it is, or all of them. */
    val answering: List<Int>
        get() = team?.let { listOf(it) } ?: config.teams.indices.toList()

    /** Team indices ordered by score, best first. */
    val standings: List<Int>
        get() = config.teams.indices.sortedByDescending { scores[it] }

    /** The next song after this turn, to preload it. */
    val nextSong: Song?
        get() = roundSongs.getOrNull(turn + 1) ?: songs.getOrNull(round + 1)?.firstOrNull()
}

object GameEngine {

    /** Deals [pool] into the rounds of [config]; whatever is left becomes spares. */
    fun start(config: GameConfig, pool: List<Song>): GameState {
        require(config.rounds.isNotEmpty()) { "No rounds" }
        var rest = pool
        val rounds = config.rounds.map { r ->
            val n = config.songsIn(r)
            rest.take(n).also { rest = rest.drop(n) }
        }
        require(rounds.all { it.isNotEmpty() }) { "Not enough songs" }
        return GameState(config, rounds, spares = rest)
    }

    fun beginRound(s: GameState): GameState {
        check(s.phase == Phase.RoundIntro)
        return s.copy(phase = Phase.Ready, turn = 0)
    }

    fun beginTurn(s: GameState): GameState {
        check(s.phase == Phase.Ready)
        return s.copy(phase = Phase.Question)
    }

    fun reveal(s: GameState, multiplier: Float = 1f, yearGuesses: Map<Int, Int> = emptyMap()): GameState {
        check(s.phase == Phase.Question)
        return s.copy(phase = Phase.Reveal(multiplier, yearGuesses))
    }

    /** Closes the turn with [awards] (team -> points) and moves on. */
    fun award(s: GameState, awards: Map<Int, Int>): GameState {
        check(s.phase is Phase.Reveal)
        val scores = s.scores.mapIndexed { i, v -> v + (awards[i] ?: 0) }
        val log = s.log + TurnResult(s.round, s.song, s.team, awards.filterValues { it != 0 })
        val next = s.copy(scores = scores, log = log)
        return when {
            s.turn < s.roundSongs.lastIndex -> next.copy(turn = s.turn + 1, phase = Phase.Ready)
            s.isLastRound -> next.copy(phase = Phase.GameOver)
            else -> next.copy(phase = Phase.RoundEnd)
        }
    }

    fun nextRound(s: GameState): GameState {
        check(s.phase == Phase.RoundEnd)
        return s.copy(round = s.round + 1, turn = 0, phase = Phase.RoundIntro)
    }

    /**
     * Swaps the current song for a spare (it would not load, everybody knows it, its
     * year is wrong…). The turn starts again. Returns null when there are no spares.
     */
    fun replaceSong(s: GameState): GameState? {
        val spare = s.spares.firstOrNull() ?: return null
        val round = s.roundSongs.toMutableList().also { it[s.turn] = spare }
        val songs = s.songs.toMutableList().also { it[s.round] = round }
        return s.copy(songs = songs, spares = s.spares.drop(1), phase = Phase.Ready)
    }

    /** Ends the game now (the remaining turns are skipped). */
    fun finish(s: GameState): GameState = s.copy(phase = Phase.GameOver)
}
