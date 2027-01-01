package com.bilandesign.bilanpdf.signatures

import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationText
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDAcroForm
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDSignatureField
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDTextField
import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.jce.provider.BouncyCastleProvider
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.math.BigInteger
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.cert.X509Certificate
import java.util.Date

class PdfSignatureTest {

    private val provider = BouncyCastleProvider()

    private class Identity(
        val keyPair: KeyPair,
        val certificate: X509Certificate
    ) {
        val credentials get() = SignerCredentials(keyPair.private, listOf(certificate))
    }

    private fun newIdentity(commonName: String, timeStamping: Boolean = false): Identity {
        val generator = KeyPairGenerator.getInstance("RSA")
        generator.initialize(2048)
        val pair = generator.generateKeyPair()
        val subject = X500Name("CN=$commonName, O=BilanPDF Test")
        val now = System.currentTimeMillis()
        val builder = JcaX509v3CertificateBuilder(
            subject,
            BigInteger.valueOf(now),
            Date(now - 86_400_000L),
            Date(now + 365L * 86_400_000L),
            subject,
            pair.public
        )
        if (timeStamping) {
            builder.addExtension(
                org.bouncycastle.asn1.x509.Extension.extendedKeyUsage,
                true,
                org.bouncycastle.asn1.x509.ExtendedKeyUsage(
                    org.bouncycastle.asn1.x509.KeyPurposeId.id_kp_timeStamping
                )
            )
        }
        val signer = JcaContentSignerBuilder("SHA256withRSA")
            .setProvider(provider)
            .build(pair.private)
        val certificate = JcaX509CertificateConverter()
            .setProvider(provider)
            .getCertificate(builder.build(signer))
        return Identity(pair, certificate)
    }

    private fun samplePdf(): ByteArray {
        val document = PDDocument()
        try {
            document.addPage(PDPage(PDRectangle.A4))
            val out = ByteArrayOutputStream()
            document.save(out)
            return out.toByteArray()
        } finally {
            document.close()
        }
    }

    private fun sign(pdf: ByteArray, identity: Identity, options: PdfSignatureOptions): ByteArray {
        val out = ByteArrayOutputStream()
        PdfSigner.sign(ByteArrayInputStream(pdf), out, identity.credentials, options)
        return out.toByteArray()
    }

    private fun samplePdfWithSignatureField(
        name: String,
        rectangle: PDRectangle? = null
    ): ByteArray {
        PDDocument().use { document ->
            val page = PDPage(PDRectangle.A4)
            document.addPage(page)
            val acroForm = PDAcroForm(document)
            document.documentCatalog.acroForm = acroForm
            val field = PDSignatureField(acroForm).apply { partialName = name }
            acroForm.fields.add(field)
            if (rectangle != null) {
                val widget = field.widgets[0]
                widget.page = page
                widget.rectangle = rectangle
                page.annotations.add(widget)
            }
            val out = ByteArrayOutputStream()
            document.save(out)
            return out.toByteArray()
        }
    }

    @Test
    fun `signs and verifies a detached CMS signature`() {
        val identity = newIdentity("Bilan Tester")
        val output = ByteArrayOutputStream()
        val info = PdfSigner.sign(
            ByteArrayInputStream(samplePdf()),
            output,
            identity.credentials,
            PdfSignatureOptions(
                name = "Bilan Tester",
                reason = "Approval",
                location = "Algiers"
            )
        )

        assertTrue(info.valid)
        assertTrue(info.signatureValid)
        assertTrue(info.digestMatches)
        assertTrue(info.coversWholeDocument)
        assertEquals("Bilan Tester", info.signerName)
        assertEquals("Approval", info.reason)
        assertEquals("Algiers", info.location)
        assertEquals("SHA-256", info.digestAlgorithm)
        assertEquals("ETSI.CAdES.detached", info.subFilter)
        assertNotNull(info.signingTime)
        assertNull(info.chainTrusted)
        assertNull(info.embeddedTimestampValid)

        val verified = PdfSignatureVerifier.verifyLast(output.toByteArray())
        assertTrue(verified.valid)
        assertTrue(verified.contentsGapValid)
        assertEquals(info.signerSubject, verified.signerSubject)
    }

    @Test
    fun `signs with ESS signing-certificate-v2 for the signer certificate`() {
        val identity = newIdentity("ESS Signer")
        val signed = sign(samplePdf(), identity, PdfSignatureOptions())

        val cms = cmsFromPdf(signed)
        val signedAttributes = cms.signerInfos.signers.first().signedAttributes
        val attribute = signedAttributes?.get(
            org.bouncycastle.asn1.pkcs.PKCSObjectIdentifiers.id_aa_signingCertificateV2
        )
        assertNotNull("missing ESS signing-certificate-v2 attribute", attribute)
        val signingCertificate = org.bouncycastle.asn1.ess.SigningCertificateV2
            .getInstance(attribute!!.attrValues.getObjectAt(0))
        val expectedHash = java.security.MessageDigest.getInstance("SHA-256")
            .digest(org.bouncycastle.cert.jcajce.JcaX509CertificateHolder(identity.certificate).encoded)
        assertTrue(
            "ESS certificate hash does not match the signer certificate",
            signingCertificate.certs.first().getCertHash().contentEquals(expectedHash)
        )
    }

    private fun cmsFromPdf(signed: ByteArray): org.bouncycastle.cms.CMSSignedData {
        PDDocument.load(signed).use { document ->
            val rawContents = document.signatureDictionaries.first().getContents(signed)
            val trimmed = org.bouncycastle.asn1.ASN1InputStream(rawContents).readObject().encoded
            return org.bouncycastle.cms.CMSSignedData(trimmed)
        }
    }

    /** Replaces the CMS payload in the fixed-size `/Contents` hex placeholder. */
    private fun replaceCmsPayload(
        signed: ByteArray,
        transform: (org.bouncycastle.cms.CMSSignedData) -> org.bouncycastle.cms.CMSSignedData
    ): ByteArray {
        PDDocument.load(signed).use { document ->
            val signature = document.signatureDictionaries.first()
            val range = signature.byteRange
            val cms = cmsFromPdf(signed)
            val encoded = transform(cms).encoded
            val capacity = (range[2] - range[1] - 2) / 2
            assertTrue("new CMS payload does not fit in /Contents", encoded.size <= capacity)
            val hex = encoded.joinToString("") { "%02X".format(it.toInt() and 0xFF) }
                .padEnd(capacity * 2, '0')
            val replaced = signed.copyOf()
            System.arraycopy(
                hex.toByteArray(Charsets.US_ASCII),
                0,
                replaced,
                range[1] + 1,
                capacity * 2
            )
            return replaced
        }
    }

    @Test
    fun `rejects an invalid embedded signature timestamp`() {
        val identity = newIdentity("Timestamp Tamper")
        val tsa = newIdentity("Local TSA", timeStamping = true)
        val signed = sign(
            samplePdf(),
            identity,
            PdfSignatureOptions(timestampSource = timestampSource(tsa))
        )
        val valid = PdfSignatureVerifier.verifyLast(signed)
        assertTrue(valid.valid)
        assertEquals(true, valid.embeddedTimestampValid)
        assertNotNull(valid.embeddedTimestampTime)

        val tampered = replaceCmsPayload(signed) { cms ->
            val signer = cms.signerInfos.signers.first()
            val unsigned = signer.unsignedAttributes!!
            val attribute = unsigned.get(
                org.bouncycastle.asn1.pkcs.PKCSObjectIdentifiers.id_aa_signatureTimeStampToken
            )!!
            val contentInfo = org.bouncycastle.asn1.cms.ContentInfo.getInstance(
                attribute.attrValues.getObjectAt(0)
            )
            val tokenBytes = contentInfo.encoded
            tokenBytes[tokenBytes.size - 1] =
                (tokenBytes[tokenBytes.size - 1].toInt() xor 0x01).toByte()
            val corrupted = org.bouncycastle.asn1.cms.Attribute(
                org.bouncycastle.asn1.pkcs.PKCSObjectIdentifiers.id_aa_signatureTimeStampToken,
                org.bouncycastle.asn1.DERSet(
                    org.bouncycastle.asn1.ASN1Primitive.fromByteArray(tokenBytes)
                )
            )
            val existing = unsigned.toASN1EncodableVector()
            val vector = org.bouncycastle.asn1.ASN1EncodableVector()
            for (index in 0 until existing.size()) {
                val item = existing.get(index)
                if (item is org.bouncycastle.asn1.cms.Attribute &&
                    item.attrType ==
                    org.bouncycastle.asn1.pkcs.PKCSObjectIdentifiers.id_aa_signatureTimeStampToken
                ) {
                    continue
                }
                vector.add(item)
            }
            vector.add(corrupted)
            val replaced = org.bouncycastle.cms.SignerInformation.replaceUnsignedAttributes(
                signer,
                org.bouncycastle.asn1.cms.AttributeTable(vector)
            )!!
            org.bouncycastle.cms.CMSSignedData.replaceSigners(
                cms,
                org.bouncycastle.cms.SignerInformationStore(listOf(replaced))
            )
        }

        val invalid = PdfSignatureVerifier.verifyLast(tampered)
        assertEquals(false, invalid.embeddedTimestampValid)
        assertFalse(invalid.valid)
    }

    @Test
    fun `byte range gap contains only the contents token`() {
        val identity = newIdentity("Gap Test")
        val signed = sign(samplePdf(), identity, PdfSignatureOptions())

        assertTrue(PdfSignatureVerifier.verifyLast(signed).contentsGapValid)

        PDDocument.load(signed).use { document ->
            val signature = document.signatureDictionaries.first()
            val range = signature.byteRange
            val contents = signature.getContents(signed)
            assertTrue(
                "real PDFBox signature gap should validate",
                SignatureByteRange.validateContentsGap(signed, range, contents)
            )

            // Inject an extra byte inside the excluded gap without updating
            // the ByteRange: the structural check must reject it.
            val insertAt = range[1] + 1
            val tampered = signed.copyOfRange(0, insertAt) +
                byteArrayOf('0'.code.toByte()) +
                signed.copyOfRange(insertAt, signed.size)
            assertFalse(
                SignatureByteRange.validateContentsGap(tampered, range, contents)
            )
        }
    }

    @Test
    fun `validates the certificate chain against supplied trust anchors`() {
        val identity = newIdentity("Trusted Signer")
        val signed = sign(samplePdf(), identity, PdfSignatureOptions())

        val trusted = PdfSignatureVerifier.verifyLast(
            signed,
            trustedRoots = setOf(identity.certificate)
        )
        assertTrue(trusted.valid)
        assertEquals(true, trusted.chainTrusted)

        val other = newIdentity("Other Root")
        val untrusted = PdfSignatureVerifier.verifyLast(
            signed,
            trustedRoots = setOf(other.certificate)
        )
        assertTrue(untrusted.valid)
        assertEquals(false, untrusted.chainTrusted)
    }

    @Test
    fun `detects a modified signed byte`() {
        val identity = newIdentity("Tamper Test")
        val signed = sign(samplePdf(), identity, PdfSignatureOptions())
        assertTrue(PdfSignatureVerifier.verifyLast(signed).valid)

        val tampered = signed.copyOf()
        tampered[7] = if (tampered[7] == '4'.code.toByte()) '5'.code.toByte() else '4'.code.toByte()
        val info = PdfSignatureVerifier.verifyLast(tampered)
        assertFalse(info.valid)
        assertFalse(info.digestMatches)
    }

    @Test
    fun `reports appended bytes as outside the signed revision`() {
        val identity = newIdentity("Incremental Test")
        val signed = sign(samplePdf(), identity, PdfSignatureOptions())
        val appended = signed + "\n% trailing change\n".toByteArray()

        val info = PdfSignatureVerifier.verifyLast(appended)
        assertTrue(info.valid)
        assertFalse(info.coversWholeDocument)
    }

    @Test
    fun `loads credentials from a PKCS12 keystore`() {
        val identity = newIdentity("Keystore Signer")
        val password = "secret".toCharArray()
        val keystore = pkcs12(identity, password)

        val credentials = SignerCredentials.fromPkcs12(ByteArrayInputStream(keystore), password)
        assertEquals(identity.certificate, credentials.certificateChain.first())
        assertTrue(
            "fromPkcs12 must wipe the supplied password array",
            password.all { it == '\u0000' }
        )

        val output = ByteArrayOutputStream()
        val info = PdfSigner.sign(
            ByteArrayInputStream(samplePdf()),
            output,
            credentials,
            PdfSignatureOptions(reason = "From keystore")
        )
        assertTrue(info.valid)
        assertEquals("Keystore Signer", info.signerName)
    }

    @Test(expected = PdfSignatureException::class)
    fun `rejects a wrong PKCS12 password`() {
        val identity = newIdentity("Keystore Signer")
        val keystore = pkcs12(identity, "secret".toCharArray())
        val wrong = "wrong".toCharArray()
        try {
            SignerCredentials.fromPkcs12(ByteArrayInputStream(keystore), wrong)
        } finally {
            assertTrue(
                "fromPkcs12 must wipe the password array on failure too",
                wrong.all { it == '\u0000' }
            )
        }
    }

    @Test
    fun `uses configured signing time in both CMS attributes and signature dictionary`() {
        val fixed = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(2021, java.util.Calendar.JUNE, 15, 12, 30, 45)
        }
        val identity = newIdentity("Fixed Time Signer")
        val signed = sign(
            samplePdf(),
            identity,
            PdfSignatureOptions(signingTime = fixed)
        )

        val info = PdfSignatureVerifier.verifyLast(signed)
        assertTrue(info.valid)
        assertEquals(fixed.time, info.signingTime)

        PDDocument.load(signed).use { document ->
            val signature = document.signatureDictionaries.single()
            assertEquals(fixed.timeInMillis, signature.signDate.timeInMillis)
        }
    }

    @Test
    fun `adds an RFC 3161 timestamp to the signature`() {
        val identity = newIdentity("Timestamp Signer")
        val tsa = newIdentity("Local TSA", timeStamping = true)

        val digestProvider = org.bouncycastle.operator.jcajce.JcaDigestCalculatorProviderBuilder()
            .build()
        val tsaSigner = JcaContentSignerBuilder("SHA256withRSA").build(tsa.keyPair.private)
        val signerInfoGenerator = org.bouncycastle.cms.jcajce.JcaSignerInfoGeneratorBuilder(
            digestProvider
        ).build(tsaSigner, tsa.certificate)
        val certStore = org.bouncycastle.util.CollectionStore(
            listOf(org.bouncycastle.cert.jcajce.JcaX509CertificateHolder(tsa.certificate))
        )
        val tokenGenerator = org.bouncycastle.tsp.TimeStampTokenGenerator(
            signerInfoGenerator,
            digestProvider.get(
                org.bouncycastle.asn1.x509.AlgorithmIdentifier(
                    org.bouncycastle.asn1.nist.NISTObjectIdentifiers.id_sha256
                )
            ),
            org.bouncycastle.asn1.ASN1ObjectIdentifier("1.2.3.4.1")
        )
        tokenGenerator.addCertificates(certStore)
        val responseGenerator =
            org.bouncycastle.tsp.TimeStampResponseGenerator(
                tokenGenerator,
                org.bouncycastle.tsp.TSPAlgorithms.ALLOWED
            )

        var requests = 0
        val source = TimestampSource { requestBytes ->
            requests++
            val request = org.bouncycastle.tsp.TimeStampRequest(requestBytes)
            responseGenerator.generate(request, BigInteger.ONE, Date()).encoded
        }

        val output = ByteArrayOutputStream()
        val info = PdfSigner.sign(
            ByteArrayInputStream(samplePdf()),
            output,
            identity.credentials,
            PdfSignatureOptions(timestampSource = source)
        )

        assertTrue(info.valid)
        assertEquals(1, requests)
        assertEquals(true, info.embeddedTimestampValid)
        assertNotNull(info.embeddedTimestampTime)

        val signed = output.toByteArray()
        val document = PDDocument.load(signed)
        val rawContents = try {
            document.signatureDictionaries.first().getContents(signed)
        } finally {
            document.close()
        }
        val trimmed = org.bouncycastle.asn1.ASN1InputStream(rawContents).readObject().encoded
        val cms = org.bouncycastle.cms.CMSSignedData(trimmed)
        val unsigned = cms.signerInfos.signers.first().unsignedAttributes
        assertNotNull(unsigned)
        val attribute = unsigned!!.get(
            org.bouncycastle.asn1.pkcs.PKCSObjectIdentifiers.id_aa_signatureTimeStampToken
        )
        assertNotNull(attribute)
        val token = org.bouncycastle.tsp.TimeStampToken(
            org.bouncycastle.asn1.cms.ContentInfo.getInstance(attribute!!.attrValues.getObjectAt(0))
        )
        assertNotNull(token.timeStampInfo)
    }

    private fun timestampSource(tsa: Identity): TimestampSource {
        val digestProvider = org.bouncycastle.operator.jcajce.JcaDigestCalculatorProviderBuilder()
            .build()
        val tsaSigner = JcaContentSignerBuilder("SHA256withRSA").build(tsa.keyPair.private)
        val signerInfoGenerator = org.bouncycastle.cms.jcajce.JcaSignerInfoGeneratorBuilder(
            digestProvider
        ).build(tsaSigner, tsa.certificate)
        val tokenGenerator = org.bouncycastle.tsp.TimeStampTokenGenerator(
            signerInfoGenerator,
            digestProvider.get(
                org.bouncycastle.asn1.x509.AlgorithmIdentifier(
                    org.bouncycastle.asn1.nist.NISTObjectIdentifiers.id_sha256
                )
            ),
            org.bouncycastle.asn1.ASN1ObjectIdentifier("1.2.3.4.1")
        )
        tokenGenerator.addCertificates(
            org.bouncycastle.util.CollectionStore(
                listOf(org.bouncycastle.cert.jcajce.JcaX509CertificateHolder(tsa.certificate))
            )
        )
        val responseGenerator = org.bouncycastle.tsp.TimeStampResponseGenerator(
            tokenGenerator,
            org.bouncycastle.tsp.TSPAlgorithms.ALLOWED
        )
        return TimestampSource { requestBytes ->
            responseGenerator.generate(
                org.bouncycastle.tsp.TimeStampRequest(requestBytes),
                BigInteger.ONE,
                Date()
            ).encoded
        }
    }

    @Test
    fun `adds a verifiable archive timestamp`() {
        val identity = newIdentity("Archive Signer")
        val tsa = newIdentity("Archive TSA", timeStamping = true)

        val signed = sign(samplePdf(), identity, PdfSignatureOptions())
        val withDss = PdfLtv.addValidationInfo(
            signed,
            LtvMaterial(certificates = listOf(identity.certificate.encoded))
        )

        val archived = PdfLtv.addArchiveTimestamp(withDss, timestampSource(tsa))

        assertTrue(archived.size > withDss.size)
        val all = PdfSignatureVerifier.verifyAll(archived, setOf(tsa.certificate))
        assertEquals(2, all.size)
        assertTrue(all[0].valid)
        assertFalse(all[0].isDocumentTimestamp)

        val stamp = all[1]
        assertTrue(stamp.isDocumentTimestamp)
        assertTrue(stamp.valid)
        assertTrue(stamp.digestMatches)
        assertTrue(stamp.coversWholeDocument)
        assertEquals(true, stamp.chainTrusted)
    }

    private fun pkcs12(identity: Identity, password: CharArray): ByteArray {
        val store = java.security.KeyStore.getInstance("PKCS12")
        store.load(null, null)
        store.setKeyEntry("signer", identity.keyPair.private, password, arrayOf(identity.certificate))
        return ByteArrayOutputStream().use { output ->
            store.store(output, password)
            output.toByteArray()
        }
    }

    @Test
    fun `embeds validation material in a DSS without breaking the signature`() {
        val identity = newIdentity("LTV Signer")
        val signed = sign(samplePdf(), identity, PdfSignatureOptions())

        val enriched = PdfLtv.addValidationInfo(
            signed,
            LtvMaterial(
                certificates = listOf(identity.certificate.encoded),
                ocspResponses = listOf(byteArrayOf(1, 2, 3, 4))
            )
        )

        assertTrue(enriched.size > signed.size)
        assertTrue(PdfSignatureVerifier.verifyLast(enriched).valid)

        PDDocument.load(enriched).use { document ->
            val dss = document.documentCatalog.cosObject
                .getDictionaryObject(com.tom_roush.pdfbox.cos.COSName.getPDFName("DSS"))
                as com.tom_roush.pdfbox.cos.COSDictionary
            val certs = dss.getDictionaryObject(
                com.tom_roush.pdfbox.cos.COSName.getPDFName("Certs")
            ) as com.tom_roush.pdfbox.cos.COSArray
            assertEquals(1, certs.size())
            val ocsps = dss.getDictionaryObject(
                com.tom_roush.pdfbox.cos.COSName.getPDFName("OCSPs")
            ) as com.tom_roush.pdfbox.cos.COSArray
            assertEquals(1, ocsps.size())

            val vri = dss.getDictionaryObject(
                com.tom_roush.pdfbox.cos.COSName.getPDFName("VRI")
            ) as com.tom_roush.pdfbox.cos.COSDictionary
            val entry = vri.getDictionaryObject(vri.keySet().first())
                as com.tom_roush.pdfbox.cos.COSDictionary
            val vriCerts = entry.getDictionaryObject(
                com.tom_roush.pdfbox.cos.COSName.getPDFName("Cert")
            ) as com.tom_roush.pdfbox.cos.COSArray
            assertEquals(1, vriCerts.size())
        }
    }

    @Test
    fun `empty LTV material returns the input unchanged`() {
        val pdf = samplePdf()
        assertTrue(PdfLtv.addValidationInfo(pdf, LtvMaterial()).contentEquals(pdf))
    }

    @Test(expected = PdfSignatureException::class)
    fun `rejects documents without signatures`() {
        PdfSignatureVerifier.verifyLast(samplePdf())
    }

    @Test
    fun `lists and signs into an existing empty signature field`() {
        val identity = newIdentity("Field Signer")
        val input = samplePdfWithSignatureField(
            "ApprovalSignature",
            PDRectangle(50f, 60f, 200f, 80f)
        )
        val before = PdfSignatureVerifier.signatureFields(input)
        assertEquals(1, before.size)
        assertEquals("ApprovalSignature", before.single().name)
        assertFalse(before.single().signed)
        assertEquals(0, before.single().pageIndex)
        assertEquals(50f, before.single().left, 0.01f)
        assertEquals(60f, before.single().bottom, 0.01f)
        assertEquals(200f, before.single().width, 0.01f)
        assertEquals(80f, before.single().height, 0.01f)

        val out = ByteArrayOutputStream()
        val info = PdfSigner.sign(
            ByteArrayInputStream(input),
            out,
            identity.credentials,
            PdfSignatureOptions(
                signatureFieldName = "ApprovalSignature",
                reason = "Approved"
            )
        )
        assertTrue(info.valid)
        assertTrue(info.coversWholeDocument)
        assertTrue(info.digestMatches)

        val signed = out.toByteArray()
        val after = PdfSignatureVerifier.signatureFields(signed)
        assertEquals(1, after.size)
        assertEquals("ApprovalSignature", after.single().name)
        assertTrue(after.single().signed)
        PDDocument.load(signed).use { document ->
            assertEquals(1, document.signatureDictionaries.size)
            assertEquals("ApprovalSignature", document.signatureFields.single().partialName)
        }
    }

    @Test
    fun `creates a named signature field when none exists`() {
        val identity = newIdentity("Named Field Signer")
        val out = ByteArrayOutputStream()
        val info = PdfSigner.sign(
            ByteArrayInputStream(samplePdf()),
            out,
            identity.credentials,
            PdfSignatureOptions(signatureFieldName = "CustomSignature")
        )
        assertTrue(info.valid)
        val fields = PdfSignatureVerifier.signatureFields(out.toByteArray())
        assertEquals(1, fields.size)
        assertEquals("CustomSignature", fields.single().name)
        assertTrue(fields.single().signed)
    }

    @Test
    fun `rejects signing a field that is already signed`() {
        val identity = newIdentity("Already Signed Field")
        val first = sign(
            samplePdfWithSignatureField("OnceSignature"),
            identity,
            PdfSignatureOptions(signatureFieldName = "OnceSignature")
        )
        try {
            sign(
                first,
                identity,
                PdfSignatureOptions(signatureFieldName = "OnceSignature")
            )
            fail("expected PdfSignatureException")
        } catch (expected: PdfSignatureException) {
            assertTrue(expected.message.orEmpty().contains("already signed"))
        }
    }

    @Test
    fun `rejects a signature field name that belongs to a non-signature field`() {
        val document = PDDocument()
        val bytes = try {
            document.addPage(PDPage(PDRectangle.A4))
            val acroForm = PDAcroForm(document)
            document.documentCatalog.acroForm = acroForm
            val textField = com.tom_roush.pdfbox.pdmodel.interactive.form.PDTextField(acroForm).apply {
                partialName = "TextField"
            }
            acroForm.fields.add(textField)
            val out = ByteArrayOutputStream()
            document.save(out)
            out.toByteArray()
        } finally {
            document.close()
        }
        val identity = newIdentity("Conflict Signer")
        try {
            sign(bytes, identity, PdfSignatureOptions(signatureFieldName = "TextField"))
            fail("expected PdfSignatureException")
        } catch (expected: PdfSignatureException) {
            assertTrue(
                "unexpected message: ${expected.message}",
                expected.message.orEmpty().contains("non-signature form field")
            )
        }
    }

    @Test
    fun `creates and verifies a DocMDP certification signature`() {
        val identity = newIdentity("Certifier")
        val out = ByteArrayOutputStream()
        val info = PdfSigner.sign(
            ByteArrayInputStream(samplePdf()),
            out,
            identity.credentials,
            PdfSignatureOptions(reason = "Certified", certificationPermission = 1)
        )
        assertTrue(info.valid)
        assertEquals(1, info.docMdpPermission)
        assertNull(info.fieldMdpAction)
        assertTrue(info.coversWholeDocument)

        val signed = out.toByteArray()
        val all = PdfSignatureVerifier.verifyAll(signed)
        assertEquals(1, all.size)
        assertEquals(1, all[0].docMdpPermission)
        PDDocument.load(signed).use { document ->
            val perms = document.documentCatalog.cosObject
                .getDictionaryObject(com.tom_roush.pdfbox.cos.COSName.PERMS)
                as com.tom_roush.pdfbox.cos.COSDictionary
            val docMdp = perms
                .getDictionaryObject(com.tom_roush.pdfbox.cos.COSName.getPDFName("DocMDP"))
                as com.tom_roush.pdfbox.cos.COSDictionary
            assertTrue(docMdp.containsKey(com.tom_roush.pdfbox.cos.COSName.CONTENTS))
            assertTrue(
                docMdp.containsKey(com.tom_roush.pdfbox.cos.COSName.getPDFName("ByteRange"))
            )
        }
    }

    @Test
    fun `rejects a DocMDP certification signature after an existing signature`() {
        val identity = newIdentity("First Signer")
        val first = sign(samplePdf(), identity, PdfSignatureOptions())
        try {
            sign(first, identity, PdfSignatureOptions(certificationPermission = 1))
            fail("expected PdfSignatureException")
        } catch (expected: PdfSignatureException) {
            assertTrue(expected.message.orEmpty().contains("first signature"))
        }
    }

    @Test
    fun `reports later changes against a DocMDP signature`() {
        val identity = newIdentity("Certifier")
        val certified = sign(
            samplePdf(),
            identity,
            PdfSignatureOptions(certificationPermission = 2)
        )
        val appended = certified + "\n% later change\n".toByteArray()
        val info = PdfSignatureVerifier.verifyLast(appended)
        assertTrue(info.valid)
        assertFalse(info.coversWholeDocument)
        assertEquals(2, info.docMdpPermission)
        assertEquals(
            listOf(PdfSignatureChangeKind.OTHER),
            info.changesSinceSignature.map { it.kind }
        )
        assertEquals(false, info.docMdpSatisfied)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `rejects an invalid DocMDP permission`() {
        PdfSignatureOptions(certificationPermission = 4)
    }

    private fun samplePdfWithTextField(name: String): ByteArray {
        PDDocument().use { document ->
            document.addPage(PDPage(PDRectangle.A4))
            val acroForm = PDAcroForm(document)
            document.documentCatalog.acroForm = acroForm
            acroForm.fields.add(
                com.tom_roush.pdfbox.pdmodel.interactive.form.PDTextField(acroForm).apply {
                    partialName = name
                }
            )
            val out = ByteArrayOutputStream()
            document.save(out)
            return out.toByteArray()
        }
    }

    @Test
    fun `writes and verifies FieldMDP restrictions`() {
        val identity = newIdentity("Field Restrictor")
        val input = samplePdfWithTextField("Amount")
        val out = ByteArrayOutputStream()
        val info = PdfSigner.sign(
            ByteArrayInputStream(input),
            out,
            identity.credentials,
            PdfSignatureOptions(
                certificationPermission = 2,
                fieldMdp = PdfFieldMdp("Include", listOf("Amount"))
            )
        )
        assertTrue(info.valid)
        assertEquals(2, info.docMdpPermission)
        assertEquals("Include", info.fieldMdpAction)
        assertEquals(listOf("Amount"), info.fieldMdpFields)

        val verified = PdfSignatureVerifier.verifyLast(out.toByteArray())
        assertTrue(verified.valid)
        assertEquals(2, verified.docMdpPermission)
        assertEquals("Include", verified.fieldMdpAction)
        assertEquals(listOf("Amount"), verified.fieldMdpFields)

        PDDocument.load(out.toByteArray()).use { document ->
            val signature = document.signatureDictionaries.first()
            val references = signature.cosObject.getDictionaryObject(
                com.tom_roush.pdfbox.cos.COSName.REFERENCE
            ) as com.tom_roush.pdfbox.cos.COSArray
            val fieldMdp = (0 until references.size()).map {
                references.getObject(it)
            }.filterIsInstance<com.tom_roush.pdfbox.cos.COSDictionary>().first { dict ->
                dict.getDictionaryObject(com.tom_roush.pdfbox.cos.COSName.TRANSFORM_METHOD) ==
                    com.tom_roush.pdfbox.cos.COSName.getPDFName("FieldMDP")
            }
            val params = fieldMdp.getDictionaryObject(
                com.tom_roush.pdfbox.cos.COSName.TRANSFORM_PARAMS
            ) as com.tom_roush.pdfbox.cos.COSDictionary
            assertNotNull(
                "FieldMDP TransformParams must carry /Data (ISO 32000)",
                params.getDictionaryObject(com.tom_roush.pdfbox.cos.COSName.getPDFName("Data"))
            )
        }
    }

    @Test
    fun `writes FieldMDP All without a field list`() {
        val identity = newIdentity("All Fields")
        val signed = sign(
            samplePdf(),
            identity,
            PdfSignatureOptions(fieldMdp = PdfFieldMdp("All"))
        )
        val info = PdfSignatureVerifier.verifyLast(signed)
        assertTrue(info.valid)
        assertEquals("All", info.fieldMdpAction)
        assertTrue(info.fieldMdpFields.isEmpty())
    }

    @Test
    fun `rejects invalid FieldMDP options`() {
        try {
            PdfFieldMdp("Include")
            fail("expected IllegalArgumentException")
        } catch (_: IllegalArgumentException) {
        }
        try {
            PdfFieldMdp("Other", listOf("A"))
            fail("expected IllegalArgumentException")
        } catch (_: IllegalArgumentException) {
        }
        try {
            PdfFieldMdp("Exclude", listOf(" "))
            fail("expected IllegalArgumentException")
        } catch (_: IllegalArgumentException) {
        }
    }

    private fun samplePdfWithTextFields(vararg names: String): ByteArray {
        PDDocument().use { document ->
            document.addPage(PDPage(PDRectangle.A4))
            val acroForm = PDAcroForm(document)
            acroForm.defaultAppearance = "/Helv 0 Tf 0 g"
            // Skip appearance generation in JVM tests: PDFBox's generator needs
            // Android font resources and /DR that this sample does not embed.
            acroForm.setNeedAppearances(true)
            document.documentCatalog.acroForm = acroForm
            for (name in names) {
                acroForm.fields.add(
                    PDTextField(acroForm).apply { partialName = name }
                )
            }
            val out = ByteArrayOutputStream()
            document.save(out)
            return out.toByteArray()
        }
    }

    private fun markForUpdate(document: PDDocument) {
        val visited = java.util.IdentityHashMap<com.tom_roush.pdfbox.cos.COSBase, Boolean>()
        fun mark(base: com.tom_roush.pdfbox.cos.COSBase?) {
            if (base == null) return
            val actual = if (base is com.tom_roush.pdfbox.cos.COSObject) {
                base.`object`
            } else {
                base
            } ?: return
            if (visited.put(actual, true) != null) return
            when (actual) {
                is com.tom_roush.pdfbox.cos.COSDictionary -> {
                    val type = actual.getCOSName(com.tom_roush.pdfbox.cos.COSName.TYPE)
                    // Never rewrite signature dictionaries in a later incremental
                    // update; COSWriter would try to patch their ByteRange.
                    if (
                        type == com.tom_roush.pdfbox.cos.COSName.SIG ||
                        type == com.tom_roush.pdfbox.cos.COSName.DOC_TIME_STAMP
                    ) {
                        return
                    }
                    actual.setNeedToBeUpdated(true)
                    for (value in actual.entrySet().map { it.value }) mark(value)
                }
                is com.tom_roush.pdfbox.cos.COSArray -> {
                    actual.setNeedToBeUpdated(true)
                    for (index in 0 until actual.size()) mark(actual.getObject(index))
                }
                else -> {
                    if (base is com.tom_roush.pdfbox.cos.COSObject) {
                        base.setNeedToBeUpdated(true)
                    }
                }
            }
        }
        document.documentInformation
        mark(document.documentCatalog.cosObject)
        mark(document.documentInformation.cosObject)
    }

    private fun incrementalUpdate(pdf: ByteArray, mutate: (PDDocument) -> Unit): ByteArray {
        PDDocument.load(pdf).use { document ->
            mutate(document)
            markForUpdate(document)
            val out = ByteArrayOutputStream()
            document.saveIncremental(out)
            return out.toByteArray()
        }
    }

    private fun fillField(pdf: ByteArray, name: String, value: String): ByteArray =
        incrementalUpdate(pdf) { document ->
            val form = document.documentCatalog.getAcroForm(null)
            val field = form.getField(name) as PDTextField
            field.value = value
            field.cosObject.setNeedToBeUpdated(true)
            field.widgets.forEach { it.cosObject.setNeedToBeUpdated(true) }
            form.cosObject.setNeedToBeUpdated(true)
        }

    private fun addTextAnnotation(pdf: ByteArray): ByteArray =
        incrementalUpdate(pdf) { document ->
            val page = document.getPage(0)
            page.annotations.add(
                PDAnnotationText().apply {
                    contents = "Later note"
                    rectangle = PDRectangle(50f, 50f, 20f, 20f)
                }
            )
            page.cosObject.setNeedToBeUpdated(true)
        }

    private fun changeMetadata(pdf: ByteArray, title: String): ByteArray =
        incrementalUpdate(pdf) { document ->
            document.documentInformation.title = title
            document.documentInformation.cosObject.setNeedToBeUpdated(true)
        }

    private fun rotateFirstPage(pdf: ByteArray): ByteArray =
        incrementalUpdate(pdf) { document ->
            val page = document.getPage(0)
            page.rotation = 90
            page.cosObject.setNeedToBeUpdated(true)
        }

    @Test
    fun `DocMDP permission 1 rejects later form filling`() {
        val identity = newIdentity("Certifier")
        val certified = sign(
            samplePdfWithTextFields("Amount"),
            identity,
            PdfSignatureOptions(certificationPermission = 1)
        )
        val untouched = PdfSignatureVerifier.verifyLast(certified)
        assertTrue(untouched.valid)
        assertTrue(untouched.coversWholeDocument)
        assertTrue(untouched.changesSinceSignature.isEmpty())
        assertEquals(true, untouched.docMdpSatisfied)

        val filled = fillField(certified, "Amount", "100")
        val info = PdfSignatureVerifier.verifyLast(filled)
        assertTrue(info.valid)
        assertFalse(info.coversWholeDocument)
        assertEquals(1, info.docMdpPermission)
        assertEquals(
            listOf(PdfSignatureChangeKind.FORM_FILL),
            info.changesSinceSignature.map { it.kind }
        )
        assertEquals("Amount", info.changesSinceSignature.single().fieldName)
        assertEquals(false, info.docMdpSatisfied)
        assertNull(info.fieldMdpSatisfied)
    }

    @Test
    fun `DocMDP permission 2 allows form filling and rejects annotations`() {
        val identity = newIdentity("Certifier")
        val certified = sign(
            samplePdfWithTextFields("Amount"),
            identity,
            PdfSignatureOptions(certificationPermission = 2)
        )

        val filled = fillField(certified, "Amount", "100")
        val filledInfo = PdfSignatureVerifier.verifyLast(filled)
        assertTrue(filledInfo.valid)
        assertEquals(true, filledInfo.docMdpSatisfied)
        assertEquals(
            listOf(PdfSignatureChangeKind.FORM_FILL),
            filledInfo.changesSinceSignature.map { it.kind }
        )
        assertEquals("100", PDDocument.load(filled).use {
            it.documentCatalog.getAcroForm(null).getField("Amount").valueAsString
        })

        val annotated = addTextAnnotation(certified)
        val annotatedInfo = PdfSignatureVerifier.verifyLast(annotated)
        assertTrue(annotatedInfo.valid)
        assertEquals(false, annotatedInfo.docMdpSatisfied)
        assertEquals(
            listOf(PdfSignatureChangeKind.ANNOTATION),
            annotatedInfo.changesSinceSignature.map { it.kind }
        )
        assertEquals(0, annotatedInfo.changesSinceSignature.single().pageIndex)
    }

    @Test
    fun `DocMDP permission 3 allows annotations`() {
        val identity = newIdentity("Certifier")
        val certified = sign(
            samplePdf(),
            identity,
            PdfSignatureOptions(certificationPermission = 3)
        )
        val annotated = addTextAnnotation(certified)
        val info = PdfSignatureVerifier.verifyLast(annotated)
        assertTrue(info.valid)
        assertEquals(3, info.docMdpPermission)
        assertEquals(
            listOf(PdfSignatureChangeKind.ANNOTATION),
            info.changesSinceSignature.map { it.kind }
        )
        assertEquals(true, info.docMdpSatisfied)
    }

    @Test
    fun `DocMDP permission 2 rejects page and metadata changes`() {
        val identity = newIdentity("Certifier")
        val certified = sign(
            samplePdf(),
            identity,
            PdfSignatureOptions(certificationPermission = 2)
        )

        val rotated = rotateFirstPage(certified)
        val rotatedInfo = PdfSignatureVerifier.verifyLast(rotated)
        assertTrue(rotatedInfo.valid)
        assertEquals(
            listOf(PdfSignatureChangeKind.PAGE_CONTENT),
            rotatedInfo.changesSinceSignature.map { it.kind }
        )
        assertEquals(false, rotatedInfo.docMdpSatisfied)

        val retitled = changeMetadata(certified, "Changed after signing")
        val metadataInfo = PdfSignatureVerifier.verifyLast(retitled)
        assertTrue(metadataInfo.valid)
        assertEquals(
            listOf(PdfSignatureChangeKind.OTHER),
            metadataInfo.changesSinceSignature.map { it.kind }
        )
        assertEquals(false, metadataInfo.docMdpSatisfied)
    }

    @Test
    fun `DocMDP permission 2 allows a second signature`() {
        val certifier = newIdentity("Certifier")
        val certified = sign(
            samplePdfWithTextFields("Amount"),
            certifier,
            PdfSignatureOptions(certificationPermission = 2)
        )
        val second = sign(
            certified,
            newIdentity("Approver"),
            PdfSignatureOptions(reason = "Approval")
        )

        val all = PdfSignatureVerifier.verifyAll(second)
        assertEquals(2, all.size)

        val certInfo = all.first()
        assertTrue(certInfo.valid)
        assertEquals(2, certInfo.docMdpPermission)
        assertFalse(certInfo.coversWholeDocument)
        assertEquals(
            listOf(PdfSignatureChangeKind.SIGNATURE),
            certInfo.changesSinceSignature.map { it.kind }
        )
        assertEquals(true, certInfo.docMdpSatisfied)

        val approval = all.last()
        assertTrue(approval.valid)
        assertTrue(approval.coversWholeDocument)
        assertNull(approval.docMdpPermission)
        assertNull(approval.docMdpSatisfied)
        assertNull(approval.fieldMdpSatisfied)
        assertTrue(approval.changesSinceSignature.isEmpty())
    }

    @Test
    fun `FieldMDP Include allows only listed fields`() {
        val identity = newIdentity("Field Restrictor")
        val restricted = sign(
            samplePdfWithTextFields("Amount", "Other"),
            identity,
            PdfSignatureOptions(
                certificationPermission = 2,
                fieldMdp = PdfFieldMdp("Include", listOf("Amount"))
            )
        )

        val allowed = PdfSignatureVerifier.verifyLast(
            fillField(restricted, "Amount", "10")
        )
        assertTrue(allowed.valid)
        assertEquals("Include", allowed.fieldMdpAction)
        assertEquals(listOf("Amount"), allowed.fieldMdpFields)
        assertEquals(true, allowed.docMdpSatisfied)
        assertEquals(true, allowed.fieldMdpSatisfied)

        val other = PdfSignatureVerifier.verifyLast(
            fillField(restricted, "Other", "x")
        )
        assertTrue(other.valid)
        assertEquals(false, other.fieldMdpSatisfied)
        assertEquals("Other", other.changesSinceSignature.single().fieldName)
    }

    @Test
    fun `FieldMDP Exclude locks listed fields only`() {
        val identity = newIdentity("Field Restrictor")
        val restricted = sign(
            samplePdfWithTextFields("Amount", "Other"),
            identity,
            PdfSignatureOptions(
                certificationPermission = 2,
                fieldMdp = PdfFieldMdp("Exclude", listOf("Amount"))
            )
        )

        val locked = PdfSignatureVerifier.verifyLast(
            fillField(restricted, "Amount", "10")
        )
        assertTrue(locked.valid)
        assertEquals(false, locked.fieldMdpSatisfied)

        val allowed = PdfSignatureVerifier.verifyLast(
            fillField(restricted, "Other", "x")
        )
        assertTrue(allowed.valid)
        assertEquals(true, allowed.fieldMdpSatisfied)
    }

    @Test
    fun `FieldMDP All blocks any field change`() {
        val identity = newIdentity("Field Restrictor")
        val restricted = sign(
            samplePdfWithTextFields("Amount"),
            identity,
            PdfSignatureOptions(
                certificationPermission = 2,
                fieldMdp = PdfFieldMdp("All")
            )
        )

        val untouched = PdfSignatureVerifier.verifyLast(restricted)
        assertTrue(untouched.valid)
        assertEquals(true, untouched.fieldMdpSatisfied)

        val filled = PdfSignatureVerifier.verifyLast(
            fillField(restricted, "Amount", "10")
        )
        assertTrue(filled.valid)
        assertEquals(false, filled.fieldMdpSatisfied)
    }

    @Test
    fun `signs and verifies EC DSA and Ed25519 keys`() {
        for (algorithm in listOf("EC", "DSA", "Ed25519")) {
            val identity = identityForAlgorithm(algorithm)
            val out = ByteArrayOutputStream()
            try {
                PdfSigner.sign(
                    ByteArrayInputStream(samplePdf()),
                    out,
                    identity.credentials,
                    PdfSignatureOptions()
                )
            } catch (_: PdfSignatureException) {
                // The signer's self-check throws after writing; inspect the
                // verifier fields below to diagnose algorithm support.
            }
            val info = PdfSignatureVerifier.verifyLast(out.toByteArray())
            assertTrue(
                "$algorithm signature should be valid: " +
                    "signature=${info.signatureValid} digest=${info.digestMatches} " +
                    "gap=${info.contentsGapValid} embedded=${info.embeddedTimestampValid} " +
                    "oid=${info.signatureAlgorithmOid} digestOid=${info.digestAlgorithm}",
                info.valid
            )
            assertTrue("$algorithm digest should match", info.digestMatches)
        }
    }

    @Test
    fun `signs and verifies an RSA-PSS signature`() {
        val identity = newIdentity("PSS Signer")
        val signed = sign(
            samplePdf(),
            identity,
            PdfSignatureOptions(signatureAlgorithm = "SHA256withRSAandMGF1")
        )

        val info = PdfSignatureVerifier.verifyLast(signed)
        assertTrue("RSA-PSS signature should verify: $info", info.valid)
        assertEquals("1.2.840.113549.1.1.10", info.signatureAlgorithmOid)
    }

    @Test
    fun `builds trust through an intermediate certificate`() {
        val now = System.currentTimeMillis()
        val rootKey = keyPairFor("RSA")
        val rootName = X500Name("CN=BilanPDF Test Root CA, O=BilanPDF Test")
        val rootCert = certificate(
            subject = rootName,
            issuer = rootName,
            publicKey = rootKey.public,
            issuerPrivateKey = rootKey.private,
            ca = true
        )

        val intermediateKey = keyPairFor("RSA")
        val intermediateName = X500Name("CN=BilanPDF Test Intermediate CA, O=BilanPDF Test")
        val intermediateCert = certificate(
            subject = intermediateName,
            issuer = rootName,
            publicKey = intermediateKey.public,
            issuerPrivateKey = rootKey.private,
            ca = true
        )

        val leafKey = keyPairFor("RSA")
        val leafName = X500Name("CN=BilanPDF Test Leaf, O=BilanPDF Test")
        val leafCert = certificate(
            subject = leafName,
            issuer = intermediateName,
            publicKey = leafKey.public,
            issuerPrivateKey = intermediateKey.private,
            ca = false
        )

        val credentials = SignerCredentials(
            leafKey.private,
            listOf(leafCert, intermediateCert)
        )
        val out = ByteArrayOutputStream()
        PdfSigner.sign(
            ByteArrayInputStream(samplePdf()),
            out,
            credentials,
            PdfSignatureOptions(name = "Chain Leaf")
        )

        val info = PdfSignatureVerifier.verifyLast(
            out.toByteArray(),
            trustedRoots = setOf(rootCert)
        )
        assertTrue(info.valid)
        assertEquals(true, info.chainTrusted)
    }

    @Test
    fun `an expired certificate is cryptographically valid but not trusted`() {
        val rootKey = keyPairFor("RSA")
        val rootName = X500Name("CN=BilanPDF Expiry Root CA, O=BilanPDF Test")
        val rootCert = certificate(
            subject = rootName,
            issuer = rootName,
            publicKey = rootKey.public,
            issuerPrivateKey = rootKey.private,
            ca = true
        )
        val leafKey = keyPairFor("RSA")
        val leafName = X500Name("CN=BilanPDF Expired Leaf, O=BilanPDF Test")
        val now = System.currentTimeMillis()
        val expiredCert = certificate(
            subject = leafName,
            issuer = rootName,
            publicKey = leafKey.public,
            issuerPrivateKey = rootKey.private,
            ca = false,
            notBefore = Date(now - 3L * 86_400_000L),
            notAfter = Date(now - 86_400_000L)
        )

        val credentials = SignerCredentials(leafKey.private, listOf(expiredCert))
        val out = ByteArrayOutputStream()
        PdfSigner.sign(
            ByteArrayInputStream(samplePdf()),
            out,
            credentials,
            PdfSignatureOptions()
        )

        val info = PdfSignatureVerifier.verifyLast(
            out.toByteArray(),
            trustedRoots = setOf(rootCert)
        )
        assertTrue("the CMS signature itself should still be valid", info.valid)
        assertEquals(false, info.chainTrusted)
    }

    @Test
    fun `DSS certificates complete a missing intermediate chain`() {
        val rootKey = keyPairFor("RSA")
        val rootName = X500Name("CN=DSS Root CA, O=BilanPDF Test")
        val rootCert = certificate(rootName, rootName, rootKey.public, rootKey.private, true)

        val intermediateKey = keyPairFor("RSA")
        val intermediateName = X500Name("CN=DSS Intermediate CA, O=BilanPDF Test")
        val intermediateCert = certificate(
            intermediateName,
            rootName,
            intermediateKey.public,
            rootKey.private,
            true
        )

        val leafKey = keyPairFor("RSA")
        val leafName = X500Name("CN=DSS Leaf, O=BilanPDF Test")
        val leafCert = certificate(
            leafName,
            intermediateName,
            leafKey.public,
            intermediateKey.private,
            false
        )

        // The CMS only carries the leaf; DSS must supply intermediate/root.
        val leafOnlyCredentials = SignerCredentials(leafKey.private, listOf(leafCert))
        val out = ByteArrayOutputStream()
        PdfSigner.sign(
            ByteArrayInputStream(samplePdf()),
            out,
            leafOnlyCredentials,
            PdfSignatureOptions()
        )
        val signed = out.toByteArray()
        assertEquals(
            false,
            PdfSignatureVerifier.verifyLast(signed, setOf(rootCert)).chainTrusted
        )

        val withDss = PdfLtv.addValidationInfo(
            signed,
            LtvMaterial(
                certificates = listOf(
                    leafCert.encoded,
                    intermediateCert.encoded,
                    rootCert.encoded
                )
            )
        )
        val verified = PdfSignatureVerifier.verifyLast(withDss, setOf(rootCert))
        assertTrue(verified.valid)
        assertEquals(true, verified.chainTrusted)
    }

    @Test
    fun `DSS VRI is published under raw and trimmed content keys`() {
        val identity = newIdentity("VRI Keys")
        val signed = sign(samplePdf(), identity, PdfSignatureOptions())
        val enriched = PdfLtv.addValidationInfo(
            signed,
            LtvMaterial(certificates = listOf(identity.certificate.encoded))
        )
        assertTrue(PdfSignatureVerifier.verifyLast(enriched).vriEntryPresent)

        PDDocument.load(enriched).use { document ->
            val signature = document.signatureDictionaries.last()
            val contents = signature.contents
            assertNotNull(contents)
            val rawKey = sha1Hex(contents!!)
            val trimmedKey = sha1Hex(DerContents.trim(contents))
            val dss = document.documentCatalog.cosObject
                .getDictionaryObject(com.tom_roush.pdfbox.cos.COSName.getPDFName("DSS"))
                as com.tom_roush.pdfbox.cos.COSDictionary
            val vri = dss.getDictionaryObject(
                com.tom_roush.pdfbox.cos.COSName.getPDFName("VRI")
            ) as com.tom_roush.pdfbox.cos.COSDictionary

            assertNotNull("missing raw-content VRI key $rawKey", vri.getDictionaryObject(
                com.tom_roush.pdfbox.cos.COSName.getPDFName(rawKey)
            ))
            assertNotNull("missing trimmed-content VRI key $trimmedKey", vri.getDictionaryObject(
                com.tom_roush.pdfbox.cos.COSName.getPDFName(trimmedKey)
            ))
        }
    }

    @Test
    fun `DSS VRI includes raw and trimmed keys for every signature`() {
        val first = newIdentity("First VRI Signer")
        val second = newIdentity("Second VRI Signer")
        val once = sign(samplePdf(), first, PdfSignatureOptions())
        val twice = sign(once, second, PdfSignatureOptions())
        val enriched = PdfLtv.addValidationInfo(
            twice,
            LtvMaterial(
                certificates = listOf(
                    first.certificate.encoded,
                    second.certificate.encoded
                )
            )
        )

        PDDocument.load(enriched).use { document ->
            val signatures = document.signatureDictionaries
            assertEquals(2, signatures.size)

            val dss = document.documentCatalog.cosObject
                .getDictionaryObject(com.tom_roush.pdfbox.cos.COSName.getPDFName("DSS"))
                as com.tom_roush.pdfbox.cos.COSDictionary
            val vri = dss.getDictionaryObject(
                com.tom_roush.pdfbox.cos.COSName.getPDFName("VRI")
            ) as com.tom_roush.pdfbox.cos.COSDictionary

            val expectedKeys = signatures.flatMap { signature ->
                val contents = signature.contents
                assertNotNull(contents)
                listOf(
                    sha1Hex(contents!!),
                    sha1Hex(DerContents.trim(contents))
                )
            }.toSet()
            // Raw and trimmed hashes may coincide when PDFBox returns the exact
            // DER contents; the important invariant is one resolvable VRI entry
            // set per signature, not four globally distinct hash strings.
            assertTrue(expectedKeys.size >= signatures.size)
            for (key in expectedKeys) {
                assertNotNull(
                    "missing VRI key $key",
                    vri.getDictionaryObject(
                        com.tom_roush.pdfbox.cos.COSName.getPDFName(key)
                    )
                )
            }
        }

        val verified = PdfSignatureVerifier.verifyAll(enriched)
        assertEquals(2, verified.size)
        assertTrue(verified.all { it.vriEntryPresent })
    }

    private fun sha1Hex(bytes: ByteArray): String =
        java.security.MessageDigest.getInstance("SHA-1").digest(bytes)
            .joinToString("") { "%02X".format(it.toInt() and 0xFF) }

    private fun identityForAlgorithm(algorithm: String): Identity {
        val keyPair = keyPairFor(algorithm)
        val name = X500Name("CN=$algorithm Signer, O=BilanPDF Test")
        val certificate = certificate(
            subject = name,
            issuer = name,
            publicKey = keyPair.public,
            issuerPrivateKey = keyPair.private,
            ca = false
        )
        return Identity(keyPair, certificate)
    }

    private fun keyPairFor(algorithm: String): KeyPair {
        val generator = KeyPairGenerator.getInstance(algorithm, provider)
        if (algorithm == "DSA") generator.initialize(2048)
        return generator.generateKeyPair()
    }

    private fun certificate(
        subject: X500Name,
        issuer: X500Name,
        publicKey: java.security.PublicKey,
        issuerPrivateKey: java.security.PrivateKey,
        ca: Boolean,
        notBefore: Date = Date(System.currentTimeMillis() - 86_400_000L),
        notAfter: Date = Date(System.currentTimeMillis() + 365L * 86_400_000L)
    ): X509Certificate {
        val now = System.currentTimeMillis()
        val builder = JcaX509v3CertificateBuilder(
            issuer,
            BigInteger.valueOf(now + subject.hashCode().toLong()),
            notBefore,
            notAfter,
            subject,
            publicKey
        )
        if (ca) {
            builder.addExtension(
                org.bouncycastle.asn1.x509.Extension.basicConstraints,
                true,
                org.bouncycastle.asn1.x509.BasicConstraints(true)
            )
            builder.addExtension(
                org.bouncycastle.asn1.x509.Extension.keyUsage,
                true,
                org.bouncycastle.asn1.x509.KeyUsage(
                    org.bouncycastle.asn1.x509.KeyUsage.keyCertSign or
                        org.bouncycastle.asn1.x509.KeyUsage.cRLSign
                )
            )
        } else {
            builder.addExtension(
                org.bouncycastle.asn1.x509.Extension.basicConstraints,
                true,
                org.bouncycastle.asn1.x509.BasicConstraints(false)
            )
        }
        val signerAlgorithm = when (issuerPrivateKey.algorithm.uppercase()) {
            "EC", "ECDSA" -> "SHA256withECDSA"
            "DSA" -> "SHA256withDSA"
            "ED25519" -> "Ed25519"
            else -> "SHA256withRSA"
        }
        val signer = JcaContentSignerBuilder(signerAlgorithm)
            .setProvider(provider)
            .build(issuerPrivateKey)
        return JcaX509CertificateConverter()
            .setProvider(provider)
            .getCertificate(builder.build(signer))
    }
}
