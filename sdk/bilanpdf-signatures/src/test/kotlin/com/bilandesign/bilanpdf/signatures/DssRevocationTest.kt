package com.bilandesign.bilanpdf.signatures

import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import org.bouncycastle.asn1.oiw.OIWObjectIdentifiers
import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.asn1.x509.CRLReason
import org.bouncycastle.asn1.x509.Extension
import org.bouncycastle.cert.X509CertificateHolder
import org.bouncycastle.cert.X509v2CRLBuilder
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.cert.ocsp.BasicOCSPRespBuilder
import org.bouncycastle.cert.ocsp.CertificateStatus
import org.bouncycastle.cert.ocsp.OCSPRespBuilder
import org.bouncycastle.cert.ocsp.RespID
import org.bouncycastle.cert.ocsp.RevokedStatus
import org.bouncycastle.cert.ocsp.jcajce.JcaCertificateID
import org.bouncycastle.jce.provider.BouncyCastleProvider
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import org.bouncycastle.operator.jcajce.JcaDigestCalculatorProviderBuilder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.math.BigInteger
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.cert.X509Certificate
import java.util.Date

class DssRevocationTest {

    private val provider = BouncyCastleProvider()

    private class Identity(
        val keyPair: KeyPair,
        val certificate: X509Certificate
    ) {
        val credentials get() = SignerCredentials(keyPair.private, listOf(certificate))
    }

    private fun identity(): Identity {
        val generator = KeyPairGenerator.getInstance("RSA")
        generator.initialize(2048)
        val keyPair = generator.generateKeyPair()
        val name = X500Name("CN=DSS Revocation Test, O=BilanPDF")
        val now = System.currentTimeMillis()
        val builder = JcaX509v3CertificateBuilder(
            name,
            BigInteger.valueOf(now),
            Date(now - 86_400_000L),
            Date(now + 365L * 86_400_000L),
            name,
            keyPair.public
        )
        val signer = JcaContentSignerBuilder("SHA256withRSA")
            .setProvider(provider)
            .build(keyPair.private)
        val certificate = JcaX509CertificateConverter()
            .setProvider(provider)
            .getCertificate(builder.build(signer))
        return Identity(keyPair, certificate)
    }

    private fun samplePdf(): ByteArray {
        PDDocument().use { document ->
            document.addPage(PDPage(PDRectangle.A4))
            val out = ByteArrayOutputStream()
            document.save(out)
            return out.toByteArray()
        }
    }

    private fun signWithDss(
        identity: Identity,
        ocsp: ByteArray? = null,
        crl: ByteArray? = null
    ): ByteArray {
        val signedOut = ByteArrayOutputStream()
        PdfSigner.sign(
            ByteArrayInputStream(samplePdf()),
            signedOut,
            identity.credentials,
            PdfSignatureOptions(reason = "DSS revocation test")
        )
        val material = LtvMaterial(
            certificates = listOf(identity.certificate.encoded),
            ocspResponses = listOfNotNull(ocsp),
            crls = listOfNotNull(crl)
        )
        return PdfLtv.addValidationInfo(signedOut.toByteArray(), material)
    }

    private fun ocspResponse(
        identity: Identity,
        revoked: Boolean
    ): ByteArray {
        val digestCalculator = JcaDigestCalculatorProviderBuilder()
            .setProvider(provider)
            .build()
            .get(AlgorithmIdentifierSha1())
        val certificateId = JcaCertificateID(
            digestCalculator,
            identity.certificate,
            identity.certificate.serialNumber
        )
        val builder = BasicOCSPRespBuilder(
            RespID(X500Name(identity.certificate.subjectX500Principal.name))
        )
        val status: CertificateStatus? = if (revoked) {
            RevokedStatus(Date(), CRLReason.privilegeWithdrawn)
        } else {
            CertificateStatus.GOOD
        }
        builder.addResponse(certificateId, status)
        val signer = JcaContentSignerBuilder("SHA256withRSA")
            .setProvider(provider)
            .build(identity.keyPair.private)
        val basic = builder.build(
            signer,
            arrayOf(X509CertificateHolder(identity.certificate.encoded)),
            Date()
        )
        return OCSPRespBuilder()
            .build(OCSPRespBuilder.SUCCESSFUL, basic)
            .encoded
    }

    private fun crl(identity: Identity, revoked: Boolean): ByteArray {
        val builder = X509v2CRLBuilder(
            X500Name.getInstance(identity.certificate.subjectX500Principal.encoded),
            Date()
        )
        builder.setNextUpdate(Date(System.currentTimeMillis() + 86_400_000L))
        if (revoked) {
            builder.addCRLEntry(
                identity.certificate.serialNumber,
                Date(),
                CRLReason.privilegeWithdrawn
            )
        }
        val signer = JcaContentSignerBuilder("SHA256withRSA")
            .setProvider(provider)
            .build(identity.keyPair.private)
        return builder.build(signer).encoded
    }

    private fun AlgorithmIdentifierSha1() =
        org.bouncycastle.asn1.x509.AlgorithmIdentifier(OIWObjectIdentifiers.idSHA1)

    @Test
    fun `embedded OCSP good status is verified from DSS`() {
        val identity = identity()
        val pdf = signWithDss(identity, ocsp = ocspResponse(identity, revoked = false))

        val info = PdfSignatureVerifier.verifyLast(pdf, setOf(identity.certificate))

        assertTrue(info.valid)
        val revocation = info.embeddedRevocation
        assertNotNull(revocation)
        assertEquals("OCSP", revocation!!.source)
        assertEquals(true, revocation.valid)
        assertEquals(PdfRevocationStatus.GOOD, revocation.status)
        assertNotNull(revocation.checkedAt)
    }

    @Test
    fun `embedded revoked OCSP reports revocation without invalidating CMS signature`() {
        val identity = identity()
        val pdf = signWithDss(identity, ocsp = ocspResponse(identity, revoked = true))

        val info = PdfSignatureVerifier.verifyLast(pdf, setOf(identity.certificate))

        assertTrue("CMS signature remains cryptographically valid", info.valid)
        val revocation = info.embeddedRevocation
        assertNotNull(revocation)
        assertEquals(true, revocation!!.valid)
        assertEquals(PdfRevocationStatus.REVOKED, revocation.status)
    }

    @Test
    fun `embedded CRL good status is verified from DSS`() {
        val identity = identity()
        val pdf = signWithDss(identity, crl = crl(identity, revoked = false))

        val info = PdfSignatureVerifier.verifyLast(pdf, setOf(identity.certificate))

        assertTrue(info.valid)
        val revocation = info.embeddedRevocation
        assertNotNull(revocation)
        assertEquals("CRL", revocation!!.source)
        assertEquals(true, revocation.valid)
        assertEquals(PdfRevocationStatus.GOOD, revocation.status)
    }

    @Test
    fun `embedded revoked CRL reports revocation`() {
        val identity = identity()
        val pdf = signWithDss(identity, crl = crl(identity, revoked = true))

        val info = PdfSignatureVerifier.verifyLast(pdf, setOf(identity.certificate))

        assertTrue(info.valid)
        val revocation = info.embeddedRevocation
        assertNotNull(revocation)
        assertEquals(true, revocation!!.valid)
        assertEquals(PdfRevocationStatus.REVOKED, revocation.status)
    }

    @Test
    fun `documents without DSS revocation material report null`() {
        val identity = identity()
        val signedOut = ByteArrayOutputStream()
        PdfSigner.sign(
            ByteArrayInputStream(samplePdf()),
            signedOut,
            identity.credentials,
            PdfSignatureOptions()
        )

        val info = PdfSignatureVerifier.verifyLast(signedOut.toByteArray())

        assertNull(info.embeddedRevocation)
    }
}
