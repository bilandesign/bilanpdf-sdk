package com.bilandesgin.bilanpdf.viewer

import org.junit.Assert.assertEquals
import org.junit.Test

class PagePreloadTest {

    @Test
    fun `prefetches the next page before the previous one`() {
        assertEquals(listOf(2, 0), PagePreload.around(1, pageCount = 3))
    }

    @Test
    fun `stays inside the document bounds`() {
        assertEquals(listOf(1), PagePreload.around(0, pageCount = 2))
        assertEquals(listOf(3), PagePreload.around(4, pageCount = 5))
    }

    @Test
    fun `ignores empty or out of range documents`() {
        assertEquals(emptyList<Int>(), PagePreload.around(0, pageCount = 0))
        assertEquals(emptyList<Int>(), PagePreload.around(5, pageCount = 3))
        assertEquals(emptyList<Int>(), PagePreload.around(-1, pageCount = 3))
    }
}
