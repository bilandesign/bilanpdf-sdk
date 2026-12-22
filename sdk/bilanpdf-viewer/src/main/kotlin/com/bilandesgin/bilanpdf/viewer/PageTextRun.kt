package com.bilandesgin.bilanpdf.viewer

import android.graphics.RectF

/** A selectable word with its rectangle normalized to the page (0..1). */
data class PageTextRun(
    val text: String,
    val rect: RectF
)
