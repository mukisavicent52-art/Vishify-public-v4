package com.example.ui.screens.admin

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Publish
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Unpublished
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.idmanagement.LyricsApprovalMode
import com.example.data.idmanagement.LyricsImportBatch
import com.example.data.idmanagement.LyricsRecord
import com.example.data.idmanagement.LyricsStatus
import com.example.data.idmanagement.LyricsVersionEntry
import com.example.data.lyrics.LyricsImportCandidate
import com.example.data.lyrics.LyricsManagementUtils
import com.example.data.model.Track
import com.example.ui.components.GlassCard
import com.example.ui.theme.BgSecondary
import com.example.ui.theme.ErrorAccent
import com.example.ui.theme.MintAccent
import com.example.ui.theme.OnMint
import com.example.ui.theme.PurpleAccent
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarningAccent
import com.example.viewmodel.AdminDashboardData
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val LYRICS_CSV_TEMPLATE =
    "song_id,title,artist,format,lyrics\n" +
        "\"SNG001\",\"Example Song\",\"Example Artist\",\"lrc\",\"[00:00.00] First line\n[00:05.00] Second line\"\n"

fun LazyListScope.renderLyricsManagementPane(
    data: AdminDashboardData,
    canWrite: Boolean,
    isBatchRunning: Boolean,
    batchProgressText: String,
    initialTrackId: String? = null,
    onSaveLyrics: (Track, String, String?, Boolean, String, LyricsRecord?, (Result<LyricsRecord>) -> Unit) -> Unit,
    onSetLyricsPublished: (LyricsRecord, Boolean) -> Unit,
    onLoadVersions: (String, (List<LyricsVersionEntry>) -> Unit) -> Unit,
    onRestoreVersion: (LyricsRecord, LyricsVersionEntry, Track, (Result<LyricsRecord>) -> Unit) -> Unit,
    onRunBatchImport: (List<LyricsImportCandidate>, String, String, LyricsApprovalMode, Boolean, (Result<LyricsImportBatch>) -> Unit) -> Unit,
    onOpenBatchHistory: () -> Unit,
    onExportMissingLyrics: () -> Unit = {}
) {
    item(key = "lyrics_management_pane") {
        val context = LocalContext.current
        val scope = rememberCoroutineScope()

        var modeTab by remember { mutableStateOf("Manual Entry") }
        var searchQuery by remember { mutableStateOf("") }
        var selectedTrackId by remember(initialTrackId) { mutableStateOf(initialTrackId) }

        val lyricsBySongId = remember(data.lyricsRecords) {
            data.lyricsRecords.associateBy { it.songDocId }
        }
        val selectedTrack = remember(data.tracks, selectedTrackId) {
            data.tracks.firstOrNull { it.id == selectedTrackId } ?: data.tracks.firstOrNull()
        }
        val existingRecord = selectedTrack?.let { lyricsBySongId[it.id] }

        var editorText by remember(selectedTrack?.id, existingRecord?.version) {
            mutableStateOf(existingRecord?.content ?: selectedTrack?.lyrics.orEmpty())
        }
        var formatOverride by remember(selectedTrack?.id, existingRecord?.version) {
            mutableStateOf(existingRecord?.format ?: "auto")
        }
        var editReason by remember(selectedTrack?.id) { mutableStateOf("Manual update") }
        var publishNow by remember(selectedTrack?.id) { mutableStateOf(existingRecord?.published ?: false) }
        var showOverwriteDialog by remember { mutableStateOf(false) }
        var pendingPublishFlag by remember { mutableStateOf(false) }
        var versionDialogEntries by remember { mutableStateOf<List<LyricsVersionEntry>?>(null) }

        // Batch importer state
        var approvalMode by remember { mutableStateOf(LyricsApprovalMode.MANUAL) }
        var allowBatchOverwrite by remember { mutableStateOf(false) }
        var batchSourceName by remember { mutableStateOf<String?>(null) }
        var batchSourceType by remember { mutableStateOf("csv") }
        var batchCandidates by remember { mutableStateOf<List<LyricsImportCandidate>>(emptyList()) }
        var batchParseError by remember { mutableStateOf<String?>(null) }
        var templateMsg by remember { mutableStateOf<String?>(null) }

        val batchPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) {
                val fileName = resolveLyricsFileName(context, uri)
                scope.launch {
                    val existingBySongMap = data.lyricsRecords.associateBy { it.songDocId }
                    val parsed = withContext(Dispatchers.IO) {
                        runCatching {
                            val lower = fileName.lowercase()
                            when {
                                lower.endsWith(".zip") -> {
                                    context.contentResolver.openInputStream(uri)?.use { stream ->
                                        LyricsManagementUtils.parseLyricsZip(stream, data.tracks, existingBySongMap)
                                    } ?: Result.failure(IllegalStateException("Unable to read ZIP file."))
                                }
                                lower.endsWith(".xlsx") -> {
                                    context.contentResolver.openInputStream(uri)?.use { stream ->
                                        LyricsManagementUtils.parseLyricsXlsx(stream, data.tracks, existingBySongMap)
                                    } ?: Result.failure(IllegalStateException("Unable to read XLSX file."))
                                }
                                else -> {
                                    val text = context.contentResolver.openInputStream(uri)
                                        ?.bufferedReader(Charsets.UTF_8)
                                        ?.use { it.readText() }
                                        ?: error("Unable to read CSV file.")
                                    LyricsManagementUtils.parseLyricsCsv(text, data.tracks, existingBySongMap)
                                }
                            }
                        }.getOrElse { Result.failure(it) }
                    }
                    batchSourceName = fileName
                    batchSourceType = when {
                        fileName.endsWith(".zip", true) -> "zip"
                        fileName.endsWith(".xlsx", true) -> "xlsx"
                        else -> "csv"
                    }
                    parsed.onSuccess {
                        batchCandidates = it
                        batchParseError = null
                    }.onFailure { err ->
                        batchCandidates = emptyList()
                        batchParseError = err.message ?: "Could not parse selected file."
                    }
                }
            }
        }

        val templateSaver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
            if (uri != null) {
                scope.launch {
                    val res = withContext(Dispatchers.IO) {
                        runCatching {
                            context.contentResolver.openOutputStream(uri)?.bufferedWriter(Charsets.UTF_8)?.use {
                                it.write(LYRICS_CSV_TEMPLATE)
                            } ?: error("Could not open destination file.")
                        }
                    }
                    templateMsg = res.fold(
                        onSuccess = { "Saved lyrics CSV template." },
                        onFailure = { "Template save failed: ${it.message}" }
                    )
                }
            }
        }

        val filteredTracks = remember(data.tracks, searchQuery) {
            val q = searchQuery.trim().lowercase()
            if (q.isEmpty()) data.tracks.take(25)
            else data.tracks.filter { t ->
                t.title.lowercase().contains(q) ||
                    t.artistName.lowercase().contains(q) ||
                    t.songCode.orEmpty().lowercase().contains(q) ||
                    t.lyricsCode.orEmpty().lowercase().contains(q)
            }.take(25)
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("admin_lyrics_management_screen"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            GlassCard(cornerRadius = 18.dp, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.Lyrics, contentDescription = null, tint = MintAccent, modifier = Modifier.size(24.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Lyrics Management", style = MaterialTheme.typography.titleLarge, color = TextPrimary, fontWeight = FontWeight.Bold)
                            Text("Original language plain text & LRC • Permanent LYR IDs & version history", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        }
                        IconButtonCompatHistory(onClick = onOpenBatchHistory)
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = onExportMissingLyrics,
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("btn_lyrics_quick_export")
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = null, tint = MintAccent, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("EXPORT Missing / Incomplete Lyrics", color = MintAccent, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AdminSummaryStatTile("Published", "${data.lyricsRecords.count { it.published }}", MintAccent)
                        AdminSummaryStatTile("Drafts", "${data.lyricsRecords.count { !it.published && it.status == LyricsStatus.DRAFT.value }}", WarningAccent)
                        AdminSummaryStatTile("Review", "${data.lyricsRecords.count { it.status == LyricsStatus.NEEDS_REVIEW.value }}", ErrorAccent)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("Manual Entry", "Batch Import (CSV/XLSX/ZIP)").forEach { label ->
                            FilterChip(
                                selected = modeTab == label,
                                onClick = { modeTab = label },
                                label = { Text(label) },
                                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = MintAccent, selectedLabelColor = OnMint),
                                modifier = Modifier.minimumInteractiveComponentSize()
                            )
                        }
                    }
                }
            }

            if (modeTab == "Manual Entry") {
                GlassCard(cornerRadius = 16.dp, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            label = { Text("Find song by Song ID (SNG001), Title, Artist, or LYR ID") },
                            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = MintAccent) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("lyrics_song_search_input")
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            filteredTracks.forEach { t ->
                                val rec = lyricsBySongId[t.id]
                                val status = LyricsManagementUtils.evaluateTrackLyricsStatus(t, rec).first
                                val label = "${t.songCode ?: "NO-ID"} • ${t.title.take(18)}"
                                FilterChip(
                                    selected = selectedTrack?.id == t.id,
                                    onClick = { selectedTrackId = t.id },
                                    label = { Text(label, maxLines = 1) },
                                    trailingIcon = {
                                        Text(
                                            when (status) {
                                                LyricsStatus.AVAILABLE -> "✓"
                                                LyricsStatus.DRAFT -> "D"
                                                LyricsStatus.NEEDS_REVIEW -> "!"
                                                LyricsStatus.MISSING -> "—"
                                            },
                                            color = when (status) {
                                                LyricsStatus.AVAILABLE -> MintAccent
                                                LyricsStatus.DRAFT -> WarningAccent
                                                LyricsStatus.NEEDS_REVIEW -> ErrorAccent
                                                LyricsStatus.MISSING -> TextMuted
                                            },
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                )
                            }
                        }
                    }
                }

                selectedTrack?.let { track ->
                    val validation = remember(editorText, formatOverride) {
                        LyricsManagementUtils.validateLyrics(editorText, formatOverride.takeIf { it != "auto" })
                    }
                    GlassCard(cornerRadius = 16.dp, modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                Column(Modifier.weight(1f)) {
                                    Text(track.title, style = MaterialTheme.typography.titleMedium, color = TextPrimary, fontWeight = FontWeight.Bold)
                                    Text(
                                        "${track.artistName} • ${track.songCode ?: "Unassigned"} • ${existingRecord?.lyricsCode ?: "No LYR ID yet"}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = PurpleAccent
                                    )
                                }
                                AdminStatusBadge(
                                    text = LyricsManagementUtils.evaluateTrackLyricsStatus(track, existingRecord).first.label,
                                    color = when (LyricsManagementUtils.evaluateTrackLyricsStatus(track, existingRecord).first) {
                                        LyricsStatus.AVAILABLE -> MintAccent
                                        LyricsStatus.DRAFT -> WarningAccent
                                        LyricsStatus.NEEDS_REVIEW -> ErrorAccent
                                        LyricsStatus.MISSING -> TextMuted
                                    }
                                )
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf("auto" to "Auto-detect", "plain" to "Plain Text", "lrc" to "Synced LRC").forEach { (key, title) ->
                                    FilterChip(
                                        selected = formatOverride == key,
                                        onClick = { formatOverride = key },
                                        label = { Text(title) },
                                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = PurpleAccent, selectedLabelColor = TextPrimary)
                                    )
                                }
                            }

                            OutlinedTextField(
                                value = editorText,
                                onValueChange = { editorText = it },
                                label = { Text("Lyrics content (${validation.detectedFormat.uppercase()})") },
                                placeholder = { Text("Paste original plain text or [00:00.00] LRC lyrics...") },
                                minLines = 6,
                                maxLines = 14,
                                modifier = Modifier.fillMaxWidth().testTag("lyrics_editor_input")
                            )

                            Surface(
                                color = if (validation.isValid) MintAccent.copy(alpha = 0.12f) else ErrorAccent.copy(alpha = 0.12f),
                                border = BorderStroke(1.dp, if (validation.isValid) MintAccent.copy(alpha = 0.45f) else ErrorAccent.copy(alpha = 0.45f)),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = validation.message ?: "Valid ${validation.detectedFormat.uppercase()} lyrics • Ready to save as Draft or Publish.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (validation.isValid) MintAccent else ErrorAccent,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }

                            OutlinedTextField(
                                value = editReason,
                                onValueChange = { editReason = it },
                                label = { Text("Change note (saved in version history)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )

                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = {
                                        if (existingRecord != null && existingRecord.content != editorText) {
                                            pendingPublishFlag = false
                                            showOverwriteDialog = true
                                        } else {
                                            onSaveLyrics(track, editorText, formatOverride.takeIf { it != "auto" }, false, editReason, existingRecord) {}
                                        }
                                    },
                                    enabled = canWrite && editorText.isNotBlank(),
                                    modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("btn_save_lyrics_draft")
                                ) {
                                    Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Save Draft")
                                }
                                Button(
                                    onClick = {
                                        if (existingRecord != null && existingRecord.content != editorText) {
                                            pendingPublishFlag = true
                                            showOverwriteDialog = true
                                        } else {
                                            onSaveLyrics(track, editorText, formatOverride.takeIf { it != "auto" }, true, editReason, existingRecord) {}
                                        }
                                    },
                                    enabled = canWrite && validation.isValid,
                                    colors = ButtonDefaults.buttonColors(containerColor = MintAccent, contentColor = OnMint),
                                    modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("btn_publish_lyrics")
                                ) {
                                    Icon(Icons.Rounded.Publish, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Publish", fontWeight = FontWeight.Bold)
                                }
                            }

                            if (existingRecord != null) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(
                                        onClick = { onSetLyricsPublished(existingRecord, !existingRecord.published) },
                                        enabled = canWrite,
                                        modifier = Modifier.weight(1f).minimumInteractiveComponentSize()
                                    ) {
                                        Icon(
                                            if (existingRecord.published) Icons.Rounded.Unpublished else Icons.Rounded.CheckCircle,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text(if (existingRecord.published) "Unpublish" else "Approve & Publish")
                                    }
                                    OutlinedButton(
                                        onClick = { onLoadVersions(existingRecord.id) { versionDialogEntries = it } },
                                        modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("btn_lyrics_versions")
                                    ) {
                                        Icon(Icons.Rounded.History, contentDescription = null, tint = PurpleAccent, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("History (v${existingRecord.version})")
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                // Separate Batch Lyrics Importer (CSV, XLSX, ZIP)
                GlassCard(cornerRadius = 16.dp, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Batch Lyrics Import (CSV, XLSX, or ZIP)", style = MaterialTheme.typography.titleMedium, color = TextPrimary, fontWeight = FontWeight.Bold)
                        Text("Primary match: Song ID (SNGxxx). Fallback: unique exact Title + Artist only. Title-only matching is disabled.", style = MaterialTheme.typography.bodySmall, color = TextSecondary)

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            LyricsApprovalMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = approvalMode == mode,
                                    onClick = { approvalMode = mode },
                                    label = { Text(mode.label) },
                                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = MintAccent, selectedLabelColor = OnMint),
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                )
                            }
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("Confirm overwrite of existing lyrics", style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                                Text("Off by default — existing records are protected", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                            }
                            Switch(checked = allowBatchOverwrite, onCheckedChange = { allowBatchOverwrite = it })
                        }

                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { templateSaver.launch("vishify_lyrics_template.csv") },
                                modifier = Modifier.weight(1f).minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("CSV Template")
                            }
                            Button(
                                onClick = {
                                    batchPicker.launch(
                                        arrayOf(
                                            "text/csv",
                                            "text/comma-separated-values",
                                            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                                            "application/zip",
                                            "application/octet-stream",
                                            "*/*"
                                        )
                                    )
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = PurpleAccent, contentColor = TextPrimary),
                                modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("btn_pick_lyrics_batch")
                            ) {
                                Icon(Icons.Rounded.CloudUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Select File")
                            }
                        }
                        templateMsg?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = MintAccent) }
                        batchParseError?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = ErrorAccent) }

                        if (batchCandidates.isNotEmpty()) {
                            val validCount = batchCandidates.count { it.isValidAndMatched && (!it.hasExistingLyrics || allowBatchOverwrite) }
                            val ambiguousCount = batchCandidates.count { it.isAmbiguous }
                            val unmatchedCount = batchCandidates.count { it.matchedTrack == null && !it.isAmbiguous }
                            val existingCount = batchCandidates.count { it.hasExistingLyrics }

                            Text("Loaded: ${batchSourceName.orEmpty()} (${batchCandidates.size} record(s))", style = MaterialTheme.typography.labelLarge, color = MintAccent, fontWeight = FontWeight.Bold)
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                AdminSummaryStatTile("Ready", "$validCount", MintAccent)
                                AdminSummaryStatTile("Existing", "$existingCount", WarningAccent)
                                AdminSummaryStatTile("Miss/Amb", "${unmatchedCount + ambiguousCount}", ErrorAccent)
                            }

                            Column(Modifier.fillMaxWidth().heightIn(max = 220.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                batchCandidates.take(25).forEach { cand ->
                                    val color = when {
                                        cand.isAmbiguous || cand.matchedTrack == null || cand.validationError != null -> ErrorAccent
                                        cand.hasExistingLyrics && !allowBatchOverwrite -> WarningAccent
                                        else -> MintAccent
                                    }
                                    Text(
                                        text = "${cand.sourceLabel} → ${cand.matchedTrack?.songCode ?: cand.matchedTrack?.title ?: "UNMATCHED"} (${cand.detectedFormat.uppercase()}) ${cand.validationError ?: if (cand.hasExistingLyrics) "[Existing]" else "[Ready]"}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = color,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            Button(
                                onClick = {
                                    onRunBatchImport(
                                        batchCandidates,
                                        batchSourceName ?: "lyrics_import",
                                        batchSourceType,
                                        approvalMode,
                                        allowBatchOverwrite
                                    ) {}
                                },
                                enabled = canWrite && !isBatchRunning,
                                colors = ButtonDefaults.buttonColors(containerColor = MintAccent, contentColor = OnMint),
                                modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("btn_start_lyrics_batch")
                            ) {
                                if (isBatchRunning) {
                                    CircularProgressIndicator(color = OnMint, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(8.dp))
                                }
                                Text(
                                    if (isBatchRunning) "Importing Lyrics..." else "Start Lyrics Import (${approvalMode.label})",
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        if (batchProgressText.isNotBlank()) {
                            Text(batchProgressText, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        }
                    }
                }
            }
        }

        if (showOverwriteDialog && selectedTrack != null) {
            AlertDialog(
                onDismissRequest = { showOverwriteDialog = false },
                containerColor = BgSecondary,
                titleContentColor = TextPrimary,
                textContentColor = TextSecondary,
                icon = { Icon(Icons.Rounded.Warning, contentDescription = null, tint = WarningAccent) },
                title = { Text("Overwrite Existing Lyrics?", fontWeight = FontWeight.Bold) },
                text = {
                    Text(
                        "Song ${selectedTrack.songCode ?: selectedTrack.id} \"${selectedTrack.title}\" already has lyrics ${existingRecord?.lyricsCode.orEmpty()} (v${existingRecord?.version ?: 1}). Saving creates a new immutable version while keeping previous versions recoverable."
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            showOverwriteDialog = false
                            onSaveLyrics(
                                selectedTrack,
                                editorText,
                                formatOverride.takeIf { it != "auto" },
                                pendingPublishFlag,
                                editReason,
                                existingRecord
                            ) {}
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MintAccent, contentColor = OnMint)
                    ) { Text("Confirm & Save", fontWeight = FontWeight.Bold) }
                },
                dismissButton = {
                    TextButton(onClick = { showOverwriteDialog = false }) { Text("Cancel", color = TextSecondary) }
                }
            )
        }

        versionDialogEntries?.let { versions ->
            val rec = existingRecord
            val trk = selectedTrack
            AlertDialog(
                onDismissRequest = { versionDialogEntries = null },
                containerColor = BgSecondary,
                titleContentColor = TextPrimary,
                textContentColor = TextSecondary,
                title = { Text("Version History (${rec?.lyricsCode.orEmpty()})", fontWeight = FontWeight.Bold) },
                text = {
                    if (versions.isEmpty()) {
                        Text("No historical versions recorded yet.")
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            versions.take(15).forEach { v ->
                                Surface(
                                    color = BgSecondary,
                                    border = BorderStroke(1.dp, PurpleAccent.copy(alpha = 0.4f)),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Column(Modifier.weight(1f)) {
                                            Text("v${v.versionNumber} • ${v.format.uppercase()} • ${v.status}", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                                            Text("${v.reason} • ${formatTimestampLabel(v.createdAt)}", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                                        }
                                        if (rec != null && trk != null && canWrite) {
                                            TextButton(
                                                onClick = {
                                                    onRestoreVersion(rec, v, trk) { versionDialogEntries = null }
                                                }
                                            ) {
                                                Icon(Icons.Rounded.Restore, contentDescription = "Restore version", tint = MintAccent, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("Restore", color = MintAccent)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { versionDialogEntries = null }) { Text("Close", color = MintAccent) }
                }
            )
        }
    }
}

@Composable
private fun IconButtonCompatHistory(onClick: () -> Unit) {
    TextButton(onClick = onClick, modifier = Modifier.minimumInteractiveComponentSize().testTag("btn_open_lyrics_history")) {
        Icon(Icons.Rounded.History, contentDescription = "Open Lyrics Import History", tint = PurpleAccent, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(4.dp))
        Text("History", color = PurpleAccent)
    }
}

private fun resolveLyricsFileName(context: Context, uri: Uri): String {
    return runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull() ?: uri.lastPathSegment?.substringAfterLast('/') ?: "lyrics_file.csv"
}
