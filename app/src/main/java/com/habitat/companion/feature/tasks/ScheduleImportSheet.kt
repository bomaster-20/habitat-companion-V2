package com.habitat.companion.feature.tasks

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.habitat.companion.core.theme.HabitatTheme
import com.habitat.companion.feature.proofs.GeminiProofVerifier
import kotlinx.coroutines.launch
import java.time.LocalDate

/**
 * BYOK Gemini **Import Schedule** bottom sheet supporting pasted text OR zero-permission
 * document picker (images or PDFs). Shows an editable preview checklist
 * before batch-creating Habitat tasks (tagged to Category Caps) and optional Calendar events.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ScheduleImportSheet(
    geminiVerifier: GeminiProofVerifier?,
    canWriteCalendar: Boolean,
    onCommitItems: (items: List<ImportedScheduleItem>, writeToCalendar: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val semantics = HabitatTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var pastedText by remember { mutableStateOf("") }
    var pickedUri by remember { mutableStateOf<Uri?>(null) }
    var pickedLabel by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var previewItems by remember { mutableStateOf<List<ImportedScheduleItem>>(emptyList()) }
    var writeToCalendar by remember { mutableStateOf(false) }

    val docPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            pickedUri = uri
            pickedLabel = uri.lastPathSegment?.substringAfterLast('/')?.ifBlank { "Selected file" } ?: "Selected file"
            errorMessage = null
        }
    }

    val runParse: () -> Unit = {
        val verifier = geminiVerifier
        if (verifier == null || !verifier.hasApiKey()) {
            errorMessage = "Add your Gemini API key in Settings -> AI Proof before importing."
        } else if (pastedText.isBlank() && pickedUri == null) {
            errorMessage = "Paste schedule text or attach an image/PDF first."
        } else {
            isLoading = true
            errorMessage = null
            scope.launch {
                try {
                    var b64: String? = null
                    var mime: String? = null
                    val uri = pickedUri
                    if (uri != null) {
                        val fileRes = ScheduleImportEngine.readUriToBase64Safely(context, uri)
                        fileRes.onFailure { err ->
                            errorMessage = err.message ?: "Could not read attached document."
                            isLoading = false
                            return@launch
                        }
                        val pair = fileRes.getOrNull()
                        b64 = pair?.first
                        mime = pair?.second
                    }
                    val modelId = verifier.getSelectedModelId()
                    val body = ScheduleImportEngine.buildImportRequestBody(
                        modelId = modelId,
                        pastedText = pastedText,
                        defaultDateIso = LocalDate.now().toString(),
                        inlineBase64Data = b64,
                        inlineMimeType = mime,
                    )
                    when (val gen = verifier.generateRawContent(body, modelIdOverride = modelId)) {
                        is GeminiProofVerifier.RawGenerateResult.Ok -> {
                            when (val parsed = ScheduleImportEngine.parseScheduleJson(gen.candidateText)) {
                                is ScheduleImportParseResult.Ok -> previewItems = parsed.items
                                is ScheduleImportParseResult.Error -> errorMessage = parsed.message
                            }
                        }
                        is GeminiProofVerifier.RawGenerateResult.Error -> {
                            errorMessage = if (gen.httpStatus > 0) {
                                "Gemini HTTP ${gen.httpStatus}: ${gen.message}"
                            } else {
                                gen.message
                            }
                        }
                    }
                } finally {
                    isLoading = false
                }
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = semantics.cardElevated,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 640.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Import Schedule (BYOK Gemini)",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    )
                    Text(
                        text = "Review every item before adding to Tasks or Calendar.",
                        style = MaterialTheme.typography.labelSmall,
                        color = semantics.mutedCaption,
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close Import Schedule")
                }
            }

            if (previewItems.isEmpty()) {
                OutlinedTextField(
                    value = pastedText,
                    onValueChange = { pastedText = it },
                    label = { Text("Paste timetable text") },
                    placeholder = { Text("e.g. Sun 09:00-11:00 Cardio Lab, Mon 12:00 Renal Lecture...") },
                    minLines = 3,
                    maxLines = 6,
                    modifier = Modifier.fillMaxWidth().testTag("schedule_import_text_input"),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedButton(
                        onClick = { docPicker.launch(arrayOf("image/*", "application/pdf")) },
                        modifier = Modifier.height(48.dp).testTag("schedule_import_pick_file"),
                    ) {
                        Icon(Icons.Rounded.AttachFile, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (pickedLabel.isBlank()) "Pick Image / PDF" else pickedLabel, maxLines = 1)
                    }
                    if (pickedUri != null) {
                        IconButton(onClick = { pickedUri = null; pickedLabel = "" }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Remove attachment")
                        }
                    }
                }
                Button(
                    onClick = runParse,
                    enabled = !isLoading,
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("schedule_import_parse_button"),
                ) {
                    if (isLoading) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text("Parsing with Gemini...")
                    } else {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Parse Schedule Preview")
                    }
                }
            } else {
                Text(
                    text = "Preview (${previewItems.count { it.selected }}/${previewItems.size} selected)",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                )
                previewItems.forEachIndexed { index, item ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = semantics.cardHighest,
                        border = BorderStroke(0.75.dp, semantics.subtleBorder),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Checkbox(
                                    checked = item.selected,
                                    onCheckedChange = { checked ->
                                        previewItems = previewItems.toMutableList().also {
                                            it[index] = item.copy(selected = checked)
                                        }
                                    },
                                )
                                OutlinedTextField(
                                    value = item.title,
                                    onValueChange = { next ->
                                        previewItems = previewItems.toMutableList().also {
                                            it[index] = item.copy(title = next)
                                        }
                                    },
                                    label = { Text("Title") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            Text(
                                text = "${item.date}${if (item.startTime.isNotBlank()) " · ${item.startTime}" else ""}${if (item.endTime.isNotBlank()) "–${item.endTime}" else ""} · ${item.durationMinutes}m → Cap: ${item.category.toEarnCategory().label}",
                                style = MaterialTheme.typography.labelSmall,
                                color = semantics.mutedCaption,
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                ScheduleImportCategory.entries.forEach { cat ->
                                    FilterChip(
                                        selected = item.category == cat,
                                        onClick = {
                                            previewItems = previewItems.toMutableList().also {
                                                it[index] = item.copy(category = cat)
                                            }
                                        },
                                        label = { Text(cat.label) },
                                        modifier = Modifier.height(48.dp),
                                    )
                                }
                            }
                        }
                    }
                }
                if (canWriteCalendar) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Also write to Calendar", style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium))
                            Text("Creates matching CalendarContract events", style = MaterialTheme.typography.labelSmall, color = semantics.mutedCaption)
                        }
                        Switch(checked = writeToCalendar, onCheckedChange = { writeToCalendar = it })
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = { previewItems = emptyList() },
                        modifier = Modifier.weight(1f).height(48.dp),
                    ) {
                        Text("Back")
                    }
                    Button(
                        onClick = {
                            val chosen = previewItems.filter { it.selected && it.title.isNotBlank() }
                            if (chosen.isNotEmpty()) {
                                onCommitItems(chosen, writeToCalendar && canWriteCalendar)
                                onDismiss()
                            }
                        },
                        enabled = previewItems.any { it.selected && it.title.isNotBlank() },
                        modifier = Modifier.weight(1f).height(48.dp).testTag("schedule_import_commit_button"),
                    ) {
                        Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Add ${previewItems.count { it.selected }}")
                    }
                }
            }

            if (!errorMessage.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = errorMessage.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                        )
                        OutlinedButton(
                            onClick = runParse,
                            modifier = Modifier.height(48.dp).testTag("schedule_import_retry_button"),
                        ) {
                            Text("Retry")
                        }
                    }
                }
            }
        }
    }
}
