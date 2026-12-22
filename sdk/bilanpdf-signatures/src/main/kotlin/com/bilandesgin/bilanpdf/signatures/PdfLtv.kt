package com.bilandesgin.bilanpdf.signatures

import com.tom_roush.pdfbox.cos.COSArray
import com.tom_roush.pdfbox.cos.COSDictionary
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.pdmodel.PDDocument
import java.io.ByteArrayOutputStream

/**
 * Validation material embedded for long-term signature validation
 * (PAdES-B-LT): DER-encoded certificates, OCSP responses and CRLs.
 */
data class LtvMaterial(
    val certificates: List<ByteArray> = emptyList(),
    val ocspResponses: List<ByteArray> = emptyList(),
    val crls: List<ByteArray> = emptyList()
) {
    val isEmpty: Boolean
        get() = certificates.isEmpty() && ocspResponses.isEmpty() && crls.isEmpty()
}

/**
 * Adds a DSS (Document Security Store) to an already signed PDF as an
 * incremental update, so the existing signature stays valid.
 *
 * The DSS carries the certificates and revocation data that a verifier needs
 * after the signer's certificate expires. Fetching OCSP/CRL data and archive
 * timestamps (PAdES-LTA) are left to the caller; this class only embeds what it
 * is given. VRI entries are not written yet.
 */
object PdfLtv {

    private val DSS = COSName.getPDFName("DSS")
    private val CERTS = COSName.getPDFName("Certs")
    private val OCSPS = COSName.getPDFName("OCSPs")
    private val CRLS = COSName.getPDFName("CRLs")

    /**
     * Embeds [material] in [pdf] and returns the updated bytes.
     *
     * Returns the input unchanged when there is nothing to embed.
     */
    @JvmStatic
    fun addValidationInfo(pdf: ByteArray, material: LtvMaterial): ByteArray {
        if (material.isEmpty) return pdf

        try {
            PDDocument.load(pdf).use { document ->
                val catalog = document.documentCatalog.cosObject
                val dss = (catalog.getDictionaryObject(DSS) as? COSDictionary)
                    ?: COSDictionary().also { catalog.setItem(DSS, it) }
                // COSDictionary.setItem does not mark objects for an
                // incremental save; without this the DSS is not written.
                catalog.isNeedToBeUpdated = true
                dss.isNeedToBeUpdated = true

                val added =
                    addStreams(document, dss, CERTS, material.certificates) +
                        addStreams(document, dss, OCSPS, material.ocspResponses) +
                        addStreams(document, dss, CRLS, material.crls)

                if (added == 0) return pdf

                val output = ByteArrayOutputStream(pdf.size + 8192)
                document.saveIncremental(output)
                return output.toByteArray()
            }
        } catch (t: Throwable) {
            throw PdfSignatureException(
                "Failed to add LTV validation info: ${t.message ?: t.javaClass.simpleName}",
                t
            )
        }
    }

    private fun addStreams(
        document: PDDocument,
        dss: COSDictionary,
        key: COSName,
        values: List<ByteArray>
    ): Int {
        if (values.isEmpty()) return 0

        val array = (dss.getDictionaryObject(key) as? COSArray)
            ?: COSArray().also { dss.setItem(key, it) }

        var added = 0
        for (value in values) {
            if (value.isEmpty()) continue
            val stream = document.document.createCOSStream()
            stream.createOutputStream(COSName.FLATE_DECODE).use { it.write(value) }
            array.add(stream)
            added++
        }
        return added
    }
}
