package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.example.ads.RewardedAdState
import com.example.notifications.VishifyPushManager
import kotlin.math.roundToInt
import com.example.data.model.Announcement
import com.example.data.model.Artist
import com.example.data.model.EqualizerPreset
import com.example.data.model.Playlist
import com.example.data.model.Track
import com.example.data.model.TrackFileNaming
import com.example.data.model.TrackStatus
import com.example.data.model.UserNotification
import com.example.data.model.UserSettings
import com.example.player.EqualizerUiState
import com.example.player.PlaybackState
import com.example.player.SleepTimerPresets
import com.example.ui.components.ArtistCircleAvatar
import com.example.ui.components.DeletePlaylistDialog
import com.example.ui.components.DynamicSyncedLyricsCard
import com.example.ui.components.EmptyGlassState
import com.example.ui.components.EqualizerBottomSheet
import com.example.ui.components.GlassCard
import com.example.ui.components.PlayNowGradientButton
import com.example.ui.components.PlaybackSettingsBottomSheet
import com.example.ui.components.RenamePlaylistDialog
import com.example.ui.components.SleepTimerBottomSheet
import com.example.ui.components.TrackArtwork
import com.example.ui.components.TrackRowItem
import com.example.ui.components.formatDuration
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

@Composable
fun DetailTopBar(title: String, onBack: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = TextPrimary)
        }
        Spacer(Modifier.width(4.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.headlineMedium,
            color = TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun PlaylistDetailScreen(
    playlist: Playlist?,
    allTracks: List<Track>,
    currentUserId: String,
    likedTrackIds: Set<String>,
    downloadedTrackIds: Set<String>,
    playingTrackId: String?,
    onBack: () -> Unit,
    onPlayTracks: (List<Track>, Boolean) -> Unit,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onToggleLike: (Track) -> Unit,
    onRemoveTrackFromPlaylist: (Playlist, String) -> Unit,
    onAddToQueue: (Track) -> Unit,
    onAddToPlaylist: (Track) -> Unit = {},
    onDownloadTrack: (Track) -> Unit,
    onOpenTrackDetails: (Track) -> Unit,
    isAdminUser: Boolean = false,
    onReorderTracks: (Playlist, List<String>, List<Track>) -> Unit = { _, _, _ -> },
    onRenamePlaylist: ((String, String) -> Unit)? = null,
    onDeletePlaylist: ((String) -> Unit)? = null,
    bottomContentPadding: Dp = 24.dp
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    var showRenameDialog by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    Column(modifier = Modifier.fillMaxSize()) {
        DetailTopBar(playlist?.name ?: "Playlist", onBack)
        if (playlist == null) {
            Box(Modifier.fillMaxSize().padding(16.dp)) {
                EmptyGlassState(
                    icon = Icons.AutoMirrored.Rounded.QueueMusic,
                    title = "Playlist unavailable",
                    subtitle = "This playlist may have been deleted."
                )
            }
            return@Column
        }

        val resolvedTracks = remember(playlist.trackIds, allTracks) {
            playlist.trackIds.mapNotNull { id -> allTracks.firstOrNull { it.id == id } }
        }
        val canEditPlaylist = playlist.canUserEdit(currentUserId, isAdminUser)
        val localOrderedTracks = remember { mutableStateListOf<Track>() }
        var draggedTrackId by remember { mutableStateOf<String?>(null) }
        var dragOffsetY by remember { mutableFloatStateOf(0f) }
        var estimatedItemHeightPx by remember { mutableFloatStateOf(with(density) { 126.dp.toPx() }) }

        LaunchedEffect(resolvedTracks, draggedTrackId) {
            if (draggedTrackId == null) {
                localOrderedTracks.clear()
                localOrderedTracks.addAll(resolvedTracks)
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = bottomContentPadding),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                GlassCard(cornerRadius = 22.dp) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TrackArtwork(
                                coverUrl = playlist.coverUrl ?: localOrderedTracks.firstOrNull()?.coverUrl,
                                contentDescription = playlist.name,
                                modifier = Modifier.size(92.dp),
                                cornerRadius = 18.dp
                            )
                            Spacer(Modifier.width(16.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(playlist.name, style = MaterialTheme.typography.headlineMedium, color = TextPrimary)
                                Text("By ${playlist.ownerName}", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                                Text(
                                    "${localOrderedTracks.size} tracks • ${playlist.visibility.replaceFirstChar { it.uppercase() }}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MintAccent
                                )
                                if (playlist.isOfficialAdminPlaylist) {
                                    Spacer(Modifier.height(4.dp))
                                    Surface(
                                        color = PurpleAccent.copy(alpha = 0.16f),
                                        shape = CircleShape,
                                        border = BorderStroke(1.dp, PurpleAccent.copy(alpha = 0.55f))
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(Icons.Rounded.Lock, contentDescription = null, tint = PurpleAccent, modifier = Modifier.size(12.dp))
                                            Text(
                                                text = if (isAdminUser) "Official Admin Playlist (Editable by Admin)" else "Official Vishify Playlist",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = PurpleAccent
                                            )
                                        }
                                    }
                                }
                                if (playlist.description.isNotBlank()) {
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        playlist.description,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = TextSecondary,
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(14.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            PlayNowGradientButton(
                                text = "Play All",
                                onClick = { if (localOrderedTracks.isNotEmpty()) onPlayTracks(localOrderedTracks.toList(), false) }
                            )
                            OutlinedButton(
                                onClick = { if (localOrderedTracks.isNotEmpty()) onPlayTracks(localOrderedTracks.toList(), true) },
                                shape = CircleShape,
                                border = BorderStroke(1.dp, PurpleAccent)
                            ) {
                                Icon(Icons.Rounded.Shuffle, null, tint = PurpleAccent, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Shuffle", color = PurpleAccent)
                            }
                            IconButton(
                                onClick = {
                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, "Listen to \"${playlist.name}\" on Vishify UG!")
                                    }
                                    context.startActivity(Intent.createChooser(shareIntent, "Share Playlist"))
                                },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Rounded.Share, contentDescription = "Share", tint = TextPrimary)
                            }
                            if (canEditPlaylist && onRenamePlaylist != null) {
                                IconButton(
                                    onClick = { showRenameDialog = true },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("playlist_detail_rename_button")
                                ) {
                                    Icon(Icons.Rounded.Edit, contentDescription = "Rename playlist", tint = TextSecondary)
                                }
                            }
                            if (canEditPlaylist && onDeletePlaylist != null) {
                                IconButton(
                                    onClick = { showDeleteDialog = true },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("playlist_detail_delete_button")
                                ) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "Delete playlist", tint = ErrorAccent)
                                }
                            }
                        }
                    }
                }
            }

            if (canEditPlaylist && localOrderedTracks.size > 1) {
                item {
                    Surface(
                        color = PurpleAccent.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, PurpleAccent.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.DragHandle, contentDescription = null, tint = PurpleAccent, modifier = Modifier.size(18.dp))
                            Text(
                                text = "Hold & drag any song (or use arrows) to reorder your playlist",
                                style = MaterialTheme.typography.labelMedium,
                                color = TextSecondary
                            )
                        }
                    }
                }
            }

            if (localOrderedTracks.isEmpty()) {
                item {
                    EmptyGlassState(
                        icon = Icons.AutoMirrored.Rounded.QueueMusic,
                        title = "Playlist is empty",
                        subtitle = "Use the playlist button on any track in Home or Search to add songs here."
                    )
                }
            } else {
                itemsIndexed(localOrderedTracks, key = { _, track -> "pl_track_${track.id}" }) { idx, track ->
                    val isDragged = draggedTrackId == track.id
                    val swapThresholdPx = estimatedItemHeightPx * 0.52f
                    Column(
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .animateItem()
                            .zIndex(if (isDragged) 10f else 0f)
                            .graphicsLayer {
                                translationY = if (isDragged) dragOffsetY else 0f
                                scaleX = if (isDragged) 1.02f else 1f
                                scaleY = if (isDragged) 1.02f else 1f
                            }
                            .onGloballyPositioned { coords ->
                                val h = coords.size.height.toFloat()
                                if (h > 80f) estimatedItemHeightPx = h
                            }
                            .then(
                                if (canEditPlaylist && localOrderedTracks.size > 1) {
                                    Modifier.pointerInput(playlist.id, track.id, canEditPlaylist) {
                                        detectDragGesturesAfterLongPress(
                                            onDragStart = {
                                                draggedTrackId = track.id
                                                dragOffsetY = 0f
                                            },
                                            onDragEnd = {
                                                draggedTrackId = null
                                                dragOffsetY = 0f
                                                onReorderTracks(
                                                    playlist,
                                                    localOrderedTracks.map { it.id },
                                                    localOrderedTracks.toList()
                                                )
                                            },
                                            onDragCancel = {
                                                draggedTrackId = null
                                                dragOffsetY = 0f
                                            },
                                            onDrag = { change, dragAmount ->
                                                change.consume()
                                                dragOffsetY += dragAmount.y
                                                val currentIdx = localOrderedTracks.indexOfFirst { it.id == track.id }
                                                if (currentIdx >= 0) {
                                                    if (dragOffsetY > swapThresholdPx && currentIdx < localOrderedTracks.lastIndex) {
                                                        val moved = localOrderedTracks.removeAt(currentIdx)
                                                        localOrderedTracks.add(currentIdx + 1, moved)
                                                        dragOffsetY -= estimatedItemHeightPx
                                                    } else if (dragOffsetY < -swapThresholdPx && currentIdx > 0) {
                                                        val moved = localOrderedTracks.removeAt(currentIdx)
                                                        localOrderedTracks.add(currentIdx - 1, moved)
                                                        dragOffsetY += estimatedItemHeightPx
                                                    }
                                                }
                                            }
                                        )
                                    }
                                } else {
                                    Modifier
                                }
                            )
                            .then(
                                if (isDragged) {
                                    Modifier.border(1.5.dp, MintAccent, RoundedCornerShape(18.dp))
                                } else {
                                    Modifier
                                }
                            )
                    ) {
                        TrackRowItem(
                            track = track,
                            isLiked = track.id in likedTrackIds,
                            isPlayingCurrent = track.id == playingTrackId,
                            isDownloaded = track.id in downloadedTrackIds,
                            canDownload = track.audioUrl.isNotBlank() &&
                                (track.downloadable || (currentUserId.isNotBlank() && track.uploaderId == currentUserId)),
                            onPlay = { onPlayTrack(track, localOrderedTracks.toList()) },
                            onToggleLike = { onToggleLike(track) },
                            onAddToQueue = { onAddToQueue(track) },
                            onAddToPlaylist = { onAddToPlaylist(track) },
                            onDownloadToApp = { onDownloadTrack(track) },
                            onOpenDetails = { onOpenTrackDetails(track) }
                        )
                        if (canEditPlaylist) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Rounded.DragHandle,
                                        contentDescription = "Drag handle for ${track.title}",
                                        tint = if (isDragged) MintAccent else TextMuted,
                                        modifier = Modifier.padding(start = 6.dp, end = 4.dp).size(18.dp)
                                    )
                                    IconButton(
                                        onClick = {
                                            if (idx > 0) {
                                                val moved = localOrderedTracks.removeAt(idx)
                                                localOrderedTracks.add(idx - 1, moved)
                                                onReorderTracks(
                                                    playlist,
                                                    localOrderedTracks.map { it.id },
                                                    localOrderedTracks.toList()
                                                )
                                            }
                                        },
                                        enabled = idx > 0,
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("playlist_move_up_${track.id}")
                                    ) {
                                        Icon(
                                            Icons.Rounded.KeyboardArrowUp,
                                            contentDescription = "Move up",
                                            tint = if (idx > 0) MintAccent else TextMuted.copy(alpha = 0.4f)
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            if (idx < localOrderedTracks.lastIndex) {
                                                val moved = localOrderedTracks.removeAt(idx)
                                                localOrderedTracks.add(idx + 1, moved)
                                                onReorderTracks(
                                                    playlist,
                                                    localOrderedTracks.map { it.id },
                                                    localOrderedTracks.toList()
                                                )
                                            }
                                        },
                                        enabled = idx < localOrderedTracks.lastIndex,
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("playlist_move_down_${track.id}")
                                    ) {
                                        Icon(
                                            Icons.Rounded.KeyboardArrowDown,
                                            contentDescription = "Move down",
                                            tint = if (idx < localOrderedTracks.lastIndex) MintAccent else TextMuted.copy(alpha = 0.4f)
                                        )
                                    }
                                }
                                TextButton(
                                    onClick = { onRemoveTrackFromPlaylist(playlist, track.id) },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Text("Remove from playlist", color = ErrorAccent, style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showRenameDialog && onRenamePlaylist != null && playlist != null) {
        RenamePlaylistDialog(
            playlist = playlist,
            onDismiss = { showRenameDialog = false },
            onRename = onRenamePlaylist
        )
    }

    if (showDeleteDialog && onDeletePlaylist != null && playlist != null) {
        DeletePlaylistDialog(
            playlist = playlist,
            onDismiss = { showDeleteDialog = false },
            onConfirmDelete = { id ->
                onDeletePlaylist(id)
                onBack()
            }
        )
    }
}

@Composable
fun ArtistDetailScreen(
    artist: Artist?,
    allTracks: List<Track>,
    likedTrackIds: Set<String>,
    downloadedTrackIds: Set<String>,
    playingTrackId: String?,
    onBack: () -> Unit,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onPlayAll: (List<Track>) -> Unit,
    onToggleLike: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    onAddToPlaylist: (Track) -> Unit,
    onDownloadTrack: (Track) -> Unit,
    onOpenTrackDetails: (Track) -> Unit,
    bottomContentPadding: Dp = 24.dp
) {
    Column(modifier = Modifier.fillMaxSize()) {
        DetailTopBar(artist?.name ?: "Artist", onBack)
        if (artist == null) {
            Box(Modifier.fillMaxSize().padding(16.dp)) {
                EmptyGlassState(
                    icon = Icons.Rounded.Person,
                    title = "Artist not found",
                    subtitle = "Return to Home or Search to browse artists."
                )
            }
            return@Column
        }

        val artistTracks = remember(artist, allTracks) {
            allTracks.filter {
                it.includesArtist(artist.id, artist.name)
            }.distinctBy { it.id }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = bottomContentPadding),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                GlassCard(cornerRadius = 22.dp) {
                    Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            ArtistCircleAvatar(
                                imageUrl = artist.imageUrl,
                                contentDescription = artist.name,
                                modifier = Modifier.size(88.dp)
                            )
                            Spacer(Modifier.width(16.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(artist.name, style = MaterialTheme.typography.headlineMedium, color = TextPrimary)
                                Text(artist.primaryGenre, style = MaterialTheme.typography.labelLarge, color = MintAccent)
                                Text("${artistTracks.size} published releases", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                            }
                        }
                        if (artist.biography.isNotBlank()) {
                            Text(artist.biography, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                        }
                        if (artistTracks.isNotEmpty()) {
                            PlayNowGradientButton(
                                text = "Play All Releases",
                                onClick = { onPlayAll(artistTracks) }
                            )
                        }
                    }
                }
            }

            if (artistTracks.isEmpty()) {
                item {
                    EmptyGlassState(
                        icon = Icons.Rounded.Person,
                        title = "No releases yet",
                        subtitle = "Tracks credited to ${artist.name} will appear here."
                    )
                }
            } else {
                items(artistTracks, key = { "art_${it.id}" }) { track ->
                    TrackRowItem(
                        track = track,
                        isLiked = track.id in likedTrackIds,
                        isPlayingCurrent = track.id == playingTrackId,
                        isDownloaded = track.id in downloadedTrackIds,
                        onPlay = { onPlayTrack(track, artistTracks) },
                        onToggleLike = { onToggleLike(track) },
                        onAddToQueue = { onAddToQueue(track) },
                        onAddToPlaylist = { onAddToPlaylist(track) },
                        onDownloadToApp = { onDownloadTrack(track) },
                        onOpenDetails = { onOpenTrackDetails(track) }
                    )
                }
            }
        }
    }
}

@Composable
fun TrackDetailScreen(
    track: Track?,
    isLiked: Boolean,
    isDownloaded: Boolean,
    onBack: () -> Unit,
    onPlay: (Track) -> Unit,
    onToggleLike: (Track) -> Unit,
    onAddToPlaylist: (Track) -> Unit,
    onDownloadToApp: (Track) -> Unit,
    onExportToPhone: (Track) -> Unit,
    onReport: (Track) -> Unit,
    currentUserId: String = "",
    onSaveToCustomFolder: ((Track) -> Unit)? = null,
    playbackState: PlaybackState = PlaybackState(),
    onTogglePlayPause: () -> Unit = {},
    onNext: () -> Unit = {},
    onPrevious: () -> Unit = {},
    onSeekToFraction: (Int) -> Unit = {},
    onOpenLivePlayer: () -> Unit = {},
    settings: UserSettings = UserSettings(),
    equalizerState: EqualizerUiState = EqualizerUiState(),
    onStartSleepTimer: (Int) -> Unit = {},
    onAddSleepTimerMinutes: (Int) -> Unit = {},
    onCancelSleepTimer: () -> Unit = {},
    onSetEqualizerEnabled: (Boolean) -> Unit = {},
    onSelectEqualizerPreset: (EqualizerPreset) -> Unit = {},
    onSetEqualizerBandGain: (Int, Float) -> Unit = { _, _ -> },
    onSetBassBoost: (Int) -> Unit = {},
    onSetCrossfadeDurationSec: (Int) -> Unit = {},
    onSetStreamingQuality: (String) -> Unit = {},
    onSetAutoplay: (Boolean) -> Unit = {},
    onSetGaplessPlayback: (Boolean) -> Unit = {},
    onSetWifiOnly: (Boolean) -> Unit = {},
    onSetDarkModeEnabled: (Boolean) -> Unit = {},
    resolvedLyrics: String? = null,
    isFetchingLyrics: Boolean = false,
    onAutoFetchLyrics: () -> Unit = {},
    onFetchLyrics: () -> Unit = {},
    onSeekToPositionMs: (Long) -> Unit = {},
    onPlayInPlace: ((Track) -> Unit)? = null,
    rewardedDownloadCredits: Int = 0,
    rewardedAdState: RewardedAdState = RewardedAdState.Ready,
    onWatchRewardedAd: () -> Unit = {},
    onRetryRewardedAd: () -> Unit = onWatchRewardedAd,
    bottomContentPadding: Dp = 24.dp
) {
    val context = LocalContext.current
    var showSleepTimerSheet by remember { mutableStateOf(false) }
    var showSettingsSheet by remember { mutableStateOf(false) }
    var showEqualizerSheet by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize()) {
        DetailTopBar("Track Details", onBack)
        if (track == null) {
            Box(Modifier.fillMaxSize().padding(16.dp)) {
                EmptyGlassState(Icons.Rounded.Lyrics, "Track unavailable", "This track is no longer available.")
            }
            return@Column
        }

        val isThisTrackLoaded = playbackState.currentTrack?.id == track.id
        val effectiveDurationMs = if (isThisTrackLoaded && playbackState.durationMs > 0L) {
            playbackState.durationMs
        } else {
            track.durationMs
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = bottomContentPadding),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                GlassCard(cornerRadius = 22.dp) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        TrackArtwork(
                            coverUrl = track.coverUrl,
                            contentDescription = track.title,
                            modifier = Modifier.size(188.dp),
                            cornerRadius = 24.dp
                        )
                        Text(track.title, style = MaterialTheme.typography.headlineMedium, color = TextPrimary)
                        Text(track.artistName, style = MaterialTheme.typography.titleMedium, color = MintAccent)

                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (!track.album.isNullOrBlank()) {
                                item { DetailSongChip(track.album, TextSecondary) }
                            }
                            if (track.genre.isNotBlank()) {
                                item { DetailSongChip(track.genre, PurpleAccent) }
                            }
                            if (effectiveDurationMs > 0L) {
                                item { DetailSongChip(formatDuration(effectiveDurationMs), TextSecondary) }
                            }
                            item {
                                DetailSongChip(
                                    text = if (isDownloaded) "Downloaded" else track.status.replaceFirstChar { it.uppercase() },
                                    tint = if (isDownloaded) MintAccent else TextSecondary
                                )
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            PlayNowGradientButton(
                                text = if (isThisTrackLoaded) "Live Player" else "Play Track",
                                icon = if (isThisTrackLoaded) Icons.Rounded.GraphicEq else Icons.Rounded.PlayArrow,
                                onClick = {
                                    if (isThisTrackLoaded) {
                                        onOpenLivePlayer()
                                    } else {
                                        onPlay(track)
                                    }
                                },
                                modifier = Modifier.testTag("track_detail_live_player_button")
                            )
                            OutlinedButton(
                                onClick = { onToggleLike(track) },
                                shape = CircleShape,
                                border = BorderStroke(1.dp, if (isLiked) MintAccent else GlassStroke)
                            ) {
                                Text(if (isLiked) "Liked" else "Like", color = if (isLiked) MintAccent else TextPrimary)
                            }
                        }
                    }
                }
            }

            if (isThisTrackLoaded) {
                item {
                    GlassCard(
                        cornerRadius = 20.dp,
                        onClick = onOpenLivePlayer
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp)
                                .testTag("track_detail_live_player_card"),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.GraphicEq,
                                        contentDescription = null,
                                        tint = MintAccent,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = if (playbackState.isPlaying) "LIVE PLAYER • PLAYING" else "LIVE PLAYER • PAUSED",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MintAccent,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                TextButton(onClick = onOpenLivePlayer) {
                                    Text("Expand", color = PurpleAccent)
                                }
                            }
                            var isDetailScrubbing by remember(track.id) { mutableStateOf(false) }
                            var detailScrubProgress by remember(track.id) {
                                mutableFloatStateOf(playbackState.seekBarProgress.toFloat().coerceIn(0f, 1000f))
                            }
                            val detailDurationMs = playbackState.durationMs.coerceAtLeast(0L)
                            val detailDisplayedProgress = if (isDetailScrubbing) {
                                detailScrubProgress.coerceIn(0f, 1000f)
                            } else {
                                playbackState.seekBarProgress.toFloat().coerceIn(0f, 1000f)
                            }
                            val detailDisplayedPositionMs = if (isDetailScrubbing && detailDurationMs > 0L) {
                                ((detailDurationMs * detailDisplayedProgress.toLong()) / 1000L).coerceIn(0L, detailDurationMs)
                            } else {
                                playbackState.positionMs.coerceAtLeast(0L)
                            }
                            Slider(
                                value = detailDisplayedProgress,
                                onValueChange = { newVal ->
                                    isDetailScrubbing = true
                                    detailScrubProgress = newVal.coerceIn(0f, 1000f)
                                },
                                onValueChangeFinished = {
                                    val target = detailScrubProgress.roundToInt().coerceIn(0, 1000)
                                    isDetailScrubbing = false
                                    onSeekToFraction(target)
                                },
                                enabled = detailDurationMs > 0L && !playbackState.isPreparing,
                                valueRange = 0f..1000f,
                                colors = SliderDefaults.colors(
                                    thumbColor = MintAccent,
                                    activeTrackColor = MintAccent,
                                    inactiveTrackColor = GlassStroke
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = formatDuration(detailDisplayedPositionMs),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isDetailScrubbing) MintAccent else TextSecondary
                                )
                                val detailRemainingMs = (detailDurationMs - detailDisplayedPositionMs).coerceAtLeast(0L)
                                Text(
                                    text = if (detailDurationMs > 0L) {
                                        "-${formatDuration(detailRemainingMs)} • ${formatDuration(detailDurationMs)}"
                                    } else {
                                        "0:00"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(
                                    onClick = onPrevious,
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(Icons.Rounded.SkipPrevious, contentDescription = "Previous", tint = TextPrimary)
                                }
                                IconButton(
                                    onClick = onTogglePlayPause,
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (playbackState.isPreparing) {
                                            CircularProgressIndicator(
                                                color = MintAccent,
                                                strokeWidth = 2.dp,
                                                modifier = Modifier.size(22.dp)
                                            )
                                        } else {
                                            Icon(
                                                imageVector = if (playbackState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                                contentDescription = if (playbackState.isPlaying) "Pause" else "Play",
                                                tint = MintAccent,
                                                modifier = Modifier.size(30.dp)
                                            )
                                        }
                                    }
                                }
                                IconButton(
                                    onClick = onNext,
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(Icons.Rounded.SkipNext, contentDescription = "Next", tint = TextPrimary)
                                }
                            }
                        }
                    }
                }
            }

            item {
                GlassCard(cornerRadius = 20.dp) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Actions, Downloads & Settings", style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { onAddToPlaylist(track) },
                                shape = CircleShape,
                                border = BorderStroke(1.dp, PurpleAccent),
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("track_detail_add_to_playlist_button")
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, null, tint = PurpleAccent, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Playlist", color = PurpleAccent)
                            }
                            OutlinedButton(
                                onClick = {
                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, "${track.title} by ${track.artistName} on Vishify UG")
                                    }
                                    context.startActivity(Intent.createChooser(shareIntent, "Share Track"))
                                },
                                shape = CircleShape,
                                border = BorderStroke(1.dp, GlassStroke),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.Share, null, tint = TextPrimary, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Share", color = TextPrimary)
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { showSleepTimerSheet = true },
                                shape = CircleShape,
                                border = BorderStroke(
                                    1.dp,
                                    if (playbackState.isSleepTimerActive) MintAccent else GlassStroke
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("track_detail_sleep_timer_button")
                            ) {
                                Icon(
                                    Icons.Rounded.Bedtime,
                                    null,
                                    tint = if (playbackState.isSleepTimerActive) MintAccent else TextSecondary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = if (playbackState.isSleepTimerActive) {
                                        SleepTimerPresets.formatCountdown(playbackState.sleepTimerRemainingMs ?: 0L)
                                    } else {
                                        "Sleep Timer"
                                    },
                                    color = if (playbackState.isSleepTimerActive) MintAccent else TextPrimary
                                )
                            }
                            OutlinedButton(
                                onClick = { showSettingsSheet = true },
                                shape = CircleShape,
                                border = BorderStroke(1.dp, GlassStroke),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("track_detail_settings_button")
                            ) {
                                Icon(Icons.Rounded.Settings, null, tint = TextSecondary, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Settings", color = TextPrimary)
                            }
                        }

                        val canDownload = track.downloadable || (currentUserId.isNotBlank() && track.uploaderId == currentUserId)
                        if (canDownload || isDownloaded) {
                            val hasCredit = rewardedDownloadCredits > 0
                            val isAdBusy = rewardedAdState is RewardedAdState.Loading || rewardedAdState is RewardedAdState.Showing
                            val appName = remember(context) { TrackFileNaming.resolveAppName(context) }
                            val displayFileName = remember(track.id, track.title, track.artistName, track.audioUrl, appName) {
                                val fromLocal = if (track.audioUrl.startsWith("file://") || track.audioUrl.startsWith("/")) {
                                    TrackFileNaming.extractFileNameFromPath(track.audioUrl)
                                } else {
                                    null
                                }
                                fromLocal ?: TrackFileNaming.buildBrandedAudioFileName(
                                    appName = appName,
                                    title = track.title,
                                    artistName = track.artistName,
                                    extension = track.audioFormat?.takeIf { it.isNotBlank() } ?: "mp3"
                                )
                            }
                            if (canDownload && !hasCredit) {
                                Surface(
                                    color = PurpleAccent.copy(alpha = 0.14f),
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.dp, PurpleAccent.copy(alpha = 0.5f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        val detailAdMessage = when (rewardedAdState) {
                                            is RewardedAdState.Loading -> "Loading rewarded video..."
                                            is RewardedAdState.Showing -> "Playing rewarded video — finish watching to earn 1 download."
                                            is RewardedAdState.AdAvailable -> "Rewarded video ready. Watch to unlock 1 track download."
                                            is RewardedAdState.NotAvailable -> rewardedAdState.message
                                            is RewardedAdState.Failed -> rewardedAdState.message
                                            is RewardedAdState.RewardEarned -> "1 download credit unlocked!"
                                            else -> "Watch 1 rewarded video to unlock a single-use download credit."
                                        }
                                        Text(
                                            text = detailAdMessage,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (rewardedAdState is RewardedAdState.Failed) ErrorAccent else TextSecondary
                                        )
                                        val needsRetry = rewardedAdState is RewardedAdState.NotAvailable ||
                                            rewardedAdState is RewardedAdState.Failed
                                        Button(
                                            onClick = if (needsRetry) onRetryRewardedAd else onWatchRewardedAd,
                                            enabled = !isAdBusy,
                                            shape = CircleShape,
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = PurpleAccent,
                                                contentColor = OnMint
                                            ),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .minimumInteractiveComponentSize()
                                                .testTag("track_detail_watch_ad_button")
                                        ) {
                                            if (isAdBusy) {
                                                CircularProgressIndicator(
                                                    color = OnMint,
                                                    strokeWidth = 2.dp,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Spacer(Modifier.width(8.dp))
                                                Text(
                                                    text = if (rewardedAdState is RewardedAdState.Showing) "Watching Video..." else "Loading Ad...",
                                                    fontWeight = FontWeight.Bold
                                                )
                                            } else {
                                                Icon(Icons.Rounded.PlayCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                                                Spacer(Modifier.width(6.dp))
                                                Text(
                                                    text = if (needsRetry) "Try Again" else "Watch Ad & Earn Download",
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                    }
                                }
                            } else if (canDownload && hasCredit) {
                                Text(
                                    text = "$rewardedDownloadCredits download credit${if (rewardedDownloadCredits > 1) "s" else ""} ready • Consumed only on successful download",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MintAccent
                                )
                            }
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Button(
                                    onClick = {
                                        if (hasCredit) onDownloadToApp(track) else onWatchRewardedAd()
                                    },
                                    enabled = !isDownloaded && (hasCredit || !isAdBusy),
                                    shape = CircleShape,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (hasCredit || isDownloaded) MintAccent else PurpleAccent,
                                        contentColor = OnMint,
                                        disabledContainerColor = MintAccent.copy(alpha = 0.16f),
                                        disabledContentColor = MintAccent
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .minimumInteractiveComponentSize()
                                        .testTag("track_detail_download_button")
                                ) {
                                    Icon(
                                        imageVector = when {
                                            isDownloaded -> Icons.Rounded.CheckCircle
                                            hasCredit -> Icons.Rounded.Download
                                            else -> Icons.Rounded.Lock
                                        },
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = when {
                                            isDownloaded -> "Downloaded"
                                            hasCredit -> "Download"
                                            else -> "Unlock Download"
                                        },
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                if (canDownload) {
                                    OutlinedButton(
                                        onClick = {
                                            if (hasCredit) onExportToPhone(track) else onWatchRewardedAd()
                                        },
                                        enabled = hasCredit || !isAdBusy,
                                        shape = CircleShape,
                                        border = BorderStroke(1.dp, if (hasCredit) MintAccent else PurpleAccent.copy(alpha = 0.6f)),
                                        modifier = Modifier
                                            .weight(1f)
                                            .minimumInteractiveComponentSize()
                                    ) {
                                        Icon(
                                            imageVector = if (hasCredit) Icons.Rounded.PhoneAndroid else Icons.Rounded.Lock,
                                            contentDescription = null,
                                            tint = if (hasCredit) MintAccent else PurpleAccent,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            text = if (hasCredit) "Phone Sound" else "Locked",
                                            color = if (hasCredit) MintAccent else PurpleAccent
                                        )
                                    }
                                    if (onSaveToCustomFolder != null) {
                                        IconButton(
                                            onClick = {
                                                if (hasCredit) onSaveToCustomFolder(track) else onWatchRewardedAd()
                                            },
                                            modifier = Modifier.minimumInteractiveComponentSize()
                                        ) {
                                            Icon(
                                                imageVector = if (hasCredit) Icons.Rounded.FolderOpen else Icons.Rounded.Lock,
                                                contentDescription = "Save to custom folder",
                                                tint = if (hasCredit) TextSecondary else PurpleAccent
                                            )
                                        }
                                    }
                                }
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.testTag("track_detail_download_filename")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AudioFile,
                                    contentDescription = null,
                                    tint = MintAccent,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "File: $displayFileName",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        } else {
                            Text(
                                "Offline downloads are restricted by the rights holder for this track.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextMuted
                            )
                        }

                        OutlinedButton(
                            onClick = { onReport(track) },
                            shape = CircleShape,
                            border = BorderStroke(1.dp, ErrorAccent.copy(alpha = 0.6f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.Flag, null, tint = ErrorAccent, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Report Copyright / Metadata Issue", color = ErrorAccent)
                        }
                    }
                }
            }

            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(390.dp)
                        .testTag("track_detail_live_lyrics_section")
                ) {
                    DynamicSyncedLyricsCard(
                        track = track,
                        resolvedLyrics = resolvedLyrics,
                        positionMs = if (isThisTrackLoaded) playbackState.positionMs else 0L,
                        isFetchingLyrics = isFetchingLyrics,
                        onFetchLyrics = onFetchLyrics,
                        onAutoFetchLyrics = onAutoFetchLyrics,
                        onSeekToPositionMs = { posMs ->
                            if (isThisTrackLoaded) {
                                onSeekToPositionMs(posMs)
                            } else {
                                (onPlayInPlace ?: onPlay)(track)
                            }
                        },
                        durationMs = effectiveDurationMs,
                        isTrackLoaded = isThisTrackLoaded,
                        isPlaying = isThisTrackLoaded && playbackState.isPlaying,
                        onStartPlaybackAndSync = if (!isThisTrackLoaded) {
                            { (onPlayInPlace ?: onPlay)(track) }
                        } else {
                            null
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }
    }

    if (showSleepTimerSheet) {
        SleepTimerBottomSheet(
            sleepTimerDurationMinutes = playbackState.sleepTimerDurationMinutes,
            sleepTimerRemainingMs = playbackState.sleepTimerRemainingMs,
            onStartSleepTimer = onStartSleepTimer,
            onAddSleepTimerMinutes = onAddSleepTimerMinutes,
            onCancelSleepTimer = onCancelSleepTimer,
            onDismiss = { showSleepTimerSheet = false }
        )
    }

    if (showSettingsSheet) {
        PlaybackSettingsBottomSheet(
            settings = settings,
            equalizerState = equalizerState,
            sleepTimerDurationMinutes = playbackState.sleepTimerDurationMinutes,
            sleepTimerRemainingMs = playbackState.sleepTimerRemainingMs,
            isGuestMode = false,
            onStartSleepTimer = onStartSleepTimer,
            onCancelSleepTimer = onCancelSleepTimer,
            onOpenEqualizer = { showEqualizerSheet = true },
            onSetCrossfadeDurationSec = onSetCrossfadeDurationSec,
            onSetStreamingQuality = onSetStreamingQuality,
            onSetAutoplay = onSetAutoplay,
            onSetGaplessPlayback = onSetGaplessPlayback,
            onSetWifiOnly = onSetWifiOnly,
            onSetDarkModeEnabled = onSetDarkModeEnabled,
            onDismiss = { showSettingsSheet = false }
        )
    }

    if (showEqualizerSheet) {
        EqualizerBottomSheet(
            equalizerState = equalizerState,
            crossfadeDurationSec = playbackState.crossfadeDurationSec,
            onSetEqualizerEnabled = onSetEqualizerEnabled,
            onSelectPreset = onSelectEqualizerPreset,
            onSetBandGain = onSetEqualizerBandGain,
            onSetBassBoost = onSetBassBoost,
            onSetCrossfadeDurationSec = onSetCrossfadeDurationSec,
            onDismiss = { showEqualizerSheet = false }
        )
    }
}

@Composable
private fun DetailSongChip(
    text: String,
    tint: androidx.compose.ui.graphics.Color
) {
    Surface(
        color = BgSecondary.copy(alpha = 0.72f),
        shape = CircleShape,
        border = BorderStroke(1.dp, GlassStroke)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = tint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun NotificationsScreen(
    notifications: List<UserNotification>,
    announcements: List<Announcement>,
    settings: UserSettings,
    onToggleNotificationsEnabled: (Boolean) -> Unit,
    onRefreshPushToken: () -> Unit = {},
    onMarkRead: (String) -> Unit,
    onBack: () -> Unit,
    bottomContentPadding: Dp = 24.dp
) {
    val context = LocalContext.current
    var hasOsPermission by remember {
        mutableStateOf(VishifyPushManager.hasNotificationPermission(context))
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasOsPermission = granted || VishifyPushManager.hasNotificationPermission(context)
        if (granted) {
            onRefreshPushToken()
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        DetailTopBar("Notifications", onBack)
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = bottomContentPadding),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                GlassCard(cornerRadius = 18.dp) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "Notification Preferences",
                            style = MaterialTheme.typography.titleLarge,
                            color = TextPrimary
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                Text("Push Notifications", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                                Text(
                                    "Receive alerts for new music releases, playlist updates, and announcements",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextSecondary
                                )
                            }
                            Switch(
                                checked = settings.notificationsEnabled,
                                onCheckedChange = onToggleNotificationsEnabled,
                                modifier = Modifier.testTag("notifications_push_switch")
                            )
                        }

                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasOsPermission) {
                            OutlinedButton(
                                onClick = { permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                                shape = CircleShape,
                                border = BorderStroke(1.dp, WarningAccent),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .minimumInteractiveComponentSize()
                                    .testTag("btn_grant_notification_permission")
                            ) {
                                Icon(Icons.Rounded.NotificationsActive, contentDescription = null, tint = WarningAccent, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Allow Device Notifications", color = WarningAccent, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }

            if (announcements.isNotEmpty()) {
                item { Text("Announcements", style = MaterialTheme.typography.titleLarge, color = MintAccent) }
                items(announcements, key = { "ann_${it.id}" }) { ann ->
                    GlassCard(cornerRadius = 16.dp) {
                        Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.Top) {
                            Icon(Icons.Rounded.Campaign, null, tint = PurpleAccent)
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text(ann.title, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                                Spacer(Modifier.height(4.dp))
                                Text(ann.message, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                            }
                        }
                    }
                }
            }

            item { Text("Your Alerts", style = MaterialTheme.typography.titleLarge, color = TextPrimary) }
            if (notifications.isEmpty()) {
                item {
                    EmptyGlassState(
                        icon = Icons.Rounded.NotificationsNone,
                        title = "No notifications yet",
                        subtitle = "Upload status updates and playlist activity appear here."
                    )
                }
            } else {
                items(notifications, key = { "notif_${it.id}" }) { notif ->
                    GlassCard(
                        cornerRadius = 16.dp,
                        onClick = { if (!notif.readFlag) onMarkRead(notif.id) }
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    notif.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = if (notif.readFlag) TextSecondary else MintAccent
                                )
                                if (!notif.readFlag) {
                                    Text("NEW", style = MaterialTheme.typography.labelSmall, color = MintAccent, fontWeight = FontWeight.Bold)
                                }
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(notif.message, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun UploadManagementScreen(
    track: Track?,
    currentUserId: String = "",
    isAdminUser: Boolean = false,
    onBack: () -> Unit,
    onPlay: (Track) -> Unit,
    onSaveChanges: (
        track: Track,
        title: String,
        artistName: String,
        genre: String,
        lyrics: String?,
        isPublic: Boolean,
        isInstrumental: Boolean,
        onDone: () -> Unit
    ) -> Unit,
    onDelete: (String) -> Unit,
    onAddToPlaylist: (Track) -> Unit = {},
    onDownloadTrack: (Track) -> Unit = {},
    bottomContentPadding: Dp = 24.dp
) {
    Column(modifier = Modifier.fillMaxSize()) {
        DetailTopBar("Manage Upload", onBack)
        if (track == null) {
            Box(Modifier.fillMaxSize().padding(16.dp)) {
                EmptyGlassState(Icons.Rounded.Edit, "Upload not found", "Return to Library -> Uploads.")
            }
            return@Column
        }

        val canEditTrack = track.canUserEdit(currentUserId, isAdminUser)
        var title by remember(track.id) { mutableStateOf(track.title) }
        var artistName by remember(track.id) { mutableStateOf(track.artistName) }
        var genre by remember(track.id) { mutableStateOf(track.genre) }
        var lyrics by remember(track.id) { mutableStateOf(track.lyrics ?: "") }
        var isPublic by remember(track.id) { mutableStateOf(track.publicAccess) }
        var isInstrumental by remember(track.id) { mutableStateOf(track.instrumental) }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = bottomContentPadding),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                GlassCard(cornerRadius = 20.dp) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            Column {
                                Text("Moderation Status", style = MaterialTheme.typography.labelLarge, color = TextSecondary)
                                val color = when (track.parsedStatus) {
                                    TrackStatus.APPROVED -> MintAccent
                                    TrackStatus.PENDING, TrackStatus.UNDER_REVIEW, TrackStatus.UNPUBLISHED -> WarningAccent
                                    TrackStatus.REJECTED -> ErrorAccent
                                    TrackStatus.DRAFT, TrackStatus.PRIVATE -> PurpleAccent
                                }
                                Text(track.status.replace('_', ' ').uppercase(), style = MaterialTheme.typography.titleLarge, color = color)
                            }
                            OutlinedButton(
                                onClick = { onPlay(track) },
                                shape = CircleShape,
                                border = BorderStroke(1.dp, MintAccent)
                            ) {
                                Icon(Icons.Rounded.PlayArrow, null, tint = MintAccent)
                                Text("Preview", color = MintAccent)
                            }
                        }

                        if (!canEditTrack) {
                            Surface(
                                color = PurpleAccent.copy(alpha = 0.14f),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, PurpleAccent.copy(alpha = 0.5f)),
                                modifier = Modifier.fillMaxWidth().testTag("official_track_protected_banner")
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Rounded.Lock, contentDescription = null, tint = PurpleAccent, modifier = Modifier.size(18.dp))
                                    Text(
                                        text = "Official Vishify track — metadata, audio, and deletion are protected for admins only.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextPrimary
                                    )
                                }
                            }
                        }

                        if (!track.rejectionReason.isNullOrBlank()) {
                            Text("Moderator Note: ${track.rejectionReason}", style = MaterialTheme.typography.bodyMedium, color = ErrorAccent)
                        }

                        if (track.audioUrl.isNotBlank()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { onAddToPlaylist(track) },
                                    shape = CircleShape,
                                    border = BorderStroke(1.dp, PurpleAccent),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("upload_manage_add_playlist_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.PlaylistAdd,
                                        contentDescription = null,
                                        tint = PurpleAccent,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text("Add to Playlist", color = PurpleAccent)
                                }
                                OutlinedButton(
                                    onClick = { onDownloadTrack(track) },
                                    shape = CircleShape,
                                    border = BorderStroke(1.dp, GlassStroke),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("upload_manage_download_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Download,
                                        contentDescription = null,
                                        tint = MintAccent,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text("Download", color = TextPrimary)
                                }
                            }
                        }

                        val uploadContext = LocalContext.current
                        val brandedUploadName = remember(title, artistName, track.audioFormat, uploadContext) {
                            TrackFileNaming.buildBrandedAudioFileName(
                                appName = TrackFileNaming.resolveAppName(uploadContext),
                                title = title.ifBlank { track.title },
                                artistName = artistName.ifBlank { track.artistName },
                                extension = track.audioFormat?.takeIf { it.isNotBlank() } ?: "mp3"
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Rounded.AudioFile, contentDescription = null, tint = MintAccent, modifier = Modifier.size(15.dp))
                            Text(
                                text = "File: $brandedUploadName",
                                style = MaterialTheme.typography.labelSmall,
                                color = MintAccent,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        OutlinedTextField(value = title, onValueChange = { title = it }, enabled = canEditTrack, label = { Text("Title") }, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = artistName, onValueChange = { artistName = it }, enabled = canEditTrack, label = { Text("Artist") }, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = genre, onValueChange = { genre = it }, enabled = canEditTrack, label = { Text("Genre") }, modifier = Modifier.fillMaxWidth())

                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("Public Discovery", color = TextPrimary)
                            Switch(checked = isPublic, onCheckedChange = { if (canEditTrack) isPublic = it }, enabled = canEditTrack)
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("Instrumental", color = TextPrimary)
                            Switch(checked = isInstrumental, onCheckedChange = { if (canEditTrack) isInstrumental = it }, enabled = canEditTrack)
                        }

                        if (!isInstrumental) {
                            OutlinedTextField(
                                value = lyrics,
                                onValueChange = { lyrics = it },
                                enabled = canEditTrack,
                                label = { Text("Lyrics") },
                                minLines = 3,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        if (canEditTrack) {
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Button(
                                    onClick = {
                                        onSaveChanges(
                                            track,
                                            title,
                                            artistName,
                                            genre,
                                            lyrics.takeIf { it.isNotBlank() },
                                            isPublic,
                                            isInstrumental,
                                            onBack
                                        )
                                    },
                                    shape = CircleShape,
                                    colors = ButtonDefaults.buttonColors(containerColor = MintAccent, contentColor = OnMint),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.Save, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Save Changes")
                                }
                                OutlinedButton(
                                    onClick = {
                                        onDelete(track.id)
                                        onBack()
                                    },
                                    shape = CircleShape,
                                    border = BorderStroke(1.dp, ErrorAccent)
                                ) {
                                    Icon(Icons.Rounded.Delete, null, tint = ErrorAccent)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
