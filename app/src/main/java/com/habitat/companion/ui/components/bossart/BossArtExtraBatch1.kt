package com.habitat.companion.ui.components.bossart

import com.habitat.companion.ui.components.PointCloudBuilder
import com.habitat.companion.ui.components.gaussianNoise
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

/**
 * Extra Batch 1 (Enemies 21–30): 10 genuinely distinct high-density procedural silhouettes.
 * motionGroup legend:
 *   0 CORE, 1 SWAY_LIMB, 2 ORBIT_RING, 3 WING_FLAP,
 *   4 RISE_MOTE, 5 PULSE_FOCUS, 6 MIST_SLIDE, 7 ARTICULATED_CREAK
 */

/** 21. Abyssal Angler — bulbous jaw + bioluminescent lure + spiked teeth + deep-sea fins. */
internal fun buildLanternAngler(out: PointCloudBuilder, rng: Random, total: Int) {
    val cx = 0.52f
    val cy = 0.52f
    val bodyPts = (total * 0.42f).toInt()
    for (i in 0 until bodyPts) {
        val a = rng.nextFloat() * 2f * PI.toFloat()
        val r = rng.nextFloat().pow(0.58f)
        val px = cx + cos(a) * r * 0.27f
        val py = cy + sin(a) * r * 0.20f
        val rim = r > 0.80f
        out.add(px, py, if (rim) 0.96f else 0.62f, if (rim) 0.92f else 0.50f, if (rim) 2 else 1, motionGroup = 0)
    }
    // Lower jaw & jagged teeth (ARTICULATED_CREAK = 7)
    val jawPts = (total * 0.16f).toInt()
    for (i in 0 until jawPts) {
        val t = rng.nextFloat()
        val jx = 0.28f + t * 0.26f
        val jy = cy + 0.08f + sin(t * PI.toFloat()) * 0.11f
        val tooth = (i % 7 == 0)
        out.add(
            jx + gaussianNoise(rng) * 0.004f,
            jy - (if (tooth) rng.nextFloat() * 0.06f else 0f),
            if (tooth) 1.05f else 0.78f,
            if (tooth) 0.96f else 0.72f,
            if (tooth) 2 else 1,
            motionGroup = 7,
        )
    }
    // Fishing stalk arcing over brow (SWAY_LIMB = 1) + pulsing lantern bulb (PULSE_FOCUS = 5)
    val stalkPts = (total * 0.12f).toInt()
    for (i in 0 until stalkPts) {
        val t = rng.nextFloat()
        val sx = 0.44f - t * 0.25f
        val sy = cy - 0.16f - sin(t * PI.toFloat()) * 0.20f
        out.add(sx, sy, 0.72f, 0.74f, 1, motionGroup = 1)
    }
    val lurePts = (total * 0.14f).toInt()
    val lx = 0.19f
    val ly = cy - 0.16f
    for (i in 0 until lurePts) {
        val a = rng.nextFloat() * 2f * PI.toFloat()
        val r = rng.nextFloat().pow(0.7f) * 0.055f
        out.add(lx + cos(a) * r, ly + sin(a) * r, 1.08f, (1f - r / 0.06f).coerceIn(0.35f, 1f), 2, motionGroup = 5)
    }
    while (out.remaining() > 0) {
        out.add(rng.nextFloat(), rng.nextFloat(), 0.44f, 0.14f + rng.nextFloat() * 0.24f, 0, motionGroup = 4)
    }
}

/** 22. Drowned Diver (Diving Bell Husk) — riveted helmet viewport + weighted shoulders + air hoses. */
internal fun buildDivingBellHusk(out: PointCloudBuilder, rng: Random, total: Int) {
    val cx = 0.50f
    // Dome helmet
    val helmPts = (total * 0.30f).toInt()
    for (i in 0 until helmPts) {
        val a = rng.nextFloat() * 2f * PI.toFloat()
        val r = 0.13f + gaussianNoise(rng) * 0.01f
        val px = cx + cos(a) * r
        val py = 0.30f + sin(a) * r * 1.08f
        out.add(px, py, 0.88f, 0.76f, if (i % 4 == 0) 2 else 1, motionGroup = 7)
    }
    // Crossbar viewport grille (PULSE_FOCUS = 5)
    val grillePts = (total * 0.12f).toInt()
    for (i in 0 until grillePts) {
        val a = rng.nextFloat() * 2f * PI.toFloat()
        val r = if (i % 3 == 0) rng.nextFloat() * 0.065f else 0.065f
        val cross = i % 3 == 0
        val px = if (cross) (if (i % 6 == 0) cx + cos(a) * 0.06f * (rng.nextFloat() * 2f - 1f) else cx) else cx + cos(a) * r
        val py = if (cross) (if (i % 6 == 0) 0.30f else 0.30f + sin(a) * 0.06f * (rng.nextFloat() * 2f - 1f)) else 0.30f + sin(a) * r
        out.add(px, py, 1.02f, 0.94f, 2, motionGroup = 5)
    }
    // Heavy torso & shoulder collar
    val torsoPts = (total * 0.28f).toInt()
    for (i in 0 until torsoPts) {
        val u = rng.nextFloat() * 2f - 1f
        val v = rng.nextFloat()
        val halfW = 0.21f - v * 0.05f
        out.add(cx + u * halfW, 0.44f + v * 0.40f, 0.74f, 0.60f + abs(u) * 0.26f, if (abs(u) > 0.86f) 2 else 1, motionGroup = 0)
    }
    // Dual trailing air hoses (SWAY_LIMB = 1)
    val hosePts = (total * 0.14f).toInt()
    for (i in 0 until hosePts) {
        val side = if (i % 2 == 0) 1f else -1f
        val t = rng.nextFloat()
        val hx = cx + side * (0.16f + t * 0.22f + sin(t * 7f) * 0.03f)
        val hy = 0.36f + t * 0.48f
        out.add(hx, hy, 0.76f, 0.68f, 1, motionGroup = 1)
    }
    while (out.remaining() > 0) {
        out.add(rng.nextFloat(), rng.nextFloat(), 0.44f, 0.16f + rng.nextFloat() * 0.24f, 0, motionGroup = 4)
    }
}

/** 23. Ash Scythe (Shrouded Reaper) — hooded cowl + curved great-scythe + tattered cloak mist. */
internal fun buildShroudedReaper(out: PointCloudBuilder, rng: Random, total: Int) {
    val cx = 0.47f
    // Hooded cowl & hollow face
    val hoodPts = (total * 0.18f).toInt()
    for (i in 0 until hoodPts) {
        val t = rng.nextFloat()
        val halfW = 0.03f + t * 0.09f
        val side = if (rng.nextFloat() < 0.7f) (if (rng.nextBoolean()) 1f else -1f) else (rng.nextFloat() * 2f - 1f)
        out.add(cx + side * halfW, 0.14f + t * 0.18f, 0.90f, 0.84f, if (abs(side) > 0.8f) 2 else 1, motionGroup = 0)
    }
    // Flowing tattered robe (MIST_SLIDE = 6)
    val robePts = (total * 0.34f).toInt()
    for (i in 0 until robePts) {
        val t = rng.nextFloat()
        val halfW = 0.09f + t.pow(0.9f) * 0.19f
        val u = rng.nextFloat() * 2f - 1f
        val px = cx + u * halfW + sin(t * 9f + u * 2f) * 0.025f
        val py = 0.30f + t * 0.56f
        out.add(px, py, 0.68f, (1f - t * 0.38f) * 0.78f, if (abs(u) > 0.85f) 2 else 1, motionGroup = 6)
    }
    // Scythe shaft + crescent blade (ARTICULATED_CREAK = 7)
    val shaftPts = (total * 0.16f).toInt()
    for (i in 0 until shaftPts) {
        val t = rng.nextFloat()
        out.add(0.24f + t * 0.46f, 0.86f - t * 0.66f, 0.82f, 0.86f, 1, motionGroup = 7)
    }
    val bladePts = (total * 0.20f).toInt()
    for (i in 0 until bladePts) {
        val t = rng.nextFloat()
        val a = -0.35f + t * 2.15f
        val r = 0.22f + gaussianNoise(rng) * 0.008f
        val px = 0.56f + cos(a) * r
        val py = 0.32f - sin(a) * r * 0.65f
        out.add(px, py, 1.04f, 0.94f, 2, motionGroup = 7)
    }
    while (out.remaining() > 0) {
        out.add(rng.nextFloat(), rng.nextFloat(), 0.42f, 0.14f + rng.nextFloat() * 0.22f, 0, motionGroup = 4)
    }
}

/** 24. Trench Wyrm (Centipede of Ash) — segmented S-coil carapace + twin rows of legs. */
internal fun buildCentipedeOfAsh(out: PointCloudBuilder, rng: Random, total: Int) {
    val segments = 15
    val bodyPts = (total * 0.56f).toInt()
    for (i in 0 until bodyPts) {
        val seg = i % segments
        val t = seg / (segments - 1f)
        val cx = 0.50f + sin(t * PI.toFloat() * 2.1f) * 0.24f
        val cy = 0.14f + t * 0.72f
        val rx = 0.048f + sin(t * PI.toFloat()) * 0.042f
        val a = rng.nextFloat() * 2f * PI.toFloat()
        val r = rng.nextFloat().pow(0.65f)
        out.add(cx + cos(a) * r * rx, cy + sin(a) * r * 0.028f, if (r > 0.78f) 0.96f else 0.65f, 0.72f, if (r > 0.78f) 2 else 1, motionGroup = 0)
    }
    // Chitin leg pairs (SWAY_LIMB = 1)
    val legPts = (total * 0.30f).toInt()
    for (i in 0 until legPts) {
        val seg = i % segments
        val t = seg / (segments - 1f)
        val cx = 0.50f + sin(t * PI.toFloat() * 2.1f) * 0.24f
        val cy = 0.14f + t * 0.72f
        val side = if (i % 2 == 0) 1f else -1f
        val lt = rng.nextFloat()
        val lx = cx + side * (0.05f + lt * 0.12f)
        val ly = cy + sin(lt * PI.toFloat()) * 0.03f
        out.add(lx, ly, 0.78f, 0.80f, if (lt > 0.75f) 2 else 1, motionGroup = 1)
    }
    while (out.remaining() > 0) {
        out.add(rng.nextFloat(), rng.nextFloat(), 0.44f, 0.15f + rng.nextFloat() * 0.22f, 0, motionGroup = 4)
    }
}

/** 25. Shattered Astrolabe (Astral Orrery) — fractured concentric rings + floating planetoid nodes. */
internal fun buildAstralOrrery(out: PointCloudBuilder, rng: Random, total: Int) {
    val cx = 0.50f
    val cy = 0.48f
    val rings = listOf(0.14f to 0.35f, 0.24f to -0.48f, 0.34f to 0.22f, 0.41f to 0.85f)
    val ringPts = (total * 0.62f).toInt()
    for (i in 0 until ringPts) {
        val (rad, tilt) = rings[i % rings.size]
        val a = rng.nextFloat() * 2f * PI.toFloat()
        // Intentional fracture gaps
        if (sin(a * 3f + tilt * 4f) > 0.88f) continue
        val lx = cos(a) * rad
        val ly = sin(a) * rad * (0.45f + (i % 3) * 0.18f)
        val px = cx + lx * cos(tilt) - ly * sin(tilt)
        val py = cy + lx * sin(tilt) + ly * cos(tilt)
        out.add(px, py, 0.82f, 0.78f, if (i % 4 == 0) 2 else 1, motionGroup = 2)
    }
    // Orbiting planets & glowing sun core
    val corePts = (total * 0.14f).toInt()
    for (i in 0 until corePts) {
        val a = rng.nextFloat() * 2f * PI.toFloat()
        val r = rng.nextFloat().pow(0.7f) * 0.068f
        out.add(cx + cos(a) * r, cy + sin(a) * r, 1.06f, 0.94f, 2, motionGroup = 5)
    }
    val moons = listOf(0.26f to 0.38f, 0.76f to 0.32f, 0.68f to 0.74f, 0.30f to 0.68f)
    val moonPts = (total * 0.12f).toInt()
    for (i in 0 until moonPts) {
        val (mx, my) = moons[i % moons.size]
        val a = rng.nextFloat() * 2f * PI.toFloat()
        val r = rng.nextFloat().pow(0.6f) * 0.032f
        out.add(mx + cos(a) * r, my + sin(a) * r, 0.92f, 0.90f, 2, motionGroup = 2)
    }
    while (out.remaining() > 0) {
        out.add(rng.nextFloat(), rng.nextFloat(), 0.42f, 0.14f + rng.nextFloat() * 0.24f, 0, motionGroup = 4)
    }
}

/** 26. Bone Vault (Ribcage Maw) — symmetrical interlocking curved ribs enclosing a pulsing void heart. */
internal fun buildRibcageMaw(out: PointCloudBuilder, rng: Random, total: Int) {
    val cx = 0.50f
    val ribPairs = 7
    val ribPts = (total * 0.62f).toInt()
    for (i in 0 until ribPts) {
        val p = i % ribPairs
        val side = if (i % 2 == 0) 1f else -1f
        val yBase = 0.19f + p * 0.092f
        val archW = 0.16f + sin((p / (ribPairs - 1f)) * PI.toFloat()) * 0.18f
        val t = rng.nextFloat()
        val px = cx + side * (0.04f + sin(t * PI.toFloat()) * archW) + gaussianNoise(rng) * 0.005f
        val py = yBase + cos(t * PI.toFloat()) * 0.036f
        out.add(px, py, if (t in 0.4f..0.6f) 1.02f else 0.78f, 0.86f, if (t > 0.75f || t < 0.25f) 2 else 1, motionGroup = 7)
    }
    // Central pulsing void core (PULSE_FOCUS = 5)
    val heartPts = (total * 0.22f).toInt()
    for (i in 0 until heartPts) {
        val a = rng.nextFloat() * 2f * PI.toFloat()
        val r = rng.nextFloat().pow(0.68f) * 0.095f
        out.add(cx + cos(a) * r, 0.48f + sin(a) * r * 1.25f, 0.98f, 0.92f, 2, motionGroup = 5)
    }
    while (out.remaining() > 0) {
        out.add(rng.nextFloat(), rng.nextFloat(), 0.42f, 0.14f + rng.nextFloat() * 0.22f, 0, motionGroup = 4)
    }
}

/** 27. Reef Stalker (Tide Mantis) — angular triangular head + raised serrated scythe forelimbs. */
internal fun buildTideMantis(out: PointCloudBuilder, rng: Random, total: Int) {
    val cx = 0.50f
    // Triangular head & wide compound eyes
    val headPts = (total * 0.18f).toInt()
    for (i in 0 until headPts) {
        val t = rng.nextFloat()
        val u = (rng.nextFloat() * 2f - 1f) * (0.09f * (1f - t * 0.65f))
        out.add(cx + u, 0.18f + t * 0.11f, 0.92f, 0.88f, if (t < 0.25f) 2 else 1, motionGroup = 0)
    }
    // Slender thorax & flared abdomen
    val bodyPts = (total * 0.26f).toInt()
    for (i in 0 until bodyPts) {
        val t = rng.nextFloat()
        val halfW = if (t < 0.45f) 0.032f else 0.035f + (t - 0.45f) * 0.16f
        val u = rng.nextFloat() * 2f - 1f
        out.add(cx + u * halfW, 0.29f + t * 0.54f, 0.72f, 0.66f, 1, motionGroup = 0)
    }
    // Raised twin scythe blades (WING_FLAP = 3 for snappy strike flex)
    val armPts = (total * 0.40f).toInt()
    for (i in 0 until armPts) {
        val side = if (i % 2 == 0) 1f else -1f
        val seg = rng.nextFloat()
        val px = if (seg < 0.5f) {
            val k = seg * 2f
            cx + side * (0.04f + k * 0.24f)
        } else {
            val k = (seg - 0.5f) * 2f
            cx + side * (0.28f - k * 0.14f)
        }
        val py = if (seg < 0.5f) {
            val k = seg * 2f
            0.38f - k * 0.18f
        } else {
            val k = (seg - 0.5f) * 2f
            0.20f + k * 0.30f
        }
        out.add(px + gaussianNoise(rng) * 0.006f, py + gaussianNoise(rng) * 0.006f, 0.96f, 0.90f, 2, motionGroup = 3)
    }
    while (out.remaining() > 0) {
        out.add(rng.nextFloat(), rng.nextFloat(), 0.42f, 0.14f + rng.nextFloat() * 0.22f, 0, motionGroup = 4)
    }
}

/** 28. Deep Siphonophore (Chandelier Siphon) — cascading tiered lantern bells & shimmering filaments. */
internal fun buildChandelierSiphon(out: PointCloudBuilder, rng: Random, total: Int) {
    val cx = 0.50f
    val tiers = listOf(0.20f to 0.09f, 0.31f to 0.16f, 0.43f to 0.23f, 0.55f to 0.14f)
    val tierPts = (total * 0.50f).toInt()
    for (i in 0 until tierPts) {
        val (ty, tw) = tiers[i % tiers.size]
        val u = rng.nextFloat() * 2f - 1f
        val px = cx + u * tw
        val py = ty + (1f - u * u) * -0.045f + gaussianNoise(rng) * 0.006f
        val edge = abs(u) > 0.72f
        out.add(px, py, if (edge) 1.05f else 0.76f, if (edge) 0.96f else 0.72f, if (edge) 2 else 1, motionGroup = 5)
    }
    // Hanging curtain filaments (SWAY_LIMB = 1)
    val strands = 14
    val strandPts = (total * 0.36f).toInt()
    for (i in 0 until strandPts) {
        val s = i % strands
        val sx = 0.24f + (s / (strands - 1f)) * 0.52f
        val t = rng.nextFloat()
        val px = sx + sin(t * 7f + s) * 0.018f
        val py = 0.32f + t * 0.56f
        out.add(px, py, 0.62f, (1f - t * 0.45f) * 0.80f, if (t < 0.2f) 2 else 1, motionGroup = 1)
    }
    while (out.remaining() > 0) {
        out.add(rng.nextFloat(), rng.nextFloat(), 0.42f, 0.16f + rng.nextFloat() * 0.22f, 0, motionGroup = 4)
    }
}

/** 29. Silent Visage (Weeping Mask) — alabaster oval mask + twin weeping tear trails + floating shards. */
internal fun buildWeepingMask(out: PointCloudBuilder, rng: Random, total: Int) {
    val cx = 0.50f
    val cy = 0.44f
    val maskPts = (total * 0.50f).toInt()
    for (i in 0 until maskPts) {
        val a = rng.nextFloat() * 2f * PI.toFloat()
        val r = rng.nextFloat().pow(0.55f)
        val px = cx + cos(a) * r * 0.19f
        val py = cy + sin(a) * r * 0.28f
        // Cut out hollow eyes
        val leftEye = hypot(px - (cx - 0.07f), py - (cy - 0.05f)) < 0.036f
        val rightEye = hypot(px - (cx + 0.07f), py - (cy - 0.05f)) < 0.036f
        if (leftEye || rightEye) continue
        val rim = r > 0.84f
        out.add(px, py, if (rim) 1.0f else 0.66f, if (rim) 0.94f else 0.62f, if (rim) 2 else 1, motionGroup = 0)
    }
    // Weeping vertical tear streaks (MIST_SLIDE = 6)
    val tearPts = (total * 0.22f).toInt()
    for (i in 0 until tearPts) {
        val side = if (i % 2 == 0) -1f else 1f
        val t = rng.nextFloat()
        val px = cx + side * (0.07f + sin(t * 9f) * 0.008f)
        val py = cy - 0.01f + t * 0.45f
        out.add(px, py, 0.88f, (1f - t * 0.4f) * 0.95f, 2, motionGroup = 6)
    }
    // Halo shards (ORBIT_RING = 2)
    val haloPts = (total * 0.16f).toInt()
    for (i in 0 until haloPts) {
        val a = rng.nextFloat() * 2f * PI.toFloat()
        val rad = 0.29f + (i % 3) * 0.04f
        out.add(cx + cos(a) * rad, cy + sin(a) * rad * 0.88f, 0.82f, 0.72f, 2, motionGroup = 2)
    }
    while (out.remaining() > 0) {
        out.add(rng.nextFloat(), rng.nextFloat(), 0.42f, 0.14f + rng.nextFloat() * 0.22f, 0, motionGroup = 4)
    }
}

/** 30. Hollow Willow (Twisted Roots) — gnarled trunk cavity + sweeping weeping canopy branches. */
internal fun buildTwistedRoots(out: PointCloudBuilder, rng: Random, total: Int) {
    val cx = 0.50f
    // Twisted trunk + hollow eye knot
    val trunkPts = (total * 0.34f).toInt()
    for (i in 0 until trunkPts) {
        val t = rng.nextFloat()
        val halfW = 0.07f + (if (t > 0.65f) (t - 0.65f) * 0.42f else (1f - t) * 0.05f)
        val u = rng.nextFloat() * 2f - 1f
        val px = cx + u * halfW + sin(t * 6f) * 0.025f
        val py = 0.28f + t * 0.58f
        if (hypot(px - cx, py - 0.46f) < 0.042f) continue
        out.add(px, py, 0.80f, 0.78f, if (abs(u) > 0.8f) 2 else 1, motionGroup = 7)
    }
    // Weeping canopy strands draping symmetrically (SWAY_LIMB = 1)
    val boughs = 16
    val canopyPts = (total * 0.48f).toInt()
    for (i in 0 until canopyPts) {
        val b = i % boughs
        val norm = (b / (boughs - 1f)) * 2f - 1f
        val t = rng.nextFloat()
        val px = cx + norm * (0.06f + t.pow(0.65f) * 0.34f) + sin(t * 8f + b) * 0.015f
        val py = 0.18f + t * (0.50f + abs(norm) * 0.18f)
        out.add(px, py, 0.72f, (1f - t * 0.36f) * 0.84f, if (t < 0.18f) 2 else 1, motionGroup = 1)
    }
    while (out.remaining() > 0) {
        out.add(rng.nextFloat(), rng.nextFloat(), 0.42f, 0.14f + rng.nextFloat() * 0.22f, 0, motionGroup = 4)
    }
}
