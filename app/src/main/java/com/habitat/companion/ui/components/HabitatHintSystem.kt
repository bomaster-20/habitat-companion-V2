package com.habitat.companion.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.habitat.companion.feature.settings.HabitatHint
import com.habitat.companion.ui.state.HabitatTabId
import com.habitat.companion.feature.settings.HintRegistry
import com.habitat.companion.core.theme.HabitatMono
import com.habitat.companion.core.theme.HabitatTextTokens
import com.habitat.companion.core.theme.HabitatTheme

/** Currently displayed contextual hint along with an optional live diagnostic value. */
@Stable
data class ActiveHintPayload(
    val hint: HabitatHint,
    val liveValue: String? = null,
)

/** Compose-observable controller managing contextual tooltip inspection and active hint popovers. */
@Stable
class HintController {
    var activePayload by mutableStateOf<ActiveHintPayload?>(null)
        private set

    var inspectMode by mutableStateOf(false)
        private set

    fun show(hintId: String, liveValue: String? = null) {
        activePayload = ActiveHintPayload(HintRegistry.get(hintId), liveValue)
    }

    fun showCustom(hint: HabitatHint, liveValue: String? = null) {
        activePayload = ActiveHintPayload(hint, liveValue)
    }

    fun dismiss() {
        activePayload = null
    }

    fun toggleInspectMode() {
        inspectMode = !inspectMode
        if (!inspectMode) activePayload = null
    }

    fun exitInspectMode() {
        inspectMode = false
    }
}

val LocalHintController = compositionLocalOf { HintController() }

/**
 * Reusable long-press explainer modifier using combinedClickable.
 * - Normal tap invokes `onClick` unless global `?` Inspect Mode is ON (in which case it explains).
 * - Long-press always triggers subtle haptic feedback and opens the explainer window.
 * - Does NOT attach to Hold-to-Forfeit buttons or TREE pan/zoom canvas backgrounds.
 */
@OptIn(ExperimentalFoundationApi::class)
fun Modifier.habitatHint(
    hintId: String,
    liveValue: String? = null,
    onClick: (() -> Unit)? = null,
): Modifier = composed {
    val controller = LocalHintController.current
    val haptics = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    this.combinedClickable(
        interactionSource = interactionSource,
        indication = null,
        onClick = {
            if (controller.inspectMode) {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                controller.show(hintId, liveValue)
            } else {
                onClick?.invoke()
            }
        },
        onLongClick = {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            controller.show(hintId, liveValue)
        },
    )
}

/** Slim top banner shown when `?` Inspect Mode is active. */
@Composable
fun InspectModeBanner(
    visible: Boolean,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val semantics = HabitatTheme.colors
    val frameCfg = LocalFrameConfig.current
    val shape = frameCfg.shapeFor(isCompact = true)
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn() + slideInVertically { -it },
        exit = fadeOut() + slideOutVertically { -it },
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 560.dp)
                .clip(shape)
                .background(MaterialTheme.colorScheme.primaryContainer)
                .pixelBorder(shape, MaterialTheme.colorScheme.primary.copy(alpha = 0.65f), 1.dp)
                .padding(horizontal = 12.dp, vertical = 6.dp)
                .testTag("inspect_mode_banner"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.HelpOutline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = "Inspect Mode ON — tap anything to explain",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    maxLines = 1,
                )
            }
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .habitatPress(
                        shape = shape,
                        backgroundColor = MaterialTheme.colorScheme.primary,
                        onClick = onDone,
                    )
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "Done",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onPrimary,
                )
            }
        }
    }
}

/** Root floating explainer window matching LocalHabitatAppearance & LocalFrameConfig. */
@Composable
fun HabitatHintOverlay(
    controller: HintController,
    onJumpToTab: (HabitatTabId) -> Unit,
) {
    val payload = controller.activePayload ?: return
    val hint = payload.hint
    val semantics = HabitatTheme.colors
    val tone = HabitatTheme.visual.tone
    val frameCfg = LocalFrameConfig.current
    val cardShape = frameCfg.shapeFor(isHero = true)
    val badgeShape = frameCfg.shapeFor(isCompact = true)

    Dialog(
        onDismissRequest = controller::dismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(semantics.canvas.copy(alpha = 0.68f))
                .clickable(onClick = controller::dismiss)
                .padding(horizontal = 20.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 420.dp)
                    .clip(cardShape)
                    .background(semantics.sheetContainer)
                    .pixelBorder(cardShape, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f), 1.25.dp)
                    .clickable(enabled = false) {}
                    .padding(18.dp)
                    .testTag("habitat_hint_overlay"),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.HelpOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                        Box(
                            modifier = Modifier
                                .clip(badgeShape)
                                .background(semantics.cardHighest)
                                .border(0.75.dp, semantics.subtleBorder, badgeShape)
                                .padding(horizontal = 8.dp, vertical = 3.dp),
                        ) {
                            Text(
                                text = hint.category.uppercase(),
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = HabitatMono, fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                    IconButton(onClick = controller::dismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close hint")
                    }
                }

                Text(
                    text = hint.titleFor(tone),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                )

                Text(
                    text = hint.bodyFor(tone),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.88f),
                )

                val readout = payload.liveValue ?: hint.formulaHint
                if (!readout.isNullOrBlank()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(badgeShape)
                            .background(semantics.cardHighest)
                            .border(0.75.dp, semantics.subtleBorder, badgeShape)
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                    ) {
                        Text(
                            text = readout,
                            style = HabitatTextTokens.MonoCaption.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontFeatureSettings = "tnum",
                            ),
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(2.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    hint.jumpTargetTab?.let { target ->
                        HabitatPillButton(
                            onClick = {
                                controller.dismiss()
                                controller.exitInspectMode()
                                onJumpToTab(target)
                            },
                            containerColor = semantics.cardHighest,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Open")
                        }
                    }
                    HabitatPillButton(
                        onClick = controller::dismiss,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Got it")
                    }
                }
            }
        }
    }
}
