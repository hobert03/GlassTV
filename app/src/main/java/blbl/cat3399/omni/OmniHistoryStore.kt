package blbl.cat3399.omni

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * Lightweight per-platform local watch history & search history store for
 * external platforms (`youtube`, `douyin`, `hongguo`).
 */
object OmniHistoryStore {
    private const val PREF_FILE = "omni_platform_history"
    private const val MAX_HISTORY = 60
    private const val MAX_SEARCH = 20

    private fun sp(context: Context) =
        context.applicationContext.getSharedPreferences(PREF_FILE, Context.MODE_PRIVATE)

    @Synchronized
    fun recordWatch(context: Context, item: OmniMediaItem) {
        if (item.source.isBlank() || item.id.isBlank()) return
        val stamped = item.copy(watchedAtMs = if (item.watchedAtMs > 0L) item.watchedAtMs else System.currentTimeMillis())
        val existing = listWatch(context, item.source).toMutableList()
        existing.removeAll { it.id == stamped.id }
        existing.add(0, stamped)
        saveWatchList(context, stamped.source, existing.take(MAX_HISTORY))
    }

    @Synchronized
    fun mergeWithCloud(context: Context, mode: String, cloudItems: List<OmniMediaItem>): List<OmniMediaItem> {
        val local = listWatch(context, mode)
        val merged = LinkedHashMap<String, OmniMediaItem>()
        for (item in local) {
            if (item.id.isBlank()) continue
            val normalized = if (item.source.isBlank()) item.copy(source = mode) else item
            merged[normalized.id] = normalized
        }
        val nowMs = System.currentTimeMillis()
        for ((idx, item) in cloudItems.withIndex()) {
            if (item.id.isBlank()) continue
            val normalized = (if (item.source.isBlank()) item.copy(source = mode) else item).let {
                // Cloud FEhistory items may omit watchedAt; preserve cloud recency order without losing to stale local entries.
                if (it.watchedAtMs > 0L) it else it.copy(watchedAtMs = nowMs - idx * 1000L)
            }
            val prev = merged[normalized.id]
            if (prev == null) {
                merged[normalized.id] = normalized
            } else {
                // Prefer cloud resume position when cloud has a newer or further progressSec.
                val bestProgress = when {
                    normalized.progressSec > 0 && normalized.watchedAtMs >= prev.watchedAtMs -> normalized.progressSec
                    normalized.progressSec > prev.progressSec -> normalized.progressSec
                    else -> prev.progressSec
                }
                val winner = if (normalized.watchedAtMs >= prev.watchedAtMs) normalized else prev
                merged[normalized.id] = winner.copy(
                    progressSec = bestProgress,
                    cover = normalized.cover.ifBlank { prev.cover },
                    title = normalized.title.ifBlank { prev.title },
                    author = normalized.author.ifBlank { prev.author },
                    authorId = normalized.authorId.ifBlank { prev.authorId },
                )
            }
        }
        val sorted = merged.values
            .sortedByDescending { it.watchedAtMs }
            .take(MAX_HISTORY)
        saveWatchList(context, mode, sorted)
        return sorted
    }

    private fun saveWatchList(context: Context, mode: String, items: List<OmniMediaItem>) {
        val arr = JSONArray()
        items.forEach { m ->
            arr.put(
                JSONObject().apply {
                    put("source", m.source)
                    put("id", m.id)
                    put("title", m.title)
                    put("author", m.author)
                    put("authorId", m.authorId)
                    put("subtitle", m.subtitle)
                    put("badge", m.badge)
                    put("cover", m.cover)
                    put("durationSec", m.durationSec)
                    put("progressSec", m.progressSec)
                    put("isVertical", m.isVertical)
                    put("aspect", m.aspect)
                    put("watchedAtMs", m.watchedAtMs)
                },
            )
        }
        sp(context).edit().putString("watch_$mode", arr.toString()).apply()
    }

    @Synchronized
    fun listWatch(context: Context, mode: String): List<OmniMediaItem> {
        val raw = sp(context).getString("watch_$mode", null) ?: return emptyList()
        val arr = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
        return buildList(arr.length()) {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                add(
                    OmniMediaItem(
                        source = obj.optString("source", mode),
                        id = obj.optString("id", ""),
                        title = obj.optString("title", ""),
                        author = obj.optString("author", ""),
                        authorId = obj.optString("authorId", ""),
                        subtitle = obj.optString("subtitle", ""),
                        badge = obj.optString("badge", ""),
                        cover = obj.optString("cover", ""),
                        durationSec = obj.optInt("durationSec", 0),
                        progressSec = obj.optInt("progressSec", 0),
                        isVertical = obj.optBoolean("isVertical", false),
                        aspect = obj.optString("aspect", "16:9"),
                        watchedAtMs = obj.optLong("watchedAtMs", 0L),
                    ),
                )
            }
        }
    }

    @Synchronized
    fun clearWatch(context: Context, mode: String) {
        sp(context).edit().remove("watch_$mode").apply()
    }

    @Synchronized
    fun recordSearch(context: Context, mode: String, keyword: String) {
        val clean = keyword.trim()
        if (mode.isBlank() || clean.isEmpty()) return
        val existing = listSearch(context, mode).toMutableList()
        existing.removeAll { it.equals(clean, ignoreCase = true) }
        existing.add(0, clean)
        val arr = JSONArray()
        existing.take(MAX_SEARCH).forEach { arr.put(it) }
        sp(context).edit().putString("search_$mode", arr.toString()).apply()
    }

    @Synchronized
    fun listSearch(context: Context, mode: String): List<String> {
        val raw = sp(context).getString("search_$mode", null) ?: return emptyList()
        val arr = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
        return buildList(arr.length()) {
            for (i in 0 until arr.length()) {
                val s = arr.optString(i, "").trim()
                if (s.isNotEmpty()) add(s)
            }
        }
    }

    @Synchronized
    fun clearSearch(context: Context, mode: String) {
        sp(context).edit().remove("search_$mode").apply()
    }
}
