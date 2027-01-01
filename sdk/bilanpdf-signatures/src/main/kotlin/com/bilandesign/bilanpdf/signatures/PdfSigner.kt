package com.bilandesign.bilanpdf.signatures

import com.bilandesign.bilanpdf.BilanPdfException
import com.tom_roush.pdfbox.cos.COSArray
import com.tom_roush.pdfbox.cos.COSDictionary
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.interactive.digitalsignature.PDSignature
import com.tom_roush.pdfbox.pdmodel.interactive.digitalsignature.SignatureInterface
import com.tom_roush.pdfbox.pdmodel.interactive.digitalsignature.SignatureOptions
import com.tom_roush.pdfbox.pdmodel.interactive.digitalsignature.visible.PDVisibleSigProperties
import com.tom_roush.pdfbox.pdmodel.interactive.digitalsignature.visible.PDVisibleSignDesigner
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDAcroForm
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDSignatureField
import org.bouncycastle.asn1.cms.Attribute
import org.bouncycastle.asn1.cms.AttributeTable
import org.bouncycastle.asn1.cms.Time as CmsTime
import org.bouncycastle.asn1.ess.ESSCertIDv2
import org.bouncycastle.asn1.ess.SigningCertificateV2
import org.bouncycastle.asn1.pkcs.PKCSObjectIdentifiers
import org.bouncycastle.asn1.ASN1EncodableVector
import org.bouncycastle.asn1.DERSet
import org.bouncycastle.cert.jcajce.JcaX509CertificateHolder
import org.bouncycastle.cms.CMSProcessableByteArray
import org.bouncycastle.cms.CMSSignedData
import org.bouncycastle.cms.CMSSignedDataGenerator
import org.bouncycastle.cms.DefaultSignedAttributeTableGenerator
import org.bouncycastle.cms.jcajce.JcaSignerInfoGeneratorBuilder
import org.bouncycastle.jce.provider.BouncyCastleProvider
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import org.bouncycastle.operator.jcajce.JcaDigestCalculatorProviderBuilder
import org.bouncycastle.util.CollectionStore
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.security.PrivateKey
import java.security.cert.X509Certificate
import java.util.Calendar

/** Base exception for PDF digital-signature operations. */
class PdfSignatureException @JvmOverloads constructor(
    message: String,
    cause: Throwable? = null
) : BilanPdfException(message, cause)

/**
 * Key and certificate chain used to create a CMS signature.
 *
 * The first certificate must be the signer's own certificate; the rest are
 * intermediates up to (but not including) the trust anchor.
 */
data class SignerCredentials(
    val privateKey: PrivateKey,
    val certificateChain: List<X509Certificate>
) {
    init {
        require(certificateChain.isNotEmpty()) { "certificateChain must not be empty" }
    }

    companion object {
        /**
         * Loads the first key entry of a PKCS#12 (`.p12`/`.pfx`) keystore.
         *
         * [password] is required even for keystores with an empty password.
         * The supplied array is wiped with `'\u0000'` before this method
         * returns (on success and on failure); do not reuse it afterwards.
         */
        @JvmStatic
        fun fromPkcs12(input: java.io.InputStream, password: CharArray): SignerCredentials {
            try {
                try {
                    val store = java.security.KeyStore.getInstance("PKCS12")
                    input.use { store.load(it, password) }
                    val alias = store.aliases().toList().firstOrNull { store.isKeyEntry(it) }
                        ?: throw PdfSignatureException("The PKCS#12 file has no private key entry")
                    val key = store.getKey(alias, password) as? PrivateKey
                        ?: throw PdfSignatureException("The PKCS#12 entry '$alias' has no private key")
                    val chain = store.getCertificateChain(alias)
                        ?.mapNotNull { it as? X509Certificate }
                        .orEmpty()
                    if (chain.isEmpty()) {
                        throw PdfSignatureException("The PKCS#12 entry '$alias' has no certificate chain")
                    }
                    return SignerCredentials(key, chain)
                } catch (e: PdfSignatureException) {
                    throw e
                } catch (t: Throwable) {
                    throw PdfSignatureException(
                        "Cannot read the PKCS#12 keystore (wrong password or unsupported format)",
                        t
                    )
                }
            } finally {
                password.fill('\u0000')
            }
        }
    }
}

/**
 * Provides an RFC 3161 timestamp token for a CMS signature.
 *
 * Implementations send the DER-encoded request and return the DER response;
 * [HttpTimestampSource] is the production one and tests can inject a local TSA.
 */
fun interface TimestampSource {
    fun request(request: ByteArray): ByteArray
}

/**
 * Posts RFC 3161 timestamp requests to a Time-Stamp Authority over HTTP.
 *
 * The response is bounded by [maxResponseBytes] (default 8 MiB).
 */
class HttpTimestampSource @JvmOverloads constructor(
    private val url: String,
    private val timeoutMillis: Int = DEFAULT_TIMEOUT_MILLIS,
    private val maxResponseBytes: Int = NetworkLimits.DEFAULT_MAX_RESPONSE_BYTES
) : TimestampSource {

    init {
        NetworkLimits.validate(maxResponseBytes)
    }

    override fun request(request: ByteArray): ByteArray {
        val connection = java.net.URL(url).openConnection() as java.net.HttpURLConnection
        try {
            connection.requestMethod = "POST"
            connection.doOutput = true
            connection.connectTimeout = timeoutMillis
            connection.readTimeout = timeoutMillis
            connection.setRequestProperty("Content-Type", "application/timestamp-query")
            connection.setRequestProperty("Accept", "application/timestamp-reply")

            connection.outputStream.use { it.write(request) }
            if (connection.responseCode != java.net.HttpURLConnection.HTTP_OK) {
                throw PdfSignatureException(
                    "The timestamp authority responded with HTTP ${connection.responseCode}"
                )
            }
            return NetworkLimits.readBounded(
                connection,
                maxResponseBytes,
                "Timestamp authority"
            )
        } finally {
            connection.disconnect()
        }
    }

    private companion object {
        const val DEFAULT_TIMEOUT_MILLIS = 15_000
    }
}

/**
 * Metadata embedded in the signature dictionary.
 *
 * [reservedBytes] is the size of the `/Contents` placeholder; 16 KB fits a
 * typical RSA/EC signature with a few intermediate certificates.
 *
 * [visibleSignature] draws a stamp with the signer's name and the signature
 * image on the page; null creates an invisible signature.
 *
 * [signatureFieldName] names the AcroForm signature field. If a field with that
 * name exists and is unsigned, it is signed in place; if it does not exist it is
 * created. When null, an existing invisible field named by
 * [PdfVisibleSignature.fieldName] is used, or PDFBox's default field is created.
 *
 * [certificationPermission] turns the signature into a DocMDP certification
 * signature: 1 = no changes allowed, 2 = form filling and signing allowed,
 * 3 = form filling, signing and annotations allowed.
 *
 * [fieldMdp] restricts which form fields later updates may change.
 */
data class PdfSignatureOptions @JvmOverloads constructor(
    val name: String? = null,
    val reason: String? = null,
    val location: String? = null,
    val contactInfo: String? = null,
    val signingTime: Calendar = Calendar.getInstance(),
    val reservedBytes: Int = 16 * 1024,
    val signatureAlgorithm: String? = null,
    val password: String? = null,
    val visibleSignature: PdfVisibleSignature? = null,
    /** When set, the CMS signature gets an RFC 3161 timestamp token. */
    val timestampSource: TimestampSource? = null,
    /** AcroForm signature field to sign in place, or to create with this name. */
    val signatureFieldName: String? = null,
    /** DocMDP certification permission (1..3), or null for an approval signature. */
    val certificationPermission: Int? = null,
    /** FieldMDP restriction to write into the signature's `/Reference` array. */
    val fieldMdp: PdfFieldMdp? = null
) {
    init {
        require(reservedBytes >= 1024) { "reservedBytes must be at least 1024" }
        require(
            certificationPermission == null || certificationPermission in 1..3
        ) { "certificationPermission must be 1, 2 or 3" }
    }
}

/**
 * FieldMDP transform: [action] is `All`, `Include` or `Exclude`. [fields]
 * lists the affected field names and is required for `Include`/`Exclude`.
 */
data class PdfFieldMdp(
    val action: String,
    val fields: List<String> = emptyList()
) {
    init {
        require(action in ACTIONS) {
            "FieldMDP action must be one of $ACTIONS"
        }
        require(fields.all { it.isNotBlank() }) { "FieldMDP field names must not be blank" }
        if (action != "All") {
            require(fields.isNotEmpty()) { "FieldMDP $action requires field names" }
        }
    }

    companion object {
        private val ACTIONS = listOf("All", "Include", "Exclude")
    }
}

/**
 * A visible signature widget.
 *
 * [image] is a PNG/JPEG signature picture. The rectangle is in PDF points from
 * the page's lower-left corner, and [pageIndex] is zero-based.
 */
data class PdfVisibleSignature(
    val image: ByteArray,
    val pageIndex: Int,
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
    val fieldName: String? = null
) {
    init {
        require(image.isNotEmpty()) { "image must not be empty" }
        require(pageIndex >= 0) { "pageIndex must be >= 0" }
        require(width > 0f && height > 0f) { "width and height must be positive" }
    }

    // ByteArray needs explicit equals/hashCode in a data class.
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is PdfVisibleSignature) return false
        return pageIndex == other.pageIndex &&
            x == other.x && y == other.y &&
            width == other.width && height == other.height &&
            fieldName == other.fieldName &&
            image.contentEquals(other.image)
    }

    override fun hashCode(): Int {
        var result = image.contentHashCode()
        result = 31 * result + pageIndex
        result = 31 * result + x.hashCode()
        result = 31 * result + y.hashCode()
        result = 31 * result + width.hashCode()
        result = 31 * result + height.hashCode()
        result = 31 * result + (fieldName?.hashCode() ?: 0)
        return result
    }
}

/**
 * Appends an invisible cryptographic signature (detached CMS with
 * `ETSI.CAdES.detached` and ESS `signing-certificate-v2`, the PAdES Baseline
 * signing shape) as an incremental update.
 *
 * The source bytes are not modified; a new signed PDF is written to [output].
 * Documents with existing signatures are supported: the new signature covers
 * the previous revision too, but is added as a separate signature.
 *
 * This produces a PAdES-compatible signature CMS; full PAdES Baseline/LTV/LTA
 * conformance still requires validation with an external validator
 * (Adobe/DSS/veraPDF).
 */
object PdfSigner {

    /**
     * Signs [input] and writes the signed document to [output].
     *
     * @return verification details of the signature that was just added.
     */
    @JvmOverloads
    @JvmStatic
    fun sign(
        input: InputStream,
        output: OutputStream,
        credentials: SignerCredentials,
        options: PdfSignatureOptions = PdfSignatureOptions()
    ): PdfSignatureInfo {
        try {
            val sourceBytes = input.readBytes()
            val provider = BouncyCastleProvider()
            val algorithm = options.signatureAlgorithm
                ?: defaultSignatureAlgorithm(credentials.privateKey)

            val signedBytes = ByteArrayOutputStream(sourceBytes.size + options.reservedBytes + 4096)
            PDDocument.load(sourceBytes, options.password ?: "").use { document ->
                val signature = PDSignature().apply {
                    setFilter(PDSignature.FILTER_ADOBE_PPKLITE)
                    // PAdES Baseline uses ETSI.CAdES.detached (not adbe.pkcs7.detached).
                    setSubFilter(PDSignature.SUBFILTER_ETSI_CADES_DETACHED)
                    options.name?.let { name = it }
                    options.reason?.let { reason = it }
                    options.location?.let { location = it }
                    options.contactInfo?.let { contactInfo = it }
                    signDate = options.signingTime
                }

                val requestedFieldName = options.signatureFieldName
                    ?: options.visibleSignature?.fieldName
                prepareSignatureField(document, signature, requestedFieldName)
                val references = COSArray()
                options.certificationPermission?.let { permission ->
                    if (document.signatureDictionaries.isNotEmpty()) {
                        throw PdfSignatureException(
                            "A certification signature must be the first signature"
                        )
                    }
                    references.add(COSDictionary().apply {
                        setItem(COSName.TYPE, COSName.SIG_REF)
                        setItem(
                            COSName.TRANSFORM_METHOD,
                            COSName.getPDFName("DocMDP")
                        )
                        setItem(
                            COSName.TRANSFORM_PARAMS,
                            COSDictionary().apply {
                                setItem(
                                    COSName.TYPE,
                                    COSName.getPDFName("TransformParams")
                                )
                                setInt(COSName.getPDFName("P"), permission)
                                setName(COSName.getPDFName("V"), "1.2")
                            }
                        )
                    })
                }
                options.fieldMdp?.let { fieldMdp ->
                    references.add(COSDictionary().apply {
                        setItem(COSName.TYPE, COSName.SIG_REF)
                        setItem(
                            COSName.TRANSFORM_METHOD,
                            COSName.getPDFName("FieldMDP")
                        )
                        setItem(
                            COSName.TRANSFORM_PARAMS,
                            COSDictionary().apply {
                                setItem(
                                    COSName.TYPE,
                                    COSName.getPDFName("TransformParams")
                                )
                                setName(COSName.getPDFName("Action"), fieldMdp.action)
                                // ISO 32000 requires /Data (an indirect reference
                                // to the document catalog) for FieldMDP transforms.
                                setItem(
                                    COSName.getPDFName("Data"),
                                    document.documentCatalog.cosObject
                                )
                                if (fieldMdp.action != "All") {
                                    setItem(
                                        COSName.FIELDS,
                                        COSArray().apply {
                                            for (field in fieldMdp.fields) {
                                                add(
                                                    com.tom_roush.pdfbox.cos.COSString(
                                                        field
                                                    )
                                                )
                                            }
                                        }
                                    )
                                }
                            }
                        )
                    })
                }
                if (references.size() > 0) {
                    signature.cosObject.setItem(COSName.REFERENCE, references)
                }

                val signer = SignatureInterface { content ->
                    val data = content.readBytes()
                    val generator = CMSSignedDataGenerator()
                    val signerBuilder = JcaContentSignerBuilder(algorithm)
                        .setProvider(provider)
                        .build(credentials.privateKey)
                    val digestProvider = JcaDigestCalculatorProviderBuilder()
                        .setProvider(provider)
                        .build()
                    val leafCertificate = credentials.certificateChain.first()
                    val leafHolder = JcaX509CertificateHolder(leafCertificate)
                    val certificateHash = java.security.MessageDigest
                        .getInstance("SHA-256")
                        .digest(leafHolder.encoded)
                    val signingCertificateV2 = SigningCertificateV2(
                        ESSCertIDv2(certificateHash)
                    )
                    val signedAttributeVector = ASN1EncodableVector().apply {
                        add(
                            Attribute(
                                PKCSObjectIdentifiers.id_aa_signingCertificateV2,
                                DERSet(signingCertificateV2)
                            )
                        )
                        // Supply the configured time explicitly; otherwise
                        // DefaultSignedAttributeTableGenerator uses wall-clock now.
                        add(
                            Attribute(
                                PKCSObjectIdentifiers.pkcs_9_at_signingTime,
                                DERSet(CmsTime(options.signingTime.time))
                            )
                        )
                    }
                    val signedAttributes = AttributeTable(signedAttributeVector)
                    generator.addSignerInfoGenerator(
                        JcaSignerInfoGeneratorBuilder(digestProvider)
                            .setSignedAttributeGenerator(
                                DefaultSignedAttributeTableGenerator(signedAttributes)
                            )
                            .build(signerBuilder, leafCertificate)
                    )
                    val certificates = credentials.certificateChain.map {
                        JcaX509CertificateHolder(it)
                    }
                    generator.addCertificates(CollectionStore(certificates))
                    val cms = generator.generate(CMSProcessableByteArray(data), false)
                    val timestamp = options.timestampSource
                    if (timestamp == null) cms.encoded else cms.withTimestamp(timestamp).encoded
                }

                val signatureOptions = SignatureOptions()
                try {
                    signatureOptions.preferredSignatureSize = options.reservedBytes
                    options.visibleSignature?.let { visible ->
                        signatureOptions.page = visible.pageIndex
                        val designer = PDVisibleSignDesigner(
                            document,
                            visible.image.inputStream(),
                            visible.pageIndex + 1
                        )
                        designer.coordinates(
                            visible.x,
                            // The designer measures y from the top; expose the
                            // PDF-style bottom-left origin instead.
                            pageHeight(document, visible.pageIndex) - visible.y - visible.height
                        )
                        designer.width(visible.width)
                        designer.height(visible.height)
                        visible.fieldName?.let { designer.signatureFieldName(it) }

                        val properties = PDVisibleSigProperties().apply {
                            signerName(options.name ?: "")
                            signerLocation(options.location ?: "")
                            signatureReason(options.reason ?: "")
                            page(visible.pageIndex)
                            preferredSize(options.reservedBytes)
                            visualSignEnabled(true)
                            setPdVisibleSignature(designer)
                        }
                        properties.buildSignature()
                        signatureOptions.setVisualSignature(properties)
                    }
                    document.addSignature(signature, signer, signatureOptions)
                    options.certificationPermission?.let {
                        val perms = document.documentCatalog.cosObject
                            .getDictionaryObject(COSName.PERMS) as? COSDictionary
                            ?: COSDictionary()
                        perms.setItem(COSName.getPDFName("DocMDP"), signature.cosObject)
                        document.documentCatalog.cosObject.setItem(COSName.PERMS, perms)
                        document.documentCatalog.cosObject.setNeedToBeUpdated(true)
                        perms.setNeedToBeUpdated(true)
                        signature.cosObject.setNeedToBeUpdated(true)
                    }
                    // The options own the appearance COSDocument: they must stay
                    // open until the incremental update is written.
                    document.saveIncremental(signedBytes)
                } finally {
                    signatureOptions.close()
                }
            }

            val result = signedBytes.toByteArray()
            output.write(result)

            val info = PdfSignatureVerifier.verifyLast(result)
            if (!info.valid) {
                throw PdfSignatureException("Signature was written but failed self-verification")
            }
            return info
        } catch (e: PdfSignatureException) {
            throw e
        } catch (e: BilanPdfException) {
            throw e
        } catch (t: Throwable) {
            throw PdfSignatureException("Failed to sign PDF: ${t.message ?: t.javaClass.simpleName}", t)
        }
    }

    /**
     * Selects an existing unsigned AcroForm signature field by [fieldName] or
     * creates a new signature field with that name and links [signature] to it.
     */
    private fun prepareSignatureField(
        document: PDDocument,
        signature: PDSignature,
        fieldName: String?
    ) {
        if (fieldName == null) return
        val existing = document.signatureFields.firstOrNull { it.partialName == fieldName }
        if (existing != null) {
            if (existing.signature != null) {
                throw PdfSignatureException("Signature field '$fieldName' is already signed")
            }
            existing.value = signature
            return
        }
        val acroForm = document.documentCatalog.getAcroForm(null) ?: PDAcroForm(document).also {
            document.documentCatalog.acroForm = it
        }
        if (acroForm.fieldTree.toList().any { it.partialName == fieldName }) {
            throw PdfSignatureException(
                "A non-signature form field named '$fieldName' already exists"
            )
        }
        val field = PDSignatureField(acroForm).apply {
            partialName = fieldName
            value = signature
        }
        acroForm.fields.add(field)
    }

    /**
     * Requests an RFC 3161 timestamp over the signature value and adds it as
     * the `id-aa-signatureTimeStampToken` unsigned attribute.
     */
    private fun CMSSignedData.withTimestamp(source: TimestampSource): CMSSignedData {
        val signer = signerInfos.signers.firstOrNull()
            ?: throw PdfSignatureException("CMS data has no signer")
        val digestAlgorithm = digestName(signer.digestAlgOID)
            ?: throw PdfSignatureException(
                "Unsupported digest algorithm ${signer.digestAlgOID} for timestamping"
            )
        val digest = java.security.MessageDigest.getInstance(digestAlgorithm)
            .digest(signer.signature)

        val request = org.bouncycastle.tsp.TimeStampRequestGenerator()
            .apply { setCertReq(true) }
            .generate(
                org.bouncycastle.asn1.ASN1ObjectIdentifier(signer.digestAlgOID),
                digest,
                java.math.BigInteger(64, java.security.SecureRandom())
            )

        val response = org.bouncycastle.tsp.TimeStampResponse(source.request(request.encoded))
        try {
            response.validate(request)
        } catch (t: Throwable) {
            throw PdfSignatureException("The timestamp authority response is invalid", t)
        }
        val token = response.timeStampToken
            ?: throw PdfSignatureException("The timestamp authority returned no token")

        val timestampAttribute = org.bouncycastle.asn1.cms.Attribute(
            org.bouncycastle.asn1.pkcs.PKCSObjectIdentifiers.id_aa_signatureTimeStampToken,
            org.bouncycastle.asn1.DERSet(
                org.bouncycastle.asn1.ASN1Primitive.fromByteArray(token.encoded)
            )
        )
        val unsigned = signer.unsignedAttributes?.let { existing ->
            val vector = existing.toASN1EncodableVector()
            vector.add(timestampAttribute)
            org.bouncycastle.asn1.cms.AttributeTable(vector)
        } ?: org.bouncycastle.asn1.cms.AttributeTable(timestampAttribute)

        val replaced = org.bouncycastle.cms.SignerInformation.replaceUnsignedAttributes(
            signer,
            unsigned
        ) ?: throw PdfSignatureException("Cannot attach the timestamp to the signature")

        return org.bouncycastle.cms.CMSSignedData.replaceSigners(
            this,
            org.bouncycastle.cms.SignerInformationStore(listOf(replaced))
        )
    }

    private fun digestName(oid: String): String? = when (oid) {
        "2.16.840.1.101.3.4.2.1" -> "SHA-256"
        "2.16.840.1.101.3.4.2.2" -> "SHA-384"
        "2.16.840.1.101.3.4.2.3" -> "SHA-512"
        "2.16.840.1.101.3.4.2.4" -> "SHA-224"
        "1.3.14.3.2.26" -> "SHA-1"
        else -> null
    }

    private fun pageHeight(document: PDDocument, pageIndex: Int): Float {
        val page = document.pages[pageIndex]
        return (page.cropBox ?: page.mediaBox).height
    }

    private fun defaultSignatureAlgorithm(key: PrivateKey): String =
        when (key.algorithm.uppercase()) {
            "RSA" -> "SHA256withRSA"
            "EC", "ECDSA" -> "SHA256withECDSA"
            "DSA" -> "SHA256withDSA"
            "ED25519" -> "Ed25519"
            "ED448" -> "Ed448"
            else -> throw PdfSignatureException(
                "Unsupported key algorithm '${key.algorithm}'; set PdfSignatureOptions.signatureAlgorithm"
            )
        }
}
