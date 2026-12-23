package blbl.cat3399.aerial.glass

import android.content.Context
import blbl.cat3399.BlblApp
import blbl.cat3399.core.log.AppLog
import kotlinx.coroutines.delay
import java.io.File
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Disk image cache size monitor and automatic cleaner for the 200 MB cap.
 *
 * Scans `cacheDir/image_cache` on [kotlinx.coroutines.Dispatchers.IO] without blocking
 * cold start or UI frames. When total usage reaches or exceeds [MAX_CACHE_BYTES], all
 * cached disk thumbnails and expired temporary files are purged automatically.
 */
object ImageCacheCleaner {
    private const val TAG = "ImageCacheCleaner"
    const val IMAGE_CACHE_DIR_NAME = "image_cache"
    const val MAX_CACHE_BYTES: Long = 200L * 1024L * 1024L // 200 MB
    const val STALE_TEMP_MAX_AGE_MS: Long = 24L * 60L * 60L * 1000L

    private val running = AtomicBoolean(false)

    data class CleanResult(
        val bytesBefore: Long,
        val bytesAfter: Long,
        val thresholdTriggered: Boolean,
        val deletedFiles: Int,
    ) {
        val freedBytes: Long get() = (bytesBefore - bytesAfter).coerceAtLeast(0L)
    }

    fun cacheDir(context: Context): File =
        File(context.applicationContext.cacheDir, IMAGE_CACHE_DIR_NAME)

    fun calculateDiskCacheBytes(context: Context): Long =
        calculateDirectoryBytes(cacheDir(context))

    fun calculateDirectoryBytes(dir: File): Long {
        if (!dir.exists()) return 0L
        if (dir.isFile) return dir.length()
        var total = 0L
        dir.walkTopDown().forEach { f ->
            if (f.isFile) total += f.length()
        }
        return total
    }

    fun formatUsage(usedBytes: Long, capBytes: Long = MAX_CACHE_BYTES): String {
        val usedMb = usedBytes.coerceAtLeast(0L) / (1024.0 * 1024.0)
        val capMb = (capBytes / (1024L * 1024L)).coerceAtLeast(1L)
        return String.format(Locale.US, "%.1f MB / %d MB", usedMb, capMb)
    }

    /**
     * Synchronous check-and-clean helper (must be called off the main thread).
     * Always sweeps expired `.tmp` thumbnails; purges the full `image_cache` directory
     * whenever total bytes >= [maxBytes].
     */
    fun cleanIfNeeded(
        context: Context,
        maxBytes: Long = MAX_CACHE_BYTES,
        nowMs: Long = System.currentTimeMillis(),
    ): CleanResult {
        val dir = cacheDir(context)
        val res = cleanDirectoryIfNeeded(dir = dir, maxBytes = maxBytes, nowMs = nowMs)
        if (res.thresholdTriggered) {
            runCatching { BiliImageCache.clearMemoryOnly() }
        }
        return res
    }

    internal fun cleanDirectoryIfNeeded(
        dir: File,
        maxBytes: Long = MAX_CACHE_BYTES,
        nowMs: Long = System.currentTimeMillis(),
        staleAgeMs: Long = STALE_TEMP_MAX_AGE_MS,
    ): CleanResult {
        if (!dir.exists()) {
            return CleanResult(bytesBefore = 0L, bytesAfter = 0L, thresholdTriggered = false, deletedFiles = 0)
        }
        val before = calculateDirectoryBytes(dir)
        var deleted = 0

        if (before >= maxBytes) {
            deleted += deleteFilesInside(dir)
            val after = calculateDirectoryBytes(dir)
            return CleanResult(
                bytesBefore = before,
                bytesAfter = after,
                thresholdTriggered = true,
                deletedFiles = deleted,
            )
        }

        // Below threshold: sweep only expired temporary thumbnail files.
        dir.walkTopDown().forEach { f ->
            if (f.isFile && isExpiredTempFile(f, nowMs, staleAgeMs)) {
                if (f.delete()) deleted++
            }
        }
        val after = calculateDirectoryBytes(dir)
        return CleanResult(
            bytesBefore = before,
            bytesAfter = after,
            thresholdTriggered = false,
            deletedFiles = deleted,
        )
    }

    /**
     * Immediately clears both disk `image_cache` and in-memory bitmap caches.
     * Returns total disk bytes freed.
     */
    fun clearAll(context: Context): Long {
        val dir = cacheDir(context)
        val before = calculateDirectoryBytes(dir)
        deleteFilesInside(dir)
        runCatching { BiliImageCache.clearMemoryOnly() }
        val after = calculateDirectoryBytes(dir)
        return (before - after).coerceAtLeast(0L)
    }

    /**
     * Non-blocking async trigger suitable for cold-start delayed checks (e.g., 3s)
     * and platform switches. Concurrent duplicate calls are coalesced safely.
     */
    fun checkAndCleanIfNeededAsync(
        context: Context,
        delayMs: Long = 0L,
        onCompleted: ((CleanResult) -> Unit)? = null,
    ) {
        if (!running.compareAndSet(false, true)) return
        val appCtx = context.applicationContext
        BlblApp.launchIo {
            try {
                if (delayMs > 0L) delay(delayMs)
                val result = cleanIfNeeded(appCtx)
                if (result.thresholdTriggered || result.deletedFiles > 0) {
                    AppLog.i(
                        TAG,
                        "clean triggered=${result.thresholdTriggered} deleted=${result.deletedFiles} " +
                            "before=${formatUsage(result.bytesBefore)} after=${formatUsage(result.bytesAfter)}",
                    )
                }
                onCompleted?.invoke(result)
            } catch (t: Throwable) {
                AppLog.w(TAG, "async image cache clean failed", t)
            } finally {
                running.set(false)
            }
        }
    }

    private fun isExpiredTempFile(file: File, nowMs: Long, staleAgeMs: Long): Boolean {
        val name = file.name.lowercase(Locale.US)
        val isTemp = name.endsWith(".tmp") || name.endsWith(".part") || name.startsWith("tmp_")
        return isTemp && (nowMs - file.lastModified()) >= staleAgeMs
    }

    private fun deleteFilesInside(dir: File): Int {
        if (!dir.exists()) return 0
        var deleted = 0
        dir.listFiles()?.forEach { child ->
            if (child.isDirectory) {
                deleted += deleteFilesInside(child)
                child.delete()
            } else if (child.delete()) {
                deleted++
            }
        }
        return deleted
    }
}
