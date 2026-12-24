package com.habitat.companion.feature.rpg

import com.habitat.companion.core.sync.PairingKeyVault
import com.habitat.companion.feature.lockdown.TimeBankRules
import com.habitat.companion.feature.lockdown.PendingSettingChange
import com.habitat.companion.feature.lockdown.SettingsChangeDelayEngine
import com.habitat.companion.feature.lockdown.TimeBankEngine
import com.habitat.companion.feature.tasks.ScheduleImportEngine
import com.habitat.companion.ui.state.SkillTreeCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class Phase5ASkillTreeAndAuditTest {

    @Test
    fun `skill tree catalog is a valid 17-node DAG across all five branches`() {
        val nodes = SkillTreeCatalog.defaultRadialNodes()
        assertEquals(17, nodes.size)
        assertTrue(
            "Expected valid DAG with zero issues",
            SkillTreeCatalog.validateDag(nodes).isEmpty(),
        )
        assertEquals(
            setOf("CORE", "DEPTH", "VEIL", "REAPER", "CRAFT"),
            nodes.map { it.branch }.toSet(),
        )
        assertEquals(SkillTreeCatalog.BRANCH_ORDER.toSet(), nodes.map { it.branch }.toSet())
    }

    @Test
    fun `prerequisiteChain and downstreamDependents traverse full branch and bridge paths`() {
        val nodes = SkillTreeCatalog.defaultRadialNodes()
        assertEquals(emptySet<String>(), SkillTreeCatalog.prerequisiteChain("r_core", nodes))
        assertEquals(16, SkillTreeCatalog.downstreamDependents("r_core", nodes).size)

        assertEquals(setOf("d_1", "r_core"), SkillTreeCatalog.prerequisiteChain("d_2", nodes))
        assertEquals(setOf("d_3", "k_ne", "k_nw"), SkillTreeCatalog.downstreamDependents("d_2", nodes))

        // Diagonal bridge requires both adjacent Ring 2 nodes and their full chains
        assertEquals(
            setOf("d_2", "v_2", "d_1", "v_1", "r_core"),
            SkillTreeCatalog.prerequisiteChain("k_ne", nodes),
        )
        assertEquals(emptySet<String>(), SkillTreeCatalog.downstreamDependents("d_3", nodes))
    }

    @Test
    fun `validateDag catches missing prerequisites and cycles`() {
        val base = SkillTreeCatalog.defaultRadialNodes().take(2)
        val brokenMissing = base.map {
            if (it.id == "d_1") it.copy(requiresIds = listOf("non_existent")) else it
        }
        assertTrue(SkillTreeCatalog.validateDag(brokenMissing).any { it.contains("Missing prerequisite") })

        val cyclic = listOf(
            base[0].copy(id = "a", requiresIds = listOf("b")),
            base[1].copy(id = "b", requiresIds = listOf("a")),
        )
        assertTrue(SkillTreeCatalog.validateDag(cyclic).any { it.contains("Cycle detected") })
    }

    @Test
    fun `attemptUnlockNode enforces prereqs points and prevents double-spend`() {
        val nodes = SkillTreeCatalog.defaultRadialNodes()

        // Locked node cannot be unlocked before parent
        val lockedRes = ProgressionEconomyController.attemptUnlockNode(nodes, availablePoints = 5, nodeId = "d_2")
        assertTrue(lockedRes is ProgressionEconomyController.SkillTreeUnlockOutcome.MissingPrerequisites)

        // Missing points fails cleanly
        val noPointsRes = ProgressionEconomyController.attemptUnlockNode(nodes, availablePoints = 0, nodeId = "d_1")
        assertTrue(noPointsRes is ProgressionEconomyController.SkillTreeUnlockOutcome.InsufficientPoints)

        // Valid unlock succeeds once
        val okRes = ProgressionEconomyController.attemptUnlockNode(nodes, availablePoints = 2, nodeId = "d_1")
        assertTrue(okRes is ProgressionEconomyController.SkillTreeUnlockOutcome.Unlocked)
        val unlocked = okRes as ProgressionEconomyController.SkillTreeUnlockOutcome.Unlocked
        assertEquals(1, unlocked.remainingPoints)
        assertTrue(unlocked.updatedNodes.first { it.id == "d_1" }.unlocked)

        // Duplicate rapid call returns AlreadyUnlocked without deducting another point
        val dupRes = ProgressionEconomyController.attemptUnlockNode(
            unlocked.updatedNodes,
            availablePoints = unlocked.remainingPoints,
            nodeId = "d_1",
        )
        assertTrue(dupRes is ProgressionEconomyController.SkillTreeUnlockOutcome.AlreadyUnlocked)

        // Refund math excludes r_core
        assertEquals(1, ProgressionEconomyController.refundedSkillPoints(unlocked.updatedNodes))
    }

    @Test
    fun `carryover pairing code alphabet excludes ambiguous characters and formats cleanly`() {
        val forbidden = setOf('0', 'O', '1', 'I', 'l')
        assertTrue(PairingKeyVault.PAIRING_ALPHABET.none { it in forbidden })
        val code8 = PairingKeyVault.generatePairingCode(8)
        assertEquals(8, code8.length)
        assertEquals(9, PairingKeyVault.formatForDisplay(code8).length)
        val code6 = PairingKeyVault.generatePairingCode(6)
        assertEquals(6, code6.length)
        assertEquals(code6, PairingKeyVault.formatForDisplay(code6))
    }

    @Test
    fun `carryover settings change delay falls back to monotonic clock when BOOT_COUNT is unavailable`() {
        val item = PendingSettingChange(
            settingKey = "daily_cap_minutes",
            label = "Daily cap",
            newValueJson = "90",
            queuedAtElapsedMs = 50_000L,
            delayMs = 120_000L,
            remainingMsAtLastSave = 120_000L,
            queuedAtWallMs = 1_700_000_000_000L,
            queuedBootCount = -1,
        )
        // Normal monotonic progression with BOOT_COUNT <= 0 keeps elapsed offset
        val progressed = SettingsChangeDelayEngine.reconcileOnClock(
            pending = listOf(item),
            nowElapsedMs = 90_000L,
            currentBootCount = -1,
        )
        assertEquals(50_000L, progressed.first().queuedAtElapsedMs)
        assertEquals(80_000L, progressed.first().remainingMsAtLastSave)

        // Reversed monotonic clock indicates reboot even without BOOT_COUNT
        val rebooted = SettingsChangeDelayEngine.reconcileOnClock(
            pending = listOf(item),
            nowElapsedMs = 10_000L,
            currentBootCount = -1,
        )
        assertEquals(10_000L, rebooted.first().queuedAtElapsedMs)
    }

    @Test
    fun `carryover schedule import enforces 8MB limit and reaps stale temp files`() {
        assertEquals(8 * 1024 * 1024, ScheduleImportEngine.MAX_IMPORT_BYTES)
        val tempRoot = Files.createTempDirectory("habitat_sched_test").toFile()
        try {
            val importDir = File(tempRoot, "schedule_import_tmp").apply { mkdirs() }
            val staleFile = File(importDir, "old.pdf").apply {
                writeText("stale")
                setLastModified(1_000L)
            }
            val freshFile = File(importDir, "fresh.pdf").apply {
                writeText("fresh")
                setLastModified(10_000_000L)
            }
            val removed = ScheduleImportEngine.reapStaleTempFiles(
                cacheDir = tempRoot,
                maxAgeMs = 3_600_000L,
                nowMs = 10_000_000L,
            )
            assertEquals(1, removed)
            assertTrue(!staleFile.exists())
            assertTrue(freshFile.exists())
        } finally {
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun `emergency override cooldown remaining computes positive window and expires cleanly`() {
        val rules = TimeBankRules(emergencyOverrideCooldownMinutes = 24 * 60)
        val last = 1_000_000L
        val mid = last + 60 * 60_000L
        val after = last + 25 * 60 * 60_000L
        assertEquals(23 * 60 * 60_000L, TimeBankEngine.computeEmergencyOverrideCooldownRemainingMs(last, mid, rules))
        assertEquals(0L, TimeBankEngine.computeEmergencyOverrideCooldownRemainingMs(last, after, rules))
    }
}
