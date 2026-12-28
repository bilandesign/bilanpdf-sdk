package com.github.barteksc.pdfviewer.util

/** Legacy AndroidPdfViewer constants (kept for source/binary compatibility). */
open class Constants {
    companion object {
        @JvmField
        var DEBUG_MODE = false

        /** Between 0 and 1, the thumbnail quality (default 0.3). */
        @JvmField
        var THUMBNAIL_RATIO = 0.3f

        /** The size of the rendered parts (default 256). */
        @JvmField
        var PART_SIZE = 256f

        /** Part of the document above and below the screen to preload, in dp. */
        @JvmField
        var PRELOAD_OFFSET = 20
    }

    open class Cache {
        companion object {
            /** The size of the cache (number of bitmaps kept). */
            @JvmField
            var CACHE_SIZE = 120

            @JvmField
            var THUMBNAILS_CACHE_SIZE = 8
        }
    }

    open class Pinch {
        companion object {
            @JvmField
            var MAXIMUM_ZOOM = 10f

            @JvmField
            var MINIMUM_ZOOM = 1f
        }
    }
}
