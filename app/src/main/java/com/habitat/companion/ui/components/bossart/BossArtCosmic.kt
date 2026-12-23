package com.habitat.companion.ui.components.bossart

import com.habitat.companion.ui.components.PointCloudBuilder
import com.habitat.companion.ui.components.gaussianNoise
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/** Cosmic 1: EVENT HORIZON — Black core, razor photon ring, gravitational lensing & beamed disk. */
internal fun buildEventHorizon(out: PointCloudBuilder, rng: Random, total: Int) {
    val cx = 0.50f
    val cy = 0.50f
    val tiltRad = ((rng.nextFloat() - 0.5f) * 18f) * (PI.toFloat() / 180f)
    val cosT = cos(tiltRad)
    val sinT = sin(tiltRad)
    val coreR = 0.165f

    val photonCount = (total * 0.24f).toInt()
    for (i in 0 until photonCount) {
        val a = rng.nextFloat() * 2f * PI.toFloat()
        val rad = coreR + abs(gaussianNoise(rng)) * 0.018f
        val px = cx + cos(a) * rad * 0.92f
        val py = cy + sin(a) * rad * 0.92f
        val boost = (1f - (rad - coreR) / 0.04f).coerceIn(0.4f, 1f)
        out.add(px, py, 0.72f + boost * 0.45f, 0.48f + boost * 0.52f, if (boost > 0.72f) 2 else 1)
    }

    val lensCount = (total * 0.20f).toInt()
    for (i in 0 until lensCount) {
        val t = (rng.nextFloat() - 0.5f) * 2f
        val arcR = coreR * 1.15f + abs(gaussianNoise(rng)) * 0.055f
        val angle = -PI.toFloat() * 0.5f + t * 1.38f
        val lx = cos(angle) * arcR * 1.18f
        val ly = sin(angle) * arcR * 0.95f
        val rx = cx + lx * cosT - ly * sinT
        val ry = cy + lx * sinT + ly * cosT
        if (hypot(rx - cx, ry - cy) > coreR * 0.98f) {
            val edge = (1f - abs(t) * 0.65f).coerceIn(0.25f, 1f)
            out.add(rx, ry, 0.65f + edge * 0.38f, 0.34f + edge * 0.62f, if (edge > 0.78f) 2 else 1)
        }
    }

    val diskCount = (total * 0.47f).toInt()
    for (i in 0 until diskCount) {
        val band = rng.nextFloat().pow(0.7f)
        val rad = coreR * 1.12f + band * 0.29f
        val a = rng.nextFloat() * 2f * PI.toFloat()
        val flatten = 0.22f + band * 0.05f
        val lx = cos(a) * rad * 1.08f
        val ly = sin(a) * rad * flatten + gaussianNoise(rng) * 0.011f
        val rx = cx + lx * cosT - ly * sinT
        val ry = cy + lx * sinT + ly * cosT
        val dist = hypot(rx - cx, ry - cy)
        val inFront = sin(a) > 0f
        if (dist < coreR * 0.95f && !inFront) continue
        val doppler = (0.65f - cos(a) * 0.35f).coerceIn(0.25f, 1f)
        val alpha = ((1f - band * 0.65f) * doppler).coerceIn(0.16f, 0.98f)
        out.add(rx, ry, 0.58f + doppler * 0.46f, alpha, if (alpha > 0.74f && rng.nextFloat() < 0.55f) 2 else 1)
    }

    while (out.remaining() > 0) {
        val sx = rng.nextFloat()
        val sy = rng.nextFloat()
        if (hypot(sx - cx, sy - cy) > coreR * 1.15f) {
            out.add(sx, sy, 0.42f + rng.nextFloat() * 0.35f, 0.14f + rng.nextFloat() * 0.34f, 0)
        }
    }
}

/** Cosmic 2: RINGED LEVIATHAN — Terminator-lit gas world + Cassini-gap concentric rings. */
internal fun buildRingedLeviathan(out: PointCloudBuilder, rng: Random, total: Int) {
    val cx = 0.50f
    val cy = 0.50f
    val radius = 0.20f
    val tiltRad = 24f * (PI.toFloat() / 180f)
    val cosT = cos(tiltRad)
    val sinT = sin(tiltRad)
    val ringCompression = 0.26f

    val sphereCount = (total * 0.45f).toInt()
    for (i in 0 until sphereCount) {
        val u = rng.nextFloat() * 2f - 1f
        val theta = rng.nextFloat() * 2f * PI.toFloat()
        val s = sqrt((1f - u * u).coerceAtLeast(0f))
        val nx = s * cos(theta)
        val ny = u
        val nz = s * sin(theta)
        if (nz < 0f) continue
        val px = cx + nx * radius * 0.92f
        val py = cy + ny * radius * 0.92f
        val lit = (nx * -0.64f + ny * -0.52f + nz * 0.56f).coerceIn(-0.2f, 1f)
        val band = 0.85f + 0.15f * sin(ny * 18f)
        if (lit < 0.05f && rng.nextFloat() > 0.28f) continue
        val alpha = ((0.18f + lit.coerceAtLeast(0f) * 0.82f) * band).coerceIn(0.12f, 1f)
        out.add(px, py, 0.55f + lit.coerceAtLeast(0f) * 0.45f, alpha, if (lit > 0.72f) 2 else 1)
    }

    val ringCount = (total * 0.46f).toInt()
    for (i in 0 until ringCount) {
        val t = rng.nextFloat()
        if (t in 0.57f..0.67f) continue
        val r = radius * (1.35f + t * 0.98f)
        val a = rng.nextFloat() * 2f * PI.toFloat()
        val lx = cos(a) * r
        val ly = sin(a) * r * ringCompression
        val rx = cx + lx * cosT - ly * sinT
        val ry = cy + lx * sinT + ly * cosT
        val inBack = sin(a) < 0f
        val distCenter = hypot((rx - cx) / 0.92f, (ry - cy) / 0.92f)
        if (inBack && distCenter < radius * 0.99f) continue
        val edgeBoost = if (t in 0.48f..0.56f || t > 0.92f) 1 else 0
        out.add(
            rx,
            ry,
            0.55f + edgeBoost * 0.35f,
            (0.32f + (if (t < 0.57f) 0.92f else 0.72f) * 0.64f) * (if (inBack) 0.78f else 1f),
            if (edgeBoost == 1 && !inBack) 2 else 1,
        )
    }

    while (out.remaining() > 0) {
        val sx = rng.nextFloat()
        val sy = rng.nextFloat()
        if (hypot(sx - cx, sy - cy) > radius * 1.1f) {
            out.add(sx, sy, 0.42f + rng.nextFloat() * 0.32f, 0.14f + rng.nextFloat() * 0.36f, 0)
        }
    }
}

/** Cosmic 3: OBELISK ECLIPSE — Fractured dark spire slicing an eclipsed solar corona. */
internal fun buildObeliskEclipse(out: PointCloudBuilder, rng: Random, total: Int) {
    val cx = 0.50f
    val coronaCy = 0.29f
    val baseW = 0.095f
    val topW = 0.036f
    val topY = 0.17f
    val botY = 0.87f

    val coronaCount = (total * 0.42f).toInt()
    val innerR = 0.115f
    for (i in 0 until coronaCount) {
        val a = rng.nextFloat() * 2f * PI.toFloat()
        val rayFlare = 0.5f + 0.5f * cos(a * 7f)
        val rad = innerR + abs(gaussianNoise(rng)) * (0.055f + rayFlare * 0.075f)
        val px = cx + cos(a) * rad
        val py = coronaCy + sin(a) * rad
        val ny = ((py - topY) / (botY - topY)).coerceIn(0f, 1f)
        val monoHalfW = topW + ny * (baseW - topW)
        if (py >= topY && py <= botY && abs(px - cx) < monoHalfW * 0.96f) continue
        val boost = (1f - (rad - innerR) / 0.18f).coerceIn(0.18f, 1f)
        out.add(px, py, 0.62f + boost * 0.45f, boost * 0.92f, if (rad < innerR + 0.032f) 2 else 1)
    }

    val monoCount = (total * 0.44f).toInt()
    for (i in 0 until monoCount) {
        val ny = rng.nextFloat()
        val py = topY + ny * (botY - topY)
        val halfW = topW + ny * (baseW - topW)
        if (abs(ny - 0.38f) < 0.012f || abs(ny - 0.67f) < 0.010f) continue
        val edgeBias = rng.nextFloat()
        val sx = if (edgeBias < 0.66f) (if (rng.nextBoolean()) 1f else -1f) * (0.80f + rng.nextFloat() * 0.20f) else (rng.nextFloat() * 2f - 1f) * 0.72f
        val px = cx + sx * halfW
        val isEdge = abs(sx) > 0.76f
        out.add(px, py, if (isEdge) 0.95f else 0.62f, if (isEdge) 0.92f else 0.24f, if (isEdge && sx < 0f) 2 else 1)
    }

    while (out.remaining() > 0) {
        val mx = 0.12f + rng.nextFloat() * 0.76f
        val my = 0.80f + rng.nextFloat() * 0.11f
        out.add(mx, my, 0.50f, 0.14f + (1f - abs(mx - cx) * 1.4f).coerceIn(0f, 1f) * 0.26f, 0)
    }
}

/** Cosmic 4: SUNKEN CATHEDRAL — Twin spire silhouettes, pointed gothic arch & rose window halo. */
internal fun buildSunkenCathedral(out: PointCloudBuilder, rng: Random, total: Int) {
    val cx = 0.50f
    // Twin needle spires + central nave
    val archCount = (total * 0.52f).toInt()
    for (i in 0 until archCount) {
        when (i % 3) {
            0, 1 -> {
                // Flanking gothic towers
                val side = if (i % 3 == 0) -1f else 1f
                val tx = cx + side * 0.18f
                val h = rng.nextFloat()
                val y = 0.18f + h * 0.64f
                val w = if (h < 0.28f) (h / 0.28f) * 0.045f else 0.045f
                val edge = if (rng.nextFloat() < 0.72f) (if (rng.nextBoolean()) 1f else -1f) * 0.92f else (rng.nextFloat() * 2f - 1f) * 0.7f
                out.add(tx + edge * w, y, if (abs(edge) > 0.8f) 0.96f else 0.60f, if (abs(edge) > 0.8f) 0.88f else 0.30f, if (h < 0.18f) 2 else 1)
            }
            else -> {
                // Central gable & lancet pillars
                val h = rng.nextFloat()
                val y = 0.24f + h * 0.58f
                val w = if (h < 0.22f) (h / 0.22f) * 0.11f else 0.11f
                val xNorm = rng.nextFloat() * 2f - 1f
                // Pointed doorway dark cutout at bottom center
                if (y > 0.56f && abs(xNorm) < 0.35f) continue
                val isRib = abs(xNorm) > 0.82f || abs(abs(xNorm) - 0.45f) < 0.06f
                out.add(cx + xNorm * w, y, if (isRib) 0.90f else 0.55f, if (isRib) 0.84f else 0.22f, 1)
            }
        }
    }

    // Glowing gothic rose window inside central facade
    val roseCount = (total * 0.22f).toInt()
    val roseCy = 0.43f
    val roseR = 0.068f
    for (i in 0 until roseCount) {
        val a = rng.nextFloat() * 2f * PI.toFloat()
        val isSpoke = rng.nextFloat() < 0.45f
        val rad = if (isSpoke) rng.nextFloat() * roseR else roseR * (0.85f + rng.nextFloat() * 0.15f)
        val ang = if (isSpoke) ((rng.nextInt(12)) * (PI.toFloat() / 6f)) else a
        out.add(cx + cos(ang) * rad, roseCy + sin(ang) * rad, 0.95f, 0.88f, 2)
    }

    // Sunken seafloor mist ripples
    while (out.remaining() > 0) {
        val wx = 0.10f + rng.nextFloat() * 0.80f
        val wy = 0.78f + sin(wx * 20f) * 0.015f + rng.nextFloat() * 0.10f
        out.add(wx, wy, 0.48f, 0.14f + (1f - abs(wx - cx)).coerceIn(0f, 1f) * 0.26f, 0)
    }
}

/** Cosmic 5: VOID EYE — Almond upper/lower lids, dilated vertical slit & radial ciliary flares. */
internal fun buildVoidEye(out: PointCloudBuilder, rng: Random, total: Int) {
    val cx = 0.50f
    val cy = 0.49f
    val lidW = 0.36f
    val lidH = 0.18f

    // Almond eye upper & lower eyelids
    val lidPts = (total * 0.36f).toInt()
    for (i in 0 until lidPts) {
        val u = rng.nextFloat() * 2f - 1f // -1..1
        val side = if (i % 2 == 0) -1f else 1f
        val arch = (1f - u * u).pow(0.85f)
        val px = cx + u * lidW
        val py = cy + side * arch * lidH + gaussianNoise(rng) * 0.008f
        val onRim = rng.nextFloat() < 0.72f
        val intensity = (1f - abs(u) * 0.45f).coerceIn(0.3f, 1f)
        out.add(px, py + side * (if (onRim) 0f else rng.nextFloat() * 0.024f), if (onRim) 1.05f else 0.65f, intensity, if (onRim) 2 else 1)
    }

    // Circular striated iris leaving vertical cat-slit pupil dark void
    val irisPts = (total * 0.34f).toInt()
    val irisR = 0.145f
    for (i in 0 until irisPts) {
        val a = rng.nextFloat() * 2f * PI.toFloat()
        val r = 0.036f + rng.nextFloat().pow(0.75f) * (irisR - 0.036f)
        val px = cx + cos(a) * r
        val py = cy + sin(a) * r
        // Carve sharp vertical slit pupil at center
        val slitHalfW = 0.022f * sqrt((1f - ((py - cy) / (irisR * 0.85f)).pow(2f)).coerceAtLeast(0f))
        if (abs(px - cx) < slitHalfW && abs(py - cy) < irisR * 0.85f) continue
        val striation = 0.55f + 0.45f * sin(a * 28f)
        val isRim = r > irisR * 0.84f || abs(px - cx) < slitHalfW + 0.014f
        out.add(px, py, if (isRim) 1.0f else 0.68f, (0.35f + striation * 0.60f).coerceIn(0.2f, 1f), if (isRim) 2 else 1)
    }

    // Radial eyelash flare needles
    val rayPts = (total * 0.20f).toInt()
    for (i in 0 until rayPts) {
        val rayIdx = i % 16
        val a = rayIdx * (2f * PI.toFloat() / 16f)
        val t = rng.nextFloat().pow(1.1f)
        val baseR = if (abs(sin(a)) > 0.5f) lidH * 1.1f else lidW * 0.95f
        val rad = baseR + t * 0.16f
        out.add(cx + cos(a) * rad + gaussianNoise(rng) * 0.004f, cy + sin(a) * rad * 0.72f, 0.72f * (1f - t * 0.5f), (1f - t * 0.85f).coerceIn(0.14f, 0.9f), 1)
    }

    while (out.remaining() > 0) {
        out.add(rng.nextFloat(), rng.nextFloat(), 0.44f, 0.14f + rng.nextFloat() * 0.28f, 0)
    }
}
