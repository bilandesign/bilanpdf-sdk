package com.bilandesgin.bilanpdf.viewer

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AnnotationOverlayViewTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext

    private fun render(
        imageWidth: Int,
        imageHeight: Int,
        overlayWidth: Int,
        overlayHeight: Int,
        rect: RectF
    ): Bitmap {
        val page = Bitmap.createBitmap(100, 100, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.WHITE)
        }

        lateinit var overlay: AnnotationOverlayView
        instrumentation.runOnMainSync {
            val image = ImageView(context).apply {
                scaleType = ImageView.ScaleType.FIT_CENTER
                setImageBitmap(page)
            }
            overlay = AnnotationOverlayView(context).apply {
                bind(image)
                setMarks(listOf(PageAnnotationMark(listOf(rect), Color.RED)))
            }

            val frame = FrameLayout(context)
            frame.addView(image, FrameLayout.LayoutParams(imageWidth, imageHeight))
            frame.addView(overlay, FrameLayout.LayoutParams(overlayWidth, overlayHeight))
            frame.measure(
                View.MeasureSpec.makeMeasureSpec(overlayWidth, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(overlayHeight, View.MeasureSpec.EXACTLY)
            )
            frame.layout(0, 0, overlayWidth, overlayHeight)
        }

        val output = Bitmap.createBitmap(overlayWidth, overlayHeight, Bitmap.Config.ARGB_8888)
        output.eraseColor(Color.WHITE)
        instrumentation.runOnMainSync {
            overlay.draw(Canvas(output))
        }
        return output
    }

    @Test
    fun drawsNormalizedRectOverAnExactPage() {
        val output = render(100, 100, 100, 100, RectF(0f, 0f, 0.5f, 0.5f))

        assertEquals(Color.WHITE, output.getPixel(90, 90))
        assertTrue(Color.red(output.getPixel(10, 10)) > 200)
    }

    @Test
    fun followsTheLetterboxedImageMatrix() {
        val output = render(200, 100, 200, 100, RectF(0f, 0f, 0.5f, 0.5f))

        assertEquals(Color.WHITE, output.getPixel(10, 10))
        assertTrue(Color.red(output.getPixel(60, 10)) > 200)
    }

    private fun withOverlay(
        runs: List<PageTextRun>,
        size: Int = 100,
        block: (AnnotationOverlayView) -> Unit
    ) {
        val page = Bitmap.createBitmap(100, 100, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.WHITE)
        }

        instrumentation.runOnMainSync {
            val image = ImageView(context).apply {
                scaleType = ImageView.ScaleType.FIT_CENTER
                setImageBitmap(page)
            }
            val overlay = AnnotationOverlayView(context).apply {
                bind(image)
                setTextRuns(runs)
                setSelectionMode(true)
            }

            val frame = FrameLayout(context)
            frame.addView(image, FrameLayout.LayoutParams(size, size))
            frame.addView(overlay, FrameLayout.LayoutParams(size, size))
            frame.measure(
                View.MeasureSpec.makeMeasureSpec(size, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(size, View.MeasureSpec.EXACTLY)
            )
            frame.layout(0, 0, size, size)
            block(overlay)
        }
    }

    private fun AnnotationOverlayView.touch(action: Int, x: Float, y: Float, time: Long) {
        val event = MotionEvent.obtain(0, time, action, x, y, 0)
        dispatchTouchEvent(event)
        event.recycle()
    }

    @Test
    fun reportsTheWordUnderTheTouchInSelectionMode() {
        var selected: List<PageTextRun>? = null
        withOverlay(listOf(PageTextRun("word", RectF(0.1f, 0.1f, 0.3f, 0.3f)))) { overlay ->
            overlay.onTextSelected = { selected = it }
            overlay.touch(MotionEvent.ACTION_DOWN, 15f, 15f, 0)
            overlay.touch(MotionEvent.ACTION_UP, 15f, 15f, 1)
        }

        assertEquals("word", selected?.single()?.text)
    }

    @Test
    fun extendsTheSelectionWhileDragging() {
        var selected: List<PageTextRun>? = null
        withOverlay(
            listOf(
                PageTextRun("one", RectF(0.1f, 0.1f, 0.3f, 0.3f)),
                PageTextRun("two", RectF(0.4f, 0.1f, 0.6f, 0.3f))
            )
        ) { overlay ->
            overlay.onTextSelected = { selected = it }
            overlay.touch(MotionEvent.ACTION_DOWN, 15f, 15f, 0)
            overlay.touch(MotionEvent.ACTION_MOVE, 45f, 15f, 1)
            overlay.touch(MotionEvent.ACTION_UP, 45f, 15f, 2)
        }

        assertEquals(listOf("one", "two"), selected?.map { it.text })
    }

    @Test
    fun extendsTheSelectionByDraggingTheEndHandle() {
        var selected: List<PageTextRun>? = null

        withOverlay(
            listOf(
                PageTextRun("one", RectF(0.00f, 0.1f, 0.1f, 0.3f)),
                PageTextRun("two", RectF(0.40f, 0.1f, 0.5f, 0.3f)),
                PageTextRun("three", RectF(0.90f, 0.1f, 1.0f, 0.3f))
            ),
            size = 1000
        ) { overlay ->
            overlay.onTextSelected = { selected = it }

            // Select the first two words.
            overlay.touch(MotionEvent.ACTION_DOWN, 10f, 150f, 0)
            overlay.touch(MotionEvent.ACTION_MOVE, 450f, 150f, 1)
            overlay.touch(MotionEvent.ACTION_UP, 450f, 150f, 2)

            // The end handle sits at x=500; drag it to the third word.
            overlay.touch(MotionEvent.ACTION_DOWN, 500f, 300f, 3)
            overlay.touch(MotionEvent.ACTION_MOVE, 950f, 150f, 4)
            overlay.touch(MotionEvent.ACTION_UP, 950f, 150f, 5)
        }

        assertEquals(listOf("one", "two", "three"), selected?.map { it.text })
    }
}
