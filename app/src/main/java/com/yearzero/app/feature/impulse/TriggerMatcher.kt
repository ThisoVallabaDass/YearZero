package com.yearzero.app.feature.impulse

/**
 * Matches text against trigger words/phrases/domains entirely in memory (Architecture.md 4.4).
 * Whole words only ("sussex" does not match "sex video"), case-insensitive, and a second pass
 * undoes simple look-alike spellings (p0rn, pr0n, n00ds, $ex).
 */
class TriggerMatcher(phrases: Collection<String>) {
    private val regex: Regex? = phrases
        .map { it.trim().lowercase() }
        .filter { it.length >= 2 }
        .distinct()
        .sortedByDescending { it.length }
        .takeIf { it.isNotEmpty() }
        ?.joinToString("|") { phrase ->
            phrase.split(Regex("\\s+")).joinToString("[\\s._-]*") { Regex.escape(it) }
        }
        ?.let { Regex("(?<![\\p{L}\\p{N}])(?:$it)(?![\\p{L}\\p{N}])") }

    fun matches(text: CharSequence?): Boolean {
        val r = regex ?: return false
        if (text.isNullOrBlank()) return false
        val lower = text.toString().lowercase()
        return r.containsMatchIn(lower) || r.containsMatchIn(deLeet(lower))
    }

    private fun deLeet(s: String): String = buildString(s.length) {
        for (c in s) append(
            when (c) {
                '0' -> 'o'
                '1', '!' -> 'i'
                '3' -> 'e'
                '4', '@' -> 'a'
                '5', '$' -> 's'
                '7' -> 't'
                else -> c
            }
        )
    }
}

/** Built-in baseline; users add their own words in Discipline → Impulse Guardian. */
object BuiltInTriggers {
    val PHRASES: List<String> = listOf(
        // Words and phrases
        "porn", "porno", "pornography", "pr0n", "xxx", "nsfw", "nude", "nudes", "naked", "hentai",
        "erotic", "erotica", "milf", "boobs", "tits", "pussy", "blowjob", "handjob", "fap", "fapping",
        "sex video", "sex videos", "sex chat", "sex cam", "sexy video", "sexy videos", "xxx video",
        "desi sex", "leaked nudes", "onlyfans leak", "rule34", "rule 34", "r34", "camgirl", "cam girls",
        "strip chat", "adult video", "adult videos", "18+ video",
        // Sites (matched as words, so "pornhub.com" and "pornhub" both hit)
        "onlyfans", "pornhub", "xvideos", "xnxx", "xhamster", "redtube", "youporn", "brazzers",
        "spankbang", "eporner", "chaturbate", "stripchat", "bongacams", "livejasmin", "camsoda",
        "tube8", "beeg", "motherless", "fapello", "thothub", "erome", "hqporner", "porntrex"
    )
}
