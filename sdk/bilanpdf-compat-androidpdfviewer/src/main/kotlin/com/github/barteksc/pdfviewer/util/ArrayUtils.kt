package com.github.barteksc.pdfviewer.util

/** Legacy AndroidPdfViewer page-array helpers. */
class ArrayUtils private constructor() {
    companion object {
        /** Transforms (0,1,2,2,3) to (0,1,2,3). */
        @JvmStatic
        fun deleteDuplicatedPages(pages: IntArray): IntArray {
            val result = ArrayList<Int>()
            var lastInt = -1
            for (currentInt in pages) {
                if (lastInt != currentInt) result.add(currentInt)
                lastInt = currentInt
            }
            return result.toIntArray()
        }

        /** Transforms (0, 4, 4, 6, 6, 6, 3) into (0, 1, 1, 2, 2, 2, 3). */
        @JvmStatic
        fun calculateIndexesInDuplicateArray(originalUserPages: IntArray): IntArray {
            val result = IntArray(originalUserPages.size)
            if (originalUserPages.isEmpty()) return result
            var index = 0
            result[0] = index
            for (i in 1 until originalUserPages.size) {
                if (originalUserPages[i] != originalUserPages[i - 1]) index++
                result[i] = index
            }
            return result
        }

        @JvmStatic
        fun arrayToString(array: IntArray): String = array.joinToString(",", "[", "]")
    }
}
