package com.example.ui.screens

import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Storage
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
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.local.AuthRememberPreferences
import com.example.data.model.AdminRoleAccess
import com.example.data.model.EqualizerPreset
import com.example.data.model.Genre
import com.example.data.model.TrackFileNaming
import com.example.data.model.UserProfile
import com.example.data.model.UserSettings
import com.example.data.repository.DeveloperSessionState
import com.example.data.repository.ExtractedAudioMetadata
import com.example.data.repository.StorageStats
import com.example.player.EqualizerUiState
import com.example.player.SleepTimerPresets
import com.example.ui.components.AvatarArtwork
import com.example.ui.components.EqualizerBottomSheet
import com.example.ui.components.GlassCard
import com.example.ui.components.TrackArtwork
import com.example.ui.components.formatBytes
import com.example.ui.theme.BgSecondary
import com.example.ui.theme.ErrorAccent
import com.example.ui.theme.GlassStroke
import com.example.ui.theme.MintAccent
import com.example.ui.theme.OnErrorAccent
import com.example.ui.theme.OnMint
import com.example.ui.theme.OnPurple
import com.example.ui.theme.PurpleAccent
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.UploadProgressState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun ProfileAndUploadScreen(
    initialSection: Int,
    userProfile: UserProfile?,
    playlistsCount: Int,
    likedCount: Int,
    downloadsCount: Int,
    uploadsCount: Int,
    settings: UserSettings,
    storageStats: StorageStats,
    genres: List<Genre>,
    onUpdateDisplayName: (String) -> Unit,
    onRefreshStorage: () -> Unit,
    onSetStreamingQuality: (String) -> Unit,
    onSetHighQualityAudio: (Boolean) -> Unit,
    onSetGaplessPlayback: (Boolean) -> Unit,
    onSetAutoplay: (Boolean) -> Unit,
    onSetWifiOnly: (Boolean) -> Unit,
    onSetExplicitFilter: (Boolean) -> Unit,
    onSetDarkModeEnabled: (Boolean) -> Unit = {},
    authRememberPreferences: AuthRememberPreferences = AuthRememberPreferences(),
    onSetRememberMe: (Boolean) -> Unit = {},
    onClearCache: () -> Unit,
    onOpenNotifications: () -> Unit,
    onSignOut: () -> Unit,
    onUploadTrack: (
        title: String,
        artistName: String,
        genre: String,
        audioUri: Uri?,
        remoteAudioUrl: String?,
        coverUri: Uri?,
        lyrics: String?,
        isPublic: Boolean,
        isInstrumental: Boolean,
        album: String?,
        releaseDate: String?,
        trackNumber: Int?,
        description: String?,
        explicitContent: Boolean,
        audioQuality: String?,
        onDone: (Boolean) -> Unit
    ) -> Unit,
    onExtractAudioMetadata: suspend (Uri) -> ExtractedAudioMetadata = { ExtractedAudioMetadata() },
    onImportLyricsUri: (Uri, (String) -> Unit) -> Unit = { _, _ -> },
    onResetStagedUpload: () -> Unit = {},
    uploadProgress: UploadProgressState = UploadProgressState(),
    adminAccess: AdminRoleAccess = AdminRoleAccess(),
    developerSession: DeveloperSessionState = DeveloperSessionState(),
    isAdminUploadMode: Boolean = adminAccess.isAdmin || developerSession.isSessionValid(),
    onRefreshDeveloperSecurity: () -> Unit = {},
    onVerifyDeveloperPasscode: (String, () -> Unit) -> Unit = { _, _ -> },
    onOpenAdminDashboard: () -> Unit = {},
    equalizerState: EqualizerUiState = EqualizerUiState(),
    onSetEqualizerEnabled: (Boolean) -> Unit = {},
    onSelectEqualizerPreset: (EqualizerPreset) -> Unit = {},
    onSetEqualizerBandGain: (Int, Float) -> Unit = { _, _ -> },
    onSetBassBoost: (Int) -> Unit = {},
    onSetCrossfadeDurationSec: (Int) -> Unit = {},
    sleepTimerDurationMinutes: Int? = null,
    sleepTimerRemainingMs: Long? = null,
    onStartSleepTimer: (Int) -> Unit = {},
    onCancelSleepTimer: () -> Unit = {},
    bottomContentPadding: Dp = 24.dp,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val pagerState = rememberPagerState(
        initialPage = initialSection.coerceIn(0, 1),
        pageCount = { 2 }
    )
    val activeSection = pagerState.currentPage
    LaunchedEffect(initialSection) {
        val target = initialSection.coerceIn(0, 1)
        if (pagerState.currentPage != target) {
            pagerState.animateScrollToPage(target)
        }
    }
    var showPrivacyDialog by remember { mutableStateOf(false) }
    var showHelpSupportDialog by remember { mutableStateOf(false) }
    var showEditNameDialog by remember { mutableStateOf(false) }
    var showEqualizerSheet by remember { mutableStateOf(false) }
    var showDeveloperPasscodeDialog by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .testTag("profile_screen")
    ) {
        Text(
            text = if (activeSection == 0) "Profile" else "Upload Studio",
            style = MaterialTheme.typography.headlineLarge,
            color = TextPrimary,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
        )

        TabRow(
            selectedTabIndex = activeSection,
            containerColor = BgSecondary.copy(alpha = 0.4f),
            contentColor = MintAccent
        ) {
            Tab(
                selected = activeSection == 0,
                onClick = { scope.launch { pagerState.animateScrollToPage(0) } },
                text = { Text("Profile", color = if (activeSection == 0) MintAccent else TextSecondary) }
            )
            Tab(
                selected = activeSection == 1,
                onClick = { scope.launch { pagerState.animateScrollToPage(1) } },
                text = { Text("Upload Studio", color = if (activeSection == 1) MintAccent else TextSecondary) }
            )
        }

        HorizontalPager(
            state = pagerState,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            beyondViewportPageCount = 1
        ) { page ->
            if (page == 0) {
                ProfileOverviewSection(
                    userProfile = userProfile,
                    playlistsCount = playlistsCount,
                    likedCount = likedCount,
                    downloadsCount = downloadsCount,
                    uploadsCount = uploadsCount,
                    settings = settings,
                    storageStats = storageStats,
                    equalizerState = equalizerState,
                    sleepTimerDurationMinutes = sleepTimerDurationMinutes,
                    sleepTimerRemainingMs = sleepTimerRemainingMs,
                    bottomContentPadding = bottomContentPadding,
                    onStartSleepTimer = onStartSleepTimer,
                    onCancelSleepTimer = onCancelSleepTimer,
                    onRefreshStorage = onRefreshStorage,
                    onEditDisplayName = { showEditNameDialog = true },
                    onSetStreamingQuality = onSetStreamingQuality,
                    onSetHighQualityAudio = onSetHighQualityAudio,
                    onSetGaplessPlayback = onSetGaplessPlayback,
                    onSetAutoplay = onSetAutoplay,
                    onSetWifiOnly = onSetWifiOnly,
                    onSetExplicitFilter = onSetExplicitFilter,
                    onSetDarkModeEnabled = onSetDarkModeEnabled,
                    authRememberPreferences = authRememberPreferences,
                    onSetRememberMe = onSetRememberMe,
                    onSetCrossfadeDurationSec = onSetCrossfadeDurationSec,
                    onOpenEqualizer = { showEqualizerSheet = true },
                    onClearCache = onClearCache,
                    onOpenNotifications = onOpenNotifications,
                    onOpenPrivacySecurity = { showPrivacyDialog = true },
                    onOpenHelpSupport = { showHelpSupportDialog = true },
                    adminAccess = adminAccess,
                    developerSession = developerSession,
                    onOpenDeveloperTools = {
                        if (developerSession.isSessionValid()) {
                            onOpenAdminDashboard()
                        } else {
                            onRefreshDeveloperSecurity()
                            showDeveloperPasscodeDialog = true
                        }
                    },
                    onSignOut = onSignOut
                )
            } else {
                UploadStudioSection(
                    defaultArtistName = userProfile?.displayName ?: "",
                    genres = genres,
                    uploadProgress = uploadProgress,
                    isAdminUploadMode = isAdminUploadMode,
                    bottomContentPadding = bottomContentPadding,
                    onExtractAudioMetadata = onExtractAudioMetadata,
                    onImportLyricsUri = onImportLyricsUri,
                    onResetStagedUpload = onResetStagedUpload,
                    onUploadTrack = onUploadTrack
                )
            }
        }
    }

    if (showDeveloperPasscodeDialog) {
        DeveloperPasscodeDialog(
            sessionState = developerSession,
            onDismiss = { showDeveloperPasscodeDialog = false },
            onVerifyPasscode = { passcode ->
                onVerifyDeveloperPasscode(passcode) {
                    showDeveloperPasscodeDialog = false
                    onOpenAdminDashboard()
                }
            }
        )
    }

    if (showEqualizerSheet) {
        EqualizerBottomSheet(
            equalizerState = equalizerState,
            crossfadeDurationSec = settings.crossfadeDurationSec,
            onSetEqualizerEnabled = onSetEqualizerEnabled,
            onSelectPreset = onSelectEqualizerPreset,
            onSetBandGain = onSetEqualizerBandGain,
            onSetBassBoost = onSetBassBoost,
            onSetCrossfadeDurationSec = onSetCrossfadeDurationSec,
            onDismiss = { showEqualizerSheet = false }
        )
    }

    if (showEditNameDialog) {
        var draftName by remember(userProfile?.displayName) {
            mutableStateOf(userProfile?.displayName ?: "")
        }
        AlertDialog(
            onDismissRequest = { showEditNameDialog = false },
            containerColor = BgSecondary,
            titleContentColor = TextPrimary,
            textContentColor = TextSecondary,
            title = { Text("Edit Profile Name") },
            text = {
                OutlinedTextField(
                    value = draftName,
                    onValueChange = { draftName = it },
                    label = { Text("Display Name") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("input_edit_profile_name")
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val trimmed = draftName.trim()
                        if (trimmed.length >= 2) {
                            onUpdateDisplayName(trimmed)
                            showEditNameDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MintAccent, contentColor = OnMint),
                    modifier = Modifier.testTag("save_profile_name_button")
                ) {
                    Text("Save", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showEditNameDialog = false }) {
                    Text("Cancel", color = TextSecondary)
                }
            }
        )
    }

    if (showPrivacyDialog) {
        AlertDialog(
            onDismissRequest = { showPrivacyDialog = false },
            containerColor = BgSecondary,
            titleContentColor = TextPrimary,
            textContentColor = TextSecondary,
            title = { Text("Privacy & Account Security") },
            text = {
                Text(
                    "Your account is secured with Firebase Authentication. Your liked songs, personal playlists, " +
                        "and listening preferences are linked privately to your account, and private uploads remain visible only to you."
                )
            },
            confirmButton = {
                TextButton(onClick = { showPrivacyDialog = false }) {
                    Text("Got it", color = MintAccent)
                }
            }
        )
    }

    if (showHelpSupportDialog) {
        AlertDialog(
            onDismissRequest = { showHelpSupportDialog = false },
            containerColor = BgSecondary,
            titleContentColor = TextPrimary,
            textContentColor = TextSecondary,
            title = { Text("Help & Support") },
            text = {
                Text(
                    "Need assistance with playback, offline downloads, or your uploaded tracks?\n\n" +
                        "• Offline songs are saved to your device storage and playable without an internet connection.\n" +
                        "• You can clear temporary cached audio and artwork anytime under Download Preferences.\n" +
                        "• Vishify UG • Version 1.0"
                )
            },
            confirmButton = {
                TextButton(onClick = { showHelpSupportDialog = false }) {
                    Text("Close", color = MintAccent)
                }
            }
        )
    }
}

@Composable
private fun ProfileOverviewSection(
    userProfile: UserProfile?,
    playlistsCount: Int,
    likedCount: Int,
    downloadsCount: Int,
    uploadsCount: Int,
    settings: UserSettings,
    storageStats: StorageStats,
    equalizerState: EqualizerUiState,
    sleepTimerDurationMinutes: Int?,
    sleepTimerRemainingMs: Long?,
    bottomContentPadding: Dp,
    onStartSleepTimer: (Int) -> Unit,
    onCancelSleepTimer: () -> Unit,
    onRefreshStorage: () -> Unit,
    onEditDisplayName: () -> Unit,
    onSetStreamingQuality: (String) -> Unit,
    onSetHighQualityAudio: (Boolean) -> Unit,
    onSetGaplessPlayback: (Boolean) -> Unit,
    onSetAutoplay: (Boolean) -> Unit,
    onSetWifiOnly: (Boolean) -> Unit,
    onSetExplicitFilter: (Boolean) -> Unit,
    onSetDarkModeEnabled: (Boolean) -> Unit,
    authRememberPreferences: AuthRememberPreferences,
    onSetRememberMe: (Boolean) -> Unit,
    onSetCrossfadeDurationSec: (Int) -> Unit,
    onOpenEqualizer: () -> Unit,
    onClearCache: () -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenPrivacySecurity: () -> Unit,
    onOpenHelpSupport: () -> Unit,
    adminAccess: AdminRoleAccess,
    developerSession: DeveloperSessionState,
    onOpenDeveloperTools: () -> Unit,
    onSignOut: () -> Unit
) {
    LaunchedEffect(Unit) {
        onRefreshStorage()
    }

    val qualityOptions = listOf("Standard (128 kbps)", "High (320 kbps)", "Lossless")
    val crossfadeOptions = listOf(0, 2, 3, 5, 8)
    val memberSinceText = remember(userProfile?.createdAt) {
        val date = userProfile?.createdAt?.toDate()
        if (date != null) {
            java.text.SimpleDateFormat("MMM yyyy", java.util.Locale.getDefault()).format(date)
        } else {
            "Active Member"
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = bottomContentPadding),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Account Information & 2. Personal Profile Editing
        item {
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("card_profile_identity"),
                cornerRadius = 22.dp
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Text(
                        text = "Account Information",
                        style = MaterialTheme.typography.labelLarge,
                        color = MintAccent
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(64.dp)
                                .clip(CircleShape)
                                .background(PurpleAccent.copy(alpha = 0.2f))
                                .border(1.5.dp, MintAccent, CircleShape)
                                .testTag("iv_profile_avatar"),
                            contentAlignment = Alignment.Center
                        ) {
                            AvatarArtwork(
                                avatarUrl = userProfile?.avatarUrl,
                                contentDescription = "Profile avatar",
                                iconSize = 34.dp
                            )
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = userProfile?.displayName ?: "Vishify Listener",
                                style = MaterialTheme.typography.headlineMedium,
                                color = TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.testTag("tv_profile_username")
                            )
                            Text(
                                text = userProfile?.email?.ifBlank { "Google Account Connected" } ?: "Google Account Connected",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.testTag("tv_profile_email")
                            )
                        }
                        IconButton(
                            onClick = onEditDisplayName,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("btn_edit_profile_name")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Edit,
                                contentDescription = "Edit personal profile",
                                tint = MintAccent
                            )
                        }
                    }

                    Spacer(Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            color = PurpleAccent.copy(alpha = 0.16f),
                            shape = CircleShape,
                            border = BorderStroke(1.dp, PurpleAccent.copy(alpha = 0.5f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.VerifiedUser,
                                    contentDescription = null,
                                    tint = PurpleAccent,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "Listener Account",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextPrimary
                                )
                            }
                        }

                        Surface(
                            color = BgSecondary.copy(alpha = 0.7f),
                            shape = CircleShape,
                            border = BorderStroke(1.dp, GlassStroke)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CalendarMonth,
                                    contentDescription = null,
                                    tint = TextSecondary,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "Joined $memberSinceText",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(14.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        StatBadge("$playlistsCount", "Playlists", Modifier.testTag("tv_stat_playlists"))
                        StatBadge("$likedCount", "Liked", Modifier.testTag("tv_stat_liked"))
                        StatBadge("$downloadsCount", "Offline", Modifier.testTag("tv_stat_downloads"))
                        StatBadge("$uploadsCount", "Uploads", Modifier.testTag("tv_stat_uploads"))
                    }

                    Spacer(Modifier.height(14.dp))

                    OutlinedButton(
                        onClick = onEditDisplayName,
                        shape = CircleShape,
                        border = BorderStroke(1.dp, GlassStroke),
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                    ) {
                        Icon(Icons.Rounded.Edit, contentDescription = null, tint = MintAccent, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Edit Personal Profile", color = TextPrimary)
                    }
                }
            }
        }

        // 3. Listening Preferences
        item {
            GlassCard(cornerRadius = 20.dp) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Listening Preferences", style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                    SettingToggleRow("Autoplay next tracks", settings.autoplay, onSetAutoplay)
                    SettingToggleRow("Explicit content filter", settings.explicitContentFilter, onSetExplicitFilter)

                    val isTimerActive = (sleepTimerRemainingMs ?: 0L) > 0L
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Sleep Timer", style = MaterialTheme.typography.labelLarge, color = TextSecondary)
                        Text(
                            text = if (isTimerActive) {
                                SleepTimerPresets.formatCountdown(sleepTimerRemainingMs ?: 0L)
                            } else {
                                "Off"
                            },
                            style = MaterialTheme.typography.labelLarge,
                            color = if (isTimerActive) MintAccent else TextMuted,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item {
                            FilterChip(
                                selected = !isTimerActive,
                                onClick = onCancelSleepTimer,
                                label = { Text("Off") },
                                shape = CircleShape,
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = GlassStroke,
                                    selectedLabelColor = TextPrimary,
                                    containerColor = BgSecondary,
                                    labelColor = TextSecondary
                                )
                            )
                        }
                        items(SleepTimerPresets.DEFAULT_MINUTES, key = { "profile_timer_$it" }) { min ->
                            val selected = isTimerActive && sleepTimerDurationMinutes == min
                            FilterChip(
                                selected = selected,
                                onClick = { onStartSleepTimer(min) },
                                label = { Text("${min}m") },
                                shape = CircleShape,
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MintAccent,
                                    selectedLabelColor = OnMint,
                                    containerColor = BgSecondary,
                                    labelColor = TextSecondary
                                ),
                                modifier = Modifier.testTag("profile_sleep_timer_$min")
                            )
                        }
                    }
                }
            }
        }

        // 4. Audio Quality Settings
        item {
            GlassCard(cornerRadius = 20.dp) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Audio Quality Settings", style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                    Text("Streaming Quality", style = MaterialTheme.typography.labelLarge, color = TextSecondary)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(qualityOptions, key = { it }) { q ->
                            val selected = q == settings.streamingQuality
                            FilterChip(
                                selected = selected,
                                onClick = { onSetStreamingQuality(q) },
                                label = { Text(q) },
                                shape = CircleShape,
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MintAccent,
                                    selectedLabelColor = OnMint,
                                    containerColor = BgSecondary,
                                    labelColor = TextSecondary
                                )
                            )
                        }
                    }
                    SettingToggleRow("High-quality audio", settings.highQualityAudio, onSetHighQualityAudio)
                    OutlinedButton(
                        onClick = onOpenEqualizer,
                        shape = CircleShape,
                        border = BorderStroke(1.dp, MintAccent),
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("profile_open_equalizer_button")
                    ) {
                        Icon(Icons.Rounded.Equalizer, contentDescription = null, tint = MintAccent, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (equalizerState.enabled) {
                                "Audio Equalizer (${equalizerState.preset.displayName})"
                            } else {
                                "Audio Equalizer & Bass Boost"
                            },
                            color = MintAccent,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }

        // 5. Download Preferences
        item {
            GlassCard(cornerRadius = 20.dp) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Download Preferences", style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                    SettingToggleRow("Wi-Fi only streaming & downloads", settings.wifiOnly, onSetWifiOnly)
                    Row(verticalAlignment = Alignment.Top) {
                        Icon(Icons.Rounded.Storage, contentDescription = null, tint = PurpleAccent)
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text("Offline & Cached Storage", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                            Text(
                                "Offline Songs: ${formatBytes(storageStats.downloadsBytes)} • Cached Audio: ${formatBytes(storageStats.audioCacheBytes)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary
                            )
                            Text(
                                "Total App Cache: ${formatBytes(storageStats.cacheBytes)} • Free Space: ${formatBytes(storageStats.availableBytes)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextMuted
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = onClearCache,
                        shape = CircleShape,
                        border = BorderStroke(1.dp, MintAccent),
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                    ) {
                        Icon(Icons.Rounded.CleaningServices, contentDescription = null, tint = MintAccent, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Clear Temporary Cache", color = MintAccent)
                    }
                }
            }
        }

        // 6. Playback Settings
        item {
            GlassCard(cornerRadius = 20.dp) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Playback Settings", style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                    SettingToggleRow("Gapless playback", settings.gaplessPlayback, onSetGaplessPlayback)
                    Text("Cross-Fade Between Tracks", style = MaterialTheme.typography.labelLarge, color = TextSecondary)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(crossfadeOptions, key = { it }) { sec ->
                            val selected = settings.crossfadeDurationSec == sec
                            FilterChip(
                                selected = selected,
                                onClick = { onSetCrossfadeDurationSec(sec) },
                                label = { Text(if (sec == 0) "Off" else "${sec}s") },
                                shape = CircleShape,
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = PurpleAccent,
                                    selectedLabelColor = OnPurple,
                                    containerColor = BgSecondary,
                                    labelColor = TextSecondary
                                )
                            )
                        }
                    }
                }
            }
        }

        // 7. Appearance Settings
        item {
            GlassCard(cornerRadius = 20.dp) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Appearance Settings", style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f).padding(end = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(PurpleAccent.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (settings.darkModeEnabled) Icons.Rounded.DarkMode else Icons.Rounded.LightMode,
                                    contentDescription = if (settings.darkModeEnabled) "Dark mode enabled" else "Light mode enabled",
                                    tint = PurpleAccent,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Column {
                                Text("App Theme", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                                Text(
                                    text = if (settings.darkModeEnabled) "Dark glass theme active" else "Light theme active",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                        }
                        Switch(
                            checked = settings.darkModeEnabled,
                            onCheckedChange = onSetDarkModeEnabled,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = OnMint,
                                checkedTrackColor = MintAccent,
                                uncheckedThumbColor = TextSecondary,
                                uncheckedTrackColor = BgSecondary
                            ),
                            modifier = Modifier.testTag("setting_dark_mode_toggle")
                        )
                    }
                }
            }
        }

        // 8. Privacy and Account Security & 9. Help and Support
        item {
            GlassCard(cornerRadius = 20.dp) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Notifications, Security & Support", style = MaterialTheme.typography.titleLarge, color = TextPrimary)

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .padding(horizontal = 4.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f).padding(end = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = null,
                                tint = if (authRememberPreferences.rememberMe) MintAccent else TextSecondary
                            )
                            Column {
                                Text("Keep me signed in", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                                Text(
                                    text = if (authRememberPreferences.rememberMe) {
                                        "Remember Me enabled for next launch"
                                    } else {
                                        "Require sign-in on next app launch"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                        }
                        Switch(
                            checked = authRememberPreferences.rememberMe,
                            onCheckedChange = onSetRememberMe,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = OnMint,
                                checkedTrackColor = MintAccent,
                                uncheckedThumbColor = TextSecondary,
                                uncheckedTrackColor = BgSecondary
                            ),
                            modifier = Modifier.testTag("setting_remember_me_toggle")
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(onClick = onOpenNotifications)
                            .padding(horizontal = 4.dp, vertical = 10.dp)
                            .testTag("profile_notifications_row"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.Notifications, contentDescription = null, tint = MintAccent)
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Notification Preferences", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                            Text("Manage alerts & release updates", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(onClick = onOpenPrivacySecurity)
                            .padding(horizontal = 4.dp, vertical = 10.dp)
                            .testTag("profile_privacy_security_row"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.Security, contentDescription = null, tint = PurpleAccent)
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Privacy & Account Security", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                            Text("Data protection & account access", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(onClick = onOpenHelpSupport)
                            .padding(horizontal = 4.dp, vertical = 10.dp)
                            .testTag("profile_help_support_row"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.HelpOutline, contentDescription = null, tint = TextSecondary)
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Help & Support", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                            Text("Offline playback help & app info", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(onClick = onOpenDeveloperTools)
                            .padding(horizontal = 4.dp, vertical = 10.dp)
                            .testTag("profile_developer_tools_row"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.Code, contentDescription = null, tint = MintAccent)
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Super Admin Dashboard", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                            Text(
                                text = if (developerSession.isSessionValid()) {
                                    "Super Admin Unlocked (Full Access)"
                                } else {
                                    "Enter Master Passcode to unlock complete administration"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (developerSession.isSessionValid()) MintAccent else TextSecondary
                            )
                        }
                    }

                    Text("Vishify UG • Version 1.0", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                }
            }
        }

        // Sign Out
        item {
            Button(
                onClick = onSignOut,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(containerColor = ErrorAccent, contentColor = OnErrorAccent),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("btn_profile_auth_action")
            ) {
                Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Sign Out", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun UploadStudioSection(
    defaultArtistName: String,
    genres: List<Genre>,
    uploadProgress: UploadProgressState,
    isAdminUploadMode: Boolean = false,
    bottomContentPadding: Dp = 24.dp,
    onExtractAudioMetadata: suspend (Uri) -> ExtractedAudioMetadata,
    onImportLyricsUri: (Uri, (String) -> Unit) -> Unit,
    onResetStagedUpload: () -> Unit,
    onUploadTrack: (
        title: String,
        artistName: String,
        genre: String,
        audioUri: Uri?,
        remoteAudioUrl: String?,
        coverUri: Uri?,
        lyrics: String?,
        isPublic: Boolean,
        isInstrumental: Boolean,
        album: String?,
        releaseDate: String?,
        trackNumber: Int?,
        description: String?,
        explicitContent: Boolean,
        audioQuality: String?,
        onDone: (Boolean) -> Unit
    ) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var title by remember { mutableStateOf("") }
    var artistName by remember { mutableStateOf(defaultArtistName) }
    var album by remember { mutableStateOf("") }
    var releaseDate by remember { mutableStateOf("") }
    var trackNumberText by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    val qualityOptions = remember { listOf("Standard (128 kbps)", "High (320 kbps)", "Lossless") }
    var audioQuality by remember { mutableStateOf(qualityOptions[1]) }
    val availableGenres = remember(genres) {
        val defaults = listOf("Afrobeat", "Gospel", "Hip-hop", "Kadongo Kamu", "Dancehall", "RnB")
        (defaults + genres.map { it.name }).distinctBy { it.lowercase() }
    }
    var selectedGenre by remember { mutableStateOf(availableGenres.first()) }
    var audioUri by remember { mutableStateOf<Uri?>(null) }
    var selectedAudioFileName by remember { mutableStateOf<String?>(null) }
    var selectedAudioFileSize by remember { mutableLongStateOf(0L) }
    var remoteAudioUrl by remember { mutableStateOf("") }
    var coverUri by remember { mutableStateOf<Uri?>(null) }
    var lyrics by remember { mutableStateOf("") }
    var isPublic by remember { mutableStateOf(true) }
    var isInstrumental by remember { mutableStateOf(false) }
    var explicitContent by remember { mutableStateOf(false) }
    var validationError by remember { mutableStateOf<String?>(null) }

    val isUploading = uploadProgress.isUploading

    val audioPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            audioUri = uri
            validationError = null
            scope.launch {
                val (fileName, fileSize) = withContext(Dispatchers.IO) {
                    var resolvedName: String? = null
                    var resolvedSize = 0L
                    runCatching {
                        context.contentResolver.query(
                            uri,
                            arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                            null,
                            null,
                            null
                        )?.use { cursor ->
                            if (cursor.moveToFirst()) {
                                val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                                val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                                if (nameIdx >= 0) resolvedName = cursor.getString(nameIdx)
                                if (sizeIdx >= 0) resolvedSize = cursor.getLong(sizeIdx)
                            }
                        }
                    }
                    (resolvedName ?: uri.lastPathSegment ?: "audio_track") to resolvedSize
                }
                selectedAudioFileName = fileName
                selectedAudioFileSize = fileSize

                val extracted = runCatching { onExtractAudioMetadata(uri) }.getOrNull()
                if (extracted != null) {
                    if (title.isBlank()) {
                        title = extracted.title
                            ?: fileName.substringBeforeLast('.').replace('_', ' ').trim().take(120)
                    }
                    if (artistName.isBlank() && !extracted.artistName.isNullOrBlank()) {
                        artistName = extracted.artistName
                    }
                    if (album.isBlank() && !extracted.album.isNullOrBlank()) {
                        album = extracted.album
                    }
                    if (releaseDate.isBlank() && !extracted.releaseDate.isNullOrBlank()) {
                        releaseDate = extracted.releaseDate
                    }
                    if (trackNumberText.isBlank() && extracted.trackNumber != null) {
                        trackNumberText = extracted.trackNumber.toString()
                    }
                    extracted.genre?.let { metaGenre ->
                        availableGenres.firstOrNull { it.equals(metaGenre, ignoreCase = true) }?.let {
                            selectedGenre = it
                        }
                    }
                } else if (title.isBlank()) {
                    val baseTitle = fileName.substringBeforeLast('.').replace('_', ' ').trim()
                    if (baseTitle.isNotEmpty()) {
                        title = baseTitle.take(120)
                    }
                }
            }
        }
    }

    // Zero-permission Android Photo Picker per Google Play Policy
    val coverPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) coverUri = uri
    }

    val lyricsPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onImportLyricsUri(uri) { imported -> lyrics = imported }
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("upload_studio_screen"),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = bottomContentPadding),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            GlassCard(cornerRadius = 22.dp) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text("Create / Upload Studio", style = MaterialTheme.typography.headlineMedium, color = TextPrimary)
                    Text(
                        if (isPublic) {
                            "Public tracks upload audio & JPG/PNG/WebP artwork to Cloudinary and publish metadata to Firestore • MP3, WAV, M4A, OGG, FLAC (max 50 MB)"
                        } else {
                            "Private tracks stay in your protected account storage and are never published to public Cloudinary URLs • max 50 MB"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(
                            onClick = {
                                audioPicker.launch(arrayOf("audio/mpeg", "audio/wav", "audio/mp4", "audio/x-m4a", "audio/*"))
                            },
                            enabled = !isUploading,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, if (audioUri != null) MintAccent else GlassStroke),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("upload_select_audio_button")
                        ) {
                            Icon(Icons.Rounded.AudioFile, null, tint = MintAccent)
                            Spacer(Modifier.width(6.dp))
                            Text(
                                if (audioUri != null) "Audio Selected" else "Select Audio",
                                color = TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        OutlinedButton(
                            onClick = {
                                coverPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            },
                            enabled = !isUploading,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, if (coverUri != null) PurpleAccent else GlassStroke),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("upload_select_cover_button")
                        ) {
                            Icon(Icons.Rounded.Image, null, tint = PurpleAccent)
                            Spacer(Modifier.width(6.dp))
                            Text(
                                if (coverUri != null) "Cover Selected" else "Cover Artwork",
                                color = TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    val appName = remember(context) { TrackFileNaming.resolveAppName(context) }
                    val brandedUploadFileName = remember(appName, title, artistName, selectedAudioFileName) {
                        val rawName = selectedAudioFileName
                        if (rawName.isNullOrBlank()) {
                            null
                        } else {
                            val ext = rawName.substringAfterLast('.', "mp3")
                            TrackFileNaming.buildBrandedAudioFileName(
                                appName = appName,
                                title = title.ifBlank { null },
                                artistName = artistName.ifBlank { null },
                                extension = ext,
                                fallbackFileName = rawName
                            )
                        }
                    }

                    if (audioUri != null && !selectedAudioFileName.isNullOrBlank() && brandedUploadFileName != null) {
                        Surface(
                            color = BgSecondary.copy(alpha = 0.75f),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, MintAccent.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("upload_selected_audio_info")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.AudioFile, contentDescription = null, tint = MintAccent, modifier = Modifier.size(20.dp))
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = brandedUploadFileName,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.testTag("upload_branded_filename_preview")
                                    )
                                    val sizeLabel = if (selectedAudioFileSize > 0L) " • ${formatBytes(selectedAudioFileSize)}" else ""
                                    Text(
                                        text = "App name added • Source: $selectedAudioFileName$sizeLabel",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MintAccent,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (!isUploading) {
                                    IconButton(
                                        onClick = {
                                            audioUri = null
                                            selectedAudioFileName = null
                                            selectedAudioFileSize = 0L
                                        },
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Icon(Icons.Rounded.Clear, contentDescription = "Clear selected audio", tint = TextSecondary)
                                    }
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("upload_cover_preview_row"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        TrackArtwork(
                            coverUrl = coverUri?.toString(),
                            contentDescription = if (coverUri != null) "Selected cover preview" else "Vishify UG app icon cover preview",
                            modifier = Modifier.size(64.dp),
                            cornerRadius = 12.dp
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (coverUri != null) {
                                    "Custom Cover Artwork Ready"
                                } else {
                                    "Cover: $appName App Icon"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (coverUri != null) MintAccent else TextPrimary,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = if (coverUri != null) {
                                    "Tap clear to revert to the app icon cover."
                                } else {
                                    "Default cover uses the app icon automatically."
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary
                            )
                        }
                        if (coverUri != null && !isUploading) {
                            IconButton(
                                onClick = { coverUri = null },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("upload_reset_cover_to_app_icon_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Clear,
                                    contentDescription = "Use app icon cover",
                                    tint = TextSecondary
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = remoteAudioUrl,
                        onValueChange = { remoteAudioUrl = it },
                        enabled = !isUploading,
                        label = { Text("Or HTTPS Audio Stream URL (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        enabled = !isUploading,
                        label = { Text("Song Title *") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("upload_title_input")
                    )

                    OutlinedTextField(
                        value = artistName,
                        onValueChange = { artistName = it },
                        enabled = !isUploading,
                        label = { Text("Artist Name *") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("upload_artist_input")
                    )

                    OutlinedTextField(
                        value = album,
                        onValueChange = { album = it },
                        enabled = !isUploading,
                        label = { Text("Album / Single (optional)") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("upload_album_input")
                    )

                    Text("Select Genre", style = MaterialTheme.typography.labelLarge, color = TextSecondary)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(availableGenres, key = { it }) { genre ->
                            val selected = genre.equals(selectedGenre, ignoreCase = true)
                            FilterChip(
                                selected = selected,
                                onClick = { if (!isUploading) selectedGenre = genre },
                                label = { Text(genre) },
                                shape = CircleShape,
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MintAccent,
                                    selectedLabelColor = OnMint,
                                    containerColor = BgSecondary,
                                    labelColor = TextSecondary
                                )
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = releaseDate,
                            onValueChange = { releaseDate = it },
                            enabled = !isUploading,
                            label = { Text("Release Date (YYYY-MM-DD)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = trackNumberText,
                            onValueChange = { trackNumberText = it.filter { ch -> ch.isDigit() }.take(3) },
                            enabled = !isUploading,
                            label = { Text("Track #") },
                            singleLine = true,
                            modifier = Modifier.width(96.dp)
                        )
                    }

                    OutlinedTextField(
                        value = description,
                        onValueChange = { description = it },
                        enabled = !isUploading,
                        label = { Text("Track Description / Credits (optional)") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Text("Audio Quality", style = MaterialTheme.typography.labelLarge, color = TextSecondary)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(qualityOptions, key = { "uq_$it" }) { q ->
                            FilterChip(
                                selected = q == audioQuality,
                                onClick = { if (!isUploading) audioQuality = q },
                                label = { Text(q) },
                                shape = CircleShape,
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = PurpleAccent,
                                    selectedLabelColor = OnPurple,
                                    containerColor = BgSecondary,
                                    labelColor = TextSecondary
                                )
                            )
                        }
                    }

                    SettingToggleRow(
                        label = when {
                            !isPublic -> "Private (Only visible to you)"
                            isAdminUploadMode -> "Public (Publishes directly to catalogue)"
                            else -> "Public (Eligible after moderation)"
                        },
                        checked = isPublic,
                        onCheckedChange = { if (!isUploading) isPublic = it }
                    )

                    SettingToggleRow(
                        label = "Explicit Content",
                        checked = explicitContent,
                        onCheckedChange = { if (!isUploading) explicitContent = it }
                    )

                    SettingToggleRow(
                        label = "Instrumental (No lyrics)",
                        checked = isInstrumental,
                        onCheckedChange = { if (!isUploading) isInstrumental = it }
                    )

                    if (!isInstrumental) {
                        OutlinedButton(
                            onClick = { lyricsPicker.launch(arrayOf("text/*", "application/octet-stream", "*/*")) },
                            enabled = !isUploading,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, GlassStroke),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("upload_import_lyrics_button")
                        ) {
                            Icon(Icons.Rounded.UploadFile, null, tint = MintAccent, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Import .LRC / .TXT Lyrics File", color = TextPrimary)
                        }

                        OutlinedTextField(
                            value = lyrics,
                            onValueChange = { lyrics = it },
                            enabled = !isUploading,
                            label = { Text("Lyrics (plain text or [mm:ss] timestamped)") },
                            minLines = 3,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    if (!validationError.isNullOrBlank()) {
                        Text(validationError!!, style = MaterialTheme.typography.bodyMedium, color = ErrorAccent)
                    }

                    if (uploadProgress.failedStage != null && !uploadProgress.errorMessage.isNullOrBlank()) {
                        Surface(
                            color = ErrorAccent.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, ErrorAccent.copy(alpha = 0.6f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = "Failed at ${uploadProgress.failedStage.label}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = ErrorAccent,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(uploadProgress.errorMessage, style = MaterialTheme.typography.bodySmall, color = TextPrimary)
                                if (uploadProgress.hasPreservedAudio || uploadProgress.hasPreservedCover) {
                                    Text(
                                        text = buildString {
                                            append("Safe retry ready: ")
                                            if (uploadProgress.hasPreservedAudio) append("Audio preserved")
                                            if (uploadProgress.hasPreservedAudio && uploadProgress.hasPreservedCover) append(" • ")
                                            if (uploadProgress.hasPreservedCover) append("Cover preserved")
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MintAccent
                                    )
                                }
                                TextButton(onClick = onResetStagedUpload) {
                                    Text("Reset Staged Media", color = TextSecondary)
                                }
                            }
                        }
                    }

                    if (isUploading) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("upload_progress_container"),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            LinearProgressIndicator(
                                progress = { uploadProgress.progress.coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth(),
                                color = MintAccent,
                                trackColor = GlassStroke
                            )
                            Text(
                                text = "${uploadProgress.stage.label}: ${uploadProgress.statusText.ifBlank { "Uploading..." }}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MintAccent
                            )
                        }
                    }

                    Button(
                        onClick = {
                            if (title.isBlank() || artistName.isBlank()) {
                                validationError = "Please enter both a song title and artist name."
                                return@Button
                            }
                            if (audioUri == null && remoteAudioUrl.isBlank()) {
                                validationError = "Please select an MP3/WAV/M4A file or enter an HTTPS audio URL."
                                return@Button
                            }
                            validationError = null
                            onUploadTrack(
                                title,
                                artistName,
                                selectedGenre,
                                audioUri,
                                remoteAudioUrl.takeIf { it.isNotBlank() },
                                coverUri,
                                lyrics.takeIf { it.isNotBlank() },
                                isPublic,
                                isInstrumental,
                                album.takeIf { it.isNotBlank() },
                                releaseDate.takeIf { it.isNotBlank() },
                                trackNumberText.toIntOrNull(),
                                description.takeIf { it.isNotBlank() },
                                explicitContent,
                                audioQuality
                            ) { success ->
                                if (success) {
                                    title = ""
                                    album = ""
                                    releaseDate = ""
                                    trackNumberText = ""
                                    description = ""
                                    audioUri = null
                                    selectedAudioFileName = null
                                    selectedAudioFileSize = 0L
                                    remoteAudioUrl = ""
                                    coverUri = null
                                    lyrics = ""
                                    explicitContent = false
                                }
                            }
                        },
                        enabled = !isUploading,
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(containerColor = MintAccent, contentColor = OnMint),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("upload_track_submit_button")
                    ) {
                        if (isUploading) {
                            CircularProgressIndicator(color = OnMint, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("${(uploadProgress.progress * 100).toInt()}% Uploading...", fontWeight = FontWeight.Bold)
                        } else {
                            Icon(Icons.Rounded.CloudUpload, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (uploadProgress.hasPreservedAudio) "Retry Submission" else "Upload Track",
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatBadge(value: String, label: String, modifier: Modifier = Modifier) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = modifier) {
        Text(value, style = MaterialTheme.typography.headlineMedium, color = MintAccent, fontWeight = FontWeight.Bold)
        Text(label, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
    }
}

@Composable
private fun SettingToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = TextPrimary,
            modifier = Modifier.weight(1f).padding(end = 12.dp)
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = OnMint,
                checkedTrackColor = MintAccent,
                uncheckedThumbColor = TextSecondary,
                uncheckedTrackColor = BgSecondary
            )
        )
    }
}
