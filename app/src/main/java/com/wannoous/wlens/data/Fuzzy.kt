package com.wannoous.wlens.data

/** Typo-tolerant matching so search still finds text that OCR read with a slip or two. */
object Fuzzy {
    /** True when a and b differ by at most one insertion, deletion, substitution or adjacent swap. */
    fun within1(a: String, b: String): Boolean {
        if (a == b) return true
        val la = a.length; val lb = b.length
        if (kotlin.math.abs(la - lb) > 1) return false
        var i = 0
        while (i < la && i < lb && a[i] == b[i]) i++
        if (i == la || i == lb) return true // one is a prefix of the other, length differs by 1
        // substitution
        if (la == lb && a.substring(i + 1) == b.substring(i + 1)) return true
        // adjacent swap
        if (la == lb && i + 1 < la && a[i] == b[i + 1] && a[i + 1] == b[i] && a.substring(i + 2) == b.substring(i + 2)) return true
        // deletion / insertion
        if (la == lb + 1 && a.substring(i + 1) == b.substring(i)) return true
        if (lb == la + 1 && b.substring(i + 1) == a.substring(i)) return true
        return false
    }

    /**
     * Does [word] start with [token], allowing one slip? Tokens under 4 chars must match exactly
     * (too many false hits otherwise).
     */
    fun wordMatches(token: String, word: String): Boolean {
        if (word.startsWith(token)) return true
        if (token.length < 4) return false
        val n = token.length
        for (len in intArrayOf(n - 1, n, n + 1)) {
            if (len in 1..word.length && within1(token, word.substring(0, len))) return true
        }
        return false
    }

    /** All tokens must each match some word of [normText]. Both inputs are already normalized. */
    fun matchesAll(tokens: List<String>, normText: String): Boolean {
        if (tokens.isEmpty()) return false
        val words = normText.split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() }
        return tokens.all { t -> words.any { w -> wordMatches(t, w) } }
    }
}
