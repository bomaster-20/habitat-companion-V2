package com.habitat.companion.feature.rpg

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Stars
import androidx.compose.material.icons.rounded.Waves
import androidx.compose.material.icons.rounded.Workspaces
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.habitat.companion.core.theme.HabitatHaptics
import com.habitat.companion.core.theme.HabitatMono
import com.habitat.companion.core.theme.HabitatTheme
import com.habitat.companion.ui.components.EngravedHairlineDivider
import com.habitat.companion.ui.components.HabitatPillButton
import com.habitat.companion.ui.components.HabitatSurfaceCard
import com.habitat.companion.ui.components.HabitatTokens
import com.habitat.companion.ui.components.LocalFrameConfig
import com.habitat.companion.ui.components.sheetShape
import com.habitat.companion.ui.state.SkillTreeCatalog
import com.habitat.companion.ui.state.SkillTreeNode
import com.habitat.companion.ui.state.ThemeTone

/** Visual unlock availability state for an Aspect Tree node. */
internal enum class NodeVisualState {
    UNLOCKED,
    AVAILABLE,
    NEEDS_POINTS,
    LOCKED,
}

/** Polarity-aware high-contrast branch accents for both PAPER light and Abyssal dark themes. */
@Composable
internal fun branchAccentColor(branch: String): Color {
    val semantics = HabitatTheme.colors
    val isDark = semantics.canvas.luminance() < 0.5f
    return when (branch) {
        "CORE" -> MaterialTheme.colorScheme.primary
        "DEPTH" -> if (isDark) Color(0xFF6BC2F5) else Color(0xFF0E6495)
        "VEIL" -> semantics.positive
        "REAPER" -> semantics.danger
        "CRAFT" -> semantics.warning
        else -> MaterialTheme.colorScheme.primary
    }
}

internal fun branchLabel(branch: String, tone: ThemeTone): String = when (branch) {
    "CORE" -> if (tone == ThemeTone.ABYSSAL_ARCHIVE) "Vessel" else "Core"
    "DEPTH" -> if (tone == ThemeTone.ABYSSAL_ARCHIVE) "Trench" else "Depth"
    "VEIL" -> if (tone == ThemeTone.ABYSSAL_ARCHIVE) "Shroud" else "Veil"
    "REAPER" -> if (tone == ThemeTone.ABYSSAL_ARCHIVE) "Harpoon" else "Reaper"
    "CRAFT" -> if (tone == ThemeTone.ABYSSAL_ARCHIVE) "Crucible" else "Craft"
    else -> branch
}

internal fun branchIcon(branch: String): ImageVector = when (branch) {
    "CORE" -> Icons.Rounded.CenterFocusStrong
    "DEPTH" -> Icons.Rounded.Waves
    "VEIL" -> Icons.Rounded.Shield
    "REAPER" -> Icons.Rounded.Stars
    "CRAFT" -> Icons.Rounded.Workspaces
    else -> Icons.Rounded.AutoAwesome
}

internal fun tierLabelForRing(ring: Int): String = when (ring) {
    0 -> "STARTER"
    1 -> "CORE · I"
    2 -> "CORE · II"
    3 -> "KEYSTONE"
    4 -> "APEX BRIDGE"
    else -> "RING $ring"
}

internal fun tierShapeForRing(ring: Int): Shape = when (ring) {
    0 -> CutCornerShape(16.dp) // Octagon-like anchor
    3 -> CutCornerShape(topStart = 12.dp, bottomEnd = 12.dp, topEnd = 4.dp, bottomStart = 4.dp)
    4 -> CutCornerShape(10.dp) // Double-bordered relic bridge
    else -> RoundedCornerShape(14.dp)
}

internal fun resolveNodeVisualState(
    node: SkillTreeNode,
    unlockedIds: Set<String>,
    availablePoints: Int,
): NodeVisualState {
    if (node.unlocked) return NodeVisualState.UNLOCKED
    val prereqsMet = node.requiresIds.all { it in unlockedIds }
    return when {
        prereqsMet && availablePoints >= node.costPoints -> NodeVisualState.AVAILABLE
        prereqsMet -> NodeVisualState.NEEDS_POINTS
        else -> NodeVisualState.LOCKED
    }
}

internal fun nodeDisplayName(node: SkillTreeNode, tone: ThemeTone): String =
    if (tone == ThemeTone.ABYSSAL_ARCHIVE) node.abyssalName else node.standardName

internal fun nodeDisplayFlavor(node: SkillTreeNode, tone: ThemeTone): String =
    if (tone == ThemeTone.ABYSSAL_ARCHIVE) node.flavorAbyssal else node.flavorStandard

/**
 * Grouped collapsible accordion list view of all Aspect Tree nodes with per-branch progress bars.
 */
@Composable
internal fun AspectListMode(
    nodes: List<SkillTreeNode>,
    nodesById: Map<String, SkillTreeNode>,
    unlockedIds: Set<String>,
    availablePoints: Int,
    tone: ThemeTone,
    selectedNodeId: String,
    horizontalPadding: Dp,
    bottomClearance: Dp,
    onSelectNode: (SkillTreeNode) -> Unit,
) {
    val semantics = HabitatTheme.colors
    val grouped = remember(nodes) {
        SkillTreeCatalog.BRANCH_ORDER.mapNotNull { branch ->
            val list = nodes.filter { it.branch == branch }
            if (list.isEmpty()) null else branch to list.sortedBy { it.ring }
        }
    }

    val stringSetSaver = remember {
        listSaver<Set<String>, String>(
            save = { it.toList() },
            restore = { it.toSet() },
        )
    }
    var collapsedBranches by rememberSaveable(stateSaver = stringSetSaver) {
        mutableStateOf(emptySet())
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("aspect_list_view"),
        contentPadding = PaddingValues(
            start = horizontalPadding,
            end = horizontalPadding,
            top = 6.dp,
            bottom = bottomClearance,
        ),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        grouped.forEach { (branch, branchNodes) ->
            val isExpanded = branch !in collapsedBranches
            item(key = "hdr_$branch", contentType = "branch_header") {
                val accent = branchAccentColor(branch)
                val branchUnlocked = branchNodes.count { it.unlocked }
                val progress = if (branchNodes.isEmpty()) 0f else branchUnlocked.toFloat() / branchNodes.size
                val branchReadyCount = branchNodes.count {
                    resolveNodeVisualState(it, unlockedIds, availablePoints) == NodeVisualState.AVAILABLE
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(HabitatTokens.controlCorner))
                        .background(semantics.cardSolid.copy(alpha = 0.72f))
                        .border(0.75.dp, semantics.subtleBorder, RoundedCornerShape(HabitatTokens.controlCorner))
                        .clickable {
                            collapsedBranches = if (isExpanded) {
                                collapsedBranches + branch
                            } else {
                                collapsedBranches - branch
                            }
                        }
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                        .testTag("aspect_list_header_${branch.lowercase()}"),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = branchIcon(branch),
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = branchLabel(branch, tone).uppercase(),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = HabitatMono,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.1.sp,
                            ),
                            color = accent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        if (branchReadyCount > 0) {
                            Text(
                                text = "$branchReadyCount READY",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = HabitatMono,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                ),
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                            )
                        }
                        Text(
                            text = "$branchUnlocked/${branchNodes.size}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = HabitatMono,
                                fontFeatureSettings = "tnum",
                            ),
                            color = semantics.mutedCaption,
                            maxLines = 1,
                        )
                        Icon(
                            imageVector = if (isExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = if (isExpanded) "Collapse ${branchLabel(branch, tone)}" else "Expand ${branchLabel(branch, tone)}",
                            tint = semantics.mutedCaption,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    LinearProgressIndicator(
                        progress = { progress },
                        color = accent,
                        trackColor = semantics.subtleBorder.copy(alpha = 0.55f),
                        strokeCap = StrokeCap.Round,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp),
                    )
                }
            }

            if (isExpanded) {
                items(
                    items = branchNodes,
                    key = { it.id },
                    contentType = { "skill_node" },
                ) { node ->
                    val visualState = resolveNodeVisualState(node, unlockedIds, availablePoints)
                    val accent = branchAccentColor(node.branch)
                    val selected = node.id == selectedNodeId
                    val badgeShape = tierShapeForRing(node.ring)

                    HabitatSurfaceCard(
                        elevated = selected || visualState == NodeVisualState.AVAILABLE,
                        borderTint = when {
                            selected -> MaterialTheme.colorScheme.primary
                            visualState == NodeVisualState.UNLOCKED -> accent.copy(alpha = 0.65f)
                            visualState == NodeVisualState.AVAILABLE -> MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                            else -> null
                        },
                        contentPadding = PaddingValues(14.dp),
                        onClick = { onSelectNode(node) },
                        modifier = Modifier.testTag("aspect_list_node_${node.id}"),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(badgeShape)
                                    .background(
                                        when (visualState) {
                                            NodeVisualState.UNLOCKED -> accent.copy(alpha = 0.2f)
                                            NodeVisualState.AVAILABLE -> MaterialTheme.colorScheme.primaryContainer
                                            else -> semantics.cardHighest
                                        },
                                    )
                                    .border(
                                        width = if (node.ring == 0 || node.ring == 4) 1.25.dp else 0.75.dp,
                                        color = when (visualState) {
                                            NodeVisualState.UNLOCKED -> accent.copy(alpha = 0.7f)
                                            NodeVisualState.AVAILABLE -> MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
                                            else -> semantics.subtleBorder
                                        },
                                        shape = badgeShape,
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = when (visualState) {
                                        NodeVisualState.UNLOCKED -> Icons.Rounded.CheckCircle
                                        NodeVisualState.LOCKED -> Icons.Rounded.Lock
                                        else -> branchIcon(node.branch)
                                    },
                                    contentDescription = null,
                                    tint = when (visualState) {
                                        NodeVisualState.UNLOCKED -> accent
                                        NodeVisualState.AVAILABLE -> MaterialTheme.colorScheme.onPrimaryContainer
                                        else -> semantics.mutedCaption
                                    },
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        text = nodeDisplayName(node, tone),
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false),
                                    )
                                    if (node.ring == 3 || node.ring == 4) {
                                        Text(
                                            text = if (node.ring == 4) "APEX" else "KEY",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontFamily = HabitatMono,
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.Bold,
                                            ),
                                            color = accent,
                                            maxLines = 1,
                                        )
                                    }
                                }
                                Text(
                                    text = node.effectLabel,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = semantics.mutedCaption,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (node.requiresIds.isNotEmpty() && !node.unlocked) {
                                    val reqNames = node.requiresIds.mapNotNull { id ->
                                        nodesById[id]?.let { nodeDisplayName(it, tone) }
                                    }.joinToString(" + ")
                                    Text(
                                        text = "Requires: $reqNames",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = semantics.mutedCaption.copy(alpha = 0.85f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            val statusLabel = when (visualState) {
                                NodeVisualState.UNLOCKED -> "Owned"
                                NodeVisualState.AVAILABLE -> "${node.costPoints} Pt"
                                NodeVisualState.NEEDS_POINTS -> "${node.costPoints} Pt"
                                NodeVisualState.LOCKED -> "Locked"
                            }
                            val statusColor = when (visualState) {
                                NodeVisualState.UNLOCKED -> accent
                                NodeVisualState.AVAILABLE -> MaterialTheme.colorScheme.primary
                                NodeVisualState.NEEDS_POINTS -> semantics.warning
                                NodeVisualState.LOCKED -> semantics.mutedCaption
                            }
                            Text(
                                text = statusLabel,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = HabitatMono,
                                    fontWeight = FontWeight.Bold,
                                    fontFeatureSettings = "tnum",
                                ),
                                color = statusColor,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Anchored bottom sheet inspector used on COMPACT (< 600dp) viewports.
 * Dismissible via system Back button or Close icon.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AspectNodeInspectorSheet(
    node: SkillTreeNode,
    allNodes: List<SkillTreeNode>,
    nodesById: Map<String, SkillTreeNode>,
    unlockedIds: Set<String>,
    availablePoints: Int,
    tone: ThemeTone,
    reduceMotion: Boolean,
    onJumpToNode: (String) -> Unit,
    onUnlock: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val semantics = HabitatTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    BackHandler(onBack = onDismiss)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = semantics.sheetContainer,
        shape = LocalFrameConfig.current.sheetShape(),
        dragHandle = { BottomSheetDefaults.DragHandle(color = semantics.mutedCaption.copy(alpha = 0.45f)) },
    ) {
        AspectNodeInspectorContent(
            node = node,
            allNodes = allNodes,
            nodesById = nodesById,
            unlockedIds = unlockedIds,
            availablePoints = availablePoints,
            tone = tone,
            reduceMotion = reduceMotion,
            onJumpToNode = onJumpToNode,
            onUnlock = onUnlock,
            onClose = onDismiss,
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
        )
    }
}

/**
 * Persistent right-hand inspector pane used on EXPANDED (>= 600dp) tablets such as Honor Pad 10.
 */
@Composable
internal fun AspectNodeInspectorPane(
    node: SkillTreeNode,
    allNodes: List<SkillTreeNode>,
    nodesById: Map<String, SkillTreeNode>,
    unlockedIds: Set<String>,
    availablePoints: Int,
    tone: ThemeTone,
    reduceMotion: Boolean,
    bottomClearance: Dp,
    onJumpToNode: (String) -> Unit,
    onUnlock: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val semantics = HabitatTheme.colors
    Surface(
        shape = RoundedCornerShape(topStart = HabitatTokens.cardCorner, bottomStart = HabitatTokens.cardCorner),
        color = semantics.cardElevated,
        border = BorderStroke(0.75.dp, semantics.subtleBorder),
        modifier = modifier.fillMaxHeight(),
    ) {
        AspectNodeInspectorContent(
            node = node,
            allNodes = allNodes,
            nodesById = nodesById,
            unlockedIds = unlockedIds,
            availablePoints = availablePoints,
            tone = tone,
            reduceMotion = reduceMotion,
            onJumpToNode = onJumpToNode,
            onUnlock = onUnlock,
            onClose = null,
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 18.dp, end = 18.dp, top = 14.dp, bottom = bottomClearance),
        )
    }
}

@Composable
private fun AspectNodeInspectorContent(
    node: SkillTreeNode,
    allNodes: List<SkillTreeNode>,
    nodesById: Map<String, SkillTreeNode>,
    unlockedIds: Set<String>,
    availablePoints: Int,
    tone: ThemeTone,
    reduceMotion: Boolean,
    onJumpToNode: (String) -> Unit,
    onUnlock: (String) -> Unit,
    onClose: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val semantics = HabitatTheme.colors
    val haptics: HapticFeedback = LocalHapticFeedback.current
    val visualState = resolveNodeVisualState(node, unlockedIds, availablePoints)
    val accent = branchAccentColor(node.branch)
    val badgeShape = tierShapeForRing(node.ring)
    val synergyRite = remember(node.id) { RiteCatalog.synergyRiteForNode(node.id) }
    val directChildren = remember(node.id, allNodes) {
        allNodes.filter { node.id in it.requiresIds }.sortedBy { it.ring }
    }

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .testTag("aspect_node_inspector"),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(badgeShape)
                    .background(accent.copy(alpha = 0.18f))
                    .border(
                        width = if (node.ring == 0 || node.ring == 4) 1.5.dp else 1.dp,
                        color = accent.copy(alpha = 0.72f),
                        shape = badgeShape,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = branchIcon(node.branch),
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(22.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${branchLabel(node.branch, tone).uppercase()} · ${tierLabelForRing(node.ring)}",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = HabitatMono,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = accent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = nodeDisplayName(node, tone),
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (onClose != null) {
                IconButton(onClick = onClose) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close inspector")
                }
            }
        }

        EngravedHairlineDivider(color = accent)

        Text(
            text = nodeDisplayFlavor(node, tone),
            style = MaterialTheme.typography.bodyMedium,
            color = semantics.mutedCaption,
        )

        // Effect & Rite Synergy card
        HabitatSurfaceCard(
            elevated = false,
            borderTint = accent.copy(alpha = 0.42f),
            contentPadding = PaddingValues(14.dp),
        ) {
            Text(
                text = "EFFECT",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = HabitatMono,
                    fontWeight = FontWeight.Bold,
                ),
                color = accent,
            )
            Text(
                text = node.effectLabel,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (synergyRite != null) {
                Text(
                    text = "Rite Synergy: ${RiteCatalog.displayName(synergyRite, tone)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }

        // Clickable Prerequisites (upstream)
        if (node.requiresIds.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "PREREQUISITES",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = HabitatMono,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = semantics.mutedCaption,
                )
                node.requiresIds.forEach { reqId ->
                    val reqNode = nodesById[reqId] ?: return@forEach
                    val reqDone = reqNode.id in unlockedIds
                    InspectorLinkRow(
                        target = reqNode,
                        tone = tone,
                        leadingIcon = if (reqDone) Icons.Rounded.CheckCircle else Icons.Rounded.Lock,
                        iconTint = if (reqDone) semantics.positive else semantics.warning,
                        highlighted = reqDone,
                        onClick = { onJumpToNode(reqNode.id) },
                    )
                }
            }
        }

        // Clickable Dependents (downstream Unlocks)
        if (directChildren.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "UNLOCKS PATHS",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = HabitatMono,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = semantics.mutedCaption,
                )
                directChildren.forEach { child ->
                    val childAccent = branchAccentColor(child.branch)
                    val childUnlocked = child.id in unlockedIds
                    InspectorLinkRow(
                        target = child,
                        tone = tone,
                        leadingIcon = if (childUnlocked) Icons.Rounded.CheckCircle else branchIcon(child.branch),
                        iconTint = if (childUnlocked) childAccent else semantics.mutedCaption,
                        highlighted = childUnlocked,
                        onClick = { onJumpToNode(child.id) },
                    )
                }
            }
        }

        // Cost vs Balance readout
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Cost: ${node.costPoints} Pt",
                style = MaterialTheme.typography.labelMedium.copy(
                    fontFamily = HabitatMono,
                    fontWeight = FontWeight.Bold,
                    fontFeatureSettings = "tnum",
                ),
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = "Balance: $availablePoints Pt",
                style = MaterialTheme.typography.labelMedium.copy(
                    fontFamily = HabitatMono,
                    fontFeatureSettings = "tnum",
                ),
                color = if (availablePoints >= node.costPoints) semantics.positive else semantics.warning,
            )
        }

        AnimatedVisibility(
            visible = visualState == NodeVisualState.UNLOCKED && node.id != "r_core",
            enter = fadeIn(tween(180)) + expandVertically(tween(180)),
            exit = fadeOut(tween(120)) + shrinkVertically(tween(120)),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(HabitatTokens.controlCorner))
                    .background(accent.copy(alpha = 0.14f))
                    .border(0.75.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(HabitatTokens.controlCorner))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = "Active in your discipline build",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }

        val buttonText = when (visualState) {
            NodeVisualState.UNLOCKED -> "Already Attuned"
            NodeVisualState.AVAILABLE -> "Unlock Aspect (${node.costPoints} Pt)"
            NodeVisualState.NEEDS_POINTS -> "Need ${node.costPoints - availablePoints} More Pt"
            NodeVisualState.LOCKED -> "Unlock Prerequisites First"
        }

        HabitatPillButton(
            onClick = {
                if (visualState == NodeVisualState.AVAILABLE) {
                    HabitatHaptics.tick(haptics, strong = true, reduceMotion = reduceMotion)
                    onUnlock(node.id)
                }
            },
            enabled = visualState == NodeVisualState.AVAILABLE,
            minHeight = HabitatTokens.minTouchTarget,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("aspect_unlock_button"),
        ) {
            Text(buttonText, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun InspectorLinkRow(
    target: SkillTreeNode,
    tone: ThemeTone,
    leadingIcon: ImageVector,
    iconTint: Color,
    highlighted: Boolean,
    onClick: () -> Unit,
) {
    val semantics = HabitatTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(HabitatTokens.controlCorner))
            .background(if (highlighted) semantics.positiveContainer.copy(alpha = 0.36f) else semantics.cardSolid)
            .border(
                0.75.dp,
                if (highlighted) semantics.positive.copy(alpha = 0.55f) else semantics.subtleBorder,
                RoundedCornerShape(HabitatTokens.controlCorner),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = leadingIcon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(16.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = nodeDisplayName(target, tone),
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = target.effectLabel,
                style = MaterialTheme.typography.labelSmall,
                color = semantics.mutedCaption,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            text = "View →",
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1,
        )
    }
}
