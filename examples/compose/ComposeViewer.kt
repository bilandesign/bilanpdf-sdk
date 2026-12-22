package examples.compose

import android.net.Uri
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.bilandesgin.bilanpdf.compose.BilanPdfViewer
import com.bilandesgin.bilanpdf.compose.rememberBilanPdfDocument
import com.bilandesgin.bilanpdf.compose.rememberBilanPdfViewerState
import com.bilandesgin.bilanpdf.engine.pdfium.PdfiumEngine
import com.bilandesgin.bilanpdf.source.DocumentSource
import com.bilandesgin.bilanpdf.viewer.PageDisplayMode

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
