package com.bolform.app.domain.extractor

import kotlin.math.max
import kotlin.math.min

data class MatchResult(
    val matchedOption: String?,
    val score: Double,
    val needsReview: Boolean,
    val reason: String? = null
)

/**
 * Stage 5: Matches dropdown/choice values against FormProfile options using
 * Levenshtein + Jaro-Winkler + phonetic similarity.
 * Flags uncertain matches (0.65 - 0.85) for user review.
 */
object ChoiceMatcher {

    private const val UNCERTAIN_LOWER = 0.65
    private const val CONFIDENT_THRESHOLD = 0.85

    fun matchChoice(input: String, options: List<String>): MatchResult {
        if (input.isBlank() || options.isEmpty()) {
            return MatchResult(null, 0.0, false)
        }

        val cleanInput = input.trim().lowercase()

        // Exact match
        for (opt in options) {
            if (opt.trim().lowercase() == cleanInput) {
                return MatchResult(opt, 1.0, false)
            }
        }

        var bestOption: String? = null
        var bestScore = 0.0

        for (opt in options) {
            val cleanOpt = opt.trim().lowercase()

            val levScore = levenshteinSimilarity(cleanInput, cleanOpt)
            val jwScore = jaroWinklerSimilarity(cleanInput, cleanOpt)
            val phoneticScore = if (phoneticCode(cleanInput) == phoneticCode(cleanOpt)) 0.15 else 0.0

            val combined = (0.5 * levScore) + (0.35 * jwScore) + phoneticScore
            val finalScore = min(1.0, combined)

            if (finalScore > bestScore) {
                bestScore = finalScore
                bestOption = opt
            }
        }

        return when {
            bestScore >= CONFIDENT_THRESHOLD -> MatchResult(bestOption, bestScore, false)
            bestScore >= UNCERTAIN_LOWER -> MatchResult(
                bestOption,
                bestScore,
                needsReview = true,
                reason = "Fuzzy match with ${(bestScore * 100).toInt()}% confidence. Worker verification required."
            )
            else -> MatchResult(null, bestScore, false)
        }
    }

    fun levenshteinSimilarity(s1: String, s2: String): Double {
        if (s1 == s2) return 1.0
        val len1 = s1.length
        val len2 = s2.length
        if (len1 == 0 || len2 == 0) return 0.0

        val dp = Array(len1 + 1) { IntArray(len2 + 1) }
        for (i in 0..len1) dp[i][0] = i
        for (j in 0..len2) dp[0][j] = j

        for (i in 1..len1) {
            for (j in 1..len2) {
                val cost = if (s1[i - 1] == s2[j - 1]) 0 else 1
                dp[i][j] = min(
                    dp[i - 1][j] + 1,
                    min(dp[i][j - 1] + 1, dp[i - 1][j - 1] + cost)
                )
            }
        }

        val maxLen = max(len1, len2)
        val dist = dp[len1][len2]
        return 1.0 - (dist.toDouble() / maxLen.toDouble())
    }

    fun jaroWinklerSimilarity(s1: String, s2: String): Double {
        if (s1 == s2) return 1.0
        val len1 = s1.length
        val len2 = s2.length
        if (len1 == 0 || len2 == 0) return 0.0

        val matchDistance = max(len1, len2) / 2 - 1
        val s1Matches = BooleanArray(len1)
        val s2Matches = BooleanArray(len2)
        var matches = 0

        for (i in 0 until len1) {
            val start = max(0, i - matchDistance)
            val end = min(i + matchDistance + 1, len2)
            for (j in start until end) {
                if (s2Matches[j]) continue
                if (s1[i] != s2[j]) continue
                s1Matches[i] = true
                s2Matches[j] = true
                matches++
                break
            }
        }

        if (matches == 0) return 0.0

        var transpositions = 0
        var k = 0
        for (i in 0 until len1) {
            if (!s1Matches[i]) continue
            while (!s2Matches[k]) k++
            if (s1[i] != s2[k]) transpositions++
            k++
        }

        val m = matches.toDouble()
        val jaro = ((m / len1) + (m / len2) + ((m - transpositions / 2.0) / m)) / 3.0

        // Winkler prefix bonus (up to 4 matching initial chars)
        var prefix = 0
        for (i in 0 until min(4, min(len1, len2))) {
            if (s1[i] == s2[i]) prefix++ else break
        }

        return jaro + (0.1 * prefix * (1.0 - jaro))
    }

    private fun phoneticCode(input: String): String {
        // Simplified phonetic key for Hindi/English medical words
        return input.lowercase()
            .replace(Regex("[aeiouy\\s]"), "")
            .replace("ph", "f")
            .replace("gh", "g")
            .replace("kh", "k")
            .replace("dh", "d")
            .replace("th", "t")
            .replace("sh", "s")
            .take(4)
    }
}
