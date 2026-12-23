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

/** Humanoid 1: FALLEN SERAPH — Symmetrical multi-feathered wings flanking a hooded cloak & crisp halo. */
internal fun buildFallenSeraph(out: PointCloudBuilder, rng: Random, total: Int) {
    val cx = 0.50f
    val wingSpread = 0.37f
    val featherCount = 19

    val wingPoints = (total * 0.68f).toInt()
    for (i in 0 until wingPoints) {
        val side = if (i % 2 == 0) -1f else 1f
        val fIdx = rng.nextInt(featherCount)
        val fNorm = fIdx / (featherCount - 1f)
        val t = rng.nextFloat().pow(0.85f)

        val shoulderX = cx + side * 0.055f
        val shoulderY = 0.41f + fNorm * 0.13f
        val span = wingSpread * (1f - fNorm * 0.38f)
        val archUp = (1f - fNorm) * 0.24f
        val tipDrop = fNorm * 0.34f

        val shaftX = shoulderX + side * t * span
        val shaftY = shoulderY - sin(t * PI.toFloat() * 0.72f) * archUp + t.pow(1.4f) * tipDrop
        val px = shaftX + gaussianNoise(rng) * 0.006f
        val py = shaftY + (1f - t * 0.4f) * 0.014f * gaussianNoise(rng)

        val tipBright = (t > 0.78f || fNorm < 0.14f)
        val alpha = (0.30f + (1f - fNorm * 0.35f) * 0.52f + if (tipBright) 0.18f else 0f).coerceIn(0.15f, 1f)
        out.add(px, py, if (tipBright) 1.05f else 0.72f, alpha, if (tipBright && rng.nextFloat() < 0.55f) 2 else 1)
    }

    val bodyPoints = (total * 0.16f).toInt()
    for (i in 0 until bodyPoints) {
        val t = rng.nextFloat()
        val y = 0.25f + t * 0.56f
        val halfW = if (t < 0.22f) 0.036f * sin((t / 0.22f) * PI.toFloat()).coerceAtLeast(0.25f) else 0.034f + (t - 0.22f) * 0.095f
        val onEdge = if (rng.nextFloat() < 0.78f) (if (rng.nextBoolean()) 1f else -1f) * (0.82f + rng.nextFloat() * 0.18f) else (rng.nextFloat() * 2f - 1f) * 0.5f
        val px = cx + onEdge * halfW + gaussianNoise(rng) * 0.004f
        out.add(px, y, 0.78f, if (abs(onEdge) > 0.75f) 0.85f else 0.24f, 1)
    }

    val haloPoints = (total * 0.10f).toInt()
    for (i in 0 until haloPoints) {
        val a = rng.nextFloat() * 2f * PI.toFloat()
        out.add(cx + cos(a) * 0.095f + gaussianNoise(rng) * 0.004f, 0.22f + sin(a) * 0.032f + gaussianNoise(rng) * 0.003f, 1.05f, 0.76f + rng.nextFloat() * 0.24f, 2)
    }

    while (out.remaining() > 0) {
        out.add(cx + gaussianNoise(rng) * 0.26f, rng.nextFloat(), 0.45f + rng.nextFloat() * 0.4f, 0.16f + rng.nextFloat() * 0.34f, 0)
    }
}

/** Humanoid 2: COLOSSUS TITAN — Massive slab-shouldered stone giant pierced by glowing chest fissures. */
internal fun buildColossusTitan(out: PointCloudBuilder, rng: Random, total: Int) {
    val cx = 0.50f
    // Hulking shoulders + slab chest + towering granite arms
    val stonePts = (total * 0.76f).toInt()
    for (i in 0 until stonePts) {
        val section = rng.nextFloat()
        when {
            // Small sunken horned stone helm
            section < 0.12f -> {
                val hx = cx + (rng.nextFloat() * 2f - 1f) * 0.055f
                val hy = 0.17f + rng.nextFloat() * 0.09f
                out.add(hx, hy, 0.90f, 0.86f, 2)
            }
            // Colossal broad chest trapezoid
            section < 0.56f -> {
                val t = rng.nextFloat()
                val py = 0.27f + t * 0.36f
                val halfW = 0.24f - t * 0.08f
                val sx = rng.nextFloat() * 2f - 1f
                val px = cx + sx * halfW
                // Glowing rift crack cutting diagonally across chest
                val crackDist = abs((px - cx) * 0.7f - (py - 0.42f))
                val isFissure = crackDist < 0.015f
                val isRim = abs(sx) > 0.86f
                out.add(
                    px,
                    py,
                    if (isFissure || isRim) 1.05f else 0.68f,
                    if (isFissure) 0.98f else if (isRim) 0.88f else 0.34f,
                    if (isFissure) 2 else 1,
                )
            }
            // Heavy pillar forearms flanking left & right
            else -> {
                val side = if (i % 2 == 0) -1f else 1f
                val t = rng.nextFloat()
                val py = 0.28f + t * 0.48f
                val armCx = cx + side * (0.28f + t * 0.04f)
                val sx = rng.nextFloat() * 2f - 1f
                val px = armCx + sx * 0.055f
                val onEdge = abs(sx) > 0.78f
                out.add(px, py, if (onEdge) 0.92f else 0.64f, if (onEdge) 0.85f else 0.32f, 1)
            }
        }
    }

    // Floating cracked boulder debris around feet
    while (out.remaining() > 0) {
        val sx = 0.14f + rng.nextFloat() * 0.72f
        val sy = 0.75f + rng.nextFloat() * 0.15f
        out.add(sx, sy, 0.56f, 0.16f + rng.nextFloat() * 0.32f, 0)
    }
}

/** Humanoid 3: ORC WARLORD — Horned pauldron bust gripping a jagged crescent battleaxe. */
internal fun buildOrcWarlord(out: PointCloudBuilder, rng: Random, total: Int) {
    val cx = 0.46f
    // Horned head + twin spiked pauldrons + chest plate
    val armorPts = (total * 0.58f).toInt()
    for (i in 0 until armorPts) {
        val part = rng.nextFloat()
        when {
            // Horned war-helm & tusks
            part < 0.24f -> {
                if (rng.nextFloat() < 0.35f) {
                    val side = if (rng.nextBoolean()) -1f else 1f
                    val t = rng.nextFloat()
                    val hx = cx + side * (0.06f + t * 0.11f)
                    val hy = 0.24f - sin(t * PI.toFloat() * 0.7f) * 0.10f
                    out.add(hx, hy, 1.05f, 0.94f, 2)
                } else {
                    val ax = cx + (rng.nextFloat() * 2f - 1f) * 0.062f
                    val ay = 0.23f + rng.nextFloat() * 0.12f
                    out.add(ax, ay, 0.82f, 0.75f, 1)
                }
            }
            // Broad spiked shoulder pauldrons + torso
            else -> {
                val side = if (i % 2 == 0) -1f else 1f
                val t = rng.nextFloat()
                val sx = cx + side * (0.04f + t * 0.20f)
                val sy = 0.36f + t * 0.08f + rng.nextFloat() * 0.32f
                val onSpike = t > 0.72f && rng.nextFloat() < 0.35f
                out.add(sx, sy - (if (onSpike) 0.05f else 0f), if (onSpike) 1.08f else 0.74f, if (onSpike) 0.92f else 0.48f, if (onSpike) 2 else 1)
            }
        }
    }

    // Massive double-crescent jagged battleaxe held upright on the right
    val axePts = (total * 0.32f).toInt()
    val haftX = 0.76f
    for (i in 0 until axePts) {
        if (rng.nextFloat() < 0.35f) {
            // Long vertical haft
            val py = 0.14f + rng.nextFloat() * 0.72f
            out.add(haftX + gaussianNoise(rng) * 0.006f, py, 0.82f, 0.84f, 1)
        } else {
            // Wide crescent blade sweeping left & right from 0.28f..0.46f
            val u = rng.nextFloat() * 2f - 1f
            val span = 0.13f * sqrt((1f - u * u * 0.65f).coerceAtLeast(0f))
            val bladeX = haftX - 0.02f + (if (rng.nextFloat() < 0.7f) -1f else 1f) * span * rng.nextFloat().pow(0.45f)
            val bladeY = 0.34f + u * 0.14f
            val isEdge = abs(abs(bladeX - haftX) - span) < 0.018f
            out.add(bladeX, bladeY, if (isEdge) 1.12f else 0.72f, if (isEdge) 0.98f else 0.50f, if (isEdge) 2 else 1)
        }
    }

    while (out.remaining() > 0) {
        out.add(rng.nextFloat(), rng.nextFloat(), 0.44f, 0.14f + rng.nextFloat() * 0.26f, 0)
    }
}

/** Humanoid 4: GOBLIN STALKER — Low crouched silhouette with long pointed ears & twin curved daggers. */
internal fun buildGoblinStalker(out: PointCloudBuilder, rng: Random, total: Int) {
    val cx = 0.50f
    // Crouched torso + sharp triangular ears + bright predatory eyes
    val bodyPts = (total * 0.56f).toInt()
    for (i in 0 until bodyPts) {
        val part = rng.nextFloat()
        when {
            // Sharp horizontal sweeping ears
            part < 0.26f -> {
                val side = if (i % 2 == 0) -1f else 1f
                val t = rng.nextFloat()
                val ex = cx + side * (0.05f + t * 0.19f)
                val ey = 0.33f - t * 0.06f + gaussianNoise(rng) * (0.018f * (1f - t * 0.8f))
                out.add(ex, ey, 0.95f * (1f - t * 0.3f), 0.88f, if (t > 0.7f) 2 else 1)
            }
            // Hunched crouched cloak & limbs
            else -> {
                val ny = rng.nextFloat()
                val py = 0.32f + ny * 0.46f
                val archX = sin(ny * PI.toFloat()) * 0.15f + 0.04f
                val px = cx + (rng.nextFloat() * 2f - 1f) * archX
                val isEye = py in 0.35f..0.38f && abs(abs(px - cx) - 0.032f) < 0.010f
                out.add(px, py, if (isEye) 1.25f else 0.72f, if (isEye) 1.0f else 0.45f, if (isEye) 2 else 1)
            }
        }
    }

    // Twin curved jagged daggers raised on left & right
    val daggerPts = (total * 0.34f).toInt()
    for (i in 0 until daggerPts) {
        val side = if (i % 2 == 0) -1f else 1f
        val t = rng.nextFloat()
        val dx = cx + side * (0.16f + sin(t * PI.toFloat() * 0.85f) * 0.12f + t * 0.06f)
        val dy = 0.56f - t * 0.24f
        out.add(dx + gaussianNoise(rng) * 0.005f, dy, 1.05f, 0.90f * (1f - t * 0.3f), if (t > 0.6f) 2 else 1)
    }

    while (out.remaining() > 0) {
        out.add(rng.nextFloat(), rng.nextFloat(), 0.44f, 0.12f + rng.nextFloat() * 0.24f, 0)
    }
}

/** Humanoid 5: HOLLOW KNIGHT — Crested greathelm & cathedral cloak resting over a vertical greatsword. */
internal fun buildHollowKnight(out: PointCloudBuilder, rng: Random, total: Int) {
    val cx = 0.50f
    // Centered monumental vertical greatsword + crossguard
    val swordPts = (total * 0.30f).toInt()
    for (i in 0 until swordPts) {
        if (rng.nextFloat() < 0.24f) {
            // Wide horizontal crossguard
            val gx = cx + (rng.nextFloat() * 2f - 1f) * 0.14f
            out.add(gx, 0.50f + gaussianNoise(rng) * 0.005f, 1.02f, 0.95f, 2)
        } else {
            val t = rng.nextFloat()
            val py = 0.36f + t * 0.52f
            val bladeW = if (py < 0.50f) 0.009f else 0.018f * (1f - ((py - 0.50f) / 0.38f) * 0.65f)
            out.add(cx + (rng.nextFloat() * 2f - 1f) * bladeW, py, 0.95f, 0.92f, 2)
        }
    }

    // Hollow crested greathelm + shoulder plate & tattered cloak flanking the sword
    val armorPts = (total * 0.58f).toInt()
    for (i in 0 until armorPts) {
        val ny = rng.nextFloat()
        val py = 0.16f + ny * 0.68f
        val halfW = when {
            ny < 0.24f -> 0.068f // Helm
            ny < 0.38f -> 0.19f * sin(((ny - 0.24f) / 0.14f) * PI.toFloat()).coerceAtLeast(0.45f) // Pauldrons
            else -> 0.12f + (ny - 0.38f) * 0.12f // Cloak
        }
        val sx = rng.nextFloat() * 2f - 1f
        // Hollow visor slit inside helm
        if (ny in 0.11f..0.15f && abs(sx) < 0.65f) continue
        // Keep central sword channel clean
        if (abs(sx * halfW) < 0.025f && py > 0.36f) continue
        val onRim = abs(sx) > 0.78f
        out.add(cx + sx * halfW, py, if (onRim) 0.96f else 0.62f, if (onRim) 0.88f else 0.30f, if (onRim) 2 else 1)
    }

    while (out.remaining() > 0) {
        out.add(rng.nextFloat(), rng.nextFloat(), 0.44f, 0.13f + rng.nextFloat() * 0.24f, 0)
    }
}
