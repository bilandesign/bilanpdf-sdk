package com.bilandesgin.bilanpdf.viewer

import android.graphics.Matrix
import com.bilandesgin.bilanpdf.engine.PdfLink
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PageLinkHitTesterTest {

    private val link = PdfLink(0.1f, 0.1f, 0.5f, 0.5f, uri = "https://example.com")

    @Test
    fun hitsInsideALinkWithAnIdentityMatrix() {
        val matrix = Matrix()

        assertEquals(
            link,
            PageLinkHitTester.hit(listOf(link), 25f, 25f, matrix, 100, 100)
        )
        assertNull(
            PageLinkHitTester.hit(listOf(link), 75f, 75f, matrix, 100, 100)
        )
    }

    @Test
    fun followsTheImageMatrix() {
        val matrix = Matrix().apply { setScale(2f, 2f) }

        assertEquals(
            link,
            PageLinkHitTester.hit(listOf(link), 50f, 50f, matrix, 100, 100)
        )
        assertNull(
            PageLinkHitTester.hit(listOf(link), 150f, 150f, matrix, 100, 100)
        )
    }
}
