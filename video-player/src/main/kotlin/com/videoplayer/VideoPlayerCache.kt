package com.videoplayer

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.CacheWriter
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.LoadControl
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.job
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/**
 * Shared Media3 LRU disk cache, fast-start [LoadControl], and background playlist neighbor
 * prefetcher for instant Video Player Shorts / playlist swipe transitions.
 *
 * Host apps supplying their own `ExoPlayer` can also call [createCachedDataSourceFactory] and
 * [createFastStartLoadControl] directly to get sub-second startup on authenticated or custom streams.
 */
@OptIn(UnstableApi::class)
public object VideoPlayerCache {

    private const val CACHE_DIR_NAME = "video_player_media_cache"
    private const val DEFAULT_MAX_CACHE_BYTES = 150L * 1024L * 1024L // 150 MB LRU

    @Volatile
    private var sharedCache: SimpleCache? = null

    /**
     * Returns the process-wide bounded LRU [SimpleCache] instance.
     */
    public fun getCache(
        context: Context,
        maxCacheBytes: Long = DEFAULT_MAX_CACHE_BYTES,
    ): Cache {
        sharedCache?.let { return it }
        return synchronized(this) {
            sharedCache ?: run {
                val appContext = context.applicationContext
                val cacheDir = File(appContext.cacheDir, CACHE_DIR_NAME)
                val evictor = LeastRecentlyUsedCacheEvictor(maxCacheBytes)
                val dbProvider = StandaloneDatabaseProvider(appContext)
                SimpleCache(cacheDir, evictor, dbProvider).also { sharedCache = it }
            }
        }
    }

    /**
     * Wraps [upstreamFactory] (or Android's [DefaultDataSource.Factory] when null) with a shared
     * read-through [CacheDataSource.Factory] so prefetched video segments play immediately from disk.
     */
    public fun createCachedDataSourceFactory(
        context: Context,
        upstreamFactory: DataSource.Factory? = null,
        maxCacheBytes: Long = DEFAULT_MAX_CACHE_BYTES,
    ): CacheDataSource.Factory {
        val appContext = context.applicationContext
        val upstream = upstreamFactory ?: DefaultDataSource.Factory(appContext)
        return CacheDataSource.Factory()
            .setCache(getCache(appContext, maxCacheBytes))
            .setUpstreamDataSourceFactory(upstream)
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
    }

    /**
     * Creates a fast-start [LoadControl] tuned for snappy playlist and Shorts swiping.
     *
     * Media3's default `bufferForPlaybackMs` is `2500ms`, which causes a noticeable 2–3s spinner
     * after every swipe. Lowering [bufferForPlaybackMs] to `500ms` (paired with disk pre-caching)
     * lets playback begin almost immediately while retaining a generous steady-state buffer and
     * back-buffer for quick backward swipes.
     */
    public fun createFastStartLoadControl(
        bufferForPlaybackMs: Int = 500,
        bufferForPlaybackAfterRebufferMs: Int = 1_500,
        minBufferMs: Int = 15_000,
        maxBufferMs: Int = 50_000,
        backBufferDurationMs: Int = 5_000,
    ): LoadControl {
        val safePlaybackMs = bufferForPlaybackMs.coerceAtLeast(100)
        val safeRebufferMs = bufferForPlaybackAfterRebufferMs.coerceAtLeast(safePlaybackMs)
        val safeMinMs = minBufferMs.coerceAtLeast(safeRebufferMs)
        val safeMaxMs = maxBufferMs.coerceAtLeast(safeMinMs)
        return DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                safeMinMs,
                safeMaxMs,
                safePlaybackMs,
                safeRebufferMs,
            )
            .setBackBuffer(backBufferDurationMs, true)
            .build()
    }

    /**
     * Prefetches the leading [prefetchBytesPerVideo] bytes of adjacent playlist items
     * (`currentIndex + 1`, `currentIndex + 2`, `currentIndex - 1`) into [cacheDataSourceFactory]'s
     * shared [SimpleCache] on [Dispatchers.IO].
     *
     * Automatically skips local URIs, adaptive manifests (`.m3u8`/`.mpd`), and items already cached,
     * and cancels immediately when the coroutine scope changes (e.g. rapid user swiping).
     */
    public suspend fun prefetchPlaylistNeighbors(
        items: List<VideoItem>,
        currentIndex: Int,
        cacheDataSourceFactory: CacheDataSource.Factory,
        prefetchBytesPerVideo: Long = 2L * 1024L * 1024L,
    ): Unit = withContext(Dispatchers.IO) {
        if (items.size <= 1 || prefetchBytesPerVideo <= 0L) return@withContext
        val cache = cacheDataSourceFactory.cache ?: return@withContext
        val targetIndices = computePrefetchIndices(
            currentIndex = currentIndex,
            totalCount = items.size,
            aheadCount = 2,
            behindCount = 1,
        )

        for (idx in targetIndices) {
            currentCoroutineContext().ensureActive()
            val item = items.getOrNull(idx) ?: continue
            val uriString = item.mediaUri
            if (!isPrefetchableUri(uriString)) continue

            val uri = Uri.parse(uriString)
            val dataSpec = DataSpec.Builder()
                .setUri(uri)
                .setPosition(0L)
                .setLength(prefetchBytesPerVideo)
                .build()

            val cacheKey = cacheDataSourceFactory.cacheKeyFactory.buildCacheKey(dataSpec)
            val alreadyCached = cache.getCachedBytes(cacheKey, 0L, prefetchBytesPerVideo)
            if (alreadyCached >= (prefetchBytesPerVideo * 0.8f).toLong()) {
                continue
            }

            val dataSource = cacheDataSourceFactory.createDataSourceForDownloading()
            val writer = CacheWriter(dataSource, dataSpec, null, null)
            val jobHandle = currentCoroutineContext().job.invokeOnCompletion {
                writer.cancel()
            }
            try {
                writer.cache()
            } catch (e: CancellationException) {
                writer.cancel()
                throw e
            } catch (_: IOException) {
                // Best-effort prefetch; ignore network/cache errors so playback is never disrupted.
            } catch (_: Exception) {
                // Guard against malformed URIs or unexpected upstream exceptions.
            } finally {
                jobHandle.dispose()
            }
        }
    }
}

/**
 * Pure priority order helper returning neighbor indices to prefetch around [currentIndex]:
 * next items first (`+1`, `+2`, ...), then previous items (`-1`, ...), bounded to `0 until totalCount`.
 */
internal fun computePrefetchIndices(
    currentIndex: Int,
    totalCount: Int,
    aheadCount: Int = 2,
    behindCount: Int = 1,
): List<Int> {
    if (totalCount <= 1 || currentIndex !in 0 until totalCount) return emptyList()
    val result = mutableListOf<Int>()
    for (offset in 1..aheadCount) {
        val next = currentIndex + offset
        if (next < totalCount) result += next
    }
    for (offset in 1..behindCount) {
        val prev = currentIndex - offset
        if (prev >= 0) result += prev
    }
    return result
}

/**
 * Checks whether [uri] is a remote progressive video URL suitable for leading-range byte prefetching.
 */
internal fun isPrefetchableUri(uri: String): Boolean {
    val lower = uri.trim().lowercase()
    if (!lower.startsWith("http://") && !lower.startsWith("https://")) return false
    val pathOnly = lower.substringBefore('?')
    if (pathOnly.endsWith(".m3u8") || pathOnly.endsWith(".mpd")) return false
    return true
}
