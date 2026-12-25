package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.local.DownloadStatus
import com.example.data.local.DownloadedTrackEntity
import com.example.data.model.FavoriteLocalTrack
import com.example.data.model.LikedTrack
import com.example.data.model.LocalSyncStatus
import com.example.data.model.Playlist
import com.example.data.model.Track
import com.example.data.model.TrackFileNaming
import com.example.data.model.TrackStatus
import com.example.data.model.UiState
import com.example.data.repository.StorageStats
import com.example.ui.components.CreatePlaylistDialog
import com.example.ui.components.DeletePlaylistDialog
import com.example.ui.components.EmptyGlassState
import com.example.ui.components.GlassCard
import com.example.ui.components.RenamePlaylistDialog
import com.example.ui.components.TrackArtwork
import com.example.ui.components.TrackRowItem
import com.example.ui.components.formatBytes
import com.example.ui.components.rememberIsOnline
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
import com.example.viewmodel.toTrack

@Composable
fun LibraryScreen(
    playlistsState: UiState<List<Playlist>>,
    likedState: UiState<List<LikedTrack>>,
    allCatalogueTracks: List<Track>,
    downloads: List<DownloadedTrackEntity>,
    uploadsState: UiState<List<Track>>,
    storageStats: StorageStats,
    playingTrackId: String?,
    onCreatePlaylist: (String, Boolean) -> Unit,
    onRenamePlaylist: (String, String) -> Unit,
    onDeletePlaylist: (String) -> Unit,
    onOpenPlaylist: (Playlist) -> Unit,
    onPlayPlaylist: (Playlist, Boolean) -> Unit,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onToggleLike: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    onAddToPlaylist: (Track) -> Unit,
    onDownloadTrack: (Track) -> Unit,
    onExportToPhone: (Track) -> Unit,
    onCancelDownload: (String) -> Unit,
    onDeleteDownload: (String) -> Unit,
    onOpenTrackDetails: (Track) -> Unit,
    onOpenUploadManagement: (Track) -> Unit,
    onOpenUploadStudio: () -> Unit,
    currentUserId: String = "",
    isAdminUser: Boolean = false,
    onRefreshStorage: () -> Unit = {},
    onTrackUnavailable: (String) -> Unit = {},
    favoriteLocalTracksState: UiState<List<FavoriteLocalTrack>> = UiState.Success(emptyList()),
    localSyncProgress: LocalSyncProgressState = LocalSyncProgressState(),
    onSyncLocalTracks: (List<Uri>) -> Unit = {},
    onToggleFavoriteLocalTrack: (FavoriteLocalTrack) -> Unit = {},
    onEditLocalTrackMetadata: (FavoriteLocalTrack, String, String, String?, String, () -> Unit) -> Unit = { _, _, _, _, _, _ -> },
    onRemoveLocalTrack: (FavoriteLocalTrack) -> Unit = {},
    onResubmitForApproval: (Track) -> Unit = {},
    bottomContentPadding: Dp = 24.dp,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val scope = rememberCoroutineScope()
    val isOnline = rememberIsOnline()
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { 5 })
    val selectedTab = pagerState.currentPage
    var offlineSearchQuery by rememberSaveable { mutableStateOf("") }
    var localSyncSearchQuery by rememberSaveable { mutableStateOf("") }
    var localSyncFilter by rememberSaveable { mutableStateOf(LocalSyncFilter.ALL) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var playlistToRename by remember { mutableStateOf<Playlist?>(null) }
    var playlistToDelete by remember { mutableStateOf<Playlist?>(null) }
    var localTrackToEdit by remember { mutableStateOf<FavoriteLocalTrack?>(null) }

    val pickLocalAudioLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            onSyncLocalTracks(uris)
        }
    }

    LaunchedEffect(selectedTab) {
        if (selectedTab == 2) {
            onRefreshStorage()
        }
    }

    val playlists = (playlistsState as? UiState.Success)?.data.orEmpty()
    val likedEntries = (likedState as? UiState.Success)?.data.orEmpty()
    val uploads = (uploadsState as? UiState.Success)?.data.orEmpty()
    val favoriteLocalTracks = (favoriteLocalTracksState as? UiState.Success)?.data.orEmpty()
    val appName = remember(context) { TrackFileNaming.resolveAppName(context) }
    val completedDownloads = downloads.filter { it.status == DownloadStatus.COMPLETED.name }
    val trimmedOfflineQuery = offlineSearchQuery.trim()
    val filteredDownloads = remember(downloads, trimmedOfflineQuery) {
        if (trimmedOfflineQuery.isEmpty()) downloads
        else downloads.filter {
            it.title.contains(trimmedOfflineQuery, ignoreCase = true) ||
                it.artistName.contains(trimmedOfflineQuery, ignoreCase = true) ||
                it.genre.contains(trimmedOfflineQuery, ignoreCase = true) ||
                it.localFilePath.contains(trimmedOfflineQuery, ignoreCase = true)
        }
    }
    val trimmedLocalQuery = localSyncSearchQuery.trim()
    val filteredLocalTracks = remember(favoriteLocalTracks, trimmedLocalQuery, localSyncFilter) {
        favoriteLocalTracks.filter { item ->
            val matchesFilter = when (localSyncFilter) {
                LocalSyncFilter.ALL -> true
                LocalSyncFilter.FAVORITES -> item.favorite
                LocalSyncFilter.SYNCED -> item.parsedSyncStatus == LocalSyncStatus.SYNCED
            }
            val matchesQuery = trimmedLocalQuery.isEmpty() ||
                item.title.contains(trimmedLocalQuery, ignoreCase = true) ||
                item.artistName.contains(trimmedLocalQuery, ignoreCase = true) ||
                (item.album?.contains(trimmedLocalQuery, ignoreCase = true) == true) ||
                (item.deviceName?.contains(trimmedLocalQuery, ignoreCase = true) == true)
            matchesFilter && matchesQuery
        }
    }
    val likedIds = remember(likedEntries) { likedEntries.map { it.trackId }.toSet() }
    val downloadedIds = remember(completedDownloads) { completedDownloads.map { it.trackId }.toSet() }
    val offlineMap = remember(completedDownloads) { completedDownloads.associateBy { it.trackId } }

    val subTabs = listOf(
        "Playlists (${playlists.size})",
        "Liked (${likedEntries.size})",
        "Downloads (${completedDownloads.size})",
        "Uploads (${uploads.size})",
        "Local Sync (${favoriteLocalTracks.size})"
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .testTag("library_screen")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Library", style = MaterialTheme.typography.headlineLarge, color = TextPrimary)
            Button(
                onClick = { showCreateDialog = true },
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(containerColor = MintAccent, contentColor = OnMint),
                modifier = Modifier.testTag("library_new_playlist_button")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("New Playlist", fontWeight = FontWeight.Bold)
            }
        }

        if (!isOnline) {
            Surface(
                color = BgSecondary.copy(alpha = 0.88f),
                shape = CircleShape,
                border = BorderStroke(1.dp, MintAccent.copy(alpha = 0.4f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .testTag("library_offline_banner")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.CloudOff, contentDescription = null, tint = MintAccent, modifier = Modifier.size(18.dp))
                        Text(
                            text = "Offline • Room downloaded library (${completedDownloads.size}) ready",
                            style = MaterialTheme.typography.labelLarge,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (selectedTab != 2) {
                        TextButton(onClick = { scope.launch { pagerState.animateScrollToPage(2) } }) {
                            Text("Open Downloads", color = MintAccent)
                        }
                    }
                }
            }
        }

        ScrollableTabRow(
            selectedTabIndex = selectedTab,
            containerColor = BgSecondary.copy(alpha = 0.35f),
            contentColor = MintAccent,
            edgePadding = 16.dp
        ) {
            subTabs.forEachIndexed { idx, label ->
                Tab(
                    selected = selectedTab == idx,
                    onClick = { scope.launch { pagerState.animateScrollToPage(idx) } },
                    text = {
                        Text(
                            text = label,
                            color = if (selectedTab == idx) MintAccent else TextSecondary,
                            fontWeight = if (selectedTab == idx) FontWeight.Bold else FontWeight.Medium
                        )
                    }
                )
            }
        }

        HorizontalPager(
            state = pagerState,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            beyondViewportPageCount = 1
        ) { page ->
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("library_page_list_$page"),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = bottomContentPadding),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                when (page) {
                0 -> {
                    if (playlists.isEmpty()) {
                        item {
                            EmptyGlassState(
                                icon = Icons.Rounded.LibraryMusic,
                                title = "No playlists created yet",
                                subtitle = "Create personal or public playlists to organize your Vishify UG vibes.",
                                actionLabel = "Create Playlist",
                                onAction = { showCreateDialog = true }
                            )
                        }
                    } else {
                        items(playlists, key = { it.id }) { pl ->
                            val canEditPlaylist = pl.canUserEdit(currentUserId, isAdminUser)
                            GlassCard(
                                cornerRadius = 18.dp,
                                onClick = { onOpenPlaylist(pl) }
                            ) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        TrackArtwork(
                                            coverUrl = pl.coverUrl,
                                            contentDescription = pl.name,
                                            modifier = Modifier.size(56.dp),
                                            cornerRadius = 12.dp
                                        )
                                        Spacer(Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = pl.name,
                                                style = MaterialTheme.typography.titleLarge,
                                                color = TextPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "${pl.trackIds.size} tracks • ${pl.visibility.replaceFirstChar { it.uppercase() }}" +
                                                    if (pl.isOfficialAdminPlaylist) " • Official" else "",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = if (pl.isOfficialAdminPlaylist) PurpleAccent else TextSecondary
                                            )
                                        }
                                        if (canEditPlaylist) {
                                            IconButton(
                                                onClick = { playlistToRename = pl },
                                                modifier = Modifier
                                                    .minimumInteractiveComponentSize()
                                                    .testTag("playlist_rename_button_${pl.id}")
                                            ) {
                                                Icon(Icons.Rounded.Edit, contentDescription = "Rename", tint = TextSecondary)
                                            }
                                            IconButton(
                                                onClick = { playlistToDelete = pl },
                                                modifier = Modifier
                                                    .minimumInteractiveComponentSize()
                                                    .testTag("playlist_delete_button_${pl.id}")
                                            ) {
                                                Icon(Icons.Rounded.Delete, contentDescription = "Delete", tint = ErrorAccent)
                                            }
                                        }
                                    }
                                    Spacer(Modifier.height(10.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedButton(
                                            onClick = { onPlayPlaylist(pl, false) },
                                            shape = CircleShape,
                                            border = BorderStroke(1.dp, MintAccent),
                                            enabled = pl.trackIds.isNotEmpty()
                                        ) {
                                            Icon(Icons.Rounded.PlayArrow, null, tint = MintAccent, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Play All", color = MintAccent)
                                        }
                                        OutlinedButton(
                                            onClick = { onPlayPlaylist(pl, true) },
                                            shape = CircleShape,
                                            border = BorderStroke(1.dp, PurpleAccent),
                                            enabled = pl.trackIds.isNotEmpty()
                                        ) {
                                            Icon(Icons.Rounded.Shuffle, null, tint = PurpleAccent, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Shuffle", color = PurpleAccent)
                                        }
                                        IconButton(
                                            onClick = {
                                                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                                    type = "text/plain"
                                                    putExtra(
                                                        Intent.EXTRA_TEXT,
                                                        "Listen to my playlist \"${pl.name}\" (${pl.trackIds.size} tracks) on Vishify UG!"
                                                    )
                                                }
                                                context.startActivity(Intent.createChooser(shareIntent, "Share Playlist"))
                                            }
                                        ) {
                                            Icon(Icons.Rounded.Share, contentDescription = "Share playlist", tint = TextSecondary)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                1 -> {
                    val likedTracks = likedEntries.map { entry ->
                        allCatalogueTracks.firstOrNull { it.id == entry.trackId }
                            ?: offlineMap[entry.trackId]?.toTrack()
                            ?: Track(
                                id = entry.trackId,
                                title = entry.title,
                                artistName = entry.artistName,
                                coverUrl = entry.coverUrl,
                                genre = entry.genre,
                                status = TrackStatus.APPROVED.value
                            )
                    }
                    if (likedTracks.isEmpty()) {
                        item {
                            EmptyGlassState(
                                icon = Icons.Rounded.Favorite,
                                title = "No liked songs yet",
                                subtitle = "Tap the heart on any track to save it to your Liked Songs."
                            )
                        }
                    } else {
                        items(likedTracks, key = { "liked_${it.id}" }) { track ->
                            TrackRowItem(
                                track = track,
                                isLiked = true,
                                isPlayingCurrent = track.id == playingTrackId,
                                isDownloaded = track.id in downloadedIds,
                                canDownload = track.audioUrl.isNotBlank() &&
                                    (track.downloadable || (currentUserId.isNotBlank() && track.uploaderId == currentUserId)),
                                onPlay = {
                                    val playable = likedTracks.filter { it.audioUrl.isNotBlank() }
                                    if (track.audioUrl.isNotBlank()) {
                                        onPlayTrack(track, playable)
                                    } else {
                                        onTrackUnavailable("\"${track.title}\" source is currently unavailable.")
                                    }
                                },
                                onToggleLike = { onToggleLike(track) },
                                onAddToQueue = { onAddToQueue(track) },
                                onAddToPlaylist = { onAddToPlaylist(track) },
                                onDownloadToApp = { onDownloadTrack(track) },
                                onOpenDetails = { onOpenTrackDetails(track) }
                            )
                        }
                    }
                }

                2 -> {
                    item {
                        GlassCard(cornerRadius = 16.dp) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Offline Room Library", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                                        Text(
                                            "${completedDownloads.size} saved • ${formatBytes(storageStats.downloadsBytes)} used • ${formatBytes(storageStats.availableBytes)} free",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MintAccent
                                        )
                                    }
                                    Icon(Icons.Rounded.Download, contentDescription = null, tint = PurpleAccent)
                                }
                                if (completedDownloads.isNotEmpty()) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedButton(
                                            onClick = {
                                                val list = completedDownloads.map { it.toTrack() }
                                                if (list.isNotEmpty()) onPlayTrack(list.first(), list)
                                            },
                                            shape = CircleShape,
                                            border = BorderStroke(1.dp, MintAccent),
                                            modifier = Modifier.testTag("offline_play_all_button")
                                        ) {
                                            Icon(Icons.Rounded.PlayArrow, null, tint = MintAccent, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Play All", color = MintAccent)
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                val list = completedDownloads.map { it.toTrack() }.shuffled()
                                                if (list.isNotEmpty()) onPlayTrack(list.first(), list)
                                            },
                                            shape = CircleShape,
                                            border = BorderStroke(1.dp, PurpleAccent),
                                            modifier = Modifier.testTag("offline_shuffle_button")
                                        ) {
                                            Icon(Icons.Rounded.Shuffle, null, tint = PurpleAccent, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Shuffle", color = PurpleAccent)
                                        }
                                    }
                                }
                            }
                        }
                    }
                    if (downloads.isNotEmpty()) {
                        item {
                            OutlinedTextField(
                                value = offlineSearchQuery,
                                onValueChange = { offlineSearchQuery = it },
                                placeholder = { Text("Search downloaded songs, artists, genres...", color = TextMuted) },
                                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = MintAccent) },
                                trailingIcon = {
                                    if (offlineSearchQuery.isNotEmpty()) {
                                        IconButton(
                                            onClick = { offlineSearchQuery = "" },
                                            modifier = Modifier.minimumInteractiveComponentSize()
                                        ) {
                                            Icon(Icons.Rounded.Clear, contentDescription = "Clear offline search", tint = TextSecondary)
                                        }
                                    }
                                },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                keyboardActions = KeyboardActions(onSearch = { keyboardController?.hide() }),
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
                                    .testTag("offline_downloads_search_input")
                            )
                        }
                    }
                    if (downloads.isEmpty()) {
                        item {
                            EmptyGlassState(
                                icon = Icons.Rounded.Download,
                                title = "No offline downloads yet",
                                subtitle = "Tracks downloaded for offline playback are cached in Room and appear here with zero internet needed."
                            )
                        }
                    } else if (filteredDownloads.isEmpty()) {
                        item {
                            EmptyGlassState(
                                icon = Icons.Rounded.SearchOff,
                                title = "No offline matches",
                                subtitle = "No downloaded tracks match \"$trimmedOfflineQuery\"."
                            )
                        }
                    } else {
                        items(filteredDownloads, key = { it.trackId }) { entity ->
                            val track = entity.toTrack()
                            GlassCard(
                                cornerRadius = 16.dp,
                                onClick = {
                                    if (entity.status == DownloadStatus.COMPLETED.name) {
                                        onPlayTrack(track, completedDownloads.map { it.toTrack() })
                                    }
                                }
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        TrackArtwork(
                                            coverUrl = entity.coverUrl,
                                            contentDescription = entity.title,
                                            modifier = Modifier.size(48.dp),
                                            cornerRadius = 10.dp
                                        )
                                        Spacer(Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(entity.title, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                                            Text(
                                                "${entity.artistName} • ${formatBytes(entity.fileSizeBytes)}",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = TextSecondary
                                            )
                                            val downloadedFileName = remember(entity.localFilePath, entity.title, entity.artistName, appName) {
                                                TrackFileNaming.extractFileNameFromPath(entity.localFilePath)
                                                    ?: TrackFileNaming.buildBrandedAudioFileName(
                                                        appName = appName,
                                                        title = entity.title,
                                                        artistName = entity.artistName
                                                    )
                                            }
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                                modifier = Modifier
                                                    .padding(top = 2.dp)
                                                    .testTag("downloaded_file_name_${entity.trackId}")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.AudioFile,
                                                    contentDescription = null,
                                                    tint = MintAccent,
                                                    modifier = Modifier.size(13.dp)
                                                )
                                                Text(
                                                    text = downloadedFileName,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MintAccent,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                        when (entity.status) {
                                            DownloadStatus.DOWNLOADING.name -> {
                                                IconButton(onClick = { onCancelDownload(entity.trackId) }) {
                                                    Icon(Icons.Rounded.Cancel, contentDescription = "Cancel", tint = ErrorAccent)
                                                }
                                            }
                                            DownloadStatus.FAILED.name -> {
                                                IconButton(onClick = { onDownloadTrack(track) }) {
                                                    Icon(Icons.Rounded.Refresh, contentDescription = "Retry", tint = WarningAccent)
                                                }
                                                IconButton(onClick = { onDeleteDownload(entity.trackId) }) {
                                                    Icon(Icons.Rounded.Delete, contentDescription = "Delete", tint = ErrorAccent)
                                                }
                                            }
                                            else -> {
                                                Icon(Icons.Rounded.CheckCircle, contentDescription = "Offline ready", tint = MintAccent)
                                                IconButton(onClick = { onExportToPhone(track) }) {
                                                    Icon(Icons.Rounded.PhoneAndroid, contentDescription = "Save to Phone Sound", tint = PurpleAccent)
                                                }
                                                IconButton(onClick = { onDeleteDownload(entity.trackId) }) {
                                                    Icon(Icons.Rounded.Delete, contentDescription = "Delete download", tint = ErrorAccent)
                                                }
                                            }
                                        }
                                    }
                                    if (entity.status == DownloadStatus.DOWNLOADING.name) {
                                        Spacer(Modifier.height(8.dp))
                                        LinearProgressIndicator(
                                            progress = { entity.progressPercent / 100f },
                                            modifier = Modifier.fillMaxWidth(),
                                            color = MintAccent,
                                            trackColor = GlassStroke
                                        )
                                    } else if (entity.status == DownloadStatus.FAILED.name) {
                                        Spacer(Modifier.height(4.dp))
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Icon(Icons.Rounded.ErrorOutline, null, tint = ErrorAccent, modifier = Modifier.size(14.dp))
                                            Text("Download failed. Tap retry.", style = MaterialTheme.typography.labelSmall, color = ErrorAccent)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                3 -> {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Your Uploaded Music (${uploads.size})",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary
                            )
                            OutlinedButton(
                                onClick = onOpenUploadStudio,
                                shape = CircleShape,
                                border = BorderStroke(1.dp, MintAccent),
                                modifier = Modifier.testTag("library_open_upload_studio_button")
                            ) {
                                Icon(Icons.Rounded.CloudUpload, contentDescription = null, tint = MintAccent, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Upload Track", color = MintAccent)
                            }
                        }
                    }
                    if (uploads.isEmpty()) {
                        item {
                            EmptyGlassState(
                                icon = Icons.Rounded.CloudUpload,
                                title = "No uploaded tracks yet",
                                subtitle = "Head to Create / Upload Studio to publish original music or keep private demos.",
                                actionLabel = "Open Upload Studio",
                                onAction = onOpenUploadStudio
                            )
                        }
                    } else {
                        items(uploads, key = { "upload_${it.id}" }) { track ->
                            GlassCard(
                                cornerRadius = 16.dp,
                                onClick = { onOpenUploadManagement(track) }
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        TrackArtwork(
                                            coverUrl = track.coverUrl,
                                            contentDescription = track.title,
                                            modifier = Modifier.size(52.dp),
                                            cornerRadius = 12.dp
                                        )
                                        Spacer(Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = track.title,
                                                style = MaterialTheme.typography.titleMedium,
                                                color = TextPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "${track.artistName} • ${track.genre}",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = TextSecondary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            val statusColor = when (track.parsedStatus) {
                                                TrackStatus.APPROVED -> MintAccent
                                                TrackStatus.PENDING, TrackStatus.UNDER_REVIEW, TrackStatus.UNPUBLISHED -> WarningAccent
                                                TrackStatus.REJECTED -> ErrorAccent
                                                TrackStatus.DRAFT, TrackStatus.PRIVATE -> PurpleAccent
                                            }
                                            val statusLabel = when {
                                                track.isPublishedPublicTrack -> "APPROVED • LIVE IN CATALOGUE"
                                                track.parsedStatus == TrackStatus.APPROVED -> "APPROVED • QUEUED FOR RELEASE"
                                                track.parsedStatus == TrackStatus.PENDING -> "PENDING ADMIN APPROVAL • PUBLIC"
                                                track.parsedStatus == TrackStatus.UNDER_REVIEW -> "UNDER ADMIN REVIEW • PUBLIC"
                                                track.parsedStatus == TrackStatus.UNPUBLISHED -> "UNPUBLISHED • HIDDEN FROM CATALOGUE"
                                                track.parsedStatus == TrackStatus.REJECTED -> "REJECTED • ACTION NEEDED"
                                                track.parsedStatus == TrackStatus.DRAFT -> "DRAFT"
                                                else -> "PRIVATE UPLOAD"
                                            }
                                            Text(
                                                text = statusLabel,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = statusColor
                                            )
                                        }
                                        IconButton(
                                            onClick = { onPlayTrack(track, uploads) },
                                            modifier = Modifier.minimumInteractiveComponentSize()
                                        ) {
                                            Icon(Icons.Rounded.PlayArrow, contentDescription = "Play upload", tint = MintAccent)
                                        }
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        if (track.parsedStatus == TrackStatus.REJECTED || track.parsedStatus == TrackStatus.PRIVATE || track.parsedStatus == TrackStatus.DRAFT) {
                                            OutlinedButton(
                                                onClick = { onResubmitForApproval(track) },
                                                shape = CircleShape,
                                                border = BorderStroke(1.dp, MintAccent.copy(alpha = 0.6f)),
                                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                                modifier = Modifier
                                                    .minimumInteractiveComponentSize()
                                                    .testTag("upload_submit_approval_${track.id}")
                                            ) {
                                                Text(
                                                    text = if (track.parsedStatus == TrackStatus.REJECTED) {
                                                        "Resubmit for Admin Approval"
                                                    } else {
                                                        "Submit for Admin Approval"
                                                    },
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MintAccent,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                            }
                                        } else {
                                            Spacer(Modifier.width(4.dp))
                                        }

                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            if (track.audioUrl.isNotBlank()) {
                                                IconButton(
                                                    onClick = { onAddToPlaylist(track) },
                                                    modifier = Modifier
                                                        .minimumInteractiveComponentSize()
                                                        .testTag("upload_add_playlist_${track.id}")
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.AutoMirrored.Rounded.PlaylistAdd,
                                                        contentDescription = "Add upload to playlist",
                                                        tint = PurpleAccent
                                                    )
                                                }
                                                val isDownloaded = track.id in downloadedIds
                                                IconButton(
                                                    onClick = { onDownloadTrack(track) },
                                                    modifier = Modifier
                                                        .minimumInteractiveComponentSize()
                                                        .testTag("download_upload_${track.id}")
                                                ) {
                                                    Icon(
                                                        imageVector = if (isDownloaded) Icons.Rounded.CheckCircle else Icons.Rounded.Download,
                                                        contentDescription = if (isDownloaded) "Download options (Saved offline)" else "Download upload",
                                                        tint = if (isDownloaded) MintAccent else TextSecondary
                                                    )
                                                }
                                            }
                                            IconButton(
                                                onClick = { onOpenUploadManagement(track) },
                                                modifier = Modifier.minimumInteractiveComponentSize()
                                            ) {
                                                Icon(Icons.Rounded.Edit, contentDescription = "Manage upload", tint = TextSecondary)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                4 -> {
                    localSyncTabContent(
                        favoriteLocalTracks = favoriteLocalTracks,
                        filteredLocalTracks = filteredLocalTracks,
                        localSyncProgress = localSyncProgress,
                        searchQuery = localSyncSearchQuery,
                        activeFilter = localSyncFilter,
                        downloadedIds = downloadedIds,
                        playingTrackId = playingTrackId,
                        onSearchQueryChange = { localSyncSearchQuery = it },
                        onFilterChange = { localSyncFilter = it },
                        onPickLocalAudio = { pickLocalAudioLauncher.launch(arrayOf("audio/*")) },
                        onPlayTrack = onPlayTrack,
                        onPlayAllFavorites = { queue ->
                            if (queue.isNotEmpty()) onPlayTrack(queue.first(), queue)
                        },
                        onToggleFavorite = onToggleFavoriteLocalTrack,
                        onAddToPlaylist = onAddToPlaylist,
                        onDownloadTrack = onDownloadTrack,
                        onEditMetadata = { localTrackToEdit = it },
                        onRemoveLocalTrack = onRemoveLocalTrack,
                        onTrackUnavailable = onTrackUnavailable
                    )
                }
            }
            }
        }
    }

    if (showCreateDialog) {
        CreatePlaylistDialog(
            onDismiss = { showCreateDialog = false },
            onCreate = onCreatePlaylist
        )
    }

    playlistToRename?.let { target ->
        RenamePlaylistDialog(
            playlist = target,
            onDismiss = { playlistToRename = null },
            onRename = onRenamePlaylist
        )
    }

    playlistToDelete?.let { target ->
        DeletePlaylistDialog(
            playlist = target,
            onDismiss = { playlistToDelete = null },
            onConfirmDelete = onDeletePlaylist
        )
    }

    localTrackToEdit?.let { target ->
        EditLocalSyncTrackDialog(
            track = target,
            onDismiss = { localTrackToEdit = null },
            onSave = { title, artist, album, genre ->
                onEditLocalTrackMetadata(target, title, artist, album, genre) {
                    localTrackToEdit = null
                }
            }
        )
    }
}
