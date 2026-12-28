package me.rerere.rikkahub.data.ai.tools

import java.util.concurrent.ConcurrentHashMap
import me.rerere.ai.ui.UIMessagePart
import me.rerere.ai.ui.UIMessagePart.Text

/**
 * Short-lived cache for expensive read-only tool results.
 *
 * Prevents redundant re-execution of identical read-only calls within a short TTL window.
 * Cache entries are keyed by `toolName::argsJson` and expire after [DEFAULT_TTL_MS].
 *
 * Thread-safe via ConcurrentHashMap; no eviction policy needed because entries self-expire
 * and the map is small (only active during a turn).
 */
object ToolResultCache {
    private val cache = ConcurrentHashMap<String, CacheEntry>()

    /** Default TTL: 5 seconds — long enough to catch repeated reads in a single turn,
     * short enough that stale data doesn't persist across user interactions. */
    const val DEFAULT_TTL_MS = 5_000L

    data class CacheEntry(val output: List<UIMessagePart>, val expiresAtMs: Long)

    /**
     * Retrieve a cached result if it exists and hasn't expired.
     * Returns null on miss or expiry (and removes the expired entry).
     */
    fun get(signature: String): List<UIMessagePart>? {
        val entry = cache[signature] ?: return null
        if (System.currentTimeMillis() > entry.expiresAtMs) {
            cache.remove(signature)
            return null
        }
        return entry.output
    }

    /**
     * Store a result with the given TTL.
     * Only call this for idempotent read-only tools, and only for SUCCESSFUL results —
     * caching a transient failure (timeout, network error) would make the retry 5s later
     * return the cached failure instead of re-executing.
     */
    fun put(signature: String, output: List<UIMessagePart>, ttlMs: Long = DEFAULT_TTL_MS) {
        val looksLikeFailure = output.any { part ->
            part is Text && part.text.trimStart().startsWith("{") && part.text.contains("\"error\"")
        }
        if (looksLikeFailure) return
        cache[signature] = CacheEntry(output, System.currentTimeMillis() + ttlMs)
    }

    /**
     * Invalidate all entries, or optionally only those matching a prefix.
     * Call this when a write operation occurs that might invalidate cached reads.
     */
    fun invalidate(prefix: String? = null) {
        if (prefix == null) {
            cache.clear()
        } else {
            cache.keys.removeAll { it.startsWith(prefix) }
        }
    }

    /** Clear the entire cache. Call at the start of each new turn if desired. */
    fun clear() {
        cache.clear()
    }
}

