package com.bilandesgin.bilanpdf.viewer

import org.junit.Assert.assertEquals
import org.junit.Test

class PageTileGridTest {

    @Test
    fun `counts columns and rows with a remainder`() {
        assertEquals(4, PageTileGrid.columns(1800, 512))
        assertEquals(3, PageTileGrid.rows(1400, 512))
        assertEquals(3, PageTileGrid.columns(1536, 512))
    }

    @Test
    fun `clips the last tile at the page edge`() {
        assertEquals(512, PageTileGrid.tileWidth(1800, 0, 512))
        assertEquals(264, PageTileGrid.tileWidth(1800, 3, 512))
        assertEquals(376, PageTileGrid.tileHeight(1400, 2, 512))
        assertEquals(0, PageTileGrid.tileWidth(1800, 4, 512))
    }

    @Test
    fun `selects only tiles intersecting the viewport`() {
        // 1080-wide viewport scrolled 700px into a 1800px page: 4 columns (0..3).
        assertEquals(1..3, PageTileGrid.visibleColumns(1800, 700, 700 + 1080, 512))
        assertEquals(0..1, PageTileGrid.visibleRows(1400, 0, 900, 512))
    }

    @Test
    fun `clamps the viewport to the page`() {
        assertEquals(0..3, PageTileGrid.visibleColumns(1800, -50, 1600, 512))
        assertEquals(2..3, PageTileGrid.visibleColumns(1800, 1200, 5000, 512))
        assertEquals(IntRange.EMPTY, PageTileGrid.visibleColumns(1800, 2000, 2400, 512))
    }

    @Test
    fun `empty viewport selects nothing`() {
        assertEquals(IntRange.EMPTY, PageTileGrid.visibleRows(1400, 400, 400, 512))
        assertEquals(IntRange.EMPTY, PageTileGrid.visibleRows(0, 0, 100, 512))
    }
}
