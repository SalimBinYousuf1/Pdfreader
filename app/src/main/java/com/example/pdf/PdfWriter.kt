package com.example.pdf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.documentfile.provider.DocumentFile
import com.example.R
import com.example.domain.error.AppError
import com.example.domain.model.CompressionLevel
import com.example.domain.model.ImageExportFormat
import com.example.domain.model.NormRect
import com.example.domain.model.ShapeKind
import com.example.domain.model.StagedAnnotation
import com.example.domain.model.ToolResult
import com.example.util.AppLogger
import com.example.util.Formatters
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
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationLine
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationMarkup
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationSquareCircle
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationText
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationTextMarkup
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.text.TextPosition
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

data class PdfTextSpan(
    val text: String,
    val rect: NormRect
)

class PdfWriter(
    private val context: Context,
    private val passwordStore: PdfPasswordStore
) {

    private fun exportsDir(): File = File(context.filesDir, "exports").apply { mkdirs() }

    private fun loadPdf(uriString: String, explicitPassword: String? = null): PDDocument {
        val uri = Uri.parse(uriString)
        val pass = explicitPassword ?: passwordStore.get(uriString)
        val stream = context.contentResolver.openInputStream(uri)
            ?: throw IOException("Unable to open stream")
        return stream.use {
            if (pass != null) PDDocument.load(it, pass) else PDDocument.load(it)
        }
    }

    private fun validateAndSaveToFile(doc: PDDocument, targetFile: File) {
        val tempFile = File.createTempFile("sawlim_tmp_", ".pdf", context.cacheDir)
        try {
            doc.save(tempFile)
            // Validate by re-opening with PDFBox
            PDDocument.load(tempFile).use { verified ->
                if (verified.numberOfPages <= 0) {
                    throw IOException("Validated PDF has zero pages")
                }
            }
            tempFile.copyTo(targetFile, overwrite = true)
        } finally {
            tempFile.delete()
        }
    }

    private fun validateAndCopyToUri(doc: PDDocument, destinationUri: Uri, password: String? = null) {
        val tempFile = File.createTempFile("sawlim_out_", ".pdf", context.cacheDir)
        try {
            doc.save(tempFile)
            PDDocument.load(tempFile, password.orEmpty()).use { verified ->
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
                            if (maxX > minX && maxY > minY) {
                                spans.add(
                                    PdfTextSpan(
                                        text = text,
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

    suspend fun saveAnnotationsToPdf(
        sourceUriString: String,
        destinationUri: Uri?,
        annotations: List<StagedAnnotation>,
        outputFileName: String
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
                            is StagedAnnotation.Highlight -> addTextMarkup(doc, page, pw, ph, ann.rect, ann.colorArgb, PDAnnotationTextMarkup.SUB_TYPE_HIGHLIGHT)
                            is StagedAnnotation.Underline -> addTextMarkup(doc, page, pw, ph, ann.rect, ann.colorArgb, PDAnnotationTextMarkup.SUB_TYPE_UNDERLINE)
                            is StagedAnnotation.Strikeout -> addTextMarkup(doc, page, pw, ph, ann.rect, ann.colorArgb, PDAnnotationTextMarkup.SUB_TYPE_STRIKEOUT)
                            is StagedAnnotation.Shape -> addShapeAnnotation(doc, page, pw, ph, ann)
                            is StagedAnnotation.FreeText -> addFreeText(doc, page, pw, ph, ann, embeddedFont)
                            is StagedAnnotation.StickyNote -> addStickyNote(doc, page, pw, ph, ann, embeddedFont)
                            is StagedAnnotation.EmbeddedImage -> drawImageIntoPage(doc, page, pw, ph, ann)
                        }
                    }
                }

                if (destinationUri != null) {
                    validateAndCopyToUri(doc, destinationUri)
                    Result.success(destinationUri)
                } else {
                    val outFile = File(exportsDir(), ensurePdfName(outputFileName))
                    validateAndSaveToFile(doc, outFile)
                    Result.success(Uri.fromFile(outFile))
                }
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            AppLogger.e("Save annotations failed", t)
            Result.failure(t)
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
        PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true).use { cs ->
            cs.setStrokingColor(r, g, b)
            cs.setLineWidth((stroke.strokeWidthNorm * pw).coerceIn(1.5f, 12f))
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
        subType: String
    ) {
        val pdRect = normRectToPdRect(rect, pw, ph)
        val r = ((colorArgb shr 16) and 0xFF).toInt()
        val g = ((colorArgb shr 8) and 0xFF).toInt()
        val b = (colorArgb and 0xFF).toInt()

        PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true).use { cs ->
            when (subType) {
                PDAnnotationTextMarkup.SUB_TYPE_HIGHLIGHT -> {
                    val gs = PDExtendedGraphicsState().apply {
                        nonStrokingAlphaConstant = 0.38f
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

        PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true).use { cs ->
            cs.setStrokingColor(r, g, b)
            cs.setLineWidth(2.5f)
            when (shape.kind) {
                ShapeKind.RECTANGLE -> {
                    cs.addRect(pdRect.lowerLeftX, pdRect.lowerLeftY, pdRect.width, pdRect.height)
                    cs.stroke()
                }
                ShapeKind.LINE -> {
                    cs.moveTo(pdRect.lowerLeftX, pdRect.lowerLeftY)
                    cs.lineTo(pdRect.upperRightX, pdRect.upperRightY)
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
            ShapeKind.LINE -> PDAnnotationLine().apply {
                rectangle = pdRect
                color = toPdColor(shape.colorArgb)
                line = floatArrayOf(pdRect.lowerLeftX, pdRect.lowerLeftY, pdRect.upperRightX, pdRect.upperRightY)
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
        val fontSize = freeText.fontSizePt.coerceIn(8f, 48f)
        val lineHeight = fontSize * 1.3f
        val maxWidth = pdRect.width.coerceAtLeast(100f)
        val lines = wrapAnnotationLines(freeText.text, font, fontSize, maxWidth)

        PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true).use { cs ->
            cs.setNonStrokingColor(r, g, b)
            var baselineY = (pdRect.upperRightY - fontSize).coerceAtLeast(12f)
            for (line in lines) {
                if (baselineY < 8f) break
                cs.beginText()
                cs.setFont(font, fontSize)
                cs.newLineAtOffset(pdRect.lowerLeftX.coerceIn(4f, (pw - 24f).coerceAtLeast(4f)), baselineY)
                cs.showText(sanitizeForFont(line, font))
                cs.endText()
                baselineY -= lineHeight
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
        val bitmap = context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it)
        } ?: return
        try {
            val pdImage: PDImageXObject = LosslessFactory.createFromImage(doc, bitmap)
            val pdRect = normRectToPdRect(img.rect, pw, ph)
            PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true).use { cs ->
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
                    merger.mergeDocuments(MemoryUsageSetting.setupMixed(32L * 1024L * 1024L))
                    PDDocument.load(mergedTemp).use { verified ->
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
                    PDDocument.load(temp, password).use { verified ->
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
                            val w = (page.width * scale).toInt().coerceIn(100, 7200)
                            val h = (page.height * scale).toInt().coerceIn(100, 7200)
                            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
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
                    val bmp = context.contentResolver.openInputStream(Uri.parse(uriStr))?.use {
                        BitmapFactory.decodeStream(it)
                    } ?: throw IOException("Cannot decode image")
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
            val cleanName = outputName.trim().ifEmpty { "Converted" }.let {
                if (it.lowercase().endsWith(".docx")) it else "$it.docx"
            }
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

    private fun ensurePdfName(name: String): String {
        val trimmed = name.trim().ifEmpty { "Output.pdf" }
        return if (trimmed.lowercase().endsWith(".pdf")) trimmed else "$trimmed.pdf"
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
