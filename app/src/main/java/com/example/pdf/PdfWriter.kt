package com.example.pdf

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.documentfile.provider.DocumentFile
import com.example.R
import com.example.domain.error.AppError
import com.example.domain.model.CompressionLevel
import com.example.domain.model.DocumentOverlayConfig
import com.example.domain.model.EditorPageSlot
import com.example.domain.model.ImageExportFormat
import com.example.domain.model.NormRect
import com.example.domain.model.PageBackgroundTemplate
import com.example.domain.model.PdfMakerConfig
import com.example.domain.model.PdfOrientation
import com.example.domain.model.PdfPageSource
import com.example.domain.model.PdfSearchMatch
import com.example.domain.model.PdfTemplate
import com.example.domain.model.ShapeKind
import com.example.domain.model.StagedAnnotation
import com.example.domain.model.TextAlignMode
import com.example.domain.model.ToolResult
import com.example.util.AppLogger
import com.example.util.BitmapDecodeUtils
import com.example.util.Formatters
import com.example.util.MarkdownBlock
import com.example.util.MarkdownEngine
import com.example.util.MarkdownRun
import com.example.util.PdfNotificationHelper
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.multipdf.PDFMergerUtility
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import com.tom_roush.pdfbox.pdmodel.font.PDFont
import com.tom_roush.pdfbox.pdmodel.font.PDType0Font
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.graphics.color.PDColor
import com.tom_roush.pdfbox.pdmodel.graphics.color.PDDeviceRGB
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.pdmodel.graphics.image.LosslessFactory
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject
import com.tom_roush.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState
import com.tom_roush.pdfbox.pdmodel.graphics.state.RenderingMode
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationLine
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationMarkup
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationSquareCircle
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationText
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationTextMarkup
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.text.TextPosition
import com.tom_roush.pdfbox.util.Matrix
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.coroutines.coroutineContext
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

data class PdfTextSpan(
    val text: String,
    val rect: NormRect,
    val fontSizePt: Float = 12f
)

class PdfWriter(
    private val context: Context,
    private val passwordStore: PdfPasswordStore
) {

    private fun exportsDir(): File = File(context.filesDir, "exports").apply { mkdirs() }

    private fun loadPdf(uriString: String, explicitPassword: String? = null): PDDocument {
        PdfBoxInitializer.ensureInitialized(context)
        val uri = Uri.parse(uriString)
        val pass = explicitPassword ?: passwordStore.get(uriString)
        val stream = context.contentResolver.openInputStream(uri)
            ?: throw IOException("Unable to open stream")
        return stream.use {
            val mem = MemoryUsageSetting.setupTempFileOnly()
            if (pass != null) PDDocument.load(it, pass, mem) else PDDocument.load(it, mem)
        }
    }

    private fun validateAndSaveToFile(doc: PDDocument, targetFile: File) {
        val tempFile = File.createTempFile("sawlim_tmp_", ".pdf", context.cacheDir)
        try {
            doc.save(tempFile)
            // Validate by re-opening with PDFBox
            PDDocument.load(tempFile, MemoryUsageSetting.setupTempFileOnly()).use { verified ->
                if (verified.numberOfPages <= 0) {
                    throw IOException("Validated PDF has zero pages")
                }
            }
            tempFile.copyTo(targetFile, overwrite = true)
            PdfNotificationHelper.notifyPdfReady(context, targetFile.name, Uri.fromFile(targetFile))
        } finally {
            tempFile.delete()
        }
    }

    private fun validateAndCopyToUri(doc: PDDocument, destinationUri: Uri, password: String? = null) {
        val tempFile = File.createTempFile("sawlim_out_", ".pdf", context.cacheDir)
        try {
            doc.save(tempFile)
            val mem = MemoryUsageSetting.setupTempFileOnly()
            val verifiedDoc = if (!password.isNullOrEmpty()) {
                PDDocument.load(tempFile, password, mem)
            } else {
                PDDocument.load(tempFile, mem)
            }
            verifiedDoc.use { verified ->
                if (verified.numberOfPages <= 0) {
                    throw IOException("Validated PDF has zero pages")
                }
            }
            context.contentResolver.openOutputStream(destinationUri, "wt")?.use { out ->
                tempFile.inputStream().use { inp -> inp.copyTo(out) }
                out.flush()
            } ?: throw IOException("Cannot write destination URI")
        } finally {
            tempFile.delete()
        }
    }

    suspend fun copyUriToDestination(sourceUriString: String, destUri: Uri): Result<Unit> =
        withContext(Dispatchers.IO) {
            try {
                val srcUri = Uri.parse(sourceUriString)
                context.contentResolver.openInputStream(srcUri)?.use { inp ->
                    context.contentResolver.openOutputStream(destUri, "wt")?.use { out ->
                        inp.copyTo(out)
                        out.flush()
                    } ?: return@withContext Result.failure(IOException("Cannot open destination"))
                } ?: return@withContext Result.failure(IOException("Cannot open source"))
                Result.success(Unit)
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                Result.failure(t)
            }
        }

    suspend fun createBlankPdf(fileName: String): Result<Uri> = withContext(Dispatchers.IO) {
        try {
            PdfBoxInitializer.ensureInitialized(context)
            val cleanName = ensurePdfName(fileName)
            val target = File(exportsDir(), cleanName)
            PDDocument().use { doc ->
                doc.addPage(PDPage(PDRectangle.A4))
                validateAndSaveToFile(doc, target)
            }
            Result.success(Uri.fromFile(target))
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    @SuppressLint("ResourceType")
    suspend fun createFormattedPdf(config: PdfMakerConfig): Result<Uri> = withContext(Dispatchers.IO) {
        try {
            PdfBoxInitializer.ensureInitialized(context)
            val cleanName = ensurePdfName(config.fileName)
            val target = File(exportsDir(), cleanName)
            val rawW = config.pageSize.widthPt
            val rawH = config.pageSize.heightPt
            val pageW = if (config.orientation == PdfOrientation.LANDSCAPE) maxOf(rawW, rawH) else minOf(rawW, rawH)
            val pageH = if (config.orientation == PdfOrientation.LANDSCAPE) minOf(rawW, rawH) else maxOf(rawW, rawH)
            val rect = PDRectangle(pageW, pageH)

            PDDocument().use { doc ->
                val font: PDFont = try {
                    context.resources.openRawResource(R.font.inter).use { stream ->
                        PDType0Font.load(doc, stream)
                    }
                } catch (_: Throwable) {
                    PDType1Font.HELVETICA
                }

                val marginX = 48f
                val contentStartX = when (config.template) {
                    PdfTemplate.CORNELL -> 142f
                    PdfTemplate.LINED -> 76f
                    PdfTemplate.LEGAL_PLEADING -> 76f
                    else -> marginX
                }
                val rightMarginX = if (config.template == PdfTemplate.LEGAL_PLEADING) 54f else marginX
                val contentMaxW = (pageW - contentStartX - rightMarginX).coerceAtLeast(120f)
                val bodySize = 11.2f

                val bodyLines = if (config.bodyText.isNotBlank()) {
                    layoutMarkdownLines(config.bodyText, font, bodySize, contentMaxW)
                } else {
                    emptyList()
                }

                var bodyCursor = 0
                val minPages = config.minPageCount.coerceIn(1, 50)
                var pageIndex = 0

                while (pageIndex < minPages || bodyCursor < bodyLines.size) {
                    coroutineContext.ensureActive()
                    val page = PDPage(rect)
                    doc.addPage(page)

                    PDPageContentStream(doc, page).use { cs ->
                        drawMakerTemplateBackground(cs, config.template, pageW, pageH)

                        var yCursor = pageH - 54f
                        if (pageIndex == 0) {
                            if (config.title.isNotBlank()) {
                                val titleSize = 19f
                                val titleLines = wrapAnnotationLines(config.title.trim(), font, titleSize, contentMaxW)
                                cs.setNonStrokingColor(17, 17, 24)
                                for (tLine in titleLines) {
                                    cs.beginText()
                                    cs.setFont(font, titleSize)
                                    cs.newLineAtOffset(contentStartX, yCursor)
                                    cs.showText(sanitizeForFont(tLine, font))
                                    cs.endText()
                                    yCursor -= titleSize * 1.3f
                                }
                            }
                            if (config.subtitle.isNotBlank()) {
                                val subSize = 10.8f
                                val subLines = wrapAnnotationLines(config.subtitle.trim(), font, subSize, contentMaxW)
                                cs.setNonStrokingColor(107, 107, 122)
                                for (sLine in subLines) {
                                    cs.beginText()
                                    cs.setFont(font, subSize)
                                    cs.newLineAtOffset(contentStartX, yCursor)
                                    cs.showText(sanitizeForFont(sLine, font))
                                    cs.endText()
                                    yCursor -= subSize * 1.35f
                                }
                            }
                            if (config.title.isNotBlank() || config.subtitle.isNotBlank()) {
                                yCursor -= 6f
                                if (config.template == PdfTemplate.DOCUMENT || config.template == PdfTemplate.LEGAL_PLEADING) {
                                    cs.setStrokingColor(
                                        if (config.template == PdfTemplate.LEGAL_PLEADING) 75 else 232,
                                        if (config.template == PdfTemplate.LEGAL_PLEADING) 85 else 25,
                                        if (config.template == PdfTemplate.LEGAL_PLEADING) 105 else 60
                                    )
                                    cs.setLineWidth(1.4f)
                                    cs.moveTo(contentStartX, yCursor)
                                    cs.lineTo(pageW - rightMarginX, yCursor)
                                    cs.stroke()
                                }
                                yCursor -= 18f
                            } else if (config.template == PdfTemplate.CORNELL) {
                                yCursor = pageH - 92f
                            }
                        } else if (config.template == PdfTemplate.CORNELL) {
                            yCursor = pageH - 92f
                        }

                        val minBottomY = if (config.template == PdfTemplate.CORNELL) 128f else 54f
                        while (bodyCursor < bodyLines.size && yCursor >= minBottomY) {
                            val line = bodyLines[bodyCursor]
                            renderMarkdownPdfLine(
                                cs = cs,
                                line = line,
                                boxLeft = contentStartX,
                                maxWidth = contentMaxW,
                                pageW = pageW,
                                baselineY = yCursor,
                                font = font,
                                colorRgb = Triple(24, 24, 34),
                                align = TextAlignMode.START,
                                baseBold = false,
                                baseItalic = false,
                                baseUnderline = false,
                                baseStrikethrough = false
                            )
                            yCursor -= line.leading
                            bodyCursor++
                        }
                    }
                    pageIndex++
                    if (pageIndex > 120) break
                }

                // Append image pages if user attached images
                for (imgUriStr in config.imageUris) {
                    coroutineContext.ensureActive()
                    val bmp = BitmapDecodeUtils.decodeSampledBitmap(
                        context = context,
                        uri = Uri.parse(imgUriStr),
                        maxDimPx = 1920
                    ) ?: continue
                    try {
                        val imgPage = PDPage(rect)
                        doc.addPage(imgPage)
                        val pdImage = LosslessFactory.createFromImage(doc, bmp)
                        val availW = (pageW - marginX * 2f).coerceAtLeast(40f)
                        val availH = (pageH - marginX * 2f).coerceAtLeast(40f)
                        val scale = minOf(availW / bmp.width.toFloat(), availH / bmp.height.toFloat())
                        val drawW = bmp.width * scale
                        val drawH = bmp.height * scale
                        val drawX = (pageW - drawW) * 0.5f
                        val drawY = (pageH - drawH) * 0.5f
                        PDPageContentStream(doc, imgPage).use { cs ->
                            drawMakerTemplateBackground(cs, config.template, pageW, pageH)
                            cs.drawImage(pdImage, drawX, drawY, drawW, drawH)
                        }
                    } finally {
                        bmp.recycle()
                    }
                }

                validateAndSaveToFile(doc, target)
            }
            Result.success(Uri.fromFile(target))
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            AppLogger.e("Create formatted PDF failed", t)
            Result.failure(t)
        }
    }

    private fun drawMakerTemplateBackground(
        cs: PDPageContentStream,
        template: PdfTemplate,
        pageW: Float,
        pageH: Float
    ) {
        when (template) {
            PdfTemplate.BLANK, PdfTemplate.DOCUMENT -> Unit
            PdfTemplate.LINED -> {
                cs.setStrokingColor(220, 226, 238)
                cs.setLineWidth(0.75f)
                var y = pageH - 72f
                while (y >= 48f) {
                    cs.moveTo(36f, y)
                    cs.lineTo(pageW - 36f, y)
                    y -= 24f
                }
                cs.stroke()
                // Margin line
                cs.setStrokingColor(244, 180, 180)
                cs.setLineWidth(1.0f)
                cs.moveTo(64f, 40f)
                cs.lineTo(64f, pageH - 40f)
                cs.stroke()
            }
            PdfTemplate.GRID -> {
                cs.setStrokingColor(226, 230, 238)
                cs.setLineWidth(0.6f)
                val step = 20f
                var x = 28f
                while (x <= pageW - 28f) {
                    cs.moveTo(x, 28f)
                    cs.lineTo(x, pageH - 28f)
                    x += step
                }
                var y = 28f
                while (y <= pageH - 28f) {
                    cs.moveTo(28f, y)
                    cs.lineTo(pageW - 28f, y)
                    y += step
                }
                cs.stroke()
            }
            PdfTemplate.CORNELL -> {
                cs.setStrokingColor(200, 206, 220)
                cs.setLineWidth(1.1f)
                // Header divider
                val headerY = pageH - 76f
                cs.moveTo(36f, headerY)
                cs.lineTo(pageW - 36f, headerY)
                // Summary divider
                val summaryY = 114f
                cs.moveTo(36f, summaryY)
                cs.lineTo(pageW - 36f, summaryY)
                // Cue column divider
                cs.moveTo(132f, summaryY)
                cs.lineTo(132f, headerY)
                cs.stroke()
                // Ruled lines inside note area
                cs.setStrokingColor(228, 232, 240)
                cs.setLineWidth(0.65f)
                var y = headerY - 22f
                while (y > summaryY + 8f) {
                    cs.moveTo(136f, y)
                    cs.lineTo(pageW - 36f, y)
                    y -= 22f
                }
                cs.stroke()
            }
            PdfTemplate.LEGAL_PLEADING -> {
                // Classic formal double left pleading rule + right margin rule + bottom baseline rule
                cs.setStrokingColor(102, 114, 134)
                cs.setLineWidth(0.9f)
                cs.moveTo(58f, 40f)
                cs.lineTo(58f, pageH - 36f)
                cs.moveTo(62f, 40f)
                cs.lineTo(62f, pageH - 36f)
                cs.stroke()

                cs.setStrokingColor(186, 194, 208)
                cs.setLineWidth(0.75f)
                cs.moveTo(pageW - 44f, 40f)
                cs.lineTo(pageW - 44f, pageH - 36f)
                cs.moveTo(58f, 40f)
                cs.lineTo(pageW - 44f, 40f)
                cs.stroke()
            }
        }
    }

    suspend fun extractPageTextSpans(uriString: String, pageIndex: Int): List<PdfTextSpan> =
        withContext(Dispatchers.IO) {
            try {
                loadPdf(uriString).use { doc ->
                    if (pageIndex !in 0 until doc.numberOfPages) return@withContext emptyList()
                    val page = doc.getPage(pageIndex)
                    val box = page.cropBox ?: page.mediaBox
                    val pw = box.width.coerceAtLeast(1f)
                    val ph = box.height.coerceAtLeast(1f)
                    val spans = mutableListOf<PdfTextSpan>()
                    val stripper = object : PDFTextStripper() {
                        override fun writeString(text: String?, textPositions: MutableList<TextPosition>?) {
                            if (text.isNullOrBlank() || textPositions.isNullOrEmpty()) return
                            var minX = Float.MAX_VALUE
                            var minY = Float.MAX_VALUE
                            var maxX = Float.MIN_VALUE
                            var maxY = Float.MIN_VALUE
                            for (tp in textPositions) {
                                minX = minOf(minX, tp.xDirAdj)
                                minY = minOf(minY, tp.yDirAdj - tp.heightDir)
                                maxX = maxOf(maxX, tp.xDirAdj + tp.widthDirAdj)
                                maxY = maxOf(maxY, tp.yDirAdj + tp.heightDir * 0.25f)
                            }
                            val avgFontPt = textPositions
                                .mapNotNull { tp ->
                                    val pt = tp.fontSizeInPt
                                    if (pt > 4f) pt else tp.heightDir.takeIf { it > 4f }
                                }
                                .average()
                                .toFloat()
                                .takeIf { !it.isNaN() && it > 0f }
                                ?.coerceIn(7f, 64f) ?: 12f
                            if (maxX > minX && maxY > minY) {
                                spans.add(
                                    PdfTextSpan(
                                        text = text,
                                        rect = NormRect(
                                            left = (minX / pw).coerceIn(0f, 1f),
                                            top = (minY / ph).coerceIn(0f, 1f),
                                            right = (maxX / pw).coerceIn(0f, 1f),
                                            bottom = (maxY / ph).coerceIn(0f, 1f)
                                        ),
                                        fontSizePt = avgFontPt
                                    )
                                )
                            }
                        }
                    }
                    stripper.startPage = pageIndex + 1
                    stripper.endPage = pageIndex + 1
                    stripper.getText(doc)
                    spans
                }
            } catch (_: Throwable) {
                emptyList()
            }
        }

    suspend fun searchDocumentText(uriString: String, query: String): List<PdfSearchMatch> =
        withContext(Dispatchers.IO) {
            val needle = query.trim()
            if (needle.length < 2) return@withContext emptyList()
            try {
                loadPdf(uriString).use { doc ->
                    val matches = mutableListOf<PdfSearchMatch>()
                    for (pageIdx in 0 until doc.numberOfPages) {
                        coroutineContext.ensureActive()
                        val page = doc.getPage(pageIdx)
                        val box = page.cropBox ?: page.mediaBox
                        val pw = box.width.coerceAtLeast(1f)
                        val ph = box.height.coerceAtLeast(1f)
                        val stripper = object : PDFTextStripper() {
                            override fun writeString(text: String?, textPositions: MutableList<TextPosition>?) {
                                if (text.isNullOrBlank() || textPositions.isNullOrEmpty()) return
                                var searchFrom = 0
                                while (true) {
                                    val foundAt = text.indexOf(needle, startIndex = searchFrom, ignoreCase = true)
                                    if (foundAt < 0) break
                                    val sliceEnd = (foundAt + needle.length).coerceAtMost(textPositions.size)
                                    val sliceStart = foundAt.coerceIn(0, (textPositions.size - 1).coerceAtLeast(0))
                                    if (sliceEnd > sliceStart) {
                                        var minX = Float.MAX_VALUE
                                        var minY = Float.MAX_VALUE
                                        var maxX = Float.MIN_VALUE
                                        var maxY = Float.MIN_VALUE
                                        for (i in sliceStart until sliceEnd) {
                                            val tp = textPositions[i]
                                            minX = minOf(minX, tp.xDirAdj)
                                            minY = minOf(minY, tp.yDirAdj - tp.heightDir)
                                            maxX = maxOf(maxX, tp.xDirAdj + tp.widthDirAdj)
                                            maxY = maxOf(maxY, tp.yDirAdj + tp.heightDir * 0.25f)
                                        }
                                        if (maxX > minX && maxY > minY) {
                                            matches.add(
                                                PdfSearchMatch(
                                                    pageIndex = pageIdx,
                                                    matchedText = text.substring(foundAt, (foundAt + needle.length).coerceAtMost(text.length)),
                                                    rect = NormRect(
                                                        left = (minX / pw).coerceIn(0f, 1f),
                                                        top = (minY / ph).coerceIn(0f, 1f),
                                                        right = (maxX / pw).coerceIn(0f, 1f),
                                                        bottom = (maxY / ph).coerceIn(0f, 1f)
                                                    )
                                                )
                                            )
                                        }
                                    }
                                    searchFrom = foundAt + needle.length.coerceAtLeast(1)
                                }
                            }
                        }
                        stripper.startPage = pageIdx + 1
                        stripper.endPage = pageIdx + 1
                        stripper.getText(doc)
                        if (matches.size >= 400) break
                    }
                    matches
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                emptyList()
            }
        }

    @SuppressLint("ResourceType")
    suspend fun saveAnnotationsToPdf(
        sourceUriString: String,
        destinationUri: Uri?,
        annotations: List<StagedAnnotation>,
        outputFileName: String,
        overwriteOriginal: Boolean = false
    ): Result<Uri> = withContext(Dispatchers.IO) {
        try {
            loadPdf(sourceUriString).use { doc ->
                val embeddedFont: PDFont = try {
                    context.resources.openRawResource(R.font.inter).use { stream ->
                        PDType0Font.load(doc, stream)
                    }
                } catch (_: Throwable) {
                    PDType1Font.HELVETICA
                }
                applyAnnotationsToDoc(doc, annotations, embeddedFont)
                writeFinalPdf(doc, sourceUriString, destinationUri, outputFileName, overwriteOriginal)
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            AppLogger.e("Save annotations failed", t)
            Result.failure(t)
        }
    }

    @SuppressLint("ResourceType")
    suspend fun saveEditorDocument(
        sourceUriString: String,
        pages: List<EditorPageSlot>,
        annotations: List<StagedAnnotation>,
        destinationUri: Uri?,
        outputFileName: String,
        overwriteOriginal: Boolean = false,
        overlayConfig: DocumentOverlayConfig = DocumentOverlayConfig()
    ): Result<Uri> = withContext(Dispatchers.IO) {
        try {
            loadPdf(sourceUriString).use { sourceDoc ->
                PDDocument().use { targetDoc ->
                    val embeddedFont: PDFont = try {
                        context.resources.openRawResource(R.font.inter).use { stream ->
                            PDType0Font.load(targetDoc, stream)
                        }
                    } catch (_: Throwable) {
                        PDType1Font.HELVETICA
                    }

                    val effectivePages = if (pages.isEmpty()) {
                        (0 until sourceDoc.numberOfPages).map { idx ->
                            EditorPageSlot(id = "orig_$idx", source = PdfPageSource.Original(idx))
                        }
                    } else {
                        pages
                    }

                    for (slot in effectivePages) {
                        coroutineContext.ensureActive()
                        when (val src = slot.source) {
                            is PdfPageSource.Original -> {
                                if (src.originalIndex in 0 until sourceDoc.numberOfPages) {
                                    val imported = targetDoc.importPage(sourceDoc.getPage(src.originalIndex))
                                    if (slot.rotationDelta != 0) {
                                        imported.rotation = Formatters.normalizeRotation(imported.rotation, slot.rotationDelta)
                                    }
                                }
                            }
                            is PdfPageSource.Blank -> {
                                val bw = src.widthPt.coerceAtLeast(100f)
                                val bh = src.heightPt.coerceAtLeast(100f)
                                val newPage = PDPage(PDRectangle(bw, bh))
                                val tmpl = when (src.template) {
                                    PageBackgroundTemplate.LINED -> PdfTemplate.LINED
                                    PageBackgroundTemplate.GRID -> PdfTemplate.GRID
                                    PageBackgroundTemplate.BLANK -> PdfTemplate.BLANK
                                }
                                if (tmpl != PdfTemplate.BLANK) {
                                    PDPageContentStream(targetDoc, newPage).use { cs ->
                                        drawMakerTemplateBackground(cs, tmpl, bw, bh)
                                    }
                                }
                                if (slot.rotationDelta != 0) {
                                    newPage.rotation = Formatters.normalizeRotation(0, slot.rotationDelta)
                                }
                                targetDoc.addPage(newPage)
                            }
                        }
                    }

                    applyAnnotationsToDoc(targetDoc, annotations, embeddedFont)
                    applyDocumentOverlaysToDoc(targetDoc, overlayConfig, embeddedFont)
                    writeFinalPdf(targetDoc, sourceUriString, destinationUri, outputFileName, overwriteOriginal)
                }
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            AppLogger.e("Save editor document failed", t)
            Result.failure(t)
        }
    }

    suspend fun extractPagesToPdf(
        sourceUriString: String,
        pages: List<EditorPageSlot>,
        annotations: List<StagedAnnotation>,
        overlayConfig: DocumentOverlayConfig,
        selectedIndices: Set<Int>,
        outputFileName: String
    ): Result<Uri> {
        val sortedIndices = selectedIndices.filter { it in pages.indices }.sorted()
        if (sortedIndices.isEmpty()) {
            return Result.failure(IllegalArgumentException("No pages selected"))
        }
        val filteredPages = sortedIndices.map { pages[it] }
        val indexMap = sortedIndices.withIndex().associate { (newIdx, oldIdx) -> oldIdx to newIdx }
        val remappedAnnotations = annotations.mapNotNull { ann ->
            val mappedPage = indexMap[ann.pageIndex] ?: return@mapNotNull null
            when (ann) {
                is StagedAnnotation.InkStroke -> ann.copy(pageIndex = mappedPage)
                is StagedAnnotation.Highlight -> ann.copy(pageIndex = mappedPage)
                is StagedAnnotation.Underline -> ann.copy(pageIndex = mappedPage)
                is StagedAnnotation.Strikeout -> ann.copy(pageIndex = mappedPage)
                is StagedAnnotation.Shape -> ann.copy(pageIndex = mappedPage)
                is StagedAnnotation.FreeText -> ann.copy(pageIndex = mappedPage)
                is StagedAnnotation.StickyNote -> ann.copy(pageIndex = mappedPage)
                is StagedAnnotation.EmbeddedImage -> ann.copy(pageIndex = mappedPage)
                is StagedAnnotation.Redaction -> ann.copy(pageIndex = mappedPage)
                is StagedAnnotation.Stamp -> ann.copy(pageIndex = mappedPage)
            }
        }
        return saveEditorDocument(
            sourceUriString = sourceUriString,
            pages = filteredPages,
            annotations = remappedAnnotations,
            destinationUri = null,
            outputFileName = outputFileName,
            overwriteOriginal = false,
            overlayConfig = overlayConfig
        )
    }

    private suspend fun applyDocumentOverlaysToDoc(
        doc: PDDocument,
        overlay: DocumentOverlayConfig,
        font: PDFont
    ) {
        val hasWatermark = overlay.watermarkText.isNotBlank()
        val hasHeader = overlay.headerPrefix.isNotBlank()
        if (!hasWatermark && !hasHeader && !overlay.showPageNumbers) return
        val total = doc.numberOfPages
        for (i in 0 until total) {
            coroutineContext.ensureActive()
            val page = doc.getPage(i)
            val box = page.cropBox ?: page.mediaBox
            val pw = box.width
            val ph = box.height

            PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true).use { cs ->
                if (hasWatermark) {
                    val safeWm = sanitizeForFont(overlay.watermarkText.trim(), font)
                    val wmAlpha = overlay.watermarkOpacity.coerceIn(0.05f, 0.55f)
                    val wmSize = (pw * 0.095f).coerceIn(24f, 64f)
                    val rawW = try {
                        font.getStringWidth(safeWm) / 1000f * wmSize
                    } catch (_: Throwable) {
                        safeWm.length * wmSize * 0.55f
                    }
                    val fitScale = if (rawW > pw * 0.85f && rawW > 1f) (pw * 0.85f) / rawW else 1f
                    val finalWmSize = (wmSize * fitScale).coerceAtLeast(14f)
                    val textW = try {
                        font.getStringWidth(safeWm) / 1000f * finalWmSize
                    } catch (_: Throwable) {
                        safeWm.length * finalWmSize * 0.55f
                    }
                    cs.saveGraphicsState()
                    val gs = PDExtendedGraphicsState().apply { nonStrokingAlphaConstant = wmAlpha }
                    cs.setGraphicsStateParameters(gs)
                    cs.setNonStrokingColor(90, 96, 114)
                    val angleRad = Math.toRadians(36.0)
                    val cosA = cos(angleRad).toFloat()
                    val sinA = sin(angleRad).toFloat()
                    val cx = pw * 0.5f
                    val cy = ph * 0.5f
                    val dx = -textW * 0.5f
                    val dy = -finalWmSize * 0.3f
                    val tx = cx + dx * cosA - dy * sinA
                    val ty = cy + dx * sinA + dy * cosA
                    cs.beginText()
                    cs.setFont(font, finalWmSize)
                    cs.setTextMatrix(Matrix(cosA, sinA, -sinA, cosA, tx, ty))
                    cs.showText(safeWm)
                    cs.endText()
                    cs.restoreGraphicsState()
                }

                if (hasHeader) {
                    val safeHeader = sanitizeForFont("${overlay.headerPrefix.trim()}  ${String.format("%04d", i + 1)}", font)
                    cs.setNonStrokingColor(82, 88, 102)
                    cs.beginText()
                    cs.setFont(font, 8.5f)
                    cs.newLineAtOffset(28f, (ph - 22f).coerceAtLeast(12f))
                    cs.showText(safeHeader)
                    cs.endText()
                }

                if (overlay.showPageNumbers) {
                    val numLabel = sanitizeForFont("Page ${i + 1} of $total", font)
                    val labelW = try {
                        font.getStringWidth(numLabel) / 1000f * 8.5f
                    } catch (_: Throwable) {
                        numLabel.length * 4.5f
                    }
                    cs.setNonStrokingColor(82, 88, 102)
                    cs.beginText()
                    cs.setFont(font, 8.5f)
                    cs.newLineAtOffset((pw - labelW - 28f).coerceAtLeast(16f), 18f)
                    cs.showText(numLabel)
                    cs.endText()
                }
            }
        }
    }

    private suspend fun applyAnnotationsToDoc(
        doc: PDDocument,
        annotations: List<StagedAnnotation>,
        embeddedFont: PDFont
    ) {
        val byPage = annotations.groupBy { it.pageIndex }
        for ((pageIndex, pageAnns) in byPage) {
            if (pageIndex !in 0 until doc.numberOfPages) continue
            val page = doc.getPage(pageIndex)
            val box = page.cropBox ?: page.mediaBox
            val pw = box.width
            val ph = box.height

            for (ann in pageAnns) {
                coroutineContext.ensureActive()
                when (ann) {
                    is StagedAnnotation.InkStroke -> drawInkIntoPage(doc, page, pw, ph, ann)
                    is StagedAnnotation.Highlight -> addTextMarkup(doc, page, pw, ph, ann.rect, ann.colorArgb, PDAnnotationTextMarkup.SUB_TYPE_HIGHLIGHT, ann.opacity)
                    is StagedAnnotation.Underline -> addTextMarkup(doc, page, pw, ph, ann.rect, ann.colorArgb, PDAnnotationTextMarkup.SUB_TYPE_UNDERLINE)
                    is StagedAnnotation.Strikeout -> addTextMarkup(doc, page, pw, ph, ann.rect, ann.colorArgb, PDAnnotationTextMarkup.SUB_TYPE_STRIKEOUT)
                    is StagedAnnotation.Shape -> addShapeAnnotation(doc, page, pw, ph, ann)
                    is StagedAnnotation.FreeText -> addFreeText(doc, page, pw, ph, ann, embeddedFont)
                    is StagedAnnotation.StickyNote -> addStickyNote(doc, page, pw, ph, ann, embeddedFont)
                    is StagedAnnotation.EmbeddedImage -> drawImageIntoPage(doc, page, pw, ph, ann)
                    is StagedAnnotation.Redaction -> addRedaction(doc, page, pw, ph, ann)
                    is StagedAnnotation.Stamp -> addStamp(doc, page, pw, ph, ann, embeddedFont)
                }
            }
        }
    }

    private fun writeFinalPdf(
        doc: PDDocument,
        sourceUriString: String,
        destinationUri: Uri?,
        outputFileName: String,
        overwriteOriginal: Boolean
    ): Result<Uri> {
        return when {
            destinationUri != null -> {
                validateAndCopyToUri(doc, destinationUri)
                Result.success(destinationUri)
            }
            overwriteOriginal -> {
                val origUri = Uri.parse(sourceUriString)
                val origPath = origUri.path
                if (origUri.scheme == "file" && origPath != null) {
                    val file = File(origPath)
                    validateAndSaveToFile(doc, file)
                } else {
                    validateAndCopyToUri(doc, origUri)
                }
                Result.success(origUri)
            }
            else -> {
                val outFile = File(exportsDir(), ensurePdfName(outputFileName))
                validateAndSaveToFile(doc, outFile)
                Result.success(Uri.fromFile(outFile))
            }
        }
    }

    private fun toPdColor(argb: Long): PDColor {
        val r = ((argb shr 16) and 0xFF) / 255f
        val g = ((argb shr 8) and 0xFF) / 255f
        val b = (argb and 0xFF) / 255f
        return PDColor(floatArrayOf(r, g, b), PDDeviceRGB.INSTANCE)
    }

    private fun normRectToPdRect(rect: NormRect, pw: Float, ph: Float): PDRectangle {
        val n = rect.normalized()
        val x = n.left * pw
        val y = ph - n.bottom * ph
        val w = ((n.right - n.left) * pw).coerceAtLeast(4f)
        val h = ((n.bottom - n.top) * ph).coerceAtLeast(4f)
        return PDRectangle(x, y, w, h)
    }

    private fun drawInkIntoPage(
        doc: PDDocument,
        page: PDPage,
        pw: Float,
        ph: Float,
        stroke: StagedAnnotation.InkStroke
    ) {
        if (stroke.points.size < 2) return
        val r = ((stroke.colorArgb shr 16) and 0xFF).toInt()
        val g = ((stroke.colorArgb shr 8) and 0xFF).toInt()
        val b = (stroke.colorArgb and 0xFF).toInt()
        val alpha = stroke.opacity.coerceIn(0.15f, 1f)
        PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true).use { cs ->
            if (alpha < 0.99f) {
                val gs = PDExtendedGraphicsState().apply {
                    strokingAlphaConstant = alpha
                }
                cs.setGraphicsStateParameters(gs)
            }
            cs.setStrokingColor(r, g, b)
            cs.setLineWidth((stroke.strokeWidthNorm * pw).coerceIn(1.5f, 24f))
            cs.setLineCapStyle(1)
            cs.setLineJoinStyle(1)
            val first = stroke.points.first()
            cs.moveTo(first.x * pw, ph - first.y * ph)
            for (i in 1 until stroke.points.size) {
                val pt = stroke.points[i]
                cs.lineTo(pt.x * pw, ph - pt.y * ph)
            }
            cs.stroke()
        }
        // Also attach PDAnnotationInk dictionary entry
        val inkAnn = PDAnnotationMarkup().apply {
            cosObject.setName(COSName.SUBTYPE, "Ink")
            color = toPdColor(stroke.colorArgb)
            val xs = stroke.points.map { it.x * pw }
            val ys = stroke.points.map { ph - it.y * ph }
            rectangle = PDRectangle(
                xs.minOrNull() ?: 0f,
                ys.minOrNull() ?: 0f,
                ((xs.maxOrNull() ?: 0f) - (xs.minOrNull() ?: 0f)).coerceAtLeast(4f),
                ((ys.maxOrNull() ?: 0f) - (ys.minOrNull() ?: 0f)).coerceAtLeast(4f)
            )
        }
        page.annotations.add(inkAnn)
    }

    private fun addTextMarkup(
        doc: PDDocument,
        page: PDPage,
        pw: Float,
        ph: Float,
        rect: NormRect,
        colorArgb: Long,
        subType: String,
        opacity: Float = 0.38f
    ) {
        val pdRect = normRectToPdRect(rect, pw, ph)
        val r = ((colorArgb shr 16) and 0xFF).toInt()
        val g = ((colorArgb shr 8) and 0xFF).toInt()
        val b = (colorArgb and 0xFF).toInt()

        PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true).use { cs ->
            when (subType) {
                PDAnnotationTextMarkup.SUB_TYPE_HIGHLIGHT -> {
                    val gs = PDExtendedGraphicsState().apply {
                        nonStrokingAlphaConstant = opacity.coerceIn(0.08f, 0.85f)
                    }
                    cs.setGraphicsStateParameters(gs)
                    cs.setNonStrokingColor(r, g, b)
                    cs.addRect(pdRect.lowerLeftX, pdRect.lowerLeftY, pdRect.width, pdRect.height)
                    cs.fill()
                }
                PDAnnotationTextMarkup.SUB_TYPE_UNDERLINE -> {
                    cs.setStrokingColor(r, g, b)
                    cs.setLineWidth(2f)
                    cs.moveTo(pdRect.lowerLeftX, pdRect.lowerLeftY)
                    cs.lineTo(pdRect.upperRightX, pdRect.lowerLeftY)
                    cs.stroke()
                }
                PDAnnotationTextMarkup.SUB_TYPE_STRIKEOUT -> {
                    val midY = (pdRect.lowerLeftY + pdRect.upperRightY) * 0.5f
                    cs.setStrokingColor(r, g, b)
                    cs.setLineWidth(2f)
                    cs.moveTo(pdRect.lowerLeftX, midY)
                    cs.lineTo(pdRect.upperRightX, midY)
                    cs.stroke()
                }
            }
        }

        val markup = PDAnnotationTextMarkup(subType).apply {
            rectangle = pdRect
            color = toPdColor(colorArgb)
            val x1 = pdRect.lowerLeftX
            val x2 = pdRect.upperRightX
            val y1 = pdRect.lowerLeftY
            val y2 = pdRect.upperRightY
            quadPoints = floatArrayOf(x1, y2, x2, y2, x1, y1, x2, y1)
        }
        page.annotations.add(markup)
    }

    private fun addShapeAnnotation(
        doc: PDDocument,
        page: PDPage,
        pw: Float,
        ph: Float,
        shape: StagedAnnotation.Shape
    ) {
        val pdRect = normRectToPdRect(shape.rect, pw, ph)
        val r = ((shape.colorArgb shr 16) and 0xFF).toInt()
        val g = ((shape.colorArgb shr 8) and 0xFF).toInt()
        val b = (shape.colorArgb and 0xFF).toInt()
        val lineW = (shape.strokeWidthNorm * pw).coerceIn(1.5f, 12f)
        val masterAlpha = shape.opacity.coerceIn(0.08f, 1f)

        PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true).use { cs ->
            if (shape.fillColorArgb != 0L && shape.fillOpacity > 0f &&
                (shape.kind == ShapeKind.RECTANGLE || shape.kind == ShapeKind.ELLIPSE)
            ) {
                val fr = ((shape.fillColorArgb shr 16) and 0xFF).toInt()
                val fg = ((shape.fillColorArgb shr 8) and 0xFF).toInt()
                val fb = (shape.fillColorArgb and 0xFF).toInt()
                cs.saveGraphicsState()
                val gs = PDExtendedGraphicsState().apply {
                    nonStrokingAlphaConstant = (shape.fillOpacity * masterAlpha).coerceIn(0f, 1f)
                }
                cs.setGraphicsStateParameters(gs)
                cs.setNonStrokingColor(fr, fg, fb)
                if (shape.kind == ShapeKind.RECTANGLE) {
                    cs.addRect(pdRect.lowerLeftX, pdRect.lowerLeftY, pdRect.width, pdRect.height)
                    cs.fill()
                } else {
                    val cx = pdRect.lowerLeftX + pdRect.width / 2f
                    val cy = pdRect.lowerLeftY + pdRect.height / 2f
                    val rx = pdRect.width / 2f
                    val ry = pdRect.height / 2f
                    val k = 0.5522848f
                    cs.moveTo(cx + rx, cy)
                    cs.curveTo(cx + rx, cy + k * ry, cx + k * rx, cy + ry, cx, cy + ry)
                    cs.curveTo(cx - k * rx, cy + ry, cx - rx, cy + k * ry, cx - rx, cy)
                    cs.curveTo(cx - rx, cy - k * ry, cx - k * rx, cy - ry, cx, cy - ry)
                    cs.curveTo(cx + k * rx, cy - ry, cx + rx, cy - k * ry, cx + rx, cy)
                    cs.fill()
                }
                cs.restoreGraphicsState()
            }

            if (masterAlpha < 0.99f) {
                val strokeGs = PDExtendedGraphicsState().apply {
                    strokingAlphaConstant = masterAlpha
                }
                cs.setGraphicsStateParameters(strokeGs)
            }
            cs.setStrokingColor(r, g, b)
            cs.setLineWidth(lineW)
            cs.setLineCapStyle(1)
            cs.setLineJoinStyle(1)
            when (shape.kind) {
                ShapeKind.RECTANGLE -> {
                    cs.addRect(pdRect.lowerLeftX, pdRect.lowerLeftY, pdRect.width, pdRect.height)
                    cs.stroke()
                }
                ShapeKind.LINE -> {
                    cs.moveTo(pdRect.lowerLeftX, pdRect.upperRightY)
                    cs.lineTo(pdRect.upperRightX, pdRect.lowerLeftY)
                    cs.stroke()
                }
                ShapeKind.ELLIPSE -> {
                    val cx = pdRect.lowerLeftX + pdRect.width / 2f
                    val cy = pdRect.lowerLeftY + pdRect.height / 2f
                    val rx = pdRect.width / 2f
                    val ry = pdRect.height / 2f
                    val k = 0.5522848f
                    cs.moveTo(cx + rx, cy)
                    cs.curveTo(cx + rx, cy + k * ry, cx + k * rx, cy + ry, cx, cy + ry)
                    cs.curveTo(cx - k * rx, cy + ry, cx - rx, cy + k * ry, cx - rx, cy)
                    cs.curveTo(cx - rx, cy - k * ry, cx - k * rx, cy - ry, cx, cy - ry)
                    cs.curveTo(cx + k * rx, cy - ry, cx + rx, cy - k * ry, cx + rx, cy)
                    cs.stroke()
                }
                ShapeKind.ARROW -> {
                    val startX = pdRect.lowerLeftX
                    val startY = pdRect.lowerLeftY
                    val endX = pdRect.upperRightX
                    val endY = pdRect.upperRightY
                    cs.moveTo(startX, startY)
                    cs.lineTo(endX, endY)
                    cs.stroke()
                    val angle = atan2((endY - startY).toDouble(), (endX - startX).toDouble())
                    val headLen = (minOf(pdRect.width, pdRect.height) * 0.35f).coerceIn(8f, 20f)
                    val spread = Math.toRadians(28.0)
                    val x1 = (endX - headLen * cos(angle - spread)).toFloat()
                    val y1 = (endY - headLen * sin(angle - spread)).toFloat()
                    val x2 = (endX - headLen * cos(angle + spread)).toFloat()
                    val y2 = (endY - headLen * sin(angle + spread)).toFloat()
                    cs.moveTo(endX, endY)
                    cs.lineTo(x1, y1)
                    cs.moveTo(endX, endY)
                    cs.lineTo(x2, y2)
                    cs.stroke()
                }
                ShapeKind.CHECKMARK -> {
                    val lx = pdRect.lowerLeftX
                    val by = pdRect.lowerLeftY
                    val rw = pdRect.width
                    val rh = pdRect.height
                    cs.moveTo(lx + rw * 0.16f, by + rh * 0.46f)
                    cs.lineTo(lx + rw * 0.42f, by + rh * 0.20f)
                    cs.lineTo(lx + rw * 0.86f, by + rh * 0.78f)
                    cs.stroke()
                }
                ShapeKind.CROSS -> {
                    val lx = pdRect.lowerLeftX
                    val by = pdRect.lowerLeftY
                    val rw = pdRect.width
                    val rh = pdRect.height
                    cs.moveTo(lx + rw * 0.2f, by + rh * 0.8f)
                    cs.lineTo(lx + rw * 0.8f, by + rh * 0.2f)
                    cs.moveTo(lx + rw * 0.8f, by + rh * 0.8f)
                    cs.lineTo(lx + rw * 0.2f, by + rh * 0.2f)
                    cs.stroke()
                }
            }
        }

        val annotation = when (shape.kind) {
            ShapeKind.RECTANGLE -> PDAnnotationSquareCircle(PDAnnotationSquareCircle.SUB_TYPE_SQUARE).apply {
                rectangle = pdRect
                color = toPdColor(shape.colorArgb)
            }
            ShapeKind.ELLIPSE -> PDAnnotationSquareCircle(PDAnnotationSquareCircle.SUB_TYPE_CIRCLE).apply {
                rectangle = pdRect
                color = toPdColor(shape.colorArgb)
            }
            ShapeKind.LINE, ShapeKind.ARROW -> PDAnnotationLine().apply {
                rectangle = pdRect
                color = toPdColor(shape.colorArgb)
                line = floatArrayOf(pdRect.lowerLeftX, pdRect.lowerLeftY, pdRect.upperRightX, pdRect.upperRightY)
            }
            ShapeKind.CHECKMARK, ShapeKind.CROSS -> PDAnnotationMarkup().apply {
                cosObject.setName(COSName.SUBTYPE, "Stamp")
                rectangle = pdRect
                color = toPdColor(shape.colorArgb)
            }
        }
        page.annotations.add(annotation)
    }

    private fun addFreeText(
        doc: PDDocument,
        page: PDPage,
        pw: Float,
        ph: Float,
        freeText: StagedAnnotation.FreeText,
        font: PDFont
    ) {
        val pdRect = normRectToPdRect(freeText.rect, pw, ph)
        val r = ((freeText.colorArgb shr 16) and 0xFF).toInt()
        val g = ((freeText.colorArgb shr 8) and 0xFF).toInt()
        val b = (freeText.colorArgb and 0xFF).toInt()
        val fontSize = freeText.fontSizePt.coerceIn(7f, 64f)
        val maxWidth = pdRect.width.coerceAtLeast(48f)
        val layoutLines = layoutMarkdownLines(freeText.text, font, fontSize, maxWidth)

        val textAlpha = freeText.opacity.coerceIn(0.08f, 1f)

        PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true).use { cs ->
            if (freeText.bgColorArgb != 0L) {
                val br = ((freeText.bgColorArgb shr 16) and 0xFF).toInt()
                val bg = ((freeText.bgColorArgb shr 8) and 0xFF).toInt()
                val bb = (freeText.bgColorArgb and 0xFF).toInt()
                cs.saveGraphicsState()
                val effBgAlpha = (freeText.bgOpacity * textAlpha).coerceIn(0.05f, 1f)
                if (effBgAlpha < 0.99f) {
                    val gs = PDExtendedGraphicsState().apply {
                        nonStrokingAlphaConstant = effBgAlpha
                    }
                    cs.setGraphicsStateParameters(gs)
                }
                cs.setNonStrokingColor(br, bg, bb)
                cs.addRect(pdRect.lowerLeftX - 1f, pdRect.lowerLeftY - 1f, pdRect.width + 2f, pdRect.height + 2f)
                cs.fill()
                cs.restoreGraphicsState()
            }

            if (textAlpha < 0.99f) {
                val fgGs = PDExtendedGraphicsState().apply {
                    nonStrokingAlphaConstant = textAlpha
                    strokingAlphaConstant = textAlpha
                }
                cs.setGraphicsStateParameters(fgGs)
            }

            var baselineY = (pdRect.upperRightY - fontSize).coerceAtLeast(8f)
            for (line in layoutLines) {
                if (baselineY < 6f) break
                renderMarkdownPdfLine(
                    cs = cs,
                    line = line,
                    boxLeft = pdRect.lowerLeftX,
                    maxWidth = maxWidth,
                    pageW = pw,
                    baselineY = baselineY,
                    font = font,
                    colorRgb = Triple(r, g, b),
                    align = freeText.align,
                    baseBold = freeText.isBold,
                    baseItalic = freeText.isItalic,
                    baseUnderline = freeText.isUnderline,
                    baseStrikethrough = freeText.isStrikethrough
                )
                baselineY -= line.leading
            }
        }

        val ann = PDAnnotationMarkup().apply {
            cosObject.setName(COSName.SUBTYPE, "FreeText")
            rectangle = pdRect
            contents = freeText.text
            color = toPdColor(freeText.colorArgb)
        }
        page.annotations.add(ann)
    }

    private data class PdfMarkdownLine(
        val runs: List<MarkdownRun>,
        val fontSize: Float,
        val leading: Float,
        val indentX: Float = 0f,
        val prefixLabel: String? = null,
        val isQuoteBar: Boolean = false,
        val isDivider: Boolean = false,
        val isSpacer: Boolean = false
    )

    private fun measureFontWidth(text: String, font: PDFont, fontSize: Float): Float {
        if (text.isEmpty()) return 0f
        val safe = sanitizeForFont(text, font)
        return try {
            font.getStringWidth(safe) / 1000f * fontSize
        } catch (_: Throwable) {
            safe.length * fontSize * 0.52f
        }
    }

    private fun layoutMarkdownLines(
        source: String,
        font: PDFont,
        baseFontSize: Float,
        maxWidth: Float
    ): List<PdfMarkdownLine> {
        val blocks = MarkdownEngine.parseBlocks(source)
        if (blocks.isEmpty()) return emptyList()
        val out = mutableListOf<PdfMarkdownLine>()
        for (block in blocks) {
            when (block) {
                MarkdownBlock.SpacerLine -> {
                    out.add(PdfMarkdownLine(emptyList(), baseFontSize, baseFontSize * 0.65f, isSpacer = true))
                }
                MarkdownBlock.Divider -> {
                    out.add(PdfMarkdownLine(emptyList(), baseFontSize, baseFontSize * 1.15f, isDivider = true))
                }
                is MarkdownBlock.Heading -> {
                    val scale = when (block.level) {
                        1 -> 1.32f
                        2 -> 1.16f
                        else -> 1.06f
                    }
                    val hSize = (baseFontSize * scale).coerceAtLeast(8f)
                    val boldRuns = block.runs.map { it.copy(bold = true) }
                    val wrapped = wrapMarkdownRuns(boldRuns, font, hSize, maxWidth)
                    wrapped.forEach { lineRuns ->
                        out.add(PdfMarkdownLine(lineRuns, hSize, hSize * 1.34f))
                    }
                }
                is MarkdownBlock.BulletItem -> {
                    val indent = 14f
                    val wrapped = wrapMarkdownRuns(block.runs, font, baseFontSize, (maxWidth - indent).coerceAtLeast(36f))
                    wrapped.forEachIndexed { idx, lineRuns ->
                        out.add(
                            PdfMarkdownLine(
                                runs = lineRuns,
                                fontSize = baseFontSize,
                                leading = baseFontSize * 1.38f,
                                indentX = indent,
                                prefixLabel = if (idx == 0) "•" else null
                            )
                        )
                    }
                }
                is MarkdownBlock.NumberedItem -> {
                    val prefixW = measureFontWidth(block.number + " ", font, baseFontSize)
                    val indent = maxOf(18f, prefixW + 4f)
                    val wrapped = wrapMarkdownRuns(block.runs, font, baseFontSize, (maxWidth - indent).coerceAtLeast(36f))
                    wrapped.forEachIndexed { idx, lineRuns ->
                        out.add(
                            PdfMarkdownLine(
                                runs = lineRuns,
                                fontSize = baseFontSize,
                                leading = baseFontSize * 1.38f,
                                indentX = indent,
                                prefixLabel = if (idx == 0) block.number else null
                            )
                        )
                    }
                }
                is MarkdownBlock.BlockQuote -> {
                    val indent = 12f
                    val italicRuns = block.runs.map { it.copy(italic = true) }
                    val wrapped = wrapMarkdownRuns(italicRuns, font, baseFontSize, (maxWidth - indent - 4f).coerceAtLeast(36f))
                    wrapped.forEach { lineRuns ->
                        out.add(
                            PdfMarkdownLine(
                                runs = lineRuns,
                                fontSize = baseFontSize,
                                leading = baseFontSize * 1.38f,
                                indentX = indent,
                                isQuoteBar = true
                            )
                        )
                    }
                }
                is MarkdownBlock.Paragraph -> {
                    val wrapped = wrapMarkdownRuns(block.runs, font, baseFontSize, maxWidth)
                    wrapped.forEach { lineRuns ->
                        out.add(PdfMarkdownLine(lineRuns, baseFontSize, baseFontSize * 1.38f))
                    }
                }
            }
        }
        return out
    }

    private fun wrapMarkdownRuns(
        runs: List<MarkdownRun>,
        font: PDFont,
        fontSize: Float,
        maxWidth: Float
    ): List<List<MarkdownRun>> {
        val lines = mutableListOf<List<MarkdownRun>>()
        var currentLine = mutableListOf<MarkdownRun>()
        var currentW = 0f

        fun appendPiece(template: MarkdownRun, piece: String) {
            val prev = currentLine.lastOrNull()
            if (prev != null &&
                prev.bold == template.bold &&
                prev.italic == template.italic &&
                prev.underline == template.underline &&
                prev.strikethrough == template.strikethrough &&
                prev.code == template.code
            ) {
                currentLine[currentLine.lastIndex] = prev.copy(text = prev.text + piece)
            } else {
                currentLine.add(template.copy(text = piece))
            }
        }

        fun flushLine() {
            if (currentLine.isNotEmpty()) {
                val last = currentLine.last()
                val trimmed = last.text.trimEnd()
                if (trimmed.isEmpty()) currentLine.removeAt(currentLine.lastIndex)
                else currentLine[currentLine.lastIndex] = last.copy(text = trimmed)
            }
            lines.add(currentLine)
            currentLine = mutableListOf()
            currentW = 0f
        }

        for (run in runs) {
            if (run.text.isEmpty()) continue
            val tokens = tokenizePreservingWhitespace(run.text)
            for (token in tokens) {
                val isSpace = token.isBlank()
                if (isSpace && currentLine.isEmpty()) continue
                val tw = measureFontWidth(token, font, fontSize)
                if (!isSpace && currentW + tw > maxWidth && currentLine.isNotEmpty()) {
                    flushLine()
                }
                appendPiece(run, token)
                currentW += tw
            }
        }
        if (currentLine.isNotEmpty() || lines.isEmpty()) {
            flushLine()
        }
        return lines
    }

    private fun tokenizePreservingWhitespace(text: String): List<String> {
        val out = mutableListOf<String>()
        var i = 0
        while (i < text.length) {
            val start = i
            val isWs = text[i].isWhitespace()
            while (i < text.length && text[i].isWhitespace() == isWs) {
                i++
            }
            out.add(text.substring(start, i))
        }
        return out
    }

    private fun renderMarkdownPdfLine(
        cs: PDPageContentStream,
        line: PdfMarkdownLine,
        boxLeft: Float,
        maxWidth: Float,
        pageW: Float,
        baselineY: Float,
        font: PDFont,
        colorRgb: Triple<Int, Int, Int>,
        align: TextAlignMode,
        baseBold: Boolean,
        baseItalic: Boolean,
        baseUnderline: Boolean,
        baseStrikethrough: Boolean
    ) {
        val (r, g, b) = colorRgb
        if (line.isSpacer) return

        if (line.isDivider) {
            cs.setStrokingColor(r, g, b)
            cs.setLineWidth(0.8f)
            val divY = baselineY + line.fontSize * 0.28f
            cs.moveTo(boxLeft.coerceIn(4f, pageW - 8f), divY)
            cs.lineTo((boxLeft + maxWidth).coerceIn(4f, pageW - 4f), divY)
            cs.stroke()
            return
        }

        if (line.isQuoteBar) {
            cs.setStrokingColor(232, 25, 60)
            cs.setLineWidth(2.0f)
            val barX = (boxLeft + 3f).coerceIn(4f, pageW - 4f)
            cs.moveTo(barX, baselineY - line.fontSize * 0.22f)
            cs.lineTo(barX, baselineY + line.fontSize * 0.88f)
            cs.stroke()
        }

        if (!line.prefixLabel.isNullOrEmpty()) {
            cs.setNonStrokingColor(r, g, b)
            cs.setStrokingColor(r, g, b)
            cs.setRenderingMode(RenderingMode.FILL_STROKE)
            cs.setLineWidth(0.35f)
            cs.beginText()
            cs.setFont(font, line.fontSize)
            cs.newLineAtOffset((boxLeft + 1f).coerceIn(4f, pageW - 8f), baselineY)
            cs.showText(sanitizeForFont(line.prefixLabel, font))
            cs.endText()
        }

        val totalRunWidth = line.runs.sumOf { measureFontWidth(it.text, font, line.fontSize).toDouble() }.toFloat()
        val availWidth = (maxWidth - line.indentX).coerceAtLeast(16f)
        var cursorX = when (align) {
            TextAlignMode.START -> boxLeft + line.indentX
            TextAlignMode.CENTER -> boxLeft + line.indentX + ((availWidth - totalRunWidth) * 0.5f).coerceAtLeast(0f)
            TextAlignMode.END -> boxLeft + line.indentX + (availWidth - totalRunWidth).coerceAtLeast(0f)
        }.coerceIn(4f, (pageW - 8f).coerceAtLeast(4f))

        for (run in line.runs) {
            val safe = sanitizeForFont(run.text, font)
            if (safe.isEmpty()) continue
            val runW = measureFontWidth(safe, font, line.fontSize)
            val effBold = baseBold || run.bold
            val effItalic = baseItalic || run.italic
            val effUnderline = baseUnderline || run.underline
            val effStrike = baseStrikethrough || run.strikethrough

            if (run.code) {
                cs.saveGraphicsState()
                cs.setNonStrokingColor(236, 240, 246)
                cs.addRect(
                    cursorX - 1f,
                    baselineY - line.fontSize * 0.22f,
                    (runW + 2f).coerceAtMost((pageW - cursorX).coerceAtLeast(2f)),
                    line.fontSize * 1.12f
                )
                cs.fill()
                cs.restoreGraphicsState()
            }

            cs.setNonStrokingColor(r, g, b)
            cs.setStrokingColor(r, g, b)
            if (effBold) {
                cs.setRenderingMode(RenderingMode.FILL_STROKE)
                cs.setLineWidth((line.fontSize * 0.036f).coerceIn(0.25f, 1.4f))
            } else {
                cs.setRenderingMode(RenderingMode.FILL)
            }

            cs.beginText()
            cs.setFont(font, line.fontSize)
            if (effItalic) {
                cs.setTextMatrix(Matrix(1f, 0f, 0.22f, 1f, cursorX, baselineY))
            } else {
                cs.newLineAtOffset(cursorX, baselineY)
            }
            cs.showText(safe)
            cs.endText()

            if (effUnderline && safe.isNotBlank()) {
                cs.setLineWidth((line.fontSize * 0.06f).coerceIn(0.65f, 2.2f))
                cs.moveTo(cursorX, baselineY - 2f)
                cs.lineTo((cursorX + runW).coerceAtMost(pageW - 4f), baselineY - 2f)
                cs.stroke()
            }

            if (effStrike && safe.isNotBlank()) {
                val strikeY = baselineY + line.fontSize * 0.28f
                cs.setLineWidth((line.fontSize * 0.065f).coerceIn(0.7f, 2.2f))
                cs.moveTo(cursorX, strikeY)
                cs.lineTo((cursorX + runW).coerceAtMost(pageW - 4f), strikeY)
                cs.stroke()
            }

            cursorX += runW
        }
    }

    private fun addRedaction(
        doc: PDDocument,
        page: PDPage,
        pw: Float,
        ph: Float,
        redaction: StagedAnnotation.Redaction
    ) {
        val pdRect = normRectToPdRect(redaction.rect, pw, ph)
        val r = ((redaction.colorArgb shr 16) and 0xFF).toInt()
        val g = ((redaction.colorArgb shr 8) and 0xFF).toInt()
        val b = (redaction.colorArgb and 0xFF).toInt()
        PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true).use { cs ->
            cs.setNonStrokingColor(r, g, b)
            cs.addRect(pdRect.lowerLeftX, pdRect.lowerLeftY, pdRect.width, pdRect.height)
            cs.fill()
        }
    }

    private fun addStamp(
        doc: PDDocument,
        page: PDPage,
        pw: Float,
        ph: Float,
        stamp: StagedAnnotation.Stamp,
        font: PDFont
    ) {
        val pdRect = normRectToPdRect(stamp.rect, pw, ph)
        val r = ((stamp.colorArgb shr 16) and 0xFF).toInt()
        val g = ((stamp.colorArgb shr 8) and 0xFF).toInt()
        val b = (stamp.colorArgb and 0xFF).toInt()
        val label = sanitizeForFont(stamp.label.uppercase().trim().ifEmpty { stamp.preset.defaultLabel }, font)

        val stampAlpha = stamp.opacity.coerceIn(0.08f, 1f)
        PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true).use { cs ->
            cs.saveGraphicsState()
            val gs = PDExtendedGraphicsState().apply { nonStrokingAlphaConstant = (0.14f * stampAlpha).coerceIn(0.02f, 0.25f) }
            cs.setGraphicsStateParameters(gs)
            cs.setNonStrokingColor(r, g, b)
            cs.addRect(pdRect.lowerLeftX, pdRect.lowerLeftY, pdRect.width, pdRect.height)
            cs.fill()
            cs.restoreGraphicsState()

            if (stampAlpha < 0.99f) {
                val fgGs = PDExtendedGraphicsState().apply {
                    nonStrokingAlphaConstant = stampAlpha
                    strokingAlphaConstant = stampAlpha
                }
                cs.setGraphicsStateParameters(fgGs)
            }
            cs.setStrokingColor(r, g, b)
            cs.setLineWidth(2f)
            cs.addRect(pdRect.lowerLeftX, pdRect.lowerLeftY, pdRect.width, pdRect.height)
            cs.stroke()

            val targetSize = (pdRect.height * 0.44f).coerceIn(9f, 24f)
            val rawW = try {
                font.getStringWidth(label) / 1000f * targetSize
            } catch (_: Throwable) {
                label.length * targetSize * 0.6f
            }
            val scaleDown = if (rawW > pdRect.width * 0.86f && rawW > 1f) {
                (pdRect.width * 0.86f) / rawW
            } else {
                1f
            }
            val finalSize = (targetSize * scaleDown).coerceAtLeast(7f)
            val finalW = try {
                font.getStringWidth(label) / 1000f * finalSize
            } catch (_: Throwable) {
                label.length * finalSize * 0.6f
            }
            val textX = pdRect.lowerLeftX + ((pdRect.width - finalW) * 0.5f).coerceAtLeast(4f)
            val textY = pdRect.lowerLeftY + (pdRect.height - finalSize * 0.72f) * 0.5f

            cs.setNonStrokingColor(r, g, b)
            cs.setStrokingColor(r, g, b)
            cs.setRenderingMode(RenderingMode.FILL_STROKE)
            cs.setLineWidth(0.55f)
            cs.beginText()
            cs.setFont(font, finalSize)
            cs.newLineAtOffset(textX, textY)
            cs.showText(label)
            cs.endText()
        }

        val ann = PDAnnotationMarkup().apply {
            cosObject.setName(COSName.SUBTYPE, "Stamp")
            rectangle = pdRect
            contents = label
            color = toPdColor(stamp.colorArgb)
        }
        page.annotations.add(ann)
    }

    private fun addStickyNote(
        doc: PDDocument,
        page: PDPage,
        pw: Float,
        ph: Float,
        note: StagedAnnotation.StickyNote,
        font: PDFont
    ) {
        val pdRect = normRectToPdRect(note.rect, pw, ph)
        val boxW = pdRect.width.coerceIn(96f, pw * 0.45f)
        val boxH = pdRect.height.coerceIn(44f, ph * 0.35f)
        val boxX = pdRect.lowerLeftX.coerceIn(8f, (pw - boxW - 8f).coerceAtLeast(8f))
        val boxY = (pdRect.upperRightY - boxH).coerceIn(8f, (ph - boxH - 8f).coerceAtLeast(8f))

        val fontSize = 10f
        val lineHeight = 13f
        val pad = 7f
        val lines = wrapAnnotationLines(note.text, font, fontSize, (boxW - pad * 2f).coerceAtLeast(24f))

        PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true).use { cs ->
            cs.setNonStrokingColor(255, 243, 168)
            cs.addRect(boxX, boxY, boxW, boxH)
            cs.fill()

            cs.setStrokingColor(232, 196, 76)
            cs.setLineWidth(1.2f)
            cs.addRect(boxX, boxY, boxW, boxH)
            cs.stroke()

            cs.setNonStrokingColor(26, 26, 31)
            var baselineY = boxY + boxH - pad - fontSize
            for (line in lines) {
                if (baselineY < boxY + 4f) break
                cs.beginText()
                cs.setFont(font, fontSize)
                cs.newLineAtOffset(boxX + pad, baselineY)
                cs.showText(sanitizeForFont(line, font))
                cs.endText()
                baselineY -= lineHeight
            }
        }

        val ann = PDAnnotationText().apply {
            rectangle = PDRectangle(boxX, boxY, boxW, boxH)
            contents = note.text
            color = toPdColor(0xFFFFE27A)
            name = PDAnnotationText.NAME_NOTE
        }
        page.annotations.add(ann)
    }

    private fun wrapAnnotationLines(
        text: String,
        font: PDFont,
        fontSize: Float,
        maxWidth: Float
    ): List<String> {
        val result = mutableListOf<String>()
        val rawParagraphs = text.split("\r\n", "\n", "\r")
        for (para in rawParagraphs) {
            if (para.isBlank()) {
                result.add("")
                continue
            }
            val words = para.trim().split(Regex("\\s+"))
            var current = StringBuilder()
            for (word in words) {
                val candidate = if (current.isEmpty()) word else "$current $word"
                val w = try {
                    font.getStringWidth(sanitizeForFont(candidate, font)) / 1000f * fontSize
                } catch (_: Throwable) {
                    candidate.length * fontSize * 0.55f
                }
                if (w <= maxWidth || current.isEmpty()) {
                    current = StringBuilder(candidate)
                } else {
                    result.add(current.toString())
                    current = StringBuilder(word)
                }
            }
            if (current.isNotEmpty()) result.add(current.toString())
        }
        return result.ifEmpty { listOf("") }
    }

    private fun sanitizeForFont(text: String, font: PDFont): String {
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

    private fun drawImageIntoPage(
        doc: PDDocument,
        page: PDPage,
        pw: Float,
        ph: Float,
        img: StagedAnnotation.EmbeddedImage
    ) {
        val uri = Uri.parse(img.imageUri)
        val bitmap = BitmapDecodeUtils.decodeSampledBitmap(context, uri, maxDimPx = 1920) ?: return
        try {
            val pdImage: PDImageXObject = LosslessFactory.createFromImage(doc, bitmap)
            val pdRect = normRectToPdRect(img.rect, pw, ph)
            val imgAlpha = img.opacity.coerceIn(0.08f, 1f)
            PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true).use { cs ->
                if (imgAlpha < 0.99f) {
                    val gs = PDExtendedGraphicsState().apply { nonStrokingAlphaConstant = imgAlpha }
                    cs.setGraphicsStateParameters(gs)
                }
                cs.drawImage(pdImage, pdRect.lowerLeftX, pdRect.lowerLeftY, pdRect.width, pdRect.height)
            }
        } finally {
            bitmap.recycle()
        }
    }

    suspend fun mergePdfs(
        sourceUris: List<String>,
        outputName: String,
        onProgress: (Float) -> Unit
    ): ToolResult = withContext(Dispatchers.IO) {
        try {
            PdfBoxInitializer.ensureInitialized(context)
            if (sourceUris.size < 2) return@withContext ToolResult.Failure(AppError.Unsupported)
            val outFile = File(exportsDir(), ensurePdfName(outputName))
            val merger = PDFMergerUtility()
            val tempSources = mutableListOf<File>()
            try {
                sourceUris.forEachIndexed { idx, uriStr ->
                    coroutineContext.ensureActive()
                    val temp = File.createTempFile("merge_src_${idx}_", ".pdf", context.cacheDir)
                    context.contentResolver.openInputStream(Uri.parse(uriStr))?.use { inp ->
                        temp.outputStream().use { out -> inp.copyTo(out) }
                    } ?: return@withContext ToolResult.Failure(AppError.NotFound)
                    tempSources.add(temp)
                    merger.addSource(temp)
                    onProgress((idx + 1).toFloat() / (sourceUris.size + 1).toFloat())
                }
                val mergedTemp = File.createTempFile("merged_", ".pdf", context.cacheDir)
                try {
                    merger.destinationFileName = mergedTemp.absolutePath
                    merger.mergeDocuments(MemoryUsageSetting.setupTempFileOnly())
                    PDDocument.load(mergedTemp, MemoryUsageSetting.setupTempFileOnly()).use { verified ->
                        if (verified.numberOfPages <= 0) throw IOException("Empty merge")
                    }
                    mergedTemp.copyTo(outFile, overwrite = true)
                } finally {
                    mergedTemp.delete()
                }
                onProgress(1f)
                ToolResult.Success(
                    outputUris = listOf(Uri.fromFile(outFile).toString()),
                    summary = "Merged ${sourceUris.size} files into ${outFile.name} (${Formatters.formatFileSizeRaw(outFile.length())})."
                )
            } finally {
                tempSources.forEach { it.delete() }
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            AppLogger.e("Merge failed", t)
            ToolResult.Failure(mapThrowable(t))
        }
    }

    suspend fun splitPdf(
        sourceUri: String,
        rangesText: String?,
        oneFilePerPage: Boolean,
        outputTreeUri: Uri?,
        onProgress: (Float) -> Unit
    ): ToolResult = withContext(Dispatchers.IO) {
        try {
            loadPdf(sourceUri).use { sourceDoc ->
                val total = sourceDoc.numberOfPages
                if (total <= 0) return@withContext ToolResult.Failure(AppError.Corrupted)

                val outUris = mutableListOf<String>()
                if (oneFilePerPage) {
                    val treeDir = outputTreeUri?.let { DocumentFile.fromTreeUri(context, it) }
                    for (i in 0 until total) {
                        coroutineContext.ensureActive()
                        PDDocument().use { single ->
                            single.importPage(sourceDoc.getPage(i))
                            val name = "Page_${i + 1}.pdf"
                            if (treeDir != null) {
                                val docFile = treeDir.createFile("application/pdf", name)
                                    ?: throw IOException("Cannot create file in folder")
                                validateAndCopyToUri(single, docFile.uri)
                                outUris.add(docFile.uri.toString())
                            } else {
                                val outFile = File(exportsDir(), name)
                                validateAndSaveToFile(single, outFile)
                                outUris.add(Uri.fromFile(outFile).toString())
                            }
                        }
                        onProgress((i + 1).toFloat() / total.toFloat())
                    }
                    ToolResult.Success(
                        outputUris = outUris,
                        summary = "Split into $total separate PDF files."
                    )
                } else {
                    val indices = Formatters.parsePageRanges(rangesText.orEmpty(), total)
                        ?: return@withContext ToolResult.Failure(AppError.Unsupported)
                    PDDocument().use { extracted ->
                        indices.forEachIndexed { step, pageIdx ->
                            coroutineContext.ensureActive()
                            extracted.importPage(sourceDoc.getPage(pageIdx))
                            onProgress((step + 1).toFloat() / indices.size.toFloat())
                        }
                        val outFile = File(exportsDir(), "Extracted_${System.currentTimeMillis() % 10000}.pdf")
                        validateAndSaveToFile(extracted, outFile)
                        outUris.add(Uri.fromFile(outFile).toString())
                        ToolResult.Success(
                            outputUris = outUris,
                            summary = "Extracted ${indices.size} pages into ${outFile.name}."
                        )
                    }
                }
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            AppLogger.e("Split failed", t)
            ToolResult.Failure(mapThrowable(t))
        }
    }

    suspend fun compressPdf(
        sourceUri: String,
        level: CompressionLevel,
        outputName: String,
        onProgress: (Float) -> Unit
    ): ToolResult = withContext(Dispatchers.IO) {
        try {
            val originalSize = readUriSize(Uri.parse(sourceUri))
            val outFile = File(exportsDir(), ensurePdfName(outputName))
            loadPdf(sourceUri).use { doc ->
                val totalPages = doc.numberOfPages.coerceAtLeast(1)
                if (level != CompressionLevel.HIGH) {
                    val jpegQuality = if (level == CompressionLevel.MEDIUM) 0.70f else 0.45f
                    for (i in 0 until doc.numberOfPages) {
                        coroutineContext.ensureActive()
                        val page = doc.getPage(i)
                        val resources = page.resources
                        if (resources != null) {
                            for (name in resources.xObjectNames) {
                                val xObject = try { resources.getXObject(name) } catch (_: Throwable) { null }
                                if (xObject is PDImageXObject) {
                                    try {
                                        val bmp = xObject.image
                                        if (bmp != null) {
                                            val reencoded = JPEGFactory.createFromImage(doc, bmp, jpegQuality)
                                            resources.put(name, reencoded)
                                        }
                                    } catch (_: Throwable) {
                                        // Skip non-reencodable image XObjects
                                    }
                                }
                            }
                        }
                        onProgress((i + 1).toFloat() / totalPages.toFloat())
                    }
                } else {
                    onProgress(0.6f)
                }
                validateAndSaveToFile(doc, outFile)
                onProgress(1f)
            }
            val newSize = outFile.length()
            val alreadyOptimized = originalSize > 0L && newSize >= originalSize
            val summary = if (alreadyOptimized) {
                "Original: ${Formatters.formatFileSizeRaw(originalSize)} • Output: ${Formatters.formatFileSizeRaw(newSize)}"
            } else {
                "Compressed from ${Formatters.formatFileSizeRaw(originalSize)} to ${Formatters.formatFileSizeRaw(newSize)}."
            }
            ToolResult.Success(
                outputUris = listOf(Uri.fromFile(outFile).toString()),
                summary = summary,
                alreadyOptimized = alreadyOptimized
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            AppLogger.e("Compress failed", t)
            ToolResult.Failure(mapThrowable(t))
        }
    }

    suspend fun protectPdf(
        sourceUri: String,
        password: String,
        outputName: String
    ): ToolResult = withContext(Dispatchers.IO) {
        try {
            val outFile = File(exportsDir(), ensurePdfName(outputName))
            loadPdf(sourceUri).use { doc ->
                val ap = AccessPermission()
                val policy = StandardProtectionPolicy(password, password, ap).apply {
                    encryptionKeyLength = 256
                    permissions = ap
                }
                doc.protect(policy)
                val temp = File.createTempFile("prot_", ".pdf", context.cacheDir)
                try {
                    doc.save(temp)
                    PDDocument.load(temp, password, MemoryUsageSetting.setupTempFileOnly()).use { verified ->
                        if (verified.numberOfPages <= 0) throw IOException("Empty protected PDF")
                    }
                    temp.copyTo(outFile, overwrite = true)
                } finally {
                    temp.delete()
                }
            }
            ToolResult.Success(
                outputUris = listOf(Uri.fromFile(outFile).toString()),
                summary = "Protected ${outFile.name} with AES-256 encryption."
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            AppLogger.e("Protect failed", t)
            ToolResult.Failure(mapThrowable(t))
        }
    }

    suspend fun unlockPdf(
        sourceUri: String,
        password: String,
        outputName: String
    ): ToolResult = withContext(Dispatchers.IO) {
        try {
            val outFile = File(exportsDir(), ensurePdfName(outputName))
            loadPdf(sourceUri, explicitPassword = password).use { doc ->
                doc.isAllSecurityToBeRemoved = true
                validateAndSaveToFile(doc, outFile)
            }
            ToolResult.Success(
                outputUris = listOf(Uri.fromFile(outFile).toString()),
                summary = "Saved unlocked copy as ${outFile.name}."
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (inv: InvalidPasswordException) {
            ToolResult.Failure(AppError.WrongPassword(attemptsLeft = -1))
        } catch (t: Throwable) {
            AppLogger.e("Unlock failed", t)
            ToolResult.Failure(mapThrowable(t))
        }
    }

    suspend fun rotatePdf(
        sourceUri: String,
        angleDelta: Int,
        rangesText: String?,
        outputName: String,
        onProgress: (Float) -> Unit
    ): ToolResult = withContext(Dispatchers.IO) {
        try {
            val outFile = File(exportsDir(), ensurePdfName(outputName))
            loadPdf(sourceUri).use { doc ->
                val total = doc.numberOfPages
                val targetIndices = if (rangesText.isNullOrBlank()) {
                    (0 until total).toList()
                } else {
                    Formatters.parsePageRanges(rangesText, total)
                        ?: return@withContext ToolResult.Failure(AppError.Unsupported)
                }
                targetIndices.forEachIndexed { idx, pageIdx ->
                    coroutineContext.ensureActive()
                    val page = doc.getPage(pageIdx)
                    page.rotation = Formatters.normalizeRotation(page.rotation, angleDelta)
                    onProgress((idx + 1).toFloat() / targetIndices.size.coerceAtLeast(1).toFloat())
                }
                validateAndSaveToFile(doc, outFile)
                ToolResult.Success(
                    outputUris = listOf(Uri.fromFile(outFile).toString()),
                    summary = "Rotated ${targetIndices.size} pages by ${angleDelta}° into ${outFile.name}."
                )
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            AppLogger.e("Rotate failed", t)
            ToolResult.Failure(mapThrowable(t))
        }
    }

    suspend fun pdfToImages(
        sourceUri: String,
        format: ImageExportFormat,
        dpi: Int,
        outputTreeUri: Uri?,
        onProgress: (Float) -> Unit
    ): ToolResult = withContext(Dispatchers.IO) {
        var tempDecrypted: File? = null
        try {
            val savedPassword = passwordStore.get(sourceUri)
            val pfd = if (savedPassword != null) {
                val temp = File.createTempFile("sawlim_imgdec_", ".pdf", context.cacheDir)
                tempDecrypted = temp
                loadPdf(sourceUri, explicitPassword = savedPassword).use { doc ->
                    doc.isAllSecurityToBeRemoved = true
                    doc.save(temp)
                }
                ParcelFileDescriptor.open(temp, ParcelFileDescriptor.MODE_READ_ONLY)
            } else {
                val uri = Uri.parse(sourceUri)
                context.contentResolver.openFileDescriptor(uri, "r")
                    ?: return@withContext ToolResult.Failure(AppError.NotFound)
            }
            val outUris = mutableListOf<String>()
            val treeDir = outputTreeUri?.let { DocumentFile.fromTreeUri(context, it) }
            pfd.use { fd ->
                PdfRenderer(fd).use { renderer ->
                    val count = renderer.pageCount
                    if (count <= 0) return@withContext ToolResult.Failure(AppError.Corrupted)
                    val scale = dpi / 72f
                    for (i in 0 until count) {
                        coroutineContext.ensureActive()
                        renderer.openPage(i).use { page ->
                            val aspect = (page.height.toFloat() / page.width.coerceAtLeast(1).toFloat()).coerceIn(0.1f, 10f)
                            val maxDim = 3200
                            var w = (page.width * scale).toInt().coerceIn(100, maxDim)
                            var h = (w * aspect).toInt().coerceIn(100, maxDim)
                            if (h > maxDim) {
                                h = maxDim
                                w = (h / aspect).toInt().coerceAtLeast(100)
                            }
                            val bmp = try {
                                Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                            } catch (_: OutOfMemoryError) {
                                Bitmap.createBitmap((w / 2).coerceAtLeast(100), (h / 2).coerceAtLeast(100), Bitmap.Config.ARGB_8888)
                            }
                            try {
                                android.graphics.Canvas(bmp).drawColor(android.graphics.Color.WHITE)
                                page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                val fileName = "Page_${i + 1}.${format.extension}"
                                val compressFmt = if (format == ImageExportFormat.PNG) {
                                    Bitmap.CompressFormat.PNG
                                } else {
                                    Bitmap.CompressFormat.JPEG
                                }
                                if (treeDir != null) {
                                    val docFile = treeDir.createFile(format.mimeType, fileName)
                                        ?: throw IOException("Cannot create image file")
                                    context.contentResolver.openOutputStream(docFile.uri)?.use { os ->
                                        bmp.compress(compressFmt, 92, os)
                                    }
                                    outUris.add(docFile.uri.toString())
                                } else {
                                    val outFile = File(exportsDir(), fileName)
                                    outFile.outputStream().use { os ->
                                        bmp.compress(compressFmt, 92, os)
                                    }
                                    outUris.add(Uri.fromFile(outFile).toString())
                                }
                            } finally {
                                bmp.recycle()
                            }
                        }
                        onProgress((i + 1).toFloat() / count.toFloat())
                    }
                    ToolResult.Success(
                        outputUris = outUris,
                        summary = "Exported $count ${format.extension.uppercase()} images at $dpi DPI."
                    )
                }
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: SecurityException) {
            ToolResult.Failure(AppError.PasswordRequired)
        } catch (t: Throwable) {
            AppLogger.e("PDF to images failed", t)
            ToolResult.Failure(mapThrowable(t))
        } finally {
            tempDecrypted?.delete()
        }
    }

    suspend fun imagesToPdf(
        imageUris: List<String>,
        fitA4: Boolean,
        outputName: String,
        onProgress: (Float) -> Unit
    ): ToolResult = withContext(Dispatchers.IO) {
        try {
            if (imageUris.isEmpty()) return@withContext ToolResult.Failure(AppError.Unsupported)
            val outFile = File(exportsDir(), ensurePdfName(outputName))
            val pdfDoc = PdfDocument()
            try {
                imageUris.forEachIndexed { idx, uriStr ->
                    coroutineContext.ensureActive()
                    val bmp = BitmapDecodeUtils.decodeSampledBitmap(
                        context = context,
                        uri = Uri.parse(uriStr),
                        maxDimPx = 2048
                    ) ?: throw IOException("Cannot decode image")
                    try {
                        val pageWidth = if (fitA4) 595 else bmp.width.coerceAtLeast(72)
                        val pageHeight = if (fitA4) 842 else bmp.height.coerceAtLeast(72)
                        val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, idx + 1).create()
                        val page = pdfDoc.startPage(pageInfo)
                        val canvas = page.canvas
                        canvas.drawColor(android.graphics.Color.WHITE)
                        if (fitA4) {
                            val scale = minOf(
                                (pageWidth - 40f) / bmp.width.toFloat(),
                                (pageHeight - 40f) / bmp.height.toFloat()
                            )
                            val drawW = bmp.width * scale
                            val drawH = bmp.height * scale
                            val left = (pageWidth - drawW) / 2f
                            val top = (pageHeight - drawH) / 2f
                            val dst = android.graphics.RectF(left, top, left + drawW, top + drawH)
                            canvas.drawBitmap(bmp, null, dst, null)
                        } else {
                            canvas.drawBitmap(bmp, 0f, 0f, null)
                        }
                        pdfDoc.finishPage(page)
                    } finally {
                        bmp.recycle()
                    }
                    onProgress((idx + 1).toFloat() / imageUris.size.toFloat())
                }
                outFile.outputStream().use { pdfDoc.writeTo(it) }
            } finally {
                pdfDoc.close()
            }
            ToolResult.Success(
                outputUris = listOf(Uri.fromFile(outFile).toString()),
                summary = "Converted ${imageUris.size} images into ${outFile.name}."
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            AppLogger.e("Images to PDF failed", t)
            ToolResult.Failure(mapThrowable(t))
        }
    }

    suspend fun pdfToWord(
        sourceUri: String,
        outputName: String,
        onProgress: (Float) -> Unit
    ): ToolResult = withContext(Dispatchers.IO) {
        try {
            val safeBase = sanitizeFileName(outputName, fallback = "Converted")
            val cleanName = if (safeBase.lowercase().endsWith(".docx")) safeBase else "$safeBase.docx"
            val outFile = File(exportsDir(), cleanName)
            val extractedText = loadPdf(sourceUri).use { doc ->
                onProgress(0.4f)
                PDFTextStripper().getText(doc)
            }
            val paragraphs = extractedText.split(Regex("\\r?\\n\\s*\\r?\\n"))
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .ifEmpty { listOf("(No selectable text found in this PDF)") }

            writeMinimalDocx(paragraphs, outFile)
            onProgress(1f)
            ToolResult.Success(
                outputUris = listOf(Uri.fromFile(outFile).toString()),
                summary = "Basic text export created ${outFile.name} (${paragraphs.size} paragraphs).",
                isBasicConversion = true
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            AppLogger.e("PDF to Word failed", t)
            ToolResult.Failure(mapThrowable(t))
        }
    }

    private fun writeMinimalDocx(paragraphs: List<String>, outFile: File) {
        val contentTypes = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>
</Types>"""

        val rels = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/>
</Relationships>"""

        val bodyXml = buildString {
            for (para in paragraphs) {
                val escaped = para
                    .replace("&", "&amp;")
                    .replace("<", "&lt;")
                    .replace(">", "&gt;")
                append("<w:p><w:r><w:t xml:space=\"preserve\">")
                append(escaped)
                append("</w:t></w:r></w:p>")
            }
        }
        val docXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
  <w:body>
    $bodyXml
    <w:sectPr/>
  </w:body>
</w:document>"""

        ZipOutputStream(outFile.outputStream()).use { zos ->
            zos.putNextEntry(ZipEntry("[Content_Types].xml"))
            zos.write(contentTypes.toByteArray(Charsets.UTF_8))
            zos.closeEntry()

            zos.putNextEntry(ZipEntry("_rels/.rels"))
            zos.write(rels.toByteArray(Charsets.UTF_8))
            zos.closeEntry()

            zos.putNextEntry(ZipEntry("word/document.xml"))
            zos.write(docXml.toByteArray(Charsets.UTF_8))
            zos.closeEntry()
        }
    }

    private fun readUriSize(uri: Uri): Long {
        return try {
            context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length.coerceAtLeast(0L) } ?: 0L
        } catch (_: Throwable) {
            0L
        }
    }

    private fun sanitizeFileName(raw: String, fallback: String): String {
        val cleaned = raw.trim()
            .replace(Regex("[/\\\\:*?\"<>|\\u0000-\\u001F]"), "_")
            .trim('.', ' ')
        return cleaned.ifEmpty { fallback }
    }

    private fun ensurePdfName(name: String): String {
        val sanitized = sanitizeFileName(name, fallback = "Output")
        return if (sanitized.lowercase().endsWith(".pdf")) sanitized else "$sanitized.pdf"
    }

    private fun mapThrowable(t: Throwable): AppError {
        val msg = t.message.orEmpty().lowercase()
        return when {
            t is InvalidPasswordException -> AppError.PasswordRequired
            t is SecurityException -> AppError.PermissionRevoked
            t is OutOfMemoryError -> AppError.OutOfMemory
            msg.contains("enospc") || msg.contains("no space") -> AppError.DiskFull
            msg.contains("not found") || msg.contains("enoent") -> AppError.NotFound
            else -> AppError.Corrupted
        }
    }
}
