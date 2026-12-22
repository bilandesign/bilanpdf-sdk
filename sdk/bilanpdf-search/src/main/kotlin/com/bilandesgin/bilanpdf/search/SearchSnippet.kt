package com.bilandesgin.bilanpdf.search

import java.util.Locale

/** Builds a short excerpt around the first query token found in [text]. */
object SearchSnippet {

    private val whitespace = Regex("\\s+")

    fun around(text: String, query: String, maxLength: Int = 80): String {
        require(maxLength > 0) { "maxLength must be positive" }

        val clean = text.replace(whitespace, " ").trim()
        if (clean.isEmpty()) return ""

        val tokens = TextNormalizer.normalize(query)
            .split(' ')
            .filter { it.isNotBlank() }
        if (tokens.isEmpty()) return clean.take(maxLength)

        val lower = clean.lowercase(Locale.ROOT)
        val hit = tokens.asSequence()
            .map { lower.indexOf(it) }
            .filter { it >= 0 }
            .minOrNull() ?: return clean.take(maxLength)

        if (clean.length <= maxLength) return clean

        val start = (hit - maxLength / 3)
            .coerceIn(0, (clean.length - maxLength).coerceAtLeast(0))
        val end = (start + maxLength).coerceAtMost(clean.length)

        return buildString {
            if (start > 0) append('…')
            append(clean, start, end)
            if (end < clean.length) append('…')
        }
    }
}
