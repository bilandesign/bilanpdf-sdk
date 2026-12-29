package com.github.barteksc.pdfviewer;

/**
 * Legacy AndroidPdfViewer page loader type kept for package-level compatibility.
 * BilanPdfPageView loads pages lazily through RecyclerView.
 */
class PagesLoader {

    private final PDFView pdfView;

    PagesLoader(PDFView pdfView) {
        this.pdfView = pdfView;
    }

    @Override
    public String toString() {
        return "PagesLoader{" + pdfView + "}";
    }
}
