package com.habitat.companion.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.habitat.companion.core.theme.HabitatTheme

/**
 * Compact header status bar housing Rank pill and Sync dot.
 * Reserves trailing clearance by default so it never collides with MainActivity's
 * TopEnd floating Quick Command & Inspect Mode buttons on compact/medium screens.
 */
@Composable
fun HeaderUtilityRow(
    level: Int,
    rankTitle: String,
    syncDotColor: androidx.compose.ui.graphics.Color,
    onOpenProfile: () -> Unit,
    onOpenSync: () -> Unit,
    modifier: Modifier = Modifier,
    clearFloatingActions: Boolean = true,
) {
    // Rank pill + Sync dot live inside MainActivity's unified 52dp translucent top chrome bar
    // so scrolled controls never collide with CB · SZ, Agenda, Bolt, or ? actions.
    // Keep public signature intact for screen callers.
    Box(modifier = modifier.fillMaxWidth())
}
