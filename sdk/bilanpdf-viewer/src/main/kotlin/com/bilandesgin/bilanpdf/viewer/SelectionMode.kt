package com.bilandesgin.bilanpdf.viewer

/** How touches over a page select text. */
enum class SelectionMode {
    /** Normal scrolling; no selection. */
    OFF,

    /** Tap/drag selects words and reports them through onTextSelected. */
    TEXT,

    /** Tap/drag paints highlights with the active marker color. */
    MARKER
}
