package com.habitat.companion.ledger

/**
 * Stacked inventory entry (e.g. `Streak Freeze x2`) derived from a single source of truth.
 */
data class InventoryStack(
    val type: OwnedPass.PassType,
    val count: Int,
    val readyCount: Int,
    val activePass: OwnedPass?,
    val canActivate: Boolean
)

/**
 * Live block-group status shown on the Curbox tab (never hardcoded as "Active").
 */
sealed interface BlockGroupLiveStatus {
    data object Enabled : BlockGroupLiveStatus
    data class PausedUntil(val expiresAtMs: Long) : BlockGroupLiveStatus
    data object Paused : BlockGroupLiveStatus
    data object UnknownOffline : BlockGroupLiveStatus
}

/**
 * Single immutable UI snapshot derived from LedgerFolder + Curbox live state.
 * Shared by Home, Shop, and Curbox so tabs can NEVER contradict each other.
 */
data class DerivedUiState(
    val folder: LedgerFolder,
    val coinBoostScopeLabel: String,
    val activeCoinBoost: CoinBoost?,
    val canBuyCoinBoost: Boolean,
    val coinBoost15xLabel: String,
    val coinBoost20xLabel: String,
    val activePass: OwnedPass?,
    val activePassRemainingMinutes: Int,
    val groupedInventory: List<InventoryStack>,
    val dayPassPrice: Int,
    val leisurePassPrice: Int,
    val hpIsFull: Boolean,
    val hpPotionSubtext: String,
    val hpPotionEnabled: Boolean,
    val escalationScopeLabel: String,
    val blockGroupStatuses: Map<String, BlockGroupLiveStatus>
) {
    /**
     * Home active-pass pill, e.g. `Day Pass • 4 reducers paused until 04:00`.
     * Reducer count = the pass's actually-disabled snapshot (schema v2) or legacy group count.
     */
    val activePassScopeSummary: String?
        get() {
            val pass = activePass ?: return null
            val reducerCount = pass.heldTargets.count { it.kind != PassTargetKind.FOCUS }
            val focusStopped = pass.heldTargets.any { it.kind == PassTargetKind.FOCUS }
            return buildString {
                append(pass.type.displayName)
                if (reducerCount > 0 || focusStopped) {
                    append(" • ")
                    append(reducerCount)
                    append(" reducer")
                    if (reducerCount != 1) append("s")
                    append(" paused")
                }
            }
        }

    /** Expiry formatted by the UI layer (needs ZoneId); raw epoch for `until HH:MM`. */
    val activePassExpiresAtMs: Long?
        get() = activePass?.expiresAtMs
}

fun deriveUiState(
    folder: LedgerFolder,
    nowMs: Long = System.currentTimeMillis(),
    curboxConnected: Boolean = false,
    rawBlockGroupStates: Map<String, Boolean> = emptyMap()
): DerivedUiState {
    val cfg = folder.economyConfig
    val scopeLabel = if (cfg.coinBoostAppliesToXp) "Gold + XP" else "Gold only"
    val activeBoost = folder.activeCoinBoostOrNull(nowMs)
    val canBuyBoost = activeBoost == null && RpgEngine.canActivateCoinBoost(folder, nowMs)
    val durationHours = if (cfg.coinBoostDurationMinutes % 60 == 0) {
        "${cfg.coinBoostDurationMinutes / 60}h"
    } else {
        "${cfg.coinBoostDurationMinutes}m"
    }

    val activePass = folder.activeTimedPassOrNull(nowMs)
    val activePassMins = activePass?.expiresAtMs?.let { exp ->
        maxOf(0, ((exp - nowMs + 59_999L) / 60_000L).toInt())
    } ?: 0

    // Group non-expired inventory items into clean stacks (e.g. Streak Freeze x2)
    val nonExpired = folder.ownedPasses.filter { !it.isExpired(nowMs) }
    val groupedInventory = OwnedPass.PassType.entries.mapNotNull { type ->
        val matching = nonExpired.filter { it.type == type }
        if (matching.isEmpty()) return@mapNotNull null
        val ready = matching.filter { it.expiresAtMs == null }
        val running = matching.filter { it.isCurrentlyRunning(nowMs) }.maxByOrNull { it.expiresAtMs ?: 0L }
        val activatable = ready.isNotEmpty() &&
            (type == OwnedPass.PassType.DAY_PASS || type == OwnedPass.PassType.LEISURE_PASS_1H)
        InventoryStack(
            type = type,
            count = matching.size,
            readyCount = ready.size,
            activePass = running,
            canActivate = activatable
        )
    }

    val hpFull = folder.hp >= cfg.maxHp
    val hpSubtext = if (hpFull) {
        "HP is full (${folder.hp}/${cfg.maxHp})"
    } else {
        "Restore +${cfg.recoveryHpRestore} HP immediately (capped at ${cfg.maxHp})"
    }

    val escalationLabel = when (cfg.passEscalationScope) {
        PassEscalationScope.PER_PASS_TYPE -> "Per pass type"
        PassEscalationScope.SHARED_POOL -> "Shared pool"
    }

    val groupStatuses = rawBlockGroupStates.mapValues { (groupId, isActive) ->
        if (!curboxConnected) {
            BlockGroupLiveStatus.UnknownOffline
        } else {
            val target = PassTarget(PassTargetKind.APP_BLOCKER_GROUP, groupId)
            val pausingPass = folder.ownedPasses
                .filter { it.isCurrentlyRunning(nowMs) && it.holdsTarget(target) }
                .maxByOrNull { it.expiresAtMs ?: 0L }
            when {
                pausingPass?.expiresAtMs != null && !isActive -> BlockGroupLiveStatus.PausedUntil(pausingPass.expiresAtMs)
                isActive -> BlockGroupLiveStatus.Enabled
                else -> BlockGroupLiveStatus.Paused
            }
        }
    }

    return DerivedUiState(
        folder = folder,
        coinBoostScopeLabel = scopeLabel,
        activeCoinBoost = activeBoost,
        canBuyCoinBoost = canBuyBoost,
        coinBoost15xLabel = "1.5x Coin Boost ($durationHours)",
        coinBoost20xLabel = "2.0x Coin Boost ($durationHours)",
        activePass = activePass,
        activePassRemainingMinutes = activePassMins,
        groupedInventory = groupedInventory,
        dayPassPrice = RpgEngine.computePassPrice(folder, OwnedPass.PassType.DAY_PASS),
        leisurePassPrice = RpgEngine.computePassPrice(folder, OwnedPass.PassType.LEISURE_PASS_1H),
        hpIsFull = hpFull,
        hpPotionSubtext = hpSubtext,
        hpPotionEnabled = !hpFull && folder.gold >= cfg.hpPotionGold,
        escalationScopeLabel = escalationLabel,
        blockGroupStatuses = groupStatuses
    )
}
