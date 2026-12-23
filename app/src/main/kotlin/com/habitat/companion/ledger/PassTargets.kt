package com.habitat.companion.ledger

import kotlinx.serialization.Serializable

/**
 * Typed, versioned pass-target model — replaces the hardcoded `focus + appBlocker` pair.
 *
 * Every reducer a pass can pause is a [PassTarget]. Group targets carry the stable Curbox id;
 * global toggles ([PassTargetKind.REEL_BLOCKER], [PassTargetKind.REEL_COUNTER],
 * [PassTargetKind.DND], [PassTargetKind.UI_HIDER]) and the focus session use a blank id.
 *
 * `kotlinx.serialization`-friendly so it round-trips through `PASS_ACTIVATED.metaJson`
 * (schema v2) and the per-pass-type default bundles in DataStore. Older readers simply
 * ignore the new `targets` array and keep using the legacy `targetGroupIds` field.
 */
@Serializable
enum class PassTargetKind(val displayName: String, val commandName: String) {
    FOCUS("Focus Session", "STOP_FOCUS"),
    APP_BLOCKER_GROUP("App Blocker Group", "SET_APP_BLOCKER_GROUP"),
    GRAYSCALE_GROUP("Grayscale Group", "SET_GRAYSCALE_GROUP"),
    KEYWORD_GROUP("Keyword Group", "SET_KEYWORD_GROUP"),
    REEL_BLOCKER("Reel Blocker", "SET_REEL_BLOCKER"),
    REEL_COUNTER("Reel Counter", "SET_REEL_COUNTER"),
    DND("Do Not Disturb", "SET_DND"),
    UI_HIDER("UI Hider", "SET_UI_HIDER")
}

@Serializable
data class PassTarget(
    val kind: PassTargetKind,
    val id: String = "",
    val name: String = ""
) {
    val isGlobal: Boolean get() = id.isBlank()

    /** Stable identity used by bundles, meta JSON and overlap checks. */
    val stableKey: String get() = if (isGlobal) kind.name else "${kind.name}:$id"

    val uiLabel: String get() = if (isGlobal) kind.displayName else "$name (${kind.displayName})"

    companion object {
        fun focus() = PassTarget(kind = PassTargetKind.FOCUS)
        fun reelBlocker() = PassTarget(kind = PassTargetKind.REEL_BLOCKER)
        fun reelCounter() = PassTarget(kind = PassTargetKind.REEL_COUNTER)
        fun dnd() = PassTarget(kind = PassTargetKind.DND)
        fun uiHider() = PassTarget(kind = PassTargetKind.UI_HIDER)
    }
}

/**
 * Default bundle of targets per pass type, persisted in DataStore as JSON.
 * `DAY_PASS` defaults to the full unwind bundle; `LEISURE_PASS_1H` stays lighter.
 */
@Serializable
data class PassBundleConfig(
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val passType: String,
    val targets: List<PassTarget> = emptyList()
) {
    val stableKeys: Set<String> get() = targets.map { it.stableKey }.toSet()

    fun contains(target: PassTarget): Boolean = target.stableKey in stableKeys

    companion object {
        const val CURRENT_SCHEMA_VERSION = 2

        /**
         * Day Pass = full unwind: active Focus + every selected group + Reel Blocker +
         * Keyword groups + UI Hider (when the Curbox flavor supports the toggle).
         */
        fun defaultDayPass(
            appGroupIds: List<String>,
            grayscaleIds: List<String>,
            keywordIds: List<String>,
            includeUiHider: Boolean
        ): PassBundleConfig {
            val targets = buildList {
                add(PassTarget.focus())
                add(PassTarget.reelBlocker())
                if (includeUiHider) add(PassTarget.uiHider())
                appGroupIds.forEach { add(PassTarget(PassTargetKind.APP_BLOCKER_GROUP, it)) }
                grayscaleIds.forEach { add(PassTarget(PassTargetKind.GRAYSCALE_GROUP, it)) }
                keywordIds.forEach { add(PassTarget(PassTargetKind.KEYWORD_GROUP, it)) }
            }
            return PassBundleConfig(passType = OwnedPass.PassType.DAY_PASS.name, targets = targets)
        }

        /** 1-Hour Pass = lighter: active Focus + Reel Blocker only. */
        fun defaultOneHourPass(): PassBundleConfig = PassBundleConfig(
            passType = OwnedPass.PassType.LEISURE_PASS_1H.name,
            targets = listOf(PassTarget.focus(), PassTarget.reelBlocker())
        )
    }
}

/**
 * Live snapshot of every Curbox reducer state, read right before a pass transaction
 * (`snapshot-before-disable`). Pure data so filtering is unit-testable.
 */
data class CurboxTargetSnapshot(
    val connected: Boolean = false,
    val focusActive: Boolean = false,
    val activeAppGroupIds: Set<String> = emptySet(),
    val activeGrayscaleIds: Set<String> = emptySet(),
    val activeKeywordIds: Set<String> = emptySet(),
    val reelBlockerOn: Boolean? = null,
    val reelCounterOn: Boolean? = null,
    val uiHiderOn: Boolean? = null,
    /** Non-empty UI_HIDER_SCRIPTS list proves the Curbox flavor can toggle the UI hider. */
    val uiHiderScripts: List<UiHiderScript> = emptyList()
) {
    val uiHiderToggleSupported: Boolean get() = uiHiderScripts.isNotEmpty()

    fun isActive(target: PassTarget): Boolean? = when (target.kind) {
        PassTargetKind.FOCUS -> focusActive
        PassTargetKind.APP_BLOCKER_GROUP -> target.id in activeAppGroupIds
        PassTargetKind.GRAYSCALE_GROUP -> target.id in activeGrayscaleIds
        PassTargetKind.KEYWORD_GROUP -> target.id in activeKeywordIds
        PassTargetKind.REEL_BLOCKER -> reelBlockerOn
        PassTargetKind.REEL_COUNTER -> reelCounterOn
        PassTargetKind.UI_HIDER -> uiHiderOn
        // DND has no read-back key in Curbox API v7 — treated as actionable-but-unverifiable.
        PassTargetKind.DND -> null
    }

    data class UiHiderScript(val id: String, val label: String, val packageName: String, val isEnabled: Boolean)
}

/**
 * Overlap-aware partition of a confirmed target list:
 * - [toExecute]: live `enabled` and held by NO active pass — the pass will disable these.
 * - [toHold]: already paused by ANOTHER still-running pass — skip re-sending `enable=false`
 *   (Curbox state is already paused) BUT record them as held by THIS pass, so when the
 *   earlier pass expires, `PassReconciler` keeps them paused until zero active passes hold them.
 * - [skipped]: already Off with no holder, unsupported UI Hider flavor, or no active Focus —
 *   never executed, never recorded, never restored.
 */
data class PassTargetPartition(
    val toExecute: List<PassTarget>,
    val toHold: List<PassTarget>,
    val skipped: List<PassTarget>
)

fun partitionPassTargets(
    targets: List<PassTarget>,
    snapshot: CurboxTargetSnapshot,
    folder: LedgerFolder,
    nowMs: Long = System.currentTimeMillis()
): PassTargetPartition {
    val distinct = targets.distinctBy { it.stableKey }
    val toExecute = mutableListOf<PassTarget>()
    val toHold = mutableListOf<PassTarget>()
    val skipped = mutableListOf<PassTarget>()
    for (target in distinct) {
        val pausedByOther = folder.ownedPasses.any { pass ->
            pass.isCurrentlyRunning(nowMs) && pass.holdsTarget(target)
        }
        when {
            target.kind == PassTargetKind.UI_HIDER ->
                if (snapshot.uiHiderToggleSupported && snapshot.uiHiderOn == true) {
                    toExecute.add(target)
                } else {
                    skipped.add(target)
                }
            target.kind == PassTargetKind.FOCUS ->
                if (snapshot.focusActive) toExecute.add(target) else skipped.add(target)
            target.kind == PassTargetKind.DND -> toExecute.add(target) // no read-back; unverifiable, never blocks
            pausedByOther -> toHold.add(target)
            snapshot.isActive(target) == true -> toExecute.add(target)
            else -> skipped.add(target) // already Off with no active pass holding it
        }
    }
    return PassTargetPartition(toExecute, toHold, skipped)
}

/**
 * A target already Off or already paused (by a still-running pass) is filtered out of a
 * transaction: the pass never switches `enabled -> disabled` for it, never fails because
 * of it, and never records it in `actuallyDisabledTargets`.
 */
fun filterActionableTargets(
    targets: List<PassTarget>,
    snapshot: CurboxTargetSnapshot,
    folder: LedgerFolder,
    nowMs: Long = System.currentTimeMillis()
): List<PassTarget> = targets.distinctBy { it.stableKey }.filter { target ->
    when (target.kind) {
        PassTargetKind.UI_HIDER -> snapshot.uiHiderToggleSupported && snapshot.uiHiderOn == true
        PassTargetKind.FOCUS -> snapshot.focusActive
        PassTargetKind.DND -> true // no read-back; still executed, restored best-effort on expiry
        else -> {
            val live = snapshot.isActive(target)
            val pausedByOther = folder.ownedPasses.any { pass ->
                pass.isCurrentlyRunning(nowMs) && pass.holdsTarget(target)
            }
            live == true && !pausedByOther
        }
    }
}

/**
 * Confirm-sheet row model: whether each bundled target is selectable right now,
 * with an honest subtitle for every state (Off / Already paused / Read-only / No focus).
 */
data class PassTargetRow(
    val target: PassTarget,
    val checked: Boolean,
    val enabled: Boolean,
    val subtitle: String,
    val readOnlyBadge: Boolean = false
)

fun buildPassTargetRows(
    bundle: PassBundleConfig,
    snapshot: CurboxTargetSnapshot,
    folder: LedgerFolder,
    nowMs: Long = System.currentTimeMillis(),
    formatTime: (Long) -> String = { epochMs -> "" }
): List<PassTargetRow> {
    val bundled = bundle.targets.distinctBy { it.stableKey }
    val rows = mutableListOf<PassTargetRow>()

    bundled.firstOrNull { it.kind == PassTargetKind.FOCUS }?.let { focusTarget ->
        rows += PassTargetRow(
            target = focusTarget,
            checked = snapshot.focusActive,
            enabled = snapshot.focusActive,
            subtitle = if (snapshot.focusActive) "Stop active Focus session" else "No active Focus session"
        )
    }

    bundled.filter { it.kind != PassTargetKind.FOCUS }.forEach { target ->
        when (target.kind) {
            PassTargetKind.UI_HIDER -> {
                val supported = snapshot.uiHiderToggleSupported
                rows += PassTargetRow(
                    target = target,
                    checked = false,
                    enabled = false,
                    subtitle = if (supported) "Global UI Hider toggle" else "Curbox build cannot toggle UI Hider",
                    readOnlyBadge = !supported
                )
            }
            PassTargetKind.DND -> rows += PassTargetRow(
                target = target,
                checked = true,
                enabled = true,
                subtitle = "No read-back in Curbox API (restored best-effort)"
            )
            else -> {
                val live = snapshot.isActive(target)
                val pausingPass = folder.ownedPasses.firstOrNull { pass ->
                    pass.isCurrentlyRunning(nowMs) && pass.holdsTarget(target)
                }
                val pausedUntil = pausingPass?.expiresAtMs
                val (checked, enabled, subtitle) = when {
                    pausedUntil != null && live == false ->
                        Triple(false, false, "Already paused until ${formatTime(pausedUntil)}")
                    live == false -> Triple(false, false, "Already Off")
                    else -> Triple(true, true, if (live == true) "Live: Enabled" else "Live state unknown")
                }
                rows += PassTargetRow(target, checked, enabled, subtitle)
            }
        }
    }
    return rows
}

/** Rows the user can actually confirm: checked AND enabled, dropped read-only badges. */
fun actionableRows(rows: List<PassTargetRow>): List<PassTarget> =
    rows.filter { it.checked && it.enabled }.map { it.target }

/** Live context of a placed focus stake (escrow itself lives in the ledger fold). */
@Serializable
data class FocusStakeState(
    val stakeGold: Int = 0,
    val endsAtMs: Long = 0L
) {
    val isPlaced: Boolean get() = stakeGold > 0
}
