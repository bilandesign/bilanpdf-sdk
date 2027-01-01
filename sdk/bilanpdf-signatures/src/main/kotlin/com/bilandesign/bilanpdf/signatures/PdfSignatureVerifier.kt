package com.bilandesign.bilanpdf.signatures

import com.tom_roush.pdfbox.cos.COSArray
import com.tom_roush.pdfbox.cos.COSDictionary
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.interactive.digitalsignature.PDSignature
import org.bouncycastle.asn1.ASN1OctetString
import org.bouncycastle.asn1.cms.AttributeTable
import org.bouncycastle.asn1.cms.ContentInfo
import org.bouncycastle.asn1.cms.Time
import org.bouncycastle.asn1.pkcs.PKCSObjectIdentifiers
import org.bouncycastle.asn1.x509.KeyPurposeId
import org.bouncycastle.cert.X509CertificateHolder
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter
import org.bouncycastle.cms.CMSSignedData
import org.bouncycastle.cms.SignerInformation
import org.bouncycastle.cms.jcajce.JcaSimpleSignerInfoVerifierBuilder
import org.bouncycastle.jce.provider.BouncyCastleProvider
import org.bouncycastle.tsp.TimeStampToken
import java.security.MessageDigest
import java.security.Signature
import java.security.cert.CertPathValidator
import java.security.cert.CertificateFactory
import java.security.cert.PKIXParameters
import java.security.cert.TrustAnchor
import java.security.cert.X509Certificate
import java.util.Date

/**
 * Result of checking one signature dictionary in a PDF.
 *
 * [valid] is true only when the CMS signature verifies and its signed message
 * digest matches the bytes covered by `/ByteRange`. It does not imply trust in
 * the signer's identity; see [chainTrusted].
 */
data class PdfSignatureInfo(
    val signerName: String?,
    val signerSubject: String?,
    val signerIssuer: String?,
    val signingTime: Date?,
    val reason: String?,
    val location: String?,
    val contactInfo: String?,
    val subFilter: String?,
    val digestAlgorithm: String?,
    val signatureAlgorithmOid: String?,
    val coversWholeDocument: Boolean,
    val signatureValid: Boolean,
    val digestMatches: Boolean,
    /**
     * True when the excluded ByteRange gap contains only this signature's
     * `/Contents` token. A false value means unsigned bytes may sit inside
     * the ByteRange layout.
     */
    val contentsGapValid: Boolean = true,
    val chainTrusted: Boolean?,
    /** True for a PAdES-LTA archive timestamp (`/Type /DocTimeStamp`). */
    val isDocumentTimestamp: Boolean = false,
    /** DocMDP certification permission (1..3), or null when not a certification signature. */
    val docMdpPermission: Int? = null,
    /** FieldMDP transform action (e.g. `All`, `Include`, `Exclude`), or null. */
    val fieldMdpAction: String? = null,
    /** Field names listed by a FieldMDP `Include`/`Exclude` transform. */
    val fieldMdpFields: List<String> = emptyList(),
    /**
     * Result of verifying the CMS unsigned `signatureTimeStampToken`, or null
     * when the signature carries no embedded RFC 3161 timestamp.
     */
    val embeddedTimestampValid: Boolean? = null,
    /** Generation time of the embedded timestamp token, when present. */
    val embeddedTimestampTime: Date? = null,
    /**
     * Semantic changes found between this signature's signed revision and the
     * final PDF (form fills, signatures, annotations, page content, other).
     */
    val changesSinceSignature: List<PdfSignatureChange> = emptyList(),
    /**
     * Whether [changesSinceSignature] comply with this signature's DocMDP
     * permission, or null when the signature is not a DocMDP certification
     * signature. `valid` stays the cryptographic result and does not include
     * this policy check.
     */
    val docMdpSatisfied: Boolean? = null,
    /**
     * Whether later form-field changes comply with this signature's FieldMDP
     * transform, or null when the signature carries no FieldMDP.
     */
    val fieldMdpSatisfied: Boolean? = null,
    /** Revocation status derived from OCSP/CRL streams embedded in the DSS. */
    val embeddedRevocation: PdfEmbeddedRevocation? = null,
    /** True when `/DSS /VRI` contains a raw or trimmed content key for this signature. */
    val vriEntryPresent: Boolean = false
) {
    val valid: Boolean
        get() = signatureValid &&
            digestMatches &&
            contentsGapValid &&
            embeddedTimestampValid != false
}

/** One AcroForm signature field and its current signed state. */
data class PdfSignatureFieldInfo(
    val name: String?,
    val signed: Boolean,
    val pageIndex: Int?,
    val left: Float,
    val bottom: Float,
    val width: Float,
    val height: Float
)

/**
 * Verifies cryptographic signatures embedded in a PDF.
 *
 * Pass [trustedRoots] to validate the certificate chain with PKIX; without
 * roots, [PdfSignatureInfo.chainTrusted] is `null` (not evaluated).
 */
object PdfSignatureVerifier {

    @JvmOverloads
    @JvmStatic
    fun verifyAll(
        pdf: ByteArray,
        trustedRoots: Set<X509Certificate> = emptySet()
    ): List<PdfSignatureInfo> {
        try {
            PDDocument.load(pdf).use { document ->
                val dssCertificates = runCatching { extractDssCertificates(document) }
                    .getOrDefault(emptyList())
                val dssRevocation = runCatching { extractDssRevocation(document) }
                    .getOrDefault(DssRevocationMaterial())
                val vriKeys = runCatching { extractDssVriKeys(document) }
                    .getOrDefault(emptySet())
                val dictionaries = document.signatureDictionaries
                return dictionaries.map {
                    info(
                        it,
                        pdf,
                        trustedRoots,
                        document,
                        dssCertificates,
                        dssRevocation,
                        vriKeys
                    )
                }
            }
        } catch (e: PdfSignatureException) {
            throw e
        } catch (t: Throwable) {
            throw PdfSignatureException(
                "Failed to verify PDF signatures: ${t.message ?: t.javaClass.simpleName}",
                t
            )
        }
    }

    @JvmOverloads
    @JvmStatic
    fun verifyLast(
        pdf: ByteArray,
        trustedRoots: Set<X509Certificate> = emptySet()
    ): PdfSignatureInfo =
        verifyAll(pdf, trustedRoots).lastOrNull()
            ?: throw PdfSignatureException("The PDF has no signatures")

    /**
     * Lists the AcroForm signature fields in [pdf] with their signed state,
     * page index and widget rectangle (PDF points, bottom-left origin).
     */
    @JvmStatic
    fun signatureFields(pdf: ByteArray): List<PdfSignatureFieldInfo> {
        try {
            PDDocument.load(pdf).use { document ->
                val pages = document.pages.toList()
                return document.signatureFields.map { field ->
                    val widget = field.widgets.firstOrNull()
                    val rect = widget?.rectangle
                    val widgetPage = widget?.page
                    val pageIndex = if (widgetPage == null) {
                        null
                    } else {
                        pages.indexOfFirst { it.cosObject == widgetPage.cosObject }
                            .takeIf { it >= 0 }
                    }
                    PdfSignatureFieldInfo(
                        name = field.partialName,
                        signed = field.signature != null,
                        pageIndex = pageIndex,
                        left = rect?.lowerLeftX ?: 0f,
                        bottom = rect?.lowerLeftY ?: 0f,
                        width = rect?.width ?: 0f,
                        height = rect?.height ?: 0f
                    )
                }
            }
        } catch (e: PdfSignatureException) {
            throw e
        } catch (t: Throwable) {
            throw PdfSignatureException(
                "Failed to read PDF signature fields: ${t.message ?: t.javaClass.simpleName}",
                t
            )
        }
    }

    private fun info(
        signature: PDSignature,
        pdf: ByteArray,
        trustedRoots: Set<X509Certificate>,
        finalDocument: PDDocument,
        dssCertificates: List<X509Certificate> = emptyList(),
        dssRevocation: DssRevocationMaterial = DssRevocationMaterial(),
        vriKeys: Set<String> = emptySet()
    ): PdfSignatureInfo {
        val range = signature.byteRange
        if (range == null || range.size != 4 ||
            range[0] != 0 || range[1] < 0 || range[2] < 0 || range[3] < 0 ||
            range[1].toLong() > range[2].toLong() ||
            range[2].toLong() + range[3].toLong() > pdf.size.toLong()
        ) {
            throw PdfSignatureException("Invalid signature byte range")
        }

        val signedContent = signature.getSignedContent(pdf)
        val rawContents = signature.getContents(pdf)
        val contentsGapValid =
            SignatureByteRange.validateContentsGap(pdf, range, rawContents)

        if (isDocumentTimestamp(signature)) {
            return timestampInfo(
                signature,
                pdf,
                range,
                signedContent,
                rawContents,
                trustedRoots,
                contentsGapValid
            )
        }

        val cleaned = DerContents.trim(rawContents)
        val contents = if (cleaned.isEmpty()) {
            throw PdfSignatureException("Signature has empty contents")
        } else {
            cleaned
        }

        val cms = try {
            CMSSignedData(contents)
        } catch (t: Throwable) {
            throw PdfSignatureException("Signature contents are not valid CMS", t)
        }

        val provider = BouncyCastleProvider()
        val holders = cms.certificates.getMatches(null).mapNotNull {
            it as? X509CertificateHolder
        }
        val converter = JcaX509CertificateConverter().setProvider(provider)
        val cmsCertificates = holders.mapNotNull {
            try {
                converter.getCertificate(it)
            } catch (_: Throwable) {
                null
            }
        }
        // DSS certificates are part of the same PDF revision and may carry the
        // intermediate/root certificates omitted from the CMS SignedData.
        val allCertificates = (cmsCertificates + dssCertificates)
            .distinctBy { certificate ->
                MessageDigest.getInstance("SHA-256").digest(certificate.encoded).toList()
            }

        val signers = cms.signerInfos.signers.toList()
        var allSignaturesValid = signers.isNotEmpty()
        var allDigestsMatch = signers.isNotEmpty()
        var primaryCertificate: X509Certificate? = null
        var digestAlgorithm: String? = null
        var signatureAlgorithmOid: String? = null
        var attributeTime: Date? = null
        var timestampSeen = false
        var allTimestampsValid = true
        var timestampTime: Date? = null

        for (signer in signers) {
            val holder = holders.firstOrNull {
                it.issuer == signer.sid.issuer && it.serialNumber == signer.sid.serialNumber
            } ?: matchBySubjectKeyIdentifier(signer, holders)
            val certificate = holder?.let {
                try {
                    converter.getCertificate(it)
                } catch (_: Throwable) {
                    null
                }
            }
            if (primaryCertificate == null) {
                primaryCertificate = certificate
                digestAlgorithm = digestName(signer.digestAlgOID)
                signatureAlgorithmOid = signer.encryptionAlgOID
            }

            val signatureOk = certificate != null &&
                verifySignature(signer, certificate, signedContent, provider)
            allSignaturesValid = allSignaturesValid && signatureOk

            val digestOk = verifyDigest(signer, signedContent, provider)
            allDigestsMatch = allDigestsMatch && digestOk

            val embeddedTimestamp = verifyEmbeddedTimestamp(signer, provider)
            if (embeddedTimestamp != null) {
                timestampSeen = true
                allTimestampsValid = allTimestampsValid && embeddedTimestamp.first
                if (timestampTime == null) timestampTime = embeddedTimestamp.second
            }

            if (attributeTime == null) {
                attributeTime = signingTime(signer)
            }
        }

        val leaf = primaryCertificate ?: allCertificates.firstOrNull()
        val coversWholeDocument =
            range[0] == 0 && range[2].toLong() + range[3].toLong() == pdf.size.toLong()
        val chainTrusted = if (trustedRoots.isEmpty() || leaf == null) {
            null
        } else {
            chainTrusted(leaf, allCertificates, trustedRoots)
        }
        val constraints = signatureConstraints(signature)
        val docMdpPermission = constraints.docMdpPermission
        val fieldMdpAction = constraints.fieldMdpAction
        val changesSinceSignature = if (coversWholeDocument) {
            emptyList()
        } else {
            laterChanges(pdf, range, finalDocument)
        }
        val issuerCertificate = leaf?.let { resolveIssuerCertificate(it, allCertificates) }
        val embeddedRevocation = leaf?.let {
            DssRevocationVerifier.evaluate(
                leaf = it,
                issuer = issuerCertificate,
                chain = allCertificates,
                material = dssRevocation
            )
        }
        val vriEntryPresent = vriKeys.isNotEmpty() && rawContents?.isNotEmpty() == true &&
            (
                sha1Hex(rawContents) in vriKeys ||
                    sha1Hex(DerContents.trim(rawContents)) in vriKeys
                )

        return PdfSignatureInfo(
            signerName = leaf?.let { commonName(it.subjectX500Principal.name) },
            signerSubject = leaf?.subjectX500Principal?.name,
            signerIssuer = leaf?.issuerX500Principal?.name,
            signingTime = attributeTime ?: signature.signDate?.time,
            reason = signature.reason,
            location = signature.location,
            contactInfo = signature.contactInfo,
            subFilter = signature.subFilter,
            digestAlgorithm = digestAlgorithm,
            signatureAlgorithmOid = signatureAlgorithmOid,
            coversWholeDocument = coversWholeDocument,
            signatureValid = allSignaturesValid,
            digestMatches = allDigestsMatch,
            contentsGapValid = contentsGapValid,
            chainTrusted = chainTrusted,
            docMdpPermission = constraints.docMdpPermission,
            fieldMdpAction = constraints.fieldMdpAction,
            fieldMdpFields = constraints.fieldMdpFields,
            embeddedTimestampValid = if (timestampSeen) allTimestampsValid else null,
            embeddedTimestampTime = timestampTime,
            changesSinceSignature = changesSinceSignature,
            docMdpSatisfied = SignatureChangeAnalysis.docMdpSatisfied(
                docMdpPermission,
                changesSinceSignature
            ),
            fieldMdpSatisfied = SignatureChangeAnalysis.fieldMdpSatisfied(
                fieldMdpAction,
                constraints.fieldMdpFields,
                changesSinceSignature
            ),
            embeddedRevocation = embeddedRevocation,
            vriEntryPresent = vriEntryPresent
        )
    }

    /**
     * Loads the signed revision (bytes covered by the ByteRange) and compares
     * it with the final document to classify later changes.
     */
    private fun laterChanges(
        pdf: ByteArray,
        range: IntArray,
        finalDocument: PDDocument
    ): List<PdfSignatureChange> {
        val signedEnd = range[2].toLong() + range[3].toLong()
        if (signedEnd >= pdf.size.toLong()) return emptyList()
        val baselineBytes = pdf.copyOfRange(0, signedEnd.toInt())
        val changes = try {
            PDDocument.load(baselineBytes).use { baseline ->
                SignatureChangeAnalysis.changesBetween(baseline, finalDocument)
            }
        } catch (_: Throwable) {
            return listOf(
                PdfSignatureChange(
                    PdfSignatureChangeKind.OTHER,
                    description = "The signed revision could not be parsed for change classification"
                )
            )
        }
        if (changes.isNotEmpty()) return changes
        return listOf(
            PdfSignatureChange(
                PdfSignatureChangeKind.OTHER,
                description = "Bytes were appended after the signed revision without a recognized PDF update"
            )
        )
    }

    private data class SignatureConstraints(
        val docMdpPermission: Int?,
        val fieldMdpAction: String?,
        val fieldMdpFields: List<String>
    )

    /**
     * Reads the DocMDP certification level and FieldMDP action/fields from the
     * signature `/Reference` array.
     */
    private fun signatureConstraints(signature: PDSignature): SignatureConstraints {
        val references = signature.cosObject
            .getDictionaryObject(COSName.REFERENCE) as? COSArray
            ?: return SignatureConstraints(null, null, emptyList())
        var docMdp: Int? = null
        var fieldMdp: String? = null
        var fieldMdpFields: List<String> = emptyList()
        for (index in 0 until references.size()) {
            val reference = references.getObject(index) as? COSDictionary ?: continue
            val params = reference
                .getDictionaryObject(COSName.TRANSFORM_PARAMS) as? COSDictionary
                ?: continue
            when (reference.getNameAsString(COSName.TRANSFORM_METHOD)) {
                "DocMDP" -> {
                    val permission = params.getInt(COSName.getPDFName("P"), 0)
                    if (permission in 1..3) docMdp = permission
                }
                "FieldMDP" -> {
                    val action = when (
                        val base = params.getDictionaryObject(COSName.getPDFName("Action"))
                    ) {
                        is COSName -> base.name
                        is com.tom_roush.pdfbox.cos.COSString -> base.string
                        else -> null
                    }
                    if (!action.isNullOrBlank()) fieldMdp = action
                    val fields = params
                        .getDictionaryObject(COSName.FIELDS) as? COSArray
                    fieldMdpFields = fields?.let { array ->
                        (0 until array.size()).mapNotNull { i ->
                            val item = array.getObject(i)
                            when (item) {
                                is com.tom_roush.pdfbox.cos.COSString -> item.string
                                is COSName -> item.name
                                else -> null
                            }
                        }
                    }.orEmpty()
                }
            }
        }
        return SignatureConstraints(docMdp, fieldMdp, fieldMdpFields)
    }

    private fun isDocumentTimestamp(signature: PDSignature): Boolean {
        val type = signature.cosObject.getDictionaryObject(COSName.TYPE)
        return type == COSName.DOC_TIME_STAMP || signature.subFilter == "ETSI.RFC3161"
    }

    /**
     * Verifies a PAdES-LTA document timestamp: the RFC 3161 token signature and
     * its message imprint over the signed bytes.
     */
    private fun timestampInfo(
        signature: PDSignature,
        pdf: ByteArray,
        range: IntArray,
        signedContent: ByteArray,
        rawContents: ByteArray,
        trustedRoots: Set<X509Certificate>,
        contentsGapValid: Boolean
    ): PdfSignatureInfo {
        val trimmed = DerContents.trim(rawContents)
        if (trimmed.isEmpty()) throw PdfSignatureException("Timestamp has empty contents")

        val token = try {
            org.bouncycastle.tsp.TimeStampToken(
                org.bouncycastle.asn1.cms.ContentInfo.getInstance(
                    org.bouncycastle.asn1.ASN1Primitive.fromByteArray(trimmed)
                )
            )
        } catch (t: Throwable) {
            throw PdfSignatureException("Timestamp contents are not a valid RFC 3161 token", t)
        }

        val info = token.timeStampInfo
        val digestAlgorithm = digestName(info.hashAlgorithm.algorithm.id)
        val digestMatches = digestAlgorithm != null && try {
            java.security.MessageDigest.getInstance(digestAlgorithm)
                .digest(signedContent)
                .contentEquals(info.messageImprintDigest)
        } catch (_: Throwable) {
            false
        }

        val provider = BouncyCastleProvider()
        val holders = token.certificates.getMatches(null).mapNotNull {
            it as? org.bouncycastle.cert.X509CertificateHolder
        }
        val converter = JcaX509CertificateConverter().setProvider(provider)
        val certificates = holders.mapNotNull {
            try {
                converter.getCertificate(it)
            } catch (_: Throwable) {
                null
            }
        }
        val sid = token.sid
        val certificate = holders
            .firstOrNull { it.issuer == sid.issuer && it.serialNumber == sid.serialNumber }
            ?.let {
                try {
                    converter.getCertificate(it)
                } catch (_: Throwable) {
                    null
                }
            }

        val signatureValid = if (certificate == null) {
            false
        } else {
            try {
                token.validate(
                    org.bouncycastle.cms.jcajce.JcaSimpleSignerInfoVerifierBuilder()
                        .setProvider(provider)
                        .build(certificate)
                )
                true
            } catch (_: Throwable) {
                false
            }
        }

        val coversWholeDocument =
            range[0] == 0 && range[2].toLong() + range[3].toLong() == pdf.size.toLong()
        val chainTrusted = if (trustedRoots.isEmpty() || certificate == null) {
            null
        } else {
            chainTrusted(certificate, certificates, trustedRoots)
        }

        return PdfSignatureInfo(
            signerName = certificate?.let { commonName(it.subjectX500Principal.name) },
            signerSubject = certificate?.subjectX500Principal?.name,
            signerIssuer = certificate?.issuerX500Principal?.name,
            signingTime = info.genTime,
            reason = null,
            location = null,
            contactInfo = null,
            subFilter = signature.subFilter,
            digestAlgorithm = digestAlgorithm,
            signatureAlgorithmOid = null,
            coversWholeDocument = coversWholeDocument,
            signatureValid = signatureValid,
            digestMatches = digestMatches,
            contentsGapValid = contentsGapValid,
            chainTrusted = chainTrusted,
            isDocumentTimestamp = true
        )
    }

    /**
     * Verifies the unsigned CMS `signatureTimeStampToken` attribute when
     * present: the RFC 3161 token signature, its message imprint over the
     * CMS signature value, and the TSA certificate's timeStamping EKU.
     *
     * @return null when no embedded timestamp exists; otherwise (valid, time).
     */
    private fun verifyEmbeddedTimestamp(
        signer: SignerInformation,
        provider: BouncyCastleProvider
    ): Pair<Boolean, Date?>? {
        val attributes = signer.unsignedAttributes ?: return null
        val attribute =
            attributes.get(PKCSObjectIdentifiers.id_aa_signatureTimeStampToken)
                ?: return null
        return try {
            val value = attribute.attrValues.getObjectAt(0)
                ?: return false to null
            val token = TimeStampToken(ContentInfo.getInstance(value))
            val info = token.timeStampInfo
            val time = info.genTime
            val digest = digestName(info.hashAlgorithm.algorithm.id)
                ?: return false to time
            val actual = MessageDigest.getInstance(digest, provider)
                .digest(signer.signature)
            if (!actual.contentEquals(info.messageImprintDigest)) {
                return false to time
            }

            val holders = token.certificates.getMatches(null).mapNotNull {
                it as? X509CertificateHolder
            }
            val sid = token.sid
            val holder = holders.firstOrNull {
                it.issuer == sid.issuer && it.serialNumber == sid.serialNumber
            } ?: return false to time
            val converter = JcaX509CertificateConverter().setProvider(provider)
            val certificate = try {
                converter.getCertificate(holder)
            } catch (_: Throwable) {
                null
            } ?: return false to time
            val extendedKeyUsage = certificate.extendedKeyUsage
            if (extendedKeyUsage == null ||
                !extendedKeyUsage.contains(KeyPurposeId.id_kp_timeStamping.id)
            ) {
                return false to time
            }

            token.validate(
                JcaSimpleSignerInfoVerifierBuilder()
                    .setProvider(provider)
                    .build(certificate)
            )
            true to time
        } catch (_: Throwable) {
            false to null
        }
    }

    private fun verifySignature(
        signer: SignerInformation,
        certificate: X509Certificate,
        signedContent: ByteArray,
        provider: BouncyCastleProvider
    ): Boolean {
        val digest = digestName(signer.digestAlgOID) ?: return false
        val algorithm = signatureAlgorithm(signer.encryptionAlgOID, digest) ?: return false
        val data = signer.encodedSignedAttributes ?: signedContent
        return try {
            val verifier = Signature.getInstance(algorithm, provider)
            verifier.initVerify(certificate.publicKey)
            verifier.update(data)
            verifier.verify(signer.signature)
        } catch (_: Throwable) {
            false
        }
    }

    private fun signatureAlgorithm(oid: String?, digest: String): String? {
        val bareDigest = digest.replace("-", "")
        return when (oid) {
            "1.2.840.113549.1.1.1" -> "${bareDigest}withRSA"
            "1.2.840.113549.1.1.4" -> "MD5withRSA"
            "1.2.840.113549.1.1.5" -> "SHA1withRSA"
            "1.2.840.113549.1.1.10" -> "${bareDigest}withRSA/PSS"
            "1.2.840.113549.1.1.11" -> "SHA256withRSA"
            "1.2.840.113549.1.1.12" -> "SHA384withRSA"
            "1.2.840.113549.1.1.13" -> "SHA512withRSA"
            "1.2.840.10040.4.1" -> "${bareDigest}withDSA"
            "2.16.840.1.101.3.4.3.1" -> "SHA224withDSA"
            "2.16.840.1.101.3.4.3.2" -> "SHA256withDSA"
            "1.2.840.10045.2.1" -> "${bareDigest}withECDSA"
            "1.2.840.10045.4.1" -> "SHA1withECDSA"
            "1.2.840.10045.4.3.2" -> "SHA256withECDSA"
            "1.2.840.10045.4.3.3" -> "SHA384withECDSA"
            "1.2.840.10045.4.3.4" -> "SHA512withECDSA"
            "1.3.101.112" -> "Ed25519"
            "1.3.101.113" -> "Ed448"
            else -> null
        }
    }

    /**
     * Fallback for CMS SignerInfo values that identify the signer by the
     * certificate's SubjectKeyIdentifier rather than issuer/serial.
     */
    private fun matchBySubjectKeyIdentifier(
        signer: SignerInformation,
        holders: List<X509CertificateHolder>
    ): X509CertificateHolder? {
        val signerKeyId = try {
            signer.sid.subjectKeyIdentifier
        } catch (_: Throwable) {
            null
        } ?: return null
        return holders.firstOrNull { holder ->
            val extension = holder.getExtension(
                org.bouncycastle.asn1.x509.Extension.subjectKeyIdentifier
            ) ?: return@firstOrNull false
            val keyId = org.bouncycastle.asn1.x509.SubjectKeyIdentifier.getInstance(
                extension.parsedValue
            ).keyIdentifier
            keyId.contentEquals(signerKeyId)
        }
    }

    private fun verifyDigest(
        signer: SignerInformation,
        signedContent: ByteArray,
        provider: BouncyCastleProvider
    ): Boolean {
        val attributes: AttributeTable = signer.signedAttributes ?: return false
        val attribute = attributes.get(PKCSObjectIdentifiers.pkcs_9_at_messageDigest)
            ?: return false
        val expected = attribute.attrValues.getObjectAt(0) as? ASN1OctetString ?: return false
        val algorithm = digestName(signer.digestAlgOID) ?: return false
        return try {
            val actual = MessageDigest.getInstance(algorithm, provider).digest(signedContent)
            expected.octets.contentEquals(actual)
        } catch (_: Throwable) {
            false
        }
    }

    private fun signingTime(signer: SignerInformation): Date? {
        val attributes = signer.signedAttributes ?: return null
        val attribute = attributes.get(PKCSObjectIdentifiers.pkcs_9_at_signingTime) ?: return null
        val value = attribute.attrValues.getObjectAt(0) ?: return null
        return try {
            Time.getInstance(value).date
        } catch (_: Throwable) {
            null
        }
    }

    private fun digestName(oid: String?): String? = when (oid) {
        "2.16.840.1.101.3.4.2.1" -> "SHA-256"
        "2.16.840.1.101.3.4.2.2" -> "SHA-384"
        "2.16.840.1.101.3.4.2.3" -> "SHA-512"
        "2.16.840.1.101.3.4.2.4" -> "SHA-224"
        "1.3.14.3.2.26" -> "SHA-1"
        else -> null
    }

    /** Reads X.509 certificates embedded in the PDF Document Security Store. */
    private fun extractDssCertificates(document: PDDocument): List<X509Certificate> {
        val dss = dssDictionary(document) ?: return emptyList()
        val factory = CertificateFactory.getInstance("X.509")
        return dssStreamBytes(dss, "Certs").mapNotNull { bytes ->
            try {
                factory.generateCertificate(bytes.inputStream()) as? X509Certificate
            } catch (_: Throwable) {
                // Ignore one malformed DSS certificate; CMS/trust anchors remain.
                null
            }
        }
    }

    /** Reads OCSP responses and CRLs embedded in the PDF Document Security Store. */
    private fun extractDssRevocation(document: PDDocument): DssRevocationMaterial {
        val dss = dssDictionary(document) ?: return DssRevocationMaterial()
        return DssRevocationMaterial(
            ocspResponses = dssStreamBytes(dss, "OCSPs"),
            crls = dssStreamBytes(dss, "CRLs")
        )
    }

    private fun dssDictionary(document: PDDocument): COSDictionary? =
        document.documentCatalog.cosObject
            .getDictionaryObject(COSName.getPDFName("DSS")) as? COSDictionary

    private fun extractDssVriKeys(document: PDDocument): Set<String> {
        val dss = dssDictionary(document) ?: return emptySet()
        val vri = dss.getDictionaryObject(COSName.getPDFName("VRI")) as? COSDictionary
            ?: return emptySet()
        return vri.keySet().map { it.name }.toSet()
    }

    private fun sha1Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-1").digest(bytes)
        return digest.joinToString("") { "%02X".format(it) }
    }

    private fun dssStreamBytes(dss: COSDictionary, arrayName: String): List<ByteArray> {
        val array = dss.getDictionaryObject(COSName.getPDFName(arrayName)) as? COSArray
            ?: return emptyList()
        val result = ArrayList<ByteArray>(array.size())
        for (index in 0 until array.size()) {
            val stream = array.getObject(index) as? com.tom_roush.pdfbox.cos.COSStream
                ?: continue
            try {
                stream.createInputStream().use { result += it.readBytes() }
            } catch (_: Throwable) {
                // Ignore one malformed DSS stream; other entries remain usable.
            }
        }
        return result
    }

    private fun resolveIssuerCertificate(
        leaf: X509Certificate,
        candidates: List<X509Certificate>
    ): X509Certificate? {
        if (leaf.subjectX500Principal == leaf.issuerX500Principal) return leaf
        val sameName = candidates.filter {
            it.subjectX500Principal == leaf.issuerX500Principal
        }
        if (sameName.size <= 1) return sameName.firstOrNull()

        val authorityKeyId = try {
            leaf.getExtensionValue(
                org.bouncycastle.asn1.x509.Extension.authorityKeyIdentifier.id
            )?.let {
                org.bouncycastle.asn1.x509.AuthorityKeyIdentifier.getInstance(
                    org.bouncycastle.asn1.ASN1Primitive.fromByteArray(
                        org.bouncycastle.asn1.ASN1OctetString.getInstance(it).octets
                    )
                ).keyIdentifier
            }
        } catch (_: Throwable) {
            null
        }
        if (authorityKeyId != null) {
            val keyMatch = sameName.firstOrNull { candidate ->
                try {
                    val ski = candidate.getExtensionValue(
                        org.bouncycastle.asn1.x509.Extension.subjectKeyIdentifier.id
                    ) ?: return@firstOrNull false
                    val keyId = org.bouncycastle.asn1.x509.SubjectKeyIdentifier.getInstance(
                        org.bouncycastle.asn1.ASN1Primitive.fromByteArray(
                            org.bouncycastle.asn1.ASN1OctetString.getInstance(ski).octets
                        )
                    ).keyIdentifier
                    keyId.contentEquals(authorityKeyId)
                } catch (_: Throwable) {
                    false
                }
            }
            if (keyMatch != null) return keyMatch
        }
        return sameName.firstOrNull()
    }

    private fun chainTrusted(
        leaf: X509Certificate,
        allCertificates: List<X509Certificate>,
        trustedRoots: Set<X509Certificate>
    ): Boolean {
        if (leaf in trustedRoots && leaf.subjectX500Principal == leaf.issuerX500Principal) {
            return true
        }
        val ordered = mutableListOf(leaf)
        val remaining = allCertificates.filter { it != leaf }.toMutableList()
        while (ordered.size < 12) {
            val last = ordered.last()
            if (last.subjectX500Principal == last.issuerX500Principal) break
            val issuer = remaining.firstOrNull {
                it.subjectX500Principal == last.issuerX500Principal
            } ?: break
            ordered.add(issuer)
            remaining.remove(issuer)
        }
        return try {
            val trustedEncoded = trustedRoots.map { it.encoded.toList() }.toSet()
            // PKIX CertPath contains the leaf/intermediates; the trust anchor
            // is supplied separately and should not be a path member.
            val pathCertificates = ordered.filterNot { it.encoded.toList() in trustedEncoded }
            val path = CertificateFactory.getInstance("X.509")
                .generateCertPath(pathCertificates)
            val anchors = trustedRoots.map { TrustAnchor(it, null) }.toSet()
            val params = PKIXParameters(anchors).apply { isRevocationEnabled = false }
            CertPathValidator.getInstance("PKIX").validate(path, params)
            true
        } catch (_: Throwable) {
            false
        }
    }

    private fun commonName(distinguishedName: String): String? =
        distinguishedName.split(',')
            .map { it.trim() }
            .firstOrNull { it.startsWith("CN=", ignoreCase = true) }
            ?.substring(3)
            ?.takeIf { it.isNotBlank() }
            ?: distinguishedName
}
