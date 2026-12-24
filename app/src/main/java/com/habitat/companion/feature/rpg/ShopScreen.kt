package com.habitat.companion.feature.rpg

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Upgrade
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.habitat.companion.ui.components.HabitatCard
import com.habitat.companion.ui.components.HabitatPillButton
import com.habitat.companion.ui.components.HeaderUtilityRow
import com.habitat.companion.ui.components.LocalDotMatrixAnchorRegistry
import com.habitat.companion.ui.components.LocalDotMatrixController
import com.habitat.companion.ui.components.LocalFrameConfig
import com.habitat.companion.ui.components.SectionHeader
import com.habitat.companion.ui.components.dotMatrixAnchorPx
import com.habitat.companion.ui.components.shapeFor
import com.habitat.companion.feature.settings.walkthroughTarget
import com.habitat.companion.ui.state.CornerStyle
import com.habitat.companion.ui.state.CustomizeTab
import com.habitat.companion.ui.state.DotShape
import com.habitat.companion.ui.state.HabitatTabId
import com.habitat.companion.ui.state.HabitatUiState
import com.habitat.companion.ui.state.HabitatViewModel
import com.habitat.companion.ui.state.MatrixFace
import com.habitat.companion.ui.state.PassType
import com.habitat.companion.ui.state.PreviewStateMode
import com.habitat.companion.ui.state.ThemeTone
import com.habitat.companion.core.theme.DotMatrixPalettePreset
import com.habitat.companion.core.theme.HabitatTextTokens
import com.habitat.companion.core.theme.HabitatTheme
import com.habitat.companion.core.theme.RollingTabularInt
import com.habitat.companion.core.theme.WindowSizeTier
import com.habitat.companion.core.theme.copy

@Composable
fun ShopScreen(
    state: HabitatUiState,
    viewModel: HabitatViewModel,
    listState: LazyListState,
    windowSizeTier: WindowSizeTier,
    contentBottomPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    val anchorRegistry = LocalDotMatrixAnchorRegistry.current
    val isExpanded = windowSizeTier == WindowSizeTier.EXPANDED
    val semantics = HabitatTheme.colors
    val syncDotColor = if (state.pendingSyncCount == 0) semantics.positive else semantics.warning

    Box(
        modifier = modifier
            .fillMaxSize()
            .testTag("shop_screen")
            // Register FULL viewport as the open breathing Dot-Matrix field anchor for Shop
            .dotMatrixAnchorPx(HabitatTabId.SHOP, anchorRegistry, 0f),
    ) {
        if (isExpanded) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    contentPadding = PaddingValues(top = 18.dp, bottom = contentBottomPadding.calculateBottomPadding()),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    item(key = "shop_header", contentType = "header") { ShopHeader(state = state, showUtilityRow = false, syncDotColor = syncDotColor, viewModel = viewModel) }
                    item(key = "shop_tip_banner", contentType = "tip") {
                        com.habitat.companion.feature.settings.ContextTipBanner(
                            tipId = com.habitat.companion.feature.settings.SettingHintCatalog.TIP_SHOP,
                            showHintsAndTips = state.showHintsAndTips,
                            dismissedTips = state.dismissedTips,
                            onDismiss = { viewModel.dismissTip(it) },
                        )
                    }
                    if (state.previewStateMode == PreviewStateMode.INSUFFICIENT_GOLD || state.previewStateMode == PreviewStateMode.DAY1_EMPTY) {
                        item(key = "shop_edge_banner", contentType = "banner") { ShopEdgeBanner(state = state) }
                    }
                    item(key = "shop_consumables", contentType = "shelf") {
                        Box(modifier = Modifier.walkthroughTarget("shop_main_shelf", cornerRadius = 18.dp, padding = 4.dp)) {
                            ConsumablesShelf(state = state, viewModel = viewModel, columns = 2)
                        }
                    }
                    item(key = "shop_upgrades", contentType = "shelf") { PermanentUpgradesShelf(state = state, viewModel = viewModel) }
                    item(key = "shop_cosmetics", contentType = "shelf") { CosmeticsShelf(state = state, viewModel = viewModel) }
                    item(key = "shop_escrow", contentType = "shelf") { StakeEscrowShelf(state = state, viewModel = viewModel) }
                }

                // Sticky ~310dp Shop Inspector rail on Expanded screens
                Column(
                    modifier = Modifier
                        .width(308.dp)
                        .fillMaxHeight()
                        .padding(top = 18.dp, bottom = contentBottomPadding.calculateBottomPadding()),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    ShopInspectorPanel(state = state, viewModel = viewModel)
                }
            }
        } else {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.TopCenter,
            ) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 660.dp),
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = 10.dp,
                        bottom = contentBottomPadding.calculateBottomPadding(),
                    ),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    item(key = "shop_header", contentType = "header") { ShopHeader(state = state, showUtilityRow = true, syncDotColor = syncDotColor, viewModel = viewModel) }
                    item(key = "shop_tip_banner", contentType = "tip") {
                        com.habitat.companion.feature.settings.ContextTipBanner(
                            tipId = com.habitat.companion.feature.settings.SettingHintCatalog.TIP_SHOP,
                            showHintsAndTips = state.showHintsAndTips,
                            dismissedTips = state.dismissedTips,
                            onDismiss = { viewModel.dismissTip(it) },
                        )
                    }
                    if (state.previewStateMode == PreviewStateMode.INSUFFICIENT_GOLD || state.previewStateMode == PreviewStateMode.DAY1_EMPTY) {
                        item(key = "shop_edge_banner", contentType = "banner") { ShopEdgeBanner(state = state) }
                    }
                    item(key = "shop_heat", contentType = "banner") { FatigueHeatBanner(state = state) }
                    item(key = "shop_consumables", contentType = "shelf") {
                        Box(modifier = Modifier.walkthroughTarget("shop_main_shelf", cornerRadius = 18.dp, padding = 4.dp)) {
                            ConsumablesShelf(state = state, viewModel = viewModel, columns = if (windowSizeTier == WindowSizeTier.MEDIUM) 2 else 1)
                        }
                    }
                    item(key = "shop_upgrades", contentType = "shelf") { PermanentUpgradesShelf(state = state, viewModel = viewModel) }
                    item(key = "shop_cosmetics", contentType = "shelf") { CosmeticsShelf(state = state, viewModel = viewModel) }
                    item(key = "shop_escrow", contentType = "shelf") { StakeEscrowShelf(state = state, viewModel = viewModel) }
                }
            }
        }
    }
}

@Composable
private fun ShopHeader(
    state: HabitatUiState,
    showUtilityRow: Boolean,
    syncDotColor: Color,
    viewModel: HabitatViewModel,
) {
    val semantics = HabitatTheme.colors
    val copy = HabitatTheme.copy
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (showUtilityRow) {
            HeaderUtilityRow(
                level = state.level,
                rankTitle = copy.rankForLevel(state.level),
                syncDotColor = syncDotColor,
                onOpenProfile = { viewModel.setShowProfileSheet(true) },
                onOpenSync = { viewModel.setShowSyncSheet(true) },
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Shop",
                    style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "Focus Pill add-ons, passes & vault",
                    style = HabitatTextTokens.RowSubtitle,
                    color = semantics.mutedCaption,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            val balanceShape = LocalFrameConfig.current.shapeFor(isCompact = true)
            Box(
                modifier = Modifier
                    .clip(balanceShape)
                    .background(semantics.cardSolid.copy(alpha = if (state.accessibility.highContrast) 0.94f else 0.84f))
                    .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f), balanceShape)
                    .padding(horizontal = 14.dp, vertical = 8.dp),
            ) {
                RollingTabularInt(
                    value = state.gold,
                    format = { "$it${copy.currencyUnit}" },
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum",
                    ),
                    color = semantics.warning,
                )
            }
        }
    }
}

@Composable
private fun ShopEdgeBanner(state: HabitatUiState) {
    val semantics = HabitatTheme.colors
    val copy = HabitatTheme.copy
    val isDay1 = state.previewStateMode == PreviewStateMode.DAY1_EMPTY
    HabitatCard(
        translucentAlpha = 0.84f,
        borderTint = semantics.warning.copy(alpha = 0.45f),
        contentPadding = PaddingValues(14.dp),
    ) {
        Text(
            text = if (isDay1) "Earn your first ${copy.currency}" else "Insufficient ${copy.currency} (${copy.formatAmount(state.gold)})",
            style = HabitatTextTokens.RowTitle.copy(fontWeight = FontWeight.SemiBold),
            color = semantics.warning,
        )
        Text(
            text = if (isDay1) {
                "Complete a focus block on Home to unlock passes and Focus Pill add-ons."
            } else {
                "Locked items stay disabled until you earn more ${copy.currency} from focus blocks or bounties."
            },
            style = HabitatTextTokens.RowSubtitle,
            color = semantics.mutedCaption,
        )
    }
}

@Composable
private fun FatigueHeatBanner(state: HabitatUiState) {
    val semantics = HabitatTheme.colors
    val mult = state.escalationMultiplierFor(PassType.HOUR)
    val heatFrac = when {
        mult >= 2.5 -> 1f
        mult >= 1.5 -> 0.6f
        else -> 0.25f
    }
    val heatColor = when {
        mult >= 2.5 -> semantics.danger
        mult >= 1.5 -> semantics.warning
        else -> semantics.positive
    }

    HabitatCard(
        translucentAlpha = if (state.accessibility.highContrast) 0.92f else 0.80f,
        borderTint = heatColor.copy(alpha = 0.35f),
        contentPadding = PaddingValues(14.dp),
        hintId = "shop_heat",
        hintValue = "${mult}×",
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = "FATIGUE ESCALATION METER",
                style = HabitatTextTokens.MonoCaption.copy(fontWeight = FontWeight.Bold),
                color = heatColor,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "${mult}× (1.0 → 1.5 → 2.5×)",
                style = HabitatTextTokens.MonoCaption.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        val frameConfig = LocalFrameConfig.current
        val barShape = frameConfig.shapeFor(isCompact = true)
        LinearProgressIndicator(
            progress = { heatFrac },
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(barShape),
            color = heatColor,
            trackColor = semantics.cardHighest,
            strokeCap = if (frameConfig.cornerStyle == CornerStyle.SOFT_ROUNDED) StrokeCap.Round else StrokeCap.Butt,
        )
    }
}

@Composable
private fun ConsumablesShelf(
    state: HabitatUiState,
    viewModel: HabitatViewModel,
    columns: Int,
) {
    val copy = HabitatTheme.copy
    val dayCost = state.effectiveCostFor(PassType.DAY)
    val hourCost = state.effectiveCostFor(PassType.HOUR)
    val tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionHeader(title = "SHELF 1 · CONSUMABLES & TIME-BANK PASSES")

        // Time-Bank Passes (preserving exact testTags)
        if (columns == 2) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                ShopItemCard(
                    icon = Icons.Rounded.Schedule,
                    title = "Day Pass",
                    subtitle = "Pause until ${state.resetHourLabel} · Calendar + Tasks + Gemini check",
                    priceLabel = copy.formatAmount(dayCost),
                    borderTint = tint,
                    onClick = { viewModel.openPassConfirm(PassType.DAY) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("shop_btn_day_pass"),
                )
                ShopItemCard(
                    icon = Icons.Rounded.Schedule,
                    title = "1-Hour Pass",
                    subtitle = "Quick 60m cooldown window",
                    priceLabel = copy.formatAmount(hourCost),
                    borderTint = tint,
                    onClick = { viewModel.openPassConfirm(PassType.HOUR) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("shop_btn_hour_pass"),
                )
            }
        } else {
            ShopItemCard(
                icon = Icons.Rounded.Schedule,
                title = "Day Pass",
                subtitle = "Pause Curbox until ${state.resetHourLabel} · requires cross-check",
                priceLabel = copy.formatAmount(dayCost),
                borderTint = tint,
                onClick = { viewModel.openPassConfirm(PassType.DAY) },
                modifier = Modifier.testTag("shop_btn_day_pass"),
            )
            ShopItemCard(
                icon = Icons.Rounded.Schedule,
                title = "1-Hour Pass",
                subtitle = "Short breather · escalates repeat buys",
                priceLabel = copy.formatAmount(hourCost),
                borderTint = tint,
                onClick = { viewModel.openPassConfirm(PassType.HOUR) },
                modifier = Modifier.testTag("shop_btn_hour_pass"),
            )
        }

        // Utility Consumables
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ShopItemCard(
                icon = Icons.Rounded.AcUnit,
                title = "Streak Freeze",
                subtitle = "Protects missed day",
                priceLabel = copy.formatAmount(60),
                borderTint = tint,
                onClick = { viewModel.buyStreakFreeze() },
                hintId = "shop_freeze",
                modifier = Modifier.weight(1f),
            )
            ShopItemCard(
                icon = Icons.Rounded.Bolt,
                title = "2× ${copy.currency} Elixir",
                subtitle = "Double ${copy.currency.lowercase()} for 2h",
                priceLabel = copy.formatAmount(90),
                borderTint = tint,
                enabled = state.activeBoost == null,
                onClick = { viewModel.buyCoinBoost(2.0, 90) },
                hintId = "shop_elixir",
                modifier = Modifier.weight(1f),
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ShopItemCard(
                icon = Icons.Rounded.Favorite,
                title = "HP Potion",
                subtitle = "Restore +50 HP",
                priceLabel = copy.formatAmount(30),
                borderTint = tint,
                enabled = state.hp < state.maxHp,
                onClick = { viewModel.buyHpPotion() },
                modifier = Modifier.weight(1f),
            )
            ShopItemCard(
                icon = Icons.Rounded.Refresh,
                title = "Bounty Reroll",
                subtitle = if (copy.tone == ThemeTone.ABYSSAL_ARCHIVE) "Refresh daily contracts" else "Refresh daily quests",
                priceLabel = copy.formatAmount(35),
                borderTint = tint,
                onClick = { viewModel.buyBountyRerollScroll() },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun PermanentUpgradesShelf(
    state: HabitatUiState,
    viewModel: HabitatViewModel,
) {
    val semantics = HabitatTheme.colors
    val copy = HabitatTheme.copy
    val tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionHeader(title = "SHELF 2 · PERMANENT UPGRADES")
        state.permanentUpgrades.forEach { upgrade ->
            HabitatCard(
                translucentAlpha = if (state.accessibility.highContrast) 0.92f else 0.80f,
                borderTint = tint,
                contentPadding = PaddingValues(14.dp),
                hintId = if (upgrade.id.contains("vault", ignoreCase = true) || upgrade.title.contains("Vault", ignoreCase = true)) "shop_vault" else null,
                hintValue = "Lv.${upgrade.level}/${upgrade.maxLevel}",
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(Icons.Rounded.Upgrade, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${upgrade.title} · Lv.${upgrade.level}/${upgrade.maxLevel}",
                            style = HabitatTextTokens.RowTitle.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(upgrade.description, style = HabitatTextTokens.RowSubtitle, color = semantics.mutedCaption)
                    }
                    HabitatPillButton(
                        onClick = { viewModel.buyPermanentUpgrade(upgrade.id) },
                        enabled = !upgrade.maxed,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    ) {
                        Text(if (upgrade.maxed) "Max" else copy.formatAmount(upgrade.nextCost))
                    }
                }
            }
        }
    }
}

@Composable
private fun CosmeticsShelf(
    state: HabitatUiState,
    viewModel: HabitatViewModel,
) {
    val semantics = HabitatTheme.colors
    val copy = HabitatTheme.copy
    val dotController = LocalDotMatrixController.current
    val tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)
    val cardAlpha = if (state.accessibility.highContrast) 0.92f else 0.80f

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionHeader(title = "SHELF 3 · FOCUS PILL ADD-ONS")

        // Unlockable MatrixFace displays (equip lives exclusively in CustomizeSheet)
        HabitatCard(
            translucentAlpha = cardAlpha,
            borderTint = tint,
            contentPadding = PaddingValues(14.dp),
            hintId = "shop_cosmetics",
        ) {
            Text("Matrix Faces", style = HabitatTextTokens.RowTitle, color = MaterialTheme.colorScheme.onSurface)
            Text("Unlock new framebuffer faces · equip in Settings → Customization", style = HabitatTextTokens.RowSubtitle, color = semantics.mutedCaption)
            Spacer(modifier = Modifier.height(10.dp))
            MatrixFace.entries.forEach { face ->
                val unlocked = face in state.unlockedFaces
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(face.label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                        if (unlocked) {
                            Text(
                                text = "Owned · Settings → Customization",
                                style = MaterialTheme.typography.labelSmall,
                                color = semantics.positive,
                            )
                        }
                    }
                    if (!unlocked) {
                        HabitatPillButton(
                            onClick = { viewModel.unlockOrEquipFace(face) },
                            enabled = state.gold >= face.costGold,
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            minHeight = 48.dp,
                        ) {
                            Text(
                                text = copy.formatAmount(face.costGold),
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            )
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(semantics.positiveContainer)
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                        ) {
                            Text(
                                text = "Owned",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = semantics.onPositiveContainer,
                            )
                        }
                    }
                }
            }
        }

        // Unlockable DotShape geometries (equip lives exclusively in CustomizeSheet)
        HabitatCard(
            translucentAlpha = cardAlpha,
            borderTint = tint,
            contentPadding = PaddingValues(14.dp),
            hintId = "shop_cosmetics",
        ) {
            Text("LED Dot Shapes", style = HabitatTextTokens.RowTitle, color = MaterialTheme.colorScheme.onSurface)
            Text("Unlock pixel geometries · equip in Settings → Customization", style = HabitatTextTokens.RowSubtitle, color = semantics.mutedCaption)
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                DotShape.entries.forEach { shape ->
                    val unlocked = shape in state.unlockedDotShapes
                    HabitatPillButton(
                        onClick = {
                            if (!unlocked) {
                                viewModel.unlockOrEquipDotShape(shape)
                            }
                        },
                        enabled = !unlocked && state.gold >= shape.costGold,
                        containerColor = if (unlocked) semantics.cardHighest else MaterialTheme.colorScheme.primary,
                        contentColor = if (unlocked) semantics.positive else MaterialTheme.colorScheme.onPrimary,
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = shape.label,
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = if (unlocked) "Owned" else copy.formatAmount(shape.costGold),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontFeatureSettings = "tnum",
                                ),
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }

        // Focus Pill LED Color Palettes (equip lives exclusively in CustomizeSheet)
        HabitatCard(
            translucentAlpha = cardAlpha,
            borderTint = tint,
            contentPadding = PaddingValues(14.dp),
            hintId = "shop_cosmetics",
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.Palette, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                Text("LED Color Palettes", style = HabitatTextTokens.RowTitle, color = MaterialTheme.colorScheme.onSurface)
            }
            Text("Unlock LED tints · equip in Settings → Customization", style = HabitatTextTokens.RowSubtitle, color = semantics.mutedCaption)
            Spacer(modifier = Modifier.height(10.dp))
            DotMatrixPalettePreset.entries.forEach { palette ->
                val unlocked = palette in state.unlockedPalettes
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(palette.crestDark),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = palette.label,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        if (unlocked) {
                            Text(
                                text = "Owned · Settings → Customization",
                                style = MaterialTheme.typography.labelSmall,
                                color = semantics.positive,
                            )
                        }
                    }
                    if (!unlocked) {
                        HabitatPillButton(
                            onClick = {
                                viewModel.unlockOrEquipPalette(palette)
                                dotController.triggerNormalized(0.5f, 0.45f, strength = 1.2f, tint = palette.crestDark)
                            },
                            enabled = state.gold >= palette.costGold,
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            minHeight = 48.dp,
                        ) {
                            Text(
                                text = "${palette.costGold}${HabitatTheme.copy.currencyUnit}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            )
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(semantics.positiveContainer)
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                        ) {
                            Text(
                                text = "Owned",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = semantics.onPositiveContainer,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StakeEscrowShelf(
    state: HabitatUiState,
    viewModel: HabitatViewModel,
) {
    val semantics = HabitatTheme.colors
    val copy = HabitatTheme.copy
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionHeader(title = "SHELF 4 · ${copy.stakeLabel.uppercase()} ESCROW VAULT")
        HabitatCard(
            translucentAlpha = if (state.accessibility.highContrast) 0.92f else 0.80f,
            borderTint = semantics.warning.copy(alpha = 0.36f),
            contentPadding = PaddingValues(16.dp),
            hintId = "shop_escrow",
            hintValue = copy.formatAmount(state.burnedGold),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(Icons.Rounded.LocalFireDepartment, contentDescription = null, tint = semantics.warning)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(copy.burnedLabel, style = HabitatTextTokens.RowTitle, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("Forfeited ${copy.stakeLabel.lowercase()}s are permanently burned", style = HabitatTextTokens.RowSubtitle, color = semantics.mutedCaption, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = copy.formatAmount(state.burnedGold),
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum",
                    ),
                    color = semantics.danger,
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            HabitatPillButton(
                onClick = { viewModel.toggleStakeEscrow() },
                containerColor = if (state.highStakesEscrowArmed) semantics.warning else semantics.cardHighest,
                contentColor = if (state.highStakesEscrowArmed) semantics.onWarningContainer else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    if (state.highStakesEscrowArmed) {
                        "Disarm High-Stakes ${copy.stakeLabel}"
                    } else {
                        "Arm High-Stakes ${copy.stakeLabel} (${copy.formatAmount(50)}+)"
                    },
                )
            }
        }
    }
}

@Composable
private fun ShopInspectorPanel(
    state: HabitatUiState,
    viewModel: HabitatViewModel,
) {
    val semantics = HabitatTheme.colors
    val copy = HabitatTheme.copy
    FatigueHeatBanner(state = state)
    HabitatCard(
        translucentAlpha = if (state.accessibility.highContrast) 0.94f else 0.82f,
        borderTint = MaterialTheme.colorScheme.primary.copy(alpha = 0.3f),
        contentPadding = PaddingValues(16.dp),
    ) {
        Text("EQUIPPED MATRIX", style = HabitatTextTokens.MonoCaption, color = MaterialTheme.colorScheme.primary)
        Spacer(modifier = Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(state.equippedPalette.crestDark),
            )
            Column {
                Text(state.equippedPalette.label, style = HabitatTextTokens.RowTitle, color = MaterialTheme.colorScheme.onSurface)
                Text("${state.focusPillConfig.face.label} · ${state.focusPillConfig.dotShape.label}", style = HabitatTextTokens.RowSubtitle, color = semantics.mutedCaption)
            }
        }
        Spacer(modifier = Modifier.height(12.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("${copy.stakeLabel} Win Rate", style = HabitatTextTokens.RowSubtitle, color = semantics.mutedCaption)
            Text("${state.stakeWinRatePercent}%", style = HabitatTextTokens.MonoCaption.copy(fontFeatureSettings = "tnum"), color = semantics.positive)
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(copy.burnedLabel, style = HabitatTextTokens.RowSubtitle, color = semantics.mutedCaption)
            Text(copy.formatAmount(state.burnedGold), style = HabitatTextTokens.MonoCaption.copy(fontFeatureSettings = "tnum"), color = semantics.danger)
        }
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = "Equip unlocked cosmetics in Settings → Customization.",
            style = MaterialTheme.typography.labelSmall,
            color = semantics.mutedCaption,
        )
    }
}

@Composable
private fun ShopItemCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    priceLabel: String,
    borderTint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    hintId: String? = null,
    hintValue: String? = null,
) {
    val semantics = HabitatTheme.colors
    HabitatCard(
        modifier = modifier,
        translucentAlpha = 0.80f,
        borderTint = borderTint,
        contentPadding = PaddingValues(14.dp),
        hintId = hintId,
        hintValue = hintValue,
        onClick = if (enabled) onClick else null,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = if (enabled) MaterialTheme.colorScheme.primary else semantics.mutedCaption,
                modifier = Modifier.size(20.dp),
            )
            val priceShape = LocalFrameConfig.current.shapeFor(isCompact = true)
            Box(
                modifier = Modifier
                    .clip(priceShape)
                    .background(if (enabled) MaterialTheme.colorScheme.primaryContainer else semantics.cardHighest)
                    .padding(horizontal = 9.dp, vertical = 4.dp),
            ) {
                Text(
                    text = priceLabel,
                    style = HabitatTextTokens.MonoCaption.copy(
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum",
                    ),
                    color = if (enabled) MaterialTheme.colorScheme.onPrimaryContainer else semantics.mutedCaption,
                )
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = title,
            style = HabitatTextTokens.RowTitle.copy(fontWeight = FontWeight.SemiBold),
            color = if (enabled) MaterialTheme.colorScheme.onSurface else semantics.mutedCaption,
            maxLines = 1,
        )
        Text(
            text = subtitle,
            style = HabitatTextTokens.RowSubtitle,
            color = semantics.mutedCaption,
            maxLines = 2,
        )
    }
}
