package com.github.barteksc.pdfviewer.scroll

import android.content.Context
import android.graphics.Color
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.MotionEvent
import android.view.ViewGroup
import android.widget.RelativeLayout
import android.widget.TextView
import com.github.barteksc.R
import com.github.barteksc.pdfviewer.PDFView

/**
 * Legacy-style scroll handle. It shows the current page number and can be
 * dragged to change the document position.
 */
open class DefaultScrollHandle @JvmOverloads constructor(
    context: Context,
    private val inverted: Boolean = false
) : RelativeLayout(context), ScrollHandle {

    @JvmField
    protected val textView = TextView(context).apply {
        setTextColor(Color.BLACK)
        setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15f)
    }
    @JvmField
    protected val context: Context = super.getContext()
    private val handler = Handler(Looper.getMainLooper())
    private val hideRunnable = Runnable { hide() }
    private var pdfView: PDFView? = null

    init {
        visibility = INVISIBLE
        addView(
            textView,
            LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                addRule(CENTER_IN_PARENT, TRUE)
            }
        )
    }

    override fun setupLayout(pdfView: PDFView) {
        if (this.pdfView === pdfView) return
        destroyLayout()
        this.pdfView = pdfView
        val vertical = pdfView.isSwipeVertical
        val width = dp(if (vertical) 52 else 38)
        val height = dp(if (vertical) 38 else 52)
        val backgroundRes = if (vertical) {
            if (inverted) R.drawable.default_scroll_handle_left
            else R.drawable.default_scroll_handle_right
        } else {
            if (inverted) R.drawable.default_scroll_handle_top
            else R.drawable.default_scroll_handle_bottom
        }
        setBackgroundResource(backgroundRes)
        val lp = LayoutParams(width, height).apply {
            if (vertical) {
                addRule(if (inverted) ALIGN_PARENT_LEFT else ALIGN_PARENT_RIGHT, TRUE)
            } else {
                addRule(if (inverted) ALIGN_PARENT_TOP else ALIGN_PARENT_BOTTOM, TRUE)
            }
        }
        pdfView.addView(this, lp)
    }

    override fun destroyLayout() {
        handler.removeCallbacks(hideRunnable)
        pdfView?.removeView(this)
        pdfView = null
    }

    override fun setScroll(position: Float) {
        show()
        handler.removeCallbacks(hideRunnable)
        val view = pdfView ?: return
        val progress = position.coerceIn(0f, 1f)
        if (view.isSwipeVertical) {
            val available = (view.height - height).coerceAtLeast(0)
            translationY = available * progress
        } else {
            val available = (view.width - width).coerceAtLeast(0)
            translationX = available * progress
        }
    }

    override fun setPageNum(pageNum: Int) {
        val text = pageNum.toString()
        if (textView.text.toString() != text) {
            textView.text = text
        }
    }

    override fun shown(): Boolean = visibility == VISIBLE

    override fun show() {
        handler.removeCallbacks(hideRunnable)
        visibility = VISIBLE
    }

    override fun hide() {
        visibility = INVISIBLE
    }

    override fun hideDelayed() {
        handler.removeCallbacks(hideRunnable)
        handler.postDelayed(hideRunnable, 1000)
    }

    open fun setTextColor(color: Int) {
        textView.setTextColor(color)
    }

    open fun setTextSize(size: Int) {
        textView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, size.toFloat())
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val view = pdfView ?: return super.onTouchEvent(event)
        if (view.pageCount <= 0 || view.documentFitsView()) return super.onTouchEvent(event)
        val vertical = view.isSwipeVertical
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN,
            MotionEvent.ACTION_POINTER_DOWN,
            MotionEvent.ACTION_MOVE -> {
                view.stopFling()
                handler.removeCallbacks(hideRunnable)
                val pointerIndex = event.actionIndex.coerceIn(0, event.pointerCount - 1)
                val location = IntArray(2)
                view.getLocationOnScreen(location)
                val coordinate = if (vertical) {
                    event.rawY + (event.getY(pointerIndex) - event.getY(0)) - location[1]
                } else {
                    event.rawX + (event.getX(pointerIndex) - event.getX(0)) - location[0]
                }
                val size = if (vertical) view.height else view.width
                if (size > 0) {
                    view.setPositionOffset((coordinate / size).coerceIn(0f, 1f), true)
                }
                return true
            }
            MotionEvent.ACTION_UP,
            MotionEvent.ACTION_POINTER_UP,
            MotionEvent.ACTION_CANCEL -> {
                hideDelayed()
                view.performPageSnap()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density + 0.5f).toInt()
}
