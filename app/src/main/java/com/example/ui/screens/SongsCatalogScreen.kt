package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.PaddingValues
import com.example.data.model.MusicTrack
import com.example.data.model.UiState
import com.example.ui.components.EmptyGlassState
import com.example.ui.components.MusicTrackLazyColumn
import com.example.ui.theme.BgSecondary
import com.example.ui.theme.ErrorAccent
import com.example.ui.theme.GlassStroke
import com.example.ui.theme.MintAccent
import com.example.ui.theme.OnMint
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun SongsCatalogScreen(
    musicTracksState: UiState<List<MusicTrack>>,
    playingTrackId: String?,
    likedTrackIds: Set<String>,
    downloadedTrackIds: Set<String> = emptySet(),
    isRefreshing: Boolean = false,
    onRefresh: (() -> Unit)? = null,
    onBack: () -> Unit,
    onPlayMusicTrack: (MusicTrack, List<MusicTrack>) -> Unit,
    onToggleLike: (MusicTrack) -> Unit,
    onAddToPlaylist: ((MusicTrack) -> Unit)? = null,
    onDownloadMusicTrack: ((MusicTrack) -> Unit)? = null,
    onSaveMusicTrack: (
        title: String,
        artist: String,
        album: String,
        durationSeconds: Long,
        audioUrl: String,
        isPublic: Boolean,
        genre: String,
        coverUrl: String?,
        onDone: () -> Unit
    ) -> Unit,
    bottomContentPadding: Dp = 24.dp
) {
    var showAddDialog by remember { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    val keyboardController = LocalSoftwareKeyboardController.current

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = TextPrimary
                )
            }
            Spacer(Modifier.width(4.dp))
            Text(
                text = "Database Songs",
                style = MaterialTheme.typography.headlineMedium,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            OutlinedButton(
                onClick = { showAddDialog = true },
                shape = CircleShape,
                modifier = Modifier
                    .padding(end = 8.dp)
                    .minimumInteractiveComponentSize()
                    .testTag("add_music_track_button")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, tint = MintAccent, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Add Song", color = MintAccent)
            }
        }

        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text("Search songs, artists, albums...", color = TextMuted) },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = MintAccent) },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(
                        onClick = { searchQuery = "" },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("songs_catalog_search_clear")
                    ) {
                        Icon(Icons.Rounded.Clear, contentDescription = "Clear search", tint = TextSecondary)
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
                unfocusedContainerColor = BgSecondary.copy(alpha = 0.7f),
                focusedTextColor = TextPrimary,
                unfocusedTextColor = TextPrimary
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp)
                .testTag("songs_catalog_search_input")
        )

        Spacer(Modifier.height(6.dp))

        when (musicTracksState) {
            is UiState.Loading -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = MintAccent)
                }
            }
            is UiState.Error -> {
                Box(Modifier.fillMaxSize().padding(16.dp)) {
                    EmptyGlassState(
                        icon = Icons.Rounded.LibraryMusic,
                        title = "Unable to Load Songs",
                        subtitle = musicTracksState.message
                    )
                }
            }
            is UiState.Success -> {
                val allSongs = musicTracksState.data
                val trimmed = searchQuery.trim()
                val filteredSongs = remember(allSongs, trimmed) {
                    if (trimmed.isEmpty()) allSongs
                    else allSongs.filter {
                        it.title.contains(trimmed, ignoreCase = true) ||
                            it.artist.contains(trimmed, ignoreCase = true) ||
                            it.album.contains(trimmed, ignoreCase = true) ||
                            it.genre.contains(trimmed, ignoreCase = true)
                    }
                }
                MusicTrackLazyColumn(
                    tracks = filteredSongs,
                    playingTrackId = playingTrackId,
                    likedTrackIds = likedTrackIds,
                    downloadedTrackIds = downloadedTrackIds,
                    isRefreshing = isRefreshing,
                    onRefresh = onRefresh,
                    onTrackClick = { track -> onPlayMusicTrack(track, filteredSongs) },
                    onToggleLike = onToggleLike,
                    onAddToPlaylist = onAddToPlaylist,
                    onDownloadClick = onDownloadMusicTrack,
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = bottomContentPadding),
                    emptyTitle = if (trimmed.isEmpty()) "No songs stored in Firestore" else "No matching songs",
                    emptySubtitle = if (trimmed.isEmpty()) {
                        "Tap \"Add Song\" to save a MusicTrack to Firestore."
                    } else {
                        "No songs match \"$trimmed\"."
                    }
                )
            }
        }
    }

    if (showAddDialog) {
        AddMusicTrackDialog(
            onDismiss = { showAddDialog = false },
            onSubmit = { title, artist, album, genre, durationSec, audioUrl, coverUrl, isPublic ->
                onSaveMusicTrack(title, artist, album, durationSec, audioUrl, isPublic, genre, coverUrl) {
                    showAddDialog = false
                }
            }
        )
    }
}

@Composable
private fun AddMusicTrackDialog(
    onDismiss: () -> Unit,
    onSubmit: (
        title: String,
        artist: String,
        album: String,
        genre: String,
        durationSeconds: Long,
        audioUrl: String,
        coverUrl: String?,
        isPublic: Boolean
    ) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var artist by remember { mutableStateOf("") }
    var album by remember { mutableStateOf("") }
    var genre by remember { mutableStateOf("Afrobeat") }
    var durationSecondsText by remember { mutableStateOf("") }
    var audioUrl by remember { mutableStateOf("") }
    var coverUrl by remember { mutableStateOf("") }
    var isPublic by remember { mutableStateOf(true) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = BgSecondary,
        titleContentColor = TextPrimary,
        textContentColor = TextSecondary,
        title = { Text("Store MusicTrack in Firestore") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it; errorMsg = null },
                    label = { Text("Title *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("input_music_track_title")
                )
                OutlinedTextField(
                    value = artist,
                    onValueChange = { artist = it; errorMsg = null },
                    label = { Text("Artist *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("input_music_track_artist")
                )
                OutlinedTextField(
                    value = album,
                    onValueChange = { album = it },
                    label = { Text("Album") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("input_music_track_album")
                )
                OutlinedTextField(
                    value = genre,
                    onValueChange = { genre = it },
                    label = { Text("Genre") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("input_music_track_genre")
                )
                OutlinedTextField(
                    value = durationSecondsText,
                    onValueChange = { durationSecondsText = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Duration (seconds)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("input_music_track_duration")
                )
                OutlinedTextField(
                    value = audioUrl,
                    onValueChange = { audioUrl = it; errorMsg = null },
                    label = { Text("Audio URL *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("input_music_track_url")
                )
                OutlinedTextField(
                    value = coverUrl,
                    onValueChange = { coverUrl = it },
                    label = { Text("Cover Artwork URL (HTTPS)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("input_music_track_cover_url")
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (isPublic) "Submit for public catalogue approval" else "Save privately to my library",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(checked = isPublic, onCheckedChange = { isPublic = it })
                }
                if (!errorMsg.isNullOrBlank()) {
                    Text(errorMsg!!, style = MaterialTheme.typography.bodyMedium, color = ErrorAccent)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanTitle = title.trim()
                    val cleanArtist = artist.trim()
                    val cleanUrl = audioUrl.trim()
                    if (cleanTitle.isEmpty() || cleanArtist.isEmpty() || cleanUrl.isEmpty()) {
                        errorMsg = "Title, artist, and audio URL are required."
                        return@Button
                    }
                    val durationSec = durationSecondsText.toLongOrNull() ?: 0L
                    onSubmit(
                        cleanTitle,
                        cleanArtist,
                        album.trim(),
                        genre.trim().ifEmpty { "Afrobeat" },
                        durationSec,
                        cleanUrl,
                        coverUrl.trim().takeIf { it.isNotEmpty() },
                        isPublic
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = MintAccent, contentColor = OnMint),
                modifier = Modifier.testTag("save_music_track_confirm")
            ) {
                Text("Save", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = TextSecondary)
            }
        }
    )
}
