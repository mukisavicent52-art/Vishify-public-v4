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
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import com.example.data.export.AiImportApplyResult
import com.example.data.export.AiImportRowPreview
import com.example.data.export.AiImportValidationSummary
import com.example.data.export.AiResultImportParser
import com.example.data.export.CatalogueExportEngine
import com.example.data.export.ExportCategory
import com.example.data.export.ExportCoverStatus
import com.example.data.export.ExportFilter
import com.example.data.export.ExportFormat
import com.example.data.export.ExportHistoryEntry
import com.example.data.export.ExportLyricsStatus
import com.example.data.export.ExportPackageResult
import com.example.data.export.ExportScope
import com.example.data.export.MetadataConfidence
import com.example.data.idmanagement.LyricsApprovalMode
import com.example.ui.components.GlassCard
import com.example.ui.theme.BgSecondary
import com.example.ui.theme.ErrorAccent
import com.example.ui.theme.GlassStroke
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

enum class ExportPaneTab(val label: String) {
    MISSING_LYRICS("Missing Lyrics"),
    MISSING_COVERS("Missing Covers"),
    CATALOGUE_AUDIT("Catalogue Audit"),
    CHATGPT_PREP("Prepare for ChatGPT"),
    IMPORT_AI("Import AI Results"),
    HISTORY("Export History")
}

fun LazyListScope.renderExportAiPane(
    data: AdminDashboardData,
    canWrite: Boolean,
    initialCategory: ExportCategory = ExportCategory.MISSING_LYRICS,
    onRecordExportHistory: (ExportHistoryEntry) -> Unit,
    onApplyAiImportBatch: (
        List<AiImportRowPreview>,
        LyricsApprovalMode,
        String,
        (String) -> Unit,
        (AiImportApplyResult) -> Unit
    ) -> Unit
) {
    item(key = "export_ai_prep_pane") {
        val context = LocalContext.current
        val scope = rememberCoroutineScope()

        var activeTab by remember(initialCategory) {
            mutableStateOf(
                when (initialCategory) {
                    ExportCategory.MISSING_LYRICS -> ExportPaneTab.MISSING_LYRICS
                    ExportCategory.MISSING_COVERS -> ExportPaneTab.MISSING_COVERS
                    ExportCategory.CATALOGUE_AUDIT -> ExportPaneTab.CATALOGUE_AUDIT
                    ExportCategory.CHATGPT_READY -> ExportPaneTab.CHATGPT_PREP
                }
            )
        }

        // Export controls state
        var selectedFormat by remember { mutableStateOf(ExportFormat.XLSX) }
        var selectedScope by remember { mutableStateOf(ExportScope.FILTERED) }
        var selectedTrackIds by remember { mutableStateOf(setOf<String>()) }
        var artistQuery by remember { mutableStateOf("") }
        var genreFilter by remember { mutableStateOf("") }
        var languageFilter by remember { mutableStateOf("") }
        var yearFilter by remember { mutableStateOf("") }
        var searchQuery by remember { mutableStateOf("") }
        var includeIncompleteLyrics by remember { mutableStateOf(true) }
        var includeMissingCovers by remember { mutableStateOf(true) }
        var includeBrokenCovers by remember { mutableStateOf(true) }
        var includeInvalidCovers by remember { mutableStateOf(true) }
        var isExporting by remember { mutableStateOf(false) }
        var exportStatusMessage by remember { mutableStateOf<String?>(null) }
        var exportStatusIsError by remember { mutableStateOf(false) }
        var pendingExportPackage by remember { mutableStateOf<ExportPackageResult?>(null) }

        // Import AI results state
        var isParsingImport by remember { mutableStateOf(false) }
        var isApplyingImport by remember { mutableStateOf(false) }
        var importProgressText by remember { mutableStateOf("") }
        var importError by remember { mutableStateOf<String?>(null) }
        var importSummary by remember { mutableStateOf<AiImportValidationSummary?>(null) }
        var lyricsApprovalMode by remember { mutableStateOf(LyricsApprovalMode.MANUAL) }
        var applyResult by remember { mutableStateOf<AiImportApplyResult?>(null) }

        val artistsById = remember(data.artists) { data.artists.associateBy { it.id } }
        val lyricsBySongId = remember(data.lyricsRecords) { data.lyricsRecords.associateBy { it.songDocId } }
        val activeGenreNames = remember(data.genres) {
            data.genres.mapNotNull { it.name.trim().takeIf { name -> name.isNotBlank() } }.toSet()
        }
        val availableGenres = remember(data.tracks, data.genres) {
            (data.tracks.mapNotNull { it.genre.trim().takeIf { g -> g.isNotBlank() } } + activeGenreNames)
                .distinct()
                .sorted()
        }

        val currentFilter = remember(
            artistQuery, genreFilter, languageFilter, yearFilter, searchQuery,
            includeIncompleteLyrics, includeMissingCovers, includeBrokenCovers, includeInvalidCovers
        ) {
            ExportFilter(
                artistQuery = artistQuery,
                genre = genreFilter,
                language = languageFilter,
                releaseYear = yearFilter,
                includeIncompleteLyrics = includeIncompleteLyrics,
                includeMissingCovers = includeMissingCovers,
                includeBrokenCovers = includeBrokenCovers,
                includeInvalidCovers = includeInvalidCovers,
                searchQuery = searchQuery
            )
        }

        val activeExportCategory = when (activeTab) {
            ExportPaneTab.MISSING_LYRICS -> ExportCategory.MISSING_LYRICS
            ExportPaneTab.MISSING_COVERS -> ExportCategory.MISSING_COVERS
            ExportPaneTab.CATALOGUE_AUDIT -> ExportCategory.CATALOGUE_AUDIT
            ExportPaneTab.CHATGPT_PREP -> ExportCategory.CHATGPT_READY
            ExportPaneTab.IMPORT_AI, ExportPaneTab.HISTORY -> null
        }

        val lyricsRowsFiltered = remember(data.tracks, artistsById, lyricsBySongId, currentFilter, selectedScope, selectedTrackIds) {
            CatalogueExportEngine.buildMissingLyricsRows(
                tracks = data.tracks,
                artistsById = artistsById,
                lyricsBySongDocId = lyricsBySongId,
                filter = currentFilter,
                selectedTrackIds = selectedTrackIds,
                scope = if (selectedScope == ExportScope.ALL_IN_CATEGORY) ExportScope.ALL_IN_CATEGORY else ExportScope.FILTERED
            )
        }
        val coverRowsFiltered = remember(data.tracks, artistsById, data.mediaAuditResults, currentFilter, selectedScope) {
            CatalogueExportEngine.buildMissingCoverRows(
                tracks = data.tracks,
                artistsById = artistsById,
                mediaAuditResults = data.mediaAuditResults,
                filter = currentFilter,
                scope = if (selectedScope == ExportScope.ALL_IN_CATEGORY) ExportScope.ALL_IN_CATEGORY else ExportScope.FILTERED
            )
        }
        val auditRowsFiltered = remember(data.tracks, artistsById, lyricsBySongId, data.mediaAuditResults, activeGenreNames, currentFilter, selectedScope) {
            CatalogueExportEngine.buildCatalogueAuditRows(
                tracks = data.tracks,
                artistsById = artistsById,
                lyricsBySongDocId = lyricsBySongId,
                mediaAuditResults = data.mediaAuditResults,
                availableGenreNames = activeGenreNames,
                filter = currentFilter,
                scope = if (selectedScope == ExportScope.ALL_IN_CATEGORY) ExportScope.ALL_IN_CATEGORY else ExportScope.FILTERED
            )
        }
        val chatGptRowsFiltered = remember(data.tracks, artistsById, lyricsBySongId, data.mediaAuditResults, activeGenreNames, currentFilter, selectedScope) {
            CatalogueExportEngine.buildChatGptPrepRecords(
                tracks = data.tracks,
                artistsById = artistsById,
                lyricsBySongDocId = lyricsBySongId,
                mediaAuditResults = data.mediaAuditResults,
                availableGenreNames = activeGenreNames,
                filter = currentFilter,
                scope = if (selectedScope == ExportScope.ALL_IN_CATEGORY) ExportScope.ALL_IN_CATEGORY else ExportScope.FILTERED
            )
        }

        val matchingTrackIds = remember(activeTab, lyricsRowsFiltered, coverRowsFiltered, auditRowsFiltered, data.tracks, currentFilter) {
            when (activeTab) {
                ExportPaneTab.MISSING_LYRICS -> lyricsRowsFiltered.map { it.trackDocId }
                ExportPaneTab.MISSING_COVERS -> coverRowsFiltered.map { it.trackDocId }
                ExportPaneTab.CATALOGUE_AUDIT -> auditRowsFiltered.map { it.trackDocId }
                ExportPaneTab.CHATGPT_PREP -> data.tracks.filter {
                    val q = currentFilter.searchQuery.trim()
                    val artistOk = currentFilter.artistQuery.isBlank() || it.artistName.contains(currentFilter.artistQuery.trim(), true)
                    val genreOk = currentFilter.genre.isBlank() || it.genre.equals(currentFilter.genre.trim(), true)
                    val yearOk = currentFilter.releaseYear.isBlank() || CatalogueExportEngine.extractReleaseYear(it.releaseDate) == currentFilter.releaseYear.trim()
                    val qOk = q.isEmpty() || it.title.contains(q, true) || it.artistName.contains(q, true) || it.songCode.orEmpty().contains(q, true)
                    artistOk && genreOk && yearOk && qOk
                }.map { it.id }
                else -> emptyList()
            }
        }

        val effectiveExportCount = remember(activeTab, selectedScope, selectedTrackIds, matchingTrackIds, chatGptRowsFiltered) {
            when (selectedScope) {
                ExportScope.SELECTED -> matchingTrackIds.count { it in selectedTrackIds }
                ExportScope.FILTERED, ExportScope.ALL_IN_CATEGORY -> {
                    if (activeTab == ExportPaneTab.CHATGPT_PREP) chatGptRowsFiltered.size else matchingTrackIds.size
                }
            }
        }

        val saveDocumentLauncher = rememberLauncherForActivityResult(
            ActivityResultContracts.CreateDocument("*/*")
        ) { uri ->
            val pkg = pendingExportPackage
            pendingExportPackage = null
            if (uri == null || pkg == null) {
                isExporting = false
                return@rememberLauncherForActivityResult
            }
            scope.launch {
                val writeResult = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            out.write(pkg.bytes)
                            out.flush()
                        } ?: error("Could not open destination file for writing.")
                    }
                }
                isExporting = false
                writeResult.onSuccess {
                    exportStatusIsError = false
                    exportStatusMessage = "Exported ${pkg.fileName} (${pkg.recordCount} record(s)). Read-only — catalogue unchanged."
                    onRecordExportHistory(
                        ExportHistoryEntry(
                            exportCategory = pkg.category.code,
                            exportFormat = pkg.format.extension,
                            exportScope = pkg.scope.name.lowercase(),
                            recordCount = pkg.recordCount,
                            fileName = pkg.fileName,
                            exportDate = pkg.exportDate,
                            status = "success"
                        )
                    )
                }.onFailure { err ->
                    exportStatusIsError = true
                    exportStatusMessage = "Export failed: ${err.message}"
                    onRecordExportHistory(
                        ExportHistoryEntry(
                            exportCategory = pkg.category.code,
                            exportFormat = pkg.format.extension,
                            exportScope = pkg.scope.name.lowercase(),
                            recordCount = pkg.recordCount,
                            fileName = pkg.fileName,
                            exportDate = pkg.exportDate,
                            status = "failed",
                            errorMessage = err.message
                        )
                    )
                }
            }
        }

        val importPickerLauncher = rememberLauncherForActivityResult(
            ActivityResultContracts.OpenDocument()
        ) { uri ->
            if (uri != null) {
                isParsingImport = true
                importError = null
                applyResult = null
                scope.launch {
                    val fileName = withContext(Dispatchers.IO) { resolveExportFileName(context, uri) }
                    val parsed = withContext(Dispatchers.IO) {
                        runCatching {
                            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                                ?: error("Unable to open selected file.")
                            if (bytes.size > 20 * 1024 * 1024) {
                                error("Selected file exceeds the 20 MB import safety limit.")
                            }
                            AiResultImportParser.parseAndValidate(
                                bytes = bytes,
                                fileName = fileName,
                                tracks = data.tracks,
                                artistsById = artistsById,
                                lyricsBySongDocId = lyricsBySongId
                            ).getOrThrow()
                        }
                    }
                    isParsingImport = false
                    parsed.onSuccess { summary ->
                        importSummary = summary
                    }.onFailure { err ->
                        importSummary = null
                        importError = err.message ?: "Failed to parse selected file."
                    }
                }
            }
        }

        val lastExport = data.exportHistory.firstOrNull()

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("admin_export_ai_screen"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header Card
            GlassCard(cornerRadius = 18.dp, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = MintAccent, modifier = Modifier.size(24.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Export & AI Preparation", style = MaterialTheme.typography.titleLarge, color = TextPrimary, fontWeight = FontWeight.Bold)
                            Text("Read-only exports • Permanent SNG/ART IDs preserved • Reviewed AI reimport", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AdminSummaryStatTile("Total Matching", "${matchingTrackIds.size}", MintAccent)
                        AdminSummaryStatTile("Selected", "${selectedTrackIds.count { it in matchingTrackIds }}", PurpleAccent)
                        AdminSummaryStatTile("Format", selectedFormat.extension.uppercase(), WarningAccent)
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = lastExport?.let { "Last export: ${it.exportDate} • ${it.fileName} (${it.status})" }
                                ?: "No exports logged yet",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // Tab Bar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ExportPaneTab.entries.forEach { tab ->
                            FilterChip(
                                selected = activeTab == tab,
                                onClick = {
                                    activeTab = tab
                                    if (tab == ExportPaneTab.CHATGPT_PREP) selectedFormat = ExportFormat.JSON
                                },
                                label = { Text(tab.label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MintAccent,
                                    selectedLabelColor = OnMint
                                ),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("export_tab_${tab.name.lowercase()}")
                            )
                        }
                    }
                }
            }

            if (activeExportCategory != null) {
                // Export Configuration & Filter Card
                GlassCard(cornerRadius = 16.dp, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Export Configuration", style = MaterialTheme.typography.titleMedium, color = TextPrimary, fontWeight = FontWeight.Bold)

                        // Format Selector
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            ExportFormat.entries.forEach { fmt ->
                                FilterChip(
                                    selected = selectedFormat == fmt,
                                    onClick = { selectedFormat = fmt },
                                    label = { Text(fmt.label) },
                                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = PurpleAccent, selectedLabelColor = TextPrimary),
                                    modifier = Modifier.minimumInteractiveComponentSize().testTag("export_format_${fmt.extension}")
                                )
                            }
                        }

                        // Scope Selector
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            ExportScope.entries.forEach { sc ->
                                FilterChip(
                                    selected = selectedScope == sc,
                                    onClick = { selectedScope = sc },
                                    label = { Text(sc.label) },
                                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = MintAccent, selectedLabelColor = OnMint),
                                    modifier = Modifier.minimumInteractiveComponentSize().testTag("export_scope_${sc.name.lowercase()}")
                                )
                            }
                        }

                        // Common Filters
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            label = { Text("Search Song ID, Title, Artist") },
                            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = MintAccent) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("export_search_input")
                        )
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = artistQuery,
                                onValueChange = { artistQuery = it },
                                label = { Text("Artist filter") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = yearFilter,
                                onValueChange = { yearFilter = it.filter(Char::isDigit).take(4) },
                                label = { Text("Year") },
                                singleLine = true,
                                modifier = Modifier.width(96.dp)
                            )
                        }
                        if (activeTab == ExportPaneTab.MISSING_LYRICS) {
                            OutlinedTextField(
                                value = languageFilter,
                                onValueChange = { languageFilter = it },
                                label = { Text("Language filter (e.g. Luganda, English)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        if (availableGenres.isNotEmpty()) {
                            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                FilterChip(
                                    selected = genreFilter.isBlank(),
                                    onClick = { genreFilter = "" },
                                    label = { Text("All Genres") },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                )
                                availableGenres.take(16).forEach { g ->
                                    FilterChip(
                                        selected = genreFilter.equals(g, true),
                                        onClick = { genreFilter = if (genreFilter.equals(g, true)) "" else g },
                                        label = { Text(g) },
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    )
                                }
                            }
                        }

                        // Category-specific toggles
                        if (activeTab == ExportPaneTab.MISSING_LYRICS) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(
                                    checked = includeIncompleteLyrics,
                                    onCheckedChange = { includeIncompleteLyrics = it },
                                    colors = CheckboxDefaults.colors(checkedColor = MintAccent),
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                )
                                Text("Include incomplete / needs-review lyrics", style = MaterialTheme.typography.bodySmall, color = TextPrimary)
                            }
                        }
                        if (activeTab == ExportPaneTab.MISSING_COVERS) {
                            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                FilterChip(
                                    selected = includeMissingCovers,
                                    onClick = { includeMissingCovers = !includeMissingCovers },
                                    label = { Text("No Cover") },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                )
                                FilterChip(
                                    selected = includeBrokenCovers,
                                    onClick = { includeBrokenCovers = !includeBrokenCovers },
                                    label = { Text("Broken URL") },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                )
                                FilterChip(
                                    selected = includeInvalidCovers,
                                    onClick = { includeInvalidCovers = !includeInvalidCovers },
                                    label = { Text("Invalid URL") },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                )
                            }
                        }

                        // Embedded AI rules preview for ChatGPT tab
                        if (activeTab == ExportPaneTab.CHATGPT_PREP) {
                            Surface(
                                color = PurpleAccent.copy(alpha = 0.12f),
                                border = BorderStroke(1.dp, PurpleAccent.copy(alpha = 0.45f)),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text("Included AI Instructions (A–G)", style = MaterialTheme.typography.labelLarge, color = PurpleAccent, fontWeight = FontWeight.Bold)
                                    Text(
                                        "Original-language lyrics only • Preserve song_id & artist_id • Use NEEDS_MANUAL_VERIFICATION when uncertain • No artist portraits assumed.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextSecondary
                                    )
                                }
                            }
                        }

                        // Selection toolbar + EXPORT button
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            TextButton(
                                onClick = { selectedTrackIds = selectedTrackIds + matchingTrackIds },
                                modifier = Modifier.minimumInteractiveComponentSize().testTag("btn_export_select_all")
                            ) { Text("Select All (${matchingTrackIds.size})", color = MintAccent) }
                            TextButton(
                                onClick = { selectedTrackIds = emptySet() },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) { Text("Clear", color = TextSecondary) }
                        }

                        Button(
                            onClick = {
                                if (isExporting) return@Button
                                isExporting = true
                                exportStatusMessage = null
                                scope.launch {
                                    val built = withContext(Dispatchers.Default) {
                                        runCatching {
                                            when (activeExportCategory) {
                                                ExportCategory.MISSING_LYRICS -> CatalogueExportEngine.exportMissingLyrics(
                                                    rows = CatalogueExportEngine.buildMissingLyricsRows(
                                                        data.tracks, artistsById, lyricsBySongId, currentFilter, selectedTrackIds, selectedScope
                                                    ),
                                                    format = selectedFormat,
                                                    scope = selectedScope
                                                )
                                                ExportCategory.MISSING_COVERS -> CatalogueExportEngine.exportMissingCovers(
                                                    rows = CatalogueExportEngine.buildMissingCoverRows(
                                                        data.tracks, artistsById, data.mediaAuditResults, currentFilter, selectedTrackIds, selectedScope
                                                    ),
                                                    format = selectedFormat,
                                                    scope = selectedScope
                                                )
                                                ExportCategory.CATALOGUE_AUDIT -> CatalogueExportEngine.exportCatalogueAudit(
                                                    rows = CatalogueExportEngine.buildCatalogueAuditRows(
                                                        tracks = data.tracks, artistsById = artistsById, lyricsBySongDocId = lyricsBySongId,
                                                        mediaAuditResults = data.mediaAuditResults, availableGenreNames = activeGenreNames,
                                                        filter = currentFilter, selectedTrackIds = selectedTrackIds, scope = selectedScope
                                                    ),
                                                    format = selectedFormat,
                                                    scope = selectedScope
                                                )
                                                ExportCategory.CHATGPT_READY -> CatalogueExportEngine.exportChatGptPrep(
                                                    records = CatalogueExportEngine.buildChatGptPrepRecords(
                                                        tracks = data.tracks, artistsById = artistsById, lyricsBySongDocId = lyricsBySongId,
                                                        mediaAuditResults = data.mediaAuditResults, availableGenreNames = activeGenreNames,
                                                        filter = currentFilter, selectedTrackIds = selectedTrackIds, scope = selectedScope
                                                    ),
                                                    format = selectedFormat,
                                                    scope = selectedScope
                                                )
                                            }
                                        }
                                    }
                                    built.onSuccess { pkg ->
                                        pendingExportPackage = pkg
                                        saveDocumentLauncher.launch(pkg.fileName)
                                    }.onFailure { err ->
                                        isExporting = false
                                        exportStatusIsError = true
                                        exportStatusMessage = "Failed preparing export: ${err.message}"
                                    }
                                }
                            },
                            enabled = !isExporting && effectiveExportCount > 0,
                            colors = ButtonDefaults.buttonColors(containerColor = MintAccent, contentColor = OnMint),
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("btn_export_generate_file")
                        ) {
                            if (isExporting) {
                                CircularProgressIndicator(color = OnMint, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(8.dp))
                            } else {
                                Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                            }
                            Text(
                                text = "EXPORT $effectiveExportCount Record(s) as ${selectedFormat.extension.uppercase()}",
                                fontWeight = FontWeight.Bold
                            )
                        }

                        exportStatusMessage?.let { msg ->
                            Text(
                                text = msg,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (exportStatusIsError) ErrorAccent else MintAccent
                            )
                        }
                    }
                }

                // Preview Rows with Checkboxes (capped cleanly for scrolling smoothness)
                val previewLimit = 80
                when (activeTab) {
                    ExportPaneTab.MISSING_LYRICS -> {
                        if (lyricsRowsFiltered.isEmpty()) {
                            EmptyExportNotice("No tracks match your Missing Lyrics filter.")
                        } else {
                            Text(
                                text = "Showing ${minOf(lyricsRowsFiltered.size, previewLimit)} of ${lyricsRowsFiltered.size} record(s)",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextMuted
                            )
                            lyricsRowsFiltered.take(previewLimit).forEach { row ->
                                ExportTrackSelectionRow(
                                    songId = row.songId,
                                    artistId = row.artistId,
                                    title = row.songTitle,
                                    subtitle = "${row.artistName} • ${row.currentGenre.ifBlank { "No genre" }} • Missing: ${row.missingFields.joinToString(", ")}",
                                    badge = row.lyricsStatus.value,
                                    badgeColor = when (row.lyricsStatus) {
                                        ExportLyricsStatus.MISSING -> ErrorAccent
                                        ExportLyricsStatus.INCOMPLETE -> WarningAccent
                                        ExportLyricsStatus.NEEDS_REVIEW -> PurpleAccent
                                        ExportLyricsStatus.AVAILABLE -> MintAccent
                                    },
                                    checked = row.trackDocId in selectedTrackIds,
                                    onCheckedChange = { checked ->
                                        selectedTrackIds = if (checked) selectedTrackIds + row.trackDocId else selectedTrackIds - row.trackDocId
                                    }
                                )
                            }
                        }
                    }

                    ExportPaneTab.MISSING_COVERS -> {
                        if (coverRowsFiltered.isEmpty()) {
                            EmptyExportNotice("No tracks match your Missing Covers filter.")
                        } else {
                            Text(
                                text = "Showing ${minOf(coverRowsFiltered.size, previewLimit)} of ${coverRowsFiltered.size} record(s)",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextMuted
                            )
                            coverRowsFiltered.take(previewLimit).forEach { row ->
                                ExportTrackSelectionRow(
                                    songId = row.songId,
                                    artistId = row.artistId,
                                    title = row.songTitle,
                                    subtitle = "${row.artistName} • ${row.genre.ifBlank { "No genre" }} • Prompt ready",
                                    badge = row.coverStatus.value,
                                    badgeColor = when (row.coverStatus) {
                                        ExportCoverStatus.MISSING -> ErrorAccent
                                        ExportCoverStatus.BROKEN_URL -> WarningAccent
                                        ExportCoverStatus.INVALID_URL -> PurpleAccent
                                        ExportCoverStatus.AVAILABLE -> MintAccent
                                    },
                                    checked = row.trackDocId in selectedTrackIds,
                                    onCheckedChange = { checked ->
                                        selectedTrackIds = if (checked) selectedTrackIds + row.trackDocId else selectedTrackIds - row.trackDocId
                                    }
                                )
                            }
                        }
                    }

                    ExportPaneTab.CATALOGUE_AUDIT -> {
                        if (auditRowsFiltered.isEmpty()) {
                            EmptyExportNotice("All tracks passed metadata audit checks.")
                        } else {
                            Text(
                                text = "Showing ${minOf(auditRowsFiltered.size, previewLimit)} of ${auditRowsFiltered.size} record(s)",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextMuted
                            )
                            auditRowsFiltered.take(previewLimit).forEach { row ->
                                ExportTrackSelectionRow(
                                    songId = row.songId,
                                    artistId = row.artistId,
                                    title = row.songTitle,
                                    subtitle = "${row.artistName} • Missing: ${row.missingFields.joinToString(", ")}",
                                    badge = row.metadataConfidence.value,
                                    badgeColor = when (row.metadataConfidence) {
                                        MetadataConfidence.NEEDS_MANUAL_VERIFICATION -> ErrorAccent
                                        MetadataConfidence.LOW -> WarningAccent
                                        MetadataConfidence.MEDIUM -> PurpleAccent
                                        MetadataConfidence.HIGH -> MintAccent
                                    },
                                    checked = row.trackDocId in selectedTrackIds,
                                    onCheckedChange = { checked ->
                                        selectedTrackIds = if (checked) selectedTrackIds + row.trackDocId else selectedTrackIds - row.trackDocId
                                    }
                                )
                            }
                        }
                    }

                    ExportPaneTab.CHATGPT_PREP -> {
                        val listTracks = data.tracks.filter { it.id in matchingTrackIds }.take(previewLimit)
                        if (listTracks.isEmpty()) {
                            EmptyExportNotice("No tracks match your filter.")
                        } else {
                            Text(
                                text = "ChatGPT JSON package will include ${chatGptRowsFiltered.size} track(s) needing enrichment (or all Selected).",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextMuted
                            )
                            listTracks.forEach { tr ->
                                val artCode = CatalogueExportEngine.resolveArtistCode(tr, artistsById)
                                ExportTrackSelectionRow(
                                    songId = tr.songCode.orEmpty(),
                                    artistId = artCode,
                                    title = tr.title,
                                    subtitle = "${tr.artistName} • ${tr.genre.ifBlank { "No genre" }}",
                                    badge = tr.parsedStatus.value.uppercase(),
                                    badgeColor = MintAccent,
                                    checked = tr.id in selectedTrackIds,
                                    onCheckedChange = { checked ->
                                        selectedTrackIds = if (checked) selectedTrackIds + tr.id else selectedTrackIds - tr.id
                                    }
                                )
                            }
                        }
                    }

                    else -> Unit
                }
            }

            // IMPORT AI RESULTS TAB
            if (activeTab == ExportPaneTab.IMPORT_AI) {
                GlassCard(cornerRadius = 16.dp, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Import AI Results", style = MaterialTheme.typography.titleMedium, color = TextPrimary, fontWeight = FontWeight.Bold)
                        Text(
                            "Upload corrected XLSX, CSV, or JSON files. Records match strictly by permanent song_id and artist_id — never title alone. Approved fields stay protected unless you explicitly check them.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )

                        Button(
                            onClick = {
                                importPickerLauncher.launch(
                                    arrayOf(
                                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                                        "text/csv",
                                        "text/comma-separated-values",
                                        "application/json",
                                        "text/plain",
                                        "*/*"
                                    )
                                )
                            },
                            enabled = canWrite && !isParsingImport && !isApplyingImport,
                            colors = ButtonDefaults.buttonColors(containerColor = PurpleAccent, contentColor = TextPrimary),
                            modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("btn_import_ai_pick_file")
                        ) {
                            if (isParsingImport) {
                                CircularProgressIndicator(color = TextPrimary, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(8.dp))
                            } else {
                                Icon(Icons.Rounded.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                            }
                            Text("IMPORT AI RESULTS (.xlsx / .csv / .json)", fontWeight = FontWeight.Bold)
                        }

                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Lyrics workflow:", style = MaterialTheme.typography.labelMedium, color = TextSecondary, modifier = Modifier.align(Alignment.CenterVertically))
                            LyricsApprovalMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = lyricsApprovalMode == mode,
                                    onClick = { lyricsApprovalMode = mode },
                                    label = { Text(mode.label) },
                                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = MintAccent, selectedLabelColor = OnMint),
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                )
                            }
                        }

                        importError?.let { err ->
                            Surface(
                                color = ErrorAccent.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, ErrorAccent.copy(alpha = 0.5f)),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(err, style = MaterialTheme.typography.bodySmall, color = ErrorAccent, modifier = Modifier.padding(10.dp))
                            }
                        }

                        applyResult?.let { res ->
                            Surface(
                                color = if (res.failedTracks == 0) MintAccent.copy(alpha = 0.14f) else WarningAccent.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, (if (res.failedTracks == 0) MintAccent else WarningAccent).copy(alpha = 0.5f)),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        "Applied ${res.appliedTracks} track(s): ${res.metadataUpdated} metadata, ${res.coversUpdated} cover(s), ${res.lyricsUpdated} lyrics, ${res.failedTracks} failed",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = TextPrimary
                                    )
                                    res.errors.take(8).forEach { e ->
                                        Text("• $e", style = MaterialTheme.typography.labelSmall, color = ErrorAccent)
                                    }
                                }
                            }
                        }
                    }
                }

                importSummary?.let { summary ->
                    GlassCard(cornerRadius = 16.dp, modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Validation Summary • ${summary.sourceFileName}", style = MaterialTheme.typography.titleMedium, color = TextPrimary, fontWeight = FontWeight.Bold)
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                AdminSummaryStatTile("Matched", "${summary.matchedRows}", MintAccent)
                                AdminSummaryStatTile("Rejected", "${summary.rejectedRows}", ErrorAccent)
                                AdminSummaryStatTile("Duplicates", "${summary.duplicateRows}", WarningAccent)
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                AdminSummaryStatTile("Manual Check", "${summary.manualVerificationRows}", PurpleAccent)
                                AdminSummaryStatTile("Protected", "${summary.protectedApprovedFields}", MintAccent)
                            }
                            val readyCount = summary.previews.count { it.hasAnyAcceptedChange }
                            Button(
                                onClick = {
                                    if (isApplyingImport) return@Button
                                    isApplyingImport = true
                                    importProgressText = "Starting apply..."
                                    onApplyAiImportBatch(
                                        summary.previews,
                                        lyricsApprovalMode,
                                        summary.sourceFileName,
                                        { msg -> importProgressText = msg },
                                        { res ->
                                            isApplyingImport = false
                                            importProgressText = ""
                                            applyResult = res
                                        }
                                    )
                                },
                                enabled = canWrite && !isApplyingImport && readyCount > 0,
                                colors = ButtonDefaults.buttonColors(containerColor = MintAccent, contentColor = OnMint),
                                modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("btn_apply_ai_import")
                            ) {
                                if (isApplyingImport) {
                                    CircularProgressIndicator(color = OnMint, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(importProgressText.ifBlank { "Applying..." })
                                } else {
                                    Text("Apply Approved Changes ($readyCount track(s))", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    summary.previews.forEachIndexed { rowIdx, preview ->
                        AiImportPreviewCard(
                            preview = preview,
                            onToggleChange = { changeIdx, accepted ->
                                val current = importSummary ?: return@AiImportPreviewCard
                                val updatedPreviews = current.previews.toMutableList()
                                val target = updatedPreviews[rowIdx]
                                val updatedChanges = target.fieldChanges.toMutableList()
                                updatedChanges[changeIdx] = updatedChanges[changeIdx].copy(isAccepted = accepted)
                                updatedPreviews[rowIdx] = target.copy(fieldChanges = updatedChanges)
                                importSummary = current.copy(previews = updatedPreviews)
                            }
                        )
                    }
                }
            }

            // EXPORT HISTORY TAB
            if (activeTab == ExportPaneTab.HISTORY) {
                GlassCard(cornerRadius = 16.dp, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.History, contentDescription = null, tint = PurpleAccent)
                            Text("Export History (${data.exportHistory.size})", style = MaterialTheme.typography.titleMedium, color = TextPrimary, fontWeight = FontWeight.Bold)
                        }
                        if (data.exportHistory.isEmpty()) {
                            Text("No catalogue exports recorded yet.", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        } else {
                            data.exportHistory.forEach { entry ->
                                Surface(
                                    color = BgSecondary,
                                    border = BorderStroke(1.dp, GlassStroke),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                            Text(entry.fileName, style = MaterialTheme.typography.labelLarge, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                            AdminStatusBadge(
                                                entry.status.uppercase(),
                                                if (entry.status.equals("success", true)) MintAccent else ErrorAccent
                                            )
                                        }
                                        Text(
                                            "${entry.exportCategory} • ${entry.exportFormat.uppercase()} • ${entry.recordCount} record(s) • ${entry.exportDate}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = TextSecondary
                                        )
                                        entry.errorMessage?.takeIf { it.isNotBlank() }?.let { err ->
                                            Text(err, style = MaterialTheme.typography.labelSmall, color = ErrorAccent)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ExportTrackSelectionRow(
    songId: String,
    artistId: String,
    title: String,
    subtitle: String,
    badge: String,
    badgeColor: androidx.compose.ui.graphics.Color,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    GlassCard(cornerRadius = 12.dp, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(
                checked = checked,
                onCheckedChange = onCheckedChange,
                colors = CheckboxDefaults.colors(checkedColor = MintAccent),
                modifier = Modifier.minimumInteractiveComponentSize()
            )
            Column(Modifier.weight(1f).padding(end = 6.dp)) {
                Text(
                    text = title.ifBlank { "Untitled" },
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${songId.ifBlank { "NO_SNG_ID" }} • ${artistId.ifBlank { "NO_ART_ID" }}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MintAccent
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            AdminStatusBadge(badge, badgeColor)
        }
    }
}

@Composable
private fun AiImportPreviewCard(
    preview: AiImportRowPreview,
    onToggleChange: (Int, Boolean) -> Unit
) {
    val borderColor = when {
        preview.error != null || preview.isDuplicate -> ErrorAccent.copy(alpha = 0.6f)
        preview.needsManualVerification -> WarningAccent.copy(alpha = 0.6f)
        else -> GlassStroke
    }
    Surface(
        color = BgSecondary,
        border = BorderStroke(1.dp, borderColor),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(
                    imageVector = when {
                        preview.error != null -> Icons.Rounded.ErrorOutline
                        preview.needsManualVerification -> Icons.Rounded.Warning
                        else -> Icons.Rounded.CheckCircle
                    },
                    contentDescription = null,
                    tint = when {
                        preview.error != null -> ErrorAccent
                        preview.needsManualVerification -> WarningAccent
                        else -> MintAccent
                    },
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = preview.sourceLabel + (preview.matchedTrack?.let { " • ${it.title}" }.orEmpty()),
                    style = MaterialTheme.typography.labelLarge,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                AdminStatusBadge(
                    preview.verificationStatus,
                    when {
                        preview.error != null -> ErrorAccent
                        preview.needsManualVerification -> WarningAccent
                        else -> MintAccent
                    }
                )
            }

            preview.error?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = ErrorAccent)
            }

            if (preview.error == null && preview.fieldChanges.isEmpty()) {
                Text("No field changes detected.", style = MaterialTheme.typography.labelSmall, color = TextMuted)
            }

            preview.fieldChanges.forEachIndexed { idx, change ->
                HorizontalDivider(color = GlassStroke)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top
                ) {
                    Checkbox(
                        checked = change.isAccepted,
                        onCheckedChange = { onToggleChange(idx, it) },
                        enabled = change.validationWarning == null,
                        colors = CheckboxDefaults.colors(checkedColor = MintAccent),
                        modifier = Modifier.minimumInteractiveComponentSize()
                    )
                    Column(Modifier.weight(1f).padding(vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(change.label, style = MaterialTheme.typography.labelMedium, color = TextPrimary, fontWeight = FontWeight.Bold)
                            if (change.isApprovedField) {
                                Icon(Icons.Rounded.Shield, contentDescription = "Protected approved field", tint = WarningAccent, modifier = Modifier.size(14.dp))
                                Text("Approved (opt-in)", style = MaterialTheme.typography.labelSmall, color = WarningAccent)
                            }
                        }
                        Text(
                            text = "Current: ${change.originalValue.ifBlank { "(empty)" }.take(120)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted
                        )
                        Text(
                            text = "Proposed: ${change.proposedValue.take(200)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MintAccent
                        )
                        change.validationWarning?.let { w ->
                            Text(w, style = MaterialTheme.typography.labelSmall, color = ErrorAccent)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyExportNotice(message: String) {
    GlassCard(cornerRadius = 14.dp, modifier = Modifier.fillMaxWidth()) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary,
            modifier = Modifier.padding(14.dp)
        )
    }
}

private fun resolveExportFileName(context: Context, uri: Uri): String {
    return runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull() ?: uri.lastPathSegment?.substringAfterLast('/') ?: "ai_results.json"
}
