package com.bilandesgin.bilanpdf.search

import java.text.Normalizer

/**
 * Best-effort conversion of Arabic text extracted in visual order to logical
 * order.
 *
 * This is a heuristic, not the Unicode Bidirectional Algorithm (UAX #9) and
 * not its inverse. It removes tatweel, the Arabic diacritics handled by
 * [TextNormalizer], and invisible bidi controls/zero-width marks, applies
 * NFKC, then splits the remaining text into strong directional runs:
 *
 * - Arabic/Hebrew letters are RTL; Latin/CJK letters and all digits (including
 *   Arabic-Indic digits and decimal/thousands separators) are LTR.
 * - If any strong RTL character is present, strong runs are reversed in order,
 *   RTL runs are reversed internally, and LTR/numeric runs keep their internal
 *   order. Neutral whitespace between runs of different direction stays between
 *   them, so mixed Arabic/Latin/number text keeps its spaces.
 *
 * Known limitations:
 * - It does not resolve paragraph base direction: any RTL character makes the
 *   whole input reorder as if it were RTL-based, so an LTR-based paragraph with
 *   an embedded Arabic word can have its Latin runs reordered.
 * - It does not implement UAX #9 weak/neutral resolution, bracket mirroring, or
 *   explicit embeddings/isolates (control characters are removed, not
 *   interpreted). Punctuation inside a same-direction RTL run can therefore
 *   land in the wrong place or be mirrored incorrectly.
 * - It does not apply search normalization (alef/ya/ta-marbuta unification or
 *   Latin folding); use [TextNormalizer] for matching.
 */
object ArabicText {

    fun toLogical(input: String): String {
        if (input.isEmpty()) return input

        val normalized = normalize(input)
        val runs = splitRuns(normalized)
        if (runs.none { it.rtl }) return normalized

        return runs.asReversed().joinToString("") { run ->
            if (run.rtl) run.text.reversed() else run.text
        }.trim()
    }

    private fun normalize(input: String): String {
        val stripped = buildString(input.length) {
            for (ch in input) {
                when {
                    ch == '\u0640' -> Unit
                    ch in '\u064B'..'\u065F' -> Unit
                    ch == '\u0670' -> Unit
                    ch == '\u061C' -> Unit
                    ch == '\u200B' || ch == '\u200C' || ch == '\u200D' -> Unit
                    ch == '\u200E' || ch == '\u200F' -> Unit
                    ch == '\uFEFF' -> Unit
                    ch in '\u202A'..'\u202E' -> Unit
                    ch in '\u2066'..'\u2069' -> Unit
                    else -> append(ch)
                }
            }
        }
        return Normalizer.normalize(stripped, Normalizer.Form.NFKC)
    }

    private data class Run(val text: String, val rtl: Boolean)

    private fun splitRuns(text: String): List<Run> {
        val result = mutableListOf<Run>()
        val current = StringBuilder()
        val neutral = StringBuilder()
        var currentRtl = false
        var hasCurrent = false

        fun flush() {
            if (hasCurrent) {
                result.add(Run(current.toString(), currentRtl))
                current.clear()
                hasCurrent = false
            }
        }

        for (ch in text) {
            val dir = direction(ch)
            if (dir == null) {
                neutral.append(ch)
                continue
            }

            if (!hasCurrent) {
                current.append(neutral)
                neutral.clear()
                currentRtl = dir
                current.append(ch)
                hasCurrent = true
            } else if (dir == currentRtl) {
                current.append(neutral)
                neutral.clear()
                current.append(ch)
            } else {
                flush()
                if (neutral.isNotEmpty()) {
                    // Keep boundary whitespace/neutrals outside both runs so
                    // reversing the run order does not drop or move the spaces.
                    result.add(Run(neutral.toString(), rtl = false))
                    neutral.clear()
                }
                current.append(ch)
                currentRtl = dir
                hasCurrent = true
            }
        }

        if (neutral.isNotEmpty()) {
            if (hasCurrent) {
                current.append(neutral)
            } else {
                result.add(Run(neutral.toString(), rtl = false))
            }
        }
        flush()

        return result
    }

    /** true = RTL, false = LTR/number, null = neutral/weak. */
    private fun direction(ch: Char): Boolean? {
        val dir = Character.getDirectionality(ch)
        if (Character.isDigit(ch) ||
            dir == Character.DIRECTIONALITY_ARABIC_NUMBER ||
            dir == Character.DIRECTIONALITY_EUROPEAN_NUMBER
        ) {
            return false
        }
        return when (dir) {
            Character.DIRECTIONALITY_RIGHT_TO_LEFT,
            Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC -> true
            Character.DIRECTIONALITY_LEFT_TO_RIGHT -> false
            else -> null
        }
    }
}
