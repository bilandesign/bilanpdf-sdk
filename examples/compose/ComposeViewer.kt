package examples.compose

import android.net.Uri
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.bilandesign.bilanpdf.compose.BilanPdfViewer
import com.bilandesign.bilanpdf.compose.rememberBilanPdfDocument
import com.bilandesign.bilanpdf.compose.rememberBilanPdfViewerState
import com.bilandesign.bilanpdf.engine.pdfium.PdfiumEngine
import com.bilandesign.bilanpdf.source.DocumentSource
import com.bilandesign.bilanpdf.viewer.PageDisplayMode

/**
 * Compose example: the document is opened off the main thread and closed when
 * the composable leaves the composition.
 */
@Composable
fun PdfScreen(uri: Uri) {
    val context = LocalContext.current
    val engine = remember { PdfiumEngine(context) }
    val document = rememberBilanPdfDocument(
        engine = engine,
        source = DocumentSource.ContentUri(uri),
        onError = { /* show a message */ }
    )
    val state = rememberBilanPdfViewerState()

    document?.let { pdf ->
        BilanPdfViewer(
            document = pdf,
            modifier = Modifier.fillMaxSize(),
            displayMode = PageDisplayMode.VERTICAL,
            state = state,
            onPageRendered = { page -> /* update UI */ }
        )
    }
}
