package com.habitat.companion.core.curbox

import com.habitat.companion.core.sync.LocalCurboxGroupMap
import com.habitat.companion.core.sync.LocalCurboxGroupTarget
import com.habitat.companion.core.sync.LogicalLockTier

/**
 * Pure-JVM drift status describing whether Habitat's expected lock state matches Curbox live state.
 */
enum class CurboxSyncHealthStatus(val label: String) {
    IN_SYNC("In Sync"),
    SYNC_MISMATCH("Sync Mismatch"),
    UNBOUND("Unbound"),
    API_OFF("Curbox API Off"),
    PERMISSION_NEEDED("Permission Needed"),
}

/** Evaluated snapshot comparing expected Habitat lock groups vs live Curbox group states. */
data class CurboxSyncHealthReport(
    val status: CurboxSyncHealthStatus,
    val expectedActiveCount: Int,
    val liveActiveCount: Int,
    val mismatchedGroupIds: List<String> = emptyList(),
    val pendingQueueCount: Int = 0,
    val summary: String,
) {
    val isHealthy: Boolean get() = status == CurboxSyncHealthStatus.IN_SYNC
}

/** Action queued safely when Curbox is temporarily disconnected so reconnect reconciles automatically. */
data class PendingCurboxAction(
    val id: String,
    val groupId: String,
    val shouldBeActive: Boolean,
    val enqueuedAtMs: Long,
)

/** State helper guaranteeing the Stage 6 Live Round-Trip Test Lock ALWAYS auto-releases within 10s. */
data class TestLockState(
    val active: Boolean = false,
    val groupId: String = "",
    val startedAtMs: Long = 0L,
    val autoReleaseAtMs: Long = 0L,
) {
    fun remainingSeconds(nowMs: Long): Int =
        if (!active) 0 else ((autoReleaseAtMs - nowMs).coerceAtLeast(0L) / 1000L).toInt()

    fun shouldAutoRelease(nowMs: Long): Boolean =
        active && autoReleaseAtMs > 0L && nowMs >= autoReleaseAtMs

    companion object {
        const val AUTO_RELEASE_DURATION_MS = 10_000L

        fun start(groupId: String, nowMs: Long): TestLockState = TestLockState(
            active = true,
            groupId = groupId,
            startedAtMs = nowMs,
            autoReleaseAtMs = nowMs + AUTO_RELEASE_DURATION_MS,
        )

        fun idle(): TestLockState = TestLockState()
    }
}

/**
 * Pure-JVM helper for Curbox drift detection, 1-group fallback resolution, pending reconciliation
 * queue deduplication, and redacted diagnostics formatting (zero secrets or personal paths).
 */
object CurboxSyncHealth {

    const val EXACT_CURBOX_API_PATH = "Reducers → Advanced → Curbox API → Allow other apps"

    /**
     * Evaluates expected vs live active state for configured app-blocker groups.
     * Supports 1-group fallback when only a single Curbox group is mapped.
     */
    fun evaluate(
        fsmState: CurboxFsmState,
        expectLocked: Boolean,
        groupMap: LocalCurboxGroupMap,
        liveBlockGroups: Map<String, Boolean>,
        pendingQueueSize: Int = 0,
    ): CurboxSyncHealthReport {
        when (fsmState) {
            CurboxFsmState.CONNECTED_UNGRANTED,
            CurboxFsmState.REQUESTING_PERMISSION -> return CurboxSyncHealthReport(
                status = CurboxSyncHealthStatus.PERMISSION_NEEDED,
                expectedActiveCount = 0,
                liveActiveCount = liveBlockGroups.count { it.value },
                pendingQueueCount = pendingQueueSize,
                summary = "Approve Habitat inside Curbox API ($EXACT_CURBOX_API_PATH).",
            )
            CurboxFsmState.NOT_INSTALLED,
            CurboxFsmState.DISCONNECTED,
            CurboxFsmState.BINDING,
            CurboxFsmState.ERROR -> return CurboxSyncHealthReport(
                status = CurboxSyncHealthStatus.UNBOUND,
                expectedActiveCount = if (expectLocked) resolveEffectiveGroupIds(groupMap).size else 0,
                liveActiveCount = liveBlockGroups.count { it.value },
                pendingQueueCount = pendingQueueSize,
                summary = "Waiting to bind Curbox service (auto-reconciles on reconnect).",
            )
            CurboxFsmState.READY -> Unit
        }

        val targetIds = resolveEffectiveGroupIds(groupMap)
        if (targetIds.isEmpty()) {
            return CurboxSyncHealthReport(
                status = CurboxSyncHealthStatus.IN_SYNC,
                expectedActiveCount = 0,
                liveActiveCount = liveBlockGroups.count { it.value },
                pendingQueueCount = pendingQueueSize,
                summary = "Connected · Map at least 1 Curbox group in Setup Wizard.",
            )
        }

        val mismatched = targetIds.filter { gid ->
            val live = liveBlockGroups[gid] ?: return@filter false
            live != expectLocked
        }
        val expectedCount = if (expectLocked) targetIds.size else 0
        val liveCount = targetIds.count { liveBlockGroups[it] == true }

        return if (mismatched.isEmpty()) {
            CurboxSyncHealthReport(
                status = CurboxSyncHealthStatus.IN_SYNC,
                expectedActiveCount = expectedCount,
                liveActiveCount = liveCount,
                pendingQueueCount = pendingQueueSize,
                summary = "All ${targetIds.size} mapped group(s) match Habitat lock state.",
            )
        } else {
            CurboxSyncHealthReport(
                status = CurboxSyncHealthStatus.SYNC_MISMATCH,
                expectedActiveCount = expectedCount,
                liveActiveCount = liveCount,
                mismatchedGroupIds = mismatched,
                pendingQueueCount = pendingQueueSize,
                summary = "${mismatched.size} group(s) drifted — tap Re-Sync Now.",
            )
        }
    }

    /**
     * Resolves distinct app-blocker group IDs across Tier 1 & Tier 2 with single-group fallback
     * so users with only one Curbox group still get reliable locking & drift checks.
     */
    fun resolveEffectiveGroupIds(groupMap: LocalCurboxGroupMap): List<String> {
        val tier1 = groupMap.resolveTierTargets(LogicalLockTier.TIER_1)?.appBlockerGroupId.orEmpty()
        val tier2 = groupMap.resolveTierTargets(LogicalLockTier.TIER_2)?.appBlockerGroupId.orEmpty()
        val combined = listOf(tier1, tier2).filter { it.isNotBlank() }.distinct()
        if (combined.isNotEmpty()) return combined
        return groupMap.mappings.values
            .mapNotNull(LocalCurboxGroupTarget::appBlockerGroupId)
            .filter { it.isNotBlank() }
            .distinct()
    }

    /**
     * Deduplicates pending actions per `groupId`, keeping only the newest desired state.
     */
    fun enqueueDeduplicated(
        existing: List<PendingCurboxAction>,
        next: PendingCurboxAction,
    ): List<PendingCurboxAction> = existing.filterNot { it.groupId == next.groupId } + next

    /** Builds a shareable, strictly redacted diagnostics report (zero personal info or secrets). */
    fun buildRedactedReport(
        report: CurboxSyncHealthReport,
        fsmState: CurboxFsmState,
        packageName: String?,
        mappedCount: Int,
        shizukuReady: Boolean,
    ): String = buildString {
        appendLine("Habitat Curbox Diagnostics (Redacted)")
        appendLine("fsm_state=${fsmState.name}")
        appendLine("sync_health=${report.status.name}")
        appendLine("curbox_pkg=${packageName ?: "unknown"}")
        appendLine("mapped_groups=$mappedCount")
        appendLine("expected_active=${report.expectedActiveCount}")
        appendLine("live_active=${report.liveActiveCount}")
        appendLine("mismatched=${report.mismatchedGroupIds.size}")
        appendLine("pending_queue=${report.pendingQueueCount}")
        appendLine("shizuku_ready=$shizukuReady")
        appendLine("api_path=$EXACT_CURBOX_API_PATH")
    }.trimEnd()
}
