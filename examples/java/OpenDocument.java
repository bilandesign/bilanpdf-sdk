package examples.java;

import android.content.Context;
import android.net.Uri;

import com.bilandesign.bilanpdf.BilanPDF;
import com.bilandesign.bilanpdf.BilanPdfDocument;
import com.bilandesign.bilanpdf.engine.pdfium.PdfiumEngine;
import com.bilandesign.bilanpdf.source.DocumentSource;
import com.bilandesign.bilanpdf.viewer.BilanPdfPageView;
import com.bilandesign.bilanpdf.viewer.PageDisplayMode;

/** Opens a PDF from plain Java and shows it in the viewer. */
public final class OpenDocument {

    private OpenDocument() {
    }

    public static BilanPdfPageView show(Context context, Uri uri) {
        PdfiumEngine engine = new PdfiumEngine(context);
        BilanPdfDocument document = BilanPDF.open(
                engine,
                new DocumentSource.ContentUri(uri)
        );

        BilanPdfPageView view = new BilanPdfPageView(context);
        view.setDocument(document);
        view.setDisplayMode(PageDisplayMode.VERTICAL);
        view.setSnapEnabled(true);
        view.setOnPageRendered(page -> {
            // Update a page indicator.
        });
        view.goToPage(0);

        // The caller owns the document:
        // view.release();
        // document.close();
        return view;
    }
}
