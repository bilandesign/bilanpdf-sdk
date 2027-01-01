package com.bilandesign.bilanpdf.signatures

import org.bouncycastle.cert.X509CertificateHolder
import org.bouncycastle.cert.ocsp.BasicOCSPResp
import org.bouncycastle.cert.ocsp.CertificateStatus
import org.bouncycastle.cert.ocsp.OCSPResp
import org.bouncycastle.cert.ocsp.RevokedStatus
import org.bouncycastle.operator.jcajce.JcaContentVerifierProviderBuilder
import org.bouncycastle.operator.jcajce.JcaDigestCalculatorProviderBuilder
import java.security.cert.CRL
import java.security.cert.CertificateFactory
import java.security.cert.X509CRL
import java.security.cert.X509Certificate
import java.util.Date

/** Revocation state derived from material embedded in the PDF DSS. */
enum class PdfRevocationStatus {
    /** A valid OCSP/CRL response explicitly reports the certificate as good. */
    GOOD,

    /** A valid OCSP/CRL response reports the certificate as revoked. */
    REVOKED,

    /** Revocation material exists but does not give a trustworthy status. */
    UNKNOWN
}

/**
 * Result of checking DSS-embedded OCSP/CRL material for one signing certificate.
 *
 * [valid] means the selected response/CRL itself parsed and its signature
 * verified. It does not imply that the signer chain is trusted.
 */
data class PdfEmbeddedRevocation(
    val status: PdfRevocationStatus,
    /** `OCSP` or `CRL`. */
    val source: String,
    val valid: Boolean,
    val checkedAt: Date? = null,
    val nextUpdate: Date? = null,
    val detail: String? = null
)

/** OCSP/CRL bytes extracted from `/DSS /OCSPs` and `/DSS /CRLs`. */
internal data class DssRevocationMaterial(
    val ocspResponses: List<ByteArray> = emptyList(),
    val crls: List<ByteArray> = emptyList()
)

/**
 * Evaluates DSS-embedded revocation data for a signing certificate.
 *
 * This is a local, best-effort RFC 6960/RFC 5280 check: it matches the
 * certificate by OCSP CertID or CRL issuer/serial and verifies the response
 * signature against the issuer/chain certificates. It does not perform online
 * fetching, full PKIX policy validation or require a particular freshness
 * window beyond the dates carried by the response.
 */
internal object DssRevocationVerifier {

    fun evaluate(
        leaf: X509Certificate,
        issuer: X509Certificate?,
        chain: List<X509Certificate>,
        material: DssRevocationMaterial
    ): PdfEmbeddedRevocation? {
        if (issuer == null) return null
        val provider = org.bouncycastle.jce.provider.BouncyCastleProvider()
        val candidates = (listOf(issuer) + chain).distinctBy { it.encoded.toList() }

        var invalidMatch: PdfEmbeddedRevocation? = null

        for (bytes in material.ocspResponses) {
            val result = evaluateOcsp(bytes, leaf, issuer, candidates, provider)
            if (result != null) {
                if (result.valid && result.status != PdfRevocationStatus.UNKNOWN) return result
                if (invalidMatch == null) invalidMatch = result
            }
        }

        for (bytes in material.crls) {
            val result = evaluateCrl(bytes, leaf, candidates, provider)
            if (result != null) {
                if (result.valid && result.status != PdfRevocationStatus.UNKNOWN) return result
                if (invalidMatch == null) invalidMatch = result
            }
        }

        return invalidMatch
    }

    private fun evaluateOcsp(
        bytes: ByteArray,
        leaf: X509Certificate,
        issuer: X509Certificate,
        candidates: List<X509Certificate>,
        provider: org.bouncycastle.jce.provider.BouncyCastleProvider
    ): PdfEmbeddedRevocation? {
        return try {
            val response = OCSPResp(bytes)
            if (response.status != OCSPResp.SUCCESSFUL) return null
            val basic = response.responseObject as? BasicOCSPResp ?: return null
            val digestProvider = JcaDigestCalculatorProviderBuilder()
                .setProvider(provider)
                .build()
            val issuerHolder = X509CertificateHolder(issuer.encoded)
            val single = basic.responses.firstOrNull { item ->
                item.certID.serialNumber == leaf.serialNumber &&
                    try {
                        item.certID.matchesIssuer(issuerHolder, digestProvider)
                    } catch (_: Throwable) {
                        false
                    }
            } ?: return null

            val signatureValid = candidates.any { candidate ->
                try {
                    val verifier = JcaContentVerifierProviderBuilder()
                        .setProvider(provider)
                        .build(candidate)
                    basic.isSignatureValid(verifier)
                } catch (_: Throwable) {
                    false
                }
            }

            val status = when (single.certStatus) {
                null -> PdfRevocationStatus.GOOD
                is RevokedStatus -> PdfRevocationStatus.REVOKED
                else -> PdfRevocationStatus.UNKNOWN
            }
            PdfEmbeddedRevocation(
                status = if (signatureValid) status else PdfRevocationStatus.UNKNOWN,
                source = "OCSP",
                valid = signatureValid,
                checkedAt = single.thisUpdate,
                nextUpdate = single.nextUpdate,
                detail = if (signatureValid) null else "OCSP response signature could not be verified"
            )
        } catch (_: Throwable) {
            null
        }
    }

    private fun evaluateCrl(
        bytes: ByteArray,
        leaf: X509Certificate,
        candidates: List<X509Certificate>,
        provider: org.bouncycastle.jce.provider.BouncyCastleProvider
    ): PdfEmbeddedRevocation? {
        return try {
            val factory = CertificateFactory.getInstance("X.509")
            val crl: CRL = factory.generateCRL(bytes.inputStream())
            if (crl !is X509CRL) return null

            val issuerCert = candidates.firstOrNull { candidate ->
                candidate.subjectX500Principal == crl.issuerX500Principal
            } ?: return null

            var verificationError: String? = null
            val signatureValid = try {
                try {
                    crl.verify(issuerCert.publicKey, provider)
                } catch (_: UnsupportedOperationException) {
                    // Android's Conscrypt X509CRL does not implement the
                    // verify(PublicKey, Provider) overload; use the platform
                    // default verifier there.
                    crl.verify(issuerCert.publicKey)
                }
                true
            } catch (t: Throwable) {
                verificationError = t.message ?: t.javaClass.simpleName
                false
            }

            val revoked = crl.getRevokedCertificate(leaf) != null
            PdfEmbeddedRevocation(
                status = when {
                    !signatureValid -> PdfRevocationStatus.UNKNOWN
                    revoked -> PdfRevocationStatus.REVOKED
                    else -> PdfRevocationStatus.GOOD
                },
                source = "CRL",
                valid = signatureValid,
                checkedAt = crl.thisUpdate,
                nextUpdate = crl.nextUpdate,
                detail = if (signatureValid) {
                    null
                } else {
                    "CRL signature could not be verified: $verificationError"
                }
            )
        } catch (_: Throwable) {
            null
        }
    }
}
