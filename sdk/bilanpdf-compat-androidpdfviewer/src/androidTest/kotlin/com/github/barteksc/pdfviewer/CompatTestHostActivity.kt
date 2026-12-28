package com.github.barteksc.pdfviewer

import android.app.Activity
import android.os.Bundle
import android.widget.FrameLayout

/** Minimal attached-window host for compat animation tests. */
class CompatTestHostActivity : Activity() {
    lateinit var root: FrameLayout
        private set

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        root = FrameLayout(this)
        setContentView(root)
    }
}
