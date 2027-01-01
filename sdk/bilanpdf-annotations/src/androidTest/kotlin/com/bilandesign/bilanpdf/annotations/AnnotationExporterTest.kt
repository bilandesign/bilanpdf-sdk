package com.bilandesign.bilanpdf.annotations

import android.content.Context
import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.bilandesign.bilanpdf.BilanPdfException
import com.bilandesign.bilanpdf.PageIndexOutOfBoundsException
import com.bilandesign.bilanpdf.storage.model.AnnotationType
import com.bilandesign.bilanpdf.storage.model.NormalizedRect
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationText
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationTextMarkup
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class AnnotationExporterTest {

    private lateinit var context: Context
    private lateinit var exporter: AnnotationExporter
    private lateinit var source: File
    private lateinit var outputDir: File

    @Before
    fun setUp() {
        context = InstrumentationRegistry.getInstrumentation().targetContext
        exporter = AnnotationExporter(context)
        source = File(context.filesDir, "annotations-sample.pdf").apply {
            writeBytes(
                InstrumentationRegistry.getInstrumentation().context.assets
                    .open("sample.pdf")
                    .use { it.readBytes() }
            )
        }
        outputDir = File(context.filesDir, "annotations-test-${System.nanoTime()}").apply { mkdirs() }
    }

    @After
    fun tearDown() {
        source.delete()
        outputDir.deleteRecursively()
    }

    private fun destination(name: String): Uri = Uri.fromFile(File(outputDir, name))

    private fun highlight(
        id: String = "annotation-1",
        rect: NormalizedRect = NormalizedRect(0.1f, 0.2f, 0.5f, 0.3f)
    ) = PdfAnnotation(
        id = id,
        pageIndex = 0,
        type = AnnotationType.HIGHLIGHT,
        color = 0xFFFF00,
        rects = listOf(rect),
        contents = "important"
    )

    @Test
    fun exportsHighlightWithNameContentsAndQuadPoints() = runBlocking {
        val target = destination("highlight.pdf")

        exporter.export(Uri.fromFile(source), listOf(highlight()), target)

        PDDocument.load(File(target.path!!)).use { document ->
            val annotations = document.pages[0].annotations

            assertEquals(1, annotations.size)
            val annotation = annotations[0]
            assertTrue(annotation is PDAnnotationTextMarkup)
            assertEquals("annotation-1", annotation.annotationName)
            assertEquals("important", annotation.contents)
            assertNotNull(annotation.rectangle)
            assertTrue(annotation.rectangle.width > 0f)
            assertTrue(annotation.rectangle.height > 0f)

            val markup = annotation as PDAnnotationTextMarkup
            assertEquals(PDAnnotationTextMarkup.SUB_TYPE_HIGHLIGHT, markup.subtype)
            assertEquals(8, markup.quadPoints.size)
            assertNotNull(
                "expected a generated appearance stream",
                markup.cosObject.getDictionaryObject(COSName.AP)
            )
        }
    }

    @Test
    fun exportsTextNote() = runBlocking {
        val target = destination("note.pdf")
        val note = PdfAnnotation(
            id = "note-1",
            pageIndex = 1,
            type = AnnotationType.NOTE,
            color = 0xFFAA00,
            rects = listOf(NormalizedRect(0.2f, 0.2f, 0.25f, 0.25f)),
            contents = "a note"
        )

        exporter.export(Uri.fromFile(source), listOf(note), target)

        PDDocument.load(File(target.path!!)).use { document ->
            val annotations = document.pages[1].annotations
            assertEquals(1, annotations.size)
            assertTrue(annotations[0] is PDAnnotationText)
            assertEquals("note-1", annotations[0].annotationName)
        }
    }

    @Test
    fun roundTripsExportedAnnotations() = runBlocking {
        val target = destination("roundtrip.pdf")
        val original = listOf(
            PdfAnnotation(
                id = "rt-1",
                pageIndex = 0,
                type = AnnotationType.HIGHLIGHT,
                color = 0xFFFF0000.toInt(),
                rects = listOf(
                    NormalizedRect(0.1f, 0.2f, 0.5f, 0.3f),
                    NormalizedRect(0.1f, 0.35f, 0.45f, 0.45f)
                ),
                contents = "first"
            ),
            PdfAnnotation(
                id = "rt-2",
                pageIndex = 1,
                type = AnnotationType.NOTE,
                color = 0xFF00AA00.toInt(),
                rects = listOf(NormalizedRect(0.2f, 0.3f, 0.3f, 0.4f)),
                contents = "second"
            )
        )

        exporter.export(Uri.fromFile(source), original, target)

        val imported = AnnotationImporter(context).import(target)
        assertEquals(2, imported.size)

        val first = imported.first { it.id == "rt-1" }
        assertEquals(AnnotationType.HIGHLIGHT, first.type)
        assertEquals(0, first.pageIndex)
        assertEquals("first", first.contents)
        assertEquals(2, first.rects.size)
        assertColorEquals(0xFFFF0000.toInt(), first.color)
        for (index in original[0].rects.indices) {
            assertRectEquals(original[0].rects[index], first.rects[index])
        }

        val second = imported.first { it.id == "rt-2" }
        assertEquals(AnnotationType.NOTE, second.type)
        assertEquals(1, second.pageIndex)
        assertRectEquals(original[1].rects.single(), second.rects.single())
    }

    private fun assertRectEquals(expected: NormalizedRect, actual: NormalizedRect) {
        assertEquals(expected.left, actual.left, 1e-3f)
        assertEquals(expected.top, actual.top, 1e-3f)
        assertEquals(expected.right, actual.right, 1e-3f)
        assertEquals(expected.bottom, actual.bottom, 1e-3f)
    }

    private fun assertColorEquals(expected: Int, actual: Int) {
        for (shift in intArrayOf(24, 16, 8, 0)) {
            val expectedChannel = (expected shr shift) and 0xFF
            val actualChannel = (actual shr shift) and 0xFF
            assertTrue(
                "channel $shift differs: $expectedChannel vs $actualChannel",
                kotlin.math.abs(expectedChannel - actualChannel) <= 1
            )
        }
    }

    @Test
    fun rejectsInvalidPageIndex() {
        val target = destination("invalid.pdf")
        val annotation = highlight().copy(pageIndex = 99)

        assertThrows(PageIndexOutOfBoundsException::class.java) {
            runBlocking { exporter.export(Uri.fromFile(source), listOf(annotation), target) }
        }
    }

    @Test
    fun exportsAndImportsSquigglyMarkup() {
        val target = destination("squiggly.pdf")
        val annotation = highlight().copy(
            id = "squiggly-1",
            type = AnnotationType.SQUIGGLY,
            contents = "squiggle"
        )

        runBlocking { exporter.export(Uri.fromFile(source), listOf(annotation), target) }

        runBlocking { AnnotationImporter(context).import(target) }.let { imported ->
            assertEquals(1, imported.size)
            assertEquals(AnnotationType.SQUIGGLY, imported.single().type)
            assertEquals("squiggle", imported.single().contents)
        }
    }

    @Test
    fun roundTripsAllSupportedMarkupTypes() = runBlocking {
        val importer = AnnotationImporter(context)
        val types = listOf(
            AnnotationType.HIGHLIGHT,
            AnnotationType.UNDERLINE,
            AnnotationType.STRIKEOUT,
            AnnotationType.SQUIGGLY
        )
        for (type in types) {
            val target = destination("roundtrip-${type.name.lowercase()}.pdf")
            val rect = NormalizedRect(0.11f, 0.22f, 0.44f, 0.33f)
            val original = PdfAnnotation(
                id = "markup-${type.name}",
                pageIndex = 0,
                type = type,
                color = 0xFF2277AA.toInt(),
                rects = listOf(rect),
                contents = "content ${type.name}"
            )

            exporter.export(Uri.fromFile(source), listOf(original), target)

            PDDocument.load(File(target.path!!)).use { document ->
                val annotation = document.pages[0].annotations.single()
                assertTrue("expected text markup for $type", annotation is PDAnnotationTextMarkup)
                val expectedSubtype = when (type) {
                    AnnotationType.HIGHLIGHT -> PDAnnotationTextMarkup.SUB_TYPE_HIGHLIGHT
                    AnnotationType.UNDERLINE -> PDAnnotationTextMarkup.SUB_TYPE_UNDERLINE
                    AnnotationType.STRIKEOUT -> PDAnnotationTextMarkup.SUB_TYPE_STRIKEOUT
                    AnnotationType.SQUIGGLY -> PDAnnotationTextMarkup.SUB_TYPE_SQUIGGLY
                    else -> error("unexpected markup type $type")
                }
                assertEquals(expectedSubtype, (annotation as PDAnnotationTextMarkup).subtype)
            }

            val imported = importer.import(target)
            assertEquals("type $type", 1, imported.size)
            val restored = imported.single()
            assertEquals(type, restored.type)
            assertEquals("markup-${type.name}", restored.id)
            assertEquals("content ${type.name}", restored.contents)
            assertRectEquals(rect, restored.rects.single())
            assertColorEquals(original.color, restored.color)
        }
    }

    @Test
    fun rejectsInkForNow() {
        val target = destination("ink.pdf")
        val annotation = PdfAnnotation(
            id = "ink-1",
            pageIndex = 0,
            type = AnnotationType.INK,
            color = 0x000000,
            rects = listOf(NormalizedRect(0.1f, 0.1f, 0.2f, 0.2f))
        )

        assertThrows(BilanPdfException::class.java) {
            runBlocking { exporter.export(Uri.fromFile(source), listOf(annotation), target) }
        }
    }
}
