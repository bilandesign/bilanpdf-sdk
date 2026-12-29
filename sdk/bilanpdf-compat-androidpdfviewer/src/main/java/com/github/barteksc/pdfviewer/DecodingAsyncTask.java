package com.github.barteksc.pdfviewer;

import android.os.AsyncTask;

import com.github.barteksc.pdfviewer.source.DocumentSource;
import com.shockwave.pdfium.PdfiumCore;

/**
 * Legacy AndroidPdfViewer decoding task type kept for package-level
 * compatibility. The compatibility PDFView loads documents with BilanPDF.
 */
class DecodingAsyncTask extends AsyncTask<Void, Void, Throwable> {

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
    }

    @Override
    protected Throwable doInBackground(Void... params) {
        return null;
    }
}
