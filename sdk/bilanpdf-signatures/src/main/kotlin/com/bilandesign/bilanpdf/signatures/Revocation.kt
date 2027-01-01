package com.bilandesign.bilanpdf.signatures

import org.bouncycastle.asn1.ASN1OctetString
import org.bouncycastle.asn1.ASN1Primitive
import org.bouncycastle.asn1.ASN1String
import org.bouncycastle.asn1.ASN1TaggedObject
import org.bouncycastle.asn1.oiw.OIWObjectIdentifiers
import org.bouncycastle.asn1.x509.AccessDescription
import org.bouncycastle.asn1.x509.AlgorithmIdentifier
import org.bouncycastle.asn1.x509.AuthorityInformationAccess
import org.bouncycastle.asn1.x509.CRLDistPoint
import org.bouncycastle.asn1.x509.DistributionPointName
import org.bouncycastle.asn1.x509.GeneralName
import org.bouncycastle.asn1.x509.GeneralNames
import org.bouncycastle.cert.ocsp.BasicOCSPResp
import org.bouncycastle.cert.ocsp.OCSPResp
import org.bouncycastle.cert.ocsp.jcajce.JcaCertificateID
import org.bouncycastle.operator.jcajce.JcaDigestCalculatorProviderBuilder
import org.bouncycastle.cert.ocsp.OCSPReqBuilder
import java.net.HttpURLConnection
import java.net.URL
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate

/** Revocation material for one certificate (DER-encoded). */
data class RevocationData(
    val ocspResponse: ByteArray? = null,
    val crl: ByteArray? = null
)

/** Supplies revocation material for the certificates of a signing chain. */
fun interface RevocationSource {
    /** Returns OCSP/CRL data for [certificate], issued by [issuer], or null. */
    fun revocationFor(certificate: X509Certificate, issuer: X509Certificate): RevocationData?
}

/** Minimal HTTP transport, replaceable in tests. */
interface HttpTransport {
    fun post(url: String, contentType: String, body: ByteArray): ByteArray
    fun get(url: String): ByteArray
}

/**
 * Transport over `HttpURLConnection` with timeouts and a bounded response
 * size ([maxResponseBytes], default 8 MiB).
 */
class UrlConnectionTransport @JvmOverloads constructor(
    private val timeoutMillis: Int = DEFAULT_TIMEOUT,
    private val maxResponseBytes: Int = NetworkLimits.DEFAULT_MAX_RESPONSE_BYTES
) : HttpTransport {

    init {
        NetworkLimits.validate(maxResponseBytes)
    }

    override fun post(url: String, contentType: String, body: ByteArray): ByteArray {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "POST"
            connection.doOutput = true
            connection.connectTimeout = timeoutMillis
            connection.readTimeout = timeoutMillis
            connection.setRequestProperty("Content-Type", contentType)
            connection.outputStream.use { it.write(body) }
            if (connection.responseCode !in 200..299) {
                error("HTTP ${connection.responseCode} from $url")
            }
            return NetworkLimits.readBounded(connection, maxResponseBytes, "HTTP")
        } finally {
            connection.disconnect()
        }
    }

    override fun get(url: String): ByteArray {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "GET"
            connection.connectTimeout = timeoutMillis
            connection.readTimeout = timeoutMillis
            if (connection.responseCode !in 200..299) {
                error("HTTP ${connection.responseCode} from $url")
            }
            return NetworkLimits.readBounded(connection, maxResponseBytes, "HTTP")
        } finally {
            connection.disconnect()
        }
    }

    private companion object {
        const val DEFAULT_TIMEOUT = 15_000
    }
}

/**
 * Fetches OCSP (from the certificate AIA extension) and CRL (from its CRL
 * distribution points) over HTTP.
 *
 * Responses are validated: an OCSP response must parse and carry a basic
 * response, and a CRL must parse as X.509. Failures return null, so a missing
 * network never breaks signing. The default [UrlConnectionTransport] bounds
 * each response to 8 MiB; custom transports must enforce their own limit.
 */
class HttpRevocationSource @JvmOverloads constructor(
    private val transport: HttpTransport = UrlConnectionTransport()
) : RevocationSource {

    override fun revocationFor(
        certificate: X509Certificate,
        issuer: X509Certificate
    ): RevocationData? {
        val ocsp = fetchOcsp(certificate, issuer)
        val crl = fetchCrl(certificate)
        return if (ocsp == null && crl == null) null else RevocationData(ocsp, crl)
    }

    private fun fetchOcsp(certificate: X509Certificate, issuer: X509Certificate): ByteArray? {
        val url = ocspUrl(certificate) ?: return null
        return try {
            val digestCalculator = JcaDigestCalculatorProviderBuilder().build()
                .get(AlgorithmIdentifier(OIWObjectIdentifiers.idSHA1))
            val certificateId = JcaCertificateID(
                digestCalculator,
                issuer,
                certificate.serialNumber
            )
            val request = OCSPReqBuilder().addRequest(certificateId).build()
            val bytes = transport.post(url, "application/ocsp-request", request.encoded)
            // DSS/ETSI expects the full RFC 6960 OCSPResponse structure in the
            // DSS /OCSPs stream, not the bare BasicOCSPResponse payload.
            val response = OCSPResp(bytes)
            if (response.responseObject is BasicOCSPResp) response.encoded else null
        } catch (_: Throwable) {
            null
        }
    }

    private fun fetchCrl(certificate: X509Certificate): ByteArray? {
        val url = crlUrl(certificate) ?: return null
        return try {
            val bytes = transport.get(url)
            // Only keep a CRL that parses, so garbage is never embedded.
            CertificateFactory.getInstance("X.509").generateCRL(bytes.inputStream())
            bytes
        } catch (_: Throwable) {
            null
        }
    }

    private fun ocspUrl(certificate: X509Certificate): String? {
        val aia = AuthorityInformationAccess.getInstance(
            extensionValue(certificate, org.bouncycastle.asn1.x509.Extension.authorityInfoAccess.id)
        ) ?: return null
        return aia.accessDescriptions
            .firstOrNull { it.accessMethod == AccessDescription.id_ad_ocsp }
            ?.accessLocation
            ?.uriValue()
    }

    private fun crlUrl(certificate: X509Certificate): String? {
        val points = CRLDistPoint.getInstance(
            extensionValue(certificate, org.bouncycastle.asn1.x509.Extension.cRLDistributionPoints.id)
        ) ?: return null
        for (point in points.distributionPoints) {
            val name = point.distributionPoint ?: continue
            if (name.type != DistributionPointName.FULL_NAME) continue
            val fullName = GeneralNames.getInstance(name.name)
            val uri = fullName.names
                .firstOrNull { it.tagNo == GeneralName.uniformResourceIdentifier }
                ?.uriValue()
            if (uri != null) return uri
        }
        return null
    }

    /** DER payload of a certificate extension, or null. */
    private fun extensionValue(certificate: X509Certificate, oid: String): ASN1Primitive? {
        val value = certificate.getExtensionValue(oid) ?: return null
        return try {
            ASN1Primitive.fromByteArray(ASN1OctetString.getInstance(value).octets)
        } catch (_: Throwable) {
            null
        }
    }

    /** URI value of a general name (IA5String payload). */
    private fun GeneralName.uriValue(): String? {
        val tagged = toASN1Primitive() as? ASN1TaggedObject ?: return null
        return (tagged.baseObject as? ASN1String)?.string
    }
}
