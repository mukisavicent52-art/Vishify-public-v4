package com.example.ui.screens.admin

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Publish
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Unpublished
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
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
import androidx.compose.runtime.mutableStateListOf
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
import com.example.data.model.Playlist
import com.example.data.model.Track
import com.example.ui.components.EmptyGlassState
import com.example.ui.components.GlassCard
import com.example.ui.components.TrackArtwork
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
import com.example.viewmodel.AdminDashboardData

fun LazyListScope.renderPlaylistsAdminPane(
    data: AdminDashboardData,
    canWrite: Boolean,
    onSavePlaylistWithMedia: (
        playlistId: String?, name: String, description: String, coverUri: Uri?,
        existingCoverUrl: String?, visibility: String, trackIds: List<String>,
        onDone: (Boolean, String?) -> Unit
    ) -> Unit,
    onUpdatePlaylistVisibility: (Playlist, String) -> Unit,
    onDeletePlaylist: (String) -> Unit
) {
    item {
        var editingPlaylist by remember { mutableStateOf<Playlist?>(null) }
        var showCreateModal by remember { mutableStateOf(false) }
        var previewPlaylist by remember { mutableStateOf<Playlist?>(null) }
        var playlistPendingDelete by remember { mutableStateOf<Playlist?>(null) }

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            GlassCard(cornerRadius = 18.dp) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Curated Playlists (${data.playlists.size})", style = MaterialTheme.typography.titleLarge, color = TextPrimary, fontWeight = FontWeight.Bold)
                        Text("Create, curate track order, upload cover artwork, and publish playlists to listeners.", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    }
                    Button(
                        onClick = { showCreateModal = true },
                        enabled = canWrite,
                        colors = ButtonDefaults.buttonColors(containerColor = MintAccent, contentColor = OnMint),
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("btn_admin_create_playlist")
                    ) {
                        Icon(Icons.Rounded.Add, null)
                        Spacer(Modifier.width(4.dp))
                        Text("Create", fontWeight = FontWeight.Bold)
                    }
                }
            }

            if (data.playlists.isEmpty()) {
                EmptyGlassState(Icons.AutoMirrored.Rounded.PlaylistPlay, "No Playlists", "Create an editorial playlist above.")
            } else {
                data.playlists.forEach { pl ->
                    val isPublic = pl.visibility.equals("public", ignoreCase = true)
                    GlassCard(cornerRadius = 16.dp, onClick = { previewPlaylist = pl }) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                TrackArtwork(pl.coverUrl, pl.name, Modifier.size(52.dp), 10.dp)
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(pl.name, style = MaterialTheme.typography.titleMedium, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    if (pl.description.isNotBlank()) {
                                        Text(pl.description, style = MaterialTheme.typography.bodySmall, color = TextSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    }
                                    Text("${pl.ownerName} • ${pl.trackIds.size} track(s)", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                                }
                                AdminStatusBadge(if (isPublic) "Published" else "Private", if (isPublic) MintAccent else TextMuted)
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = { editingPlaylist = pl }, enabled = canWrite, modifier = Modifier.weight(1f)) {
                                    Icon(Icons.Rounded.Edit, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Edit")
                                }
                                if (isPublic) {
                                    OutlinedButton(onClick = { onUpdatePlaylistVisibility(pl, "private") }, enabled = canWrite, modifier = Modifier.weight(1f)) {
                                        Icon(Icons.Rounded.Unpublished, null, tint = WarningAccent, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Unpublish", color = WarningAccent)
                                    }
                                } else {
                                    Button(
                                        onClick = { onUpdatePlaylistVisibility(pl, "public") },
                                        enabled = canWrite,
                                        colors = ButtonDefaults.buttonColors(containerColor = MintAccent, contentColor = OnMint),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Rounded.Publish, null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Publish")
                                    }
                                }
                                IconButton(onClick = { playlistPendingDelete = pl }, enabled = canWrite) {
                                    Icon(Icons.Rounded.Delete, "Delete playlist", tint = ErrorAccent)
                                }
                            }
                        }
                    }
                }
            }
        }

        if (showCreateModal || editingPlaylist != null) {
            AdminPlaylistEditorDialog(
                existing = editingPlaylist,
                availableTracks = data.tracks,
                availableGenres = data.genres.map { it.name }.distinct(),
                onDismiss = { showCreateModal = false; editingPlaylist = null },
                onSave = { name, desc, uri, existingCover, vis, trackIds, onDone ->
                    onSavePlaylistWithMedia(editingPlaylist?.id, name, desc, uri, existingCover, vis, trackIds) { ok, err ->
                        onDone(ok, err)
                        if (ok) { showCreateModal = false; editingPlaylist = null }
                    }
                }
            )
        }

        previewPlaylist?.let { pl ->
            val trackMap = data.tracks.associateBy { it.id }
            AlertDialog(
                onDismissRequest = { previewPlaylist = null },
                containerColor = BgSecondary,
                titleContentColor = TextPrimary,
                title = { Text(pl.name, fontWeight = FontWeight.Bold) },
                text = {
                    Column(Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (pl.description.isNotBlank()) Text(pl.description, color = TextSecondary, style = MaterialTheme.typography.bodySmall)
                        Text("Tracks (${pl.trackIds.size})", color = MintAccent, style = MaterialTheme.typography.labelLarge)
                        if (pl.trackIds.isEmpty()) {
                            Text("No tracks added to this playlist yet.", color = TextMuted)
                        } else {
                            pl.trackIds.forEachIndexed { idx, tid ->
                                val tr = trackMap[tid]
                                Text(
                                    text = "${idx + 1}. ${tr?.title ?: tid} — ${tr?.artistName ?: "Unknown"}",
                                    color = TextPrimary,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }
                },
                confirmButton = { TextButton(onClick = { previewPlaylist = null }) { Text("Close", color = MintAccent) } }
            )
        }

        playlistPendingDelete?.let { del ->
            AdminDeleteConfirmDialog(
                title = "Delete Playlist?",
                message = "Remove playlist \"${del.name}\" permanently?",
                onDismiss = { playlistPendingDelete = null },
                onConfirm = { onDeletePlaylist(del.id); playlistPendingDelete = null }
            )
        }
    }
}

@Composable
private fun AdminPlaylistEditorDialog(
    existing: Playlist?,
    availableTracks: List<Track>,
    availableGenres: List<String>,
    onDismiss: () -> Unit,
    onSave: (
        name: String, description: String, coverUri: Uri?, existingCoverUrl: String?,
        visibility: String, trackIds: List<String>, onDone: (Boolean, String?) -> Unit
    ) -> Unit
) {
    var name by remember(existing?.id) { mutableStateOf(existing?.name.orEmpty()) }
    var description by remember(existing?.id) { mutableStateOf(existing?.description.orEmpty()) }
    var coverUri by remember(existing?.id) { mutableStateOf<Uri?>(null) }
    var existingCoverUrl by remember(existing?.id) { mutableStateOf(existing?.coverUrl.orEmpty()) }
    var isPublic by remember(existing?.id) { mutableStateOf((existing?.visibility ?: "public").equals("public", true)) }
    val selectedTrackIds = remember(existing?.id) {
        mutableStateListOf<String>().apply { addAll(existing?.trackIds.orEmpty().distinct()) }
    }
    var trackSearch by remember { mutableStateOf("") }
    var genreFilter by remember { mutableStateOf("All") }
    var saving by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val coverPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) { coverUri = uri; errorMsg = null }
    }

    val trackById = remember(availableTracks) { availableTracks.associateBy { it.id } }
    val filteredPickerTracks = remember(availableTracks, trackSearch, genreFilter) {
        availableTracks.filter { t ->
            val q = trackSearch.trim()
            val matchesQ = q.isEmpty() || t.title.contains(q, true) || t.artistName.contains(q, true)
            val matchesG = genreFilter == "All" || t.genre.equals(genreFilter, true)
            matchesQ && matchesG
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = BgSecondary,
        titleContentColor = TextPrimary,
        title = { Text(if (existing == null) "Create Playlist" else "Edit Playlist", fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.fillMaxWidth().heightIn(max = 480.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Playlist Title *") }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("input_admin_playlist_title"))
                OutlinedTextField(value = description, onValueChange = { description = it }, label = { Text("Description (optional)") }, minLines = 2, modifier = Modifier.fillMaxWidth())

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (coverUri != null) {
                        AsyncImage(model = coverUri, contentDescription = "Selected playlist cover", modifier = Modifier.size(54.dp))
                    } else {
                        TrackArtwork(existingCoverUrl.takeIf { it.isNotBlank() }, name.ifBlank { "Playlist" }, Modifier.size(54.dp), 10.dp)
                    }
                    OutlinedButton(
                        onClick = { coverPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        enabled = !saving,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.Image, null, tint = MintAccent, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (coverUri != null || existingCoverUrl.isNotBlank()) "Replace Cover" else "Upload Cover")
                    }
                }
                OutlinedTextField(value = existingCoverUrl, onValueChange = { existingCoverUrl = it }, label = { Text("Or Cover HTTPS URL") }, singleLine = true, modifier = Modifier.fillMaxWidth())

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Published (Visible to Listeners)", color = TextPrimary)
                    Switch(checked = isPublic, onCheckedChange = { isPublic = it }, enabled = !saving)
                }

                if (selectedTrackIds.isNotEmpty()) {
                    Text("Selected Track Order (${selectedTrackIds.size})", style = MaterialTheme.typography.labelLarge, color = MintAccent)
                    selectedTrackIds.forEachIndexed { idx, tid ->
                        val t = trackById[tid]
                        Surface(color = BgElevated, shape = RoundedCornerShape(10.dp)) {
                            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text("${idx + 1}.", color = MintAccent, fontWeight = FontWeight.Bold, modifier = Modifier.width(24.dp))
                                Text(t?.title ?: tid, color = TextPrimary, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                IconButton(onClick = {
                                    if (idx > 0) {
                                        val item = selectedTrackIds.removeAt(idx)
                                        selectedTrackIds.add(idx - 1, item)
                                    }
                                }, enabled = idx > 0) { Icon(Icons.Rounded.ArrowUpward, "Move up", modifier = Modifier.size(16.dp)) }
                                IconButton(onClick = {
                                    if (idx < selectedTrackIds.lastIndex) {
                                        val item = selectedTrackIds.removeAt(idx)
                                        selectedTrackIds.add(idx + 1, item)
                                    }
                                }, enabled = idx < selectedTrackIds.lastIndex) { Icon(Icons.Rounded.ArrowDownward, "Move down", modifier = Modifier.size(16.dp)) }
                                IconButton(onClick = { selectedTrackIds.remove(tid) }) {
                                    Icon(Icons.Rounded.Close, "Remove track", tint = ErrorAccent, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }

                Text("Pick Songs for Playlist", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                OutlinedTextField(value = trackSearch, onValueChange = { trackSearch = it }, label = { Text("Search songs") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    (listOf("All") + availableGenres).forEach { g ->
                        FilterChip(
                            selected = genreFilter == g,
                            onClick = { genreFilter = g },
                            label = { Text(g) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = PurpleAccent, selectedLabelColor = TextPrimary)
                        )
                    }
                }
                filteredPickerTracks.take(25).forEach { track ->
                    val checked = track.id in selectedTrackIds
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = checked,
                            onCheckedChange = { next ->
                                if (next && track.id !in selectedTrackIds) selectedTrackIds.add(track.id)
                                else if (!next) selectedTrackIds.remove(track.id)
                            }
                        )
                        TrackArtwork(track.coverUrl, track.title, Modifier.size(34.dp), 6.dp)
                        Spacer(Modifier.width(8.dp))
                        Column(Modifier.weight(1f)) {
                            Text(track.title, color = TextPrimary, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${track.artistName} • ${formatDurationLabel(track.durationMs)}", color = TextMuted, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }

                if (!errorMsg.isNullOrBlank()) Text(errorMsg!!, color = ErrorAccent, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    saving = true
                    onSave(name, description, coverUri, existingCoverUrl.takeIf { it.isNotBlank() }, if (isPublic) "public" else "private", selectedTrackIds.toList()) { ok, err ->
                        saving = false
                        if (!ok) errorMsg = err
                    }
                },
                enabled = !saving && name.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = MintAccent, contentColor = OnMint)
            ) {
                if (saving) { CircularProgressIndicator(color = OnMint, strokeWidth = 2.dp, modifier = Modifier.size(16.dp)); Spacer(Modifier.width(6.dp)) }
                Text(if (saving) "Saving..." else "Save Playlist", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = TextSecondary) } }
    )
}
