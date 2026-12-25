package com.example.ui.editor

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.LruCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.example.media.TimelineCompositionBuilder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Collections

/**
 * Lightweight bounded in-memory cache of low-res filmstrip frame thumbnails sampled off the main thread.
 */
object TimelineThumbnailCache {
    private val cache = object : LruCache<String, ImageBitmap>(120) {}
    private val failedUris: MutableSet<String> = Collections.synchronizedSet(mutableSetOf())

    fun get(uri: String, bucketMs: Long): ImageBitmap? = cache.get(key(uri, bucketMs))

    fun canLoadUri(uriString: String): Boolean {
        if (!TimelineCompositionBuilder.isPlayableLocalUri(uriString)) return false
        if (uriString.startsWith("content://frameflow/")) return false
        if (failedUris.contains(uriString)) return false
        return true
    }

    suspend fun loadFrame(
        context: Context,
        uriString: String,
        timeMs: Long,
        targetHeightPx: Int = 96,
    ): ImageBitmap? {
        if (!canLoadUri(uriString)) return null

        // Quantize to 500ms buckets so zooming reuses cached filmstrip tiles
        val bucketMs = (timeMs / 500L) * 500L
        val cacheKey = key(uriString, bucketMs)
        cache.get(cacheKey)?.let { return it }

        return withContext(Dispatchers.IO) {
            if (!canLoadUri(uriString)) return@withContext null
            val parsedUri = Uri.parse(uriString)
            if (parsedUri.scheme == "file") {
                val path = parsedUri.path
                if (path.isNullOrBlank() || !File(path).exists()) {
                    failedUris.add(uriString)
                    return@withContext null
                }
            }

            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context.applicationContext, parsedUri)
                val raw = retriever.getFrameAtTime(
                    bucketMs * 1_000L,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                ) ?: return@withContext null
                val scale = targetHeightPx.toFloat() / raw.height.coerceAtLeast(1)
                val scaledW = (raw.width * scale).toInt().coerceIn(32, 220)
                val scaled = Bitmap.createScaledBitmap(raw, scaledW, targetHeightPx, true)
                if (scaled !== raw) raw.recycle()
                val image = scaled.asImageBitmap()
                cache.put(cacheKey, image)
                image
            } catch (_: Throwable) {
                failedUris.add(uriString)
                null
            } finally {
                runCatching { retriever.release() }
            }
        }
    }

    private fun key(uri: String, bucketMs: Long): String = "$uri@$bucketMs"
}

@Composable
fun rememberFilmstripThumbnail(
    context: Context,
    sourceUri: String,
    timeMs: Long,
): ImageBitmap? {
    val canLoad = remember(sourceUri) { TimelineThumbnailCache.canLoadUri(sourceUri) }
    val bucketMs = (timeMs / 500L) * 500L
    var bitmap by remember(sourceUri, bucketMs, canLoad) {
        mutableStateOf(if (canLoad) TimelineThumbnailCache.get(sourceUri, bucketMs) else null)
    }

    LaunchedEffect(sourceUri, bucketMs, canLoad) {
        if (canLoad && bitmap == null) {
            bitmap = TimelineThumbnailCache.loadFrame(context, sourceUri, bucketMs)
        }
    }
    return bitmap
}
