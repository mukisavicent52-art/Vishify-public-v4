package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.FavoriteLocalTrack
import com.example.data.model.LocalSyncStatus
import com.example.data.model.Track
import com.example.ui.components.EmptyGlassState
import com.example.ui.components.GlassCard
import com.example.ui.components.TrackArtwork
import com.example.ui.components.formatBytes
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
import com.example.viewmodel.LocalSyncProgressState

internal enum class LocalSyncFilter(val label: String) {
    ALL("All"),
    FAVORITES("Favorites"),
    SYNCED("Cloud Synced")
}

internal fun LazyListScope.localSyncTabContent(
    favoriteLocalTracks: List<FavoriteLocalTrack>,
    filteredLocalTracks: List<FavoriteLocalTrack>,
    localSyncProgress: LocalSyncProgressState,
    searchQuery: String,
    activeFilter: LocalSyncFilter,
    downloadedIds: Set<String>,
    playingTrackId: String?,
    onSearchQueryChange: (String) -> Unit,
    onFilterChange: (LocalSyncFilter) -> Unit,
    onPickLocalAudio: () -> Unit,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onPlayAllFavorites: (List<Track>) -> Unit,
    onToggleFavorite: (FavoriteLocalTrack) -> Unit,
    onAddToPlaylist: (Track) -> Unit,
    onDownloadTrack: (Track) -> Unit,
    onEditMetadata: (FavoriteLocalTrack) -> Unit,
    onRemoveLocalTrack: (FavoriteLocalTrack) -> Unit,
    onTrackUnavailable: (String) -> Unit
) {
    val syncedCount = favoriteLocalTracks.count { it.parsedSyncStatus == LocalSyncStatus.SYNCED }
    val favCount = favoriteLocalTracks.count { it.favorite }
    val playableTracks = favoriteLocalTracks.filter { it.isPlayableFromCloud }.map { it.toTrack() }

    item {
        GlassCard(cornerRadius = 18.dp) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.local_sync_header_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = stringResource(R.string.local_sync_header_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Icon(
                        imageVector = Icons.Rounded.CloudSync,
                        contentDescription = null,
                        tint = MintAccent,
                        modifier = Modifier.size(28.dp)
                    )
                }

                Text(
                    text = "$syncedCount synced in Firestore • $favCount favorites",
                    style = MaterialTheme.typography.labelMedium,
                    color = MintAccent,
                    fontWeight = FontWeight.SemiBold
                )

                if (localSyncProgress.isSyncing) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        LinearProgressIndicator(
                            progress = { localSyncProgress.progress.coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("local_sync_progress_bar"),
                            color = MintAccent,
                            trackColor = GlassStroke
                        )
                        Text(
                            text = localSyncProgress.statusText,
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onPickLocalAudio,
                        enabled = !localSyncProgress.isSyncing,
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MintAccent,
                            contentColor = OnMint
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("local_sync_pick_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AudioFile,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.local_sync_pick_button),
                            fontWeight = FontWeight.Bold
                        )
                    }
                    if (playableTracks.isNotEmpty()) {
                        OutlinedButton(
                            onClick = { onPlayAllFavorites(playableTracks) },
                            shape = CircleShape,
                            border = BorderStroke(1.dp, PurpleAccent),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("local_sync_play_all_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                tint = PurpleAccent,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("Play All", color = PurpleAccent)
                        }
                    }
                }
            }
        }
    }

    if (favoriteLocalTracks.isNotEmpty()) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = onSearchQueryChange,
                    placeholder = { Text("Search synced local tracks or device...", color = TextMuted) },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = MintAccent) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(
                                onClick = { onSearchQueryChange("") },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Rounded.Clear, contentDescription = "Clear search", tint = TextSecondary)
                            }
                        }
                    },
                    singleLine = true,
                    shape = CircleShape,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MintAccent,
                        unfocusedBorderColor = GlassStroke,
                        focusedContainerColor = BgSecondary.copy(alpha = 0.85f),
                        unfocusedContainerColor = BgSecondary.copy(alpha = 0.65f),
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("local_sync_search_input")
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LocalSyncFilter.entries.forEach { filter ->
                        val selected = activeFilter == filter
                        FilterChip(
                            selected = selected,
                            onClick = { onFilterChange(filter) },
                            label = { Text(filter.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MintAccent.copy(alpha = 0.2f),
                                selectedLabelColor = MintAccent,
                                labelColor = TextSecondary
                            ),
                            modifier = Modifier.testTag("local_sync_filter_${filter.name.lowercase()}")
                        )
                    }
                }
            }
        }
    }

    if (favoriteLocalTracks.isEmpty()) {
        item {
            EmptyGlassState(
                icon = Icons.Rounded.CloudSync,
                title = stringResource(R.string.local_sync_empty_title),
                subtitle = stringResource(R.string.local_sync_empty_subtitle),
                actionLabel = stringResource(R.string.local_sync_pick_button),
                onAction = onPickLocalAudio
            )
        }
    } else if (filteredLocalTracks.isEmpty()) {
        item {
            EmptyGlassState(
                icon = Icons.Rounded.SearchOff,
                title = "No matching synced tracks",
                subtitle = "Try clearing your search or switching the filter chip above."
            )
        }
    } else {
        items(filteredLocalTracks, key = { "local_sync_${it.effectiveId}" }) { itemTrack ->
            val trackModel = itemTrack.toTrack()
            val isDownloaded = itemTrack.effectiveId in downloadedIds
            val isPlaying = playingTrackId == itemTrack.effectiveId
            val syncBadgeColor = when (itemTrack.parsedSyncStatus) {
                LocalSyncStatus.SYNCED -> MintAccent
                LocalSyncStatus.SYNCING, LocalSyncStatus.LOCAL_ONLY -> WarningAccent
                LocalSyncStatus.SYNC_ERROR -> ErrorAccent
            }

            GlassCard(
                cornerRadius = 16.dp,
                onClick = {
                    if (itemTrack.isPlayableFromCloud) {
                        onPlayTrack(trackModel, playableTracks)
                    } else {
                        onTrackUnavailable("\"${itemTrack.title}\" is still syncing or missing a cloud audio source.")
                    }
                }
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TrackArtwork(
                            coverUrl = itemTrack.coverUrl,
                            contentDescription = itemTrack.title,
                            modifier = Modifier.size(52.dp),
                            cornerRadius = 12.dp
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = itemTrack.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = if (isPlaying) MintAccent else TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = buildString {
                                    append(itemTrack.artistName)
                                    if (!itemTrack.album.isNullOrBlank()) {
                                        append(" • ")
                                        append(itemTrack.album)
                                    }
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.padding(top = 2.dp)
                            ) {
                                Surface(
                                    color = syncBadgeColor.copy(alpha = 0.14f),
                                    shape = CircleShape,
                                    border = BorderStroke(1.dp, syncBadgeColor.copy(alpha = 0.4f))
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.CloudDone,
                                            contentDescription = null,
                                            tint = syncBadgeColor,
                                            modifier = Modifier.size(12.dp)
                                        )
                                        Text(
                                            text = buildString {
                                                append(
                                                    when (itemTrack.parsedSyncStatus) {
                                                        LocalSyncStatus.SYNCED -> "Synced"
                                                        LocalSyncStatus.SYNCING -> "Syncing"
                                                        LocalSyncStatus.LOCAL_ONLY -> "Local Only"
                                                        LocalSyncStatus.SYNC_ERROR -> "Sync Error"
                                                    }
                                                )
                                                itemTrack.deviceName?.takeIf { it.isNotBlank() }?.let {
                                                    append(" • ")
                                                    append(it)
                                                }
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = syncBadgeColor,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                Text(
                                    text = buildString {
                                        if (!itemTrack.audioFormat.isNullOrBlank()) {
                                            append(itemTrack.audioFormat.uppercase())
                                            append(" • ")
                                        }
                                        append(formatBytes(itemTrack.fileSizeBytes))
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextMuted
                                )
                            }
                        }
                        IconButton(
                            onClick = { onToggleFavorite(itemTrack) },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("local_sync_fav_${itemTrack.effectiveId}")
                        ) {
                            Icon(
                                imageVector = if (itemTrack.favorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                contentDescription = if (itemTrack.favorite) "Unfavorite local track" else "Favorite local track",
                                tint = if (itemTrack.favorite) MintAccent else TextSecondary
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            IconButton(
                                onClick = {
                                    if (itemTrack.isPlayableFromCloud) {
                                        onPlayTrack(trackModel, playableTracks)
                                    } else {
                                        onTrackUnavailable("\"${itemTrack.title}\" is not synced to cloud audio yet.")
                                    }
                                },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("local_sync_play_${itemTrack.effectiveId}")
                            ) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = "Play synced local track", tint = MintAccent)
                            }
                            IconButton(
                                onClick = { onAddToPlaylist(trackModel) },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("local_sync_playlist_${itemTrack.effectiveId}")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.PlaylistAdd,
                                    contentDescription = "Add synced local track to playlist",
                                    tint = PurpleAccent
                                )
                            }
                            if (itemTrack.isPlayableFromCloud) {
                                IconButton(
                                    onClick = { onDownloadTrack(trackModel) },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("local_sync_download_${itemTrack.effectiveId}")
                                ) {
                                    Icon(
                                        imageVector = if (isDownloaded) Icons.Rounded.CheckCircle else Icons.Rounded.Download,
                                        contentDescription = if (isDownloaded) "Saved offline" else "Download synced track offline",
                                        tint = if (isDownloaded) MintAccent else TextSecondary
                                    )
                                }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            IconButton(
                                onClick = { onEditMetadata(itemTrack) },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("local_sync_edit_${itemTrack.effectiveId}")
                            ) {
                                Icon(Icons.Rounded.Edit, contentDescription = "Edit synced track details", tint = TextSecondary)
                            }
                            IconButton(
                                onClick = { onRemoveLocalTrack(itemTrack) },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("local_sync_delete_${itemTrack.effectiveId}")
                            ) {
                                Icon(Icons.Rounded.Delete, contentDescription = "Remove synced local track", tint = ErrorAccent)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun EditLocalSyncTrackDialog(
    track: FavoriteLocalTrack,
    onDismiss: () -> Unit,
    onSave: (title: String, artistName: String, album: String?, genre: String) -> Unit
) {
    var title by remember(track.effectiveId) { mutableStateOf(track.title) }
    var artist by remember(track.effectiveId) { mutableStateOf(track.artistName) }
    var album by remember(track.effectiveId) { mutableStateOf(track.album.orEmpty()) }
    var genre by remember(track.effectiveId) { mutableStateOf(track.genre) }
    var errorMsg by remember(track.effectiveId) { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = BgSecondary,
        titleContentColor = TextPrimary,
        icon = { Icon(Icons.Rounded.Edit, contentDescription = null, tint = MintAccent) },
        title = { Text("Edit Synced Track") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = {
                        title = it.take(120)
                        errorMsg = null
                    },
                    label = { Text("Track title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = artist,
                    onValueChange = {
                        artist = it.take(100)
                        errorMsg = null
                    },
                    label = { Text("Artist name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = album,
                    onValueChange = { album = it.take(120) },
                    label = { Text("Album (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = genre,
                    onValueChange = { genre = it.take(60) },
                    label = { Text("Genre") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                errorMsg?.let {
                    Text(it, style = MaterialTheme.typography.labelSmall, color = ErrorAccent)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanTitle = title.trim()
                    val cleanArtist = artist.trim()
                    if (cleanTitle.isEmpty() || cleanArtist.isEmpty()) {
                        errorMsg = "Title and artist name are required."
                    } else {
                        onSave(
                            cleanTitle,
                            cleanArtist,
                            album.trim().takeIf { it.isNotEmpty() },
                            genre.trim().ifEmpty { "Local Favorite" }
                        )
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = MintAccent, contentColor = OnMint)
            ) {
                Text("Sync Update", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = TextSecondary)
            }
        }
    )
}
