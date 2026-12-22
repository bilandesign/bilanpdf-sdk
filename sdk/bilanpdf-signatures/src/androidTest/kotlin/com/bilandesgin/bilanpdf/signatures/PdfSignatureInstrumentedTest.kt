package com.bilandesgin.bilanpdf.signatures

import androidx.test.ext.junit.runners.AndroidJUnit4
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.jce.provider.BouncyCastleProvider
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
}
