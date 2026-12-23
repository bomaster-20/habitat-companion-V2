package com.habitat.companion.ui.lockdown

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.habitat.companion.ui.components.DotMatrixAnchorRegistry
import com.habitat.companion.ui.screens.AspectViewMode
import com.habitat.companion.ui.screens.BossCategoryTab
import com.habitat.companion.ui.screens.BossScreen
import com.habitat.companion.ui.screens.ShopScreen
import com.habitat.companion.ui.screens.SkillTreeScreen
import com.habitat.companion.ui.state.HabitatUiState
import com.habitat.companion.ui.state.HabitatViewModel
import com.habitat.companion.ui.theme.WindowSizeTier

/** Sub-sections hosted inside the Boss Hub tab (weekly raid boss, skill tree, and Gold shop). */
enum class BossHubSection(val label: String) {
    BOSS("Boss"),
    TREE("Skill Tree"),
    SHOP("Shop"),
}

/**
 * Tab 3 — Boss Hub (`Boss | Skill Tree | Shop`).
 * Preserves the full verified Boss, Aspect Skill Tree, and Shop screens under one clean top-level tab.
 */
@Composable
fun BossHubScreen(
    state: HabitatUiState,
    viewModel: HabitatViewModel,
    anchorRegistry: DotMatrixAnchorRegistry,
    shopListState: LazyListState,
    windowSizeTier: WindowSizeTier,
    contentBottomPadding: PaddingValues,
    bossCategoryTab: BossCategoryTab,
    onSelectBossCategory: (BossCategoryTab) -> Unit,
    aspectViewMode: AspectViewMode,
    onSelectAspectViewMode: (AspectViewMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    var section by rememberSaveable { mutableStateOf(BossHubSection.BOSS) }

    Column(modifier = modifier.fillMaxSize().testTag("boss_hub_screen")) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            BossHubSection.entries.forEach { tab ->
                FilterChip(
                    selected = section == tab,
                    onClick = { section = tab },
                    label = { Text(tab.label, maxLines = 1) },
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("boss_hub_tab_${tab.name.lowercase()}"),
                )
            }
        }

        when (section) {
            BossHubSection.BOSS -> BossScreen(
                state = state,
                viewModel = viewModel,
                anchorRegistry = anchorRegistry,
                bottomPadding = contentBottomPadding,
                selectedCategory = bossCategoryTab,
                onSelectCategory = onSelectBossCategory,
            )
            BossHubSection.TREE -> SkillTreeScreen(
                state = state,
                viewModel = viewModel,
                anchorRegistry = anchorRegistry,
                bottomPadding = contentBottomPadding,
                controlledViewMode = aspectViewMode,
                onSelectViewMode = onSelectAspectViewMode,
            )
            BossHubSection.SHOP -> ShopScreen(
                state = state,
                viewModel = viewModel,
                listState = shopListState,
                windowSizeTier = windowSizeTier,
                contentBottomPadding = contentBottomPadding,
            )
        }
    }
}
