package org.arcania.game

import org.arcania.data.api.LyricLine
import org.arcania.data.api.StructuredLyrics
import kotlin.random.Random

/** The verses shown in a lyrics question. [startMs] is where the first one is sung, if known. */
data class LyricsClue(val lines: List<String>, val startMs: Long?)

/** Picks and masks the verses of a lyrics question. Pure, unit-tested. */
object LyricsQuiz {

    /** Verses on offer at most. */
    const val MAX_LINES = 6

    private const val MASK = "＿＿＿"

    // "[Chorus]", "(x2)", "Verse 1:", credits and other lines that are not sung.
    private val notSung = Regex(
        "^(\\[.*]|\\(.*\\)|(verse|verso|chorus|coro|estribillo|bridge|puente|intro|outro|pre-?chorus)\\b.*:?|.*(lyrics|letra|written by|escrita por).*)$",
        RegexOption.IGNORE_CASE,
    )

    fun initialLines(d: Difficulty): Int = if (d == Difficulty.EASY) 2 else 1

    /** Share of the points left with [shown] verses on screen, [initial] of them free. */
    fun multiplier(shown: Int, initial: Int): Float {
        val extra = (shown - initial).coerceAtLeast(0)
        return (1f - 0.2f * extra).coerceAtLeast(Scoring.MIN_MULTIPLIER)
    }

    fun sungLines(lines: List<LyricLine>): List<LyricLine> =
        lines.filter { it.value.isNotBlank() && !notSung.matches(it.value.trim()) }

    /**
     * Up to [MAX_LINES] consecutive verses with the title's words masked, or null when the
     * lyrics are too short. Easy questions start on a repeated verse (likely the chorus);
     * hard ones avoid repeated verses and the ones that give the title away.
     */
    fun pick(lyrics: StructuredLyrics, title: String, d: Difficulty, random: Random = Random): LyricsClue? {
        val lines = sungLines(lyrics.line)
        if (lines.size < MAX_LINES) return null
        val keys = lines.map { AnswerMatcher.normalize(it.value) }
        val counts = keys.groupingBy { it }.eachCount()
        val titleWords = titleWords(title)
        fun repeated(i: Int) = (counts[keys[i]] ?: 0) > 1
        val lineWords = lines.map { l -> word.findAll(l.value).map { key(it.value) }.toSet() }
        fun givesAway(i: Int) = titleWords.isNotEmpty() && titleWords.all { it in lineWords[i] }
        val starts = 0..lines.size - MAX_LINES
        val preferred = starts.filter { i ->
            when (d) {
                Difficulty.EASY -> repeated(i)
                Difficulty.NORMAL -> !givesAway(i)
                Difficulty.HARD, Difficulty.EXPERT ->
                    (i until i + 2).none { repeated(it) || givesAway(it) }
            }
        }
        val start = (preferred.ifEmpty { starts.toList() }).random(random)
        val chosen = lines.subList(start, start + MAX_LINES)
        return LyricsClue(
            lines = chosen.map { mask(it.value.trim(), titleWords) },
            startMs = chosen.first().start?.plus(lyrics.offset)?.takeIf { lyrics.synced },
        )
    }

    /** The title's meaningful words, normalised. */
    fun titleWords(title: String): Set<String> =
        word.findAll(title.replace(Regex("[(\\[{].*?[)\\]}]"), " ")).map { key(it.value) }
            .filter { it.length >= 3 && it !in AnswerMatcher.articles }.toSet()

    private val word = Regex("[\\p{L}\\p{N}']+")
    private fun key(token: String) = AnswerMatcher.normalize(token).replace(" ", "")

    /** Replaces the words of the title found in [line]. */
    fun mask(line: String, titleWords: Set<String>): String {
        if (titleWords.isEmpty()) return line
        return word.replace(line) { m -> if (key(m.value) in titleWords) MASK else m.value }
    }
}
