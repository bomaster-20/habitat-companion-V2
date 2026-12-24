package com.habitat.companion.feature.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.habitat.companion.core.theme.HabitatMono
import com.habitat.companion.core.theme.HabitatTheme
import com.habitat.companion.core.theme.LocalHabitatMotionTuning
import com.habitat.companion.core.theme.ThemeCatalog
import com.habitat.companion.core.theme.ThemeCatalogItem
import com.habitat.companion.core.theme.ThemeFilterTag
import com.habitat.companion.core.theme.ButtonPhysicsRole
import com.habitat.companion.core.theme.habitatButtonPhysics
import com.habitat.companion.ui.state.HabitatUiState
import com.habitat.companion.ui.state.HabitatViewModel

/**
 * Compact active theme card replacing sprawling swatch walls:
 * displays active palette swatch + `Reroll`, `Lock Light/Dark`, `Undo`, and `Browse All Themes`.
 */
@Composable
fun CompactThemePickerCard(
    state: HabitatUiState,
    viewModel: HabitatViewModel,
    onOpenBrowser: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val semantics = HabitatTheme.colors
    val tuning = LocalHabitatMotionTuning.current
    val active = remember(state.themePreset, state.polarity, state.amoledInk) {
        ThemeCatalog.findActive(state.themePreset, state.polarity, state.amoledInk)
    }

    Surface(
        shape = RoundedCornerShape(tuning.cardCornerDp),
        color = semantics.cardElevated,
        border = BorderStroke(0.75.dp, semantics.subtleBorder),
        modifier = modifier.fillMaxWidth().testTag("compact_theme_picker_card"),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                ThemeSwatchBadge(item = active, sizeDp = 44)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = active.label,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${active.tagline} · ${ThemeCatalog.count} curated themes",
                        style = MaterialTheme.typography.bodySmall,
                        color = semantics.mutedCaption,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = { viewModel.rerollThemeCatalog() },
                    modifier = Modifier.weight(1f).height(48.dp).habitatButtonPhysics(role = ButtonPhysicsRole.SECONDARY).testTag("theme_reroll_button"),
                    contentPadding = PaddingValues(horizontal = 8.dp),
                ) {
                    Icon(Icons.Rounded.Shuffle, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Reroll", maxLines = 1)
                }
                OutlinedButton(
                    onClick = { viewModel.setThemeLockPolarity(!state.themeLockPolarity) },
                    modifier = Modifier.height(48.dp).testTag("theme_lock_polarity_button"),
                    contentPadding = PaddingValues(horizontal = 10.dp),
                ) {
                    Icon(
                        imageVector = if (state.themeLockPolarity) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                        contentDescription = if (state.themeLockPolarity) "Unlock polarity" else "Lock Light/Dark",
                        modifier = Modifier.size(16.dp),
                    )
                }
                OutlinedButton(
                    onClick = { viewModel.undoThemeCatalogRoll() },
                    enabled = state.themeUndoStack.isNotEmpty(),
                    modifier = Modifier.height(48.dp).testTag("theme_undo_button"),
                    contentPadding = PaddingValues(horizontal = 10.dp),
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = "Undo theme change", modifier = Modifier.size(16.dp))
                }
            }

            Button(
                onClick = onOpenBrowser,
                modifier = Modifier.fillMaxWidth().height(48.dp).habitatButtonPhysics(role = ButtonPhysicsRole.PRIMARY_CTA).testTag("theme_browse_all_button"),
            ) {
                Icon(Icons.Rounded.Palette, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Browse All ${ThemeCatalog.count} Themes")
            }
        }
    }
}

/**
 * Searchable, filterable modal browser (2-col Phone, 3-4 col Tablet) with real `Aa` contrast swatches.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ThemeCatalogBrowserSheet(
    state: HabitatUiState,
    viewModel: HabitatViewModel,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val semantics = HabitatTheme.colors
    var query by rememberSaveable { mutableStateOf("") }
    var selectedTag by rememberSaveable { mutableStateOf(ThemeFilterTag.ALL) }

    val activeId = remember(state.themePreset, state.polarity, state.amoledInk) {
        ThemeCatalog.findActive(state.themePreset, state.polarity, state.amoledInk).id
    }
    val filtered = remember(query, selectedTag) {
        ThemeCatalog.filter(query, selectedTag)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = semantics.sheetContainer,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text(
                        text = "Theme Gallery",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    )
                }
                IconButton(onClick = onDismiss, modifier = Modifier.testTag("theme_browser_close")) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close theme gallery")
                }
            }

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search themes (paper, sage, amoled, obsidian...)") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().testTag("theme_browser_search"),
            )

            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                ThemeFilterTag.entries.forEach { tag ->
                    FilterChip(
                        selected = selectedTag == tag,
                        onClick = { selectedTag = tag },
                        label = { Text(tag.label, maxLines = 1) },
                        modifier = Modifier.height(48.dp).testTag("theme_filter_${tag.name.lowercase()}"),
                    )
                }
            }

            BoxWithConstraints(modifier = Modifier.fillMaxWidth().heightIn(max = 460.dp)) {
                val cols = when {
                    maxWidth >= 820.dp -> 4
                    maxWidth >= 560.dp -> 3
                    else -> 2
                }
                LazyVerticalGrid(
                    columns = GridCells.Fixed(cols),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 12.dp),
                ) {
                    items(filtered, key = { it.id }) { item ->
                        ThemeSwatchCard(
                            item = item,
                            selected = item.id == activeId,
                            onClick = { viewModel.applyThemeCatalogItem(item) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ThemeSwatchCard(
    item: ThemeCatalogItem,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val tuning = LocalHabitatMotionTuning.current
    val canvas = Color(item.previewCanvasHex)
    val surface = Color(item.previewSurfaceHex)
    val primary = Color(item.previewPrimaryHex)
    val accent = Color(item.previewAccentHex)
    val text = Color(item.previewTextHex)

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(tuning.cardCornerDp.coerceAtMost(20.dp)),
        color = surface,
        border = BorderStroke(
            width = if (selected) 2.dp else 0.75.dp,
            color = if (selected) primary else text.copy(alpha = 0.14f),
        ),
        modifier = Modifier.fillMaxWidth().habitatButtonPhysics(role = ButtonPhysicsRole.CONNECTED_GROUP).testTag("theme_card_${item.id}"),
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(canvas)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            ) {
                Text(
                    text = "Aa",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = text,
                    modifier = Modifier.align(Alignment.CenterStart),
                )
                Row(
                    modifier = Modifier.align(Alignment.BottomEnd),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Box(modifier = Modifier.size(12.dp).clip(CircleShape).background(primary))
                    Box(modifier = Modifier.size(12.dp).clip(CircleShape).background(accent))
                }
                if (selected) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .size(20.dp)
                            .clip(CircleShape)
                            .background(primary),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.Check, contentDescription = "Active", tint = canvas, modifier = Modifier.size(13.dp))
                    }
                }
            }
            Text(
                text = item.label,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = item.tagline,
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = HabitatMono),
                color = text.copy(alpha = 0.68f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun ThemeSwatchBadge(item: ThemeCatalogItem, sizeDp: Int) {
    val canvas = Color(item.previewCanvasHex)
    val primary = Color(item.previewPrimaryHex)
    val accent = Color(item.previewAccentHex)
    val text = Color(item.previewTextHex)
    Box(
        modifier = Modifier
            .size(sizeDp.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(canvas)
            .padding(4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "Aa",
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
            color = text,
        )
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .size(10.dp)
                .clip(CircleShape)
                .background(primary),
        )
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .size(6.dp)
                .clip(CircleShape)
                .background(accent),
        )
    }
}
