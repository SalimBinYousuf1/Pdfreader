package com.example.pdf

import android.annotation.SuppressLint
import android.content.Context
import android.net.Uri
import android.util.Xml
import com.example.domain.error.AppError
import com.example.domain.model.ToolResult
import com.example.util.AppLogger
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.font.PDType0Font
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayInputStream
import java.io.File
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.util.zip.ZipInputStream

data class TextReadResult(
    val pages: List<List<String>>,
    val fullText: String,
    val usedFallbackEncoding: Boolean,
    val isBasicDocxView: Boolean
)

class OfficeAndTextProcessor(private val context: Context) {

    suspend fun readTextFile(uriString: String): Result<TextReadResult> = withContext(Dispatchers.IO) {
        try {
            val uri = Uri.parse(uriString)
            val bytes = context.contentResolver.openInputStream(uri)?.use { stream ->
                readBoundedBytes(stream, MAX_TEXT_BYTES)
            } ?: return@withContext Result.failure(IllegalStateException("Cannot open stream"))

            val (decoded, usedFallback) = decodeWithBomAndFallback(bytes)
            val lines = decoded.split("\r\n", "\n", "\r")
            val chunkSize = 2000
            val pages = if (lines.isEmpty()) listOf(listOf("")) else lines.chunked(chunkSize)
            Result.success(
                TextReadResult(
                    pages = pages,
                    fullText = decoded,
                    usedFallbackEncoding = usedFallback,
                    isBasicDocxView = false
                )
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            AppLogger.e("Read text file failed", t)
            Result.failure(t)
        }
    }

    suspend fun readDocxAsText(uriString: String): Result<TextReadResult> = withContext(Dispatchers.IO) {
        try {
            val uri = Uri.parse(uriString)
            val paragraphs = extractDocxParagraphs(uri)
            val fullText = paragraphs.joinToString("\n\n")
            val lines = fullText.split("\n")
            val pages = if (lines.isEmpty()) listOf(listOf("")) else lines.chunked(2000)
            Result.success(
                TextReadResult(
                    pages = pages,
                    fullText = fullText,
                    usedFallbackEncoding = false,
                    isBasicDocxView = true
                )
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            AppLogger.e("Read DOCX failed", t)
            Result.failure(t)
        }
    }

    suspend fun readPptxAsText(uriString: String): Result<TextReadResult> = withContext(Dispatchers.IO) {
        try {
            val uri = Uri.parse(uriString)
            val slides = extractPptxSlides(uri)
            val fullText = if (slides.isEmpty()) {
                "(No readable text found in this presentation)"
            } else {
                slides.joinToString("\n\n") { (num, lines) ->
                    "Slide $num\n" + lines.joinToString("\n")
                }
            }
            val lines = fullText.split("\n")
            val pages = if (lines.isEmpty()) listOf(listOf("")) else lines.chunked(2000)
            Result.success(
                TextReadResult(
                    pages = pages,
                    fullText = fullText,
                    usedFallbackEncoding = false,
                    isBasicDocxView = true
                )
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            AppLogger.e("Read PPTX failed", t)
            Result.failure(t)
        }
    }

    suspend fun saveTextToUri(uriString: String, content: String): Result<Long> = withContext(Dispatchers.IO) {
        try {
            val uri = Uri.parse(uriString)
            val bytes = content.toByteArray(Charsets.UTF_8)
            context.contentResolver.openOutputStream(uri, "wt")?.use { output ->
                output.write(bytes)
                output.flush()
            } ?: return@withContext Result.failure(IllegalStateException("Cannot open output stream"))
            Result.success(bytes.size.toLong())
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            AppLogger.e("Save text failed", t)
            Result.failure(t)
        }
    }

    suspend fun convertWordToPdf(
        sourceUri: String,
        outputName: String
    ): ToolResult = withContext(Dispatchers.IO) {
        try {
            val paragraphs = extractDocxParagraphs(Uri.parse(sourceUri))
            if (paragraphs.isEmpty()) {
                return@withContext ToolResult.Failure(AppError.Corrupted)
            }
            val exportsDir = File(context.filesDir, "exports").apply { mkdirs() }
            val outFile = File(exportsDir, ensurePdfName(outputName))
            renderParagraphsToPdf(paragraphs, outFile)
            ToolResult.Success(
                outputUris = listOf(Uri.fromFile(outFile).toString()),
                summary = "Basic conversion created ${outFile.name} (${paragraphs.size} paragraphs).",
                isBasicConversion = true
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            AppLogger.e("Word to PDF failed", t)
            ToolResult.Failure(AppError.Corrupted)
        }
    }

    suspend fun convertExcelToPdf(
        sourceUri: String,
        outputName: String
    ): ToolResult = withContext(Dispatchers.IO) {
        try {
            val rows = extractXlsxSheet1Rows(Uri.parse(sourceUri))
            if (rows.isEmpty()) {
                return@withContext ToolResult.Failure(AppError.Corrupted)
            }
            val exportsDir = File(context.filesDir, "exports").apply { mkdirs() }
            val outFile = File(exportsDir, ensurePdfName(outputName))
            renderTableToPdf(rows, outFile)
            ToolResult.Success(
                outputUris = listOf(Uri.fromFile(outFile).toString()),
                summary = "Basic conversion created ${outFile.name} (${rows.size} rows).",
                isBasicConversion = true
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            AppLogger.e("Excel to PDF failed", t)
            ToolResult.Failure(AppError.Corrupted)
        }
    }

    @SuppressLint("ResourceType")
    private fun renderParagraphsToPdf(paragraphs: List<String>, outFile: File) {
        PdfBoxInitializer.ensureInitialized(context)
        PDDocument().use { doc ->
            val pdfFont = try {
                context.resources.openRawResource(com.example.R.font.inter).use { stream ->
                    PDType0Font.load(doc, stream)
                }
            } catch (_: Throwable) {
                PDType1Font.HELVETICA
            }

            val pageSize = PDRectangle.A4
            val margin = 72f
            val maxWidth = pageSize.width - margin * 2f
            val fontSize = 11.5f
            val lineHeight = 16.5f

            var page = PDPage(pageSize)
            doc.addPage(page)
            var cs = PDPageContentStream(doc, page)
            var y = pageSize.height - margin

            fun newPage() {
                cs.close()
                page = PDPage(pageSize)
                doc.addPage(page)
                cs = PDPageContentStream(doc, page)
                y = pageSize.height - margin
            }

            for (para in paragraphs) {
                val wrapped = wrapText(para, pdfFont, fontSize, maxWidth)
                for (line in wrapped) {
                    if (y < margin + lineHeight) {
                        newPage()
                    }
                    cs.beginText()
                    cs.setFont(pdfFont, fontSize)
                    cs.newLineAtOffset(margin, y)
                    cs.showText(sanitizeForFont(line, pdfFont))
                    cs.endText()
                    y -= lineHeight
                }
                y -= 8f
            }
            cs.close()
            doc.save(outFile)
        }
    }

    @SuppressLint("ResourceType")
    private fun renderTableToPdf(rows: List<List<String>>, outFile: File) {
        PdfBoxInitializer.ensureInitialized(context)
        PDDocument().use { doc ->
            val pdfFont = try {
                context.resources.openRawResource(com.example.R.font.inter).use { stream ->
                    PDType0Font.load(doc, stream)
                }
            } catch (_: Throwable) {
                PDType1Font.HELVETICA
            }

            val pageSize = PDRectangle.A4
            val margin = 48f
            val usableWidth = pageSize.width - margin * 2f
            val maxCols = (rows.maxOfOrNull { it.size } ?: 1).coerceIn(1, 8)
            val colWidth = usableWidth / maxCols
            val fontSize = 9.5f
            val rowHeight = 20f

            var page = PDPage(pageSize)
            doc.addPage(page)
            var cs = PDPageContentStream(doc, page)
            var y = pageSize.height - margin

            for (row in rows) {
                if (y < margin + rowHeight) {
                    cs.close()
                    page = PDPage(pageSize)
                    doc.addPage(page)
                    cs = PDPageContentStream(doc, page)
                    y = pageSize.height - margin
                }
                for (colIdx in 0 until maxCols) {
                    val cellText = row.getOrNull(colIdx).orEmpty()
                    val x = margin + colIdx * colWidth
                    cs.setStrokingColor(210, 210, 220)
                    cs.addRect(x, y - rowHeight, colWidth, rowHeight)
                    cs.stroke()

                    val clipped = clipToWidth(cellText, pdfFont, fontSize, colWidth - 6f)
                    if (clipped.isNotEmpty()) {
                        cs.beginText()
                        cs.setFont(pdfFont, fontSize)
                        cs.newLineAtOffset(x + 3f, y - rowHeight + 6f)
                        cs.showText(sanitizeForFont(clipped, pdfFont))
                        cs.endText()
                    }
                }
                y -= rowHeight
            }
            cs.close()
            doc.save(outFile)
        }
    }

    private fun extractDocxParagraphs(uri: Uri): List<String> {
        var docXmlBytes: ByteArray? = null
        context.contentResolver.openInputStream(uri)?.use { stream ->
            ZipInputStream(stream).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    if (entry.name == "word/document.xml") {
                        docXmlBytes = zis.readBytes()
                        break
                    }
                    entry = zis.nextEntry
                }
            }
        }
        val bytes = docXmlBytes ?: return emptyList()
        val parser = Xml.newPullParser().apply {
            setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
            setInput(ByteArrayInputStream(bytes), "UTF-8")
        }
        val paragraphs = mutableListOf<String>()
        val current = StringBuilder()
        var inText = false
        var eventType = parser.eventType
        while (eventType != XmlPullParser.END_DOCUMENT) {
            when (eventType) {
                XmlPullParser.START_TAG -> {
                    when (parser.name) {
                        "w:p", "p" -> current.clear()
                        "w:t", "t" -> inText = true
                        "w:br", "br" -> current.append("\n")
                        "w:tab", "tab" -> current.append("    ")
                    }
                }
                XmlPullParser.TEXT -> {
                    if (inText) {
                        current.append(parser.text)
                    }
                }
                XmlPullParser.END_TAG -> {
                    when (parser.name) {
                        "w:t", "t" -> inText = false
                        "w:p", "p" -> {
                            val text = current.toString().trim()
                            if (text.isNotEmpty()) {
                                paragraphs.add(text)
                            }
                        }
                    }
                }
            }
            eventType = parser.next()
        }
        return paragraphs
    }

    private fun extractXlsxSheet1Rows(uri: Uri): List<List<String>> {
        var sharedStringsBytes: ByteArray? = null
        var sheet1Bytes: ByteArray? = null
        context.contentResolver.openInputStream(uri)?.use { stream ->
            ZipInputStream(stream).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    when (entry.name) {
                        "xl/sharedStrings.xml" -> sharedStringsBytes = zis.readBytes()
                        "xl/worksheets/sheet1.xml" -> sheet1Bytes = zis.readBytes()
                    }
                    entry = zis.nextEntry
                }
            }
        }
        val sharedStrings = sharedStringsBytes?.let { parseSharedStrings(it) } ?: emptyList()
        val sheetBytes = sheet1Bytes ?: return emptyList()
        return parseSheetRows(sheetBytes, sharedStrings)
    }

    private fun extractPptxSlides(uri: Uri): List<Pair<Int, List<String>>> {
        val slideRegex = Regex("^ppt/slides/slide(\\d+)\\.xml$")
        val rawSlides = mutableListOf<Pair<Int, ByteArray>>()
        context.contentResolver.openInputStream(uri)?.use { stream ->
            ZipInputStream(stream).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    val match = slideRegex.matchEntire(entry.name)
                    if (match != null) {
                        val slideNum = match.groupValues[1].toIntOrNull() ?: Int.MAX_VALUE
                        rawSlides.add(slideNum to zis.readBytes())
                    }
                    entry = zis.nextEntry
                }
            }
        }
        if (rawSlides.isEmpty()) return emptyList()

        return rawSlides
            .sortedBy { it.first }
            .mapNotNull { (num, bytes) ->
                val parser = Xml.newPullParser().apply {
                    setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
                    setInput(ByteArrayInputStream(bytes), "UTF-8")
                }
                val lines = mutableListOf<String>()
                val currentLine = StringBuilder()
                var inText = false
                var event = parser.eventType
                while (event != XmlPullParser.END_DOCUMENT) {
                    when (event) {
                        XmlPullParser.START_TAG -> when (parser.name) {
                            "a:p", "p" -> currentLine.clear()
                            "a:t", "t" -> inText = true
                            "a:br", "br" -> currentLine.append(" ")
                        }
                        XmlPullParser.TEXT -> {
                            if (inText) currentLine.append(parser.text)
                        }
                        XmlPullParser.END_TAG -> when (parser.name) {
                            "a:t", "t" -> inText = false
                            "a:p", "p" -> {
                                val text = currentLine.toString().trim()
                                if (text.isNotEmpty()) lines.add(text)
                            }
                        }
                    }
                    event = parser.next()
                }
                if (lines.isEmpty()) null else num to lines
            }
    }

    private fun parseSharedStrings(bytes: ByteArray): List<String> {
        val list = mutableListOf<String>()
        val parser = Xml.newPullParser().apply {
            setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
            setInput(ByteArrayInputStream(bytes), "UTF-8")
        }
        val current = StringBuilder()
        var inSi = false
        var inT = false
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> when (parser.name) {
                    "si" -> { inSi = true; current.clear() }
                    "t" -> if (inSi) inT = true
                }
                XmlPullParser.TEXT -> if (inT) current.append(parser.text)
                XmlPullParser.END_TAG -> when (parser.name) {
                    "t" -> inT = false
                    "si" -> { inSi = false; list.add(current.toString()) }
                }
            }
            event = parser.next()
        }
        return list
    }

    private fun parseSheetRows(bytes: ByteArray, sharedStrings: List<String>): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        val parser = Xml.newPullParser().apply {
            setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
            setInput(ByteArrayInputStream(bytes), "UTF-8")
        }
        var currentRow = mutableListOf<String>()
        var cellType: String? = null
        var inV = false
        var inInlineT = false
        val valueBuilder = StringBuilder()
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> when (parser.name) {
                    "row" -> currentRow = mutableListOf()
                    "c" -> {
                        cellType = parser.getAttributeValue(null, "t")
                        valueBuilder.clear()
                    }
                    "v" -> inV = true
                    "t" -> inInlineT = true
                }
                XmlPullParser.TEXT -> {
                    if (inV || inInlineT) valueBuilder.append(parser.text)
                }
                XmlPullParser.END_TAG -> when (parser.name) {
                    "v" -> inV = false
                    "t" -> inInlineT = false
                    "c" -> {
                        val raw = valueBuilder.toString()
                        val resolved = if (cellType == "s") {
                            val idx = raw.toIntOrNull()
                            if (idx != null && idx in sharedStrings.indices) sharedStrings[idx] else raw
                        } else {
                            raw
                        }
                        currentRow.add(resolved)
                    }
                    "row" -> if (currentRow.isNotEmpty()) rows.add(currentRow)
                }
            }
            event = parser.next()
        }
        return rows
    }

    private fun decodeWithBomAndFallback(bytes: ByteArray): Pair<String, Boolean> {
        // Check BOM
        if (bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()) {
            return String(bytes, 3, bytes.size - 3, Charsets.UTF_8) to false
        }
        if (bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) {
            return String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE) to false
        }
        if (bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) {
            return String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE) to false
        }
        return try {
            val decoder = Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
            decoder.decode(java.nio.ByteBuffer.wrap(bytes)).toString() to false
        } catch (_: Throwable) {
            String(bytes, Charset.forName("ISO-8859-1")) to true
        }
    }

    private fun wrapText(
        text: String,
        font: com.tom_roush.pdfbox.pdmodel.font.PDFont,
        fontSize: Float,
        maxWidth: Float
    ): List<String> {
        val words = text.split(Regex("\\s+"))
        val lines = mutableListOf<String>()
        var current = StringBuilder()
        for (word in words) {
            val candidate = if (current.isEmpty()) word else "$current $word"
            val w = safeStringWidth(font, candidate, fontSize)
            if (w <= maxWidth || current.isEmpty()) {
                current = StringBuilder(candidate)
            } else {
                lines.add(current.toString())
                current = StringBuilder(word)
            }
        }
        if (current.isNotEmpty()) lines.add(current.toString())
        return lines
    }

    private fun clipToWidth(
        text: String,
        font: com.tom_roush.pdfbox.pdmodel.font.PDFont,
        fontSize: Float,
        maxWidth: Float
    ): String {
        var result = text
        while (result.isNotEmpty() && safeStringWidth(font, result, fontSize) > maxWidth) {
            result = result.dropLast(1)
        }
        return result
    }

    private fun safeStringWidth(
        font: com.tom_roush.pdfbox.pdmodel.font.PDFont,
        text: String,
        fontSize: Float
    ): Float {
        return try {
            font.getStringWidth(sanitizeForFont(text, font)) / 1000f * fontSize
        } catch (_: Throwable) {
            text.length * fontSize * 0.55f
        }
    }

    private fun sanitizeForFont(
        text: String,
        font: com.tom_roush.pdfbox.pdmodel.font.PDFont
    ): String {
        val sb = StringBuilder(text.length)
        for (ch in text) {
            val c = if (ch == '\t' || ch == '\n' || ch == '\r') ' ' else ch
            try {
                font.encode(c.toString())
                sb.append(c)
            } catch (_: Throwable) {
                sb.append(' ')
            }
        }
        return sb.toString()
    }

    private fun ensurePdfName(name: String): String {
        val cleaned = name.trim()
            .replace(Regex("[/\\\\:*?\"<>|\\u0000-\\u001F]"), "_")
            .trim('.', ' ')
            .ifEmpty { "Converted" }
        return if (cleaned.lowercase().endsWith(".pdf")) cleaned else "$cleaned.pdf"
    }

    private fun readBoundedBytes(stream: java.io.InputStream, maxBytes: Int): ByteArray {
        val buffer = ByteArray(8192)
        val out = java.io.ByteArrayOutputStream()
        var total = 0
        while (total < maxBytes) {
            val toRead = minOf(buffer.size, maxBytes - total)
            val read = stream.read(buffer, 0, toRead)
            if (read <= 0) break
            out.write(buffer, 0, read)
            total += read
        }
        return out.toByteArray()
    }

    companion object {
        private const val MAX_TEXT_BYTES = 16 * 1024 * 1024
    }
}
