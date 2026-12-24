package com.habitat.companion.feature.rpg

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.runtime.DisposableEffect
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloseFullscreen
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.runtime.mutableLongStateOf
import com.habitat.companion.core.theme.HabitatHaptics
import com.habitat.companion.core.theme.HabitatMono
import com.habitat.companion.core.theme.HabitatTheme
import com.habitat.companion.core.theme.LocalChildGestureLock
import com.habitat.companion.ui.components.BurstKind
import com.habitat.companion.ui.components.ConnectedGroupAction
import com.habitat.companion.ui.components.HabitatConnectedButtonGroup
import com.habitat.companion.ui.components.HabitatProgressBar
import com.habitat.companion.ui.components.HabitatTokens
import com.habitat.companion.ui.components.StatusBadge
import com.habitat.companion.ui.state.BossCatalog
import com.habitat.companion.ui.state.BossCatalogEntry
import com.habitat.companion.ui.state.BossPhase
import com.habitat.companion.ui.state.HabitatUiState
import com.habitat.companion.ui.state.ThemeTone

private val ShowcasePaperBg = Color(0xFFF4F0E8)
private val ShowcaseObsidianBg = Color(0xFF050608)

/**
 * Polarity-aware accent color for a boss entry (copperplate mineral ink on `PAPER` light;
 * luminous archival accent on `Abyssal Mode` dark).
 */
fun bossEntryAccent(entry: BossCatalogEntry, isDark: Boolean): Color =
    if (isDark) Color(entry.accentColorHex) else Color(entry.family.lightInkHex)

/**
 * Mode 1 (`WINDOW`) inline archival plate card showing the `THUMB` engraving, Act/Finale frame,
 * `WEEK X/52` Roman numeral plate, name/epithet, live HP bar, tappable Aspect weakness chip,
 * primary action, and an explicit **`Expand`** button (art tap also expands).
 */
@Composable
fun BossWindowCard(
    entry: BossCatalogEntry,
    state: HabitatUiState,
    isCurrentWeek: Boolean,
    isDefeated: Boolean,
    lockedSilhouette: Boolean,
    onExpandHalf: () -> Unit,
    onExpandFull: () -> Unit,
    onOpenAspectBranch: (String) -> Unit,
    onPrimaryAction: (() -> Unit)?,
    primaryActionLabel: String?,
    modifier: Modifier = Modifier,
    onStepBoss: ((Int) -> Unit)? = null,
) {
    val semantics = HabitatTheme.colors
    val feel = HabitatTheme.feel
    val isDark = feel.isDark
    val haptics = LocalHapticFeedback.current
    val accent = bossEntryAccent(entry, isDark)
    val plateBg = if (isDark) ShowcaseObsidianBg else ShowcasePaperBg
    var rigActionKey by remember { mutableLongStateOf(0L) }
    val phase = when {
        isDefeated -> BossPhase.SLAIN
        isCurrentWeek -> state.currentBossPhase
        else -> BossPhase.DORMANT
    }
    val hpFrac = if (isCurrentWeek) state.weeklyBoss.hpFraction else if (isDefeated) 0f else 1f
    val hpLabel = if (isCurrentWeek) {
        "${state.weeklyBoss.currentHp} / ${state.weeklyBoss.maxHp} HP"
    } else if (isDefeated) {
        "Defeated · Archival Plate"
    } else if (lockedSilhouette) {
        "Upcoming · Week ${entry.weekNumber}"
    } else {
        "${entry.bossId.baseHp} Base HP"
    }
    val finaleBadge = when {
        entry.isYearFinale -> "YEAR FINALE"
        entry.isQuarterFinale -> "Q${entry.family.quarter} FINALE"
        isCurrentWeek -> "THIS WEEK"
        isDefeated -> "DEFEATED"
        else -> null
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = semantics.cardElevated,
        border = BorderStroke(
            width = if (entry.isYearFinale || entry.isQuarterFinale) 1.25.dp else 0.75.dp,
            color = if (entry.isYearFinale || entry.isQuarterFinale) accent.copy(alpha = 0.6f) else semantics.subtleBorder,
        ),
        modifier = modifier.fillMaxWidth().testTag("boss_window_card"),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Archival articulated 1:1 engraving frame (fixes Bug C vertical squash!)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 380.dp)
                    .align(Alignment.CenterHorizontally)
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(plateBg)
                    .then(
                        if (state.bossStageVerticalSwipeEnabled) {
                            Modifier.pointerInput(entry.id) {
                                var dragAcc = 0f
                                detectVerticalDragGestures(
                                    onDragStart = { dragAcc = 0f },
                                    onVerticalDrag = { _, dy ->
                                        dragAcc += dy
                                        if (dragAcc < -96f) {
                                            dragAcc = 0f
                                            HabitatHaptics.tick(haptics, strong = false, reduceMotion = state.effectiveReduceMotion)
                                            onExpandHalf()
                                        }
                                    },
                                )
                            }
                        } else {
                            Modifier
                        },
                    )
                    .testTag("boss_window_art"),
                contentAlignment = Alignment.Center,
            ) {
                BossRigRenderer(
                    slot = entry.slot,
                    isDark = isDark,
                    accentColor = accent,
                    backgroundColor = plateBg,
                    reduceMotion = state.effectiveReduceMotion,
                    artAnimationsEnabled = state.artAnimationsEnabled && state.breathingEnabled,
                    idleAmplitude = state.bossIdleAmplitude,
                    hitReactionIntensity = state.bossHitReactionIntensity,
                    lockedSilhouette = lockedSilhouette,
                    actionTriggerKey = rigActionKey,
                    actionBurstKind = BurstKind.BOSS_IMPACT,
                    onTapRig = {
                        HabitatHaptics.tick(haptics, strong = false, reduceMotion = state.effectiveReduceMotion)
                        onExpandHalf()
                    },
                    modifier = Modifier.fillMaxSize(),
                )

                // Top-left Roman week plate
                Surface(
                    shape = RoundedCornerShape(HabitatTokens.pillCorner),
                    color = plateBg.copy(alpha = 0.84f),
                    border = BorderStroke(0.75.dp, accent.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(10.dp),
                ) {
                    Text(
                        text = "WEEK ${entry.weekNumber}/52 · ${BossCatalog.toRomanNumeral(entry.weekNumber)}",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = HabitatMono,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.6.sp,
                        ),
                        color = if (isDark) Color(0xFFECE6D8) else Color(0xFF1A1B1E),
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                    )
                }

                // Top-right Full Screen shortcut
                IconButton(
                    onClick = onExpandFull,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(4.dp)
                        .testTag("boss_window_fullscreen_button"),
                ) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(plateBg.copy(alpha = 0.78f))
                            .border(0.75.dp, accent.copy(alpha = 0.4f), RoundedCornerShape(8.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.OpenInFull,
                            contentDescription = "Expand engraving full screen",
                            tint = accent,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }

                if (lockedSilhouette) {
                    Surface(
                        shape = RoundedCornerShape(HabitatTokens.pillCorner),
                        color = plateBg.copy(alpha = 0.88f),
                        border = BorderStroke(0.75.dp, semantics.subtleBorder),
                        modifier = Modifier.align(Alignment.Center),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(14.dp), tint = semantics.mutedCaption)
                            Text(
                                text = "Unseals Week ${entry.weekNumber}",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = if (isDark) Color(0xFFECE6D8) else Color(0xFF1A1B1E),
                            )
                        }
                    }
                }
            }

            // Title, epithet, Act & Finale tag
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "${entry.family.actCode.uppercase()} · ${entry.family.label.uppercase()}",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = HabitatMono,
                            letterSpacing = 0.8.sp,
                        ),
                        color = accent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = entry.standardTitle,
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = entry.standardSubtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = semantics.mutedCaption,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (finaleBadge != null) {
                    val badgeColor = if (isDefeated) semantics.positive else accent
                    StatusBadge(
                        label = finaleBadge,
                        containerColor = badgeColor.copy(alpha = 0.16f),
                        contentColor = badgeColor,
                    )
                }
            }

            // Live HP meter
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = hpLabel,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = HabitatMono,
                            fontFeatureSettings = "tnum",
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "${entry.rewardGold}g · +${entry.rewardBumTimeMinutes}m",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = HabitatMono,
                            fontFeatureSettings = "tnum",
                        ),
                        color = semantics.mutedCaption,
                    )
                }
                HabitatProgressBar(
                    progress = hpFrac,
                    color = if (phase == BossPhase.ENRAGED) semantics.danger else if (isDefeated) semantics.positive else accent,
                    trackColor = accent.copy(alpha = 0.16f),
                )
            }

            // Metrolist connected morphing Prev | Poke/Strike | Next group
            if (onStepBoss != null) {
                HabitatConnectedButtonGroup(
                    accentColor = accent,
                    actions = listOf(
                        ConnectedGroupAction(
                            label = "Prev",
                            icon = Icons.Rounded.ChevronLeft,
                            testTag = "boss_window_prev",
                            onClick = { onStepBoss(-1) },
                        ),
                        ConnectedGroupAction(
                            label = if (isDefeated) "Inspect" else "Poke",
                            icon = Icons.Rounded.Bolt,
                            isPrimary = true,
                            testTag = "boss_window_poke",
                            burstKind = BurstKind.BOSS_IMPACT,
                            onClick = { rigActionKey++ },
                        ),
                        ConnectedGroupAction(
                            label = "Next",
                            icon = Icons.Rounded.ChevronRight,
                            testTag = "boss_window_next",
                            onClick = { onStepBoss(+1) },
                        ),
                    ),
                )
            }

            // Weakness chip (jumps directly to Phase 5A Aspect Tree branch!) + Expand/Action row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BossWeaknessChip(
                    branchId = entry.aspectWeakness,
                    tone = state.themeTone,
                    accent = accent,
                    onClick = { onOpenAspectBranch(entry.aspectWeakness) },
                )
                Spacer(Modifier.weight(1f))
                OutlinedButton(
                    onClick = onExpandHalf,
                    modifier = Modifier.height(48.dp).testTag("boss_expand_button"),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Icon(Icons.Rounded.OpenInFull, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Expand", maxLines = 1)
                }
                if (onPrimaryAction != null && primaryActionLabel != null) {
                    Button(
                        onClick = onPrimaryAction,
                        modifier = Modifier.height(48.dp).testTag("boss_primary_action"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = accent),
                    ) {
                        Text(primaryActionLabel, maxLines = 1)
                    }
                }
            }
        }
    }
}

/**
 * Tappable weakness chip bound strictly to a Phase 5A [SkillTreeCatalog.BRANCH_ORDER] ID
 * (`"DEPTH"`, `"VEIL"`, `"REAPER"`, `"CRAFT"`). Tapping opens that exact Aspect Tree branch.
 */
@Composable
fun BossWeaknessChip(
    branchId: String,
    tone: ThemeTone,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val label = branchLabel(branchId, tone)
    Surface(
        shape = RoundedCornerShape(HabitatTokens.pillCorner),
        color = accent.copy(alpha = 0.14f),
        border = BorderStroke(0.75.dp, accent.copy(alpha = 0.45f)),
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(HabitatTokens.pillCorner))
            .clickable(onClick = onClick)
            .testTag("boss_weakness_chip_${branchId.lowercase()}"),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = accent, modifier = Modifier.size(14.dp))
            Text(
                text = "Weak: $label",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
        }
    }
}

/**
 * Mode 2 (`HALF_SCREEN`) expandable plate inspector:
 * - On `COMPACT` phones (Galaxy S21 FE): `ModalBottomSheet` covering ~55–68% height with `BackHandler`.
 * - On `EXPANDED` tablets (`>= 600.dp`, Honor Pad 10): side-by-side split pane (~55% engraved plate, ~45% metadata).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BossHalfScreenShowcase(
    entry: BossCatalogEntry,
    state: HabitatUiState,
    isCurrentWeek: Boolean,
    isDefeated: Boolean,
    lockedSilhouette: Boolean,
    onCollapse: () -> Unit,
    onOpenFullScreen: () -> Unit,
    onOpenAspectBranch: (String) -> Unit,
) {
    BackHandler(onBack = onCollapse)
    val semantics = HabitatTheme.colors
    val feel = HabitatTheme.feel
    val isDark = feel.isDark
    val accent = bossEntryAccent(entry, isDark)
    val plateBg = if (isDark) ShowcaseObsidianBg else ShowcasePaperBg
    val phase = when {
        isDefeated -> BossPhase.SLAIN
        isCurrentWeek -> state.currentBossPhase
        else -> BossPhase.DORMANT
    }
    val hpFrac = if (isCurrentWeek) state.weeklyBoss.hpFraction else if (isDefeated) 0f else 1f

    BoxWithConstraints {
        val isExpanded = maxWidth >= 600.dp
        if (isExpanded) {
            Dialog(
                onDismissRequest = onCollapse,
                properties = DialogProperties(usePlatformDefaultWidth = false),
            ) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = semantics.sheetContainer,
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth(0.90f)
                        .fillMaxHeight(0.76f)
                        .widthIn(max = 1040.dp)
                        .testTag("boss_half_screen_split"),
                ) {
                    Row(modifier = Modifier.fillMaxSize()) {
                        Box(
                            modifier = Modifier
                                .weight(0.55f)
                                .fillMaxHeight()
                                .background(plateBg)
                                .padding(16.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            BossRigRenderer(
                                slot = entry.slot,
                                isDark = isDark,
                                accentColor = accent,
                                backgroundColor = plateBg,
                                reduceMotion = state.effectiveReduceMotion,
                                artAnimationsEnabled = state.artAnimationsEnabled && state.breathingEnabled,
                                idleAmplitude = state.bossIdleAmplitude,
                                hitReactionIntensity = state.bossHitReactionIntensity,
                                lockedSilhouette = lockedSilhouette,
                                onTapRig = onOpenFullScreen,
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .aspectRatio(1f, matchHeightConstraintsFirst = true),
                            )
                        }
                        Box(
                            modifier = Modifier
                                .weight(0.45f)
                                .fillMaxHeight()
                                .padding(20.dp),
                        ) {
                            BossShowcaseMetadataPane(
                                entry = entry,
                                state = state,
                                isCurrentWeek = isCurrentWeek,
                                isDefeated = isDefeated,
                                lockedSilhouette = lockedSilhouette,
                                accent = accent,
                                onOpenFullScreen = onOpenFullScreen,
                                onCollapse = onCollapse,
                                onOpenAspectBranch = onOpenAspectBranch,
                            )
                        }
                    }
                }
            }
        } else {
            val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            ModalBottomSheet(
                onDismissRequest = onCollapse,
                sheetState = sheetState,
                containerColor = semantics.sheetContainer,
                modifier = Modifier.testTag("boss_half_screen_sheet"),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp)
                        .padding(bottom = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(16.dp))
                            .background(plateBg),
                        contentAlignment = Alignment.Center,
                    ) {
                        BossRigRenderer(
                            slot = entry.slot,
                            isDark = isDark,
                            accentColor = accent,
                            backgroundColor = plateBg,
                            reduceMotion = state.effectiveReduceMotion,
                            artAnimationsEnabled = state.artAnimationsEnabled && state.breathingEnabled,
                            idleAmplitude = state.bossIdleAmplitude,
                            hitReactionIntensity = state.bossHitReactionIntensity,
                            lockedSilhouette = lockedSilhouette,
                            onTapRig = onOpenFullScreen,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    BossShowcaseMetadataPane(
                        entry = entry,
                        state = state,
                        isCurrentWeek = isCurrentWeek,
                        isDefeated = isDefeated,
                        lockedSilhouette = lockedSilhouette,
                        accent = accent,
                        onOpenFullScreen = onOpenFullScreen,
                        onCollapse = onCollapse,
                        onOpenAspectBranch = onOpenAspectBranch,
                    )
                }
            }
        }
    }
}

@Composable
private fun BossShowcaseMetadataPane(
    entry: BossCatalogEntry,
    state: HabitatUiState,
    isCurrentWeek: Boolean,
    isDefeated: Boolean,
    lockedSilhouette: Boolean,
    accent: Color,
    onOpenFullScreen: () -> Unit,
    onCollapse: () -> Unit,
    onOpenAspectBranch: (String) -> Unit,
) {
    val semantics = HabitatTheme.colors
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "WEEK ${entry.weekNumber}/52 · ${BossCatalog.toRomanNumeral(entry.weekNumber)}",
                style = MaterialTheme.typography.labelMedium.copy(
                    fontFamily = HabitatMono,
                    fontWeight = FontWeight.Bold,
                ),
                color = accent,
            )
            val badgeColor = if (isDefeated) semantics.positive else accent
            StatusBadge(
                label = when {
                    entry.isYearFinale -> "YEAR FINALE"
                    entry.isQuarterFinale -> "Q${entry.family.quarter} FINALE"
                    isDefeated -> "DEFEATED"
                    isCurrentWeek -> "ACTIVE"
                    lockedSilhouette -> "LOCKED"
                    else -> entry.archetype.code
                },
                containerColor = badgeColor.copy(alpha = 0.16f),
                contentColor = badgeColor,
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                text = entry.standardTitle,
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = "${entry.standardSubtitle} · ${entry.family.actCode} (${entry.family.label})",
                style = MaterialTheme.typography.bodySmall,
                color = semantics.mutedCaption,
            )
        }
        HorizontalDivider(color = semantics.subtleBorder)
        Text(
            text = entry.loreLine,
            style = MaterialTheme.typography.bodyMedium.copy(fontStyle = FontStyle.Italic),
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.88f),
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            MetadataStat("Rig", entry.archetype.label, Modifier.weight(1f))
            MetadataStat("Reward", "${entry.rewardGold}g · +${entry.rewardBumTimeMinutes}m", Modifier.weight(1f))
        }
        MetadataStat(
            "HP",
            if (isCurrentWeek) "${state.weeklyBoss.currentHp} / ${state.weeklyBoss.maxHp}" else "${entry.bossId.baseHp} base",
            Modifier.fillMaxWidth(),
        )
        BossWeaknessChip(
            branchId = entry.aspectWeakness,
            tone = state.themeTone,
            accent = accent,
            onClick = {
                onCollapse()
                onOpenAspectBranch(entry.aspectWeakness)
            },
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedButton(
                onClick = onCollapse,
                modifier = Modifier.weight(1f).height(48.dp).testTag("boss_half_collapse_button"),
                shape = RoundedCornerShape(12.dp),
            ) {
                Icon(Icons.Rounded.CloseFullscreen, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Collapse", maxLines = 1)
            }
            Button(
                onClick = onOpenFullScreen,
                modifier = Modifier.weight(1f).height(48.dp).testTag("boss_half_fullscreen_button"),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = accent),
            ) {
                Icon(Icons.Rounded.OpenInFull, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Full Screen", maxLines = 1)
            }
        }
    }
}

@Composable
private fun MetadataStat(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    val semantics = HabitatTheme.colors
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = semantics.cardSolid,
        border = BorderStroke(0.75.dp, semantics.subtleBorder),
        modifier = modifier,
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = label.uppercase(),
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = HabitatMono),
                color = semantics.mutedCaption,
            )
            Text(
                text = value,
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * Mode 3 (`FULL_SCREEN`) edge-to-edge museum engraving gallery overlay:
 * - Renders `FULL_SCREEN` LOD (`24,000` weighted stipple dots) on clean matte obsidian or warm paper.
 * - Pinch-to-zoom (`1.0x–3.0x`), pan, and double-tap reset via GPU `graphicsLayer`.
 * - Toggleable minimal HUD (tap background or eye button).
 * - `Prev / Next` stepper across all 52 curated bosses with neighbor `THUMB` prefetching.
 * - Compact `Info` drawer pill + `Half` + `Close` buttons.
 */
@Composable
fun BossFullScreenShowcase(
    entryIndex: Int,
    currentWeekIndex: Int,
    state: HabitatUiState,
    onStepIndex: (Int) -> Unit,
    onSwitchToHalf: () -> Unit,
    onClose: () -> Unit,
    onOpenAspectBranch: (String) -> Unit,
) {
    BackHandler(onBack = onClose)
    val entry = BossCatalog.byIndex(entryIndex)
    val isDark = HabitatTheme.feel.isDark
    val plateBg = if (isDark) ShowcaseObsidianBg else ShowcasePaperBg
    val fgColor = if (isDark) Color(0xFFECE6D8) else Color(0xFF1A1B1E)
    val accent = bossEntryAccent(entry, isDark)
    val isDefeated = entry.id in state.defeatedBossIds
    val isCurrentWeek = entry.index == currentWeekIndex
    val lockedSilhouette = BossShowcaseState.isUpcomingLocked(entry, currentWeekIndex, state.defeatedBossIds)

    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val haptics = LocalHapticFeedback.current

    var zoom by rememberSaveable(entry.id) { mutableFloatStateOf(1f) }
    var panX by rememberSaveable(entry.id) { mutableFloatStateOf(0f) }
    var panY by rememberSaveable(entry.id) { mutableFloatStateOf(0f) }
    var hudVisible by rememberSaveable { mutableStateOf(true) }
    var infoOpen by rememberSaveable(entry.id) { mutableStateOf(false) }

    // Prefetch adjacent neighbor thumbnails off-thread for crisp Prev/Next gallery stepping
    LaunchedEffect(entry.index, isDark) {
        val (prevIdx, nextIdx) = BossShowcaseState.neighborIndices(entry.index)
        listOf(prevIdx, nextIdx).forEach { idx ->
            val neighbor = BossCatalog.byIndex(idx)
            val locked = BossShowcaseState.isUpcomingLocked(neighbor, currentWeekIndex, state.defeatedBossIds)
            prefetchEngravingThumbnail(
                assetKey = neighbor.slot.assetKey,
                widthPx = 384,
                heightPx = 384,
                isDark = isDark,
                accentHex = if (isDark) neighbor.accentColorHex else neighbor.family.lightInkHex,
                density = density,
                layoutDirection = layoutDirection,
                lockedSilhouette = locked,
            )
        }
    }

    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(plateBg)
                .testTag("boss_full_screen_showcase"),
        ) {
            // Lock parent pager while engraving is zoomed (zoom > 1.02f)
            val childLock = LocalChildGestureLock.current
            val isZoomed = zoom > 1.02f
            DisposableEffect(childLock, isZoomed) {
                if (isZoomed) childLock.acquire()
                onDispose { if (isZoomed) childLock.release() }
            }
            // Zoomable / pannable engraving stage
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(entry.id) {
                        detectTapGestures(
                            onTap = { hudVisible = !hudVisible },
                            onDoubleTap = {
                                if (zoom > 1.05f) {
                                    zoom = 1f
                                    panX = 0f
                                    panY = 0f
                                } else {
                                    zoom = 2.0f
                                }
                                HabitatHaptics.tick(haptics, strong = false, reduceMotion = state.effectiveReduceMotion)
                            },
                        )
                    }
                    .pointerInput(entry.id) {
                        detectTransformGestures { _, pan, gestureZoom, _ ->
                            val nextZoom = BossShowcaseState.clampZoom(zoom * gestureZoom)
                            zoom = nextZoom
                            if (nextZoom > 1.01f) {
                                val maxOffset = (nextZoom - 1f) * 420f
                                panX = (panX + pan.x).coerceIn(-maxOffset, maxOffset)
                                panY = (panY + pan.y).coerceIn(-maxOffset, maxOffset)
                            } else {
                                panX = 0f
                                panY = 0f
                            }
                        }
                    }
                    .then(
                        if (state.bossStageVerticalSwipeEnabled && !isZoomed) {
                            Modifier.pointerInput(entry.id) {
                                var dragAcc = 0f
                                detectVerticalDragGestures(
                                    onDragStart = { dragAcc = 0f },
                                    onVerticalDrag = { _, dy ->
                                        dragAcc += dy
                                        if (dragAcc > 140f) {
                                            dragAcc = 0f
                                            onSwitchToHalf()
                                        }
                                    },
                                )
                            }
                        } else {
                            Modifier
                        },
                    )
                    .graphicsLayer {
                        scaleX = zoom
                        scaleY = zoom
                        translationX = panX
                        translationY = panY
                    },
                contentAlignment = Alignment.Center,
            ) {
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(WindowInsets.safeDrawing)
                        .padding(16.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    val stageSide = minOf(maxWidth, maxHeight)
                    BossRigRenderer(
                        slot = entry.slot,
                        isDark = isDark,
                        accentColor = accent,
                        backgroundColor = plateBg,
                        reduceMotion = state.effectiveReduceMotion,
                        artAnimationsEnabled = state.artAnimationsEnabled && state.breathingEnabled,
                        idleAmplitude = state.bossIdleAmplitude,
                        hitReactionIntensity = state.bossHitReactionIntensity,
                        lockedSilhouette = lockedSilhouette,
                        modifier = Modifier.size(stageSide).aspectRatio(1f),
                    )
                }
            }

            // Minimal toggleable HUD
            AnimatedVisibility(
                visible = hudVisible,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
            ) {
                Box(modifier = Modifier.fillMaxSize().padding(12.dp)) {
                    // Top bar
                    Row(
                        modifier = Modifier.fillMaxWidth().align(Alignment.TopCenter),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Surface(
                            shape = RoundedCornerShape(HabitatTokens.pillCorner),
                            color = plateBg.copy(alpha = 0.84f),
                            border = BorderStroke(0.75.dp, accent.copy(alpha = 0.45f)),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = "WEEK ${entry.weekNumber}/52 · ${BossCatalog.toRomanNumeral(entry.weekNumber)}",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = HabitatMono,
                                        fontWeight = FontWeight.Bold,
                                    ),
                                    color = accent,
                                )
                                Text(
                                    text = entry.standardTitle,
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = fgColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            IconButton(
                                onClick = { hudVisible = false },
                                modifier = Modifier.testTag("boss_full_hud_toggle"),
                            ) {
                                Icon(Icons.Rounded.VisibilityOff, contentDescription = "Hide HUD", tint = fgColor)
                            }
                            IconButton(
                                onClick = onSwitchToHalf,
                                modifier = Modifier.testTag("boss_full_half_button"),
                            ) {
                                Icon(Icons.Rounded.CloseFullscreen, contentDescription = "Switch to half screen", tint = fgColor)
                            }
                            IconButton(
                                onClick = onClose,
                                modifier = Modifier.testTag("boss_full_close_button"),
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = "Close full screen", tint = fgColor)
                            }
                        }
                    }

                    // Bottom bar: Prev / Info / Next + subtle HP strip
                    Column(
                        modifier = Modifier.fillMaxWidth().align(Alignment.BottomCenter),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (infoOpen) {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = plateBg.copy(alpha = 0.94f),
                                border = BorderStroke(0.75.dp, accent.copy(alpha = 0.5f)),
                                modifier = Modifier.fillMaxWidth().widthIn(max = 520.dp).align(Alignment.CenterHorizontally),
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text(
                                        text = "${entry.family.actCode} · ${entry.family.label} — ${entry.archetype.label}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = HabitatMono),
                                        color = accent,
                                    )
                                    Text(
                                        text = entry.loreLine,
                                        style = MaterialTheme.typography.bodySmall.copy(fontStyle = FontStyle.Italic),
                                        color = fgColor,
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        BossWeaknessChip(
                                            branchId = entry.aspectWeakness,
                                            tone = state.themeTone,
                                            accent = accent,
                                            onClick = {
                                                onClose()
                                                onOpenAspectBranch(entry.aspectWeakness)
                                            },
                                        )
                                        Text(
                                            text = "${entry.rewardGold}g · +${entry.rewardBumTimeMinutes}m",
                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = HabitatMono),
                                            color = fgColor.copy(alpha = 0.8f),
                                        )
                                    }
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            OutlinedButton(
                                onClick = {
                                    zoom = 1f; panX = 0f; panY = 0f
                                    onStepIndex(-1)
                                },
                                modifier = Modifier.height(48.dp).testTag("boss_full_prev"),
                                shape = RoundedCornerShape(HabitatTokens.pillCorner),
                            ) {
                                Icon(Icons.Rounded.ChevronLeft, contentDescription = null, tint = fgColor)
                                Text("Prev", color = fgColor)
                            }
                            Surface(
                                shape = RoundedCornerShape(HabitatTokens.pillCorner),
                                color = plateBg.copy(alpha = 0.86f),
                                border = BorderStroke(0.75.dp, accent.copy(alpha = 0.45f)),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(HabitatTokens.pillCorner))
                                    .clickable { infoOpen = !infoOpen }
                                    .testTag("boss_full_info_pill"),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(
                                        if (infoOpen) Icons.Rounded.Close else Icons.Rounded.Info,
                                        contentDescription = null,
                                        tint = accent,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Text(
                                        text = if (zoom > 1.05f) "Info · ${String.format("%.1fx", zoom)}" else "Info",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = fgColor,
                                    )
                                }
                            }
                            OutlinedButton(
                                onClick = {
                                    zoom = 1f; panX = 0f; panY = 0f
                                    onStepIndex(+1)
                                },
                                modifier = Modifier.height(48.dp).testTag("boss_full_next"),
                                shape = RoundedCornerShape(HabitatTokens.pillCorner),
                            ) {
                                Text("Next", color = fgColor)
                                Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = fgColor)
                            }
                        }
                    }
                }
            }

            // Tiny tap-to-restore indicator when HUD is hidden
            if (!hudVisible) {
                IconButton(
                    onClick = { hudVisible = true },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .windowInsetsPadding(WindowInsets.safeDrawing)
                        .padding(8.dp)
                        .testTag("boss_full_hud_show"),
                ) {
                    Icon(Icons.Rounded.Visibility, contentDescription = "Show HUD", tint = fgColor.copy(alpha = 0.55f))
                }
            }
        }
    }
}
