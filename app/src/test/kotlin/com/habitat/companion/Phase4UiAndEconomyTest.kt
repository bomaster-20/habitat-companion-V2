package com.habitat.companion

import androidx.compose.ui.graphics.Color
import com.habitat.companion.core.database.HabitatStyleState
import com.habitat.companion.core.database.HabitatVisualStyleMode
import com.habitat.companion.core.database.PersistedAppearanceState
import com.habitat.companion.core.sync.ConflictAuditKind
import com.habitat.companion.core.sync.PairingKeyVault
import com.habitat.companion.core.sync.PairingVaultPayload
import com.habitat.companion.core.sync.SyncMergeEngine
import com.habitat.companion.core.sync.SyncedTimeBankEntry
import com.habitat.companion.core.theme.AccentIntensity
import com.habitat.companion.core.theme.DotMatrixPattern
import com.habitat.companion.core.theme.MotionPreset
import com.habitat.companion.core.theme.ShapeProfile
import com.habitat.companion.core.theme.ThemePolarity
import com.habitat.companion.core.theme.ThemePreset
import com.habitat.companion.feature.lockdown.CrossCheckGateResult
import com.habitat.companion.feature.lockdown.CrossCheckGateStatus
import com.habitat.companion.feature.lockdown.LockdownState
import com.habitat.companion.feature.lockdown.QuestsSubTab
import com.habitat.companion.feature.lockdown.SettingsChangeDelayEngine
import com.habitat.companion.feature.lockdown.TimeBankBucket
import com.habitat.companion.feature.lockdown.TimeBankEngine
import com.habitat.companion.feature.lockdown.TimeBankEntry
import com.habitat.companion.feature.lockdown.TimeBankEventKind
import com.habitat.companion.feature.lockdown.TimeBankRules
import com.habitat.companion.feature.lockdown.VacationPassCrossCheckEngine
import com.habitat.companion.feature.lockdown.filterQuestsForSubTab
import com.habitat.companion.feature.rpg.StippleCacheKey
import com.habitat.companion.feature.tasks.CalendarEventItem
import com.habitat.companion.feature.tasks.CalendarLinkStatus
import com.habitat.companion.feature.tasks.CalendarRole
import com.habitat.companion.feature.tasks.CalendarSnapshot
import com.habitat.companion.feature.tasks.ScheduleImportEngine
import com.habitat.companion.feature.tasks.TaskItemSource
import com.habitat.companion.feature.tasks.UnifiedTaskItem
import com.habitat.companion.feature.tasks.UnifiedTaskStatus
import com.habitat.companion.ui.state.AppearanceConfig
import com.habitat.companion.ui.state.BossId
import com.habitat.companion.ui.state.BossPhase
import com.habitat.companion.ui.state.HabitatTabId
import com.habitat.companion.ui.state.HabitatViewModel
import com.habitat.companion.ui.state.NavPreset
import com.habitat.companion.ui.state.NavigationConfig
import com.habitat.companion.ui.state.PassType
import com.habitat.companion.ui.state.PointCloudSlot
import com.habitat.companion.ui.state.ThemeTone
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class Phase4UiAndEconomyTest {

    @Test
    fun overdraftClamping_isDeterministicIdempotentAndExcludedFromEarnedToday() {
        val cairo = ZoneId.of("Africa/Cairo")
        val morning = ZonedDateTime.of(2026, 12, 24, 9, 0, 0, 0, cairo).toInstant().toEpochMilli()
        val entries = listOf(
            SyncedTimeBankEntry(
                eventId = "earn_focus_1",
                kind = TimeBankEventKind.FOCUS_EARNED.name,
                deltaMinutes = 10,
                label = "Focus 25m",
                timestampMs = morning,
                originDeviceId = "phone",
                category = "FOCUS",
                bucket = TimeBankBucket.TODAY,
            ),
            SyncedTimeBankEntry(
                eventId = "spend_phone_1",
                kind = TimeBankEventKind.BUM_TIME_SPENT.name,
                deltaMinutes = -10,
                label = "Phone Break",
                timestampMs = morning + 1_000L,
                originDeviceId = "phone",
                bucket = TimeBankBucket.TODAY,
            ),
            SyncedTimeBankEntry(
                eventId = "spend_tablet_1",
                kind = TimeBankEventKind.BUM_TIME_SPENT.name,
                deltaMinutes = -15,
                label = "Tablet Break",
                timestampMs = morning + 2_000L,
                originDeviceId = "tablet",
                bucket = TimeBankBucket.TODAY,
            ),
        )
        val policy = SyncMergeEngine.SyncCategoryCapPolicy(
            capsByCategory = emptyMap(),
            timezoneId = "Africa/Cairo",
            rolloverHour = 0,
        )
        val first = SyncMergeEngine.planPostMergeOverdraftClamping(entries, policy)
        assertEquals(1, first.clampEntries.size)
        val clamp = first.clampEntries.single()
        assertEquals(TimeBankEventKind.OVERDRAFT_CLAMPED.name, clamp.kind)
        assertEquals(15, clamp.deltaMinutes)
        assertEquals("overdraft_today_2026-12-24", clamp.eventId)
        assertEquals(ConflictAuditKind.OVERDRAFT_CLAMPED, first.auditRecords.single().kind)

        val merged = SyncMergeEngine.mergeTimeBankEntries(entries, first.clampEntries).first
        val second = SyncMergeEngine.planPostMergeOverdraftClamping(merged, policy)
        assertTrue("Re-running overdraft clamp must be idempotent", second.clampEntries.isEmpty())

        val featureEntries = merged.map {
            TimeBankEntry(
                eventId = it.eventId,
                kind = TimeBankEventKind.valueOf(it.kind),
                deltaMinutes = it.deltaMinutes,
                label = it.label,
                timestampMs = it.timestampMs,
                category = it.category,
                bucket = it.bucket,
            )
        }
        val rules = TimeBankRules(timezoneId = "Africa/Cairo", rolloverHour = 0)
        assertEquals(0, TimeBankEngine.computeBalance(featureEntries))
        assertEquals(0, TimeBankEngine.computeTodayAvailableMinutes(featureEntries, morning + 5_000L, rules))
        val summary = TimeBankEngine.deriveSummary(
            nowMs = morning + 5_000L,
            events = featureEntries,
            rules = rules,
            goldBalance = 120,
            fatigueMultiplier = 1.0,
            activeBumWindow = null,
            studyFocusActive = false,
            studyFocusTitle = "",
            studyFocusRemainingMs = 0L,
            studyFocusPaused = false,
            studyFocusEarnMinutes = 0,
            verifiedProofCount = 0,
            ankiStatusLabel = "Ready",
            activeBossName = "Boss",
            activeBossHpRatio = 1f,
            timezoneId = "Africa/Cairo",
        )
        // OVERDRAFT_CLAMPED must NOT inflate earnedTodayMinutes (remains 10m from earn_focus_1)
        assertEquals(10, summary.earnedTodayMinutes)
        assertEquals(0, summary.bankedMinutes)
    }

    @Test
    fun pairingKeyVault_formats8CharCodeAndRoundTripsPayload() {
        val formatted = PairingKeyVault.formatForDisplay(" abcd-2345 ")
        assertEquals("ABCD-2345", formatted)
        assertEquals("ABCD2345", PairingKeyVault.normalizeCode(formatted))
        assertEquals(8, PairingKeyVault.MAX_CODE_LENGTH)

        val nowMs = 1_760_000_000_000L
        val code = PairingKeyVault.generatePairingCode(8)
        assertEquals(8, code.length)
        val blob = PairingKeyVault.seal(
            payload = PairingVaultPayload(
                geminiApiKey = "test-vault-gemini-key",
                lanSharedKeyB64 = PairingKeyVault.generateLanSharedKeyB64(),
                senderDeviceId = "phone-a",
                senderDeviceLabel = "Phone A",
                issuedAtMs = nowMs,
            ),
            pairingCode = PairingKeyVault.formatForDisplay(code),
            nowMs = nowMs,
        )
        val res = PairingKeyVault.open(blob, PairingKeyVault.formatForDisplay(code), nowMs + 10_000L)
        assertTrue(res is com.habitat.companion.core.sync.PairingDecryptResult.Success)
    }

    @Test
    fun settingsChangeDelay_bootCountMinusOneFallsBackSafelyToMonotonicElapsedCheck() {
        val (queued, item) = SettingsChangeDelayEngine.enqueueLooserChange(
            pending = emptyList(),
            settingKey = "dailyCapTaskMinutes",
            label = "Task Cap",
            newValueJson = "60",
            delaySeconds = 300,
            nowElapsedMs = 100_000L,
            nowWallMs = 1_760_000_000_000L,
            bootCount = -1,
        )
        // Same boot when BOOT_COUNT is unsupported (-1): monotonic elapsed advances normally
        val sameBoot = SettingsChangeDelayEngine.reconcileOnClock(
            pending = queued,
            nowElapsedMs = 250_000L,
            currentBootCount = -1,
        ).single()
        assertEquals(150_000L, sameBoot.remainingMsAt(250_000L))
        assertFalse(sameBoot.isReadyToApplyAt(250_000L))
        assertTrue(sameBoot.isReadyToApplyAt(400_000L))

        // True reboot (nowElapsedMs < queuedAtElapsedMs): resets wait conservatively
        val afterReboot = SettingsChangeDelayEngine.reconcileOnClock(
            pending = listOf(item),
            nowElapsedMs = 10_000L,
            currentBootCount = -1,
        ).single()
        assertFalse(afterReboot.isReadyToApplyAt(10_000L))
        assertEquals(300_000L, afterReboot.remainingMsAt(10_000L))
    }

    @Test
    fun scheduleImportEngine_declares8MbHardLimit() {
        assertEquals(8 * 1024 * 1024, ScheduleImportEngine.MAX_IMPORT_BYTES)
    }

    @Test
    fun stippleCacheKey_isDeterministicAcrossParametersAndChangesOnMutation() {
        val slot = PointCloudSlot(assetKey = BossId.W01_TIDE_BELL.id, bossId = BossId.W01_TIDE_BELL)
        val k1 = StippleCacheKey.from(
            slot = slot,
            widthPx = 640,
            heightPx = 640,
            baseTone = Color.White,
            crestTone = Color.Red,
            progress = 0.72f,
            brokenSeals = 1,
            bossPhase = BossPhase.DORMANT,
            highContrast = false,
            particleBudget = 2400,
        )
        val k2 = StippleCacheKey.from(
            slot = slot,
            widthPx = 640,
            heightPx = 640,
            baseTone = Color.White,
            crestTone = Color.Red,
            progress = 0.72f,
            brokenSeals = 1,
            bossPhase = BossPhase.DORMANT,
            highContrast = false,
            particleBudget = 2400,
        )
        val kChanged = StippleCacheKey.from(
            slot = slot,
            widthPx = 640,
            heightPx = 640,
            baseTone = Color.White,
            crestTone = Color.Red,
            progress = 0.50f,
            brokenSeals = 2,
            bossPhase = BossPhase.ENRAGED,
            highContrast = false,
            particleBudget = 2400,
        )
        assertEquals(k1, k2)
        assertEquals(k1.hashCode(), k2.hashCode())
        assertNotEquals(k1, kChanged)
    }

    @Test
    fun curboxSeriousDefaults_and5TabStructureAreActiveByDefault() {
        val style = HabitatStyleState()
        assertEquals(HabitatVisualStyleMode.NORMAL_SOFT, style.styleMode)
        assertFalse(style.isAbyssal)
        assertFalse(style.ambientDustParticlesEnabled)
        assertFalse(style.engravedSerifEnabled)
        assertFalse(style.cornerFiligreeEnabled)
        assertFalse(style.ambientParallaxEnabled)
        assertFalse(style.challengesAndBossesEnabled)

        val appearance = AppearanceConfig()
        assertEquals(ThemePreset.PAPER, appearance.preset)
        assertEquals(ThemePolarity.LIGHT, appearance.polarity)
        assertEquals(ThemeTone.STANDARD, appearance.tone)
        assertEquals(DotMatrixPattern.OFF, appearance.dotMatrixPattern)
        assertEquals(MotionPreset.SNAPPY, appearance.motionPreset)
        assertEquals(ShapeProfile.SOFT, appearance.shapeProfile)
        assertEquals(AccentIntensity.SUBTLE, appearance.accentIntensity)

        val persisted = PersistedAppearanceState()
        assertEquals(ThemePreset.PAPER.name, persisted.themePreset)
        assertEquals(ThemeTone.STANDARD.name, persisted.themeTone)
        assertEquals(DotMatrixPattern.OFF.name, persisted.dotMatrixPattern)

        assertEquals(
            listOf(
                HabitatTabId.FOCUS,
                HabitatTabId.PLUGINS,
                HabitatTabId.SHOP,
                HabitatTabId.LEDGER,
                HabitatTabId.SETTINGS,
            ),
            NavPreset.BALANCED.tabs,
        )
        assertEquals(NavPreset.BALANCED.tabs, NavigationConfig().activeTabs)
    }

    @Test
    fun disablingChallengesPreservesRpgXpLevelSkillPointsAndDefeatedBosses() = runTest {
        val vm = HabitatViewModel(viewModelScope = backgroundScope)
        vm.sandboxAddGold(200)
        vm.addProofStamp("Desk Check")
        val beforeXp = vm.uiState.value.xp
        val beforeLevel = vm.uiState.value.level
        val beforeSkillPoints = vm.uiState.value.skillPoints
        val beforeNodes = vm.uiState.value.skillTreeNodes
        val beforeDefeated = vm.uiState.value.defeatedBossIds
        assertTrue(beforeXp > 0)

        // Toggling optional Challenges & Bosses visibility in HabitatStyleState never resets RPG progression
        val enabledStyle = HabitatStyleState(challengesAndBossesEnabled = true)
        val disabledStyle = enabledStyle.copy(challengesAndBossesEnabled = false)
        assertFalse(disabledStyle.challengesAndBossesEnabled)

        // Even toggling challenge mode off keeps XP, levels, skill tree nodes, and defeated bosses intact
        vm.toggleChallengeMode()
        vm.toggleChallengeMode()
        assertEquals(beforeXp, vm.uiState.value.xp)
        assertEquals(beforeLevel, vm.uiState.value.level)
        assertEquals(beforeSkillPoints, vm.uiState.value.skillPoints)
        assertEquals(beforeNodes, vm.uiState.value.skillTreeNodes)
        assertEquals(beforeDefeated, vm.uiState.value.defeatedBossIds)
    }

    @Test
    fun vacationPassCrossCheck_failsClosedAndGuardsDoubleTapAndZeroCost() = runTest {
        val zone = ZoneId.of("Africa/Cairo")
        val nowMs = ZonedDateTime.of(2026, 12, 24, 10, 0, 0, 0, zone).toInstant().toEpochMilli()
        val classSnapshot = CalendarSnapshot(
            status = CalendarLinkStatus.LINKED,
            agenda = listOf(
                CalendarEventItem(
                    id = "c1",
                    title = "Pathology Lecture",
                    calendarId = "1",
                    timeLabel = "11:00–12:00",
                    durationMinutes = 60,
                    role = CalendarRole.MANDATORY_CLASS,
                    localDateIso = "2026-12-24",
                    endMs = nowMs + 2 * 3_600_000L,
                ),
            ),
        )
        val calBlocked = VacationPassCrossCheckEngine.evaluateCalendarGate(classSnapshot, nowMs, zone)
        assertEquals(CrossCheckGateStatus.BLOCKED, calBlocked.status)

        val clearCal = VacationPassCrossCheckEngine.evaluateCalendarGate(
            CalendarSnapshot(status = CalendarLinkStatus.LINKED, agenda = emptyList()),
            nowMs,
            zone,
        )
        assertEquals(CrossCheckGateStatus.PASSED, clearCal.status)

        val openTaskToday = listOf(
            UnifiedTaskItem(
                id = "t1",
                source = TaskItemSource.LOCAL,
                title = "Lab Report",
                dueLabel = "Today",
                proofRequired = true,
                status = UnifiedTaskStatus.OPEN,
            ),
        )
        assertEquals(CrossCheckGateStatus.BLOCKED, VacationPassCrossCheckEngine.evaluateTasksGate(openTaskToday, nowMs, zone).status)
        assertEquals(CrossCheckGateStatus.PASSED, VacationPassCrossCheckEngine.evaluateTasksGate(emptyList(), nowMs, zone).status)

        // Gemini fail-closed cases
        assertEquals(CrossCheckGateStatus.BLOCKED, VacationPassCrossCheckEngine.parseGeminiRiskResponse("").status)
        assertEquals(CrossCheckGateStatus.BLOCKED, VacationPassCrossCheckEngine.parseGeminiRiskResponse("not-json").status)
        assertEquals(
            CrossCheckGateStatus.BLOCKED,
            VacationPassCrossCheckEngine.parseGeminiRiskResponse("""{"safe_to_grant":false,"risk_level":"HIGH","reason":"Exam tomorrow"}""").status,
        )
        val aiPass = VacationPassCrossCheckEngine.parseGeminiRiskResponse(
            """{"safe_to_grant":true,"risk_level":"LOW","reason":"Schedule clear."}""",
        )
        assertEquals(CrossCheckGateStatus.PASSED, aiPass.status)

        // Combine gates strictly
        val combinedBlocked = VacationPassCrossCheckEngine.combineChecks(calBlocked, CrossCheckGateResult("Tasks", CrossCheckGateStatus.PASSED, "OK"), aiPass, nowMs)
        assertFalse(combinedBlocked.allowed)

        // ViewModel Day Pass & Shop purchase guards (empty default targets -> pass synthetic ID)
        val vm = HabitatViewModel(viewModelScope = backgroundScope)
        vm.sandboxAddGold(500)
        val targetIds = setOf("social_block")

        // Day Pass must fail closed while dayPassCrossCheck.allowed == false
        val goldBeforeBlockedDay = vm.uiState.value.gold
        vm.confirmPassPurchase(PassType.DAY, targetIds, stopFocus = false, reason = "Rest day")
        assertEquals(goldBeforeBlockedDay, vm.uiState.value.gold)
        assertEquals(0, vm.uiState.value.dayPassUsesToday)

        // Non-positive cost is rejected on consumables / coin boost
        vm.buyCoinBoost(1.5, cost = 0)
        assertEquals(null, vm.uiState.value.activeBoost)

        // Atomic single-purchase check: only 1 Coin Elixir activation succeeds across rapid taps
        val goldBeforeBoost = vm.uiState.value.gold
        repeat(4) {
            vm.buyCoinBoost(1.5, cost = 40)
        }
        assertEquals(goldBeforeBoost - 40, vm.uiState.value.gold)
        assertTrue(vm.uiState.value.activeBoost != null)

        // Insufficient gold guard: calling when gold == 0 rejects without overdraft
        vm.sandboxSetGoldZero()
        vm.confirmPassPurchase(PassType.HOUR, targetIds, stopFocus = false, reason = "Break")
        assertEquals(0, vm.uiState.value.gold)
        assertEquals(0, vm.uiState.value.hourPassUsesToday)
    }

    @Test
    fun questsSubTabFilter_partitionsTodayUpcomingAnytimeAndDone() {
        val zone = ZoneId.of("Africa/Cairo")
        val today = LocalDate.of(2026, 12, 24)
        val todayMs = today.atTime(10, 0).atZone(zone).toInstant().toEpochMilli()
        val tomorrowMs = today.plusDays(1).atTime(10, 0).atZone(zone).toInstant().toEpochMilli()
        val items = listOf(
            UnifiedTaskItem(id = "today_item", source = TaskItemSource.LOCAL, title = "Today MCQ", dueMs = todayMs, status = UnifiedTaskStatus.OPEN),
            UnifiedTaskItem(id = "upcoming_item", source = TaskItemSource.LOCAL, title = "Tomorrow Lab", dueMs = tomorrowMs, status = UnifiedTaskStatus.OPEN),
            UnifiedTaskItem(id = "anytime_item", source = TaskItemSource.LOCAL, title = "Undated Notes", dueMs = null, dueLabel = "", status = UnifiedTaskStatus.OPEN),
            UnifiedTaskItem(id = "done_item", source = TaskItemSource.LOCAL, title = "Finished Chapter", dueMs = todayMs, status = UnifiedTaskStatus.COMPLETED),
        )

        assertEquals(listOf("today_item"), filterQuestsForSubTab(items, QuestsSubTab.TODAY, today, zone).map { it.id })
        assertEquals(listOf("upcoming_item"), filterQuestsForSubTab(items, QuestsSubTab.UPCOMING, today, zone).map { it.id })
        assertEquals(listOf("anytime_item"), filterQuestsForSubTab(items, QuestsSubTab.ANYTIME, today, zone).map { it.id })
        assertEquals(listOf("done_item"), filterQuestsForSubTab(items, QuestsSubTab.DONE, today, zone).map { it.id })
        assertTrue(filterQuestsForSubTab(items, QuestsSubTab.ANKI, today, zone).isEmpty())
    }
}
