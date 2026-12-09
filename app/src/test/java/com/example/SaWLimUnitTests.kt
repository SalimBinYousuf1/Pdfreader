package com.example

import com.example.domain.model.DocType
import com.example.domain.model.DocumentOverlayConfig
import com.example.domain.model.EditorPageSlot
import com.example.domain.model.NormPoint
import com.example.domain.model.NormRect
import com.example.domain.model.PageBackgroundTemplate
import com.example.domain.model.PdfPageSource
import com.example.domain.model.PdfTemplate
import com.example.domain.model.SavedSignature
import com.example.domain.model.ShapeKind
import com.example.domain.model.StagedAnnotation
import com.example.domain.model.StampPreset
import com.example.domain.model.TextAlignMode
import com.example.ui.components.swapPageSlotsAndAnnotations
import com.example.ui.theme.AppThemeMode
import com.example.util.Formatters
import com.example.util.LegalTemplates
import com.example.util.MarkdownBlock
import com.example.util.MarkdownEngine
import com.example.util.MarkdownRun
import com.example.util.PasswordValidationResult
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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

        val grown = NormRect(0.2f, 0.2f, 0.4f, 0.4f).resizeBottomRight(0.9f, 0.1f)
        assertEquals(0.2f, grown.left, 0.0001f)
        assertEquals(0.2f, grown.top, 0.0001f)
        assertEquals(1.0f, grown.right, 0.0001f)
        assertEquals(0.5f, grown.bottom, 0.0001f)

        val shrunk = NormRect(0.2f, 0.2f, 0.4f, 0.4f).resizeBottomRight(-0.5f, -0.5f, minW = 0.05f, minH = 0.025f)
        assertEquals(0.25f, shrunk.right, 0.0001f)
        assertEquals(0.225f, shrunk.bottom, 0.0001f)
    }

    @Test
    fun `staged annotations serialize and deserialize cleanly`() {
        val sample: List<StagedAnnotation> = listOf(
            StagedAnnotation.FreeText("t1", 0, 0xFF111118, "Hello PDF", NormRect(0.1f, 0.1f, 0.4f, 0.2f), fontSizePt = 18f),
            StagedAnnotation.InkStroke("i1", 1, 0xFFFF3B30, 0.005f, listOf(NormPoint(0.1f, 0.2f), NormPoint(0.3f, 0.4f))),
            StagedAnnotation.Shape("s1", 0, 0xFFFF8A4C, ShapeKind.ELLIPSE, NormRect(0.2f, 0.3f, 0.6f, 0.7f))
        )
        val encoded = Json.encodeToString(sample)
        val decoded = Json.decodeFromString<List<StagedAnnotation>>(encoded)
        assertEquals(sample, decoded)
    }

    @Test
    fun `swapping page slots remaps annotations onto target indices`() {
        val pages = listOf(
            EditorPageSlot("p0", PdfPageSource.Original(0)),
            EditorPageSlot("p1", PdfPageSource.Original(1)),
            EditorPageSlot("p2", PdfPageSource.Blank(595f, 842f))
        )
        val annotations = listOf(
            StagedAnnotation.FreeText("a0", 0, 0xFF111118, "On 0", NormRect(0.1f, 0.1f, 0.3f, 0.2f)),
            StagedAnnotation.Highlight("a1", 1, 0xFFFFC93C, NormRect(0.2f, 0.2f, 0.4f, 0.3f)),
            StagedAnnotation.StickyNote("a2", 2, 0xFFFFE27A, "On 2", NormRect(0.3f, 0.3f, 0.5f, 0.4f))
        )

        val (swappedPages, swappedAnns) = swapPageSlotsAndAnnotations(pages, annotations, 0, 1)
        assertEquals(listOf("p1", "p0", "p2"), swappedPages.map { it.id })
        assertEquals(1, swappedAnns.first { it.id == "a0" }.pageIndex)
        assertEquals(0, swappedAnns.first { it.id == "a1" }.pageIndex)
        assertEquals(2, swappedAnns.first { it.id == "a2" }.pageIndex)

        val (unchangedPages, unchangedAnns) = swapPageSlotsAndAnnotations(swappedPages, swappedAnns, 0, 5)
        assertEquals(swappedPages, unchangedPages)
        assertEquals(swappedAnns, unchangedAnns)
    }

    @Test
    fun `pro editor redactions stamps rich text and saved signatures roundtrip`() {
        val proAnnotations: List<StagedAnnotation> = listOf(
            StagedAnnotation.FreeText(
                id = "ft_pro",
                pageIndex = 0,
                colorArgb = 0xFFE8193CL,
                text = "Signed Agreement",
                rect = NormRect(0.1f, 0.2f, 0.5f, 0.3f),
                fontSizePt = 16f,
                isBold = true,
                isItalic = true,
                isUnderline = true,
                align = TextAlignMode.CENTER,
                bgColorArgb = 0xFFFFFFFFL
            ),
            StagedAnnotation.Redaction(
                id = "red_1",
                pageIndex = 0,
                colorArgb = 0xFF111118L,
                rect = NormRect(0.2f, 0.4f, 0.5f, 0.45f)
            ),
            StagedAnnotation.Stamp(
                id = "st_1",
                pageIndex = 0,
                colorArgb = 0xFF16A34AL,
                preset = StampPreset.APPROVED,
                label = "APPROVED",
                rect = NormRect(0.55f, 0.7f, 0.85f, 0.78f)
            ),
            StagedAnnotation.Shape(
                id = "arr_1",
                pageIndex = 0,
                colorArgb = 0xFF3A8DFFL,
                kind = ShapeKind.ARROW,
                rect = NormRect(0.15f, 0.5f, 0.35f, 0.6f),
                strokeWidthNorm = 0.005f,
                fillColorArgb = 0L,
                fillOpacity = 0f
            )
        )
        val decodedAnns = Json.decodeFromString<List<StagedAnnotation>>(Json.encodeToString(proAnnotations))
        assertEquals(proAnnotations, decodedAnns)

        val sig = SavedSignature(
            id = "sig_1",
            label = "Main Signature",
            colorArgb = 0xFF111118L,
            strokes = listOf(listOf(NormPoint(0.1f, 0.5f), NormPoint(0.8f, 0.4f))),
            createdAt = 123456L
        )
        val decodedSig = Json.decodeFromString<SavedSignature>(Json.encodeToString(sig))
        assertEquals(sig, decodedSig)

        val blankSlot = EditorPageSlot("b1", PdfPageSource.Blank(595f, 842f, PageBackgroundTemplate.LINED))
        assertEquals(PageBackgroundTemplate.LINED, (blankSlot.source as PdfPageSource.Blank).template)
    }

    @Test
    fun `app theme mode cycles forward backward and parses keys`() {
        assertEquals(AppThemeMode.DARK, AppThemeMode.LIGHT.next())
        assertEquals(AppThemeMode.SOFT_NEUMORPHIC, AppThemeMode.DARK.next())
        assertEquals(AppThemeMode.LIGHT, AppThemeMode.SOFT_NEUMORPHIC.next())

        assertEquals(AppThemeMode.SOFT_NEUMORPHIC, AppThemeMode.LIGHT.previous())
        assertEquals(AppThemeMode.DARK, AppThemeMode.SOFT_NEUMORPHIC.previous())
        assertEquals(AppThemeMode.LIGHT, AppThemeMode.DARK.previous())

        assertEquals(AppThemeMode.LIGHT, AppThemeMode.fromKey("light"))
        assertEquals(AppThemeMode.DARK, AppThemeMode.fromKey("dark"))
        assertEquals(AppThemeMode.SOFT_NEUMORPHIC, AppThemeMode.fromKey("soft_neumorphic"))
        assertEquals(AppThemeMode.LIGHT, AppThemeMode.fromKey("unknown"))
        assertEquals(AppThemeMode.LIGHT, AppThemeMode.fromKey(null))
    }

    @Test
    fun `document overlay config and opacity annotations serialize cleanly`() {
        val overlay = DocumentOverlayConfig(
            watermarkText = "CONFIDENTIAL",
            watermarkOpacity = 0.22f,
            showPageNumbers = true,
            headerPrefix = "BATES-00"
        )
        val decodedOverlay = Json.decodeFromString<DocumentOverlayConfig>(Json.encodeToString(overlay))
        assertEquals(overlay, decodedOverlay)

        val rect = NormRect(0.2f, 0.3f, 0.8f, 0.5f)
        assertEquals(0.6f, rect.width, 0.0001f)
        assertEquals(0.2f, rect.height, 0.0001f)
        assertEquals(0.5f, rect.centerX, 0.0001f)
        assertEquals(0.4f, rect.centerY, 0.0001f)

        val translucent: List<StagedAnnotation> = listOf(
            StagedAnnotation.Highlight("h1", 0, 0xFFFFC93CL, rect, opacity = 0.55f),
            StagedAnnotation.FreeText("f1", 0, 0xFF111118L, "Draft", rect, opacity = 0.72f),
            StagedAnnotation.EmbeddedImage("img1", 0, 0L, "content://img", rect, opacity = 0.65f),
            StagedAnnotation.Stamp("st1", 0, 0xFF16A34AL, StampPreset.REVIEWED, "REVIEWED", rect, opacity = 0.8f)
        )
        val decoded = Json.decodeFromString<List<StagedAnnotation>>(Json.encodeToString(translucent))
        assertEquals(translucent, decoded)
    }

    @Test
    fun `markdown engine parses block structures and inline formatting accurately`() {
        val md = """
            # Title One
            ## Section Two
            ### Subsection Three
            - Bullet **bold** and *italic*
            1. Numbered __underlined__ and ~~struck~~
            > Quoted ***both*** and `__~~nested~~__`
            ---

            Plain text with `code_id` and escaped \*literal\* and snake_case_var
        """.trimIndent()

        assertTrue(MarkdownEngine.hasMarkdownSyntax(md))
        assertFalse(MarkdownEngine.hasMarkdownSyntax("Plain ordinary legal sentence"))

        val blocks = MarkdownEngine.parseBlocks(md)
        assertEquals(9, blocks.size)

        val h1 = blocks[0] as MarkdownBlock.Heading
        assertEquals(1, h1.level)
        assertEquals("Title One", h1.runs.joinToString("") { it.text })

        val h2 = blocks[1] as MarkdownBlock.Heading
        assertEquals(2, h2.level)
        val h3 = blocks[2] as MarkdownBlock.Heading
        assertEquals(3, h3.level)

        val bullet = blocks[3] as MarkdownBlock.BulletItem
        assertTrue(bullet.runs.any { it.text == "bold" && it.bold && !it.italic })
        assertTrue(bullet.runs.any { it.text == "italic" && it.italic && !it.bold })

        val numbered = blocks[4] as MarkdownBlock.NumberedItem
        assertEquals("1.", numbered.number)
        assertTrue(numbered.runs.any { it.text == "underlined" && it.underline && !it.strikethrough })
        assertTrue(numbered.runs.any { it.text == "struck" && it.strikethrough && !it.underline })

        val quote = blocks[5] as MarkdownBlock.BlockQuote
        assertTrue(quote.runs.any { it.text == "both" && it.bold && it.italic })
        assertTrue(quote.runs.any { it.text == "__~~nested~~__" && it.code })

        assertTrue(blocks[6] is MarkdownBlock.Divider)
        assertTrue(blocks[7] is MarkdownBlock.SpacerLine)

        val plain = blocks[8] as MarkdownBlock.Paragraph
        assertTrue(plain.runs.any { it.text == "code_id" && it.code })
        val fullPlain = plain.runs.joinToString("") { it.text }
        assertTrue(fullPlain.contains("*literal*"))
        assertTrue(fullPlain.contains("snake_case_var"))
    }

    @Test
    fun `markdown engine handles nested underline plus strikethrough and unclosed delimiters safely`() {
        val nestedRuns = MarkdownEngine.parseInline("Clause __~~revoked~~__ active *unclosed **also unclosed")
        assertEquals(
            MarkdownRun("revoked", bold = false, italic = false, underline = true, strikethrough = true, code = false),
            nestedRuns.first { it.text == "revoked" }
        )
        assertEquals(
            "Clause revoked active *unclosed **also unclosed",
            nestedRuns.joinToString("") { it.text }
        )
    }

    @Test
    fun `legal stamps underline strikethrough freetext and legal templates work cleanly`() {
        val rect = NormRect(0.1f, 0.2f, 0.8f, 0.35f)
        val legalAnnotations: List<StagedAnnotation> = listOf(
            StagedAnnotation.FreeText(
                id = "legal_txt",
                pageIndex = 0,
                colorArgb = 0xFF111118L,
                text = "**ORDER:** __Granted__ and ~~Denied~~",
                rect = rect,
                isBold = false,
                isItalic = false,
                isUnderline = true,
                isStrikethrough = true
            ),
            StagedAnnotation.Stamp("s_filed", 0, StampPreset.FILED.defaultColorArgb, StampPreset.FILED, "FILED", rect),
            StagedAnnotation.Stamp("s_cert", 0, StampPreset.CERTIFIED.defaultColorArgb, StampPreset.CERTIFIED, "CERTIFIED", rect),
            StagedAnnotation.Stamp("s_notary", 0, StampPreset.NOTARIZED.defaultColorArgb, StampPreset.NOTARIZED, "NOTARIZED", rect),
            StagedAnnotation.Stamp("s_exhibit", 0, StampPreset.EXHIBIT.defaultColorArgb, StampPreset.EXHIBIT, "EXHIBIT", rect),
            StagedAnnotation.Stamp("s_orig", 0, StampPreset.ORIGINAL.defaultColorArgb, StampPreset.ORIGINAL, "ORIGINAL", rect)
        )
        val roundtripped = Json.decodeFromString<List<StagedAnnotation>>(Json.encodeToString(legalAnnotations))
        assertEquals(legalAnnotations, roundtripped)

        assertTrue(PdfTemplate.entries.contains(PdfTemplate.LEGAL_PLEADING))
        assertTrue(LegalTemplates.draftPresets.size >= 6)
        assertTrue(LegalTemplates.clauseSnippets.size >= 6)
        assertTrue(LegalTemplates.draftPresets.any { it.template == PdfTemplate.LEGAL_PLEADING })
        assertTrue(LegalTemplates.clauseSnippets.all { it.markdown.isNotBlank() })
    }
}
