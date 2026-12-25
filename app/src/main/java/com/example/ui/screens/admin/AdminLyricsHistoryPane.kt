package com.example.ui.screens.admin

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.idmanagement.LyricsImportBatch
import com.example.ui.components.EmptyGlassState
import com.example.ui.components.GlassCard
import com.example.ui.theme.BgSecondary
import com.example.ui.theme.ErrorAccent
import com.example.ui.theme.MintAccent
import com.example.ui.theme.PurpleAccent
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarningAccent
import com.example.viewmodel.AdminDashboardData
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

fun LazyListScope.renderLyricsHistoryPane(
    data: AdminDashboardData,
    onOpenLyricsImporter: () -> Unit
) {
    item(key = "lyrics_history_header") {
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        var query by remember { mutableStateOf("") }
        var exportTarget by remember { mutableStateOf<LyricsImportBatch?>(null) }
        var exportStatus by remember { mutableStateOf<String?>(null) }
        var inspectedBatch by remember { mutableStateOf<LyricsImportBatch?>(null) }

        val csvExporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
            val target = exportTarget
            exportTarget = null
            if (uri != null && target != null) {
                scope.launch {
                    val res = withContext(Dispatchers.IO) {
                        runCatching {
                            context.contentResolver.openOutputStream(uri)?.bufferedWriter(Charsets.UTF_8)?.use { w ->
                                w.write("batch_code,source_file,approval_mode,total,matched,published,draft,failed,status,detail\n")
                                if (target.failedDetails.isEmpty()) {
                                    w.write("\"${target.batchCode}\",\"${target.sourceFile}\",\"${target.approvalMode}\",${target.totalRecords},${target.matchedRecords},${target.publishedRecords},${target.draftRecords},${target.failedRecords},\"${target.completionStatus}\",\"\"\n")
                                } else {
                                    target.failedDetails.forEach { d ->
                                        val esc = d.replace("\"", "\"\"")
                                        w.write("\"${target.batchCode}\",\"${target.sourceFile}\",\"${target.approvalMode}\",${target.totalRecords},${target.matchedRecords},${target.publishedRecords},${target.draftRecords},${target.failedRecords},\"${target.completionStatus}\",\"$esc\"\n")
                                    }
                                }
                            } ?: error("Cannot write CSV report.")
                        }
                    }
                    exportStatus = res.fold(
                        onSuccess = { "Exported report for ${target.batchCode}." },
                        onFailure = { "Export failed: ${it.message}" }
                    )
                }
            }
        }

        Column(Modifier.fillMaxWidth().testTag("admin_lyrics_history_screen"), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            GlassCard(cornerRadius = 18.dp, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.History, contentDescription = null, tint = PurpleAccent)
                        Column(Modifier.weight(1f)) {
                            Text("Lyrics Import History", style = MaterialTheme.typography.titleLarge, color = TextPrimary, fontWeight = FontWeight.Bold)
                            Text("Permanent BATxxx batch logs • Export failed-record CSV reports", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        }
                        TextButton(onClick = onOpenLyricsImporter, modifier = Modifier.minimumInteractiveComponentSize()) {
                            Text("New Import", color = MintAccent)
                        }
                    }
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        label = { Text("Search by Batch ID (BAT001), file, or admin email") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    exportStatus?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = MintAccent) }
                }
            }

            val q = query.trim().lowercase()
            val batches = data.lyricsBatches.filter { b ->
                q.isEmpty() ||
                    b.batchCode.lowercase().contains(q) ||
                    b.sourceFile.lowercase().contains(q) ||
                    b.adminEmail.lowercase().contains(q)
            }
            if (batches.isEmpty()) {
                EmptyGlassState(Icons.Rounded.History, "No Lyrics Batches Yet", "Run a CSV, XLSX, or ZIP lyrics import to see traceable BATxxx history here.")
            } else {
                batches.forEach { batch ->
                    val statusColor = when (batch.completionStatus) {
                        "completed" -> MintAccent
                        "completed_with_errors" -> WarningAccent
                        else -> ErrorAccent
                    }
                    GlassCard(cornerRadius = 16.dp, modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("${batch.batchCode} • ${batch.sourceFile}", style = MaterialTheme.typography.titleSmall, color = TextPrimary, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                                AdminStatusBadge(batch.completionStatus.replace('_', ' ').uppercase(), statusColor)
                            }
                            Text(
                                "${batch.sourceType.uppercase()} • Mode: ${batch.approvalMode} • By: ${batch.adminEmail.ifBlank { batch.adminUid }}",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextMuted
                            )
                            Text(
                                "Total: ${batch.totalRecords} • Matched: ${batch.matchedRecords} • Published: ${batch.publishedRecords} • Draft: ${batch.draftRecords} • Failed: ${batch.failedRecords}",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                            Text(formatTimestampLabel(batch.createdAt), style = MaterialTheme.typography.labelSmall, color = TextMuted)
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = { inspectedBatch = batch },
                                    modifier = Modifier.weight(1f).minimumInteractiveComponentSize()
                                ) {
                                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("View Details")
                                }
                                OutlinedButton(
                                    onClick = {
                                        exportTarget = batch
                                        csvExporter.launch("${batch.batchCode}_report.csv")
                                    },
                                    modifier = Modifier.weight(1f).minimumInteractiveComponentSize()
                                ) {
                                    Icon(Icons.Rounded.Download, contentDescription = null, tint = MintAccent, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Export CSV", color = MintAccent)
                                }
                            }
                        }
                    }
                }
            }
        }

        inspectedBatch?.let { batch ->
            AlertDialog(
                onDismissRequest = { inspectedBatch = null },
                containerColor = BgSecondary,
                titleContentColor = TextPrimary,
                textContentColor = TextSecondary,
                title = { Text("${batch.batchCode} Report", fontWeight = FontWeight.Bold) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("File: ${batch.sourceFile} (${batch.sourceType.uppercase()})", color = TextPrimary)
                        Text("Processed keys (skip-on-retry): ${batch.processedKeys.size}", style = MaterialTheme.typography.labelSmall, color = MintAccent)
                        if (batch.failedDetails.isEmpty()) {
                            Text("No failed records in this batch.", color = MintAccent)
                        } else {
                            Text("Failed / Skipped Records (${batch.failedDetails.size}):", style = MaterialTheme.typography.labelLarge, color = ErrorAccent)
                            batch.failedDetails.take(20).forEach { err ->
                                Text("• $err", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { inspectedBatch = null }) { Text("Close", color = MintAccent) }
                }
            )
        }
    }
}
