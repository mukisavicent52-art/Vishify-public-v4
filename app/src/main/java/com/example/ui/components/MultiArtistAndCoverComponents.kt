package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.coverfinder.CoverMatchConfidence
import com.example.data.coverfinder.CoverSearchCandidate
import com.example.data.coverfinder.CoverSearchResult
import com.example.data.model.Artist
import com.example.data.model.ArtistRole
import com.example.data.model.TrackArtistCredit
import com.example.data.model.TrackArtistFormatter
import com.example.ui.theme.BgElevated
import com.example.ui.theme.BgSecondary
import com.example.ui.theme.ErrorAccent
import com.example.ui.theme.GlassStroke
import com.example.ui.theme.MintAccent
import com.example.ui.theme.OnMint
import com.example.ui.theme.PurpleAccent
import com.example.ui.theme.TealAccent
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarningAccent

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MultiArtistSelectorCard(
    allArtists: List<Artist>,
    selectedCredits: List<TrackArtistCredit>,
    onCreditsChanged: (List<TrackArtistCredit>) -> Unit,
    enabled: Boolean = true,
    modifier: Modifier = Modifier
) {
    var searchQuery by remember { mutableStateOf("") }
    var showPicker by remember { mutableStateOf(false) }
    var roleError by remember { mutableStateOf<String?>(null) }

    val selectedIds = remember(selectedCredits) {
        selectedCredits.map { it.artistId }.toSet()
    }
    val filteredArtists = remember(allArtists, searchQuery, selectedIds) {
        val q = searchQuery.trim().lowercase()
        allArtists
            .sortedBy { it.name.lowercase() }
            .filter { artist ->
                q.isEmpty() ||
                    artist.name.lowercase().contains(q) ||
                    artist.artistCode.orEmpty().lowercase().contains(q)
            }
            .take(20)
    }

    GlassCard(cornerRadius = 14.dp, modifier = modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "Artists & Collaborations *",
                        style = MaterialTheme.typography.labelLarge,
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                    val summary = if (selectedCredits.isEmpty()) {
                        "Select 1 primary artist + optional featured/collaborators"
                    } else {
                        "Preview: ${TrackArtistFormatter.formatDisplayNames(selectedCredits)}"
                    }
                    Text(
                        text = summary,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (selectedCredits.isEmpty()) TextMuted else MintAccent,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                OutlinedButton(
                    onClick = { showPicker = !showPicker },
                    enabled = enabled,
                    shape = CircleShape,
                    border = BorderStroke(1.dp, TealAccent.copy(alpha = 0.7f)),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("btn_toggle_multi_artist_picker")
                ) {
                    Icon(Icons.Rounded.PersonAdd, contentDescription = null, tint = MintAccent, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(if (showPicker) "Done" else "Select", color = MintAccent)
                }
            }

            if (selectedCredits.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    selectedCredits.forEach { credit ->
                        val artistObj = allArtists.firstOrNull { it.id == credit.artistId }
                        val roleColor = when (credit.parsedRole) {
                            ArtistRole.PRIMARY -> MintAccent
                            ArtistRole.FEATURED -> PurpleAccent
                            ArtistRole.COLLABORATOR -> TealAccent
                        }
                        Surface(
                            color = BgElevated,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, roleColor.copy(alpha = 0.55f))
                        ) {
                            Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    ArtistCircleAvatar(
                                        imageUrl = artistObj?.imageUrl,
                                        contentDescription = credit.artistName,
                                        modifier = Modifier.size(22.dp),
                                        borderColor = roleColor,
                                        borderWidth = 1.dp
                                    )
                                    Text(
                                        text = credit.artistName,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = TextPrimary,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1
                                    )
                                    if (enabled) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = "Remove ${credit.artistName}",
                                            tint = TextSecondary,
                                            modifier = Modifier
                                                .size(18.dp)
                                                .clip(CircleShape)
                                                .clickable {
                                                    if (credit.isPrimary && selectedCredits.size > 1) {
                                                        roleError = "Assign another Primary Artist before removing ${credit.artistName}."
                                                    } else {
                                                        roleError = null
                                                        onCreditsChanged(
                                                            TrackArtistFormatter.normalizeCredits(
                                                                selectedCredits.filterNot { it.artistId == credit.artistId }
                                                            )
                                                        )
                                                    }
                                                }
                                        )
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    ArtistRole.entries.forEach { role ->
                                        val isCurrent = credit.parsedRole == role
                                        val shortLabel = when (role) {
                                            ArtistRole.PRIMARY -> "Primary"
                                            ArtistRole.FEATURED -> "Feat."
                                            ArtistRole.COLLABORATOR -> "Collab"
                                        }
                                        Surface(
                                            color = if (isCurrent) roleColor else BgSecondary,
                                            shape = CircleShape,
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .clickable(enabled = enabled) {
                                                    roleError = null
                                                    onCreditsChanged(
                                                        TrackArtistFormatter.changeArtistRole(
                                                            selectedCredits,
                                                            credit.artistId,
                                                            role
                                                        )
                                                    )
                                                }
                                        ) {
                                            Text(
                                                text = shortLabel,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (isCurrent) OnMint else TextSecondary,
                                                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            roleError?.let {
                Text(it, style = MaterialTheme.typography.labelSmall, color = WarningAccent)
            }

            if (showPicker) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    label = { Text("Search existing artists") },
                    leadingIcon = { Icon(Icons.Rounded.Search, null, tint = MintAccent) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("input_multi_artist_search")
                )
                if (filteredArtists.isEmpty()) {
                    Text(
                        text = if (allArtists.isEmpty()) "No artists found in database. Create artists first." else "No matching artists.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted
                    )
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 200.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        filteredArtists.forEach { artist ->
                            val isSelected = artist.id in selectedIds
                            Surface(
                                color = if (isSelected) MintAccent.copy(alpha = 0.14f) else BgElevated,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(
                                    1.dp,
                                    if (isSelected) MintAccent.copy(alpha = 0.6f) else GlassStroke
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable(enabled = enabled) {
                                        roleError = null
                                        if (isSelected) {
                                            val existing = selectedCredits.firstOrNull { it.artistId == artist.id }
                                            if (existing?.isPrimary == true && selectedCredits.size > 1) {
                                                roleError = "Assign another Primary Artist before removing ${artist.name}."
                                            } else {
                                                onCreditsChanged(
                                                    TrackArtistFormatter.normalizeCredits(
                                                        selectedCredits.filterNot { it.artistId == artist.id }
                                                    )
                                                )
                                            }
                                        } else {
                                            val assignedRole = if (selectedCredits.isEmpty()) {
                                                ArtistRole.PRIMARY
                                            } else {
                                                ArtistRole.FEATURED
                                            }
                                            onCreditsChanged(
                                                TrackArtistFormatter.normalizeCredits(
                                                    selectedCredits + TrackArtistCredit(
                                                        artistId = artist.id,
                                                        artistName = artist.name,
                                                        artistRole = assignedRole.value,
                                                        displayOrder = selectedCredits.size,
                                                        artistCode = artist.artistCode
                                                    )
                                                )
                                            )
                                        }
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    ArtistCircleAvatar(
                                        imageUrl = artist.imageUrl,
                                        contentDescription = artist.name,
                                        modifier = Modifier.size(30.dp)
                                    )
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            text = artist.name,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = TextPrimary,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        artist.artistCode?.takeIf { it.isNotBlank() }?.let {
                                            Text(it, style = MaterialTheme.typography.labelSmall, color = TextMuted)
                                        }
                                    }
                                    Icon(
                                        imageVector = if (isSelected) Icons.Rounded.CheckCircle else Icons.Rounded.PersonAdd,
                                        contentDescription = if (isSelected) "Selected" else "Add artist",
                                        tint = if (isSelected) MintAccent else TextSecondary,
                                        modifier = Modifier.size(20.dp)
                                    )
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
fun AutoCoverFinderDialog(
    songTitle: String,
    artistLabel: String,
    isSearching: Boolean,
    isUploading: Boolean,
    searchResult: CoverSearchResult?,
    errorMessage: String?,
    onRetry: () -> Unit,
    onApprove: (CoverSearchCandidate) -> Unit,
    onReject: () -> Unit,
    onDismiss: () -> Unit
) {
    var selectedCandidate by remember(searchResult) {
        mutableStateOf(
            (searchResult as? CoverSearchResult.Success)?.candidates?.firstOrNull()
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = BgSecondary,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = MintAccent)
                Column(Modifier.weight(1f)) {
                    Text("Automatic Cover Finder", style = MaterialTheme.typography.titleMedium, color = TextPrimary, fontWeight = FontWeight.Bold)
                    Text("$songTitle • $artistLabel", style = MaterialTheme.typography.labelSmall, color = TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                when {
                    isSearching -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 24.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(color = MintAccent, modifier = Modifier.size(24.dp), strokeWidth = 2.5.dp)
                            Spacer(Modifier.width(12.dp))
                            Text("Searching iTunes, MusicBrainz & Cover Art Archive...", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        }
                    }
                    searchResult is CoverSearchResult.Failure -> {
                        Surface(
                            color = ErrorAccent.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, ErrorAccent.copy(alpha = 0.5f))
                        ) {
                            Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = ErrorAccent)
                                Text(searchResult.message, style = MaterialTheme.typography.bodySmall, color = TextPrimary)
                            }
                        }
                    }
                    searchResult is CoverSearchResult.Success -> {
                        if (searchResult.candidates.isEmpty()) {
                            Text(
                                text = "No matching official artwork found. Try refining the song title or album name, or pick an image manually.",
                                style = MaterialTheme.typography.bodySmall,
                                color = WarningAccent
                            )
                        } else {
                            selectedCandidate?.let { active ->
                                val badgeColor = when (active.confidence) {
                                    CoverMatchConfidence.HIGH -> MintAccent
                                    CoverMatchConfidence.UNCERTAIN -> WarningAccent
                                    CoverMatchConfidence.LOW -> ErrorAccent
                                }
                                Surface(
                                    color = BgElevated,
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.65f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        AsyncImage(
                                            model = active.artworkUrl,
                                            contentDescription = "Preview cover for ${active.title}",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .aspectRatio(1f)
                                                .clip(RoundedCornerShape(10.dp))
                                                .border(1.dp, GlassStroke, RoundedCornerShape(10.dp))
                                        )
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = active.provider.displayName,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = TealAccent,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Surface(
                                                color = badgeColor.copy(alpha = 0.16f),
                                                shape = CircleShape
                                            ) {
                                                Text(
                                                    text = "${active.confidence.label} (${active.confidenceScore}%)",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = badgeColor,
                                                    fontWeight = FontWeight.Bold,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                        Text(
                                            text = "${active.title} — ${active.artistName}",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = TextPrimary,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (active.albumName.isNotBlank()) {
                                            Text(
                                                text = "Album: ${active.albumName}${active.releaseYear?.let { " ($it)" }.orEmpty()}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = TextSecondary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Text(
                                            text = active.attribution,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = TextMuted,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }

                            if (searchResult.candidates.size > 1) {
                                Text("Other Matches (${searchResult.candidates.size})", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    searchResult.candidates.forEach { cand ->
                                        val isChosen = selectedCandidate?.id == cand.id
                                        Box(
                                            modifier = Modifier
                                                .size(64.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .border(
                                                    width = if (isChosen) 2.dp else 1.dp,
                                                    color = if (isChosen) MintAccent else GlassStroke,
                                                    shape = RoundedCornerShape(10.dp)
                                                )
                                                .clickable { selectedCandidate = cand }
                                        ) {
                                            AsyncImage(
                                                model = cand.thumbnailUrl,
                                                contentDescription = cand.title,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                            if (isChosen) {
                                                Icon(
                                                    imageVector = Icons.Rounded.CheckCircle,
                                                    contentDescription = "Selected",
                                                    tint = MintAccent,
                                                    modifier = Modifier
                                                        .align(Alignment.TopEnd)
                                                        .padding(3.dp)
                                                        .size(16.dp)
                                                        .background(BgSecondary, CircleShape)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (searchResult.warnings.isNotEmpty()) {
                            Text(
                                text = searchResult.warnings.joinToString(" • "),
                                style = MaterialTheme.typography.labelSmall,
                                color = WarningAccent
                            )
                        }
                    }
                    else -> Unit
                }

                errorMessage?.let {
                    Text(it, style = MaterialTheme.typography.labelSmall, color = ErrorAccent)
                }
                if (isUploading) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CircularProgressIndicator(color = MintAccent, modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Text("Validating & caching approved cover via Cloudinary...", style = MaterialTheme.typography.labelSmall, color = MintAccent)
                    }
                }
            }
        },
        confirmButton = {
            val active = selectedCandidate
            Button(
                onClick = { if (active != null) onApprove(active) },
                enabled = active != null && !isSearching && !isUploading,
                colors = ButtonDefaults.buttonColors(containerColor = MintAccent, contentColor = OnMint),
                modifier = Modifier.testTag("btn_approve_found_cover")
            ) {
                Icon(Icons.Rounded.CloudDone, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Approve Cover", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TextButton(onClick = onRetry, enabled = !isSearching && !isUploading) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, tint = TealAccent, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(2.dp))
                    Text("Retry", color = TealAccent)
                }
                TextButton(onClick = onReject, enabled = !isUploading) {
                    Text("Reject", color = TextSecondary)
                }
            }
        }
    )
}
