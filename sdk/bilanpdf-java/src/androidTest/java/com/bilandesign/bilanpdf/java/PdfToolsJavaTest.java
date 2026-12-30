package com.bilandesign.bilanpdf.java;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.graphics.RectF;
import android.net.Uri;

import androidx.room.Room;
import androidx.sqlite.driver.bundled.BundledSQLiteDriver;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.bilandesign.bilanpdf.storage.BilanPdfDatabase;
import com.bilandesign.bilanpdf.storage.model.AnnotationType;
import com.bilandesign.bilanpdf.storage.model.NormalizedRect;
import com.bilandesign.bilanpdf.storage.repository.AddDocumentResult;
import com.bilandesign.bilanpdf.annotations.PdfAnnotation;
import com.bilandesign.bilanpdf.signatures.PdfSignatureInfo;
import com.bilandesign.bilanpdf.signatures.PdfSignatureOptions;
import com.bilandesign.bilanpdf.tools.PdfCropMargins;
import com.bilandesign.bilanpdf.tools.PdfFormField;
import com.bilandesign.bilanpdf.tools.PdfRadioGroupWidget;
import com.bilandesign.bilanpdf.viewer.BilanPdfPageView;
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

    @Test
    public void libraryAndReadingFacadesRoundTrip() throws Exception {
        BilanPdfDatabase database = Room.inMemoryDatabaseBuilder(context, BilanPdfDatabase.class)
                .setDriver(new BundledSQLiteDriver())
                .build();
        try {
            File pdf = new File(directory, "library.pdf");
            createPdf(pdf, "Library page");

            LibraryJava library = new LibraryJava(context, database);
            AddDocumentResult added = library.addDocument(Uri.fromFile(pdf));
            assertNotNull(added);
            assertEquals(1, library.documentCount());
            assertEquals(1, library.listDocuments().size());

            library.setFavorite(added.getDocumentId(), true);
            assertEquals(1, library.listFavorites().size());
            library.addTag(added.getDocumentId(), "java");
            assertEquals(1, library.tags(added.getDocumentId()).size());

            ReadingJava reading = new ReadingJava(database);
            long bookmarkId = reading.addBookmark(added.getDocumentId(), 0, "start");
            assertEquals(1, reading.bookmarks(added.getDocumentId()).size());
            reading.saveProgress(added.getDocumentId(), 1, 0, 1f, "vertical");
            assertNotNull(reading.progress(added.getDocumentId()));
            reading.removeBookmark(bookmarkId);
            assertEquals(0, reading.bookmarks(added.getDocumentId()).size());
        } finally {
            database.close();
        }
    }

    @Test
    public void annotationsFacadeRoundTrips() throws Exception {
        File source = new File(directory, "annotations-source.pdf");
        createPdf(source, "Annotate me");
        File destination = new File(directory, "annotations-out.pdf");

        AnnotationsJava annotations = new AnnotationsJava(context);
        PdfAnnotation annotation = new PdfAnnotation(
                "annotation-1",
                0,
                AnnotationType.HIGHLIGHT,
                0xFFFFEB3B,
                Arrays.asList(new NormalizedRect(0.1f, 0.1f, 0.5f, 0.2f)),
                "note"
        );
        annotations.export(
                Uri.fromFile(source),
                Arrays.asList(annotation),
                Uri.fromFile(destination)
        );

        java.util.List<PdfAnnotation> imported = annotations.importAnnotations(Uri.fromFile(destination));
        assertEquals(1, imported.size());
        assertEquals("annotation-1", imported.get(0).getId());
    }

    @Test
    public void newToolFacadesRoundTrip() throws Exception {
        File first = new File(directory, "insert-first.pdf");
        File second = new File(directory, "insert-second.pdf");
        createPdf(first, "First page");
        createPdf(second, "Second page");
        PdfToolsJava tools = new PdfToolsJava(context);

        File inserted = new File(directory, "inserted.pdf");
        tools.insertPages(Uri.fromFile(first), Uri.fromFile(second), 1, Uri.fromFile(inserted));
        try (PDDocument document = PDDocument.load(inserted)) {
            assertEquals(2, document.getNumberOfPages());
        }

        File cropped = new File(directory, "cropped.pdf");
        tools.cropPages(
                Uri.fromFile(first),
                Arrays.asList(0),
                new PdfCropMargins(0.1f, 0.1f, 0.1f, 0.1f),
                Uri.fromFile(cropped)
        );
        try (PDDocument document = PDDocument.load(cropped)) {
            assertTrue(document.getPage(0).getCropBox().getWidth() < PDRectangle.A4.getWidth());
        }

        File metadata = new File(directory, "metadata.pdf");
        tools.setMetadata(
                Uri.fromFile(first),
                Uri.fromFile(metadata),
                "Java title",
                "Java author",
                null,
                null,
                null,
                null
        );
        try (PDDocument document = PDDocument.load(metadata)) {
            assertEquals("Java title", document.getDocumentInformation().getTitle());
            assertEquals("Java author", document.getDocumentInformation().getAuthor());
        }

        File radio = new File(directory, "radio.pdf");
        tools.addRadioGroup(
                Uri.fromFile(first),
                new PdfRadioGroupWidget(
                        0, "choice", 50f, 50f, 12f, 12f, Arrays.asList("A", "B"), null, 6f
                ),
                Uri.fromFile(radio)
        );
        java.util.List<PdfFormField> fields = tools.formFields(Uri.fromFile(radio));
        assertEquals(1, fields.size());
        assertEquals("choice", fields.get(0).getName());

        File redacted = new File(directory, "redacted.pdf");
        java.util.Map<Integer, java.util.List<RectF>> regions = new java.util.HashMap<>();
        regions.put(0, Arrays.asList(new RectF(0.1f, 0.1f, 0.6f, 0.6f)));
        tools.redact(Uri.fromFile(first), regions, Uri.fromFile(redacted));
        assertTrue(redacted.length() > 0);
        assertTrue(tools.extractText(Uri.fromFile(redacted)).trim().isEmpty());
    }

    @Test
    public void viewerListenerAdaptersAcceptJavaLambdas() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            BilanPdfPageView view = new BilanPdfPageView(context);
            JavaPdfViewListeners.onPageRendered(view, page -> { });
            assertNotNull(view.getOnPageRendered());
            JavaPdfViewListeners.onError(view, error -> { });
            assertNotNull(view.getOnError());
            JavaPdfViewListeners.onLinkTapped(view, (page, link) -> { });
            assertNotNull(view.getOnLinkTapped());
            JavaPdfViewListeners.onTextSelected(view, (page, runs) -> { });
            assertNotNull(view.getOnTextSelected());
            JavaPdfViewListeners.onHighlightAdded(view, (page, mark) -> { });
            assertNotNull(view.getOnHighlightAdded());
            JavaPdfViewListeners.onPageRendered(view, null);
            assertNull(view.getOnPageRendered());
            JavaPdfViewListeners.onError(view, null);
            assertNull(view.getOnError());
            view.release();
        });
    }

    @Test
    public void transactionalEditCommitsAndRollsBackFromJava() throws Exception {
        File source = new File(directory, "tx-source.pdf");
        createPdf(source, "Java transactional page");
        PdfToolsJava tools = new PdfToolsJava(context);

        File destination = new File(directory, "tx-output.pdf");
        tools.edit(
                Uri.fromFile(source),
                Uri.fromFile(destination),
                null,
                session -> {
                    session.rotatePages(Arrays.asList(0), 90);
                    session.setMetadata("Java tx", null, null, null, null, null);
                }
        );
        try (PDDocument document = PDDocument.load(destination)) {
            assertEquals(1, document.getNumberOfPages());
            assertEquals(90, document.getPage(0).getRotation());
            assertEquals("Java tx", document.getDocumentInformation().getTitle());
        }

        File failed = new File(directory, "tx-failed.pdf");
        java.nio.file.Files.write(failed.toPath(), "sentinel".getBytes("UTF-8"));
        try {
            tools.edit(
                    Uri.fromFile(source),
                    Uri.fromFile(failed),
                    null,
                    session -> {
                        session.rotatePages(Arrays.asList(0), 90);
                        session.removePages(Arrays.asList(99));
                    }
            );
            throw new AssertionError("expected PageIndexOutOfBoundsException");
        } catch (Exception expected) {
            assertTrue(
                    "expected PageIndexOutOfBoundsException, got " + expected,
                    expected instanceof com.bilandesign.bilanpdf.PageIndexOutOfBoundsException
            );
        }
        assertEquals("sentinel", read(failed));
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
