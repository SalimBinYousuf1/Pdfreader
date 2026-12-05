package com.example

import com.example.domain.model.DocType
import com.example.domain.model.NormPoint
import com.example.domain.model.NormRect
import com.example.domain.model.ShapeKind
import com.example.domain.model.StagedAnnotation
import com.example.util.Formatters
import com.example.util.PasswordValidationResult
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SaWLimUnitTests {

    @Test
    fun `file size formatter handles KB and MB boundaries`() {
        assertEquals("0 KB", Formatters.formatFileSizeRaw(0L))
        assertEquals("1 KB", Formatters.formatFileSizeRaw(512L))
        assertEquals("1 KB", Formatters.formatFileSizeRaw(1024L))
        assertEquals("1023 KB", Formatters.formatFileSizeRaw(1024L * 1024L - 1L))
        assertEquals("1.0 MB", Formatters.formatFileSizeRaw(1024L * 1024L))
        assertEquals("2.4 MB", Formatters.formatFileSizeRaw((2.4 * 1024 * 1024).toLong()))
    }

    @Test
    fun `page range parser parses valid ranges and rejects invalid ones`() {
        assertEquals(listOf(0, 1, 2, 6), Formatters.parsePageRanges("1-3, 7", 10))
        assertEquals(listOf(0, 2), Formatters.parsePageRanges("1, 3, 1", 5))
        assertNull(Formatters.parsePageRanges("", 5))
        assertNull(Formatters.parsePageRanges("3-1", 5))
        assertNull(Formatters.parsePageRanges("1-6", 5))
        assertNull(Formatters.parsePageRanges("0-2", 5))
        assertNull(Formatters.parsePageRanges("abc", 5))
    }

    @Test
    fun `rotation math wraps cleanly around 360`() {
        assertEquals(90, Formatters.normalizeRotation(0, 90))
        assertEquals(180, Formatters.normalizeRotation(90, 90))
        assertEquals(270, Formatters.normalizeRotation(180, 90))
        assertEquals(0, Formatters.normalizeRotation(270, 90))
        assertEquals(270, Formatters.normalizeRotation(0, -90))
    }

    @Test
    fun `password validation enforces length and match`() {
        assertEquals(PasswordValidationResult.TooShort, Formatters.validateNewPassword("12345", "12345"))
        assertEquals(PasswordValidationResult.Mismatch, Formatters.validateNewPassword("123456", "123457"))
        assertEquals(PasswordValidationResult.Valid, Formatters.validateNewPassword("secret123", "secret123"))
    }

    @Test
    fun `doc type detects extensions and mime types`() {
        assertEquals(DocType.Pdf, DocType.fromMimeAndName("application/pdf", "notes.pdf"))
        assertEquals(DocType.Txt, DocType.fromMimeAndName("text/plain", "notes.txt"))
        assertEquals(DocType.Docx, DocType.fromMimeAndName(null, "report.DOCX"))
        assertEquals(DocType.Xlsx, DocType.fromMimeAndName(null, "sheet.xlsx"))
        assertEquals(DocType.Pptx, DocType.fromMimeAndName(null, "slides.pptx"))
        assertEquals(DocType.Other, DocType.fromMimeAndName(null, "book.epub"))
    }

    @Test
    fun `norm rect normalizes inverted coordinates and clamps translations`() {
        val inverted = NormRect(left = 0.8f, top = 0.9f, right = 0.2f, bottom = 0.1f).normalized()
        assertEquals(0.2f, inverted.left, 0.0001f)
        assertEquals(0.1f, inverted.top, 0.0001f)
        assertEquals(0.8f, inverted.right, 0.0001f)
        assertEquals(0.9f, inverted.bottom, 0.0001f)

        val shifted = NormRect(0.2f, 0.3f, 0.5f, 0.5f).translate(0.9f, -0.8f)
        assertEquals(0.7f, shifted.left, 0.0001f)
        assertEquals(0f, shifted.top, 0.0001f)
        assertEquals(1.0f, shifted.right, 0.0001f)
        assertEquals(0.2f, shifted.bottom, 0.0001f)
    }

    @Test
    fun `staged annotations serialize and deserialize cleanly`() {
        val sample: List<StagedAnnotation> = listOf(
            StagedAnnotation.FreeText("t1", 0, 0xFF111118, "Hello PDF", NormRect(0.1f, 0.1f, 0.4f, 0.2f)),
            StagedAnnotation.InkStroke("i1", 1, 0xFFFF3B30, 0.005f, listOf(NormPoint(0.1f, 0.2f), NormPoint(0.3f, 0.4f))),
            StagedAnnotation.Shape("s1", 0, 0xFFFF8A4C, ShapeKind.ELLIPSE, NormRect(0.2f, 0.3f, 0.6f, 0.7f))
        )
        val encoded = Json.encodeToString(sample)
        val decoded = Json.decodeFromString<List<StagedAnnotation>>(encoded)
        assertEquals(sample, decoded)
    }
}
