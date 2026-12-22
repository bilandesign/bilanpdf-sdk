package com.bilandesgin.bilanpdf.search

import java.text.Normalizer

/**
 * Best-effort conversion of Arabic text extracted in visual order to logical
 * order.
 *
 * PDFBox yields glyphs left-to-right, which reverses Arabic runs. This applies
 * a simplified bidi pass: strong runs are reversed in order, RTL runs are also
 * reversed internally, and LTR runs (Latin, numbers) keep their order. Neutral
 * characters stick to the following run so spaces land correctly.
 *
 * It is a heuristic, not a full Unicode bidi implementation.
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

        fun flush() {
            if (current.isNotEmpty()) {
                result.add(Run(current.toString(), currentRtl))
                current.clear()
            }
        }

        for (ch in text) {
            val dir = direction(ch)
            if (dir == null) {
                neutral.append(ch)
                continue
            }

            if (current.isEmpty()) {
                current.append(neutral)
                neutral.clear()
                currentRtl = dir
                current.append(ch)
            } else if (dir == currentRtl) {
                current.append(neutral)
                neutral.clear()
                current.append(ch)
            } else {
                flush()
                current.append(neutral)
                neutral.clear()
                currentRtl = dir
                current.append(ch)
            }
        }

        if (neutral.isNotEmpty()) {
            if (current.isNotEmpty()) {
                current.append(neutral)
            } else {
                result.add(Run(neutral.toString(), rtl = false))
            }
        }
        flush()

        return result
    }

    /** true = RTL, false = LTR, null = neutral/weak. */
    private fun direction(ch: Char): Boolean? =
        when (Character.getDirectionality(ch)) {
            Character.DIRECTIONALITY_RIGHT_TO_LEFT,
            Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC -> true
            Character.DIRECTIONALITY_LEFT_TO_RIGHT,
            Character.DIRECTIONALITY_EUROPEAN_NUMBER -> false
            else -> null
        }
}
