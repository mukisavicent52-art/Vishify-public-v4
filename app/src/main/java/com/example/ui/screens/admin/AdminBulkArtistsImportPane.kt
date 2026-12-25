package com.example.ui.screens.admin

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.bulkimport.BulkArtistRow
import com.example.data.bulkimport.BulkCsvParser
import com.example.data.bulkimport.BulkImportState
import com.example.data.bulkimport.BulkRowStatus
import com.example.ui.components.GlassCard
import com.example.ui.theme.BgElevated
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalLayoutApi::class)
fun LazyListScope.renderBulkArtistsImportPane(
    data: AdminDashboardData,
    canWrite: Boolean,
    importState: BulkImportState = BulkImportState(),
    onStartImport: (List<BulkArtistRow>, Boolean) -> Unit = { _, _ -> },
    onResetImportState: () -> Unit = {},
    onBackToArtists: () -> Unit
) {
    item {
        val context = LocalContext.current
        val scope = rememberCoroutineScope()

        var selectedSpreadsheetName by remember { mutableStateOf<String?>(null) }
        var rawCsvContent by remember { mutableStateOf<String?>(null) }
        var parseError by remember { mutableStateOf<String?>(null) }
        var templateSaveMessage by remember { mutableStateOf<String?>(null) }

        val activeGenres = remember(data.genres) {
            data.genres.filter { it.published }.map { it.name }.distinct().ifEmpty { listOf("Afrobeat") }
        }
        var defaultGenre by remember(activeGenres) { mutableStateOf(activeGenres.first()) }
        var defaultPublished by remember { mutableStateOf(true) }
        var updateExisting by remember { mutableStateOf(false) }

        val parsedRows = remember(rawCsvContent, data.artists, defaultGenre, defaultPublished) {
            val csv = rawCsvContent ?: return@remember emptyList()
            BulkCsvParser.parseArtistsCsv(
                csvContent = csv,
                existingArtists = data.artists,
                defaultGenre = defaultGenre,
                defaultPublished = defaultPublished
            ).getOrElse { emptyList() }
        }

        LaunchedEffect(rawCsvContent, defaultGenre, defaultPublished) {
            val csv = rawCsvContent ?: run {
                parseError = null
                return@LaunchedEffect
            }
            val res = BulkCsvParser.parseArtistsCsv(
                csvContent = csv,
                existingArtists = data.artists,
                defaultGenre = defaultGenre,
                defaultPublished = defaultPublished
            )
            parseError = res.exceptionOrNull()?.message
        }

        val newCount = parsedRows.count { it.status == BulkRowStatus.READY }
        val existingCount = parsedRows.count { it.status == BulkRowStatus.DUPLICATE }
        val invalidCount = parsedRows.count { it.status == BulkRowStatus.INVALID }
        val actionableCount = if (updateExisting) newCount + existingCount else newCount

        val spreadsheetPickerLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.OpenDocument()
        ) { uri ->
            if (uri != null) {
                val name = resolveArtistSheetName(context, uri)
                scope.launch {
                    val contentResult = withContext(Dispatchers.IO) {
                        runCatching {
                            context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                                ?: error("Unable to read the selected CSV file.")
                        }
                    }
                    contentResult.onSuccess { text ->
                        selectedSpreadsheetName = name
                        rawCsvContent = text
                        parseError = null
                        onResetImportState()
                    }.onFailure { err ->
                        selectedSpreadsheetName = name
                        rawCsvContent = null
                        parseError = err.message ?: "Failed to read CSV file."
                    }
                }
            }
        }

        val templateSaverLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.CreateDocument("text/csv")
        ) { uri ->
            if (uri != null) {
                scope.launch {
                    val result = withContext(Dispatchers.IO) {
                        runCatching {
                            context.contentResolver.openOutputStream(uri)?.bufferedWriter(Charsets.UTF_8)?.use {
                                it.write(BulkCsvParser.ARTISTS_CSV_TEMPLATE)
                            } ?: error("Could not open destination file.")
                        }
                    }
                    templateSaveMessage = result.fold(
                        onSuccess = { "Saved artists CSV template." },
                        onFailure = { "Could not save template: ${it.message}" }
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("admin_bulk_artists_import_screen"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            TextButton(
                onClick = onBackToArtists,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("btn_bulk_artists_back_to_artists")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back to Artists",
                    tint = MintAccent,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text("Back to Artists", color = MintAccent, fontWeight = FontWeight.SemiBold)
            }

            GlassCard(cornerRadius = 18.dp, modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Person,
                            contentDescription = null,
                            tint = PurpleAccent,
                            modifier = Modifier.size(26.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Bulk Artists Import",
                                style = MaterialTheme.typography.titleLarge,
                                color = TextPrimary,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Artist profiles & metadata only • Direct to Firestore",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AdminSummaryStatTile("Live Artists", "${data.artists.size}", PurpleAccent)
                        AdminSummaryStatTile("New Ready", "$newCount", MintAccent)
                        AdminSummaryStatTile("Existing/Err", "${existingCount + invalidCount}", WarningAccent)
                    }
                }
            }

            GlassCard(cornerRadius = 18.dp, modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "1. Default Artist Settings",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        activeGenres.forEach { genreName ->
                            FilterChip(
                                selected = defaultGenre == genreName,
                                onClick = { defaultGenre = genreName },
                                enabled = !importState.isRunning,
                                label = { Text(genreName) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = PurpleAccent,
                                    selectedLabelColor = TextPrimary
                                )
                            )
                        }
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        FilterChip(
                            selected = defaultPublished,
                            onClick = { defaultPublished = !defaultPublished },
                            enabled = !importState.isRunning,
                            label = { Text(if (defaultPublished) "Publish by default" else "Unpublished default") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MintAccent,
                                selectedLabelColor = OnMint
                            )
                        )
                        FilterChip(
                            selected = updateExisting,
                            onClick = { updateExisting = !updateExisting },
                            enabled = !importState.isRunning,
                            label = { Text(if (updateExisting) "Update existing by name" else "Skip existing names") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = PurpleAccent,
                                selectedLabelColor = TextPrimary
                            )
                        )
                    }
                }
            }

            GlassCard(cornerRadius = 18.dp, modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.TableChart, contentDescription = null, tint = PurpleAccent)
                        Text(
                            text = "2. Artists Profile Spreadsheet (CSV)",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        text = "Dedicated template for artist profiles only. Required column: name.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        BulkCsvParser.artistTemplateColumns.forEach { col ->
                            Surface(
                                color = PurpleAccent.copy(alpha = 0.14f),
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, PurpleAccent.copy(alpha = 0.4f))
                            ) {
                                Text(
                                    text = col,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextPrimary,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                spreadsheetPickerLauncher.launch(
                                    arrayOf("text/csv", "text/comma-separated-values", "text/plain", "application/vnd.ms-excel")
                                )
                            },
                            enabled = canWrite && !importState.isRunning,
                            shape = CircleShape,
                            border = BorderStroke(1.dp, PurpleAccent.copy(alpha = 0.7f)),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("btn_bulk_artists_select_sheet")
                        ) {
                            Icon(Icons.Rounded.Description, contentDescription = null, tint = PurpleAccent, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Select CSV", color = PurpleAccent, fontWeight = FontWeight.SemiBold)
                        }
                        OutlinedButton(
                            onClick = { templateSaverLauncher.launch("vishify_bulk_artists_template.csv") },
                            enabled = !importState.isRunning,
                            shape = CircleShape,
                            border = BorderStroke(1.dp, GlassStroke),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("btn_bulk_artists_save_template")
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = "Save artists CSV template", tint = TextPrimary, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Template", color = TextPrimary)
                        }
                    }
                    templateSaveMessage?.let { msg ->
                        Text(msg, style = MaterialTheme.typography.labelSmall, color = MintAccent)
                    }
                    selectedSpreadsheetName?.let { name ->
                        Surface(
                            color = BgElevated,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, PurpleAccent.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.Description, contentDescription = null, tint = PurpleAccent, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(name, style = MaterialTheme.typography.bodySmall, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        text = parseError ?: "${parsedRows.size} artist row(s) parsed",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (parseError != null) ErrorAccent else MintAccent
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        selectedSpreadsheetName = null
                                        rawCsvContent = null
                                        parseError = null
                                    },
                                    enabled = !importState.isRunning,
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Remove artists CSV", tint = TextSecondary)
                                }
                            }
                        }
                    }
                }
            }

            if (parsedRows.isNotEmpty()) {
                GlassCard(cornerRadius = 18.dp, modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "3. Preview & Import (${parsedRows.size} rows)",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "$newCount new • $existingCount existing • $invalidCount invalid",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                        parsedRows.take(25).forEach { row ->
                            val badgeColor = when (row.status) {
                                BulkRowStatus.READY -> MintAccent
                                BulkRowStatus.DUPLICATE -> WarningAccent
                                else -> ErrorAccent
                            }
                            val badgeText = when (row.status) {
                                BulkRowStatus.READY -> "New"
                                BulkRowStatus.DUPLICATE -> if (updateExisting) "Will update" else "Existing"
                                else -> "Invalid"
                            }
                            Surface(
                                color = BgElevated,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.35f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "#${row.rowNumber} ${row.name.ifBlank { "(No name)" }}",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = TextPrimary,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Text(
                                            text = badgeText,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = badgeColor,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    Text(
                                        text = row.primaryGenre +
                                            (row.country?.let { " • $it" } ?: "") +
                                            buildList {
                                                if (row.published) add("Published")
                                                if (row.verified) add("Verified")
                                                if (row.popular) add("Popular")
                                            }.joinToString(", ").let { if (it.isNotBlank()) " • $it" else "" },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    row.validationError?.let { err ->
                                        Text(err, style = MaterialTheme.typography.labelSmall, color = ErrorAccent)
                                    }
                                }
                            }
                        }
                        if (parsedRows.size > 25) {
                            Text(
                                text = "...showing first 25 of ${parsedRows.size} artist rows",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextMuted
                            )
                        }

                        Button(
                            onClick = { onStartImport(parsedRows, updateExisting) },
                            enabled = canWrite && !importState.isRunning && actionableCount > 0,
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(containerColor = MintAccent, contentColor = OnMint),
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("btn_bulk_artists_start_import")
                        ) {
                            Icon(Icons.Rounded.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (importState.isRunning) "Importing Artists..." else "Import $actionableCount Artist(s) to Firestore",
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            if (importState.isRunning || importState.finished || importState.outcomes.isNotEmpty()) {
                GlassCard(cornerRadius = 18.dp, modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = if (importState.failedCount > 0 && importState.finished) Icons.Rounded.ErrorOutline else Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = if (importState.failedCount > 0 && importState.finished) WarningAccent else MintAccent
                            )
                            Text(
                                text = if (importState.isRunning) "Saving Artists (${importState.processedCount}/${importState.totalCount})" else "Import Results",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        if (importState.totalCount > 0) {
                            LinearProgressIndicator(
                                progress = {
                                    (importState.processedCount.toFloat() / importState.totalCount.toFloat()).coerceIn(0f, 1f)
                                },
                                color = MintAccent,
                                trackColor = BgElevated,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        Text(importState.currentStatusText, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            AdminSummaryStatTile("Created", "${importState.createdCount}", MintAccent)
                            AdminSummaryStatTile("Updated", "${importState.updatedCount}", PurpleAccent)
                            AdminSummaryStatTile("Skip/Fail", "${importState.skippedCount + importState.failedCount}", WarningAccent)
                        }
                        if (importState.outcomes.isNotEmpty()) {
                            HorizontalDivider(color = GlassStroke)
                            importState.outcomes.take(40).forEach { outcome ->
                                val color = when (outcome.status) {
                                    BulkRowStatus.SUCCEEDED, BulkRowStatus.UPDATED -> MintAccent
                                    BulkRowStatus.SKIPPED -> WarningAccent
                                    else -> ErrorAccent
                                }
                                val codePrefix = outcome.generatedCode?.let { "[$it] " }.orEmpty()
                                Text(
                                    text = "#${outcome.rowNumber} $codePrefix${outcome.label} — ${outcome.message}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = color
                                )
                            }
                            if (importState.outcomes.size > 40) {
                                Text(
                                    text = "...and ${importState.outcomes.size - 40} more results",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextMuted
                                )
                            }
                        }
                        if (importState.finished) {
                            OutlinedButton(
                                onClick = {
                                    onResetImportState()
                                    selectedSpreadsheetName = null
                                    rawCsvContent = null
                                },
                                shape = CircleShape,
                                border = BorderStroke(1.dp, GlassStroke),
                                modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize()
                            ) {
                                Text("Clear & Start New Artists Import", color = TextPrimary)
                            }
                        }
                    }
                }
            }

            OutlinedButton(
                onClick = onBackToArtists,
                shape = CircleShape,
                border = BorderStroke(1.dp, MintAccent.copy(alpha = 0.6f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("btn_bulk_artists_use_single_form")
            ) {
                Text("Use Existing Single-Artist Form Instead", color = MintAccent, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

private fun resolveArtistSheetName(context: Context, uri: Uri): String {
    return runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) cursor.getString(idx)?.takeIf { it.isNotBlank() } else null
            } else {
                null
            }
        }
    }.getOrNull() ?: uri.lastPathSegment ?: "Selected file"
}
