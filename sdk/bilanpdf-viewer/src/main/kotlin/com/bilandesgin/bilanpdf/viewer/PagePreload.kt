package com.bilandesgin.bilanpdf.viewer

/**
 * Picks the pages worth rendering ahead of time around the page being read.
 *
 * The next page comes first because reading moves forward most of the time.
 */
object PagePreload {

    fun around(pageIndex: Int, pageCount: Int): List<Int> {
        if (pageCount <= 0 || pageIndex !in 0 until pageCount) return emptyList()
        return buildList {
            if (pageIndex + 1 < pageCount) add(pageIndex + 1)
            if (pageIndex - 1 >= 0) add(pageIndex - 1)
        }
    }
}
