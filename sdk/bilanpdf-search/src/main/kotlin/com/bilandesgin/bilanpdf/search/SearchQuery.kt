package com.bilandesgin.bilanpdf.search

/**
 * Converts normalized user text into a safe FTS4 query.
 *
 * Every whitespace-separated token is quoted, so characters with FTS syntax
 * (quotes, `*`, `-`, `OR`, `NEAR`, ...) are treated literally. Tokens are
 * implicitly ANDed by FTS.
 */
internal fun String.toFtsQuery(): String =
    split(' ')
        .filter { it.isNotBlank() }
        .joinToString(" ") { token -> "\"" + token.replace("\"", "\"\"") + "\"" }

private val ftsOperators = setOf("and", "or", "not", "near")

/**
 * Fallback prefix query (`token*`), used only when the exact query has no hits.
 *
 * Tokens are reduced to letters and digits, so FTS syntax cannot be injected.
 * Returns null when nothing searchable remains.
 */
internal fun String.toFtsPrefixQuery(): String? =
    split(' ')
        .mapNotNull { token ->
            token.filter { it.isLetterOrDigit() }
                .takeIf { it.isNotEmpty() && it !in ftsOperators }
                ?.plus("*")
        }
        .joinToString(" ")
        .takeIf { it.isNotEmpty() }
