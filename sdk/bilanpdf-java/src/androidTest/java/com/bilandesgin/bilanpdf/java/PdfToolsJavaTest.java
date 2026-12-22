package com.bilandesgin.bilanpdf.java;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.net.Uri;

import androidx.room.Room;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.bilandesgin.bilanpdf.storage.BilanPdfDatabase;
import com.bilandesgin.bilanpdf.storage.model.AnnotationType;
import com.bilandesgin.bilanpdf.storage.model.NormalizedRect;
import com.bilandesgin.bilanpdf.storage.repository.AddDocumentResult;
import com.bilandesgin.bilanpdf.annotations.PdfAnnotation;
import com.bilandesgin.bilanpdf.signatures.PdfSignatureInfo;
import com.bilandesgin.bilanpdf.signatures.PdfSignatureOptions;
import com.bilandesgin.bilanpdf.viewer.BilanPdfPageView;
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader;
import com.tom_roush.pdfbox.pdmodel.PDDocument;
import com.tom_roush.pdfbox.pdmodel.PDPage;
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream;
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle;
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font;

import org.bouncycastle.asn1.x500.X500Name;
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter;
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.bouncycastle.operator.ContentSigner;
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.math.BigInteger;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.KeyStore;
import java.security.cert.Certificate;
import java.security.cert.X509Certificate;
import java.util.Arrays;
import java.util.Date;

@RunWith(AndroidJUnit4.class)
public class PdfToolsJavaTest {

    private Context context;
    private File directory;

    @Before
    public void setUp() {
        context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        PDFBoxResourceLoader.init(context);
        directory = new File(context.getFilesDir(), "java-tools-" + System.nanoTime());
        assertTrue(directory.mkdirs());
    }

    @After
    public void tearDown() {
        delete(directory);
    }

    private static void delete(File file) {
        File[] children = file.listFiles();
        if (children != null) {
            for (File child : children) {
                delete(child);
            }
        }
        //noinspection ResultOfMethodCallIgnored
        file.delete();
    }

    private void createPdf(File file, String text) throws Exception {
        try (PDDocument document = new PDDocument()) {
            PDPage page = new PDPage(PDRectangle.A4);
            document.addPage(page);
            try (PDPageContentStream stream = new PDPageContentStream(document, page)) {
                stream.beginText();
                stream.setFont(PDType1Font.HELVETICA, 18);
                stream.newLineAtOffset(72, 700);
                stream.showText(text);
                stream.endText();
            }
            document.save(file);
        }
    }

    @Test
    public void mergesAndExtractsTextFromJava() throws Exception {
        File first = new File(directory, "first.pdf");
        File second = new File(directory, "second.pdf");
        createPdf(first, "First page");
        createPdf(second, "Second page");

        PdfToolsJava tools = new PdfToolsJava(context);
        File merged = new File(directory, "merged.pdf");
        tools.merge(
                Arrays.asList(Uri.fromFile(first), Uri.fromFile(second)),
                Uri.fromFile(merged)
        );

        try (PDDocument document = PDDocument.load(merged)) {
            assertEquals(2, document.getNumberOfPages());
        }

        String text = tools.extractText(Uri.fromFile(merged));
        assertTrue(text.contains("First page"));
        assertTrue(text.contains("Second page"));
    }

    @Test
    public void exportsTextFromJava() throws Exception {
        File source = new File(directory, "export-source.pdf");
        createPdf(source, "Java export");
        File destination = new File(directory, "export.txt");

        new DocumentExporterJava(context)
                .exportText(Uri.fromFile(source), Uri.fromFile(destination));

        assertTrue(read(destination).contains("Java export"));
    }

    @Test
    public void signsAndVerifiesFromJava() throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        KeyPair pair = generator.generateKeyPair();

        BouncyCastleProvider provider = new BouncyCastleProvider();
        X500Name subject = new X500Name("CN=Java Signer, O=BilanPDF Test");
        Date now = new Date();
        JcaX509v3CertificateBuilder builder = new JcaX509v3CertificateBuilder(
                subject,
                BigInteger.valueOf(now.getTime()),
                new Date(now.getTime() - 86_400_000L),
                new Date(now.getTime() + 365L * 86_400_000L),
                subject,
                pair.getPublic()
        );
        ContentSigner signer = new JcaContentSignerBuilder("SHA256withRSA")
                .setProvider(provider)
                .build(pair.getPrivate());
        X509Certificate certificate = new JcaX509CertificateConverter()
                .setProvider(provider)
                .getCertificate(builder.build(signer));

        char[] password = "secret".toCharArray();
        KeyStore store = KeyStore.getInstance("PKCS12");
        store.load(null, null);
        store.setKeyEntry("signer", pair.getPrivate(), password, new Certificate[]{certificate});
        ByteArrayOutputStream keystore = new ByteArrayOutputStream();
        store.store(keystore, password);

        File pdf = new File(directory, "to-sign.pdf");
        createPdf(pdf, "Sign me");
        ByteArrayOutputStream signed = new ByteArrayOutputStream();

        PdfSignerJava javaSigner = new PdfSignerJava();
        PdfSignatureInfo info = javaSigner.sign(
                new ByteArrayInputStream(readBytes(pdf)),
                signed,
                new ByteArrayInputStream(keystore.toByteArray()),
                password,
                new PdfSignatureOptions()
        );

        assertTrue(info.getValid());
        assertEquals("Java Signer", info.getSignerName());
    }

    private static byte[] readBytes(File file) throws Exception {
        try (FileInputStream input = new FileInputStream(file);
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[4096];
            int read;
            while ((read = input.read(buffer)) != -1) {
                output.write(buffer, 0, read);
            }
            return output.toByteArray();
        }
    }

    private static String read(File file) throws Exception {
        return new String(readBytes(file), "UTF-8");
    }
}
