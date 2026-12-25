package com.example.ui.screens.admin

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.bulkimport.ArtistMatchConfidence
import com.example.data.bulkimport.ArtistMatchSource
import com.example.data.bulkimport.BulkRowStatus
import com.example.data.bulkimport.BulkSongRow
import com.example.data.model.Artist
import com.example.ui.theme.BgElevated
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

import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import coil.compose.AsyncImage
import com.example.ui.theme.TealAccent

data class BulkRowReviewOverride(
    val title: String? = null,
    val artist: String? = null,
    val matchedArtistId: String? = null,
    val matchedArtistCode: String? = null,
    val approved: Boolean? = null,
    val selectedByAdmin: Boolean = false,
    val coverArtworkUrl: String? = null,
    val coverMatchConfidence: String? = null,
    val coverSourceUrl: String? = null,
    val coverProvider: String? = null,
    val coverAttribution: String? = null,
    val coverApproved: Boolean? = null,
    val coverReviewNeeded: Boolean? = null,
    val coverSearchStatus: String? = null,
    val coverCleared: Boolean = false
)

fun bulkSongRowKey(row: BulkSongRow): String =
    row.matchedAudioUri?.toString() ?: "csv_${row.rowNumber}_${row.audioHttpsUrl.hashCode()}"

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BulkSongPreviewRowCard(
    row: BulkSongRow,
    canWrite: Boolean,
    isRunning: Boolean,
    onEditClick: () -> Unit,
    onApproveToggle: () -> Unit,
    onFindCover: () -> Unit = {},
    onApproveCover: () -> Unit = {},
    onRejectCover: () -> Unit = {}
) {
    val statusColor = when (row.status) {
        BulkRowStatus.READY -> MintAccent
        BulkRowStatus.NEEDS_REVIEW -> WarningAccent
        BulkRowStatus.DUPLICATE -> WarningAccent
        else -> ErrorAccent
    }
    val statusLabel = when (row.status) {
        BulkRowStatus.READY -> if (row.needsReview && row.approved) "Approved" else "Ready"
        BulkRowStatus.NEEDS_REVIEW -> "Review"
        BulkRowStatus.DUPLICATE -> "Duplicate"
        else -> "Invalid"
    }
    val confidenceColor = when (row.artistMatchConfidence) {
        ArtistMatchConfidence.HIGH -> MintAccent
        ArtistMatchConfidence.MEDIUM -> PurpleAccent
        ArtistMatchConfidence.LOW -> WarningAccent
        ArtistMatchConfidence.NONE -> ErrorAccent
    }

    Surface(
        color = BgElevated,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, statusColor.copy(alpha = 0.4f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("bulk_song_row_${row.rowNumber}")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "#${row.rowNumber} ${row.title.ifBlank { "(No title)" }}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextPrimary,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                StatusPill(label = statusLabel, color = statusColor)
            }

            row.matchedAudioName?.let { audioName ->
                Text(
                    text = "File: $audioName",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Person,
                    contentDescription = null,
                    tint = if (row.artist.isBlank()) ErrorAccent else MintAccent,
                    modifier = Modifier.size(14.dp)
                )
                val artistDisplay = buildString {
                    append(row.artist.ifBlank { "(No artist)" })
                    if (!row.matchedArtistCode.isNullOrBlank()) {
                        append(" (${row.matchedArtistCode})")
                    }
                    append(" • ")
                    append(row.genre)
                    if (row.album.isNotBlank()) {
                        append(" • ")
                        append(row.album)
                    }
                }
                Text(
                    text = artistDisplay,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (row.artist.isBlank()) ErrorAccent else TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                StatusPill(
                    label = "Confidence: ${row.artistMatchConfidence.label}",
                    color = confidenceColor
                )
                StatusPill(
                    label = "Source: ${row.artistMatchSource.label}",
                    color = PurpleAccent
                )
                if (row.removedSuffixes.isNotEmpty()) {
                    StatusPill(
                        label = "Cleaned: ${row.removedSuffixes.joinToString(", ")}",
                        color = TextSecondary
                    )
                }
            }

            row.matchNote?.let { note ->
                if (row.needsReview || row.artistMatchSource == ArtistMatchSource.BATCH_DEFAULT) {
                    Text(
                        text = note,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (row.needsReview && !row.approved) WarningAccent else TextMuted
                    )
                }
            }

            if (row.unmatchedArtists.isNotEmpty()) {
                Surface(
                    color = WarningAccent.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, WarningAccent.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Unmatched artist(s): ${row.unmatchedArtists.joinToString(", ")}",
                        style = MaterialTheme.typography.labelSmall,
                        color = WarningAccent,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            if (!row.coverArtworkUrl.isNullOrBlank() || !row.coverSearchStatus.isNullOrBlank()) {
                val covBadgeColor = when {
                    row.coverApproved && !row.coverArtworkUrl.isNullOrBlank() -> MintAccent
                    row.coverMatchConfidence == "HIGH" -> TealAccent
                    row.coverReviewNeeded -> WarningAccent
                    else -> TextSecondary
                }
                Surface(
                    color = BgSecondary,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, covBadgeColor.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (!row.coverArtworkUrl.isNullOrBlank()) {
                            AsyncImage(
                                model = row.coverArtworkUrl,
                                contentDescription = "Cover preview for ${row.title}",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(8.dp))
                            )
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = when {
                                    row.coverApproved && !row.coverArtworkUrl.isNullOrBlank() -> "Cover Approved"
                                    row.coverReviewNeeded -> "Cover Needs Review"
                                    !row.coverArtworkUrl.isNullOrBlank() -> "Suggested Cover"
                                    else -> row.coverSearchStatus.orEmpty()
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = covBadgeColor,
                                fontWeight = FontWeight.Bold
                            )
                            val detail = listOfNotNull(
                                row.coverProvider?.takeIf { it.isNotBlank() },
                                row.coverMatchConfidence?.takeIf { it.isNotBlank() }?.let { "$it match" }
                            ).joinToString(" • ")
                            if (detail.isNotBlank()) {
                                Text(detail, style = MaterialTheme.typography.labelSmall, color = TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        if (!row.coverArtworkUrl.isNullOrBlank() && canWrite && !isRunning) {
                            if (!row.coverApproved) {
                                Surface(
                                    color = MintAccent,
                                    shape = CircleShape,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clip(CircleShape)
                                        .clickable(onClick = onApproveCover)
                                        .testTag("btn_bulk_cover_approve_${row.rowNumber}")
                                ) {
                                    Icon(
                                        Icons.Rounded.Check,
                                        contentDescription = "Approve cover for row ${row.rowNumber}",
                                        tint = OnMint,
                                        modifier = Modifier.padding(8.dp).size(16.dp)
                                    )
                                }
                            }
                            Surface(
                                color = BgElevated,
                                shape = CircleShape,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(CircleShape)
                                    .clickable(onClick = onRejectCover)
                                    .testTag("btn_bulk_cover_reject_${row.rowNumber}")
                            ) {
                                Icon(
                                    Icons.Rounded.Close,
                                    contentDescription = "Reject cover for row ${row.rowNumber}",
                                    tint = ErrorAccent,
                                    modifier = Modifier.padding(8.dp).size(16.dp)
                                )
                            }
                        }
                    }
                }
            }

            row.validationError?.let { err ->
                Text(
                    text = err,
                    style = MaterialTheme.typography.labelSmall,
                    color = ErrorAccent
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onEditClick,
                    enabled = canWrite && !isRunning,
                    shape = CircleShape,
                    border = BorderStroke(1.dp, GlassStroke),
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("btn_bulk_song_edit_${row.rowNumber}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = "Edit song ${row.rowNumber}",
                        tint = TextPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Edit", color = TextPrimary, maxLines = 1)
                }

                val canApprove = row.title.isNotBlank() && row.artist.isNotBlank() && row.validationError == null
                val showApproved = row.approved && !row.needsReview || (row.needsReview && row.approved)
                if (row.needsReview || !canApprove) {
                    Button(
                        onClick = onApproveToggle,
                        enabled = canWrite && !isRunning && canApprove,
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (row.approved) MintAccent.copy(alpha = 0.22f) else MintAccent,
                            contentColor = if (row.approved) MintAccent else OnMint
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("btn_bulk_song_approve_${row.rowNumber}")
                    ) {
                        Icon(
                            imageVector = if (row.approved) Icons.Rounded.CheckCircle else Icons.Rounded.Check,
                            contentDescription = if (row.approved) "Approved" else "Approve song ${row.rowNumber}",
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (row.approved) "Approved" else "Approve",
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                } else if (showApproved) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 8.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = MintAccent,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "Approved",
                            style = MaterialTheme.typography.labelMedium,
                            color = MintAccent,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
                OutlinedButton(
                    onClick = onFindCover,
                    enabled = canWrite && !isRunning && row.title.isNotBlank(),
                    shape = CircleShape,
                    border = BorderStroke(1.dp, TealAccent.copy(alpha = 0.65f)),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("btn_bulk_song_find_cover_${row.rowNumber}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = "Find cover for song ${row.rowNumber}",
                        tint = TealAccent,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("Cover", color = TealAccent, maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun StatusPill(label: String, color: Color) {
    Surface(
        color = color.copy(alpha = 0.14f),
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, color.copy(alpha = 0.4f))
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
        )
    }
}

@Composable
fun BulkSongReviewEditDialog(
    row: BulkSongRow,
    existingArtists: List<Artist>,
    onDismiss: () -> Unit,
    onSave: (title: String, artistName: String, selectedArtist: Artist?) -> Unit
) {
    var titleText by remember(row) { mutableStateOf(row.title) }
    var artistText by remember(row) { mutableStateOf(row.artist) }
    var selectedArtist by remember(row) {
        mutableStateOf(
            row.matchedArtistId?.let { id -> existingArtists.firstOrNull { it.id == id } }
        )
    }
    var artistQuery by remember(row) { mutableStateOf("") }

    val orderedArtists = remember(artistQuery, existingArtists, row.candidateArtists) {
        val candidateIds = row.candidateArtists.map { it.id }.toSet()
        val query = artistQuery.trim().lowercase()
        val filtered = if (query.isBlank()) {
            existingArtists
        } else {
            existingArtists.filter {
                it.name.lowercase().contains(query) ||
                    (it.artistCode?.lowercase()?.contains(query) == true)
            }
        }
        filtered.sortedWith(
            compareByDescending<Artist> { it.id in candidateIds }
                .thenBy { it.name.lowercase() }
        ).take(40)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = BgSecondary,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Review & Edit Song #${row.rowNumber}",
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold
                )
                row.matchedAudioName?.let { fileName ->
                    Text(
                        text = fileName,
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = titleText,
                    onValueChange = { titleText = it },
                    label = { Text("Song title") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("input_bulk_edit_title")
                )
                OutlinedTextField(
                    value = artistText,
                    onValueChange = { newVal ->
                        artistText = newVal
                        if (selectedArtist != null && !selectedArtist!!.name.equals(newVal.trim(), ignoreCase = true)) {
                            selectedArtist = null
                        }
                    },
                    label = { Text("Artist name") },
                    singleLine = true,
                    supportingText = {
                        val linked = selectedArtist
                        Text(
                            text = if (linked != null) {
                                "Linked to existing artist ${linked.artistCode ?: linked.id} (no duplicate created)"
                            } else {
                                "Pick an existing artist below to link its permanent Artist ID."
                            },
                            color = if (linked != null) MintAccent else WarningAccent
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("input_bulk_edit_artist")
                )

                if (existingArtists.isNotEmpty()) {
                    HorizontalDivider(color = GlassStroke)
                    Text(
                        text = "Select Existing VISHIFY Artist",
                        style = MaterialTheme.typography.labelMedium,
                        color = TextPrimary,
                        fontWeight = FontWeight.SemiBold
                    )
                    OutlinedTextField(
                        value = artistQuery,
                        onValueChange = { artistQuery = it },
                        placeholder = { Text("Search name or ART code") },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    val candidateIds = remember(row.candidateArtists) { row.candidateArtists.map { it.id }.toSet() }
                    orderedArtists.forEach { artist ->
                        val isSelected = selectedArtist?.id == artist.id
                        val isSuggested = artist.id in candidateIds
                        Surface(
                            color = if (isSelected) MintAccent.copy(alpha = 0.16f) else BgElevated,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(
                                1.dp,
                                when {
                                    isSelected -> MintAccent
                                    isSuggested -> WarningAccent.copy(alpha = 0.65f)
                                    else -> GlassStroke
                                }
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .clickable {
                                    selectedArtist = artist
                                    artistText = artist.name
                                }
                                .testTag("pick_bulk_artist_${artist.artistCode ?: artist.id}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = if (isSuggested && !isSelected) Icons.Rounded.WarningAmber else Icons.Rounded.Person,
                                    contentDescription = null,
                                    tint = when {
                                        isSelected -> MintAccent
                                        isSuggested -> WarningAccent
                                        else -> TextSecondary
                                    },
                                    modifier = Modifier.size(18.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = artist.name,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextPrimary,
                                        fontWeight = if (isSelected || isSuggested) FontWeight.Bold else FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = buildString {
                                            append(artist.artistCode ?: artist.id)
                                            if (isSuggested) append(" • Suggested match")
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isSuggested) WarningAccent else TextMuted
                                    )
                                }
                                if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Rounded.CheckCircle,
                                        contentDescription = "Selected",
                                        tint = MintAccent,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val matched = selectedArtist ?: existingArtists.singleOrNull {
                        it.name.equals(artistText.trim(), ignoreCase = true)
                    }
                    onSave(titleText.trim(), artistText.trim(), matched)
                },
                enabled = titleText.trim().isNotBlank() && artistText.trim().isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = MintAccent, contentColor = OnMint),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("btn_bulk_edit_save_approve")
            ) {
                Text("Save & Approve", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Text("Cancel", color = TextSecondary)
            }
        }
    )
}
