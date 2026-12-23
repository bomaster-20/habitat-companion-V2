package com.habitat.companion.ui.components

import androidx.compose.runtime.Immutable
import com.habitat.companion.ui.components.bossart.buildAbyssalLeviathan
import com.habitat.companion.ui.components.bossart.buildAstralOrrery
import com.habitat.companion.ui.components.bossart.buildBoneStag
import com.habitat.companion.ui.components.bossart.buildCentipedeOfAsh
import com.habitat.companion.ui.components.bossart.buildChandelierSiphon
import com.habitat.companion.ui.components.bossart.buildColossusTitan
import com.habitat.companion.ui.components.bossart.buildCrownedIdol
import com.habitat.companion.ui.components.bossart.buildDivingBellHusk
import com.habitat.companion.ui.components.bossart.buildEventHorizon
import com.habitat.companion.ui.components.bossart.buildFallenSeraph
import com.habitat.companion.ui.components.bossart.buildGlassJellyfish
import com.habitat.companion.ui.components.bossart.buildGoblinStalker
import com.habitat.companion.ui.components.bossart.buildHollowKnight
import com.habitat.companion.ui.components.bossart.buildHoundOfAsh
import com.habitat.companion.ui.components.bossart.buildIronGolem
import com.habitat.companion.ui.components.bossart.buildKrakenMaw
import com.habitat.companion.ui.components.bossart.buildLanternAngler
import com.habitat.companion.ui.components.bossart.buildObeliskEclipse
import com.habitat.companion.ui.components.bossart.buildOrcWarlord
import com.habitat.companion.ui.components.bossart.buildPaleMoth
import com.habitat.companion.ui.components.bossart.buildRibcageMaw
import com.habitat.companion.ui.components.bossart.buildRingedLeviathan
import com.habitat.companion.ui.components.bossart.buildShroudedReaper
import com.habitat.companion.ui.components.bossart.buildSunkenCathedral
import com.habitat.companion.ui.components.bossart.buildThreeHeadedHydra
import com.habitat.companion.ui.components.bossart.buildTideMantis
import com.habitat.companion.ui.components.bossart.buildTwistedRoots
import com.habitat.companion.ui.components.bossart.buildVoidEye
import com.habitat.companion.ui.components.bossart.buildWeepingMask
import com.habitat.companion.ui.components.bossart.buildWidowSpider
import com.habitat.companion.ui.state.BossId
import com.habitat.companion.ui.state.FocusArtworkId
import com.habitat.companion.ui.state.PointCloudSlot
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Memory-compact Structure-of-Arrays point cloud representation (normalized 0..1 coordinates).
 * Designed for batched drawPoints rendering and seamless swap-in of offline-baked res/raw/<assetKey>.bin files.
 */
@Immutable
class PointCloudData(
    val count: Int,
    val x: FloatArray,
    val y: FloatArray,
    val size: FloatArray,
    val alpha: FloatArray,
    val layer: ByteArray, // 0 = ambient stardust, 1 = core body, 2 = bright rim/accent
    val motionGroup: ByteArray = ByteArray(count) { i ->
        when (layer[i].toInt()) {
            0 -> 4 // RISE_MOTE
            2 -> 2 // ORBIT_RING / bright accent
            else -> 0 // CORE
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

internal class PointCloudBuilder(capacity: Int) {
    private var idx = 0
    private val xs = FloatArray(capacity)
    private val ys = FloatArray(capacity)
    private val sizes = FloatArray(capacity)
    private val alphas = FloatArray(capacity)
    private val layers = ByteArray(capacity)
    private val motionGroups = ByteArray(capacity)

    fun add(x: Float, y: Float, size: Float, alpha: Float, layer: Int, motionGroup: Int = layerToDefaultMotion(layer)) {
        if (idx >= xs.size) return
        if (!x.isFinite() || !y.isFinite()) return
        if (x < 0.01f || x > 0.99f || y < 0.01f || y > 0.99f) return
        xs[idx] = x
        ys[idx] = y
        sizes[idx] = size.coerceIn(0.38f, 1.65f)
        alphas[idx] = alpha.coerceIn(0.08f, 1f)
        layers[idx] = layer.toByte()
        motionGroups[idx] = motionGroup.coerceIn(0, 7).toByte()
        idx++
    }

    private fun layerToDefaultMotion(layer: Int): Int = when (layer) {
        0 -> 4 // RISE_MOTE
        2 -> 2 // ORBIT_RING
        else -> 0 // CORE
    }

    fun remaining(): Int = xs.size - idx

    fun build(): PointCloudData {
        if (idx == xs.size) {
            return PointCloudData(idx, xs, ys, sizes, alphas, layers, motionGroups)
        }
        return PointCloudData(
            count = idx,
            x = xs.copyOf(idx),
            y = ys.copyOf(idx),
            size = sizes.copyOf(idx),
            alpha = alphas.copyOf(idx),
            layer = layers.copyOf(idx),
            motionGroup = motionGroups.copyOf(idx),
        )
    }
}

internal fun gaussianNoise(rng: Random): Float {
    val u1 = rng.nextFloat().coerceAtLeast(1e-5f)
    val u2 = rng.nextFloat()
    return (sqrt(-2.0 * kotlin.math.ln(u1.toDouble())) * cos(2.0 * PI * u2.toDouble())).toFloat()
}

private data class PointCloudCacheKey(
    val assetKey: String,
    val bossId: BossId?,
    val focusArtworkId: FocusArtworkId?,
    val seed: Long,
    val targetCount: Int,
)

object PointCloudProvider {
    private const val MAX_CACHE_ENTRIES = 40
    private const val BIN_MAGIC = 0x48425043 // "HBPC"
    private const val BIN_VERSION: Short = 1
    private const val HEADER_BYTES = 10 // 4 (magic) + 2 (version) + 4 (count)
    private const val RECORD_BYTES = 17 // 4*Float + 1*Byte

    private val cache = object : LinkedHashMap<PointCloudCacheKey, PointCloudData>(48, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<PointCloudCacheKey, PointCloudData>?): Boolean {
            return size > MAX_CACHE_ENTRIES
        }
    }

    fun getOrGenerate(
        slot: PointCloudSlot,
        targetCount: Int = 2500,
        rawBytesProvider: ((String) -> ByteArray?)? = null,
    ): PointCloudData {
        val safeCount = targetCount.coerceIn(400, 3200)
        val key = PointCloudCacheKey(slot.assetKey, slot.bossId, slot.focusArtworkId, slot.seed, safeCount)
        synchronized(cache) {
            cache[key]?.let { return it }
        }

        val decoded = if (slot.bakedAssetReady && rawBytesProvider != null) {
            rawBytesProvider(slot.assetKey)?.let { parseBinaryPointCloud(it) }
        } else {
            null
        }

        val result = decoded ?: generateProceduralCloud(
            slot = slot,
            targetCount = safeCount,
        )

        synchronized(cache) {
            cache[key] = result
        }
        return result
    }

    /**
     * Parses a pre-baked binary point cloud (`res/raw/<assetKey>.bin`).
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
            if (count <= 0 || count > 20_000) return null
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
        } catch (_: Throwable) {
            null
        }
    }

    private fun generateProceduralCloud(
        slot: PointCloudSlot,
        targetCount: Int,
    ): PointCloudData {
        val rng = Random(slot.seed)
        val builder = PointCloudBuilder(targetCount)

        when {
            slot.bossId != null -> generateBoss(slot.bossId, builder, rng, targetCount)
            slot.focusArtworkId != null -> generateFocusArtwork(slot.focusArtworkId, builder, rng, targetCount)
            else -> buildStarlightSanctum(builder, rng, targetCount)
        }

        return builder.build()
    }

    private fun generateBoss(
        bossId: BossId,
        out: PointCloudBuilder,
        rng: Random,
        total: Int,
    ) {
        when (bossId) {
            // Cosmic
            BossId.EVENT_HORIZON -> buildEventHorizon(out, rng, total)
            BossId.RINGED_LEVIATHAN -> buildRingedLeviathan(out, rng, total)
            BossId.OBELISK_ECLIPSE -> buildObeliskEclipse(out, rng, total)
            BossId.SUNKEN_CATHEDRAL -> buildSunkenCathedral(out, rng, total)
            BossId.VOID_EYE -> buildVoidEye(out, rng, total)
            // Beasts
            BossId.ABYSSAL_LEVIATHAN -> buildAbyssalLeviathan(out, rng, total)
            BossId.GLASS_JELLYFISH -> buildGlassJellyfish(out, rng, total)
            BossId.KRAKEN_MAW -> buildKrakenMaw(out, rng, total)
            BossId.HOUND_OF_ASH -> buildHoundOfAsh(out, rng, total)
            BossId.BONE_STAG -> buildBoneStag(out, rng, total)
            // Humanoids
            BossId.FALLEN_SERAPH -> buildFallenSeraph(out, rng, total)
            BossId.COLOSSUS_TITAN -> buildColossusTitan(out, rng, total)
            BossId.ORC_WARLORD -> buildOrcWarlord(out, rng, total)
            BossId.GOBLIN_STALKER -> buildGoblinStalker(out, rng, total)
            BossId.HOLLOW_KNIGHT -> buildHollowKnight(out, rng, total)
            // Horrors
            BossId.THREE_HEADED_HYDRA -> buildThreeHeadedHydra(out, rng, total)
            BossId.WIDOW_SPIDER -> buildWidowSpider(out, rng, total)
            BossId.PALE_MOTH -> buildPaleMoth(out, rng, total)
            BossId.IRON_GOLEM -> buildIronGolem(out, rng, total)
            BossId.CROWNED_IDOL -> buildCrownedIdol(out, rng, total)
            // Extra Batch 1 (21..30)
            BossId.LANTERN_ANGLER -> buildLanternAngler(out, rng, total)
            BossId.DIVING_BELL_HUSK -> buildDivingBellHusk(out, rng, total)
            BossId.SHROUDED_REAPER -> buildShroudedReaper(out, rng, total)
            BossId.CENTIPEDE_OF_ASH -> buildCentipedeOfAsh(out, rng, total)
            BossId.ASTRAL_ORRERY -> buildAstralOrrery(out, rng, total)
            BossId.RIBCAGE_MAW -> buildRibcageMaw(out, rng, total)
            BossId.TIDE_MANTIS -> buildTideMantis(out, rng, total)
            BossId.CHANDELIER_SIPHON -> buildChandelierSiphon(out, rng, total)
            BossId.WEEPING_MASK -> buildWeepingMask(out, rng, total)
            BossId.TWISTED_ROOTS -> buildTwistedRoots(out, rng, total)
        }
    }

    private fun generateFocusArtwork(
        artworkId: FocusArtworkId,
        out: PointCloudBuilder,
        rng: Random,
        total: Int,
    ) {
        when (artworkId) {
            FocusArtworkId.STARLIGHT_SANCTUM, FocusArtworkId.FOLLOW_BOSS -> buildStarlightSanctum(out, rng, total)
            FocusArtworkId.CALM_NEBULA -> buildCalmNebula(out, rng, total)
            FocusArtworkId.ORBITAL_ASTROLABE -> buildOrbitalAstrolabe(out, rng, total)
            FocusArtworkId.SILENT_HOURGLASS -> buildSilentHourglass(out, rng, total)
            FocusArtworkId.DROWNED_TRENCH -> buildDrownedTrench(out, rng, total)
            FocusArtworkId.ECLIPSE_APERTURE -> buildEclipseAperture(out, rng, total)
            FocusArtworkId.SILENT_HORIZON -> buildSilentHorizon(out, rng, total)
            FocusArtworkId.PALE_SPIRE -> buildPaleSpire(out, rng, total)
            FocusArtworkId.ABYSSAL_BEACON -> buildAbyssalBeacon(out, rng, total)
            FocusArtworkId.CINDER_HEARTH -> buildCinderHearth(out, rng, total)
            FocusArtworkId.SUNKEN_IDOL -> buildSunkenIdolFocus(out, rng, total)
        }
    }

    /** Ambient Focus 1: Serene suspended constellation dome + calm orbital halo. */
    private fun buildStarlightSanctum(out: PointCloudBuilder, rng: Random, total: Int) {
        val cx = 0.50f
        val cy = 0.44f
        val domeR = 0.25f

        val ringCount = (total * 0.34f).toInt()
        for (i in 0 until ringCount) {
            val a = rng.nextFloat() * 2f * PI.toFloat()
            val rad = domeR + gaussianNoise(rng) * 0.015f
            val px = cx + cos(a) * rad
            val py = cy + sin(a) * rad * 0.72f
            out.add(px, py, 0.80f + rng.nextFloat() * 0.35f, 0.52f + rng.nextFloat() * 0.45f, if (i % 5 == 0) 2 else 1)
        }

        val coreCount = (total * 0.36f).toInt()
        for (i in 0 until coreCount) {
            val a = rng.nextFloat() * 2f * PI.toFloat()
            val r = rng.nextFloat().pow(0.6f) * 0.14f
            val px = cx + cos(a) * r
            val py = cy + sin(a) * r
            val centerDist = r / 0.14f
            out.add(px, py, 0.55f + (1f - centerDist) * 0.48f, (1f - centerDist * 0.65f) * 0.85f, if (r < 0.05f) 2 else 1)
        }

        while (out.remaining() > 0) {
            val sx = rng.nextFloat()
            val sy = rng.nextFloat()
            val dist = hypot(sx - cx, sy - cy)
            out.add(sx, sy, 0.44f + rng.nextFloat() * 0.32f, (0.14f + (1f - dist).coerceIn(0f, 1f) * 0.28f), 0)
        }
    }

    /** Ambient Focus 2: Soft multi-arm galactic mist swirl with tranquil negative space. */
    private fun buildCalmNebula(out: PointCloudBuilder, rng: Random, total: Int) {
        val cx = 0.50f
        val cy = 0.46f
        val arms = 3
        val cloudPts = (total * 0.84f).toInt()
        for (i in 0 until cloudPts) {
            val arm = i % arms
            val t = rng.nextFloat().pow(0.75f)
            val r = 0.06f + t * 0.36f
            val theta = arm * (2f * PI.toFloat() / arms) + t * 2.9f + gaussianNoise(rng) * (0.06f + t * 0.18f)
            val px = cx + cos(theta) * r
            val py = cy + sin(theta) * r * 0.74f
            val density = (1f - t * 0.68f).coerceIn(0.18f, 1f)
            out.add(px, py, 0.54f + density * 0.48f, density * 0.82f, if (t < 0.25f && rng.nextFloat() < 0.45f) 2 else 1)
        }
        while (out.remaining() > 0) {
            out.add(rng.nextFloat(), rng.nextFloat(), 0.44f, 0.14f + rng.nextFloat() * 0.26f, 0)
        }
    }

    /** Ambient Focus 3: Triple intersecting precision astrolabe gimbals. */
    private fun buildOrbitalAstrolabe(out: PointCloudBuilder, rng: Random, total: Int) {
        val cx = 0.50f
        val cy = 0.45f
        val gimbals = listOf(
            Triple(0.30f, 0.94f, 0.35f),
            Triple(0.24f, 0.34f, -0.52f),
            Triple(0.17f, 0.55f, 0.78f),
        )
        val ringPts = (total * 0.78f).toInt()
        for (i in 0 until ringPts) {
            val (radius, flatten, tilt) = gimbals[i % gimbals.size]
            val a = rng.nextFloat() * 2f * PI.toFloat()
            val lx = cos(a) * radius
            val ly = sin(a) * radius * flatten
            val px = cx + lx * cos(tilt) - ly * sin(tilt) + gaussianNoise(rng) * 0.004f
            val py = cy + lx * sin(tilt) + ly * cos(tilt) + gaussianNoise(rng) * 0.004f
            val isTick = ((a * 12f / PI.toFloat()).toInt() % 4 == 0)
            out.add(px, py, if (isTick) 1.05f else 0.72f, if (isTick) 0.95f else 0.62f, if (isTick) 2 else 1)
        }
        // Central pivot star
        val centerPts = (total * 0.10f).toInt()
        for (i in 0 until centerPts) {
            val a = rng.nextFloat() * 2f * PI.toFloat()
            val r = abs(gaussianNoise(rng)) * 0.025f
            out.add(cx + cos(a) * r, cy + sin(a) * r, 1.0f, 0.92f, 2)
        }
        while (out.remaining() > 0) {
            out.add(rng.nextFloat(), rng.nextFloat(), 0.44f, 0.14f + rng.nextFloat() * 0.24f, 0)
        }
    }

    /** Ambient Focus 4: Geometric pinched double-cone sandglass silhouette. */
    private fun buildSilentHourglass(out: PointCloudBuilder, rng: Random, total: Int) {
        val cx = 0.50f
        val topY = 0.16f
        val botY = 0.78f
        val midY = (topY + botY) * 0.5f

        val framePts = (total * 0.45f).toInt()
        for (i in 0 until framePts) {
            val upper = i % 2 == 0
            val t = rng.nextFloat()
            val py = if (upper) topY + t * (midY - topY) else midY + t * (botY - midY)
            val pinch = if (upper) 1f - t else t
            val halfW = 0.024f + pinch.pow(0.85f) * 0.19f
            val onEdge = rng.nextFloat() < 0.75f
            val side = if (rng.nextBoolean()) 1f else -1f
            val px = cx + (if (onEdge) side else (rng.nextFloat() * 2f - 1f) * 0.85f) * halfW
            out.add(px, py, if (onEdge) 0.95f else 0.58f, if (onEdge) 0.92f else 0.28f, if (onEdge) 2 else 1)
        }

        // Falling sand stream & lower dune mound
        val sandPts = (total * 0.42f).toInt()
        for (i in 0 until sandPts) {
            val inStream = rng.nextFloat() < 0.22f
            if (inStream) {
                val py = midY + rng.nextFloat() * (botY - midY - 0.04f)
                out.add(cx + gaussianNoise(rng) * 0.005f, py, 0.85f, 0.90f, 2)
            } else {
                val u = rng.nextFloat() * 2f - 1f
                val h = (1f - abs(u)).pow(1.2f) * 0.12f * rng.nextFloat()
                val py = botY - h - 0.01f
                val px = cx + u * 0.16f
                out.add(px, py, 0.70f, 0.65f + (1f - abs(u)) * 0.30f, 1)
            }
        }
        while (out.remaining() > 0) {
            out.add(rng.nextFloat(), rng.nextFloat(), 0.42f, 0.12f + rng.nextFloat() * 0.22f, 0)
        }
    }

    /** Ambient Focus 5: Drowned Trench — layered underwater cliffs + rising bioluminescent motes. */
    private fun buildDrownedTrench(out: PointCloudBuilder, rng: Random, total: Int) {
        val cliffPts = (total * 0.56f).toInt()
        for (i in 0 until cliffPts) {
            val side = if (i % 2 == 0) -1f else 1f
            val y = 0.16f + rng.nextFloat() * 0.78f
            val canyonHalf = 0.08f + (1f - y).pow(0.9f) * 0.22f
            val x = 0.50f + side * (canyonHalf + rng.nextFloat().pow(0.6f) * 0.30f)
            out.add(x, y, 0.72f, 0.52f + (1f - y) * 0.30f, if (abs(x - 0.5f) < canyonHalf + 0.04f) 2 else 1, motionGroup = 6)
        }
        val motes = (total * 0.28f).toInt()
        for (i in 0 until motes) {
            out.add(0.32f + rng.nextFloat() * 0.36f, 0.12f + rng.nextFloat() * 0.78f, 0.85f, 0.72f, 2, motionGroup = 4)
        }
        while (out.remaining() > 0) {
            out.add(rng.nextFloat(), rng.nextFloat(), 0.40f, 0.12f + rng.nextFloat() * 0.18f, 0, motionGroup = 4)
        }
    }

    /** Ambient Focus 6: Eclipse Aperture — razor solar corona around a quiet obsidian disk. */
    private fun buildEclipseAperture(out: PointCloudBuilder, rng: Random, total: Int) {
        val cx = 0.50f
        val cy = 0.46f
        val coronaPts = (total * 0.72f).toInt()
        for (i in 0 until coronaPts) {
            val a = rng.nextFloat() * 2f * PI.toFloat()
            val flare = 0.20f + abs(gaussianNoise(rng)) * 0.09f
            val px = cx + cos(a) * flare
            val py = cy + sin(a) * flare
            out.add(px, py, if (flare < 0.23f) 1.02f else 0.60f, (1f - (flare - 0.20f) / 0.24f).coerceIn(0.18f, 0.98f), if (flare < 0.23f) 2 else 1, motionGroup = 5)
        }
        while (out.remaining() > 0) {
            out.add(rng.nextFloat(), rng.nextFloat(), 0.42f, 0.10f + rng.nextFloat() * 0.20f, 0, motionGroup = 4)
        }
    }

    /** Ambient Focus 7: Silent Horizon — tranquil sea line + mirrored moonlight path. */
    private fun buildSilentHorizon(out: PointCloudBuilder, rng: Random, total: Int) {
        val hy = 0.50f
        val bandPts = (total * 0.40f).toInt()
        for (i in 0 until bandPts) {
            val x = 0.08f + rng.nextFloat() * 0.84f
            out.add(x, hy + gaussianNoise(rng) * 0.008f, 0.78f, 0.72f, 2, motionGroup = 6)
        }
        val reflectPts = (total * 0.36f).toInt()
        for (i in 0 until reflectPts) {
            val t = rng.nextFloat()
            val halfW = 0.025f + t * 0.16f
            val x = 0.50f + (rng.nextFloat() * 2f - 1f) * halfW
            val y = hy + 0.02f + t * 0.34f
            out.add(x, y, 0.72f, (1f - t * 0.5f) * 0.88f, if (t < 0.25f) 2 else 1, motionGroup = 5)
        }
        while (out.remaining() > 0) {
            out.add(rng.nextFloat(), rng.nextFloat() * 0.48f, 0.44f, 0.16f + rng.nextFloat() * 0.28f, 0, motionGroup = 4)
        }
    }

    /** Ambient Focus 8: Pale Spire — monolithic obelisk towering above low rolling mist. */
    private fun buildPaleSpire(out: PointCloudBuilder, rng: Random, total: Int) {
        val cx = 0.50f
        val spirePts = (total * 0.58f).toInt()
        for (i in 0 until spirePts) {
            val t = rng.nextFloat()
            val halfW = 0.015f + t * 0.095f
            val u = rng.nextFloat() * 2f - 1f
            out.add(cx + u * halfW, 0.12f + t * 0.70f, 0.82f, 0.74f, if (abs(u) > 0.82f) 2 else 1, motionGroup = 0)
        }
        val mistPts = (total * 0.26f).toInt()
        for (i in 0 until mistPts) {
            out.add(0.10f + rng.nextFloat() * 0.80f, 0.72f + rng.nextFloat() * 0.20f, 0.62f, 0.42f, 0, motionGroup = 6)
        }
        while (out.remaining() > 0) {
            out.add(rng.nextFloat(), rng.nextFloat(), 0.42f, 0.12f + rng.nextFloat() * 0.22f, 0, motionGroup = 4)
        }
    }

    /** Ambient Focus 9: Abyssal Beacon — lighthouse beam sweeping calm darkness. */
    private fun buildAbyssalBeacon(out: PointCloudBuilder, rng: Random, total: Int) {
        val bx = 0.50f
        val by = 0.34f
        val beamPts = (total * 0.52f).toInt()
        for (i in 0 until beamPts) {
            val side = if (i % 2 == 0) 1f else -1f
            val t = rng.nextFloat()
            val px = bx + side * t * 0.44f
            val spread = 0.018f + t * 0.12f
            val py = by + (rng.nextFloat() * 2f - 1f) * spread
            out.add(px, py, 0.76f, (1f - t * 0.65f) * 0.86f, if (t < 0.2f) 2 else 1, motionGroup = 5)
        }
        val corePts = (total * 0.26f).toInt()
        for (i in 0 until corePts) {
            val y = by + rng.nextFloat() * 0.52f
            out.add(bx + (rng.nextFloat() * 2f - 1f) * 0.04f, y, 0.86f, 0.82f, 1, motionGroup = 0)
        }
        while (out.remaining() > 0) {
            out.add(rng.nextFloat(), rng.nextFloat(), 0.42f, 0.12f + rng.nextFloat() * 0.20f, 0, motionGroup = 4)
        }
    }

    /** Ambient Focus 10: Cinder Hearth — warm geometric campfire mound with rising ember column. */
    private fun buildCinderHearth(out: PointCloudBuilder, rng: Random, total: Int) {
        val cx = 0.50f
        val flamePts = (total * 0.60f).toInt()
        for (i in 0 until flamePts) {
            val t = rng.nextFloat()
            val w = (1f - t).pow(0.85f) * 0.18f
            val px = cx + (rng.nextFloat() * 2f - 1f) * w + sin(t * 9f) * 0.016f
            val py = 0.76f - t * 0.52f
            out.add(px, py, 0.86f, (1f - t * 0.45f) * 0.92f, if (t < 0.35f) 2 else 1, motionGroup = 4)
        }
        while (out.remaining() > 0) {
            out.add(cx + gaussianNoise(rng) * 0.20f, 0.12f + rng.nextFloat() * 0.76f, 0.48f, 0.24f, 0, motionGroup = 4)
        }
    }

    /** Ambient Focus 11: Sunken Idol — serene crowned meditation glyph ringed by floating runes. */
    private fun buildSunkenIdolFocus(out: PointCloudBuilder, rng: Random, total: Int) {
        val cx = 0.50f
        val cy = 0.48f
        val idolPts = (total * 0.46f).toInt()
        for (i in 0 until idolPts) {
            val a = rng.nextFloat() * 2f * PI.toFloat()
            val r = rng.nextFloat().pow(0.6f)
            out.add(cx + cos(a) * r * 0.11f, cy + sin(a) * r * 0.22f, 0.82f, 0.76f, if (r > 0.78f) 2 else 1, motionGroup = 0)
        }
        val ringPts = (total * 0.32f).toInt()
        for (i in 0 until ringPts) {
            val a = rng.nextFloat() * 2f * PI.toFloat()
            out.add(cx + cos(a) * 0.29f, cy + sin(a) * 0.29f, 0.90f, 0.84f, 2, motionGroup = 2)
        }
        while (out.remaining() > 0) {
            out.add(rng.nextFloat(), rng.nextFloat(), 0.42f, 0.12f + rng.nextFloat() * 0.22f, 0, motionGroup = 4)
        }
    }
}
