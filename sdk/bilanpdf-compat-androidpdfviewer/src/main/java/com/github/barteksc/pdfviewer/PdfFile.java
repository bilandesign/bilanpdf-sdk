package com.github.barteksc.pdfviewer;

import android.graphics.Bitmap;
import android.graphics.Rect;
import android.graphics.RectF;

import com.github.barteksc.pdfviewer.exception.PageRenderingException;
import com.github.barteksc.pdfviewer.util.FitPolicy;
import com.shockwave.pdfium.PdfDocument;
import com.shockwave.pdfium.PdfiumCore;
import com.shockwave.pdfium.util.Size;
import com.shockwave.pdfium.util.SizeF;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Legacy AndroidPdfViewer PdfFile type kept for package-level compatibility.
 * BilanPDF's viewer uses BilanPdfPageView and PageLayoutCalculator instead.
 */
class PdfFile {

    private final PdfiumCore pdfiumCore;
    private final PdfDocument pdfDocument;
    private final int pagesCount;
    private final SizeF emptySize = new SizeF(0f, 0f);

    PdfFile(
            PdfiumCore pdfiumCore,
            PdfDocument pdfDocument,
            FitPolicy pageFitPolicy,
            Size viewSize,
            int[] originalUserPages,
            boolean isVertical,
            int spacing,
            boolean autoSpacing,
            boolean fitEachPage
    ) {
        this.pdfiumCore = pdfiumCore;
        this.pdfDocument = pdfDocument;
        if (originalUserPages != null) {
            this.pagesCount = originalUserPages.length;
        } else {
            this.pagesCount = pdfiumCore == null || pdfDocument == null
                    ? 0
                    : pdfiumCore.getPageCount(pdfDocument);
        }
    }

    public void recalculatePageSizes(Size viewSize) {
    }

    public int getPagesCount() {
        return pagesCount;
    }

    public SizeF getPageSize(int pageIndex) {
        if (pdfiumCore == null || pdfDocument == null || pageIndex < 0 || pageIndex >= pagesCount) {
            return emptySize;
        }
        Size size = pdfiumCore.getPageSize(pdfDocument, pageIndex);
        return new SizeF(size.getWidth(), size.getHeight());
    }

    public SizeF getScaledPageSize(int pageIndex, float zoom) {
        SizeF size = getPageSize(pageIndex);
        return new SizeF(size.getWidth() * zoom, size.getHeight() * zoom);
    }

    public SizeF getMaxPageSize() {
        SizeF max = emptySize;
        for (int i = 0; i < pagesCount; i++) {
            SizeF size = getPageSize(i);
            if (size.getWidth() > max.getWidth()) {
                max = new SizeF(size.getWidth(), max.getHeight());
            }
            if (size.getHeight() > max.getHeight()) {
                max = new SizeF(max.getWidth(), size.getHeight());
            }
        }
        return max;
    }

    public float getMaxPageWidth() {
        return getMaxPageSize().getWidth();
    }

    public float getMaxPageHeight() {
        return getMaxPageSize().getHeight();
    }

    public float getDocLen(float zoom) {
        float total = 0f;
        for (int i = 0; i < pagesCount; i++) {
            total += getPageLength(i, zoom);
        }
        return total;
    }

    public float getPageLength(int pageIndex, float zoom) {
        SizeF size = getPageSize(pageIndex);
        return (size.getHeight() > 0 ? size.getHeight() : size.getWidth()) * zoom;
    }

    public float getPageSpacing(int pageIndex, float zoom) {
        return 0f;
    }

    public float getPageOffset(int pageIndex, float zoom) {
        float offset = 0f;
        for (int i = 0; i < pageIndex; i++) {
            offset += getPageLength(i, zoom) + getPageSpacing(i, zoom);
        }
        return offset;
    }

    public float getSecondaryPageOffset(int pageIndex, float zoom) {
        return 0f;
    }

    public int getPageAtOffset(float offset, float zoom) {
        if (pagesCount == 0) {
            return 0;
        }
        int current = 0;
        for (int i = 0; i < pagesCount; i++) {
            if (getPageOffset(i, zoom) >= offset) {
                break;
            }
            current++;
        }
        return Math.max(0, Math.min(pagesCount - 1, current - 1));
    }

    public boolean openPage(int pageIndex) throws PageRenderingException {
        return false;
    }

    public boolean pageHasError(int pageIndex) {
        return false;
    }

    public void renderPageBitmap(
            Bitmap bitmap,
            int pageIndex,
            Rect bounds,
            boolean annotationRendering
    ) {
    }

    public PdfDocument.Meta getMetaData() {
        return pdfiumCore == null || pdfDocument == null
                ? null
                : pdfiumCore.getDocumentMeta(pdfDocument);
    }

    public List<PdfDocument.Bookmark> getBookmarks() {
        if (pdfiumCore == null || pdfDocument == null) {
            return Collections.emptyList();
        }
        List<PdfDocument.Bookmark> result = pdfiumCore.getTableOfContents(pdfDocument);
        return result == null ? Collections.emptyList() : result;
    }

    public List<PdfDocument.Link> getPageLinks(int pageIndex) {
        if (pdfiumCore == null || pdfDocument == null) {
            return Collections.emptyList();
        }
        List<PdfDocument.Link> result = pdfiumCore.getPageLinks(pdfDocument, pageIndex);
        return result == null ? Collections.emptyList() : result;
    }

    public RectF mapRectToDevice(
            int pageIndex,
            int startX,
            int startY,
            int sizeX,
            int sizeY,
            RectF rect
    ) {
        if (pdfiumCore == null || pdfDocument == null || rect == null) {
            return new RectF();
        }
        return pdfiumCore.mapRectToDevice(
                pdfDocument,
                pageIndex,
                startX,
                startY,
                sizeX,
                sizeY,
                0,
                rect
        );
    }

    public void dispose() {
    }

    public int determineValidPageNumberFrom(int userPage) {
        if (pagesCount == 0) {
            return 0;
        }
        return Math.max(0, Math.min(pagesCount - 1, userPage));
    }

    public int documentPage(int userPage) {
        return userPage;
    }
}
