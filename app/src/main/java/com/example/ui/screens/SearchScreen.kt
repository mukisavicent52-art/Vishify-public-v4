package com.example.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import com.example.R
import com.example.data.model.Artist
import com.example.data.model.Genre
import com.example.data.model.Playlist
import com.example.data.model.RecentSearch
import com.example.data.model.Track
import com.example.data.model.UiState
import com.example.ui.components.ArtistCircleAvatar
import com.example.ui.components.EmptyGlassState
import com.example.ui.components.GlassCard
import com.example.ui.components.TrackArtwork
import com.example.ui.components.TrackRowItem
import com.example.ui.theme.BgSecondary
import com.example.ui.theme.GlassStroke
import com.example.ui.theme.MintAccent
import com.example.ui.theme.OnMint
import com.example.ui.theme.PurpleAccent
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.google.firebase.Timestamp

enum class SearchCategory(val label: String) {
    ALL("All"),
    SONGS("Songs"),
    ARTISTS("Artists"),
    PLAYLISTS("Playlists"),
    GENRES("Genres")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchScreen(
    requestFocusOnEntry: Boolean,
    onFocusHandled: () -> Unit,
    tracksState: UiState<List<Track>>,
    artistsState: UiState<List<Artist>>,
    playlistsState: UiState<List<Playlist>>,
    genresState: UiState<List<Genre>>,
    recentSearchesState: UiState<List<RecentSearch>>,
    likedTrackIds: Set<String>,
    downloadedTrackIds: Set<String>,
    playingTrackId: String?,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onToggleLike: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    onAddToPlaylist: (Track) -> Unit,
    onDownloadTrack: (Track) -> Unit,
    onOpenTrackDetails: (Track) -> Unit,
    onOpenArtist: (Artist) -> Unit,
    onOpenPlaylist: (Playlist) -> Unit,
    onSaveRecentSearch: (String) -> Unit,
    onDeleteRecentSearch: (String) -> Unit,
    query: String? = null,
    onQueryChange: ((String) -> Unit)? = null,
    currentUserId: String = "",
    onReportTrack: (Track) -> Unit = {},
    bottomContentPadding: Dp = 20.dp,
    modifier: Modifier = Modifier
) {
    var internalQuery by rememberSaveable { mutableStateOf("") }
    val activeQuery = query ?: internalQuery
    val updateQuery: (String) -> Unit = { newValue ->
        if (onQueryChange != null) {
            onQueryChange(newValue)
        } else {
            internalQuery = newValue
        }
    }
    var selectedCategory by rememberSaveable { mutableStateOf(SearchCategory.ALL) }
    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current

    LaunchedEffect(requestFocusOnEntry) {
        if (requestFocusOnEntry) {
            delay(80L)
            runCatching {
                focusRequester.requestFocus()
                keyboardController?.show()
            }
            onFocusHandled()
        }
    }

    val tracks = (tracksState as? UiState.Success)?.data.orEmpty()
    val artists = (artistsState as? UiState.Success)?.data.orEmpty()
    val playlists = (playlistsState as? UiState.Success)?.data.orEmpty()
    val genreShortcuts = remember(genresState, tracks) {
        val registered = (genresState as? UiState.Success)?.data?.map { it.name }.orEmpty()
        val fromTracks = tracks.map { it.genre }.filter { it.isNotBlank() }
        val defaults = listOf("Afrobeat", "Gospel", "Hip-hop", "Kadongo Kamu")
        (defaults + registered + fromTracks).distinctBy { it.lowercase() }
    }
    val recentSearches = (recentSearchesState as? UiState.Success)?.data
        ?.sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
        .orEmpty()

    val trimmed = activeQuery.trim()

    val matchingTracks = remember(trimmed, tracks) {
        if (trimmed.isEmpty()) emptyList()
        else tracks.filter {
            it.title.contains(trimmed, ignoreCase = true) ||
                it.artistName.contains(trimmed, ignoreCase = true) ||
                it.album.contains(trimmed, ignoreCase = true) ||
                it.genre.contains(trimmed, ignoreCase = true) ||
                (!it.lyrics.isNullOrBlank() && it.lyrics.contains(trimmed, ignoreCase = true))
        }
    }
    val matchingArtists = remember(trimmed, artists) {
        if (trimmed.isEmpty()) emptyList()
        else artists.filter {
            it.name.contains(trimmed, ignoreCase = true) ||
                it.primaryGenre.contains(trimmed, ignoreCase = true)
        }
    }
    val matchingPlaylists = remember(trimmed, playlists) {
        if (trimmed.isEmpty()) emptyList()
        else playlists.filter {
            it.name.contains(trimmed, ignoreCase = true) ||
                it.ownerName.contains(trimmed, ignoreCase = true)
        }
    }
    val matchingGenres = remember(trimmed, genreShortcuts) {
        if (trimmed.isEmpty()) emptyList()
        else genreShortcuts.filter { it.contains(trimmed, ignoreCase = true) }
    }

    val showTracks = selectedCategory == SearchCategory.ALL || selectedCategory == SearchCategory.SONGS
    val showArtists = selectedCategory == SearchCategory.ALL || selectedCategory == SearchCategory.ARTISTS
    val showPlaylists = selectedCategory == SearchCategory.ALL || selectedCategory == SearchCategory.PLAYLISTS
    val showGenres = selectedCategory == SearchCategory.ALL || selectedCategory == SearchCategory.GENRES

    val hasAnyResults =
        (showTracks && matchingTracks.isNotEmpty()) ||
            (showArtists && matchingArtists.isNotEmpty()) ||
            (showPlaylists && matchingPlaylists.isNotEmpty()) ||
            (showGenres && matchingGenres.isNotEmpty())

    Column(
        modifier = modifier
            .fillMaxSize()
            .testTag("search_screen")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Search", style = MaterialTheme.typography.headlineLarge, color = TextPrimary)

            OutlinedTextField(
                value = activeQuery,
                onValueChange = { updateQuery(it) },
                placeholder = {
                    Text(stringResource(id = R.string.search_hint), color = TextMuted)
                },
                leadingIcon = {
                    IconButton(
                        onClick = {
                            keyboardController?.hide()
                            if (trimmed.isNotEmpty()) {
                                onSaveRecentSearch(trimmed)
                            }
                        },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(Icons.Rounded.Search, contentDescription = "Search", tint = MintAccent)
                    }
                },
                trailingIcon = {
                    if (activeQuery.isNotEmpty()) {
                        IconButton(
                            onClick = { updateQuery("") },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("search_clear_button")
                        ) {
                            Icon(Icons.Rounded.Clear, contentDescription = "Clear search", tint = TextSecondary)
                        }
                    }
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(
                    onSearch = {
                        keyboardController?.hide()
                        if (trimmed.isNotEmpty()) {
                            onSaveRecentSearch(trimmed)
                        }
                    }
                ),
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
                    .focusRequester(focusRequester)
                    .testTag("search_input")
            )

            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(SearchCategory.entries, key = { it.name }) { category ->
                    val selected = category == selectedCategory
                    FilterChip(
                        selected = selected,
                        onClick = { selectedCategory = category },
                        label = { Text(category.label) },
                        shape = CircleShape,
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MintAccent,
                            selectedLabelColor = OnMint,
                            containerColor = BgSecondary.copy(alpha = 0.75f),
                            labelColor = TextSecondary
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selected,
                            borderColor = GlassStroke,
                            selectedBorderColor = MintAccent
                        )
                    )
                }
            }
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .testTag("search_results_list"),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = bottomContentPadding),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (trimmed.isEmpty()) {
                item {
                    EmptyGlassState(
                        icon = Icons.Rounded.Search,
                        title = stringResource(id = R.string.empty_search_prompt),
                        subtitle = "Find songs, artists, albums, playlists, and Ugandan genres."
                    )
                }

                item {
                    Text("Genre Shortcuts", style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                    Spacer(Modifier.height(10.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        genreShortcuts.forEach { genre ->
                            GlassCard(
                                cornerRadius = 14.dp,
                                onClick = {
                                    updateQuery(genre)
                                    onSaveRecentSearch(genre)
                                }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.Album,
                                        contentDescription = null,
                                        tint = PurpleAccent,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = genre,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = TextPrimary
                                    )
                                }
                            }
                        }
                    }
                }

                item {
                    Text("Recent Searches", style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                }
                if (recentSearches.isEmpty()) {
                    item {
                        EmptyGlassState(
                            icon = Icons.Rounded.History,
                            title = stringResource(id = R.string.empty_recent_searches),
                            subtitle = "Your selected search terms will be saved here."
                        )
                    }
                } else {
                    items(recentSearches.take(8), key = { it.id }) { item ->
                        GlassCard(
                            cornerRadius = 14.dp,
                            onClick = { updateQuery(item.query) }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.History, null, tint = TextMuted, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(12.dp))
                                Text(
                                    text = item.query,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = TextPrimary,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(onClick = { onDeleteRecentSearch(item.id) }) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Remove search", tint = TextMuted)
                                }
                            }
                        }
                    }
                }
            } else if (!hasAnyResults) {
                item {
                    GlassCard(
                        cornerRadius = 18.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("search_empty_results")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SearchOff,
                                contentDescription = null,
                                tint = MintAccent,
                                modifier = Modifier.size(28.dp)
                            )
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = stringResource(id = R.string.empty_search_results),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TextPrimary
                                )
                                Text(
                                    text = "No matching tracks, artists, playlists, or genres for \"$trimmed\".",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                        }
                    }
                }
            } else {
            if (showTracks && matchingTracks.isNotEmpty()) {
                item {
                    Text(
                        "Songs (${matchingTracks.size})",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary
                    )
                }
                items(matchingTracks, key = { "search_track_${it.id}" }) { track ->
                    TrackRowItem(
                        track = track,
                        isLiked = track.id in likedTrackIds,
                        isPlayingCurrent = track.id == playingTrackId,
                        isDownloaded = track.id in downloadedTrackIds,
                        canDownload = track.audioUrl.isNotBlank() &&
                            (track.downloadable || (currentUserId.isNotBlank() && track.uploaderId == currentUserId)),
                        onPlay = {
                            onSaveRecentSearch(trimmed)
                            onPlayTrack(track, matchingTracks)
                        },
                        onToggleLike = { onToggleLike(track) },
                        onAddToQueue = { onAddToQueue(track) },
                        onAddToPlaylist = { onAddToPlaylist(track) },
                        onDownloadToApp = { onDownloadTrack(track) },
                        onOpenDetails = {
                            onSaveRecentSearch(trimmed)
                            onOpenTrackDetails(track)
                        },
                        onReport = { onReportTrack(track) }
                    )
                }
            }

            if (showArtists && matchingArtists.isNotEmpty()) {
                item {
                    Text(
                        "Artists (${matchingArtists.size})",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary
                    )
                }
                items(matchingArtists, key = { "search_artist_${it.id}" }) { artist ->
                    GlassCard(
                        cornerRadius = 16.dp,
                        onClick = {
                            onSaveRecentSearch(trimmed)
                            onOpenArtist(artist)
                        }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ArtistCircleAvatar(
                                imageUrl = artist.imageUrl,
                                contentDescription = artist.name,
                                modifier = Modifier.size(48.dp)
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(artist.name, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                                Text(artist.primaryGenre, style = MaterialTheme.typography.bodyMedium, color = MintAccent)
                            }
                        }
                    }
                }
            }

            if (showPlaylists && matchingPlaylists.isNotEmpty()) {
                item {
                    Text(
                        "Playlists (${matchingPlaylists.size})",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary
                    )
                }
                items(matchingPlaylists, key = { "search_pl_${it.id}" }) { playlist ->
                    GlassCard(
                        cornerRadius = 16.dp,
                        onClick = {
                            onSaveRecentSearch(trimmed)
                            onOpenPlaylist(playlist)
                        }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TrackArtwork(
                                coverUrl = playlist.coverUrl,
                                contentDescription = playlist.name,
                                modifier = Modifier.size(48.dp),
                                cornerRadius = 12.dp
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(playlist.name, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                                Text(
                                    "${playlist.trackIds.size} tracks • ${playlist.ownerName}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Icon(Icons.Rounded.QueueMusic, null, tint = PurpleAccent)
                        }
                    }
                }
            }

            if (showGenres && matchingGenres.isNotEmpty()) {
                item {
                    Text(
                        "Genres (${matchingGenres.size})",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary
                    )
                }
                items(matchingGenres, key = { "search_genre_$it" }) { genre ->
                    val genreTracks = tracks.filter { it.genre.equals(genre, ignoreCase = true) }
                    GlassCard(
                        cornerRadius = 16.dp,
                        onClick = {
                            if (genreTracks.isNotEmpty()) {
                                onSaveRecentSearch(trimmed)
                                onPlayTrack(genreTracks.first(), genreTracks)
                            } else {
                                updateQuery(genre)
                                selectedCategory = SearchCategory.SONGS
                            }
                        }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.MusicNote, null, tint = MintAccent)
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(genre, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                                Text(
                                    "${genreTracks.size} published tracks",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextSecondary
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
