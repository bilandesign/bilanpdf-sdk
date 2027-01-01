package com.bilandesign.bilanpdf.signatures

import androidx.test.ext.junit.runners.AndroidJUnit4
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationText
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDAcroForm
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDTextField
import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.cert.X509v2CRLBuilder
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.jce.provider.BouncyCastleProvider
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.math.BigInteger
import java.security.KeyPairGenerator
import java.security.cert.X509Certificate
import java.util.Date

@RunWith(AndroidJUnit4::class)
class PdfSignatureInstrumentedTest {

    private val provider = BouncyCastleProvider()

    private fun createCertificate(): Triple<java.security.KeyPair, X509Certificate, ByteArray> {
        val generator = KeyPairGenerator.getInstance("RSA")
        generator.initialize(2048)
        val pair = generator.generateKeyPair()
        val subject = X500Name("CN=Device Tester, O=BilanPDF Test")
        val now = System.currentTimeMillis()
        val builder = JcaX509v3CertificateBuilder(
            subject,
            BigInteger.valueOf(now),
            Date(now - 86_400_000L),
            Date(now + 365L * 86_400_000L),
            subject,
            pair.public
        )
        val signer = JcaContentSignerBuilder("SHA256withRSA")
            .setProvider(provider)
            .build(pair.private)
        val certificate = JcaX509CertificateConverter()
            .setProvider(provider)
            .getCertificate(builder.build(signer))

        val document = PDDocument()
        try {
            document.addPage(PDPage(PDRectangle.A4))
            val out = ByteArrayOutputStream()
            document.save(out)
            return Triple(pair, certificate, out.toByteArray())
        } finally {
            document.close()
        }
    }

    @Test
    fun signsAndVerifiesOnDevice() {
        val (pair, certificate, pdf) = createCertificate()
        val output = ByteArrayOutputStream()
        val info = PdfSigner.sign(
            ByteArrayInputStream(pdf),
            output,
            SignerCredentials(pair.private, listOf(certificate)),
            PdfSignatureOptions(reason = "Device test")
        )

        assertTrue(info.valid)
        assertTrue(info.coversWholeDocument)
        assertEquals("Device Tester", info.signerName)
        assertEquals("SHA-256", info.digestAlgorithm)

        val verified = PdfSignatureVerifier.verifyLast(
            output.toByteArray(),
            trustedRoots = setOf(certificate)
        )
        assertTrue(verified.valid)
        assertEquals(true, verified.chainTrusted)

        val tampered = output.toByteArray()
        tampered[7] = if (tampered[7] == '4'.code.toByte()) '5'.code.toByte() else '4'.code.toByte()
        val broken = PdfSignatureVerifier.verifyLast(tampered)
        assertFalse(broken.valid)
        assertFalse(broken.digestMatches)
    }

    @Test
    fun signsWithAVisibleWidget() {
        val (pair, certificate, pdf) = createCertificate()

        val stamp = Bitmap.createBitmap(240, 90, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(stamp)
        canvas.drawColor(Color.WHITE)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLUE
            textSize = 28f
        }
        canvas.drawText("Bilan", 12f, 50f, paint)
        val png = ByteArrayOutputStream().use { out ->
            stamp.compress(Bitmap.CompressFormat.PNG, 100, out)
            out.toByteArray()
        }
        stamp.recycle()

        val output = ByteArrayOutputStream()
        val info = PdfSigner.sign(
            ByteArrayInputStream(pdf),
            output,
            SignerCredentials(pair.private, listOf(certificate)),
            PdfSignatureOptions(
                name = "Visible Tester",
                reason = "Approval",
                visibleSignature = PdfVisibleSignature(
                    image = png,
                    pageIndex = 0,
                    x = 50f,
                    y = 60f,
                    width = 200f,
                    height = 80f
                )
            )
        )

        assertTrue(info.valid)
        assertTrue(info.coversWholeDocument)

        PDDocument.load(output.toByteArray()).use { document ->
            val fields = document.signatureFields
            assertEquals(1, fields.size)
            val widget = fields.first().widgets.first()
            val rectangle = widget.rectangle
            assertEquals(50f, rectangle.lowerLeftX, 0.5f)
            assertEquals(60f, rectangle.lowerLeftY, 0.5f)
            assertEquals(200f, rectangle.width, 0.5f)
            assertEquals(80f, rectangle.height, 0.5f)
        }
    }

    private fun createCertificateWithTextField(): Triple<java.security.KeyPair, X509Certificate, ByteArray> {
        val generator = KeyPairGenerator.getInstance("RSA")
        generator.initialize(2048)
        val pair = generator.generateKeyPair()
        val subject = X500Name("CN=Device Certifier, O=BilanPDF Test")
        val now = System.currentTimeMillis()
        val builder = JcaX509v3CertificateBuilder(
            subject,
            BigInteger.valueOf(now),
            Date(now - 86_400_000L),
            Date(now + 365L * 86_400_000L),
            subject,
            pair.public
        )
        val signer = JcaContentSignerBuilder("SHA256withRSA")
            .setProvider(provider)
            .build(pair.private)
        val certificate = JcaX509CertificateConverter()
            .setProvider(provider)
            .getCertificate(builder.build(signer))

        PDDocument().use { document ->
            document.addPage(PDPage(PDRectangle.A4))
            val acroForm = PDAcroForm(document)
            acroForm.defaultAppearance = "/Helv 0 Tf 0 g"
            acroForm.setNeedAppearances(true)
            document.documentCatalog.acroForm = acroForm
            acroForm.fields.add(PDTextField(acroForm).apply { partialName = "Amount" })
            val out = ByteArrayOutputStream()
            document.save(out)
            return Triple(pair, certificate, out.toByteArray())
        }
    }

    private fun incrementalUpdate(pdf: ByteArray, mutate: (PDDocument) -> Unit): ByteArray {
        PDDocument.load(pdf).use { document ->
            mutate(document)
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
                        // Never rewrite signature dictionaries in a later
                        // incremental update; COSWriter would patch ByteRange.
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
            val out = ByteArrayOutputStream()
            document.saveIncremental(out)
            return out.toByteArray()
        }
    }

    @Test
    fun classifiesIncrementalChangesAgainstDocMdpOnDevice() {
        val (pair, certificate, pdf) = createCertificateWithTextField()
        val signedOut = ByteArrayOutputStream()
        val info = PdfSigner.sign(
            ByteArrayInputStream(pdf),
            signedOut,
            SignerCredentials(pair.private, listOf(certificate)),
            PdfSignatureOptions(reason = "Certified form", certificationPermission = 2)
        )
        assertTrue(info.valid)
        assertTrue(info.coversWholeDocument)
        assertEquals(true, info.docMdpSatisfied)
        val signed = signedOut.toByteArray()

        val filled = incrementalUpdate(signed) { document ->
            val form = document.documentCatalog.getAcroForm(null)
            val field = form.getField("Amount") as PDTextField
            field.value = "42"
            field.cosObject.setNeedToBeUpdated(true)
            form.cosObject.setNeedToBeUpdated(true)
        }
        val filledInfo = PdfSignatureVerifier.verifyLast(filled)
        assertTrue(filledInfo.valid)
        assertFalse(filledInfo.coversWholeDocument)
        assertEquals(
            listOf(PdfSignatureChangeKind.FORM_FILL),
            filledInfo.changesSinceSignature.map { it.kind }
        )
        assertEquals("Amount", filledInfo.changesSinceSignature.single().fieldName)
        assertEquals(true, filledInfo.docMdpSatisfied)
        PDDocument.load(filled).use { document ->
            assertEquals(
                "42",
                document.documentCatalog.getAcroForm(null).getField("Amount").valueAsString
            )
        }

        val annotated = incrementalUpdate(signed) { document ->
            val page = document.getPage(0)
            page.annotations.add(
                PDAnnotationText().apply {
                    contents = "Device note"
                    rectangle = PDRectangle(50f, 50f, 20f, 20f)
                }
            )
            page.cosObject.setNeedToBeUpdated(true)
        }
        val annotatedInfo = PdfSignatureVerifier.verifyLast(annotated)
        assertTrue(annotatedInfo.valid)
        assertEquals(
            listOf(PdfSignatureChangeKind.ANNOTATION),
            annotatedInfo.changesSinceSignature.map { it.kind }
        )
        assertEquals(0, annotatedInfo.changesSinceSignature.single().pageIndex)
        assertEquals(false, annotatedInfo.docMdpSatisfied)
    }

    @Test
    fun evaluatesEmbeddedCrlFromDssOnDevice() {
        val (keyPair, certificate, pdf) = createCertificate()
        val crlBuilder = X509v2CRLBuilder(
            X500Name.getInstance(certificate.subjectX500Principal.encoded),
            Date()
        ).apply {
            setNextUpdate(Date(System.currentTimeMillis() + 86_400_000L))
        }
        val crlSigner = JcaContentSignerBuilder("SHA256withRSA")
            .setProvider(provider)
            .build(keyPair.private)
        val crl = crlBuilder.build(crlSigner).encoded

        val signedOut = ByteArrayOutputStream()
        PdfSigner.sign(
            ByteArrayInputStream(pdf),
            signedOut,
            SignerCredentials(keyPair.private, listOf(certificate)),
            PdfSignatureOptions(reason = "DSS CRL device test")
        )
        val withDss = PdfLtv.addValidationInfo(
            signedOut.toByteArray(),
            LtvMaterial(
                certificates = listOf(certificate.encoded),
                crls = listOf(crl)
            )
        )

        val info = PdfSignatureVerifier.verifyLast(withDss, setOf(certificate))
        assertTrue(info.valid)
        val revocation = info.embeddedRevocation
        assertNotNull(revocation)
        assertEquals("CRL", revocation!!.source)
        assertTrue(revocation.detail, revocation.valid)
        assertEquals(PdfRevocationStatus.GOOD, revocation.status)
    }
}
