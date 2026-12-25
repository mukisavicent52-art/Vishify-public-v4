package com.example.ui.screens.admin

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Publish
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Unpublished
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.VerifiedUser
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
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.idmanagement.IdEntityType
import com.example.data.lyrics.LyricsManagementUtils
import com.example.data.model.Track
import com.example.data.model.TrackStatus
import com.example.data.model.UserProfile
import com.example.ui.components.ArtistCircleAvatar
import com.example.ui.components.EmptyGlassState
import com.example.ui.components.GlassCard
import com.example.ui.components.TrackArtwork
import com.example.ui.screens.AdminSection
import com.example.ui.theme.BgElevated
import com.example.ui.theme.BgSecondary
import com.example.ui.theme.ErrorAccent
import com.example.ui.theme.MintAccent
import com.example.ui.theme.OnMint
import com.example.ui.theme.PurpleAccent
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarningAccent
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import com.example.data.coverfinder.CoverSearchResult
import com.example.data.coverfinder.SongCoverFinder
import com.example.data.model.Artist
import com.example.data.model.ArtistRole
import com.example.data.model.TrackArtistCredit
import com.example.data.model.TrackArtistFormatter
import com.example.ui.components.AutoCoverFinderDialog
import com.example.ui.components.MultiArtistSelectorCard
import com.example.ui.theme.TealAccent
import kotlinx.coroutines.launch
import com.example.viewmodel.AdminDashboardData

fun LazyListScope.renderOverviewAndCataloguePane(
    section: AdminSection,
    data: AdminDashboardData,
    canWrite: Boolean,
    playingTrackId: String?,
    isPlaybackPlaying: Boolean,
    onNavigateSection: (AdminSection) -> Unit,
    onRefreshDashboard: () -> Unit,
    onTogglePreviewTrack: (Track) -> Unit,
    onOpenEditTrack: (Track) -> Unit,
    onDeleteTrack: (String) -> Unit,
    onPublishTrack: (Track) -> Unit,
    onUnpublishTrack: (Track) -> Unit,
    onApproveTrack: (Track, Boolean, Boolean) -> Unit,
    onSetUnderReview: (Track) -> Unit,
    onRejectTrack: (Track, String) -> Unit,
    onEditTrackMetadata: (
        track: Track, title: String, artistName: String, album: String, genre: String,
        releaseDate: String, trackNumber: Int?, description: String, lyrics: String?,
        coverUrl: String?, explicitContent: Boolean, instrumental: Boolean,
        publicAccess: Boolean, downloadable: Boolean, featured: Boolean,
        trending: Boolean, status: String
    ) -> Unit,
    onCreateTrackWithMedia: (
        title: String, artistName: String, album: String, genre: String,
        audioUri: Uri?, remoteAudioUrl: String, coverUri: Uri?, remoteCoverUrl: String?,
        lyrics: String?, featured: Boolean, trending: Boolean, downloadable: Boolean,
        instrumental: Boolean, status: String, publicAccess: Boolean,
        onStatus: (String) -> Unit, onComplete: (Boolean, String?) -> Unit
    ) -> Unit,
    onCreateTrackWithCollaboration: (
        title: String, artistName: String, album: String, genre: String,
        audioUri: Uri?, remoteAudioUrl: String, coverUri: Uri?, remoteCoverUrl: String?,
        lyrics: String?, featured: Boolean, trending: Boolean, downloadable: Boolean,
        instrumental: Boolean, status: String, publicAccess: Boolean,
        artistCredits: List<TrackArtistCredit>,
        coverSourceUrl: String?, coverSourceProvider: String?, coverAttribution: String?,
        onStatus: (String) -> Unit, onComplete: (Boolean, String?) -> Unit
    ) -> Unit = { title, artist, album, genre, audioUri, remoteAudio, coverUri, remoteCover, lyrics, feat, trend, dl, instr, status, pub, _, _, _, _, onStatus, onComplete ->
        onCreateTrackWithMedia(title, artist, album, genre, audioUri, remoteAudio, coverUri, remoteCover, lyrics, feat, trend, dl, instr, status, pub, onStatus, onComplete)
    },
    prefillTrackDraft: com.example.data.model.MissingSongRequest? = null,
    onClearPrefillTrackDraft: () -> Unit = {},
    dashboardTileOrder: List<String> = emptyList(),
    onSaveDashboardTileOrder: (List<String>) -> Unit = {},
    onResetDashboardTileOrder: () -> Unit = {}
) {
    when (section) {
        AdminSection.DASHBOARD_HOME -> {
            item {
                val publishedCount = data.tracks.count { it.isPublishedPublicTrack }
                val pendingCount = data.tracks.count {
                    it.parsedStatus == TrackStatus.PENDING || it.parsedStatus == TrackStatus.UNDER_REVIEW
                }
                val trendingTracks = data.tracks
                    .filter { it.isPublishedPublicTrack && it.trending }
                    .sortedWith(compareBy<Track> { it.trendingOrder ?: Int.MAX_VALUE }.thenByDescending { it.createdAt?.seconds ?: 0L })
                val popularArtists = data.artists
                    .filter { it.trending }
                    .sortedWith(compareBy<com.example.data.model.Artist> { it.popularOrder ?: Int.MAX_VALUE }.thenBy { it.name.lowercase() })

                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    GlassCard(cornerRadius = 18.dp) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = "Vishify UG Overview",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = TextPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Live counts from Cloud Firestore • Tap any card to manage",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                            OutlinedButton(
                                onClick = onRefreshDashboard,
                                shape = CircleShape,
                                modifier = Modifier.testTag("btn_admin_refresh_dashboard")
                            ) {
                                Icon(Icons.Rounded.Refresh, contentDescription = "Sync Dashboard", tint = MintAccent, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Refresh", color = MintAccent)
                            }
                        }
                    }

                    val pendingSongRequests = data.missingSongRequests.count {
                        it.parsedStatus == com.example.data.model.MissingSongRequestStatus.PENDING
                    }
                    val lyricsBySongId = remember(data.lyricsRecords) {
                        data.lyricsRecords.associateBy { it.songDocId }
                    }
                    val missingLyricsCount = remember(data.tracks, lyricsBySongId) {
                        LyricsManagementUtils.countMissingLyricsForPublishedTracks(data.tracks, lyricsBySongId)
                    }

                    // Phase 11: Exact Universal ID Search (SNG / ART / AUD / COV / IMG / LYR / BAT / ACT / DEL)
                    var universalIdQuery by remember { mutableStateOf("") }
                    val universalMatches = remember(universalIdQuery, data) {
                        val q = universalIdQuery.trim().uppercase()
                        if (q.length < 3) return@remember emptyList<Triple<String, String, AdminSection>>()
                        buildList {
                            data.tracks.forEach { t ->
                                when {
                                    t.songCode.orEmpty().uppercase().contains(q) ->
                                        add(Triple("${t.songCode} • Song", "${t.title} — ${t.artistName}", AdminSection.CATALOGUE))
                                    t.audioAssetId.orEmpty().uppercase().contains(q) ->
                                        add(Triple("${t.audioAssetId} • Audio", "${t.title} (${t.songCode ?: "No SNG"})", AdminSection.MEDIA_LIBRARY))
                                    t.coverAssetId.orEmpty().uppercase().contains(q) ->
                                        add(Triple("${t.coverAssetId} • Cover", "${t.title} (${t.songCode ?: "No SNG"})", AdminSection.COVERS))
                                }
                            }
                            data.artists.forEach { a ->
                                when {
                                    a.artistCode.orEmpty().uppercase().contains(q) ->
                                        add(Triple("${a.artistCode} • Artist", a.name, AdminSection.ARTISTS))
                                    a.imageAssetId.orEmpty().uppercase().contains(q) ->
                                        add(Triple("${a.imageAssetId} • Artist Image", "${a.name} (${a.artistCode ?: "No ART"})", AdminSection.ARTISTS))
                                }
                            }
                            data.lyricsRecords.forEach { l ->
                                if (l.lyricsCode.uppercase().contains(q)) {
                                    add(Triple("${l.lyricsCode} • Lyrics", "${l.songTitle} (${l.songCode}) • ${l.parsedStatus.label}", AdminSection.LYRICS_MANAGEMENT))
                                }
                            }
                            data.lyricsBatches.forEach { b ->
                                if (b.batchCode.uppercase().contains(q)) {
                                    add(Triple("${b.batchCode} • Lyrics Batch", "${b.sourceFile} • ${b.completionStatus}", AdminSection.LYRICS_IMPORT_HISTORY))
                                }
                            }
                            data.deletedRecords.forEach { d ->
                                if (d.deletedCode.uppercase().contains(q) || d.entityCode.uppercase().contains(q)) {
                                    add(Triple("${d.deletedCode} • Deleted (${d.entityCode})", d.displayName, AdminSection.DELETED_RECORDS))
                                }
                            }
                        }.take(12)
                    }
                    GlassCard(cornerRadius = 16.dp, modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = universalIdQuery,
                                onValueChange = { universalIdQuery = it },
                                label = { Text("Universal ID Search (SNG, ART, AUD, COV, IMG, LYR, BAT, DEL)") },
                                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = "Search by permanent ID", tint = MintAccent) },
                                trailingIcon = {
                                    if (universalIdQuery.isNotBlank()) {
                                        IconButton(onClick = { universalIdQuery = "" }) {
                                            Icon(Icons.Rounded.Close, contentDescription = "Clear ID search")
                                        }
                                    }
                                },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("admin_universal_id_search")
                            )
                            if (universalIdQuery.trim().length >= 3) {
                                if (universalMatches.isEmpty()) {
                                    Text(
                                        "No records matched \"${universalIdQuery.trim().uppercase()}\".",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextMuted
                                    )
                                } else {
                                    universalMatches.forEach { (badge, desc, dest) ->
                                        Surface(
                                            color = BgElevated,
                                            shape = RoundedCornerShape(10.dp),
                                            border = BorderStroke(1.dp, MintAccent.copy(alpha = 0.25f)),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .minimumInteractiveComponentSize()
                                                .clickable { onNavigateSection(dest) }
                                        ) {
                                            Row(
                                                Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Column(Modifier.weight(1f)) {
                                                    Text(badge, style = MaterialTheme.typography.labelLarge, color = MintAccent, fontWeight = FontWeight.Bold)
                                                    Text(desc, style = MaterialTheme.typography.bodySmall, color = TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                }
                                                Text("Open →", style = MaterialTheme.typography.labelSmall, color = PurpleAccent, fontWeight = FontWeight.SemiBold)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    val dashboardTiles = remember(
                        data.tracks.size,
                        publishedCount,
                        pendingCount,
                        data.users.size,
                        data.artists.size,
                        data.genres.size,
                        data.playlists.size,
                        trendingTracks.size,
                        popularArtists.size,
                        pendingSongRequests,
                        missingLyricsCount
                    ) {
                        listOf(
                            AdminDashboardTile(
                                id = "total_songs",
                                label = "Total Songs",
                                value = "${data.tracks.size}",
                                icon = Icons.Rounded.LibraryMusic,
                                accent = MintAccent,
                                testTag = "kpi_total_songs",
                                onClick = { onNavigateSection(AdminSection.CATALOGUE) }
                            ),
                            AdminDashboardTile(
                                id = "published_songs",
                                label = "Published",
                                value = "$publishedCount",
                                icon = Icons.Rounded.Publish,
                                accent = MintAccent,
                                testTag = "kpi_published_songs",
                                onClick = { onNavigateSection(AdminSection.CATALOGUE) }
                            ),
                            AdminDashboardTile(
                                id = "pending_uploads",
                                label = "Pending",
                                value = "$pendingCount",
                                icon = Icons.Rounded.HourglassTop,
                                accent = if (pendingCount > 0) WarningAccent else TextSecondary,
                                testTag = "kpi_pending_uploads",
                                onClick = { onNavigateSection(AdminSection.MODERATION) }
                            ),
                            AdminDashboardTile(
                                id = "listeners",
                                label = "Listeners",
                                value = "${data.users.size}",
                                icon = Icons.Rounded.People,
                                accent = PurpleAccent,
                                testTag = "kpi_listeners",
                                onClick = { onNavigateSection(AdminSection.USER_MANAGEMENT) }
                            ),
                            AdminDashboardTile(
                                id = "artists",
                                label = "Artists",
                                value = "${data.artists.size}",
                                icon = Icons.Rounded.Person,
                                accent = PurpleAccent,
                                testTag = "kpi_artists",
                                onClick = { onNavigateSection(AdminSection.ARTISTS) }
                            ),
                            AdminDashboardTile(
                                id = "genres",
                                label = "Genres",
                                value = "${data.genres.size}",
                                icon = Icons.Rounded.Category,
                                accent = MintAccent,
                                testTag = "kpi_genres",
                                onClick = { onNavigateSection(AdminSection.GENRES) }
                            ),
                            AdminDashboardTile(
                                id = "playlists",
                                label = "Playlists",
                                value = "${data.playlists.size}",
                                icon = Icons.AutoMirrored.Rounded.PlaylistPlay,
                                accent = MintAccent,
                                testTag = "kpi_playlists",
                                onClick = { onNavigateSection(AdminSection.PLAYLISTS) }
                            ),
                            AdminDashboardTile(
                                id = "trending_songs",
                                label = "Trending",
                                value = "${trendingTracks.size}",
                                icon = Icons.AutoMirrored.Rounded.TrendingUp,
                                accent = WarningAccent,
                                testTag = "kpi_trending_songs",
                                onClick = { onNavigateSection(AdminSection.TRENDING) }
                            ),
                            AdminDashboardTile(
                                id = "popular_artists",
                                label = "Popular Artists",
                                value = "${popularArtists.size}",
                                icon = Icons.Rounded.Star,
                                accent = PurpleAccent,
                                testTag = "kpi_popular_artists",
                                onClick = { onNavigateSection(AdminSection.POPULAR_ARTISTS) }
                            ),
                            AdminDashboardTile(
                                id = "missing_song_requests",
                                label = "Song Requests",
                                value = "$pendingSongRequests",
                                icon = Icons.Rounded.LibraryMusic,
                                accent = if (pendingSongRequests > 0) WarningAccent else MintAccent,
                                testTag = "kpi_missing_song_requests",
                                onClick = { onNavigateSection(AdminSection.MISSING_SONG_REQUESTS) }
                            ),
                            AdminDashboardTile(
                                id = "lyrics_management",
                                label = "Lyrics Missing",
                                value = "$missingLyricsCount",
                                icon = Icons.Rounded.Lyrics,
                                accent = if (missingLyricsCount > 0) WarningAccent else MintAccent,
                                testTag = "kpi_lyrics_management",
                                onClick = { onNavigateSection(AdminSection.LYRICS_MANAGEMENT) }
                            ),
                            AdminDashboardTile(
                                id = "catalogue_audit",
                                label = "ID Audit",
                                value = "Check",
                                icon = Icons.Rounded.VerifiedUser,
                                accent = PurpleAccent,
                                testTag = "kpi_catalogue_audit",
                                onClick = { onNavigateSection(AdminSection.CATALOGUE_AUDIT) }
                            )
                        )
                    }

                    AdminDraggableTileGrid(
                        tiles = dashboardTiles,
                        savedOrderIds = dashboardTileOrder,
                        onPersistOrder = onSaveDashboardTileOrder,
                        onResetOrder = onResetDashboardTileOrder,
                        columns = 3
                    )

                    GlassCard(
                        cornerRadius = 18.dp,
                        onClick = { onNavigateSection(AdminSection.ANALYTICS) },
                        modifier = Modifier.fillMaxWidth().testTag("kpi_streaming_activity")
                    ) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Icon(Icons.Rounded.GraphicEq, null, tint = MintAccent)
                                    Text("Streaming Activity", style = MaterialTheme.typography.titleMedium, color = TextPrimary, fontWeight = FontWeight.Bold)
                                }
                                Text("View Analytics →", style = MaterialTheme.typography.labelMedium, color = MintAccent)
                            }
                            val totalTrackPlays = data.tracks.sumOf { it.playCount }
                            val totalArtistPlays = data.artists.sumOf { it.playCount }
                            val reportedPlays = maxOf(data.analyticsSummary.totalPlays, totalTrackPlays, totalArtistPlays)
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                AdminSummaryStatTile("Recorded Plays", "$reportedPlays", MintAccent)
                                AdminSummaryStatTile("Downloads", "${data.analyticsSummary.totalDownloads}", PurpleAccent)
                                AdminSummaryStatTile("Open Reports", "${data.reports.count { it.status == "open" }}", WarningAccent)
                            }
                        }
                    }

                    GlassCard(
                        cornerRadius = 18.dp,
                        onClick = { onNavigateSection(AdminSection.TRENDING) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Trending Songs", style = MaterialTheme.typography.titleMedium, color = TextPrimary, fontWeight = FontWeight.Bold)
                            if (trendingTracks.isEmpty()) {
                                Text("No published tracks marked Trending yet.", style = MaterialTheme.typography.bodySmall, color = TextMuted)
                            } else {
                                trendingTracks.take(4).forEachIndexed { idx, track ->
                                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Text("#${idx + 1}", style = MaterialTheme.typography.labelMedium, color = MintAccent, fontWeight = FontWeight.Bold)
                                        TrackArtwork(track.coverUrl, track.title, Modifier.size(36.dp), 8.dp)
                                        Column(Modifier.weight(1f)) {
                                            Text(track.title, style = MaterialTheme.typography.bodyMedium, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(track.artistName, style = MaterialTheme.typography.labelSmall, color = TextSecondary, maxLines = 1)
                                        }
                                        Text("${track.playCount} plays", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                                    }
                                }
                            }
                        }
                    }

                    GlassCard(
                        cornerRadius = 18.dp,
                        onClick = { onNavigateSection(AdminSection.POPULAR_ARTISTS) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Popular Artists", style = MaterialTheme.typography.titleMedium, color = TextPrimary, fontWeight = FontWeight.Bold)
                            if (popularArtists.isEmpty()) {
                                Text("No artists featured in Popular Artists yet.", style = MaterialTheme.typography.bodySmall, color = TextMuted)
                            } else {
                                popularArtists.take(4).forEachIndexed { idx, artist ->
                                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Text("#${idx + 1}", style = MaterialTheme.typography.labelMedium, color = PurpleAccent, fontWeight = FontWeight.Bold)
                                        ArtistCircleAvatar(artist.imageUrl, artist.name, Modifier.size(36.dp))
                                        Column(Modifier.weight(1f)) {
                                            Text(artist.name, style = MaterialTheme.typography.bodyMedium, color = TextPrimary, maxLines = 1)
                                            Text(artist.primaryGenre, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                        }
                                        Text("${artist.playCount} plays", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                                    }
                                }
                            }
                        }
                    }

                    GlassCard(
                        cornerRadius = 18.dp,
                        onClick = { onNavigateSection(AdminSection.ACTIVITY_LOGS) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Recent Admin Activity", style = MaterialTheme.typography.titleMedium, color = TextPrimary, fontWeight = FontWeight.Bold)
                            if (data.activityLogs.isEmpty()) {
                                Text("No admin activity recorded yet.", style = MaterialTheme.typography.bodySmall, color = TextMuted)
                            } else {
                                data.activityLogs.take(4).forEach { log ->
                                    Text(
                                        text = "• ${log.action}: ${log.details}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        AdminSection.CATALOGUE -> {
            item {
                var searchQuery by remember { mutableStateOf("") }
                var selectedGenreFilter by remember { mutableStateOf("All") }
                var selectedStatusFilter by remember { mutableStateOf("All") }
                var showAddForm by remember(prefillTrackDraft?.request_id) {
                    mutableStateOf(prefillTrackDraft != null)
                }

                val genreNames = remember(data.genres) {
                    listOf("All") + data.genres.map { it.name }.distinct()
                }
                val statusOptions = listOf("All", "Published", "Approved", "Pending", "Under Review", "Draft", "Unpublished", "Rejected", "Private")

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            label = { Text("Search songs or artists") },
                            leadingIcon = { Icon(Icons.Rounded.Search, null, tint = MintAccent) },
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("input_catalogue_search")
                        )
                        Button(
                            onClick = {
                                showAddForm = !showAddForm
                                if (!showAddForm) onClearPrefillTrackDraft()
                            },
                            enabled = canWrite,
                            colors = ButtonDefaults.buttonColors(containerColor = MintAccent, contentColor = OnMint),
                            modifier = Modifier.minimumInteractiveComponentSize().testTag("btn_toggle_add_track_form")
                        ) {
                            Icon(if (showAddForm) Icons.Rounded.Close else Icons.Rounded.Add, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text(if (showAddForm) "Close" else "Add Track", fontWeight = FontWeight.Bold)
                        }
                    }

                    OutlinedButton(
                        onClick = { onNavigateSection(AdminSection.BULK_SONGS_IMPORT) },
                        enabled = canWrite,
                        shape = CircleShape,
                        border = BorderStroke(1.dp, PurpleAccent.copy(alpha = 0.7f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("btn_open_bulk_songs_import")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.UploadFile,
                            contentDescription = "Open Bulk Songs Import",
                            tint = PurpleAccent,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Bulk Songs Import", color = PurpleAccent, fontWeight = FontWeight.SemiBold)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        statusOptions.forEach { st ->
                            FilterChip(
                                selected = selectedStatusFilter == st,
                                onClick = { selectedStatusFilter = st },
                                label = { Text(st) },
                                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = MintAccent, selectedLabelColor = OnMint)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        genreNames.forEach { gen ->
                            FilterChip(
                                selected = selectedGenreFilter == gen,
                                onClick = { selectedGenreFilter = gen },
                                label = { Text(gen) },
                                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = PurpleAccent, selectedLabelColor = TextPrimary)
                            )
                        }
                    }

                    if (showAddForm) {
                        AdminAddCatalogueTrackCard(
                            activeGenres = data.genres.filter { it.published }.map { it.name }.ifEmpty { data.genres.map { it.name } },
                            allArtists = data.artists,
                            enabled = canWrite,
                            initialTitle = prefillTrackDraft?.song_title.orEmpty(),
                            initialArtist = prefillTrackDraft?.artist_name.orEmpty(),
                            initialAlbum = prefillTrackDraft?.album.orEmpty(),
                            onSaveTrack = { title, artist, album, genre, audioUri, audioUrl, coverUri, coverUrl, lyrics, feat, trend, dl, instr, targetStatus, targetPublic, credits, coverSrcUrl, coverProvider, coverAttr, onStatus, onDone ->
                                onCreateTrackWithCollaboration(
                                    title, artist, album, genre, audioUri, audioUrl, coverUri, coverUrl,
                                    lyrics, feat, trend, dl, instr, targetStatus, targetPublic,
                                    credits, coverSrcUrl, coverProvider, coverAttr, onStatus
                                ) { ok, err ->
                                    onDone(ok, err)
                                    if (ok) {
                                        showAddForm = false
                                        onClearPrefillTrackDraft()
                                    }
                                }
                            }
                        )
                    }

                    val filtered = remember(data.tracks, searchQuery, selectedGenreFilter, selectedStatusFilter) {
                        data.tracks.filter { track ->
                            val q = searchQuery.trim()
                            val matchesQ = q.isEmpty() ||
                                track.title.contains(q, true) ||
                                track.artistName.contains(q, true) ||
                                track.album.contains(q, true) ||
                                track.songCode.orEmpty().contains(q, true) ||
                                track.artistCode.orEmpty().contains(q, true) ||
                                track.audioAssetId.orEmpty().contains(q, true) ||
                                track.coverAssetId.orEmpty().contains(q, true) ||
                                track.lyricsCode.orEmpty().contains(q, true)
                            val matchesGenre = selectedGenreFilter == "All" ||
                                track.genre.equals(selectedGenreFilter, ignoreCase = true)
                            val matchesStatus = when (selectedStatusFilter) {
                                "Published" -> track.isPublishedPublicTrack
                                "Approved" -> track.parsedStatus == TrackStatus.APPROVED && !track.publicAccess
                                "Pending" -> track.parsedStatus == TrackStatus.PENDING
                                "Under Review" -> track.parsedStatus == TrackStatus.UNDER_REVIEW
                                "Draft" -> track.parsedStatus == TrackStatus.DRAFT
                                "Unpublished" -> track.parsedStatus == TrackStatus.UNPUBLISHED
                                "Rejected" -> track.parsedStatus == TrackStatus.REJECTED
                                "Private" -> track.parsedStatus == TrackStatus.PRIVATE
                                else -> true
                            }
                            matchesQ && matchesGenre && matchesStatus
                        }
                    }

                    if (filtered.isEmpty()) {
                        EmptyGlassState(
                            icon = Icons.Rounded.LibraryMusic,
                            title = "No Matching Tracks",
                            subtitle = "Adjust your search or filters, or add a new track to the Vishify UG catalogue."
                        )
                    } else {
                        var trackPendingDelete by remember { mutableStateOf<Track?>(null) }
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            filtered.forEach { track ->
                                val isPlayingThis = playingTrackId == track.id && isPlaybackPlaying
                                GlassCard(cornerRadius = 16.dp) {
                                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                            TrackArtwork(track.coverUrl, track.title, Modifier.size(50.dp), 10.dp)
                                            Spacer(Modifier.width(10.dp))
                                            Column(Modifier.weight(1f)) {
                                                Text(track.title, style = MaterialTheme.typography.titleMedium, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                Text("${track.artistName} • ${track.genre}${if (track.album.isNotBlank()) " • ${track.album}" else ""}", style = MaterialTheme.typography.bodySmall, color = TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp).horizontalScroll(rememberScrollState())) {
                                                    AdminStatusBadge(trackStatusLabel(track), trackStatusColor(track))
                                                    if (track.trending) AdminStatusBadge("Trending", WarningAccent)
                                                    track.songCode?.takeIf { it.isNotBlank() }?.let { AdminStatusBadge(it, PurpleAccent) }
                                                    track.lyricsStatus?.takeIf { it.isNotBlank() }?.let { ls ->
                                                        val c = when (ls.lowercase()) {
                                                            "available" -> MintAccent
                                                            "draft" -> WarningAccent
                                                            "needs_review" -> ErrorAccent
                                                            else -> TextMuted
                                                        }
                                                        AdminStatusBadge("Lyrics: ${ls.replace('_', ' ')}", c)
                                                    }
                                                }
                                                if (!track.audioAssetId.isNullOrBlank() || !track.coverAssetId.isNullOrBlank() || !track.artistCode.isNullOrBlank()) {
                                                    Text(
                                                        text = listOfNotNull(
                                                            track.artistCode?.let { "ART: $it" },
                                                            track.audioAssetId?.let { "AUD: $it" },
                                                            track.coverAssetId?.let { "COV: $it" },
                                                            track.lyricsCode?.let { "LYR: $it" }
                                                        ).joinToString(" • "),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = TextMuted,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                            IconButton(
                                                onClick = { onTogglePreviewTrack(track) },
                                                modifier = Modifier.minimumInteractiveComponentSize()
                                            ) {
                                                Icon(
                                                    imageVector = if (isPlayingThis) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                                    contentDescription = if (isPlayingThis) "Pause preview" else "Play preview",
                                                    tint = MintAccent
                                                )
                                            }
                                        }
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            OutlinedButton(
                                                onClick = { onOpenEditTrack(track) },
                                                enabled = canWrite,
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Icon(Icons.Rounded.Edit, null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("Edit")
                                            }
                                            if (track.isPublishedPublicTrack) {
                                                OutlinedButton(
                                                    onClick = { onUnpublishTrack(track) },
                                                    enabled = canWrite,
                                                    modifier = Modifier.weight(1f)
                                                ) {
                                                    Icon(Icons.Rounded.Unpublished, null, tint = WarningAccent, modifier = Modifier.size(16.dp))
                                                    Spacer(Modifier.width(4.dp))
                                                    Text("Unpublish", color = WarningAccent)
                                                }
                                            } else {
                                                Button(
                                                    onClick = { onPublishTrack(track) },
                                                    enabled = canWrite,
                                                    colors = ButtonDefaults.buttonColors(containerColor = MintAccent, contentColor = OnMint),
                                                    modifier = Modifier.weight(1f)
                                                ) {
                                                    Icon(Icons.Rounded.Publish, null, modifier = Modifier.size(16.dp))
                                                    Spacer(Modifier.width(4.dp))
                                                    Text("Publish")
                                                }
                                            }
                                            IconButton(
                                                onClick = { trackPendingDelete = track },
                                                enabled = canWrite,
                                                modifier = Modifier.minimumInteractiveComponentSize()
                                            ) {
                                                Icon(Icons.Rounded.Delete, contentDescription = "Delete track", tint = ErrorAccent)
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        trackPendingDelete?.let { delTrack ->
                            val linkedLyrics = data.lyricsRecords.firstOrNull { it.songDocId == delTrack.id }
                            val idWarning = buildString {
                                append("Song ID: ${delTrack.songCode ?: "Unassigned"}\n")
                                append("Title: ${delTrack.title}\n")
                                append("Artist: ${delTrack.artistName}${delTrack.artistCode?.let { " ($it)" }.orEmpty()}\n")
                                append("Linked Audio: ${delTrack.audioAssetId ?: "None"}\n")
                                append("Linked Cover: ${delTrack.coverAssetId ?: "None"}\n")
                                append("Linked Lyrics: ${linkedLyrics?.lyricsCode ?: delTrack.lyricsCode ?: "None"}\n\n")
                                append("All retired IDs are permanently reserved and recorded in Deleted Records. They will never be reused.")
                            }
                            AdminDeleteConfirmDialog(
                                title = "Delete Song Permanently?",
                                message = idWarning,
                                confirmLabel = "Delete & Retire ID",
                                onDismiss = { trackPendingDelete = null },
                                onConfirm = {
                                    onDeleteTrack(delTrack.id)
                                    trackPendingDelete = null
                                }
                            )
                        }
                    }
                }
            }
        }

        AdminSection.MODERATION -> {
            item {
                var selectedFilter by remember { mutableStateOf("Pending") }
                var selectedSubmission by remember { mutableStateOf<Track?>(null) }
                val filters = listOf("Pending", "Approved", "Rejected", "Published")

                val filtered = remember(data.tracks, selectedFilter) {
                    data.tracks.filter { t ->
                        when (selectedFilter) {
                            "Pending" -> t.parsedStatus == TrackStatus.PENDING || t.parsedStatus == TrackStatus.UNDER_REVIEW
                            "Approved" -> t.parsedStatus == TrackStatus.APPROVED && !t.publicAccess
                            "Rejected" -> t.parsedStatus == TrackStatus.REJECTED
                            "Published" -> t.isPublishedPublicTrack
                            else -> true
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        filters.forEach { label ->
                            val count = data.tracks.count { t ->
                                when (label) {
                                    "Pending" -> t.parsedStatus == TrackStatus.PENDING || t.parsedStatus == TrackStatus.UNDER_REVIEW
                                    "Approved" -> t.parsedStatus == TrackStatus.APPROVED && !t.publicAccess
                                    "Rejected" -> t.parsedStatus == TrackStatus.REJECTED
                                    "Published" -> t.isPublishedPublicTrack
                                    else -> false
                                }
                            }
                            FilterChip(
                                selected = selectedFilter == label,
                                onClick = { selectedFilter = label },
                                label = { Text("$label ($count)") },
                                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = MintAccent, selectedLabelColor = OnMint),
                                modifier = Modifier.testTag("filter_uploads_${label.lowercase()}")
                            )
                        }
                    }

                    if (filtered.isEmpty()) {
                        EmptyGlassState(
                            icon = Icons.Rounded.Check,
                            title = "No $selectedFilter Submissions",
                            subtitle = "Submissions matching $selectedFilter will appear here for review."
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            filtered.forEach { track ->
                                val uploader = data.users.firstOrNull { (it.userId.ifBlank { it.id }) == track.uploaderId }
                                val isPlayingThis = playingTrackId == track.id && isPlaybackPlaying
                                GlassCard(
                                    cornerRadius = 18.dp,
                                    onClick = { selectedSubmission = track },
                                    modifier = Modifier.fillMaxWidth().testTag("submission_card_${track.id}")
                                ) {
                                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                            TrackArtwork(track.coverUrl, track.title, Modifier.size(52.dp), 10.dp)
                                            Column(Modifier.weight(1f)) {
                                                Text(track.title, style = MaterialTheme.typography.titleMedium, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                Text("${track.artistName} • ${track.genre}", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                                                Text(
                                                    text = "Uploader: ${uploader?.displayName?.ifBlank { uploader.email } ?: track.uploaderId}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = TextMuted
                                                )
                                            }
                                            IconButton(
                                                onClick = { onTogglePreviewTrack(track) },
                                                modifier = Modifier.minimumInteractiveComponentSize()
                                            ) {
                                                Icon(
                                                    imageVector = if (isPlayingThis) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                                    contentDescription = "Preview submission audio",
                                                    tint = MintAccent
                                                )
                                            }
                                        }
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                            AdminStatusBadge(trackStatusLabel(track), trackStatusColor(track))
                                            Text("Tap to inspect & moderate →", style = MaterialTheme.typography.labelSmall, color = PurpleAccent)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    selectedSubmission?.let { current ->
                        val uploader = data.users.firstOrNull { (it.userId.ifBlank { it.id }) == current.uploaderId }
                        SubmissionInspectorDialog(
                            track = current,
                            uploader = uploader,
                            activeGenres = data.genres.filter { it.published }.map { it.name }.ifEmpty { data.genres.map { it.name } },
                            canWrite = canWrite,
                            isPlayingThis = playingTrackId == current.id && isPlaybackPlaying,
                            onTogglePlay = { onTogglePreviewTrack(current) },
                            onDismiss = { selectedSubmission = null },
                            onSaveMetadata = { title, artist, album, genre, lyrics, dl ->
                                onEditTrackMetadata(
                                    current, title, artist, album, genre,
                                    current.releaseDate.orEmpty(), current.trackNumber,
                                    current.description.orEmpty(), lyrics,
                                    current.coverUrl, current.explicitContent, current.instrumental,
                                    current.publicAccess, dl, current.featured, current.trending, current.status
                                )
                            },
                            onApprove = { dl, publishImmediately ->
                                onApproveTrack(current, dl, publishImmediately)
                                selectedSubmission = null
                            },
                            onUnderReview = {
                                onSetUnderReview(current)
                                selectedSubmission = null
                            },
                            onReject = { reason ->
                                onRejectTrack(current, reason)
                                selectedSubmission = null
                            },
                            onPublish = {
                                onPublishTrack(current)
                                selectedSubmission = null
                            }
                        )
                    }
                }
            }
        }
        else -> Unit
    }
}

@Composable
private fun DashboardKpiCard(
    label: String,
    value: String,
    icon: ImageVector,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    GlassCard(cornerRadius = 16.dp, onClick = onClick, modifier = modifier) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
            Text(value, style = MaterialTheme.typography.headlineSmall, color = TextPrimary, fontWeight = FontWeight.Bold)
            Text(label, style = MaterialTheme.typography.labelSmall, color = TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun AdminAddCatalogueTrackCard(
    activeGenres: List<String>,
    allArtists: List<Artist>,
    enabled: Boolean,
    initialTitle: String = "",
    initialArtist: String = "",
    initialAlbum: String = "",
    onSaveTrack: (
        title: String, artist: String, album: String, genre: String,
        audioUri: Uri?, audioUrl: String, coverUri: Uri?, coverUrl: String?,
        lyrics: String?, featured: Boolean, trending: Boolean, downloadable: Boolean,
        instrumental: Boolean, status: String, publicAccess: Boolean,
        artistCredits: List<TrackArtistCredit>,
        coverSourceUrl: String?, coverSourceProvider: String?, coverAttribution: String?,
        onStatus: (String) -> Unit, onDone: (Boolean, String?) -> Unit
    ) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val coverFinder = remember { SongCoverFinder() }

    var title by remember(initialTitle) { mutableStateOf(initialTitle) }
    var selectedCredits by remember(initialArtist, allArtists) {
        val matched = if (initialArtist.isNotBlank()) {
            allArtists.firstOrNull { it.name.equals(initialArtist.trim(), ignoreCase = true) }
        } else null
        mutableStateOf(
            if (matched != null) {
                listOf(
                    TrackArtistCredit(
                        artistId = matched.id,
                        artistName = matched.name,
                        artistRole = ArtistRole.PRIMARY.value,
                        displayOrder = 0,
                        artistCode = matched.artistCode
                    )
                )
            } else {
                emptyList()
            }
        )
    }
    var album by remember(initialAlbum) { mutableStateOf(initialAlbum) }
    var genre by remember(activeGenres) { mutableStateOf(activeGenres.firstOrNull().orEmpty()) }
    var audioUri by remember { mutableStateOf<Uri?>(null) }
    var audioUrl by remember { mutableStateOf("") }
    var coverUri by remember { mutableStateOf<Uri?>(null) }
    var coverUrl by remember { mutableStateOf("") }
    var coverSourceUrl by remember { mutableStateOf<String?>(null) }
    var coverSourceProvider by remember { mutableStateOf<String?>(null) }
    var coverAttribution by remember { mutableStateOf<String?>(null) }
    var lyrics by remember { mutableStateOf("") }
    var featured by remember { mutableStateOf(true) }
    var trending by remember { mutableStateOf(true) }
    var downloadable by remember { mutableStateOf(true) }
    var instrumental by remember { mutableStateOf(false) }
    var isSubmitting by remember { mutableStateOf(false) }
    var stageMessage by remember { mutableStateOf<String?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    // Cover Finder dialog state
    var showCoverFinder by remember { mutableStateOf(false) }
    var isSearchingCover by remember { mutableStateOf(false) }
    var isUploadingFoundCover by remember { mutableStateOf(false) }
    var coverSearchResult by remember { mutableStateOf<CoverSearchResult?>(null) }
    var coverFinderError by remember { mutableStateOf<String?>(null) }

    val primaryArtistName = selectedCredits.firstOrNull { it.isPrimary }?.artistName
        ?: selectedCredits.firstOrNull()?.artistName.orEmpty()
    val featuredArtistNames = selectedCredits.filter { !it.isPrimary }.map { it.artistName }
    val resolvedArtistDisplay = TrackArtistFormatter.formatDisplayNames(selectedCredits, initialArtist)

    fun launchCoverSearch() {
        val cleanTitle = title.trim()
        if (cleanTitle.isBlank() || primaryArtistName.isBlank()) {
            errorMessage = "Enter a song title and select at least one primary artist first."
            return
        }
        errorMessage = null
        coverFinderError = null
        showCoverFinder = true
        isSearchingCover = true
        coverSearchResult = null
        scope.launch {
            val result = coverFinder.searchArtwork(
                title = cleanTitle,
                primaryArtist = primaryArtistName,
                featuredArtists = featuredArtistNames,
                albumName = album
            )
            coverSearchResult = result
            isSearchingCover = false
        }
    }

    val audioPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            audioUri = uri
            errorMessage = null
        }
    }
    val coverPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            coverUri = uri
            coverSourceUrl = null
            coverSourceProvider = null
            coverAttribution = null
            errorMessage = null
        }
    }

    GlassCard(cornerRadius = 18.dp) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Add Catalogue Track", style = MaterialTheme.typography.titleLarge, color = TextPrimary, fontWeight = FontWeight.Bold)
            OutlinedTextField(value = title, onValueChange = { title = it }, enabled = enabled && !isSubmitting, label = { Text("Title *") }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("input_admin_track_title"))

            MultiArtistSelectorCard(
                allArtists = allArtists,
                selectedCredits = selectedCredits,
                onCreditsChanged = { updated ->
                    selectedCredits = TrackArtistFormatter.normalizeCredits(updated)
                },
                enabled = enabled && !isSubmitting
            )

            OutlinedTextField(value = album, onValueChange = { album = it }, enabled = enabled && !isSubmitting, label = { Text("Album (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())

            Text("Genre (Active Firebase Genres)", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
            if (activeGenres.isEmpty()) {
                Text("No active genres found in Firebase. Create an active genre in Genre Management first.", style = MaterialTheme.typography.bodySmall, color = WarningAccent)
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    activeGenres.forEach { g ->
                        FilterChip(
                            selected = genre.equals(g, ignoreCase = true),
                            onClick = { if (enabled && !isSubmitting) genre = g },
                            label = { Text(g) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = MintAccent, selectedLabelColor = OnMint)
                        )
                    }
                }
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { audioPicker.launch(arrayOf("audio/*")) },
                    enabled = enabled && !isSubmitting,
                    modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("btn_admin_pick_audio")
                ) {
                    Icon(Icons.Rounded.AudioFile, null, tint = MintAccent, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(if (audioUri != null) "Audio Picked" else "Pick Audio", maxLines = 1)
                }
                OutlinedButton(
                    onClick = { coverPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    enabled = enabled && !isSubmitting,
                    modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("btn_admin_pick_cover")
                ) {
                    Icon(Icons.Rounded.Image, null, tint = PurpleAccent, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(if (coverUri != null) "Cover Picked" else "Pick Cover", maxLines = 1)
                }
            }

            Button(
                onClick = { launchCoverSearch() },
                enabled = enabled && !isSubmitting && title.isNotBlank() && selectedCredits.isNotEmpty(),
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(containerColor = TealAccent, contentColor = OnMint),
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("btn_find_cover_automatically")
            ) {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (coverUrl.isNotBlank() && coverSourceProvider != null) {
                        "Replace Cover Automatically"
                    } else {
                        "Find Cover Automatically"
                    },
                    fontWeight = FontWeight.Bold
                )
            }

            if (coverUri != null) {
                Surface(shape = RoundedCornerShape(12.dp), color = BgElevated) {
                    Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        AsyncImage(
                            model = coverUri,
                            contentDescription = "Selected cover preview",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(48.dp).clip(RoundedCornerShape(8.dp))
                        )
                        Text("Selected cover artwork ready to upload", style = MaterialTheme.typography.labelMedium, color = MintAccent, modifier = Modifier.weight(1f))
                        IconButton(onClick = { coverUri = null }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Remove selected cover", tint = TextSecondary)
                        }
                    }
                }
            } else if (coverUrl.startsWith("https://", ignoreCase = true)) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = BgElevated,
                    border = BorderStroke(1.dp, MintAccent.copy(alpha = 0.45f))
                ) {
                    Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        AsyncImage(
                            model = coverUrl,
                            contentDescription = "Approved automatic cover preview",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(52.dp).clip(RoundedCornerShape(8.dp))
                        )
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = coverSourceProvider?.let { "Approved Cover ($it)" } ?: "Cover Artwork Ready",
                                style = MaterialTheme.typography.labelMedium,
                                color = MintAccent,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            coverAttribution?.let {
                                Text(it, style = MaterialTheme.typography.labelSmall, color = TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        IconButton(onClick = {
                            coverUrl = ""
                            coverSourceUrl = null
                            coverSourceProvider = null
                            coverAttribution = null
                        }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Remove cover artwork", tint = TextSecondary)
                        }
                    }
                }
            }

            OutlinedTextField(
                value = audioUrl,
                onValueChange = { audioUrl = it },
                enabled = enabled && !isSubmitting,
                label = { Text("Or Audio HTTPS URL") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("input_admin_track_audio_url")
            )
            OutlinedTextField(
                value = coverUrl,
                onValueChange = { coverUrl = it },
                enabled = enabled && !isSubmitting,
                label = { Text("Or Cover Artwork HTTPS URL (optional)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = lyrics,
                onValueChange = { lyrics = it },
                enabled = enabled && !isSubmitting,
                label = { Text("Lyrics / LRC (optional)") },
                minLines = 2,
                modifier = Modifier.fillMaxWidth()
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                AdminFlagToggle("Featured", featured, enabled && !isSubmitting) { featured = it }
                AdminFlagToggle("Trending", trending, enabled && !isSubmitting) { trending = it }
                AdminFlagToggle("Download", downloadable, enabled && !isSubmitting) { downloadable = it }
                AdminFlagToggle("Instr.", instrumental, enabled && !isSubmitting) { instrumental = it }
            }

            if (!stageMessage.isNullOrBlank()) {
                Text(stageMessage!!, style = MaterialTheme.typography.labelMedium, color = MintAccent)
            }
            if (!errorMessage.isNullOrBlank()) {
                Surface(
                    color = ErrorAccent.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, ErrorAccent.copy(alpha = 0.5f)),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(errorMessage!!, style = MaterialTheme.typography.bodySmall, color = ErrorAccent, modifier = Modifier.padding(10.dp))
                }
            }

            val hasPrimaryArtist = selectedCredits.any { it.isPrimary }
            val formValid = enabled && !isSubmitting && title.isNotBlank() && hasPrimaryArtist && genre.isNotBlank() && (audioUri != null || audioUrl.isNotBlank())
            fun submitWithLifecycle(targetStatus: String, targetPublic: Boolean) {
                errorMessage = null
                isSubmitting = true
                val normalized = TrackArtistFormatter.normalizeCredits(selectedCredits)
                val finalArtist = TrackArtistFormatter.formatDisplayNames(normalized, primaryArtistName)
                onSaveTrack(
                    title, finalArtist, album, genre, audioUri, audioUrl, coverUri, coverUrl.takeIf { it.isNotBlank() },
                    lyrics.takeIf { it.isNotBlank() }, featured, trending, downloadable, instrumental,
                    targetStatus, targetPublic,
                    normalized, coverSourceUrl, coverSourceProvider, coverAttribution,
                    { msg -> stageMessage = msg },
                    { ok, err ->
                        isSubmitting = false
                        stageMessage = null
                        if (ok) {
                            title = ""; selectedCredits = emptyList(); album = ""; audioUri = null; audioUrl = ""
                            coverUri = null; coverUrl = ""; coverSourceUrl = null; coverSourceProvider = null
                            coverAttribution = null; lyrics = ""
                        } else {
                            errorMessage = err ?: "Unable to save track."
                        }
                    }
                )
            }

            Button(
                onClick = { submitWithLifecycle(TrackStatus.APPROVED.value, true) },
                enabled = formValid,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(containerColor = MintAccent, contentColor = OnMint),
                modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("btn_admin_publish_catalogue_track")
            ) {
                if (isSubmitting) {
                    CircularProgressIndicator(color = OnMint, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                }
                Text(if (isSubmitting) "Saving..." else "Publish to Catalogue", fontWeight = FontWeight.Bold)
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { submitWithLifecycle(TrackStatus.DRAFT.value, false) },
                    enabled = formValid,
                    modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("btn_admin_save_draft_track")
                ) {
                    Text("Save Draft")
                }
                OutlinedButton(
                    onClick = { submitWithLifecycle(TrackStatus.APPROVED.value, false) },
                    enabled = formValid,
                    modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("btn_admin_approve_only_track")
                ) {
                    Text("Approve Only")
                }
            }
        }
    }

    if (showCoverFinder) {
        AutoCoverFinderDialog(
            songTitle = title.trim(),
            artistLabel = resolvedArtistDisplay.ifBlank { primaryArtistName },
            isSearching = isSearchingCover,
            isUploading = isUploadingFoundCover,
            searchResult = coverSearchResult,
            errorMessage = coverFinderError,
            onRetry = { launchCoverSearch() },
            onApprove = { candidate ->
                isUploadingFoundCover = true
                coverFinderError = null
                scope.launch {
                    val result = coverFinder.approveAndUploadCover(
                        context = context,
                        candidate = candidate,
                        trackId = "upload_${System.currentTimeMillis()}",
                        trackTitle = title.trim()
                    )
                    isUploadingFoundCover = false
                    result.onSuccess { uploaded ->
                        coverUri = null
                        coverUrl = uploaded.finalCoverUrl
                        coverSourceUrl = uploaded.sourceUrl
                        coverSourceProvider = uploaded.provider
                        coverAttribution = uploaded.attribution
                        showCoverFinder = false
                    }.onFailure { err ->
                        coverFinderError = err.message ?: "Failed to validate or attach cover artwork."
                    }
                }
            },
            onReject = {
                showCoverFinder = false
                coverSearchResult = null
                coverFinderError = null
            },
            onDismiss = {
                if (!isUploadingFoundCover) {
                    showCoverFinder = false
                }
            }
        )
    }
}

@Composable
private fun SubmissionInspectorDialog(
    track: Track,
    uploader: UserProfile?,
    activeGenres: List<String>,
    canWrite: Boolean,
    isPlayingThis: Boolean,
    onTogglePlay: () -> Unit,
    onDismiss: () -> Unit,
    onSaveMetadata: (title: String, artist: String, album: String, genre: String, lyrics: String?, downloadable: Boolean) -> Unit,
    onApprove: (downloadable: Boolean, publishImmediately: Boolean) -> Unit,
    onUnderReview: () -> Unit,
    onReject: (String) -> Unit,
    onPublish: () -> Unit
) {
    var title by remember(track.id) { mutableStateOf(track.title) }
    var artist by remember(track.id) { mutableStateOf(track.artistName) }
    var album by remember(track.id) { mutableStateOf(track.album) }
    var genre by remember(track.id) { mutableStateOf(track.genre) }
    var lyrics by remember(track.id) { mutableStateOf(track.lyrics.orEmpty()) }
    var downloadable by remember(track.id) { mutableStateOf(track.downloadable) }
    var rejectReason by remember(track.id) { mutableStateOf(track.rejectionReason.orEmpty()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = BgSecondary,
        titleContentColor = TextPrimary,
        textContentColor = TextSecondary,
        title = { Text("Inspect Submission", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().heightIn(max = 460.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TrackArtwork(track.coverUrl, track.title, Modifier.size(64.dp), 12.dp)
                    Column(Modifier.weight(1f)) {
                        AdminStatusBadge(trackStatusLabel(track), trackStatusColor(track))
                        Text(
                            text = "Uploader: ${uploader?.displayName?.ifBlank { "Unnamed" } ?: "Account"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextPrimary,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                        Text(
                            text = uploader?.email?.ifBlank { track.uploaderId } ?: track.uploaderId,
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted
                        )
                    }
                    OutlinedButton(onClick = onTogglePlay, shape = CircleShape) {
                        Icon(if (isPlayingThis) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, null, tint = MintAccent)
                    }
                }

                OutlinedTextField(value = title, onValueChange = { title = it }, enabled = canWrite, label = { Text("Title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = artist, onValueChange = { artist = it }, enabled = canWrite, label = { Text("Artist") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = album, onValueChange = { album = it }, enabled = canWrite, label = { Text("Album") }, singleLine = true, modifier = Modifier.fillMaxWidth())

                Text("Genre", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    activeGenres.forEach { g ->
                        FilterChip(
                            selected = genre.equals(g, ignoreCase = true),
                            onClick = { if (canWrite) genre = g },
                            label = { Text(g) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = MintAccent, selectedLabelColor = OnMint)
                        )
                    }
                }
                OutlinedTextField(value = lyrics, onValueChange = { lyrics = it }, enabled = canWrite, label = { Text("Lyrics") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Allow Listener Download", color = TextPrimary)
                    Switch(checked = downloadable, onCheckedChange = { if (canWrite) downloadable = it }, enabled = canWrite)
                }
                OutlinedTextField(value = rejectReason, onValueChange = { rejectReason = it }, enabled = canWrite, label = { Text("Rejection Note") }, singleLine = true, modifier = Modifier.fillMaxWidth())

                OutlinedButton(
                    onClick = { onSaveMetadata(title, artist, album, genre, lyrics.takeIf { it.isNotBlank() }, downloadable) },
                    enabled = canWrite,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Save Metadata Corrections")
                }

                Button(
                    onClick = { onApprove(downloadable, true) },
                    enabled = canWrite,
                    colors = ButtonDefaults.buttonColors(containerColor = MintAccent, contentColor = OnMint),
                    modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("btn_submission_approve_publish")
                ) { Text("Approve & Publish Live", fontWeight = FontWeight.Bold) }

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(
                        onClick = { onApprove(downloadable, false) },
                        enabled = canWrite,
                        modifier = Modifier.weight(1f).minimumInteractiveComponentSize()
                    ) { Text("Approve Only") }
                    OutlinedButton(
                        onClick = onUnderReview,
                        enabled = canWrite,
                        modifier = Modifier.weight(1f).minimumInteractiveComponentSize()
                    ) { Text("Review", color = PurpleAccent) }
                    OutlinedButton(
                        onClick = { onReject(rejectReason) },
                        enabled = canWrite,
                        border = BorderStroke(1.dp, ErrorAccent),
                        modifier = Modifier.weight(1f).minimumInteractiveComponentSize()
                    ) { Text("Reject", color = ErrorAccent) }
                }

                if (track.parsedStatus == TrackStatus.APPROVED && !track.publicAccess) {
                    Button(
                        onClick = onPublish,
                        enabled = canWrite,
                        colors = ButtonDefaults.buttonColors(containerColor = PurpleAccent, contentColor = TextPrimary),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Publish Approved Submission", fontWeight = FontWeight.Bold)
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close", color = TextSecondary) }
        }
    )
}
