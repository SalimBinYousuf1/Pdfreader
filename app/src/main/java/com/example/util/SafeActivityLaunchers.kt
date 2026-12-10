package com.example.util

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.Settings
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat

/**
 * Safely invokes an [ActivityResultLauncher], preventing uncaught
 * [ActivityNotFoundException] or [SecurityException] crashes on OEM devices.
 */
fun <T> ActivityResultLauncher<T>.safeLaunch(
    input: T,
    onFailure: () -> Unit = {}
): Boolean {
    return try {
        launch(input)
        true
    } catch (anfe: ActivityNotFoundException) {
        AppLogger.e("No activity found to handle picker/intent", anfe)
        onFailure()
        false
    } catch (se: SecurityException) {
        AppLogger.e("Security exception launching activity", se)
        onFailure()
        false
    } catch (t: Throwable) {
        AppLogger.e("Unexpected failure launching activity", t)
        onFailure()
        false
    }
}

/**
 * Launches the zero-permission Android Photo Picker and falls back to [OpenDocument]
 * for images if the device/ROM does not provide a Photo Picker handler.
 */
fun safeLaunchPhotoPicker(
    photoPickerLauncher: ActivityResultLauncher<PickVisualMediaRequest>,
    fallbackDocumentLauncher: ActivityResultLauncher<Array<String>>? = null,
    onFailure: () -> Unit = {}
): Boolean {
    return try {
        photoPickerLauncher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        )
        true
    } catch (t: Throwable) {
        AppLogger.e("Photo Picker launch failed, trying OpenDocument fallback", t)
        if (fallbackDocumentLauncher != null) {
            fallbackDocumentLauncher.safeLaunch(arrayOf("image/*"), onFailure)
        } else {
            onFailure()
            false
        }
    }
}

fun safeLaunchMultiPhotoPicker(
    photoPickerLauncher: ActivityResultLauncher<PickVisualMediaRequest>,
    fallbackMultiDocLauncher: ActivityResultLauncher<Array<String>>? = null,
    onFailure: () -> Unit = {}
): Boolean {
    return try {
        photoPickerLauncher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        )
        true
    } catch (t: Throwable) {
        AppLogger.e("Multi Photo Picker launch failed, trying OpenMultipleDocuments fallback", t)
        if (fallbackMultiDocLauncher != null) {
            fallbackMultiDocLauncher.safeLaunch(arrayOf("image/*"), onFailure)
        } else {
            onFailure()
            false
        }
    }
}

fun safeStartActivity(
    context: Context,
    intent: Intent,
    onFailure: () -> Unit = {}
): Boolean {
    return try {
        context.startActivity(intent)
        true
    } catch (anfe: ActivityNotFoundException) {
        AppLogger.e("No app installed to handle intent", anfe)
        onFailure()
        false
    } catch (se: SecurityException) {
        AppLogger.e("Security exception starting activity", se)
        onFailure()
        false
    } catch (t: Throwable) {
        AppLogger.e("Failed starting activity", t)
        onFailure()
        false
    }
}

object SafInitialUriHelper {
    /**
     * Points [OpenDocumentTree] to the user's Documents directory where Android 11+
     * keeps "Use this folder" enabled (Android 11+ disables folder-tree grant directly on root Download).
     */
    fun defaultBrowseFolderInitialUri(): Uri? = defaultDocumentsInitialUri()

    @Deprecated("Android 11+ blocks OpenDocumentTree on Download root; returns Documents URI instead")
    fun defaultDownloadsInitialUri(): Uri? = defaultDocumentsInitialUri()

    /**
     * Points [OpenDocumentTree] directly to the user's Documents directory so Android 11+
     * does not land on restricted directories where "Use this folder" is disabled.
     */
    fun defaultDocumentsInitialUri(): Uri? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return null
        return try {
            DocumentsContract.buildDocumentUri(
                "com.android.externalstorage.documents",
                "primary:Documents"
            )
        } catch (_: Throwable) {
            null
        }
    }

    fun openAppPermissionSettings(context: Context): Boolean {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", context.packageName, null)
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return safeStartActivity(context, intent)
    }
}

object DeviceStoragePermissionHelper {
    fun hasAllFilesAccess(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching { Environment.isExternalStorageManager() }.getOrDefault(false)
        } else {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_EXTERNAL_STORAGE
            ) == PackageManager.PERMISSION_GRANTED
        }
    }

    fun usesSystemSettingsToggle(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R

    fun openAllFilesAccessSettings(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val appIntent = Intent(
                Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                Uri.fromParts("package", context.packageName, null)
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (safeStartActivity(context, appIntent)) return true

            val allAppsIntent = Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (safeStartActivity(context, allAppsIntent)) return true
        }
        return SafInitialUriHelper.openAppPermissionSettings(context)
    }
}

object BitmapDecodeUtils {
    /**
     * Decodes an image URI with bounded dimensions and applies EXIF orientation,
     * preventing OutOfMemoryError on high-megapixel device camera photos.
     */
    fun decodeSampledBitmap(
        context: Context,
        uri: Uri,
        maxDimPx: Int = 2048
    ): Bitmap? {
        return try {
            val boundsOpts = BitmapFactory.Options().apply {
                inJustDecodeBounds = true
            }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, boundsOpts)
            }
            val srcW = boundsOpts.outWidth
            val srcH = boundsOpts.outHeight
            if (srcW <= 0 || srcH <= 0) {
                return context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream)
                }
            }

            var inSampleSize = 1
            while ((srcW / inSampleSize) > maxDimPx || (srcH / inSampleSize) > maxDimPx) {
                inSampleSize *= 2
            }

            val decodeOpts = BitmapFactory.Options().apply {
                this.inSampleSize = inSampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: return null

            val rotation = readExifRotationDegrees(context, uri)
            if (rotation == 0) {
                decoded
            } else {
                val matrix = Matrix().apply { postRotate(rotation.toFloat()) }
                val rotated = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
                if (rotated != decoded) {
                    decoded.recycle()
                }
                rotated
            }
        } catch (oom: OutOfMemoryError) {
            AppLogger.e("OOM decoding bitmap $uri, retrying smaller", oom)
            if (maxDimPx > 768) {
                decodeSampledBitmap(context, uri, maxDimPx / 2)
            } else {
                null
            }
        } catch (t: Throwable) {
            AppLogger.e("Failed decoding bitmap $uri", t)
            null
        }
    }

    private fun readExifRotationDegrees(context: Context, uri: Uri): Int {
        return try {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val exif = ExifInterface(stream)
                when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270
                    else -> 0
                }
            } ?: 0
        } catch (_: Throwable) {
            0
        }
    }
}

fun safeDecodeUri(encoded: String): String =
    runCatching { Uri.decode(encoded) }.getOrDefault(encoded)
