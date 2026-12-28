package com.bilandesign.bilanpdf_flutter

import android.content.Context
import com.bilandesign.bilanpdf.engine.pdfium.PdfiumEngine
import io.flutter.plugin.common.StandardMessageCodec
import io.flutter.plugin.platform.PlatformView
import io.flutter.plugin.platform.PlatformViewFactory
import java.util.concurrent.ConcurrentHashMap

/** Creates one [BilanPdfPlatformView] per Flutter platform view id. */
class BilanPdfViewFactory(
    private val engine: PdfiumEngine,
    private val views: ConcurrentHashMap<Int, BilanPdfPlatformView>,
    private val onSelection: (Map<String, Any?>) -> Unit,
    private val onLink: (Map<String, Any?>) -> Unit,
    private val onPage: (Map<String, Any?>) -> Unit
) : PlatformViewFactory(StandardMessageCodec.INSTANCE) {

    override fun create(context: Context, viewId: Int, args: Any?): PlatformView {
        val params = args as? Map<*, *>
        val controllerId = (params?.get("viewId") as? Number)?.toInt() ?: viewId

        val view = BilanPdfPlatformView(
            context = context,
            viewId = controllerId,
            initialUri = params?.get("uri") as? String,
            initialAsset = params?.get("asset") as? String,
            initialPage = (params?.get("page") as? Number)?.toInt() ?: 0,
            engine = engine,
            onSelection = onSelection,
            onLink = onLink,
            onPage = onPage,
            onDisposed = { views.remove(controllerId) }
        )
        views[controllerId] = view
        return view
    }
}
