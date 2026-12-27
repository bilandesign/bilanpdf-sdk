package com.bilandesgin.bilanpdf.viewer

import android.app.Activity
import android.os.Bundle
import android.widget.FrameLayout

/**
 * Minimal host for tests that need an attached window, so RecyclerView smooth
 * scrolling/animations run normally.
 */
class TestHostActivity : Activity() {
    lateinit var root: FrameLayout
        private set

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        root = FrameLayout(this)
        setContentView(root)
    }
}
