package com.habitat.companion.ui.components.bossart

import com.habitat.companion.ui.components.PointCloudBuilder
import com.habitat.companion.ui.components.gaussianNoise
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/** Beast 1: ABYSSAL LEVIATHAN — S-curve coiled sea serpent with barbed spine & gaping maw. */
internal fun buildAbyssalLeviathan(out: PointCloudBuilder, rng: Random, total: Int) {
    // Coiled spine centerline from tail-bottom-right up to fanged jaw top-left
    val bodyPts = (total * 0.68f).toInt()
    for (i in 0 until bodyPts) {
        val t = rng.nextFloat() // 0 = head/jaw, 1 = tail tip
        val spineX = 0.28f + sin(t * 2.4f * PI.toFloat()) * 0.24f + t * 0.36f
        val spineY = 0.26f + sin(t * 1.6f * PI.toFloat() + 0.5f) * 0.18f + t * 0.52f
        val thickness = (0.068f * (1f - t * 0.78f)).coerceAtLeast(0.012f)
        val cross = gaussianNoise(rng)
        val onDorsalEdge = rng.nextFloat() < 0.28f
        val px = spineX + cross * thickness * 0.65f
        val py = spineY + (if (onDorsalEdge) -thickness * 1.15f else gaussianNoise(rng) * thickness)
        val ridge = abs(sin(t * 48f))
        out.add(
            px,
            py,
            if (onDorsalEdge && ridge > 0.7f) 1.15f else 0.72f,
            if (onDorsalEdge) 0.92f else (0.34f + (1f - t) * 0.45f),
            if (onDorsalEdge && ridge > 0.7f) 2 else 1,
        )
    }

    // Open upper & lower fanged jaws facing upper-left
    val jawPts = (total * 0.18f).toInt()
    val headX = 0.28f
    val headY = 0.26f
    for (i in 0 until jawPts) {
        val upper = i % 2 == 0
        val u = rng.nextFloat()
        val jx = headX - 0.14f * u + gaussianNoise(rng) * 0.006f
        val jy = headY + (if (upper) -0.06f - u * 0.06f else 0.05f + u * 0.07f)
        val isFang = ((u * 8f).toInt() % 2 == 0) && rng.nextFloat() < 0.4f
        out.add(
            jx,
            jy + (if (isFang) (if (upper) 0.022f else -0.022f) else 0f),
            if (isFang) 1.1f else 0.85f,
            0.92f,
            2,
        )
    }

    while (out.remaining() > 0) {
        out.add(rng.nextFloat(), rng.nextFloat(), 0.45f, 0.14f + rng.nextFloat() * 0.26f, 0)
    }
}

/** Beast 2: GLASS JELLYFISH — Bioluminescent dome canopy & 13 trailing filaments. */
internal fun buildGlassJellyfish(out: PointCloudBuilder, rng: Random, total: Int) {
    val cx = 0.50f
    val bellCy = 0.35f
    val bellW = 0.25f
    val bellH = 0.20f
    val ribCount = 10

    val domeCount = (total * 0.46f).toInt()
    for (i in 0 until domeCount) {
        val u = rng.nextFloat() * 2f - 1f
        val arch = sqrt((1f - u * u).coerceAtLeast(0f))
        val ribWave = 0.5f + 0.5f * cos(u * ribCount * PI.toFloat())
        val isRim = rng.nextFloat() < 0.32f
        val yFrac = if (isRim) 0.96f + gaussianNoise(rng) * 0.04f else rng.nextFloat().pow(0.65f)
        val scallop = sin((u + 1f) * ribCount * 0.5f * PI.toFloat()) * 0.014f
        val px = cx + u * bellW * (0.94f + (1f - yFrac) * 0.06f)
        val py = bellCy - arch * bellH * (1f - yFrac * 0.85f) + yFrac * 0.06f + scallop
        val alpha = if (isRim) 0.84f else (0.24f + ribWave * 0.48f) * (0.4f + (1f - yFrac) * 0.6f)
        out.add(px, py, if (isRim) 1.05f else 0.68f, alpha.coerceIn(0.14f, 1f), if (isRim) 2 else 1)
    }

    val tentacleTotal = 13
    val tentaclePoints = (total * 0.46f).toInt()
    val basePhase = rng.nextFloat() * 2f * PI.toFloat()
    for (i in 0 until tentaclePoints) {
        val tid = i % tentacleTotal
        val u = (tid / (tentacleTotal - 1f)) * 2f - 1f
        val anchorX = cx + u * bellW * 0.78f
        val anchorY = bellCy + 0.045f - abs(u) * 0.02f
        val t = rng.nextFloat().pow(0.8f)
        val length = 0.48f - abs(u) * 0.14f
        val sway = sin(t * (4.2f + (tid % 3) * 0.9f) + basePhase + tid * 0.7f) * (0.025f + t * 0.032f)
        val px = anchorX + u * 0.02f * t + sway + gaussianNoise(rng) * 0.0045f
        val py = anchorY + t * length
        val fade = (1f - t * 0.82f).coerceIn(0.12f, 1f)
        out.add(px, py, 0.48f + fade * 0.48f, fade * 0.86f, if (t < 0.22f) 1 else 0)
    }

    while (out.remaining() > 0) {
        out.add(rng.nextFloat(), rng.nextFloat(), 0.44f, 0.14f + rng.nextFloat() * 0.26f, 0)
    }
}

/** Beast 3: KRAKEN MAW — Central ringed toothed abyss beak & 6 curling sucker-lined arms. */
internal fun buildKrakenMaw(out: PointCloudBuilder, rng: Random, total: Int) {
    val cx = 0.50f
    val cy = 0.50f

    // Central circular toothed maw ring (hollow pitch core)
    val mawPts = (total * 0.26f).toInt()
    for (i in 0 until mawPts) {
        val a = rng.nextFloat() * 2f * PI.toFloat()
        val teeth = abs(sin(a * 14f))
        val rad = 0.095f + teeth * 0.028f + gaussianNoise(rng) * 0.008f
        val isTooth = teeth > 0.75f && rng.nextFloat() < 0.5f
        out.add(cx + cos(a) * rad, cy + sin(a) * rad, if (isTooth) 1.15f else 0.80f, 0.85f, if (isTooth) 2 else 1)
    }

    // 6 curling spiral tentacles radiating outward
    val armCount = 6
    val armPts = (total * 0.64f).toInt()
    for (i in 0 until armPts) {
        val arm = i % armCount
        val baseAngle = arm * (2f * PI.toFloat() / armCount) - PI.toFloat() * 0.5f
        val t = rng.nextFloat().pow(0.75f) // 0 root -> 1 tip curl
        val rad = 0.12f + t * 0.34f
        val curl = baseAngle + sin(t * 2.5f) * 0.48f * (if (arm % 2 == 0) 1f else -1f)
        val width = (0.032f * (1f - t * 0.82f)).coerceAtLeast(0.005f)
        val side = gaussianNoise(rng) * width
        val px = cx + cos(curl) * rad - sin(curl) * side
        val py = cy + sin(curl) * rad + cos(curl) * side
        val isSucker = (t in 0.2f..0.85f) && ((t * 20f).toInt() % 2 == 0) && abs(side) > width * 0.75f
        out.add(
            px,
            py,
            if (isSucker) 1.10f else 0.72f,
            (0.86f - t * 0.42f).coerceIn(0.22f, 1f),
            if (isSucker) 2 else 1,
        )
    }

    while (out.remaining() > 0) {
        out.add(rng.nextFloat(), rng.nextFloat(), 0.45f, 0.14f + rng.nextFloat() * 0.26f, 0)
    }
}

/** Beast 4: HOUND OF ASH — Low-slung snarling quadruped wolf silhouette ringed in rising embers. */
internal fun buildHoundOfAsh(out: PointCloudBuilder, rng: Random, total: Int) {
    val bodyPts = (total * 0.74f).toInt()
    for (i in 0 until bodyPts) {
        when {
            // Snarling wolf head + pointed ears (left side)
            i < bodyPts * 0.28f -> {
                val part = rng.nextFloat()
                if (part < 0.22f) {
                    // Pointed ears
                    val ex = 0.30f + (rng.nextFloat() - 0.5f) * 0.04f
                    val ey = 0.25f + rng.nextFloat() * 0.08f
                    out.add(ex, ey, 0.95f, 0.90f, 2)
                } else {
                    val u = rng.nextFloat()
                    val hx = 0.16f + u * 0.18f
                    val taper = if (u < 0.5f) u * 2f else 1f
                    val hy = 0.36f + gaussianNoise(rng) * (0.018f + taper * 0.032f)
                    val isEye = abs(hx - 0.25f) < 0.014f && abs(hy - 0.34f) < 0.012f
                    out.add(hx, hy, if (isEye) 1.25f else 0.78f, if (isEye) 1f else 0.80f, if (isEye) 2 else 1)
                }
            }
            // Muscular arched torso + mane spikes
            i < bodyPts * 0.68f -> {
                val t = rng.nextFloat() // 0 shoulders -> 1 haunches
                val tx = 0.31f + t * 0.38f
                val spineArch = 0.38f - sin(t * PI.toFloat()) * 0.04f + t * 0.06f
                val depth = 0.095f * (1f - t * 0.38f)
                val edge = rng.nextFloat()
                val ty = spineArch + edge * depth
                val isBackMane = edge < 0.18f
                out.add(
                    tx,
                    ty - if (isBackMane) rng.nextFloat() * 0.045f else 0f,
                    if (isBackMane) 1.0f else 0.70f,
                    if (isBackMane) 0.92f else 0.45f,
                    if (isBackMane) 2 else 1,
                )
            }
            // 4 prowling legs + sweeping ember tail
            else -> {
                val legIdx = i % 5
                if (legIdx == 4) {
                    val t = rng.nextFloat()
                    val tailX = 0.69f + t * 0.19f
                    val tailY = 0.44f - sin(t * PI.toFloat() * 0.8f) * 0.14f + gaussianNoise(rng) * 0.015f
                    out.add(tailX, tailY, 0.85f, 0.82f * (1f - t * 0.4f), 2)
                } else {
                    val lxBase = listOf(0.32f, 0.39f, 0.61f, 0.68f)[legIdx]
                    val t = rng.nextFloat()
                    val bend = sin(t * PI.toFloat()) * (if (legIdx < 2) -0.025f else 0.03f)
                    val px = lxBase + bend + gaussianNoise(rng) * 0.012f
                    val py = 0.47f + t * 0.28f
                    out.add(px, py, 0.76f, 0.75f, 1)
                }
            }
        }
    }

    while (out.remaining() > 0) {
        val sx = 0.15f + rng.nextFloat() * 0.70f
        val sy = rng.nextFloat() * 0.82f
        out.add(sx, sy, 0.48f + rng.nextFloat() * 0.35f, 0.16f + rng.nextFloat() * 0.32f, if (sy < 0.30f) 2 else 0)
    }
}

/** Beast 5: BONE STAG — Hollow skull & chest bust crowned by symmetrical 5-tine antlers. */
internal fun buildBoneStag(out: PointCloudBuilder, rng: Random, total: Int) {
    val cx = 0.50f
    // Symmetrical multi-tine branching antlers filling upper 50% of canvas
    val antlerPts = (total * 0.56f).toInt()
    for (i in 0 until antlerPts) {
        val side = if (i % 2 == 0) -1f else 1f
        val branch = i % 5
        val t = rng.nextFloat()
        val mainX = cx + side * (0.045f + t.pow(0.8f) * 0.34f)
        val mainY = 0.44f - sin(t * PI.toFloat() * 0.75f) * 0.24f - t * 0.10f
        val (px, py) = when (branch) {
            0, 1 -> mainX + gaussianNoise(rng) * 0.006f to mainY + gaussianNoise(rng) * 0.006f
            else -> {
                // Upward curving tines sprouting along main antler beam
                val anchorT = 0.22f + (branch - 2) * 0.26f
                val ax = cx + side * (0.045f + anchorT.pow(0.8f) * 0.34f)
                val ay = 0.44f - sin(anchorT * PI.toFloat() * 0.75f) * 0.24f - anchorT * 0.10f
                val tineLen = 0.11f + (branch - 2) * 0.025f
                val tx = ax + side * (t * 0.03f) + gaussianNoise(rng) * 0.004f
                val ty = ay - t * tineLen
                tx to ty
            }
        }
        val isTip = t > 0.82f
        out.add(px, py, if (isTip) 1.05f else 0.78f, if (isTip) 0.96f else 0.74f, if (isTip) 2 else 1)
    }

    // Hollow stag skull & ribbed neck bust
    val skullPts = (total * 0.34f).toInt()
    for (i in 0 until skullPts) {
        val ny = rng.nextFloat() // 0 crown -> 1 chest collar
        val py = 0.42f + ny * 0.42f
        val halfW = when {
            ny < 0.28f -> 0.085f
            ny < 0.56f -> 0.085f - (ny - 0.28f) * 0.18f
            else -> 0.038f + (ny - 0.56f) * 0.26f
        }
        val onRim = rng.nextFloat() < 0.70f
        val sx = if (onRim) (if (rng.nextBoolean()) 1f else -1f) * (0.78f + rng.nextFloat() * 0.22f) else (rng.nextFloat() * 2f - 1f) * 0.75f
        val px = cx + sx * halfW
        // Hollow eye sockets on skull cheeks
        if (ny in 0.16f..0.28f && abs(abs(px - cx) - 0.042f) < 0.018f) continue
        out.add(px, py, if (onRim) 0.96f else 0.60f, if (onRim) 0.90f else 0.30f, if (onRim) 2 else 1)
    }

    while (out.remaining() > 0) {
        out.add(rng.nextFloat(), rng.nextFloat(), 0.44f, 0.12f + rng.nextFloat() * 0.24f, 0)
    }
}
