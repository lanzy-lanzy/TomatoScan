package com.ml.tomatoscan.data

import android.graphics.Bitmap
import android.util.Log
import com.ml.tomatoscan.config.CacheConfig
import com.ml.tomatoscan.config.ModelConfig
import com.ml.tomatoscan.data.database.dao.ResultCacheDao
import com.ml.tomatoscan.data.database.entities.ResultCacheEntity
import com.ml.tomatoscan.models.DiagnosticReport
import java.nio.ByteBuffer
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

/** Only reuse a report for identical decoded pixels and the same model pair. */
class ResultCacheImpl(
    private val resultCacheDao: ResultCacheDao
) : ResultCache {
    
    companion object {
        private const val TAG = "ResultCacheImpl"
        private const val MODEL_PREFIX = "${ModelConfig.MODEL_VERSION}/${ModelConfig.CLASSIFIER_VERSION}/"
    }
    
    private fun imageKey(bitmap: Bitmap): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val row = IntArray(bitmap.width)
        val bytes = ByteBuffer.allocate(row.size * Int.SIZE_BYTES)
        val pixels = bytes.asIntBuffer()
        for (y in 0 until bitmap.height) {
            bitmap.getPixels(row, 0, bitmap.width, 0, y, bitmap.width, 1)
            pixels.rewind()
            pixels.put(row)
            digest.update(bytes.array())
        }
        return "$MODEL_PREFIX${bitmap.width}x${bitmap.height}/" +
            android.util.Base64.encodeToString(digest.digest(), android.util.Base64.NO_WRAP)
    }

    override suspend fun getCachedResult(bitmap: Bitmap): DiagnosticReport? {
        if (!CacheConfig.ENABLE_CACHING) {
            return null
        }
        
        return withContext(Dispatchers.IO) {
            try {
                val imageHash = imageKey(bitmap)
                val currentTime = System.currentTimeMillis()
                
                val cacheEntity = resultCacheDao.getCachedResult(imageHash, currentTime)
                if (cacheEntity != null) {
                    // Update access information for LRU tracking
                    resultCacheDao.updateAccessInfo(
                        hash = cacheEntity.imageHash,
                        accessCount = cacheEntity.accessCount + 1,
                        lastAccessedAt = currentTime
                    )
                    
                    Log.d(TAG, "Cache hit for image hash: ${cacheEntity.imageHash}")
                    return@withContext cacheEntity.diagnosticReport
                }
                
                Log.d(TAG, "Cache miss for image hash: $imageHash")
                null
            } catch (e: Exception) {
                Log.e(TAG, "Error retrieving cached result", e)
                null
            }
        }
    }
    
    /**
     * Caches a diagnostic report for the given image.
     * Implements LRU eviction if cache size exceeds maximum.
     *
     * @param bitmap The input image to cache
     * @param report The diagnostic report to associate with this image
     */
    override suspend fun cacheResult(bitmap: Bitmap, report: DiagnosticReport) {
        if (!CacheConfig.ENABLE_CACHING) {
            return
        }
        
        withContext(Dispatchers.IO) {
            try {
                val imageHash = imageKey(bitmap)
                val currentTime = System.currentTimeMillis()
                val expiresAt = currentTime + TimeUnit.DAYS.toMillis(CacheConfig.CACHE_TTL_DAYS.toLong())
                
                // Create cache entity
                val cacheEntity = ResultCacheEntity(
                    imageHash = imageHash,
                    diagnosticReport = report,
                    cachedAt = currentTime,
                    expiresAt = expiresAt,
                    accessCount = 1,
                    lastAccessedAt = currentTime
                )
                
                // Insert into cache
                resultCacheDao.insertCache(cacheEntity)
                Log.d(TAG, "Cached result for image hash: $imageHash")
                
                // Check cache size and evict if necessary
                val cacheCount = resultCacheDao.getCacheCount()
                if (cacheCount > CacheConfig.MAX_CACHE_SIZE) {
                    resultCacheDao.evictLRU(CacheConfig.MAX_CACHE_SIZE)
                    Log.d(TAG, "Evicted LRU entries, cache size was: $cacheCount")
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error caching result", e)
            }
        }
    }
    
    /**
     * Clears old cache entries that have exceeded their TTL.
     *
     * @param olderThanDays Remove entries older than this many days (default: 7)
     */
    override suspend fun clearOldCache(olderThanDays: Int) {
        withContext(Dispatchers.IO) {
            try {
                val cutoffTime = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(olderThanDays.toLong())
                val deletedCount = resultCacheDao.deleteExpired(cutoffTime)
                Log.d(TAG, "Cleared $deletedCount expired cache entries")
            } catch (e: Exception) {
                Log.e(TAG, "Error clearing old cache", e)
            }
        }
    }
}
