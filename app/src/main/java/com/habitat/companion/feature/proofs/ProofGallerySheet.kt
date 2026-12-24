package com.habitat.companion.feature.proofs

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.habitat.companion.ui.components.HabitatPillButton
import com.habitat.companion.ui.components.HabitatSurfaceCard
import com.habitat.companion.ui.components.HabitatTokens
import com.habitat.companion.ui.components.LocalFrameConfig
import com.habitat.companion.ui.components.shapeFor
import com.habitat.companion.ui.components.sheetShape
import com.habitat.companion.ui.state.HabitatUiState
import com.habitat.companion.ui.state.HabitatViewModel
import com.habitat.companion.feature.tasks.ProofVerificationState
import com.habitat.companion.core.theme.HabitatMono
import com.habitat.companion.core.theme.HabitatTextTokens
import com.habitat.companion.core.theme.HabitatTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Filterable Proof Gallery & AI Verdict History bottom sheet.
 * Loads thumbnails asynchronously on Dispatchers.IO with aggressive downsampling so scrolling
 * stays smooth on 120Hz displays even with dozens of captured proofs.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ProofGallerySheet(
    state: HabitatUiState,
    viewModel: HabitatViewModel,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val semantics = HabitatTheme.colors
    val frameCfg = LocalFrameConfig.current
    val compactShape = frameCfg.shapeFor(isCompact = true)

    var selectedFilter by rememberSaveable { mutableStateOf(ProofGalleryFilter.ALL) }
    var isLoading by remember { mutableStateOf(true) }
    var galleryItems by remember { mutableStateOf<List<ProofGalleryItem>>(emptyList()) }
    var isRetryingBatch by remember { mutableStateOf(false) }

    LaunchedEffect(state.verifiedProofTargetIds, state.unifiedTasksSnapshot.items) {
        isLoading = true
        galleryItems = viewModel.loadProofGalleryItems(state.unifiedTasksSnapshot.items)
        isLoading = false
    }

    val counts = remember(galleryItems) { ProofGalleryHelpers.countByFilter(galleryItems) }
    val filteredItems = remember(galleryItems, selectedFilter) {
        ProofGalleryHelpers.filterItems(galleryItems, selectedFilter)
    }
    val retryablePendingCount = remember(galleryItems) {
        galleryItems.count { it.canRetryAi && it.verificationState == ProofVerificationState.PENDING_AI }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = semantics.sheetContainer,
        shape = frameCfg.sheetShape(),
        dragHandle = { BottomSheetDefaults.DragHandle(color = semantics.subtleBorder) },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 920.dp)
                .align(Alignment.CenterHorizontally)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 6.dp)
                .testTag("proof_gallery_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PhotoLibrary,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Column {
                        Text(
                            text = "Proof Gallery & Verdicts",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "${galleryItems.size} capture(s) · Local + AI audit trail",
                            style = HabitatTextTokens.MonoCaption,
                            color = semantics.mutedCaption,
                        )
                    }
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("proof_gallery_close_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close proof gallery",
                        tint = semantics.mutedCaption,
                    )
                }
            }

            // Filter Chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ProofGalleryFilter.entries.forEach { filter ->
                    val active = selectedFilter == filter
                    val count = counts[filter] ?: 0
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(compactShape)
                            .background(
                                if (active) MaterialTheme.colorScheme.primary else semantics.cardHighest,
                            )
                            .border(
                                0.75.dp,
                                if (active) MaterialTheme.colorScheme.primary else semantics.subtleBorder,
                                compactShape,
                            )
                            .clickable { selectedFilter = filter }
                            .padding(horizontal = 12.dp, vertical = 7.dp)
                            .testTag("proof_gallery_filter_${filter.name.lowercase()}"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "${filter.label} ($count)",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                            ),
                            color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }

            // Batch Retry Banner when pending AI proofs exist
            if (retryablePendingCount > 0) {
                HabitatSurfaceCard(
                    elevated = false,
                    borderTint = semantics.warning.copy(alpha = 0.45f),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "$retryablePendingCount pending AI check(s)",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = semantics.warning,
                            )
                            Text(
                                text = "Re-verify saved photos now that you're online.",
                                style = MaterialTheme.typography.bodySmall,
                                color = semantics.mutedCaption,
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        HabitatPillButton(
                            onClick = {
                                if (!isRetryingBatch) {
                                    isRetryingBatch = true
                                    viewModel.retryAllPendingAiProofs {
                                        isRetryingBatch = false
                                    }
                                }
                            },
                            enabled = !isRetryingBatch,
                            containerColor = semantics.warningContainer,
                            contentColor = semantics.onWarningContainer,
                            minHeight = 48.dp,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier.testTag("proof_gallery_retry_all_button"),
                        ) {
                            if (isRetryingBatch) {
                                CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(15.dp))
                            }
                            Spacer(Modifier.width(4.dp))
                            Text("Retry All", maxLines = 1, softWrap = false)
                        }
                    }
                }
            }

            if (isLoading) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(160.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(strokeWidth = 2.5.dp)
                }
            } else if (filteredItems.isEmpty()) {
                HabitatSurfaceCard(elevated = false) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CameraAlt,
                            contentDescription = null,
                            tint = semantics.mutedCaption,
                            modifier = Modifier.size(28.dp),
                        )
                        Text(
                            text = if (selectedFilter == ProofGalleryFilter.ALL) {
                                "No proof photos captured yet."
                            } else {
                                "No ${selectedFilter.label.lowercase()} proofs."
                            },
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        HabitatPillButton(
                            onClick = {
                                onDismiss()
                                viewModel.openCameraProofForTask(null)
                            },
                            minHeight = 48.dp,
                        ) {
                            Icon(Icons.Rounded.CameraAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Capture Proof")
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp)
                        .weight(1f, fill = false),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 16.dp),
                ) {
                    items(
                        items = filteredItems,
                        key = { it.targetId },
                        contentType = { "proof_gallery_item" },
                    ) { item ->
                        ProofGalleryItemCard(
                            item = item,
                            onRetryAi = { viewModel.retryAiVerificationForTask(item.targetId) },
                            onRetake = {
                                onDismiss()
                                viewModel.openCameraProofForTask(item.targetId)
                            },
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProofGalleryItemCard(
    item: ProofGalleryItem,
    onRetryAi: () -> Unit,
    onRetake: () -> Unit,
) {
    val semantics = HabitatTheme.colors
    val compactShape = LocalFrameConfig.current.shapeFor(isCompact = true)

    val (badgeLabel, badgeTint, badgeIcon) = when (item.verificationState) {
        ProofVerificationState.AI_VERIFIED ->
            Triple("AI Verified (${item.confidencePercent}%)", semantics.positive, Icons.Rounded.VerifiedUser)
        ProofVerificationState.PENDING_AI ->
            Triple("Pending AI", semantics.warning, Icons.Rounded.HourglassTop)
        ProofVerificationState.REJECTED ->
            Triple("Rejected (${item.confidencePercent}%)", semantics.danger, Icons.Rounded.ErrorOutline)
        ProofVerificationState.LOCAL_HASH_ONLY ->
            Triple("Local Hash", semantics.positive, Icons.Rounded.Shield)
        ProofVerificationState.NONE ->
            Triple("Saved", semantics.mutedCaption, Icons.Rounded.Shield)
    }

    val ctx = LocalContext.current
    val cacheKey = "${item.sha256.ifBlank { item.targetId }}|${item.filePath}"
    val thumbnail by produceState<ImageBitmap?>(initialValue = ProofThumbnailCache.get(cacheKey), key1 = cacheKey) {
        if (value == null) {
            value = withContext(Dispatchers.IO) {
                val resolvedPath = resolveReadableProofPath(ctx.filesDir, item.sha256, item.filePath)
                if (resolvedPath != null) {
                    decodeProofThumbnail(resolvedPath)?.also { ProofThumbnailCache.put(cacheKey, it) }
                } else {
                    null
                }
            }
        }
    }

    HabitatSurfaceCard(
        elevated = false,
        borderTint = when (item.verificationState) {
            ProofVerificationState.PENDING_AI -> semantics.warning.copy(alpha = 0.45f)
            ProofVerificationState.REJECTED -> semantics.danger.copy(alpha = 0.45f)
            ProofVerificationState.AI_VERIFIED -> semantics.positive.copy(alpha = 0.35f)
            else -> null
        },
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(compactShape)
                    .background(semantics.cardHighest)
                    .border(0.75.dp, semantics.subtleBorder, compactShape),
                contentAlignment = Alignment.Center,
            ) {
                val bmp = thumbnail
                if (bmp != null) {
                    Image(
                        bitmap = bmp,
                        contentDescription = "Proof thumbnail for ${item.targetTitle}",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(72.dp),
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.CameraAlt,
                        contentDescription = "Thumbnail unavailable",
                        tint = semantics.mutedCaption,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = item.targetTitle,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = badgeIcon,
                        contentDescription = badgeLabel,
                        tint = badgeTint,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = badgeLabel,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = HabitatMono,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = badgeTint,
                    )
                }
                Text(
                    text = "${ProofGalleryHelpers.formatTimestamp(item.verifiedAtMs)} · ${item.shortHash}",
                    style = HabitatTextTokens.MonoCaption,
                    color = semantics.mutedCaption,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (item.challengePrompt.isNotBlank()) {
                    Text(
                        text = "Challenge: ${item.challengePrompt}",
                        style = MaterialTheme.typography.labelSmall,
                        color = semantics.mutedCaption,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (item.aiReason.isNotBlank()) {
                    Text(
                        text = "Verdict: ${item.aiReason}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = HabitatMono),
                        color = if (item.verificationState == ProofVerificationState.REJECTED) {
                            semantics.danger
                        } else {
                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f)
                        },
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (item.canRetryAi) {
                        HabitatPillButton(
                            onClick = onRetryAi,
                            containerColor = semantics.warningContainer,
                            contentColor = semantics.onWarningContainer,
                            minHeight = 48.dp,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Retry AI", maxLines = 1, softWrap = false)
                        }
                    }
                    HabitatPillButton(
                        onClick = onRetake,
                        containerColor = semantics.cardHighest,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        minHeight = 48.dp,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    ) {
                        Icon(Icons.Rounded.CameraAlt, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Retake", maxLines = 1, softWrap = false)
                    }
                }
            }
        }
    }
}

private object ProofThumbnailCache {
    private val cache = LruCache<String, ImageBitmap>(24)
    fun get(key: String): ImageBitmap? = cache.get(key)
    fun put(key: String, bmp: ImageBitmap) {
        cache.put(key, bmp)
    }
}

internal fun resolveReadableProofPath(
    filesDir: File,
    sha256: String,
    legacyPath: String,
): String? {
    if (sha256.isNotBlank()) {
        val canonical = File(File(filesDir, com.habitat.companion.feature.proofs.camera.ProofFileStore.PROOF_DIR_NAME), "proof_${sha256.lowercase()}.jpg")
        if (canonical.exists() && canonical.isFile && canonical.length() > 0L) {
            return canonical.absolutePath
        }
    }
    if (legacyPath.isNotBlank()) {
        val legacy = File(legacyPath)
        if (legacy.exists() && legacy.isFile && legacy.length() > 0L) {
            return legacy.absolutePath
        }
    }
    return null
}

private fun decodeProofThumbnail(filePath: String): ImageBitmap? {
    if (filePath.isBlank()) return null
    val file = File(filePath)
    if (!file.exists() || !file.isFile) return null
    return runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        val maxEdge = maxOf(bounds.outWidth, bounds.outHeight)
        if (maxEdge <= 0) return null
        var sample = 1
        while (maxEdge / sample > 280) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        BitmapFactory.decodeFile(file.absolutePath, opts)?.asImageBitmap()
    }.getOrNull()
}
