package com.bilandesgin.bilanpdf.search

import com.bilandesgin.bilanpdf.storage.db.SearchHit
import org.junit.Assert.assertEquals
import org.junit.Test

class SearchRankerTest {

    private fun hit(page: Int, text: String) =
        SearchHit(documentId = 1, pageIndex = page, text = text)

    @Test
    fun `prefers the page with more token occurrences`() {
        val hits = listOf(
            hit(0, "العلم مرة واحدة"),
            hit(1, "العلم العلم العلم"),
            hit(2, "لا شيء هنا")
        )

        val ranked = SearchRanker.rank(hits, "العلم", limit = 1)

        assertEquals(1, ranked.single().pageIndex)
    }

    @Test
    fun `keeps the original order when everything fits`() {
        val hits = listOf(hit(2, "العلم"), hit(0, "العلم"))
        assertEquals(hits, SearchRanker.rank(hits, "العلم", limit = 5))
    }

    @Test
    fun `breaks ties by page index`() {
        val hits = listOf(
            hit(2, "العلم"),
            hit(1, "العلم"),
            hit(0, "لا شيء")
        )

        val ranked = SearchRanker.rank(hits, "العلم", limit = 2)

        assertEquals(listOf(1, 2), ranked.map { it.pageIndex })
    }

    @Test
    fun `prefers a short page over a long page with the same occurrence`() {
        val hits = listOf(
            hit(0, "العلم " + "كلمة ".repeat(60)),
            hit(1, "العلم"),
            hit(2, "لا شيء هنا")
        )

        val ranked = SearchRanker.rank(hits, "العلم", limit = 1)

        assertEquals(1, ranked.single().pageIndex)
    }

    @Test
    fun `weights a query term that appears in every hit less than a rare one`() {
        val hits = listOf(
            hit(0, "الكتاب"),
            hit(1, "الكتاب نادر"),
            hit(2, "الكتاب")
        )

        val ranked = SearchRanker.rank(hits, "الكتاب نادر", limit = 1)

        assertEquals(1, ranked.single().pageIndex)
    }

    @Test
    fun `returns an empty result for empty hits`() {
        assertEquals(emptyList<SearchHit>(), SearchRanker.rank(emptyList(), "العلم", 3))
    }
}
