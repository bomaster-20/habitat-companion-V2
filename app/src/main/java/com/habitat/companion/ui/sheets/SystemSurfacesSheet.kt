package com.habitat.companion.ui.sheets

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.habitat.companion.ui.components.HabitatBrandIcon
import com.habitat.companion.ui.components.HabitatCard
import com.habitat.companion.ui.components.HabitatPillButton
import com.habitat.companion.ui.components.LocalFrameConfig
import com.habitat.companion.ui.components.MatrixBayCanvas
import com.habitat.companion.ui.components.SectionHeader
import com.habitat.companion.ui.components.habitatPress
import com.habitat.companion.ui.components.shapeFor
import com.habitat.companion.ui.components.sheetShape
import com.habitat.companion.ui.state.HabitatUiState
import com.habitat.companion.ui.state.HabitatViewModel
import com.habitat.companion.ui.theme.HabitatTextTokens
import com.habitat.companion.ui.theme.HabitatTheme

/**
 * System Surfaces Preview Sheet:
 * - 2x1 Mini Home Widget mockup
 * - 4x2 Expanded Home Widget mockup
 * - Persistent Ongoing Notification / Lock-Screen card
 * - Launcher Icon Mask & 3-Variant Brand Mark Preview (Squircle, Circle, Rounded, Monochrome)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SystemSurfacesSheet(
    state: HabitatUiState,
    viewModel: HabitatViewModel,
    onDismiss: () -> Unit,
) {
    val semantics = HabitatTheme.colors
    val frameCfg = LocalFrameConfig.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val cfg = state.focusPillConfig
    val active = state.activeFocus

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = semantics.sheetContainer,
        shape = frameCfg.sheetShape(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 560.dp)
                .align(Alignment.CenterHorizontally)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column {
                    Text("System Surfaces Preview", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold), color = MaterialTheme.colorScheme.onSurface)
                    Text("Glance widgets, notification & Curbox-sibling icon", style = HabitatTextTokens.RowSubtitle, color = semantics.mutedCaption)
                }
                IconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, contentDescription = "Close") }
            }

            // 1. Launcher Icon Mask Preview (variant selected in Customize -> Look)
            SectionHeader(title = "LAUNCHER ICON · ${state.selectedIconVariant.label.uppercase()} (1 OF 9)")
            HabitatCard(contentPadding = PaddingValues(14.dp)) {
                Text("MASK & MATERIAL YOU PREVIEW · 52dp (Switch all 9 in Customize → Frame)", style = HabitatTextTokens.MonoCaption, color = semantics.mutedCaption)
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    MaskPreviewTile("Squircle", RoundedCornerShape(16.dp)) {
                        HabitatBrandIcon(variant = state.selectedIconVariant, size = 50.dp)
                    }
                    MaskPreviewTile("Circle", CircleShape) {
                        HabitatBrandIcon(variant = state.selectedIconVariant, size = 50.dp)
                    }
                    MaskPreviewTile("Rounded", RoundedCornerShape(10.dp)) {
                        HabitatBrandIcon(variant = state.selectedIconVariant, size = 50.dp)
                    }
                    MaskPreviewTile("Mono A13+", CircleShape) {
                        Box(
                            modifier = Modifier
                                .size(50.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center,
                        ) {
                            HabitatBrandIcon(
                                variant = state.selectedIconVariant,
                                size = 42.dp,
                                dotColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                monochrome = true,
                            )
                        }
                    }
                }
            }

            // 2. 2x1 Mini Home Widget (160×80dp)
            SectionHeader(title = "GLANCE WIDGET · 2×1 MINI (160×80dp)")
            val miniShape = frameCfg.shapeFor()
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(78.dp)
                    .clip(miniShape)
                    .background(semantics.cardSolid)
                    .border(1.dp, semantics.subtleBorder, miniShape)
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        HabitatBrandIcon(variant = state.selectedIconVariant, size = 34.dp)
                        Column {
                            Text(if (active != null) "${active.remainingSeconds / 60}m left" else "${state.selectedDurationMinutes}:00", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"), color = MaterialTheme.colorScheme.onSurface)
                            Text("Ready · ${state.comboMultiplier}×", style = HabitatTextTokens.MonoCaption.copy(fontFeatureSettings = "tnum"), color = semantics.mutedCaption)
                        }
                    }
                    HabitatPillButton(
                        onClick = { if (active == null) viewModel.startFocus() else viewModel.togglePauseFocus() },
                        minHeight = 36.dp,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                    ) {
                        Icon(if (active == null || active.paused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                }
            }

            // 3. 4x2 Expanded Home Widget (320×160dp)
            SectionHeader(title = "GLANCE WIDGET · 4×2 EXPANDED (320×160dp)")
            val expandedShape = frameCfg.shapeFor(isHero = true)
            val bayShape = frameCfg.shapeFor(isCompact = true)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(142.dp)
                    .clip(expandedShape)
                    .background(semantics.cardSolid)
                    .border(1.dp, semantics.subtleBorder, expandedShape)
                    .padding(14.dp),
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(110.dp)
                            .clip(bayShape)
                            .background(semantics.canvas)
                            .padding(6.dp),
                    ) {
                        MatrixBayCanvas(
                            face = cfg.face,
                            shape = cfg.dotShape,
                            density = cfg.dotDensity,
                            palette = cfg.palette,
                            focusState = state.focusState,
                            focusProgress = active?.progress ?: 0.55f,
                            glyph = state.selectedLoadout.glyph,
                            isDark = HabitatTheme.feel.isDark,
                            isHighStakes = state.highStakesEscrowArmed,
                            highContrast = state.accessibility.highContrast,
                            reduceMotion = state.effectiveReduceMotion,
                            socketOutline = frameCfg.socketOutline,
                        )
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(if (active != null) "${active.remainingSeconds / 60}m : ${"%02d".format(active.remainingSeconds % 60)}" else "${state.selectedDurationMinutes}:00", style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"), color = MaterialTheme.colorScheme.onSurface)
                        Text("Next: ${state.frog.title ?: "Priority Task"}", style = MaterialTheme.typography.labelSmall, color = semantics.mutedCaption, maxLines = 1)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Box(
                                modifier = Modifier
                                    .habitatPress(CircleShape, MaterialTheme.colorScheme.primary) { if (active == null) viewModel.startFocus() else viewModel.togglePauseFocus() }
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                            ) {
                                Text(if (active == null) "Start" else "Pause", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onPrimary)
                            }
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(semantics.cardHighest)
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                            ) {
                                Text("${state.comboMultiplier}×", style = HabitatTextTokens.MonoCaption.copy(fontFeatureSettings = "tnum"), color = semantics.warning)
                            }
                        }
                    }
                }
            }

            // 4. Ongoing Notification / Lock-Screen Card
            SectionHeader(title = "ONGOING NOTIFICATION / LOCK SCREEN")
            HabitatCard(contentPadding = PaddingValues(14.dp), borderTint = semantics.subtleBorder) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    HabitatBrandIcon(variant = state.selectedIconVariant, size = 32.dp)
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Habitat · ${state.activeCurboxProfile.label} Profile", style = HabitatTextTokens.RowTitle, color = MaterialTheme.colorScheme.onSurface)
                        Text(if (active != null) "Chronometer ${active.remainingSeconds / 60}:${"%02d".format(active.remainingSeconds % 60)} · Active" else "Ready for focus sprint", style = HabitatTextTokens.RowSubtitle, color = semantics.mutedCaption)
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    HabitatPillButton(
                        onClick = { viewModel.setShowParkThoughtSheet(true) },
                        containerColor = semantics.cardHighest,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        minHeight = 36.dp,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        Icon(Icons.Rounded.EditNote, contentDescription = null, modifier = Modifier.size(14.dp))
                        Text("Park Thought", style = MaterialTheme.typography.labelSmall)
                    }
                    HabitatPillButton(
                        onClick = { if (active != null) viewModel.togglePauseFocus() else viewModel.startFocus() },
                        containerColor = semantics.cardHighest,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        minHeight = 36.dp,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        Text(if (active != null && !active.paused) "Pause" else "Start", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }
}

@Composable
private fun MaskPreviewTile(
    label: String,
    shape: androidx.compose.ui.graphics.Shape,
    content: @Composable () -> Unit,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(modifier = Modifier.clip(shape)) { content() }
        Text(label, style = MaterialTheme.typography.labelSmall, color = HabitatTheme.colors.mutedCaption)
    }
}
