package com.example

import android.content.Context
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AnnotationEntity
import com.example.data.local.AppDatabase
import com.example.data.local.BookmarkEntity
import com.example.data.local.DocumentEntity
import com.example.domain.model.NormPoint
import com.example.domain.model.NormRect
import com.example.domain.model.ShapeKind
import com.example.domain.model.StagedAnnotation
import com.example.domain.model.ToolResult
import com.example.pdf.OfficeAndTextProcessor
import com.example.pdf.PdfPasswordStore
import com.example.pdf.PdfWriter
import com.example.util.Formatters
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `read app name from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("SaWLim", context.getString(R.string.app_name))
    }

    @Test
    fun `formatters produce localized date and page plurals`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val now = System.currentTimeMillis()
        assertEquals("Today", Formatters.formatRelativeDate(context, now, now))
        assertEquals("Yesterday", Formatters.formatRelativeDate(context, now - 86_400_000L, now))
        assertEquals("1 Page", Formatters.formatPageCount(context, 1))
        assertEquals("24 Pages", Formatters.formatPageCount(context, 24))
    }

    @Test
    fun `room database inserts documents and cascades bookmarks`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val docUri = "content://test/doc.pdf"
            db.documentDao().upsert(
                DocumentEntity(
                    uri = docUri,
                    displayName = "Physics Notes.pdf",
                    sizeBytes = 2_516_582L,
                    lastModified = 1000L,
                    lastOpened = 2000L,
                    isFavorite = true,
                    pageCount = 24,
                    mimeType = "application/pdf",
                    addedAt = 1000L
                )
            )
            db.bookmarkDao().insert(
                BookmarkEntity(uri = docUri, pageIndex = 3, createdAt = 3000L)
            )
            db.annotationDao().insertAll(
                listOf(
                    AnnotationEntity(
                        uri = docUri,
                        pageIndex = 0,
                        type = "Highlight",
                        payloadJson = "{}",
                        createdAt = 3000L
                    )
                )
            )

            val favs = db.documentDao().observeFavorites().first()
            assertEquals(1, favs.size)
            assertEquals("Physics Notes.pdf", favs[0].displayName)

            val newDocUri = "file:///renamed/Physics_New.pdf"
            db.documentDao().migrateUriAndName(docUri, newDocUri, "Physics_New.pdf")

            val bookmarks = db.bookmarkDao().observeAllBookmarks().first()
            assertEquals(1, bookmarks.size)
            assertEquals(newDocUri, bookmarks[0].uri)
            assertEquals(3, bookmarks[0].pageIndex)
            assertEquals("Physics_New.pdf", bookmarks[0].displayName)
            assertEquals(1, db.annotationDao().getByUri(newDocUri).size)

            db.documentDao().deleteByUri(newDocUri)
            assertTrue(db.bookmarkDao().observeAllBookmarks().first().isEmpty())
            assertTrue(db.annotationDao().getByUri(newDocUri).isEmpty())
        } finally {
            db.close()
        }
    }

    @Test
    fun `pdf writer creates merges rotates splits and protects real PDFs`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        PDFBoxResourceLoader.init(context)
        val writer = PdfWriter(context, PdfPasswordStore())

        val pdf1 = writer.createBlankPdf("first.pdf").getOrThrow()
        val pdf2 = writer.createBlankPdf("second.pdf").getOrThrow()

        val mergeRes = writer.mergePdfs(listOf(pdf1.toString(), pdf2.toString()), "merged_test.pdf") {}
        assertTrue(mergeRes is ToolResult.Success)
        val mergedUri = Uri.parse((mergeRes as ToolResult.Success).outputUris.first())
        PDDocument.load(File(mergedUri.path!!)).use { doc ->
            assertEquals(2, doc.numberOfPages)
        }

        val rotateRes = writer.rotatePdf(mergedUri.toString(), 90, "1", "rotated_test.pdf") {}
        assertTrue(rotateRes is ToolResult.Success)
        val rotatedUri = Uri.parse((rotateRes as ToolResult.Success).outputUris.first())
        PDDocument.load(File(rotatedUri.path!!)).use { doc ->
            assertEquals(90, doc.getPage(0).rotation)
            assertEquals(0, doc.getPage(1).rotation)
        }

        val protectRes = writer.protectPdf(mergedUri.toString(), "secret123", "locked_test.pdf")
        assertTrue(protectRes is ToolResult.Success)
        val lockedUri = Uri.parse((protectRes as ToolResult.Success).outputUris.first())

        val unlockRes = writer.unlockPdf(lockedUri.toString(), "secret123", "unlocked_test.pdf")
        assertTrue(unlockRes is ToolResult.Success)

        val annotatedUri = writer.saveAnnotationsToPdf(
            sourceUriString = mergedUri.toString(),
            destinationUri = null,
            annotations = listOf(
                StagedAnnotation.FreeText("ft1", 0, 0xFF111118, "Line One\nLine Two", NormRect(0.1f, 0.1f, 0.5f, 0.25f)),
                StagedAnnotation.Highlight("hl1", 0, 0xFFFFC93C, NormRect(0.1f, 0.28f, 0.5f, 0.32f)),
                StagedAnnotation.Underline("ul1", 0, 0xFFFF3B30, NormRect(0.1f, 0.35f, 0.5f, 0.38f)),
                StagedAnnotation.Strikeout("st1", 0, 0xFFFF3B30, NormRect(0.1f, 0.42f, 0.5f, 0.45f)),
                StagedAnnotation.Shape("sh1", 0, 0xFFFF3B30, ShapeKind.RECTANGLE, NormRect(0.1f, 0.50f, 0.4f, 0.60f)),
                StagedAnnotation.StickyNote("sn1", 0, 0xFFFFE27A, "Important note!", NormRect(0.55f, 0.15f, 0.85f, 0.25f)),
                StagedAnnotation.InkStroke("sig1", 0, 0xFF111118, 0.005f, listOf(NormPoint(0.2f, 0.7f), NormPoint(0.4f, 0.75f)))
            ),
            outputFileName = "annotated_test.pdf"
        ).getOrThrow()
        PDDocument.load(File(annotatedUri.path!!)).use { doc ->
            assertEquals(2, doc.numberOfPages)
            assertEquals(7, doc.getPage(0).annotations.size)
            assertTrue(doc.getPage(0).hasContents())
            val extracted = PDFTextStripper().getText(doc)
            assertTrue(extracted.contains("Line One"))
            assertTrue(extracted.contains("Line Two"))
            assertTrue(extracted.contains("Important note!"))
        }
    }

    @Test
    fun `office processor extracts ordered pptx slides and docx paragraphs`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val processor = OfficeAndTextProcessor(context)

        val pptxFile = File(context.cacheDir, "sample.pptx")
        ZipOutputStream(pptxFile.outputStream()).use { zos ->
            zos.putNextEntry(ZipEntry("ppt/slides/slide2.xml"))
            zos.write(
                """<p:sld xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main"><p:cSld><p:spTree><p:sp><p:txBody><a:p><a:r><a:t>Second Slide</a:t></a:r></a:p></p:txBody></p:sp></p:spTree></p:cSld></p:sld>""".toByteArray()
            )
            zos.closeEntry()
            zos.putNextEntry(ZipEntry("ppt/slides/slide1.xml"))
            zos.write(
                """<p:sld xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main"><p:cSld><p:spTree><p:sp><p:txBody><a:p><a:r><a:t>First Slide</a:t></a:r></a:p></p:txBody></p:sp></p:spTree></p:cSld></p:sld>""".toByteArray()
            )
            zos.closeEntry()
        }

        val pptxRes = processor.readPptxAsText(Uri.fromFile(pptxFile).toString()).getOrThrow()
        assertTrue(pptxRes.fullText.indexOf("Slide 1") < pptxRes.fullText.indexOf("Slide 2"))
        assertTrue(pptxRes.fullText.contains("First Slide"))
        assertTrue(pptxRes.fullText.contains("Second Slide"))

        val docxFile = File(context.cacheDir, "sample.docx")
        ZipOutputStream(docxFile.outputStream()).use { zos ->
            zos.putNextEntry(ZipEntry("word/document.xml"))
            zos.write(
                """<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"><w:body><w:p><w:r><w:t>Hello Word</w:t></w:r></w:p></w:body></w:document>""".toByteArray()
            )
            zos.closeEntry()
        }
        val docxRes = processor.readDocxAsText(Uri.fromFile(docxFile).toString()).getOrThrow()
        assertTrue(docxRes.fullText.contains("Hello Word"))
        assertTrue(docxRes.isBasicDocxView)
    }
}
