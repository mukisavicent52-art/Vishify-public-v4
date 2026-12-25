package com.example.ui.screens

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.interaction.collectIsDraggedAsState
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
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.example.R
import com.example.data.model.Artist
import com.example.data.model.Genre
import com.example.data.model.ListeningHistoryEntry
import com.example.data.model.Playlist
import com.example.data.model.Track
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.data.recommendation.SuggestedForYouState
import com.example.data.recommendation.SuggestedTrack
import com.example.ui.components.ArtistCircleAvatar
import com.example.ui.components.AvatarArtwork
import com.example.ui.components.EmptyGlassState
import com.example.ui.components.GlassCard
import com.example.ui.components.PlayNowGradientButton
import com.example.ui.components.TrackArtwork
import com.example.ui.components.TrackRowItem
import com.example.ui.theme.BgPrimary
import com.example.ui.theme.BgSecondary
import com.example.ui.theme.ErrorAccent
import com.example.ui.theme.GlassStroke
import com.example.ui.theme.MintAccent
import com.example.ui.theme.MintContainer
import com.example.ui.theme.OnMint
import com.example.ui.theme.PurpleAccent
import com.example.ui.theme.PurpleContainer
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.google.firebase.Timestamp
import java.util.Calendar

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    userProfile: UserProfile?,
    unreadNotificationsCount: Int,
    tracksState: UiState<List<Track>>,
    artistsState: UiState<List<Artist>>,
    playlistsState: UiState<List<Playlist>>,
    genresState: UiState<List<Genre>>,
    historyState: UiState<List<ListeningHistoryEntry>>,
    suggestedForYouState: SuggestedForYouState = SuggestedForYouState(),
    likedTrackIds: Set<String>,
    downloadedTrackIds: Set<String>,
    playingTrackId: String?,
    selectedGenre: String,
    onSelectGenre: (String) -> Unit,
    onOpenSearch: () -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenProfile: () -> Unit,
    onOpenUploadStudio: () -> Unit,
    onOpenAllSongs: () -> Unit,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onToggleLike: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    onAddToPlaylist: (Track) -> Unit,
    onDownloadTrack: (Track) -> Unit,
    onOpenTrackDetails: (Track) -> Unit,
    onOpenArtist: (Artist) -> Unit,
    onOpenPlaylist: (Playlist) -> Unit,
    onReportTrack: (Track) -> Unit,
    onReorderArtists: (List<Artist>) -> Unit = {},
    playableTracks: List<Track> = emptyList(),
    currentUserId: String = "",
    isRefreshing: Boolean = false,
    onRefresh: (() -> Unit)? = null,
    onTrackUnavailable: (String) -> Unit = {},
    searchQuery: String = "",
    onSearchQueryChange: (String) -> Unit = {},
    onSaveRecentSearch: (String) -> Unit = {},
    bottomContentPadding: Dp = 24.dp,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val keyboardController = LocalSoftwareKeyboardController.current
    var currentHour by remember { mutableIntStateOf(Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) }

    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                currentHour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_TIME_TICK)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
        }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        onDispose {
            runCatching { context.unregisterReceiver(receiver) }
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                currentHour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(Unit) {
        while (true) {
            currentHour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
            val nowMs = System.currentTimeMillis()
            val delayUntilNextMinute = (60_000L - (nowMs % 60_000L)).coerceAtLeast(1_000L) + 50L
            delay(delayUntilNextMinute)
        }
    }

    val greeting = remember(currentHour) { resolveTimeGreeting(currentHour) }

    val allTracks = (tracksState as? UiState.Success)?.data ?: emptyList()
    val filteredTracks = remember(allTracks, selectedGenre) {
        if (selectedGenre == "All") allTracks
        else allTracks.filter { it.genre.equals(selectedGenre, ignoreCase = true) }
    }

    val catalogueGenres = remember(genresState, allTracks) {
        val fromGenres = (genresState as? UiState.Success)?.data?.map { it.name }.orEmpty()
        val fromTracks = allTracks.map { it.genre }.filter { it.isNotBlank() }
        val defaults = listOf("Afrobeat", "Gospel", "Hip-hop", "Kadongo Kamu")
        listOf("All") + (defaults + fromGenres + fromTracks).distinctBy { it.lowercase() }
    }

    val bannerTracks = remember(filteredTracks) {
        val featured = filteredTracks.filter { it.featured }
        val trending = filteredTracks.filter { it.trending }
        (featured + trending + filteredTracks)
            .distinctBy { it.id }
            .take(5)
    }
    val trendingTracks = remember(filteredTracks) {
        filteredTracks
            .filter { it.trending }
            .sortedWith(
                compareBy<Track> { it.trendingOrder ?: Int.MAX_VALUE }
                    .thenByDescending { it.createdAt?.toDate()?.time ?: 0L }
            )
    }
    val newReleases = remember(filteredTracks) {
        filteredTracks.sortedByDescending { it.createdAt ?: Timestamp(0, 0) }.take(10)
    }
    val recommendedTracks = remember(filteredTracks) {
        filteredTracks.take(10)
    }
    val recentEntries = (historyState as? UiState.Success)?.data
        ?.sortedByDescending { it.playedAt ?: Timestamp(0, 0) }
        .orEmpty()
    val rawArtists = (artistsState as? UiState.Success)?.data.orEmpty()
    val artists = remember(rawArtists) {
        rawArtists.sortedWith(
            compareByDescending<Artist> { it.trending }
                .thenBy { it.popularOrder ?: Int.MAX_VALUE }
                .thenByDescending { it.playCount }
                .thenBy { it.name.lowercase() }
        )
    }
    val playlists = (playlistsState as? UiState.Success)?.data.orEmpty()

    val trimmedSearch = searchQuery.trim()
    val searchTrackPool = remember(playableTracks, allTracks) {
        if (playableTracks.isNotEmpty()) playableTracks else allTracks
    }
    val searchedTracks = remember(trimmedSearch, searchTrackPool) {
        if (trimmedSearch.isEmpty()) emptyList()
        else searchTrackPool.filter {
            it.title.contains(trimmedSearch, ignoreCase = true) ||
                it.artistName.contains(trimmedSearch, ignoreCase = true) ||
                it.album.contains(trimmedSearch, ignoreCase = true) ||
                it.genre.contains(trimmedSearch, ignoreCase = true)
        }
    }
    val searchedArtists = remember(trimmedSearch, artists) {
        if (trimmedSearch.isEmpty()) emptyList()
        else artists.filter {
            it.name.contains(trimmedSearch, ignoreCase = true) ||
                it.primaryGenre.contains(trimmedSearch, ignoreCase = true)
        }
    }
    val searchedPlaylists = remember(trimmedSearch, playlists) {
        if (trimmedSearch.isEmpty()) emptyList()
        else playlists.filter {
            it.name.contains(trimmedSearch, ignoreCase = true) ||
                it.ownerName.contains(trimmedSearch, ignoreCase = true)
        }
    }

    val pullToRefreshState = rememberPullToRefreshState()
    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = { onRefresh?.invoke() },
        state = pullToRefreshState,
        indicator = {
            if (onRefresh != null) {
                PullToRefreshDefaults.Indicator(
                    state = pullToRefreshState,
                    isRefreshing = isRefreshing,
                    containerColor = BgSecondary,
                    color = MintAccent,
                    modifier = Modifier.align(Alignment.TopCenter)
                )
            }
        },
        modifier = modifier
            .fillMaxSize()
            .testTag("home_pull_to_refresh")
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("home_screen_list"),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = bottomContentPadding),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
        // Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "VISHIFY UG",
                        style = MaterialTheme.typography.labelLarge,
                        color = MintAccent
                    )
                    Text(
                        text = "$greeting, ${userProfile?.displayName?.split(" ")?.firstOrNull() ?: "Listener"}",
                        style = MaterialTheme.typography.headlineMedium,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("home_greeting_text")
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconButton(
                        onClick = onOpenNotifications,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(BgSecondary.copy(alpha = 0.8f))
                            .border(1.dp, GlassStroke, CircleShape)
                            .testTag("home_notifications_button")
                    ) {
                        BadgedBox(
                            badge = {
                                if (unreadNotificationsCount > 0) {
                                    Badge(containerColor = ErrorAccent, contentColor = TextPrimary) {
                                        Text("$unreadNotificationsCount")
                                    }
                                }
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Notifications,
                                contentDescription = "Notifications",
                                tint = TextPrimary
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(PurpleAccent.copy(alpha = 0.25f))
                            .border(1.dp, MintAccent.copy(alpha = 0.5f), CircleShape)
                            .clickable(onClick = onOpenProfile)
                            .testTag("home_avatar_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        AvatarArtwork(
                            avatarUrl = userProfile?.avatarUrl,
                            contentDescription = "User avatar",
                            iconSize = 24.dp
                        )
                    }
                }
            }
        }

        // Interactive Search Bar
        item {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchQueryChange,
                placeholder = {
                    Text(
                        text = stringResource(id = R.string.search_hint),
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                leadingIcon = {
                    IconButton(
                        onClick = {
                            keyboardController?.hide()
                            if (trimmedSearch.isNotEmpty()) {
                                onSaveRecentSearch(trimmedSearch)
                            } else {
                                onOpenSearch()
                            }
                        },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(Icons.Rounded.Search, contentDescription = "Search", tint = MintAccent)
                    }
                },
                trailingIcon = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(
                                onClick = { onSearchQueryChange("") },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("home_search_clear_button")
                            ) {
                                Icon(Icons.Rounded.Clear, contentDescription = "Clear search", tint = TextSecondary)
                            }
                        }
                        IconButton(
                            onClick = {
                                if (trimmedSearch.isNotEmpty()) {
                                    onSaveRecentSearch(trimmedSearch)
                                }
                                onOpenSearch()
                            },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("home_search_filters_button")
                        ) {
                            Icon(Icons.Rounded.Tune, contentDescription = "Open full search", tint = MintAccent)
                        }
                    }
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(
                    onSearch = {
                        keyboardController?.hide()
                        if (trimmedSearch.isNotEmpty()) {
                            onSaveRecentSearch(trimmedSearch)
                        }
                    }
                ),
                shape = CircleShape,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MintAccent,
                    unfocusedBorderColor = GlassStroke,
                    focusedContainerColor = BgSecondary.copy(alpha = 0.88f),
                    unfocusedContainerColor = BgSecondary.copy(alpha = 0.72f),
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("home_search_pill")
            )
        }

        if (trimmedSearch.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Search Results for \"$trimmedSearch\"",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        onClick = {
                            onSaveRecentSearch(trimmedSearch)
                            onOpenSearch()
                        },
                        modifier = Modifier.testTag("home_search_see_all_button")
                    ) {
                        Text("Full Search", color = MintAccent)
                    }
                }
            }

            if (searchedTracks.isEmpty() && searchedArtists.isEmpty() && searchedPlaylists.isEmpty()) {
                item {
                    EmptyGlassState(
                        icon = Icons.Rounded.SearchOff,
                        title = stringResource(id = R.string.empty_search_results),
                        subtitle = "No matching tracks, artists, or playlists for \"$trimmedSearch\"."
                    )
                }
            } else {
                if (searchedTracks.isNotEmpty()) {
                    item {
                        SectionHeader("Matching Songs (${searchedTracks.size})", "Tap to stream immediately")
                    }
                    items(searchedTracks.take(15), key = { "home_search_track_${it.id}" }) { track ->
                        TrackRowItem(
                            track = track,
                            isLiked = track.id in likedTrackIds,
                            isPlayingCurrent = track.id == playingTrackId,
                            isDownloaded = track.id in downloadedTrackIds,
                            canDownload = track.audioUrl.isNotBlank() &&
                                (track.downloadable || (currentUserId.isNotBlank() && track.uploaderId == currentUserId)),
                            onPlay = {
                                onSaveRecentSearch(trimmedSearch)
                                onPlayTrack(track, searchedTracks)
                            },
                            onToggleLike = { onToggleLike(track) },
                            onAddToQueue = { onAddToQueue(track) },
                            onAddToPlaylist = { onAddToPlaylist(track) },
                            onDownloadToApp = { onDownloadTrack(track) },
                            onOpenDetails = {
                                onSaveRecentSearch(trimmedSearch)
                                onOpenTrackDetails(track)
                            },
                            onReport = { onReportTrack(track) }
                        )
                    }
                }

                if (searchedArtists.isNotEmpty()) {
                    item {
                        SectionHeader("Matching Artists (${searchedArtists.size})", "Tap to open artist")
                    }
                    items(searchedArtists.take(10), key = { "home_search_artist_${it.id}" }) { artist ->
                        GlassCard(
                            cornerRadius = 16.dp,
                            onClick = {
                                onSaveRecentSearch(trimmedSearch)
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

                if (searchedPlaylists.isNotEmpty()) {
                    item {
                        SectionHeader("Matching Playlists (${searchedPlaylists.size})", "Tap to open playlist")
                    }
                    items(searchedPlaylists.take(10), key = { "home_search_pl_${it.id}" }) { playlist ->
                        GlassCard(
                            cornerRadius = 16.dp,
                            onClick = {
                                onSaveRecentSearch(trimmedSearch)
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
            }
        } else {
        // Genre Discovery Chips
        item {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(catalogueGenres, key = { it }) { genre ->
                    val selected = genre.equals(selectedGenre, ignoreCase = true)
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectGenre(genre) },
                        label = { Text(genre) },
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

        // Featured Hero
        item {
            when (tracksState) {
                is UiState.Loading -> {
                    GlassCard(modifier = Modifier.fillMaxWidth().height(180.dp), cornerRadius = 24.dp) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = MintAccent)
                        }
                    }
                }
                is UiState.Error -> {
                    EmptyGlassState(
                        icon = Icons.Rounded.MusicNote,
                        title = "Catalogue Unavailable",
                        subtitle = tracksState.message
                    )
                }
                is UiState.Success -> {
                    if (bannerTracks.isEmpty()) {
                        GlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 24.dp) {
                            Box(modifier = Modifier.fillMaxWidth()) {
                                AsyncImage(
                                    model = R.drawable.img_hero_stage_1796640202736,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .matchParentSize()
                                )
                                Box(
                                    modifier = Modifier
                                        .matchParentSize()
                                        .background(
                                            Brush.horizontalGradient(
                                                listOf(
                                                    BgPrimary.copy(alpha = 0.92f),
                                                    BgPrimary.copy(alpha = 0.7f)
                                                )
                                            )
                                        )
                                )
                                Column(modifier = Modifier.padding(20.dp)) {
                                    Text(
                                        text = "VISHIFY UG CATALOGUE",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MintAccent
                                    )
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        text = "No Published Tracks Yet",
                                        style = MaterialTheme.typography.headlineMedium,
                                        color = TextPrimary
                                    )
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        text = "Upload an original track in Studio to share your music with Vishify UG listeners.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = TextSecondary
                                    )
                                    Spacer(Modifier.height(14.dp))
                                    PlayNowGradientButton(
                                        text = "Upload Track",
                                        icon = Icons.Rounded.Upload,
                                        onClick = onOpenUploadStudio
                                    )
                                }
                            }
                        }
                    } else {
                        val pagerState = rememberPagerState(pageCount = { bannerTracks.size })
                        val bannerScope = rememberCoroutineScope()
                        val isBannerDragged by pagerState.interactionSource.collectIsDraggedAsState()
                        val bannerIdsKey = remember(bannerTracks) { bannerTracks.map { it.id } }
                        LaunchedEffect(bannerIdsKey) {
                            if (pagerState.currentPage >= bannerTracks.size && bannerTracks.isNotEmpty()) {
                                pagerState.scrollToPage(0)
                            }
                        }
                        LaunchedEffect(bannerIdsKey, isBannerDragged) {
                            if (bannerTracks.size > 1 && !isBannerDragged) {
                                while (true) {
                                    delay(4000L)
                                    if (!pagerState.isScrollInProgress) {
                                        val nextPage = (pagerState.currentPage + 1) % bannerTracks.size
                                        pagerState.animateScrollToPage(
                                            page = nextPage,
                                            animationSpec = tween(durationMillis = 650, easing = FastOutSlowInEasing)
                                        )
                                    }
                                }
                            }
                        }
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            HorizontalPager(
                                state = pagerState,
                                pageSpacing = 12.dp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("home_featured_hero_pager")
                            ) { page ->
                                val slideTrack = bannerTracks[page]
                                GlassCard(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag(
                                            if (page == pagerState.currentPage) "home_featured_hero"
                                            else "home_featured_hero_${slideTrack.id}"
                                        ),
                                    cornerRadius = 24.dp
                                ) {
                                    Box(modifier = Modifier.fillMaxWidth()) {
                                        AsyncImage(
                                            model = R.drawable.img_hero_stage_1796640202736,
                                            contentDescription = null,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.matchParentSize()
                                        )
                                        Box(
                                            modifier = Modifier
                                                .matchParentSize()
                                                .background(
                                                    Brush.linearGradient(
                                                        listOf(
                                                            BgPrimary.copy(alpha = 0.92f),
                                                            PurpleAccent.copy(alpha = 0.28f),
                                                            BgPrimary.copy(alpha = 0.85f)
                                                        )
                                                    )
                                                )
                                        )
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(18.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            TrackArtwork(
                                                coverUrl = slideTrack.coverUrl,
                                                contentDescription = slideTrack.title,
                                                modifier = Modifier.size(104.dp),
                                                cornerRadius = 18.dp
                                            )
                                            Spacer(Modifier.width(16.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = when {
                                                        slideTrack.featured -> "FEATURED TRACK"
                                                        slideTrack.trending -> "TRENDING NOW"
                                                        else -> "SPOTLIGHT"
                                                    },
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = MintAccent
                                                )
                                                Spacer(Modifier.height(4.dp))
                                                Text(
                                                    text = slideTrack.title,
                                                    style = MaterialTheme.typography.headlineMedium,
                                                    color = TextPrimary,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = slideTrack.artistName,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = TextSecondary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Spacer(Modifier.height(12.dp))
                                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                    PlayNowGradientButton(
                                                        text = "Play Now",
                                                        onClick = { onPlayTrack(slideTrack, filteredTracks) }
                                                    )
                                                    OutlinedButton(
                                                        onClick = { onOpenTrackDetails(slideTrack) },
                                                        shape = CircleShape,
                                                        border = BorderStroke(1.dp, GlassStroke)
                                                    ) {
                                                        Icon(
                                                            Icons.Rounded.Explore,
                                                            contentDescription = "Explore",
                                                            tint = TextPrimary,
                                                            modifier = Modifier.size(18.dp)
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                        val canDownloadFeatured = slideTrack.audioUrl.isNotBlank() &&
                                            (slideTrack.downloadable || (currentUserId.isNotBlank() && slideTrack.uploaderId == currentUserId))
                                        if (canDownloadFeatured) {
                                            val isFeaturedDownloaded = slideTrack.id in downloadedTrackIds
                                            IconButton(
                                                onClick = { onDownloadTrack(slideTrack) },
                                                modifier = Modifier
                                                    .align(Alignment.TopEnd)
                                                    .padding(6.dp)
                                                    .minimumInteractiveComponentSize()
                                                    .testTag("download_featured_track_${slideTrack.id}")
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(34.dp)
                                                        .clip(CircleShape)
                                                        .background(BgPrimary.copy(alpha = 0.78f))
                                                        .border(
                                                            1.dp,
                                                            if (isFeaturedDownloaded) MintAccent.copy(alpha = 0.6f) else GlassStroke,
                                                            CircleShape
                                                        ),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Icon(
                                                        imageVector = if (isFeaturedDownloaded) Icons.Rounded.CheckCircle else Icons.Rounded.Download,
                                                        contentDescription = if (isFeaturedDownloaded) "Download options (Saved offline)" else "Download featured track",
                                                        tint = if (isFeaturedDownloaded) MintAccent else TextPrimary,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            if (bannerTracks.size > 1) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.testTag("home_banner_indicators")
                                ) {
                                    repeat(bannerTracks.size) { idx ->
                                        val isCurrent = pagerState.currentPage == idx
                                        val pillWidth by animateDpAsState(
                                            targetValue = if (isCurrent) 22.dp else 8.dp,
                                            label = "banner_indicator_width"
                                        )
                                        Box(
                                            modifier = Modifier
                                                .height(8.dp)
                                                .width(pillWidth)
                                                .clip(CircleShape)
                                                .background(if (isCurrent) MintAccent else GlassStroke)
                                                .clickable {
                                                    bannerScope.launch {
                                                        pagerState.animateScrollToPage(
                                                            page = idx,
                                                            animationSpec = tween(durationMillis = 650, easing = FastOutSlowInEasing)
                                                        )
                                                    }
                                                }
                                                .testTag("home_banner_indicator_$idx")
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Suggested for You (Firestore Listening Habit Analysis + Local Tracks)
        item {
            val subtitle = when {
                suggestedForYouState.hasHabitSignals && suggestedForYouState.topGenres.isNotEmpty() ->
                    "Based on your ${suggestedForYouState.topGenres.take(2).joinToString(" & ")} habits"
                suggestedForYouState.hasHabitSignals ->
                    "Personalized from your Firestore listening history"
                else ->
                    "Relevant local & offline tracks ready to play"
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("suggested_for_you_section"),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = MintAccent,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "Suggested for You",
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.Bold,
                                color = TextPrimary
                            )
                        }
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextMuted
                        )
                    }
                    if (suggestedForYouState.localTrackCount > 0) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(MintContainer)
                                .border(1.dp, MintAccent.copy(alpha = 0.45f), RoundedCornerShape(50))
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = "${suggestedForYouState.localTrackCount} Local",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MintAccent
                            )
                        }
                    }
                }

                if (suggestedForYouState.topGenres.isNotEmpty() || suggestedForYouState.topArtists.isNotEmpty()) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(suggestedForYouState.topGenres, key = { "habit_genre_$it" }) { habitGenre ->
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(50))
                                    .background(PurpleContainer.copy(alpha = 0.72f))
                                    .border(1.dp, PurpleAccent.copy(alpha = 0.35f), RoundedCornerShape(50))
                                    .clickable { onSelectGenre(habitGenre) }
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "Top vibe: $habitGenre",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = PurpleAccent,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                        items(suggestedForYouState.topArtists, key = { "habit_artist_$it" }) { habitArtist ->
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(BgSecondary)
                                    .border(1.dp, GlassStroke, RoundedCornerShape(50))
                                    .padding(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = "Artist affinity: $habitArtist",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary
                                )
                            }
                        }
                    }
                }
            }
        }

        if (suggestedForYouState.suggestions.isEmpty()) {
            item {
                EmptyGlassState(
                    icon = Icons.Rounded.AutoAwesome,
                    title = "Building your personal mix",
                    subtitle = "Stream tracks or download songs offline to unlock tailored local suggestions."
                )
            }
        } else {
            item {
                val suggestedPlayQueue = remember(suggestedForYouState.suggestions) {
                    suggestedForYouState.suggestions.map { it.track }
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(suggestedForYouState.suggestions, key = { "sug_${it.track.id}" }) { suggestion: SuggestedTrack ->
                        val track = suggestion.track
                        val isPlayingCurrent = track.id == playingTrackId
                        val canDownloadSuggested = track.audioUrl.isNotBlank() &&
                            (track.downloadable || (currentUserId.isNotBlank() && track.uploaderId == currentUserId))
                        GlassCard(
                            modifier = Modifier
                                .width(184.dp)
                                .testTag("suggested_track_${track.id}"),
                            cornerRadius = 20.dp,
                            onClick = { onPlayTrack(track, suggestedPlayQueue) }
                        ) {
                            Column(modifier = Modifier.padding(11.dp)) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(132.dp)
                                ) {
                                    TrackArtwork(
                                        coverUrl = track.coverUrl,
                                        contentDescription = track.title,
                                        modifier = Modifier.fillMaxSize(),
                                        cornerRadius = 14.dp
                                    )
                                    val badgeText = when {
                                        suggestion.isDownloaded -> "OFFLINE"
                                        suggestion.isLocalAsset -> "LOCAL"
                                        suggestion.matchPercent > 0 -> "${suggestion.matchPercent}% MATCH"
                                        else -> track.genre.ifBlank { "UG" }.uppercase()
                                    }
                                    Row(
                                        modifier = Modifier
                                            .align(Alignment.TopStart)
                                            .padding(6.dp)
                                            .clip(RoundedCornerShape(50))
                                            .background(BgPrimary.copy(alpha = 0.84f))
                                            .border(
                                                1.dp,
                                                if (suggestion.isLocalAsset) MintAccent.copy(alpha = 0.55f) else PurpleAccent.copy(alpha = 0.55f),
                                                RoundedCornerShape(50)
                                            )
                                            .padding(horizontal = 8.dp, vertical = 3.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        if (suggestion.isDownloaded) {
                                            Icon(
                                                imageVector = Icons.Rounded.OfflinePin,
                                                contentDescription = null,
                                                tint = MintAccent,
                                                modifier = Modifier.size(12.dp)
                                            )
                                        }
                                        Text(
                                            text = badgeText,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = if (suggestion.isLocalAsset) MintAccent else PurpleAccent
                                        )
                                    }

                                    if (canDownloadSuggested) {
                                        IconButton(
                                            onClick = { onDownloadTrack(track) },
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .minimumInteractiveComponentSize()
                                                .testTag("download_suggested_${track.id}")
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(30.dp)
                                                    .clip(CircleShape)
                                                    .background(BgPrimary.copy(alpha = 0.78f))
                                                    .border(
                                                        1.dp,
                                                        if (suggestion.isDownloaded) MintAccent.copy(alpha = 0.6f) else GlassStroke,
                                                        CircleShape
                                                    ),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = if (suggestion.isDownloaded) Icons.Rounded.CheckCircle else Icons.Rounded.Download,
                                                    contentDescription = if (suggestion.isDownloaded) "Saved offline" else "Download suggested track",
                                                    tint = if (suggestion.isDownloaded) MintAccent else TextPrimary,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        }
                                    }

                                    IconButton(
                                        onClick = { onAddToPlaylist(track) },
                                        modifier = Modifier
                                            .align(Alignment.BottomEnd)
                                            .minimumInteractiveComponentSize()
                                            .testTag("add_to_playlist_suggested_${track.id}")
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(30.dp)
                                                .clip(CircleShape)
                                                .background(BgPrimary.copy(alpha = 0.82f))
                                                .border(1.dp, PurpleAccent.copy(alpha = 0.65f), CircleShape),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Rounded.PlaylistAdd,
                                                contentDescription = "Add suggested track to playlist",
                                                tint = PurpleAccent,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                }
                                Spacer(Modifier.height(9.dp))
                                Text(
                                    text = track.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (isPlayingCurrent) MintAccent else TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = track.artistName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = suggestion.reason,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (suggestion.isLocalAsset) MintAccent else PurpleAccent,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        // Recently Played
        item { SectionHeader("Recently Played", "From your listening history") }
        if (recentEntries.isEmpty()) {
            item {
                EmptyGlassState(
                    icon = Icons.Rounded.GraphicEq,
                    title = "No recently played tracks",
                    subtitle = "Tracks you stream appear here automatically."
                )
            }
        } else {
            item {
                val recentLookupPool = remember(playableTracks, allTracks) {
                    if (playableTracks.isNotEmpty()) playableTracks else allTracks
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(recentEntries.take(10), key = { it.id }) { entry ->
                        val matchedTrack = recentLookupPool.firstOrNull { it.id == entry.trackId }
                        val canDownloadRecent = matchedTrack != null &&
                            matchedTrack.audioUrl.isNotBlank() &&
                            (matchedTrack.downloadable || (currentUserId.isNotBlank() && matchedTrack.uploaderId == currentUserId))
                        val isRecentDownloaded = matchedTrack != null && matchedTrack.id in downloadedTrackIds
                        GlassCard(
                            modifier = Modifier.width(148.dp),
                            cornerRadius = 18.dp,
                            onClick = {
                                if (matchedTrack != null && matchedTrack.audioUrl.isNotBlank()) {
                                    onPlayTrack(matchedTrack, recentLookupPool)
                                } else {
                                    onTrackUnavailable("\"${entry.title}\" is no longer available in the catalogue.")
                                }
                            }
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(124.dp)
                                ) {
                                    TrackArtwork(
                                        coverUrl = entry.coverUrl,
                                        contentDescription = entry.title,
                                        modifier = Modifier.fillMaxSize(),
                                        cornerRadius = 12.dp
                                    )
                                    if (canDownloadRecent && matchedTrack != null) {
                                        IconButton(
                                            onClick = { onDownloadTrack(matchedTrack) },
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .minimumInteractiveComponentSize()
                                                .testTag("download_recent_${matchedTrack.id}")
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(30.dp)
                                                    .clip(CircleShape)
                                                    .background(BgPrimary.copy(alpha = 0.78f))
                                                    .border(
                                                        1.dp,
                                                        if (isRecentDownloaded) MintAccent.copy(alpha = 0.6f) else GlassStroke,
                                                        CircleShape
                                                    ),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = if (isRecentDownloaded) Icons.Rounded.CheckCircle else Icons.Rounded.Download,
                                                    contentDescription = if (isRecentDownloaded) "Download options (Saved offline)" else "Download track",
                                                    tint = if (isRecentDownloaded) MintAccent else TextPrimary,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        }
                                    }
                                    if (matchedTrack != null) {
                                        IconButton(
                                            onClick = { onAddToPlaylist(matchedTrack) },
                                            modifier = Modifier
                                                .align(Alignment.BottomEnd)
                                                .minimumInteractiveComponentSize()
                                                .testTag("add_to_playlist_recent_${matchedTrack.id}")
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(30.dp)
                                                    .clip(CircleShape)
                                                    .background(BgPrimary.copy(alpha = 0.82f))
                                                    .border(1.dp, PurpleAccent.copy(alpha = 0.65f), CircleShape),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = Icons.AutoMirrored.Rounded.PlaylistAdd,
                                                    contentDescription = "Add recent track to playlist",
                                                    tint = PurpleAccent,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    text = entry.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = entry.artistName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        // Trending
        item { SectionHeader("Trending", "Hot across Vishify UG") }
        if (trendingTracks.isEmpty()) {
            item {
                EmptyGlassState(
                    icon = Icons.Rounded.MusicNote,
                    title = "No trending tracks yet",
                    subtitle = "Approved tracks marked trending appear here."
                )
            }
        } else {
            items(trendingTracks, key = { "trending_${it.id}" }) { track ->
                TrackRowItem(
                    track = track,
                    isLiked = track.id in likedTrackIds,
                    isPlayingCurrent = track.id == playingTrackId,
                    isDownloaded = track.id in downloadedTrackIds,
                    canDownload = track.audioUrl.isNotBlank() &&
                        (track.downloadable || (currentUserId.isNotBlank() && track.uploaderId == currentUserId)),
                    onPlay = { onPlayTrack(track, trendingTracks) },
                    onToggleLike = { onToggleLike(track) },
                    onAddToQueue = { onAddToQueue(track) },
                    onAddToPlaylist = { onAddToPlaylist(track) },
                    onDownloadToApp = { onDownloadTrack(track) },
                    onOpenDetails = { onOpenTrackDetails(track) },
                    onReport = { onReportTrack(track) }
                )
            }
        }

        // New Releases
        item { SectionHeader("New Releases", "Fresh additions to the catalogue") }
        if (newReleases.isEmpty()) {
            item {
                EmptyGlassState(
                    icon = Icons.Rounded.Album,
                    title = "No new releases",
                    subtitle = "Check back after new tracks are published."
                )
            }
        } else {
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(newReleases, key = { "new_${it.id}" }) { track ->
                        val canDownloadNew = track.audioUrl.isNotBlank() &&
                            (track.downloadable || (currentUserId.isNotBlank() && track.uploaderId == currentUserId))
                        val isNewDownloaded = track.id in downloadedTrackIds
                        GlassCard(
                            modifier = Modifier.width(156.dp),
                            cornerRadius = 18.dp,
                            onClick = { onPlayTrack(track, newReleases) }
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(132.dp)
                                ) {
                                    TrackArtwork(
                                        coverUrl = track.coverUrl,
                                        contentDescription = track.title,
                                        modifier = Modifier.fillMaxSize(),
                                        cornerRadius = 12.dp
                                    )
                                    if (canDownloadNew) {
                                        IconButton(
                                            onClick = { onDownloadTrack(track) },
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .minimumInteractiveComponentSize()
                                                .testTag("download_new_release_${track.id}")
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(30.dp)
                                                    .clip(CircleShape)
                                                    .background(BgPrimary.copy(alpha = 0.78f))
                                                    .border(
                                                        1.dp,
                                                        if (isNewDownloaded) MintAccent.copy(alpha = 0.6f) else GlassStroke,
                                                        CircleShape
                                                    ),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = if (isNewDownloaded) Icons.Rounded.CheckCircle else Icons.Rounded.Download,
                                                    contentDescription = if (isNewDownloaded) "Download options (Saved offline)" else "Download track",
                                                    tint = if (isNewDownloaded) MintAccent else TextPrimary,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        }
                                    }

                                    IconButton(
                                        onClick = { onAddToPlaylist(track) },
                                        modifier = Modifier
                                            .align(Alignment.BottomEnd)
                                            .minimumInteractiveComponentSize()
                                            .testTag("add_to_playlist_new_${track.id}")
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(30.dp)
                                                .clip(CircleShape)
                                                .background(BgPrimary.copy(alpha = 0.82f))
                                                .border(1.dp, PurpleAccent.copy(alpha = 0.65f), CircleShape),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Rounded.PlaylistAdd,
                                                contentDescription = "Add new release to playlist",
                                                tint = PurpleAccent,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                }
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    text = track.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = if (track.id == playingTrackId) MintAccent else TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = track.artistName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = track.genre,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = PurpleAccent
                                )
                            }
                        }
                    }
                }
            }
        }

        // Recommended Music
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Recommended Music",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary
                    )
                    Text(
                        text = "Curated from real catalogue records",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextMuted
                    )
                }
                androidx.compose.material3.TextButton(
                    onClick = onOpenAllSongs,
                    modifier = Modifier.testTag("home_view_all_songs_button")
                ) {
                    Text("All Songs", color = MintAccent)
                }
            }
        }
        if (recommendedTracks.isEmpty()) {
            item {
                EmptyGlassState(
                    icon = Icons.Rounded.MusicNote,
                    title = "Nothing in \"$selectedGenre\" yet",
                    subtitle = "Switch genres or upload a track to grow this category."
                )
            }
        } else {
            items(recommendedTracks, key = { "rec_${it.id}" }) { track ->
                TrackRowItem(
                    track = track,
                    isLiked = track.id in likedTrackIds,
                    isPlayingCurrent = track.id == playingTrackId,
                    isDownloaded = track.id in downloadedTrackIds,
                    canDownload = track.downloadable || (currentUserId.isNotBlank() && track.uploaderId == currentUserId),
                    onPlay = { onPlayTrack(track, recommendedTracks) },
                    onToggleLike = { onToggleLike(track) },
                    onAddToQueue = { onAddToQueue(track) },
                    onAddToPlaylist = { onAddToPlaylist(track) },
                    onDownloadToApp = { onDownloadTrack(track) },
                    onOpenDetails = { onOpenTrackDetails(track) },
                    onReport = { onReportTrack(track) }
                )
            }
        }

        // Popular Artists (Draggable Tiles)
        item {
            SectionHeader(
                title = "Popular Artists",
                subtitle = if (artists.size > 1) "Tap to open • Hold & drag tiles to reorder" else "Registered Vishify UG creators"
            )
        }
        if (artists.isEmpty()) {
            item {
                EmptyGlassState(
                    icon = Icons.Rounded.Person,
                    title = "No artists registered",
                    subtitle = "Artists added to the catalogue will appear here."
                )
            }
        } else {
            item {
                val orderedArtists = remember { mutableStateListOf<Artist>() }
                var draggedArtistId by remember { mutableStateOf<String?>(null) }
                var dragOffsetX by remember { mutableFloatStateOf(0f) }

                LaunchedEffect(artists, draggedArtistId) {
                    if (draggedArtistId == null) {
                        orderedArtists.clear()
                        orderedArtists.addAll(artists)
                    }
                }

                val density = LocalDensity.current
                val tileStridePx = with(density) { (116.dp + 12.dp).toPx() }
                val swapThresholdPx = tileStridePx * 0.55f

                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.testTag("popular_artists_row")
                ) {
                    items(orderedArtists, key = { it.id }) { artist ->
                        val isDragged = draggedArtistId == artist.id
                        GlassCard(
                            modifier = Modifier
                                .width(116.dp)
                                .animateItem()
                                .graphicsLayer {
                                    scaleX = if (isDragged) 1.06f else 1f
                                    scaleY = if (isDragged) 1.06f else 1f
                                    translationX = if (isDragged) dragOffsetX else 0f
                                    shadowElevation = if (isDragged) 16f else 0f
                                }
                                .then(
                                    if (isDragged) {
                                        Modifier.border(
                                            1.5.dp,
                                            MintAccent,
                                            RoundedCornerShape(18.dp)
                                        )
                                    } else {
                                        Modifier
                                    }
                                )
                                .pointerInput(artist.id, orderedArtists.size) {
                                    if (orderedArtists.size <= 1) return@pointerInput
                                    detectDragGesturesAfterLongPress(
                                        onDragStart = {
                                            draggedArtistId = artist.id
                                            dragOffsetX = 0f
                                        },
                                        onDragEnd = {
                                            draggedArtistId = null
                                            dragOffsetX = 0f
                                            onReorderArtists(orderedArtists.toList())
                                        },
                                        onDragCancel = {
                                            draggedArtistId = null
                                            dragOffsetX = 0f
                                        },
                                        onDrag = { change, dragAmount ->
                                            change.consume()
                                            dragOffsetX += dragAmount.x
                                            val currentIdx = orderedArtists.indexOfFirst { it.id == artist.id }
                                            if (currentIdx >= 0) {
                                                if (dragOffsetX > swapThresholdPx && currentIdx < orderedArtists.lastIndex) {
                                                    val moved = orderedArtists.removeAt(currentIdx)
                                                    orderedArtists.add(currentIdx + 1, moved)
                                                    dragOffsetX -= tileStridePx
                                                } else if (dragOffsetX < -swapThresholdPx && currentIdx > 0) {
                                                    val moved = orderedArtists.removeAt(currentIdx)
                                                    orderedArtists.add(currentIdx - 1, moved)
                                                    dragOffsetX += tileStridePx
                                                }
                                            }
                                        }
                                    )
                                }
                                .testTag("popular_artist_circle_${artist.id}"),
                            cornerRadius = 18.dp,
                            onClick = { if (draggedArtistId == null) onOpenArtist(artist) }
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp, vertical = 10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Box(modifier = Modifier.fillMaxWidth()) {
                                    if (orderedArtists.size > 1) {
                                        Icon(
                                            imageVector = Icons.Rounded.DragIndicator,
                                            contentDescription = "Hold to drag artist tile",
                                            tint = if (isDragged) MintAccent else TextMuted.copy(alpha = 0.7f),
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .size(14.dp)
                                        )
                                    }
                                    ArtistCircleAvatar(
                                        imageUrl = artist.imageUrl,
                                        contentDescription = artist.name,
                                        modifier = Modifier
                                            .size(84.dp)
                                            .align(Alignment.Center)
                                    )
                                }
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    text = if (artist.verified) "${artist.name} ✓" else artist.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (isDragged) MintAccent else TextPrimary,
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.height(4.dp))
                                Surface(
                                    color = if (artist.trending) MintAccent.copy(alpha = 0.14f) else PurpleAccent.copy(alpha = 0.14f),
                                    shape = CircleShape,
                                    border = BorderStroke(
                                        1.dp,
                                        if (artist.trending) MintAccent.copy(alpha = 0.4f) else PurpleAccent.copy(alpha = 0.35f)
                                    )
                                ) {
                                    Text(
                                        text = if (artist.trending) "Popular • ${artist.primaryGenre}" else artist.primaryGenre.ifBlank { "Artist" },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (artist.trending) MintAccent else PurpleAccent,
                                        textAlign = TextAlign.Center,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Featured Playlists
        item { SectionHeader("Featured Playlists", "Public community collections") }
        if (playlists.isEmpty()) {
            item {
                EmptyGlassState(
                    icon = Icons.Rounded.QueueMusic,
                    title = "No public playlists yet",
                    subtitle = "Create a public playlist in Library to share with listeners."
                )
            }
        } else {
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(playlists, key = { it.id }) { playlist ->
                        GlassCard(
                            modifier = Modifier.width(164.dp),
                            cornerRadius = 18.dp,
                            onClick = { onOpenPlaylist(playlist) }
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                TrackArtwork(
                                    coverUrl = playlist.coverUrl,
                                    contentDescription = playlist.name,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(128.dp),
                                    cornerRadius = 12.dp
                                )
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    text = playlist.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${playlist.trackIds.size} tracks • ${playlist.ownerName}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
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
}

@Composable
private fun SectionHeader(title: String, subtitle: String) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = title,
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = TextPrimary
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = TextMuted
        )
    }
}

internal fun resolveTimeGreeting(hour: Int): String {
    val normalized = ((hour % 24) + 24) % 24
    return when (normalized) {
        in 5..11 -> "Good morning"
        in 12..16 -> "Good afternoon"
        in 17..20 -> "Good evening"
        else -> "Good night"
    }
}
