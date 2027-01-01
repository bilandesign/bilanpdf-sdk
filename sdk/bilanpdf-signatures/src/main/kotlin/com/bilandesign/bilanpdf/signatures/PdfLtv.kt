package com.bilandesign.bilanpdf.signatures

import com.tom_roush.pdfbox.cos.COSArray
import com.tom_roush.pdfbox.cos.COSDictionary
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.cos.COSStream
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.interactive.digitalsignature.PDSignature
import com.tom_roush.pdfbox.pdmodel.interactive.digitalsignature.SignatureInterface
import com.tom_roush.pdfbox.pdmodel.interactive.digitalsignature.SignatureOptions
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
                addVriEntries(document, dss, certificates, ocsps, crls)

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

    /**
     * Adds a PAdES-LTA archive timestamp: a document time-stamp signature
     * (`/Type /DocTimeStamp`, `/SubFilter /ETSI.RFC3161`) over the whole file,
     * including the DSS added by [addValidationInfo].
     *
     * @return the PDF with one more incremental revision.
     */
    @JvmStatic
    @JvmOverloads
    fun addArchiveTimestamp(
        pdf: ByteArray,
        timestampSource: TimestampSource,
        digestAlgorithm: String = "SHA-256",
        reservedBytes: Int = 16 * 1024
    ): ByteArray {
        require(reservedBytes >= 1024) { "reservedBytes must be at least 1024" }
        val digestOid = digestOid(digestAlgorithm)
            ?: throw PdfSignatureException("Unsupported digest algorithm $digestAlgorithm")

        try {
            val output = ByteArrayOutputStream(pdf.size + reservedBytes + 4096)
            PDDocument.load(pdf).use { document ->
                val signature = PDSignature().apply {
                    setType(COSName.DOC_TIME_STAMP)
                    setFilter(PDSignature.FILTER_ADOBE_PPKLITE)
                    setSubFilter(COSName.getPDFName("ETSI.RFC3161"))
                    signDate = java.util.Calendar.getInstance()
                }

                val signer = SignatureInterface { content ->
                    val bytes = content.readBytes()
                    val digest = java.security.MessageDigest.getInstance(digestAlgorithm)
                        .digest(bytes)
                    val requestGenerator = org.bouncycastle.tsp.TimeStampRequestGenerator()
                    requestGenerator.setCertReq(true)
                    val request = requestGenerator.generate(
                        digestOid,
                        digest,
                        java.math.BigInteger(64, java.security.SecureRandom())
                    )
                    val response = org.bouncycastle.tsp.TimeStampResponse(
                        timestampSource.request(request.encoded)
                    )
                    response.validate(request)
                    response.timeStampToken?.encoded
                        ?: throw PdfSignatureException("The timestamp authority returned no token")
                }

                val options = SignatureOptions().apply {
                    preferredSignatureSize = reservedBytes
                }
                try {
                    document.addSignature(signature, signer, options)
                    document.saveIncremental(output)
                } finally {
                    options.close()
                }
            }
            return output.toByteArray()
        } catch (t: Throwable) {
            throw PdfSignatureException(
                "Failed to add an archive timestamp: ${t.message ?: t.javaClass.simpleName}",
                t
            )
        }
    }

    /** OID of a digest algorithm accepted by RFC 3161. */
    private fun digestOid(algorithm: String): org.bouncycastle.asn1.ASN1ObjectIdentifier? =
        when (algorithm.uppercase()) {
            "SHA-1" -> org.bouncycastle.asn1.oiw.OIWObjectIdentifiers.idSHA1
            "SHA-256" -> org.bouncycastle.asn1.nist.NISTObjectIdentifiers.id_sha256
            "SHA-384" -> org.bouncycastle.asn1.nist.NISTObjectIdentifiers.id_sha384
            "SHA-512" -> org.bouncycastle.asn1.nist.NISTObjectIdentifiers.id_sha512
            else -> null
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
     * Adds one VRI entry for every signature dictionary. Each entry is keyed by
     * the uppercase SHA-1 of both the raw `/Contents` value and the trimmed DER
     * CMS object, because validators historically use either interpretation.
     * Entries reference the same DSS streams supplied to this update.
     */
    private fun addVriEntries(
        document: PDDocument,
        dss: COSDictionary,
        certificates: List<COSStream>,
        ocsps: List<COSStream>,
        crls: List<COSStream>
    ) {
        val signatures = document.signatureDictionaries
        if (signatures.isEmpty()) return

        val vri = (dss.getDictionaryObject(VRI) as? COSDictionary)
            ?: COSDictionary().also { dss.setItem(VRI, it) }
        var wroteEntry = false

        for (signature in signatures) {
            val contents = try {
                signature.contents
            } catch (_: Throwable) {
                null
            } ?: continue
            val trimmed = DerContents.trim(contents)
            if (trimmed.isEmpty()) continue

            val trimmedKey = sha1Hex(trimmed)
            val rawKey = sha1Hex(contents)

            val existingEntry = sequenceOf(trimmedKey, rawKey)
                .mapNotNull { key ->
                    vri.getDictionaryObject(COSName.getPDFName(key)) as? COSDictionary
                }
                .firstOrNull()
            val entry = existingEntry ?: COSDictionary()

            addReferences(entry, CERT, certificates)
            addReferences(entry, OCSP, ocsps)
            addReferences(entry, CRL, crls)

            vri.setItem(COSName.getPDFName(trimmedKey), entry)
            if (rawKey != trimmedKey) {
                vri.setItem(COSName.getPDFName(rawKey), entry)
            }

            entry.isNeedToBeUpdated = true
            wroteEntry = true
        }

        if (wroteEntry) {
            vri.isNeedToBeUpdated = true
        }
    }

    private fun sha1Hex(bytes: ByteArray): String {
        val digest = java.security.MessageDigest.getInstance("SHA-1").digest(bytes)
        return digest.joinToString("") { "%02X".format(it) }
    }

    private fun addReferences(entry: COSDictionary, key: COSName, streams: List<COSStream>) {
        if (streams.isEmpty()) return
        val array = (entry.getDictionaryObject(key) as? COSArray)
            ?: COSArray().also { entry.setItem(key, it) }
        streams.forEach { array.add(it) }
    }
}
