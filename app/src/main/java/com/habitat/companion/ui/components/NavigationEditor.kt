package com.habitat.companion.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.habitat.companion.ui.state.BarStyle
import com.habitat.companion.ui.state.HabitatTabId
import com.habitat.companion.ui.state.NavPreset
import com.habitat.companion.ui.state.NavigationConfig
import com.habitat.companion.core.theme.HabitatMono
import com.habitat.companion.core.theme.HabitatTheme
import com.habitat.companion.core.theme.copy

fun iconForTab(tabId: HabitatTabId): ImageVector = when (tabId) {
    HabitatTabId.FOCUS -> Icons.Rounded.CenterFocusStrong
    HabitatTabId.SHOP -> Icons.Rounded.Storefront
    HabitatTabId.PLUGINS -> Icons.Rounded.Extension
    HabitatTabId.BOSS -> Icons.Rounded.Shield
    HabitatTabId.TREE -> Icons.Rounded.AccountTree
    HabitatTabId.LEDGER -> Icons.AutoMirrored.Rounded.ReceiptLong
    HabitatTabId.SETTINGS -> Icons.Rounded.Settings
}

/**
 * Reusable customizable navigation editor for Settings -> Navigation & Tabs.
 * Guarantees FOCUS first, SETTINGS last, min 2 / max 5 active tabs.
 */
@Composable
fun NavigationEditor(
    config: NavigationConfig,
    onApplyPreset: (NavPreset) -> Unit,
    onToggleTab: (HabitatTabId) -> Unit,
    onMoveTab: (HabitatTabId, Int) -> Unit,
    onSetShowLabels: (Boolean) -> Unit,
    onSetBarStyle: (BarStyle) -> Unit,
    modifier: Modifier = Modifier,
) {
    val semantics = HabitatTheme.colors
    val copy = HabitatTheme.copy
    val sanitized = config.sanitized()
    val activeTabs = sanitized.activeTabs
    val middleTabs = sanitized.middleTabs
    val atMax = activeTabs.size >= NavigationConfig.MAX_TABS

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Header + live counter
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Navigation & Tabs",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "Pin Focus first & Settings last · hidden tabs stay in Settings",
                    style = MaterialTheme.typography.bodySmall,
                    color = semantics.mutedCaption,
                )
            }
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer)
                    .padding(horizontal = 10.dp, vertical = 5.dp),
            ) {
                Text(
                    text = "${activeTabs.size} / ${NavigationConfig.MAX_TABS} active",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = HabitatMono,
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum",
                    ),
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
        }

        // 3 Presets: Minimal, Balanced, Full RPG
        val frameCfg = LocalFrameConfig.current
        val itemShape = frameCfg.shapeFor(isCompact = true)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            NavPreset.entries.forEach { preset ->
                val isSelected = activeTabs == preset.tabs
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .habitatPress(
                            shape = itemShape,
                            backgroundColor = if (isSelected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                semantics.cardElevated
                            },
                            onClick = { onApplyPreset(preset) },
                        )
                        .pixelBorder(
                            itemShape,
                            if (isSelected) MaterialTheme.colorScheme.primary else semantics.subtleBorder,
                            0.85.dp,
                        )
                        .padding(vertical = 10.dp, horizontal = 6.dp)
                        .testTag("nav_preset_${preset.name.lowercase()}"),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = preset.label,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        ),
                        color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                    )
                }
            }
        }

        // Active order & pinned ends
        HabitatCard(elevated = false) {
            Text(
                text = "BOTTOM BAR / RAIL ORDER",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = HabitatMono),
                color = semantics.mutedCaption,
            )
            Spacer(modifier = Modifier.height(6.dp))

            // Pinned first: FOCUS
            PinnedTabRow(
                tabId = HabitatTabId.FOCUS,
                label = copy.tabLabel(HabitatTabId.FOCUS),
                positionTag = "Pinned first",
            )
            HorizontalDivider(color = semantics.subtleBorder.copy(alpha = 0.5f))

            // Reorderable middle tabs
            if (middleTabs.isEmpty()) {
                Text(
                    text = "Only pinned tabs active (minimum 2).",
                    style = MaterialTheme.typography.bodySmall,
                    color = semantics.mutedCaption,
                    modifier = Modifier.padding(vertical = 8.dp),
                )
            } else {
                middleTabs.forEachIndexed { idx, tabId ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = iconForTab(tabId),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = copy.tabLabel(tabId),
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(
                            onClick = { onMoveTab(tabId, -1) },
                            enabled = idx > 0,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ArrowUpward,
                                contentDescription = "Move ${copy.tabLabel(tabId)} up",
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        IconButton(
                            onClick = { onMoveTab(tabId, 1) },
                            enabled = idx < middleTabs.lastIndex,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ArrowDownward,
                                contentDescription = "Move ${copy.tabLabel(tabId)} down",
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                    HorizontalDivider(color = semantics.subtleBorder.copy(alpha = 0.4f))
                }
            }

            // Pinned last: SETTINGS
            PinnedTabRow(
                tabId = HabitatTabId.SETTINGS,
                label = copy.tabLabel(HabitatTabId.SETTINGS),
                positionTag = "Pinned last",
            )
        }

        // Toggleable tabs switches
        HabitatCard(elevated = false) {
            Text(
                text = "VISIBLE MODULES",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = HabitatMono),
                color = semantics.mutedCaption,
            )
            Spacer(modifier = Modifier.height(6.dp))
            NavigationConfig.TOGGLEABLE_TABS.forEachIndexed { idx, tabId ->
                val enabled = tabId in activeTabs
                val canToggleOn = enabled || !atMax
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = iconForTab(tabId),
                        contentDescription = null,
                        tint = if (enabled) MaterialTheme.colorScheme.primary else semantics.mutedCaption,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = copy.tabLabel(tabId),
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = when {
                                enabled -> "Shown on navigation bar"
                                atMax -> "Max 5 tabs reached — turn one off first"
                                else -> "Accessible from Settings -> Data & Modules"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = semantics.mutedCaption,
                        )
                    }
                    Switch(
                        checked = enabled,
                        onCheckedChange = { onToggleTab(tabId) },
                        enabled = canToggleOn,
                        modifier = Modifier.testTag("nav_toggle_${tabId.name.lowercase()}"),
                    )
                }
                if (idx < NavigationConfig.TOGGLEABLE_TABS.lastIndex) {
                    HorizontalDivider(color = semantics.subtleBorder.copy(alpha = 0.35f))
                }
            }
        }

        // Bar style & labels
        HabitatCard(elevated = false) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Show tab labels",
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "Compact icon-only mode when off",
                        style = MaterialTheme.typography.labelSmall,
                        color = semantics.mutedCaption,
                    )
                }
                Switch(
                    checked = sanitized.showTabLabels,
                    onCheckedChange = onSetShowLabels,
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "BAR STYLE",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = HabitatMono),
                color = semantics.mutedCaption,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                BarStyle.entries.forEach { style ->
                    val active = sanitized.compactBarStyle == style
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .habitatPress(
                                shape = itemShape,
                                backgroundColor = if (active) MaterialTheme.colorScheme.primaryContainer else semantics.cardHighest,
                                onClick = { onSetBarStyle(style) },
                            )
                            .pixelBorder(
                                itemShape,
                                if (active) MaterialTheme.colorScheme.primary else semantics.subtleBorder,
                                0.85.dp,
                            )
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = style.shortLabel,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                            ),
                            color = if (active) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PinnedTabRow(
    tabId: HabitatTabId,
    label: String,
    positionTag: String,
) {
    val semantics = HabitatTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = iconForTab(tabId),
            contentDescription = null,
            tint = semantics.mutedCaption,
            modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier
                .clip(CircleShape)
                .background(semantics.cardHighest)
                .padding(horizontal = 8.dp, vertical = 4.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Lock,
                contentDescription = null,
                tint = semantics.mutedCaption,
                modifier = Modifier.size(12.dp),
            )
            Text(
                text = positionTag,
                style = MaterialTheme.typography.labelSmall,
                color = semantics.mutedCaption,
            )
        }
    }
}
