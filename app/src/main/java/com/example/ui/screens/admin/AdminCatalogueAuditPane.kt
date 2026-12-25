package com.example.ui.screens.admin

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FactCheck
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.idmanagement.CatalogueAuditState
import com.example.data.idmanagement.LegacyMigrationReport
import com.example.data.idmanagement.LyricsStatus
import com.example.data.lyrics.LyricsManagementUtils
import com.example.ui.components.GlassCard
import com.example.ui.theme.ErrorAccent
import com.example.ui.theme.MintAccent
import com.example.ui.theme.OnMint
import com.example.ui.theme.PurpleAccent
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarningAccent
import com.example.viewmodel.AdminDashboardData
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ImageSearch
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import coil.compose.AsyncImage
import com.example.data.coverfinder.CoverMatchConfidence
import com.example.data.coverfinder.CoverSearchCandidate
import com.example.data.coverfinder.CoverSearchResult
import com.example.data.coverfinder.SongCoverFinder
import com.example.data.model.Track
import com.example.ui.theme.BgElevated
import com.example.ui.theme.TealAccent
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun LazyListScope.renderCatalogueAuditPane(
    data: AdminDashboardData,
    canWrite: Boolean,
    auditState: CatalogueAuditState,
    isMigrationRunning: Boolean,
    migrationStatusText: String,
    migrationReport: LegacyMigrationReport?,
    onRunFullAudit: () -> Unit,
    onResumeAudit: () -> Unit,
    onRunMigration: () -> Unit,
    onOpenLyricsForTrack: (String) -> Unit,
    onExportCatalogueAudit: () -> Unit = {},
    onReplaceTrackCoverWithAttribution: (
        track: Track,
        newCoverUrl: String,
        coverPublicId: String?,
        sourceUrl: String?,
        provider: String?,
        attribution: String?
    ) -> Unit = { _, _, _, _, _, _ -> }
) {
    item(key = "catalogue_audit_pane") {
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        val coverFinder = remember { SongCoverFinder() }
        var isScanningCovers by remember { mutableStateOf(false) }
        var coverScanProgress by remember { mutableStateOf(0f) }
        var coverScanStatus by remember { mutableStateOf<String?>(null) }
        var suggestedCovers by remember { mutableStateOf<Map<String, CoverSearchCandidate>>(emptyMap()) }
        var rejectedCoverIds by remember { mutableStateOf<Set<String>>(emptySet()) }
        var uploadingCoverTrackId by remember { mutableStateOf<String?>(null) }

        val tracksMissingCovers = remember(data.tracks) {
            data.tracks.filter { it.coverUrl.isNullOrBlank() }
        }
        val highConfidenceSuggestions = remember(tracksMissingCovers, suggestedCovers, rejectedCoverIds) {
            tracksMissingCovers.mapNotNull { track ->
                if (track.id in rejectedCoverIds) return@mapNotNull null
                val cand = suggestedCovers[track.id] ?: return@mapNotNull null
                if (cand.confidence == CoverMatchConfidence.HIGH) track to cand else null
            }
        }
        var filterStatus by remember { mutableStateOf("All") }
        val lyricsBySongId = remember(data.lyricsRecords) { data.lyricsRecords.associateBy { it.songDocId } }
        val liveRows = remember(data.tracks, lyricsBySongId, auditState.rows) {
            if (auditState.rows.isNotEmpty()) auditState.rows
            else data.tracks.map { LyricsManagementUtils.buildAuditRow(it, lyricsBySongId[it.id]) }
        }
        val availableCount = liveRows.count { it.status == LyricsStatus.AVAILABLE }
        val missingCount = liveRows.count { it.status == LyricsStatus.MISSING }
        val draftCount = liveRows.count { it.status == LyricsStatus.DRAFT }
        val reviewCount = liveRows.count { it.status == LyricsStatus.NEEDS_REVIEW }
        val unassignedSongs = data.tracks.count { it.songCode.isNullOrBlank() }
        val unassignedArtists = data.artists.count { it.artistCode.isNullOrBlank() }

        val displayedRows = remember(liveRows, filterStatus) {
            when (filterStatus) {
                "Available" -> liveRows.filter { it.status == LyricsStatus.AVAILABLE }
                "Missing" -> liveRows.filter { it.status == LyricsStatus.MISSING }
                "Draft" -> liveRows.filter { it.status == LyricsStatus.DRAFT }
                "Review" -> liveRows.filter { it.status == LyricsStatus.NEEDS_REVIEW }
                else -> liveRows
            }
        }

        Column(Modifier.fillMaxWidth().testTag("admin_catalogue_audit_screen"), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // Audit Missing Song Covers Card
            GlassCard(cornerRadius = 18.dp, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.ImageSearch, contentDescription = null, tint = TealAccent)
                        Column(Modifier.weight(1f)) {
                            Text("Audit Missing Song Covers", style = MaterialTheme.typography.titleMedium, color = TextPrimary, fontWeight = FontWeight.Bold)
                            Text("Preserves existing approved covers; only scans songs without artwork", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AdminSummaryStatTile("Total Songs", "${data.tracks.size}", MintAccent)
                        AdminSummaryStatTile("Missing Art", "${tracksMissingCovers.size}", if (tracksMissingCovers.isNotEmpty()) WarningAccent else MintAccent)
                        AdminSummaryStatTile("Suggested", "${suggestedCovers.size - rejectedCoverIds.count { it in suggestedCovers.keys }}", TealAccent)
                    }
                    if (isScanningCovers) {
                        LinearProgressIndicator(
                            progress = { coverScanProgress.coerceIn(0f, 1f) },
                            color = TealAccent,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    coverScanStatus?.let { msg ->
                        Text(msg, style = MaterialTheme.typography.labelSmall, color = TealAccent)
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                if (isScanningCovers || tracksMissingCovers.isEmpty()) return@Button
                                isScanningCovers = true
                                coverScanProgress = 0f
                                rejectedCoverIds = emptySet()
                                val foundMap = suggestedCovers.toMutableMap()
                                scope.launch {
                                    var found = 0
                                    tracksMissingCovers.forEachIndexed { idx, track ->
                                        coverScanStatus = "Searching ${idx + 1}/${tracksMissingCovers.size}: ${track.title}..."
                                        val primaryName = track.resolvedArtistCredits().firstOrNull { it.isPrimary }?.artistName
                                            ?: track.artistName
                                        val featNames = track.resolvedArtistCredits().filter { !it.isPrimary }.map { it.artistName }
                                        when (val res = coverFinder.searchArtwork(track.title, primaryName, featNames, track.album)) {
                                            is CoverSearchResult.Success -> {
                                                val top = res.candidates.firstOrNull()
                                                if (top != null) {
                                                    foundMap[track.id] = top
                                                    suggestedCovers = foundMap.toMap()
                                                    found++
                                                }
                                            }
                                            is CoverSearchResult.Failure -> {
                                                coverScanStatus = res.message
                                            }
                                        }
                                        coverScanProgress = (idx + 1).toFloat() / tracksMissingCovers.size.toFloat()
                                    }
                                    isScanningCovers = false
                                    coverScanStatus = "Audit complete: $found/${tracksMissingCovers.size} cover suggestion(s) ready for approval."
                                }
                            },
                            enabled = canWrite && !isScanningCovers && tracksMissingCovers.isNotEmpty(),
                            colors = ButtonDefaults.buttonColors(containerColor = TealAccent, contentColor = OnMint),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("btn_audit_missing_covers")
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (isScanningCovers) "Auditing..." else "AUDIT MISSING SONG COVERS", fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }

                    if (highConfidenceSuggestions.isNotEmpty()) {
                        OutlinedButton(
                            onClick = {
                                if (uploadingCoverTrackId != null) return@OutlinedButton
                                scope.launch {
                                    var approvedCount = 0
                                    highConfidenceSuggestions.forEach { (track, cand) ->
                                        uploadingCoverTrackId = track.id
                                        val uploadRes = coverFinder.approveAndUploadCover(context, cand, track.id, track.title)
                                        uploadRes.onSuccess { up ->
                                            onReplaceTrackCoverWithAttribution(
                                                track, up.finalCoverUrl, up.coverPublicId, up.sourceUrl, up.provider, up.attribution
                                            )
                                            approvedCount++
                                        }
                                    }
                                    uploadingCoverTrackId = null
                                    coverScanStatus = "Approved & attached $approvedCount high-confidence cover(s)."
                                }
                            },
                            enabled = canWrite && !isScanningCovers && uploadingCoverTrackId == null,
                            border = BorderStroke(1.dp, MintAccent),
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("btn_audit_approve_all_high_covers")
                        ) {
                            Icon(Icons.Rounded.Check, contentDescription = null, tint = MintAccent, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Approve High-Confidence (${highConfidenceSuggestions.size})", color = MintAccent, fontWeight = FontWeight.SemiBold)
                        }
                    }

                    tracksMissingCovers.filter { it.id !in rejectedCoverIds && it.id in suggestedCovers.keys }.take(20).forEach { track ->
                        val cand = suggestedCovers[track.id] ?: return@forEach
                        val isHigh = cand.confidence == CoverMatchConfidence.HIGH
                        val badgeColor = if (isHigh) MintAccent else WarningAccent
                        Surface(
                            color = BgElevated,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                AsyncImage(
                                    model = cand.thumbnailUrl,
                                    contentDescription = "Suggested cover for ${track.title}",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.size(52.dp).clip(RoundedCornerShape(8.dp))
                                )
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(track.title, style = MaterialTheme.typography.labelLarge, color = TextPrimary, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(track.displayArtistsText, style = MaterialTheme.typography.labelSmall, color = TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${cand.provider.displayName} • ${cand.confidence.label} (${cand.confidenceScore}%)", style = MaterialTheme.typography.labelSmall, color = badgeColor)
                                }
                                if (uploadingCoverTrackId == track.id) {
                                    CircularProgressIndicator(color = MintAccent, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                                } else {
                                    OutlinedButton(
                                        onClick = {
                                            uploadingCoverTrackId = track.id
                                            scope.launch {
                                                val res = coverFinder.approveAndUploadCover(context, cand, track.id, track.title)
                                                uploadingCoverTrackId = null
                                                res.onSuccess { up ->
                                                    onReplaceTrackCoverWithAttribution(
                                                        track, up.finalCoverUrl, up.coverPublicId, up.sourceUrl, up.provider, up.attribution
                                                    )
                                                    coverScanStatus = "Attached cover for \"${track.title}\"."
                                                }.onFailure { err ->
                                                    coverScanStatus = "Cover attach failed: ${err.message}"
                                                }
                                            }
                                        },
                                        enabled = canWrite && uploadingCoverTrackId == null,
                                        border = BorderStroke(1.dp, MintAccent),
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Icon(Icons.Rounded.Check, contentDescription = "Approve cover for ${track.title}", tint = MintAccent, modifier = Modifier.size(16.dp))
                                    }
                                    OutlinedButton(
                                        onClick = { rejectedCoverIds = rejectedCoverIds + track.id },
                                        enabled = canWrite,
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Icon(Icons.Rounded.Close, contentDescription = "Reject cover for ${track.title}", tint = ErrorAccent, modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Safe Legacy Migration Card
            GlassCard(cornerRadius = 18.dp, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, tint = PurpleAccent)
                        Column(Modifier.weight(1f)) {
                            Text("Permanent ID Migration & Integrity", style = MaterialTheme.typography.titleMedium, color = TextPrimary, fontWeight = FontWeight.Bold)
                            Text("Assigns missing SNG/ART/AUD/COV/IMG IDs & flags conflicts without overwriting data", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AdminSummaryStatTile("Unassigned Songs", "$unassignedSongs", if (unassignedSongs > 0) WarningAccent else MintAccent)
                        AdminSummaryStatTile("Unassigned Artists", "$unassignedArtists", if (unassignedArtists > 0) WarningAccent else MintAccent)
                        AdminSummaryStatTile("Conflicts", "${auditState.conflicts.size}", if (auditState.conflicts.isNotEmpty()) ErrorAccent else MintAccent)
                    }
                    Button(
                        onClick = onRunMigration,
                        enabled = canWrite && !isMigrationRunning,
                        colors = ButtonDefaults.buttonColors(containerColor = PurpleAccent, contentColor = TextPrimary),
                        modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("btn_run_id_migration")
                    ) {
                        if (isMigrationRunning) {
                            CircularProgressIndicator(color = TextPrimary, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(8.dp))
                        }
                        Text(if (isMigrationRunning) "Migrating IDs..." else "Run Safe Legacy ID Migration", fontWeight = FontWeight.Bold)
                    }
                    if (migrationStatusText.isNotBlank()) {
                        Text(migrationStatusText, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    }
                    migrationReport?.takeIf { it.conflicts.isNotEmpty() }?.let { rep ->
                        Surface(
                            color = ErrorAccent.copy(alpha = 0.12f),
                            border = BorderStroke(1.dp, ErrorAccent.copy(alpha = 0.5f)),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("Duplicate / Conflicting Legacy IDs (${rep.conflicts.size}):", style = MaterialTheme.typography.labelLarge, color = ErrorAccent)
                                rep.conflicts.take(10).forEach { c ->
                                    Text(
                                        "• ${c.code} (${c.entityType.label}): ${c.conflictingDocIds.joinToString(", ")} ${c.descriptions.joinToString("; ")}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextSecondary
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Catalogue Audit & Lyrics Scan Card
            GlassCard(cornerRadius = 18.dp, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.FactCheck, contentDescription = null, tint = MintAccent)
                        Column(Modifier.weight(1f)) {
                            Text("Catalogue Lyrics Audit", style = MaterialTheme.typography.titleLarge, color = TextPrimary, fontWeight = FontWeight.Bold)
                            Text("Metadata-only scan — zero audio downloads", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        AdminSummaryStatTile("Available", "$availableCount", MintAccent)
                        AdminSummaryStatTile("Missing", "$missingCount", WarningAccent)
                        AdminSummaryStatTile("Draft", "$draftCount", PurpleAccent)
                        AdminSummaryStatTile("Review", "$reviewCount", ErrorAccent)
                    }
                    if (auditState.isScanning) {
                        val frac = if (auditState.totalCount > 0) (auditState.scannedCount.toFloat() / auditState.totalCount.toFloat()).coerceIn(0f, 1f) else 0f
                        LinearProgressIndicator(
                            progress = { frac },
                            color = MintAccent,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    val lastScanStr = auditState.lastScanTimestampMs?.let {
                        val ts = SimpleDateFormat("MMM d, HH:mm:ss", Locale.getDefault()).format(Date(it))
                        val instNote = if (auditState.instrumentalCount > 0) " • ${auditState.instrumentalCount} instrumental" else ""
                        if (auditState.isPaused) "Paused at ${auditState.scannedCount}/${auditState.totalCount}$instNote • Last scan: $ts"
                        else "Scanned ${auditState.scannedCount}/${auditState.totalCount}$instNote • Last scan: $ts"
                    } ?: "Not scanned yet — run Full Rescan to persist audit progress"
                    Text(lastScanStr, style = MaterialTheme.typography.labelSmall, color = TextMuted)
                    auditState.lastError?.takeIf { it.isNotBlank() }?.let { errText ->
                        Text(errText, style = MaterialTheme.typography.labelSmall, color = ErrorAccent)
                    }

                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = onRunFullAudit,
                            enabled = canWrite && !auditState.isScanning,
                            colors = ButtonDefaults.buttonColors(containerColor = MintAccent, contentColor = OnMint),
                            modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("btn_full_catalogue_audit")
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Full Rescan", fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = onResumeAudit,
                            enabled = canWrite && !auditState.isScanning && (auditState.nextCursorDocId != null || auditState.isPaused),
                            modifier = Modifier.weight(1f).minimumInteractiveComponentSize()
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Resume Next")
                        }
                    }
                    OutlinedButton(
                        onClick = onExportCatalogueAudit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("btn_audit_quick_export")
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null, tint = MintAccent, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("EXPORT Catalogue Audit", color = MintAccent, fontWeight = FontWeight.SemiBold)
                    }

                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("All", "Available", "Missing", "Draft", "Review").forEach { f ->
                            FilterChip(
                                selected = filterStatus == f,
                                onClick = { filterStatus = f },
                                label = { Text(f) },
                                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = MintAccent, selectedLabelColor = OnMint)
                            )
                        }
                    }
                }
            }

            displayedRows.take(50).forEach { row ->
                val badgeColor = when (row.status) {
                    LyricsStatus.AVAILABLE -> MintAccent
                    LyricsStatus.MISSING -> WarningAccent
                    LyricsStatus.DRAFT -> PurpleAccent
                    LyricsStatus.NEEDS_REVIEW -> ErrorAccent
                }
                GlassCard(cornerRadius = 14.dp, modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text("${row.songCode} • ${row.title}", style = MaterialTheme.typography.titleSmall, color = TextPrimary, fontWeight = FontWeight.Bold)
                            Text(
                                "${row.artistName} • ${row.reason}",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextMuted
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            AdminStatusBadge(row.status.label, badgeColor)
                            TextButton(onClick = { onOpenLyricsForTrack(row.trackDocId) }) {
                                Icon(Icons.Rounded.Lyrics, contentDescription = "Manage lyrics", tint = MintAccent, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Edit", color = MintAccent, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }
        }
    }
}
