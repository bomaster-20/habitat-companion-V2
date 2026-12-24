package com.habitat.companion.feature.rpg

import androidx.compose.runtime.Immutable
import com.habitat.companion.ui.state.BossId
import com.habitat.companion.ui.state.FocusArtworkId
import com.habitat.companion.ui.state.PointCloudSlot
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Memory-compact Structure-of-Arrays point cloud representation (normalized 0..1 coordinates).
 * Backed directly by [EngravingMaskEngine]'s two-stage tonal-mask + blue-noise stipple pipeline
 * so all 52 curated bosses and 11 Focus artworks share one cohesive procedural engraving source.
 */
@Immutable
class PointCloudData(
    val count: Int,
    val x: FloatArray,
    val y: FloatArray,
    val size: FloatArray,
    val alpha: FloatArray,
    val layer: ByteArray, // 0 = light midtone, 1 = core engraving body, 2 = bright rim/accent
    val motionGroup: ByteArray = ByteArray(count) { i ->
        when (layer[i].toInt()) {
            0 -> 4
            2 -> 2
            else -> 0
        }.toByte()
    },
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is PointCloudData) return false
        return count == other.count &&
            x.contentEquals(other.x) &&
            y.contentEquals(other.y) &&
            size.contentEquals(other.size) &&
            alpha.contentEquals(other.alpha) &&
            layer.contentEquals(other.layer) &&
            motionGroup.contentEquals(other.motionGroup)
    }

    override fun hashCode(): Int {
        var result = count
        result = 31 * result + x.contentHashCode()
        result = 31 * result + y.contentHashCode()
        result = 31 * result + size.contentHashCode()
        result = 31 * result + alpha.contentHashCode()
        result = 31 * result + layer.contentHashCode()
        result = 31 * result + motionGroup.contentHashCode()
        return result
    }
}

private data class PointCloudCacheKey(
    val assetKey: String,
    val bossId: BossId?,
    val focusArtworkId: FocusArtworkId?,
    val seed: Long,
    val targetCount: Int,
)

/**
 * Cached bridge between [PointCloudSlot] callers (including ASCII Glyph rasterization)
 * and the Phase 5B [EngravingMaskEngine] two-stage engraving pipeline.
 */
object PointCloudProvider {
    private const val MAX_CACHE_ENTRIES = 64
    private const val BIN_MAGIC = 0x48425043 // "HBPC"
    private const val BIN_VERSION: Short = 1
    private const val HEADER_BYTES = 10
    private const val RECORD_BYTES = 17

    private val cache = object : LinkedHashMap<PointCloudCacheKey, PointCloudData>(72, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<PointCloudCacheKey, PointCloudData>?): Boolean {
            return size > MAX_CACHE_ENTRIES
        }
    }

    fun getOrGenerate(
        slot: PointCloudSlot,
        targetCount: Int = 2500,
        rawBytesProvider: ((String) -> ByteArray?)? = null,
    ): PointCloudData {
        val safeCount = targetCount.coerceIn(600, 12_000)
        val key = PointCloudCacheKey(slot.assetKey, slot.bossId, slot.focusArtworkId, slot.seed, safeCount)
        synchronized(cache) {
            cache[key]?.let { return it }
        }

        val decoded = if (slot.bakedAssetReady && rawBytesProvider != null) {
            rawBytesProvider(slot.assetKey)?.let { parseBinaryPointCloud(it) }
        } else {
            null
        }

        val result = decoded ?: generateFromEngraving(slot = slot, targetCount = safeCount)
        synchronized(cache) {
            cache[key] = result
        }
        return result
    }

    fun clearCache() {
        synchronized(cache) {
            cache.clear()
        }
    }

    /**
     * Parses a pre-baked binary point cloud (`res/raw/<assetKey>.bin`) when bundled offline.
     */
    fun parseBinaryPointCloud(bytes: ByteArray): PointCloudData? {
        if (bytes.size < HEADER_BYTES) return null
        return try {
            val headerBuf = ByteBuffer.wrap(bytes, 0, HEADER_BYTES).order(ByteOrder.BIG_ENDIAN)
            if (headerBuf.int != BIN_MAGIC) return null
            val leHeader = ByteBuffer.wrap(bytes, 4, 6).order(ByteOrder.LITTLE_ENDIAN)
            val version = leHeader.short
            if (version != BIN_VERSION) return null
            val count = leHeader.int
            if (count <= 0 || count > 24_000) return null
            if (bytes.size < HEADER_BYTES + count * RECORD_BYTES) return null

            val body = ByteBuffer.wrap(bytes, HEADER_BYTES, count * RECORD_BYTES).order(ByteOrder.LITTLE_ENDIAN)
            val xs = FloatArray(count)
            val ys = FloatArray(count)
            val sizes = FloatArray(count)
            val alphas = FloatArray(count)
            val layers = ByteArray(count)
            for (i in 0 until count) {
                xs[i] = body.float.coerceIn(0f, 1f)
                ys[i] = body.float.coerceIn(0f, 1f)
                sizes[i] = body.float.coerceIn(0.3f, 2f)
                alphas[i] = body.float.coerceIn(0.05f, 1f)
                layers[i] = body.get()
            }
            PointCloudData(count, xs, ys, sizes, alphas, layers)
        } catch (_: Exception) {
            null
        }
    }

    private fun generateFromEngraving(
        slot: PointCloudSlot,
        targetCount: Int,
    ): PointCloudData {
        val spec = resolveSpec(slot)
        val engraving = EngravingMaskEngine.rasterizeStipple(
            spec = spec,
            targetDots = targetCount,
            maskSize = 144,
        )
        val count = engraving.count
        val layers = ByteArray(count) { i ->
            val flag = engraving.flags[i].toInt()
            when {
                (flag and 1) != 0 -> 2
                (flag and 2) != 0 -> 2
                engraving.tone[i] > 0.42f -> 1
                else -> 0
            }.toByte()
        }
        return PointCloudData(
            count = count,
            x = engraving.x,
            y = engraving.y,
            size = engraving.radius,
            alpha = engraving.tone,
            layer = layers,
        )
    }

    private fun resolveSpec(slot: PointCloudSlot): EngravingSpec = when {
        slot.bossId != null -> EngravingRegistry.specForBoss(slot.bossId)
        slot.focusArtworkId != null -> EngravingRegistry.specForFocusArtwork(slot.focusArtworkId)
        else -> EngravingRegistry.specForAssetKey(slot.assetKey)
    }
}
