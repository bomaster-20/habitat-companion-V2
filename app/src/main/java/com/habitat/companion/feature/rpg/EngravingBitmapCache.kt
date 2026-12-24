package com.habitat.companion.feature.rpg

import android.content.ComponentCallbacks2
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.ImageBitmap
import com.habitat.companion.ui.state.BossPhase

/**
 * Resolution / density tiers for pre-baked stipple engraving bitmaps.
 * Quotas keep peak GPU/heap bitmap allocation tightly bounded on phones (Galaxy S21 FE)
 * and large-screen tablets (Honor Pad 10).
 */
enum class EngravingLod(
    val targetDots: Int,
    val maskSize: Int,
    val maxEntries: Int,
) {
    THUMB(targetDots = 4_500, maskSize = 144, maxEntries = 16),
    HALF_SCREEN(targetDots = 11_500, maskSize = 192, maxEntries = 4),
    FULL_SCREEN(targetDots = 24_000, maskSize = 240, maxEntries = 2),
}

/**
 * Deterministic cache key uniquely identifying a baked engraving plate.
 * Polarity (`isDark`), palette ink colors, damage/seal state, and locked silhouette mode
 * are all encoded so `PAPER` light and `Abyssal Mode` dark plates never collide.
 */
@Immutable
data class EngravingCacheKey(
    val assetKey: String,
    val lod: EngravingLod,
    val widthPx: Int,
    val heightPx: Int,
    val paletteKey: String,
    val progressBucket: Int,
    val brokenSeals: Int,
    val bossPhase: BossPhase,
    val highContrast: Boolean,
    val lockedSilhouette: Boolean,
)

/**
 * Pure-JVM bounded LRU tracker enforcing exact per-tier quotas without Android dependencies.
 * Unit-tested directly in `Phase5BBossesAndStippleTest`.
 */
class LruQuotaTracker<K>(
    private val maxEntries: Int,
    private val onEvict: ((K) -> Unit)? = null,
) {
    private val ordered = LinkedHashMap<K, Unit>(maxEntries.coerceAtLeast(1) + 2, 0.75f, true)

    @Synchronized
    fun touch(key: K): Boolean {
        val hit = ordered.containsKey(key)
        if (hit) ordered[key] = Unit
        return hit
    }

    @Synchronized
    fun recordPut(key: K): List<K> {
        ordered[key] = Unit
        val evicted = mutableListOf<K>()
        while (ordered.size > maxEntries) {
            val eldest = ordered.entries.iterator().next().key
            ordered.remove(eldest)
            evicted.add(eldest)
            onEvict?.invoke(eldest)
        }
        return evicted
    }

    @Synchronized
    fun remove(key: K) {
        ordered.remove(key)
    }

    @Synchronized
    fun clear(): List<K> {
        val all = ordered.keys.toList()
        ordered.clear()
        all.forEach { onEvict?.invoke(it) }
        return all
    }

    @Synchronized
    fun size(): Int = ordered.size

    @Synchronized
    fun keysSnapshot(): List<K> = ordered.keys.toList()
}

/**
 * Snapshot of current entry counts across all three LOD buckets.
 */
data class EngravingCacheStats(
    val thumbCount: Int,
    val halfScreenCount: Int,
    val fullScreenCount: Int,
) {
    val totalCount: Int get() = thumbCount + halfScreenCount + fullScreenCount
}

/**
 * Bounded thread-safe LRU cache holding baked [ImageBitmap] engraving plates per [EngravingLod].
 *
 * Quotas:
 * - [EngravingLod.FULL_SCREEN]: max `2`
 * - [EngravingLod.HALF_SCREEN]: max `4`
 * - [EngravingLod.THUMB]: max `16`
 */
object EngravingBitmapCache {

    private class TierStore(val lod: EngravingLod) {
        val bitmaps = HashMap<EngravingCacheKey, ImageBitmap>(lod.maxEntries + 2)
        val lru = LruQuotaTracker<EngravingCacheKey>(lod.maxEntries) { evicted ->
            bitmaps.remove(evicted)
        }
    }

    private val stores: Map<EngravingLod, TierStore> = mapOf(
        EngravingLod.THUMB to TierStore(EngravingLod.THUMB),
        EngravingLod.HALF_SCREEN to TierStore(EngravingLod.HALF_SCREEN),
        EngravingLod.FULL_SCREEN to TierStore(EngravingLod.FULL_SCREEN),
    )

    private val lock = Any()

    fun get(key: EngravingCacheKey): ImageBitmap? = synchronized(lock) {
        val store = stores[key.lod] ?: return null
        val hit = store.bitmaps[key] ?: return null
        store.lru.touch(key)
        hit
    }

    fun put(key: EngravingCacheKey, bitmap: ImageBitmap) {
        synchronized(lock) {
            val store = stores[key.lod] ?: return
            store.bitmaps[key] = bitmap
            store.lru.recordPut(key)
        }
    }

    /**
     * Returns the highest-quality already-cached bitmap matching the same asset and visual polarity
     * so `HALF_SCREEN` and `FULL_SCREEN` can display an instant preview before their high-LOD bake completes.
     */
    fun bestAvailableFallback(
        assetKey: String,
        paletteKey: String,
        lockedSilhouette: Boolean,
        preferredLod: EngravingLod,
    ): ImageBitmap? = synchronized(lock) {
        val searchOrder = when (preferredLod) {
            EngravingLod.FULL_SCREEN -> listOf(EngravingLod.FULL_SCREEN, EngravingLod.HALF_SCREEN, EngravingLod.THUMB)
            EngravingLod.HALF_SCREEN -> listOf(EngravingLod.HALF_SCREEN, EngravingLod.THUMB, EngravingLod.FULL_SCREEN)
            EngravingLod.THUMB -> listOf(EngravingLod.THUMB, EngravingLod.HALF_SCREEN, EngravingLod.FULL_SCREEN)
        }
        for (lod in searchOrder) {
            val store = stores[lod] ?: continue
            val candidate = store.bitmaps.entries.firstOrNull { (k, _) ->
                k.assetKey == assetKey &&
                    k.paletteKey == paletteKey &&
                    k.lockedSilhouette == lockedSilhouette
            }?.value
            if (candidate != null) return candidate
        }
        null
    }

    /**
     * Responds to `Application.onTrimMemory(level)`.
     * Avoids deprecated `TRIM_MEMORY_RUNNING_*` thresholds where unnecessary while aggressively
     * releasing large full-screen / half-screen plates under memory pressure.
     */
    @Suppress("DEPRECATION")
    fun trimMemory(level: Int) = synchronized(lock) {
        when {
            level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND ||
                level >= ComponentCallbacks2.TRIM_MEMORY_COMPLETE -> clearAllLocked()
            level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN -> {
                stores[EngravingLod.FULL_SCREEN]?.let {
                    it.lru.clear()
                    it.bitmaps.clear()
                }
                stores[EngravingLod.HALF_SCREEN]?.let {
                    it.lru.clear()
                    it.bitmaps.clear()
                }
            }
            level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW -> {
                stores[EngravingLod.FULL_SCREEN]?.let {
                    it.lru.clear()
                    it.bitmaps.clear()
                }
            }
            else -> Unit
        }
    }

    fun clearAll() = synchronized(lock) {
        clearAllLocked()
    }

    private fun clearAllLocked() {
        stores.values.forEach {
            it.lru.clear()
            it.bitmaps.clear()
        }
        BossRigLayerCache.clearAll()
    }

    fun snapshotCounts(): EngravingCacheStats = synchronized(lock) {
        EngravingCacheStats(
            thumbCount = stores[EngravingLod.THUMB]?.bitmaps?.size ?: 0,
            halfScreenCount = stores[EngravingLod.HALF_SCREEN]?.bitmaps?.size ?: 0,
            fullScreenCount = stores[EngravingLod.FULL_SCREEN]?.bitmaps?.size ?: 0,
        )
    }
}
