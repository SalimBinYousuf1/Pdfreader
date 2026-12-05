package com.example.pdf

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.R
import com.example.domain.model.DocType
import com.example.util.AppLogger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

class ShareHelper(private val context: Context) {

    suspend fun buildShareIntent(uriString: String, fileName: String, mimeType: String?): Intent? =
        withContext(Dispatchers.IO) {
            try {
                val uri = Uri.parse(uriString)
                val resolvedMime = mimeType ?: DocType.fromMimeAndName(null, fileName).mimeType
                val shareUri = copyToSharedCache(uri, fileName) ?: uri

                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                    type = resolvedMime
                    putExtra(Intent.EXTRA_STREAM, shareUri)
                    putExtra(Intent.EXTRA_TITLE, fileName)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                Intent.createChooser(sendIntent, context.getString(R.string.viewer_share))
            } catch (t: Throwable) {
                AppLogger.e("Failed to build share intent", t)
                null
            }
        }

    private fun copyToSharedCache(sourceUri: Uri, fileName: String): Uri? {
        return try {
            val sharedDir = File(context.cacheDir, "shared").apply { mkdirs() }
            // Keep cache tidy
            sharedDir.listFiles()?.forEach { old ->
                if (System.currentTimeMillis() - old.lastModified() > 3600_000L) {
                    old.delete()
                }
            }
            val safeName = fileName.replace(Regex("[^a-zA-Z0-9._ -]"), "_").ifBlank { "document.pdf" }
            val destFile = File(sharedDir, safeName)
            context.contentResolver.openInputStream(sourceUri)?.use { input ->
                destFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            } ?: return null

            FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                destFile
            )
        } catch (_: Throwable) {
            null
        }
    }
}
