package com.github.barteksc.pdfviewer;

import android.os.AsyncTask;

import com.github.barteksc.pdfviewer.source.DocumentSource;
import com.shockwave.pdfium.PdfiumCore;

/**
 * Legacy AndroidPdfViewer decoding task type kept for package-level
 * compatibility. The compatibility PDFView loads documents with BilanPDF.
 */
class DecodingAsyncTask extends AsyncTask<Void, Void, Throwable> {

    private boolean cancelled;

    private final DocumentSource docSource;
    private final String password;
    private final int[] userPages;
    private final PDFView pdfView;
    private final PdfiumCore pdfiumCore;

    DecodingAsyncTask(
            DocumentSource docSource,
            String password,
            int[] userPages,
            PDFView pdfView,
            PdfiumCore pdfiumCore
    ) {
        this.docSource = docSource;
        this.password = password;
        this.userPages = userPages;
        this.pdfView = pdfView;
        this.pdfiumCore = pdfiumCore;
        this.cancelled = false;
    }

    @Override
    protected Throwable doInBackground(Void... params) {
        return null;
    }

    @Override
    protected void onPostExecute(Throwable throwable) {
        // PDFView loads through BilanPdfPageView's own coroutine/executor
        // pipeline. This legacy task is retained only for package-level API
        // compatibility, so its result must not drive the old PdfFile path.
    }

    @Override
    protected void onCancelled() {
        cancelled = true;
    }
}
