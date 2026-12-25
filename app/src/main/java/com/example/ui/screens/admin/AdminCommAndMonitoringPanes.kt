package com.example.ui.screens.admin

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Analytics
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.NotificationsActive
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.Announcement
import com.example.data.model.TrackStatus
import com.example.ui.components.EmptyGlassState
import com.example.ui.components.GlassCard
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

fun LazyListScope.renderCommAndMonitoringPane(
    section: AdminSection,
    data: AdminDashboardData,
    canWrite: Boolean,
    onManageAnnouncement: (id: String?, title: String, message: String, published: Boolean, delete: Boolean) -> Unit,
    onSendAudienceNotification: (audience: String, targetUserId: String?, title: String, message: String, category: String) -> Unit,
    onResolveReport: (reportId: String, resolutionNote: String) -> Unit
) {
    when (section) {
        AdminSection.ANNOUNCEMENTS -> {
            item {
                var annTitle by remember { mutableStateOf("") }
                var annMsg by remember { mutableStateOf("") }
                GlassCard(cornerRadius = 18.dp) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.Campaign, null, tint = PurpleAccent)
                            Text("Platform Announcements", style = MaterialTheme.typography.titleLarge, color = TextPrimary, fontWeight = FontWeight.Bold)
                        }
                        OutlinedTextField(value = annTitle, onValueChange = { annTitle = it }, enabled = canWrite, label = { Text("Announcement Title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = annMsg, onValueChange = { annMsg = it }, enabled = canWrite, label = { Text("Announcement Message") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                        Button(
                            onClick = {
                                if (annTitle.isNotBlank() && annMsg.isNotBlank()) {
                                    onManageAnnouncement(null, annTitle.trim(), annMsg.trim(), true, false)
                                    annTitle = ""; annMsg = ""
                                }
                            },
                            enabled = canWrite,
                            colors = ButtonDefaults.buttonColors(containerColor = PurpleAccent, contentColor = TextPrimary),
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Publish Announcement", fontWeight = FontWeight.Bold) }
                    }
                }
            }
            items(data.announcements, key = { "ann_${it.id}" }) { ann: Announcement ->
                var editing by remember(ann.id) { mutableStateOf(false) }
                var draftTitle by remember(ann.id, ann.title) { mutableStateOf(ann.title) }
                var draftMsg by remember(ann.id, ann.message) { mutableStateOf(ann.message) }
                GlassCard(cornerRadius = 14.dp) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (editing) {
                            OutlinedTextField(value = draftTitle, onValueChange = { draftTitle = it }, enabled = canWrite, label = { Text("Title") }, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(value = draftMsg, onValueChange = { draftMsg = it }, enabled = canWrite, label = { Text("Message") }, modifier = Modifier.fillMaxWidth())
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = { onManageAnnouncement(ann.id, draftTitle, draftMsg, ann.published, false); editing = false }, enabled = canWrite, modifier = Modifier.weight(1f)) { Text("Save") }
                                OutlinedButton(onClick = { editing = false }, modifier = Modifier.weight(1f)) { Text("Cancel") }
                            }
                        } else {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(ann.title, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                                    Text(ann.message, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                                }
                                IconButton(onClick = { editing = true }, enabled = canWrite) { Icon(Icons.Rounded.Edit, "Edit announcement", tint = MintAccent) }
                                IconButton(onClick = { onManageAnnouncement(ann.id, ann.title, ann.message, ann.published, true) }, enabled = canWrite) { Icon(Icons.Rounded.Delete, "Delete announcement", tint = ErrorAccent) }
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text(if (ann.published) "Published" else "Hidden draft", color = if (ann.published) MintAccent else TextMuted, style = MaterialTheme.typography.labelMedium)
                                Switch(checked = ann.published, onCheckedChange = { if (canWrite) onManageAnnouncement(ann.id, ann.title, ann.message, it, false) }, enabled = canWrite)
                            }
                        }
                    }
                }
            }
        }

        AdminSection.NOTIFICATIONS -> item {
            var audience by remember { mutableStateOf("all_listeners") }
            var selectedUserUid by remember { mutableStateOf("") }
            var title by remember { mutableStateOf("") }
            var message by remember { mutableStateOf("") }
            var category by remember { mutableStateOf("system") }
            var showPreview by remember { mutableStateOf(false) }

            val audiences = listOf(
                "all_listeners" to "All Registered Listeners",
                "specific_listener" to "Specific Listener",
                "admins_moderators" to "Super Admins"
            )
            val categories = listOf("system", "release", "announcement", "account")

            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                GlassCard(cornerRadius = 18.dp) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.NotificationsActive, null, tint = MintAccent)
                            Text("Compose In-App Notification", style = MaterialTheme.typography.titleLarge, color = TextPrimary, fontWeight = FontWeight.Bold)
                        }
                        Surface(
                            color = WarningAccent.copy(alpha = 0.12f),
                            border = BorderStroke(1.dp, WarningAccent.copy(alpha = 0.45f)),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Row(Modifier.padding(10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Rounded.Info, null, tint = WarningAccent, modifier = Modifier.size(18.dp))
                                Text(
                                    text = "Alerts are written to Cloud Firestore in-app notification feeds (status: stored_in_firestore_only). Background FCM device push delivery requires a trusted server sender.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextPrimary
                                )
                            }
                        }

                        Text("Audience", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            audiences.forEach { (key, label) ->
                                FilterChip(
                                    selected = audience == key,
                                    onClick = { if (canWrite) audience = key },
                                    label = { Text(label) },
                                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = MintAccent, selectedLabelColor = OnMint)
                                )
                            }
                        }

                        if (audience == "specific_listener") {
                            OutlinedTextField(
                                value = selectedUserUid,
                                onValueChange = { selectedUserUid = it },
                                enabled = canWrite,
                                label = { Text("Listener UID *") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                data.users.take(10).forEach { u ->
                                    val resolvedUid = u.userId.ifBlank { u.id }
                                    FilterChip(
                                        selected = selectedUserUid == resolvedUid,
                                        onClick = { selectedUserUid = resolvedUid },
                                        label = { Text(u.displayName.ifBlank { u.email }.take(18)) },
                                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = PurpleAccent, selectedLabelColor = TextPrimary)
                                    )
                                }
                            }
                        }

                        Text("Category", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            categories.forEach { cat ->
                                FilterChip(
                                    selected = category == cat,
                                    onClick = { if (canWrite) category = cat },
                                    label = { Text(cat) },
                                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = PurpleAccent, selectedLabelColor = TextPrimary)
                                )
                            }
                        }

                        OutlinedTextField(value = title, onValueChange = { title = it }, enabled = canWrite, label = { Text("Notification Title *") }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("input_admin_notification_title"))
                        OutlinedTextField(value = message, onValueChange = { message = it }, enabled = canWrite, label = { Text("Notification Message *") }, minLines = 3, modifier = Modifier.fillMaxWidth().testTag("input_admin_notification_message"))

                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { showPreview = true },
                                enabled = title.isNotBlank() && message.isNotBlank(),
                                modifier = Modifier.weight(1f)
                            ) { Text("Preview") }
                            Button(
                                onClick = {
                                    onSendAudienceNotification(audience, selectedUserUid.takeIf { audience == "specific_listener" && it.isNotBlank() }, title.trim(), message.trim(), category)
                                    title = ""; message = ""; selectedUserUid = ""
                                },
                                enabled = canWrite && title.isNotBlank() && message.isNotBlank() && (audience != "specific_listener" || selectedUserUid.isNotBlank()),
                                colors = ButtonDefaults.buttonColors(containerColor = MintAccent, contentColor = OnMint),
                                modifier = Modifier.weight(1f).testTag("btn_admin_send_notification")
                            ) { Text("Send Alert", fontWeight = FontWeight.Bold) }
                        }
                    }
                }

                Text("Dispatch History (${data.notificationLogs.size})", style = MaterialTheme.typography.titleMedium, color = TextPrimary, fontWeight = FontWeight.Bold)
                if (data.notificationLogs.isEmpty()) {
                    EmptyGlassState(Icons.Rounded.NotificationsActive, "No Dispatches Recorded", "Sent in-app notification logs appear here.")
                } else {
                    data.notificationLogs.forEach { log ->
                        GlassCard(cornerRadius = 14.dp) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text(log.title, style = MaterialTheme.typography.titleSmall, color = TextPrimary, modifier = Modifier.weight(1f))
                                    AdminStatusBadge(log.deliveryStatus, WarningAccent)
                                }
                                Text(log.message, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                                Text("Audience: ${log.audience} • Recipients: ${log.recipientCount} • ${formatTimestampLabel(log.createdAt)}", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                            }
                        }
                    }
                }
            }

            if (showPreview) {
                AlertDialog(
                    onDismissRequest = { showPreview = false },
                    containerColor = BgSecondary,
                    titleContentColor = TextPrimary,
                    title = { Text("Notification Preview") },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            AdminStatusBadge(category.uppercase(), PurpleAccent)
                            Text(title, style = MaterialTheme.typography.titleMedium, color = TextPrimary, fontWeight = FontWeight.Bold)
                            Text(message, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                            Text("Target audience: $audience • Firestore delivery: stored_in_firestore_only", style = MaterialTheme.typography.labelSmall, color = WarningAccent)
                        }
                    },
                    confirmButton = { TextButton(onClick = { showPreview = false }) { Text("Close", color = MintAccent) } }
                )
            }
        }

        AdminSection.REPORTS -> {
            if (data.reports.isEmpty()) {
                item { EmptyGlassState(Icons.Rounded.Flag, "No User Reports", "Reported track issues from listeners will appear here.") }
            } else {
                items(data.reports, key = { "rep_${it.id}" }) { rep ->
                    var note by remember(rep.id) { mutableStateOf(rep.resolutionNote.orEmpty()) }
                    GlassCard(cornerRadius = 16.dp) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Rounded.Flag, null, tint = if (rep.status == "open") ErrorAccent else MintAccent)
                                Text("Track ID: ${rep.trackId}", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                            }
                            Text(rep.reason, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                            Text("Status: ${rep.status}", style = MaterialTheme.typography.labelSmall, color = if (rep.status == "open") WarningAccent else MintAccent)
                            if (rep.status == "open") {
                                OutlinedTextField(value = note, onValueChange = { note = it }, enabled = canWrite, label = { Text("Resolution note") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                                Button(onClick = { onResolveReport(rep.id, note) }, enabled = canWrite, colors = ButtonDefaults.buttonColors(containerColor = MintAccent, contentColor = OnMint), modifier = Modifier.fillMaxWidth()) {
                                    Text("Mark Resolved", fontWeight = FontWeight.Bold)
                                }
                            } else if (!rep.resolutionNote.isNullOrBlank()) {
                                Text("Note: ${rep.resolutionNote}", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                            }
                        }
                    }
                }
            }
        }

        AdminSection.ANALYTICS -> item {
            var timeRange by remember { mutableStateOf("All time") }
            val ranges = listOf("All time", "Last 7 days", "Last 30 days")
            val cutoffSec = remember(timeRange) {
                val nowSec = System.currentTimeMillis() / 1000L
                when (timeRange) {
                    "Last 7 days" -> nowSec - 7L * 86_400L
                    "Last 30 days" -> nowSec - 30L * 86_400L
                    else -> 0L
                }
            }

            val scopedTracks = remember(data.tracks, cutoffSec) {
                if (cutoffSec == 0L) data.tracks else data.tracks.filter { (it.createdAt?.seconds ?: 0L) >= cutoffSec }
            }
            val scopedUsers = remember(data.users, cutoffSec) {
                if (cutoffSec == 0L) data.users else data.users.filter { (it.createdAt?.seconds ?: 0L) >= cutoffSec }
            }
            val publishedCount = scopedTracks.count { it.isPublishedPublicTrack }
            val pendingCount = scopedTracks.count { it.parsedStatus == TrackStatus.PENDING || it.parsedStatus == TrackStatus.UNDER_REVIEW }
            val rejectedCount = scopedTracks.count { it.parsedStatus == TrackStatus.REJECTED }
            val totalPlays = maxOf(data.analyticsSummary.totalPlays, data.tracks.sumOf { it.playCount })

            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                GlassCard(cornerRadius = 18.dp) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.Analytics, null, tint = MintAccent)
                            Text("Streaming Analytics", style = MaterialTheme.typography.titleLarge, color = TextPrimary, fontWeight = FontWeight.Bold)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            ranges.forEach { range ->
                                FilterChip(
                                    selected = timeRange == range,
                                    onClick = { timeRange = range },
                                    label = { Text(range) },
                                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = MintAccent, selectedLabelColor = OnMint)
                                )
                            }
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            AdminSummaryStatTile("Users", "${scopedUsers.size}", PurpleAccent)
                            AdminSummaryStatTile("Tracks", "${scopedTracks.size}", MintAccent)
                            AdminSummaryStatTile("Published", "$publishedCount", MintAccent)
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            AdminSummaryStatTile("Pending", "$pendingCount", WarningAccent)
                            AdminSummaryStatTile("Rejected", "$rejectedCount", ErrorAccent)
                            AdminSummaryStatTile("Playlists", "${data.playlists.size}", PurpleAccent)
                        }
                        Text(
                            text = "Recorded Telemetry • Plays: $totalPlays • Downloads: ${data.analyticsSummary.totalDownloads} • Open Reports: ${data.reports.count { it.status == "open" }}",
                            style = MaterialTheme.typography.labelMedium,
                            color = PurpleAccent
                        )
                    }
                }
            }
        }

        AdminSection.ACTIVITY_LOGS -> item(key = "activity_logs_searchable") {
            var logQuery by remember { mutableStateOf("") }
            val filteredLogs = remember(data.activityLogs, logQuery) {
                val q = logQuery.trim().lowercase()
                if (q.isEmpty()) data.activityLogs
                else data.activityLogs.filter { l ->
                    l.activityCode.orEmpty().lowercase().contains(q) ||
                        l.targetId.lowercase().contains(q) ||
                        l.action.lowercase().contains(q) ||
                        l.details.lowercase().contains(q) ||
                        l.actorEmail.lowercase().contains(q)
                }
            }
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = logQuery,
                    onValueChange = { logQuery = it },
                    label = { Text("Search logs by ACT ID, target ID (SNG/ART/LYR/BAT), or admin") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (filteredLogs.isEmpty()) {
                    EmptyGlassState(Icons.Rounded.History, "No Activity Logs Found", "Administrative edits and ID events appear here.")
                } else {
                    filteredLogs.forEach { log ->
                        GlassCard(cornerRadius = 14.dp) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        listOfNotNull(log.activityCode?.takeIf { it.isNotBlank() }, log.action).joinToString(" • "),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MintAccent,
                                        fontWeight = FontWeight.Bold
                                    )
                                    AdminStatusBadge(
                                        "${log.targetType.uppercase()}${log.result?.takeIf { it.isNotBlank() }?.let { " • $it" }.orEmpty()}",
                                        PurpleAccent
                                    )
                                }
                                Text(log.details, style = MaterialTheme.typography.bodySmall, color = TextPrimary)
                                if (log.targetId.isNotBlank()) {
                                    Text("Target ID: ${log.targetId}", style = MaterialTheme.typography.labelSmall, color = PurpleAccent)
                                }
                                if (!log.previousValue.isNullOrBlank() || !log.newValue.isNullOrBlank()) {
                                    Text(
                                        "Change: ${log.previousValue ?: "—"} → ${log.newValue ?: "—"}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = WarningAccent
                                    )
                                }
                                Text(
                                    "By: ${log.actorEmail.ifBlank { log.actorUid }} • ${formatTimestampLabel(log.createdAt)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextMuted
                                )
                            }
                        }
                    }
                }
            }
        }
        else -> Unit
    }
}
