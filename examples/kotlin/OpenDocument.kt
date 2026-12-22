package examples.kotlin

import android.content.Context
import android.net.Uri
import com.bilandesgin.bilanpdf.BilanPDF
import com.bilandesgin.bilanpdf.engine.BitmapRenderResult
import com.bilandesgin.bilanpdf.engine.RenderOptions
import com.bilandesgin.bilanpdf.engine.pdfium.PdfiumEngine
import com.bilandesgin.bilanpdf.source.DocumentSource
import com.bilandesgin.bilanpdf.viewer.BilanPdfPageView
import com.bilandesgin.bilanpdf.viewer.PageDisplayMode
import com.bilandesgin.bilanpdf.viewer.PageFitMode

/**
 * Opens a PDF, renders it in the viewer and closes everything afterwards.
 * Call from the main thread; rendering happens on the viewer's worker.
 */
fun showPdf(context: Context, uri: Uri): BilanPdfPageView {
    val engine = PdfiumEngine(context)
    val document = BilanPDF.open(engine, DocumentSource.ContentUri(uri))

    val view = BilanPdfPageView(context).apply {
        setDocument(document)
        setDisplayMode(PageDisplayMode.VERTICAL)
        setFitMode(PageFitMode.WIDTH)
        setSnapEnabled(true)
        setPageNightMode(false)
        onPageRendered = { page -> /* update a page indicator */ }
        onError = { error -> /* log */ }
        goToPage(0)
    }
    // The caller owns the document and must close it:
    // view.release(); document.close()
    return view
}

/** Renders one page to a bitmap without the viewer. */
fun renderFirstPage(context: Context, uri: Uri): android.graphics.Bitmap {
    val engine = PdfiumEngine(context)
    return BilanPDF.open(engine, DocumentSource.ContentUri(uri)).use { document ->
        val info = document.pageInfo(0)
        val width = 1080
        val height = (width / info.widthPoints * info.heightPoints).toInt()
        val result = document.renderPage(0, RenderOptions(width, height)) as BitmapRenderResult
        result.bitmap
    }
}
