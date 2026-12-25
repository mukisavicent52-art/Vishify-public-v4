package com.example.ui.screens.admin

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.model.Artist
import com.example.data.model.Genre
import com.example.data.model.Track
import com.example.ui.components.ArtistCircleAvatar
import com.example.ui.components.EmptyGlassState
import com.example.ui.components.GlassCard
import com.example.ui.components.TrackArtwork
import com.example.ui.screens.AdminSection
import com.example.ui.theme.BgSecondary
import com.example.ui.theme.ErrorAccent
import com.example.ui.theme.MintAccent
import com.example.ui.theme.OnMint
import com.example.ui.theme.PurpleAccent
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarningAccent
import com.example.viewmodel.AdminDashboardData

private enum class ArtistSortMode(val label: String) {
    NAME_ASC("Name A–Z"),
    NAME_DESC("Name Z–A"),
    RECENT("Recently added"),
    MOST_SONGS("Most songs"),
    MOST_POPULAR("Most popular")
}

fun LazyListScope.renderCuratedContentPane(
    section: AdminSection,
    data: AdminDashboardData,
    canWrite: Boolean,
    onSaveGenre: (genreId: String?, name: String, description: String, published: Boolean, onDone: (Boolean, String?) -> Unit) -> Unit,
    onDeleteGenre: (String) -> Unit,
    onUpdateTrackTrending: (Track, Boolean, Int?) -> Unit,
    onMoveTrendingOrder: (List<String>, Int, Int) -> Unit,
    onSaveArtistWithMedia: (
        artistId: String?, name: String, genre: String, bio: String, imageUri: Uri?,
        existingImageUrl: String?, published: Boolean, verified: Boolean, trending: Boolean,
        onDone: (Boolean, String?) -> Unit
    ) -> Unit,
    onDeleteArtist: (String) -> Unit,
    onUpdatePopularArtist: (Artist, Boolean, Int?) -> Unit,
    onMovePopularArtistOrder: (List<String>, Int, Int) -> Unit,
    onNavigateSection: (AdminSection) -> Unit = {}
) {
    when (section) {
        AdminSection.GENRES -> item {
            var search by remember { mutableStateOf("") }
            var sortAZ by remember { mutableStateOf(true) }
            var draftName by remember { mutableStateOf("") }
            var draftDesc by remember { mutableStateOf("") }
            var draftActive by remember { mutableStateOf(true) }
            var editingGenre by remember { mutableStateOf<Genre?>(null) }
            var genreError by remember { mutableStateOf<String?>(null) }
            var inspectingGenre by remember { mutableStateOf<Genre?>(null) }
            var genrePendingDelete by remember { mutableStateOf<Genre?>(null) }

            val visibleGenres = remember(data.genres, search, sortAZ) {
                val filtered = data.genres.filter {
                    val q = search.trim()
                    q.isEmpty() || it.name.contains(q, true) || it.description.contains(q, true)
                }
                if (sortAZ) filtered.sortedBy { it.name.lowercase() } else filtered.sortedByDescending { it.name.lowercase() }
            }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                GlassCard(cornerRadius = 18.dp) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = if (editingGenre == null) "Add Catalogue Genre" else "Edit Genre: ${editingGenre!!.name}",
                            style = MaterialTheme.typography.titleLarge,
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                        OutlinedTextField(
                            value = draftName,
                            onValueChange = { draftName = it; genreError = null },
                            enabled = canWrite,
                            label = { Text("Genre Name *") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("input_genre_name")
                        )
                        OutlinedTextField(
                            value = draftDesc,
                            onValueChange = { draftDesc = it },
                            enabled = canWrite,
                            label = { Text("Description (optional)") },
                            minLines = 2,
                            modifier = Modifier.fillMaxWidth().testTag("input_genre_description")
                        )
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("Active in Song Creation & Filters", color = TextSecondary)
                            Switch(checked = draftActive, onCheckedChange = { if (canWrite) draftActive = it }, enabled = canWrite)
                        }
                        if (!genreError.isNullOrBlank()) {
                            Text(genreError!!, style = MaterialTheme.typography.bodySmall, color = ErrorAccent)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    val clean = draftName.trim()
                                    val duplicate = data.genres.any {
                                        it.name.equals(clean, ignoreCase = true) && it.id != editingGenre?.id
                                    }
                                    if (clean.isEmpty()) {
                                        genreError = "Genre name cannot be empty."
                                    } else if (duplicate) {
                                        genreError = "Genre \"$clean\" already exists."
                                    } else {
                                        onSaveGenre(editingGenre?.id, clean, draftDesc.trim(), draftActive) { ok, err ->
                                            if (ok) {
                                                draftName = ""; draftDesc = ""; draftActive = true; editingGenre = null; genreError = null
                                            } else {
                                                genreError = err
                                            }
                                        }
                                    }
                                },
                                enabled = canWrite,
                                colors = ButtonDefaults.buttonColors(containerColor = MintAccent, contentColor = OnMint),
                                modifier = Modifier.weight(1f).testTag("btn_save_genre")
                            ) {
                                Icon(Icons.Rounded.Add, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(if (editingGenre == null) "Add Genre" else "Save Genre", fontWeight = FontWeight.Bold)
                            }
                            if (editingGenre != null) {
                                OutlinedButton(onClick = { editingGenre = null; draftName = ""; draftDesc = ""; draftActive = true }) {
                                    Text("Cancel")
                                }
                            }
                        }
                    }
                }

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = search,
                        onValueChange = { search = it },
                        label = { Text("Search genres") },
                        leadingIcon = { Icon(Icons.Rounded.Search, null, tint = MintAccent) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    FilterChip(
                        selected = sortAZ,
                        onClick = { sortAZ = !sortAZ },
                        label = { Text(if (sortAZ) "A–Z" else "Z–A") },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = PurpleAccent, selectedLabelColor = TextPrimary)
                    )
                }

                if (visibleGenres.isEmpty()) {
                    EmptyGlassState(Icons.Rounded.Category, "No Genres", "Create a genre above to sync it with catalogue song forms.")
                } else {
                    visibleGenres.forEach { genre ->
                        val songCount = data.tracks.count { it.genre.equals(genre.name, ignoreCase = true) }
                        GlassCard(cornerRadius = 16.dp, onClick = { inspectingGenre = genre }, modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(genre.name, style = MaterialTheme.typography.titleMedium, color = TextPrimary, fontWeight = FontWeight.SemiBold)
                                        if (genre.description.isNotBlank()) {
                                            Text(genre.description, style = MaterialTheme.typography.bodySmall, color = TextSecondary, maxLines = 2)
                                        }
                                        Text("$songCount song(s) in catalogue", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                                    }
                                    AdminStatusBadge(if (genre.published) "Active" else "Inactive", if (genre.published) MintAccent else TextMuted)
                                    IconButton(
                                        onClick = {
                                            editingGenre = genre
                                            draftName = genre.name
                                            draftDesc = genre.description
                                            draftActive = genre.published
                                            genreError = null
                                        },
                                        enabled = canWrite
                                    ) { Icon(Icons.Rounded.Edit, "Edit genre", tint = MintAccent) }
                                    IconButton(onClick = { genrePendingDelete = genre }, enabled = canWrite) {
                                        Icon(Icons.Rounded.Delete, "Delete genre", tint = ErrorAccent)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            inspectingGenre?.let { g ->
                val matchingTracks = data.tracks.filter { it.genre.equals(g.name, ignoreCase = true) }
                AlertDialog(
                    onDismissRequest = { inspectingGenre = null },
                    containerColor = BgSecondary,
                    titleContentColor = TextPrimary,
                    title = { Text("${g.name} Songs (${matchingTracks.size})") },
                    text = {
                        Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (matchingTracks.isEmpty()) {
                                Text("No songs assigned to ${g.name} yet.", color = TextSecondary)
                            } else {
                                matchingTracks.forEach { t ->
                                    Text("• ${t.title} — ${t.artistName} (${trackStatusLabel(t)})", color = TextPrimary, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    },
                    confirmButton = { TextButton(onClick = { inspectingGenre = null }) { Text("Close", color = MintAccent) } }
                )
            }

            genrePendingDelete?.let { del ->
                AdminDeleteConfirmDialog(
                    title = "Delete Genre?",
                    message = "Remove genre \"${del.name}\"? Existing tracks keep their stored genre text.",
                    onDismiss = { genrePendingDelete = null },
                    onConfirm = { onDeleteGenre(del.id); genrePendingDelete = null }
                )
            }
        }

        AdminSection.TRENDING -> item {
            var search by remember { mutableStateOf("") }
            val publishedTracks = remember(data.tracks) { data.tracks.filter { it.isPublishedPublicTrack } }
            val trendingOrdered = remember(publishedTracks) {
                publishedTracks.filter { it.trending }
                    .sortedWith(compareBy<Track> { it.trendingOrder ?: Int.MAX_VALUE }.thenByDescending { it.createdAt?.seconds ?: 0L })
            }
            val addCandidates = remember(publishedTracks, search) {
                publishedTracks.filter { !it.trending && (search.isBlank() || it.title.contains(search, true) || it.artistName.contains(search, true)) }
            }

            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                GlassCard(cornerRadius = 18.dp) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.AutoMirrored.Rounded.TrendingUp, null, tint = WarningAccent)
                            Text("Trending Songs (${trendingOrdered.size})", style = MaterialTheme.typography.titleLarge, color = TextPrimary, fontWeight = FontWeight.Bold)
                        }
                        Text("Ordered placement syncs directly to the Listener Home Trending carousel without duplicating track documents.", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    }
                }

                if (trendingOrdered.isEmpty()) {
                    EmptyGlassState(Icons.AutoMirrored.Rounded.TrendingUp, "No Trending Songs", "Add any published track below to feature it in Trending.")
                } else {
                    val orderedIds = trendingOrdered.map { it.id }
                    trendingOrdered.forEachIndexed { idx, track ->
                        GlassCard(cornerRadius = 16.dp) {
                            Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text("#${idx + 1}", style = MaterialTheme.typography.titleMedium, color = MintAccent, fontWeight = FontWeight.Bold, modifier = Modifier.width(34.dp))
                                TrackArtwork(track.coverUrl, track.title, Modifier.size(44.dp), 8.dp)
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(track.title, style = MaterialTheme.typography.titleSmall, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(track.artistName, style = MaterialTheme.typography.bodySmall, color = TextSecondary, maxLines = 1)
                                }
                                IconButton(onClick = { onMoveTrendingOrder(orderedIds, idx, -1) }, enabled = canWrite && idx > 0) {
                                    Icon(Icons.Rounded.ArrowUpward, "Move up", tint = if (idx > 0) MintAccent else TextMuted)
                                }
                                IconButton(onClick = { onMoveTrendingOrder(orderedIds, idx, 1) }, enabled = canWrite && idx < trendingOrdered.lastIndex) {
                                    Icon(Icons.Rounded.ArrowDownward, "Move down", tint = if (idx < trendingOrdered.lastIndex) MintAccent else TextMuted)
                                }
                                TextButton(onClick = { onUpdateTrackTrending(track, false, null) }, enabled = canWrite) {
                                    Text("Remove", color = ErrorAccent)
                                }
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    label = { Text("Search published songs to add to Trending") },
                    leadingIcon = { Icon(Icons.Rounded.Search, null, tint = MintAccent) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                addCandidates.take(20).forEach { candidate ->
                    GlassCard(cornerRadius = 14.dp) {
                        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            TrackArtwork(candidate.coverUrl, candidate.title, Modifier.size(42.dp), 8.dp)
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(candidate.title, style = MaterialTheme.typography.titleSmall, color = TextPrimary, maxLines = 1)
                                Text("${candidate.artistName} • ${candidate.genre}", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                            }
                            Button(
                                onClick = { onUpdateTrackTrending(candidate, true, trendingOrdered.size + 1) },
                                enabled = canWrite,
                                colors = ButtonDefaults.buttonColors(containerColor = MintAccent, contentColor = OnMint)
                            ) { Text("Add") }
                        }
                    }
                }
            }
        }

        AdminSection.ARTISTS -> item {
            var search by remember { mutableStateOf("") }
            var sortMode by remember { mutableStateOf(ArtistSortMode.NAME_ASC) }
            var editingArtist by remember { mutableStateOf<Artist?>(null) }
            var showCreateDialog by remember { mutableStateOf(false) }
            var inspectingArtist by remember { mutableStateOf<Artist?>(null) }
            var artistPendingDelete by remember { mutableStateOf<Artist?>(null) }

            val trackCountByArtist = remember(data.tracks) {
                data.tracks.groupBy { it.artistName.trim().lowercase() }.mapValues { it.value.size }
            }

            val sortedArtists = remember(data.artists, search, sortMode, trackCountByArtist) {
                val filtered = data.artists.filter {
                    val q = search.trim()
                    q.isBlank() ||
                        it.name.contains(q, true) ||
                        it.primaryGenre.contains(q, true) ||
                        it.artistCode.orEmpty().contains(q, true) ||
                        it.imageAssetId.orEmpty().contains(q, true)
                }
                when (sortMode) {
                    ArtistSortMode.NAME_ASC -> filtered.sortedBy { it.name.lowercase() }
                    ArtistSortMode.NAME_DESC -> filtered.sortedByDescending { it.name.lowercase() }
                    ArtistSortMode.RECENT -> filtered.sortedByDescending { it.updatedAt?.seconds ?: 0L }
                    ArtistSortMode.MOST_SONGS -> filtered.sortedByDescending { trackCountByArtist[it.name.trim().lowercase()] ?: 0 }
                    ArtistSortMode.MOST_POPULAR -> filtered.sortedByDescending { it.playCount }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = search,
                        onValueChange = { search = it },
                        label = { Text("Search artists") },
                        leadingIcon = { Icon(Icons.Rounded.Search, null, tint = MintAccent) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = { showCreateDialog = true },
                        enabled = canWrite,
                        colors = ButtonDefaults.buttonColors(containerColor = MintAccent, contentColor = OnMint),
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(Icons.Rounded.Add, null)
                        Spacer(Modifier.width(4.dp))
                        Text("Add", fontWeight = FontWeight.Bold)
                    }
                }

                OutlinedButton(
                    onClick = { onNavigateSection(AdminSection.BULK_ARTISTS_IMPORT) },
                    enabled = canWrite,
                    shape = CircleShape,
                    border = BorderStroke(1.dp, PurpleAccent.copy(alpha = 0.7f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("btn_open_bulk_artists_import")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.UploadFile,
                        contentDescription = "Open Bulk Artists Import",
                        tint = PurpleAccent,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Bulk Artists Import", color = PurpleAccent, fontWeight = FontWeight.SemiBold)
                }

                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ArtistSortMode.entries.forEach { mode ->
                        FilterChip(
                            selected = sortMode == mode,
                            onClick = { sortMode = mode },
                            label = { Text(mode.label) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = PurpleAccent, selectedLabelColor = TextPrimary)
                        )
                    }
                }

                if (sortedArtists.isEmpty()) {
                    EmptyGlassState(Icons.Rounded.Person, "No Artists Found", "Add an artist profile or adjust your search.")
                } else {
                    sortedArtists.forEach { artist ->
                        val songCount = trackCountByArtist[artist.name.trim().lowercase()] ?: 0
                        GlassCard(cornerRadius = 16.dp, onClick = { inspectingArtist = artist }, modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    ArtistCircleAvatar(artist.imageUrl, artist.name, Modifier.size(48.dp))
                                    Spacer(Modifier.width(10.dp))
                                    Column(Modifier.weight(1f)) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Text(artist.name, style = MaterialTheme.typography.titleMedium, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            if (artist.verified) Icon(Icons.Rounded.Verified, null, tint = MintAccent, modifier = Modifier.size(16.dp))
                                        }
                                        Text("${artist.primaryGenre} • $songCount song(s) • ${artist.playCount} plays", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                                    }
                                    IconButton(onClick = { editingArtist = artist }, enabled = canWrite) {
                                        Icon(Icons.Rounded.Edit, "Edit artist", tint = MintAccent)
                                    }
                                    IconButton(onClick = { artistPendingDelete = artist }, enabled = canWrite) {
                                        Icon(Icons.Rounded.Delete, "Delete artist", tint = ErrorAccent)
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                                    AdminStatusBadge(if (artist.published) "Published" else "Hidden", if (artist.published) MintAccent else TextMuted)
                                    if (artist.trending) AdminStatusBadge("Popular", WarningAccent)
                                    artist.artistCode?.takeIf { it.isNotBlank() }?.let { AdminStatusBadge(it, PurpleAccent) }
                                    artist.imageAssetId?.takeIf { it.isNotBlank() }?.let { AdminStatusBadge("IMG: $it", TextSecondary) }
                                }
                            }
                        }
                    }
                }
            }

            if (showCreateDialog || editingArtist != null) {
                ArtistEditorDialog(
                    existing = editingArtist,
                    activeGenres = data.genres.filter { it.published }.map { it.name }.ifEmpty { data.genres.map { it.name } },
                    onDismiss = { showCreateDialog = false; editingArtist = null },
                    onSave = { name, genre, bio, uri, imgUrl, pub, ver, trend, onDone ->
                        onSaveArtistWithMedia(editingArtist?.id, name, genre, bio, uri, imgUrl, pub, ver, trend) { ok, err ->
                            onDone(ok, err)
                            if (ok) { showCreateDialog = false; editingArtist = null }
                        }
                    }
                )
            }

            inspectingArtist?.let { art ->
                val songs = data.tracks.filter { it.artistName.equals(art.name, ignoreCase = true) }
                AlertDialog(
                    onDismissRequest = { inspectingArtist = null },
                    containerColor = BgSecondary,
                    titleContentColor = TextPrimary,
                    title = { Text(art.name, fontWeight = FontWeight.Bold) },
                    text = {
                        Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("${art.primaryGenre} • ${art.playCount} plays", color = MintAccent, style = MaterialTheme.typography.labelMedium)
                            if (art.biography.isNotBlank()) Text(art.biography, color = TextSecondary, style = MaterialTheme.typography.bodySmall)
                            Text("Catalogue Tracks (${songs.size})", color = TextPrimary, fontWeight = FontWeight.SemiBold)
                            songs.forEach { t ->
                                Text("• ${t.title} (${trackStatusLabel(t)})", color = TextSecondary, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    },
                    confirmButton = { TextButton(onClick = { inspectingArtist = null }) { Text("Close", color = MintAccent) } }
                )
            }

            artistPendingDelete?.let { del ->
                val linkedSongsCount = data.tracks.count {
                    it.artistId == del.id ||
                        (!del.artistCode.isNullOrBlank() && it.artistCode.equals(del.artistCode, ignoreCase = true)) ||
                        it.artistName.trim().equals(del.name.trim(), ignoreCase = true)
                }
                val warn = buildString {
                    append("Artist ID: ${del.artistCode ?: "Unassigned"}\n")
                    append("Artist Name: ${del.name}\n")
                    append("Image Asset: ${del.imageAssetId ?: "None"}\n")
                    append("Linked Songs: $linkedSongsCount\n\n")
                    append("Linked songs will NOT be deleted. This Artist ID will be permanently retired in Deleted Records and never reused.")
                }
                AdminDeleteConfirmDialog(
                    title = "Delete Artist Profile?",
                    message = warn,
                    confirmLabel = "Delete & Retire ID",
                    onDismiss = { artistPendingDelete = null },
                    onConfirm = { onDeleteArtist(del.id); artistPendingDelete = null }
                )
            }
        }

        AdminSection.POPULAR_ARTISTS -> item {
            var search by remember { mutableStateOf("") }
            var previewArtist by remember { mutableStateOf<Artist?>(null) }

            val popularOrdered = remember(data.artists) {
                data.artists.filter { it.trending }
                    .sortedWith(compareBy<Artist> { it.popularOrder ?: Int.MAX_VALUE }.thenByDescending { it.playCount }.thenBy { it.name.lowercase() })
            }
            val addCandidates = remember(data.artists, search) {
                data.artists.filter { !it.trending && (search.isBlank() || it.name.contains(search.trim(), true)) }
            }

            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                GlassCard(cornerRadius = 18.dp) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.Star, null, tint = PurpleAccent)
                            Text("Popular Artists (${popularOrdered.size})", style = MaterialTheme.typography.titleLarge, color = TextPrimary, fontWeight = FontWeight.Bold)
                        }
                        Text("Control which artists appear in Listener Home Popular Artists and reorder their priority without duplicates.", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    }
                }

                if (popularOrdered.isEmpty()) {
                    EmptyGlassState(Icons.Rounded.Star, "No Popular Artists", "Select any registered artist below to promote them to Popular Artists.")
                } else {
                    val orderedIds = popularOrdered.map { it.id }
                    popularOrdered.forEachIndexed { idx, artist ->
                        GlassCard(cornerRadius = 16.dp, onClick = { previewArtist = artist }) {
                            Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text("#${idx + 1}", style = MaterialTheme.typography.titleMedium, color = PurpleAccent, fontWeight = FontWeight.Bold, modifier = Modifier.width(34.dp))
                                ArtistCircleAvatar(artist.imageUrl, artist.name, Modifier.size(44.dp))
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(artist.name, style = MaterialTheme.typography.titleSmall, color = TextPrimary, maxLines = 1)
                                    Text("${artist.primaryGenre} • ${artist.playCount} plays", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                }
                                IconButton(onClick = { onMovePopularArtistOrder(orderedIds, idx, -1) }, enabled = canWrite && idx > 0) {
                                    Icon(Icons.Rounded.ArrowUpward, "Move up", tint = if (idx > 0) MintAccent else TextMuted)
                                }
                                IconButton(onClick = { onMovePopularArtistOrder(orderedIds, idx, 1) }, enabled = canWrite && idx < popularOrdered.lastIndex) {
                                    Icon(Icons.Rounded.ArrowDownward, "Move down", tint = if (idx < popularOrdered.lastIndex) MintAccent else TextMuted)
                                }
                                TextButton(onClick = { onUpdatePopularArtist(artist, false, null) }, enabled = canWrite) {
                                    Text("Remove", color = ErrorAccent)
                                }
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    label = { Text("Search existing artists to promote") },
                    leadingIcon = { Icon(Icons.Rounded.Search, null, tint = MintAccent) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                addCandidates.forEach { art ->
                    GlassCard(cornerRadius = 14.dp) {
                        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            ArtistCircleAvatar(art.imageUrl, art.name, Modifier.size(42.dp))
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(art.name, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                                Text(art.primaryGenre, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                            }
                            Button(
                                onClick = { onUpdatePopularArtist(art, true, popularOrdered.size + 1) },
                                enabled = canWrite,
                                colors = ButtonDefaults.buttonColors(containerColor = PurpleAccent, contentColor = TextPrimary)
                            ) { Text("Add") }
                        }
                    }
                }
            }

            previewArtist?.let { art ->
                AlertDialog(
                    onDismissRequest = { previewArtist = null },
                    containerColor = BgSecondary,
                    titleContentColor = TextPrimary,
                    title = { Text("${art.name} • Public Profile") },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                            ArtistCircleAvatar(art.imageUrl, art.name, Modifier.size(80.dp))
                            Text(art.primaryGenre, color = MintAccent, style = MaterialTheme.typography.labelLarge)
                            Text(art.biography.ifBlank { "No biography set." }, color = TextSecondary, style = MaterialTheme.typography.bodySmall)
                        }
                    },
                    confirmButton = { TextButton(onClick = { previewArtist = null }) { Text("Close", color = MintAccent) } }
                )
            }
        }
        else -> Unit
    }
}

@Composable
private fun ArtistEditorDialog(
    existing: Artist?,
    activeGenres: List<String>,
    onDismiss: () -> Unit,
    onSave: (
        name: String, genre: String, bio: String, imageUri: Uri?, existingUrl: String?,
        published: Boolean, verified: Boolean, trending: Boolean, onDone: (Boolean, String?) -> Unit
    ) -> Unit
) {
    var name by remember(existing?.id) { mutableStateOf(existing?.name.orEmpty()) }
    var genre by remember(existing?.id) { mutableStateOf(existing?.primaryGenre ?: activeGenres.firstOrNull() ?: "Afrobeat") }
    var bio by remember(existing?.id) { mutableStateOf(existing?.biography.orEmpty()) }
    var imageUrl by remember(existing?.id) { mutableStateOf(existing?.imageUrl.orEmpty()) }
    var pickedUri by remember(existing?.id) { mutableStateOf<Uri?>(null) }
    var published by remember(existing?.id) { mutableStateOf(existing?.published ?: true) }
    var verified by remember(existing?.id) { mutableStateOf(existing?.verified ?: false) }
    var trending by remember(existing?.id) { mutableStateOf(existing?.trending ?: false) }
    var saving by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) { pickedUri = uri; errorMsg = null }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = BgSecondary,
        titleContentColor = TextPrimary,
        title = { Text(if (existing == null) "Register Artist" else "Edit Artist Profile", fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.fillMaxWidth().heightIn(max = 430.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Artist Name *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = genre, onValueChange = { genre = it }, label = { Text("Primary Genre") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedButton(onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Rounded.Image, null, tint = MintAccent, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (pickedUri != null) "Photo Selected (Cloudinary Upload)" else "Upload Artist Photo from Phone")
                }
                if (pickedUri != null) {
                    AsyncImage(model = pickedUri, contentDescription = "Selected artist artwork", modifier = Modifier.size(64.dp))
                }
                OutlinedTextField(value = imageUrl, onValueChange = { imageUrl = it }, label = { Text("Or Image HTTPS URL") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = bio, onValueChange = { bio = it }, label = { Text("Biography") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    AdminFlagToggle("Published", published, !saving) { published = it }
                    AdminFlagToggle("Verified", verified, !saving) { verified = it }
                    AdminFlagToggle("Popular", trending, !saving) { trending = it }
                }
                if (!errorMsg.isNullOrBlank()) Text(errorMsg!!, color = ErrorAccent, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    saving = true
                    onSave(name, genre, bio, pickedUri, imageUrl.takeIf { it.isNotBlank() }, published, verified, trending) { ok, err ->
                        saving = false
                        if (!ok) errorMsg = err
                    }
                },
                enabled = !saving && name.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = MintAccent, contentColor = OnMint)
            ) { Text(if (saving) "Saving..." else "Save Artist", fontWeight = FontWeight.Bold) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = TextSecondary) } }
    )
}
