package com.bilandesign.bilanpdf.tools

/** Kind of one segment in a word-level text diff. */
enum class PdfTextChangeType {
    EQUAL,
    ADDED,
    REMOVED
}

/** One contiguous word-level segment. */
data class PdfTextDiffSegment(
    val type: PdfTextChangeType,
    val text: String
)

/** Detailed text comparison of one page pair. */
data class PdfPageTextDiffDetail @JvmOverloads constructor(
    val pageIndex: Int,
    val added: String,
    val removed: String,
    val segments: List<PdfTextDiffSegment>,
    val leftLength: Int = 0,
    val rightLength: Int = 0
) {
    val changed: Boolean get() = added.isNotEmpty() || removed.isNotEmpty()
}

/** Page-by-page word-level text diff of two documents. */
data class PdfTextDiffReport(
    val identicalText: Boolean,
    val leftPageCount: Int,
    val rightPageCount: Int,
    val pages: List<PdfPageTextDiffDetail>
) {
    /** Compact machine-readable JSON report (UTF-8 text). */
    fun toJson(): String {
        val out = StringBuilder()
        out.append("{\n")
        out.append("  \"identicalText\": ").append(identicalText).append(",\n")
        out.append("  \"leftPageCount\": ").append(leftPageCount).append(",\n")
        out.append("  \"rightPageCount\": ").append(rightPageCount).append(",\n")
        out.append("  \"pages\": [")
        for ((index, page) in pages.withIndex()) {
            if (index > 0) out.append(',')
            out.append("\n    {")
            out.append("\"pageIndex\":").append(page.pageIndex).append(',')
            out.append("\"changed\":").append(page.changed).append(',')
            out.append("\"leftLength\":").append(page.leftLength).append(',')
            out.append("\"rightLength\":").append(page.rightLength).append(',')
            out.append("\"added\":").append(jsonQuote(page.added)).append(',')
            out.append("\"removed\":").append(jsonQuote(page.removed)).append(',')
            out.append("\"segments\":[")
            for ((sIndex, segment) in page.segments.withIndex()) {
                if (sIndex > 0) out.append(',')
                out.append("{\"type\":").append(jsonQuote(segment.type.name))
                out.append(",\"text\":").append(jsonQuote(segment.text)).append('}')
            }
            out.append("]}")
        }
        if (pages.isNotEmpty()) out.append("\n  ")
        out.append("]\n}")
        return out.toString()
    }

    /** Human-readable Markdown report. */
    fun toMarkdown(): String = buildString {
        appendLine("# BilanPDF Text Diff")
        appendLine()
        appendLine("- Identical text: $identicalText")
        appendLine("- Left pages: $leftPageCount")
        appendLine("- Right pages: $rightPageCount")
        appendLine()
        for (page in pages) {
            appendLine("## Page ${page.pageIndex + 1}")
            if (!page.changed) {
                appendLine("- No text changes")
            } else {
                if (page.removed.isNotEmpty()) appendLine("- Removed: ${page.removed}")
                if (page.added.isNotEmpty()) appendLine("- Added: ${page.added}")
            }
            appendLine()
        }
    }.trimEnd()
}

/** Pure word-level LCS diff shared by the text comparison API. */
internal object PdfTextDiffEngine {

    fun diff(left: String, right: String): List<PdfTextDiffSegment> {
        val leftTokens = tokenize(left)
        val rightTokens = tokenize(right)
        if (leftTokens.isEmpty() && rightTokens.isEmpty()) return emptyList()

        val n = leftTokens.size
        val m = rightTokens.size
        val segments = ArrayList<PdfTextDiffSegment>()
        val current = StringBuilder()
        var currentType: PdfTextChangeType? = null

        fun flush() {
            val type = currentType ?: return
            segments.add(PdfTextDiffSegment(type, current.toString()))
            current.setLength(0)
            currentType = null
        }

        // Accumulate runs in a StringBuilder so long identical pages stay O(n)
        // instead of copying the growing segment text for every token.
        fun append(type: PdfTextChangeType, token: String) {
            if (currentType == type) {
                current.append(' ').append(token)
            } else {
                flush()
                currentType = type
                current.append(token)
            }
        }

        // For very large pages fall back to a prefix/suffix split instead of
        // allocating an unbounded LCS matrix.
        if (n.toLong() * m.toLong() > MAX_LCS_CELLS) {
            val prefix = commonPrefix(leftTokens, rightTokens)
            val suffix = commonSuffix(leftTokens, rightTokens, prefix)
            for (i in 0 until prefix) append(PdfTextChangeType.EQUAL, leftTokens[i])
            for (i in prefix until n - suffix) append(PdfTextChangeType.REMOVED, leftTokens[i])
            for (j in prefix until m - suffix) append(PdfTextChangeType.ADDED, rightTokens[j])
            for (i in n - suffix until n) append(PdfTextChangeType.EQUAL, leftTokens[i])
            flush()
            return segments
        }

        val lcs = Array(n + 1) { IntArray(m + 1) }
        for (i in n - 1 downTo 0) {
            for (j in m - 1 downTo 0) {
                lcs[i][j] = if (leftTokens[i] == rightTokens[j]) {
                    lcs[i + 1][j + 1] + 1
                } else {
                    maxOf(lcs[i + 1][j], lcs[i][j + 1])
                }
            }
        }

        var i = 0
        var j = 0
        while (i < n && j < m) {
            when {
                leftTokens[i] == rightTokens[j] -> {
                    append(PdfTextChangeType.EQUAL, leftTokens[i])
                    i++
                    j++
                }
                lcs[i + 1][j] >= lcs[i][j + 1] -> {
                    append(PdfTextChangeType.REMOVED, leftTokens[i])
                    i++
                }
                else -> {
                    append(PdfTextChangeType.ADDED, rightTokens[j])
                    j++
                }
            }
        }
        while (i < n) {
            append(PdfTextChangeType.REMOVED, leftTokens[i])
            i++
        }
        while (j < m) {
            append(PdfTextChangeType.ADDED, rightTokens[j])
            j++
        }
        flush()
        return segments
    }

    private fun tokenize(text: String): List<String> =
        text.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }

    private fun commonPrefix(left: List<String>, right: List<String>): Int {
        val limit = minOf(left.size, right.size)
        var i = 0
        while (i < limit && left[i] == right[i]) i++
        return i
    }

    private fun commonSuffix(left: List<String>, right: List<String>, prefix: Int): Int {
        val limit = minOf(left.size, right.size) - prefix
        var i = 0
        while (i < limit &&
            left[left.size - 1 - i] == right[right.size - 1 - i]
        ) i++
        return i
    }

    private const val MAX_LCS_CELLS = 4_000_000L
}

internal fun jsonQuote(value: String): String {
    val out = StringBuilder(value.length + 2)
    out.append('"')
    for (ch in value) {
        when (ch) {
            '"' -> out.append("\\\"")
            '\\' -> out.append("\\\\")
            '\b' -> out.append("\\b")
            '\u000C' -> out.append("\\f")
            '\n' -> out.append("\\n")
            '\r' -> out.append("\\r")
            '\t' -> out.append("\\t")
            else -> if (ch < ' ') {
                out.append("\\u").append(ch.code.toString(16).padStart(4, '0'))
            } else {
                out.append(ch)
            }
        }
    }
    out.append('"')
    return out.toString()
}

internal fun jsonQuoteOrNull(value: String?): String =
    if (value == null) "null" else jsonQuote(value)
