package com.habitat.companion.feature.proofs

import kotlin.random.Random

/**
 * Pure anti-cheat physical challenge generator for task-linked photo proof verification.
 * Enforces a strict cap of [MAX_REROLLS] rerolls per proof session so users cannot fish
 * endlessly for an easy prompt or reuse pre-taken photos.
 */
class ProofChallengeGenerator(
    private val rng: Random = Random.Default,
    private val pool: List<String> = DEFAULT_CHALLENGES,
) {
    data class ChallengeState(
        val id: String,
        val prompt: String,
        val rerollsUsed: Int = 0,
        val maxRerolls: Int = MAX_REROLLS,
        val nonce: String,
    ) {
        val rerollsRemaining: Int
            get() = (maxRerolls - rerollsUsed).coerceAtLeast(0)

        val canReroll: Boolean
            get() = rerollsUsed < maxRerolls

        val formattedDirective: String
            get() = "$prompt [ref #$nonce]"
    }

    fun startChallenge(excludePrompt: String? = null): ChallengeState {
        val picked = pickPrompt(excludePrompt)
        return ChallengeState(
            id = "ch_${nextNonce()}",
            prompt = picked,
            rerollsUsed = 0,
            maxRerolls = MAX_REROLLS,
            nonce = nextNonce(),
        )
    }

    /**
     * Returns a new challenge if rerolls remain; otherwise returns [current] unchanged.
     */
    fun reroll(current: ChallengeState): ChallengeState {
        if (!current.canReroll) return current
        val nextPrompt = pickPrompt(current.prompt)
        return ChallengeState(
            id = "ch_${nextNonce()}",
            prompt = nextPrompt,
            rerollsUsed = current.rerollsUsed + 1,
            maxRerolls = current.maxRerolls,
            nonce = nextNonce(),
        )
    }

    private fun pickPrompt(exclude: String?): String {
        val safePool = if (pool.isEmpty()) DEFAULT_CHALLENGES else pool
        if (exclude == null || safePool.size <= 1) {
            return safePool[rng.nextInt(safePool.size)]
        }
        val excludeIdx = safePool.indexOf(exclude)
        if (excludeIdx < 0) {
            return safePool[rng.nextInt(safePool.size)]
        }
        val raw = rng.nextInt(safePool.size - 1)
        val idx = if (raw >= excludeIdx) raw + 1 else raw
        return safePool[idx]
    }

    private fun nextNonce(): String = buildString(4) {
        repeat(4) { append(NONCE_CHARS[rng.nextInt(NONCE_CHARS.length)]) }
    }

    companion object {
        const val MAX_REROLLS = 2
        private const val NONCE_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"

        val DEFAULT_CHALLENGES: List<String> = listOf(
            "Hold up 3 fingers beside your completed work.",
            "Hold up 2 fingers in a peace sign next to your task.",
            "Give a thumbs-up next to your open notes or desk.",
            "Hold up 4 fingers in front of your study area.",
            "Show 1 raised index finger beside your workspace.",
            "Hold up an open palm (5 fingers) above your desk.",
            "Place a pen diagonally across the corner of your work.",
            "Touch the top-right corner of your notebook or screen with two fingers.",
            "Hold your fist beside your completed page or screen.",
            "Point toward the bottom-left corner of your work.",
            "Place a small cup, bottle, or eraser on the right side of your frame.",
            "Hold up an OK hand sign beside your workspace.",
            "Show two fingers crossed next to your notes or task.",
            "Place your pen vertically beside the task you finished.",
            "Hold 3 fingers touching the left edge of your desk or page.",
            "Show a flat hand angled next to your active study surface.",
        )
    }
}
