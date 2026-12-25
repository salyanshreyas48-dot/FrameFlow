package com.example.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import androidx.annotation.OptIn
import androidx.exifinterface.media.ExifInterface
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.inspector.MetadataRetriever
import com.example.domain.model.MediaKind
import com.example.domain.model.MediaProbeOutcome
import com.example.domain.model.MediaProbeResult
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

interface MediaProbe {
    suspend fun probe(uri: Uri): MediaProbeOutcome
}

class AndroidMediaProbe(
    private val context: Context,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : MediaProbe {

    companion object {
        private const val DEFAULT_STILL_IMAGE_DURATION_MS = 3_000L
        private const val THUMB_MAX_EDGE_PX = 320
        private const val THUMB_DIR_NAME = "media_thumbs"
    }

    override suspend fun probe(uri: Uri): MediaProbeOutcome = withContext(ioDispatcher) {
        val displayName = UriPermissionHelper.resolveDisplayName(context, uri)
        val mimeType = UriPermissionHelper.resolveMimeType(context, uri, displayName)
        val fileSizeBytes = UriPermissionHelper.resolveFileSizeBytes(context, uri)
        val hasPersistedPermission = UriPermissionHelper.persistReadPermissionIfSupported(context, uri)
        val isReadable = UriPermissionHelper.isUriReadable(context, uri)

        val kind = MediaImportValidator.classifyMimeType(mimeType)
        if (!isReadable || kind == null) {
            val rejected = MediaImportValidator.validate(
                RawMediaSnapshot(
                    displayName = displayName,
                    mediaKind = kind,
                    mimeType = mimeType,
                    durationMs = 0L,
                    width = 0,
                    height = 0,
                    rotationDegrees = 0,
                    frameRate = null,
                    hasAudio = false,
                    fileSizeBytes = fileSizeBytes,
                    hasPersistedPermission = hasPersistedPermission,
                    isReadable = isReadable,
                ),
            )
            val reason = (rejected as? ValidationDecision.Rejected)?.reason ?: "Unsupported media."
            return@withContext MediaProbeOutcome.Rejected(displayName = displayName, reason = reason)
        }

        val extracted = when (kind) {
            MediaKind.VIDEO -> probeVideo(uri)
            MediaKind.AUDIO -> probeAudio(uri)
            MediaKind.IMAGE -> probeImage(uri)
        }

        val validation = MediaImportValidator.validate(
            RawMediaSnapshot(
                displayName = displayName,
                mediaKind = kind,
                mimeType = mimeType,
                durationMs = extracted.durationMs,
                width = extracted.width,
                height = extracted.height,
                rotationDegrees = extracted.rotationDegrees,
                frameRate = extracted.frameRate,
                hasAudio = extracted.hasAudio,
                fileSizeBytes = fileSizeBytes,
                hasPersistedPermission = hasPersistedPermission,
                isReadable = true,
            ),
        )

        when (validation) {
            is ValidationDecision.Rejected -> {
                extracted.thumbnailPath?.let { runCatching { File(it).delete() } }
                MediaProbeOutcome.Rejected(displayName = displayName, reason = validation.reason)
            }

            is ValidationDecision.Accepted -> {
                MediaProbeOutcome.Success(
                    MediaProbeResult(
                        uri = uri.toString(),
                        displayName = displayName,
                        mediaKind = kind,
                        mimeType = mimeType,
                        durationMs = extracted.durationMs,
                        width = extracted.width,
                        height = extracted.height,
                        rotationDegrees = extracted.rotationDegrees,
                        frameRate = extracted.frameRate,
                        hasAudio = extracted.hasAudio,
                        fileSizeBytes = fileSizeBytes,
                        thumbnailPath = extracted.thumbnailPath,
                        hasPersistedPermission = hasPersistedPermission,
                        validationStatus = validation.status,
                        validationNote = validation.note,
                    ),
                )
            }
        }
    }

    private suspend fun probeVideo(uri: Uri): ExtractedInfo {
        var durationMs = 0L
        var width = 0
        var height = 0
        var rotation = 0
        var frameRate: Float? = null
        var hasAudio = false

        // 1. Primary probe via AndroidX Media3 MetadataRetriever
        val media3Info = probeWithMedia3(uri)
        if (media3Info != null) {
            durationMs = media3Info.durationMs
            width = media3Info.width
            height = media3Info.height
            rotation = media3Info.rotationDegrees
            frameRate = media3Info.frameRate
            hasAudio = media3Info.hasAudio
        }

        // 2. Supplement & thumbnail extraction via platform MediaMetadataRetriever
        var thumbnailPath: String? = null
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            if (durationMs <= 0L) {
                durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                    ?.toLongOrNull() ?: 0L
            }
            if (width <= 0) {
                width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                    ?.toIntOrNull() ?: 0
            }
            if (height <= 0) {
                height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                    ?.toIntOrNull() ?: 0
            }
            if (rotation == 0) {
                rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)
                    ?.toIntOrNull() ?: 0
            }
            if (frameRate == null) {
                frameRate = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_CAPTURE_FRAMERATE)
                    ?.toFloatOrNull()
                    ?.takeIf { it > 0f }
            }
            if (!hasAudio) {
                val hasAudioMeta = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO)
                hasAudio = hasAudioMeta.equals("yes", ignoreCase = true) || hasAudioMeta == "1"
            }

            val thumbBitmap = runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                    retriever.getScaledFrameAtTime(
                        0L,
                        MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                        THUMB_MAX_EDGE_PX,
                        THUMB_MAX_EDGE_PX,
                    )
                } else {
                    retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                }
            }.getOrNull()

            if (thumbBitmap != null) {
                thumbnailPath = saveThumbnailBitmap(thumbBitmap)
                thumbBitmap.recycle()
            }
        } catch (_: Throwable) {
            // Handled safely via validation
        } finally {
            runCatching { retriever.release() }
        }

        return ExtractedInfo(
            durationMs = durationMs,
            width = width,
            height = height,
            rotationDegrees = normalizeRotation(rotation),
            frameRate = frameRate,
            hasAudio = hasAudio,
            thumbnailPath = thumbnailPath,
        )
    }

    private suspend fun probeAudio(uri: Uri): ExtractedInfo {
        var durationMs = 0L
        var hasAudio = false

        val media3Info = probeWithMedia3(uri)
        if (media3Info != null) {
            durationMs = media3Info.durationMs
            hasAudio = media3Info.hasAudio
        }

        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            if (durationMs <= 0L) {
                durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                    ?.toLongOrNull() ?: 0L
            }
            if (!hasAudio) {
                val hasAudioMeta = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO)
                hasAudio = hasAudioMeta == null ||
                    hasAudioMeta.equals("yes", ignoreCase = true) ||
                    hasAudioMeta == "1"
            }
        } catch (_: Throwable) {
            // Handled via validation
        } finally {
            runCatching { retriever.release() }
        }

        return ExtractedInfo(
            durationMs = durationMs,
            width = 0,
            height = 0,
            rotationDegrees = 0,
            frameRate = null,
            hasAudio = hasAudio,
            thumbnailPath = null,
        )
    }

    private fun probeImage(uri: Uri): ExtractedInfo {
        var width = 0
        var height = 0
        var rotation = 0

        runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeStream(stream, null, bounds)
                width = bounds.outWidth
                height = bounds.outHeight
            }
        }

        runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val exif = ExifInterface(stream)
                rotation = when (
                    exif.getAttributeInt(
                        ExifInterface.TAG_ORIENTATION,
                        ExifInterface.ORIENTATION_NORMAL,
                    )
                ) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270
                    else -> 0
                }
            }
        }

        val thumbnailPath = if (width > 0 && height > 0) {
            runCatching {
                val sampleSize = calculateInSampleSize(width, height, THUMB_MAX_EDGE_PX)
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    val opts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
                    BitmapFactory.decodeStream(stream, null, opts)?.let { decoded ->
                        val saved = saveThumbnailBitmap(decoded)
                        decoded.recycle()
                        saved
                    }
                }
            }.getOrNull()
        } else {
            null
        }

        return ExtractedInfo(
            durationMs = DEFAULT_STILL_IMAGE_DURATION_MS,
            width = width,
            height = height,
            rotationDegrees = rotation,
            frameRate = null,
            hasAudio = false,
            thumbnailPath = thumbnailPath,
        )
    }

    @OptIn(UnstableApi::class)
    private suspend fun probeWithMedia3(uri: Uri): ExtractedInfo? {
        return runCatching {
            val mediaItem = MediaItem.fromUri(uri)
            MetadataRetriever.Builder(context, mediaItem).build().use { retriever ->
                val trackGroups = retriever.retrieveTrackGroups().awaitValue()
                val durationUs = retriever.retrieveDurationUs().awaitValue()
                val durationMs = if (durationUs > 0L && durationUs != androidx.media3.common.C.TIME_UNSET) {
                    durationUs / 1_000L
                } else {
                    0L
                }

                var width = 0
                var height = 0
                var rotation = 0
                var frameRate: Float? = null
                var hasAudio = false

                for (groupIdx in 0 until trackGroups.length) {
                    val group = trackGroups[groupIdx]
                    for (trackIdx in 0 until group.length) {
                        val format = group.getFormat(trackIdx)
                        val mime = format.sampleMimeType
                        if (MimeTypes.isVideo(mime)) {
                            if (format.width > 0) width = format.width
                            if (format.height > 0) height = format.height
                            if (format.rotationDegrees != 0) rotation = format.rotationDegrees
                            if (format.frameRate > 0f) frameRate = format.frameRate
                        } else if (MimeTypes.isAudio(mime)) {
                            hasAudio = true
                        }
                    }
                }

                ExtractedInfo(
                    durationMs = durationMs,
                    width = width,
                    height = height,
                    rotationDegrees = normalizeRotation(rotation),
                    frameRate = frameRate,
                    hasAudio = hasAudio,
                    thumbnailPath = null,
                )
            }
        }.getOrNull()
    }

    private fun saveThumbnailBitmap(source: Bitmap): String? {
        val dir = File(context.filesDir, THUMB_DIR_NAME).apply { mkdirs() }
        val file = File(dir, "thumb_${UUID.randomUUID()}.jpg")
        val scaled = scaleBitmapToMaxEdge(source, THUMB_MAX_EDGE_PX)
        return runCatching {
            FileOutputStream(file).use { out ->
                scaled.compress(Bitmap.CompressFormat.JPEG, 82, out)
            }
            if (scaled !== source) scaled.recycle()
            file.absolutePath
        }.getOrElse {
            if (scaled !== source) scaled.recycle()
            null
        }
    }

    private fun scaleBitmapToMaxEdge(bitmap: Bitmap, maxEdge: Int): Bitmap {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= maxEdge && h <= maxEdge) return bitmap
        val scale = maxEdge.toFloat() / maxOf(w, h).toFloat()
        val targetW = (w * scale).toInt().coerceAtLeast(1)
        val targetH = (h * scale).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
    }

    private fun calculateInSampleSize(width: Int, height: Int, targetEdge: Int): Int {
        var inSampleSize = 1
        while ((width / inSampleSize) > targetEdge * 2 || (height / inSampleSize) > targetEdge * 2) {
            inSampleSize *= 2
        }
        return inSampleSize
    }

    private fun normalizeRotation(degrees: Int): Int = ((degrees % 360) + 360) % 360

    private data class ExtractedInfo(
        val durationMs: Long,
        val width: Int,
        val height: Int,
        val rotationDegrees: Int,
        val frameRate: Float?,
        val hasAudio: Boolean,
        val thumbnailPath: String?,
    )
}

private suspend fun <T> ListenableFuture<T>.awaitValue(): T =
    suspendCancellableCoroutine { continuation ->
        addListener(
            {
                try {
                    continuation.resume(get())
                } catch (throwable: Throwable) {
                    continuation.resumeWithException(throwable.cause ?: throwable)
                }
            },
            { command -> command.run() },
        )
        continuation.invokeOnCancellation {
            cancel(true)
        }
    }
