package org.arcania.game

import kotlinx.serialization.Serializable

/*
 * Music quiz: configuration. Everything here is plain data, saved as JSON so the
 * last setup is there next time.
 */

/** The kinds of challenge a round can use. */
@Serializable
enum class Challenge {
    SNIPPET, SLOWMO, YEAR, LYRICS, TIMELINE, COVER;

    /** Whether the answer is a title (an album for covers) and an artist, judged, typed or spoken. */
    val namesTheSong: Boolean get() = this == SNIPPET || this == SLOWMO || this == LYRICS || this == COVER

    /** Whether the round uses difficulty levels. */
    val hasDifficulty: Boolean get() = namesTheSong
}

/** Where a snippet is taken from. */
@Serializable
enum class SnippetPosition { START, MIDDLE, END, RANDOM }

@Serializable
enum class Difficulty { EASY, NORMAL, HARD, EXPERT }

/** How the year is asked: four options, the decade as a hint ("198X"), or no help. */
@Serializable
enum class YearMode { CHOICES, DECADE_HINT, FREE }

/**
 * TURNS: each song goes to one team, in rotation.
 * OPEN: every team listens at once and whoever gets it first scores.
 * BUZZER: like OPEN, with a button per team on screen; whoever presses first answers,
 * and a team that misses is out for that song.
 */
@Serializable
enum class TurnMode { TURNS, OPEN, BUZZER }

/** How title and artist answers are checked: by a person, or typed and compared. */
@Serializable
enum class AnswerMode { JUDGE, TYPED, VOICE }

@Serializable
data class Team(val name: String, val emoji: String, val color: Long)

@Serializable
data class RoundConfig(
    val challenge: Challenge,
    /** Songs per team in [TurnMode.TURNS], songs in total in [TurnMode.OPEN]. */
    val songs: Int = 3,
    val difficulty: Difficulty = Difficulty.NORMAL,
    val position: SnippetPosition = SnippetPosition.RANDOM,
    val yearMode: YearMode = YearMode.DECADE_HINT,
    /** Slow motion like a slowed-down tape (pitch drops too) rather than time-stretched. */
    val tape: Boolean = true,
    val answer: AnswerMode = AnswerMode.JUDGE,
    /** Timeline: seconds of music the team can hear (pausing keeps what is left). */
    val listenSeconds: Int = 30,
    /** Timeline: seconds to place the card once the music is over. */
    val answerSeconds: Int = 20,
    /**
     * Timeline: steals each team has in the round (0 = no stealing). After a team places
     * its card, the others may steal by naming title, artist and year.
     */
    val steals: Int = 0,
    /**
     * Rounds that name the song, taking turns: seconds the team whose turn it is has to
     * itself before the others' buzzers wake up to steal it (0 = no stealing).
     */
    val stealAfterSeconds: Int = 0,
)

@Serializable
data class SongFilter(
    /** Library (music folder) ids; empty = every library. */
    val folders: Set<String> = emptySet(),
    /** Decades as their first year (1980); empty = any. */
    val decades: Set<Int> = emptySet(),
    /** Genres; empty = any. */
    val genres: Set<String> = emptySet(),
    val starredOnly: Boolean = false,
    /** Only songs tagged with MusicBrainz, whose year and credits are more reliable. */
    val musicBrainzOnly: Boolean = false,
    /** Prefer songs already played or starred, so they are more likely to be known. */
    val knownFirst: Boolean = true,
)

@Serializable
data class GameConfig(
    val teams: List<Team> = DEFAULT_TEAMS.take(2),
    val turnMode: TurnMode = TurnMode.TURNS,
    val filter: SongFilter = SongFilter(),
    val rounds: List<RoundConfig> = Presets.CLASSIC,
    /** Lock the game to landscape: the phone lies on the table between the teams. */
    val landscape: Boolean = false,
    /** Snippet rounds: seconds of music and to answer at each difficulty. */
    val snippetTimes: SnippetTimes = SnippetTimes(),
) {
    /** Whether the others may steal the current team's song in [round]. */
    fun stealsSnippets(round: RoundConfig): Boolean =
        turnMode == TurnMode.TURNS && round.challenge.namesTheSong && round.stealAfterSeconds > 0 && teams.size > 1

    /** Whether [round] gives each song to one team in turn (a timeline is always personal). */
    fun takesTurns(round: RoundConfig): Boolean =
        turnMode == TurnMode.TURNS || round.challenge == Challenge.TIMELINE

    /** Songs a round needs. */
    fun songsIn(round: RoundConfig): Int =
        if (takesTurns(round)) round.songs * teams.size.coerceAtLeast(1) else round.songs

    val hasTimeline: Boolean get() = rounds.any { it.challenge == Challenge.TIMELINE }

    /** Every song of the game, including each team's first timeline card. */
    val totalSongs: Int get() = rounds.sumOf { songsIn(it) } + if (hasTimeline) teams.size else 0
}

/** Snippet seconds per difficulty, in [Difficulty] order: the music, then the time to answer. */
@Serializable
data class SnippetTimes(
    val music: List<Int> = listOf(10, 5, 2, 1),
    val answer: List<Int> = listOf(30, 20, 15, 10),
) {
    fun musicMs(d: Difficulty): Long = music.getOrElse(d.ordinal) { DEFAULT.music[d.ordinal] } * 1000L
    fun answerMs(d: Difficulty): Long = answer.getOrElse(d.ordinal) { DEFAULT.answer[d.ordinal] } * 1000L

    fun withMusic(d: Difficulty, seconds: Int) = copy(music = List(4) { if (it == d.ordinal) seconds else musicMs(Difficulty.entries[it]).toInt() / 1000 })
    fun withAnswer(d: Difficulty, seconds: Int) = copy(answer = List(4) { if (it == d.ordinal) seconds else answerMs(Difficulty.entries[it]).toInt() / 1000 })

    companion object {
        val DEFAULT = SnippetTimes()
    }
}

/** Up to four teams: two buzzers on each short side of a phone lying on the table. */
const val MAX_TEAMS = 4

val TEAM_COLORS = listOf(
    0xFFF472B6, 0xFF60A5FA, 0xFF34D399, 0xFFF59E0B, 0xFFA78BFA, 0xFFF87171,
)

val TEAM_EMOJIS = listOf("🦊", "🐙", "🦖", "🐝", "🦄", "🐸", "🐼", "🦉", "🐯", "🐧", "🤘", "🎸")

val DEFAULT_TEAMS = listOf(
    Team("Zorros", "🦊", TEAM_COLORS[0]),
    Team("Pulpos", "🐙", TEAM_COLORS[1]),
    Team("Dinos", "🦖", TEAM_COLORS[2]),
    Team("Abejas", "🐝", TEAM_COLORS[3]),
    Team("Unicornios", "🦄", TEAM_COLORS[4]),
    Team("Ranas", "🐸", TEAM_COLORS[5]),
)

/** A set of rounds saved under a name. */
@Serializable
data class RoundTemplate(val name: String, val rounds: List<RoundConfig>)

object Presets {
    val CLASSIC = listOf(
        RoundConfig(Challenge.SNIPPET, songs = 2, difficulty = Difficulty.NORMAL, position = SnippetPosition.START),
        RoundConfig(Challenge.YEAR, songs = 2, yearMode = YearMode.DECADE_HINT),
        RoundConfig(Challenge.COVER, songs = 1, difficulty = Difficulty.NORMAL),
        RoundConfig(Challenge.SLOWMO, songs = 2, difficulty = Difficulty.NORMAL),
        RoundConfig(Challenge.SNIPPET, songs = 2, difficulty = Difficulty.HARD, position = SnippetPosition.RANDOM),
    )
    val QUICK = listOf(
        RoundConfig(Challenge.SNIPPET, songs = 2, difficulty = Difficulty.EASY, position = SnippetPosition.START),
        RoundConfig(Challenge.YEAR, songs = 1, yearMode = YearMode.CHOICES),
    )
    val HITSTER = listOf(
        RoundConfig(Challenge.TIMELINE, songs = 3),
        RoundConfig(Challenge.LYRICS, songs = 1, difficulty = Difficulty.NORMAL),
        RoundConfig(Challenge.TIMELINE, songs = 3),
    )
    val EXPERT = listOf(
        RoundConfig(Challenge.SNIPPET, songs = 3, difficulty = Difficulty.EXPERT, position = SnippetPosition.RANDOM),
        RoundConfig(Challenge.SLOWMO, songs = 2, difficulty = Difficulty.EXPERT),
        RoundConfig(Challenge.YEAR, songs = 3, yearMode = YearMode.FREE),
        RoundConfig(Challenge.SNIPPET, songs = 2, difficulty = Difficulty.EXPERT, position = SnippetPosition.END),
    )
}
