package com.bilandesign.bilanpdf.search

/**
 * Builds a short excerpt around the first query token found in [text].
 *
 * Matching uses the same [TextNormalizer] rules as indexing (Arabic
 * diacritics/alef/ya/ta-marbuta, Latin diacritics, NFKC and case folding),
 * while the returned excerpt preserves the original characters and spacing
 * of [text].
 */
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

        val normalized = normalizeWithOffsets(clean)
        val hit = tokens.asSequence()
            .map { normalized.text.indexOf(it) }
            .filter { it >= 0 }
            .minOrNull() ?: return clean.take(maxLength)

        if (clean.length <= maxLength) return clean

        // Map the normalized match back to its position in the original text
        // so diacritics or folded characters do not shift the excerpt.
        val originalHit = normalized.sourceOffsets[hit]
        val start = (originalHit - maxLength / 3)
            .coerceIn(0, (clean.length - maxLength).coerceAtLeast(0))
        val end = (start + maxLength).coerceAtMost(clean.length)

        return buildString {
            if (start > 0) append('…')
            append(clean, start, end)
            if (end < clean.length) append('…')
        }
    }

    private class NormalizedText(
        val text: String,
        val sourceOffsets: IntArray
    )

    /**
     * Normalizes [clean] character cluster by character cluster and records the
     * original index of every produced character. [TextNormalizer.normalize]
     * drops some characters (diacritics, controls), replaces Arabic forms,
     * applies NFKC and Latin folding, and can expand one character into two
     * (`ß` -> `ss`), so a simple index comparison would be wrong.
     */
    private fun normalizeWithOffsets(clean: String): NormalizedText {
        val out = StringBuilder(clean.length)
        val offsets = ArrayList<Int>(clean.length)
        var index = 0
        while (index < clean.length) {
            val codePoint = clean.codePointAt(index)
            val start = index
            index += Character.charCount(codePoint)

            if (Character.isWhitespace(codePoint)) {
                if (out.isNotEmpty() && out[out.length - 1] != ' ') {
                    out.append(' ')
                    offsets.add(start)
                }
                continue
            }

            // Keep combining marks with their base character so NFKC can
            // compose Latin accents before normalization.
            while (index < clean.length) {
                val next = clean.codePointAt(index)
                val type = Character.getType(next)
                if (type == Character.NON_SPACING_MARK.toInt() ||
                    type == Character.COMBINING_SPACING_MARK.toInt() ||
                    type == Character.ENCLOSING_MARK.toInt()
                ) {
                    index += Character.charCount(next)
                } else {
                    break
                }
            }

            val normalizedChunk = TextNormalizer.normalize(clean.substring(start, index))
            for (ch in normalizedChunk) {
                out.append(ch)
                offsets.add(start)
            }
        }

        while (out.isNotEmpty() && out[out.length - 1] == ' ') {
            out.setLength(out.length - 1)
            offsets.removeAt(offsets.size - 1)
        }
        return NormalizedText(out.toString(), offsets.toIntArray())
    }
}
