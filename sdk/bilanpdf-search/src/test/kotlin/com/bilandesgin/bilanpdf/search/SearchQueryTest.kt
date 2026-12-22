package com.bilandesgin.bilanpdf.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SearchQueryTest {

    @Test
    fun `quotes every token`() {
        assertEquals("\"العلم\" \"نور\"", "العلم نور".toFtsQuery())
    }

    @Test
    fun `keeps fts operators literal`() {
        assertEquals("\"or\" \"near\" \"a-b\"", "or near a-b".toFtsQuery())
    }

    @Test
    fun `escapes embedded quotes`() {
        assertEquals("\"say\"\"hello\"", "say\"hello".toFtsQuery())
    }

    @Test
    fun `ignores extra whitespace`() {
        assertEquals("\"a\" \"b\"", "  a   b  ".toFtsQuery())
    }

    @Test
    fun `builds a prefix query from normalized tokens`() {
        assertEquals("العلم* نور*", "العلم نور".toFtsPrefixQuery())
    }

    @Test
    fun `drops fts operators and punctuation in the prefix query`() {
        assertEquals("ab* c*", "a-b or (c)".toFtsPrefixQuery())
    }

    @Test
    fun `prefix query is null when nothing remains`() {
        assertNull("or and --".toFtsPrefixQuery())
    }
}
