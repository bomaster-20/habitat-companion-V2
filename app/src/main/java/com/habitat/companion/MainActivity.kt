package com.habitat.companion

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.outlined.AccountTree
import androidx.compose.material.icons.outlined.CenterFocusStrong
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material3.IconButton
import com.habitat.companion.core.anki.AnkiContract
import com.habitat.companion.core.lockdown.TimeBankEngine
import com.habitat.companion.ui.lockdown.AnkiSettingsCard
import com.habitat.companion.ui.lockdown.BossHubScreen
import com.habitat.companion.ui.lockdown.LockCommandScreen
import com.habitat.companion.ui.lockdown.LockRulesSettingsCard
import com.habitat.companion.ui.lockdown.LockdownTopStrip
import com.habitat.companion.ui.lockdown.LogHubScreen
import com.habitat.companion.ui.lockdown.QuestsHubScreen
import com.habitat.companion.ui.lockdown.QuestsSubTab
import com.habitat.companion.ui.lockdown.TimeBankSheet
import com.habitat.companion.ui.state.PassType
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.habitat.companion.ui.components.AmbientDustParticlesCanvas
import com.habitat.companion.ui.components.DotMatrixAnchorRegistry
import com.habitat.companion.ui.components.DotMatrixController
import com.habitat.companion.ui.components.HabitatBottomDock
import com.habitat.companion.ui.components.HabitatHintOverlay
import com.habitat.companion.ui.components.HabitatNavDestination
import com.habitat.companion.ui.components.HabitatNavRail
import com.habitat.companion.ui.components.HintController
import com.habitat.companion.ui.components.InspectModeBanner
import com.habitat.companion.ui.components.LocalDotMatrixAnchorRegistry
import com.habitat.companion.ui.components.LocalDotMatrixController
import com.habitat.companion.ui.components.LocalFrameConfig
import com.habitat.companion.ui.components.LocalHintController
import com.habitat.companion.ui.components.MorphingDotMatrixCanvas
import com.habitat.companion.ui.components.dotMatrixTouchSource
import com.habitat.companion.ui.components.habitatPress
import com.habitat.companion.ui.components.resolveEffectiveFrameConfig
import com.habitat.companion.ui.components.shapeFor
import com.habitat.companion.data.HabitatStyleStore
import com.habitat.companion.data.LocalHabitatStyle
import com.habitat.companion.ui.overlays.DeskClockOverlay
import com.habitat.companion.ui.overlays.ForfeitHoldDialog
import com.habitat.companion.ui.overlays.LocalSpotlightTourController
import com.habitat.companion.ui.overlays.OnboardingPrefs
import com.habitat.companion.ui.overlays.OnboardingPreviewOverlay
import com.habitat.companion.ui.overlays.QuickCommandPalette
import com.habitat.companion.ui.overlays.RewardBurstOverlay
import com.habitat.companion.ui.overlays.SessionReceiptDialog
import com.habitat.companion.ui.overlays.SpotlightTourController
import com.habitat.companion.ui.overlays.WalkthroughStep
import com.habitat.companion.ui.overlays.WalkthroughTarget
import com.habitat.companion.ui.screens.AgendaScreen
import com.habitat.companion.ui.screens.AspectViewMode
import com.habitat.companion.ui.screens.BossCategoryTab
import com.habitat.companion.ui.screens.BossEncounterSheet
import com.habitat.companion.ui.screens.BossScreen
import com.habitat.companion.ui.screens.CustomizationHubSection
import com.habitat.companion.ui.screens.HomeScreen
import com.habitat.companion.ui.screens.LedgerScreen
import com.habitat.companion.ui.screens.PluginsScreen
import com.habitat.companion.ui.screens.SettingsInnerTab
import com.habitat.companion.ui.screens.SettingsScreen
import com.habitat.companion.ui.screens.ShopScreen
import com.habitat.companion.ui.screens.SkillTreeScreen
import com.habitat.companion.ui.screens.SkillTreeSheet
import com.habitat.companion.ui.sheets.CameraProofSheet
import com.habitat.companion.ui.sheets.ProofGallerySheet
import com.habitat.companion.ui.sheets.LedgerHistorySheet
import com.habitat.companion.ui.sheets.ParkThoughtSheet
import com.habitat.companion.ui.sheets.PassConfirmSheet
import com.habitat.companion.ui.sheets.ProfileRankSheet
import com.habitat.companion.data.sync.SyncTransportKind
import com.habitat.companion.runtime.FocusSessionForegroundService
import com.habitat.companion.ui.sheets.SyncBackupSheet
import com.habitat.companion.ui.sheets.SyncStatusPill
import com.habitat.companion.ui.sheets.SystemApiSheet
import com.habitat.companion.ui.sheets.SystemApiStatusPill
import com.habitat.companion.ui.sheets.SystemSurfacesSheet
import com.habitat.companion.ui.sheets.TaskGateSheet
import com.habitat.companion.ui.state.BossPhase
import com.habitat.companion.ui.state.CurboxConnectionState
import com.habitat.companion.ui.state.FocusState
import com.habitat.companion.ui.state.HabitatTabId
import com.habitat.companion.ui.state.HabitatUiState
import com.habitat.companion.ui.state.HabitatViewModel
import com.habitat.companion.ui.state.HomeSpotlightMode
import com.habitat.companion.ui.state.NavBarPosition
import com.habitat.companion.ui.state.PreviewStateMode
import com.habitat.companion.ui.theme.HabitatCompanionTheme
import com.habitat.companion.ui.theme.HabitatHaptics
import com.habitat.companion.ui.theme.HabitatMotion
import com.habitat.companion.ui.theme.HabitatTheme
import com.habitat.companion.ui.theme.LocalHabitatHapticsEnabled
import com.habitat.companion.ui.theme.ThemePolarity
import com.habitat.companion.ui.theme.WindowSizeTier
import com.habitat.companion.ui.theme.copy
import com.habitat.companion.ui.theme.resolveWindowSizeTier
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Primary launcher activity hosting the edge-to-edge Jetpack Compose shell, splash handoff,
 * runtime permission/OAuth/SAF launchers, and foreground bridge lifecycle hooks.
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        super.onCreate(savedInstanceState)
        val appContainer = (application as HabitatCompanionApp).appContainer
        val viewModel = appContainer.habitatViewModel
        // Touch shared lazy styleStore off duplicate allocation and mark onboarding ready off main thread
        appContainer.styleStore
        viewModel.markStylePrefsReady()
        appContainer.ioScope.launch {
            OnboardingPrefs.isCompleted(applicationContext)
            viewModel.markOnboardingPrefsReady()
        }
        splashScreen.setKeepOnScreenCondition { !viewModel.isHydrated.value }
        handleNotificationIntent(intent, viewModel)

        enableEdgeToEdge()
        setContent {
            val state by viewModel.uiState.collectAsStateWithLifecycle()
            val systemDark = isSystemInDarkTheme()
            val effectiveDark = when (state.polarity) {
                ThemePolarity.AUTO -> systemDark
                ThemePolarity.DARK -> true
                ThemePolarity.LIGHT -> false
            }

            val view = LocalView.current
            if (!view.isInEditMode) {
                SideEffect {
                    val window = (view.context as Activity).window
                    WindowCompat.getInsetsController(window, view).apply {
                        isAppearanceLightStatusBars = !effectiveDark
                        isAppearanceLightNavigationBars = !effectiveDark
                    }
                }
            }

            HabitatCompanionTheme(
                preset = state.themePreset,
                tone = state.themeTone,
                polarity = state.polarity,
                amoledEnabled = state.amoledInk,
                motionPreset = state.motionPreset,
                buttonJiggleTiltEnabled = state.buttonJiggleTiltEnabled,
                shapeProfile = state.shapeProfile,
                surfaceStyle = state.surfaceStyle,
                accentIntensity = state.accentIntensity,
                hapticsLevel = state.hapticsLevel,
                densityPreset = state.densityPreset,
                cardOpacity = state.cardOpacityOverride,
                appearanceConfig = state.appearanceConfig,
                customPalette = state.customPalette,
            ) {
                HabitatAppShell(state = state, viewModel = viewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val viewModel = (application as HabitatCompanionApp).appContainer.habitatViewModel
        handleNotificationIntent(intent, viewModel)
    }

    private fun handleNotificationIntent(intent: Intent?, viewModel: HabitatViewModel) {
        if (intent?.getBooleanExtra(FocusSessionForegroundService.EXTRA_OPEN_FORFEIT_CONFIRM, false) == true) {
            intent.removeExtra(FocusSessionForegroundService.EXTRA_OPEN_FORFEIT_CONFIRM)
            if (viewModel.uiState.value.activeFocus != null) {
                viewModel.setShowForfeitDialog(true)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        (application as HabitatCompanionApp).appContainer.onResumeReconcile()
    }

    override fun onStop() {
        super.onStop()
        (application as HabitatCompanionApp).appContainer.appIconSwitcher.flushPendingOnStop()
    }
}

private fun destinationForTab(
    tabId: HabitatTabId,
    label: String,
): HabitatNavDestination = when (tabId) {
    HabitatTabId.FOCUS -> HabitatNavDestination(tabId, "Lock", Icons.Rounded.Lock, Icons.Outlined.Lock)
    HabitatTabId.PLUGINS -> HabitatNavDestination(tabId, "Quests", Icons.Rounded.CheckCircle, Icons.Outlined.CheckCircle)
    HabitatTabId.BOSS -> HabitatNavDestination(tabId, "Boss", Icons.Rounded.Shield, Icons.Outlined.Shield)
    HabitatTabId.LEDGER -> HabitatNavDestination(tabId, "Log", Icons.AutoMirrored.Rounded.ReceiptLong, Icons.AutoMirrored.Outlined.ReceiptLong)
    HabitatTabId.SHOP -> HabitatNavDestination(tabId, label, Icons.Rounded.Storefront, Icons.Outlined.Storefront)
    HabitatTabId.TREE -> HabitatNavDestination(tabId, label, Icons.Rounded.AccountTree, Icons.Outlined.AccountTree)
    HabitatTabId.SETTINGS -> HabitatNavDestination(tabId, label, Icons.Rounded.Settings, Icons.Outlined.Settings)
}

@Composable
private fun HabitatAppShell(
    state: HabitatUiState,
    viewModel: HabitatViewModel,
) {
    val semantics = HabitatTheme.colors
    val copy = HabitatTheme.copy
    val navConfig = remember(state.navigationConfig) { state.navigationConfig.sanitized() }
    val activeTabs = remember {
        listOf(HabitatTabId.FOCUS, HabitatTabId.PLUGINS, HabitatTabId.BOSS, HabitatTabId.LEDGER)
    }
    val navDestinations = remember(activeTabs, copy) {
        activeTabs.map { id -> destinationForTab(id, copy.tabLabel(id)) }
    }
    var selectedTabId by remember { mutableStateOf(HabitatTabId.FOCUS) }
    var questsSubTab by remember { mutableStateOf(QuestsSubTab.TODAY) }
    var showSettingsOverlay by remember { mutableStateOf(false) }
    var showTimeBankSheet by remember { mutableStateOf(false) }
    var pendingScrollTab by remember { mutableStateOf<HabitatTabId?>(null) }
    var pendingInstantScroll by remember { mutableStateOf(false) }
    var walkthroughPreviewTab by remember { mutableStateOf<HabitatTabId?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }
    val dotController = remember { DotMatrixController() }
    val anchorRegistry = remember { DotMatrixAnchorRegistry() }
    val hintController = remember { HintController() }

    val homeListState = rememberLazyListState()
    val shopListState = rememberLazyListState()
    val pluginsListState = rememberLazyListState()
    val settingsListState = rememberLazyListState()

    val safeSelectedIndex = remember(activeTabs, selectedTabId) {
        val lastIdx = (activeTabs.size - 1).coerceAtLeast(0)
        val found = activeTabs.indexOf(selectedTabId)
        val fallback = activeTabs.indexOf(HabitatTabId.SETTINGS).coerceAtLeast(0)
        (if (found >= 0) found else fallback).coerceIn(0, lastIdx)
    }
    var livePagerPosition by remember { mutableFloatStateOf(safeSelectedIndex.toFloat()) }

    LaunchedEffect(activeTabs) {
        val reconciled = activeTabs.getOrNull(safeSelectedIndex) ?: HabitatTabId.FOCUS
        selectedTabId = reconciled
        livePagerPosition = safeSelectedIndex.toFloat()
    }

    val jumpToTab: (HabitatTabId) -> Unit = { targetId ->
        if (targetId in activeTabs) {
            selectedTabId = targetId
            pendingInstantScroll = false
            pendingScrollTab = targetId
        }
    }
    val jumpToTabInstant: (HabitatTabId) -> Unit = { targetId ->
        if (targetId in activeTabs) {
            selectedTabId = targetId
            pendingInstantScroll = true
            pendingScrollTab = targetId
        }
    }

    val context = LocalContext.current
    val appContainer = remember(context) { (context.applicationContext as HabitatCompanionApp).appContainer }
    val systemApiSnapshot by appContainer.systemApiHub.snapshot.collectAsStateWithLifecycle()
    val syncSnapshot by appContainer.syncCoordinator.status.collectAsStateWithLifecycle()
    val ankiAccessState by appContainer.ankiRepository.accessState.collectAsStateWithLifecycle()
    val ankiDecks by appContainer.ankiRepository.decks.collectAsStateWithLifecycle()
    val ankiReviewedToday by appContainer.ankiRepository.reviewedToday.collectAsStateWithLifecycle()
    val ankiPrefs by appContainer.ankiRepository.prefsState.collectAsStateWithLifecycle()
    val ankiLastSyncedAtMs by appContainer.ankiRepository.lastSyncedAtMs.collectAsStateWithLifecycle()
    val ankiLastSnapshot by appContainer.ankiRepository.lastSnapshot.collectAsStateWithLifecycle()
    val ankiError by appContainer.ankiRepository.errorMessage.collectAsStateWithLifecycle()
    val timeBankEvents by appContainer.timeBankStore.events.collectAsStateWithLifecycle()
    val timeBankRules by appContainer.timeBankStore.rules.collectAsStateWithLifecycle()
    val activeBumWindow by appContainer.timeBankStore.activeBumWindow.collectAsStateWithLifecycle()
    val bankedMinutes = remember(timeBankEvents) { TimeBankEngine.computeBalance(timeBankEvents) }
    val ankiTotalDue = remember(ankiDecks, ankiPrefs.trackedDeckIds) {
        ankiDecks.filter { it.deckId in ankiPrefs.trackedDeckIds }.sumOf { it.dueTotal }
    }
    val timeBankSummary = remember(
        timeBankEvents,
        timeBankRules,
        state.gold,
        activeBumWindow,
        state.activeFocus,
        state.verifiedProofTargetIds,
        ankiAccessState,
        ankiTotalDue,
        state.weeklyBoss,
    ) {
        TimeBankEngine.deriveSummary(
            nowMs = System.currentTimeMillis(),
            events = timeBankEvents,
            rules = timeBankRules,
            goldBalance = state.gold,
            fatigueMultiplier = state.escalationMultiplierFor(PassType.HOUR),
            activeBumWindow = activeBumWindow,
            studyFocusActive = state.activeFocus != null,
            studyFocusTitle = state.activeFocus?.loadoutLabel.orEmpty(),
            studyFocusRemainingMs = (state.activeFocus?.remainingSeconds ?: 0) * 1_000L,
            studyFocusPaused = state.activeFocus?.paused == true,
            studyFocusEarnMinutes = state.activeFocus?.let {
                TimeBankEngine.computeFocusEarnMinutes(it.totalSeconds / 60, timeBankRules)
            } ?: 0,
            verifiedProofCount = state.verifiedProofTargetIds.size,
            ankiStatusLabel = ankiAccessState.label,
            activeBossName = state.weeklyBoss.name,
            activeBossHpRatio = state.weeklyBoss.currentHp.toFloat() / state.weeklyBoss.maxHp.coerceAtLeast(1).toFloat(),
            timezoneId = ankiPrefs.timezoneId,
        )
    }
    val styleStore = appContainer.styleStore
    val styleState by styleStore.state.collectAsStateWithLifecycle()
    val tourController = remember { SpotlightTourController() }
    val shellScope = rememberCoroutineScope()

    val ankiPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            viewModel.refreshAnki()
        } else {
            viewModel.emitSnackbar("AnkiDroid read permission denied.")
        }
    }
    val requestAnkiPermission: () -> Unit = {
        runCatching { ankiPermLauncher.launch(AnkiContract.READ_WRITE_DATABASE_PERMISSION) }
            .onFailure { viewModel.emitSnackbar("Install AnkiDroid first to grant access.") }
    }

    val curboxPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { res ->
        appContainer.curboxClient.onPermissionActivityResult(res.resultCode == Activity.RESULT_OK)
    }
    val openCurboxSettings: () -> Unit = {
        val intent = appContainer.curboxClient.buildOpenCurboxIntent()
        if (intent != null) {
            runCatching { context.startActivity(intent) }
                .onFailure { viewModel.emitSnackbar("Unable to open Curbox") }
        } else {
            viewModel.emitSnackbar("Curbox is not installed")
        }
    }
    val launchCurboxApproval: () -> Unit = {
        val permIntent = appContainer.curboxClient.buildPermissionIntent()
        if (permIntent != null) {
            appContainer.curboxClient.markPermissionRequestStarted()
            runCatching { curboxPermLauncher.launch(permIntent) }
                .onFailure {
                    appContainer.curboxClient.onPermissionActivityResult(false)
                    openCurboxSettings()
                }
        } else {
            openCurboxSettings()
        }
    }
    val grantShizuku: () -> Unit = {
        if (!appContainer.shizukuManager.requestPermission()) {
            viewModel.emitSnackbar("Open Shizuku to grant access")
        }
    }
    val openShizuku: () -> Unit = {
        val intent = appContainer.shizukuManager.buildOpenShizukuIntent()
        if (intent != null) {
            runCatching { context.startActivity(intent) }
                .onFailure { viewModel.emitSnackbar("Unable to open Shizuku") }
        } else {
            viewModel.emitSnackbar("Shizuku is not installed")
        }
    }
    val toggleUnlockCondition: (Boolean) -> Unit = { register ->
        shellScope.launch {
            val res = if (register) {
                appContainer.curboxClient.registerHabitatUnlockCondition()
            } else {
                appContainer.curboxClient.removeHabitatUnlockCondition()
            }
            viewModel.emitSnackbar(res.toUserMessage())
        }
    }
    var settingsInnerTab by remember { mutableStateOf(SettingsInnerTab.GENERAL) }
    var bossCategoryTab by remember { mutableStateOf(BossCategoryTab.ACTIVE) }
    var aspectViewMode by remember { mutableStateOf(AspectViewMode.TREE) }
    var customHubSection by remember { mutableStateOf(CustomizationHubSection.THEME) }
    var atmosphericExpanded by remember { mutableStateOf(styleState.isAbyssal) }
    var savedAtmosphericExpanded by remember { mutableStateOf<Boolean?>(null) }
    val rootWindowSizeTier = remember(state.previewViewport) { mutableStateOf(WindowSizeTier.COMPACT) }
    val walkthroughRequesters = remember {
        mapOf(
            "home_boss_card" to BringIntoViewRequester(),
            "settings_curbox_card" to BringIntoViewRequester(),
            "settings_calendar_card" to BringIntoViewRequester(),
            "settings_camera_row" to BringIntoViewRequester(),
            "settings_backup_row" to BringIntoViewRequester(),
            "settings_diagnostics_row" to BringIntoViewRequester(),
            "settings_replay_walkthrough" to BringIntoViewRequester(),
            "settings_live_preview" to BringIntoViewRequester(),
            "settings_style_mode" to BringIntoViewRequester(),
            "settings_feel_haptics" to BringIntoViewRequester(),
            "settings_soft_presets" to BringIntoViewRequester(),
            "settings_atmospheric_section" to BringIntoViewRequester(),
            "settings_focus_artwork" to BringIntoViewRequester(),
            "settings_app_icon" to BringIntoViewRequester(),
        )
    }
    val activeTabId = activeTabs.getOrNull(safeSelectedIndex) ?: HabitatTabId.FOCUS

    SideEffect {
        HabitatHaptics.enabled = styleState.hapticsEnabled && !state.effectiveReduceMotion
    }

    // Redirect any legacy customize sheet triggers straight into Settings -> Customization
    LaunchedEffect(state.showFocusPillCustomizer, state.showAppearanceSheet) {
        if (state.showFocusPillCustomizer || state.showAppearanceSheet) {
            settingsInnerTab = SettingsInnerTab.CUSTOMIZATION
            if (HabitatTabId.SETTINGS in activeTabs) {
                jumpToTab(HabitatTabId.SETTINGS)
            }
            viewModel.closeCustomizeSheet()
            viewModel.setShowAppearanceSheet(false)
        }
    }

    // Auto-launch the live morphing spotlight walkthrough once on fresh install;
    // once onboarding completes, gently prompt first-run Sync transport picker once.
    LaunchedEffect(Unit) {
        val completed = withContext(Dispatchers.IO) { OnboardingPrefs.isCompleted(context) }
        if (!completed) {
            viewModel.setShowOnboardingPreview(true)
        } else if (
            appContainer.syncPrefsStore.getTransport() == SyncTransportKind.UNSET &&
            !appContainer.syncPrefsStore.hasSeenSetupPrompt()
        ) {
            appContainer.syncPrefsStore.markSetupPromptShown()
            viewModel.setShowSyncSheet(true)
        }
    }

    // Snapshot & restore temporary atmospheric accordion expansion without mutating saved prefs
    LaunchedEffect(state.showOnboardingPreview) {
        if (state.showOnboardingPreview) {
            savedAtmosphericExpanded = atmosphericExpanded
        } else if (savedAtmosphericExpanded != null) {
            atmosphericExpanded = savedAtmosphericExpanded ?: styleState.isAbyssal
            savedAtmosphericExpanded = null
        }
    }

    val closeWalkthroughTransientOverlays: () -> Unit = {
        walkthroughPreviewTab = null
        viewModel.closeCustomizeSheet()
        viewModel.setShowAppearanceSheet(false)
        viewModel.setShowBossSheet(false)
        viewModel.setShowTreeSheet(false)
        viewModel.setShowLedgerSheet(false)
    }

    val applyWalkthroughStep: (WalkthroughStep) -> Unit = { step ->
        closeWalkthroughTransientOverlays()
        step.bossTab?.let { bossCategoryTab = it }
        step.aspectMode?.let { aspectViewMode = it }
        step.settingsTab?.let { settingsInnerTab = it }
        step.customHubSection?.let { customHubSection = it }
        when {
            step.expandAtmosphericSection != null -> atmosphericExpanded = step.expandAtmosphericSection
            savedAtmosphericExpanded != null -> atmosphericExpanded = savedAtmosphericExpanded ?: styleState.isAbyssal
        }
        when (step.routeTarget) {
            WalkthroughTarget.FOCUS, WalkthroughTarget.READY -> jumpToTabInstant(HabitatTabId.FOCUS)
            WalkthroughTarget.SHOP -> if (HabitatTabId.SHOP in activeTabs) jumpToTabInstant(HabitatTabId.SHOP)
            WalkthroughTarget.PLUGINS -> if (HabitatTabId.PLUGINS in activeTabs) jumpToTabInstant(HabitatTabId.PLUGINS)
            // Render hidden BOSS/TREE/LEDGER in-window below OnboardingPreviewOverlay — NEVER via ModalBottomSheet (Dialog window covers tour!)
            WalkthroughTarget.BOSS -> {
                if (HabitatTabId.BOSS in activeTabs) jumpToTabInstant(HabitatTabId.BOSS) else walkthroughPreviewTab = HabitatTabId.BOSS
            }
            WalkthroughTarget.TREE -> {
                if (HabitatTabId.TREE in activeTabs) jumpToTabInstant(HabitatTabId.TREE) else walkthroughPreviewTab = HabitatTabId.TREE
            }
            WalkthroughTarget.LEDGER -> {
                if (HabitatTabId.LEDGER in activeTabs) jumpToTabInstant(HabitatTabId.LEDGER) else walkthroughPreviewTab = HabitatTabId.LEDGER
            }
            WalkthroughTarget.SETTINGS -> {
                settingsInnerTab = step.settingsTab ?: SettingsInnerTab.GENERAL
                if (HabitatTabId.SETTINGS in activeTabs) jumpToTabInstant(HabitatTabId.SETTINGS)
            }
            WalkthroughTarget.CUSTOMIZATION -> {
                settingsInnerTab = SettingsInnerTab.CUSTOMIZATION
                if (HabitatTabId.SETTINGS in activeTabs) jumpToTabInstant(HabitatTabId.SETTINGS)
            }
        }
    }

    val scrollToWalkthroughAnchor: suspend (WalkthroughTarget, String?) -> Unit = { route, anchor ->
        when {
            anchor == null || anchor == "TOP" -> when (route) {
                WalkthroughTarget.FOCUS, WalkthroughTarget.READY -> homeListState.scrollToItem(0)
                WalkthroughTarget.SHOP -> shopListState.scrollToItem(0)
                WalkthroughTarget.PLUGINS -> pluginsListState.scrollToItem(0)
                WalkthroughTarget.SETTINGS, WalkthroughTarget.CUSTOMIZATION -> settingsListState.scrollToItem(0)
                else -> Unit
            }
            anchor == "home_boss_card" -> {
                val hasEdgeBanner = state.previewStateMode == PreviewStateMode.DAY1_EMPTY ||
                    state.connectionState != CurboxConnectionState.CONNECTED_V7 ||
                    !state.shizukuGranted
                val bossPromoted = when (state.homeSpotlightMode) {
                    HomeSpotlightMode.BOSS_FIRST -> true
                    HomeSpotlightMode.FOCUS_FIRST -> false
                    HomeSpotlightMode.BALANCED -> {
                        state.currentBossPhase == BossPhase.ENRAGED ||
                            state.challengeModeActive ||
                            state.highStakesEscrowArmed
                    }
                }
                val baseIdx = if (bossPromoted) 1 else (if (state.showActiveSignals) 4 else 3)
                val bossIdx = baseIdx + (if (hasEdgeBanner) 1 else 0)
                runCatching { homeListState.scrollToItem(bossIdx) }
                repeat(2) { withFrameNanos { } }
                withTimeoutOrNull(450L) {
                    runCatching { walkthroughRequesters[anchor]?.bringIntoView() }
                }
            }
            route == WalkthroughTarget.SETTINGS -> {
                val idx = when (anchor) {
                    "settings_curbox_card" -> 1
                    "settings_camera_row", "settings_calendar_card" -> 2
                    "settings_backup_row" -> 3
                    "settings_replay_walkthrough" -> 4
                    "settings_diagnostics_row" -> 6
                    else -> 0
                }
                runCatching { settingsListState.scrollToItem(idx) }
                repeat(2) { withFrameNanos { } }
                withTimeoutOrNull(450L) {
                    runCatching { walkthroughRequesters[anchor]?.bringIntoView() }
                }
            }
            route == WalkthroughTarget.CUSTOMIZATION -> {
                val isTwoPanePreview = anchor == "settings_live_preview" && rootWindowSizeTier.value == WindowSizeTier.EXPANDED
                if (!isTwoPanePreview) {
                    val idx = if (anchor == "settings_live_preview") 0 else 1
                    runCatching { settingsListState.scrollToItem(idx) }
                    repeat(3) { withFrameNanos { } }
                    withTimeoutOrNull(500L) {
                        runCatching { walkthroughRequesters[anchor]?.bringIntoView() }
                    }
                }
            }
            else -> {
                withTimeoutOrNull(450L) {
                    runCatching { walkthroughRequesters[anchor]?.bringIntoView() }
                }
            }
        }
    }

    val anySheetOpen = state.showLedgerSheet ||
        state.pendingPassSheet != null ||
        state.showTaskGateSheet ||
        state.showCameraProofSheet ||
        state.showProofGallerySheet ||
        state.showProfileSheet ||
        state.showSyncSheet ||
        state.showParkThoughtSheet ||
        state.showSystemSurfacesSheet ||
        state.showBossSheet ||
        state.showTreeSheet

    val backdropScale by animateFloatAsState(
        targetValue = if (anySheetOpen) HabitatMotion.BACKDROP_SCALE else 1f,
        animationSpec = HabitatMotion.BackdropSpring,
        label = "sheetBackdropScale",
    )

    LaunchedEffect(state.snackbar?.id) {
        val msg = state.snackbar ?: return@LaunchedEffect
        val result = snackbarHostState.showSnackbar(
            message = msg.text,
            actionLabel = msg.actionLabel,
            duration = if (msg.actionLabel != null) SnackbarDuration.Long else SnackbarDuration.Short,
        )
        if (result == SnackbarResult.ActionPerformed && msg.isUndoCancelFocus) {
            viewModel.undoCancelFocus()
        }
        viewModel.clearSnackbar()
    }

    val viewportWidthCap = state.previewViewport.widthDp?.dp
    val effectiveFrameConfig = remember(state.frameConfig, state.frameSourceMode, state.themeTone) {
        resolveEffectiveFrameConfig(state.frameConfig, state.frameSourceMode, state.themeTone)
    }

    CompositionLocalProvider(
        LocalDotMatrixController provides dotController,
        LocalDotMatrixAnchorRegistry provides anchorRegistry,
        LocalFrameConfig provides effectiveFrameConfig,
        LocalHintController provides hintController,
        LocalHabitatStyle provides styleState,
        LocalHabitatHapticsEnabled provides styleState.hapticsEnabled,
        LocalSpotlightTourController provides tourController,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(semantics.canvas)
                .onGloballyPositioned { coords ->
                    if (tourController.active) {
                        tourController.rootOffset = coords.positionInRoot()
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            val frameModifier = if (viewportWidthCap != null) {
                Modifier
                    .widthIn(max = viewportWidthCap)
                    .fillMaxHeight()
                    .border(1.dp, semantics.subtleBorder)
            } else {
                Modifier.fillMaxSize()
            }

            BoxWithConstraints(
                modifier = frameModifier
                    .graphicsLayer {
                        scaleX = backdropScale
                        scaleY = backdropScale
                    }
                    .then(if (anySheetOpen) Modifier.clip(effectiveFrameConfig.shapeFor(isHero = true)) else Modifier)
                    .background(semantics.canvas)
                    .dotMatrixTouchSource(dotController, enabled = state.touchRipplesEnabled),
            ) {
                val windowSizeTier = resolveWindowSizeTier(maxWidth)
                SideEffect {
                    if (rootWindowSizeTier.value != windowSizeTier) {
                        rootWindowSizeTier.value = windowSizeTier
                    }
                }
                val showRail = windowSizeTier != WindowSizeTier.COMPACT
                val navBarPos = navConfig.navBarPosition
                val railOnRight = showRail && navBarPos == NavBarPosition.RIGHT_RAIL
                val dockOnTop = !showRail && navBarPos == NavBarPosition.TOP
                val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                val bottomDockClearance = if (showRail || dockOnTop) navBarBottom + 18.dp else navBarBottom + 104.dp
                val bottomPad = PaddingValues(bottom = bottomDockClearance)
                val syncDotColor = if (state.pendingSyncCount == 0) semantics.positive else semantics.warning

                // Single persistent morphing Dot-Matrix Canvas mounted at app shell root (keyed by HabitatTabId)
                MorphingDotMatrixCanvas(
                    activeTabId = activeTabId,
                    activeTabs = activeTabs,
                    anchorRegistry = anchorRegistry,
                    controller = dotController,
                    palette = state.equippedPalette,
                    ripplePattern = state.equippedRipple,
                    focusState = state.focusState,
                    focusProgress = state.activeFocus?.progress ?: 0f,
                    focusGlyph = state.selectedLoadout.glyph,
                    isHighStakes = state.focusState == FocusState.HIGH_STAKES || state.highStakesEscrowArmed,
                    enabledPluginCount = state.enabledPluginCount,
                    totalPluginCount = state.totalPluginCount,
                    curboxConnectionState = state.connectionState,
                    pagerPosition = livePagerPosition,
                    reduceMotion = state.effectiveReduceMotion,
                    highContrast = state.accessibility.highContrast,
                    dotPattern = state.dotMatrixPattern,
                    dotIntensity = state.dotMatrixIntensity,
                    modifier = Modifier.fillMaxSize(),
                )

                // Ambient fog & dust particles strictly OFF by default in Normal (Soft) mode
                if (styleState.ambientDustParticlesEnabled && !state.effectiveReduceMotion) {
                    AmbientDustParticlesCanvas(
                        tintColor = MaterialTheme.colorScheme.onSurface,
                        fogColor = MaterialTheme.colorScheme.primary,
                        reduceMotion = false,
                        intensity = if (styleState.isAbyssal) 1.0f else 0.6f,
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(WindowInsets.statusBars)
                        .padding(top = (if (dockOnTop) 76.dp else 0.dp) + 52.dp),
                ) {
                    if (showRail && !railOnRight) {
                        HabitatNavRail(
                            destinations = navDestinations,
                            selectedTabId = activeTabId,
                            onSelect = jumpToTab,
                            showLabels = navConfig.showTabLabels,
                            barStyle = navConfig.compactBarStyle,
                            footer = {
                                // Level / Rank pill anchored at bottom of NavigationRail (Settings owns Tune now)
                                Box(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .habitatPress(
                                            shape = effectiveFrameConfig.shapeFor(isCompact = true),
                                            backgroundColor = semantics.cardElevated,
                                            border = androidx.compose.foundation.BorderStroke(0.75.dp, semantics.subtleBorder),
                                            onClick = { viewModel.setShowProfileSheet(true) },
                                        )
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = "L${state.level}",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = FontWeight.Bold,
                                            fontFeatureSettings = "tnum",
                                        ),
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                                // Sync status dot anchored below Level pill
                                Box(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .habitatPress(
                                            shape = CircleShape,
                                            backgroundColor = semantics.cardElevated,
                                            onClick = { viewModel.setShowSyncSheet(true) },
                                        )
                                        .padding(10.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(10.dp)
                                            .clip(CircleShape)
                                            .background(syncDotColor),
                                    )
                                }
                            },
                        )
                    }

                    // Keyed by activeTabs list so mutating tabs resets pager internals cleanly without String allocation
                    key(activeTabs) {
                        val pagerState = rememberPagerState(
                            initialPage = safeSelectedIndex,
                            pageCount = { activeTabs.size.coerceAtLeast(1) },
                        )

                        LaunchedEffect(pagerState, activeTabs) {
                            snapshotFlow { pagerState.currentPage + pagerState.currentPageOffsetFraction }
                                .collect { pos ->
                                    val maxP = (activeTabs.size - 1).coerceAtLeast(0).toFloat()
                                    if (pos.isFinite()) {
                                        livePagerPosition = pos.coerceIn(0f, maxP)
                                    }
                                }
                        }

                        LaunchedEffect(pagerState, activeTabs) {
                            snapshotFlow { pagerState.settledPage }
                                .collect { page ->
                                    if (pendingScrollTab == null) {
                                        activeTabs.getOrNull(page)?.let { settledId ->
                                            selectedTabId = settledId
                                        }
                                    }
                                }
                        }

                        LaunchedEffect(pendingScrollTab, activeTabs) {
                            val target = pendingScrollTab ?: return@LaunchedEffect
                            val idx = activeTabs.indexOf(target)
                            if (idx in activeTabs.indices) {
                                if (pendingInstantScroll) {
                                    pagerState.scrollToPage(idx)
                                } else {
                                    pagerState.animateScrollToPage(idx)
                                }
                                selectedTabId = target
                            }
                            pendingInstantScroll = false
                            pendingScrollTab = null
                        }

                        HorizontalPager(
                            state = pagerState,
                            userScrollEnabled = activeTabId != HabitatTabId.TREE,
                            key = { page -> activeTabs.getOrNull(page)?.name ?: "fallback_$page" },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                        ) { page ->
                            when (activeTabs.getOrNull(page) ?: HabitatTabId.FOCUS) {
                                HabitatTabId.FOCUS -> LockCommandScreen(
                                    state = state,
                                    viewModel = viewModel,
                                    bankedMinutes = bankedMinutes,
                                    rules = timeBankRules,
                                    activeBumWindow = activeBumWindow,
                                    ankiAccessState = ankiAccessState,
                                    ankiPrefs = ankiPrefs,
                                    ankiTotalDue = ankiTotalDue,
                                    ankiReviewedToday = ankiReviewedToday,
                                    systemApiSnapshot = systemApiSnapshot,
                                    syncSnapshot = syncSnapshot,
                                    contentBottomPadding = bottomPad,
                                    onOpenTimeBank = { showTimeBankSheet = true },
                                    onJumpToQuestsAnki = {
                                        questsSubTab = QuestsSubTab.ANKI
                                        jumpToTab(HabitatTabId.PLUGINS)
                                    },
                                    onJumpToQuestsToday = {
                                        questsSubTab = QuestsSubTab.TODAY
                                        jumpToTab(HabitatTabId.PLUGINS)
                                    },
                                    onJumpToBoss = { jumpToTab(HabitatTabId.BOSS) },
                                    onOpenSystemApi = { viewModel.setShowSystemApiSheet(true) },
                                    onOpenSync = { viewModel.setShowSyncSheet(true) },
                                )
                                HabitatTabId.PLUGINS -> QuestsHubScreen(
                                    state = state,
                                    viewModel = viewModel,
                                    selectedSubTab = questsSubTab,
                                    onSelectSubTab = { questsSubTab = it },
                                    rules = timeBankRules,
                                    ankiAccessState = ankiAccessState,
                                    ankiDecks = ankiDecks,
                                    ankiReviewedToday = ankiReviewedToday,
                                    ankiPrefs = ankiPrefs,
                                    ankiLastSyncedAtMs = ankiLastSyncedAtMs,
                                    ankiLastSnapshot = ankiLastSnapshot,
                                    ankiError = ankiError,
                                    contentBottomPadding = bottomPad,
                                    onRequestAnkiPermission = requestAnkiPermission,
                                    onOpenFullAgenda = { viewModel.setShowAgendaScreen(true) },
                                )
                                HabitatTabId.BOSS -> BossHubScreen(
                                    state = state,
                                    viewModel = viewModel,
                                    anchorRegistry = anchorRegistry,
                                    shopListState = shopListState,
                                    windowSizeTier = windowSizeTier,
                                    contentBottomPadding = bottomPad,
                                    bossCategoryTab = bossCategoryTab,
                                    onSelectBossCategory = { bossCategoryTab = it },
                                    aspectViewMode = aspectViewMode,
                                    onSelectAspectViewMode = { aspectViewMode = it },
                                )
                                HabitatTabId.LEDGER -> LogHubScreen(
                                    events = timeBankEvents,
                                    earnedToday = timeBankSummary.earnedTodayMinutes,
                                    spentToday = timeBankSummary.spentTodayMinutes,
                                    expiredToday = timeBankSummary.expiredTodayMinutes,
                                    verifiedProofCount = timeBankSummary.verifiedProofCount,
                                    ankiLastSnapshot = ankiLastSnapshot,
                                    contentBottomPadding = bottomPad,
                                    onOpenProofGallery = { viewModel.setShowProofGallerySheet(true) },
                                )
                                else -> HomeScreen(
                                    state = state,
                                    viewModel = viewModel,
                                    listState = homeListState,
                                    windowSizeTier = windowSizeTier,
                                    contentBottomPadding = bottomPad,
                                    onJumpToTab = jumpToTab,
                                    walkthroughRequesters = walkthroughRequesters,
                                )
                            }
                        }
                    }

                    if (showRail && railOnRight) {
                        HabitatNavRail(
                            destinations = navDestinations,
                            selectedTabId = activeTabId,
                            onSelect = jumpToTab,
                            showLabels = navConfig.showTabLabels,
                            barStyle = navConfig.compactBarStyle,
                        )
                    }
                }

                // Bottom or Top floating dock strictly for Compact screens (<600dp)
                if (!showRail) {
                    HabitatBottomDock(
                        destinations = navDestinations,
                        selectedTabId = activeTabId,
                        onSelect = jumpToTab,
                        onOpenCommandPalette = { viewModel.setShowCommandPalette(true) },
                        showLabels = navConfig.showTabLabels,
                        barStyle = navConfig.compactBarStyle,
                        modifier = Modifier.align(if (dockOnTop) Alignment.TopCenter else Alignment.BottomCenter),
                    )
                }

                // Shared floating SnackbarHost clearing dock + keyboard cleanly
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .imePadding()
                        .padding(
                            start = 16.dp,
                            end = 16.dp,
                            bottom = if (showRail) 18.dp else 112.dp,
                        ),
                ) { data ->
                    Snackbar(
                        snackbarData = data,
                        shape = effectiveFrameConfig.shapeFor(isCompact = true),
                        containerColor = semantics.cardHighest,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        actionColor = MaterialTheme.colorScheme.primary,
                    )
                }
            }

            // Inspect Mode slim top banner (only shown when ? mode is active)
            InspectModeBanner(
                visible = hintController.inspectMode,
                onDone = { hintController.exitInspectMode() },
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 54.dp, start = 14.dp, end = 14.dp),
            )

            // Clean 52.dp frosted Lockdown top chrome strip (LOCKED / MM:SS · Xm · CB·SZ · SYNC · ⚙)
            LockdownTopStrip(
                activeBumWindow = activeBumWindow,
                studyFocusActive = state.activeFocus != null,
                studyFocusEndsLabel = state.activeFocus?.let {
                    TimeBankEngine.formatCountdownMmSs(it.remainingSeconds * 1_000L)
                }.orEmpty(),
                bankedMinutes = bankedMinutes,
                systemApiSnapshot = systemApiSnapshot,
                syncSnapshot = syncSnapshot,
                compactMode = rootWindowSizeTier.value == WindowSizeTier.COMPACT,
                onOpenTimeBank = { showTimeBankSheet = true },
                onOpenSystemApi = { viewModel.setShowSystemApiSheet(true) },
                onOpenSync = { viewModel.setShowSyncSheet(true) },
                onOpenSettings = { showSettingsOverlay = true },
                onWindowExpired = {
                    appContainer.timeBankStore.expireWindowIfElapsed()
                    viewModel.emitSnackbar("Bum Time ended — distractions re-locked.")
                },
                modifier = Modifier.align(Alignment.TopCenter),
            )

            // Celebratory floating reward burst overlay
            RewardBurstOverlay(
                event = state.rewardBurstEvent,
                onDismiss = { viewModel.clearRewardBurst() },
            )

            // In-window preview for hidden BOSS/TREE/LEDGER tabs during the walkthrough (stays below OnboardingPreviewOverlay)
            val previewTab = walkthroughPreviewTab
            if (state.showOnboardingPreview && previewTab != null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(semantics.canvas)
                        .statusBarsPadding()
                        .navigationBarsPadding(),
                ) {
                    val previewPad = PaddingValues(bottom = 24.dp)
                    when (previewTab) {
                        HabitatTabId.BOSS -> BossScreen(
                            state = state,
                            viewModel = viewModel,
                            anchorRegistry = anchorRegistry,
                            bottomPadding = previewPad,
                            selectedCategory = bossCategoryTab,
                            onSelectCategory = { bossCategoryTab = it },
                        )
                        HabitatTabId.TREE -> SkillTreeScreen(
                            state = state,
                            viewModel = viewModel,
                            anchorRegistry = anchorRegistry,
                            bottomPadding = previewPad,
                            controlledViewMode = aspectViewMode,
                            onSelectViewMode = { aspectViewMode = it },
                        )
                        HabitatTabId.LEDGER -> LedgerScreen(
                            state = state,
                            viewModel = viewModel,
                            anchorRegistry = anchorRegistry,
                            bottomPadding = previewPad,
                        )
                        else -> Unit
                    }
                }
            }

            if (state.showOnboardingPreview) {
                OnboardingPreviewOverlay(
                    state = state,
                    viewModel = viewModel,
                    onApplyStep = applyWalkthroughStep,
                    onScrollToAnchor = scrollToWalkthroughAnchor,
                    onFinish = {
                        OnboardingPrefs.markCompleted(context)
                        closeWalkthroughTransientOverlays()
                        savedAtmosphericExpanded?.let { atmosphericExpanded = it }
                        savedAtmosphericExpanded = null
                        jumpToTabInstant(HabitatTabId.FOCUS)
                        shellScope.launch { homeListState.scrollToItem(0) }
                        viewModel.setShowOnboardingPreview(false)
                    },
                    onSkip = {
                        OnboardingPrefs.markCompleted(context)
                        closeWalkthroughTransientOverlays()
                        savedAtmosphericExpanded?.let { atmosphericExpanded = it }
                        savedAtmosphericExpanded = null
                        viewModel.setShowOnboardingPreview(false)
                    },
                )
            }
        }

        // --- Modal Bottom Sheets & Receipt Dialog ---

        state.pendingPassSheet?.let { pendingPass ->
            PassConfirmSheet(
                passType = pendingPass,
                state = state,
                viewModel = viewModel,
                onDismiss = { viewModel.dismissPassConfirm() },
            )
        }

        if (state.showLedgerSheet) {
            LedgerHistorySheet(
                state = state,
                viewModel = viewModel,
                onDismiss = { viewModel.setShowLedgerSheet(false) },
            )
        }

        if (state.showTaskGateSheet) {
            TaskGateSheet(
                state = state,
                viewModel = viewModel,
                onDismiss = { viewModel.setShowTaskGateSheet(false) },
            )
        }

        if (state.showCameraProofSheet) {
            CameraProofSheet(
                state = state,
                viewModel = viewModel,
                onDismiss = { viewModel.setShowCameraProofSheet(false) },
            )
        }

        if (state.showProofGallerySheet) {
            ProofGallerySheet(
                state = state,
                viewModel = viewModel,
                onDismiss = { viewModel.setShowProofGallerySheet(false) },
            )
        }

        if (state.showProfileSheet) {
            ProfileRankSheet(
                state = state,
                onDismiss = { viewModel.setShowProfileSheet(false) },
            )
        }

        if (state.showSyncSheet) {
            SyncBackupSheet(
                state = state,
                viewModel = viewModel,
                onDismiss = { viewModel.setShowSyncSheet(false) },
            )
        }

        if (state.showParkThoughtSheet) {
            ParkThoughtSheet(
                state = state,
                viewModel = viewModel,
                onDismiss = { viewModel.setShowParkThoughtSheet(false) },
            )
        }

        if (state.showSystemApiSheet) {
            SystemApiSheet(
                snapshot = systemApiSnapshot,
                diagLogs = state.diagLogs,
                onRetryBind = { appContainer.systemApiHub.retryBind() },
                onRunTestPing = { appContainer.systemApiHub.runTestPing() },
                onDismiss = { viewModel.setShowSystemApiSheet(false) },
                onRawQuery = { key -> appContainer.curboxClient.queryRaw(key) },
                onRawList = { key -> appContainer.curboxClient.listRaw(key) },
                onRequestCurboxApproval = launchCurboxApproval,
                onOpenCurboxSettings = openCurboxSettings,
                onSelectCurboxPackage = { pkg -> appContainer.curboxClient.selectInstallation(pkg) },
                onToggleUnlockCondition = toggleUnlockCondition,
                onGrantShizuku = grantShizuku,
                onOpenShizuku = openShizuku,
            )
        }

        if (state.showAgendaScreen) {
            AgendaScreen(
                state = state,
                viewModel = viewModel,
                onDismiss = { viewModel.setShowAgendaScreen(false) },
            )
        }

        if (state.showSystemSurfacesSheet) {
            SystemSurfacesSheet(
                state = state,
                viewModel = viewModel,
                onDismiss = { viewModel.setShowSystemSurfacesSheet(false) },
            )
        }

        if (state.showBossSheet) {
            BossEncounterSheet(
                state = state,
                viewModel = viewModel,
                onDismiss = { viewModel.setShowBossSheet(false) },
                selectedCategory = bossCategoryTab,
                onSelectCategory = { bossCategoryTab = it },
            )
        }

        if (state.showTreeSheet) {
            SkillTreeSheet(
                state = state,
                viewModel = viewModel,
                onDismiss = { viewModel.setShowTreeSheet(false) },
                controlledViewMode = aspectViewMode,
                onSelectViewMode = { aspectViewMode = it },
            )
        }

        if (state.showForfeitDialog) {
            ForfeitHoldDialog(
                state = state,
                onConfirmForfeit = { viewModel.forfeitActiveFocus() },
                onDismiss = { viewModel.setShowForfeitDialog(false) },
            )
        }

        if (state.showDeskClock) {
            DeskClockOverlay(
                state = state,
                viewModel = viewModel,
            )
        }

        if (state.showCommandPalette) {
            QuickCommandPalette(
                state = state,
                viewModel = viewModel,
                onJumpToTab = jumpToTab,
                onDismiss = { viewModel.setShowCommandPalette(false) },
            )
        }

        val receipt = state.pendingReceipt
        if (state.showReceiptDialog && receipt != null) {
            SessionReceiptDialog(
                receipt = receipt,
                onDismiss = { viewModel.dismissReceiptDialog() },
                onToggleThought = { viewModel.toggleParkedThought(it) },
            )
        }

        // Full-screen Settings overlay opened from top-right gear icon
        if (showSettingsOverlay) {
            var showLockRules by remember { mutableStateOf(false) }
            BackHandler { showSettingsOverlay = false }
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(semantics.canvas)
                    .statusBarsPadding()
                    .navigationBarsPadding(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(
                        onClick = { showSettingsOverlay = false },
                        modifier = Modifier.size(48.dp).testTag("settings_close_back"),
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                    Text(
                        text = "Settings",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        modifier = Modifier.weight(1f),
                    )
                    androidx.compose.material3.TextButton(
                        onClick = { showLockRules = !showLockRules },
                        modifier = Modifier.height(48.dp).testTag("settings_toggle_lock_rules"),
                    ) {
                        Text(if (showLockRules) "Hide Rules" else "Anki & Rules")
                    }
                }
                if (showLockRules) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp),
                    ) {
                        AnkiSettingsCard(
                            accessState = ankiAccessState,
                            prefs = ankiPrefs,
                            deckCount = ankiDecks.size,
                            onRequestPermission = requestAnkiPermission,
                            onRefresh = { viewModel.refreshAnki() },
                            onUpdatePrefs = { transform -> appContainer.ankiRepository.updatePrefs(transform) },
                        )
                        LockRulesSettingsCard(
                            rules = timeBankRules,
                            onUpdateRules = { transform -> appContainer.timeBankStore.updateRules(transform) },
                        )
                    }
                }
                Box(modifier = Modifier.weight(1f)) {
                    SettingsScreen(
                        state = state,
                        viewModel = viewModel,
                        listState = settingsListState,
                        windowSizeTier = rootWindowSizeTier.value,
                        contentBottomPadding = PaddingValues(bottom = 24.dp),
                        onJumpToTab = { tab ->
                            showSettingsOverlay = false
                            jumpToTab(tab)
                        },
                        selectedInnerTab = settingsInnerTab,
                        onSelectInnerTab = { settingsInnerTab = it },
                        styleStore = styleStore,
                        styleState = styleState,
                        onReplayWalkthrough = {
                            showSettingsOverlay = false
                            viewModel.setShowOnboardingPreview(true)
                        },
                        customHubSection = customHubSection,
                        onSelectCustomHubSection = { customHubSection = it },
                        atmosphericExpanded = atmosphericExpanded,
                        onToggleAtmosphericExpanded = { atmosphericExpanded = it },
                        walkthroughRequesters = walkthroughRequesters,
                        systemApiSnapshot = systemApiSnapshot,
                        onRequestCurboxApproval = launchCurboxApproval,
                        onOpenCurboxSettings = openCurboxSettings,
                        onGrantShizuku = grantShizuku,
                        onOpenShizuku = openShizuku,
                    )
                }
            }
        }

        if (showTimeBankSheet) {
            TimeBankSheet(
                bankedMinutes = bankedMinutes,
                goldBalance = state.gold,
                goldUnit = copy.currencyUnit,
                fatigueMultiplier = state.escalationMultiplierFor(PassType.HOUR),
                rules = timeBankRules,
                onUseBumTime = { mins -> viewModel.spendBumTime(mins) },
                onBuyWithGold = { mins -> viewModel.exchangeGoldForBumTime(mins) },
                onDismiss = { showTimeBankSheet = false },
            )
        }

        // Global long-press & ? Inspect Mode explainer overlay
        HabitatHintOverlay(
            controller = hintController,
            onJumpToTab = jumpToTab,
        )
    }
}
