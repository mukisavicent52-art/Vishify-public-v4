package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.SettingsDataStore
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.bulkimport.BulkArtistRow
import com.example.data.bulkimport.BulkImportState
import com.example.data.bulkimport.BulkSongRow
import com.example.data.model.AdminRoleAccess
import com.example.data.model.Artist
import com.example.data.model.MissingSongRequest
import com.example.data.model.MissingSongRequestStatus
import com.example.data.model.PlatformConfig
import com.example.data.model.Track
import com.example.data.model.TrackStatus
import com.example.data.model.UiState
import com.example.data.repository.DeveloperSessionState
import com.example.ui.components.EmptyGlassState
import com.example.ui.components.GlassCard
import com.example.ui.screens.admin.AdminFlagToggle
import com.example.data.idmanagement.CatalogueAuditState
import com.example.data.idmanagement.LegacyMigrationReport
import com.example.data.idmanagement.LyricsApprovalMode
import com.example.data.idmanagement.LyricsImportBatch
import com.example.data.idmanagement.LyricsRecord
import com.example.data.idmanagement.LyricsVersionEntry
import com.example.data.lyrics.LyricsImportCandidate
import com.example.data.export.AiImportApplyResult
import com.example.data.export.AiImportRowPreview
import com.example.data.export.ExportCategory
import com.example.data.export.ExportHistoryEntry
import com.example.ui.screens.admin.renderAdministrationPane
import com.example.ui.screens.admin.renderBulkArtistsImportPane
import com.example.ui.screens.admin.renderBulkSongsImportPane
import com.example.ui.screens.admin.renderCatalogueAuditPane
import com.example.ui.screens.admin.renderCommAndMonitoringPane
import com.example.ui.screens.admin.renderCuratedContentPane
import com.example.ui.screens.admin.renderDeletedRecordsPane
import com.example.ui.screens.admin.renderExportAiPane
import com.example.ui.screens.admin.renderLyricsHistoryPane
import com.example.ui.screens.admin.renderLyricsManagementPane
import com.example.ui.screens.admin.renderMediaAndUsersPane
import com.example.ui.screens.admin.renderMissingSongRequestsPane
import com.example.ui.screens.admin.renderOverviewAndCataloguePane
import com.example.ui.screens.admin.renderPlaylistsAdminPane
import com.example.ui.theme.BgSecondary
import com.example.ui.theme.ErrorAccent
import com.example.ui.theme.GlassStroke
import com.example.ui.theme.MintAccent
import com.example.ui.theme.OnMint
import com.example.ui.theme.PurpleAccent
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarningAccent
import com.example.viewmodel.AdminDashboardData
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun AdminDashboardScreen(
    adminAccess: AdminRoleAccess,
    developerSession: DeveloperSessionState,
    adminState: UiState<AdminDashboardData>,
    onBack: () -> Unit,
    onRefreshSecurityStatus: () -> Unit,
    onVerifyPasscode: (String) -> Unit,
    onLockSession: () -> Unit,
    onSetUnderReview: (Track) -> Unit,
    onApproveTrack: (Track, Boolean, Boolean) -> Unit,
    onRejectTrack: (Track, String) -> Unit,
    onUpdateTrackFlags: (Track, Boolean, Boolean, Boolean) -> Unit,
    onEditTrackMetadata: (
        track: Track,
        title: String,
        artistName: String,
        album: String,
        genre: String,
        releaseDate: String,
        trackNumber: Int?,
        description: String,
        lyrics: String?,
        coverUrl: String?,
        explicitContent: Boolean,
        instrumental: Boolean,
        publicAccess: Boolean,
        downloadable: Boolean,
        featured: Boolean,
        trending: Boolean,
        status: String
    ) -> Unit,
    onReplaceTrackCover: (Track, String) -> Unit,
    onAuditMediaUrl: (String, String, String) -> Unit,
    onDeleteTrack: (String) -> Unit,
    onCreateTrack: (
        title: String,
        artistName: String,
        genre: String,
        audioUrl: String,
        coverUrl: String?,
        lyrics: String?,
        durationMs: Long,
        featured: Boolean,
        trending: Boolean,
        downloadable: Boolean,
        instrumental: Boolean
    ) -> Unit,
    onSaveMusicTrack: (String, String, String, Long, String, Boolean) -> Unit,
    onUpdatePlaylist: (String, String, String?, String) -> Unit,
    onDeletePlaylist: (String) -> Unit,
    onSaveArtist: (String?, String, String, String, String?, Boolean, Boolean, Boolean) -> Unit,
    onDeleteArtist: (String) -> Unit,
    onCreateGenre: (String) -> Unit,
    onDeleteGenre: (String) -> Unit,
    onManageAnnouncement: (String?, String, String, Boolean, Boolean) -> Unit,
    onSendNotification: (String?, String, String, String) -> Unit,
    onUpsertAdminMember: (String, String, String, Boolean) -> Unit,
    onRevokeAdminMember: (String) -> Unit,
    onSavePlatformConfig: (PlatformConfig) -> Unit,
    onChangePasscode: (String, String) -> Unit = { _, _ -> },
    onResolveReport: (String, String) -> Unit,
    onRefreshDashboard: () -> Unit = onRefreshSecurityStatus,
    playingTrackId: String? = null,
    isPlaybackPlaying: Boolean = false,
    onTogglePreviewTrack: (Track) -> Unit = {},
    onPublishTrack: (Track) -> Unit = { onApproveTrack(it, it.downloadable, true) },
    onUnpublishTrack: (Track) -> Unit = { onUpdateTrackFlags(it, false, false, it.downloadable) },
    onCreateTrackWithMedia: (
        title: String, artistName: String, album: String, genre: String,
        audioUri: Uri?, remoteAudioUrl: String, coverUri: Uri?, remoteCoverUrl: String?,
        lyrics: String?, featured: Boolean, trending: Boolean, downloadable: Boolean,
        instrumental: Boolean, status: String, publicAccess: Boolean,
        onStatus: (String) -> Unit, onDone: (Boolean, String?) -> Unit
    ) -> Unit = { title, artist, _, genre, _, audioUrl, _, coverUrl, lyrics, feat, trend, dl, instr, _, _, _, onDone ->
        onCreateTrack(title, artist, genre, audioUrl, coverUrl, lyrics, 0L, feat, trend, dl, instr)
        onDone(true, null)
    },
    onUploadAndReplaceTrackCover: (Track, Uri, (Boolean) -> Unit) -> Unit = { _, _, onDone -> onDone(false) },
    onClearTrackMedia: (Track, Boolean, Boolean) -> Unit = { _, _, _ -> },
    onUpdateTrackTrending: (Track, Boolean, Int?) -> Unit = { t, trend, _ ->
        onUpdateTrackFlags(t, t.featured, trend, t.downloadable)
    },
    onMoveTrendingOrder: (List<String>, Int, Int) -> Unit = { _, _, _ -> },
    onSavePlaylistWithMedia: (
        playlistId: String?, name: String, description: String, coverUri: Uri?,
        existingCoverUrl: String?, visibility: String, trackIds: List<String>,
        onDone: (Boolean, String?) -> Unit
    ) -> Unit = { id, name, _, _, coverUrl, vis, _, onDone ->
        if (id != null) onUpdatePlaylist(id, name, coverUrl, vis)
        onDone(true, null)
    },
    onSaveArtistWithMedia: (
        artistId: String?, name: String, genre: String, bio: String, imageUri: Uri?,
        existingImageUrl: String?, published: Boolean, verified: Boolean, trending: Boolean,
        onDone: (Boolean, String?) -> Unit
    ) -> Unit = { id, name, genre, bio, _, imgUrl, pub, ver, trend, onDone ->
        onSaveArtist(id, name, genre, bio, imgUrl, pub, ver, trend)
        onDone(true, null)
    },
    onUpdatePopularArtist: (Artist, Boolean, Int?) -> Unit = { art, trend, _ ->
        onSaveArtist(art.id, art.name, art.primaryGenre, art.biography, art.imageUrl, art.published, art.verified, trend)
    },
    onMovePopularArtistOrder: (List<String>, Int, Int) -> Unit = { _, _, _ -> },
    onSaveGenre: (String?, String, String, Boolean, (Boolean, String?) -> Unit) -> Unit = { _, name, _, _, onDone ->
        onCreateGenre(name)
        onDone(true, null)
    },
    onSaveMusicTrackWithMedia: (String, String, String, Long, String, Boolean, String, String?) -> Unit = { t, a, alb, dur, url, pub, _, _ ->
        onSaveMusicTrack(t, a, alb, dur, url, pub)
    },
    onRestrictUser: (String, String) -> Unit = { _, _ -> },
    onRestoreUser: (String) -> Unit = {},
    onSendAudienceNotification: (String, String?, String, String, String) -> Unit = { _, uid, title, msg, cat ->
        onSendNotification(uid, title, msg, cat)
    },
    onUpdateMissingSongRequest: (
        MissingSongRequest,
        MissingSongRequestStatus,
        String,
        String?,
        (Boolean) -> Unit
    ) -> Unit = { _, _, _, _, onDone -> onDone(false) },
    onDeleteMissingSongRequest: (String) -> Unit = {},
    bulkSongsImportState: BulkImportState = BulkImportState(),
    onStartBulkSongsImport: (List<BulkSongRow>, Boolean) -> Unit = { _, _ -> },
    onResetBulkSongsImport: () -> Unit = {},
    bulkArtistsImportState: BulkImportState = BulkImportState(),
    onStartBulkArtistsImport: (List<BulkArtistRow>, Boolean) -> Unit = { _, _ -> },
    onResetBulkArtistsImport: () -> Unit = {},
    onUploadAndReplaceTrackAudio: (Track, Uri, (Boolean) -> Unit) -> Unit = { _, _, cb -> cb(false) },
    catalogueAuditState: CatalogueAuditState = CatalogueAuditState(),
    isMigrationRunning: Boolean = false,
    migrationStatusText: String = "",
    migrationReport: LegacyMigrationReport? = null,
    isLyricsBatchRunning: Boolean = false,
    lyricsBatchProgress: String = "",
    onRunFullCatalogueAudit: () -> Unit = {},
    onResumeCatalogueAudit: () -> Unit = {},
    onRunLegacyMigration: () -> Unit = {},
    onSaveLyricsRecord: (Track, String, String?, Boolean, String, LyricsRecord?, (Result<LyricsRecord>) -> Unit) -> Unit = { _, _, _, _, _, _, cb ->
        cb(Result.failure(IllegalStateException("Not wired")))
    },
    onSetLyricsPublished: (LyricsRecord, Boolean) -> Unit = { _, _ -> },
    onLoadLyricsVersions: (String, (List<LyricsVersionEntry>) -> Unit) -> Unit = { _, cb -> cb(emptyList()) },
    onRestoreLyricsVersion: (LyricsRecord, LyricsVersionEntry, Track, (Result<LyricsRecord>) -> Unit) -> Unit = { _, _, _, cb ->
        cb(Result.failure(IllegalStateException("Not wired")))
    },
    onRunLyricsBatchImport: (List<LyricsImportCandidate>, String, String, LyricsApprovalMode, Boolean, (Result<LyricsImportBatch>) -> Unit) -> Unit = { _, _, _, _, _, cb ->
        cb(Result.failure(IllegalStateException("Not wired")))
    },
    onLoadPersistedCatalogueAudit: () -> Unit = {},
    onRestoreDeletedRecord: (com.example.data.idmanagement.DeletedRecordEntry) -> Unit = {},
    onRecordExportHistory: (ExportHistoryEntry) -> Unit = {},
    onApplyAiImportBatch: (
        List<AiImportRowPreview>,
        LyricsApprovalMode,
        String,
        (String) -> Unit,
        (AiImportApplyResult) -> Unit
    ) -> Unit = { _, _, _, _, cb ->
        cb(AiImportApplyResult(0, 0, 0, 0, 1, listOf("AI reimport not wired.")))
    },
    onCreateTrackWithCollaboration: (
        title: String, artistName: String, album: String, genre: String,
        audioUri: Uri?, remoteAudioUrl: String, coverUri: Uri?, remoteCoverUrl: String?,
        lyrics: String?, featured: Boolean, trending: Boolean, downloadable: Boolean,
        instrumental: Boolean, status: String, publicAccess: Boolean,
        artistCredits: List<com.example.data.model.TrackArtistCredit>,
        coverSourceUrl: String?, coverSourceProvider: String?, coverAttribution: String?,
        onStatus: (String) -> Unit, onDone: (Boolean, String?) -> Unit
    ) -> Unit = { title, artist, album, genre, audioUri, remoteAudio, coverUri, remoteCover, lyrics, feat, trend, dl, instr, status, pub, _, _, _, _, onStatus, onDone ->
        onCreateTrackWithMedia(title, artist, album, genre, audioUri, remoteAudio, coverUri, remoteCover, lyrics, feat, trend, dl, instr, status, pub, onStatus, onDone)
    },
    onReplaceTrackCoverWithAttribution: (
        track: Track, newCoverUrl: String, coverPublicId: String?,
        sourceUrl: String?, provider: String?, attribution: String?
    ) -> Unit = { track, newCoverUrl, _, _, _, _ ->
        onReplaceTrackCover(track, newCoverUrl)
    }
) {
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val settingsDataStore = remember(context) { SettingsDataStore(context.applicationContext) }
    val savedDashboardTileOrder by settingsDataStore.adminDashboardTileOrderFlow.collectAsStateWithLifecycle(
        initialValue = emptyList()
    )
    var selectedSectionName by rememberSaveable { mutableStateOf(AdminSection.DASHBOARD_HOME.name) }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(developerSession.lockoutUntilMillis) {
        while (developerSession.isLockedOut(nowMs)) {
            delay(1000L)
            nowMs = System.currentTimeMillis()
        }
    }

    val isPasscodeUnlocked = developerSession.isSessionValid()
    val selectedSection = remember(selectedSectionName) {
        AdminSection.entries.firstOrNull { it.name == selectedSectionName } ?: AdminSection.DASHBOARD_HOME
    }
    var trackPendingEdit by remember { mutableStateOf<Track?>(null) }
    var fulfillRequestDraft by remember { mutableStateOf<MissingSongRequest?>(null) }
    var lyricsTargetTrackId by remember { mutableStateOf<String?>(null) }
    var exportInitialCategory by remember { mutableStateOf(ExportCategory.MISSING_LYRICS) }

    if (!isPasscodeUnlocked) {
        var passcodeInput by remember { mutableStateOf("") }
        var showPasscode by remember { mutableStateOf(false) }
        val isLockedOut = developerSession.isLockedOut(nowMs)
        val lockoutRemaining = developerSession.remainingLockoutSeconds(nowMs)
        val canUnlock = !developerSession.isLoading && !isLockedOut && passcodeInput.trim().length >= 6

        Column(
            modifier = Modifier
                .fillMaxSize()
                .testTag("admin_passcode_gate")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.minimumInteractiveComponentSize().testTag("admin_back_button")
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = TextPrimary)
                }
                Text(
                    text = "Super Admin Access",
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 20.dp),
                contentAlignment = Alignment.Center
            ) {
                GlassCard(
                    cornerRadius = 24.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(22.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Security,
                                contentDescription = null,
                                tint = MintAccent,
                                modifier = Modifier.size(28.dp)
                            )
                            Column {
                                Text(
                                    text = "Vishify UG Super Admin",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = TextPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Master Passcode Required",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MintAccent
                                )
                            }
                        }

                        Text(
                            text = "Enter the Master Passcode to immediately unlock the complete Vishify UG administration dashboard.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )

                        if (!developerSession.backendAvailable) {
                            Surface(
                                color = WarningAccent.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, WarningAccent.copy(alpha = 0.5f)),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text(
                                    text = "Offline mode: verifying against local Android Keystore protected passcode verifier.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = WarningAccent,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }

                        OutlinedTextField(
                            value = passcodeInput,
                            onValueChange = { passcodeInput = it },
                            label = { Text("Master Passcode") },
                            singleLine = true,
                            enabled = !developerSession.isLoading && !isLockedOut,
                            visualTransformation = if (showPasscode) VisualTransformation.None else PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Password,
                                imeAction = ImeAction.Done
                            ),
                            keyboardActions = KeyboardActions(
                                onDone = {
                                    if (canUnlock) {
                                        onVerifyPasscode(passcodeInput.trim())
                                    }
                                }
                            ),
                            trailingIcon = {
                                IconButton(
                                    onClick = { showPasscode = !showPasscode },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(
                                        imageVector = if (showPasscode) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                        contentDescription = if (showPasscode) "Hide passcode" else "Show passcode",
                                        tint = TextSecondary
                                    )
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("input_admin_gate_passcode")
                        )

                        if (isLockedOut) {
                            Text(
                                text = "Too many failed attempts. Retry in ${lockoutRemaining}s.",
                                style = MaterialTheme.typography.labelMedium,
                                color = ErrorAccent
                            )
                        } else if (!developerSession.statusMessage.isNullOrBlank()) {
                            Text(
                                text = developerSession.statusMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (developerSession.failedAttempts > 0) ErrorAccent else TextSecondary
                            )
                        }

                        Button(
                            onClick = { onVerifyPasscode(passcodeInput.trim()) },
                            enabled = canUnlock,
                            colors = ButtonDefaults.buttonColors(containerColor = MintAccent, contentColor = OnMint),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("btn_admin_gate_unlock")
                        ) {
                            if (developerSession.isLoading) {
                                CircularProgressIndicator(color = OnMint, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                            }
                            Text("Verify & Unlock", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
        return
    }

    BackHandler(enabled = drawerState.isOpen) {
        scope.launch { drawerState.close() }
    }
    BackHandler(enabled = !drawerState.isOpen && selectedSection == AdminSection.BULK_SONGS_IMPORT) {
        selectedSectionName = AdminSection.CATALOGUE.name
    }
    BackHandler(enabled = !drawerState.isOpen && selectedSection == AdminSection.BULK_ARTISTS_IMPORT) {
        selectedSectionName = AdminSection.ARTISTS.name
    }
    BackHandler(enabled = !drawerState.isOpen && selectedSection == AdminSection.LYRICS_IMPORT_HISTORY) {
        selectedSectionName = AdminSection.LYRICS_MANAGEMENT.name
    }
    BackHandler(
        enabled = !drawerState.isOpen && (
            selectedSection == AdminSection.LYRICS_MANAGEMENT ||
                selectedSection == AdminSection.CATALOGUE_AUDIT ||
                selectedSection == AdminSection.DELETED_RECORDS ||
                selectedSection == AdminSection.EXPORT_AI_PREP
            )
    ) {
        selectedSectionName = AdminSection.DASHBOARD_HOME.name
    }

    LaunchedEffect(selectedSection) {
        if (selectedSection == AdminSection.CATALOGUE_AUDIT) {
            onLoadPersistedCatalogueAudit()
        }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet(
                drawerContainerColor = BgSecondary,
                modifier = Modifier.width(292.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(vertical = 12.dp, horizontal = 10.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Rounded.AdminPanelSettings, contentDescription = null, tint = MintAccent)
                        Column {
                            Text("Vishify UG Super Admin", style = MaterialTheme.typography.titleLarge, color = TextPrimary, fontWeight = FontWeight.Bold)
                            Text(
                                text = "Unrestricted Super Admin Access",
                                style = MaterialTheme.typography.labelSmall,
                                color = MintAccent
                            )
                        }
                    }
                    HorizontalDivider(color = GlassStroke, modifier = Modifier.padding(vertical = 6.dp))

                    AdminCategory.entries.forEach { category ->
                        Text(
                            text = category.title.uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            color = PurpleAccent,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(start = 12.dp, top = 10.dp, bottom = 4.dp)
                        )
                        AdminSection.entries
                            .filter { it.category == category }
                            .forEach { section ->
                                NavigationDrawerItem(
                                    label = { Text(section.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                    selected = selectedSection == section,
                                    onClick = {
                                        selectedSectionName = section.name
                                        scope.launch { drawerState.close() }
                                    },
                                    colors = NavigationDrawerItemDefaults.colors(
                                        selectedContainerColor = MintAccent.copy(alpha = 0.16f),
                                        selectedTextColor = MintAccent,
                                        unselectedTextColor = TextPrimary
                                    ),
                                    modifier = Modifier
                                        .padding(vertical = 2.dp)
                                        .testTag("admin_nav_${section.name.lowercase()}")
                                )
                            }
                    }
                }
            }
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .testTag("admin_dashboard_screen")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.minimumInteractiveComponentSize().testTag("admin_back_button")
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Exit Admin Dashboard", tint = TextPrimary)
                }
                IconButton(
                    onClick = { scope.launch { drawerState.open() } },
                    modifier = Modifier.minimumInteractiveComponentSize().testTag("admin_drawer_toggle_button")
                ) {
                    Icon(Icons.Rounded.Menu, contentDescription = "Open Admin Categories", tint = MintAccent)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(selectedSection.label, style = MaterialTheme.typography.titleLarge, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(selectedSection.category.title, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                }
                IconButton(
                    onClick = onRefreshDashboard,
                    modifier = Modifier.minimumInteractiveComponentSize().testTag("admin_refresh_action_button")
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Sync Dashboard", tint = TextSecondary)
                }
                IconButton(
                    onClick = onLockSession,
                    modifier = Modifier.minimumInteractiveComponentSize().testTag("admin_lock_action_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.LockOpen,
                        contentDescription = "Lock Super Admin session",
                        tint = MintAccent
                    )
                }
            }

            Text(
                text = "Super Admin Unlocked (Full Access) • Stays unlocked until manual lock",
                style = MaterialTheme.typography.labelSmall,
                color = MintAccent,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp)
            )

            when (adminState) {
                is UiState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = MintAccent)
                }
                is UiState.Error -> Box(Modifier.fillMaxSize().padding(16.dp)) {
                    EmptyGlassState(Icons.Rounded.AdminPanelSettings, "Admin Load Error", adminState.message)
                }
                is UiState.Success -> {
                    val data = adminState.data
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 140.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        when (selectedSection) {
                            AdminSection.DASHBOARD_HOME,
                            AdminSection.CATALOGUE,
                            AdminSection.MODERATION -> renderOverviewAndCataloguePane(
                                section = selectedSection,
                                data = data,
                                canWrite = true,
                                playingTrackId = playingTrackId,
                                isPlaybackPlaying = isPlaybackPlaying,
                                onNavigateSection = { selectedSectionName = it.name },
                                onRefreshDashboard = onRefreshDashboard,
                                onTogglePreviewTrack = onTogglePreviewTrack,
                                onOpenEditTrack = { trackPendingEdit = it },
                                onDeleteTrack = onDeleteTrack,
                                onPublishTrack = onPublishTrack,
                                onUnpublishTrack = onUnpublishTrack,
                                onApproveTrack = onApproveTrack,
                                onSetUnderReview = onSetUnderReview,
                                onRejectTrack = onRejectTrack,
                                onEditTrackMetadata = onEditTrackMetadata,
                                onCreateTrackWithMedia = { title, artist, album, genre, audioUri, remoteAudio, coverUri, remoteCover, lyrics, feat, trend, dl, instr, status, pub, onStatus, onDone ->
                                    val linkedReq = fulfillRequestDraft
                                    onCreateTrackWithMedia(
                                        title, artist, album, genre, audioUri, remoteAudio, coverUri, remoteCover,
                                        lyrics, feat, trend, dl, instr, status, pub, onStatus
                                    ) { ok, err ->
                                        if (ok && linkedReq != null) {
                                            onUpdateMissingSongRequest(
                                                linkedReq,
                                                MissingSongRequestStatus.FULFILLED,
                                                linkedReq.admin_note?.takeIf { it.isNotBlank() } ?: "Added \"$title\" by $artist to Vishify UG.",
                                                null
                                            ) { }
                                            fulfillRequestDraft = null
                                        }
                                        onDone(ok, err)
                                    }
                                },
                                onCreateTrackWithCollaboration = { title, artist, album, genre, audioUri, remoteAudio, coverUri, remoteCover, lyrics, feat, trend, dl, instr, status, pub, credits, covSrc, covProv, covAttr, onStatus, onDone ->
                                    val linkedReq = fulfillRequestDraft
                                    onCreateTrackWithCollaboration(
                                        title, artist, album, genre, audioUri, remoteAudio, coverUri, remoteCover,
                                        lyrics, feat, trend, dl, instr, status, pub,
                                        credits, covSrc, covProv, covAttr, onStatus
                                    ) { ok, err ->
                                        if (ok && linkedReq != null) {
                                            onUpdateMissingSongRequest(
                                                linkedReq,
                                                MissingSongRequestStatus.FULFILLED,
                                                linkedReq.admin_note?.takeIf { it.isNotBlank() } ?: "Added \"$title\" by $artist to Vishify UG.",
                                                null
                                            ) { }
                                            fulfillRequestDraft = null
                                        }
                                        onDone(ok, err)
                                    }
                                },
                                prefillTrackDraft = fulfillRequestDraft,
                                onClearPrefillTrackDraft = { fulfillRequestDraft = null },
                                dashboardTileOrder = savedDashboardTileOrder,
                                onSaveDashboardTileOrder = { newOrder ->
                                    scope.launch { settingsDataStore.updateAdminDashboardTileOrder(newOrder) }
                                },
                                onResetDashboardTileOrder = {
                                    scope.launch { settingsDataStore.resetAdminDashboardTileOrder() }
                                }
                            )

                            AdminSection.GENRES,
                            AdminSection.TRENDING,
                            AdminSection.ARTISTS,
                            AdminSection.POPULAR_ARTISTS -> renderCuratedContentPane(
                                section = selectedSection,
                                data = data,
                                canWrite = true,
                                onSaveGenre = onSaveGenre,
                                onDeleteGenre = onDeleteGenre,
                                onUpdateTrackTrending = onUpdateTrackTrending,
                                onMoveTrendingOrder = onMoveTrendingOrder,
                                onSaveArtistWithMedia = onSaveArtistWithMedia,
                                onDeleteArtist = onDeleteArtist,
                                onUpdatePopularArtist = onUpdatePopularArtist,
                                onMovePopularArtistOrder = onMovePopularArtistOrder,
                                onNavigateSection = { selectedSectionName = it.name }
                            )

                            AdminSection.BULK_SONGS_IMPORT -> renderBulkSongsImportPane(
                                data = data,
                                canWrite = true,
                                importState = bulkSongsImportState,
                                onStartImport = onStartBulkSongsImport,
                                onResetImportState = onResetBulkSongsImport,
                                onBackToCatalogue = { selectedSectionName = AdminSection.CATALOGUE.name }
                            )

                            AdminSection.BULK_ARTISTS_IMPORT -> renderBulkArtistsImportPane(
                                data = data,
                                canWrite = true,
                                importState = bulkArtistsImportState,
                                onStartImport = onStartBulkArtistsImport,
                                onResetImportState = onResetBulkArtistsImport,
                                onBackToArtists = { selectedSectionName = AdminSection.ARTISTS.name }
                            )

                            AdminSection.PLAYLISTS -> renderPlaylistsAdminPane(
                                data = data,
                                canWrite = true,
                                onSavePlaylistWithMedia = onSavePlaylistWithMedia,
                                onUpdatePlaylistVisibility = { pl, vis -> onUpdatePlaylist(pl.id, pl.name, pl.coverUrl, vis) },
                                onDeletePlaylist = onDeletePlaylist
                            )

                            AdminSection.MISSING_SONG_REQUESTS -> renderMissingSongRequestsPane(
                                data = data,
                                canWrite = true,
                                onUpdateRequestStatus = onUpdateMissingSongRequest,
                                onDeleteRequest = onDeleteMissingSongRequest,
                                onFulfillInCatalogue = { req ->
                                    fulfillRequestDraft = req
                                    selectedSectionName = AdminSection.CATALOGUE.name
                                }
                            )

                            AdminSection.LYRICS_MANAGEMENT -> renderLyricsManagementPane(
                                data = data,
                                canWrite = true,
                                isBatchRunning = isLyricsBatchRunning,
                                batchProgressText = lyricsBatchProgress,
                                initialTrackId = lyricsTargetTrackId,
                                onSaveLyrics = onSaveLyricsRecord,
                                onSetLyricsPublished = onSetLyricsPublished,
                                onLoadVersions = onLoadLyricsVersions,
                                onRestoreVersion = onRestoreLyricsVersion,
                                onRunBatchImport = onRunLyricsBatchImport,
                                onOpenBatchHistory = { selectedSectionName = AdminSection.LYRICS_IMPORT_HISTORY.name },
                                onExportMissingLyrics = {
                                    exportInitialCategory = ExportCategory.MISSING_LYRICS
                                    selectedSectionName = AdminSection.EXPORT_AI_PREP.name
                                }
                            )

                            AdminSection.LYRICS_IMPORT_HISTORY -> renderLyricsHistoryPane(
                                data = data,
                                onOpenLyricsImporter = { selectedSectionName = AdminSection.LYRICS_MANAGEMENT.name }
                            )

                            AdminSection.EXPORT_AI_PREP -> renderExportAiPane(
                                data = data,
                                canWrite = true,
                                initialCategory = exportInitialCategory,
                                onRecordExportHistory = onRecordExportHistory,
                                onApplyAiImportBatch = onApplyAiImportBatch
                            )

                            AdminSection.CATALOGUE_AUDIT -> renderCatalogueAuditPane(
                                data = data,
                                canWrite = true,
                                auditState = catalogueAuditState,
                                isMigrationRunning = isMigrationRunning,
                                migrationStatusText = migrationStatusText,
                                migrationReport = migrationReport,
                                onRunFullAudit = onRunFullCatalogueAudit,
                                onResumeAudit = onResumeCatalogueAudit,
                                onRunMigration = onRunLegacyMigration,
                                onOpenLyricsForTrack = { trackId ->
                                    lyricsTargetTrackId = trackId
                                    selectedSectionName = AdminSection.LYRICS_MANAGEMENT.name
                                },
                                onExportCatalogueAudit = {
                                    exportInitialCategory = ExportCategory.CATALOGUE_AUDIT
                                    selectedSectionName = AdminSection.EXPORT_AI_PREP.name
                                },
                                onReplaceTrackCoverWithAttribution = onReplaceTrackCoverWithAttribution
                            )

                            AdminSection.DELETED_RECORDS -> renderDeletedRecordsPane(
                                data = data,
                                canWrite = true,
                                onRestoreRecord = onRestoreDeletedRecord
                            )

                            AdminSection.MEDIA_LIBRARY,
                            AdminSection.AUDIO_AUDIT,
                            AdminSection.COVERS,
                            AdminSection.METADATA_EDITOR,
                            AdminSection.MUSIC_RECORDS,
                            AdminSection.USER_MANAGEMENT -> renderMediaAndUsersPane(
                                section = selectedSection,
                                data = data,
                                canWrite = true,
                                playingTrackId = playingTrackId,
                                isPlaybackPlaying = isPlaybackPlaying,
                                onTogglePreviewTrack = onTogglePreviewTrack,
                                onAuditUrl = onAuditMediaUrl,
                                onReplaceCover = onReplaceTrackCover,
                                onUploadAndReplaceTrackCover = onUploadAndReplaceTrackCover,
                                onClearTrackMedia = onClearTrackMedia,
                                onOpenEditTrack = { trackPendingEdit = it },
                                onSaveMusicTrack = onSaveMusicTrackWithMedia,
                                onRestrictUser = onRestrictUser,
                                onRestoreUser = onRestoreUser,
                                onUploadAndReplaceTrackAudio = onUploadAndReplaceTrackAudio,
                                onExportMissingCovers = {
                                    exportInitialCategory = ExportCategory.MISSING_COVERS
                                    selectedSectionName = AdminSection.EXPORT_AI_PREP.name
                                }
                            )

                            AdminSection.ADMIN_ROLES,
                            AdminSection.PERMISSIONS,
                            AdminSection.PLATFORM_SETTINGS,
                            AdminSection.PASSCODE_SECURITY -> renderAdministrationPane(
                                section = selectedSection,
                                data = data,
                                sessionState = developerSession,
                                canWriteSuperAdmin = true,
                                onUpsertAdminMember = onUpsertAdminMember,
                                onRevokeAdminMember = onRevokeAdminMember,
                                onSavePlatformConfig = onSavePlatformConfig,
                                onChangePasscode = onChangePasscode,
                                onLockSession = onLockSession
                            )

                            AdminSection.ANNOUNCEMENTS,
                            AdminSection.NOTIFICATIONS,
                            AdminSection.REPORTS,
                            AdminSection.ANALYTICS,
                            AdminSection.ACTIVITY_LOGS -> renderCommAndMonitoringPane(
                                section = selectedSection,
                                data = data,
                                canWrite = true,
                                onManageAnnouncement = onManageAnnouncement,
                                onSendAudienceNotification = onSendAudienceNotification,
                                onResolveReport = onResolveReport
                            )
                        }
                    }
                }
            }
        }
    }

    trackPendingEdit?.let { track ->
        val activeGenres = (adminState as? UiState.Success)?.data?.genres
            ?.filter { it.published }
            ?.map { it.name }
            .orEmpty()
        AdminEditTrackDialog(
            track = track,
            activeGenres = activeGenres,
            onDismiss = { trackPendingEdit = null },
            onSave = { title, artist, album, genre, relDate, trackNum, desc, lyrics, coverUrl, explicit, instr, pub, dl, feat, trend, status ->
                onEditTrackMetadata(
                    track, title, artist, album, genre, relDate, trackNum, desc, lyrics,
                    coverUrl, explicit, instr, pub, dl, feat, trend, status
                )
                trackPendingEdit = null
            }
        )
    }
}

@Composable
private fun AdminEditTrackDialog(
    track: Track,
    activeGenres: List<String>,
    onDismiss: () -> Unit,
    onSave: (
        title: String, artistName: String, album: String, genre: String,
        releaseDate: String, trackNumber: Int?, description: String, lyrics: String?,
        coverUrl: String?, explicitContent: Boolean, instrumental: Boolean,
        publicAccess: Boolean, downloadable: Boolean, featured: Boolean,
        trending: Boolean, status: String
    ) -> Unit
) {
    var title by remember(track.id) { mutableStateOf(track.title) }
    var artist by remember(track.id) { mutableStateOf(track.artistName) }
    var album by remember(track.id) { mutableStateOf(track.album) }
    var genre by remember(track.id) { mutableStateOf(track.genre) }
    var releaseDate by remember(track.id) { mutableStateOf(track.releaseDate.orEmpty()) }
    var trackNum by remember(track.id) { mutableStateOf(track.trackNumber?.toString().orEmpty()) }
    var description by remember(track.id) { mutableStateOf(track.description.orEmpty()) }
    var coverUrl by remember(track.id) { mutableStateOf(track.coverUrl.orEmpty()) }
    var lyrics by remember(track.id) { mutableStateOf(track.lyrics.orEmpty()) }
    var explicit by remember(track.id) { mutableStateOf(track.explicitContent) }
    var instrumental by remember(track.id) { mutableStateOf(track.instrumental) }
    var publicAccess by remember(track.id) { mutableStateOf(track.publicAccess) }
    var downloadable by remember(track.id) { mutableStateOf(track.downloadable) }
    var featured by remember(track.id) { mutableStateOf(track.featured) }
    var trending by remember(track.id) { mutableStateOf(track.trending) }
    var status by remember(track.id) { mutableStateOf(track.status) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = BgSecondary,
        titleContentColor = TextPrimary,
        title = { Text("Edit Track Metadata") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().height(420.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Title *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = artist, onValueChange = { artist = it }, label = { Text("Artist *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = album, onValueChange = { album = it }, label = { Text("Album") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = genre, onValueChange = { genre = it }, label = { Text("Genre *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                if (activeGenres.isNotEmpty()) {
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        activeGenres.forEach { g ->
                            FilterChip(
                                selected = genre.equals(g, true),
                                onClick = { genre = g },
                                label = { Text(g) },
                                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = PurpleAccent, selectedLabelColor = TextPrimary)
                            )
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = releaseDate, onValueChange = { releaseDate = it }, label = { Text("Release Date") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = trackNum, onValueChange = { trackNum = it }, label = { Text("Track #") }, singleLine = true, modifier = Modifier.width(88.dp))
                }
                OutlinedTextField(value = coverUrl, onValueChange = { coverUrl = it }, label = { Text("Cover URL") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = description, onValueChange = { description = it }, label = { Text("Description") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                if (!instrumental) {
                    OutlinedTextField(value = lyrics, onValueChange = { lyrics = it }, label = { Text("Lyrics / LRC") }, minLines = 3, modifier = Modifier.fillMaxWidth())
                }
                Text("Publication Status", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(
                        TrackStatus.APPROVED.value,
                        TrackStatus.PENDING.value,
                        TrackStatus.UNDER_REVIEW.value,
                        TrackStatus.DRAFT.value,
                        TrackStatus.UNPUBLISHED.value,
                        TrackStatus.REJECTED.value,
                        TrackStatus.PRIVATE.value
                    ).forEach { s ->
                        FilterChip(
                            selected = status.equals(s, ignoreCase = true),
                            onClick = {
                                status = s
                                if (s == TrackStatus.APPROVED.value) {
                                    publicAccess = true
                                } else {
                                    publicAccess = false
                                    featured = false
                                    trending = false
                                }
                            },
                            label = { Text(s) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = MintAccent, selectedLabelColor = OnMint)
                        )
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    AdminFlagToggle("Explicit", explicit, true) { explicit = it }
                    AdminFlagToggle("Instr.", instrumental, true) { instrumental = it }
                    AdminFlagToggle("Public", publicAccess, status == TrackStatus.APPROVED.value) { publicAccess = it }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    AdminFlagToggle("Download", downloadable, true) { downloadable = it }
                    AdminFlagToggle("Featured", featured, status == TrackStatus.APPROVED.value && publicAccess) { featured = it }
                    AdminFlagToggle("Trending", trending, status == TrackStatus.APPROVED.value && publicAccess) { trending = it }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        title, artist, album, genre, releaseDate,
                        trackNum.toIntOrNull(), description, lyrics.takeIf { it.isNotBlank() },
                        coverUrl.takeIf { it.isNotBlank() }, explicit, instrumental,
                        publicAccess, downloadable, featured, trending, status
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = MintAccent, contentColor = OnMint)
            ) { Text("Save Changes", fontWeight = FontWeight.Bold) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = TextSecondary) } }
    )
}
