package com.habitat.companion.app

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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Storefront
import com.habitat.companion.feature.anki.AnkiContract
import com.habitat.companion.feature.lockdown.TimeBankEngine
import com.habitat.companion.feature.lockdown.AnkiSettingsCard
import com.habitat.companion.feature.lockdown.EssentialsAllowlistCard
import com.habitat.companion.feature.lockdown.LockCommandScreen
import com.habitat.companion.feature.lockdown.LockRulesSettingsCard
import com.habitat.companion.feature.lockdown.LockdownTopStrip
import com.habitat.companion.feature.lockdown.LogHubScreen
import com.habitat.companion.feature.lockdown.QuestsHubScreen
import com.habitat.companion.feature.lockdown.QuestsSubTab
import com.habitat.companion.feature.lockdown.SettingChangeSubmission
import com.habitat.companion.feature.lockdown.SettingsChangeDelayCard
import com.habitat.companion.feature.lockdown.SettingsChangeDelayEngine
import com.habitat.companion.feature.lockdown.SettingsChangeDirection
import com.habitat.companion.feature.lockdown.TimeBankSheet
import com.habitat.companion.feature.lockdown.WeekendPreset
import com.habitat.companion.feature.tasks.ScheduleImportSheet
import com.habitat.companion.ui.state.PassType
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
import androidx.compose.runtime.saveable.rememberSaveable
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.habitat.companion.ui.components.AmbientDustParticlesCanvas
import com.habitat.companion.ui.components.DotMatrixAnchorRegistry
import com.habitat.companion.ui.components.DotMatrixController
import com.habitat.companion.core.theme.habitatEdgeBackGuard
import com.habitat.companion.core.theme.habitatTabTransition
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
import com.habitat.companion.ui.components.dotMatrixTouchSource
import com.habitat.companion.ui.components.habitatPress
import com.habitat.companion.ui.components.resolveEffectiveFrameConfig
import com.habitat.companion.ui.components.shapeFor
import com.habitat.companion.core.database.LocalHabitatStyle
import com.habitat.companion.feature.lockdown.DeskClockOverlay
import com.habitat.companion.feature.lockdown.ForfeitHoldDialog
import com.habitat.companion.feature.settings.HintTipsController
import com.habitat.companion.feature.settings.HintTipsStore
import com.habitat.companion.feature.settings.LocalHintTipsController
import com.habitat.companion.feature.settings.LocalSpotlightTourController
import com.habitat.companion.feature.settings.OnboardingPrefs
import com.habitat.companion.feature.settings.OnboardingPreviewOverlay
import com.habitat.companion.feature.lockdown.QuickCommandPalette
import com.habitat.companion.feature.lockdown.RewardBurstOverlay
import com.habitat.companion.feature.lockdown.SessionReceiptDialog
import com.habitat.companion.feature.settings.SettingsCategoryId
import com.habitat.companion.feature.settings.SpotlightTourController
import com.habitat.companion.feature.settings.TourRoute
import com.habitat.companion.feature.settings.WalkthroughTourId
import com.habitat.companion.feature.tasks.AgendaScreen
import com.habitat.companion.feature.rpg.AspectViewMode
import com.habitat.companion.feature.rpg.BossCategoryTab
import com.habitat.companion.feature.rpg.BossEncounterSheet
import com.habitat.companion.feature.rpg.BossScreen
import com.habitat.companion.feature.settings.CustomizationHubSection
import com.habitat.companion.feature.lockdown.HomeScreen
import com.habitat.companion.feature.lockdown.LedgerScreen
import com.habitat.companion.feature.settings.SettingsInnerTab
import com.habitat.companion.feature.settings.SettingsScreen
import com.habitat.companion.feature.rpg.ShopScreen
import com.habitat.companion.feature.rpg.SkillTreeScreen
import com.habitat.companion.feature.rpg.SkillTreeSheet
import com.habitat.companion.feature.proofs.CameraProofSheet
import com.habitat.companion.feature.proofs.ProofGallerySheet
import com.habitat.companion.feature.lockdown.LedgerHistorySheet
import com.habitat.companion.feature.lockdown.ParkThoughtSheet
import com.habitat.companion.feature.lockdown.PassConfirmSheet
import com.habitat.companion.feature.rpg.ProfileRankSheet
import com.habitat.companion.core.sync.SyncTransportKind
import com.habitat.companion.core.runtime.FocusSessionForegroundService
import com.habitat.companion.feature.settings.SyncBackupSheet
import com.habitat.companion.feature.settings.SyncStatusPill
import com.habitat.companion.feature.settings.SystemApiSheet
import com.habitat.companion.feature.settings.SystemApiStatusPill
import com.habitat.companion.feature.settings.SystemSurfacesSheet
import com.habitat.companion.feature.lockdown.TaskGateSheet
import com.habitat.companion.ui.state.BossPhase
import com.habitat.companion.ui.state.CurboxConnectionState
import com.habitat.companion.ui.state.FocusState
import com.habitat.companion.ui.state.HabitatTabId
import com.habitat.companion.ui.state.HabitatUiState
import com.habitat.companion.ui.state.HabitatViewModel
import com.habitat.companion.ui.state.HomeSpotlightMode
import com.habitat.companion.ui.state.NavBarPosition
import com.habitat.companion.ui.state.PreviewStateMode
import com.habitat.companion.core.theme.CustomFontVault
import com.habitat.companion.core.theme.HabitatCompanionTheme
import com.habitat.companion.core.theme.HabitatHaptics
import com.habitat.companion.core.theme.HabitatMotion
import com.habitat.companion.core.theme.HabitatTheme
import com.habitat.companion.core.theme.LocalHabitatHapticsEnabled
import com.habitat.companion.core.theme.NavigationChromeStyle
import com.habitat.companion.core.theme.ThemeDisplayMode
import com.habitat.companion.core.theme.ThemePolarity
import com.habitat.companion.core.theme.TypographyPairing
import com.habitat.companion.core.theme.WindowSizeTier
import com.habitat.companion.core.theme.copy
import com.habitat.companion.core.theme.habitatTypographyFor
import com.habitat.companion.core.theme.resolveWindowSizeTier
import com.habitat.companion.ui.components.FloatingLiveFocusBar
import com.habitat.companion.ui.components.HabitatBurstController
import com.habitat.companion.ui.components.HabitatBurstOverlay
import com.habitat.companion.ui.components.LocalBurstController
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
            val displayMode = remember(state.themeDisplayMode) {
                ThemeDisplayMode.fromName(state.themeDisplayMode)
            }
            val effectivePolarity = when (displayMode) {
                ThemeDisplayMode.AUTO -> ThemePolarity.AUTO
                ThemeDisplayMode.PAPER_LIGHT -> ThemePolarity.LIGHT
                ThemeDisplayMode.DARK_SLATE, ThemeDisplayMode.PURE_BLACK_AMOLED -> ThemePolarity.DARK
            }
            val effectiveDark = when (effectivePolarity) {
                ThemePolarity.AUTO -> systemDark
                ThemePolarity.DARK -> true
                ThemePolarity.LIGHT -> false
            }
            val effectiveAmoled = effectiveDark && (state.amoledInk || displayMode == ThemeDisplayMode.PURE_BLACK_AMOLED)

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

            val typographyOverride = remember(state.typographyPairing, state.customFontPath) {
                val pairing = TypographyPairing.fromName(state.typographyPairing)
                val (displayFam, bodyFam) = CustomFontVault.resolvePairing(pairing, state.customFontPath)
                habitatTypographyFor(displayFam, bodyFam)
            }

            HabitatCompanionTheme(
                preset = state.themePreset,
                tone = state.themeTone,
                polarity = effectivePolarity,
                amoledEnabled = effectiveAmoled,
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
                motionTuning = state.motionTuning,
                typographyOverride = typographyOverride,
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
    HabitatTabId.FOCUS -> HabitatNavDestination(tabId, "Home", Icons.Rounded.Home, Icons.Outlined.Home)
    HabitatTabId.PLUGINS -> HabitatNavDestination(tabId, "Tasks", Icons.Rounded.CheckCircle, Icons.Outlined.CheckCircle)
    HabitatTabId.SHOP -> HabitatNavDestination(tabId, "Shop", Icons.Rounded.Storefront, Icons.Outlined.Storefront)
    HabitatTabId.LEDGER -> HabitatNavDestination(tabId, "More", Icons.AutoMirrored.Rounded.ReceiptLong, Icons.AutoMirrored.Outlined.ReceiptLong)
    HabitatTabId.SETTINGS -> HabitatNavDestination(tabId, "Settings", Icons.Rounded.Settings, Icons.Outlined.Settings)
    HabitatTabId.BOSS -> HabitatNavDestination(tabId, label, Icons.Rounded.Shield, Icons.Outlined.Shield)
    HabitatTabId.TREE -> HabitatNavDestination(tabId, label, Icons.Rounded.AccountTree, Icons.Outlined.AccountTree)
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
        listOf(
            HabitatTabId.FOCUS,
            HabitatTabId.PLUGINS,
            HabitatTabId.SHOP,
            HabitatTabId.LEDGER,
            HabitatTabId.SETTINGS,
        )
    }
    val navDestinations = remember(activeTabs, copy) {
        activeTabs.map { id -> destinationForTab(id, copy.tabLabel(id)) }
    }
    var selectedTabId by rememberSaveable { mutableStateOf(HabitatTabId.FOCUS) }
    var questsSubTab by rememberSaveable { mutableStateOf(QuestsSubTab.TODAY) }
    var showTimeBankSheet by remember { mutableStateOf(false) }
    var showScheduleImportSheet by remember { mutableStateOf(false) }
    var pendingScrollTab by remember { mutableStateOf<HabitatTabId?>(null) }
    var pendingInstantScroll by remember { mutableStateOf(false) }
    var walkthroughPreviewTab by remember { mutableStateOf<HabitatTabId?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }
    val dotController = remember { DotMatrixController() }
    val burstController = remember { HabitatBurstController() }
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
    val essentialsAllowlist by appContainer.timeBankStore.essentialsAllowlist.collectAsStateWithLifecycle()
    val lastEmergencyOverrideAtMs by appContainer.timeBankStore.lastEmergencyOverrideAtMs.collectAsStateWithLifecycle()
    val pendingDelayChanges by appContainer.settingsChangeDelayStore.pendingChanges.collectAsStateWithLifecycle()
    val endOfUnitBlock by appContainer.endOfUnitBlockStore.state.collectAsStateWithLifecycle()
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
    val layoutOrderStore = appContainer.layoutOrderStore
    val layoutOrderState by layoutOrderStore.state.collectAsStateWithLifecycle()
    val curboxBlockGroups by appContainer.curboxClient.blockGroupsFlow.collectAsStateWithLifecycle()
    var syncGroupMap by remember { mutableStateOf(appContainer.syncPrefsStore.getLocalCurboxGroupMap()) }
    var themeSyncEnabled by remember { mutableStateOf(appContainer.syncPrefsStore.getCategoryToggles().appearancePrefs) }
    val hintTipsStore = remember(context) { HintTipsStore(context) }
    val hintTipsState by hintTipsStore.state.collectAsStateWithLifecycle()
    var activeTourId by rememberSaveable { mutableStateOf(WalkthroughTourId.QUICK_START) }
    var selectedSettingsCategory by rememberSaveable { mutableStateOf<SettingsCategoryId?>(null) }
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
    var settingsInnerTab by rememberSaveable { mutableStateOf(SettingsInnerTab.GENERAL) }
    var bossCategoryTab by rememberSaveable { mutableStateOf(BossCategoryTab.ACTIVE) }
    var aspectViewMode by rememberSaveable { mutableStateOf(AspectViewMode.TREE) }
    var customHubSection by rememberSaveable { mutableStateOf(CustomizationHubSection.THEME) }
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

    val navigateTourRoute: (TourRoute) -> Unit = { route ->
        closeWalkthroughTransientOverlays()
        when (route) {
            TourRoute.HOME -> jumpToTabInstant(HabitatTabId.FOCUS)
            TourRoute.TASKS -> if (HabitatTabId.PLUGINS in activeTabs) jumpToTabInstant(HabitatTabId.PLUGINS)
            TourRoute.SHOP -> if (HabitatTabId.SHOP in activeTabs) jumpToTabInstant(HabitatTabId.SHOP)
            TourRoute.MORE -> if (HabitatTabId.LEDGER in activeTabs) jumpToTabInstant(HabitatTabId.LEDGER)
            TourRoute.SETTINGS_HUB -> {
                selectedSettingsCategory = null
                if (HabitatTabId.SETTINGS in activeTabs) jumpToTabInstant(HabitatTabId.SETTINGS)
            }
            TourRoute.SETTINGS_APPEARANCE -> {
                selectedSettingsCategory = SettingsCategoryId.APPEARANCE_FEEL
                settingsInnerTab = SettingsInnerTab.CUSTOMIZATION
                if (HabitatTabId.SETTINGS in activeTabs) jumpToTabInstant(HabitatTabId.SETTINGS)
            }
            TourRoute.SETTINGS_LOCK_CURBOX -> {
                selectedSettingsCategory = SettingsCategoryId.LOCKDOWN_CURBOX
                settingsInnerTab = SettingsInnerTab.GENERAL
                if (HabitatTabId.SETTINGS in activeTabs) jumpToTabInstant(HabitatTabId.SETTINGS)
            }
            TourRoute.SETTINGS_STUDY_AI -> {
                selectedSettingsCategory = SettingsCategoryId.STUDY_TASKS_AI
                settingsInnerTab = SettingsInnerTab.GENERAL
                if (HabitatTabId.SETTINGS in activeTabs) jumpToTabInstant(HabitatTabId.SETTINGS)
            }
            TourRoute.SETTINGS_SYNC -> {
                selectedSettingsCategory = SettingsCategoryId.DEVICES_SYNC
                settingsInnerTab = SettingsInnerTab.GENERAL
                if (HabitatTabId.SETTINGS in activeTabs) jumpToTabInstant(HabitatTabId.SETTINGS)
            }
            TourRoute.SETTINGS_LAYOUT_TOOLS -> {
                selectedSettingsCategory = SettingsCategoryId.LAYOUT_HELP_TOOLS
                settingsInnerTab = SettingsInnerTab.GENERAL
                if (HabitatTabId.SETTINGS in activeTabs) jumpToTabInstant(HabitatTabId.SETTINGS)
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
        LocalBurstController provides burstController,
        LocalDotMatrixAnchorRegistry provides anchorRegistry,
        LocalFrameConfig provides effectiveFrameConfig,
        LocalHintController provides hintController,
        LocalHintTipsController provides HintTipsController(
            state = hintTipsState,
            onDismissTip = { tipId -> hintTipsStore.dismissTip(tipId) },
        ),
        LocalHabitatStyle provides styleState,
        LocalHabitatHapticsEnabled provides styleState.hapticsEnabled,
        LocalSpotlightTourController provides tourController,
        com.habitat.companion.core.theme.LocalChildGestureLock provides remember { com.habitat.companion.core.theme.ChildGestureLockState() },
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

                // Ambient fog & dust particles strictly gated to opt-in Abyssal Mode
                if (styleState.isAbyssal && styleState.ambientDustParticlesEnabled && !state.effectiveReduceMotion) {
                    AmbientDustParticlesCanvas(
                        tintColor = MaterialTheme.colorScheme.onSurface,
                        fogColor = MaterialTheme.colorScheme.primary,
                        reduceMotion = false,
                        intensity = 1.0f,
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
                            pagerPositionProvider = { livePagerPosition },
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
                        val childGestureLock = com.habitat.companion.core.theme.LocalChildGestureLock.current
                        val isRtl = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl
                        val motionTuning = com.habitat.companion.core.theme.LocalHabitatMotionTuning.current
                        val effTabTransition = com.habitat.companion.core.theme.effectiveTabTransitionStyle(
                            requested = motionTuning.tabTransitionStyle,
                            inAppReduceMotion = motionTuning.reduceMotion,
                            osAnimatorScale = motionTuning.osAnimatorScale,
                        )
                        val pagerState = rememberPagerState(
                            initialPage = safeSelectedIndex,
                            pageCount = { activeTabs.size.coerceAtLeast(1) },
                        )

                        var lastDetentPage by remember { androidx.compose.runtime.mutableIntStateOf(safeSelectedIndex) }
                        val rootView = androidx.compose.ui.platform.LocalView.current
                        val rootHaptics = androidx.compose.ui.platform.LocalHapticFeedback.current
                        LaunchedEffect(pagerState, activeTabs) {
                            snapshotFlow { pagerState.currentPage + pagerState.currentPageOffsetFraction }
                                .collect { pos ->
                                    val maxP = (activeTabs.size - 1).coerceAtLeast(0).toFloat()
                                    if (pos.isFinite()) {
                                        val clampedPos = pos.coerceIn(0f, maxP)
                                        livePagerPosition = clampedPos
                                        val nearest = kotlin.math.round(clampedPos).toInt()
                                        if (pagerState.isScrollInProgress && nearest != lastDetentPage) {
                                            lastDetentPage = nearest
                                            com.habitat.companion.core.theme.HabitatFeedback.rulerDetent(
                                                view = rootView,
                                                haptics = rootHaptics,
                                                major = false,
                                                reduceMotion = motionTuning.effectiveReduceMotion,
                                            )
                                        }
                                    }
                                }
                        }

                        LaunchedEffect(pagerState, activeTabs) {
                            snapshotFlow { pagerState.settledPage }
                                .collect { page ->
                                    lastDetentPage = page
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
                                val instant = pendingInstantScroll || !motionTuning.animateTabOnTap || motionTuning.effectiveReduceMotion
                                if (instant) {
                                    pagerState.scrollToPage(idx)
                                } else {
                                    pagerState.animateScrollToPage(
                                        page = idx,
                                        animationSpec = com.habitat.companion.core.theme.resolveSpatialSpring(
                                            snappiness = motionTuning.springSnappiness,
                                            speed = motionTuning.tabSwitchSpeed,
                                        ),
                                    )
                                }
                                selectedTabId = target
                            }
                            pendingInstantScroll = false
                            pendingScrollTab = null
                        }

                        BackHandler(
                            enabled = activeTabId != HabitatTabId.FOCUS &&
                                state.activeFocus == null &&
                                !anySheetOpen &&
                                !state.showOnboardingPreview,
                        ) {
                            jumpToTab(HabitatTabId.FOCUS)
                        }

                        HorizontalPager(
                            state = pagerState,
                            beyondViewportPageCount = 1,
                            userScrollEnabled = motionTuning.swipeMainTabsEnabled &&
                                !childGestureLock.isLocked &&
                                activeTabId != HabitatTabId.LEDGER &&
                                !(windowSizeTier == WindowSizeTier.EXPANDED && activeTabId == HabitatTabId.SETTINGS),
                            key = { page -> activeTabs.getOrNull(page)?.name ?: "fallback_$page" },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .habitatEdgeBackGuard(edgeGuardDp = motionTuning.edgeGuardDp),
                        ) { page ->
                            val pageAccent = MaterialTheme.colorScheme.primary
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .habitatTabTransition(
                                        style = effTabTransition,
                                        pageOffsetProvider = {
                                            (pagerState.currentPage - page) + pagerState.currentPageOffsetFraction
                                        },
                                        accentColor = pageAccent,
                                        isRtl = isRtl,
                                        parallaxDepth = motionTuning.parallaxDepth,
                                        tiltIntensity = motionTuning.tiltIntensity,
                                        reduceMotion = motionTuning.effectiveReduceMotion,
                                    ),
                            ) {
                            when (activeTabs.getOrNull(page) ?: HabitatTabId.FOCUS) {
                                HabitatTabId.FOCUS -> LockCommandScreen(
                                    state = state,
                                    viewModel = viewModel,
                                    bankedMinutes = bankedMinutes,
                                    rules = timeBankRules,
                                    activeBumWindow = activeBumWindow,
                                    lastEmergencyOverrideAtMs = lastEmergencyOverrideAtMs,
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
                                    onJumpToBoss = { jumpToTab(HabitatTabId.LEDGER) },
                                    onOpenSystemApi = { viewModel.setShowSystemApiSheet(true) },
                                    onOpenSync = { viewModel.setShowSyncSheet(true) },
                                    timeBankSummary = timeBankSummary,
                                    challengesAndBossesEnabled = styleState.challengesAndBossesEnabled,
                                    onTriggerQuickCommand = { showTimeBankSheet = true },
                                    onRefreshAll = {
                                        viewModel.refreshUnifiedTasks()
                                        viewModel.refreshCalendarFromDevice()
                                        viewModel.refreshAnki()
                                    },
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
                                    categoryEarnedToday = timeBankSummary.categoryEarnedToday,
                                    onOpenScheduleImport = { showScheduleImportSheet = true },
                                    onOpenProofGallery = { viewModel.setShowProofGallerySheet(true) },
                                    endOfUnitBlock = endOfUnitBlock,
                                    onStartEndOfUnitBlock = { title, cat, mode ->
                                        appContainer.endOfUnitBlockStore.startBlock(
                                            title = title,
                                            category = cat,
                                            proofMode = mode,
                                        )
                                        viewModel.emitSnackbar("Started untimed End-of-Unit Block: $title")
                                    },
                                    onCompleteEndOfUnitBlock = {
                                        viewModel.openCameraProofForTask(endOfUnitBlock.blockId)
                                    },
                                    onDiscardEndOfUnitBlock = {
                                        appContainer.endOfUnitBlockStore.clearBlock()
                                        viewModel.emitSnackbar("Discarded active End-of-Unit Block.")
                                    },
                                )
                                HabitatTabId.SHOP -> ShopScreen(
                                    state = state,
                                    viewModel = viewModel,
                                    listState = shopListState,
                                    windowSizeTier = windowSizeTier,
                                    contentBottomPadding = bottomPad,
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
                                    state = state,
                                    viewModel = viewModel,
                                    anchorRegistry = anchorRegistry,
                                    showBosses = styleState.challengesAndBossesEnabled,
                                    bossCategoryTab = bossCategoryTab,
                                    onSelectBossCategory = { bossCategoryTab = it },
                                    aspectViewMode = aspectViewMode,
                                    onSelectAspectViewMode = { aspectViewMode = it },
                                    sectionOrder = layoutOrderState.moreSectionOrder,
                                    onRestoreBosses = {
                                        com.habitat.companion.feature.settings.ModuleVisibilityCoordinator.restoreBossesEverywhere(
                                            setGlobalEnabled = { styleStore.setChallengesAndBossesEnabled(it) },
                                            updateLayout = { layoutOrderStore.update(it) },
                                            setHomeBossCard = { viewModel.setShowBossCardOnHome(it) },
                                        )
                                        viewModel.emitSnackbar("Challenges & 52 Weekly Bosses restored!")
                                    },
                                )
                                HabitatTabId.SETTINGS -> {
                                    val submitDelayedRule: (String, String, String, SettingsChangeDirection, () -> Unit) -> Unit = { key, label, jsonVal, dir, applyNow ->
                                        val res = appContainer.settingsChangeDelayStore.submitChange(
                                            settingKey = key,
                                            label = label,
                                            newValueJson = jsonVal,
                                            direction = dir,
                                            activeDelaySeconds = timeBankRules.settingsChangeDelaySeconds,
                                            applyNow = applyNow,
                                        )
                                        when (res) {
                                            is SettingChangeSubmission.AppliedImmediately -> {
                                                if (res.cancelledPendingCount > 0) {
                                                    viewModel.emitSnackbar("Stricter rule applied · cancelled ${res.cancelledPendingCount} weaker pending change(s).")
                                                }
                                            }
                                            is SettingChangeSubmission.QueuedBehindDelay -> {
                                                val waitLabel = SettingsChangeDelayEngine.formatDelayLabel(timeBankRules.settingsChangeDelaySeconds)
                                                viewModel.emitSnackbar("Queued '$label' behind $waitLabel Change Delay.")
                                            }
                                        }
                                    }
                                    val applyReadyDelayedChange: (String) -> Unit = { id ->
                                        val ready = appContainer.settingsChangeDelayStore.consumeReadyChange(id)
                                        if (ready == null) {
                                            viewModel.emitSnackbar("Timer still cooling down on monotonic clock.")
                                        } else {
                                            appContainer.timeBankStore.updateRules { r ->
                                                when (ready.settingKey) {
                                                    "focusMinutesPer25" -> r.copy(focusMinutesPer25 = ready.newValueJson.toIntOrNull() ?: r.focusMinutesPer25)
                                                    "aiProofBonusMinutes" -> r.copy(aiProofBonusMinutes = ready.newValueJson.toIntOrNull() ?: r.aiProofBonusMinutes)
                                                    "goldCostPer10Min" -> r.copy(goldCostPer10Min = ready.newValueJson.toIntOrNull() ?: r.goldCostPer10Min)
                                                    "weekendPreset" -> r.copy(weekendPreset = WeekendPreset.entries.firstOrNull { it.name == ready.newValueJson } ?: r.weekendPreset)
                                                    "dailyCapLabMinutes" -> r.copy(dailyCapLabMinutes = ready.newValueJson.toIntOrNull() ?: r.dailyCapLabMinutes)
                                                    "dailyCapLectureMinutes" -> r.copy(dailyCapLectureMinutes = ready.newValueJson.toIntOrNull() ?: r.dailyCapLectureMinutes)
                                                    "requireProofPoseCheck" -> r.copy(requireProofPoseCheck = ready.newValueJson.toBooleanStrictOrNull() ?: r.requireProofPoseCheck)
                                                    "emergencyOverridePenaltyMinutes" -> r.copy(emergencyOverridePenaltyMinutes = ready.newValueJson.toIntOrNull() ?: r.emergencyOverridePenaltyMinutes)
                                                    "emergencyOverrideCooldownMinutes" -> r.copy(emergencyOverrideCooldownMinutes = ready.newValueJson.toIntOrNull() ?: r.emergencyOverrideCooldownMinutes)
                                                    "settingsChangeDelaySeconds" -> r.copy(settingsChangeDelaySeconds = ready.newValueJson.toIntOrNull() ?: r.settingsChangeDelaySeconds)
                                                    else -> r
                                                }
                                            }
                                            viewModel.emitSnackbar("Applied delayed change: ${ready.label}")
                                        }
                                    }
                                    LaunchedEffect(Unit) {
                                        appContainer.settingsChangeDelayStore.refreshClock()
                                    }
                                    SettingsScreen(
                                        state = state,
                                        viewModel = viewModel,
                                        listState = settingsListState,
                                        windowSizeTier = windowSizeTier,
                                        contentBottomPadding = bottomPad,
                                        onJumpToTab = jumpToTab,
                                        selectedInnerTab = settingsInnerTab,
                                        onSelectInnerTab = { settingsInnerTab = it },
                                        styleStore = styleStore,
                                        styleState = styleState,
                                        onReplayWalkthrough = {
                                            activeTourId = WalkthroughTourId.QUICK_START
                                            viewModel.setShowOnboardingPreview(true)
                                        },
                                        onStartTour = { tour ->
                                            activeTourId = tour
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
                                        layoutState = layoutOrderState,
                                        onMoveTab = { key, delta -> layoutOrderStore.update { it.moveTab(key, delta) } },
                                        onToggleTabVisible = { key -> layoutOrderStore.update { it.toggleTabVisible(key) } },
                                        onMoveMoreSection = { key, delta -> layoutOrderStore.update { it.moveMoreSection(key, delta) } },
                                        onResetLayout = { layoutOrderStore.resetAll() },
                                        onRestoreBossesEverywhere = {
                                            com.habitat.companion.feature.settings.ModuleVisibilityCoordinator.restoreBossesEverywhere(
                                                setGlobalEnabled = { styleStore.setChallengesAndBossesEnabled(it) },
                                                updateLayout = { layoutOrderStore.update(it) },
                                                setHomeBossCard = { viewModel.setShowBossCardOnHome(it) },
                                            )
                                            viewModel.emitSnackbar("Challenges & 52 Weekly Bosses enabled!")
                                        },
                                        curboxBlockGroups = curboxBlockGroups,
                                        curboxGroupMap = syncGroupMap,
                                        curboxExpectLocked = activeBumWindow == null,
                                        syncHealthOk = syncSnapshot.health == com.habitat.companion.core.sync.SyncHealthState.IDLE_SYNCED,
                                        ankiReady = ankiAccessState == com.habitat.companion.feature.anki.AnkiAccessState.CONNECTED,
                                        onSaveCurboxGroupMapping = { tier, gid ->
                                            val updated = syncGroupMap.withMapping(
                                                tier,
                                                (syncGroupMap.targetFor(tier) ?: com.habitat.companion.core.sync.LocalCurboxGroupTarget())
                                                    .copy(appBlockerGroupId = gid),
                                            )
                                            appContainer.syncPrefsStore.setLocalCurboxGroupMap(updated)
                                            syncGroupMap = updated
                                        },
                                        onReSyncCurbox = {
                                            appContainer.curboxClient.refresh()
                                        },
                                        onRunCurboxTestLock = { gid ->
                                            shellScope.launch {
                                                appContainer.curboxClient.setBlockGroupVerified(gid, true)
                                            }
                                        },
                                        onReleaseCurboxTestLock = { gid ->
                                            shellScope.launch {
                                                appContainer.curboxClient.setBlockGroupVerified(gid, false)
                                            }
                                        },
                                        themeSyncEnabled = themeSyncEnabled,
                                        onToggleThemeSync = { enabled ->
                                            themeSyncEnabled = enabled
                                            val updated = appContainer.syncPrefsStore.getCategoryToggles()
                                                .copy(appearancePrefs = enabled)
                                            appContainer.syncPrefsStore.setCategoryToggles(updated)
                                        },
                                        controlledCategory = selectedSettingsCategory,
                                        onControlledCategoryChange = { selectedSettingsCategory = it },
                                        showHintsAndTips = hintTipsState.showHintsAndTips,
                                        dismissedTipsCount = hintTipsState.dismissedTipIds.size,
                                        onToggleHintsAndTips = { hintTipsStore.setShowHintsAndTips(it) },
                                        onResetAllTips = {
                                            hintTipsStore.resetAllTips()
                                            viewModel.emitSnackbar("All contextual tips restored.")
                                        },
                                        studyAiContent = {
                                            AnkiSettingsCard(
                                                accessState = ankiAccessState,
                                                prefs = ankiPrefs,
                                                deckCount = ankiDecks.size,
                                                onRequestPermission = requestAnkiPermission,
                                                onRefresh = { viewModel.refreshAnki() },
                                                onUpdatePrefs = { transform -> appContainer.ankiRepository.updatePrefs(transform) },
                                            )
                                        },
                                        lockdownRulesContent = {
                                            SettingsChangeDelayCard(
                                                activeDelaySeconds = timeBankRules.settingsChangeDelaySeconds,
                                                pendingChanges = pendingDelayChanges,
                                                onSelectDelayPreset = { sec ->
                                                    submitDelayedRule(
                                                        "settingsChangeDelaySeconds",
                                                        "Change Delay → ${SettingsChangeDelayEngine.formatDelayLabel(sec)}",
                                                        "$sec",
                                                        SettingsChangeDelayEngine.classifyNumeric(timeBankRules.settingsChangeDelaySeconds, sec, higherIsStricter = true),
                                                    ) { appContainer.timeBankStore.updateRules { it.copy(settingsChangeDelaySeconds = sec) } }
                                                },
                                                onApplyReady = applyReadyDelayedChange,
                                                onCancelPending = { id ->
                                                    appContainer.settingsChangeDelayStore.cancelPending(id)
                                                    viewModel.emitSnackbar("Cancelled pending rule change.")
                                                },
                                            )
                                            LockRulesSettingsCard(
                                                rules = timeBankRules,
                                                onUpdateRules = { transform -> appContainer.timeBankStore.updateRules(transform) },
                                                onDelayedRuleChange = submitDelayedRule,
                                            )
                                            EssentialsAllowlistCard(
                                                items = essentialsAllowlist,
                                                onToggleItem = { id, enabled -> viewModel.toggleEssentialAllowlistItem(id, enabled) },
                                            )
                                        },
                                    )
                                }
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
                    }

                    if (showRail && railOnRight) {
                        HabitatNavRail(
                            destinations = navDestinations,
                            selectedTabId = activeTabId,
                            onSelect = jumpToTab,
                            showLabels = navConfig.showTabLabels,
                            barStyle = navConfig.compactBarStyle,
                            pagerPositionProvider = { livePagerPosition },
                        )
                    }
                }

                // Floating Live-Focus Bar (shown only while a sprint is active on non-Home tabs)
                val activeFocus = state.activeFocus
                if (state.floatingLiveFocusBarEnabled && activeFocus != null && activeTabId != HabitatTabId.FOCUS) {
                    FloatingLiveFocusBar(
                        title = activeFocus.loadoutLabel,
                        remainingSeconds = activeFocus.remainingSeconds,
                        progress = activeFocus.progress,
                        paused = activeFocus.paused,
                        onTapOpen = { jumpToTab(HabitatTabId.FOCUS) },
                        onTogglePause = { viewModel.togglePauseFocus() },
                        onStop = { viewModel.setShowForfeitDialog(true) },
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .widthIn(max = 520.dp)
                            .navigationBarsPadding()
                            .padding(bottom = if (showRail || dockOnTop) 18.dp else 94.dp),
                    )
                }

                // Bottom or Top floating dock strictly for Compact screens (<600dp)
                if (!showRail) {
                    val chromeStyle = remember(state.navigationChromeStyle) {
                        NavigationChromeStyle.fromName(state.navigationChromeStyle)
                    }
                    HabitatBottomDock(
                        destinations = navDestinations,
                        selectedTabId = activeTabId,
                        onSelect = jumpToTab,
                        onOpenCommandPalette = { viewModel.setShowCommandPalette(true) },
                        showLabels = navConfig.showTabLabels,
                        barStyle = navConfig.compactBarStyle,
                        navigationChromeStyle = chromeStyle,
                        pagerPositionProvider = { livePagerPosition },
                        onDoubleTapActive = { tab ->
                            when (com.habitat.companion.core.theme.TabDoubleTapAction.fromName(state.tabDoubleTapAction)) {
                                com.habitat.companion.core.theme.TabDoubleTapAction.SCROLL_TOP_OR_RESET -> {
                                    if (tab == HabitatTabId.SHOP) {
                                        shellScope.launch { shopListState.animateScrollToItem(0) }
                                    }
                                }
                                com.habitat.companion.core.theme.TabDoubleTapAction.QUICK_ACTION -> {
                                    viewModel.setShowCommandPalette(true)
                                }
                                com.habitat.companion.core.theme.TabDoubleTapAction.OFF -> Unit
                            }
                        },
                        onLongPressTab = {
                            if (com.habitat.companion.core.theme.TabLongPressAction.fromName(state.tabLongPressAction) ==
                                com.habitat.companion.core.theme.TabLongPressAction.QUICK_ACTION
                            ) {
                                viewModel.setShowCommandPalette(true)
                            }
                        },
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

                // Bounded <=24 GPU particle burst overlay above chrome (zero recomposition per frame)
                HabitatBurstOverlay(
                    controller = burstController,
                    modifier = Modifier.fillMaxSize(),
                )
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
            val isCompactRoot = rootWindowSizeTier.value == WindowSizeTier.COMPACT
            val floatingPillHasSettings = isCompactRoot &&
                NavigationChromeStyle.fromName(state.navigationChromeStyle) == NavigationChromeStyle.FLOATING_PILL &&
                HabitatTabId.SETTINGS in activeTabs
            LockdownTopStrip(
                activeBumWindow = activeBumWindow,
                studyFocusActive = state.activeFocus != null,
                studyFocusEndsLabel = state.activeFocus?.let {
                    TimeBankEngine.formatCountdownMmSs(it.remainingSeconds * 1_000L)
                }.orEmpty(),
                bankedMinutes = bankedMinutes,
                systemApiSnapshot = systemApiSnapshot,
                syncSnapshot = syncSnapshot,
                compactMode = isCompactRoot,
                onOpenTimeBank = { showTimeBankSheet = true },
                onOpenSystemApi = { viewModel.setShowSystemApiSheet(true) },
                onOpenSync = { viewModel.setShowSyncSheet(true) },
                onOpenSettings = { jumpToTab(HabitatTabId.SETTINGS) },
                onWindowExpired = {
                    appContainer.timeBankStore.reconcileMidnightRollover()
                    appContainer.timeBankStore.expireWindowIfElapsed()
                    viewModel.emitSnackbar("Bum Time ended — distractions re-locked.")
                },
                showSettingsGear = !floatingPillHasSettings,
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
                    tourId = activeTourId,
                    onNavigateRoute = navigateTourRoute,
                    onFinish = {
                        OnboardingPrefs.markCompleted(context)
                        closeWalkthroughTransientOverlays()
                        savedAtmosphericExpanded?.let { atmosphericExpanded = it }
                        savedAtmosphericExpanded = null
                        selectedSettingsCategory = null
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
                endOfUnitBlock = endOfUnitBlock,
                onEndOfUnitOutcome = { verified, reason, questionsAnswered, scoreText ->
                    appContainer.endOfUnitBlockStore.recordVerificationResult(
                        verified = verified,
                        reason = reason,
                        questionsAnswered = questionsAnswered,
                        scoreText = scoreText,
                    )
                },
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
                todayAvailableMinutes = timeBankSummary.todayAvailableMinutes,
                weekendPiggyBankMinutes = timeBankSummary.weekendPiggyBankMinutes,
                isWeekendNow = timeBankSummary.isWeekendNow,
                categoryEarnedToday = timeBankSummary.categoryEarnedToday,
                onSpendPiggyBank = { mins -> viewModel.spendBumTime(mins, usePiggyBank = true) },
            )
        }

        if (showScheduleImportSheet) {
            ScheduleImportSheet(
                geminiVerifier = appContainer.geminiProofVerifier,
                canWriteCalendar = viewModel.hasCalendarWritePermission(),
                onCommitItems = { items, writeCal -> viewModel.commitImportedSchedule(items, writeCal) },
                onDismiss = { showScheduleImportSheet = false },
            )
        }

        // Global long-press & ? Inspect Mode explainer overlay
        HabitatHintOverlay(
            controller = hintController,
            onJumpToTab = jumpToTab,
        )
    }
}
