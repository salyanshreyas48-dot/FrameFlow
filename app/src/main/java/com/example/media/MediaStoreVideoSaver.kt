package com.example.media

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class SavedExportResult(
    val contentUri: Uri,
    val displayName: String,
    val fileSizeBytes: Long,
)

object MediaStoreVideoSaver {

    suspend fun saveMp4ToGallery(
        context: Context,
        sourceFile: File,
        projectTitle: String,
    ): SavedExportResult = withContext(Dispatchers.IO) {
        val sanitizedTitle = projectTitle
            .trim()
            .replace(Regex("[^A-Za-z0-9_\\- ]"), "")
            .replace(Regex("\\s+"), "_")
            .take(36)
            .ifBlank { "FrameFlow_Edit" }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val displayName = "${sanitizedTitle}_$stamp.mp4"

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            saveViaMediaStoreQPlus(context, sourceFile, displayName)
        } else {
            saveViaAppMoviesLegacy(context, sourceFile, displayName)
        }
    }

    private fun saveViaMediaStoreQPlus(
        context: Context,
        sourceFile: File,
        displayName: String,
    ): SavedExportResult {
        val resolver = context.contentResolver
        val collection = MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, displayName)
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/FrameFlow")
            put(MediaStore.Video.Media.IS_PENDING, 1)
        }

        val itemUri = resolver.insert(collection, values)
            ?: error("Unable to create MediaStore video entry.")

        try {
            resolver.openOutputStream(itemUri)?.use { out ->
                sourceFile.inputStream().use { input ->
                    input.copyTo(out)
                }
            } ?: error("Unable to open MediaStore output stream.")

            val published = ContentValues().apply {
                put(MediaStore.Video.Media.IS_PENDING, 0)
            }
            resolver.update(itemUri, published, null, null)

            return SavedExportResult(
                contentUri = itemUri,
                displayName = displayName,
                fileSizeBytes = sourceFile.length().coerceAtLeast(0L),
            )
        } catch (t: Throwable) {
            runCatching { resolver.delete(itemUri, null, null) }
            throw t
        }
    }

    private fun saveViaAppMoviesLegacy(
        context: Context,
        sourceFile: File,
        displayName: String,
    ): SavedExportResult {
        val moviesRoot = context.getExternalFilesDir(Environment.DIRECTORY_MOVIES)
            ?: File(context.filesDir, "exports")
        val targetDir = File(moviesRoot, "FrameFlow").apply { mkdirs() }
        val destination = File(targetDir, displayName)
        sourceFile.copyTo(destination, overwrite = true)

        MediaScannerConnection.scanFile(
            context.applicationContext,
            arrayOf(destination.absolutePath),
            arrayOf("video/mp4"),
            null,
        )

        val authority = "${context.packageName}.fileprovider"
        val uri = runCatching {
            FileProvider.getUriForFile(context, authority, destination)
        }.getOrElse {
            Uri.fromFile(destination)
        }

        return SavedExportResult(
            contentUri = uri,
            displayName = displayName,
            fileSizeBytes = destination.length().coerceAtLeast(0L),
        )
    }
}
