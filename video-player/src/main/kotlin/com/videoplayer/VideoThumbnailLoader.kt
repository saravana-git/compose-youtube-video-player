package com.videoplayer

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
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
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

/**
 * Lightweight, zero-dependency in-memory thumbnail cache and loader supporting:
 * 1. Explicit [VideoItem.thumbnailUri] images (HTTP/HTTPS, `content://`, `file://`) with
 *    optional custom request headers (e.g. API key / Bearer token).
 * 2. Automatic frame-0 extraction via [MediaMetadataRetriever] when [VideoItem.thumbnailUri]
 *    is not provided, so swiping between raw MP4 videos still previews the real opening frame.
 *
 * Host apps already using Coil/Glide with custom auth can alternatively pass a `thumbnailContent`
 * composable slot directly to [com.videoplayer.screen.SingleVideoPlayerScreen],
 * [com.videoplayer.screen.MultipleVideoPlayerScreen], or [com.videoplayer.screen.VideoShortsPager].
 */
public object VideoThumbnailCache {

    private const val MAX_CACHE_KB = 24 * 1024 // 24 MB bounded RAM cache
    private const val MAX_DIMENSION_FULLSCREEN_PX = 1080
    private const val MAX_DIMENSION_LIST_PX = 640

    // Bound concurrent IO/decoder work so fast flings through large video lists never
    // saturate hardware MediaCodec instances or trigger heavy bitmap GC stalls.
    private val imageDecodeSemaphore = Semaphore(permits = 4)
    private val frameExtractSemaphore = Semaphore(permits = 2)

    private val memoryCache = object : LruCache<String, ImageBitmap>(MAX_CACHE_KB) {
        override fun sizeOf(key: String, value: ImageBitmap): Int {
            val bytes = value.width * value.height * 4
            return (bytes / 1024).coerceAtLeast(1)
        }
    }

    internal fun cacheKey(item: VideoItem): String {
        return cacheKey(thumbnailUri = item.thumbnailUri, fallbackMediaUri = item.mediaUri)
    }

    internal fun cacheKey(item: VideoListItem): String {
        return cacheKey(thumbnailUri = item.thumbnailUri, fallbackMediaUri = item.previewUri)
    }

    internal fun cacheKey(thumbnailUri: String?, fallbackMediaUri: String?): String {
        return thumbnailUri?.takeIf { it.isNotBlank() }
            ?: fallbackMediaUri?.takeIf { it.isNotBlank() }?.let { "frame:$it" }
            ?: ""
    }

    public fun getCached(item: VideoItem): ImageBitmap? =
        cacheKey(item).takeIf { it.isNotEmpty() }?.let { memoryCache.get(it) }

    public fun getCached(item: VideoListItem): ImageBitmap? =
        cacheKey(item).takeIf { it.isNotEmpty() }?.let { memoryCache.get(it) }

    public fun putCached(item: VideoItem, bitmap: ImageBitmap) {
        val key = cacheKey(item)
        if (key.isNotEmpty()) memoryCache.put(key, bitmap)
    }

    public fun putCached(item: VideoListItem, bitmap: ImageBitmap) {
        val key = cacheKey(item)
        if (key.isNotEmpty()) memoryCache.put(key, bitmap)
    }

    public fun clear() {
        memoryCache.evictAll()
    }

    /**
     * Loads and caches a thumbnail for [item] on [Dispatchers.IO].
     */
    public suspend fun loadThumbnail(
        context: Context,
        item: VideoItem,
        headers: Map<String, String> = emptyMap(),
        extractVideoFrameFallback: Boolean = true,
    ): ImageBitmap? = loadThumbnail(
        context = context,
        thumbnailUri = item.thumbnailUri,
        fallbackMediaUri = item.mediaUri,
        headers = headers,
        extractVideoFrameFallback = extractVideoFrameFallback,
        maxDimensionPx = MAX_DIMENSION_FULLSCREEN_PX,
    )

    /**
     * Loads and caches a list-sized (`640px` max) thumbnail for a [VideoListItem] on [Dispatchers.IO].
     */
    public suspend fun loadThumbnail(
        context: Context,
        item: VideoListItem,
        headers: Map<String, String> = emptyMap(),
        extractVideoFrameFallback: Boolean = true,
    ): ImageBitmap? = loadThumbnail(
        context = context,
        thumbnailUri = item.thumbnailUri,
        fallbackMediaUri = item.previewUri,
        headers = headers,
        extractVideoFrameFallback = extractVideoFrameFallback,
        maxDimensionPx = MAX_DIMENSION_LIST_PX,
    )

    /**
     * Loads and caches a thumbnail image from [thumbnailUri] (or extracts frame 0 from
     * [fallbackMediaUri] when [extractVideoFrameFallback] is enabled).
     */
    public suspend fun loadThumbnail(
        context: Context,
        thumbnailUri: String?,
        fallbackMediaUri: String? = null,
        headers: Map<String, String> = emptyMap(),
        extractVideoFrameFallback: Boolean = true,
        maxDimensionPx: Int = MAX_DIMENSION_FULLSCREEN_PX,
    ): ImageBitmap? {
        val key = cacheKey(thumbnailUri = thumbnailUri, fallbackMediaUri = fallbackMediaUri)
        if (key.isEmpty()) return null
        memoryCache.get(key)?.let { return it }

        return withContext(Dispatchers.IO) {
            currentCoroutineContext().ensureActive()
            val bitmap: Bitmap? = when {
                !thumbnailUri.isNullOrBlank() -> imageDecodeSemaphore.withPermit {
                    currentCoroutineContext().ensureActive()
                    memoryCache.get(key)?.let { return@withContext it }
                    decodeImageUri(context, thumbnailUri, headers, maxDimensionPx)
                }

                extractVideoFrameFallback && !fallbackMediaUri.isNullOrBlank() ->
                    frameExtractSemaphore.withPermit {
                        currentCoroutineContext().ensureActive()
                        memoryCache.get(key)?.let { return@withContext it }
                        extractFirstVideoFrame(context, fallbackMediaUri, headers, maxDimensionPx)
                    }

                else -> null
            }
            bitmap?.asImageBitmap()?.also { imageBitmap ->
                memoryCache.put(key, imageBitmap)
            }
        }
    }

    /**
     * Prefetches thumbnails for neighboring playlist videos (`+1`, `+2`, `-1`) into RAM so
     * the incoming page already displays its real video poster before the user swipes.
     */
    public suspend fun prefetchNeighborThumbnails(
        context: Context,
        items: List<VideoItem>,
        currentIndex: Int,
        headers: Map<String, String> = emptyMap(),
        extractVideoFrameFallback: Boolean = true,
    ): Unit = withContext(Dispatchers.IO) {
        if (items.isEmpty()) return@withContext
        val indices = listOf(currentIndex) + computePrefetchIndices(
            currentIndex = currentIndex,
            totalCount = items.size,
            aheadCount = 2,
            behindCount = 1,
        )
        for (idx in indices.distinct()) {
            currentCoroutineContext().ensureActive()
            val item = items.getOrNull(idx) ?: continue
            if (getCached(item) != null) continue
            try {
                loadThumbnail(
                    context = context,
                    item = item,
                    headers = headers,
                    extractVideoFrameFallback = extractVideoFrameFallback,
                )
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Best-effort thumbnail prefetch.
            }
        }
    }

    private fun decodeImageUri(
        context: Context,
        uriString: String,
        headers: Map<String, String>,
        maxDimensionPx: Int,
    ): Bitmap? {
        return try {
            val lower = uriString.trim().lowercase()
            val bytes = when {
                lower.startsWith("http://") || lower.startsWith("https://") -> {
                    val conn = (URL(uriString).openConnection() as HttpURLConnection).apply {
                        connectTimeout = 5_000
                        readTimeout = 5_000
                        headers.forEach { (k, v) -> setRequestProperty(k, v) }
                    }
                    try {
                        if (conn.responseCode in 200..299) {
                            conn.inputStream.use { it.readBytes() }
                        } else {
                            null
                        }
                    } finally {
                        conn.disconnect()
                    }
                }

                lower.startsWith("content://") -> {
                    context.contentResolver.openInputStream(Uri.parse(uriString))?.use { it.readBytes() }
                }

                lower.startsWith("file://") -> {
                    val path = Uri.parse(uriString).path ?: return null
                    java.io.File(path).takeIf { it.exists() }?.readBytes()
                }

                else -> null
            } ?: return null

            decodeSampledBitmap(bytes, maxDimensionPx)
        } catch (_: Exception) {
            null
        }
    }

    private fun extractFirstVideoFrame(
        context: Context,
        mediaUri: String,
        headers: Map<String, String>,
        maxDimensionPx: Int,
    ): Bitmap? {
        if (mediaUri.isBlank()) return null
        val retriever = MediaMetadataRetriever()
        return try {
            val lower = mediaUri.trim().lowercase()
            when {
                lower.startsWith("http://") || lower.startsWith("https://") -> {
                    if (!isPrefetchableUri(mediaUri)) return null
                    retriever.setDataSource(mediaUri, headers)
                }

                lower.startsWith("content://") -> {
                    retriever.setDataSource(context, Uri.parse(mediaUri))
                }

                lower.startsWith("file://") -> {
                    val path = Uri.parse(mediaUri).path ?: return null
                    retriever.setDataSource(path)
                }

                else -> return null
            }
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O_MR1) {
                retriever.getScaledFrameAtTime(
                    0L,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                    maxDimensionPx,
                    maxDimensionPx,
                )
            } else {
                val raw = retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    ?: return null
                scaleDownIfNeeded(raw, maxDimensionPx)
            }
        } catch (_: Exception) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun decodeSampledBitmap(bytes: ByteArray, maxDimension: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        val sampleSize = computeInSampleSize(bounds.outWidth, bounds.outHeight, maxDimension)
        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts)
    }

    private fun scaleDownIfNeeded(bitmap: Bitmap, maxDimension: Int): Bitmap {
        val largest = maxOf(bitmap.width, bitmap.height)
        if (largest <= maxDimension) return bitmap
        val ratio = maxDimension.toFloat() / largest.toFloat()
        val targetW = (bitmap.width * ratio).toInt().coerceAtLeast(1)
        val targetH = (bitmap.height * ratio).toInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
        if (scaled !== bitmap) {
            bitmap.recycle()
        }
        return scaled
    }
}

internal fun computeInSampleSize(width: Int, height: Int, maxDimension: Int): Int {
    if (width <= 0 || height <= 0 || maxDimension <= 0) return 1
    var sampleSize = 1
    var halfW = width / 2
    var halfH = height / 2
    while (halfW / sampleSize >= maxDimension || halfH / sampleSize >= maxDimension) {
        sampleSize *= 2
    }
    return sampleSize.coerceAtLeast(1)
}

/**
 * Remembers and asynchronously loads a cached [ImageBitmap] thumbnail for [item]
 * (preferring [VideoItem.thumbnailUri], falling back to frame-0 extraction when enabled).
 */
@Composable
internal fun rememberVideoThumbnail(
    item: VideoItem,
    headers: Map<String, String> = emptyMap(),
    extractVideoFrameFallback: Boolean = true,
): ImageBitmap? {
    val context = LocalContext.current
    val key = remember(item.thumbnailUri, item.mediaUri) { VideoThumbnailCache.cacheKey(item) }
    var bitmap by remember(key) { mutableStateOf(VideoThumbnailCache.getCached(item)) }

    LaunchedEffect(key, headers, extractVideoFrameFallback) {
        if (bitmap == null) {
            bitmap = VideoThumbnailCache.loadThumbnail(
                context = context.applicationContext,
                item = item,
                headers = headers,
                extractVideoFrameFallback = extractVideoFrameFallback,
            )
        }
    }

    return bitmap
}

/**
 * Remembers and asynchronously loads a cached [ImageBitmap] thumbnail for a [VideoListItem]
 * (preferring [VideoListItem.thumbnailUri], falling back to frame-0 extraction of
 * [VideoListItem.previewUri] when [extractVideoFrameFallback] is enabled).
 */
@Composable
internal fun rememberVideoListThumbnail(
    item: VideoListItem,
    headers: Map<String, String> = emptyMap(),
    extractVideoFrameFallback: Boolean = true,
): ImageBitmap? {
    val context = LocalContext.current
    val key = remember(item.thumbnailUri, item.previewUri) { VideoThumbnailCache.cacheKey(item) }
    var bitmap by remember(key) {
        mutableStateOf(if (key.isNotEmpty()) VideoThumbnailCache.getCached(item) else null)
    }

    LaunchedEffect(key, headers, extractVideoFrameFallback) {
        if (key.isNotEmpty() && bitmap == null) {
            // Defer expensive MediaMetadataRetriever extraction when no static thumbnailUri is
            // supplied: if the user is flinging fast past this row, the effect cancels before
            // opening any network connection or native video decoder.
            if (item.thumbnailUri.isNullOrBlank() && extractVideoFrameFallback) {
                delay(150L)
            }
            bitmap = VideoThumbnailCache.loadThumbnail(
                context = context.applicationContext,
                item = item,
                headers = headers,
                extractVideoFrameFallback = extractVideoFrameFallback,
            )
        }
    }

    return bitmap
}
