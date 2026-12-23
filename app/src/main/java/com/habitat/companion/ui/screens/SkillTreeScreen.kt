package com.habitat.companion.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FitScreen
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Stars
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Waves
import androidx.compose.material.icons.rounded.Workspaces
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.habitat.companion.ui.components.DotMatrixAnchorRegistry
import com.habitat.companion.ui.components.EngravedHairlineDivider
import com.habitat.companion.ui.components.HabitatPillButton
import com.habitat.companion.ui.components.HabitatSurfaceCard
import com.habitat.companion.ui.components.HabitatTokens
import com.habitat.companion.ui.components.LocalFrameConfig
import com.habitat.companion.ui.components.dotMatrixAnchorPx
import com.habitat.companion.ui.components.rememberResponsiveMetrics
import com.habitat.companion.ui.components.scaledEngravedHero
import com.habitat.companion.ui.components.sheetShape
import com.habitat.companion.ui.overlays.walkthroughTarget
import com.habitat.companion.ui.state.HabitatTabId
import com.habitat.companion.ui.state.HabitatUiState
import com.habitat.companion.ui.state.HabitatViewModel
import com.habitat.companion.ui.state.RiteCatalog
import com.habitat.companion.ui.state.SkillTreeNode
import com.habitat.companion.ui.state.ThemeTone
import com.habitat.companion.ui.theme.HabitatMono
import com.habitat.companion.ui.theme.HabitatTheme
import com.habitat.companion.ui.theme.copy
import kotlinx.coroutines.launch
import kotlin.math.min
import kotlin.math.roundToInt

/** Display toggle switching the Skill Tree screen between interactive graph and flat list layouts. */
enum class AspectViewMode(val label: String) {
    TREE("Tree"),
    LIST("List"),
}

private enum class NodeVisualState {
    UNLOCKED,
    AVAILABLE,
    NEEDS_POINTS,
    LOCKED,
}

private val WORLD_WIDTH_DP = 1620.dp
private val WORLD_HEIGHT_DP = 1320.dp
private val WORLD_CENTER_X_DP = 810.dp
private val WORLD_CENTER_Y_DP = 660.dp

private val NODE_CARD_WIDTH_DP = 144.dp
private val NODE_CARD_HEIGHT_DP = 82.dp
private val LOD_DETAIL_THRESHOLD = 0.72f
private val MIN_ZOOM = 0.50f
private val MAX_ZOOM = 1.75f

/**
 * Deterministic, collision-free virtual world coordinates (center of each node in dp).
 * Minimum card-to-card clearance: >= 81dp horizontally, >= 88dp vertically across all 17 nodes.
 */
private fun worldCenterDpForNode(node: SkillTreeNode): Pair<Dp, Dp> {
    return when (node.id) {
        "r_core" -> WORLD_CENTER_X_DP to WORLD_CENTER_Y_DP
        // North: DEPTH
        "d_1" -> WORLD_CENTER_X_DP to 480.dp
        "d_2" -> WORLD_CENTER_X_DP to 310.dp
        "d_3" -> WORLD_CENTER_X_DP to 140.dp
        // South: REAPER
        "b_1" -> WORLD_CENTER_X_DP to 840.dp
        "b_2" -> WORLD_CENTER_X_DP to 1010.dp
        "b_3" -> WORLD_CENTER_X_DP to 1180.dp
        // East: VEIL
        "v_1" -> 1035.dp to WORLD_CENTER_Y_DP
        "v_2" -> 1260.dp to WORLD_CENTER_Y_DP
        "v_3" -> 1485.dp to WORLD_CENTER_Y_DP
        // West: CRAFT
        "c_1" -> 585.dp to WORLD_CENTER_Y_DP
        "c_2" -> 360.dp to WORLD_CENTER_Y_DP
        "c_3" -> 135.dp to WORLD_CENTER_Y_DP
        // Diagonal Ring 4 Keystones
        "k_ne" -> 1155.dp to 330.dp
        "k_se" -> 1155.dp to 990.dp
        "k_sw" -> 465.dp to 990.dp
        "k_nw" -> 465.dp to 330.dp
        else -> {
            val rad = Math.toRadians(node.angleDeg.toDouble())
            val dist = (node.ring * 170).dp
            (WORLD_CENTER_X_DP + (kotlin.math.cos(rad) * dist.value).dp) to
                (WORLD_CENTER_Y_DP + (kotlin.math.sin(rad) * dist.value).dp)
        }
    }
}

private fun branchOrder(): List<String> = listOf("CORE", "DEPTH", "VEIL", "REAPER", "CRAFT")

private fun branchLabel(branch: String, tone: ThemeTone): String = when (branch) {
    "CORE" -> if (tone == ThemeTone.ABYSSAL_ARCHIVE) "Vessel" else "Core"
    "DEPTH" -> if (tone == ThemeTone.ABYSSAL_ARCHIVE) "Trench" else "Depth"
    "VEIL" -> if (tone == ThemeTone.ABYSSAL_ARCHIVE) "Shroud" else "Veil"
    "REAPER" -> if (tone == ThemeTone.ABYSSAL_ARCHIVE) "Harpoon" else "Reaper"
    "CRAFT" -> if (tone == ThemeTone.ABYSSAL_ARCHIVE) "Crucible" else "Craft"
    else -> branch
}

private fun branchIcon(branch: String): ImageVector = when (branch) {
    "CORE" -> Icons.Rounded.CenterFocusStrong
    "DEPTH" -> Icons.Rounded.Waves
    "VEIL" -> Icons.Rounded.Shield
    "REAPER" -> Icons.Rounded.Stars
    "CRAFT" -> Icons.Rounded.Workspaces
    else -> Icons.Rounded.AutoAwesome
}

@Composable
private fun branchAccentColor(branch: String): Color {
    val semantics = HabitatTheme.colors
    return when (branch) {
        "CORE" -> MaterialTheme.colorScheme.primary
        "DEPTH" -> Color(0xFF64BFEF)
        "VEIL" -> semantics.positive
        "REAPER" -> semantics.danger
        "CRAFT" -> semantics.warning
        else -> MaterialTheme.colorScheme.primary
    }
}

private fun resolveNodeVisualState(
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

private fun nodeDisplayName(node: SkillTreeNode, tone: ThemeTone): String =
    if (tone == ThemeTone.ABYSSAL_ARCHIVE) node.abyssalName else node.standardName

private fun nodeDisplayFlavor(node: SkillTreeNode, tone: ThemeTone): String =
    if (tone == ThemeTone.ABYSSAL_ARCHIVE) node.flavorAbyssal else node.flavorStandard

private fun branchFocusTargetId(branch: String): String = when (branch) {
    "CORE" -> "r_core"
    "DEPTH" -> "d_2"
    "VEIL" -> "v_2"
    "REAPER" -> "b_2"
    "CRAFT" -> "c_2"
    else -> "r_core"
}

@Composable
fun SkillTreeScreen(
    state: HabitatUiState,
    viewModel: HabitatViewModel,
    anchorRegistry: DotMatrixAnchorRegistry,
    bottomPadding: PaddingValues,
    modifier: Modifier = Modifier,
    controlledViewMode: AspectViewMode? = null,
    onSelectViewMode: ((AspectViewMode) -> Unit)? = null,
) {
    val density = LocalDensity.current
    val cornerPx = with(density) { 14.dp.toPx() }
    val semantics = HabitatTheme.colors
    val copy = HabitatTheme.copy
    val tone = state.themeTone
    val nodes = state.skillTreeNodes
    val nodesById = remember(nodes) { nodes.associateBy { it.id } }
    val unlockedIds = remember(nodes) { nodes.filter { it.unlocked }.map { it.id }.toSet() }
    val unlockedCount = unlockedIds.size

    var localViewMode by remember { mutableStateOf(AspectViewMode.TREE) }
    val viewMode = controlledViewMode ?: localViewMode
    val updateViewMode: (AspectViewMode) -> Unit = { next ->
        if (onSelectViewMode != null) onSelectViewMode(next) else localViewMode = next
    }
    var selectedNodeId by remember { mutableStateOf("r_core") }
    var inspectingNodeId by remember { mutableStateOf<String?>(null) }
    var showResetConfirm by remember { mutableStateOf(false) }
    var activeBranchChip by remember { mutableStateOf("CORE") }
    var pendingFocusNodeId by remember { mutableStateOf<String?>(null) }

    val inspectingNode = inspectingNodeId?.let { nodesById[it] }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .testTag("skill_tree_screen"),
    ) {
        val metrics = rememberResponsiveMetrics(maxWidthDp = maxWidth)

        Column(modifier = Modifier.fillMaxSize()) {
            // Compact Top Header + View Toggle + Balance Chip
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = metrics.horizontalPadding)
                    .padding(top = 8.dp, bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .dotMatrixAnchorPx(HabitatTabId.TREE, anchorRegistry, cornerPx),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = copy.treeLabel.uppercase(),
                            style = scaledEngravedHero(metrics.isCompactWidth, metrics.isLargeFontScale),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "$unlockedCount/${nodes.size} attuned · Lv.${state.level}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = HabitatMono,
                                fontFeatureSettings = "tnum",
                            ),
                            color = semantics.mutedCaption,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    // Points balance chip
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(HabitatTokens.pillCorner))
                            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f))
                            .border(
                                0.75.dp,
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
                                RoundedCornerShape(HabitatTokens.pillCorner),
                            )
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = "${state.skillPoints} Pt",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = HabitatMono,
                                fontWeight = FontWeight.Bold,
                                fontFeatureSettings = "tnum",
                            ),
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            maxLines = 1,
                        )
                    }
                    // Reset button (>=48dp touch target)
                    IconButton(
                        onClick = { showResetConfirm = true },
                        modifier = Modifier.testTag("aspect_reset_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.RestartAlt,
                            contentDescription = "Reset aspect tree",
                            tint = semantics.mutedCaption,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }

                // Tree | List Mode Switch + Bonus Summary
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .walkthroughTarget("aspect_mode_toggle", cornerRadius = 12.dp, padding = 4.dp)
                            .clip(RoundedCornerShape(HabitatTokens.controlCorner))
                            .background(semantics.cardSolid)
                            .border(0.75.dp, semantics.subtleBorder, RoundedCornerShape(HabitatTokens.controlCorner))
                            .padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        AspectViewMode.entries.forEach { mode ->
                            val active = viewMode == mode
                            Row(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(if (active) MaterialTheme.colorScheme.primary else Color.Transparent)
                                    .clickable { updateViewMode(mode) }
                                    .padding(horizontal = 12.dp, vertical = 8.dp)
                                    .testTag("aspect_mode_${mode.name.lowercase()}"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Icon(
                                    imageVector = if (mode == AspectViewMode.TREE) {
                                        Icons.Rounded.AccountTree
                                    } else {
                                        Icons.AutoMirrored.Rounded.FormatListBulleted
                                    },
                                    contentDescription = null,
                                    tint = if (active) MaterialTheme.colorScheme.onPrimary else semantics.mutedCaption,
                                    modifier = Modifier.size(15.dp),
                                )
                                Text(
                                    text = mode.label,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                    ),
                                    color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                )
                            }
                        }
                    }

                    // Active branch resonance summary (scrolls horizontally if needed)
                    val bonuses = state.skillBonuses
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .horizontalScroll(rememberScrollState()),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "+${((bonuses.focusYieldMult - 1f) * 100).roundToInt()}% Yield · +${((bonuses.bossDamageMult - 1f) * 100).roundToInt()}% DMG · +${((bonuses.xpMult - 1f) * 100).roundToInt()}% XP",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = HabitatMono,
                                fontFeatureSettings = "tnum",
                            ),
                            color = semantics.mutedCaption,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }

                // Branch Jump Chips (shared cleanly in both Tree and List mode)
                if (viewMode == AspectViewMode.TREE) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .walkthroughTarget("aspect_branch_chips", cornerRadius = 18.dp, padding = 4.dp)
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        branchOrder().forEach { branch ->
                            val active = activeBranchChip == branch
                            val accent = branchAccentColor(branch)
                            Row(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(HabitatTokens.pillCorner))
                                    .background(if (active) accent.copy(alpha = 0.2f) else semantics.cardSolid)
                                    .border(
                                        width = if (active) 1.dp else 0.75.dp,
                                        color = if (active) accent else semantics.subtleBorder,
                                        shape = RoundedCornerShape(HabitatTokens.pillCorner),
                                    )
                                    .clickable {
                                        activeBranchChip = branch
                                        val targetId = branchFocusTargetId(branch)
                                        selectedNodeId = targetId
                                        pendingFocusNodeId = targetId
                                    }
                                    .padding(horizontal = 12.dp, vertical = 7.dp)
                                    .testTag("aspect_branch_${branch.lowercase()}"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Icon(
                                    imageVector = branchIcon(branch),
                                    contentDescription = null,
                                    tint = if (active) accent else semantics.mutedCaption,
                                    modifier = Modifier.size(14.dp),
                                )
                                Text(
                                    text = branchLabel(branch, tone),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                    ),
                                    color = if (active) MaterialTheme.colorScheme.onSurface else semantics.mutedCaption,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }

            // Main Body: Interactive Tree Canvas OR Accessible Branch-Grouped List
            AnimatedContent(
                targetState = viewMode,
                label = "aspectViewMode",
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .walkthroughTarget("aspect_canvas", cornerRadius = 16.dp, padding = 4.dp),
            ) { mode ->
                when (mode) {
                    AspectViewMode.TREE -> {
                        AspectTreeCanvas(
                            nodes = nodes,
                            nodesById = nodesById,
                            unlockedIds = unlockedIds,
                            availablePoints = state.skillPoints,
                            tone = tone,
                            selectedNodeId = selectedNodeId,
                            pendingFocusNodeId = pendingFocusNodeId,
                            bottomClearance = bottomPadding.calculateBottomPadding() + 14.dp,
                            onFocusConsumed = { pendingFocusNodeId = null },
                            onSelectNode = { node ->
                                selectedNodeId = node.id
                                activeBranchChip = node.branch
                                inspectingNodeId = node.id
                            },
                        )
                    }
                    AspectViewMode.LIST -> {
                        AspectListMode(
                            nodes = nodes,
                            nodesById = nodesById,
                            unlockedIds = unlockedIds,
                            availablePoints = state.skillPoints,
                            tone = tone,
                            selectedNodeId = selectedNodeId,
                            horizontalPadding = metrics.horizontalPadding,
                            bottomClearance = bottomPadding.calculateBottomPadding() + 24.dp,
                            onSelectNode = { node ->
                                selectedNodeId = node.id
                                activeBranchChip = node.branch
                                inspectingNodeId = node.id
                            },
                        )
                    }
                }
            }
        }
    }

    // Shared Tap-to-Inspect Bottom Sheet
    if (inspectingNode != null) {
        AspectNodeInspectorSheet(
            node = inspectingNode,
            nodesById = nodesById,
            unlockedIds = unlockedIds,
            availablePoints = state.skillPoints,
            tone = tone,
            onJumpToPrerequisite = { prereqId ->
                val target = nodesById[prereqId] ?: return@AspectNodeInspectorSheet
                selectedNodeId = target.id
                activeBranchChip = target.branch
                inspectingNodeId = target.id
                if (viewMode == AspectViewMode.TREE) {
                    pendingFocusNodeId = target.id
                }
            },
            onUnlock = {
                viewModel.unlockSkillNode(inspectingNode.id)
            },
            onDismiss = { inspectingNodeId = null },
        )
    }

    // Reset Confirmation Dialog
    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            containerColor = semantics.sheetContainer,
            title = {
                Text(
                    text = "Reset ${copy.treeLabel}?",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
            },
            text = {
                Text(
                    text = "This refunds your spent points and returns all non-core nodes to locked state.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = semantics.mutedCaption,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.resetSkillTree()
                        showResetConfirm = false
                    },
                ) {
                    Text("Reset", color = semantics.danger, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = false }) {
                    Text("Cancel", color = MaterialTheme.colorScheme.onSurface)
                }
            },
        )
    }
}

@Composable
private fun AspectTreeCanvas(
    nodes: List<SkillTreeNode>,
    nodesById: Map<String, SkillTreeNode>,
    unlockedIds: Set<String>,
    availablePoints: Int,
    tone: ThemeTone,
    selectedNodeId: String,
    pendingFocusNodeId: String?,
    bottomClearance: Dp,
    onFocusConsumed: () -> Unit,
    onSelectNode: (SkillTreeNode) -> Unit,
) {
    val semantics = HabitatTheme.colors
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .clipToBounds()
            .background(semantics.canvas),
    ) {
        val viewportWidthPx = with(density) { maxWidth.toPx() }
        val viewportHeightPx = with(density) { maxHeight.toPx() }
        val worldWidthPx = with(density) { WORLD_WIDTH_DP.toPx() }
        val worldHeightPx = with(density) { WORLD_HEIGHT_DP.toPx() }
        val cardWidthPx = with(density) { NODE_CARD_WIDTH_DP.toPx() }
        val cardHeightPx = with(density) { NODE_CARD_HEIGHT_DP.toPx() }

        val fitZoom = remember(viewportWidthPx, viewportHeightPx, worldWidthPx, worldHeightPx) {
            val zx = (viewportWidthPx - 24f) / worldWidthPx
            val zy = (viewportHeightPx - 24f) / worldHeightPx
            min(zx, zy).coerceIn(MIN_ZOOM, 0.95f)
        }

        val scaleAnim = remember { Animatable(0.82f) }
        val panXAnim = remember { Animatable(0f) }
        val panYAnim = remember { Animatable(0f) }

        fun clampedPan(rawX: Float, rawY: Float, zoom: Float): Offset {
            val marginPx = with(density) { 140.dp.toPx() }
            val maxPanX = ((worldWidthPx * zoom - viewportWidthPx) * 0.5f + marginPx).coerceAtLeast(marginPx)
            val maxPanY = ((worldHeightPx * zoom - viewportHeightPx) * 0.5f + marginPx).coerceAtLeast(marginPx)
            return Offset(
                x = rawX.coerceIn(-maxPanX, maxPanX),
                y = rawY.coerceIn(-maxPanY, maxPanY),
            )
        }

        fun focusOnNode(nodeId: String, targetZoom: Float? = null) {
            val node = nodesById[nodeId] ?: return
            val (cxDp, cyDp) = worldCenterDpForNode(node)
            val cxPx = with(density) { cxDp.toPx() }
            val cyPx = with(density) { cyDp.toPx() }
            val nextZoom = (targetZoom ?: scaleAnim.value.coerceAtLeast(0.86f)).coerceIn(MIN_ZOOM, MAX_ZOOM)
            val rawX = (worldWidthPx * 0.5f - cxPx) * nextZoom
            val rawY = (worldHeightPx * 0.5f - cyPx) * nextZoom
            val clamped = clampedPan(rawX, rawY, nextZoom)
            scope.launch {
                launch { scaleAnim.animateTo(nextZoom, tween(340, easing = FastOutSlowInEasing)) }
                launch { panXAnim.animateTo(clamped.x, tween(340, easing = FastOutSlowInEasing)) }
                launch { panYAnim.animateTo(clamped.y, tween(340, easing = FastOutSlowInEasing)) }
            }
        }

        fun fitWorld() {
            scope.launch {
                launch { scaleAnim.animateTo(fitZoom, tween(320, easing = FastOutSlowInEasing)) }
                launch { panXAnim.animateTo(0f, tween(320, easing = FastOutSlowInEasing)) }
                launch { panYAnim.animateTo(0f, tween(320, easing = FastOutSlowInEasing)) }
            }
        }

        fun zoomBy(factor: Float) {
            val nextZoom = (scaleAnim.value * factor).coerceIn(MIN_ZOOM, MAX_ZOOM)
            val clamped = clampedPan(panXAnim.value, panYAnim.value, nextZoom)
            scope.launch {
                launch { scaleAnim.animateTo(nextZoom, tween(180)) }
                launch { panXAnim.animateTo(clamped.x, tween(180)) }
                launch { panYAnim.animateTo(clamped.y, tween(180)) }
            }
        }

        LaunchedEffect(pendingFocusNodeId) {
            if (pendingFocusNodeId != null) {
                focusOnNode(pendingFocusNodeId, targetZoom = 0.92f)
                onFocusConsumed()
            }
        }

        val currentZoom = scaleAnim.value
        val showDetailedLod = currentZoom >= LOD_DETAIL_THRESHOLD

        val primaryColor = MaterialTheme.colorScheme.primary
        val positiveColor = semantics.positive
        val warningColor = semantics.warning
        val subtleBorder = semantics.subtleBorder

        // Interactive pan & pinch viewport
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(worldWidthPx, worldHeightPx, viewportWidthPx, viewportHeightPx) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        val nextZoom = (scaleAnim.value * zoom).coerceIn(MIN_ZOOM, MAX_ZOOM)
                        val clamped = clampedPan(panXAnim.value + pan.x, panYAnim.value + pan.y, nextZoom)
                        scope.launch {
                            scaleAnim.snapTo(nextZoom)
                            panXAnim.snapTo(clamped.x)
                            panYAnim.snapTo(clamped.y)
                        }
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            // Transformed virtual world container (unbounded so Compose never clamps 1620x1320dp to viewport)
            Box(
                modifier = Modifier
                    .wrapContentSize(align = Alignment.Center, unbounded = true)
                    .requiredSize(WORLD_WIDTH_DP, WORLD_HEIGHT_DP)
                    .graphicsLayer {
                        scaleX = currentZoom
                        scaleY = currentZoom
                        translationX = panXAnim.value
                        translationY = panYAnim.value
                    },
            ) {
                // Layer 1: Subtle radial constellation guide rings + curved Bezier connectors BEHIND nodes
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val center = Offset(size.width * 0.5f, size.height * 0.5f)
                    listOf(220.dp, 390.dp, 560.dp).forEach { ringRadius ->
                        drawCircle(
                            color = subtleBorder.copy(alpha = 0.65f),
                            radius = ringRadius.toPx(),
                            center = center,
                            style = Stroke(
                                width = 1.4.dp.toPx(),
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 10f)),
                            ),
                        )
                    }

                    nodes.forEach { targetNode ->
                        val (txDp, tyDp) = worldCenterDpForNode(targetNode)
                        val end = Offset(txDp.toPx(), tyDp.toPx())
                        targetNode.requiresIds.forEach { reqId ->
                            val sourceNode = nodesById[reqId] ?: return@forEach
                            val (sxDp, syDp) = worldCenterDpForNode(sourceNode)
                            val start = Offset(sxDp.toPx(), syDp.toPx())

                            val bothUnlocked = sourceNode.unlocked && targetNode.unlocked
                            val availableEdge = sourceNode.unlocked && !targetNode.unlocked
                            val lineColor = when {
                                bothUnlocked -> positiveColor.copy(alpha = 0.92f)
                                availableEdge -> primaryColor.copy(alpha = 0.85f)
                                else -> subtleBorder.copy(alpha = 0.82f)
                            }
                            val strokeWidth = when {
                                bothUnlocked -> 3.2.dp.toPx()
                                availableEdge -> 2.3.dp.toPx()
                                else -> 1.7.dp.toPx()
                            }

                            val mid = Offset((start.x + end.x) * 0.5f, (start.y + end.y) * 0.5f)
                            val isBridge = targetNode.ring == 4
                            val ctrl = if (isBridge) {
                                Offset(
                                    mid.x + (center.x - mid.x) * 0.22f,
                                    mid.y + (center.y - mid.y) * 0.22f,
                                )
                            } else {
                                Offset(mid.x, mid.y)
                            }

                            val path = Path().apply {
                                moveTo(start.x, start.y)
                                quadraticTo(ctrl.x, ctrl.y, end.x, end.y)
                            }

                            if (bothUnlocked) {
                                drawPath(
                                    path = path,
                                    color = lineColor.copy(alpha = 0.20f),
                                    style = Stroke(width = 8.dp.toPx(), cap = StrokeCap.Round),
                                )
                            }
                            drawPath(
                                path = path,
                                color = lineColor,
                                style = Stroke(
                                    width = strokeWidth,
                                    cap = StrokeCap.Round,
                                    pathEffect = if (!bothUnlocked && !availableEdge) {
                                        PathEffect.dashPathEffect(floatArrayOf(10f, 8f))
                                    } else {
                                        null
                                    },
                                ),
                            )
                        }
                    }
                }

                // Layer 2: Positioned Node Cards (strictly above connectors)
                nodes.forEach { node ->
                    val (cxDp, cyDp) = worldCenterDpForNode(node)
                    val offsetX = with(density) { (cxDp.toPx() - cardWidthPx * 0.5f).roundToInt() }
                    val offsetY = with(density) { (cyDp.toPx() - cardHeightPx * 0.5f).roundToInt() }
                    val visualState = resolveNodeVisualState(node, unlockedIds, availablePoints)
                    val selected = node.id == selectedNodeId
                    val accent = branchAccentColor(node.branch)

                    AspectNodeCard(
                        node = node,
                        tone = tone,
                        visualState = visualState,
                        selected = selected,
                        accent = accent,
                        detailed = showDetailedLod,
                        warningColor = warningColor,
                        onClick = { onSelectNode(node) },
                        modifier = Modifier
                            .offset { IntOffset(offsetX, offsetY) }
                            .size(NODE_CARD_WIDTH_DP, NODE_CARD_HEIGHT_DP)
                            .testTag("aspect_node_${node.id}"),
                    )
                }
            }
        }

        // Top-start Zoom Scale Readout Chip (non-blocking)
        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(start = 12.dp, top = 8.dp)
                .clip(RoundedCornerShape(HabitatTokens.pillCorner))
                .background(semantics.cardElevated.copy(alpha = 0.88f))
                .border(0.75.dp, semantics.subtleBorder, RoundedCornerShape(HabitatTokens.pillCorner))
                .padding(horizontal = 10.dp, vertical = 5.dp),
        ) {
            Text(
                text = "${(currentZoom * 100).roundToInt()}% · ${if (showDetailedLod) "Detail" else "Overview"}",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = HabitatMono,
                    fontFeatureSettings = "tnum",
                ),
                color = semantics.mutedCaption,
            )
        }

        // Bottom-end Floating Zoom / Fit / Center Cluster strictly clear of Bottom Dock
        Surface(
            shape = RoundedCornerShape(HabitatTokens.cardCorner),
            color = semantics.cardElevated.copy(alpha = 0.94f),
            border = BorderStroke(0.75.dp, semantics.subtleBorder),
            tonalElevation = 4.dp,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 12.dp, bottom = bottomClearance)
                .walkthroughTarget("aspect_zoom_controls", cornerRadius = 18.dp, padding = 4.dp),
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.padding(4.dp),
            ) {
                IconButton(
                    onClick = { zoomBy(1.22f) },
                    modifier = Modifier.testTag("aspect_zoom_in"),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "Zoom in", modifier = Modifier.size(20.dp))
                }
                IconButton(
                    onClick = { zoomBy(0.82f) },
                    modifier = Modifier.testTag("aspect_zoom_out"),
                ) {
                    Icon(Icons.Rounded.Remove, contentDescription = "Zoom out", modifier = Modifier.size(20.dp))
                }
                IconButton(
                    onClick = { fitWorld() },
                    modifier = Modifier.testTag("aspect_zoom_fit"),
                ) {
                    Icon(Icons.Rounded.FitScreen, contentDescription = "Fit entire tree", modifier = Modifier.size(19.dp))
                }
                IconButton(
                    onClick = { focusOnNode("r_core", targetZoom = 0.92f) },
                    modifier = Modifier.testTag("aspect_zoom_reset"),
                ) {
                    Icon(Icons.Rounded.CenterFocusStrong, contentDescription = "Center on Core", modifier = Modifier.size(19.dp))
                }
            }
        }
    }
}

@Composable
private fun AspectNodeCard(
    node: SkillTreeNode,
    tone: ThemeTone,
    visualState: NodeVisualState,
    selected: Boolean,
    accent: Color,
    detailed: Boolean,
    warningColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val semantics = HabitatTheme.colors
    val primary = MaterialTheme.colorScheme.primary
    val shape = RoundedCornerShape(14.dp)

    val bgColor = when (visualState) {
        NodeVisualState.UNLOCKED -> accent.copy(alpha = 0.22f)
        NodeVisualState.AVAILABLE -> semantics.cardElevated
        NodeVisualState.NEEDS_POINTS -> semantics.cardSolid
        NodeVisualState.LOCKED -> semantics.cardSolid.copy(alpha = 0.88f)
    }
    val borderColor = when {
        selected -> primary
        visualState == NodeVisualState.UNLOCKED -> accent
        visualState == NodeVisualState.AVAILABLE -> primary.copy(alpha = 0.90f)
        visualState == NodeVisualState.NEEDS_POINTS -> warningColor.copy(alpha = 0.78f)
        else -> semantics.subtleBorder.copy(alpha = 0.78f)
    }
    val borderWidth = if (selected || visualState == NodeVisualState.UNLOCKED) 2.dp else 1.dp
    val titleColor = when (visualState) {
        NodeVisualState.LOCKED -> semantics.mutedCaption
        else -> MaterialTheme.colorScheme.onSurface
    }

    Box(
        modifier = modifier
            .clip(shape)
            .background(bgColor, shape)
            .border(borderWidth, borderColor, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
    ) {
        if (detailed) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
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
                            NodeVisualState.AVAILABLE -> primary
                            NodeVisualState.NEEDS_POINTS -> warningColor
                            NodeVisualState.LOCKED -> semantics.mutedCaption.copy(alpha = 0.65f)
                        },
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = if (node.unlocked) "ATTUNED" else "${node.costPoints} PT",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = HabitatMono,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum",
                        ),
                        color = when (visualState) {
                            NodeVisualState.UNLOCKED -> accent
                            NodeVisualState.AVAILABLE -> primary
                            NodeVisualState.NEEDS_POINTS -> warningColor
                            NodeVisualState.LOCKED -> semantics.mutedCaption
                        },
                        maxLines = 1,
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text(
                        text = nodeDisplayName(node, tone),
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.Bold,
                            lineHeight = 14.sp,
                        ),
                        color = titleColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = node.effectLabel,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            lineHeight = 12.sp,
                        ),
                        color = if (visualState == NodeVisualState.LOCKED) {
                            semantics.mutedCaption.copy(alpha = 0.7f)
                        } else {
                            semantics.mutedCaption
                        },
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        } else {
            // Semantic zoom-out LOD: crisp emblem + short label + status dot
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(
                    imageVector = when (visualState) {
                        NodeVisualState.UNLOCKED -> Icons.Rounded.CheckCircle
                        NodeVisualState.LOCKED -> Icons.Rounded.Lock
                        else -> branchIcon(node.branch)
                    },
                    contentDescription = nodeDisplayName(node, tone),
                    tint = if (visualState == NodeVisualState.LOCKED) semantics.mutedCaption else accent,
                    modifier = Modifier.size(22.dp),
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = nodeDisplayName(node, tone).substringBefore(" "),
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = titleColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = if (node.unlocked) "✓" else "${node.costPoints}pt",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = HabitatMono),
                    color = if (node.unlocked) accent else semantics.mutedCaption,
                )
            }
        }
    }
}

@Composable
private fun AspectListMode(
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
        branchOrder().mapNotNull { branch ->
            val list = nodes.filter { it.branch == branch }
            if (list.isEmpty()) null else branch to list.sortedBy { it.ring }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = horizontalPadding,
            end = horizontalPadding,
            top = 6.dp,
            bottom = bottomClearance,
        ),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        grouped.forEach { (branch, branchNodes) ->
            item(key = "hdr_$branch") {
                val accent = branchAccentColor(branch)
                val branchUnlocked = branchNodes.count { it.unlocked }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp, bottom = 2.dp),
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
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    Text(
                        text = "$branchUnlocked/${branchNodes.size}",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = HabitatMono,
                            fontFeatureSettings = "tnum",
                        ),
                        color = semantics.mutedCaption,
                    )
                }
            }
            items(
                items = branchNodes,
                key = { it.id },
                contentType = { "skill_node" },
            ) { node ->
                val visualState = resolveNodeVisualState(node, unlockedIds, availablePoints)
                val accent = branchAccentColor(node.branch)
                val selected = node.id == selectedNodeId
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
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(
                                    when (visualState) {
                                        NodeVisualState.UNLOCKED -> accent.copy(alpha = 0.2f)
                                        NodeVisualState.AVAILABLE -> MaterialTheme.colorScheme.primaryContainer
                                        else -> semantics.cardHighest
                                    },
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
                            Text(
                                text = nodeDisplayName(node, tone),
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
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
                                    color = semantics.mutedCaption.copy(alpha = 0.8f),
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AspectNodeInspectorSheet(
    node: SkillTreeNode,
    nodesById: Map<String, SkillTreeNode>,
    unlockedIds: Set<String>,
    availablePoints: Int,
    tone: ThemeTone,
    onJumpToPrerequisite: (String) -> Unit,
    onUnlock: () -> Unit,
    onDismiss: () -> Unit,
) {
    val semantics = HabitatTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val visualState = resolveNodeVisualState(node, unlockedIds, availablePoints)
    val accent = branchAccentColor(node.branch)
    val synergyRite = remember(node.id) { RiteCatalog.synergyRiteForNode(node.id) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = semantics.sheetContainer,
        shape = LocalFrameConfig.current.sheetShape(),
        dragHandle = { BottomSheetDefaults.DragHandle(color = semantics.mutedCaption.copy(alpha = 0.45f)) },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(accent.copy(alpha = 0.18f)),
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
                        text = "${branchLabel(node.branch, tone).uppercase()} · RING ${node.ring}",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = HabitatMono,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = accent,
                    )
                    Text(
                        text = nodeDisplayName(node, tone),
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close inspector")
                }
            }

            EngravedHairlineDivider(color = accent)

            Text(
                text = nodeDisplayFlavor(node, tone),
                style = MaterialTheme.typography.bodyMedium,
                color = semantics.mutedCaption,
            )

            // Effect readout
            HabitatSurfaceCard(
                elevated = false,
                borderTint = accent.copy(alpha = 0.4f),
                contentPadding = PaddingValues(14.dp),
            ) {
                Text(
                    text = "EFFECT",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = HabitatMono, fontWeight = FontWeight.Bold),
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

            // Clickable Prerequisites
            if (node.requiresIds.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "PREREQUISITES (TAP TO INSPECT)",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = HabitatMono, fontWeight = FontWeight.Bold),
                        color = semantics.mutedCaption,
                    )
                    node.requiresIds.forEach { reqId ->
                        val reqNode = nodesById[reqId]
                        if (reqNode != null) {
                            val reqDone = reqNode.id in unlockedIds
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(HabitatTokens.controlCorner))
                                    .background(if (reqDone) semantics.positiveContainer.copy(alpha = 0.4f) else semantics.cardSolid)
                                    .border(
                                        0.75.dp,
                                        if (reqDone) semantics.positive.copy(alpha = 0.55f) else semantics.subtleBorder,
                                        RoundedCornerShape(HabitatTokens.controlCorner),
                                    )
                                    .clickable { onJumpToPrerequisite(reqNode.id) }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = if (reqDone) Icons.Rounded.CheckCircle else Icons.Rounded.Lock,
                                    contentDescription = null,
                                    tint = if (reqDone) semantics.positive else semantics.warning,
                                    modifier = Modifier.size(16.dp),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = nodeDisplayName(reqNode, tone),
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = reqNode.effectLabel,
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
                                )
                            }
                        }
                    }
                }
            }

            // Cost vs Balance readout + Unlock CTA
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

            val buttonText = when (visualState) {
                NodeVisualState.UNLOCKED -> "Already Attuned"
                NodeVisualState.AVAILABLE -> "Unlock Aspect (${node.costPoints} Pt)"
                NodeVisualState.NEEDS_POINTS -> "Need ${node.costPoints - availablePoints} More Pt"
                NodeVisualState.LOCKED -> "Unlock Prerequisites First"
            }

            HabitatPillButton(
                onClick = onUnlock,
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
}

/**
 * Full-screen/modal wrapper preserving compatibility with MainActivity when TREE tab is hidden.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SkillTreeSheet(
    state: HabitatUiState,
    viewModel: HabitatViewModel,
    onDismiss: () -> Unit,
    controlledViewMode: AspectViewMode? = null,
    onSelectViewMode: ((AspectViewMode) -> Unit)? = null,
) {
    val semantics = HabitatTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val dummyRegistry = remember { DotMatrixAnchorRegistry() }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = semantics.sheetContainer,
        shape = LocalFrameConfig.current.sheetShape(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.88f),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = HabitatTheme.copy.treeLabel,
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close aspect tree")
                }
            }
            SkillTreeScreen(
                state = state,
                viewModel = viewModel,
                anchorRegistry = dummyRegistry,
                bottomPadding = PaddingValues(bottom = 16.dp),
                modifier = Modifier.weight(1f),
                controlledViewMode = controlledViewMode,
                onSelectViewMode = onSelectViewMode,
            )
        }
    }
}
