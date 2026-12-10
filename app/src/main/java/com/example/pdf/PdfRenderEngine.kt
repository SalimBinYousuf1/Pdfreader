package com.example.pdf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import com.example.domain.error.AppError
import com.example.util.AppLogger
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.Closeable
import java.io.File
import java.util.concurrent.Executors

data class PdfPageSize(
    val widthPx: Int,
    val heightPx: Int
)

sealed interface PdfOpenResult {
    data class Opened(val pageCount: Int, val pageSizes: List<PdfPageSize>) : PdfOpenResult
    data class Failed(val error: AppError) : PdfOpenResult
}

class PdfRenderEngine(
    private val context: Context,
    private val bitmapCache: PageBitmapCache,
    private val passwordStore: PdfPasswordStore
) : Closeable {

    private val renderExecutor = Executors.newSingleThreadExecutor()
    private val renderDispatcher = renderExecutor.asCoroutineDispatcher()

    private var currentUri: String? = null
    private var fileDescriptor: ParcelFileDescriptor? = null
    private var pdfRenderer: PdfRenderer? = null
    private var decryptedTempFile: File? = null

    suspend fun open(uriString: String, password: String? = null): PdfOpenResult = withContext(renderDispatcher) {
        try {
            withTimeout(10_000L) {
                closeInternal()
                val uri = Uri.parse(uriString)
                val effectivePassword = password ?: passwordStore.get(uriString)

                val pfd = try {
                    context.contentResolver.openFileDescriptor(uri, "r")
                } catch (_: SecurityException) {
                    return@withTimeout PdfOpenResult.Failed(AppError.PermissionRevoked)
                } catch (_: Throwable) {
                    return@withTimeout PdfOpenResult.Failed(AppError.NotFound)
                } ?: return@withTimeout PdfOpenResult.Failed(AppError.NotFound)

                if (effectivePassword != null) {
                    pfd.close()
                    return@withTimeout openEncryptedWithPassword(uriString, uri, effectivePassword)
                }

                try {
                    val renderer = PdfRenderer(pfd)
                    val count = renderer.pageCount
                    if (count <= 0) {
                        renderer.close()
                        pfd.close()
                        return@withTimeout PdfOpenResult.Failed(AppError.Corrupted)
                    }
                    val sizes = readPageSizes(renderer, count)
                    fileDescriptor = pfd
                    pdfRenderer = renderer
                    currentUri = uriString
                    PdfOpenResult.Opened(count, sizes)
                } catch (sec: SecurityException) {
                    pfd.close()
                    PdfOpenResult.Failed(AppError.PasswordRequired)
                } catch (t: Throwable) {
                    pfd.close()
                    // Check if PDFBox reports encryption (some PDFs throw IOException from PdfRenderer)
                    val isEncrypted = checkIfEncrypted(uri)
                    if (isEncrypted) {
                        PdfOpenResult.Failed(AppError.PasswordRequired)
                    } else {
                        AppLogger.e("Failed to open PDF", t)
                        PdfOpenResult.Failed(AppError.Corrupted)
                    }
                }
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            AppLogger.e("PDF open timeout or error", t)
            PdfOpenResult.Failed(AppError.Corrupted)
        }
    }

    private fun openEncryptedWithPassword(
        uriString: String,
        uri: Uri,
        password: String
    ): PdfOpenResult {
        var tempFile: File? = null
        return try {
            PdfBoxInitializer.ensureInitialized(context)
            val loaded = context.contentResolver.openInputStream(uri)?.use { stream ->
                PDDocument.load(stream, password, MemoryUsageSetting.setupTempFileOnly())
            } ?: return PdfOpenResult.Failed(AppError.NotFound)

            loaded.use { doc ->
                doc.isAllSecurityToBeRemoved = true
                tempFile = File.createTempFile("sawlim_dec_", ".pdf", context.cacheDir)
                doc.save(tempFile)
            }

            val pfd = ParcelFileDescriptor.open(tempFile, ParcelFileDescriptor.MODE_READ_ONLY)
            val renderer = PdfRenderer(pfd)
            val count = renderer.pageCount
            val sizes = readPageSizes(renderer, count)
            decryptedTempFile = tempFile
            fileDescriptor = pfd
            pdfRenderer = renderer
            currentUri = uriString
            passwordStore.put(uriString, password)
            PdfOpenResult.Opened(count, sizes)
        } catch (_: InvalidPasswordException) {
            tempFile?.delete()
            PdfOpenResult.Failed(AppError.WrongPassword(attemptsLeft = -1))
        } catch (ce: CancellationException) {
            tempFile?.delete()
            throw ce
        } catch (t: Throwable) {
            tempFile?.delete()
            AppLogger.e("Failed to open encrypted PDF", t)
            PdfOpenResult.Failed(AppError.Corrupted)
        }
    }

    private fun checkIfEncrypted(uri: Uri): Boolean {
        return try {
            PdfBoxInitializer.ensureInitialized(context)
            context.contentResolver.openInputStream(uri)?.use { stream ->
                PDDocument.load(stream, MemoryUsageSetting.setupTempFileOnly()).use { false }
            } ?: false
        } catch (_: InvalidPasswordException) {
            true
        } catch (_: Throwable) {
            false
        }
    }

    private fun readPageSizes(renderer: PdfRenderer, count: Int): List<PdfPageSize> {
        val list = ArrayList<PdfPageSize>(count)
        for (i in 0 until count) {
            renderer.openPage(i).use { page ->
                list.add(PdfPageSize(page.width.coerceAtLeast(1), page.height.coerceAtLeast(1)))
            }
        }
        return list
    }

    suspend fun renderPage(
        uriString: String,
        pageIndex: Int,
        targetWidthPx: Int,
        isThumbnail: Boolean = false
    ): Result<Bitmap> = withContext(renderDispatcher) {
        try {
            val cacheKey = "${uriString}_p${pageIndex}_w${targetWidthPx}_${if (isThumbnail) "t" else "f"}"
            bitmapCache.get(cacheKey)?.let { return@withContext Result.success(it) }

            val renderer = pdfRenderer ?: return@withContext Result.failure(IllegalStateException("Renderer closed"))
            if (pageIndex !in 0 until renderer.pageCount) {
                return@withContext Result.failure(IndexOutOfBoundsException("Page out of bounds"))
            }

            val bitmap = renderInternal(renderer, pageIndex, targetWidthPx)
            bitmapCache.put(cacheKey, bitmap)
            Result.success(bitmap)
        } catch (oom: OutOfMemoryError) {
            AppLogger.e("OOM rendering page", oom)
            bitmapCache.evictAll()
            try {
                val renderer = pdfRenderer ?: return@withContext Result.failure(oom)
                val reducedWidth = (targetWidthPx / 2).coerceAtLeast(240)
                val fallback = renderInternal(renderer, pageIndex, reducedWidth)
                Result.success(fallback)
            } catch (t: Throwable) {
                Result.failure(t)
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            AppLogger.e("Render page failed", t)
            Result.failure(t)
        }
    }

    private fun renderInternal(renderer: PdfRenderer, pageIndex: Int, targetWidthPx: Int): Bitmap {
        return renderer.openPage(pageIndex).use { page ->
            val aspect = (page.height.toFloat() / page.width.coerceAtLeast(1).toFloat()).coerceIn(0.1f, 10f)
            val maxDim = 2560
            var width = targetWidthPx.coerceIn(120, maxDim)
            var height = (width * aspect).toInt().coerceAtLeast(1)
            if (height > maxDim) {
                height = maxDim
                width = (height / aspect).toInt().coerceAtLeast(1)
            }
            val maxPixels = 4_500_000L
            val pixels = width.toLong() * height.toLong()
            if (pixels > maxPixels) {
                val factor = kotlin.math.sqrt(maxPixels.toDouble() / pixels.toDouble())
                width = (width * factor).toInt().coerceAtLeast(120)
                height = (height * factor).toInt().coerceAtLeast(120)
            }
            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            Canvas(bitmap).drawColor(Color.WHITE)
            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            bitmap
        }
    }

    private fun closeInternal() {
        try {
            pdfRenderer?.close()
        } catch (_: Throwable) {
        }
        try {
            fileDescriptor?.close()
        } catch (_: Throwable) {
        }
        pdfRenderer = null
        fileDescriptor = null
        currentUri = null
        decryptedTempFile?.delete()
        decryptedTempFile = null
    }

    override fun close() {
        renderExecutor.execute {
            closeInternal()
        }
        renderExecutor.shutdown()
    }
}
