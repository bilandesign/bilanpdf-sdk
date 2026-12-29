package com.github.barteksc.pdfviewer;

import android.graphics.RectF;
import android.os.Handler;
import android.os.Looper;
import android.os.Message;

/**
 * Legacy AndroidPdfViewer rendering handler type kept for package-level
 * compatibility. BilanPdfPageView renders its own pages.
 */
class RenderingHandler extends Handler {

    private final PDFView pdfView;
    private boolean running = false;

    RenderingHandler(Looper looper, PDFView pdfView) {
        super(looper);
        this.pdfView = pdfView;
    }

    void addRenderingTask(
            int page,
            float width,
            float height,
            RectF bounds,
            boolean thumbnail,
            int cacheOrder,
            boolean bestQuality,
            boolean annotationRendering
    ) {
        // Rendering is owned by BilanPdfPageView.
    }

    @Override
    public void handleMessage(Message message) {
        // Rendering is owned by BilanPdfPageView.
    }

    void stop() {
        running = false;
    }

    void start() {
        running = true;
    }
}
