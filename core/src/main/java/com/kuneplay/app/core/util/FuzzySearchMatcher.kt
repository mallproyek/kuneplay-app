package com.kuneplay.app.core.util

import java.text.Normalizer
import java.util.Locale

/**
 * Shared typo-tolerant, space-insensitive, diacritic-folding search matcher used by both
 * local 0ms catalog matching and online search result ranking.
 */
object FuzzySearchMatcher {

    private val COMBINING_MARKS_REGEX = Regex("\\p{Mn}+")
    private val NON_ALNUM_SPACE_REGEX = Regex("[^\\p{L}\\p{N}\\s]")
    private val NON_ALNUM_REGEX = Regex("[^\\p{L}\\p{N}]")
    private val MULTI_SPACE_REGEX = Regex("\\s+")

    /**
     * Folds accents/diacritics (e.g. "Eşref" -> "esref", "Amélie" -> "amelie"),
     * replaces punctuation with spaces, and collapses whitespace.
     */
    fun normalize(input: String): String {
        if (input.isBlank()) return ""
        val folded = foldDiacritics(input).lowercase(Locale.US)
        return folded
            .replace(NON_ALNUM_SPACE_REGEX, " ")
            .replace(MULTI_SPACE_REGEX, " ")
            .trim()
    }

    /**
     * Strips all whitespace and punctuation after diacritic folding
     * (e.g. "Breaking Bad" -> "breakingbad", "Spider-Man" -> "spiderman", "K.G.F" -> "kgf").
     */
    fun compact(input: String): String {
        if (input.isBlank()) return ""
        return foldDiacritics(input)
            .lowercase(Locale.US)
            .replace(NON_ALNUM_REGEX, "")
    }

    fun foldDiacritics(input: String): String {
        val replaced = input
            .replace('ı', 'i')
            .replace('İ', 'I')
            .replace('ø', 'o')
            .replace('Ø', 'O')
            .replace('ł', 'l')
            .replace('Ł', 'L')
            .replace('ß', 's')
        val decomposed = Normalizer.normalize(replaced, Normalizer.Form.NFD)
        return COMBINING_MARKS_REGEX.replace(decomposed, "")
    }

    /**
     * Optimal String Alignment (Damerau-Levenshtein) distance with early-exit bound [maxDistance].
     * Counts adjacent transpositions (e.g. "avngers", "knigt", "teh") as a single edit.
     * Returns [maxDistance + 1] immediately if the true distance exceeds [maxDistance].
     */
    fun damerauLevenshteinBounded(a: String, b: String, maxDistance: Int): Int {
        if (a == b) return 0
        val m = a.length
        val n = b.length
        if (kotlin.math.abs(m - n) > maxDistance) return maxDistance + 1
        if (m == 0) return n
        if (n == 0) return m

        var prevPrev = IntArray(n + 1)
        var prev = IntArray(n + 1) { it }
        var curr = IntArray(n + 1)

        for (i in 1..m) {
            curr[0] = i
            var rowMin = curr[0]
            val ai = a[i - 1]
            for (j in 1..n) {
                val bj = b[j - 1]
                val cost = if (ai == bj) 0 else 1
                var best = minOf(
                    prev[j] + 1,      // deletion
                    curr[j - 1] + 1,  // insertion
                    prev[j - 1] + cost // substitution
                )
                if (i > 1 && j > 1 && ai == b[j - 2] && a[i - 2] == bj) {
                    val trans = prevPrev[j - 2] + 1
                    if (trans < best) best = trans
                }
                curr[j] = best
                if (best < rowMin) rowMin = best
            }
            if (rowMin > maxDistance) return maxDistance + 1
            val tmp = prevPrev
            prevPrev = prev
            prev = curr
            curr = tmp
        }
        return prev[n]
    }

    fun maxEditsForLength(length: Int): Int = when {
        length <= 3 -> 0
        length <= 6 -> 1
        length <= 10 -> 2
        else -> 3
    }

    /**
     * Computes a relevance tier for [title] against [query]:
     * - 6: Exact normalized or space-collapsed match
     * - 5: Word-boundary prefix match ("dune: part two" for "dune")
     * - 4: Prefix match (normalized or compact)
     * - 3: Substring or all-tokens exact containment
     * - 2: Compact substring match ("spiderman" inside "amazing spider-man")
     * - 1: Typo-tolerant fuzzy match (Damerau-Levenshtein on tokens or compact title)
     * - 0: No match
     */
    fun matchTier(title: String, query: String): Int {
        val normQuery = normalize(query)
        val compactQuery = compact(query)
        if (normQuery.isEmpty() && compactQuery.isEmpty()) return 0

        val normTitle = normalize(title)
        val compactTitle = compact(title)
        if (normTitle.isEmpty() && compactTitle.isEmpty()) return 0

        if (normQuery.isNotEmpty() && normTitle == normQuery) return 6
        if (compactQuery.length >= 2 && compactTitle == compactQuery) return 6

        if (normQuery.isNotEmpty() && normTitle.startsWith("$normQuery ")) return 5
        if (normQuery.isNotEmpty() && normTitle.startsWith(normQuery)) return 4
        if (compactQuery.length >= 3 && compactTitle.startsWith(compactQuery)) return 4

        val queryTokens = normQuery.split(' ').filter { it.isNotBlank() }
        if (normQuery.isNotEmpty() && normTitle.contains(normQuery)) return 3
        if (queryTokens.isNotEmpty() && queryTokens.all { normTitle.contains(it) }) return 3

        if (compactQuery.length >= 4 && compactTitle.contains(compactQuery)) return 2

        // Fuzzy compact title or prefix match (handles "breakingbad", "brakingbad", "strangerthings", "interstelar")
        if (compactQuery.length >= 4) {
            val budget = maxEditsForLength(compactQuery.length)
            if (budget > 0) {
                if (damerauLevenshteinBounded(compactQuery, compactTitle, budget) <= budget) {
                    return 1
                }
                // Check against leading prefix of compact title (e.g. "bahubali" vs "baahubalithebeginning")
                if (compactTitle.length > compactQuery.length) {
                    val endMax = (compactQuery.length + budget).coerceAtMost(compactTitle.length)
                    val endMin = (compactQuery.length - budget).coerceAtLeast(3)
                    for (len in endMin..endMax) {
                        if (damerauLevenshteinBounded(compactQuery, compactTitle.substring(0, len), budget) <= budget) {
                            return 1
                        }
                    }
                }
            }
        }

        // Token-level fuzzy match (handles "braking bad", "the dark knigt", "jujutsu kisen")
        if (queryTokens.isNotEmpty()) {
            val titleTokens = normTitle.split(' ').filter { it.isNotBlank() }
            if (titleTokens.isNotEmpty()) {
                val allTokensFuzzyMatch = queryTokens.all { qTok ->
                    if (normTitle.contains(qTok)) {
                        true
                    } else {
                        val budget = maxEditsForLength(qTok.length)
                        if (budget <= 0) {
                            false
                        } else {
                            titleTokens.any { tTok ->
                                damerauLevenshteinBounded(qTok, tTok, budget) <= budget ||
                                    (tTok.length > qTok.length + 1 &&
                                        damerauLevenshteinBounded(qTok, tTok.substring(0, (qTok.length + 1).coerceAtMost(tTok.length)), budget) <= budget)
                            }
                        }
                    }
                }
                if (allTokensFuzzyMatch) return 1
            }
        }

        return 0
    }

    fun matches(title: String, query: String): Boolean {
        val compactQuery = compact(query)
        if (compactQuery.length < 2) return false
        return matchTier(title, query) > 0
    }
}
