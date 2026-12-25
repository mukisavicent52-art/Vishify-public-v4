package com.example.ui.screens.admin

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.MissingSongRequest
import com.example.data.model.MissingSongRequestStatus
import com.example.ui.components.EmptyGlassState
import com.example.ui.components.GlassCard
import com.example.ui.theme.BgElevated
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
import com.example.viewmodel.AdminDashboardData
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun LazyListScope.renderMissingSongRequestsPane(
    data: AdminDashboardData,
    canWrite: Boolean,
    onUpdateRequestStatus: (
        request: MissingSongRequest,
        status: MissingSongRequestStatus,
        adminNote: String,
        fulfilledTrackId: String?,
        onDone: (Boolean) -> Unit
    ) -> Unit,
    onDeleteRequest: (String) -> Unit,
    onFulfillInCatalogue: (MissingSongRequest) -> Unit
) {
    item {
        var searchQuery by remember { mutableStateOf("") }
        var selectedFilter by remember { mutableStateOf("All") }
        var inspectedRequest by remember { mutableStateOf<MissingSongRequest?>(null) }
        var requestPendingDelete by remember { mutableStateOf<MissingSongRequest?>(null) }

        val requests = data.missingSongRequests
        val duplicateCounts = remember(requests) {
            requests.groupingBy { it.resolvedNormalizedKey }.eachCount()
        }

        val statusFilters = listOf(
            "All",
            MissingSongRequestStatus.PENDING.label,
            MissingSongRequestStatus.APPROVED.label,
            MissingSongRequestStatus.FULFILLED.label,
            MissingSongRequestStatus.REJECTED.label
        )

        val filtered = remember(requests, searchQuery, selectedFilter) {
            val q = searchQuery.trim()
            requests.filter { req ->
                val matchesSearch = q.isEmpty() ||
                    req.song_title.contains(q, ignoreCase = true) ||
                    req.artist_name.contains(q, ignoreCase = true) ||
                    (req.album ?: "").contains(q, ignoreCase = true) ||
                    req.user_name.contains(q, ignoreCase = true) ||
                    req.user_uid.contains(q, ignoreCase = true)
                val matchesStatus = when (selectedFilter) {
                    MissingSongRequestStatus.PENDING.label -> req.parsedStatus == MissingSongRequestStatus.PENDING
                    MissingSongRequestStatus.APPROVED.label -> req.parsedStatus == MissingSongRequestStatus.APPROVED
                    MissingSongRequestStatus.FULFILLED.label -> req.parsedStatus == MissingSongRequestStatus.FULFILLED
                    MissingSongRequestStatus.REJECTED.label -> req.parsedStatus == MissingSongRequestStatus.REJECTED
                    else -> true
                }
                matchesSearch && matchesStatus
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            GlassCard(cornerRadius = 18.dp) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Missing Song Requests",
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Review listener song requests, detect duplicates, add notes, or jump directly to Catalogue upload to fulfill.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                label = { Text("Search by song title, artist, or requester") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = MintAccent) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("input_admin_missing_requests_search")
            )

            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                statusFilters.forEach { filter ->
                    val count = when (filter) {
                        "All" -> requests.size
                        MissingSongRequestStatus.PENDING.label -> requests.count { it.parsedStatus == MissingSongRequestStatus.PENDING }
                        MissingSongRequestStatus.APPROVED.label -> requests.count { it.parsedStatus == MissingSongRequestStatus.APPROVED }
                        MissingSongRequestStatus.FULFILLED.label -> requests.count { it.parsedStatus == MissingSongRequestStatus.FULFILLED }
                        MissingSongRequestStatus.REJECTED.label -> requests.count { it.parsedStatus == MissingSongRequestStatus.REJECTED }
                        else -> 0
                    }
                    FilterChip(
                        selected = selectedFilter == filter,
                        onClick = { selectedFilter = filter },
                        label = { Text("$filter ($count)") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MintAccent,
                            selectedLabelColor = OnMint
                        ),
                        modifier = Modifier.testTag("filter_missing_req_${filter.lowercase()}")
                    )
                }
            }

            if (filtered.isEmpty()) {
                EmptyGlassState(
                    icon = Icons.Rounded.QueueMusic,
                    title = "No Missing Song Requests",
                    subtitle = "Requests submitted by listeners via the floating request bubble will appear here."
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    filtered.forEach { req ->
                        val dupCount = duplicateCounts[req.resolvedNormalizedKey] ?: 1
                        val statusColor = missingSongStatusColor(req.parsedStatus)
                        GlassCard(
                            cornerRadius = 16.dp,
                            onClick = { inspectedRequest = req },
                            modifier = Modifier.fillMaxWidth().testTag("admin_missing_req_card_${req.request_id}")
                        ) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(Modifier.weight(1f).padding(end = 8.dp)) {
                                        Text(
                                            text = req.song_title,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = TextPrimary,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${req.artist_name}${if (!req.album.isNullOrBlank()) " • ${req.album}" else ""}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MintAccent,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    AdminStatusBadge(req.parsedStatus.label, statusColor)
                                }

                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (dupCount > 1) {
                                        AdminStatusBadge("Duplicate ×$dupCount", WarningAccent)
                                    }
                                    if (!req.song_url.isNullOrBlank()) {
                                        AdminStatusBadge("Has Reference URL", PurpleAccent)
                                    }
                                }

                                if (!req.description.isNullOrBlank()) {
                                    Text(
                                        text = req.description.orEmpty(),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (!req.admin_note.isNullOrBlank()) {
                                    Text(
                                        text = "Admin Note: ${req.admin_note}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = PurpleAccent,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "By ${req.user_name.ifBlank { req.user_uid }} • ${formatAdminRequestTime(req.created_at?.toDate()?.time ?: 0L)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text("Inspect →", style = MaterialTheme.typography.labelSmall, color = PurpleAccent)
                                }
                            }
                        }
                    }
                }
            }
        }

        inspectedRequest?.let { current ->
            val dupCount = duplicateCounts[current.resolvedNormalizedKey] ?: 1
            MissingSongRequestInspectorDialog(
                request = current,
                duplicateCount = dupCount,
                canWrite = canWrite,
                onDismiss = { inspectedRequest = null },
                onUpdateStatus = { newStatus, note ->
                    onUpdateRequestStatus(current, newStatus, note, current.fulfilled_track_id?.takeIf { it.isNotBlank() }) { ok ->
                        if (ok) inspectedRequest = null
                    }
                },
                onFulfillInCatalogue = {
                    inspectedRequest = null
                    onFulfillInCatalogue(current)
                },
                onDelete = {
                    inspectedRequest = null
                    requestPendingDelete = current
                }
            )
        }

        requestPendingDelete?.let { delReq ->
            AdminDeleteConfirmDialog(
                title = "Delete Song Request?",
                message = "Permanently remove the request for \"${delReq.song_title}\" by ${delReq.artist_name}?",
                onDismiss = { requestPendingDelete = null },
                onConfirm = {
                    onDeleteRequest(delReq.request_id)
                    requestPendingDelete = null
                }
            )
        }
    }
}

@Composable
private fun MissingSongRequestInspectorDialog(
    request: MissingSongRequest,
    duplicateCount: Int,
    canWrite: Boolean,
    onDismiss: () -> Unit,
    onUpdateStatus: (MissingSongRequestStatus, String) -> Unit,
    onFulfillInCatalogue: () -> Unit,
    onDelete: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    var adminNote by remember(request.request_id) { mutableStateOf(request.admin_note.orEmpty()) }
    var selectedStatus by remember(request.request_id) { mutableStateOf(request.parsedStatus) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = BgSecondary,
        titleContentColor = TextPrimary,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Song Request Details", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                if (canWrite) {
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(Icons.Rounded.Delete, contentDescription = "Delete request", tint = ErrorAccent)
                    }
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(request.song_title, style = MaterialTheme.typography.titleLarge, color = TextPrimary, fontWeight = FontWeight.Bold)
                Text("Artist: ${request.artist_name}", style = MaterialTheme.typography.bodyMedium, color = MintAccent)
                if (!request.album.isNullOrBlank()) {
                    Text("Album: ${request.album}", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                }
                Text("Requester: ${request.user_name.ifBlank { "Listener" }} (${request.user_uid})", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                Text("Submitted: ${formatAdminRequestTime(request.created_at?.toDate()?.time ?: 0L)}", style = MaterialTheme.typography.labelSmall, color = TextMuted)

                if (duplicateCount > 1) {
                    AdminStatusBadge("Duplicate Detection: $duplicateCount matching requests", WarningAccent)
                }

                if (!request.song_url.isNullOrBlank()) {
                    val safeUrl = request.song_url.orEmpty()
                    Surface(color = BgElevated, shape = RoundedCornerShape(10.dp), border = BorderStroke(1.dp, GlassStroke)) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = safeUrl,
                                style = MaterialTheme.typography.bodySmall,
                                color = PurpleAccent,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = { clipboard.setText(AnnotatedString(safeUrl)) },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy song URL", tint = MintAccent, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }

                if (!request.description.isNullOrBlank()) {
                    Surface(color = BgElevated, shape = RoundedCornerShape(10.dp)) {
                        Text(
                            text = request.description.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = TextPrimary,
                            modifier = Modifier.fillMaxWidth().padding(10.dp)
                        )
                    }
                }

                HorizontalDivider(color = GlassStroke)
                Text("Update Request Status", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    MissingSongRequestStatus.entries.forEach { st ->
                        FilterChip(
                            selected = selectedStatus == st,
                            onClick = { selectedStatus = st },
                            label = { Text(st.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = missingSongStatusColor(st).copy(alpha = 0.25f),
                                selectedLabelColor = missingSongStatusColor(st)
                            )
                        )
                    }
                }

                OutlinedTextField(
                    value = adminNote,
                    onValueChange = { adminNote = it },
                    label = { Text("Administrative Response / Note") },
                    placeholder = { Text("Optional note visible to requester") },
                    minLines = 2,
                    maxLines = 4,
                    enabled = canWrite,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedButton(
                    onClick = onFulfillInCatalogue,
                    enabled = canWrite,
                    border = BorderStroke(1.dp, MintAccent),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.LibraryMusic, contentDescription = null, tint = MintAccent, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Fulfill & Add Song in Catalogue", color = MintAccent, fontWeight = FontWeight.SemiBold)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onUpdateStatus(selectedStatus, adminNote) },
                enabled = canWrite,
                colors = ButtonDefaults.buttonColors(containerColor = MintAccent, contentColor = OnMint)
            ) {
                Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Save Status", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = TextSecondary)
            }
        }
    )
}

private fun missingSongStatusColor(status: MissingSongRequestStatus): Color = when (status) {
    MissingSongRequestStatus.PENDING -> WarningAccent
    MissingSongRequestStatus.APPROVED -> PurpleAccent
    MissingSongRequestStatus.FULFILLED -> MintAccent
    MissingSongRequestStatus.REJECTED -> ErrorAccent
}

private fun formatAdminRequestTime(epochMs: Long): String {
    if (epochMs <= 0L) return "Unknown date"
    return SimpleDateFormat("MMM d, yyyy • HH:mm", Locale.US).format(Date(epochMs))
}
