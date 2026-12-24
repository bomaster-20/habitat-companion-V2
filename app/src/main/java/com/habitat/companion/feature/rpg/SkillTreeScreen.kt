package com.habitat.companion.feature.rpg

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FitScreen
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.AlertDialog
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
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
import com.habitat.companion.core.theme.HabitatMono
import com.habitat.companion.core.theme.HabitatTheme
import com.habitat.companion.core.theme.copy
import com.habitat.companion.feature.settings.walkthroughTarget
import com.habitat.companion.ui.components.DotMatrixAnchorRegistry
import com.habitat.companion.ui.components.HabitatTokens
import com.habitat.companion.ui.components.LocalFrameConfig
import com.habitat.companion.ui.components.dotMatrixAnchorPx
import com.habitat.companion.ui.components.rememberResponsiveMetrics
import com.habitat.companion.ui.components.scaledEngravedHero
import com.habitat.companion.ui.components.sheetShape
import com.habitat.companion.ui.state.HabitatTabId
import com.habitat.companion.ui.state.HabitatUiState
import com.habitat.companion.ui.state.HabitatViewModel
import com.habitat.companion.ui.state.SkillTreeCatalog
import com.habitat.companion.ui.state.SkillTreeNode
import com.habitat.companion.ui.state.ThemeTone
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/** Display toggle switching the Aspect Tree screen between interactive graph and grouped list layouts. */
enum class AspectViewMode(val label: String) {
    TREE("Tree"),
    LIST("List"),
}

private val WORLD_WIDTH_DP = 1620.dp
private val WORLD_HEIGHT_DP = 1320.dp
private val WORLD_CENTER_X_DP = 810.dp
private val WORLD_CENTER_Y_DP = 660.dp

private val NODE_CARD_WIDTH_DP = 148.dp
private val NODE_CARD_HEIGHT_DP = 86.dp
private val LOD_DETAIL_THRESHOLD = 0.72f
private val MIN_ZOOM = 0.50f
private val MAX_ZOOM = 1.75f
private val EXPANDED_BREAKPOINT_DP = 600.dp

/**
 * Deterministic, collision-free virtual world coordinates (center of each node in dp).
 * Minimum card-to-card clearance: >= 77dp horizontally, >= 84dp vertically across all 17 nodes.
 */
private fun worldCenterDpForNode(node: SkillTreeNode): Pair<Dp, Dp> = when (node.id) {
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
    // Diagonal Ring 4 Apex Bridge Keystones
    "k_ne" -> 1155.dp to 330.dp
    "k_se" -> 1155.dp to 990.dp
    "k_sw" -> 465.dp to 990.dp
    "k_nw" -> 465.dp to 330.dp
    else -> {
        val rad = Math.toRadians(node.angleDeg.toDouble())
        val dist = (node.ring * 170).dp
        (WORLD_CENTER_X_DP + (cos(rad) * dist.value).dp) to
            (WORLD_CENTER_Y_DP + (sin(rad) * dist.value).dp)
    }
}

private fun branchFocusTargetId(branch: String): String = when (branch) {
    "CORE" -> "r_core"
    "DEPTH" -> "d_2"
    "VEIL" -> "v_2"
    "REAPER" -> "b_2"
    "CRAFT" -> "c_2"
    else -> "r_core"
}

private data class BranchAxisAnchor(
    val branch: String,
    val centerX: Dp,
    val centerY: Dp,
)

private val BRANCH_AXIS_ANCHORS = listOf(
    BranchAxisAnchor("DEPTH", WORLD_CENTER_X_DP, 54.dp),
    BranchAxisAnchor("REAPER", WORLD_CENTER_X_DP, 1266.dp),
    BranchAxisAnchor("VEIL", 1485.dp, 578.dp),
    BranchAxisAnchor("CRAFT", 135.dp, 578.dp),
)

/** Subtle static constellation dot coordinates (normalized 0..1) for Abyssal dark star-chart depth. */
private val CONSTELLATION_STARS = listOf(
    Offset(0.08f, 0.14f), Offset(0.18f, 0.24f), Offset(0.28f, 0.10f), Offset(0.41f, 0.16f),
    Offset(0.62f, 0.12f), Offset(0.75f, 0.20f), Offset(0.88f, 0.14f), Offset(0.93f, 0.30f),
    Offset(0.11f, 0.42f), Offset(0.22f, 0.68f), Offset(0.10f, 0.84f), Offset(0.29f, 0.89f),
    Offset(0.60f, 0.90f), Offset(0.79f, 0.86f), Offset(0.91f, 0.78f), Offset(0.86f, 0.56f),
    Offset(0.36f, 0.38f), Offset(0.64f, 0.37f), Offset(0.35f, 0.63f), Offset(0.65f, 0.63f),
)

@Composable
fun SkillTreeScreen(
    state: HabitatUiState,
    viewModel: HabitatViewModel,
    anchorRegistry: DotMatrixAnchorRegistry,
    bottomPadding: PaddingValues,
    modifier: Modifier = Modifier,
    controlledViewMode: AspectViewMode? = null,
    onSelectViewMode: ((AspectViewMode) -> Unit)? = null,
    initialBranch: String? = null,
    onBranchJumpConsumed: () -> Unit = {},
) {
    val density = LocalDensity.current
    val cornerPx = with(density) { 14.dp.toPx() }
    val semantics = HabitatTheme.colors
    val copy = HabitatTheme.copy
    val tone = state.themeTone
    val reduceMotion = state.effectiveReduceMotion
    val nodes = state.skillTreeNodes
    val nodesById = remember(nodes) { nodes.associateBy { it.id } }
    val unlockedIds = remember(nodes) { nodes.filter { it.unlocked }.map { it.id }.toSet() }
    val unlockedCount = unlockedIds.size

    var localViewMode by rememberSaveable { mutableStateOf(AspectViewMode.TREE) }
    val viewMode = controlledViewMode ?: localViewMode
    val updateViewMode: (AspectViewMode) -> Unit = { next ->
        if (onSelectViewMode != null) onSelectViewMode(next) else localViewMode = next
    }
    var selectedNodeId by rememberSaveable { mutableStateOf("r_core") }
    var inspectingNodeId by rememberSaveable { mutableStateOf<String?>(null) }
    var showResetConfirm by rememberSaveable { mutableStateOf(false) }
    var activeBranchChip by rememberSaveable { mutableStateOf("CORE") }
    var pendingFocusNodeId by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(initialBranch) {
        if (initialBranch != null && initialBranch in SkillTreeCatalog.BRANCH_ORDER) {
            activeBranchChip = initialBranch
            val targetId = branchFocusTargetId(initialBranch)
            selectedNodeId = targetId
            pendingFocusNodeId = targetId
            onBranchJumpConsumed()
        }
    }

    // Highlighted upstream prerequisite chain + downstream dependent chain for selected node
    val highlightedNodeIds = remember(selectedNodeId, nodes) {
        val upstream = SkillTreeCatalog.prerequisiteChain(selectedNodeId, nodes)
        val downstream = SkillTreeCatalog.downstreamDependents(selectedNodeId, nodes)
        upstream + downstream + selectedNodeId
    }
    val selectedNode = nodesById[selectedNodeId] ?: nodes.firstOrNull()
    val inspectingNode = inspectingNodeId?.let { nodesById[it] }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .testTag("skill_tree_screen"),
    ) {
        val metrics = rememberResponsiveMetrics(maxWidthDp = maxWidth)
        val isExpandedPane = maxWidth >= EXPANDED_BREAKPOINT_DP
        val inspectorWidth = if (maxWidth >= 900.dp) 364.dp else 320.dp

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

                // Branch Jump Chips in Tree mode
                if (viewMode == AspectViewMode.TREE) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        SkillTreeCatalog.BRANCH_ORDER.forEach { branch ->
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

            // Main Body: Responsive Single-Pane (COMPACT) OR Split-Pane with persistent Inspector (EXPANDED >= 600dp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            ) {
                AnimatedContent(
                    targetState = viewMode,
                    label = "aspectViewMode",
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        ,
                ) { mode ->
                    when (mode) {
                        AspectViewMode.TREE -> {
                            AspectTreeCanvas(
                                nodes = nodes,
                                nodesById = nodesById,
                                unlockedIds = unlockedIds,
                                highlightedNodeIds = highlightedNodeIds,
                                availablePoints = state.skillPoints,
                                tone = tone,
                                reduceMotion = reduceMotion,
                                selectedNodeId = selectedNodeId,
                                pendingFocusNodeId = pendingFocusNodeId,
                                bottomClearance = bottomPadding.calculateBottomPadding() + 14.dp,
                                onFocusConsumed = { pendingFocusNodeId = null },
                                onSelectNode = { node ->
                                    selectedNodeId = node.id
                                    activeBranchChip = node.branch
                                    if (!isExpandedPane) inspectingNodeId = node.id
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
                                    if (!isExpandedPane) inspectingNodeId = node.id
                                },
                            )
                        }
                    }
                }

                if (isExpandedPane && selectedNode != null) {
                    AspectNodeInspectorPane(
                        node = selectedNode,
                        allNodes = nodes,
                        nodesById = nodesById,
                        unlockedIds = unlockedIds,
                        availablePoints = state.skillPoints,
                        tone = tone,
                        reduceMotion = reduceMotion,
                        bottomClearance = bottomPadding.calculateBottomPadding() + 20.dp,
                        onJumpToNode = { targetId ->
                            val target = nodesById[targetId] ?: return@AspectNodeInspectorPane
                            selectedNodeId = target.id
                            activeBranchChip = target.branch
                            if (viewMode == AspectViewMode.TREE) pendingFocusNodeId = target.id
                        },
                        onUnlock = { nodeId -> viewModel.unlockSkillNode(nodeId) },
                        modifier = Modifier
                            .width(inspectorWidth)
                            .padding(end = metrics.horizontalPadding, bottom = 8.dp),
                    )
                }
            }
        }

        // COMPACT anchored bottom sheet inspector (BackHandler dismissible)
        if (!isExpandedPane && inspectingNode != null) {
            AspectNodeInspectorSheet(
                node = inspectingNode,
                allNodes = nodes,
                nodesById = nodesById,
                unlockedIds = unlockedIds,
                availablePoints = state.skillPoints,
                tone = tone,
                reduceMotion = reduceMotion,
                onJumpToNode = { targetId ->
                    val target = nodesById[targetId] ?: return@AspectNodeInspectorSheet
                    selectedNodeId = target.id
                    activeBranchChip = target.branch
                    inspectingNodeId = target.id
                    if (viewMode == AspectViewMode.TREE) pendingFocusNodeId = target.id
                },
                onUnlock = { nodeId -> viewModel.unlockSkillNode(nodeId) },
                onDismiss = { inspectingNodeId = null },
            )
        }
    }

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
    highlightedNodeIds: Set<String>,
    availablePoints: Int,
    tone: ThemeTone,
    reduceMotion: Boolean,
    selectedNodeId: String,
    pendingFocusNodeId: String?,
    bottomClearance: Dp,
    onFocusConsumed: () -> Unit,
    onSelectNode: (SkillTreeNode) -> Unit,
) {
    val semantics = HabitatTheme.colors
    val isDark = semantics.canvas.luminance() < 0.5f
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()

    // Cached drawing primitives — zero per-frame allocations inside Canvas onDraw
    val ringDashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(8f, 10f)) }
    val lockedDashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(10f, 8f)) }
    val reusablePath = remember { Path() }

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
            val clamped = clampedPan(
                (worldWidthPx * 0.5f - cxPx) * nextZoom,
                (worldHeightPx * 0.5f - cyPx) * nextZoom,
                nextZoom,
            )
            scope.launch {
                val dur = if (reduceMotion) 0 else 320
                launch { scaleAnim.animateTo(nextZoom, tween(dur, easing = FastOutSlowInEasing)) }
                launch { panXAnim.animateTo(clamped.x, tween(dur, easing = FastOutSlowInEasing)) }
                launch { panYAnim.animateTo(clamped.y, tween(dur, easing = FastOutSlowInEasing)) }
            }
        }

        fun fitWorld() {
            scope.launch {
                val dur = if (reduceMotion) 0 else 300
                launch { scaleAnim.animateTo(fitZoom, tween(dur, easing = FastOutSlowInEasing)) }
                launch { panXAnim.animateTo(0f, tween(dur, easing = FastOutSlowInEasing)) }
                launch { panYAnim.animateTo(0f, tween(dur, easing = FastOutSlowInEasing)) }
            }
        }

        fun zoomBy(factor: Float) {
            val nextZoom = (scaleAnim.value * factor).coerceIn(MIN_ZOOM, MAX_ZOOM)
            val clamped = clampedPan(panXAnim.value, panYAnim.value, nextZoom)
            scope.launch {
                val dur = if (reduceMotion) 0 else 180
                launch { scaleAnim.animateTo(nextZoom, tween(dur)) }
                launch { panXAnim.animateTo(clamped.x, tween(dur)) }
                launch { panYAnim.animateTo(clamped.y, tween(dur)) }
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
        val selectedAccent = nodesById[selectedNodeId]?.let { branchAccentColor(it.branch) } ?: primaryColor

        val childLock = com.habitat.companion.core.theme.LocalChildGestureLock.current
        androidx.compose.runtime.DisposableEffect(childLock) {
            childLock.acquire()
            onDispose { childLock.release() }
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(fitZoom) {
                    detectTapGestures(
                        onDoubleTap = { focusOnNode("r_core", targetZoom = fitZoom.coerceAtLeast(0.72f)) },
                    )
                }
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
                // Layer 1: Blueprint grid (PAPER) / Constellation stars (Abyssal) + Rings + 4-state DAG Edges
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val center = Offset(size.width * 0.5f, size.height * 0.5f)
                    if (isDark) {
                        val starColor = Color.White.copy(alpha = 0.14f)
                        CONSTELLATION_STARS.forEachIndexed { idx, pt ->
                            drawCircle(
                                color = starColor,
                                radius = if (idx % 3 == 0) 2.2.dp.toPx() else 1.2.dp.toPx(),
                                center = Offset(pt.x * size.width, pt.y * size.height),
                            )
                        }
                    } else {
                        val gridColor = subtleBorder.copy(alpha = 0.30f)
                        val step = 90.dp.toPx()
                        var x = step
                        while (x < size.width) {
                            drawLine(gridColor, Offset(x, 0f), Offset(x, size.height), strokeWidth = 0.75.dp.toPx())
                            x += step
                        }
                        var y = step
                        while (y < size.height) {
                            drawLine(gridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 0.75.dp.toPx())
                            y += step
                        }
                    }

                    // Concentric guide rings
                    listOf(220.dp, 390.dp, 560.dp).forEach { ringRadius ->
                        drawCircle(
                            color = subtleBorder.copy(alpha = if (isDark) 0.50f else 0.70f),
                            radius = ringRadius.toPx(),
                            center = center,
                            style = Stroke(width = 1.25.dp.toPx(), pathEffect = ringDashEffect),
                        )
                    }

                    // Cardinal axis hairline guides removed so no cross-lines ever intersect Root Anchor!

                    // 4-state DAG edges: LOCKED, AVAILABLE, UNLOCKED, HIGHLIGHTED
                    nodes.forEach { targetNode ->
                        val (txDp, tyDp) = worldCenterDpForNode(targetNode)
                        val end = Offset(txDp.toPx(), tyDp.toPx())
                        targetNode.requiresIds.forEach { reqId ->
                            val sourceNode = nodesById[reqId] ?: return@forEach
                            val (sxDp, syDp) = worldCenterDpForNode(sourceNode)
                            val start = Offset(sxDp.toPx(), syDp.toPx())

                            val bothUnlocked = sourceNode.unlocked && targetNode.unlocked
                            val availableEdge = sourceNode.unlocked && !targetNode.unlocked
                            val isChainHighlighted = sourceNode.id in highlightedNodeIds &&
                                targetNode.id in highlightedNodeIds &&
                                selectedNodeId != "r_core"

                            val lineColor = when {
                                isChainHighlighted -> selectedAccent.copy(alpha = 0.96f)
                                bothUnlocked -> positiveColor.copy(alpha = 0.90f)
                                availableEdge -> primaryColor.copy(alpha = 0.85f)
                                else -> subtleBorder.copy(alpha = if (isDark) 0.65f else 0.85f)
                            }
                            val strokeWidth = when {
                                isChainHighlighted -> 3.8.dp.toPx()
                                bothUnlocked -> 3.1.dp.toPx()
                                availableEdge -> 2.3.dp.toPx()
                                else -> 1.6.dp.toPx()
                            }

                            val midX = (start.x + end.x) * 0.5f
                            val midY = (start.y + end.y) * 0.5f
                            val isBridge = targetNode.ring == 4
                            val ctrlX = if (isBridge) midX + (center.x - midX) * 0.24f else midX
                            val ctrlY = if (isBridge) midY + (center.y - midY) * 0.24f else midY

                            reusablePath.reset()
                            reusablePath.moveTo(start.x, start.y)
                            reusablePath.quadraticTo(ctrlX, ctrlY, end.x, end.y)

                            if (bothUnlocked || isChainHighlighted) {
                                drawPath(
                                    path = reusablePath,
                                    color = lineColor.copy(alpha = if (isDark) 0.26f else 0.16f),
                                    style = Stroke(width = 9.dp.toPx(), cap = StrokeCap.Round),
                                )
                            }
                            drawPath(
                                path = reusablePath,
                                color = lineColor,
                                style = Stroke(
                                    width = strokeWidth,
                                    cap = StrokeCap.Round,
                                    pathEffect = if (!bothUnlocked && !availableEdge && !isChainHighlighted) lockedDashEffect else null,
                                ),
                            )
                        }
                    }
                }

                // Layer 2: Cardinal Branch Axis Header Labels on canvas
                BRANCH_AXIS_ANCHORS.forEach { anchor ->
                    val bAccent = branchAccentColor(anchor.branch)
                    val offsetX = with(density) { (anchor.centerX.toPx() - 72.dp.toPx()).roundToInt() }
                    val offsetY = with(density) { (anchor.centerY.toPx() - 14.dp.toPx()).roundToInt() }
                    Box(
                        modifier = Modifier
                            .offset { IntOffset(offsetX, offsetY) }
                            .width(144.dp)
                            .clip(RoundedCornerShape(HabitatTokens.pillCorner))
                            .background(semantics.cardElevated.copy(alpha = 0.86f))
                            .border(0.75.dp, bAccent.copy(alpha = 0.48f), RoundedCornerShape(HabitatTokens.pillCorner))
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = branchLabel(anchor.branch, tone).uppercase(),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = HabitatMono,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.2.sp,
                                fontSize = 10.sp,
                            ),
                            color = bAccent,
                            maxLines = 1,
                        )
                    }
                }

                // Layer 3: Positioned Node Cards with distinct tier shapes & unlock ring-burst
                nodes.forEach { node ->
                    val (cxDp, cyDp) = worldCenterDpForNode(node)
                    val offsetX = with(density) { (cxDp.toPx() - cardWidthPx * 0.5f).roundToInt() }
                    val offsetY = with(density) { (cyDp.toPx() - cardHeightPx * 0.5f).roundToInt() }
                    val visualState = resolveNodeVisualState(node, unlockedIds, availablePoints)
                    val selected = node.id == selectedNodeId
                    val inHighlightChain = selectedNodeId != "r_core" && node.id in highlightedNodeIds
                    val accent = branchAccentColor(node.branch)

                    AspectNodeCard(
                        node = node,
                        tone = tone,
                        visualState = visualState,
                        selected = selected,
                        inHighlightChain = inHighlightChain,
                        accent = accent,
                        detailed = showDetailedLod,
                        reduceMotion = reduceMotion,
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

        // Top-start Zoom Scale Readout Chip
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

        // Bottom-end Floating Zoom / Fit / Center Cluster (high contrast onSurface icons + safe clearance)
        Surface(
            shape = RoundedCornerShape(HabitatTokens.cardCorner),
            color = semantics.cardElevated.copy(alpha = 0.96f),
            border = BorderStroke(0.85.dp, semantics.subtleBorder),
            tonalElevation = 4.dp,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 12.dp, bottom = bottomClearance + 16.dp),
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.padding(4.dp),
            ) {
                val iconTint = MaterialTheme.colorScheme.onSurface
                IconButton(
                    onClick = { zoomBy(1.22f) },
                    modifier = Modifier.testTag("aspect_zoom_in"),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "Zoom in", tint = iconTint, modifier = Modifier.size(20.dp))
                }
                IconButton(
                    onClick = { zoomBy(0.82f) },
                    modifier = Modifier.testTag("aspect_zoom_out"),
                ) {
                    Icon(Icons.Rounded.Remove, contentDescription = "Zoom out", tint = iconTint, modifier = Modifier.size(20.dp))
                }
                IconButton(
                    onClick = { fitWorld() },
                    modifier = Modifier.testTag("aspect_zoom_fit"),
                ) {
                    Icon(Icons.Rounded.FitScreen, contentDescription = "Fit entire tree", tint = iconTint, modifier = Modifier.size(19.dp))
                }
                IconButton(
                    onClick = { focusOnNode("r_core", targetZoom = fitZoom.coerceAtLeast(0.76f)) },
                    modifier = Modifier.testTag("aspect_zoom_reset"),
                ) {
                    Icon(Icons.Rounded.CenterFocusStrong, contentDescription = "Center on Core", tint = iconTint, modifier = Modifier.size(19.dp))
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
    inHighlightChain: Boolean,
    accent: Color,
    detailed: Boolean,
    reduceMotion: Boolean,
    warningColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val semantics = HabitatTheme.colors
    val primary = MaterialTheme.colorScheme.primary
    val shape = tierShapeForRing(node.ring)

    // Subtle unlock ring-burst feedback when a node transitions from locked -> unlocked
    var previouslyUnlocked by remember(node.id) { mutableStateOf(node.unlocked) }
    val burstProgress = remember(node.id) { Animatable(1f) }
    LaunchedEffect(node.unlocked) {
        if (node.unlocked && !previouslyUnlocked && !reduceMotion) {
            burstProgress.snapTo(0f)
            burstProgress.animateTo(1f, tween(520, easing = FastOutSlowInEasing))
        }
        previouslyUnlocked = node.unlocked
    }

    // Strictly opaque card fills guarantee zero DAG edge / ring bleed-through behind labels!
    val bgColor = when (visualState) {
        NodeVisualState.UNLOCKED -> androidx.compose.ui.graphics.lerp(semantics.cardElevated, accent, 0.22f)
        NodeVisualState.AVAILABLE -> semantics.cardElevated
        NodeVisualState.NEEDS_POINTS -> semantics.cardSolid
        NodeVisualState.LOCKED -> semantics.cardSolid
    }
    val borderColor = when {
        selected -> primary
        inHighlightChain -> accent.copy(alpha = 0.88f)
        visualState == NodeVisualState.UNLOCKED -> accent
        visualState == NodeVisualState.AVAILABLE -> primary.copy(alpha = 0.90f)
        visualState == NodeVisualState.NEEDS_POINTS -> warningColor.copy(alpha = 0.78f)
        else -> semantics.subtleBorder.copy(alpha = 0.82f)
    }
    val borderWidth = when {
        selected -> 2.4.dp
        node.ring == 0 || node.ring == 4 || visualState == NodeVisualState.UNLOCKED -> 2.dp
        inHighlightChain -> 1.6.dp
        else -> 1.dp
    }
    val titleColor = if (visualState == NodeVisualState.LOCKED) semantics.mutedCaption else MaterialTheme.colorScheme.onSurface

    Box(modifier = modifier) {
        // Double-bordered inner halo for Ring 0 Starter and Ring 4 Apex Bridge relics
        if (node.ring == 0 || node.ring == 4) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(3.dp)
                    .border(0.75.dp, borderColor.copy(alpha = 0.42f), shape),
            )
        }

        // Unlock burst halo (runs only on transition to unlocked)
        if (burstProgress.value < 1f) {
            val scale = 1f + burstProgress.value * 0.24f
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        alpha = (1f - burstProgress.value) * 0.72f
                    }
                    .border(2.5.dp, accent, shape),
            )
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .alpha(if (visualState == NodeVisualState.LOCKED && !inHighlightChain && !selected) 0.88f else 1f)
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
                                NodeVisualState.LOCKED -> semantics.mutedCaption.copy(alpha = 0.7f)
                            },
                            modifier = Modifier.size(14.dp),
                        )
                        val badge = when {
                            node.unlocked -> "ATTUNED"
                            node.ring == 4 -> "APEX·${node.costPoints}PT"
                            node.ring == 3 -> "KEY·${node.costPoints}PT"
                            else -> "${node.costPoints} PT"
                        }
                        Text(
                            text = badge,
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
                                semantics.mutedCaption.copy(alpha = 0.72f)
                            } else {
                                semantics.mutedCaption
                            },
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            } else {
                // Semantic zoom-out LOD: crisp emblem + short label + status indicator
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
