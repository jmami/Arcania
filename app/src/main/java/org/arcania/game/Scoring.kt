package org.arcania.game

import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.random.Random

/** Timings and points of every challenge. Pure functions, unit-tested. */
object Scoring {
    const val TITLE_POINTS = 10
    const val ARTIST_POINTS = 5

    /** Multiplier left when the time is up: a late answer still earns something. */
    const val MIN_MULTIPLIER = 0.3f

    /** Each "play more" of a snippet keeps this share of the points. */
    const val EXTENSION_PENALTY = 0.75f

    // ---------------------------------------------------------------- snippet

    /** Default snippet length; games can change it in [GameConfig.snippetTimes]. */
    fun snippetMs(d: Difficulty): Long = SnippetTimes.DEFAULT.musicMs(d)

    /** Time to answer once the snippet is over. */
    fun answerMs(d: Difficulty): Long = SnippetTimes.DEFAULT.answerMs(d)

    /** Where the snippet starts, for a song of [durationMs]. [random] in 0..1 is used for RANDOM. */
    fun snippetStartMs(position: SnippetPosition, durationMs: Long, lengthMs: Long, random: Float): Long {
        val latest = (durationMs - lengthMs - 1_000).coerceAtLeast(0)
        val start = when (position) {
            SnippetPosition.START -> 0L
            SnippetPosition.MIDDLE -> (durationMs * 0.45).toLong()
            // Clear of the fade-out most songs end with.
            SnippetPosition.END -> durationMs - lengthMs - (durationMs * 0.08).toLong().coerceIn(8_000, 20_000)
            SnippetPosition.RANDOM -> (durationMs * (0.1f + 0.7f * random)).toLong()
        }
        return start.coerceIn(0, latest)
    }

    /** Seconds of music that are free: the first ones are needed to tell anything at all. */
    const val SNIPPET_FREE_MUSIC_MS = 2_000L

    /**
     * Share of the points still on offer after hearing [heardMs] of the piece and thinking
     * for [thinkMs] (time with no music). Each second of music past [SNIPPET_FREE_MUSIC_MS]
     * costs twice what a second of thinking does. Hearing all the [musicMs] on offer and using
     * all the [answerMs] leaves [MIN_MULTIPLIER]; every extra listen cuts it by [EXTENSION_PENALTY].
     */
    fun snippetMultiplier(heardMs: Long, thinkMs: Long, musicMs: Long, answerMs: Long, extensions: Int): Float {
        val paidMusic = (heardMs - SNIPPET_FREE_MUSIC_MS).coerceAtLeast(0)
        val budget = ((musicMs - SNIPPET_FREE_MUSIC_MS).coerceAtLeast(0) + answerMs / 2f).coerceAtLeast(1f)
        val spent = ((paidMusic + thinkMs.coerceAtLeast(0) / 2f) / budget).coerceIn(0f, 1f)
        val timeShare = 1f - (1f - MIN_MULTIPLIER) * spent
        return timeShare * EXTENSION_PENALTY.pow(extensions)
    }

    // ---------------------------------------------------------------- slow motion

    fun slowmoStartSpeed(d: Difficulty): Float = when (d) {
        Difficulty.EASY -> 0.6f
        Difficulty.NORMAL -> 0.45f
        Difficulty.HARD -> 0.3f
        Difficulty.EXPERT -> 0.2f
    }

    /** How long the speed takes to reach normal. */
    fun slowmoRampMs(d: Difficulty): Long = when (d) {
        Difficulty.EASY -> 20_000
        Difficulty.NORMAL -> 30_000
        Difficulty.HARD -> 40_000
        Difficulty.EXPERT -> 45_000
    }

    /** Extra time at normal speed before the answer is revealed. */
    const val SLOWMO_TAIL_MS = 15_000L

    fun slowmoSpeed(elapsedMs: Long, d: Difficulty): Float {
        val start = slowmoStartSpeed(d)
        val progress = (elapsedMs.toFloat() / slowmoRampMs(d)).coerceIn(0f, 1f)
        return start + (1f - start) * progress
    }

    /** 1 at the slowest, 0.5 at normal speed, [MIN_MULTIPLIER] at the end of the tail. */
    fun slowmoMultiplier(elapsedMs: Long, d: Difficulty): Float {
        val ramp = slowmoRampMs(d)
        return if (elapsedMs <= ramp) {
            1f - 0.5f * (elapsedMs.toFloat() / ramp).coerceIn(0f, 1f)
        } else {
            val tail = ((elapsedMs - ramp).toFloat() / SLOWMO_TAIL_MS).coerceIn(0f, 1f)
            0.5f - (0.5f - MIN_MULTIPLIER) * tail
        }
    }

    // ---------------------------------------------------------------- year

    /** Points for guessing [guess] when the song is from [actual]. */
    fun yearPoints(mode: YearMode, guess: Int, actual: Int): Int {
        val off = abs(guess - actual)
        return when (mode) {
            YearMode.CHOICES -> if (off == 0) 10 else 0
            YearMode.DECADE_HINT -> when (off) { 0 -> 15; 1 -> 10; 2 -> 5; else -> 0 }
            YearMode.FREE -> when (off) { 0 -> 20; 1 -> 15; 2 -> 10; in 3..5 -> 5; else -> 0 }
        }
    }

    /** Four years in order, [actual] among them, none after [maxYear]. */
    fun yearChoices(actual: Int, maxYear: Int, random: Random = Random): List<Int> {
        val picks = linkedSetOf(actual)
        // Spread the decoys: one close, two further away, either side of the real year.
        val bands = listOf(1..3, 4..8, 9..15)
        var guard = 0
        while (picks.size < 4 && guard++ < 100) {
            val band = bands[(picks.size - 1).coerceAtMost(bands.lastIndex)]
            val offset = band.random(random) * (if (random.nextBoolean()) 1 else -1)
            val year = actual + offset
            if (year <= maxYear && year >= 1900) picks += year
        }
        var fill = 1
        while (picks.size < 4) { picks += actual - fill++ }
        return picks.sorted()
    }

    // ---------------------------------------------------------------- steals

    /**
     * Timeline steals: the team that named most of title, artist and year ([correct]: team ->
     * how many of the three) takes the card; nobody on a tie or with none right.
     */
    fun stealWinner(correct: Map<Int, Int>): Int? {
        val best = correct.values.maxOrNull() ?: return null
        if (best <= 0) return null
        return correct.filterValues { it == best }.keys.singleOrNull()
    }

    // ---------------------------------------------------------------- pixelated cover

    /** Cover sharpness steps, as pixels across: the last one is the cover as it is. */
    val COVER_STEPS = listOf(5, 8, 12, 18, 28, 44, 0)

    fun coverFirstStep(d: Difficulty): Int = when (d) {
        Difficulty.EASY -> 2
        Difficulty.NORMAL -> 1
        Difficulty.HARD, Difficulty.EXPERT -> 0
    }

    /** How long each step lasts before the cover gets sharper. */
    fun coverStepMs(d: Difficulty): Long = when (d) {
        Difficulty.EASY -> 4_000
        Difficulty.NORMAL -> 5_000
        Difficulty.HARD -> 5_000
        Difficulty.EXPERT -> 3_500
    }

    /** The step on screen [elapsedMs] after the start. */
    fun coverStep(elapsedMs: Long, d: Difficulty): Int =
        (coverFirstStep(d) + (elapsedMs / coverStepMs(d)).toInt()).coerceAtMost(COVER_STEPS.lastIndex)

    /** Total time: every step, then a while with the full cover. */
    fun coverWindowMs(d: Difficulty): Long = (COVER_STEPS.lastIndex - coverFirstStep(d) + 2) * coverStepMs(d)

    fun coverMultiplier(elapsedMs: Long, d: Difficulty): Float {
        val steps = coverStep(elapsedMs, d) - coverFirstStep(d)
        val time = (elapsedMs.toFloat() / coverWindowMs(d)).coerceIn(0f, 1f)
        return (1f - 0.12f * steps - 0.1f * time).coerceAtLeast(MIN_MULTIPLIER)
    }

    // ---------------------------------------------------------------- timeline

    const val TIMELINE_POINTS = 10
    /** Placed right and also named the title and artist. */
    const val TIMELINE_BONUS = 5

    /**
     * Whether a song from [year] belongs in [slot] of a timeline whose cards have
     * [years] in order (slot 0 = before the first card). Equal years fit either side.
     */
    fun fitsTimeline(years: List<Int>, slot: Int, year: Int): Boolean {
        val lower = years.getOrNull(slot - 1) ?: Int.MIN_VALUE
        val upper = years.getOrNull(slot) ?: Int.MAX_VALUE
        return year in lower..upper
    }

    // ---------------------------------------------------------------- general

    fun points(base: Int, multiplier: Float): Int = (base * multiplier).roundToInt()

    private fun Float.pow(n: Int): Float { var r = 1f; repeat(n) { r *= this }; return r }
}
