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

/** Horror 1: THREE-HEADED HYDRA — Scaled central trunk splitting into 3 roaring dragon necks. */
internal fun buildThreeHeadedHydra(out: PointCloudBuilder, rng: Random, total: Int) {
    val cx = 0.50f
    // Armored lower trunk
    val trunkPts = (total * 0.22f).toInt()
    for (i in 0 until trunkPts) {
        val t = rng.nextFloat()
        val py = 0.56f + t * 0.28f
        val halfW = 0.10f + t * 0.09f
        val px = cx + (rng.nextFloat() * 2f - 1f) * halfW
        out.add(px, py, 0.78f, 0.62f, 1)
    }

    // 3 fanned sinuous necks (-0.28, 0.0, +0.28 head targets)
    val targets = listOf(0.22f to 0.26f, 0.50f to 0.16f, 0.78f to 0.26f)
    val neckPts = (total * 0.66f).toInt()
    for (i in 0 until neckPts) {
        val headIdx = i % 3
        val (hx, hy) = targets[headIdx]
        val t = rng.nextFloat() // 0 trunk -> 1 roaring head
        val sway = sin(t * 2f * PI.toFloat()) * (if (headIdx == 1) 0.04f else -0.05f * (headIdx - 1))
        val nx = cx + (hx - cx) * t + sway
        val ny = 0.58f + (hy - 0.58f) * t
        val thick = if (t > 0.82f) 0.042f else 0.028f * (1f - t * 0.35f)
        val px = nx + gaussianNoise(rng) * thick * 0.55f
        val py = ny + gaussianNoise(rng) * thick * 0.55f
        val isHeadFlare = t > 0.82f
        out.add(px, py, if (isHeadFlare) 1.08f else 0.72f, if (isHeadFlare) 0.94f else 0.64f, if (isHeadFlare) 2 else 1)
    }

    while (out.remaining() > 0) {
        out.add(rng.nextFloat(), rng.nextFloat(), 0.44f, 0.14f + rng.nextFloat() * 0.26f, 0)
    }
}

/** Horror 2: WIDOW SPIDER — 8 angular articulated legs surrounding an hourglass-marked thorax over a silk web. */
internal fun buildWidowSpider(out: PointCloudBuilder, rng: Random, total: Int) {
    val cx = 0.50f
    val cy = 0.48f

    // Subtle radial silk web threads behind the widow
    val webPts = (total * 0.20f).toInt()
    for (i in 0 until webPts) {
        val spoke = i % 8
        val a = spoke * (PI.toFloat() / 4f)
        val r = 0.14f + rng.nextFloat() * 0.34f
        out.add(cx + cos(a) * r, cy + sin(a) * r, 0.48f, 0.28f, 0)
    }

    // Dual spherical body: plump lower abdomen w/ crimson hourglass + small cephalothorax
    val bodyPts = (total * 0.28f).toInt()
    for (i in 0 until bodyPts) {
        val isAbdomen = rng.nextFloat() < 0.72f
        val bCy = if (isAbdomen) cy + 0.09f else cy - 0.06f
        val bR = if (isAbdomen) 0.095f else 0.048f
        val a = rng.nextFloat() * 2f * PI.toFloat()
        val r = rng.nextFloat().pow(0.5f) * bR
        val px = cx + cos(a) * r * 0.85f
        val py = bCy + sin(a) * r
        val hourglass = isAbdomen && abs(px - cx) < abs(py - bCy) * 0.75f + 0.01f && abs(py - bCy) < 0.055f
        out.add(px, py, if (hourglass) 1.15f else 0.78f, if (hourglass) 1.0f else 0.64f, if (hourglass) 2 else 1)
    }

    // 8 jointed jagged legs arching upward & outward
    val legPts = (total * 0.44f).toInt()
    for (i in 0 until legPts) {
        val side = if (i % 2 == 0) -1f else 1f
        val legIdx = (i / 2) % 4 // 0 front -> 3 rear
        val t = rng.nextFloat()
        val spreadAngle = (-0.85f + legIdx * 0.58f)
        val kneeX = cx + side * 0.22f * cos(spreadAngle)
        val kneeY = cy - 0.14f + legIdx * 0.07f
        val tipX = cx + side * (0.34f - legIdx * 0.02f)
        val tipY = cy + (-0.06f + legIdx * 0.14f)
        val (px, py) = if (t < 0.5f) {
            val f = t * 2f
            (cx + (kneeX - cx) * f) to (cy + (kneeY - cy) * f)
        } else {
            val f = (t - 0.5f) * 2f
            (kneeX + (tipX - kneeX) * f) to (kneeY + (tipY - kneeY) * f)
        }
        out.add(px + gaussianNoise(rng) * 0.004f, py + gaussianNoise(rng) * 0.004f, 0.90f, 0.88f, if (t > 0.8f) 2 else 1)
    }

    while (out.remaining() > 0) {
        out.add(rng.nextFloat(), rng.nextFloat(), 0.42f, 0.12f + rng.nextFloat() * 0.24f, 0)
    }
}

/** Horror 3: PALE MOTH — Four sprawling veined eyespot wings & feathered antennae plumes. */
internal fun buildPaleMoth(out: PointCloudBuilder, rng: Random, total: Int) {
    val cx = 0.50f
    val cy = 0.48f

    // 4 symmetrical wings (upper forewings + lower swallowtail hindwings) with dark eyespots
    val wingPts = (total * 0.70f).toInt()
    for (i in 0 until wingPts) {
        val side = if (i % 2 == 0) -1f else 1f
        val isFore = (i / 2) % 2 == 0
        val u = rng.nextFloat()
        val v = rng.nextFloat() * 2f - 1f
        val (px, py) = if (isFore) {
            val span = 0.37f
            val x = cx + side * (0.04f + u * span)
            val y = cy - 0.04f - sin(u * PI.toFloat() * 0.65f) * 0.18f + v * (0.14f * u.coerceAtLeast(0.25f))
            x to y
        } else {
            val span = 0.24f
            val x = cx + side * (0.03f + u * span)
            val y = cy + 0.08f + u * 0.22f + v * (0.09f * (1f - u * 0.4f))
            x to y
        }
        // Circular negative-space eyespots on forewings
        val eyeDist = hypot(abs(px - cx) - 0.24f, py - 0.38f)
        if (eyeDist in 0.018f..0.036f) continue
        val eyeRing = eyeDist in 0.036f..0.050f
        val isRim = u > 0.88f || abs(v) > 0.84f || eyeRing
        out.add(px, py, if (isRim) 1.02f else 0.66f, if (isRim) 0.90f else 0.44f, if (eyeRing || u > 0.92f) 2 else 1)
    }

    // Thick fuzzy thorax + feathered sweeping antennae
    val bodyPts = (total * 0.20f).toInt()
    for (i in 0 until bodyPts) {
        if (rng.nextFloat() < 0.45f) {
            val side = if (i % 2 == 0) -1f else 1f
            val t = rng.nextFloat()
            val ax = cx + side * (0.018f + t * 0.12f)
            val ay = 0.34f - t * 0.18f + gaussianNoise(rng) * 0.006f
            out.add(ax, ay, 0.90f, 0.88f, 2)
        } else {
            val t = rng.nextFloat() * 2f - 1f
            out.add(cx + gaussianNoise(rng) * 0.022f, cy + t * 0.16f, 0.90f, 0.85f, 1)
        }
    }

    while (out.remaining() > 0) {
        out.add(rng.nextFloat(), rng.nextFloat(), 0.44f, 0.13f + rng.nextFloat() * 0.24f, 0)
    }
}

/** Horror 4: IRON GOLEM — Riveted rectilinear foundry hull & glowing circular ember furnace core. */
internal fun buildIronGolem(out: PointCloudBuilder, rng: Random, total: Int) {
    val cx = 0.50f
    val cy = 0.48f

    // Burning circular furnace core inside hollowed chest cavity
    val corePts = (total * 0.24f).toInt()
    val coreR = 0.088f
    for (i in 0 until corePts) {
        val a = rng.nextFloat() * 2f * PI.toFloat()
        val r = rng.nextFloat().pow(0.55f) * coreR
        out.add(cx + cos(a) * r, cy - 0.02f + sin(a) * r, 1.05f - (r / coreR) * 0.25f, 0.96f, 2)
    }

    // Boxy riveted shoulders, block chest & twin piston gauntlets
    val hullPts = (total * 0.66f).toInt()
    for (i in 0 until hullPts) {
        val section = rng.nextFloat()
        when {
            // Flat armored head crest
            section < 0.14f -> {
                val hx = cx + (rng.nextFloat() * 2f - 1f) * 0.075f
                val hy = 0.17f + rng.nextFloat() * 0.08f
                out.add(hx, hy, 0.88f, 0.82f, 1)
            }
            // Boxy torso plate carving clean furnace aperture
            section < 0.62f -> {
                val sx = rng.nextFloat() * 2f - 1f
                val sy = rng.nextFloat()
                val px = cx + sx * 0.21f
                val py = 0.27f + sy * 0.40f
                if (hypot(px - cx, py - (cy - 0.02f)) < coreR * 1.15f) continue
                val isPlateEdge = abs(sx) > 0.88f || sy < 0.08f || sy > 0.92f
                out.add(px, py, if (isPlateEdge) 0.96f else 0.62f, if (isPlateEdge) 0.90f else 0.30f, 1)
            }
            // Heavy vertical piston fists left & right
            else -> {
                val side = if (i % 2 == 0) -1f else 1f
                val sx = rng.nextFloat() * 2f - 1f
                val sy = rng.nextFloat()
                val px = cx + side * 0.30f + sx * 0.055f
                val py = 0.30f + sy * 0.44f
                out.add(px, py, if (abs(sx) > 0.8f) 0.92f else 0.60f, if (abs(sx) > 0.8f) 0.84f else 0.32f, 1)
            }
        }
    }

    while (out.remaining() > 0) {
        out.add(rng.nextFloat(), rng.nextFloat(), 0.46f, 0.14f + rng.nextFloat() * 0.26f, 0)
    }
}

/** Horror 5: CROWNED IDOL — Floating 3-spire obsidian crown suspended above a blank mask & hanging chains. */
internal fun buildCrownedIdol(out: PointCloudBuilder, rng: Random, total: Int) {
    val cx = 0.50f
    // Floating 3-spire crown (0.14f .. 0.28f)
    val crownPts = (total * 0.26f).toInt()
    for (i in 0 until crownPts) {
        val spire = i % 3 // -1, 0, +1
        val sx = cx + (spire - 1) * 0.11f
        val peakY = if (spire == 1) 0.13f else 0.18f
        val t = rng.nextFloat()
        val halfW = 0.045f * t
        val py = peakY + t * (0.28f - peakY)
        val px = sx + (rng.nextFloat() * 2f - 1f) * halfW
        out.add(px, py, 1.05f, 0.92f, 2)
    }

    // Blank elongated idol mask (0.31f .. 0.58f) with carved dark eye slits
    val maskPts = (total * 0.34f).toInt()
    for (i in 0 until maskPts) {
        val ny = rng.nextFloat()
        val py = 0.31f + ny * 0.28f
        val halfW = 0.11f * kotlin.math.sqrt((1f - ((ny - 0.35f) / 0.68f).pow(2f)).coerceAtLeast(0.05f))
        val sx = rng.nextFloat() * 2f - 1f
        val px = cx + sx * halfW
        // Hollow slanted tear-slit eyes
        if (ny in 0.30f..0.42f && abs(abs(px - cx) - 0.044f) < 0.016f) continue
        val onRim = abs(sx) > 0.80f
        out.add(px, py, if (onRim) 0.96f else 0.62f, if (onRim) 0.90f else 0.28f, if (onRim) 2 else 1)
    }

    // 4 dangling ceremonial chain curtains beneath mask
    val chainPts = (total * 0.30f).toInt()
    val chains = listOf(-0.15f, -0.05f, 0.05f, 0.15f)
    for (i in 0 until chainPts) {
        val chX = cx + chains[i % chains.size]
        val t = rng.nextFloat()
        val py = 0.59f + t * 0.29f
        val link = sin(t * 26f) * 0.008f
        out.add(chX + link, py, 0.72f, (1f - t * 0.65f).coerceIn(0.2f, 0.9f), 1)
    }

    while (out.remaining() > 0) {
        out.add(rng.nextFloat(), rng.nextFloat(), 0.44f, 0.14f + rng.nextFloat() * 0.26f, 0)
    }
}
