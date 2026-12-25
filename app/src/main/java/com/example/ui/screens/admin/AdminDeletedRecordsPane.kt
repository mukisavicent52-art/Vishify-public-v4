package com.example.ui.screens.admin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.RestoreFromTrash
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.idmanagement.DeletedRecordEntry
import com.example.ui.components.EmptyGlassState
import com.example.ui.components.GlassCard
import com.example.ui.theme.ErrorAccent
import com.example.ui.theme.MintAccent
import com.example.ui.theme.OnMint
import com.example.ui.theme.PurpleAccent
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.AdminDashboardData

fun LazyListScope.renderDeletedRecordsPane(
    data: AdminDashboardData,
    canWrite: Boolean = true,
    onRestoreRecord: ((DeletedRecordEntry) -> Unit)? = null
) {
    item(key = "deleted_records_pane") {
        var query by remember { mutableStateOf("") }
        var pendingRestore by remember { mutableStateOf<DeletedRecordEntry?>(null) }
        val filtered = remember(data.deletedRecords, query) {
            val q = query.trim().lowercase()
            if (q.isEmpty()) data.deletedRecords
            else data.deletedRecords.filter { r ->
                r.deletedCode.lowercase().contains(q) ||
                    r.entityCode.lowercase().contains(q) ||
                    r.displayName.lowercase().contains(q) ||
                    r.deletedByEmail.lowercase().contains(q)
            }
        }

        Column(Modifier.fillMaxWidth().testTag("admin_deleted_records_screen"), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            GlassCard(cornerRadius = 18.dp, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.DeleteForever, contentDescription = null, tint = ErrorAccent)
                        Column(Modifier.weight(1f)) {
                            Text("Deleted Records", style = MaterialTheme.typography.titleLarge, color = TextPrimary, fontWeight = FontWeight.Bold)
                            Text("Permanent DELxxx tombstones • Retired IDs are permanently reserved and never reused", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        }
                    }
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        label = { Text("Search by DEL ID, retired SNG/ART ID, name, or admin") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            if (filtered.isEmpty()) {
                EmptyGlassState(
                    Icons.Rounded.DeleteForever,
                    "No Deleted Records",
                    "Deleted songs and artists will leave permanent DELxxx tombstones here."
                )
            } else {
                filtered.forEach { entry ->
                    val canRestore = onRestoreRecord != null && !entry.restorableJson.isNullOrBlank() &&
                        (entry.entityType.equals("song", true) || entry.entityType.equals("artist", true))
                    GlassCard(cornerRadius = 14.dp, modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("${entry.deletedCode} • ${entry.entityCode}", style = MaterialTheme.typography.titleSmall, color = ErrorAccent, fontWeight = FontWeight.Bold)
                                AdminStatusBadge(entry.entityType.uppercase(), PurpleAccent)
                            }
                            Text(entry.displayName, style = MaterialTheme.typography.bodyMedium, color = TextPrimary, fontWeight = FontWeight.SemiBold)
                            if (entry.relatedSummary.isNotBlank()) {
                                Text(entry.relatedSummary, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                            }
                            Row(
                                Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    "Deleted by: ${entry.deletedByEmail.ifBlank { entry.deletedByUid }} • ${formatTimestampLabel(entry.deletedAt)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextMuted,
                                    modifier = Modifier.weight(1f)
                                )
                                if (canRestore) {
                                    OutlinedButton(
                                        onClick = { pendingRestore = entry },
                                        enabled = canWrite,
                                        modifier = Modifier.minimumInteractiveComponentSize().testTag("btn_restore_${entry.deletedCode}")
                                    ) {
                                        Icon(Icons.Rounded.RestoreFromTrash, contentDescription = "Restore record", tint = MintAccent)
                                        Text(" Restore", color = MintAccent)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        pendingRestore?.let { entry ->
            AlertDialog(
                onDismissRequest = { pendingRestore = null },
                title = { Text("Restore ${entry.entityCode}?") },
                text = {
                    Text(
                        "Restore \"${entry.displayName}\" from tombstone ${entry.deletedCode}?\n\n" +
                            "• Its original permanent ID (${entry.entityCode}) will be retained.\n" +
                            "• It will be restored as Draft / Unpublished so you can review before publishing.\n" +
                            "• The DEL tombstone stays permanently in audit history."
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            onRestoreRecord?.invoke(entry)
                            pendingRestore = null
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MintAccent, contentColor = OnMint)
                    ) {
                        Text("Restore Record", fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { pendingRestore = null }) {
                        Text("Cancel")
                    }
                }
            )
        }
    }
}
