package com.bilandesgin.bilanpdf.viewer

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context

/**
 * Copies a text selection to the system clipboard, the same way a normal text
 * control would.
 */
object PdfTextClipboard {

    /** Selected words joined in reading order. */
    @JvmStatic
    fun text(runs: List<PageTextRun>): String = PdfText.join(runs.map { it.text })

    /**
     * Copies [runs] as plain text.
     *
     * @return false when the selection is empty or the clipboard is missing.
     */
    @JvmStatic
    @JvmOverloads
    fun copy(context: Context, runs: List<PageTextRun>, label: String = "BilanPDF"): Boolean {
        val value = text(runs)
        if (value.isEmpty()) return false
        val clipboard =
            context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                ?: return false
        clipboard.setPrimaryClip(ClipData.newPlainText(label, value))
        return true
    }
}
