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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.PermMedia
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Search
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
import com.example.data.model.Track
import com.example.data.model.UserProfile
import com.example.ui.components.EmptyGlassState
import com.example.ui.components.GlassCard
import com.example.ui.components.TrackArtwork
import com.example.ui.screens.AdminSection
import com.example.ui.theme.BgSecondary
import com.example.ui.theme.ErrorAccent
import com.example.ui.theme.MintAccent
import com.example.ui.theme.OnErrorAccent
import com.example.ui.theme.OnMint
import com.example.ui.theme.PurpleAccent
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarningAccent
import com.example.viewmodel.AdminDashboardData

fun LazyListScope.renderMediaAndUsersPane(
    section: AdminSection,
    data: AdminDashboardData,
    canWrite: Boolean,
    playingTrackId: String?,
    isPlaybackPlaying: Boolean,
    onTogglePreviewTrack: (Track) -> Unit,
    onAuditUrl: (trackId: String, url: String, label: String) -> Unit,
    onReplaceCover: (Track, String) -> Unit,
    onUploadAndReplaceTrackCover: (Track, Uri, (Boolean) -> Unit) -> Unit,
    onClearTrackMedia: (Track, Boolean, Boolean) -> Unit,
    onOpenEditTrack: (Track) -> Unit,
    onSaveMusicTrack: (String, String, String, Long, String, Boolean, String, String?) -> Unit,
    onRestrictUser: (String, String) -> Unit,
    onRestoreUser: (String) -> Unit,
    onUploadAndReplaceTrackAudio: (Track, Uri, (Boolean) -> Unit) -> Unit = { _, _, cb -> cb(false) },
    onExportMissingCovers: () -> Unit = {}
) {
    when (section) {
        AdminSection.MEDIA_LIBRARY -> item {
            var activeTab by remember { mutableStateOf("Audio") }
            var searchId by remember { mutableStateOf("") }
            var pendingUploadTrack by remember { mutableStateOf<Track?>(null) }
            var pendingAudioTrack by remember { mutableStateOf<Track?>(null) }
            var usageDialogTrack by remember { mutableStateOf<Pair<Track, Boolean>?>(null) } // Boolean: isCover

            val coverPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
                val target = pendingUploadTrack
                pendingUploadTrack = null
                if (uri != null && target != null) {
                    onUploadAndReplaceTrackCover(target, uri) {}
                }
            }
            val audioPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
                val target = pendingAudioTrack
                pendingAudioTrack = null
                if (uri != null && target != null) {
                    onUploadAndReplaceTrackAudio(target, uri) {}
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                GlassCard(cornerRadius = 18.dp) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.PermMedia, null, tint = MintAccent)
                            Text("Asset Upload Management", style = MaterialTheme.typography.titleLarge, color = TextPrimary, fontWeight = FontWeight.Bold)
                        }
                        val missingCover = data.tracks.count { it.coverUrl.isNullOrBlank() }
                        val brokenAudio = data.tracks.count { !it.audioUrl.startsWith("https://", ignoreCase = true) }
                        Text(
                            text = "${data.tracks.size} songs • ${data.mediaAssets.size} tracked assets • $missingCover missing artwork • $brokenAudio non-HTTPS audio",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (missingCover > 0 || brokenAudio > 0) WarningAccent else MintAccent
                        )
                        OutlinedTextField(
                            value = searchId,
                            onValueChange = { searchId = it },
                            label = { Text("Search by SNG, AUD, COV, IMG ID, or title") },
                            leadingIcon = { Icon(Icons.Rounded.Search, null, tint = MintAccent) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                            listOf("Audio", "Cover Artwork", "Asset History").forEach { tab ->
                                FilterChip(
                                    selected = activeTab == tab,
                                    onClick = { activeTab = tab },
                                    label = { Text(tab) },
                                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = MintAccent, selectedLabelColor = OnMint)
                                )
                            }
                        }
                    }
                }

                val q = searchId.trim().lowercase()
                if (activeTab == "Asset History") {
                    val filteredAssets = data.mediaAssets.filter { a ->
                        q.isEmpty() ||
                            a.assetCode.lowercase().contains(q) ||
                            a.parentCode.lowercase().contains(q) ||
                            a.assetType.lowercase().contains(q) ||
                            a.status.lowercase().contains(q)
                    }
                    if (filteredAssets.isEmpty()) {
                        EmptyGlassState(Icons.Rounded.PermMedia, "No Tracked Assets Yet", "Upload or migrate media to track AUD/COV/IMG replacement history.")
                    } else {
                        filteredAssets.take(60).forEach { asset ->
                            val statusColor = when (asset.status.lowercase()) {
                                "active" -> MintAccent
                                "replaced" -> WarningAccent
                                else -> ErrorAccent
                            }
                            GlassCard(cornerRadius = 14.dp) {
                                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Text("${asset.assetCode} • Parent: ${asset.parentCode}", style = MaterialTheme.typography.titleSmall, color = TextPrimary, fontWeight = FontWeight.Bold)
                                        AdminStatusBadge(asset.status.uppercase(), statusColor)
                                    }
                                    Text("${asset.assetType.uppercase()}${asset.format?.let { " ($it)" }.orEmpty()}${asset.bytes?.let { " • ${it / 1024} KB" }.orEmpty()}", style = MaterialTheme.typography.labelSmall, color = PurpleAccent)
                                    if (!asset.previousAssetCode.isNullOrBlank() || !asset.replacedByAssetCode.isNullOrBlank()) {
                                        Text(
                                            listOfNotNull(
                                                asset.previousAssetCode?.let { "Prev: $it" },
                                                asset.replacedByAssetCode?.let { "Replaced by: $it" }
                                            ).joinToString(" → "),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = WarningAccent
                                        )
                                    }
                                    Text(asset.url, style = MaterialTheme.typography.labelSmall, color = TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                } else {
                    val filteredTracks = data.tracks.filter { t ->
                        q.isEmpty() ||
                            t.title.lowercase().contains(q) ||
                            t.artistName.lowercase().contains(q) ||
                            t.songCode.orEmpty().lowercase().contains(q) ||
                            t.audioAssetId.orEmpty().lowercase().contains(q) ||
                            t.coverAssetId.orEmpty().lowercase().contains(q)
                    }
                    filteredTracks.forEach { track ->
                        val auditStatus = data.mediaAuditResults[track.id]
                        val isPlayingThis = playingTrackId == track.id && isPlaybackPlaying
                        GlassCard(cornerRadius = 16.dp) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    TrackArtwork(track.coverUrl, track.title, Modifier.size(48.dp), 8.dp)
                                    Column(Modifier.weight(1f)) {
                                        Text(track.title, style = MaterialTheme.typography.titleMedium, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text("${track.artistName} • ${track.songCode ?: "No SNG"} • ${if (activeTab == "Audio") "AUD: ${track.audioAssetId ?: "—"}" else "COV: ${track.coverAssetId ?: "—"}"}", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                                    }
                                    if (activeTab == "Audio") {
                                        IconButton(onClick = { onTogglePreviewTrack(track) }) {
                                            Icon(if (isPlayingThis) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, "Preview audio", tint = MintAccent)
                                        }
                                    }
                                }
                                val targetUrl = if (activeTab == "Audio") track.audioUrl else track.coverUrl.orEmpty()
                                Text(
                                    text = targetUrl.ifBlank { if (activeTab == "Audio") "Missing audio URL" else "Missing cover artwork URL" },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (targetUrl.startsWith("https://", true)) TextMuted else WarningAccent,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (!auditStatus.isNullOrBlank()) {
                                    Text(auditStatus, style = MaterialTheme.typography.labelMedium, color = if (auditStatus.contains("ERROR", true)) ErrorAccent else MintAccent)
                                }
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(
                                        onClick = { onAuditUrl(track.id, targetUrl, activeTab) },
                                        enabled = targetUrl.isNotBlank(),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Rounded.Link, null, tint = MintAccent, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Audit")
                                    }
                                    if (activeTab == "Cover Artwork") {
                                        OutlinedButton(
                                            onClick = {
                                                pendingUploadTrack = track
                                                coverPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                            },
                                            enabled = canWrite,
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(Icons.Rounded.Image, null, tint = PurpleAccent, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Replace")
                                        }
                                        IconButton(
                                            onClick = { usageDialogTrack = track to true },
                                            enabled = canWrite && !track.coverUrl.isNullOrBlank()
                                        ) { Icon(Icons.Rounded.Delete, "Check usage & clear cover", tint = ErrorAccent) }
                                    } else {
                                        OutlinedButton(
                                            onClick = {
                                                pendingAudioTrack = track
                                                audioPicker.launch(arrayOf("audio/*"))
                                            },
                                            enabled = canWrite,
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(Icons.Rounded.Edit, null, tint = PurpleAccent, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Replace")
                                        }
                                        IconButton(
                                            onClick = { usageDialogTrack = track to false },
                                            enabled = canWrite && track.audioUrl.isNotBlank()
                                        ) { Icon(Icons.Rounded.Delete, "Check usage & clear audio", tint = ErrorAccent) }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            usageDialogTrack?.let { (track, isCover) ->
                val url = if (isCover) track.coverUrl.orEmpty() else track.audioUrl
                val plRefs = data.playlists.count { it.coverUrl?.trim() == url.trim() }
                val trackRefs = data.tracks.count { it.audioUrl.trim() == url.trim() || it.coverUrl?.trim() == url.trim() }
                AdminDeleteConfirmDialog(
                    title = if (isCover) "Clear Cover Reference?" else "Clear Audio Reference?",
                    message = "Usage check: $trackRefs track(s) and $plRefs playlist(s) reference this URL. Clearing removes only this track's ${if (isCover) "cover" else "audio"} field.",
                    confirmLabel = "Clear Reference",
                    onDismiss = { usageDialogTrack = null },
                    onConfirm = {
                        onClearTrackMedia(track, isCover, !isCover)
                        usageDialogTrack = null
                    }
                )
            }
        }

        AdminSection.AUDIO_AUDIT -> item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Audio Files & Link Health Audit", style = MaterialTheme.typography.titleLarge, color = TextPrimary, fontWeight = FontWeight.Bold)
                data.tracks.forEach { track ->
                    val auditStatus = data.mediaAuditResults[track.id]
                    val isPlayingThis = playingTrackId == track.id && isPlaybackPlaying
                    GlassCard(cornerRadius = 16.dp) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(track.title, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                                    Text("${track.artistName} • ${track.audioFormat ?: "audio"} • ${track.audioQuality ?: "Standard"}", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                                }
                                IconButton(onClick = { onTogglePreviewTrack(track) }) {
                                    Icon(if (isPlayingThis) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, "Play audio", tint = MintAccent)
                                }
                            }
                            Text(
                                text = track.audioUrl.ifBlank { "Missing audio URL" },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (track.audioUrl.startsWith("https://")) TextMuted else ErrorAccent,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (!auditStatus.isNullOrBlank()) {
                                Text(auditStatus, style = MaterialTheme.typography.labelMedium, color = if (auditStatus.contains("ERROR", true)) ErrorAccent else MintAccent)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = { onAuditUrl(track.id, track.audioUrl, "Audio") }, shape = CircleShape, modifier = Modifier.weight(1f)) {
                                    Icon(Icons.Rounded.Link, null, tint = MintAccent, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Audit Audio", color = MintAccent)
                                }
                                if (!track.coverUrl.isNullOrBlank()) {
                                    OutlinedButton(onClick = { onAuditUrl(track.id, track.coverUrl, "Cover") }, shape = CircleShape, modifier = Modifier.weight(1f)) {
                                        Icon(Icons.Rounded.Image, null, tint = PurpleAccent, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Audit Cover", color = PurpleAccent)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        AdminSection.COVERS -> item {
            var pendingCoverTrack by remember { mutableStateOf<Track?>(null) }
            val coverPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
                val target = pendingCoverTrack
                pendingCoverTrack = null
                if (uri != null && target != null) {
                    onUploadAndReplaceTrackCover(target, uri) {}
                }
            }
            val missingCovers = data.tracks.count { it.coverUrl.isNullOrBlank() }
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                GlassCard(cornerRadius = 16.dp) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Cover Artwork Manager", style = MaterialTheme.typography.titleLarge, color = TextPrimary, fontWeight = FontWeight.Bold)
                        Text("${data.tracks.size - missingCovers} attached • $missingCovers missing artwork", style = MaterialTheme.typography.bodySmall, color = if (missingCovers > 0) WarningAccent else MintAccent)
                        OutlinedButton(
                            onClick = onExportMissingCovers,
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("btn_covers_quick_export")
                        ) {
                            Text("EXPORT Missing / Broken Covers", color = MintAccent, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
                data.tracks.forEach { track ->
                    var draftCover by remember(track.id, track.coverUrl) { mutableStateOf(track.coverUrl.orEmpty()) }
                    GlassCard(cornerRadius = 16.dp) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                TrackArtwork(track.coverUrl, track.title, Modifier.size(52.dp), 10.dp)
                                Column(Modifier.weight(1f)) {
                                    Text(track.title, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                                    Text(if (track.coverUrl.isNullOrBlank()) "Missing cover URL" else "Cover attached", style = MaterialTheme.typography.labelSmall, color = if (track.coverUrl.isNullOrBlank()) WarningAccent else MintAccent)
                                }
                                OutlinedButton(
                                    onClick = {
                                        pendingCoverTrack = track
                                        coverPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                    },
                                    enabled = canWrite
                                ) { Text("Upload Phone Photo") }
                            }
                            OutlinedTextField(value = draftCover, onValueChange = { draftCover = it }, enabled = canWrite, label = { Text("HTTPS Cover Artwork URL") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            Button(
                                onClick = { onReplaceCover(track, draftCover) },
                                enabled = canWrite && draftCover.trim().startsWith("https://"),
                                colors = ButtonDefaults.buttonColors(containerColor = MintAccent, contentColor = OnMint),
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("Save Cover Artwork", fontWeight = FontWeight.Bold) }
                        }
                    }
                }
            }
        }

        AdminSection.METADATA_EDITOR -> item {
            var search by remember { mutableStateOf("") }
            val filtered = remember(data.tracks, search) {
                data.tracks.filter { search.isBlank() || it.title.contains(search.trim(), true) || it.artistName.contains(search.trim(), true) }
            }
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                GlassCard(cornerRadius = 16.dp) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Metadata Editor", style = MaterialTheme.typography.titleLarge, color = TextPrimary, fontWeight = FontWeight.Bold)
                        Text("Edit existing Firestore song records in place without duplicating tracks or erasing audioUrl.", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    }
                }
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    label = { Text("Find track to edit metadata") },
                    leadingIcon = { Icon(Icons.Rounded.Search, null, tint = MintAccent) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                filtered.forEach { track ->
                    GlassCard(cornerRadius = 14.dp) {
                        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            TrackArtwork(track.coverUrl, track.title, Modifier.size(44.dp), 8.dp)
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(track.title, style = MaterialTheme.typography.titleSmall, color = TextPrimary, maxLines = 1)
                                Text("${track.artistName} • ${track.genre} • ${track.album.ifBlank { "Single" }}", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                            }
                            Button(
                                onClick = { onOpenEditTrack(track) },
                                enabled = canWrite,
                                colors = ButtonDefaults.buttonColors(containerColor = MintAccent, contentColor = OnMint)
                            ) {
                                Icon(Icons.Rounded.Edit, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Edit")
                            }
                        }
                    }
                }
            }
        }

        AdminSection.MUSIC_RECORDS -> item {
            var title by remember { mutableStateOf("") }
            var artist by remember { mutableStateOf("") }
            var album by remember { mutableStateOf("") }
            var genre by remember { mutableStateOf(data.genres.firstOrNull()?.name ?: "Afrobeat") }
            var coverUrl by remember { mutableStateOf("") }
            var durationSec by remember { mutableStateOf("180") }
            var audioUrl by remember { mutableStateOf("") }
            var isPublic by remember { mutableStateOf(true) }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                GlassCard(cornerRadius = 18.dp) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Shared Music Records (music_tracks)", style = MaterialTheme.typography.titleLarge, color = TextPrimary, fontWeight = FontWeight.Bold)
                        OutlinedTextField(value = title, onValueChange = { title = it }, enabled = canWrite, label = { Text("Title *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = artist, onValueChange = { artist = it }, enabled = canWrite, label = { Text("Artist *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = album, onValueChange = { album = it }, enabled = canWrite, label = { Text("Album") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = genre, onValueChange = { genre = it }, enabled = canWrite, label = { Text("Genre") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = audioUrl, onValueChange = { audioUrl = it }, enabled = canWrite, label = { Text("Audio URL *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = coverUrl, onValueChange = { coverUrl = it }, enabled = canWrite, label = { Text("Cover URL (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("Public Access", color = TextSecondary)
                            Switch(checked = isPublic, onCheckedChange = { if (canWrite) isPublic = it }, enabled = canWrite)
                        }
                        Button(
                            onClick = {
                                if (title.isNotBlank() && artist.isNotBlank() && audioUrl.isNotBlank()) {
                                    onSaveMusicTrack(title, artist, album, durationSec.toLongOrNull() ?: 0L, audioUrl, isPublic, genre, coverUrl.takeIf { it.isNotBlank() })
                                    title = ""; artist = ""; album = ""; audioUrl = ""; coverUrl = ""
                                }
                            },
                            enabled = canWrite,
                            colors = ButtonDefaults.buttonColors(containerColor = MintAccent, contentColor = OnMint),
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Create Music Record", fontWeight = FontWeight.Bold) }
                    }
                }
                data.musicTracks.forEach { record ->
                    GlassCard(cornerRadius = 14.dp) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(record.title, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                            Text("${record.artist} • ${record.genre} • ${record.status}", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        }
                    }
                }
            }
        }

        AdminSection.USER_MANAGEMENT -> item {
            var search by remember { mutableStateOf("") }
            var userToRestrict by remember { mutableStateOf<UserProfile?>(null) }
            var restrictReason by remember { mutableStateOf("") }

            val filteredUsers = remember(data.users, search) {
                val q = search.trim()
                data.users.filter {
                    val uid = it.userId.ifBlank { it.id }
                    q.isEmpty() || it.displayName.contains(q, true) || it.email.contains(q, true) || uid.contains(q, true)
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                GlassCard(cornerRadius = 18.dp) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.People, null, tint = PurpleAccent)
                            Text("Registered Listeners (${data.users.size})", style = MaterialTheme.typography.titleLarge, color = TextPrimary, fontWeight = FontWeight.Bold)
                        }
                        Surface(
                            color = WarningAccent.copy(alpha = 0.12f),
                            border = BorderStroke(1.dp, WarningAccent.copy(alpha = 0.45f)),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Row(Modifier.padding(10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Rounded.Info, null, tint = WarningAccent, modifier = Modifier.size(18.dp))
                                Text(
                                    text = "Restrictions immediately block Firestore uploads, playlist edits, and reports via Security Rules. Revoking Firebase Auth sign-in/refresh tokens requires a trusted backend (Firebase Admin SDK).",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextPrimary
                                )
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    label = { Text("Search listeners by name or email") },
                    leadingIcon = { Icon(Icons.Rounded.Search, null, tint = MintAccent) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("input_user_management_search")
                )

                if (filteredUsers.isEmpty()) {
                    EmptyGlassState(Icons.Rounded.People, "No Listeners Found", "Registered listener accounts appear here.")
                } else {
                    filteredUsers.forEach { user ->
                        val resolvedUid = user.userId.ifBlank { user.id }
                        GlassCard(cornerRadius = 16.dp) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(user.displayName.ifBlank { "Listener" }, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                                        Text(user.email.ifBlank { "No email recorded" }, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                                        Text("Joined: ${formatTimestampLabel(user.createdAt)} • Status: ${user.accountStatus}", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                                    }
                                    AdminStatusBadge(
                                        text = if (user.isRestricted) "Restricted" else "Active",
                                        color = if (user.isRestricted) ErrorAccent else MintAccent
                                    )
                                }
                                if (user.isRestricted && !user.restrictionReason.isNullOrBlank()) {
                                    Text("Reason: ${user.restrictionReason}", style = MaterialTheme.typography.labelSmall, color = ErrorAccent)
                                }
                                if (user.isRestricted) {
                                    Button(
                                        onClick = { onRestoreUser(resolvedUid) },
                                        enabled = canWrite,
                                        colors = ButtonDefaults.buttonColors(containerColor = MintAccent, contentColor = OnMint),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Icon(Icons.Rounded.Restore, null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Restore Account", fontWeight = FontWeight.Bold)
                                    }
                                } else {
                                    OutlinedButton(
                                        onClick = { userToRestrict = user; restrictReason = "" },
                                        enabled = canWrite,
                                        border = BorderStroke(1.dp, ErrorAccent),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Icon(Icons.Rounded.Block, null, tint = ErrorAccent, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Restrict Account", color = ErrorAccent)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            userToRestrict?.let { target ->
                AlertDialog(
                    onDismissRequest = { userToRestrict = null },
                    containerColor = BgSecondary,
                    titleContentColor = TextPrimary,
                    title = { Text("Restrict ${target.displayName.ifBlank { target.email }}?") },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Restricting blocks track uploads, playlist edits, and report submissions via Firestore Rules.", color = TextSecondary)
                            OutlinedTextField(
                                value = restrictReason,
                                onValueChange = { restrictReason = it },
                                label = { Text("Restriction reason *") },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    },
                    confirmButton = {
                        Button(
                            onClick = {
                                onRestrictUser(target.userId.ifBlank { target.id }, restrictReason)
                                userToRestrict = null
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = ErrorAccent, contentColor = OnErrorAccent)
                        ) { Text("Restrict", fontWeight = FontWeight.Bold) }
                    },
                    dismissButton = { TextButton(onClick = { userToRestrict = null }) { Text("Cancel", color = TextSecondary) } }
                )
            }
        }
        else -> Unit
    }
}
