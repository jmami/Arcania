package org.arcania.game

import java.text.Normalizer
import kotlin.math.max
import kotlin.math.min

/**
 * Tolerant comparison of a typed (or, later, spoken) answer with a title or an
 * artist: case, accents, punctuation, articles, "(Remastered 2011)", "feat. X"
 * and small typos do not count.
 */
object AnswerMatcher {

    private val diacritics = Regex("\\p{Mn}+")
    private val brackets = Regex("[(\\[{].*?[)\\]}]")
    // " - Remastered 2011", " - Live", " - Radio Edit"… after a dash.
    private val dashSuffix = Regex("\\s[-–—]\\s.*$")
    private val featuring = Regex("\\b(feat|ft|featuring)\\b\\.?.*$")
    private val nonWord = Regex("[^\\p{L}\\p{N}]+")
    val articles = setOf("the", "a", "an", "el", "la", "los", "las", "un", "una", "le", "les", "il", "lo")

    /** Lower case, no accents, no extras, words separated by single spaces. */
    fun normalize(text: String): String {
        var s = Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD).replace(diacritics, "")
        s = s.replace(brackets, " ").replace(dashSuffix, "").replace(featuring, "")
        s = s.replace("&", " and ").replace(nonWord, " ")
        val words = s.split(' ').filter { it.isNotBlank() }
        // Drop articles, unless the text is nothing but articles.
        val kept = words.filter { it !in articles }.ifEmpty { words }
        return kept.joinToString(" ")
    }

    /** Whether [guess] names [answer]. */
    fun matches(guess: String, answer: String): Boolean {
        val g = normalize(guess)
        val a = normalize(answer)
        if (g.isEmpty() || a.isEmpty()) return false
        if (g == a) return true
        val gs = g.replace(" ", "")
        val ast = a.replace(" ", "")
        if (gs == ast) return true
        if (similarity(gs, ast) >= 0.8) return true
        // A long enough part of the answer is fine ("Bohemian" for "Bohemian Rhapsody" is not).
        if (gs.length >= 4 && ast.contains(gs) && gs.length >= ast.length * 0.7) return true
        return false
    }

    /**
     * Whether a spoken [phrase] ("bohemian rhapsody de queen") contains [answer] somewhere,
     * allowing for small recognition errors.
     */
    fun mentions(phrase: String, answer: String): Boolean {
        if (matches(phrase, answer)) return true
        val words = normalize(phrase).split(' ').filter { it.isNotEmpty() }
        val target = normalize(answer).replace(" ", "")
        val size = normalize(answer).split(' ').count { it.isNotEmpty() }
        if (words.isEmpty() || target.isEmpty() || size == 0) return false
        // Every run of about as many words as the answer has.
        for (n in (size - 1).coerceAtLeast(1)..size + 1) {
            for (i in 0..words.size - n) {
                val run = words.subList(i, i + n).joinToString("")
                if (run == target || (target.length >= 4 && similarity(run, target) >= 0.8)) return true
            }
        }
        return false
    }

    /** [mentions] for any of the artists credited on the song. */
    fun mentionsArtist(phrase: String, artist: String?, others: List<String> = emptyList()): Boolean =
        artistNames(artist, others).any { mentions(phrase, it) }

    private fun artistNames(artist: String?, others: List<String>): List<String> =
        (listOfNotNull(artist) + others)
            .flatMap { name -> listOf(name) + name.split(Regex("\\s*(?:,|&|/|;| y | and | x | feat\\.? | ft\\.? )\\s*", RegexOption.IGNORE_CASE)) }
            .filter { it.isNotBlank() }
            .distinct()

    /** Whether [guess] names one of the artists credited on the song. */
    fun matchesArtist(guess: String, artist: String?, others: List<String> = emptyList()): Boolean {
        return artistNames(artist, others).any { matches(guess, it) }
    }

    /** 1 for equal strings, 0 for nothing in common (normalised Levenshtein distance). */
    fun similarity(a: String, b: String): Double {
        if (a == b) return 1.0
        val longest = max(a.length, b.length)
        if (longest == 0) return 1.0
        return 1.0 - levenshtein(a, b).toDouble() / longest
    }

    private fun levenshtein(a: String, b: String): Int {
        var prev = IntArray(b.length + 1) { it }
        var cur = IntArray(b.length + 1)
        for (i in 1..a.length) {
            cur[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                cur[j] = min(min(cur[j - 1] + 1, prev[j] + 1), prev[j - 1] + cost)
            }
            val t = prev; prev = cur; cur = t
        }
        return prev[b.length]
    }
}
