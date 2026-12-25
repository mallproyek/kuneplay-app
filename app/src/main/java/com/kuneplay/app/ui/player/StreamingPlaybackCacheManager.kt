package com.kuneplay.app.ui.player

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import java.io.File

@OptIn(UnstableApi::class)
object StreamingPlaybackCacheManager {
    private const val MIN_CACHE_SIZE_BYTES = 64L * 1024L * 1024L
    private const val MAX_CACHE_SIZE_BYTES = 350L * 1024L * 1024L
    private const val DEFAULT_CACHE_SIZE_BYTES = 150L * 1024L * 1024L

    @Volatile
    private var configuredMaxCacheSizeBytes: Long = DEFAULT_CACHE_SIZE_BYTES

    @Volatile
    private var simpleCache: SimpleCache? = null

    @Volatile
    private var databaseProvider: StandaloneDatabaseProvider? = null

    fun configureMaxSizeBytes(bytes: Long) {
        configuredMaxCacheSizeBytes = bytes.coerceIn(MIN_CACHE_SIZE_BYTES, MAX_CACHE_SIZE_BYTES)
    }

    fun isCacheOpen(): Boolean = simpleCache != null

    @Synchronized
    fun getCache(context: Context): SimpleCache {
        return simpleCache ?: synchronized(this) {
            simpleCache ?: run {
                val cacheDir = File(context.applicationContext.cacheDir, "stream_cache")
                if (!cacheDir.exists()) {
                    cacheDir.mkdirs()
                }
                val dbProvider = databaseProvider ?: StandaloneDatabaseProvider(context.applicationContext).also {
                    databaseProvider = it
                }
                val evictor = LeastRecentlyUsedCacheEvictor(configuredMaxCacheSizeBytes)
                SimpleCache(cacheDir, evictor, dbProvider).also {
                    simpleCache = it
                }
            }
        }
    }

    @Synchronized
    fun createCacheDataSourceFactory(
        context: Context,
        upstreamFactory: DataSource.Factory
    ): CacheDataSource.Factory {
        val cache = getCache(context)
        return CacheDataSource.Factory()
            .setCache(cache)
            .setUpstreamDataSourceFactory(upstreamFactory)
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
    }

    @Synchronized
    fun release() {
        try {
            simpleCache?.release()
        } catch (_: Exception) {}
        simpleCache = null
        databaseProvider = null
    }
}
