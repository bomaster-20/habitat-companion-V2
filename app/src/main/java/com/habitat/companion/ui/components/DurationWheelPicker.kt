package com.habitat.companion.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.habitat.companion.core.theme.HabitatTextTokens
import com.habitat.companion.core.theme.HabitatTheme
import com.habitat.companion.core.theme.performHabitatHaptic
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Curbox-style draggable vertical wheel dial (1..240m) with haptic detents on every step,
 * sheet-safe nestedScroll consumption (so wheel dragging never dismisses parent sheets),
 * -5 / +5 nudge pills, and tap-center-number quick direct entry.
 */
@Composable
fun DurationWheelPicker(
    valueMinutes: Int,
    onValueChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    minMinutes: Int = 1,
    maxMinutes: Int = 240,
) {
    val semantics = HabitatTheme.colors
    val feel = HabitatTheme.feel
    val frameCfg = LocalFrameConfig.current
    val drumShape = frameCfg.shapeFor(isHero = true)
    val itemShape = frameCfg.shapeFor(isCompact = true)
    val dialogShape = frameCfg.sheetShape()
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val values = remember(minMinutes, maxMinutes) { (minMinutes..maxMinutes).toList() }
    val clampedInitial = valueMinutes.coerceIn(minMinutes, maxMinutes)
    val initialIndex = (clampedInitial - minMinutes).coerceIn(0, values.lastIndex)

    val listState = rememberLazyListState(initialFirstVisibleItemIndex = initialIndex)
    val flingBehavior = rememberSnapFlingBehavior(lazyListState = listState)
    var showDirectEntry by remember { mutableStateOf(false) }
    var draftText by remember(valueMinutes) { mutableStateOf(valueMinutes.toString()) }

    // Consume leftover vertical fling/scroll deltas so dragging inside a ModalBottomSheet
    // never dismisses or drags the sheet underneath.
    val sheetSafeNestedScroll = remember {
        object : NestedScrollConnection {
            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset = available

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity = available
        }
    }

    val centeredIndex by remember {
        derivedStateOf {
            val layoutInfo = listState.layoutInfo
            val viewportCenter = (layoutInfo.viewportStartOffset + layoutInfo.viewportEndOffset) / 2
            layoutInfo.visibleItemsInfo
                .minByOrNull { abs((it.offset + it.size / 2) - viewportCenter) }
                ?.index
                ?: listState.firstVisibleItemIndex
        }
    }

    LaunchedEffect(listState) {
        snapshotFlow { centeredIndex }
            .distinctUntilChanged()
            .collect { idx ->
                val minutes = values.getOrNull(idx) ?: return@collect
                if (minutes != valueMinutes) {
                    performHabitatHaptic(haptics, feel.hapticsLevel)
                    onValueChange(minutes)
                }
            }
    }

    LaunchedEffect(clampedInitial) {
        val targetIdx = (clampedInitial - minMinutes).coerceIn(0, values.lastIndex)
        if (targetIdx != centeredIndex && !listState.isScrollInProgress) {
            listState.scrollToItem(targetIdx)
        }
    }

    val itemHeight = 48.dp
    val drumHeight = itemHeight * 5

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
        ) {
            HabitatPillButton(
                onClick = {
                    val next = (valueMinutes - 5).coerceIn(minMinutes, maxMinutes)
                    onValueChange(next)
                    scope.launch { listState.animateScrollToItem(next - minMinutes) }
                },
                containerColor = semantics.cardHighest,
                contentColor = MaterialTheme.colorScheme.onSurface,
                minHeight = 44.dp,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
            ) {
                Text("-5m", style = HabitatTextTokens.TabularKpi, maxLines = 1, softWrap = false)
            }

            Box(
                modifier = Modifier
                    .width(156.dp)
                    .height(drumHeight)
                    .clip(drumShape)
                    .background(semantics.canvas)
                    .pixelBorder(drumShape, semantics.subtleBorder, semantics.borderWidth.coerceAtLeast(0.75.dp)),
                contentAlignment = Alignment.Center,
            ) {
                // Center highlight pill
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp)
                        .height(itemHeight)
                        .clip(itemShape)
                        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)),
                )

                LazyColumn(
                    state = listState,
                    flingBehavior = flingBehavior,
                    contentPadding = PaddingValues(vertical = itemHeight * 2),
                    modifier = Modifier
                        .fillMaxSize()
                        .nestedScroll(sheetSafeNestedScroll),
                ) {
                    items(count = values.size, key = { values[it] }, contentType = { "wheel_value" }) { idx ->
                        val minutes = values[idx]
                        val dist = abs(idx - centeredIndex)
                        val isCenter = dist == 0
                        val itemScale = when (dist) {
                            0 -> 1.12f
                            1 -> 0.94f
                            else -> 0.80f
                        }
                        val itemAlpha = when (dist) {
                            0 -> 1f
                            1 -> 0.56f
                            else -> 0.28f
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(itemHeight)
                                .graphicsLayer {
                                    scaleX = itemScale
                                    scaleY = itemScale
                                    alpha = itemAlpha
                                }
                                .then(
                                    if (isCenter) {
                                        Modifier.habitatPress(
                                            shape = itemShape,
                                            backgroundColor = Color.Transparent,
                                            onClick = {
                                                draftText = minutes.toString()
                                                showDirectEntry = true
                                            },
                                        )
                                    } else {
                                        Modifier
                                    },
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "${minutes}m",
                                style = MaterialTheme.typography.headlineMedium.copy(
                                    fontSize = if (isCenter) 28.sp else 20.sp,
                                    fontWeight = if (isCenter) FontWeight.Bold else FontWeight.Medium,
                                    fontFeatureSettings = "tnum",
                                ),
                                color = if (isCenter) MaterialTheme.colorScheme.onPrimaryContainer else semantics.mutedCaption,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                }

                // Soft top/bottom fade masks
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .height(itemHeight * 1.4f)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(semantics.canvas, Color.Transparent),
                            ),
                        ),
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(itemHeight * 1.4f)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color.Transparent, semantics.canvas),
                            ),
                        ),
                )
            }

            HabitatPillButton(
                onClick = {
                    val next = (valueMinutes + 5).coerceIn(minMinutes, maxMinutes)
                    onValueChange(next)
                    scope.launch { listState.animateScrollToItem(next - minMinutes) }
                },
                containerColor = semantics.cardHighest,
                contentColor = MaterialTheme.colorScheme.onSurface,
                minHeight = 44.dp,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
            ) {
                Text("+5m", style = HabitatTextTokens.TabularKpi, maxLines = 1, softWrap = false)
            }
        }

        Text(
            text = "Drag wheel or tap center to type ($minMinutes–${maxMinutes}m)",
            style = HabitatTextTokens.RowSubtitle,
            color = semantics.mutedCaption,
        )
    }

    if (showDirectEntry) {
        Dialog(onDismissRequest = { showDirectEntry = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(dialogShape)
                    .background(semantics.sheetContainer)
                    .pixelBorder(dialogShape, semantics.subtleBorder, 0.85.dp)
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text(
                    text = "Jump to duration",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                TextField(
                    value = draftText,
                    onValueChange = { raw -> draftText = raw.filter { it.isDigit() }.take(3) },
                    label = { Text("Minutes ($minMinutes–$maxMinutes)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    shape = itemShape,
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = semantics.cardElevated,
                        unfocusedContainerColor = semantics.cardElevated,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    HabitatPillButton(
                        onClick = { showDirectEntry = false },
                        containerColor = semantics.cardHighest,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Cancel")
                    }
                    HabitatPillButton(
                        onClick = {
                            val parsed = draftText.toIntOrNull()?.coerceIn(minMinutes, maxMinutes) ?: valueMinutes
                            onValueChange(parsed)
                            scope.launch { listState.scrollToItem(parsed - minMinutes) }
                            showDirectEntry = false
                        },
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Set ${draftText.toIntOrNull()?.coerceIn(minMinutes, maxMinutes) ?: valueMinutes}m")
                    }
                }
            }
        }
    }
}

/**
 * Reusable modal dialog wrapping DurationWheelPicker with Save/Cancel actions.
 */
@Composable
fun DurationWheelDialog(
    title: String,
    initialMinutes: Int,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit,
    minMinutes: Int = 1,
    maxMinutes: Int = 240,
    confirmLabel: String = "Apply",
) {
    val semantics = HabitatTheme.colors
    val frameCfg = LocalFrameConfig.current
    val dialogShape = frameCfg.sheetShape()
    val badgeShape = frameCfg.shapeFor(isCompact = true)
    var draft by remember(initialMinutes) { mutableIntStateOf(initialMinutes.coerceIn(minMinutes, maxMinutes)) }

    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(dialogShape)
                .background(semantics.sheetContainer)
                .pixelBorder(dialogShape, semantics.subtleBorder, semantics.borderWidth.coerceAtLeast(0.75.dp))
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Box(
                    modifier = Modifier
                        .clip(badgeShape)
                        .background(semantics.cardHighest)
                        .padding(horizontal = 12.dp, vertical = 5.dp),
                ) {
                    Text(
                        text = "${draft}m",
                        style = HabitatTextTokens.TabularKpi,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }

            DurationWheelPicker(
                valueMinutes = draft,
                onValueChange = { draft = it },
                minMinutes = minMinutes,
                maxMinutes = maxMinutes,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                HabitatPillButton(
                    onClick = onDismiss,
                    containerColor = semantics.cardHighest,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Cancel", maxLines = 1, softWrap = false)
                }
                HabitatPillButton(
                    onClick = { onConfirm(draft) },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.weight(1.2f),
                ) {
                    Text("$confirmLabel · ${draft}m", maxLines = 1, softWrap = false)
                }
            }
        }
    }
}
