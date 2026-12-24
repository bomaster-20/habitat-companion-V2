package com.habitat.companion.feature.lockdown

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.habitat.companion.feature.anki.AnkiVerificationSnapshot
import com.habitat.companion.core.theme.HabitatTheme
import com.habitat.companion.feature.settings.walkthroughTarget
import com.habitat.companion.feature.rpg.AspectViewMode
import com.habitat.companion.feature.rpg.BossCategoryTab
import com.habitat.companion.feature.rpg.BossScreen
import com.habitat.companion.feature.rpg.SkillTreeScreen
import com.habitat.companion.ui.components.DotMatrixAnchorRegistry
import com.habitat.companion.ui.state.HabitatUiState
import com.habitat.companion.ui.state.HabitatViewModel
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import com.habitat.companion.core.theme.LocalChildGestureLock
import com.habitat.companion.core.theme.LocalHabitatMotionTuning
import com.habitat.companion.core.theme.effectiveTabTransitionStyle
import com.habitat.companion.core.theme.habitatTabTransition
import com.habitat.companion.core.theme.resolveSpatialSpring
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Top-level sections inside Tab 4 (`More`): Time Bank, Proofs, Skill Tree, and optional Bosses. */
enum class LogHubSection(val label: String) {
    TIME_BANK("Time Bank"),
    PROOFS("Proofs"),
    SKILL_TREE("Skill Tree"),
    CHALLENGES("Challenges"),
}

/** Category filter applied to the Time Bank history list in More → Time Bank. */
enum class LogFilter(val label: String) {
    ALL("All"),
    BUM_TIME("Bum Time"),
    GOLD("Gold"),
    ANKI("Anki"),
    FOCUS("Focus"),
    BOSS("Boss"),
    PROOFS("Proofs"),
}

/**
 * Tab 4 — `More` Hub (`Time Bank | Proofs | Skill Tree` + conditional `Challenges`).
 * Shows real append-only Bum Time history, Camera proof gallery & Anki snapshot,
 * the Skill Tree, and (when `Challenges & Bosses` is enabled in Settings → Customization)
 * weekly Boss encounters.
 */
@Composable
fun LogHubScreen(
    events: List<TimeBankEntry>,
    earnedToday: Int,
    spentToday: Int,
    expiredToday: Int,
    verifiedProofCount: Int,
    ankiLastSnapshot: AnkiVerificationSnapshot?,
    contentBottomPadding: PaddingValues,
    onOpenProofGallery: () -> Unit,
    modifier: Modifier = Modifier,
    state: HabitatUiState? = null,
    viewModel: HabitatViewModel? = null,
    anchorRegistry: DotMatrixAnchorRegistry? = null,
    showBosses: Boolean = false,
    bossCategoryTab: BossCategoryTab = BossCategoryTab.ACTIVE,
    onSelectBossCategory: (BossCategoryTab) -> Unit = {},
    aspectViewMode: AspectViewMode = AspectViewMode.TREE,
    onSelectAspectViewMode: (AspectViewMode) -> Unit = {},
    sectionOrder: List<String> = emptyList(),
    onRestoreBosses: (() -> Unit)? = null,
) {
    val semantics = HabitatTheme.colors
    var section by rememberSaveable { mutableStateOf(LogHubSection.TIME_BANK) }
    var filter by rememberSaveable { mutableStateOf(LogFilter.ALL) }
    var pendingBranchJump by rememberSaveable { mutableStateOf<String?>(null) }

    val availableSections = remember(showBosses, state, viewModel, anchorRegistry, sectionOrder) {
        val base = LogHubSection.entries.filter { tab ->
            when (tab) {
                LogHubSection.SKILL_TREE -> state != null && viewModel != null && anchorRegistry != null
                LogHubSection.CHALLENGES -> showBosses && state != null && viewModel != null && anchorRegistry != null
                else -> true
            }
        }
        if (sectionOrder.isEmpty()) {
            base
        } else {
            val rank = sectionOrder.withIndex().associate { it.value to it.index }
            base.sortedBy { rank[it.name] ?: Int.MAX_VALUE }
        }
    }
    val effectiveSection = if (section in availableSections) section else LogHubSection.TIME_BANK

    val filteredEvents = remember(events, filter) {
        val desc = events.sortedByDescending { it.timestampMs }
        when (filter) {
            LogFilter.ALL -> desc
            LogFilter.BUM_TIME -> desc.filter {
                it.kind == TimeBankEventKind.BUM_TIME_SPENT ||
                    it.kind == TimeBankEventKind.BUM_TIME_EXPIRED ||
                    it.kind == TimeBankEventKind.RE_LOCK_REFUND
            }
            LogFilter.GOLD -> desc.filter { it.goldDelta != 0 || it.kind == TimeBankEventKind.SHOP_PURCHASED }
            LogFilter.ANKI -> desc.filter { it.kind == TimeBankEventKind.ANKI_EARNED }
            LogFilter.FOCUS -> desc.filter { it.kind == TimeBankEventKind.FOCUS_EARNED }
            LogFilter.BOSS -> desc.filter { it.kind == TimeBankEventKind.BOSS_DEFEATED }
            LogFilter.PROOFS -> desc.filter { it.kind == TimeBankEventKind.AI_PROOF_EARNED }
        }
    }

    val timeFmt = remember { DateTimeFormatter.ofPattern("MMM d · HH:mm") }

    Column(modifier = modifier.fillMaxSize().testTag("log_hub_screen")) {
        com.habitat.companion.feature.settings.ContextTipBanner(
            tipId = com.habitat.companion.feature.settings.ContextTipIds.MORE_MODULES,
            text = "Browse your Time Bank log, verified photo proofs, and Skill Tree here. Weekly Bosses can be toggled anytime in Settings.",
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (availableSections.size > 4) Modifier.horizontalScroll(rememberScrollState()) else Modifier)
                .padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            availableSections.forEach { tab ->
                val isSelected = effectiveSection == tab
                val wtMod = when (tab) {
                    LogHubSection.SKILL_TREE -> Modifier.walkthroughTarget(
                        com.habitat.companion.feature.settings.WalkthroughTarget.MORE_SKILL_TREE_ENTRY,
                        cornerRadius = 12.dp,
                        padding = 2.dp,
                    )
                    LogHubSection.CHALLENGES -> Modifier.walkthroughTarget(
                        com.habitat.companion.feature.settings.WalkthroughTarget.MORE_BOSS_OR_RESTORE,
                        cornerRadius = 12.dp,
                        padding = 2.dp,
                    )
                    else -> Modifier
                }
                val tabWeightMod = if (availableSections.size <= 4) wtMod.weight(1f) else wtMod
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f) else semantics.cardElevated,
                    border = BorderStroke(
                        width = if (isSelected) 1.dp else 0.75.dp,
                        color = if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.55f) else semantics.subtleBorder,
                    ),
                    modifier = tabWeightMod
                        .height(48.dp)
                        .testTag("log_hub_tab_${tab.name.lowercase()}"),
                    onClick = { section = tab },
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            ),
                            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }

        val tuning = LocalHabitatMotionTuning.current
        val childLock = LocalChildGestureLock.current
        val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
        val effIdx = availableSections.indexOf(effectiveSection).coerceAtLeast(0)
        val sectionPager = rememberPagerState(initialPage = effIdx, pageCount = { availableSections.size })

        LaunchedEffect(effIdx) {
            if (sectionPager.currentPage != effIdx) {
                if (tuning.effectiveReduceMotion) {
                    sectionPager.scrollToPage(effIdx)
                } else {
                    sectionPager.animateScrollToPage(
                        page = effIdx,
                        animationSpec = resolveSpatialSpring(
                            snappiness = tuning.springSnappiness,
                            speed = tuning.tabSwitchSpeed,
                        ),
                    )
                }
            }
        }
        LaunchedEffect(sectionPager.settledPage) {
            val settled = availableSections.getOrNull(sectionPager.settledPage)
            if (settled != null && settled != section) {
                section = settled
            }
        }

        val effStyle = effectiveTabTransitionStyle(
            requested = tuning.tabTransitionStyle,
            inAppReduceMotion = tuning.reduceMotion,
            osAnimatorScale = tuning.osAnimatorScale,
        )
        HorizontalPager(
            state = sectionPager,
            userScrollEnabled = tuning.swipeSubTabsEnabled && !childLock.isLocked,
            beyondViewportPageCount = 1,
            modifier = Modifier.weight(1f).fillMaxWidth(),
        ) { page ->
            val currentSection = availableSections[page]
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .habitatTabTransition(
                        style = effStyle,
                        pageOffsetProvider = {
                            (sectionPager.currentPage - page) + sectionPager.currentPageOffsetFraction
                        },
                        accentColor = MaterialTheme.colorScheme.primary,
                        isRtl = isRtl,
                        parallaxDepth = tuning.parallaxDepth,
                        tiltIntensity = tuning.tiltIntensity,
                        reduceMotion = tuning.effectiveReduceMotion,
                    ),
            ) {
                when (currentSection) {
            LogHubSection.SKILL_TREE -> {
                if (state != null && viewModel != null && anchorRegistry != null) {
                    SkillTreeScreen(
                        state = state,
                        viewModel = viewModel,
                        anchorRegistry = anchorRegistry,
                        bottomPadding = contentBottomPadding,
                        controlledViewMode = aspectViewMode,
                        onSelectViewMode = onSelectAspectViewMode,
                        initialBranch = pendingBranchJump,
                        onBranchJumpConsumed = { pendingBranchJump = null },
                    )
                }
            }
            LogHubSection.CHALLENGES -> {
                if (showBosses && state != null && viewModel != null && anchorRegistry != null) {
                    BossScreen(
                        state = state,
                        viewModel = viewModel,
                        anchorRegistry = anchorRegistry,
                        bottomPadding = contentBottomPadding,
                        selectedCategory = bossCategoryTab,
                        onSelectCategory = onSelectBossCategory,
                        onOpenAspectBranch = { branch ->
                            pendingBranchJump = branch
                            section = LogHubSection.SKILL_TREE
                        },
                    )
                }
            }
            LogHubSection.PROOFS -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = 4.dp,
                        bottom = contentBottomPadding.calculateBottomPadding() + 16.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    item(key = "camera_proofs_card", contentType = "proof_card") {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = semantics.cardElevated,
                            border = BorderStroke(0.75.dp, semantics.subtleBorder),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(Icons.Rounded.CameraAlt, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    Text(
                                        text = "Camera Photo Proofs",
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    )
                                }
                                Text(
                                    text = "$verifiedProofCount verified proof photo(s) recorded.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = semantics.mutedCaption,
                                )
                                Button(
                                    onClick = onOpenProofGallery,
                                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("log_open_proof_gallery"),
                                ) {
                                    Icon(Icons.Rounded.CameraAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Open Proof Photo Gallery")
                                }
                            }
                        }
                    }

                    item(key = "anki_latest_card", contentType = "proof_card") {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = semantics.cardElevated,
                            border = BorderStroke(0.75.dp, semantics.subtleBorder),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(Icons.AutoMirrored.Rounded.MenuBook, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    Text(
                                        text = "Latest AnkiDroid Check",
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    )
                                }
                                if (ankiLastSnapshot == null) {
                                    Text(
                                        text = "No AnkiDroid verification run yet.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = semantics.mutedCaption,
                                    )
                                } else {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        if (ankiLastSnapshot.verified) {
                                            Icon(Icons.Rounded.CheckCircle, contentDescription = "Verified", tint = semantics.positive, modifier = Modifier.size(16.dp))
                                        }
                                        Text(
                                            text = if (ankiLastSnapshot.verified) "Verified" else "Not verified yet",
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                            color = if (ankiLastSnapshot.verified) semantics.positive else semantics.mutedCaption,
                                        )
                                    }
                                    Text(
                                        text = ankiLastSnapshot.reason,
                                        style = MaterialTheme.typography.bodySmall,
                                    )
                                    Text(
                                        text = "Day ${ankiLastSnapshot.logicalDayKey} · Due ${ankiLastSnapshot.totalDueRemaining} · Reviewed ${ankiLastSnapshot.reviewedToday}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                        color = semantics.mutedCaption,
                                    )
                                }
                            }
                        }
                    }
                }
            }
            LogHubSection.TIME_BANK -> {
                Column(modifier = Modifier.fillMaxSize()) {
                    Spacer(Modifier.height(6.dp))
                    // Summary strip
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        SummaryChip("+${earnedToday}m", "Earned", semantics.positive, Modifier.weight(1f))
                        SummaryChip("-${spentToday}m", "Spent", MaterialTheme.colorScheme.onSurface, Modifier.weight(1f))
                        SummaryChip("${expiredToday}m", "Expired", semantics.mutedCaption, Modifier.weight(1f))
                        SummaryChip("$verifiedProofCount", "Verified", MaterialTheme.colorScheme.primary, Modifier.weight(1f))
                    }

                    // Plain-English filter chips
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        LogFilter.entries.forEach { f ->
                            FilterChip(
                                selected = filter == f,
                                onClick = { filter = f },
                                label = { Text(f.label, maxLines = 1) },
                                modifier = Modifier.height(48.dp),
                            )
                        }
                    }

                    if (filteredEvents.isEmpty()) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .padding(horizontal = 28.dp, vertical = 24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Timer,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                                modifier = Modifier.size(34.dp),
                            )
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = "No Time Bank events yet",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "Finish a Focus block, Anki check, or verified proof photo to start earning Bum Time.",
                                style = MaterialTheme.typography.bodySmall,
                                color = semantics.mutedCaption,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            )
                        }
                    } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            bottom = contentBottomPadding.calculateBottomPadding() + 16.dp,
                        ),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(filteredEvents, key = { it.eventId }, contentType = { "time_bank_entry" }) { entry ->
                            val ts = remember(entry.timestampMs) {
                                timeFmt.format(Instant.ofEpochMilli(entry.timestampMs).atZone(ZoneId.systemDefault()))
                            }
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = semantics.cardElevated,
                                border = BorderStroke(0.75.dp, semantics.subtleBorder),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = entry.label,
                                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = "${entry.kind.displayLabel} · $ts",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = semantics.mutedCaption,
                                        )
                                    }
                                    val deltaLabel = when {
                                        entry.deltaMinutes > 0 -> "+${entry.deltaMinutes}m"
                                        entry.deltaMinutes < 0 -> "${entry.deltaMinutes}m"
                                        else -> "Ended"
                                    }
                                    Text(
                                        text = deltaLabel,
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            fontWeight = FontWeight.Bold,
                                            fontFeatureSettings = "tnum",
                                        ),
                                        color = when {
                                            entry.deltaMinutes > 0 -> semantics.positive
                                            entry.deltaMinutes < 0 -> MaterialTheme.colorScheme.onSurface
                                            else -> semantics.mutedCaption
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        }
        }
        }

        // Entry Point A: Impossible-to-miss 1-tap restore footer when Challenges & Bosses is hidden
        if (!showBosses && onRestoreBosses != null && effectiveSection == LogHubSection.TIME_BANK) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = semantics.cardElevated,
                border = BorderStroke(0.75.dp, semantics.subtleBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .padding(bottom = contentBottomPadding.calculateBottomPadding())
                    .testTag("more_restore_bosses_card"),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(Icons.Rounded.Visibility, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Hidden Modules · Restore",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        )
                        Text(
                            text = "Challenges & 52 Weekly Bosses are hidden. All progress is safe.",
                            style = MaterialTheme.typography.labelSmall,
                            color = semantics.mutedCaption,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    OutlinedButton(
                        onClick = onRestoreBosses,
                        modifier = Modifier.height(48.dp).testTag("more_restore_bosses_button"),
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Add Bosses", maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun SummaryChip(
    value: String,
    label: String,
    tint: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier,
) {
    val semantics = HabitatTheme.colors
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = semantics.cardElevated,
        border = BorderStroke(0.75.dp, semantics.subtleBorder),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontWeight = FontWeight.Bold,
                    fontFeatureSettings = "tnum",
                ),
                color = tint,
                maxLines = 1,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = semantics.mutedCaption,
                maxLines = 1,
            )
        }
    }
}
