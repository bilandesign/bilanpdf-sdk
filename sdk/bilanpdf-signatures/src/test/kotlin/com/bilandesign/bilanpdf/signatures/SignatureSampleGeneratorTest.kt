package com.bilandesign.bilanpdf.signatures

import org.bouncycastle.asn1.oiw.OIWObjectIdentifiers
import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.asn1.x509.AccessDescription
import org.bouncycastle.asn1.x509.AuthorityInformationAccess
import org.bouncycastle.asn1.x509.BasicConstraints
import org.bouncycastle.asn1.x509.CRLDistPoint
import org.bouncycastle.asn1.x509.DistributionPoint
import org.bouncycastle.asn1.x509.DistributionPointName
import org.bouncycastle.asn1.x509.Extension
import org.bouncycastle.asn1.x509.GeneralName
import org.bouncycastle.asn1.x509.GeneralNames
import org.bouncycastle.asn1.x509.KeyUsage
import org.bouncycastle.asn1.x509.AlgorithmIdentifier
import org.bouncycastle.asn1.x509.ExtendedKeyUsage
import org.bouncycastle.asn1.x509.KeyPurposeId
import org.bouncycastle.cert.X509CertificateHolder
import org.bouncycastle.cert.X509v2CRLBuilder
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.cert.ocsp.CertificateStatus
import org.bouncycastle.cert.ocsp.BasicOCSPRespBuilder
import org.bouncycastle.cert.ocsp.OCSPRespBuilder
import org.bouncycastle.cert.ocsp.RespID
import org.bouncycastle.cert.ocsp.jcajce.JcaCertificateID
import org.bouncycastle.cms.jcajce.JcaSignerInfoGeneratorBuilder
import org.bouncycastle.jce.provider.BouncyCastleProvider
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import org.bouncycastle.operator.jcajce.JcaDigestCalculatorProviderBuilder
import org.bouncycastle.tsp.TimeStampRequest
import org.bouncycastle.tsp.TimeStampResponseGenerator
import org.bouncycastle.tsp.TimeStampTokenGenerator
import org.bouncycastle.tsp.TSPAlgorithms
import org.bouncycastle.util.CollectionStore
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDAcroForm
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDTextField
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.math.BigInteger
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.cert.X509Certificate
import java.util.Date

/**
 * Generates signed PDF samples for external validation with Adobe Acrobat,
 * EU DSS or veraPDF.
 *
 * The generator only runs when the JVM system property `bilanpdf.samplesDir`
 * is provided (the `tools/validation/generate-signature-samples.ps1` script
 * sets it), so normal unit-test runs do not write files.
 *
 * The certificates and TSA are synthetic, self-signed test identities created
 * at generation time; they are not trusted by public validators. This is
 * deliberately noted in the generated index file.
 */
class SignatureSampleGeneratorTest {

    private val provider = BouncyCastleProvider()

    private class Identity(
        val keyPair: KeyPair,
        val certificate: X509Certificate
    ) {
        val credentials get() = SignerCredentials(keyPair.private, listOf(certificate))
    }

    private class CaMaterial(
        val keyPair: KeyPair,
        val certificate: X509Certificate,
        val signerKeyPair: KeyPair,
        val signerCertificate: X509Certificate
    ) {
        val signerCredentials
            get() = SignerCredentials(
                signerKeyPair.private,
                listOf(signerCertificate, certificate)
            )
    }

    @Test
    fun generateSamplesForExternalValidation() {
        val dirPath = System.getProperty("bilanpdf.samplesDir").orEmpty()
        if (dirPath.isBlank()) return
        val dir = File(dirPath).apply { mkdirs() }
        dir.listFiles()?.filter { it.isFile && !it.name.startsWith(".") }?.forEach { it.delete() }

        val ca = newCa()
        val tsa = newIdentity("BilanPDF Sample TSA", timeStamping = true)
        val base = samplePdf()

        val basic = sign(base, ca.signerCredentials, PdfSignatureOptions(
            name = "BilanPDF Sample Signer",
            reason = "BilanPDF external validation sample",
            location = "Algiers"
        ))
        write(dir, "01-basic-signature.pdf", basic)

        val timestamped = sign(base, ca.signerCredentials, PdfSignatureOptions(
            name = "BilanPDF Sample Signer",
            reason = "Timestamped PAdES sample",
            timestampSource = timestampSource(tsa)
        ))
        write(dir, "02-timestamped-signature.pdf", timestamped)

        val fieldPdf = samplePdfWithTextField("Amount")
        val certified = sign(fieldPdf, ca.signerCredentials, PdfSignatureOptions(
            name = "BilanPDF Sample Signer",
            reason = "DocMDP + FieldMDP sample",
            certificationPermission = 2,
            fieldMdp = PdfFieldMdp("Include", listOf("Amount"))
        ))
        write(dir, "03-docmdp-fieldmdp.pdf", certified)

        val ocsp = ocspResponseBytes(ca.certificate, ca.keyPair, ca.signerCertificate)
        val crl = crlBytes(ca.certificate, ca.keyPair)
        val ltv = PdfLtv.addValidationInfo(
            basic,
            LtvMaterial(
                certificates = listOf(
                    ca.signerCertificate.encoded,
                    ca.certificate.encoded
                ),
                ocspResponses = listOf(ocsp),
                crls = listOf(crl)
            )
        )
        write(dir, "04-ltv-dss.pdf", ltv)

        val lta = PdfLtv.addArchiveTimestamp(ltv, timestampSource(tsa))
        write(dir, "05-lta-archive-timestamp.pdf", lta)

        // Local structural verification of the generated samples (still not
        // external validation).
        assertTrue(PdfSignatureVerifier.verifyLast(basic, setOf(ca.certificate)).valid)
        val timestampInfo = PdfSignatureVerifier.verifyLast(
            timestamped,
            setOf(ca.certificate)
        )
        assertTrue(timestampInfo.valid)
        assertTrue(timestampInfo.embeddedTimestampValid == true)
        val allLta = PdfSignatureVerifier.verifyAll(
            lta,
            setOf(ca.certificate, tsa.certificate)
        )
        assertTrue(allLta.size == 2 && allLta.all { it.valid })

        val index = buildString {
            appendLine("BilanPDF signature samples for external validation")
            appendLine("Generated: ${Date()}")
            appendLine("Status: generated locally; external validation NOT RUN.")
            appendLine()
            appendLine("Synthetic identities:")
            appendLine("- Root CA: ${ca.certificate.subjectX500Principal} (self-signed)")
            appendLine("- Signer:  ${ca.signerCertificate.subjectX500Principal}")
            appendLine("- TSA:     ${tsa.certificate.subjectX500Principal} (self-signed)")
            appendLine()
            appendLine("Important:")
            appendLine("- These keys/certificates are generated at run time and are not trusted by Adobe/DSS/veraPDF.")
            appendLine("- OCSP/CRL/TSA data in 04/05 are locally generated and signed by the synthetic identities.")
            appendLine("- 04-ltv-dss.pdf embeds a full OCSPResponse, a CRL, and certificates in DSS/VRI.")
            appendLine("- 05-lta-archive-timestamp.pdf adds an RFC 3161 DocTimeStamp archive timestamp.")
            appendLine()
            appendLine("Files (size / SHA-256):")
            for (file in dir.listFiles()!!.sortedBy { it.name }) {
                if (file.name == "samples-index.txt") continue
                val sha = MessageDigest.getInstance("SHA-256").digest(file.readBytes())
                    .joinToString("") { "%02x".format(it.toInt() and 0xFF) }
                appendLine("- ${file.name} / ${file.length()} / $sha")
            }
        }
        dir.resolve("samples-index.txt").writeText(index, Charsets.UTF_8)
        assertTrue(File(dir, "05-lta-archive-timestamp.pdf").length() > 0L)
    }

    private fun write(dir: File, name: String, bytes: ByteArray) {
        File(dir, name).writeBytes(bytes)
    }

    private fun newIdentity(
        commonName: String,
        timeStamping: Boolean = false
    ): Identity {
        val keyPair = rsaKeyPair()
        val subject = X500Name("CN=$commonName, O=BilanPDF Samples")
        val now = System.currentTimeMillis()
        val builder = JcaX509v3CertificateBuilder(
            subject,
            BigInteger.valueOf(now),
            Date(now - 86_400_000L),
            Date(now + 365L * 86_400_000L),
            subject,
            keyPair.public
        )
        builder.addExtension(Extension.basicConstraints, true, BasicConstraints(false))
        if (timeStamping) {
            builder.addExtension(
                Extension.extendedKeyUsage,
                true,
                ExtendedKeyUsage(KeyPurposeId.id_kp_timeStamping)
            )
        }
        val signer = JcaContentSignerBuilder("SHA256withRSA")
            .setProvider(provider)
            .build(keyPair.private)
        val certificate = JcaX509CertificateConverter()
            .setProvider(provider)
            .getCertificate(builder.build(signer))
        return Identity(keyPair, certificate)
    }

    private fun newCa(): CaMaterial {
        val caKeyPair = rsaKeyPair()
        val caName = X500Name("CN=BilanPDF Sample Root CA, O=BilanPDF Samples")
        val now = System.currentTimeMillis()
        val caBuilder = JcaX509v3CertificateBuilder(
            caName,
            BigInteger.valueOf(now),
            Date(now - 86_400_000L),
            Date(now + 365L * 86_400_000L),
            caName,
            caKeyPair.public
        )
        caBuilder.addExtension(Extension.basicConstraints, true, BasicConstraints(true))
        caBuilder.addExtension(
            Extension.keyUsage,
            true,
            KeyUsage(KeyUsage.keyCertSign or KeyUsage.cRLSign)
        )
        val caCertificate = JcaX509CertificateConverter()
            .setProvider(provider)
            .getCertificate(
                caBuilder.build(
                    JcaContentSignerBuilder("SHA256withRSA")
                        .setProvider(provider)
                        .build(caKeyPair.private)
                )
            )

        val signerKeyPair = rsaKeyPair()
        val signerName = X500Name("CN=BilanPDF Sample Signer, O=BilanPDF Samples")
        val signerBuilder = JcaX509v3CertificateBuilder(
            caName,
            BigInteger.valueOf(now + 1),
            Date(now - 86_400_000L),
            Date(now + 365L * 86_400_000L),
            signerName,
            signerKeyPair.public
        )
        signerBuilder.addExtension(Extension.basicConstraints, true, BasicConstraints(false))
        signerBuilder.addExtension(
            Extension.keyUsage,
            true,
            KeyUsage(KeyUsage.digitalSignature or KeyUsage.nonRepudiation)
        )
        signerBuilder.addExtension(
            Extension.authorityInfoAccess,
            false,
            AuthorityInformationAccess(
                arrayOf(
                    AccessDescription(
                        AccessDescription.id_ad_ocsp,
                        GeneralName(
                            GeneralName.uniformResourceIdentifier,
                            "http://ocsp.sample.invalid/ocsp"
                        )
                    )
                )
            )
        )
        signerBuilder.addExtension(
            Extension.cRLDistributionPoints,
            false,
            CRLDistPoint(
                arrayOf(
                    DistributionPoint(
                        DistributionPointName(
                            GeneralNames(
                                GeneralName(
                                    GeneralName.uniformResourceIdentifier,
                                    "http://crl.sample.invalid/ca.crl"
                                )
                            )
                        ),
                        null,
                        null
                    )
                )
            )
        )
        val signerCertificate = JcaX509CertificateConverter()
            .setProvider(provider)
            .getCertificate(
                signerBuilder.build(
                    JcaContentSignerBuilder("SHA256withRSA")
                        .setProvider(provider)
                        .build(caKeyPair.private)
                )
            )
        return CaMaterial(caKeyPair, caCertificate, signerKeyPair, signerCertificate)
    }

    private fun rsaKeyPair(): KeyPair {
        val generator = KeyPairGenerator.getInstance("RSA")
        generator.initialize(2048)
        return generator.generateKeyPair()
    }

    private fun samplePdf(): ByteArray {
        PDDocument().use { document ->
            document.addPage(PDPage(PDRectangle.A4))
            val out = ByteArrayOutputStream()
            document.save(out)
            return out.toByteArray()
        }
    }

    private fun samplePdfWithTextField(name: String): ByteArray {
        PDDocument().use { document ->
            document.addPage(PDPage(PDRectangle.A4))
            val acroForm = PDAcroForm(document)
            document.documentCatalog.acroForm = acroForm
            acroForm.fields.add(PDTextField(acroForm).apply { partialName = name })
            val out = ByteArrayOutputStream()
            document.save(out)
            return out.toByteArray()
        }
    }

    private fun sign(
        pdf: ByteArray,
        credentials: SignerCredentials,
        options: PdfSignatureOptions
    ): ByteArray {
        val out = ByteArrayOutputStream()
        PdfSigner.sign(ByteArrayInputStream(pdf), out, credentials, options)
        return out.toByteArray()
    }

    private fun timestampSource(tsa: Identity): TimestampSource {
        val digestProvider = JcaDigestCalculatorProviderBuilder().build()
        val tsaSigner = JcaContentSignerBuilder("SHA256withRSA").build(tsa.keyPair.private)
        val signerInfoGenerator = JcaSignerInfoGeneratorBuilder(digestProvider)
            .build(tsaSigner, tsa.certificate)
        val tokenGenerator = TimeStampTokenGenerator(
            signerInfoGenerator,
            digestProvider.get(AlgorithmIdentifier(org.bouncycastle.asn1.nist.NISTObjectIdentifiers.id_sha256)),
            org.bouncycastle.asn1.ASN1ObjectIdentifier("1.2.3.4.1")
        )
        tokenGenerator.addCertificates(
            CollectionStore(listOf(X509CertificateHolder(tsa.certificate.encoded)))
        )
        val responseGenerator = TimeStampResponseGenerator(
            tokenGenerator,
            TSPAlgorithms.ALLOWED
        )
        return TimestampSource { requestBytes ->
            responseGenerator.generate(
                TimeStampRequest(requestBytes),
                BigInteger.ONE,
                Date()
            ).encoded
        }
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
        val builder = BasicOCSPRespBuilder(
            RespID(X500Name(issuer.subjectX500Principal.name))
        )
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

    private fun crlBytes(issuer: X509Certificate, issuerKey: KeyPair): ByteArray {
        val builder = X509v2CRLBuilder(
            X500Name(issuer.subjectX500Principal.name),
            Date()
        )
        builder.setNextUpdate(Date(System.currentTimeMillis() + 86_400_000L))
        val signer = JcaContentSignerBuilder("SHA256withRSA")
            .setProvider(provider)
            .build(issuerKey.private)
        return builder.build(signer).encoded
    }
}
