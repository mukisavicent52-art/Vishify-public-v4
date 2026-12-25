package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.compose.SubcomposeAsyncImage
import com.example.R
import com.example.data.model.MusicTrack
import com.example.ui.theme.BgPrimary
import com.example.ui.theme.BgSecondary
import com.example.ui.theme.GlassStroke
import com.example.ui.theme.MintAccent
import com.example.ui.theme.PurpleAccent
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

/**
 * Thumbnail component that displays remote/local artwork when present, or the
 * Vishify UG app icon cover while unavailable or when coverUrl is absent.
 */
@Composable
fun MusicTrackThumbnail(
    coverUrl: String?,
    title: String,
    isPlaying: Boolean = false,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 12.dp
) {
    val shape = RoundedCornerShape(cornerRadius)
    val isOnline = rememberIsOnline()
    val request = rememberOfflineAwareImageRequest(coverUrl, isOnline)

    Box(
        modifier = modifier
            .clip(shape)
            .border(1.dp, if (isPlaying) MintAccent.copy(alpha = 0.6f) else GlassStroke, shape),
        contentAlignment = Alignment.Center
    ) {
        if (request == null) {
            AsyncImage(
                model = R.drawable.vishify_launcher_mark_1796690134778,
                contentDescription = "$title app icon cover",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            if (isPlaying) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(BgPrimary.copy(alpha = 0.45f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.GraphicEq,
                        contentDescription = "Currently playing",
                        tint = MintAccent,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        } else {
            SubcomposeAsyncImage(
                model = request,
                contentDescription = "$title thumbnail",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
                loading = {
                    SkeletonImagePlaceholder(
                        isOfflineUncached = false,
                        isFailed = false
                    )
                },
                error = {
                    AsyncImage(
                        model = R.drawable.vishify_launcher_mark_1796690134778,
                        contentDescription = "$title app icon cover",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            )
            if (isPlaying) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(BgPrimary.copy(alpha = 0.45f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.GraphicEq,
                        contentDescription = "Currently playing",
                        tint = MintAccent,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
    }
}

/**
 * Individual track row displaying a thumbnail placeholder/cover, song title, artist name,
 * optional album title, and formatted duration.
 */
@Composable
fun MusicTrackListItem(
    track: MusicTrack,
    isPlaying: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isLiked: Boolean = false,
    isDownloaded: Boolean = false,
    onToggleLike: (() -> Unit)? = null,
    onAddToPlaylist: (() -> Unit)? = null,
    onDownloadClick: (() -> Unit)? = null
) {
    GlassCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("music_track_item_${track.id}"),
        cornerRadius = 16.dp,
        onClick = onClick
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            MusicTrackThumbnail(
                coverUrl = track.coverUrl,
                title = track.title,
                isPlaying = isPlaying,
                modifier = Modifier.size(54.dp),
                cornerRadius = 12.dp
            )

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isPlaying) MintAccent else TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = track.artist.ifBlank { "Unknown Artist" },
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val metadata = buildString {
                    if (track.album.isNotBlank()) {
                        append(track.album)
                        append(" • ")
                    } else if (track.genre.isNotBlank()) {
                        append(track.genre)
                        append(" • ")
                    }
                    append(if (track.duration > 0L) formatDuration(track.duration) else "--:--")
                }
                Text(
                    text = metadata,
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (onDownloadClick != null && track.downloadable && track.audioUrl.isNotBlank()) {
                IconButton(
                    onClick = onDownloadClick,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("download_catalog_track_${track.id}")
                ) {
                    Icon(
                        imageVector = if (isDownloaded) Icons.Rounded.CheckCircle else Icons.Rounded.Download,
                        contentDescription = if (isDownloaded) "Download options (Saved offline)" else "Download options",
                        tint = if (isDownloaded) MintAccent else TextSecondary
                    )
                }
            }

            if (onAddToPlaylist != null) {
                IconButton(
                    onClick = onAddToPlaylist,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("add_to_playlist_catalog_${track.id}")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.PlaylistAdd,
                        contentDescription = "Add to playlist",
                        tint = PurpleAccent
                    )
                }
            }

            if (onToggleLike != null) {
                IconButton(
                    onClick = onToggleLike,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(
                        imageVector = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = if (isLiked) "Unlike track" else "Like track",
                        tint = if (isLiked) MintAccent else TextSecondary
                    )
                }
            }
        }
    }
}

/**
 * Reusable LazyColumn component that renders a list of [MusicTrack] items fetched from Firestore,
 * showing a thumbnail placeholder, track title, artist name, album, and duration for each item.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MusicTrackLazyColumn(
    tracks: List<MusicTrack>,
    playingTrackId: String?,
    onTrackClick: (MusicTrack) -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
    likedTrackIds: Set<String> = emptySet(),
    downloadedTrackIds: Set<String> = emptySet(),
    isRefreshing: Boolean = false,
    onRefresh: (() -> Unit)? = null,
    onToggleLike: ((MusicTrack) -> Unit)? = null,
    onAddToPlaylist: ((MusicTrack) -> Unit)? = null,
    onDownloadClick: ((MusicTrack) -> Unit)? = null,
    emptyTitle: String = "No songs in catalogue yet",
    emptySubtitle: String = "Tracks stored in Firestore will appear here.",
    headerContent: (LazyListScope.() -> Unit)? = null
) {
    val listContent: @Composable (Modifier) -> Unit = { listModifier ->
        LazyColumn(
            modifier = listModifier
                .fillMaxSize()
                .testTag("music_track_lazy_column"),
            contentPadding = contentPadding,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            headerContent?.invoke(this)

            if (tracks.isEmpty()) {
                item {
                    EmptyGlassState(
                        icon = Icons.Rounded.Album,
                        title = emptyTitle,
                        subtitle = emptySubtitle
                    )
                }
            } else {
                items(tracks, key = { it.id }) { track ->
                    MusicTrackListItem(
                        track = track,
                        isPlaying = track.id == playingTrackId,
                        isLiked = track.id in likedTrackIds,
                        isDownloaded = track.id in downloadedTrackIds,
                        onClick = { onTrackClick(track) },
                        onToggleLike = onToggleLike?.let { callback -> { callback(track) } },
                        onAddToPlaylist = onAddToPlaylist?.let { callback -> { callback(track) } },
                        onDownloadClick = onDownloadClick?.let { callback -> { callback(track) } }
                    )
                }
            }
        }
    }

    if (onRefresh != null) {
        val pullToRefreshState = rememberPullToRefreshState()
        PullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = onRefresh,
            state = pullToRefreshState,
            indicator = {
                PullToRefreshDefaults.Indicator(
                    state = pullToRefreshState,
                    isRefreshing = isRefreshing,
                    containerColor = BgSecondary,
                    color = MintAccent,
                    modifier = Modifier.align(Alignment.TopCenter)
                )
            },
            modifier = modifier
                .fillMaxSize()
                .testTag("music_track_pull_to_refresh")
        ) {
            listContent(Modifier)
        }
    } else {
        listContent(modifier)
    }
}
