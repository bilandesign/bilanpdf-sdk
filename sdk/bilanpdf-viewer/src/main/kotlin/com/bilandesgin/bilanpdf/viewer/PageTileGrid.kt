package com.bilandesgin.bilanpdf.viewer

/**
 * Geometry for splitting a large page render into square tiles.
 *
 * Coordinates are pixels in the full-page render space. A tile at column
 * [column] and row [row] starts at `column * tileSize` and may be smaller at
 * the right/bottom edges.
 */
internal object PageTileGrid {

    fun columns(width: Int, tileSize: Int): Int {
        require(width > 0 && tileSize > 0)
        return (width + tileSize - 1) / tileSize
    }

    fun rows(height: Int, tileSize: Int): Int {
        require(height > 0 && tileSize > 0)
        return (height + tileSize - 1) / tileSize
    }

    /** Tile width at [column], clipped at the page edge. */
    fun tileWidth(width: Int, column: Int, tileSize: Int): Int =
        (width - column * tileSize).coerceIn(0, tileSize)

    /** Tile height at [row], clipped at the page edge. */
    fun tileHeight(height: Int, row: Int, tileSize: Int): Int =
        (height - row * tileSize).coerceIn(0, tileSize)

    /**
     * Columns intersecting `[left, right)`, clamped to the page.
     *
     * Returns an empty range when the viewport is outside the page.
     */
    fun visibleColumns(
        width: Int,
        left: Int,
        right: Int,
        tileSize: Int
    ): IntRange = visibleRange(width, left, right, tileSize)

    /** Rows intersecting `[top, bottom)`, clamped to the page. */
    fun visibleRows(
        height: Int,
        top: Int,
        bottom: Int,
        tileSize: Int
    ): IntRange = visibleRange(height, top, bottom, tileSize)

    private fun visibleRange(size: Int, start: Int, end: Int, tileSize: Int): IntRange {
        if (size <= 0 || end <= start || start >= size) return IntRange.EMPTY
        val from = start.coerceAtLeast(0)
        val to = end.coerceAtMost(size)
        if (to <= from) return IntRange.EMPTY
        val last = columns(size, tileSize) - 1
        val firstColumn = (from / tileSize).coerceIn(0, last)
        val lastColumn = ((to - 1) / tileSize).coerceIn(0, last)
        return firstColumn..lastColumn
    }
}
