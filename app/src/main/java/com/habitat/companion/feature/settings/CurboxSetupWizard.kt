package com.habitat.companion.feature.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.habitat.companion.core.curbox.CurboxClient
import com.habitat.companion.core.curbox.CurboxFsmState
import com.habitat.companion.core.curbox.CurboxSyncHealth
import com.habitat.companion.core.curbox.CurboxSyncHealthReport
import com.habitat.companion.core.curbox.CurboxSyncHealthStatus
import com.habitat.companion.core.curbox.TestLockState
import com.habitat.companion.core.sync.LocalCurboxGroupMap
import com.habitat.companion.core.sync.LocalCurboxGroupTarget
import com.habitat.companion.core.sync.LogicalLockTier
import com.habitat.companion.core.theme.HabitatMono
import com.habitat.companion.core.theme.HabitatTheme
import com.habitat.companion.core.theme.LocalHabitatMotionTuning
import com.habitat.companion.core.theme.ButtonPhysicsRole
import com.habitat.companion.core.theme.habitatButtonPhysics
import kotlinx.coroutines.delay

/**
 * Guided 6-step Curbox Setup Wizard + Live Sync Inspector embedded cleanly inside
 * `Settings → Lock & Curbox`. Written in crisp, plain English for non-developers.
 */
@Composable
fun CurboxSetupWizardAndInspector(
    fsmState: CurboxFsmState,
    installedPackage: String?,
    blockGroups: List<CurboxClient.BlockGroup>,
    groupMap: LocalCurboxGroupMap,
    expectLocked: Boolean,
    shizukuReady: Boolean,
    onRequestPermission: () -> Unit,
    onReSyncNow: () -> Unit,
    onSaveGroupMapping: (LogicalLockTier, String) -> Unit,
    onRunTestLock: (String) -> Unit,
    onReleaseTestLock: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val semantics = HabitatTheme.colors
    val tuning = LocalHabitatMotionTuning.current
    var activeStep by rememberSaveable { mutableIntStateOf(0) }
    var testLock by remember { mutableStateOf(TestLockState.idle()) }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    val liveMap = remember(blockGroups) { blockGroups.associate { it.id to it.isActive } }
    val healthReport: CurboxSyncHealthReport = remember(fsmState, expectLocked, groupMap, liveMap) {
        CurboxSyncHealth.evaluate(
            fsmState = fsmState,
            expectLocked = expectLocked,
            groupMap = groupMap,
            liveBlockGroups = liveMap,
        )
    }

    // Strict 10-second auto-release safety timer for the Round-Trip Test Lock
    LaunchedEffect(testLock.active, testLock.autoReleaseAtMs) {
        while (testLock.active) {
            nowMs = System.currentTimeMillis()
            if (testLock.shouldAutoRelease(nowMs)) {
                val gid = testLock.groupId
                testLock = TestLockState.idle()
                onReleaseTestLock(gid)
                break
            }
            delay(250L)
        }
    }

    Column(
        modifier = modifier.fillMaxWidth().testTag("curbox_wizard_container"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Live Sync Inspector Card
        CurboxLiveSyncInspectorCard(
            report = healthReport,
            onReSyncNow = onReSyncNow,
            onCopyReport = {
                val reportText = CurboxSyncHealth.buildRedactedReport(
                    report = healthReport,
                    fsmState = fsmState,
                    packageName = installedPackage,
                    mappedCount = CurboxSyncHealth.resolveEffectiveGroupIds(groupMap).size,
                    shizukuReady = shizukuReady,
                )
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                cm?.setPrimaryClip(ClipData.newPlainText("Curbox Report", reportText))
                Toast.makeText(context, "Copied redacted Curbox report", Toast.LENGTH_SHORT).show()
            },
        )

        // Guided 6-step setup card
        Surface(
            shape = RoundedCornerShape(tuning.cardCornerDp),
            color = semantics.cardElevated,
            border = BorderStroke(0.75.dp, semantics.subtleBorder),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Guided Setup (6 Steps)",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    )
                    Text(
                        text = "Step ${activeStep + 1}/6",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = HabitatMono),
                        color = MaterialTheme.colorScheme.primary,
                    )
                }

                val steps = listOf(
                    "1. Install & Build Check" to (if (installedPackage != null) "Detected: $installedPackage" else "Install Curbox from GitHub or Play Store first."),
                    "2. Android Permissions" to "Grant Accessibility, Usage Access, and Overlay in Curbox. On Android 13+, unlock Restricted Settings (App info → ⋮) or use Shizuku.",
                    "3. Enable Curbox API" to "Exact path inside Curbox:\n${CurboxSyncHealth.EXACT_CURBOX_API_PATH}",
                    "4. Approve Habitat" to "Tap below so Curbox authorizes Habitat Companion to toggle your selected lock groups.",
                    "5. Map Lock Groups" to "Pick your auto-discovered Curbox groups below. Even 1 group works automatically for both tiers!",
                    "6. Live Round-Trip Test (10s)" to "Locks one mapped group for 10 seconds and ALWAYS auto-releases cleanly.",
                )

                val (stepTitle, stepBody) = steps[activeStep]
                Text(
                    text = stepTitle,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = stepBody,
                    style = MaterialTheme.typography.bodySmall,
                    color = semantics.mutedCaption,
                )

                when (activeStep) {
                    3 -> {
                        Button(
                            onClick = onRequestPermission,
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("wizard_approve_curbox"),
                        ) {
                            Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Approve Habitat in Curbox")
                        }
                    }
                    4 -> {
                        TierGroupDropdown(
                            label = "Tier 1 (Social / Light)",
                            selectedId = groupMap.targetFor(LogicalLockTier.TIER_1)?.appBlockerGroupId.orEmpty(),
                            groups = blockGroups,
                            onSelect = { gid -> onSaveGroupMapping(LogicalLockTier.TIER_1, gid) },
                        )
                        TierGroupDropdown(
                            label = "Tier 2 (Strict / Deep Work)",
                            selectedId = groupMap.targetFor(LogicalLockTier.TIER_2)?.appBlockerGroupId.orEmpty(),
                            groups = blockGroups,
                            onSelect = { gid -> onSaveGroupMapping(LogicalLockTier.TIER_2, gid) },
                        )
                    }
                    5 -> {
                        val candidateId = CurboxSyncHealth.resolveEffectiveGroupIds(groupMap).firstOrNull()
                            ?: blockGroups.firstOrNull()?.id.orEmpty()
                        val remaining = testLock.remainingSeconds(nowMs)
                        AnimatedVisibility(visible = testLock.active) {
                            Text(
                                text = "Test Lock active — auto-releasing in ${remaining}s",
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontFamily = HabitatMono,
                                    fontWeight = FontWeight.Bold,
                                ),
                                color = semantics.warning,
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Button(
                                onClick = {
                                    if (candidateId.isNotBlank()) {
                                        val now = System.currentTimeMillis()
                                        testLock = TestLockState.start(candidateId, now)
                                        onRunTestLock(candidateId)
                                    }
                                },
                                enabled = !testLock.active && candidateId.isNotBlank(),
                                modifier = Modifier.weight(1f).height(48.dp).testTag("wizard_test_lock_10s"),
                            ) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Test Lock (10s)")
                            }
                            if (testLock.active) {
                                OutlinedButton(
                                    onClick = {
                                        val gid = testLock.groupId
                                        testLock = TestLockState.idle()
                                        onReleaseTestLock(gid)
                                    },
                                    modifier = Modifier.height(48.dp),
                                ) {
                                    Text("Release Now")
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    TextButton(
                        onClick = { activeStep = (activeStep - 1).coerceAtLeast(0) },
                        enabled = activeStep > 0,
                        modifier = Modifier.height(48.dp),
                    ) {
                        Text("Back")
                    }
                    TextButton(
                        onClick = { activeStep = (activeStep + 1).coerceAtMost(steps.lastIndex) },
                        enabled = activeStep < steps.lastIndex,
                        modifier = Modifier.height(48.dp).testTag("wizard_next_step"),
                    ) {
                        Text("Next Step")
                    }
                }
            }
        }
    }
}

@Composable
private fun CurboxLiveSyncInspectorCard(
    report: CurboxSyncHealthReport,
    onReSyncNow: () -> Unit,
    onCopyReport: () -> Unit,
) {
    val semantics = HabitatTheme.colors
    val tuning = LocalHabitatMotionTuning.current
    val (tint, icon) = when (report.status) {
        CurboxSyncHealthStatus.IN_SYNC -> semantics.positive to Icons.Rounded.CheckCircle
        CurboxSyncHealthStatus.SYNC_MISMATCH -> semantics.warning to Icons.Rounded.WarningAmber
        CurboxSyncHealthStatus.API_OFF,
        CurboxSyncHealthStatus.PERMISSION_NEEDED,
        CurboxSyncHealthStatus.UNBOUND -> semantics.danger to Icons.Rounded.ErrorOutline
    }
    Surface(
        shape = RoundedCornerShape(tuning.cardCornerDp),
        color = tint.copy(alpha = 0.09f),
        border = BorderStroke(0.75.dp, tint.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth().testTag("curbox_live_sync_inspector"),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
                Text(
                    text = "Live Sync Inspector · ${report.status.label}",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = tint,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = report.summary,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = "Expected active: ${report.expectedActiveCount} · Live active: ${report.liveActiveCount} · Queued: ${report.pendingQueueCount}",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = HabitatMono),
                color = semantics.mutedCaption,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = onReSyncNow,
                    modifier = Modifier.weight(1f).height(48.dp).habitatButtonPhysics(role = ButtonPhysicsRole.SECONDARY).testTag("curbox_resync_now"),
                ) {
                    Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Re-Sync Now", maxLines = 1)
                }
                OutlinedButton(
                    onClick = onCopyReport,
                    modifier = Modifier.height(48.dp).testTag("curbox_copy_redacted_report"),
                ) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy Redacted Curbox Report", modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}

@Composable
private fun TierGroupDropdown(
    label: String,
    selectedId: String,
    groups: List<CurboxClient.BlockGroup>,
    onSelect: (String) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val selectedName = groups.firstOrNull { it.id == selectedId }?.name
        ?: if (selectedId.isBlank()) "Select group (auto-discovered)" else selectedId

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
        )
        OutlinedButton(
            onClick = { expanded = true },
            modifier = Modifier.fillMaxWidth().height(48.dp),
        ) {
            Text(
                text = if (groups.isEmpty()) "No Curbox groups found yet" else selectedName,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            groups.forEach { g ->
                DropdownMenuItem(
                    text = { Text("${g.name} (${g.appsCount} apps)") },
                    onClick = {
                        expanded = false
                        onSelect(g.id)
                    },
                )
            }
        }
    }
}
