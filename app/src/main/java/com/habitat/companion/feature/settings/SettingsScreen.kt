package com.habitat.companion.feature.settings

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.habitat.companion.core.shizuku.ShizukuStatus
import com.habitat.companion.core.diag.HabitatDiag
import com.habitat.companion.core.curbox.SystemApiHub
import com.habitat.companion.core.curbox.SystemApiSnapshot
import com.habitat.companion.core.database.HabitatStyleState
import com.habitat.companion.core.database.HabitatStyleStore
import com.habitat.companion.ui.components.EngravedHairlineDivider
import com.habitat.companion.ui.components.HabitatBrandIcon
import com.habitat.companion.ui.components.HabitatPillButton
import com.habitat.companion.ui.components.HabitatSectionHeader
import com.habitat.companion.ui.components.HabitatSettingRow
import com.habitat.companion.ui.components.HabitatSurfaceCard
import com.habitat.companion.ui.components.HabitatTokens
import com.habitat.companion.ui.components.HeaderUtilityRow
import com.habitat.companion.ui.components.LocalDotMatrixAnchorRegistry
import com.habitat.companion.ui.components.LocalHabitatMonochromeSettingsIcons
import com.habitat.companion.ui.components.NavigationEditor
import com.habitat.companion.ui.components.StatusBadge
import com.habitat.companion.ui.components.dotMatrixAnchorPx
import com.habitat.companion.ui.components.iconForTab
import com.habitat.companion.ui.components.rememberResponsiveMetrics
import com.habitat.companion.ui.components.scaledEngravedHero
import com.habitat.companion.ui.state.CurboxConnectionState
import com.habitat.companion.ui.state.CurboxProfile
import com.habitat.companion.ui.state.CurboxStatusSnapshot
import com.habitat.companion.ui.state.HabitatTabId
import com.habitat.companion.ui.state.HabitatUiState
import com.habitat.companion.ui.state.HabitatViewModel
import com.habitat.companion.ui.state.NavigationConfig
import com.habitat.companion.feature.proofs.ProofGalleryHelpers
import com.habitat.companion.core.theme.HabitatMono
import com.habitat.companion.core.theme.HabitatTheme
import com.habitat.companion.core.theme.WindowSizeTier
import com.habitat.companion.core.theme.copy
import com.habitat.companion.feature.lockdown.LedgerInspectorBody

/** Top-level segmented inner tabs kept for compatibility with MainActivity deep links. */
enum class SettingsInnerTab(val label: String) {
    GENERAL("General"),
    CUSTOMIZATION("Customization"),
}

/**
 * Ground-up **Master-Detail Settings Hub**:
 * - `COMPACT` phones: calm 5-category landing dashboard → crisp `← Back` drill-down sub-screens.
 * - `EXPANDED` tablets (`>= 600.dp` Honor Pad 10): persistent left master pane (~36%) and right detail pane (~64%).
 */
@Composable
fun SettingsScreen(
    state: HabitatUiState,
    viewModel: HabitatViewModel,
    listState: LazyListState,
    windowSizeTier: WindowSizeTier,
    contentBottomPadding: PaddingValues,
    onJumpToTab: (HabitatTabId) -> Unit,
    selectedInnerTab: SettingsInnerTab,
    onSelectInnerTab: (SettingsInnerTab) -> Unit,
    styleStore: HabitatStyleStore,
    styleState: HabitatStyleState,
    onReplayWalkthrough: () -> Unit = { viewModel.setShowOnboardingPreview(true) },
    modifier: Modifier = Modifier,
    @Suppress("UNUSED_PARAMETER") customHubSection: CustomizationHubSection? = null,
    @Suppress("UNUSED_PARAMETER") onSelectCustomHubSection: ((CustomizationHubSection) -> Unit)? = null,
    @Suppress("UNUSED_PARAMETER") atmosphericExpanded: Boolean? = null,
    @Suppress("UNUSED_PARAMETER") onToggleAtmosphericExpanded: ((Boolean) -> Unit)? = null,
    walkthroughRequesters: Map<String, BringIntoViewRequester> = emptyMap(),
    systemApiSnapshot: SystemApiSnapshot = SystemApiSnapshot(),
    onRequestCurboxApproval: () -> Unit = {},
    onOpenCurboxSettings: () -> Unit = {},
    onGrantShizuku: () -> Unit = {},
    onOpenShizuku: () -> Unit = {},
    layoutState: LayoutOrderState = LayoutOrderState.default(),
    onMoveTab: (String, Int) -> Unit = { _, _ -> },
    onToggleTabVisible: (String) -> Unit = {},
    onMoveMoreSection: (String, Int) -> Unit = { _, _ -> },
    onResetLayout: () -> Unit = {},
    onRestoreBossesEverywhere: () -> Unit = {},
    curboxBlockGroups: List<com.habitat.companion.core.curbox.CurboxClient.BlockGroup> = emptyList(),
    curboxGroupMap: com.habitat.companion.core.sync.LocalCurboxGroupMap = com.habitat.companion.core.sync.LocalCurboxGroupMap(),
    curboxExpectLocked: Boolean = true,
    syncHealthOk: Boolean = false,
    ankiReady: Boolean = false,
    syncAppearancePrefsEnabled: Boolean = true,
    onToggleSyncAppearancePrefs: (Boolean) -> Unit = {},
    onLaunchTour: (WalkthroughTourKind) -> Unit = { onReplayWalkthrough() },
    onApplyAppIcon: (com.habitat.companion.ui.state.BrandIconVariant) -> Unit = { viewModel.setSelectedIconVariant(it) },
    requestedCategory: SettingsCategory? = null,
    onConsumeRequestedCategory: () -> Unit = {},
    onSaveCurboxGroupMapping: (com.habitat.companion.core.sync.LogicalLockTier, String) -> Unit = { _, _ -> },
    onReSyncCurbox: () -> Unit = {},
    onRunCurboxTestLock: (String) -> Unit = {},
    onReleaseCurboxTestLock: (String) -> Unit = {},
    lockdownRulesContent: (@Composable () -> Unit)? = null,
) {
    val semantics = HabitatTheme.colors
    val context = LocalContext.current
    val curboxStatus by viewModel.curboxStatus.collectAsStateWithLifecycle()
    val ledgerSha256 by viewModel.ledgerSha256.collectAsStateWithLifecycle()

    var showDiag by remember { mutableStateOf(false) }
    var showClearSandboxConfirm by remember { mutableStateOf(false) }
    var showBreakGlassConfirm by remember { mutableStateOf(false) }
    var settingsSearch by rememberSaveable { mutableStateOf("") }
    var showThemeBrowser by rememberSaveable { mutableStateOf(false) }
    var showHelpToursDialog by rememberSaveable { mutableStateOf(false) }
    var advancedLockOpen by rememberSaveable { mutableStateOf(false) }
    var advancedDiagOpen by rememberSaveable { mutableStateOf(false) }

    val isWide = windowSizeTier == WindowSizeTier.EXPANDED
    var selectedCategoryName by rememberSaveable {
        mutableStateOf<String?>(
            when {
                selectedInnerTab == SettingsInnerTab.CUSTOMIZATION -> SettingsCategory.APPEARANCE.name
                isWide -> SettingsCategory.APPEARANCE.name
                else -> null
            },
        )
    }
    val selectedCategory = selectedCategoryName?.let { name ->
        SettingsCategory.entries.firstOrNull { it.name == name }
    }

    LaunchedEffect(selectedInnerTab) {
        if (selectedInnerTab == SettingsInnerTab.CUSTOMIZATION) {
            selectedCategoryName = SettingsCategory.APPEARANCE.name
        }
    }
    LaunchedEffect(requestedCategory) {
        if (requestedCategory != null) {
            selectedCategoryName = requestedCategory.name
            onConsumeRequestedCategory()
        }
    }

    val openCategory: (SettingsCategory) -> Unit = { cat ->
        selectedCategoryName = cat.name
        onSelectInnerTab(
            if (cat == SettingsCategory.APPEARANCE) SettingsInnerTab.CUSTOMIZATION else SettingsInnerTab.GENERAL,
        )
    }

    if (!isWide && selectedCategory != null) {
        BackHandler {
            selectedCategoryName = null
            onSelectInnerTab(SettingsInnerTab.GENERAL)
        }
    }

    val healthChips = remember(
        systemApiSnapshot.fsmState,
        state.shizukuGranted,
        syncHealthOk,
        state.geminiKeyConfigured,
        ankiReady,
    ) {
        listOf(
            SettingsHealthChip(
                label = "Curbox",
                status = if (systemApiSnapshot.fsmState == com.habitat.companion.core.curbox.CurboxFsmState.READY) HealthDotState.OK else HealthDotState.WARN,
                onClick = { openCategory(SettingsCategory.LOCKDOWN_CURBOX) },
            ),
            SettingsHealthChip(
                label = "Shizuku",
                status = if (state.shizukuGranted) HealthDotState.OK else HealthDotState.WARN,
                onClick = { openCategory(SettingsCategory.STUDY_TASKS_AI) },
            ),
            SettingsHealthChip(
                label = "Sync",
                status = if (syncHealthOk) HealthDotState.OK else HealthDotState.WARN,
                onClick = { openCategory(SettingsCategory.DEVICES_SYNC) },
            ),
            SettingsHealthChip(
                label = "Gemini",
                status = if (state.geminiKeyConfigured) HealthDotState.OK else HealthDotState.WARN,
                onClick = { openCategory(SettingsCategory.STUDY_TASKS_AI) },
            ),
            SettingsHealthChip(
                label = "Anki",
                status = if (ankiReady) HealthDotState.OK else HealthDotState.WARN,
                onClick = { openCategory(SettingsCategory.STUDY_TASKS_AI) },
            ),
        )
    }

    val curboxMappedCount = remember(curboxGroupMap) {
        curboxGroupMap.mappings.values.count { it.hasAnyGroup() }
    }

    val summaries = remember(
        state.bumTimeShowArt,
        state.motionCalibration,
        state.themePreset,
        styleState.challengesAndBossesEnabled,
        systemApiSnapshot.fsmState,
        curboxMappedCount,
        syncHealthOk,
        ankiReady,
        state.geminiKeyConfigured,
        syncAppearancePrefsEnabled,
        state.showHintsAndTips,
    ) {
        SettingsCategory.entries.associateWith { cat ->
            SettingsSearchIndex.liveSummary(
                category = cat,
                state = state,
                challengesAndBossesEnabled = styleState.challengesAndBossesEnabled,
                curboxFsmState = systemApiSnapshot.fsmState,
                curboxMappedCount = curboxMappedCount,
                syncHealthOk = syncHealthOk,
                ankiReady = ankiReady,
                syncAppearancePrefsEnabled = syncAppearancePrefsEnabled,
            )
        }
    }

    val isDarkPolarity = androidx.compose.foundation.isSystemInDarkTheme().let { sys ->
        when (state.polarity) {
            com.habitat.companion.core.theme.ThemePolarity.DARK -> true
            com.habitat.companion.core.theme.ThemePolarity.LIGHT -> false
            com.habitat.companion.core.theme.ThemePolarity.AUTO -> sys
        }
    }

    val appVersionName = remember(context) {
        runCatching {
            val pm = context.packageManager
            @Suppress("DEPRECATION")
            pm.getPackageInfo(context.packageName, 0).versionName ?: "1.0"
        }.getOrDefault("1.0")
    }

    LaunchedEffect(Unit) {
        viewModel.refreshLedgerChecksum()
    }

    val renderDetail: @Composable (SettingsCategory, Boolean) -> Unit = { category, showBack ->
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SettingsSubscreenHeader(
                category = category,
                showBackButton = showBack,
                onBack = {
                    selectedCategoryName = null
                    onSelectInnerTab(SettingsInnerTab.GENERAL)
                },
            )
            when (category) {
                SettingsCategory.APPEARANCE -> {
                    AppearanceAndFeelStudio(
                        state = state,
                        viewModel = viewModel,
                        styleStore = styleStore,
                        styleState = styleState,
                        isDark = isDarkPolarity,
                        syncAppearancePrefsEnabled = syncAppearancePrefsEnabled,
                        onToggleSyncAppearancePrefs = onToggleSyncAppearancePrefs,
                        onToggleChallengesAndBosses = { enabled ->
                            if (enabled) {
                                onRestoreBossesEverywhere()
                            } else {
                                ModuleVisibilityCoordinator.hideBossesCleanly(
                                    setGlobalEnabled = { styleStore.setChallengesAndBossesEnabled(it) },
                                    setHomeBossCard = { viewModel.setShowBossCardOnHome(it) },
                                )
                            }
                        },
                        onOpenBossCodex = {
                            onRestoreBossesEverywhere()
                            onJumpToTab(HabitatTabId.LEDGER)
                        },
                        onOpenThemeBrowser = { showThemeBrowser = true },
                        onApplyAppIcon = onApplyAppIcon,
                    )
                }

                SettingsCategory.LOCKDOWN_CURBOX -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .walkthroughTarget(WalkthroughTarget.CURBOX_WIZARD, cornerRadius = 20.dp),
                    ) {
                        CurboxSetupWizardAndInspector(
                            fsmState = systemApiSnapshot.fsmState,
                            installedPackage = curboxBlockGroups.firstOrNull()?.let { "curbox" },
                            blockGroups = curboxBlockGroups,
                            groupMap = curboxGroupMap,
                            expectLocked = curboxExpectLocked,
                            shizukuReady = state.shizukuGranted,
                            onRequestPermission = onRequestCurboxApproval,
                            onReSyncNow = onReSyncCurbox,
                            onSaveGroupMapping = onSaveCurboxGroupMapping,
                            onRunTestLock = onRunCurboxTestLock,
                            onReleaseTestLock = onReleaseCurboxTestLock,
                        )
                    }
                    if (lockdownRulesContent != null) {
                        lockdownRulesContent()
                    }
                    SettingsAdvancedAccordion(
                        title = "Advanced Protection & Overrides",
                        expanded = advancedLockOpen,
                        onToggle = { advancedLockOpen = !advancedLockOpen },
                    ) {
                        FocusProtectionSection(
                            state = state,
                            curboxStatus = curboxStatus,
                            systemApiSnapshot = systemApiSnapshot,
                            viewModel = viewModel,
                            walkthroughRequesters = walkthroughRequesters,
                            onRequestCurboxApproval = onRequestCurboxApproval,
                            onOpenCurboxSettings = onOpenCurboxSettings,
                            onGrantShizuku = onGrantShizuku,
                            onOpenShizuku = onOpenShizuku,
                        )
                    }
                }

                SettingsCategory.STUDY_TASKS_AI -> {
                    PermissionsIntegrationsSection(
                        state = state,
                        viewModel = viewModel,
                        walkthroughRequesters = walkthroughRequesters,
                    )
                    if (lockdownRulesContent != null) {
                        lockdownRulesContent()
                    }
                }

                SettingsCategory.DEVICES_SYNC -> {
                    HabitatSurfaceCard(elevated = false) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Sync theme across devices",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                )
                                Text(
                                    text = "Curbox group IDs stay strictly per-device.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = semantics.mutedCaption,
                                )
                            }
                            SettingInfoButton(hintId = SettingHintCatalog.ID_THEME_SYNC)
                            androidx.compose.material3.Switch(
                                checked = syncAppearancePrefsEnabled,
                                onCheckedChange = onToggleSyncAppearancePrefs,
                            )
                        }
                    }
                    DataLedgerBackupSection(
                        state = state,
                        ledgerSha256 = ledgerSha256,
                        viewModel = viewModel,
                        walkthroughRequesters = walkthroughRequesters,
                    )
                }

                SettingsCategory.LAYOUT_HELP_TOOLS -> {
                    // Hints & Tips toggle + Reset
                    HabitatSurfaceCard(elevated = false) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Show Hints & Tips",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    )
                                    Text(
                                        text = if (state.showHintsAndTips) "Context banners visible across tabs" else "Hidden for minimal workspace",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = semantics.mutedCaption,
                                    )
                                }
                                androidx.compose.material3.Switch(
                                    checked = state.showHintsAndTips,
                                    onCheckedChange = { viewModel.setShowHintsAndTips(it) },
                                    modifier = Modifier.testTag("toggle_show_hints"),
                                )
                            }
                            TextButton(
                                onClick = {
                                    viewModel.resetDismissedTips()
                                    viewModel.emitSnackbar("All context tips restored.")
                                },
                                modifier = Modifier.height(48.dp).testTag("settings_reset_tips_button"),
                            ) {
                                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Reset Dismissed Tips")
                            }
                        }
                    }

                    // Walkthrough Tours card (Quick Start + 3 Mini-Tours)
                    HabitatSurfaceCard(elevated = false) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Guided Walkthrough Tours",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            )
                            WalkthroughTourKind.entries.forEach { tour ->
                                HabitatSettingRow(
                                    title = "${tour.title} (${tour.durationLabel})",
                                    subtitle = tour.subtitle,
                                    leadingIcon = Icons.Rounded.Explore,
                                    trailing = {
                                        Icon(Icons.Rounded.ChevronRight, contentDescription = "Start ${tour.title}", tint = semantics.mutedCaption)
                                    },
                                    onClick = { onLaunchTour(tour) },
                                    modifier = Modifier.testTag("launch_tour_${tour.name.lowercase()}"),
                                )
                            }
                        }
                    }

                    // Reorderable Layout & Entry Point C Boss Re-Add
                    LayoutReorderSettingsSection(
                        layoutState = layoutState,
                        challengesAndBossesEnabled = styleState.challengesAndBossesEnabled,
                        showBossCardOnHome = state.showBossCardOnHome,
                        onMoveTab = onMoveTab,
                        onToggleTabVisible = onToggleTabVisible,
                        onMoveMoreSection = onMoveMoreSection,
                        onRestoreBossesEverywhere = onRestoreBossesEverywhere,
                        onResetLayout = onResetLayout,
                    )

                    SettingsAdvancedAccordion(
                        title = "Advanced Tools & Diagnostics",
                        expanded = advancedDiagOpen,
                        onToggle = { advancedDiagOpen = !advancedDiagOpen },
                    ) {
                        SandboxDangerDiagnosticsSection(
                            state = state,
                            curboxStatus = curboxStatus,
                            appVersionName = appVersionName,
                            showDiag = showDiag,
                            onToggleDiag = { showDiag = !showDiag },
                            onRequestClearSandbox = { showClearSandboxConfirm = true },
                            onRequestBreakGlass = { showBreakGlassConfirm = true },
                            walkthroughRequesters = walkthroughRequesters,
                        )
                    }
                }
            }
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .testTag("curbox_screen"),
        contentAlignment = Alignment.TopCenter,
    ) {
        val metrics = rememberResponsiveMetrics(maxWidthDp = maxWidth)
        val hPad = if (isWide) HabitatTokens.pageHorizontalExpanded else metrics.horizontalPadding

        CompositionLocalProvider(
            LocalHabitatMonochromeSettingsIcons provides state.monochromeSettingsIcons,
        ) {
            if (isWide) {
                // EXPANDED Honor Pad 10: persistent Left Master (~36%) + Right Detail (~64%)
                val activeCat = selectedCategory ?: SettingsCategory.APPEARANCE
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 1160.dp)
                        .padding(horizontal = hPad),
                    horizontalArrangement = Arrangement.spacedBy(20.dp),
                ) {
                    LazyColumn(
                        modifier = Modifier.weight(0.36f).fillMaxSize(),
                        contentPadding = PaddingValues(
                            top = 12.dp,
                            bottom = contentBottomPadding.calculateBottomPadding() + 28.dp,
                        ),
                    ) {
                        item(key = "settings_master_pane") {
                            SettingsLandingMasterPane(
                                searchQuery = settingsSearch,
                                onSearchChange = { settingsSearch = it },
                                healthChips = healthChips,
                                selectedCategory = activeCat,
                                summaries = summaries,
                                showHintsAndTips = state.showHintsAndTips,
                                dismissedTips = state.dismissedTips,
                                onDismissTip = { viewModel.dismissTip(it) },
                                onSelectCategory = openCategory,
                                onOpenHelpTours = { showHelpToursDialog = true },
                                onReplayQuickStart = { onLaunchTour(WalkthroughTourKind.QUICK_START) },
                                onResetTips = {
                                    viewModel.resetDismissedTips()
                                    viewModel.emitSnackbar("All context tips restored.")
                                },
                            )
                        }
                    }
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.weight(0.64f).fillMaxSize(),
                        contentPadding = PaddingValues(
                            top = 12.dp,
                            bottom = contentBottomPadding.calculateBottomPadding() + 28.dp,
                        ),
                    ) {
                        item(key = "settings_detail_pane_${activeCat.name}") {
                            renderDetail(activeCat, false)
                        }
                    }
                }
            } else {
                // COMPACT Phone: crisp landing hub → drill-down sub-screen
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize().widthIn(max = HabitatTokens.maxSingleColumnWidth),
                    contentPadding = PaddingValues(
                        start = hPad,
                        end = hPad,
                        top = 10.dp,
                        bottom = contentBottomPadding.calculateBottomPadding() + 28.dp,
                    ),
                ) {
                    item(key = "settings_compact_${selectedCategory?.name ?: "LANDING"}") {
                        AnimatedContent(
                            targetState = selectedCategory,
                            transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) },
                            label = "settings_drilldown",
                        ) { cat ->
                            if (cat == null) {
                                SettingsLandingMasterPane(
                                    searchQuery = settingsSearch,
                                    onSearchChange = { settingsSearch = it },
                                    healthChips = healthChips,
                                    selectedCategory = null,
                                    summaries = summaries,
                                    showHintsAndTips = state.showHintsAndTips,
                                    dismissedTips = state.dismissedTips,
                                    onDismissTip = { viewModel.dismissTip(it) },
                                    onSelectCategory = openCategory,
                                    onOpenHelpTours = { showHelpToursDialog = true },
                                    onReplayQuickStart = { onLaunchTour(WalkthroughTourKind.QUICK_START) },
                                    onResetTips = {
                                        viewModel.resetDismissedTips()
                                        viewModel.emitSnackbar("All context tips restored.")
                                    },
                                )
                            } else {
                                renderDetail(cat, true)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showThemeBrowser) {
        ThemeCatalogBrowserSheet(
            state = state,
            viewModel = viewModel,
            onDismiss = { showThemeBrowser = false },
        )
    }

    if (showHelpToursDialog) {
        AlertDialog(
            onDismissRequest = { showHelpToursDialog = false },
            containerColor = semantics.sheetContainer,
            title = { Text("Walkthrough Tours & Tips", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    WalkthroughTourKind.entries.forEach { tour ->
                        HabitatSettingRow(
                            title = "${tour.title} (${tour.durationLabel})",
                            subtitle = tour.subtitle,
                            leadingIcon = Icons.Rounded.Explore,
                            onClick = {
                                showHelpToursDialog = false
                                onLaunchTour(tour)
                            },
                        )
                    }
                    TextButton(
                        onClick = {
                            viewModel.resetDismissedTips()
                            viewModel.emitSnackbar("All context tips restored.")
                            showHelpToursDialog = false
                        },
                        modifier = Modifier.height(48.dp),
                    ) {
                        Text("Reset Dismissed Tips")
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showHelpToursDialog = false }, modifier = Modifier.height(48.dp)) {
                    Text("Close")
                }
            },
        )
    }

    if (showClearSandboxConfirm) {
        AlertDialog(
            onDismissRequest = { showClearSandboxConfirm = false },
            containerColor = semantics.sheetContainer,
            title = {
                Text(
                    text = "Clear Sandbox Events?",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
            },
            text = {
                Text(
                    text = "Removes synthetic sandbox entries from the local database and ledger view. Break-glass safety audit logs and real focus history are permanently protected.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = semantics.mutedCaption,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.clearSandboxRows()
                        showClearSandboxConfirm = false
                    },
                    modifier = Modifier.testTag("confirm_clear_sandbox_button"),
                ) {
                    Text("Clear Sandbox", color = semantics.danger, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearSandboxConfirm = false }) {
                    Text("Cancel", color = MaterialTheme.colorScheme.onSurface)
                }
            },
        )
    }

    if (showBreakGlassConfirm) {
        AlertDialog(
            onDismissRequest = { showBreakGlassConfirm = false },
            containerColor = semantics.sheetContainer,
            icon = {
                Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = semantics.warning)
            },
            title = {
                Text(
                    text = "Request Break-Glass Override?",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
            },
            text = {
                Text(
                    text = "Temporarily lifts focus enforcement for emergencies. This event is permanently logged in the append-only ledger and cannot be erased by sandbox cleanup.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = semantics.mutedCaption,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.triggerBreakGlass()
                        showBreakGlassConfirm = false
                    },
                ) {
                    Text("Trigger Override", color = semantics.warning, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showBreakGlassConfirm = false }) {
                    Text("Cancel", color = MaterialTheme.colorScheme.onSurface)
                }
            },
        )
    }
}

@Composable
private fun SettingsInnerTabBar(
    selected: SettingsInnerTab,
    onSelect: (SettingsInnerTab) -> Unit,
) {
    val semantics = HabitatTheme.colors
    val containerShape = RoundedCornerShape(HabitatTokens.controlCorner)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(containerShape)
            .background(semantics.cardSolid)
            .border(0.75.dp, semantics.subtleBorder, containerShape)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        SettingsInnerTab.entries.forEach { tab ->
            val active = tab == selected
            val tag = "settings_tab_${tab.name.lowercase()}"
            val icon = if (tab == SettingsInnerTab.GENERAL) Icons.Rounded.Tune else Icons.Rounded.Palette
            Row(
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .walkthroughTarget(tag, cornerRadius = 10.dp, padding = 3.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(if (active) MaterialTheme.colorScheme.primary else Color.Transparent)
                    .clickable { onSelect(tab) }
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .testTag(tag),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (active) MaterialTheme.colorScheme.onPrimary else semantics.mutedCaption,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = tab.label,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                    ),
                    color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FocusProtectionSection(
    state: HabitatUiState,
    curboxStatus: CurboxStatusSnapshot,
    systemApiSnapshot: SystemApiSnapshot,
    viewModel: HabitatViewModel,
    walkthroughRequesters: Map<String, BringIntoViewRequester> = emptyMap(),
    onRequestCurboxApproval: () -> Unit = {},
    onOpenCurboxSettings: () -> Unit = {},
    onGrantShizuku: () -> Unit = {},
    onOpenShizuku: () -> Unit = {},
) {
    val semantics = HabitatTheme.colors
    val context = LocalContext.current
    val anchorRegistry = LocalDotMatrixAnchorRegistry.current
    val density = LocalDensity.current
    val cornerPx = with(density) { 16.dp.toPx() }
    var showInlineDiag by remember { mutableStateOf(false) }

    val statusColor = when {
        curboxStatus.isBinding -> semantics.warning
        curboxStatus.connectionState == CurboxConnectionState.CONNECTED_V7 -> semantics.positive
        curboxStatus.connectionState == CurboxConnectionState.PERMISSION_NEEDED -> semantics.warning
        else -> semantics.danger
    }
    val guidanceText = when {
        curboxStatus.isBinding -> "Binding to Curbox over local IPC (5s hard timeout)…"
        !curboxStatus.errorMessage.isNullOrBlank() -> curboxStatus.errorMessage
        curboxStatus.connectionState == CurboxConnectionState.CONNECTED_V7 ->
            "Local Curbox IPC is active. Focus locks and passes communicate directly on-device."
        curboxStatus.connectionState == CurboxConnectionState.PERMISSION_NEEDED ->
            "Curbox responded, but Habitat Companion needs API approval. Tap Request Approval below."
        else ->
            "Curbox is offline. Ensure Curbox is installed and API access is enabled, then tap Re-check."
    }
    val sz = systemApiSnapshot.shizukuSnapshot
    val szStatusLabel = SystemApiHub.humanShizukuMessage(systemApiSnapshot)
    val szColor = when (sz.status) {
        ShizukuStatus.READY -> semantics.positive
        ShizukuStatus.NEEDS_PERMISSION, ShizukuStatus.DENIED_OPEN_SHIZUKU -> semantics.warning
        ShizukuStatus.STOPPED, ShizukuStatus.NOT_INSTALLED -> semantics.mutedCaption
    }

    Column(
        modifier = Modifier
            .then(walkthroughRequesters["settings_curbox_card"]?.let { Modifier.bringIntoViewRequester(it) } ?: Modifier)
            .walkthroughTarget("settings_curbox_card", cornerRadius = 18.dp, padding = 4.dp),
        verticalArrangement = Arrangement.spacedBy(HabitatTokens.cardGap),
    ) {
        HabitatSectionHeader(title = "Focus Protection & Curbox")

        HabitatSurfaceCard(elevated = true, borderTint = statusColor.copy(alpha = 0.42f)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                HabitatBrandIcon(variant = state.selectedIconVariant, size = 40.dp)
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = if (curboxStatus.isBinding) "Binding Curbox…" else curboxStatus.connectionState.label,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = statusColor,
                    )
                    Text(
                        text = curboxStatus.statusDetail.ifBlank {
                            if (curboxStatus.apiVersion > 0) "API v${curboxStatus.apiVersion}" else "Curbox offline"
                        },
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = HabitatMono),
                        color = semantics.mutedCaption,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (curboxStatus.isBinding) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                        color = statusColor,
                    )
                } else {
                    StatusBadge(
                        label = if (curboxStatus.apiVersion > 0) "API v${curboxStatus.apiVersion}" else "Offline",
                        containerColor = statusColor.copy(alpha = 0.16f),
                        contentColor = statusColor,
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(semantics.canvas.copy(alpha = 0.5f))
                    .dotMatrixAnchorPx(HabitatTabId.SETTINGS, anchorRegistry, cornerPx)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = "CURBOX: ${curboxStatus.connectionState.label} · PROFILE ${curboxStatus.activeProfile.label.uppercase()}",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = HabitatMono),
                    color = semantics.mutedCaption,
                )
                Text(
                    text = "SHIZUKU: $szStatusLabel",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = HabitatMono),
                    color = szColor,
                )
                if (!systemApiSnapshot.flavorNotice.isNullOrBlank()) {
                    Text(
                        text = systemApiSnapshot.flavorNotice,
                        style = MaterialTheme.typography.labelSmall,
                        color = semantics.mutedCaption,
                    )
                }
            }

            Text(
                text = guidanceText,
                style = MaterialTheme.typography.bodySmall,
                color = if (!curboxStatus.errorMessage.isNullOrBlank()) semantics.danger else semantics.mutedCaption,
            )

            // Explicit approval action launched via Activity Result (supplies real callingPackage)
            if (curboxStatus.connectionState == CurboxConnectionState.PERMISSION_NEEDED) {
                HabitatPillButton(
                    onClick = onRequestCurboxApproval,
                    containerColor = semantics.warning.copy(alpha = 0.2f),
                    contentColor = semantics.warning,
                    minHeight = HabitatTokens.minTouchTarget,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_open_curbox_api_button"),
                ) {
                    Icon(Icons.Rounded.LockOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Request Approval", maxLines = 1, softWrap = false)
                }
            }

            // Primary Re-check action
            HabitatPillButton(
                onClick = { viewModel.reconnectCurbox() },
                enabled = true,
                minHeight = HabitatTokens.minTouchTarget,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_curbox_reconnect_button"),
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(if (curboxStatus.isBinding) "Re-checking…" else "Re-check", maxLines = 1, softWrap = false)
            }

            // Secondary Recovery & Diagnostic Actions Row (non-overlapping FlowRow, >=48dp touch targets)
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                HabitatPillButton(
                    onClick = { viewModel.runCurboxTestPing() },
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    minHeight = HabitatTokens.minTouchTarget,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier.testTag("settings_curbox_test_ping_button"),
                ) {
                    Icon(Icons.Rounded.Terminal, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Run Test Ping", maxLines = 1, softWrap = false)
                }
                HabitatPillButton(
                    onClick = onOpenCurboxSettings,
                    containerColor = semantics.cardHighest,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    minHeight = HabitatTokens.minTouchTarget,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier.testTag("settings_open_curbox_button"),
                ) {
                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Open Curbox API Settings", maxLines = 1, softWrap = false)
                }
                if (sz.status == ShizukuStatus.NEEDS_PERMISSION) {
                    HabitatPillButton(
                        onClick = onGrantShizuku,
                        containerColor = semantics.warning.copy(alpha = 0.2f),
                        contentColor = semantics.warning,
                        minHeight = HabitatTokens.minTouchTarget,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier.testTag("settings_grant_shizuku_button"),
                    ) {
                        Icon(Icons.Rounded.LockOpen, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Grant Shizuku", maxLines = 1, softWrap = false)
                    }
                }
                if (sz.packageInstalled) {
                    HabitatPillButton(
                        onClick = onOpenShizuku,
                        containerColor = semantics.cardHighest,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        minHeight = HabitatTokens.minTouchTarget,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier.testTag("settings_open_shizuku_button"),
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Open Shizuku", maxLines = 1, softWrap = false)
                    }
                }
                HabitatPillButton(
                    onClick = { showInlineDiag = !showInlineDiag },
                    containerColor = if (showInlineDiag) MaterialTheme.colorScheme.primaryContainer else semantics.cardHighest,
                    contentColor = if (showInlineDiag) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                    minHeight = HabitatTokens.minTouchTarget,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier.testTag("settings_curbox_diag_toggle"),
                ) {
                    Icon(Icons.Rounded.Terminal, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(if (showInlineDiag) "Hide Diag" else "Diag", maxLines = 1, softWrap = false)
                }
            }

            // Live Test Ping Output Card
            val lastPing = curboxStatus.lastPingResult ?: state.lastCurboxPing
            if (lastPing != null) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(HabitatTokens.controlCorner))
                        .background(semantics.canvas)
                        .border(
                            0.75.dp,
                            if (lastPing.succeeded) semantics.positive.copy(alpha = 0.45f) else semantics.warning.copy(alpha = 0.45f),
                            RoundedCornerShape(HabitatTokens.controlCorner),
                        )
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = "LAST PING (${lastPing.timestampLabel}) · ${if (lastPing.succeeded) "OK" else "FAIL"}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = HabitatMono, fontWeight = FontWeight.Bold),
                        color = if (lastPing.succeeded) semantics.positive else semantics.warning,
                    )
                    Text(
                        text = lastPing.summary,
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = HabitatMono),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    if (lastPing.rawDetails.isNotBlank()) {
                        Text(
                            text = lastPing.rawDetails,
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = HabitatMono),
                            color = semantics.mutedCaption,
                        )
                    }
                }
            }

            if (showInlineDiag) {
                val recentBindLines = state.diagLogs
                    .filter { it.contains("[BIND]") || it.contains("[PUSH]") || it.contains("[CMD]") || it.contains("[VERIFY]") }
                    .ifEmpty { state.diagLogs }
                    .take(8)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(HabitatTokens.controlCorner))
                        .background(semantics.canvas)
                        .border(0.75.dp, semantics.subtleBorder, RoundedCornerShape(HabitatTokens.controlCorner))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "LAST ${recentBindLines.size} BIND/IPC LINES",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = HabitatMono, fontWeight = FontWeight.Bold),
                            color = semantics.mutedCaption,
                        )
                        TextButton(
                            onClick = {
                                val text = HabitatDiag.dumpText().ifBlank { "No diagnostics recorded." }
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                cm?.setPrimaryClip(ClipData.newPlainText("Habitat Diagnostics", text))
                                Toast.makeText(context, "Diagnostics copied", Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("settings_curbox_copy_diag_button"),
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Copy", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold))
                        }
                    }
                    if (recentBindLines.isEmpty()) {
                        Text(
                            text = "No bind/IPC log entries yet. Tap Retry Bind above.",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = HabitatMono),
                            color = semantics.mutedCaption,
                        )
                    } else {
                        recentBindLines.forEach { line ->
                            Text(
                                text = line,
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = HabitatMono),
                                color = semantics.mutedCaption,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }

        HabitatSurfaceCard(elevated = false) {
            Text(
                text = "PREFERRED CURBOX PROFILE",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = HabitatMono, fontWeight = FontWeight.Bold),
                color = semantics.mutedCaption,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CurboxProfile.entries.forEach { profile ->
                    val active = state.activeCurboxProfile == profile
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(HabitatTokens.controlCorner))
                            .background(if (active) MaterialTheme.colorScheme.primary else semantics.cardHighest)
                            .clickable { viewModel.setActiveCurboxProfile(profile) }
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = profile.label,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                            ),
                            color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            Text(
                text = "Saved locally in habitat_curbox_prefs until Curbox exposes a remote profile setter.",
                style = MaterialTheme.typography.bodySmall,
                color = semantics.mutedCaption,
            )
        }

        HabitatSurfaceCard(elevated = false, borderTint = semantics.positive.copy(alpha = 0.35f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Rounded.Shield, contentDescription = null, tint = semantics.positive, modifier = Modifier.size(18.dp))
                Text(
                    text = "Always-On Safety Exemptions",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            val exemptList = curboxStatus.safetyExemptApps.ifEmpty {
                listOf("InstaPay Egypt", "Banking", "Phone", "Emergency")
            }
            Text(
                text = exemptList.joinToString(" · "),
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                color = semantics.positive,
            )
            Text(
                text = "These critical apps stay reachable during active focus locks and break-glass timers.",
                style = MaterialTheme.typography.labelSmall,
                color = semantics.mutedCaption,
            )
        }
    }
}

@Composable
private fun PermissionsIntegrationsSection(
    state: HabitatUiState,
    viewModel: HabitatViewModel,
    walkthroughRequesters: Map<String, BringIntoViewRequester> = emptyMap(),
) {
    val semantics = HabitatTheme.colors
    val calendarGranted = viewModel.hasCalendarReadPermission()
    val cameraGranted = viewModel.hasCameraPermission
    val cameraHardware = viewModel.isCameraHardwareAvailable

    Column(verticalArrangement = Arrangement.spacedBy(HabitatTokens.cardGap)) {
        HabitatSectionHeader(title = "Permissions & Integrations")

        HabitatSurfaceCard(elevated = false) {
            HabitatSettingRow(
                title = "Camera Proof (CAMERA)",
                subtitle = when {
                    !cameraHardware -> "No camera hardware reported on this device"
                    cameraGranted -> "Granted · Ready for local-only CameraX proof capture"
                    else -> "Not granted · Requested only when opening Camera Proof"
                },
                leadingIcon = Icons.Rounded.CameraAlt,
                leadingTint = when {
                    !cameraHardware -> semantics.mutedCaption
                    cameraGranted -> semantics.positive
                    else -> semantics.warning
                },
                trailing = {
                    StatusBadge(
                        label = when {
                            !cameraHardware -> "No Cam"
                            cameraGranted -> "Granted"
                            else -> "Tap"
                        },
                        containerColor = when {
                            !cameraHardware -> semantics.cardHighest
                            cameraGranted -> semantics.positiveContainer
                            else -> semantics.warningContainer
                        },
                        contentColor = when {
                            !cameraHardware -> semantics.mutedCaption
                            cameraGranted -> semantics.onPositiveContainer
                            else -> semantics.onWarningContainer
                        },
                    )
                },
                onClick = { viewModel.setShowCameraProofSheet(true) },
                modifier = Modifier
                    .then(walkthroughRequesters["settings_camera_row"]?.let { Modifier.bringIntoViewRequester(it) } ?: Modifier)
                    .walkthroughTarget("settings_camera_row", cornerRadius = 12.dp, padding = 3.dp),
            )
            EngravedHairlineDivider(color = semantics.subtleBorder.copy(alpha = 0.5f))
            val proofAttention = remember(state.unifiedTasksSnapshot.items) {
                ProofGalleryHelpers.summarizeAgendaAttention(state.unifiedTasksSnapshot.items)
            }
            HabitatSettingRow(
                title = "Proof Gallery & Verdicts",
                subtitle = when {
                    proofAttention.hasAnyIssue -> buildString {
                        if (proofAttention.pendingCount > 0) append("${proofAttention.pendingCount} pending AI")
                        if (proofAttention.pendingCount > 0 && proofAttention.rejectedCount > 0) append(" · ")
                        if (proofAttention.rejectedCount > 0) append("${proofAttention.rejectedCount} rejected")
                        append(" · Tap to inspect or retry")
                    }
                    else -> "Review saved proof photos, hashes, and AI verdicts"
                },
                leadingIcon = Icons.Rounded.PhotoLibrary,
                leadingTint = if (proofAttention.hasAnyIssue) semantics.warning else MaterialTheme.colorScheme.primary,
                trailing = {
                    val badgeLabel = when {
                        proofAttention.rejectedCount > 0 -> "${proofAttention.rejectedCount} Rej"
                        proofAttention.pendingCount > 0 -> "${proofAttention.pendingCount} Pend"
                        else -> "Open"
                    }
                    val badgeBg = when {
                        proofAttention.rejectedCount > 0 -> semantics.dangerContainer
                        proofAttention.pendingCount > 0 -> semantics.warningContainer
                        else -> MaterialTheme.colorScheme.primaryContainer
                    }
                    val badgeFg = when {
                        proofAttention.rejectedCount > 0 -> semantics.onDangerContainer
                        proofAttention.pendingCount > 0 -> semantics.onWarningContainer
                        else -> MaterialTheme.colorScheme.onPrimaryContainer
                    }
                    StatusBadge(
                        label = badgeLabel,
                        containerColor = badgeBg,
                        contentColor = badgeFg,
                    )
                },
                onClick = { viewModel.setShowProofGallerySheet(true) },
                modifier = Modifier.testTag("settings_open_proof_gallery_row"),
            )
        }

        Box(
            modifier = Modifier
                .then(walkthroughRequesters["settings_calendar_card"]?.let { Modifier.bringIntoViewRequester(it) } ?: Modifier)
                .walkthroughTarget("settings_calendar_card", cornerRadius = 18.dp, padding = 4.dp),
        ) {
            HabitatSurfaceCard(elevated = false) {
                HabitatSettingRow(
                    title = "Agenda, Calendar & Tasks",
                    subtitle = buildString {
                        append(if (calendarGranted) "Calendar ON" else "Calendar OFF")
                        append(" · ${state.agendaEntries.size} item(s)")
                        if (state.unifiedTasksSnapshot.googleState.connected) append(" · Google synced")
                    },
                    leadingIcon = Icons.Rounded.CalendarMonth,
                    leadingTint = if (calendarGranted) MaterialTheme.colorScheme.primary else semantics.warning,
                    trailing = {
                        StatusBadge(
                            label = "Open",
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    },
                    onClick = { viewModel.setShowAgendaScreen(true) },
                    modifier = Modifier.testTag("settings_open_agenda_row"),
                )
            }
        }

        HabitatSurfaceCard(elevated = false) {
            HabitatSettingRow(
                title = "Curbox · Shizuku API",
                subtitle = "Live IPC status, 20-event feed, reconnect & developer console",
                leadingIcon = Icons.Rounded.Terminal,
                leadingTint = MaterialTheme.colorScheme.primary,
                trailing = {
                    StatusBadge(
                        label = "Hub",
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                },
                onClick = { viewModel.setShowSystemApiSheet(true) },
                modifier = Modifier.testTag("settings_open_system_api_row"),
            )
            EngravedHairlineDivider(color = semantics.subtleBorder.copy(alpha = 0.5f))
            HabitatSettingRow(
                title = "AI Proof Verifier (Gemini)",
                subtitle = if (state.geminiKeyConfigured) {
                    "Key set (${state.geminiKeyMasked}) · ${state.geminiSelectedModel}"
                } else {
                    "Not configured · Add your Gemini API key for strict AI checks"
                },
                leadingIcon = Icons.Rounded.CameraAlt,
                leadingTint = if (state.geminiKeyConfigured) semantics.positive else semantics.warning,
                trailing = {
                    StatusBadge(
                        label = if (state.geminiKeyConfigured) "Active" else "Setup",
                        containerColor = if (state.geminiKeyConfigured) semantics.positiveContainer else semantics.warningContainer,
                        contentColor = if (state.geminiKeyConfigured) semantics.onPositiveContainer else semantics.onWarningContainer,
                    )
                },
                onClick = { viewModel.setShowCameraProofSheet(true) },
                modifier = Modifier.testTag("settings_open_ai_verifier_row"),
            )
        }
    }
}

@Composable
private fun DataLedgerBackupSection(
    state: HabitatUiState,
    ledgerSha256: String,
    viewModel: HabitatViewModel,
    walkthroughRequesters: Map<String, BringIntoViewRequester> = emptyMap(),
) {
    val semantics = HabitatTheme.colors
    val shaSnippet = if (ledgerSha256.isNotEmpty()) {
        "SHA-256 ${ledgerSha256.take(16)}…"
    } else {
        "SHA-${state.ledgerChecksumShort}"
    }

    Column(
        modifier = Modifier
            .then(walkthroughRequesters["settings_backup_row"]?.let { Modifier.bringIntoViewRequester(it) } ?: Modifier)
            .walkthroughTarget("settings_backup_row", cornerRadius = 18.dp, padding = 4.dp),
        verticalArrangement = Arrangement.spacedBy(HabitatTokens.cardGap),
    ) {
        HabitatSectionHeader(title = "Sync, Devices & Ledger")

        HabitatSurfaceCard(elevated = false) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Cross-Device Sync & Backup",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "$shaSnippet · ${state.ledger.size} events · ${state.pendingSyncCount} queued",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = HabitatMono,
                        fontFeatureSettings = "tnum",
                    ),
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = "Configure Google Drive appDataFolder, Syncthing SAF folder, or manual .jsonl export/import, plus local Curbox tier maps and OEM battery checks.",
                style = MaterialTheme.typography.bodySmall,
                color = semantics.mutedCaption,
            )
            HabitatPillButton(
                onClick = { viewModel.setShowSyncSheet(true) },
                minHeight = HabitatTokens.minTouchTarget,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_open_sync_backup_button"),
            ) {
                Icon(Icons.Rounded.CloudSync, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Open Sync & Devices")
            }
        }

        LedgerInspectorBody(state = state, viewModel = viewModel, maxVisible = 6)
    }
}

@Composable
private fun GuideRecalibrationSection(
    onReplayWalkthrough: () -> Unit,
    walkthroughRequesters: Map<String, BringIntoViewRequester> = emptyMap(),
) {
    val semantics = HabitatTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(HabitatTokens.cardGap)) {
        HabitatSectionHeader(title = "Guide & Recalibration")
        HabitatSurfaceCard(elevated = false) {
            HabitatSettingRow(
                title = "Replay Walkthrough",
                subtitle = "Guided spotlight tour across Focus, Boss, Aspect, Settings & Customization",
                leadingIcon = Icons.Rounded.Explore,
                trailing = {
                    Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = semantics.mutedCaption)
                },
                onClick = onReplayWalkthrough,
                modifier = Modifier
                    .then(walkthroughRequesters["settings_replay_walkthrough"]?.let { Modifier.bringIntoViewRequester(it) } ?: Modifier)
                    .walkthroughTarget("settings_replay_walkthrough", cornerRadius = 12.dp, padding = 3.dp)
                    .testTag("settings_replay_walkthrough_button"),
            )
        }
    }
}

@Composable
private fun HiddenModulesSection(
    state: HabitatUiState,
    showBosses: Boolean,
    viewModel: HabitatViewModel,
    onJumpToTab: (HabitatTabId) -> Unit,
) {
    val semantics = HabitatTheme.colors
    val copy = HabitatTheme.copy
    val activeTabs = state.navigationConfig.sanitized().activeTabs
    val hiddenTabs = NavigationConfig.TOGGLEABLE_TABS.filter { tabId ->
        tabId !in activeTabs && (showBosses || tabId != HabitatTabId.BOSS)
    }

    if (hiddenTabs.isEmpty()) return

    HabitatSurfaceCard(elevated = false) {
        Text(
            text = "HIDDEN TABS (TAP TO OPEN)",
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = HabitatMono, fontWeight = FontWeight.Bold),
            color = semantics.mutedCaption,
        )
        hiddenTabs.forEach { tabId ->
            HabitatSettingRow(
                title = copy.tabLabel(tabId),
                subtitle = "Available inside More or as a quick sheet",
                leadingIcon = iconForTab(tabId),
                trailing = {
                    Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = semantics.mutedCaption)
                },
                onClick = {
                    when (tabId) {
                        HabitatTabId.BOSS -> viewModel.setShowBossSheet(true)
                        HabitatTabId.TREE -> viewModel.setShowTreeSheet(true)
                        HabitatTabId.LEDGER -> viewModel.setShowLedgerSheet(true)
                        else -> {
                            viewModel.toggleNavTab(tabId)
                            onJumpToTab(tabId)
                        }
                    }
                },
            )
        }
    }
}

@Composable
private fun SandboxDangerDiagnosticsSection(
    state: HabitatUiState,
    curboxStatus: CurboxStatusSnapshot,
    appVersionName: String,
    showDiag: Boolean,
    onToggleDiag: () -> Unit,
    onRequestClearSandbox: () -> Unit,
    onRequestBreakGlass: () -> Unit,
    walkthroughRequesters: Map<String, BringIntoViewRequester> = emptyMap(),
) {
    val semantics = HabitatTheme.colors

    Column(verticalArrangement = Arrangement.spacedBy(HabitatTokens.cardGap)) {
        HabitatSectionHeader(title = "Sandbox, Diagnostics & Danger Zone")

        HabitatSurfaceCard(elevated = false, borderTint = semantics.warning.copy(alpha = 0.35f)) {
            HabitatSettingRow(
                title = "Clear Sandbox Events",
                subtitle = "Deletes synthetic test entries (${state.sandboxRowCount} in view). Break-glass audit logs stay protected.",
                leadingIcon = Icons.Rounded.DeleteSweep,
                leadingTint = semantics.danger,
                onClick = onRequestClearSandbox,
                modifier = Modifier.testTag("settings_clear_sandbox_button"),
            )
            EngravedHairlineDivider(color = semantics.subtleBorder.copy(alpha = 0.5f))
            HabitatSettingRow(
                title = if (state.breakGlassCooldownSec > 0) {
                    "Emergency Break-Glass (${state.breakGlassCooldownSec}s cooldown)"
                } else {
                    "Emergency Break-Glass"
                },
                subtitle = "Temporarily lifts focus enforcement and logs a permanent audit entry.",
                leadingIcon = Icons.Rounded.LockOpen,
                leadingTint = semantics.warning,
                trailing = {
                    StatusBadge(
                        label = if (state.breakGlassCooldownSec > 0) "${state.breakGlassCooldownSec}s" else "Override",
                        containerColor = semantics.warningContainer,
                        contentColor = semantics.onWarningContainer,
                    )
                },
                onClick = if (state.breakGlassCooldownSec == 0) onRequestBreakGlass else null,
                modifier = Modifier.testTag("settings_break_glass_button"),
            )
        }

        HabitatSurfaceCard(
            elevated = false,
            modifier = Modifier
                .then(walkthroughRequesters["settings_diagnostics_row"]?.let { Modifier.bringIntoViewRequester(it) } ?: Modifier)
                .walkthroughTarget("settings_diagnostics_row", cornerRadius = 18.dp, padding = 4.dp),
        ) {
            HabitatSettingRow(
                title = "Diagnostics Console (${state.diagLogs.size})",
                subtitle = if (showDiag) "Tap to collapse recent events" else "Tap to inspect recent diagnostic logs",
                leadingIcon = Icons.Rounded.Terminal,
                trailing = {
                    Text(
                        text = if (showDiag) "Hide" else "Show",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = HabitatMono,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = MaterialTheme.colorScheme.primary,
                    )
                },
                onClick = onToggleDiag,
                modifier = Modifier.testTag("toggle_diag_button"),
            )
            if (showDiag) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(HabitatTokens.controlCorner))
                        .background(semantics.canvas)
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (state.diagLogs.isEmpty()) {
                        Text(
                            text = "No diagnostic log entries recorded yet.",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = HabitatMono),
                            color = semantics.mutedCaption,
                        )
                    } else {
                        state.diagLogs.take(12).forEach { line ->
                            Text(
                                text = line,
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = HabitatMono),
                                color = semantics.mutedCaption,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }

        Text(
            text = "Habitat Companion v$appVersionName · Curbox AIDL API v${curboxStatus.apiVersion}",
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = HabitatMono),
            color = semantics.mutedCaption.copy(alpha = 0.78f),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 4.dp),
        )
    }
}
