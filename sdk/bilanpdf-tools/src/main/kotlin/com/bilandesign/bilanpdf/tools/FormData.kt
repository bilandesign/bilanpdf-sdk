package com.bilandesign.bilanpdf.tools

import android.util.Xml
import com.tom_roush.pdfbox.pdmodel.fdf.FDFCatalog
import com.tom_roush.pdfbox.pdmodel.fdf.FDFDictionary
import com.tom_roush.pdfbox.pdmodel.fdf.FDFDocument
import com.tom_roush.pdfbox.pdmodel.fdf.FDFField
import org.xmlpull.v1.XmlPullParser
import java.io.InputStream

/** Serialization format for AcroForm field values. */
enum class PdfFormDataFormat {
    /** Adobe FDF (PDF syntax). */
    FDF,

    /** Adobe XFDF (XML). */
    XFDF
}

internal object PdfFormDataCodec {

    /**
     * Parses XFDF without PDFBox's `FDFDocument.loadXFDF`, whose XMLUtil sets
     * a Xerces-only `disallow-doctype-decl` feature that Android's built-in
     * parser rejects. Uses the platform XmlPullParser and builds the same
     * FDFDocument model accepted by PDAcroForm.importFDF.
     */
    fun loadXfdf(input: InputStream): FDFDocument {
        val parser = Xml.newPullParser()
        parser.setInput(input, "UTF-8")

        val rootFields = ArrayList<FDFField>()
        val stack = ArrayList<FDFField>()
        var valueBuilder: StringBuilder? = null
        var valueField: FDFField? = null
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> when (parser.name) {
                    "field" -> {
                        val field = FDFField()
                        field.partialFieldName = parser.getAttributeValue(null, "name") ?: ""
                        val parent = stack.lastOrNull()
                        if (parent == null) rootFields.add(field) else {
                            val kids = parent.kids ?: ArrayList()
                            kids.add(field)
                            parent.kids = kids
                        }
                        stack.add(field)
                    }
                    "value" -> {
                        if (stack.isNotEmpty()) {
                            valueBuilder = StringBuilder()
                            valueField = stack.last()
                        }
                    }
                }
                XmlPullParser.TEXT, XmlPullParser.CDSECT -> {
                    valueBuilder?.append(parser.text ?: "")
                }
                XmlPullParser.END_TAG -> when (parser.name) {
                    "value" -> {
                        val field = valueField
                        if (field != null) field.value = valueBuilder?.toString() ?: ""
                        valueBuilder = null
                        valueField = null
                    }
                    "field" -> {
                        if (stack.isNotEmpty()) stack.removeAt(stack.size - 1)
                    }
                }
            }
            event = parser.next()
        }

        val dictionary = FDFDictionary()
        dictionary.fields = rootFields
        val catalog = FDFCatalog()
        catalog.fdf = dictionary
        return FDFDocument().apply {
            this.catalog = catalog
        }
    }
}
