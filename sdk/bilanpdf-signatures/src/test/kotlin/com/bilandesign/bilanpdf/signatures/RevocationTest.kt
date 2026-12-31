package com.bilandesign.bilanpdf.signatures

import org.bouncycastle.asn1.oiw.OIWObjectIdentifiers
import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.asn1.x509.AccessDescription
import org.bouncycastle.asn1.x509.AlgorithmIdentifier
import org.bouncycastle.asn1.x509.AuthorityInformationAccess
import org.bouncycastle.asn1.x509.CRLDistPoint
import org.bouncycastle.asn1.x509.DistributionPoint
import org.bouncycastle.asn1.x509.DistributionPointName
import org.bouncycastle.asn1.x509.Extension
import org.bouncycastle.asn1.x509.GeneralName
import org.bouncycastle.asn1.x509.GeneralNames
import org.bouncycastle.cert.X509CertificateHolder
import org.bouncycastle.cert.X509v2CRLBuilder
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.cert.ocsp.BasicOCSPResp
import org.bouncycastle.cert.ocsp.BasicOCSPRespBuilder
import org.bouncycastle.cert.ocsp.CertificateStatus
import org.bouncycastle.cert.ocsp.OCSPResp
import org.bouncycastle.cert.ocsp.OCSPRespBuilder
import org.bouncycastle.cert.ocsp.RespID
import org.bouncycastle.cert.ocsp.jcajce.JcaCertificateID
import org.bouncycastle.jce.provider.BouncyCastleProvider
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import org.bouncycastle.operator.jcajce.JcaDigestCalculatorProviderBuilder
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigInteger
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.cert.X509Certificate
import java.util.Date

class RevocationTest {

    private val provider = BouncyCastleProvider()

    private class FakeTransport(private val response: ByteArray) : HttpTransport {
        val posts = mutableListOf<String>()
        val gets = mutableListOf<String>()

        override fun post(url: String, contentType: String, body: ByteArray): ByteArray {
            posts += url
            return response
        }

        override fun get(url: String): ByteArray {
            gets += url
            return response
        }
    }

    private fun certificate(
        withOcsp: Boolean = false,
        withCrl: Boolean = false
    ): Pair<X509Certificate, KeyPair> {
        val generator = KeyPairGenerator.getInstance("RSA")
        generator.initialize(2048)
        val pair = generator.generateKeyPair()
        val subject = X500Name("CN=Revocation Test")
        val now = System.currentTimeMillis()
        val builder = JcaX509v3CertificateBuilder(
            subject,
            BigInteger.valueOf(now),
            Date(now - 86_400_000L),
            Date(now + 86_400_000L),
            subject,
            pair.public
        )
        if (withOcsp) {
            builder.addExtension(
                Extension.authorityInfoAccess,
                false,
                AuthorityInformationAccess(
                    arrayOf(
                        AccessDescription(
                            AccessDescription.id_ad_ocsp,
                            GeneralName(GeneralName.uniformResourceIdentifier, "http://ocsp.example/req")
                        )
                    )
                )
            )
        }
        if (withCrl) {
            builder.addExtension(
                Extension.cRLDistributionPoints,
                false,
                CRLDistPoint(
                    arrayOf(
                        DistributionPoint(
                            DistributionPointName(
                                GeneralNames(
                                    GeneralName(
                                        GeneralName.uniformResourceIdentifier,
                                        "http://crl.example/list.crl"
                                    )
                                )
                            ),
                            null,
                            null
                        )
                    )
                )
            )
        }
        val signer = JcaContentSignerBuilder("SHA256withRSA").setProvider(provider).build(pair.private)
        val certificate = JcaX509CertificateConverter().setProvider(provider)
            .getCertificate(builder.build(signer))
        return certificate to pair
    }

    private fun crlBytes(issuer: X509Certificate, key: KeyPair): ByteArray {
        val builder = X509v2CRLBuilder(
            X500Name(issuer.subjectX500Principal.name),
            Date()
        )
        builder.setNextUpdate(Date(System.currentTimeMillis() + 86_400_000L))
        val signer = JcaContentSignerBuilder("SHA256withRSA").setProvider(provider).build(key.private)
        return builder.build(signer).encoded
    }

    @Test
    fun `returns null when the certificate has no revocation endpoints`() {
        val (certificate, _) = certificate()
        val transport = FakeTransport(ByteArray(0))

        assertNull(HttpRevocationSource(transport).revocationFor(certificate, certificate))
        assertTrue(transport.posts.isEmpty())
        assertTrue(transport.gets.isEmpty())
    }

    @Test
    fun `fetches and validates a CRL`() {
        val (certificate, pair) = certificate(withCrl = true)
        val crl = crlBytes(certificate, pair)
        val transport = FakeTransport(crl)

        val data = HttpRevocationSource(transport).revocationFor(certificate, certificate)

        assertNotNull(data)
        assertArrayEquals(crl, data!!.crl)
        assertEquals(listOf("http://crl.example/list.crl"), transport.gets)
    }

    @Test
    fun `posts an OCSP request to the AIA url and drops an invalid response`() {
        val (certificate, _) = certificate(withOcsp = true)
        val transport = FakeTransport(byteArrayOf(1, 2, 3))

        val data = HttpRevocationSource(transport).revocationFor(certificate, certificate)

        assertEquals(listOf("http://ocsp.example/req"), transport.posts)
        assertNull(data)
    }

    @Test
    fun `stores the full OCSPResponse rather than the bare basic response`() {
        val (certificate, keyPair) = certificate(withOcsp = true)
        val ocsp = ocspResponseBytes(certificate, keyPair, certificate)
        val transport = FakeTransport(ocsp)

        val data = HttpRevocationSource(transport).revocationFor(certificate, certificate)

        assertEquals(listOf("http://ocsp.example/req"), transport.posts)
        assertNotNull(data)
        val stored = data!!.ocspResponse
        assertNotNull(stored)
        val parsed = OCSPResp(stored)
        val basic = parsed.responseObject as? BasicOCSPResp
        assertNotNull("stored bytes must be a full OCSPResponse wrapping BasicOCSPResp", basic)
        // The DSS /OCSPs stream must not contain the bare BasicOCSPResponse.
        assertTrue(!stored!!.contentEquals(basic!!.encoded))
        assertArrayEquals(ocsp, stored)
    }

    private fun ocspResponseBytes(
        issuer: X509Certificate,
        issuerKey: KeyPair,
        subject: X509Certificate
    ): ByteArray {
        val digestCalculator = JcaDigestCalculatorProviderBuilder().build()
            .get(AlgorithmIdentifier(OIWObjectIdentifiers.idSHA1))
        val certificateId = JcaCertificateID(
            digestCalculator,
            issuer,
            subject.serialNumber
        )
        val responderId = RespID(X500Name(issuer.subjectX500Principal.name))
        val builder = BasicOCSPRespBuilder(responderId)
        builder.addResponse(certificateId, CertificateStatus.GOOD)
        val signer = JcaContentSignerBuilder("SHA256withRSA")
            .setProvider(provider)
            .build(issuerKey.private)
        val basic = builder.build(
            signer,
            arrayOf(X509CertificateHolder(issuer.encoded)),
            Date()
        )
        return OCSPRespBuilder()
            .build(OCSPRespBuilder.SUCCESSFUL, basic)
            .encoded
    }

    @Test
    fun `rejects a garbage CRL`() {
        val (certificate, _) = certificate(withCrl = true)
        val transport = FakeTransport(byteArrayOf(9, 9, 9))

        assertNull(HttpRevocationSource(transport).revocationFor(certificate, certificate))
    }
}
