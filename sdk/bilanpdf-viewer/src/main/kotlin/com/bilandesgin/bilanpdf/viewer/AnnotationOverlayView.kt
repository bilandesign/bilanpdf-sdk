package com.bilandesgin.bilanpdf.viewer

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PointF
import android.graphics.RectF
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import android.widget.ImageView

/**
 * Draws annotation rectangles and the current text selection over the page
 * displayed by an ImageView.
 *
 * All input rectangles are normalized to the page (0..1). The ImageView matrix
 * maps them to view coordinates, so FIT_CENTER and letterboxing stay correct.
 * Touches are consumed only while selection mode is enabled.
 */
class AnnotationOverlayView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val handlePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val mapped = RectF()
    private val inverse = Matrix()
    private val point = FloatArray(2)
    private val forwardPoint = FloatArray(2)

    private var imageView: ImageView? = null
    private var marks: List<PageAnnotationMark> = emptyList()
    private var runs: List<PageTextRun> = emptyList()
    private var selected: List<PageTextRun> = emptyList()
    private var selectionFrom: Int? = null
    private var selectionTo: Int? = null
    private var dragMode: DragMode? = null
    private var selectionMode = false

    private enum class DragMode { NEW, START, END }

    /** Called on release with every selected word, in reading order. */
    var onTextSelected: ((List<PageTextRun>) -> Unit)? = null

    /** Called at the end of each draw with the overlay canvas and its size. */
    var onDrawOverlay: ((Canvas, Float, Float) -> Unit)? = null

    fun bind(image: ImageView) {
        imageView = image
    }

    fun setMarks(value: List<PageAnnotationMark>) {
        marks = value
        invalidate()
    }

    fun setTextRuns(value: List<PageTextRun>) {
        runs = value
        clearSelection()
    }

    fun setSelectionMode(enabled: Boolean) {
        selectionMode = enabled
        if (!enabled) clearSelection()
        invalidate()
    }

    private fun clearSelection() {
        selected = emptyList()
        selectionFrom = null
        selectionTo = null
        dragMode = null
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        for (mark in marks) {
            for (normalized in mark.rects) {
                drawNormalized(
                    canvas,
                    normalized,
                    Color.argb(
                        MARK_ALPHA,
                        Color.red(mark.color),
                        Color.green(mark.color),
                        Color.blue(mark.color)
                    )
                )
            }
        }

        if (selectionMode) {
            for (run in runs) {
                drawNormalized(canvas, run.rect, SELECTABLE_COLOR)
            }
        }

        for (run in selected) {
            drawNormalized(canvas, run.rect, SELECTION_COLOR)
        }

        val from = selectionFrom
        val to = selectionTo
        if (selected.isNotEmpty() && from != null && to != null) {
            drawHandle(canvas, handlePoint(minOf(from, to), start = true))
            drawHandle(canvas, handlePoint(maxOf(from, to), start = false))
        }

        onDrawOverlay?.invoke(canvas, width.toFloat(), height.toFloat())
    }

    private fun drawHandle(canvas: Canvas, center: PointF) {
        if (center.x == 0f && center.y == 0f) return
        val radius = HANDLE_RADIUS_DP * resources.displayMetrics.density

        handlePaint.style = Paint.Style.FILL
        handlePaint.color = Color.WHITE
        canvas.drawCircle(center.x, center.y, radius, handlePaint)

        handlePaint.style = Paint.Style.STROKE
        handlePaint.strokeWidth = 2f * resources.displayMetrics.density
        handlePaint.color = SELECTION_COLOR
        canvas.drawCircle(center.x, center.y, radius, handlePaint)
    }

    private fun handlePoint(index: Int, start: Boolean): PointF {
        val run = runs.getOrNull(index) ?: return PointF()
        val nx = if (start) run.rect.left else run.rect.right
        return mapNormalizedToView(nx, run.rect.bottom) ?: PointF()
    }

    private fun mapNormalizedToView(nx: Float, ny: Float): PointF? {
        val image = imageView ?: return null
        val drawable = image.drawable ?: return null

        val width = drawable.intrinsicWidth.toFloat()
        val height = drawable.intrinsicHeight.toFloat()
        if (width <= 0f || height <= 0f) return null

        forwardPoint[0] = nx * width
        forwardPoint[1] = ny * height
        image.imageMatrix.mapPoints(forwardPoint)
        return PointF(forwardPoint[0], forwardPoint[1])
    }

    private fun drawNormalized(canvas: Canvas, normalized: RectF, color: Int) {
        val image = imageView ?: return
        val drawable = image.drawable ?: return

        val width = drawable.intrinsicWidth.toFloat()
        val height = drawable.intrinsicHeight.toFloat()
        if (width <= 0f || height <= 0f) return

        mapped.set(
            normalized.left * width,
            normalized.top * height,
            normalized.right * width,
            normalized.bottom * height
        )
        image.imageMatrix.mapRect(mapped)

        paint.color = color
        canvas.drawRect(mapped, paint)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!selectionMode) return false

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                dragMode = handleUnder(event.x, event.y)?.let { mode ->
                    mode
                } ?: DragMode.NEW.also {
                    val index = hitTestIndex(event.x, event.y)
                    selectionFrom = index
                    selectionTo = index
                }
                updateSelection()
            }

            MotionEvent.ACTION_MOVE -> {
                val mode = dragMode
                val index = hitTestIndex(event.x, event.y)
                if (mode != null && index != null) {
                    when (mode) {
                        DragMode.NEW -> selectionTo = index
                        DragMode.START -> selectionFrom = index
                        DragMode.END -> selectionTo = index
                    }
                    updateSelection()
                }
            }

            MotionEvent.ACTION_UP -> {
                if (selected.isNotEmpty()) onTextSelected?.invoke(selected)
                dragMode = null
            }

            MotionEvent.ACTION_CANCEL -> clearSelection()
        }

        return true
    }

    private fun handleUnder(x: Float, y: Float): DragMode? {
        val from = selectionFrom ?: return null
        val to = selectionTo ?: return null
        if (selected.isEmpty()) return null

        val hitRadius = HANDLE_HIT_RADIUS_DP * resources.displayMetrics.density
        val start = handlePoint(minOf(from, to), start = true)
        val end = handlePoint(maxOf(from, to), start = false)

        return when {
            distance(x, y, start) <= hitRadius -> DragMode.START
            distance(x, y, end) <= hitRadius -> DragMode.END
            else -> null
        }
    }

    private fun distance(x: Float, y: Float, point: PointF): Float {
        val dx = x - point.x
        val dy = y - point.y
        return kotlin.math.sqrt(dx * dx + dy * dy)
    }

    private fun updateSelection() {
        val from = selectionFrom
        val to = selectionTo
        selected = if (from == null || to == null) {
            emptyList()
        } else {
            val low = minOf(from, to)
            val high = maxOf(from, to)
            runs.subList(low, high + 1).toList()
        }
        invalidate()
    }

    private fun hitTestIndex(x: Float, y: Float): Int? {
        val image = imageView ?: return null
        val drawable = image.drawable ?: return null

        val width = drawable.intrinsicWidth.toFloat()
        val height = drawable.intrinsicHeight.toFloat()
        if (width <= 0f || height <= 0f) return null
        if (!image.imageMatrix.invert(inverse)) return null

        point[0] = x
        point[1] = y
        inverse.mapPoints(point)

        val nx = point[0] / width
        val ny = point[1] / height

        return runs.indexOfFirst {
            nx >= it.rect.left && nx <= it.rect.right &&
                ny >= it.rect.top && ny <= it.rect.bottom
        }.takeIf { it >= 0 }
    }

    private companion object {
        const val MARK_ALPHA = 80
        const val HANDLE_RADIUS_DP = 8f
        const val HANDLE_HIT_RADIUS_DP = 24f
        val SELECTABLE_COLOR: Int = Color.argb(28, 33, 150, 243)
        val SELECTION_COLOR: Int = Color.argb(110, 33, 150, 243)
    }
}
