package com.bilandesgin.bilanpdf;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import com.bilandesgin.bilanpdf.engine.PdfBookmark;
import com.bilandesgin.bilanpdf.engine.PdfDocumentHandle;
import com.bilandesgin.bilanpdf.engine.PdfEngine;
import com.bilandesgin.bilanpdf.engine.PdfLink;
import com.bilandesgin.bilanpdf.engine.PdfMetadata;
import com.bilandesgin.bilanpdf.engine.PdfPageInfo;
import com.bilandesgin.bilanpdf.engine.RenderOptions;
import com.bilandesgin.bilanpdf.engine.RenderResult;
import com.bilandesgin.bilanpdf.source.DocumentSource;

import org.junit.Test;

import java.util.Collections;
import java.util.List;

/**
 * Compiles against the public Kotlin API from plain Java and exercises it.
 */
public class JavaApiTest {

    @Test
    public void kotlinApiIsUsableFromJava() throws BilanPdfException {
        PdfEngine engine = new PdfEngine() {
            @Override
            public PdfDocumentHandle open(DocumentSource source, String password) {
                return new PdfDocumentHandle() {
                    @Override
                    public int getPageCount() {
                        return 4;
                    }

                    @Override
                    public PdfPageInfo pageInfo(int pageIndex) {
                        return new PdfPageInfo(pageIndex, 595f, 842f);
                    }

                    @Override
                    public RenderResult renderPage(int pageIndex, RenderOptions options) {
                        return new RenderResult() {
                            @Override
                            public int getWidth() {
                                return options.getWidth();
                            }

                            @Override
                            public int getHeight() {
                                return options.getHeight();
                            }

                            @Override
                            public long getTimeMillis() {
                                return 0L;
                            }
                        };
                    }

                    @Override
                    public PdfMetadata metadata() {
                        return new PdfMetadata();
                    }

                    @Override
                    public List<PdfLink> links(int pageIndex) {
                        return Collections.emptyList();
                    }

                    @Override
                    public List<PdfBookmark> tableOfContents() {
                        return Collections.emptyList();
                    }

                    @Override
                    public void close() {
                    }
                };
            }
        };

        BilanPdfDocument document = BilanPDF.open(engine, new DocumentSource.Bytes(new byte[]{1, 2, 3}));

        assertEquals(4, document.getPageCount());
        assertEquals(595f, document.pageInfo(0).getWidthPoints(), 0f);

        RenderResult result = document.renderPage(0, new RenderOptions(100, 200));
        assertEquals(100, result.getWidth());
        assertEquals(200, result.getHeight());

        document.close();
        assertTrue(document.isClosed());
    }
}
