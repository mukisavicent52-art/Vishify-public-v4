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
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.LaunchedEffect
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
import com.example.data.bulkimport.ArtistMatchConfidence
import com.example.data.bulkimport.ArtistMatchSource
import com.example.data.bulkimport.BulkCsvParser
import com.example.data.bulkimport.BulkFilenameParser
import com.example.data.bulkimport.BulkImportState
import com.example.data.bulkimport.BulkRowStatus
import com.example.data.bulkimport.BulkSongRow
import com.example.data.bulkimport.StagedAudioFile
import com.example.data.model.Artist
import com.example.ui.components.GlassCard
import com.example.ui.theme.BgElevated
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
import androidx.compose.material.icons.rounded.AutoAwesome
import com.example.data.coverfinder.CoverMatchConfidence
import com.example.data.coverfinder.CoverSearchResult
import com.example.data.coverfinder.SongCoverFinder
import com.example.ui.theme.TealAccent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalLayoutApi::class)
fun LazyListScope.renderBulkSongsImportPane(
    data: AdminDashboardData,
    canWrite: Boolean,
    importState: BulkImportState = BulkImportState(),
    onStartImport: (List<BulkSongRow>, Boolean) -> Unit = { _, _ -> },
    onResetImportState: () -> Unit = {},
    onBackToCatalogue: () -> Unit
) {
    item {
        val context = LocalContext.current
        val scope = rememberCoroutineScope()

        var stagedAudioFiles by remember { mutableStateOf<List<StagedAudioFile>>(emptyList()) }
        var selectedSpreadsheetName by remember { mutableStateOf<String?>(null) }
        var rawCsvContent by remember { mutableStateOf<String?>(null) }
        var parseError by remember { mutableStateOf<String?>(null) }
        var templateSaveMessage by remember { mutableStateOf<String?>(null) }

        val activeGenres = remember(data.genres) {
            data.genres.filter { it.published }.map { it.name }.distinct().ifEmpty { listOf("Afrobeat") }
        }
        var defaultArtist by remember { mutableStateOf("") }
        var defaultArtistOverride by remember { mutableStateOf<Artist?>(null) }
        var defaultAlbum by remember { mutableStateOf("") }
        var defaultGenre by remember(activeGenres) { mutableStateOf(activeGenres.first()) }
        var defaultPublished by remember { mutableStateOf(true) }
        var defaultDownloadable by remember { mutableStateOf(true) }
        var skipDuplicates by remember { mutableStateOf(true) }
        var rowOverrides by remember { mutableStateOf<Map<String, BulkRowReviewOverride>>(emptyMap()) }
        var editingRowKey by remember { mutableStateOf<String?>(null) }
        var showReviewOnly by remember { mutableStateOf(false) }
        val coverFinder = remember { SongCoverFinder() }
        var isBatchSearchingCovers by remember { mutableStateOf(false) }
        var coverBatchStatus by remember { mutableStateOf<String?>(null) }

        val sortedArtists = remember(data.artists) {
            data.artists.sortedBy { it.name.lowercase() }
        }

        val parsedRows = remember(
            rawCsvContent,
            stagedAudioFiles,
            data.tracks,
            data.artists,
            defaultArtist,
            defaultArtistOverride,
            defaultAlbum,
            defaultGenre,
            defaultPublished,
            defaultDownloadable
        ) {
            val csv = rawCsvContent
            if (csv != null) {
                val res = BulkCsvParser.parseSongsCsv(
                    csvContent = csv,
                    stagedAudioFiles = stagedAudioFiles,
                    existingTracks = data.tracks,
                    defaultGenre = defaultGenre,
                    defaultPublished = defaultPublished,
                    defaultDownloadable = defaultDownloadable,
                    existingArtists = data.artists,
                    defaultArtist = defaultArtist,
                    defaultArtistOverride = defaultArtistOverride
                )
                res.getOrElse { emptyList() }
            } else if (stagedAudioFiles.isNotEmpty()) {
                BulkCsvParser.buildRowsFromAudioFiles(
                    stagedAudioFiles = stagedAudioFiles,
                    existingTracks = data.tracks,
                    defaultArtist = defaultArtist,
                    defaultGenre = defaultGenre,
                    defaultAlbum = defaultAlbum,
                    defaultPublished = defaultPublished,
                    defaultDownloadable = defaultDownloadable,
                    existingArtists = data.artists,
                    defaultArtistOverride = defaultArtistOverride
                )
            } else {
                emptyList()
            }
        }

        val effectiveRows = remember(parsedRows, rowOverrides, data.tracks, data.artists) {
            val existingKeys = data.tracks.mapTo(mutableSetOf()) {
                BulkCsvParser.normalizeSongKey(it.title, it.artistName)
            }
            val seenKeys = mutableSetOf<String>()
            parsedRows.map { baseRow ->
                val ov = rowOverrides[bulkSongRowKey(baseRow)]
                val resolvedTitle = ov?.title?.trim() ?: baseRow.title
                val resolvedArtist = ov?.artist?.trim() ?: baseRow.artist
                val linkedArtist = when {
                    ov != null && ov.selectedByAdmin -> ov.matchedArtistId?.let { id -> data.artists.firstOrNull { it.id == id } }
                    ov?.matchedArtistId != null -> data.artists.firstOrNull { it.id == ov.matchedArtistId }
                    ov?.artist != null -> BulkFilenameParser.resolveUniqueArtistByNormalizedName(resolvedArtist, data.artists)
                    else -> baseRow.matchedArtistId?.let { id -> data.artists.firstOrNull { it.id == id } }
                }
                val newValidationError = when {
                    resolvedTitle.isBlank() -> "Missing song title."
                    resolvedTitle.length > 120 -> "Title exceeds 120 characters."
                    resolvedArtist.isBlank() -> "Select an artist or set a batch default artist."
                    resolvedArtist.length > 100 -> "Artist exceeds 100 characters."
                    !baseRow.hasValidAudioSource -> baseRow.validationError ?: "Provide an audio file or https:// URL."
                    baseRow.coverArtworkUrl != null && !baseRow.coverArtworkUrl.startsWith("https://", ignoreCase = true) ->
                        "Cover artwork URL must start with https://."
                    else -> null
                }
                val key = BulkCsvParser.normalizeSongKey(resolvedTitle, resolvedArtist)
                val isDuplicate = key.isNotBlank() && (key in existingKeys || !seenKeys.add(key))
                val updatedSource = if (ov?.selectedByAdmin == true) ArtistMatchSource.ADMIN_SELECTED else baseRow.artistMatchSource
                val updatedConfidence = when {
                    ov?.selectedByAdmin == true && linkedArtist != null -> ArtistMatchConfidence.HIGH
                    ov?.selectedByAdmin == true && resolvedArtist.isNotBlank() -> ArtistMatchConfidence.MEDIUM
                    else -> baseRow.artistMatchConfidence
                }
                val updatedApproved = when {
                    newValidationError != null -> false
                    ov?.approved != null -> ov.approved
                    else -> baseRow.approved
                }
                val resolvedCoverUrl = when {
                    ov?.coverCleared == true -> null
                    !ov?.coverArtworkUrl.isNullOrBlank() -> ov?.coverArtworkUrl
                    else -> baseRow.coverArtworkUrl
                }
                val resolvedCoverApproved = when {
                    ov?.coverCleared == true -> false
                    ov?.coverApproved != null -> ov.coverApproved
                    else -> baseRow.coverApproved
                }
                baseRow.copy(
                    title = resolvedTitle,
                    artist = resolvedArtist,
                    matchedArtistId = linkedArtist?.id,
                    matchedArtistCode = linkedArtist?.artistCode,
                    artistMatchConfidence = updatedConfidence,
                    artistMatchSource = updatedSource,
                    approved = updatedApproved,
                    validationError = newValidationError,
                    isDuplicate = if (ov?.title != null || ov?.artist != null) isDuplicate else baseRow.isDuplicate,
                    coverArtworkUrl = resolvedCoverUrl,
                    coverMatchConfidence = ov?.coverMatchConfidence ?: baseRow.coverMatchConfidence,
                    coverSourceUrl = ov?.coverSourceUrl ?: baseRow.coverSourceUrl,
                    coverProvider = ov?.coverProvider ?: baseRow.coverProvider,
                    coverAttribution = ov?.coverAttribution ?: baseRow.coverAttribution,
                    coverApproved = resolvedCoverApproved,
                    coverReviewNeeded = ov?.coverReviewNeeded ?: baseRow.coverReviewNeeded,
                    coverSearchStatus = ov?.coverSearchStatus ?: baseRow.coverSearchStatus
                )
            }
        }

        LaunchedEffect(
            rawCsvContent,
            stagedAudioFiles,
            data.artists,
            defaultArtist,
            defaultArtistOverride,
            defaultGenre,
            defaultPublished,
            defaultDownloadable
        ) {
            val csv = rawCsvContent ?: run {
                parseError = null
                return@LaunchedEffect
            }
            val res = BulkCsvParser.parseSongsCsv(
                csvContent = csv,
                stagedAudioFiles = stagedAudioFiles,
                existingTracks = data.tracks,
                defaultGenre = defaultGenre,
                defaultPublished = defaultPublished,
                defaultDownloadable = defaultDownloadable,
                existingArtists = data.artists,
                defaultArtist = defaultArtist,
                defaultArtistOverride = defaultArtistOverride
            )
            parseError = res.exceptionOrNull()?.message
        }

        val readyCount = effectiveRows.count { it.status == BulkRowStatus.READY }
        val needsReviewCount = effectiveRows.count { it.status == BulkRowStatus.NEEDS_REVIEW }
        val duplicateCount = effectiveRows.count { it.status == BulkRowStatus.DUPLICATE }
        val invalidCount = effectiveRows.count { it.status == BulkRowStatus.INVALID }
        val approvableReviewRows = effectiveRows.filter {
            it.status == BulkRowStatus.NEEDS_REVIEW && it.title.isNotBlank() && it.artist.isNotBlank() && it.validationError == null
        }
        val highConfidencePendingCovers = effectiveRows.filter {
            !it.coverArtworkUrl.isNullOrBlank() && !it.coverApproved && it.coverMatchConfidence == CoverMatchConfidence.HIGH.name
        }
        val missingArtworkRows = effectiveRows.filter {
            it.coverArtworkUrl.isNullOrBlank() || !it.coverApproved
        }
        val actionableRows = effectiveRows.filter {
            it.validationError == null && (!it.needsReview || it.approved) && (!skipDuplicates || !it.isDuplicate)
        }
        val displayedRows = if (showReviewOnly) {
            effectiveRows.filter { it.status == BulkRowStatus.NEEDS_REVIEW || it.status == BulkRowStatus.INVALID }
        } else {
            effectiveRows
        }

        val editingRow = editingRowKey?.let { key ->
            effectiveRows.firstOrNull { bulkSongRowKey(it) == key }
        }

        val audioPickerLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.OpenMultipleDocuments()
        ) { uris ->
            if (uris.isNotEmpty()) {
                stagedAudioFiles = uris.map { uri ->
                    StagedAudioFile(uri = uri, displayName = resolveSongDisplayName(context, uri))
                }
                rowOverrides = emptyMap()
                onResetImportState()
            }
        }

        val spreadsheetPickerLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.OpenDocument()
        ) { uri ->
            if (uri != null) {
                val name = resolveSongDisplayName(context, uri)
                scope.launch {
                    val contentResult = withContext(Dispatchers.IO) {
                        runCatching {
                            context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                                ?: error("Unable to read the selected CSV file.")
                        }
                    }
                    contentResult.onSuccess { text ->
                        selectedSpreadsheetName = name
                        rawCsvContent = text
                        parseError = null
                        onResetImportState()
                    }.onFailure { err ->
                        selectedSpreadsheetName = name
                        rawCsvContent = null
                        parseError = err.message ?: "Failed to read CSV file."
                    }
                }
            }
        }

        val templateSaverLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.CreateDocument("text/csv")
        ) { uri ->
            if (uri != null) {
                scope.launch {
                    val result = withContext(Dispatchers.IO) {
                        runCatching {
                            context.contentResolver.openOutputStream(uri)?.bufferedWriter(Charsets.UTF_8)?.use {
                                it.write(BulkCsvParser.SONGS_CSV_TEMPLATE)
                            } ?: error("Could not open destination file.")
                        }
                    }
                    templateSaveMessage = result.fold(
                        onSuccess = { "Saved songs CSV template." },
                        onFailure = { "Could not save template: ${it.message}" }
                    )
                }
            }
        }

        val missingArtworkReportLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.CreateDocument("text/csv")
        ) { uri ->
            if (uri != null) {
                scope.launch {
                    val csv = coverFinder.buildMissingArtworkReportCsv(
                        missingArtworkRows.map { r ->
                            Triple(r.songId ?: "row_${r.rowNumber}", r.title, r.artist)
                        }
                    )
                    val res = withContext(Dispatchers.IO) {
                        runCatching {
                            context.contentResolver.openOutputStream(uri)?.bufferedWriter(Charsets.UTF_8)?.use {
                                it.write(csv)
                            } ?: error("Could not write report.")
                        }
                    }
                    coverBatchStatus = res.fold(
                        onSuccess = { "Exported missing artwork report (${missingArtworkRows.size} track(s))." },
                        onFailure = { "Report export failed: ${it.message}" }
                    )
                }
            }
        }

        fun runCoverLookupForRows(targets: List<BulkSongRow>) {
            if (targets.isEmpty() || isBatchSearchingCovers) return
            isBatchSearchingCovers = true
            coverBatchStatus = "Searching cover artwork for ${targets.size} track(s)..."
            scope.launch {
                var found = 0
                targets.forEachIndexed { idx, target ->
                    val key = bulkSongRowKey(target)
                    val primaryName = target.artistCredits.firstOrNull { it.isPrimary }?.artistName ?: target.artist
                    val featNames = target.artistCredits.filter { !it.isPrimary }.map { it.artistName }
                    coverBatchStatus = "Finding cover ${idx + 1}/${targets.size}: ${target.title}..."
                    val searchRes = coverFinder.searchArtwork(
                        title = target.title,
                        primaryArtist = primaryName,
                        featuredArtists = featNames,
                        albumName = target.album
                    )
                    val updated = rowOverrides.toMutableMap()
                    val prev = updated[key] ?: BulkRowReviewOverride()
                    when (searchRes) {
                        is CoverSearchResult.Success -> {
                            val top = searchRes.candidates.firstOrNull()
                            if (top != null) {
                                found++
                                val isHigh = top.confidence == CoverMatchConfidence.HIGH
                                updated[key] = prev.copy(
                                    coverArtworkUrl = top.artworkUrl,
                                    coverMatchConfidence = top.confidence.name,
                                    coverSourceUrl = top.sourceUrl,
                                    coverProvider = top.provider.displayName,
                                    coverAttribution = top.attribution,
                                    // Never auto-approve uncertain artwork; require explicit admin approval
                                    coverApproved = false,
                                    coverReviewNeeded = !isHigh,
                                    coverSearchStatus = if (isHigh) "High-confidence match found" else "Uncertain match — review",
                                    coverCleared = false
                                )
                            } else {
                                updated[key] = prev.copy(coverSearchStatus = "No artwork found")
                            }
                        }
                        is CoverSearchResult.Failure -> {
                            updated[key] = prev.copy(coverSearchStatus = searchRes.message)
                        }
                    }
                    rowOverrides = updated
                }
                isBatchSearchingCovers = false
                coverBatchStatus = "Cover scan complete: found $found/${targets.size} suggestion(s). Approve before publishing."
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("admin_bulk_songs_import_screen"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            TextButton(
                onClick = onBackToCatalogue,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("btn_bulk_songs_back_to_catalogue")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back to Music Catalogue",
                    tint = MintAccent,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text("Back to Music Catalogue", color = MintAccent, fontWeight = FontWeight.SemiBold)
            }

            GlassCard(cornerRadius = 18.dp, modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.LibraryMusic,
                            contentDescription = null,
                            tint = MintAccent,
                            modifier = Modifier.size(26.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Bulk Songs Import",
                                style = MaterialTheme.typography.titleLarge,
                                color = TextPrimary,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Songs & metadata only • Cloudinary + Firestore",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AdminSummaryStatTile("Live Songs", "${data.tracks.size}", MintAccent)
                        AdminSummaryStatTile("Ready", "$readyCount", PurpleAccent)
                        AdminSummaryStatTile("Review", "$needsReviewCount", WarningAccent)
                        AdminSummaryStatTile("Issues", "${invalidCount + duplicateCount}", ErrorAccent)
                    }
                }
            }

            GlassCard(cornerRadius = 18.dp, modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "1. Default Song Settings",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                    OutlinedTextField(
                        value = defaultArtist,
                        onValueChange = {
                            defaultArtist = it
                            if (defaultArtistOverride != null && !defaultArtistOverride!!.name.equals(it.trim(), ignoreCase = true)) {
                                defaultArtistOverride = null
                            }
                        },
                        label = { Text("Batch default artist (fallback only)") },
                        supportingText = {
                            Text(
                                text = "Used only when no artist is detected in a filename — never overrides a recognized artist.",
                                color = TextMuted
                            )
                        },
                        singleLine = true,
                        enabled = !importState.isRunning,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("input_bulk_default_artist")
                    )
                    if (sortedArtists.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (defaultArtistOverride != null || defaultArtist.isNotBlank()) {
                                FilterChip(
                                    selected = false,
                                    onClick = {
                                        defaultArtist = ""
                                        defaultArtistOverride = null
                                    },
                                    enabled = !importState.isRunning,
                                    label = { Text("Clear default") },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                )
                            }
                            sortedArtists.take(20).forEach { artist ->
                                val isPicked = defaultArtistOverride?.id == artist.id
                                FilterChip(
                                    selected = isPicked,
                                    onClick = {
                                        if (isPicked) {
                                            defaultArtistOverride = null
                                            defaultArtist = ""
                                        } else {
                                            defaultArtistOverride = artist
                                            defaultArtist = artist.name
                                        }
                                    },
                                    enabled = !importState.isRunning,
                                    leadingIcon = {
                                        Icon(Icons.Rounded.Person, contentDescription = null, modifier = Modifier.size(16.dp))
                                    },
                                    label = {
                                        val code = artist.artistCode?.let { " ($it)" }.orEmpty()
                                        Text("${artist.name}$code", maxLines = 1)
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MintAccent,
                                        selectedLabelColor = OnMint,
                                        selectedLeadingIconColor = OnMint
                                    ),
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                )
                            }
                        }
                    }
                    OutlinedTextField(
                        value = defaultAlbum,
                        onValueChange = { defaultAlbum = it },
                        label = { Text("Default album (optional)") },
                        singleLine = true,
                        enabled = !importState.isRunning,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        activeGenres.forEach { genreName ->
                            FilterChip(
                                selected = defaultGenre == genreName,
                                onClick = { defaultGenre = genreName },
                                enabled = !importState.isRunning,
                                label = { Text(genreName) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = PurpleAccent,
                                    selectedLabelColor = TextPrimary
                                )
                            )
                        }
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        FilterChip(
                            selected = defaultPublished,
                            onClick = { defaultPublished = !defaultPublished },
                            enabled = !importState.isRunning,
                            label = { Text(if (defaultPublished) "Publish immediately" else "Save as draft") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MintAccent,
                                selectedLabelColor = OnMint
                            )
                        )
                        FilterChip(
                            selected = defaultDownloadable,
                            onClick = { defaultDownloadable = !defaultDownloadable },
                            enabled = !importState.isRunning,
                            label = { Text("Downloadable") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MintAccent,
                                selectedLabelColor = OnMint
                            )
                        )
                        FilterChip(
                            selected = skipDuplicates,
                            onClick = { skipDuplicates = !skipDuplicates },
                            enabled = !importState.isRunning,
                            label = { Text("Skip duplicates") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = PurpleAccent,
                                selectedLabelColor = TextPrimary
                            )
                        )
                    }
                }
            }

            GlassCard(cornerRadius = 18.dp, modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.AudioFile, contentDescription = null, tint = MintAccent)
                        Text(
                            text = "2. Select Audio Files (optional with HTTPS URLs)",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        text = "Supports hyphen (john-blaq-eyali-owange.mp3), underscore (john_blaq_follow.mp3), and space-separated filenames. Artists are matched against the existing VISHIFY Artist catalogue with trailing tags like 'official' or 'lyrics' removed automatically.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = { audioPickerLauncher.launch(arrayOf("audio/*")) },
                            enabled = canWrite && !importState.isRunning,
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(containerColor = MintAccent, contentColor = OnMint),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("btn_bulk_songs_select_audio")
                        ) {
                            Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Select Audio Files", fontWeight = FontWeight.Bold)
                        }
                        if (stagedAudioFiles.isNotEmpty()) {
                            OutlinedButton(
                                onClick = {
                                    stagedAudioFiles = emptyList()
                                    rowOverrides = emptyMap()
                                },
                                enabled = !importState.isRunning,
                                shape = CircleShape,
                                border = BorderStroke(1.dp, GlassStroke),
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Text("Clear", color = TextSecondary)
                            }
                        }
                    }
                    if (stagedAudioFiles.isNotEmpty()) {
                        Surface(
                            color = BgElevated,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, GlassStroke),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "${stagedAudioFiles.size} audio file(s) staged",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MintAccent,
                                    fontWeight = FontWeight.SemiBold
                                )
                                stagedAudioFiles.take(8).forEach { file ->
                                    Text(
                                        text = "• ${file.displayName}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (stagedAudioFiles.size > 8) {
                                    Text(
                                        text = "...and ${stagedAudioFiles.size - 8} more",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextMuted
                                    )
                                }
                            }
                        }
                    }
                }
            }

            GlassCard(cornerRadius = 18.dp, modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.TableChart, contentDescription = null, tint = PurpleAccent)
                        Text(
                            text = "3. Songs Metadata Spreadsheet (CSV)",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        text = "Dedicated template for song records only. Required columns: title, artist, and audio_https_url (HTTPS link or staged filename).",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        BulkCsvParser.songTemplateColumns.forEach { col ->
                            Surface(
                                color = PurpleAccent.copy(alpha = 0.14f),
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, PurpleAccent.copy(alpha = 0.4f))
                            ) {
                                Text(
                                    text = col,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextPrimary,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                spreadsheetPickerLauncher.launch(
                                    arrayOf("text/csv", "text/comma-separated-values", "text/plain", "application/vnd.ms-excel")
                                )
                            },
                            enabled = canWrite && !importState.isRunning,
                            shape = CircleShape,
                            border = BorderStroke(1.dp, PurpleAccent.copy(alpha = 0.7f)),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("btn_bulk_songs_select_sheet")
                        ) {
                            Icon(Icons.Rounded.Description, contentDescription = null, tint = PurpleAccent, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Select CSV", color = PurpleAccent, fontWeight = FontWeight.SemiBold)
                        }
                        OutlinedButton(
                            onClick = { templateSaverLauncher.launch("vishify_bulk_songs_template.csv") },
                            enabled = !importState.isRunning,
                            shape = CircleShape,
                            border = BorderStroke(1.dp, GlassStroke),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("btn_bulk_songs_save_template")
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = "Save songs CSV template", tint = TextPrimary, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Template", color = TextPrimary)
                        }
                    }
                    templateSaveMessage?.let { msg ->
                        Text(msg, style = MaterialTheme.typography.labelSmall, color = MintAccent)
                    }
                    selectedSpreadsheetName?.let { name ->
                        Surface(
                            color = BgElevated,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, PurpleAccent.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.Description, contentDescription = null, tint = PurpleAccent, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(name, style = MaterialTheme.typography.bodySmall, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        text = parseError ?: "${parsedRows.size} song row(s) parsed",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (parseError != null) ErrorAccent else MintAccent
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        selectedSpreadsheetName = null
                                        rawCsvContent = null
                                        parseError = null
                                    },
                                    enabled = !importState.isRunning,
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Remove songs CSV", tint = TextSecondary)
                                }
                            }
                        }
                    }
                }
            }

            if (effectiveRows.isNotEmpty()) {
                GlassCard(cornerRadius = 18.dp, modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "4. Review, Edit & Import (${effectiveRows.size} rows)",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "$readyCount ready • $needsReviewCount review • $duplicateCount duplicate • $invalidCount invalid",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            FilterChip(
                                selected = !showReviewOnly,
                                onClick = { showReviewOnly = false },
                                label = { Text("All (${effectiveRows.size})") },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("chip_bulk_filter_all")
                            )
                            if (needsReviewCount > 0 || invalidCount > 0) {
                                FilterChip(
                                    selected = showReviewOnly,
                                    onClick = { showReviewOnly = true },
                                    label = { Text("Needs Review (${needsReviewCount + invalidCount})") },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = WarningAccent,
                                        selectedLabelColor = OnMint
                                    ),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("chip_bulk_filter_review")
                                )
                            }
                            if (approvableReviewRows.isNotEmpty()) {
                                OutlinedButton(
                                    onClick = {
                                        val updated = rowOverrides.toMutableMap()
                                        approvableReviewRows.forEach { row ->
                                            val key = bulkSongRowKey(row)
                                            val existing = updated[key] ?: BulkRowReviewOverride()
                                            updated[key] = existing.copy(approved = true)
                                        }
                                        rowOverrides = updated
                                    },
                                    enabled = canWrite && !importState.isRunning,
                                    shape = CircleShape,
                                    border = BorderStroke(1.dp, MintAccent),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("btn_bulk_approve_entire_batch")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DoneAll,
                                        contentDescription = "Approve entire batch",
                                        tint = MintAccent,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = "Approve Entire Batch (${approvableReviewRows.size})",
                                        color = MintAccent,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                            OutlinedButton(
                                onClick = {
                                    val targets = effectiveRows.filter { it.coverArtworkUrl.isNullOrBlank() && it.title.isNotBlank() }
                                    runCoverLookupForRows(targets)
                                },
                                enabled = canWrite && !importState.isRunning && !isBatchSearchingCovers,
                                shape = CircleShape,
                                border = BorderStroke(1.dp, TealAccent),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("btn_bulk_find_covers")
                            ) {
                                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = TealAccent, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(if (isBatchSearchingCovers) "Searching..." else "Find Covers", color = TealAccent, fontWeight = FontWeight.SemiBold)
                            }
                            if (highConfidencePendingCovers.isNotEmpty()) {
                                OutlinedButton(
                                    onClick = {
                                        val updated = rowOverrides.toMutableMap()
                                        highConfidencePendingCovers.forEach { row ->
                                            val key = bulkSongRowKey(row)
                                            val prev = updated[key] ?: BulkRowReviewOverride()
                                            updated[key] = prev.copy(coverApproved = true, coverReviewNeeded = false)
                                        }
                                        rowOverrides = updated
                                        coverBatchStatus = "Approved ${highConfidencePendingCovers.size} high-confidence cover(s)."
                                    },
                                    enabled = canWrite && !importState.isRunning && !isBatchSearchingCovers,
                                    shape = CircleShape,
                                    border = BorderStroke(1.dp, MintAccent),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("btn_bulk_approve_high_covers")
                                ) {
                                    Text("Approve High Covers (${highConfidencePendingCovers.size})", color = MintAccent, fontWeight = FontWeight.SemiBold)
                                }
                            }
                            if (missingArtworkRows.isNotEmpty()) {
                                OutlinedButton(
                                    onClick = { missingArtworkReportLauncher.launch("vishify_missing_artwork_report.csv") },
                                    enabled = !importState.isRunning,
                                    shape = CircleShape,
                                    border = BorderStroke(1.dp, GlassStroke),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("btn_export_missing_artwork_csv")
                                ) {
                                    Icon(Icons.Rounded.Download, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Missing Art CSV (${missingArtworkRows.size})", color = TextPrimary)
                                }
                            }
                        }

                        coverBatchStatus?.let { msg ->
                            Text(msg, style = MaterialTheme.typography.labelSmall, color = TealAccent)
                        }

                        displayedRows.take(50).forEach { row ->
                            val rowKey = bulkSongRowKey(row)
                            BulkSongPreviewRowCard(
                                row = row,
                                canWrite = canWrite,
                                isRunning = importState.isRunning,
                                onEditClick = { editingRowKey = rowKey },
                                onApproveToggle = {
                                    val updated = rowOverrides.toMutableMap()
                                    val prev = updated[rowKey] ?: BulkRowReviewOverride()
                                    updated[rowKey] = prev.copy(approved = !row.approved)
                                    rowOverrides = updated
                                },
                                onFindCover = { runCoverLookupForRows(listOf(row)) },
                                onApproveCover = {
                                    val updated = rowOverrides.toMutableMap()
                                    val prev = updated[rowKey] ?: BulkRowReviewOverride()
                                    updated[rowKey] = prev.copy(coverApproved = true, coverReviewNeeded = false)
                                    rowOverrides = updated
                                },
                                onRejectCover = {
                                    val updated = rowOverrides.toMutableMap()
                                    val prev = updated[rowKey] ?: BulkRowReviewOverride()
                                    updated[rowKey] = prev.copy(
                                        coverArtworkUrl = null,
                                        coverApproved = false,
                                        coverReviewNeeded = false,
                                        coverCleared = true,
                                        coverSearchStatus = "Cover rejected"
                                    )
                                    rowOverrides = updated
                                }
                            )
                        }
                        if (displayedRows.size > 50) {
                            Text(
                                text = "...showing first 50 of ${displayedRows.size} song rows",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextMuted
                            )
                        }
                        if (needsReviewCount > 0) {
                            Text(
                                text = "$needsReviewCount uncertain row(s) are paused until you edit/approve them or tap Approve Entire Batch.",
                                style = MaterialTheme.typography.labelSmall,
                                color = WarningAccent
                            )
                        }

                        Button(
                            onClick = { onStartImport(actionableRows, skipDuplicates) },
                            enabled = canWrite && !importState.isRunning && actionableRows.isNotEmpty(),
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(containerColor = MintAccent, contentColor = OnMint),
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("btn_bulk_songs_start_import")
                        ) {
                            Icon(Icons.Rounded.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (importState.isRunning) {
                                    "Importing Songs..."
                                } else {
                                    "Import ${actionableRows.size} Approved Song(s) to Firestore"
                                },
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            if (editingRow != null) {
                BulkSongReviewEditDialog(
                    row = editingRow,
                    existingArtists = sortedArtists,
                    onDismiss = { editingRowKey = null },
                    onSave = { newTitle, newArtistName, selectedArtist ->
                        val updated = rowOverrides.toMutableMap()
                        updated[bulkSongRowKey(editingRow)] = BulkRowReviewOverride(
                            title = newTitle,
                            artist = selectedArtist?.name ?: newArtistName,
                            matchedArtistId = selectedArtist?.id,
                            matchedArtistCode = selectedArtist?.artistCode,
                            approved = true,
                            selectedByAdmin = true
                        )
                        rowOverrides = updated
                        editingRowKey = null
                    }
                )
            }

            if (importState.isRunning || importState.finished || importState.outcomes.isNotEmpty()) {
                GlassCard(cornerRadius = 18.dp, modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = if (importState.failedCount > 0 && importState.finished) Icons.Rounded.ErrorOutline else Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = if (importState.failedCount > 0 && importState.finished) WarningAccent else MintAccent
                            )
                            Text(
                                text = if (importState.isRunning) "Uploading Songs (${importState.processedCount}/${importState.totalCount})" else "Import Results",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        if (importState.totalCount > 0) {
                            LinearProgressIndicator(
                                progress = {
                                    (importState.processedCount.toFloat() / importState.totalCount.toFloat()).coerceIn(0f, 1f)
                                },
                                color = MintAccent,
                                trackColor = BgElevated,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        Text(importState.currentStatusText, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            AdminSummaryStatTile("Created", "${importState.createdCount}", MintAccent)
                            AdminSummaryStatTile("Skipped", "${importState.skippedCount}", WarningAccent)
                            AdminSummaryStatTile("Failed", "${importState.failedCount}", ErrorAccent)
                        }
                        if (importState.outcomes.isNotEmpty()) {
                            HorizontalDivider(color = GlassStroke)
                            importState.outcomes.take(40).forEach { outcome ->
                                val color = when (outcome.status) {
                                    BulkRowStatus.SUCCEEDED, BulkRowStatus.UPDATED -> MintAccent
                                    BulkRowStatus.SKIPPED -> WarningAccent
                                    else -> ErrorAccent
                                }
                                val codePrefix = outcome.generatedCode?.let { "[$it] " }.orEmpty()
                                Text(
                                    text = "#${outcome.rowNumber} $codePrefix${outcome.label} — ${outcome.message}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = color
                                )
                            }
                            if (importState.outcomes.size > 40) {
                                Text(
                                    text = "...and ${importState.outcomes.size - 40} more results",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextMuted
                                )
                            }
                        }
                        if (importState.finished) {
                            OutlinedButton(
                                onClick = {
                                    onResetImportState()
                                    stagedAudioFiles = emptyList()
                                    selectedSpreadsheetName = null
                                    rawCsvContent = null
                                    rowOverrides = emptyMap()
                                    defaultArtistOverride = null
                                    editingRowKey = null
                                    showReviewOnly = false
                                },
                                shape = CircleShape,
                                border = BorderStroke(1.dp, GlassStroke),
                                modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize()
                            ) {
                                Text("Clear & Start New Songs Import", color = TextPrimary)
                            }
                        }
                    }
                }
            }

            OutlinedButton(
                onClick = onBackToCatalogue,
                shape = CircleShape,
                border = BorderStroke(1.dp, MintAccent.copy(alpha = 0.6f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("btn_bulk_songs_use_single_form")
            ) {
                Text("Use Existing Single-Song Form Instead", color = MintAccent, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

private fun resolveSongDisplayName(context: Context, uri: Uri): String {
    return runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) cursor.getString(idx)?.takeIf { it.isNotBlank() } else null
            } else {
                null
            }
        }
    }.getOrNull() ?: uri.lastPathSegment ?: "Selected file"
}
