package com.habitat.companion.feature.lockdown

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.automirrored.rounded.FactCheck
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.habitat.companion.ui.components.HabitatPillButton
import com.habitat.companion.ui.components.IconWell
import com.habitat.companion.ui.components.IconWellTone
import com.habitat.companion.ui.components.LocalFrameConfig
import com.habitat.companion.ui.components.SegmentedGroup
import com.habitat.companion.ui.components.SegmentedSurface
import com.habitat.companion.ui.components.sheetShape
import com.habitat.companion.ui.state.HabitatUiState
import com.habitat.companion.ui.state.HabitatViewModel
import com.habitat.companion.core.theme.HabitatTextTokens
import com.habitat.companion.core.theme.HabitatTheme

/**
 * Slice 2 Task Gate modal sheet requiring a quick proof/task selection before finishing Focus.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TaskGateSheet(
    state: HabitatUiState,
    viewModel: HabitatViewModel,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val semantics = HabitatTheme.colors

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = LocalFrameConfig.current.sheetShape(),
        containerColor = semantics.sheetContainer,
        dragHandle = { BottomSheetDefaults.DragHandle(color = semantics.mutedCaption.copy(alpha = 0.45f)) },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Complete Focus Gate",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "Pick how you want to verify ${state.activeFocus?.groupName ?: "this block"} before collecting rewards.",
                    style = HabitatTextTokens.RowSubtitle,
                    color = semantics.mutedCaption,
                )
            }

            SegmentedGroup {
                GateOptionRow(
                    index = 0,
                    count = 4,
                    title = "Eat the Frog",
                    subtitle = state.frog.title ?: "Verify daily frog quest",
                    icon = Icons.Rounded.TaskAlt,
                    tone = IconWellTone.PRIMARY,
                    onClick = { viewModel.completeFocusFromGate("Eat the Frog") },
                )
                GateOptionRow(
                    index = 1,
                    count = 4,
                    title = "Log MCQ Sprint",
                    subtitle = "Adds +10 MCQs toward pending bounty",
                    icon = Icons.AutoMirrored.Rounded.FactCheck,
                    tone = IconWellTone.POSITIVE,
                    onClick = {
                        viewModel.addMcqCount(10)
                        viewModel.completeFocusFromGate("MCQ Sprint")
                    },
                )
                GateOptionRow(
                    index = 2,
                    count = 4,
                    title = "Anki Sync",
                    subtitle = "Logs +25 reviewed cards",
                    icon = Icons.Rounded.AutoStories,
                    tone = IconWellTone.WARNING,
                    onClick = {
                        viewModel.addAnkiCardsCount(25)
                        viewModel.completeFocusFromGate("Anki Sync")
                    },
                )
                GateOptionRow(
                    index = 3,
                    count = 4,
                    title = "Photo Proof",
                    subtitle = if (state.geminiKeyConfigured) {
                        "CameraX · AI Check via your Gemini key"
                    } else {
                        "CameraX · Local-only (unverified)"
                    },
                    icon = Icons.Rounded.CameraAlt,
                    tone = IconWellTone.NEUTRAL,
                    onClick = {
                        viewModel.setShowTaskGateSheet(false)
                        viewModel.setShowCameraProofSheet(true)
                    },
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                HabitatPillButton(
                    onClick = onDismiss,
                    containerColor = semantics.cardHighest,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Keep Focusing", maxLines = 1, softWrap = false)
                }
            }
            Spacer(modifier = Modifier.height(2.dp))
        }
    }
}

@Composable
private fun GateOptionRow(
    index: Int,
    count: Int,
    title: String,
    subtitle: String,
    icon: ImageVector,
    tone: IconWellTone,
    onClick: () -> Unit,
) {
    val semantics = HabitatTheme.colors
    SegmentedSurface(
        index = index,
        count = count,
        containerColor = semantics.cardSolid,
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
        onClick = onClick,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            IconWell(icon = icon, tone = tone, size = 38.dp, iconSize = 19.dp)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = HabitatTextTokens.RowTitle,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                )
                Text(
                    text = subtitle,
                    style = HabitatTextTokens.RowSubtitle,
                    color = semantics.mutedCaption,
                    maxLines = 1,
                )
            }
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = semantics.mutedCaption,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}
