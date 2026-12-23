package com.bilandesgin.bilanpdf.signatures

import com.tom_roush.pdfbox.cos.COSArray
import com.tom_roush.pdfbox.cos.COSDictionary
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.cos.COSStream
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
 * Adds a DSS (Document Security Store) and a VRI entry to an already signed
 * PDF as an incremental update, so the existing signature stays valid.
 *
 * The DSS carries the certificates and revocation data that a verifier needs
 * after the signer's certificate expires. Fetching OCSP/CRL data and archive
 * timestamps (PAdES-LTA) are left to the caller; this class only embeds what it
 * is given.
 */
object PdfLtv {

    private val DSS = COSName.getPDFName("DSS")
    private val CERTS = COSName.getPDFName("Certs")
    private val OCSPS = COSName.getPDFName("OCSPs")
    private val CRLS = COSName.getPDFName("CRLs")
    private val VRI = COSName.getPDFName("VRI")
    private val CERT = COSName.getPDFName("Cert")
    private val OCSP = COSName.getPDFName("OCSP")
    private val CRL = COSName.getPDFName("CRL")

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

                val certificates = addStreams(document, dss, CERTS, material.certificates)
                val ocsps = addStreams(document, dss, OCSPS, material.ocspResponses)
                val crls = addStreams(document, dss, CRLS, material.crls)

                if (certificates.size + ocsps.size + crls.size == 0) return pdf
                addVri(document, dss, certificates, ocsps, crls)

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
    ): List<COSStream> {
        if (values.isEmpty()) return emptyList()

        val array = (dss.getDictionaryObject(key) as? COSArray)
            ?: COSArray().also { dss.setItem(key, it) }

        val added = mutableListOf<COSStream>()
        for (value in values) {
            if (value.isEmpty()) continue
            val stream = document.document.createCOSStream()
            stream.createOutputStream(COSName.FLATE_DECODE).use { it.write(value) }
            array.add(stream)
            added.add(stream)
        }
        return added
    }

    /**
     * Adds a VRI entry keyed by the uppercase SHA-1 of the signature contents,
     * referencing the same streams as the DSS (as PAdES expects).
     */
    private fun addVri(
        document: PDDocument,
        dss: COSDictionary,
        certificates: List<COSStream>,
        ocsps: List<COSStream>,
        crls: List<COSStream>
    ) {
        val signature = document.signatureDictionaries.lastOrNull() ?: return
        val contents = signature.contents ?: return
        val trimmed = DerContents.trim(contents)
        if (trimmed.isEmpty()) return

        val digest = java.security.MessageDigest.getInstance("SHA-1").digest(trimmed)
        val key = digest.joinToString("") { "%02X".format(it) }

        val vri = (dss.getDictionaryObject(VRI) as? COSDictionary)
            ?: COSDictionary().also { dss.setItem(VRI, it) }
        val entry = (vri.getDictionaryObject(COSName.getPDFName(key)) as? COSDictionary)
            ?: COSDictionary().also { vri.setItem(COSName.getPDFName(key), it) }

        addReferences(entry, CERT, certificates)
        addReferences(entry, OCSP, ocsps)
        addReferences(entry, CRL, crls)

        vri.isNeedToBeUpdated = true
        entry.isNeedToBeUpdated = true
    }

    private fun addReferences(entry: COSDictionary, key: COSName, streams: List<COSStream>) {
        if (streams.isEmpty()) return
        val array = (entry.getDictionaryObject(key) as? COSArray)
            ?: COSArray().also { entry.setItem(key, it) }
        streams.forEach { array.add(it) }
    }
}
