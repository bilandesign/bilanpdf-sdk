package com.github.barteksc.pdfviewer;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.graphics.RectF;
import android.os.Looper;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.github.barteksc.pdfviewer.listener.Callbacks;
import com.github.barteksc.pdfviewer.listener.OnLoadCompleteListener;
import com.github.barteksc.pdfviewer.model.PagePart;
import com.github.barteksc.pdfviewer.scroll.DefaultScrollHandle;
import com.github.barteksc.pdfviewer.util.ArrayUtils;
import com.github.barteksc.pdfviewer.util.Constants;
import com.github.barteksc.pdfviewer.util.FitPolicy;
import com.github.barteksc.pdfviewer.util.MathUtils;
import com.github.barteksc.pdfviewer.util.PageSizeCalculator;
import com.github.barteksc.pdfviewer.util.Util;
import com.github.barteksc.R;
import com.shockwave.pdfium.util.Size;
import com.shockwave.pdfium.util.SizeF;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;

@RunWith(AndroidJUnit4.class)
public class LegacyJavaApiCompatTest {

    @Test
    public void legacyUtilityAndModelApiWorksFromJava() throws Exception {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();

        final int[] loaded = { -1 };
        Callbacks callbacks = new Callbacks();
        callbacks.setOnLoadComplete(new OnLoadCompleteListener() {
            @Override
            public void loadComplete(int nbPages) {
                loaded[0] = nbPages;
            }
        });
        callbacks.callOnLoadComplete(3);
        assertEquals(3, loaded[0]);
        assertNull(callbacks.getOnError());
        assertNull(callbacks.getOnDraw());
        assertNull(callbacks.getOnDrawAll());
        assertFalse(callbacks.callOnPageError(0, new RuntimeException("x")));

        assertArrayEquals(
                new int[] {0, 1, 2, 3},
                ArrayUtils.deleteDuplicatedPages(new int[] {0, 1, 2, 2, 3})
        );
        assertArrayEquals(
                new int[] {0, 1, 1, 2, 2, 2, 3},
                ArrayUtils.calculateIndexesInDuplicateArray(new int[] {0, 4, 4, 6, 6, 6, 3})
        );
        assertEquals("[1,2,3]", ArrayUtils.arrayToString(new int[] {1, 2, 3}));

        assertEquals(5, MathUtils.limit(9, 0, 5));
        assertEquals(0.5f, MathUtils.limit(-1f, 0.5f, 2f), 0.001f);
        assertEquals(3f, MathUtils.max(3f, 5f), 0.001f);
        assertEquals(7f, MathUtils.min(7f, 5f), 0.001f);
        assertEquals(2, MathUtils.floor(2.9f));
        assertEquals(3, MathUtils.ceil(2.1f));

        assertTrue(R.drawable.default_scroll_handle_left != 0);
        assertTrue(R.drawable.default_scroll_handle_right != 0);
        assertTrue(R.drawable.default_scroll_handle_top != 0);
        assertTrue(R.drawable.default_scroll_handle_bottom != 0);
        assertTrue(R.color.handle_bg != 0);
        assertTrue(R.color.handle_stroke != 0);
        assertEquals(4, R.styleable.ScrollBar.length);

        assertEquals(20, Constants.PRELOAD_OFFSET);
        assertEquals(256f, Constants.PART_SIZE, 0.001f);
        assertEquals(120, Constants.Cache.CACHE_SIZE);
        assertEquals(8, Constants.Cache.THUMBNAILS_CACHE_SIZE);
        assertEquals(10f, Constants.Pinch.MAXIMUM_ZOOM, 0.001f);
        assertEquals(1f, Constants.Pinch.MINIMUM_ZOOM, 0.001f);

        byte[] bytes = Util.toByteArray(
                new ByteArrayInputStream("hello".getBytes(StandardCharsets.UTF_8))
        );
        assertEquals("hello", new String(bytes, StandardCharsets.UTF_8));
        assertTrue(Util.getDP(context, 16) > 0);

        PagePart part = new PagePart(2, null, new RectF(1f, 2f, 3f, 4f), false, 7);
        assertEquals(2, part.getPage());
        assertEquals(7, part.getCacheOrder());
        assertFalse(part.isThumbnail());
        assertNotNull(part.getPageRelativeBounds());
        part.setCacheOrder(9);
        assertEquals(9, part.getCacheOrder());
        assertTrue(part.equals(new PagePart(2, null, new RectF(1f, 2f, 3f, 4f), true, 9)));
        assertFalse(part.equals(new PagePart(3, null, new RectF(1f, 2f, 3f, 4f), true, 9)));

        PageSizeCalculator calculator = new PageSizeCalculator(
                FitPolicy.WIDTH,
                new Size(100, 200),
                new Size(200, 100),
                new Size(400, 400),
                true
        );
        SizeF fitted = calculator.calculate(new Size(100, 200));
        assertEquals(400f, fitted.getWidth(), 0.01f);
        assertEquals(800f, fitted.getHeight(), 0.01f);
        assertEquals(400f, calculator.getOptimalMaxWidthPageSize().getWidth(), 0.01f);
        assertEquals(400f, calculator.getOptimalMaxHeightPageSize().getHeight(), 0.01f);

        final boolean[] viewChecks = new boolean[6];
        InstrumentationRegistry.getInstrumentation().runOnMainSync(new Runnable() {
            @Override
            public void run() {
                PDFView view = new PDFView(context, null);
                viewChecks[0] = view.getPageCount() == 0;
                viewChecks[1] = view.getMinZoom() == PDFView.DEFAULT_MIN_SCALE
                        && view.getMidZoom() == PDFView.DEFAULT_MID_SCALE
                        && view.getMaxZoom() == PDFView.DEFAULT_MAX_SCALE;
                view.setSwipeEnabled(false);
                viewChecks[2] = !view.isSwipeEnabled();
                view.onBitmapRendered(part);
                viewChecks[3] = view.canScrollHorizontally(1);
                viewChecks[4] = view.canScrollVertically(1);
                DefaultScrollHandle handle = new DefaultScrollHandle(context, false);
                handle.setPageNum(1);
                handle.destroyLayout();

                AnimationManager animationManager = new AnimationManager(view);
                assertFalse(animationManager.isFlinging());
                animationManager.stopAll();

                CacheManager cacheManager = new CacheManager();
                cacheManager.cachePart(new PagePart(0, null, new RectF(0f, 0f, 1f, 1f), false, 1));
                assertEquals(1, cacheManager.getPageParts().size());
                cacheManager.recycle();

                PagesLoader pagesLoader = new PagesLoader(view);
                assertTrue(pagesLoader.toString().contains("PagesLoader"));

                RenderingHandler renderingHandler = new RenderingHandler(Looper.getMainLooper(), view);
                renderingHandler.start();
                renderingHandler.stop();

                DecodingAsyncTask decodingAsyncTask =
                        new DecodingAsyncTask(null, null, null, view, null);
                decodingAsyncTask.onCancelled();
                decodingAsyncTask.onPostExecute(null);
                decodingAsyncTask.onPostExecute(new RuntimeException("expected placeholder result"));

                try {
                    assertNotNull(Class.forName("com.github.barteksc.pdfviewer.AnimationManager"));
                    assertNotNull(Class.forName("com.github.barteksc.pdfviewer.CacheManager"));
                    assertNotNull(Class.forName("com.github.barteksc.pdfviewer.DecodingAsyncTask"));
                    assertNotNull(Class.forName("com.github.barteksc.pdfviewer.DragPinchManager"));
                    assertNotNull(Class.forName("com.github.barteksc.pdfviewer.PagesLoader"));
                    assertNotNull(Class.forName("com.github.barteksc.pdfviewer.PdfFile"));
                    assertNotNull(Class.forName("com.github.barteksc.pdfviewer.RenderingHandler"));
                } catch (ClassNotFoundException e) {
                    throw new AssertionError(e);
                }

                view.recycle();
                viewChecks[5] = view.isRecycled();
            }
        });
        assertTrue(viewChecks[0]);
        assertTrue(viewChecks[1]);
        assertTrue(viewChecks[2]);
        assertTrue(viewChecks[3]);
        assertTrue(viewChecks[4]);
        assertTrue(viewChecks[5]);
    }
}
