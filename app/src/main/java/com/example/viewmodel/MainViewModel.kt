package com.example.viewmodel

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import android.app.Activity
import com.example.data.idmanagement.CatalogueAuditSnapshot
import org.json.JSONObject
import com.example.ads.AdMobRewardedManager
import com.example.ads.RewardedAdState
import com.example.ads.RewardedDownloadExecution
import com.example.ads.RewardedDownloadManager
import com.example.auth.persistRememberPreferenceAsync
import com.example.data.bulkimport.BulkArtistRow
import com.example.data.bulkimport.BulkImportState
import com.example.data.bulkimport.BulkRowOutcome
import com.example.data.bulkimport.BulkRowStatus
import com.example.data.bulkimport.BulkSongRow
import com.example.data.local.AuthRememberPreferences
import com.example.data.local.DownloadStatus
import com.example.data.local.DownloadedTrackEntity
import com.example.data.local.FloatingBubblePreferences
import com.example.data.export.AiImportApplyResult
import com.example.data.export.AiImportRowPreview
import com.example.data.export.CatalogueExportEngine
import com.example.data.export.ExportHistoryEntry
import com.example.data.local.SettingsDataStore
import com.example.data.recommendation.ListeningHabitAnalyzer
import com.example.data.recommendation.SuggestedForYouState
import com.example.data.model.ActivityLog
import com.example.data.model.AdminMember
import com.example.data.model.AdminNotificationLog
import com.example.data.model.AdminRoleAccess
import com.example.data.model.AnalyticsSummary
import com.example.data.model.Announcement
import com.example.data.model.Artist
import com.example.data.model.EqualizerPreset
import com.example.data.model.FavoriteLocalTrack
import com.example.data.model.Genre
import com.example.data.model.LikedTrack
import com.example.data.model.ListeningHistoryEntry
import com.example.data.model.MissingSongRequest
import com.example.data.model.MissingSongRequestStatus
import com.example.data.model.MusicTrack
import com.example.data.model.PlatformConfig
import com.example.data.model.Playlist
import com.example.data.model.RecentSearch
import com.example.data.model.Report
import com.example.data.model.StagedUploadState
import com.example.data.model.Track
import com.example.data.model.TrackStatus
import com.example.data.model.UiState
import com.example.data.model.UploadStage
import com.example.data.model.UserNotification
import com.example.data.model.UserProfile
import com.example.data.model.UserSettings
import com.example.data.repository.AdminRepository
import com.example.data.repository.CatalogueRepository
import com.example.data.repository.DeveloperSecurityRepository
import com.example.data.repository.DeveloperSessionState
import com.example.data.repository.DownloadBannerStage
import com.example.data.repository.DownloadBannerState
import com.example.data.repository.DownloadRepository
import com.example.data.repository.ExtractedAudioMetadata
import com.example.data.repository.LocalTrackSyncRepository
import com.example.data.repository.MusicTrackRepository
import com.example.data.repository.PhoneDownloadResult
import com.example.data.repository.StorageStats
import com.example.notifications.VishifyPushManager
import com.example.player.EqualizerUiState
import com.example.player.PlaybackController
import com.example.player.PlaybackState
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import com.example.data.idmanagement.CatalogueAuditRow
import com.example.data.idmanagement.CatalogueAuditState
import com.example.data.idmanagement.DeletedRecordEntry
import com.example.data.idmanagement.IdEntityType
import com.example.data.idmanagement.LegacyMigrationReport
import com.example.data.idmanagement.LyricsApprovalMode
import com.example.data.idmanagement.LyricsImportBatch
import com.example.data.idmanagement.LyricsRecord
import com.example.data.idmanagement.LyricsStatus
import com.example.data.idmanagement.LyricsVersionEntry
import com.example.data.idmanagement.MediaAssetRecord
import com.example.data.lyrics.LyricsImportCandidate
import com.example.data.lyrics.LyricsManagementUtils
import com.example.data.repository.AdminIdAndLyricsRepository
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AdminDashboardData(
    val tracks: List<Track> = emptyList(),
    val musicTracks: List<MusicTrack> = emptyList(),
    val artists: List<Artist> = emptyList(),
    val playlists: List<Playlist> = emptyList(),
    val genres: List<Genre> = emptyList(),
    val users: List<UserProfile> = emptyList(),
    val reports: List<Report> = emptyList(),
    val announcements: List<Announcement> = emptyList(),
    val admins: List<AdminMember> = emptyList(),
    val activityLogs: List<ActivityLog> = emptyList(),
    val notificationLogs: List<AdminNotificationLog> = emptyList(),
    val analyticsSummary: AnalyticsSummary = AnalyticsSummary(),
    val platformConfig: PlatformConfig = PlatformConfig(),
    val mediaAuditResults: Map<String, String> = emptyMap(),
    val missingSongRequests: List<MissingSongRequest> = emptyList(),
    val mediaAssets: List<MediaAssetRecord> = emptyList(),
    val lyricsRecords: List<LyricsRecord> = emptyList(),
    val lyricsBatches: List<LyricsImportBatch> = emptyList(),
    val deletedRecords: List<DeletedRecordEntry> = emptyList(),
    val exportHistory: List<ExportHistoryEntry> = emptyList()
)

data class UploadProgressState(
    val isUploading: Boolean = false,
    val progress: Float = 0f,
    val statusText: String = "",
    val stage: UploadStage = UploadStage.IDLE,
    val failedStage: UploadStage? = null,
    val errorMessage: String? = null,
    val hasPreservedAudio: Boolean = false,
    val hasPreservedCover: Boolean = false
)

data class LocalSyncProgressState(
    val isSyncing: Boolean = false,
    val progress: Float = 0f,
    val statusText: String = "",
    val completedCount: Int = 0,
    val totalCount: Int = 0
)

class MainViewModel(
    private val appContext: Context,
    private val firestore: FirebaseFirestore,
    private val catalogueRepository: CatalogueRepository,
    private val musicTrackRepository: MusicTrackRepository,
    private val adminRepository: AdminRepository,
    private val downloadRepository: DownloadRepository,
    private val settingsDataStore: SettingsDataStore,
    val playbackController: PlaybackController,
    val currentUserId: String,
    initialDisplayName: String,
    private val initialEmail: String,
    initialAvatarUrl: String?,
    private val developerSecurityRepository: DeveloperSecurityRepository = DeveloperSecurityRepository(firestore),
    private val localTrackSyncRepository: LocalTrackSyncRepository = LocalTrackSyncRepository(firestore, appContext),
    private val adMobRewardedManager: AdMobRewardedManager = AdMobRewardedManager.getInstance(appContext, settingsDataStore)
) : ViewModel() {

    val rewardedAdState: StateFlow<RewardedAdState> = adMobRewardedManager.adState

    val idAndLyricsRepo: AdminIdAndLyricsRepository = AdminIdAndLyricsRepository(
        db = firestore,
        auth = Firebase.auth,
        hasUnlockedSession = { developerSession.value.isSessionValid() }
    )

    val rewardedDownloadCredits: StateFlow<Int> = adMobRewardedManager.rewardedDownloadManager.creditsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    private val _adminAccess = MutableStateFlow(AdminRoleAccess())
    val adminAccess: StateFlow<AdminRoleAccess> = _adminAccess.asStateFlow()

    val isAdmin: StateFlow<Boolean> = _adminAccess
        .map { it.isAdmin }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    val developerSession: StateFlow<DeveloperSessionState> = developerSecurityRepository.sessionState

    private val _mediaAuditResults = MutableStateFlow<Map<String, String>>(emptyMap())

    private val _storageStats = MutableStateFlow(StorageStats(0L, 0L, 0L, 0L))
    val storageStats: StateFlow<StorageStats> = _storageStats.asStateFlow()

    private val _snackbarEvents = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val snackbarEvents: SharedFlow<String> = _snackbarEvents.asSharedFlow()

    private val _selectedGenre = MutableStateFlow("All")
    val selectedGenre: StateFlow<String> = _selectedGenre.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _isRefreshingCatalogue = MutableStateFlow(false)
    val isRefreshingCatalogue: StateFlow<Boolean> = _isRefreshingCatalogue.asStateFlow()

    private val _stagedUploadState = MutableStateFlow(StagedUploadState())
    val stagedUploadState: StateFlow<StagedUploadState> = _stagedUploadState.asStateFlow()

    private val _uploadProgress = MutableStateFlow(UploadProgressState())
    val uploadProgress: StateFlow<UploadProgressState> = _uploadProgress.asStateFlow()

    private val _localSyncProgress = MutableStateFlow(LocalSyncProgressState())
    val localSyncProgress: StateFlow<LocalSyncProgressState> = _localSyncProgress.asStateFlow()

    private val _fetchedLyricsByTrackId = MutableStateFlow<Map<String, String>>(emptyMap())
    val fetchedLyricsByTrackId: StateFlow<Map<String, String>> = _fetchedLyricsByTrackId.asStateFlow()

    private val _isFetchingLyricsForTrackId = MutableStateFlow<String?>(null)
    val isFetchingLyricsForTrackId: StateFlow<String?> = _isFetchingLyricsForTrackId.asStateFlow()

    private val _refreshedPublicTracks = MutableSharedFlow<List<Track>>(extraBufferCapacity = 4)
    private val _refreshedMusicTracks = MutableSharedFlow<List<MusicTrack>>(extraBufferCapacity = 4)
    private val _refreshedArtists = MutableSharedFlow<List<Artist>>(extraBufferCapacity = 4)
    private val _refreshedGenres = MutableSharedFlow<List<Genre>>(extraBufferCapacity = 4)
    private val _refreshedPublicPlaylists = MutableSharedFlow<List<Playlist>>(extraBufferCapacity = 4)
    private val _refreshedAnnouncements = MutableSharedFlow<List<Announcement>>(extraBufferCapacity = 4)

    val playbackState: StateFlow<PlaybackState> = playbackController.state
    val equalizerState: StateFlow<EqualizerUiState> = playbackController.equalizerState

    val settings: StateFlow<UserSettings> = settingsDataStore.settingsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = UserSettings()
    )

    val authRememberPreferences: StateFlow<AuthRememberPreferences> =
        settingsDataStore.authRememberFlow.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = AuthRememberPreferences()
        )

    val userProfile: StateFlow<UiState<UserProfile?>> =
        catalogueRepository.observeUserProfile(currentUserId).toUiState("userProfile")

    private val _optimisticPlaylistTrackIds = MutableStateFlow<Map<String, List<String>>>(emptyMap())
    private val _optimisticArtistOrderIds = MutableStateFlow<List<String>?>(null)

    val floatingBubblePreferences: StateFlow<FloatingBubblePreferences> =
        settingsDataStore.floatingBubbleFlow.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = FloatingBubblePreferences()
        )

    private val rawPublicPlaylists: Flow<List<Playlist>> =
        merge(
            catalogueRepository.observePublicPlaylists(currentUserId),
            _refreshedPublicPlaylists
        )

    val publicTracks: StateFlow<UiState<List<Track>>> =
        merge(
            catalogueRepository.observePublicTracks(currentUserId),
            _refreshedPublicTracks
        ).toUiState("publicTracks")

    val musicTracks: StateFlow<UiState<List<MusicTrack>>> =
        merge(
            musicTrackRepository.observeApprovedMusicTracks(currentUserId),
            _refreshedMusicTracks
        ).toUiState("musicTracks")

    val userUploads: StateFlow<UiState<List<Track>>> =
        catalogueRepository.observeUserUploads(currentUserId).toUiState("userUploads")

    private val personalArtistOrderIds: StateFlow<List<String>> =
        combine(
            catalogueRepository.observeUserArtistOrder(currentUserId).catch { emit(emptyList()) },
            settingsDataStore.localArtistOrderFlow,
            _optimisticArtistOrderIds
        ) { remoteIds, localIds, optimisticIds ->
            when {
                optimisticIds != null -> optimisticIds
                remoteIds.isNotEmpty() -> remoteIds
                else -> localIds
            }
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyList()
        )

    val artists: StateFlow<UiState<List<Artist>>> =
        combine(
            merge(
                catalogueRepository.observeArtists(currentUserId),
                _refreshedArtists
            ),
            personalArtistOrderIds
        ) { rawArtists, preferredOrder ->
            applyArtistOrderPreference(rawArtists, preferredOrder)
        }.toUiState("artists")

    val genres: StateFlow<UiState<List<Genre>>> =
        merge(
            catalogueRepository.observeGenres(currentUserId),
            _refreshedGenres
        ).toUiState("genres")

    val publicPlaylists: StateFlow<UiState<List<Playlist>>> =
        combine(rawPublicPlaylists, _optimisticPlaylistTrackIds) { list, overrides ->
            applyPlaylistOrderOverrides(list, overrides)
        }.toUiState("publicPlaylists")

    val userPlaylists: StateFlow<UiState<List<Playlist>>> =
        combine(
            catalogueRepository.observeUserPlaylists(currentUserId),
            _optimisticPlaylistTrackIds
        ) { list, overrides ->
            applyPlaylistOrderOverrides(list, overrides)
        }.toUiState("userPlaylists")

    val missingSongRequests: StateFlow<UiState<List<MissingSongRequest>>> =
        catalogueRepository.observeUserMissingSongRequests(currentUserId).toUiState("missingSongRequests")

    val editableUserPlaylists: StateFlow<List<Playlist>> =
        combine(userPlaylists, _adminAccess, developerSession) { playlistsState, access, session ->
            val list = (playlistsState as? UiState.Success)?.data.orEmpty()
            val canActAsAdmin = access.isAdmin && session.isSessionValid()
            list.filter { it.canUserEdit(currentUserId, canActAsAdmin) }
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyList()
        )

    val likedTracks: StateFlow<UiState<List<LikedTrack>>> =
        catalogueRepository.observeLikedTracks(currentUserId).toUiState("likedTracks")

    val favoriteLocalTracks: StateFlow<UiState<List<FavoriteLocalTrack>>> =
        localTrackSyncRepository.observeFavoriteLocalTracks(currentUserId).toUiState("favoriteLocalTracks")

    val recentSearches: StateFlow<UiState<List<RecentSearch>>> =
        catalogueRepository.observeRecentSearches(currentUserId).toUiState("recentSearches")

    val listeningHistory: StateFlow<UiState<List<ListeningHistoryEntry>>> =
        catalogueRepository.observeListeningHistory(currentUserId).toUiState("listeningHistory")

    val notifications: StateFlow<UiState<List<UserNotification>>> =
        catalogueRepository.observeNotifications(currentUserId).toUiState("notifications")

    val announcements: StateFlow<UiState<List<Announcement>>> =
        merge(
            catalogueRepository.observeAnnouncements(currentUserId),
            _refreshedAnnouncements
        ).toUiState("announcements")

    val platformConfig: StateFlow<PlatformConfig> =
        catalogueRepository.observePlatformConfig()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), PlatformConfig())

    val downloads: StateFlow<List<DownloadedTrackEntity>> =
        downloadRepository.allDownloads.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyList()
        )

    val downloadBanner: StateFlow<DownloadBannerState?> = downloadRepository.activeDownloadBanner

    val suggestedForYou: StateFlow<SuggestedForYouState> =
        combine(
            combine(publicTracks, userUploads, downloads) { pubUi, upUi, dlList ->
                val pub = (pubUi as? UiState.Success)?.data.orEmpty()
                val uploads = (upUi as? UiState.Success)?.data.orEmpty()
                val completed = dlList.filter { it.status == DownloadStatus.COMPLETED.name }
                Triple(pub, uploads, completed.map { it.toTrack() } to completed.map { it.trackId }.toSet())
            },
            combine(listeningHistory, likedTracks, recentSearches, selectedGenre) { histUi, likeUi, searchUi, genre ->
                val hist = (histUi as? UiState.Success)?.data.orEmpty()
                val likes = (likeUi as? UiState.Success)?.data.orEmpty()
                val searches = (searchUi as? UiState.Success)?.data.orEmpty()
                Triple(hist, likes, searches to genre)
            }
        ) { catalogueTriple, habitTriple ->
            val (pub, uploads, dlPair) = catalogueTriple
            val (downloadedTracks, downloadedIds) = dlPair
            val (hist, likes, searchAndGenre) = habitTriple
            val (searches, genre) = searchAndGenre
            val approvedUserUploads = uploads.filter { it.isPublishedPublicTrack }
            ListeningHabitAnalyzer.analyze(
                publicTracks = pub,
                userUploads = approvedUserUploads,
                downloadedTracks = downloadedTracks,
                downloadedIds = downloadedIds,
                listeningHistory = hist,
                likedTracks = likes,
                recentSearches = searches,
                currentUserId = currentUserId,
                selectedGenre = genre
            )
        }
            .flowOn(Dispatchers.Default)
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = SuggestedForYouState()
            )

    @OptIn(ExperimentalCoroutinesApi::class)
    val adminDashboardData: StateFlow<UiState<AdminDashboardData>> =
        combine(
            isAdmin,
            developerSession.map { it.isSessionValid() }.distinctUntilChanged()
        ) { admin, unlocked -> admin to unlocked }
            .flatMapLatest { (admin, unlocked) ->
                if (!admin && !unlocked) {
                    flowOf(UiState.Success(AdminDashboardData()))
                } else if (!admin) {
                    val coreCatalogue = combine(
                        publicTracks,
                        userUploads,
                        artists,
                        genres,
                        publicPlaylists,
                        userPlaylists
                    ) { array ->
                        @Suppress("UNCHECKED_CAST")
                        val pubTracks = (array[0] as? UiState.Success<List<Track>>)?.data.orEmpty()
                        @Suppress("UNCHECKED_CAST")
                        val ownUploads = (array[1] as? UiState.Success<List<Track>>)?.data.orEmpty()
                        val mergedTracks = (ownUploads + pubTracks).distinctBy { it.id }
                        @Suppress("UNCHECKED_CAST")
                        val artistList = (array[2] as? UiState.Success<List<Artist>>)?.data.orEmpty()
                        @Suppress("UNCHECKED_CAST")
                        val genreList = (array[3] as? UiState.Success<List<Genre>>)?.data.orEmpty()
                        @Suppress("UNCHECKED_CAST")
                        val pubPlaylists = (array[4] as? UiState.Success<List<Playlist>>)?.data.orEmpty()
                        @Suppress("UNCHECKED_CAST")
                        val ownPlaylists = (array[5] as? UiState.Success<List<Playlist>>)?.data.orEmpty()
                        AdminDashboardData(
                            tracks = mergedTracks,
                            musicTracks = mergedTracks.map { it.toMusicTrack() },
                            artists = artistList,
                            playlists = (ownPlaylists + pubPlaylists).distinctBy { it.id },
                            genres = genreList
                        )
                    }
                    combine(
                        coreCatalogue,
                        announcements,
                        platformConfig,
                        _mediaAuditResults
                    ) { core, annState, config, auditResults ->
                        val annList = (annState as? UiState.Success<List<Announcement>>)?.data.orEmpty()
                        UiState.Success(
                            core.copy(
                                announcements = annList,
                                platformConfig = config,
                                mediaAuditResults = auditResults
                            )
                        ) as UiState<AdminDashboardData>
                    }
                } else {
                val coreFlow = combine(
                    adminRepository.observeAllTracks(),
                    adminRepository.observeAllArtists(),
                    adminRepository.observeAllPlaylists(),
                    adminRepository.observeAllGenres(),
                    adminRepository.observeAllUsers(),
                    adminRepository.observeAllReports()
                ) { array ->
                    @Suppress("UNCHECKED_CAST")
                    val allTracks = array[0] as List<Track>
                    AdminDashboardData(
                        tracks = allTracks,
                        musicTracks = allTracks.map { it.toMusicTrack() },
                        artists = array[1] as List<Artist>,
                        playlists = array[2] as List<Playlist>,
                        genres = array[3] as List<Genre>,
                        users = array[4] as List<UserProfile>,
                        reports = array[5] as List<Report>
                    )
                }
                val opsFlow = combine(
                    adminRepository.observeAllAnnouncements().catch { emit(emptyList()) },
                    adminRepository.observeAdminMembers().catch { emit(emptyList()) },
                    adminRepository.observeActivityLogs().catch { emit(emptyList()) },
                    adminRepository.observeNotificationLogs().catch { emit(emptyList()) },
                    adminRepository.observeAnalyticsSummary().catch { emit(AnalyticsSummary()) },
                    adminRepository.observePlatformConfig().catch { emit(PlatformConfig()) },
                    _mediaAuditResults
                ) { array ->
                    @Suppress("UNCHECKED_CAST")
                    AdminDashboardData(
                        announcements = array[0] as List<Announcement>,
                        admins = array[1] as List<AdminMember>,
                        activityLogs = array[2] as List<ActivityLog>,
                        notificationLogs = array[3] as List<AdminNotificationLog>,
                        analyticsSummary = array[4] as AnalyticsSummary,
                        platformConfig = array[5] as PlatformConfig,
                        mediaAuditResults = array[6] as Map<String, String>
                    )
                }
                val idOpsFlow = combine(
                    idAndLyricsRepo.observeMediaAssets().catch { emit(emptyList()) },
                    idAndLyricsRepo.observeLyricsRecords().catch { emit(emptyList()) },
                    idAndLyricsRepo.observeLyricsBatches().catch { emit(emptyList()) },
                    idAndLyricsRepo.observeDeletedRecords().catch { emit(emptyList()) },
                    idAndLyricsRepo.observeExportHistory().catch { emit(emptyList()) }
                ) { assets, lyrics, batches, deleted, exports ->
                    AdminDashboardData(
                        mediaAssets = assets,
                        lyricsRecords = lyrics,
                        lyricsBatches = batches,
                        deletedRecords = deleted,
                        exportHistory = exports
                    )
                }
                combine(
                    coreFlow,
                    opsFlow,
                    adminRepository.observeAllMissingSongRequests().catch { emit(emptyList()) },
                    idOpsFlow
                ) { core, ops, requests, idOps ->
                    core.copy(
                        announcements = ops.announcements,
                        admins = ops.admins,
                        activityLogs = ops.activityLogs,
                        notificationLogs = ops.notificationLogs,
                        analyticsSummary = ops.analyticsSummary,
                        platformConfig = ops.platformConfig,
                        mediaAuditResults = ops.mediaAuditResults,
                        missingSongRequests = requests,
                        mediaAssets = idOps.mediaAssets,
                        lyricsRecords = idOps.lyricsRecords,
                        lyricsBatches = idOps.lyricsBatches,
                        deletedRecords = idOps.deletedRecords,
                        exportHistory = idOps.exportHistory
                    )
                }.map<AdminDashboardData, UiState<AdminDashboardData>> { UiState.Success(it) }
                    .catch { error ->
                        val firestoreError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && error is CancellationException) throw error
                        val root = firestoreError ?: error
                        Log.w(TAG, "Admin stream error", root)
                        emit(UiState.Error(root.message ?: "Unable to load admin dashboard"))
                    }
                }
            }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Loading
        )

    init {
        viewModelScope.launch(Dispatchers.IO) {
            VishifyPushManager.ensureChannel(appContext)
        }
        viewModelScope.launch {
            catalogueRepository.ensureUserProfile(initialDisplayName, initialEmail, initialAvatarUrl)
            _adminAccess.value = catalogueRepository.checkAdminAccess()
            val prefs = runCatching { settingsDataStore.authRememberFlow.first() }.getOrNull()
            if (prefs != null && prefs.rememberMe && prefs.rememberedEmail.isBlank() && initialEmail.isNotBlank()) {
                settingsDataStore.saveRememberedEmail(initialEmail)
            }
            refreshStorageStats()
        }
        viewModelScope.launch {
            settingsDataStore.settingsFlow.collect { playbackController.updateSettings(it) }
        }
        viewModelScope.launch {
            settingsDataStore.settingsFlow
                .map { it.notificationsEnabled }
                .distinctUntilChanged()
                .collect { enabled ->
                    syncPushRegistrationInternal(enabled)
                }
        }
        viewModelScope.launch {
            var seededInitialNotifs = false
            val knownIds = mutableSetOf<String>()
            notifications.collect { state ->
                val list = (state as? UiState.Success)?.data ?: return@collect
                if (!seededInitialNotifs) {
                    list.forEach { knownIds.add(it.id) }
                    seededInitialNotifs = true
                } else {
                    val pushEnabled = settings.value.notificationsEnabled
                    list.filter { !it.readFlag && it.id !in knownIds }.forEach { notif ->
                        knownIds.add(notif.id)
                        val key = "notif_${notif.id}"
                        if (pushEnabled && !VishifyPushManager.wasAlreadyDispatched(appContext, key)) {
                            VishifyPushManager.markDispatched(appContext, key)
                            VishifyPushManager.showSystemNotification(
                                context = appContext,
                                title = notif.title,
                                message = notif.message,
                                alertKey = key,
                                category = notif.category
                            )
                        }
                    }
                    list.forEach { knownIds.add(it.id) }
                }
            }
        }
        viewModelScope.launch {
            var seededInitialAnnouncements = false
            val knownIds = mutableSetOf<String>()
            announcements.collect { state ->
                val list = (state as? UiState.Success)?.data ?: return@collect
                if (!seededInitialAnnouncements) {
                    list.forEach { knownIds.add(it.id) }
                    seededInitialAnnouncements = true
                } else {
                    val pushEnabled = settings.value.notificationsEnabled
                    list.filter { it.published && it.id !in knownIds }.forEach { ann ->
                        knownIds.add(ann.id)
                        val key = "ann_${ann.id}"
                        if (pushEnabled && !VishifyPushManager.wasAlreadyDispatched(appContext, key)) {
                            VishifyPushManager.markDispatched(appContext, key)
                            VishifyPushManager.showSystemNotification(
                                context = appContext,
                                title = ann.title,
                                message = ann.message,
                                alertKey = key,
                                category = "system"
                            )
                        }
                    }
                    list.forEach { knownIds.add(it.id) }
                }
            }
        }
        viewModelScope.launch {
            playbackController.trackStartedEvents.collect { track ->
                catalogueRepository.recordListeningHistory(track)
                if (track.lyrics.isNullOrBlank() && !track.instrumental) {
                    loadLyricsForTrack(track)
                }
            }
        }
        viewModelScope.launch {
            playbackController.sleepTimerEvents.collect { msg ->
                _snackbarEvents.tryEmit(msg)
            }
        }
        viewModelScope.launch {
            downloadBanner.collectLatest { banner ->
                when (banner?.stage) {
                    DownloadBannerStage.COMPLETED -> {
                        delay(3200L)
                        downloadRepository.dismissDownloadBanner(banner.trackId)
                    }
                    DownloadBannerStage.FAILED -> {
                        delay(4500L)
                        downloadRepository.dismissDownloadBanner(banner.trackId)
                    }
                    else -> Unit
                }
            }
        }
        @OptIn(FlowPreview::class)
        viewModelScope.launch {
            combine(publicTracks, userUploads, artists, publicPlaylists) { tracksUi, uploadsUi, artistsUi, playlistsUi ->
                buildList {
                    (tracksUi as? UiState.Success)?.data?.forEach { add(it.coverUrl) }
                    (uploadsUi as? UiState.Success)?.data?.forEach { add(it.coverUrl) }
                    (artistsUi as? UiState.Success)?.data?.forEach { add(it.imageUrl) }
                    (playlistsUi as? UiState.Success)?.data?.forEach { add(it.coverUrl) }
                }.filterNotNull()
                    .map { it.trim() }
                    .filter { it.startsWith("http://") || it.startsWith("https://") }
                    .distinct()
            }
                .flowOn(Dispatchers.Default)
                .distinctUntilChanged()
                .debounce(250L)
                .collect { coverUrls ->
                    if (coverUrls.isNotEmpty()) {
                        downloadRepository.prefetchCovers(coverUrls)
                        refreshStorageStats()
                    }
                }
        }
    }

    private fun <T> Flow<T>.toUiState(label: String): StateFlow<UiState<T>> =
        this.map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val root = firestoreError ?: error
                Log.w(TAG, "Error observing $label", root)
                emit(UiState.Error(root.message ?: "Failed to load $label"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Loading
            )

    fun selectGenre(genre: String) {
        _selectedGenre.value = genre
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun refreshCatalogue(silent: Boolean = false) {
        if (_isRefreshingCatalogue.value) return
        viewModelScope.launch {
            _isRefreshingCatalogue.value = true
            try {
                val musicDeferred = async { musicTrackRepository.fetchApprovedMusicTracks(currentUserId) }
                val tracksDeferred = async { catalogueRepository.fetchPublicTracks(currentUserId) }
                val artistsDeferred = async { catalogueRepository.fetchArtists(currentUserId) }
                val genresDeferred = async { catalogueRepository.fetchGenres(currentUserId) }
                val playlistsDeferred = async { catalogueRepository.fetchPublicPlaylists(currentUserId) }
                val announcementsDeferred = async { catalogueRepository.fetchAnnouncements(currentUserId) }

                val musicResult = musicDeferred.await()
                val publicResult = tracksDeferred.await()
                val artistsResult = artistsDeferred.await()
                val genresResult = genresDeferred.await()
                val playlistsResult = playlistsDeferred.await()
                val announcementsResult = announcementsDeferred.await()

                musicResult.onSuccess { _refreshedMusicTracks.emit(it) }
                publicResult.onSuccess { _refreshedPublicTracks.emit(it) }
                artistsResult.onSuccess { _refreshedArtists.emit(it) }
                genresResult.onSuccess { _refreshedGenres.emit(it) }
                playlistsResult.onSuccess { _refreshedPublicPlaylists.emit(it) }
                announcementsResult.onSuccess { _refreshedAnnouncements.emit(it) }

                if (!silent) {
                    if (musicResult.isSuccess || publicResult.isSuccess || playlistsResult.isSuccess) {
                        _snackbarEvents.tryEmit("Catalogue synced from Firestore")
                    } else {
                        val err = musicResult.exceptionOrNull() ?: publicResult.exceptionOrNull()
                        _snackbarEvents.tryEmit(err?.message ?: "Unable to refresh catalogue")
                    }
                }
            } finally {
                _isRefreshingCatalogue.value = false
            }
        }
    }

    fun playTrack(track: Track, queue: List<Track>) {
        playbackController.playTrack(track, queue)
    }

    fun playQueue(tracks: List<Track>, shuffle: Boolean = false) {
        playbackController.playQueue(tracks, shuffle)
    }

    fun addToQueue(track: Track) {
        playbackController.addToQueue(track)
        _snackbarEvents.tryEmit("Added \"${track.title}\" to queue")
    }

    fun toggleLike(track: Track, isCurrentlyLiked: Boolean) {
        viewModelScope.launch {
            catalogueRepository.toggleLikeTrack(track, isCurrentlyLiked)
                .onSuccess {
                    _snackbarEvents.tryEmit(
                        if (isCurrentlyLiked) "Removed from Liked" else "Saved to Liked"
                    )
                }
                .onFailure { _snackbarEvents.tryEmit(it.message ?: "Unable to update like") }
        }
    }

    fun saveRecentSearch(query: String) {
        viewModelScope.launch {
            catalogueRepository.saveRecentSearch(query)
        }
    }

    fun deleteRecentSearch(searchId: String) {
        viewModelScope.launch {
            catalogueRepository.deleteRecentSearch(searchId)
        }
    }

    private fun hasActiveAdminPrivilege(): Boolean =
        _adminAccess.value.isAdmin && developerSession.value.isSessionValid()

    fun saveFloatingBubbleState(xFraction: Float, yFraction: Float, isMinimized: Boolean) {
        viewModelScope.launch {
            settingsDataStore.updateFloatingBubbleState(xFraction, yFraction, isMinimized)
        }
    }

    fun submitMissingSongRequest(
        songTitle: String,
        artistName: String,
        album: String,
        songUrl: String,
        description: String,
        onComplete: (Boolean, String?) -> Unit
    ) {
        viewModelScope.launch {
            val existing = (missingSongRequests.value as? UiState.Success)?.data.orEmpty()
            catalogueRepository.submitMissingSongRequest(
                songTitle = songTitle,
                artistName = artistName,
                album = album,
                songUrl = songUrl,
                description = description,
                existingUserRequests = existing
            ).onSuccess { created ->
                _snackbarEvents.tryEmit("Song request sent for \"${created.song_title}\"")
                onComplete(true, null)
            }.onFailure { err ->
                val msg = err.message ?: "Unable to submit song request."
                _snackbarEvents.tryEmit(msg)
                onComplete(false, msg)
            }
        }
    }

    fun reorderArtistTiles(orderedArtists: List<Artist>) {
        val orderedIds = orderedArtists.map { it.id }.filter { it.isNotBlank() }.distinct()
        if (orderedIds.isEmpty()) return
        _optimisticArtistOrderIds.value = orderedIds
        viewModelScope.launch {
            settingsDataStore.updateLocalArtistOrder(orderedIds)
            if (hasActiveAdminPrivilege()) {
                adminRepository.reorderPopularArtists(orderedIds)
                    .onSuccess {
                        catalogueRepository.saveUserArtistOrder(orderedIds)
                        _optimisticArtistOrderIds.value = null
                        _snackbarEvents.tryEmit("Updated global Popular Artists order")
                    }
                    .onFailure {
                        catalogueRepository.saveUserArtistOrder(orderedIds)
                        _optimisticArtistOrderIds.value = null
                        _snackbarEvents.tryEmit("Saved your personal artist order")
                    }
            } else {
                catalogueRepository.saveUserArtistOrder(orderedIds)
                    .onSuccess {
                        _optimisticArtistOrderIds.value = null
                        _snackbarEvents.tryEmit("Saved your custom artist order")
                    }
                    .onFailure {
                        _snackbarEvents.tryEmit("Saved artist order on this device")
                    }
            }
        }
    }

    fun createPlaylist(
        name: String,
        isPublic: Boolean,
        ownerName: String,
        onCreated: (String?) -> Unit = {}
    ) {
        viewModelScope.launch {
            val isAdminOwner = hasActiveAdminPrivilege()
            catalogueRepository.createPlaylist(name, isPublic, ownerName, isAdminPlaylist = isAdminOwner)
                .onSuccess { newId ->
                    _snackbarEvents.tryEmit("Playlist \"$name\" created")
                    onCreated(newId)
                }
                .onFailure {
                    _snackbarEvents.tryEmit(it.message ?: "Failed to create playlist")
                    onCreated(null)
                }
        }
    }

    fun renamePlaylist(playlistId: String, newName: String) {
        viewModelScope.launch {
            catalogueRepository.renamePlaylist(
                playlistId = playlistId,
                newName = newName,
                isAdminUser = hasActiveAdminPrivilege()
            )
                .onSuccess { _snackbarEvents.tryEmit("Playlist renamed") }
                .onFailure { _snackbarEvents.tryEmit(it.message ?: "Failed to rename playlist") }
        }
    }

    fun deletePlaylist(playlistId: String) {
        viewModelScope.launch {
            catalogueRepository.deletePlaylist(
                playlistId = playlistId,
                isAdminUser = hasActiveAdminPrivilege()
            )
                .onSuccess { _snackbarEvents.tryEmit("Playlist deleted") }
                .onFailure { _snackbarEvents.tryEmit(it.message ?: "Failed to delete playlist") }
        }
    }

    fun addTrackToPlaylist(playlist: Playlist, trackId: String) {
        viewModelScope.launch {
            val canEdit = playlist.canUserEdit(currentUserId, hasActiveAdminPrivilege())
            if (!canEdit) {
                _snackbarEvents.tryEmit("Official Vishify playlists cannot be modified.")
                return@launch
            }
            if (playlist.trackIds.contains(trackId)) {
                _snackbarEvents.tryEmit("Already in \"${playlist.name}\"")
                return@launch
            }
            val updatedIds = playlist.trackIds + trackId
            catalogueRepository.updatePlaylistTracks(
                playlist = playlist,
                newTrackIds = updatedIds,
                isAdminUser = hasActiveAdminPrivilege()
            )
                .onSuccess { _snackbarEvents.tryEmit("Added to \"${playlist.name}\"") }
                .onFailure { _snackbarEvents.tryEmit(it.message ?: "Failed to add track") }
        }
    }

    fun addTrackToPlaylists(track: Track, playlists: List<Playlist>) {
        if (playlists.isEmpty()) return
        viewModelScope.launch {
            val adminPriv = hasActiveAdminPrivilege()
            var addedCount = 0
            var alreadyCount = 0
            var blockedCount = 0
            var lastPlaylistName = ""
            playlists.forEach { playlist ->
                if (!playlist.canUserEdit(currentUserId, adminPriv)) {
                    blockedCount++
                } else if (playlist.trackIds.contains(track.id)) {
                    alreadyCount++
                } else {
                    val res = catalogueRepository.updatePlaylistTracks(
                        playlist = playlist,
                        newTrackIds = playlist.trackIds + track.id,
                        isAdminUser = adminPriv
                    )
                    if (res.isSuccess) {
                        addedCount++
                        lastPlaylistName = playlist.name
                    }
                }
            }
            val msg = when {
                addedCount == 1 -> "Added \"${track.title}\" to \"$lastPlaylistName\""
                addedCount > 1 -> "Added \"${track.title}\" to $addedCount playlists"
                alreadyCount > 0 && blockedCount == 0 -> "\"${track.title}\" is already in the selected playlist(s)"
                blockedCount > 0 -> "Official playlists cannot be edited."
                else -> "Could not add track to playlist"
            }
            _snackbarEvents.tryEmit(msg)
        }
    }

    fun reorderPlaylistTracks(
        playlist: Playlist,
        orderedTrackIds: List<String>,
        allAvailableTracks: List<Track>
    ) {
        val adminPriv = hasActiveAdminPrivilege()
        if (!playlist.canUserEdit(currentUserId, adminPriv)) {
            _snackbarEvents.tryEmit("Official Vishify playlists cannot be reordered.")
            return
        }
        val cleanIds = orderedTrackIds.distinct().take(100)
        if (cleanIds == playlist.trackIds) return

        // Optimistically update UI & playback queue order without interrupting playback
        _optimisticPlaylistTrackIds.update { it + (playlist.id to cleanIds) }
        val reorderedTracks = cleanIds.mapNotNull { id -> allAvailableTracks.firstOrNull { it.id == id } }
        if (reorderedTracks.isNotEmpty()) {
            playbackController.updateQueueForReorderedPlaylist(reorderedTracks)
        }

        viewModelScope.launch {
            catalogueRepository.updatePlaylistTracks(
                playlist = playlist,
                newTrackIds = cleanIds,
                isAdminUser = adminPriv
            ).onSuccess {
                _optimisticPlaylistTrackIds.update { it - playlist.id }
            }.onFailure { err ->
                _optimisticPlaylistTrackIds.update { it - playlist.id }
                _snackbarEvents.tryEmit(err.message ?: "Failed to save playlist order")
            }
        }
    }

    fun removeTrackFromPlaylist(playlist: Playlist, trackId: String) {
        viewModelScope.launch {
            val adminPriv = hasActiveAdminPrivilege()
            if (!playlist.canUserEdit(currentUserId, adminPriv)) {
                _snackbarEvents.tryEmit("Official Vishify playlists cannot be modified.")
                return@launch
            }
            // Removes only the entry from the playlist; never touches the original song document.
            catalogueRepository.updatePlaylistTracks(
                playlist = playlist,
                newTrackIds = playlist.trackIds.filterNot { it == trackId },
                isAdminUser = adminPriv
            )
                .onSuccess { _snackbarEvents.tryEmit("Removed from \"${playlist.name}\"") }
                .onFailure { _snackbarEvents.tryEmit(it.message ?: "Failed to remove track") }
        }
    }

    suspend fun extractAudioMetadataForForm(uri: Uri): ExtractedAudioMetadata {
        return catalogueRepository.extractAudioMetadata(uri)
    }

    fun importLyricsFromUri(uri: Uri, onLoaded: (String) -> Unit) {
        viewModelScope.launch {
            catalogueRepository.readLyricsFromUri(uri)
                .onSuccess { text ->
                    onLoaded(text)
                    _snackbarEvents.tryEmit("Imported lyrics (${text.lines().size} lines)")
                }
                .onFailure {
                    _snackbarEvents.tryEmit(it.message ?: "Could not import lyrics file")
                }
        }
    }

    fun resetStagedUpload() {
        _stagedUploadState.value = StagedUploadState()
        _uploadProgress.value = UploadProgressState()
    }

    fun uploadTrack(
        title: String,
        artistName: String,
        genre: String,
        audioUri: Uri?,
        remoteAudioUrl: String?,
        coverUri: Uri?,
        lyrics: String?,
        isPublic: Boolean,
        isInstrumental: Boolean,
        album: String? = null,
        releaseDate: String? = null,
        trackNumber: Int? = null,
        description: String? = null,
        explicitContent: Boolean = false,
        audioQuality: String? = null,
        onComplete: (Boolean) -> Unit
    ) {
        if (_uploadProgress.value.isUploading) return
        viewModelScope.launch {
            val activeProfile = (userProfile.value as? UiState.Success)?.data
            if (activeProfile?.isRestricted == true) {
                val reason = activeProfile.restrictionReason?.takeIf { it.isNotBlank() }
                    ?: "Uploads are restricted for your account."
                _snackbarEvents.tryEmit("Account restricted: $reason")
                onComplete(false)
                return@launch
            }
            val resolvedAccess = if (_adminAccess.value.isAdmin) {
                _adminAccess.value
            } else {
                catalogueRepository.checkAdminAccess(forceRefreshToken = false).also { _adminAccess.value = it }
            }
            val hasAdminControl = resolvedAccess.isAdmin
            val cfg = platformConfig.value
            if (!cfg.uploadsEnabled && !hasAdminControl) {
                _snackbarEvents.tryEmit("Uploads are temporarily paused by platform administrators.")
                onComplete(false)
                return@launch
            }
            val previousStaged = _stagedUploadState.value.stagedMedia
            _uploadProgress.value = UploadProgressState(
                isUploading = true,
                progress = 0.03f,
                statusText = "Validating selected files...",
                stage = UploadStage.VALIDATING,
                hasPreservedAudio = previousStaged != null,
                hasPreservedCover = !previousStaged?.coverUrl.isNullOrBlank()
            )
            catalogueRepository.uploadUserTrack(
                title = title,
                artistName = artistName,
                genre = genre,
                audioUri = audioUri,
                remoteAudioUrl = remoteAudioUrl,
                coverUri = coverUri,
                lyrics = lyrics,
                isPublic = isPublic,
                isInstrumental = isInstrumental,
                isAdminUser = hasAdminControl,
                album = album,
                releaseDate = releaseDate,
                trackNumber = trackNumber,
                description = description,
                explicitContent = explicitContent,
                audioQuality = audioQuality,
                stagedMedia = previousStaged,
                onProgress = { progress, status ->
                    _uploadProgress.value = _uploadProgress.value.copy(
                        isUploading = true,
                        progress = progress.coerceIn(0f, 1f),
                        statusText = status
                    )
                },
                onStageUpdate = { stagedState ->
                    _stagedUploadState.value = stagedState
                    _uploadProgress.value = UploadProgressState(
                        isUploading = stagedState.isUploading,
                        progress = stagedState.progress,
                        statusText = stagedState.statusText,
                        stage = stagedState.stage,
                        failedStage = stagedState.failedStage,
                        errorMessage = stagedState.errorMessage,
                        hasPreservedAudio = stagedState.stagedMedia != null,
                        hasPreservedCover = !stagedState.stagedMedia?.coverUrl.isNullOrBlank()
                    )
                }
            ).onSuccess {
                refreshStorageStats()
                _stagedUploadState.value = StagedUploadState()
                _uploadProgress.value = UploadProgressState()
                _snackbarEvents.tryEmit(
                    when {
                        !isPublic -> "Private track saved to protected storage!"
                        !hasAdminControl -> "Track uploaded to Cloudinary & submitted for approval!"
                        else -> "Track uploaded & published to Vishify UG!"
                    }
                )
                onComplete(true)
            }.onFailure { err ->
                _snackbarEvents.tryEmit(err.message ?: "Upload failed")
                onComplete(false)
            }
        }
    }

    fun updateUpload(
        track: Track,
        title: String,
        artistName: String,
        genre: String,
        lyrics: String?,
        isPublic: Boolean,
        isInstrumental: Boolean,
        onComplete: () -> Unit
    ) {
        val adminPriv = hasActiveAdminPrivilege()
        if (!track.canUserEdit(currentUserId, adminPriv)) {
            _snackbarEvents.tryEmit("Official Vishify tracks are protected and cannot be edited.")
            return
        }
        viewModelScope.launch {
            catalogueRepository.updateUserTrackMetadata(
                track = track,
                title = title,
                artistName = artistName,
                genre = genre,
                lyrics = lyrics,
                isPublic = isPublic,
                isInstrumental = isInstrumental,
                isAdminUser = adminPriv
            ).onSuccess {
                _snackbarEvents.tryEmit("Track updated")
                onComplete()
            }.onFailure {
                _snackbarEvents.tryEmit(it.message ?: "Update failed")
            }
        }
    }

    fun resubmitTrackForApproval(track: Track, onComplete: () -> Unit = {}) {
        viewModelScope.launch {
            val activeProfile = (userProfile.value as? UiState.Success)?.data
            if (activeProfile?.isRestricted == true) {
                val reason = activeProfile.restrictionReason?.takeIf { it.isNotBlank() }
                    ?: "Uploads are restricted for your account."
                _snackbarEvents.tryEmit("Account restricted: $reason")
                return@launch
            }
            catalogueRepository.updateUserTrackMetadata(
                track = track,
                title = track.title,
                artistName = track.artistName,
                genre = track.genre,
                lyrics = track.lyrics,
                isPublic = true,
                isInstrumental = track.instrumental
            ).onSuccess {
                _snackbarEvents.tryEmit("Submitted \"${track.title}\" for admin approval")
                onComplete()
            }.onFailure {
                _snackbarEvents.tryEmit(it.message ?: "Could not submit for approval")
            }
        }
    }

    fun importAndSyncLocalTracks(uris: List<Uri>) {
        if (uris.isEmpty() || _localSyncProgress.value.isSyncing) return
        viewModelScope.launch {
            val activeProfile = (userProfile.value as? UiState.Success)?.data
            if (activeProfile?.isRestricted == true) {
                val reason = activeProfile.restrictionReason?.takeIf { it.isNotBlank() }
                    ?: "Cloud sync is restricted for your account."
                _snackbarEvents.tryEmit("Account restricted: $reason")
                return@launch
            }
            val total = uris.size
            var syncedCount = 0
            var lastError: String? = null
            _localSyncProgress.value = LocalSyncProgressState(
                isSyncing = true,
                progress = 0.05f,
                statusText = if (total == 1) "Preparing local track for sync..." else "Syncing $total local tracks...",
                completedCount = 0,
                totalCount = total
            )
            try {
                uris.forEachIndexed { index, uri ->
                    localTrackSyncRepository.importAndSyncFavoriteLocalTrack(uri) { stepFrac, stepMsg ->
                        val overall = ((index.toFloat() + stepFrac.coerceIn(0f, 1f)) / total.toFloat()).coerceIn(0f, 1f)
                        _localSyncProgress.value = LocalSyncProgressState(
                            isSyncing = true,
                            progress = overall,
                            statusText = if (total > 1) "(${index + 1}/$total) $stepMsg" else stepMsg,
                            completedCount = syncedCount,
                            totalCount = total
                        )
                    }.onSuccess {
                        syncedCount++
                    }.onFailure { err ->
                        lastError = err.message
                    }
                }
            } finally {
                _localSyncProgress.value = LocalSyncProgressState()
            }
            when {
                syncedCount == total -> {
                    _snackbarEvents.tryEmit(
                        if (syncedCount == 1) "Favorite local track synced across your devices"
                        else "Synced $syncedCount favorite local tracks across your devices"
                    )
                }
                syncedCount > 0 -> {
                    _snackbarEvents.tryEmit("Synced $syncedCount of $total tracks (${lastError ?: "some failed"})")
                }
                else -> {
                    _snackbarEvents.tryEmit(lastError ?: "Could not sync selected local audio")
                }
            }
        }
    }

    fun toggleFavoriteLocalTrack(track: FavoriteLocalTrack) {
        viewModelScope.launch {
            localTrackSyncRepository.toggleFavorite(track)
                .onSuccess { isFav ->
                    _snackbarEvents.tryEmit(
                        if (isFav) "Marked \"${track.title}\" as synced favorite"
                        else "Unfavorited \"${track.title}\" (still synced)"
                    )
                }
                .onFailure { _snackbarEvents.tryEmit(it.message ?: "Failed to update favorite status") }
        }
    }

    fun updateFavoriteLocalTrackMetadata(
        track: FavoriteLocalTrack,
        title: String,
        artistName: String,
        album: String?,
        genre: String,
        onDone: () -> Unit = {}
    ) {
        viewModelScope.launch {
            localTrackSyncRepository.updateMetadata(track, title, artistName, album, genre)
                .onSuccess {
                    _snackbarEvents.tryEmit("Updated \"${title.trim()}\" across devices")
                    onDone()
                }
                .onFailure { _snackbarEvents.tryEmit(it.message ?: "Failed to update local track") }
        }
    }

    fun removeFavoriteLocalTrack(track: FavoriteLocalTrack) {
        viewModelScope.launch {
            localTrackSyncRepository.removeFavoriteLocalTrack(track)
                .onSuccess { _snackbarEvents.tryEmit("Removed \"${track.title}\" from cross-device sync") }
                .onFailure { _snackbarEvents.tryEmit(it.message ?: "Failed to remove synced track") }
        }
    }

    fun deleteTrack(trackId: String) {
        viewModelScope.launch {
            val isAdmin = hasActiveAdminPrivilege()
            if (isAdmin) {
                if (!requirePrivilegedWrite()) return@launch
                val dashData = (adminDashboardData.value as? UiState.Success)?.data
                val track = dashData?.tracks?.firstOrNull { it.id == trackId }
                if (track == null) {
                    _snackbarEvents.tryEmit("Track record not found in active catalogue. Refresh and retry.")
                    return@launch
                }
                val linkedLyrics = dashData.lyricsRecords.firstOrNull { it.songDocId == track.id }
                val related = buildList {
                    track.audioAssetId?.takeIf { it.isNotBlank() }?.let { add("Audio: $it") }
                    track.coverAssetId?.takeIf { it.isNotBlank() }?.let { add("Cover: $it") }
                    (linkedLyrics?.lyricsCode ?: track.lyricsCode)?.takeIf { it.isNotBlank() }?.let { add("Lyrics: $it") }
                    track.artistCode?.takeIf { it.isNotBlank() }?.let { add("Artist: $it") }
                }.joinToString(", ").ifBlank { "No linked asset IDs" }

                val restorableJson = runCatching {
                    JSONObject().apply {
                        put("id", track.id)
                        put("title", track.title)
                        put("artistName", track.artistName)
                        put("genre", track.genre)
                        put("audioUrl", track.audioUrl)
                        track.coverUrl?.let { put("coverUrl", it) }
                        track.album?.let { put("album", it) }
                        track.releaseDate?.let { put("releaseDate", it) }
                        track.lyrics?.let { put("lyrics", it.take(10_000)) }
                        put("durationMs", track.durationMs)
                        put("featured", track.featured)
                        put("trending", track.trending)
                        put("downloadable", track.downloadable)
                        put("instrumental", track.instrumental)
                        put("status", track.status)
                        put("publicAccess", track.publicAccess)
                        track.songCode?.let { put("songCode", it) }
                        track.audioAssetId?.let { put("audioAssetId", it) }
                        track.coverAssetId?.let { put("coverAssetId", it) }
                        track.lyricsCode?.let { put("lyricsCode", it) }
                        track.artistId?.let { put("artistId", it) }
                        track.artistCode?.let { put("artistCode", it) }
                        track.audioPublicId?.let { put("audioPublicId", it) }
                        track.coverPublicId?.let { put("coverPublicId", it) }
                        track.audioFormat?.let { put("audioFormat", it) }
                        track.audioBytes?.let { put("audioBytes", it) }
                    }.toString().take(15_000)
                }.getOrNull()

                // Phase 7: Tombstone MUST succeed BEFORE deleting the track record.
                val tombstoneRes = idAndLyricsRepo.recordDeletionTombstone(
                    entityType = IdEntityType.SONG,
                    entityCode = track.songCode.orEmpty(),
                    entityDocId = track.id,
                    displayName = "${track.title} — ${track.artistName}",
                    relatedSummary = related,
                    restorableJson = restorableJson
                )
                val delCode = tombstoneRes.getOrElse { err ->
                    val msg = "Deletion aborted: could not create permanent DEL tombstone (${err.message}). Song was NOT deleted."
                    _snackbarEvents.tryEmit(msg)
                    return@launch
                }

                catalogueRepository.deleteTrack(trackId, isAdminUser = true)
                    .onSuccess {
                        track.audioAssetId?.let { idAndLyricsRepo.markRegistryStatus(it, "deleted") }
                        track.coverAssetId?.let { idAndLyricsRepo.markRegistryStatus(it, "deleted") }
                        linkedLyrics?.lyricsCode?.let { idAndLyricsRepo.markRegistryStatus(it, "deleted") }
                        idAndLyricsRepo.logRichActivity(
                            action = "delete_track",
                            targetType = "track",
                            targetId = track.songCode ?: track.id,
                            details = "Deleted song \"${track.title}\" by ${track.artistName} ($related) • Tombstone: $delCode",
                            previousValue = track.songCode ?: track.id,
                            newValue = delCode,
                            result = "success"
                        )
                        _snackbarEvents.tryEmit("Track deleted ($delCode; ID permanently retired)")
                    }
                    .onFailure { err ->
                        idAndLyricsRepo.logRichActivity(
                            action = "delete_track",
                            targetType = "track",
                            targetId = track.songCode ?: track.id,
                            details = "Failed deleting song \"${track.title}\" after tombstone $delCode: ${err.message}",
                            previousValue = track.songCode ?: track.id,
                            result = "failed"
                        )
                        _snackbarEvents.tryEmit("Delete failed (retry needed; tombstone $delCode recorded): ${err.message}")
                    }
            } else {
                catalogueRepository.deleteTrack(trackId, isAdminUser = false)
                    .onSuccess { _snackbarEvents.tryEmit("Track deleted") }
                    .onFailure { _snackbarEvents.tryEmit(it.message ?: "Delete failed") }
            }
        }
    }

    fun emitMessage(message: String) {
        _snackbarEvents.tryEmit(message)
    }

    fun updateDisplayName(newName: String, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            catalogueRepository.updateUserProfileDisplayName(newName)
                .onSuccess {
                    _snackbarEvents.tryEmit("Profile name updated")
                    onSuccess()
                }
                .onFailure {
                    _snackbarEvents.tryEmit(it.message ?: "Failed to update profile name")
                }
        }
    }

    fun preloadRewardedAd() {
        adMobRewardedManager.preloadRewardedVideo()
    }

    fun retryLoadRewardedAd() {
        adMobRewardedManager.retryLoadRewardedVideo()
    }

    fun watchRewardedAdForDownload(
        activity: Activity? = null,
        onRewardEarned: (() -> Unit)? = null
    ) {
        adMobRewardedManager.watchRewardedVideoForDownload(activity = activity) {
            _snackbarEvents.tryEmit("Reward earned! 1 download credit unlocked.")
            onRewardEarned?.invoke()
        }
    }

    fun cancelPendingRewardedAdWatch() {
        adMobRewardedManager.cancelPendingWatchRequest()
    }

    fun resetRewardedAdFeedback() {
        adMobRewardedManager.resetFeedbackState()
    }

    fun hasDownloadEntitlement(): Boolean = rewardedDownloadCredits.value > 0

    fun canDownloadTrack(track: Track): Boolean =
        RewardedDownloadManager.canTrackBeDownloaded(track, currentUserId)

    fun downloadTrackToApp(track: Track) {
        viewModelScope.launch {
            if (!RewardedDownloadManager.canTrackBeDownloaded(track, currentUserId)) {
                _snackbarEvents.tryEmit("This track is not enabled for downloading.")
                return@launch
            }
            when (
                val execution = adMobRewardedManager.rewardedDownloadManager.executeWithEntitlement(
                    downloadAction = {
                        downloadRepository.downloadToAppStorage(
                            track = track,
                            allowOwnerOverride = (track.uploaderId == currentUserId)
                        )
                    }
                )
            ) {
                is RewardedDownloadExecution.Succeeded -> {
                    refreshStorageStats()
                    _snackbarEvents.tryEmit("Downloaded: ${execution.value}")
                }
                is RewardedDownloadExecution.Failed -> {
                    _snackbarEvents.tryEmit(
                        (execution.error.message ?: "Download failed") + " • Your download credit was preserved."
                    )
                }
                RewardedDownloadExecution.NoCreditAvailable -> {
                    _snackbarEvents.tryEmit("Watch a rewarded video first to earn 1 download credit.")
                }
                RewardedDownloadExecution.DownloadAlreadyInProgress -> {
                    _snackbarEvents.tryEmit("Please wait for the active download to finish.")
                }
            }
        }
    }

    fun downloadTrackDirectToPhone(
        track: Track,
        onNeedsFolderPicker: (Track, String, String) -> Unit
    ) {
        viewModelScope.launch {
            if (!RewardedDownloadManager.canTrackBeDownloaded(track, currentUserId)) {
                _snackbarEvents.tryEmit("This track is not enabled for downloading.")
                return@launch
            }
            when (
                val execution = adMobRewardedManager.rewardedDownloadManager.executeWithEntitlement(
                    downloadAction = {
                        downloadRepository.downloadDirectToPhoneSound(
                            track = track,
                            allowOwnerOverride = (track.uploaderId == currentUserId)
                        )
                    },
                    consumeOnResult = { result -> result is PhoneDownloadResult.SavedToMusic }
                )
            ) {
                is RewardedDownloadExecution.Succeeded -> {
                    when (val result = execution.value) {
                        is PhoneDownloadResult.SavedToMusic -> {
                            _snackbarEvents.tryEmit("Saved to ${result.displayPath}")
                        }
                        is PhoneDownloadResult.RequiresFolderPicker -> {
                            onNeedsFolderPicker(track, result.suggestedFileName, result.mimeType)
                        }
                    }
                }
                is RewardedDownloadExecution.Failed -> {
                    _snackbarEvents.tryEmit(
                        (execution.error.message ?: "Phone download failed") + " • Your download credit was preserved."
                    )
                }
                RewardedDownloadExecution.NoCreditAvailable -> {
                    _snackbarEvents.tryEmit("Watch a rewarded video first to earn 1 download credit.")
                }
                RewardedDownloadExecution.DownloadAlreadyInProgress -> {
                    _snackbarEvents.tryEmit("Please wait for the active download to finish.")
                }
            }
        }
    }

    fun suggestedPhoneFileName(track: Track): String = downloadRepository.suggestedFileName(track)

    fun exportTrackToPhone(track: Track, targetUri: Uri) {
        viewModelScope.launch {
            if (!RewardedDownloadManager.canTrackBeDownloaded(track, currentUserId)) {
                _snackbarEvents.tryEmit("This track is not enabled for downloading.")
                return@launch
            }
            val exportedFileName = downloadRepository.suggestedFileName(track)
            when (
                val execution = adMobRewardedManager.rewardedDownloadManager.executeWithEntitlement(
                    downloadAction = {
                        downloadRepository.exportTrackToPhoneUri(
                            track = track,
                            targetUri = targetUri,
                            allowOwnerOverride = (track.uploaderId == currentUserId)
                        )
                    }
                )
            ) {
                is RewardedDownloadExecution.Succeeded -> {
                    _snackbarEvents.tryEmit("Saved \"$exportedFileName\" to Phone Folder")
                }
                is RewardedDownloadExecution.Failed -> {
                    _snackbarEvents.tryEmit(
                        (execution.error.message ?: "Export failed") + " • Your download credit was preserved."
                    )
                }
                RewardedDownloadExecution.NoCreditAvailable -> {
                    _snackbarEvents.tryEmit("Watch a rewarded video first to earn 1 download credit.")
                }
                RewardedDownloadExecution.DownloadAlreadyInProgress -> {
                    _snackbarEvents.tryEmit("Please wait for the active download to finish.")
                }
            }
        }
    }

    fun cancelDownload(trackId: String) {
        downloadRepository.cancelDownload(trackId)
    }

    fun dismissDownloadBanner() {
        downloadRepository.dismissDownloadBanner()
    }

    fun deleteDownload(trackId: String) {
        viewModelScope.launch {
            downloadRepository.deleteDownload(trackId)
            refreshStorageStats()
            _snackbarEvents.tryEmit("Offline download removed")
        }
    }

    fun refreshStorageStats() {
        viewModelScope.launch {
            _storageStats.value = downloadRepository.getStorageStats()
        }
    }

    fun clearCache() {
        viewModelScope.launch {
            val freed = downloadRepository.clearAppCache()
            refreshStorageStats()
            val mb = freed / (1024f * 1024f)
            _snackbarEvents.tryEmit("Cleared ${"%.2f".format(mb)} MB cache")
        }
    }

    fun markNotificationRead(notificationId: String) {
        viewModelScope.launch {
            catalogueRepository.markNotificationRead(notificationId)
        }
    }

    fun submitReport(trackId: String, reason: String) {
        viewModelScope.launch {
            catalogueRepository.submitTrackReport(trackId, reason)
                .onSuccess { _snackbarEvents.tryEmit("Report submitted for review") }
                .onFailure { _snackbarEvents.tryEmit(it.message ?: "Could not submit report") }
        }
    }

    fun loadLyricsForTrack(track: Track, forceRefresh: Boolean = false) {
        if (track.instrumental) return
        if (!forceRefresh && (!track.lyrics.isNullOrBlank() || _fetchedLyricsByTrackId.value.containsKey(track.id))) {
            return
        }
        viewModelScope.launch {
            _isFetchingLyricsForTrackId.value = track.id
            try {
                val resolved = catalogueRepository.fetchTrackLyrics(track, forceRefresh = forceRefresh)
                if (!resolved.isNullOrBlank()) {
                    _fetchedLyricsByTrackId.update { it + (track.id to resolved) }
                } else if (forceRefresh) {
                    _snackbarEvents.tryEmit("No synced lyrics found for \"${track.title}\"")
                }
            } finally {
                if (_isFetchingLyricsForTrackId.value == track.id) {
                    _isFetchingLyricsForTrackId.value = null
                }
            }
        }
    }

    // Settings mutations
    fun setStreamingQuality(q: String) = viewModelScope.launch { settingsDataStore.updateStreamingQuality(q) }
    fun setHighQualityAudio(v: Boolean) = viewModelScope.launch { settingsDataStore.updateHighQualityAudio(v) }
    fun setGaplessPlayback(v: Boolean) = viewModelScope.launch { settingsDataStore.updateGaplessPlayback(v) }
    fun setAutoplay(v: Boolean) = viewModelScope.launch { settingsDataStore.updateAutoplay(v) }
    fun setWifiOnly(v: Boolean) = viewModelScope.launch { settingsDataStore.updateWifiOnly(v) }
    fun setExplicitFilter(v: Boolean) = viewModelScope.launch { settingsDataStore.updateExplicitFilter(v) }
    fun setDarkModeEnabled(v: Boolean) = viewModelScope.launch { settingsDataStore.updateDarkModeEnabled(v) }
    fun setLyricsFontSizeLevel(level: Int) = viewModelScope.launch { settingsDataStore.updateLyricsFontSizeLevel(level) }
    fun setLyricsSimpleMode(enabled: Boolean) = viewModelScope.launch { settingsDataStore.updateLyricsSimpleMode(enabled) }

    fun setRememberMe(enabled: Boolean) {
        val profileEmail = (userProfile.value as? UiState.Success)?.data?.email
            ?.takeIf { it.isNotBlank() }
            ?: initialEmail
        persistRememberPreferenceAsync {
            settingsDataStore.persistAuthRememberState(
                enabled = enabled,
                email = if (enabled) profileEmail else null
            )
        }
        _snackbarEvents.tryEmit(
            if (enabled) "Session will stay signed in on this device"
            else "You'll be asked to sign in on next app launch"
        )
    }

    fun setNotificationsEnabled(v: Boolean) {
        VishifyPushManager.setPushEnabled(appContext, v)
        viewModelScope.launch {
            settingsDataStore.updateNotificationsEnabled(v)
        }
    }

    fun refreshPushRegistration() {
        viewModelScope.launch {
            syncPushRegistrationInternal(settings.value.notificationsEnabled)
        }
    }

    private suspend fun syncPushRegistrationInternal(enabled: Boolean) {
        val result = VishifyPushManager.registerPushForUser(
            context = appContext,
            db = firestore,
            uid = currentUserId,
            enabled = enabled
        )
        result.onFailure { err ->
            Log.w(TAG, "FCM registration status", err)
        }
    }

    fun setCrossfadeDurationSec(seconds: Int) {
        playbackController.setCrossfadeDurationSec(seconds)
        viewModelScope.launch { settingsDataStore.updateCrossfadeDurationSec(seconds) }
    }

    fun setEqualizerEnabled(enabled: Boolean) {
        playbackController.setEqualizerEnabled(enabled)
        viewModelScope.launch { settingsDataStore.updateEqualizerEnabled(enabled) }
    }

    fun selectEqualizerPreset(preset: EqualizerPreset) {
        playbackController.selectEqualizerPreset(preset)
        viewModelScope.launch { settingsDataStore.selectEqualizerPreset(preset) }
    }

    fun setEqualizerBandGain(bandIndex: Int, gainDb: Float) {
        playbackController.updateEqualizerBandGain(bandIndex, gainDb)
        val updated = playbackController.equalizerState.value.bandGainsDb
        viewModelScope.launch { settingsDataStore.updateEqualizerBandGains(updated) }
    }

    fun setBassBoostStrength(strength: Int) {
        playbackController.updateBassBoostStrength(strength)
        viewModelScope.launch { settingsDataStore.updateBassBoostStrength(strength) }
    }

    fun startSleepTimer(minutes: Int) {
        playbackController.startSleepTimer(minutes)
        if (minutes > 0) {
            _snackbarEvents.tryEmit("Sleep timer set for $minutes minutes")
        }
    }

    fun addSleepTimerMinutes(extraMinutes: Int) {
        playbackController.addSleepTimerMinutes(extraMinutes)
        _snackbarEvents.tryEmit("Extended sleep timer by $extraMinutes minutes")
    }

    fun cancelSleepTimer() {
        playbackController.cancelSleepTimer()
        _snackbarEvents.tryEmit("Sleep timer turned off")
    }

    // Super Admin Master Passcode Gate & Session Management
    fun refreshDeveloperSecurityStatus() {
        viewModelScope.launch {
            val access = catalogueRepository.checkAdminAccess()
            val resolvedAccess = if (developerSecurityRepository.sessionState.value.isSessionValid()) {
                AdminRoleAccess.unlockedSuperAdmin()
            } else {
                access
            }
            _adminAccess.value = resolvedAccess
            developerSecurityRepository.refreshSecurityStatus(
                isAdmin = resolvedAccess.isAdmin,
                isSuperAdmin = resolvedAccess.isSuperAdmin
            )
        }
    }

    fun verifyDeveloperPasscode(passcode: String, onSuccess: () -> Unit) {
        viewModelScope.launch {
            developerSecurityRepository.verifyPasscode(passcode)
                .onSuccess {
                    val refreshed = catalogueRepository.checkAdminAccess(forceRefreshToken = false)
                    _adminAccess.value = if (refreshed.isAdmin && refreshed.isSuperAdmin) {
                        refreshed
                    } else {
                        AdminRoleAccess.unlockedSuperAdmin()
                    }
                    _snackbarEvents.tryEmit("Super Admin Dashboard unlocked")
                    onSuccess()
                }
                .onFailure {
                    _snackbarEvents.tryEmit(it.message ?: "Passcode verification failed")
                }
        }
    }

    fun lockDeveloperTools() {
        developerSecurityRepository.lockSession()
        _snackbarEvents.tryEmit("Super Admin session locked")
    }

    fun changeDeveloperPasscode(currentPasscode: String, newPasscode: String) {
        if (!requirePrivilegedWrite(requiresSuperAdmin = true)) return
        viewModelScope.launch {
            developerSecurityRepository.changePasscode(
                currentPasscode = currentPasscode,
                newPasscode = newPasscode,
                isSuperAdmin = true
            )
                .onSuccess { _snackbarEvents.tryEmit(it) }
                .onFailure { _snackbarEvents.tryEmit(it.message ?: "Failed to change passcode") }
        }
    }

    private fun requirePrivilegedWrite(requiresSuperAdmin: Boolean = false): Boolean {
        val session = developerSecurityRepository.sessionState.value
        if (!session.isSessionValid()) {
            _snackbarEvents.tryEmit("Enter Master Passcode to unlock Super Admin actions.")
            return false
        }
        if (!_adminAccess.value.isAdmin || (requiresSuperAdmin && !_adminAccess.value.isSuperAdmin)) {
            _adminAccess.value = AdminRoleAccess.unlockedSuperAdmin()
        }
        return true
    }

    // Admin actions
    fun adminSetUnderReview(track: Track) {
        if (!requirePrivilegedWrite()) return
        viewModelScope.launch {
            adminRepository.setTrackUnderReview(track)
                .onSuccess { _snackbarEvents.tryEmit("Marked \"${track.title}\" as under review") }
                .onFailure { _snackbarEvents.tryEmit(it.message ?: "Action failed") }
        }
    }

    fun adminApproveTrack(
        track: Track,
        downloadable: Boolean,
        publishImmediately: Boolean = true
    ) {
        if (!requirePrivilegedWrite()) return
        viewModelScope.launch {
            adminRepository.approveTrack(track, downloadable, publishImmediately)
                .onSuccess {
                    val label = if (publishImmediately) {
                        "Approved & published \"${track.title}\" to public catalogue"
                    } else {
                        "Approved \"${track.title}\" (held from public release)"
                    }
                    _snackbarEvents.tryEmit(label)
                }
                .onFailure { _snackbarEvents.tryEmit(it.message ?: "Approval failed") }
        }
    }

    fun adminRejectTrack(track: Track, reason: String) {
        if (!requirePrivilegedWrite()) return
        viewModelScope.launch {
            adminRepository.rejectTrack(track, reason)
                .onSuccess { _snackbarEvents.tryEmit("Rejected \"${track.title}\"") }
                .onFailure { _snackbarEvents.tryEmit(it.message ?: "Rejection failed") }
        }
    }

    fun adminUpdateTrackFlags(track: Track, featured: Boolean, trending: Boolean, downloadable: Boolean) {
        if (!requirePrivilegedWrite()) return
        viewModelScope.launch {
            adminRepository.toggleTrackSectionFlags(track, featured, trending, downloadable)
                .onSuccess { _snackbarEvents.tryEmit("Updated catalogue flags") }
                .onFailure { _snackbarEvents.tryEmit(it.message ?: "Update failed") }
        }
    }

    fun adminEditTrackMetadata(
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
    ) {
        if (!requirePrivilegedWrite()) return
        viewModelScope.launch {
            adminRepository.updateTrackMetadataAdmin(
                track, title, artistName, album, genre, releaseDate, trackNumber,
                description, lyrics, coverUrl, explicitContent, instrumental,
                publicAccess, downloadable, featured, trending, status
            ).onSuccess { _snackbarEvents.tryEmit("Updated metadata for \"$title\"") }
                .onFailure { _snackbarEvents.tryEmit(it.message ?: "Failed to update track") }
        }
    }

    fun adminReplaceTrackCover(track: Track, newCoverUrl: String) {
        adminReplaceTrackCoverWithAttribution(track, newCoverUrl, null, null, null, null)
    }

    fun adminReplaceTrackCoverWithAttribution(
        track: Track,
        newCoverUrl: String,
        coverPublicId: String? = null,
        sourceUrl: String? = null,
        provider: String? = null,
        attribution: String? = null
    ) {
        if (!requirePrivilegedWrite()) return
        viewModelScope.launch {
            val cleanParentCode = track.songCode?.takeIf { it.isNotBlank() }
            if (cleanParentCode == null) {
                _snackbarEvents.tryEmit("Song is missing a permanent SNG ID. Run Legacy Migration first.")
                return@launch
            }
            val newCovId = idAndLyricsRepo.registerMediaAsset(
                entityType = IdEntityType.COVER,
                parentType = "song",
                parentDocId = track.id,
                parentCode = cleanParentCode,
                url = newCoverUrl.trim(),
                publicId = coverPublicId,
                previousAssetCode = track.coverAssetId
            ).getOrElse { err ->
                _snackbarEvents.tryEmit("Failed to allocate Cover Asset ID (COVxxx): ${err.message}. Existing cover unchanged.")
                return@launch
            }
            adminRepository.replaceTrackCoverAdmin(
                track = track,
                newCoverUrl = newCoverUrl,
                coverPublicId = coverPublicId,
                coverAssetId = newCovId,
                coverSourceUrl = sourceUrl,
                coverSourceProvider = provider,
                coverAttribution = attribution
            ).onSuccess {
                idAndLyricsRepo.confirmAssetReplacement(track.coverAssetId, newCovId)
                idAndLyricsRepo.logRichActivity(
                    action = "replace_cover_art",
                    targetType = "track",
                    targetId = cleanParentCode,
                    details = "Replaced cover on \"${track.title}\"${provider?.let { " via $it" }.orEmpty()}",
                    previousValue = track.coverAssetId ?: track.coverUrl,
                    newValue = newCovId,
                    result = "success"
                )
                _snackbarEvents.tryEmit("Updated cover artwork for \"${track.title}\" ($newCovId)")
            }.onFailure { err ->
                idAndLyricsRepo.markAssetFailed(newCovId)
                _snackbarEvents.tryEmit("Cover update failed; previous cover preserved: ${err.message}")
            }
        }
    }

    fun adminAuditMediaUrl(trackId: String, url: String, label: String) {
        if (!_adminAccess.value.isAdmin && !developerSecurityRepository.sessionState.value.isSessionValid()) return
        viewModelScope.launch {
            _mediaAuditResults.update { it + (trackId to "Checking $label...") }
            adminRepository.auditTrackMediaUrl(url)
                .onSuccess { (_, summary) ->
                    _mediaAuditResults.update { it + (trackId to "$label: $summary") }
                }
                .onFailure { err ->
                    _mediaAuditResults.update { it + (trackId to "$label ERROR: ${err.message}") }
                }
        }
    }

    fun adminRefreshDashboard() {
        refreshDeveloperSecurityStatus()
        _snackbarEvents.tryEmit("Admin dashboard synced with Firebase")
    }

    fun adminTogglePreviewTrack(track: Track) {
        if (track.audioUrl.isBlank()) {
            _snackbarEvents.tryEmit("This track has no playable audio URL")
            return
        }
        val active = playbackState.value.currentTrack
        if (active?.id == track.id) {
            playbackController.togglePlayPause()
        } else {
            playbackController.playTrack(track, listOf(track))
        }
    }

    fun adminPublishTrack(track: Track) {
        if (!requirePrivilegedWrite()) return
        viewModelScope.launch {
            adminRepository.publishApprovedTrack(track)
                .onSuccess { _snackbarEvents.tryEmit("Published \"${track.title}\" to public catalogue") }
                .onFailure { _snackbarEvents.tryEmit(it.message ?: "Publish failed") }
        }
    }

    fun adminUnpublishTrack(track: Track) {
        if (!requirePrivilegedWrite()) return
        viewModelScope.launch {
            adminRepository.unpublishTrack(track)
                .onSuccess { _snackbarEvents.tryEmit("Unpublished \"${track.title}\" from public catalogue") }
                .onFailure { _snackbarEvents.tryEmit(it.message ?: "Unpublish failed") }
        }
    }

    fun adminCreateTrack(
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
        instrumental: Boolean,
        status: String = TrackStatus.APPROVED.value,
        publicAccess: Boolean = true
    ) {
        if (!requirePrivilegedWrite()) return
        viewModelScope.launch {
            adminRepository.adminCreateTrack(
                title = title,
                artistName = artistName,
                genre = genre,
                audioUrl = audioUrl,
                coverUrl = coverUrl,
                lyrics = lyrics,
                durationMs = durationMs,
                featured = featured,
                trending = trending,
                downloadable = downloadable,
                instrumental = instrumental,
                status = status,
                publicAccess = publicAccess
            ).onSuccess {
                val actionMsg = when {
                    status == TrackStatus.DRAFT.value -> "Saved draft \"$title\""
                    !publicAccess -> "Saved approved (unpublished) \"$title\""
                    else -> "Published track \"$title\""
                }
                _snackbarEvents.tryEmit(actionMsg)
            }.onFailure { _snackbarEvents.tryEmit(it.message ?: "Failed to add track") }
        }
    }

    fun adminCreateTrackWithMedia(
        title: String,
        artistName: String,
        album: String,
        genre: String,
        audioUri: Uri?,
        remoteAudioUrl: String,
        coverUri: Uri?,
        remoteCoverUrl: String?,
        lyrics: String?,
        featured: Boolean,
        trending: Boolean,
        downloadable: Boolean,
        instrumental: Boolean,
        status: String = TrackStatus.APPROVED.value,
        publicAccess: Boolean = true,
        onStatusUpdate: (String) -> Unit = {},
        onComplete: (Boolean, String?) -> Unit = { _, _ -> }
    ) {
        adminCreateTrackWithCollaboration(
            title = title,
            artistName = artistName,
            album = album,
            genre = genre,
            audioUri = audioUri,
            remoteAudioUrl = remoteAudioUrl,
            coverUri = coverUri,
            remoteCoverUrl = remoteCoverUrl,
            lyrics = lyrics,
            featured = featured,
            trending = trending,
            downloadable = downloadable,
            instrumental = instrumental,
            status = status,
            publicAccess = publicAccess,
            artistCredits = emptyList(),
            coverSourceUrl = null,
            coverSourceProvider = null,
            coverAttribution = null,
            onStatusUpdate = onStatusUpdate,
            onComplete = onComplete
        )
    }

    fun adminCreateTrackWithCollaboration(
        title: String,
        artistName: String,
        album: String,
        genre: String,
        audioUri: Uri?,
        remoteAudioUrl: String,
        coverUri: Uri?,
        remoteCoverUrl: String?,
        lyrics: String?,
        featured: Boolean,
        trending: Boolean,
        downloadable: Boolean,
        instrumental: Boolean,
        status: String = TrackStatus.APPROVED.value,
        publicAccess: Boolean = true,
        artistCredits: List<com.example.data.model.TrackArtistCredit> = emptyList(),
        coverSourceUrl: String? = null,
        coverSourceProvider: String? = null,
        coverAttribution: String? = null,
        onStatusUpdate: (String) -> Unit = {},
        onComplete: (Boolean, String?) -> Unit = { _, _ -> }
    ) {
        if (!requirePrivilegedWrite()) {
            onComplete(false, "Unlock with Master Passcode to save or publish tracks.")
            return
        }
        viewModelScope.launch {
            val cleanTitle = title.trim()
            val normalizedCredits = com.example.data.model.TrackArtistFormatter.normalizeCredits(artistCredits)
            val cleanArtist = if (normalizedCredits.isNotEmpty()) {
                com.example.data.model.TrackArtistFormatter.formatDisplayNames(normalizedCredits, artistName)
            } else {
                artistName.trim()
            }
            val cleanGenre = genre.trim()
            if (cleanTitle.isEmpty() || cleanArtist.isEmpty() || cleanGenre.isEmpty()) {
                val msg = "Title, artist, and an active Firebase genre are required."
                _snackbarEvents.tryEmit(msg)
                onComplete(false, msg)
                return@launch
            }
            if (audioUri == null && !remoteAudioUrl.trim().startsWith("https://", ignoreCase = true)) {
                val msg = "Select an audio file or provide a valid HTTPS audio URL."
                _snackbarEvents.tryEmit(msg)
                onComplete(false, msg)
                return@launch
            }

            val draftId = firestore.collection("tracks").document().id
            var resolvedAudioUrl = remoteAudioUrl.trim()
            var resolvedDurationMs = 0L
            var audioPublicId: String? = null
            var audioFormat: String? = null
            var audioBytes: Long? = null
            var audioWasUploaded = false

            if (audioUri != null) {
                onStatusUpdate("Uploading audio to Cloudinary...")
                val audioResult = runCatching {
                    catalogueRepository.uploadAdminAudioAsset(
                        uri = audioUri,
                        trackId = draftId,
                        title = cleanTitle,
                        artistName = cleanArtist
                    ) { pct ->
                        onStatusUpdate("Uploading audio (${(pct * 100).toInt()}%)...")
                    }
                }
                audioResult.onFailure { err ->
                    val msg = "Audio upload failed: ${err.message ?: "Unable to upload audio"}"
                    _snackbarEvents.tryEmit(msg)
                    onComplete(false, msg)
                    return@launch
                }.onSuccess { uploaded ->
                    resolvedAudioUrl = uploaded.secureUrl
                    resolvedDurationMs = uploaded.durationMs
                    audioPublicId = uploaded.publicId.takeIf { it.isNotBlank() }
                    audioFormat = uploaded.format
                    audioBytes = uploaded.bytes.takeIf { it > 0L }
                    audioWasUploaded = true
                }
            }

            var resolvedCoverUrl = remoteCoverUrl?.trim()?.takeIf { it.isNotEmpty() }
            var coverPublicId: String? = null
            if (coverUri != null) {
                onStatusUpdate("Uploading cover artwork to Cloudinary...")
                val coverResult = runCatching {
                    catalogueRepository.uploadAdminCoverAsset(
                        uri = coverUri,
                        assetId = "${draftId}_cover",
                        title = cleanTitle
                    ) { pct ->
                        onStatusUpdate("Uploading cover artwork (${(pct * 100).toInt()}%)...")
                    }
                }
                coverResult.onFailure { err ->
                    val prefix = if (audioWasUploaded) {
                        "Audio uploaded successfully, but cover artwork upload failed: "
                    } else {
                        "Cover artwork upload failed: "
                    }
                    val msg = "$prefix${err.message ?: "Unable to upload cover artwork"}"
                    _snackbarEvents.tryEmit(msg)
                    onComplete(false, msg)
                    return@launch
                }.onSuccess { uploaded ->
                    resolvedCoverUrl = uploaded.secureUrl
                    coverPublicId = uploaded.publicId.takeIf { it.isNotBlank() }
                }
            }

            val resolvedStatus = TrackStatus.fromRaw(status).value
            val resolvedPublic = resolvedStatus == TrackStatus.APPROVED.value && publicAccess
            onStatusUpdate("Allocating permanent Song ID...")
            val songCode = idAndLyricsRepo.allocatePermanentId(IdEntityType.SONG, draftId).getOrElse { err ->
                val msg = "Could not allocate permanent Song ID (SNGxxx): ${err.message}. Track was NOT saved — please retry."
                _snackbarEvents.tryEmit(msg)
                onComplete(false, msg)
                return@launch
            }
            val dashData = (adminDashboardData.value as? UiState.Success)?.data
            val primaryCredit = normalizedCredits.firstOrNull { it.isPrimary }
            val matchedArtist = primaryCredit?.artistId?.let { pid ->
                dashData?.artists?.firstOrNull { it.id == pid }
            } ?: dashData?.artists?.filter {
                it.name.trim().equals(cleanArtist, ignoreCase = true)
            }?.takeIf { it.size == 1 }?.firstOrNull()

            val audioAssetId = if (resolvedAudioUrl.isNotBlank()) {
                idAndLyricsRepo.registerMediaAsset(
                    entityType = IdEntityType.AUDIO,
                    parentType = "song",
                    parentDocId = draftId,
                    parentCode = songCode,
                    url = resolvedAudioUrl,
                    publicId = audioPublicId,
                    format = audioFormat,
                    bytes = audioBytes
                ).getOrElse { err ->
                    val msg = "Could not allocate Audio Asset ID (AUDxxx): ${err.message}. Track was NOT saved — please retry."
                    _snackbarEvents.tryEmit(msg)
                    onComplete(false, msg)
                    return@launch
                }
            } else null

            val coverAssetId = if (!resolvedCoverUrl.isNullOrBlank()) {
                idAndLyricsRepo.registerMediaAsset(
                    entityType = IdEntityType.COVER,
                    parentType = "song",
                    parentDocId = draftId,
                    parentCode = songCode,
                    url = resolvedCoverUrl,
                    publicId = coverPublicId
                ).getOrElse { err ->
                    idAndLyricsRepo.markAssetFailed(audioAssetId)
                    val msg = "Could not allocate Cover Asset ID (COVxxx): ${err.message}. Track was NOT saved — please retry."
                    _snackbarEvents.tryEmit(msg)
                    onComplete(false, msg)
                    return@launch
                }
            } else null

            onStatusUpdate(
                when {
                    resolvedPublic -> "Saving track record & publishing to catalogue..."
                    resolvedStatus == TrackStatus.DRAFT.value -> "Saving track draft..."
                    else -> "Saving track record..."
                }
            )
            adminRepository.adminCreateTrack(
                title = cleanTitle,
                artistName = cleanArtist,
                genre = cleanGenre,
                audioUrl = resolvedAudioUrl,
                coverUrl = resolvedCoverUrl,
                lyrics = lyrics,
                durationMs = resolvedDurationMs,
                featured = featured,
                trending = trending,
                downloadable = downloadable,
                instrumental = instrumental,
                album = album,
                trackIdOverride = draftId,
                audioPublicId = audioPublicId,
                coverPublicId = coverPublicId,
                audioFormat = audioFormat,
                audioBytes = audioBytes,
                status = resolvedStatus,
                publicAccess = resolvedPublic,
                songCode = songCode,
                audioAssetId = audioAssetId,
                coverAssetId = coverAssetId,
                artistId = primaryCredit?.artistId ?: matchedArtist?.id,
                artistCode = primaryCredit?.artistCode ?: matchedArtist?.artistCode,
                primaryArtistId = primaryCredit?.artistId ?: matchedArtist?.id,
                artistCredits = normalizedCredits,
                coverSourceUrl = coverSourceUrl,
                coverSourceProvider = coverSourceProvider,
                coverAttribution = coverAttribution
            ).onSuccess {
                if (!instrumental && !lyrics.isNullOrBlank()) {
                    val createdTrack = Track(
                        id = draftId,
                        title = cleanTitle,
                        artistName = cleanArtist,
                        songCode = songCode
                    )
                    idAndLyricsRepo.saveLyricsForTrack(
                        track = createdTrack,
                        content = lyrics,
                        publishImmediately = true,
                        reason = "Initial track registration"
                    )
                }
                idAndLyricsRepo.logRichActivity(
                    action = "admin_create_track",
                    targetType = "track",
                    targetId = songCode ?: draftId,
                    details = "Created track \"$cleanTitle\" by $cleanArtist",
                    newValue = listOfNotNull(songCode, audioAssetId, coverAssetId).joinToString(" • ").ifBlank { null }
                )
                val idLabel = " [$songCode]"
                val successMsg = when {
                    resolvedPublic -> "Published \"$cleanTitle\"$idLabel to Vishify UG catalogue"
                    resolvedStatus == TrackStatus.DRAFT.value -> "Saved \"$cleanTitle\"$idLabel as draft"
                    else -> "Approved \"$cleanTitle\"$idLabel (not yet public)"
                }
                _snackbarEvents.tryEmit(successMsg)
                onComplete(true, null)
            }.onFailure { err ->
                val prefix = if (audioWasUploaded) {
                    "Audio uploaded successfully, but saving track metadata failed: "
                } else {
                    "Failed to save track metadata: "
                }
                val msg = "$prefix${err.message ?: "Firestore error"}"
                _snackbarEvents.tryEmit(msg)
                onComplete(false, msg)
            }
        }
    }

    fun adminUploadAndReplaceTrackCover(
        track: Track,
        coverUri: Uri,
        onDone: (Boolean) -> Unit = {}
    ) {
        if (!requirePrivilegedWrite()) {
            onDone(false)
            return
        }
        viewModelScope.launch {
            val coverResult = runCatching {
                catalogueRepository.uploadAdminCoverAsset(
                    uri = coverUri,
                    assetId = "${track.id}_cover_${System.currentTimeMillis()}",
                    title = track.title
                )
            }
            coverResult.onFailure { err ->
                _snackbarEvents.tryEmit("Cover upload failed: ${err.message}")
                onDone(false)
            }.onSuccess { uploaded ->
                val cleanParentCode = track.songCode?.takeIf { it.isNotBlank() }
                if (cleanParentCode == null) {
                    _snackbarEvents.tryEmit("Song is missing a permanent SNG ID. Run Legacy Migration first.")
                    onDone(false)
                    return@launch
                }
                val newCovId = idAndLyricsRepo.registerMediaAsset(
                    entityType = IdEntityType.COVER,
                    parentType = "song",
                    parentDocId = track.id,
                    parentCode = cleanParentCode,
                    url = uploaded.secureUrl,
                    publicId = uploaded.publicId.takeIf { it.isNotBlank() },
                    previousAssetCode = track.coverAssetId
                ).getOrElse { err ->
                    _snackbarEvents.tryEmit("Failed to allocate Cover Asset ID (COVxxx): ${err.message}. Existing cover unchanged.")
                    onDone(false)
                    return@launch
                }
                adminRepository.replaceTrackCoverAdmin(
                    track = track,
                    newCoverUrl = uploaded.secureUrl,
                    coverPublicId = uploaded.publicId,
                    coverAssetId = newCovId
                ).onSuccess {
                    idAndLyricsRepo.confirmAssetReplacement(track.coverAssetId, newCovId)
                    idAndLyricsRepo.logRichActivity(
                        action = "replace_cover_art",
                        targetType = "track",
                        targetId = cleanParentCode,
                        details = "Uploaded & replaced cover artwork for \"${track.title}\"",
                        previousValue = track.coverAssetId ?: track.coverUrl,
                        newValue = newCovId,
                        result = "success"
                    )
                    _snackbarEvents.tryEmit("Replaced cover artwork for \"${track.title}\" ($newCovId)")
                    onDone(true)
                }.onFailure { err ->
                    idAndLyricsRepo.markAssetFailed(newCovId)
                    _snackbarEvents.tryEmit("Cover uploaded, but metadata update failed (previous cover kept active): ${err.message}")
                    onDone(false)
                }
            }
        }
    }

    fun adminUploadAndReplaceTrackAudio(
        track: Track,
        audioUri: Uri,
        onDone: (Boolean) -> Unit = {}
    ) {
        if (!requirePrivilegedWrite()) {
            onDone(false)
            return
        }
        viewModelScope.launch {
            _snackbarEvents.tryEmit("Uploading replacement audio for \"${track.title}\"...")
            val audioResult = runCatching {
                catalogueRepository.uploadAdminAudioAsset(
                    uri = audioUri,
                    trackId = "${track.id}_${System.currentTimeMillis()}",
                    title = track.title,
                    artistName = track.artistName
                )
            }
            audioResult.onFailure { err ->
                _snackbarEvents.tryEmit("Audio upload failed: ${err.message}")
                onDone(false)
            }.onSuccess { uploaded ->
                val cleanParentCode = track.songCode?.takeIf { it.isNotBlank() }
                if (cleanParentCode == null) {
                    _snackbarEvents.tryEmit("Song is missing a permanent SNG ID. Run Legacy Migration first.")
                    onDone(false)
                    return@launch
                }
                val newAudId = idAndLyricsRepo.registerMediaAsset(
                    entityType = IdEntityType.AUDIO,
                    parentType = "song",
                    parentDocId = track.id,
                    parentCode = cleanParentCode,
                    url = uploaded.secureUrl,
                    publicId = uploaded.publicId.takeIf { it.isNotBlank() },
                    format = uploaded.format,
                    bytes = uploaded.bytes.takeIf { it > 0L },
                    previousAssetCode = track.audioAssetId
                ).getOrElse { err ->
                    _snackbarEvents.tryEmit("Failed to allocate Audio Asset ID (AUDxxx): ${err.message}. Existing audio unchanged.")
                    onDone(false)
                    return@launch
                }
                adminRepository.replaceTrackAudioAdmin(
                    track = track,
                    newAudioUrl = uploaded.secureUrl,
                    audioPublicId = uploaded.publicId.takeIf { it.isNotBlank() },
                    audioFormat = uploaded.format,
                    audioBytes = uploaded.bytes.takeIf { it > 0L },
                    durationMs = uploaded.durationMs.takeIf { it > 0L },
                    newAudioAssetId = newAudId
                ).onSuccess {
                    idAndLyricsRepo.confirmAssetReplacement(track.audioAssetId, newAudId)
                    idAndLyricsRepo.logRichActivity(
                        action = "replace_audio_file",
                        targetType = "track",
                        targetId = cleanParentCode,
                        details = "Replaced audio file for \"${track.title}\" (Song ID preserved)",
                        previousValue = track.audioAssetId ?: track.audioUrl,
                        newValue = newAudId,
                        result = "success"
                    )
                    _snackbarEvents.tryEmit("Replaced audio for \"${track.title}\" ($newAudId)")
                    onDone(true)
                }.onFailure { err ->
                    idAndLyricsRepo.markAssetFailed(newAudId)
                    _snackbarEvents.tryEmit("Audio uploaded, but metadata update failed (previous audio kept active): ${err.message}")
                    onDone(false)
                }
            }
        }
    }

    fun adminClearTrackMedia(track: Track, clearCover: Boolean, clearAudio: Boolean) {
        if (!requirePrivilegedWrite()) return
        viewModelScope.launch {
            adminRepository.clearTrackMediaReference(track, clearCover, clearAudio)
                .onSuccess { _snackbarEvents.tryEmit("Cleared selected media reference") }
                .onFailure { _snackbarEvents.tryEmit(it.message ?: "Unable to clear media reference") }
        }
    }

    fun adminUpdateTrackTrending(track: Track, trending: Boolean, trendingOrder: Int? = null) {
        if (!requirePrivilegedWrite()) return
        viewModelScope.launch {
            adminRepository.updateTrackTrending(track, trending, trendingOrder)
                .onSuccess {
                    _snackbarEvents.tryEmit(
                        if (trending) "Added \"${track.title}\" to Trending" else "Removed \"${track.title}\" from Trending"
                    )
                }
                .onFailure { _snackbarEvents.tryEmit(it.message ?: "Trending update failed") }
        }
    }

    fun adminMoveTrendingOrder(orderedTrendingIds: List<String>, index: Int, delta: Int) {
        if (!requirePrivilegedWrite()) return
        val target = index + delta
        if (index !in orderedTrendingIds.indices || target !in orderedTrendingIds.indices) return
        val mutable = orderedTrendingIds.toMutableList()
        val item = mutable.removeAt(index)
        mutable.add(target, item)
        viewModelScope.launch {
            adminRepository.reorderTrendingTracks(mutable)
                .onSuccess { _snackbarEvents.tryEmit("Updated Trending placement order") }
                .onFailure { _snackbarEvents.tryEmit(it.message ?: "Failed to reorder Trending") }
        }
    }

    fun adminUpdatePlaylist(
        playlistId: String,
        name: String,
        coverUrl: String?,
        visibility: String
    ) {
        if (!requirePrivilegedWrite()) return
        viewModelScope.launch {
            adminRepository.updatePlaylistAdmin(playlistId, name, coverUrl, visibility)
                .onSuccess { _snackbarEvents.tryEmit("Updated playlist \"$name\"") }
                .onFailure { _snackbarEvents.tryEmit(it.message ?: "Playlist update failed") }
        }
    }

    fun adminSavePlaylistWithMedia(
        playlistId: String?,
        name: String,
        description: String,
        coverUri: Uri?,
        existingCoverUrl: String?,
        visibility: String,
        trackIds: List<String>,
        onDone: (Boolean, String?) -> Unit = { _, _ -> }
    ) {
        if (!requirePrivilegedWrite()) {
            onDone(false, "Admin privileges and unlocked session required.")
            return
        }
        viewModelScope.launch {
            var resolvedCoverUrl = existingCoverUrl
            if (coverUri != null) {
                val upload = runCatching {
                    catalogueRepository.uploadAdminCoverAsset(
                        uri = coverUri,
                        assetId = "playlist_${playlistId ?: firestore.collection("playlists").document().id}",
                        title = name
                    )
                }
                upload.onFailure { err ->
                    val msg = "Playlist cover upload failed: ${err.message}"
                    _snackbarEvents.tryEmit(msg)
                    onDone(false, msg)
                    return@launch
                }.onSuccess { res ->
                    resolvedCoverUrl = res.secureUrl
                }
            }
            adminRepository.createOrUpdatePlaylistAdmin(
                playlistId = playlistId,
                name = name,
                description = description,
                coverUrl = resolvedCoverUrl,
                visibility = visibility,
                trackIds = trackIds
            ).onSuccess {
                _snackbarEvents.tryEmit("Saved playlist \"$name\"")
                onDone(true, null)
            }.onFailure { err ->
                val msg = err.message ?: "Failed to save playlist"
                _snackbarEvents.tryEmit(msg)
                onDone(false, msg)
            }
        }
    }

    fun adminDeletePlaylist(playlistId: String) {
        if (!requirePrivilegedWrite()) return
        viewModelScope.launch {
            adminRepository.deletePlaylistAdmin(playlistId)
                .onSuccess { _snackbarEvents.tryEmit("Deleted playlist") }
                .onFailure { _snackbarEvents.tryEmit(it.message ?: "Playlist delete failed") }
        }
    }

    fun adminSaveArtist(
        artistId: String?,
        name: String,
        genre: String,
        bio: String,
        imageUrl: String?,
        published: Boolean = true,
        verified: Boolean = false,
        trending: Boolean = false
    ) {
        if (!requirePrivilegedWrite()) return
        viewModelScope.launch {
            adminRepository.createOrUpdateArtist(artistId, name, genre, bio, imageUrl, published, verified, trending)
                .onSuccess { _snackbarEvents.tryEmit("Saved artist \"$name\"") }
                .onFailure { _snackbarEvents.tryEmit(it.message ?: "Failed to save artist") }
        }
    }

    fun adminSaveArtistWithMedia(
        artistId: String?,
        name: String,
        genre: String,
        bio: String,
        imageUri: Uri?,
        existingImageUrl: String?,
        published: Boolean,
        verified: Boolean,
        trending: Boolean,
        onDone: (Boolean, String?) -> Unit = { _, _ -> }
    ) {
        if (!requirePrivilegedWrite()) {
            onDone(false, "Admin privileges and unlocked session required.")
            return
        }
        viewModelScope.launch {
            val dashData = (adminDashboardData.value as? UiState.Success)?.data
            val existingArtist = artistId?.let { id -> dashData?.artists?.firstOrNull { it.id == id } }
            val targetDocId = artistId ?: firestore.collection("artists").document().id
            var resolvedUrl = existingImageUrl
            var imageChanged = false
            if (imageUri != null) {
                val upload = runCatching {
                    catalogueRepository.uploadAdminCoverAsset(
                        uri = imageUri,
                        assetId = "artist_${targetDocId}_${System.currentTimeMillis()}",
                        title = name
                    )
                }
                upload.onFailure { err ->
                    val msg = "Artist artwork upload failed: ${err.message}"
                    _snackbarEvents.tryEmit(msg)
                    onDone(false, msg)
                    return@launch
                }.onSuccess { res ->
                    resolvedUrl = res.secureUrl
                    imageChanged = true
                }
            } else if (!existingImageUrl.isNullOrBlank() && existingImageUrl != existingArtist?.imageUrl) {
                imageChanged = true
            }

            val finalImageUrl = resolvedUrl
            val artistCode = existingArtist?.artistCode?.takeIf { it.isNotBlank() }
                ?: idAndLyricsRepo.allocatePermanentId(IdEntityType.ARTIST, targetDocId).getOrElse { err ->
                    val msg = "Could not allocate permanent Artist ID (ARTxxx): ${err.message}. Artist was NOT saved — please retry."
                    _snackbarEvents.tryEmit(msg)
                    onDone(false, msg)
                    return@launch
                }
            val replacingImage = (imageChanged || existingArtist?.imageAssetId.isNullOrBlank()) && !finalImageUrl.isNullOrBlank()
            val newImgAssetId = if (replacingImage) {
                idAndLyricsRepo.registerMediaAsset(
                    entityType = IdEntityType.ARTIST_IMAGE,
                    parentType = "artist",
                    parentDocId = targetDocId,
                    parentCode = artistCode,
                    url = finalImageUrl,
                    previousAssetCode = existingArtist?.imageAssetId
                ).getOrElse { err ->
                    val msg = "Could not allocate Artist Image ID (IMGxxx): ${err.message}. Artist was NOT updated — please retry."
                    _snackbarEvents.tryEmit(msg)
                    onDone(false, msg)
                    return@launch
                }
            } else {
                existingArtist?.imageAssetId
            }

            adminRepository.createOrUpdateArtist(
                artistId = artistId,
                name = name,
                primaryGenre = genre,
                biography = bio,
                imageUrl = resolvedUrl,
                published = published,
                verified = verified,
                trending = trending,
                artistCode = artistCode,
                imageAssetId = newImgAssetId,
                newArtistDocIdOverride = if (artistId.isNullOrBlank()) targetDocId else null
            ).onSuccess {
                if (replacingImage && !newImgAssetId.isNullOrBlank()) {
                    idAndLyricsRepo.confirmAssetReplacement(existingArtist?.imageAssetId, newImgAssetId)
                }
                idAndLyricsRepo.logRichActivity(
                    action = if (artistId.isNullOrBlank()) "create_artist" else "update_artist",
                    targetType = "artist",
                    targetId = artistCode,
                    details = "${if (artistId.isNullOrBlank()) "Created" else "Updated"} artist \"$name\"",
                    previousValue = if (imageChanged) existingArtist?.imageAssetId ?: existingArtist?.imageUrl else null,
                    newValue = if (imageChanged) newImgAssetId ?: resolvedUrl else artistCode,
                    result = "success"
                )
                _snackbarEvents.tryEmit("Saved artist \"$name\" [$artistCode]")
                onDone(true, null)
            }.onFailure { err ->
                if (replacingImage) {
                    idAndLyricsRepo.markAssetFailed(newImgAssetId)
                }
                val msg = err.message ?: "Failed to save artist"
                _snackbarEvents.tryEmit(msg)
                onDone(false, msg)
            }
        }
    }

    fun adminUpdatePopularArtist(artist: Artist, trending: Boolean, popularOrder: Int? = null) {
        if (!requirePrivilegedWrite()) return
        viewModelScope.launch {
            adminRepository.updateArtistPopular(artist, trending, popularOrder)
                .onSuccess {
                    _snackbarEvents.tryEmit(
                        if (trending) "Added \"${artist.name}\" to Popular Artists" else "Removed \"${artist.name}\" from Popular Artists"
                    )
                }
                .onFailure { _snackbarEvents.tryEmit(it.message ?: "Popular Artist update failed") }
        }
    }

    fun adminMovePopularArtistOrder(orderedArtistIds: List<String>, index: Int, delta: Int) {
        if (!requirePrivilegedWrite()) return
        val target = index + delta
        if (index !in orderedArtistIds.indices || target !in orderedArtistIds.indices) return
        val mutable = orderedArtistIds.toMutableList()
        val item = mutable.removeAt(index)
        mutable.add(target, item)
        viewModelScope.launch {
            adminRepository.reorderPopularArtists(mutable)
                .onSuccess { _snackbarEvents.tryEmit("Updated Popular Artists order") }
                .onFailure { _snackbarEvents.tryEmit(it.message ?: "Failed to reorder Popular Artists") }
        }
    }

    fun adminDeleteArtist(artistId: String) {
        if (!requirePrivilegedWrite()) return
        viewModelScope.launch {
            val dashData = (adminDashboardData.value as? UiState.Success)?.data
            val artist = dashData?.artists?.firstOrNull { it.id == artistId }
            if (artist == null) {
                _snackbarEvents.tryEmit("Artist record not found. Refresh and retry.")
                return@launch
            }
            val linkedSongsCount = dashData.tracks.count {
                it.artistId == artist.id ||
                    (!artist.artistCode.isNullOrBlank() && it.artistCode.equals(artist.artistCode, ignoreCase = true)) ||
                    it.artistName.trim().equals(artist.name.trim(), ignoreCase = true)
            }
            val summary = buildList {
                add("Linked songs preserved: $linkedSongsCount")
                artist.imageAssetId?.takeIf { it.isNotBlank() }?.let { add("Image: $it") }
            }.joinToString(", ")
            val restorableJson = runCatching {
                JSONObject().apply {
                    put("id", artist.id)
                    put("name", artist.name)
                    put("primaryGenre", artist.primaryGenre)
                    put("biography", artist.biography.take(2000))
                    artist.country?.let { put("country", it) }
                    artist.imageUrl?.let { put("imageUrl", it) }
                    put("published", artist.published)
                    put("verified", artist.verified)
                    put("trending", artist.trending)
                    artist.artistCode?.let { put("artistCode", it) }
                    artist.imageAssetId?.let { put("imageAssetId", it) }
                }.toString().take(15_000)
            }.getOrNull()

            // Phase 7: Tombstone MUST succeed BEFORE deleting the artist record.
            val delCode = idAndLyricsRepo.recordDeletionTombstone(
                entityType = IdEntityType.ARTIST,
                entityCode = artist.artistCode.orEmpty(),
                entityDocId = artist.id,
                displayName = artist.name,
                relatedSummary = summary,
                restorableJson = restorableJson
            ).getOrElse { err ->
                _snackbarEvents.tryEmit("Deletion aborted: could not create permanent DEL tombstone (${err.message}). Artist was NOT deleted.")
                return@launch
            }

            adminRepository.deleteArtist(artistId)
                .onSuccess {
                    artist.imageAssetId?.let { idAndLyricsRepo.markRegistryStatus(it, "deleted") }
                    idAndLyricsRepo.logRichActivity(
                        action = "delete_artist",
                        targetType = "artist",
                        targetId = artist.artistCode ?: artist.id,
                        details = "Deleted artist \"${artist.name}\" ($summary) • Tombstone: $delCode",
                        previousValue = artist.artistCode ?: artist.id,
                        newValue = delCode,
                        result = "success"
                    )
                    _snackbarEvents.tryEmit("Artist deleted ($delCode; ID retired; $linkedSongsCount linked song(s) preserved)")
                }
                .onFailure { err ->
                    idAndLyricsRepo.logRichActivity(
                        action = "delete_artist",
                        targetType = "artist",
                        targetId = artist.artistCode ?: artist.id,
                        details = "Failed deleting artist \"${artist.name}\" after tombstone $delCode: ${err.message}",
                        previousValue = artist.artistCode ?: artist.id,
                        result = "failed"
                    )
                    _snackbarEvents.tryEmit("Delete failed (retry needed; tombstone $delCode recorded): ${err.message}")
                }
        }
    }

    fun adminRestoreDeletedRecord(entry: com.example.data.idmanagement.DeletedRecordEntry) {
        if (!requirePrivilegedWrite()) return
        val rawJson = entry.restorableJson?.takeIf { it.isNotBlank() }
        if (rawJson == null) {
            _snackbarEvents.tryEmit("This legacy tombstone has no snapshot payload available to restore.")
            return
        }
        viewModelScope.launch {
            runCatching {
                val obj = JSONObject(rawJson)
                when (entry.entityType.lowercase()) {
                    "song" -> {
                        val docId = obj.optString("id").ifBlank { entry.entityDocId }
                        val songCode = obj.optString("songCode").takeIf { it.isNotBlank() }
                            ?: entry.entityCode.takeIf { IdEntityType.SONG.isValidCode(it) }
                        adminRepository.adminCreateTrack(
                            title = obj.optString("title", entry.displayName),
                            artistName = obj.optString("artistName", "Unknown Artist"),
                            genre = obj.optString("genre", "Other"),
                            audioUrl = obj.optString("audioUrl", ""),
                            coverUrl = obj.optString("coverUrl").takeIf { it.isNotBlank() },
                            lyrics = obj.optString("lyrics").takeIf { it.isNotBlank() },
                            durationMs = obj.optLong("durationMs", 0L),
                            featured = obj.optBoolean("featured", false),
                            trending = obj.optBoolean("trending", false),
                            downloadable = obj.optBoolean("downloadable", true),
                            instrumental = obj.optBoolean("instrumental", false),
                            album = obj.optString("album", ""),
                            trackIdOverride = docId,
                            audioPublicId = obj.optString("audioPublicId").takeIf { it.isNotBlank() },
                            coverPublicId = obj.optString("coverPublicId").takeIf { it.isNotBlank() },
                            audioFormat = obj.optString("audioFormat").takeIf { it.isNotBlank() },
                            audioBytes = obj.optLong("audioBytes", -1L).takeIf { it >= 0L },
                            status = TrackStatus.DRAFT.value,
                            publicAccess = false,
                            releaseDate = obj.optString("releaseDate").takeIf { it.isNotBlank() },
                            songCode = songCode,
                            audioAssetId = obj.optString("audioAssetId").takeIf { it.isNotBlank() },
                            coverAssetId = obj.optString("coverAssetId").takeIf { it.isNotBlank() },
                            artistId = obj.optString("artistId").takeIf { it.isNotBlank() },
                            artistCode = obj.optString("artistCode").takeIf { it.isNotBlank() },
                            writeActivityLog = false
                        ).getOrThrow()
                        songCode?.let { idAndLyricsRepo.markRegistryStatus(it, "active") }
                        idAndLyricsRepo.logRichActivity(
                            action = "restore_track",
                            targetType = "track",
                            targetId = songCode ?: docId,
                            details = "Restored song \"${obj.optString("title")}\" from ${entry.deletedCode} as DRAFT (original ID retained)",
                            previousValue = entry.deletedCode,
                            newValue = songCode ?: docId,
                            result = "success"
                        )
                        "Restored song ${songCode ?: docId} as Draft (review before publishing)"
                    }
                    "artist" -> {
                        val docId = obj.optString("id").ifBlank { entry.entityDocId }
                        val artistCode = obj.optString("artistCode").takeIf { it.isNotBlank() }
                            ?: entry.entityCode.takeIf { IdEntityType.ARTIST.isValidCode(it) }
                        adminRepository.createOrUpdateArtist(
                            artistId = null,
                            name = obj.optString("name", entry.displayName),
                            primaryGenre = obj.optString("primaryGenre", "Afrobeats"),
                            biography = obj.optString("biography", ""),
                            imageUrl = obj.optString("imageUrl").takeIf { it.isNotBlank() },
                            published = false,
                            verified = obj.optBoolean("verified", false),
                            trending = false,
                            country = obj.optString("country").takeIf { it.isNotBlank() },
                            artistCode = artistCode,
                            imageAssetId = obj.optString("imageAssetId").takeIf { it.isNotBlank() },
                            newArtistDocIdOverride = docId,
                            writeActivityLog = false
                        ).getOrThrow()
                        artistCode?.let { idAndLyricsRepo.markRegistryStatus(it, "active") }
                        idAndLyricsRepo.logRichActivity(
                            action = "restore_artist",
                            targetType = "artist",
                            targetId = artistCode ?: docId,
                            details = "Restored artist \"${obj.optString("name")}\" from ${entry.deletedCode} as unpublished (original ID retained)",
                            previousValue = entry.deletedCode,
                            newValue = artistCode ?: docId,
                            result = "success"
                        )
                        "Restored artist ${artistCode ?: docId} (unpublished — review before publishing)"
                    }
                    else -> error("Restore is only supported for song and artist records.")
                }
            }.onSuccess { msg ->
                _snackbarEvents.tryEmit(msg)
            }.onFailure { err ->
                _snackbarEvents.tryEmit("Restore failed: ${err.message}")
            }
        }
    }

    fun adminCreateGenre(name: String) {
        adminSaveGenre(genreId = null, name = name, description = "", published = true)
    }

    fun adminSaveGenre(
        genreId: String?,
        name: String,
        description: String,
        published: Boolean,
        onDone: (Boolean, String?) -> Unit = { _, _ -> }
    ) {
        if (!requirePrivilegedWrite()) {
            onDone(false, "Admin privileges required.")
            return
        }
        viewModelScope.launch {
            adminRepository.saveGenre(genreId, name, description, published)
                .onSuccess {
                    _snackbarEvents.tryEmit("Saved genre \"$name\"")
                    onDone(true, null)
                }
                .onFailure { err ->
                    val msg = err.message ?: "Failed to save genre"
                    _snackbarEvents.tryEmit(msg)
                    onDone(false, msg)
                }
        }
    }

    fun adminDeleteGenre(genreId: String) {
        if (!requirePrivilegedWrite()) return
        viewModelScope.launch {
            adminRepository.deleteGenre(genreId)
                .onSuccess { _snackbarEvents.tryEmit("Genre removed") }
                .onFailure { _snackbarEvents.tryEmit(it.message ?: "Delete failed") }
        }
    }

    fun adminRestrictUser(userId: String, reason: String) {
        if (!requirePrivilegedWrite()) return
        viewModelScope.launch {
            adminRepository.restrictUserAccount(userId, reason)
                .onSuccess { _snackbarEvents.tryEmit("Account restricted in Firestore Rules") }
                .onFailure { _snackbarEvents.tryEmit(it.message ?: "Failed to restrict account") }
        }
    }

    fun adminRestoreUser(userId: String) {
        if (!requirePrivilegedWrite()) return
        viewModelScope.launch {
            adminRepository.restoreUserAccount(userId)
                .onSuccess { _snackbarEvents.tryEmit("Restored user account permissions") }
                .onFailure { _snackbarEvents.tryEmit(it.message ?: "Failed to restore account") }
        }
    }

    fun adminPublishAnnouncement(title: String, message: String) {
        if (!requirePrivilegedWrite()) return
        viewModelScope.launch {
            adminRepository.publishAnnouncement(title, message)
                .onSuccess { _snackbarEvents.tryEmit("Announcement published") }
                .onFailure { _snackbarEvents.tryEmit(it.message ?: "Failed to publish") }
        }
    }

    fun adminManageAnnouncement(
        announcementId: String?,
        title: String,
        message: String,
        published: Boolean,
        delete: Boolean = false
    ) {
        if (!requirePrivilegedWrite()) return
        viewModelScope.launch {
            adminRepository.manageAnnouncement(announcementId, title, message, published, delete)
                .onSuccess {
                    _snackbarEvents.tryEmit(if (delete) "Announcement deleted" else "Announcement saved")
                }
                .onFailure { _snackbarEvents.tryEmit(it.message ?: "Announcement update failed") }
        }
    }

    fun adminSendNotification(targetUserId: String?, title: String, message: String, category: String) {
        val audience = if (!targetUserId.isNullOrBlank()) "specific_listener" else "all_listeners"
        adminSendAudienceNotification(audience, targetUserId, title, message, category)
    }

    fun adminSendAudienceNotification(
        audience: String,
        targetUserId: String?,
        title: String,
        message: String,
        category: String
    ) {
        if (!requirePrivilegedWrite()) return
        viewModelScope.launch {
            adminRepository.sendAudienceNotification(audience, targetUserId, title, message, category)
                .onSuccess { count ->
                    _snackbarEvents.tryEmit("Stored in-app alert in Firestore for $count account(s)")
                }
                .onFailure { _snackbarEvents.tryEmit(it.message ?: "Notification failed") }
        }
    }

    fun adminResolveReport(reportId: String, resolutionNote: String = "Reviewed by Vishify UG Admin") {
        if (!requirePrivilegedWrite()) return
        viewModelScope.launch {
            adminRepository.resolveReport(reportId, resolutionNote)
                .onSuccess { _snackbarEvents.tryEmit("Report marked resolved") }
                .onFailure { _snackbarEvents.tryEmit(it.message ?: "Action failed") }
        }
    }

    fun adminUpdateMissingSongRequest(
        request: MissingSongRequest,
        status: MissingSongRequestStatus,
        adminNote: String,
        fulfilledTrackId: String? = null,
        onDone: (Boolean) -> Unit = {}
    ) {
        if (!requirePrivilegedWrite()) {
            onDone(false)
            return
        }
        viewModelScope.launch {
            adminRepository.updateMissingSongRequestStatus(
                request = request,
                status = status,
                adminNote = adminNote,
                fulfilledTrackId = fulfilledTrackId
            ).onSuccess {
                _snackbarEvents.tryEmit("Request marked ${status.label}")
                onDone(true)
            }.onFailure { err ->
                _snackbarEvents.tryEmit(err.message ?: "Failed to update request")
                onDone(false)
            }
        }
    }

    fun adminDeleteMissingSongRequest(requestId: String) {
        if (!requirePrivilegedWrite()) return
        viewModelScope.launch {
            adminRepository.deleteMissingSongRequest(requestId)
                .onSuccess { _snackbarEvents.tryEmit("Missing song request deleted") }
                .onFailure { _snackbarEvents.tryEmit(it.message ?: "Failed to delete request") }
        }
    }

    fun adminUpsertMember(uid: String, email: String, role: String, active: Boolean) {
        if (!requirePrivilegedWrite(requiresSuperAdmin = true)) return
        viewModelScope.launch {
            adminRepository.upsertAdminMember(uid, email, role, active)
                .onSuccess { _snackbarEvents.tryEmit("Saved admin role for $email") }
                .onFailure { _snackbarEvents.tryEmit(it.message ?: "Failed to save admin") }
        }
    }

    fun adminRevokeMember(uid: String) {
        if (!requirePrivilegedWrite(requiresSuperAdmin = true)) return
        viewModelScope.launch {
            adminRepository.revokeAdminMember(uid)
                .onSuccess { _snackbarEvents.tryEmit("Revoked admin access") }
                .onFailure { _snackbarEvents.tryEmit(it.message ?: "Failed to revoke admin") }
        }
    }

    fun adminUpdatePlatformConfig(config: PlatformConfig) {
        if (!requirePrivilegedWrite(requiresSuperAdmin = true)) return
        viewModelScope.launch {
            adminRepository.updatePlatformConfig(config)
                .onSuccess { _snackbarEvents.tryEmit("Platform settings updated") }
                .onFailure { _snackbarEvents.tryEmit(it.message ?: "Failed to update settings") }
        }
    }

    fun saveMusicTrack(
        title: String,
        artist: String,
        album: String,
        durationSeconds: Long,
        audioUrl: String,
        isPublic: Boolean,
        genre: String = "Afrobeat",
        coverUrl: String? = null,
        onDone: () -> Unit = {}
    ) {
        viewModelScope.launch {
            val activeProfile = (userProfile.value as? UiState.Success)?.data
            if (activeProfile?.isRestricted == true) {
                val reason = activeProfile.restrictionReason?.takeIf { it.isNotBlank() }
                    ?: "Uploads are restricted for your account."
                _snackbarEvents.tryEmit("Account restricted: $reason")
                return@launch
            }
            val resolvedAccess = if (_adminAccess.value.isAdmin) {
                _adminAccess.value
            } else {
                catalogueRepository.checkAdminAccess(forceRefreshToken = false).also { _adminAccess.value = it }
            }
            val hasAdminControl = resolvedAccess.isAdmin
            val cfg = platformConfig.value
            if (!cfg.uploadsEnabled && !hasAdminControl) {
                _snackbarEvents.tryEmit("Uploads are temporarily paused by platform administrators.")
                return@launch
            }
            val musicTrack = MusicTrack(
                title = title,
                artist = artist,
                album = album,
                genre = genre.trim().ifEmpty { "Afrobeat" },
                coverUrl = coverUrl?.trim()?.takeIf { it.isNotEmpty() },
                duration = durationSeconds.coerceAtLeast(0L) * 1000L,
                audioUrl = audioUrl,
                publicAccess = isPublic
            )
            musicTrackRepository.storeMusicTrack(musicTrack, isAdminUser = hasAdminControl)
                .onSuccess {
                    val statusMsg = when {
                        !isPublic -> "Saved private track \"$title\""
                        hasAdminControl -> "Published \"$title\" to shared Vishify UG catalogue"
                        else -> "Submitted \"$title\" for admin approval"
                    }
                    _snackbarEvents.tryEmit(statusMsg)
                    onDone()
                }
                .onFailure {
                    _snackbarEvents.tryEmit(it.message ?: "Failed to save track")
                }
        }
    }

    private val _bulkSongsImportState = MutableStateFlow(BulkImportState())
    val bulkSongsImportState: StateFlow<BulkImportState> = _bulkSongsImportState.asStateFlow()

    private val _bulkArtistsImportState = MutableStateFlow(BulkImportState())
    val bulkArtistsImportState: StateFlow<BulkImportState> = _bulkArtistsImportState.asStateFlow()

    fun resetBulkSongsImportState() {
        if (!_bulkSongsImportState.value.isRunning) {
            _bulkSongsImportState.value = BulkImportState()
        }
    }

    fun resetBulkArtistsImportState() {
        if (!_bulkArtistsImportState.value.isRunning) {
            _bulkArtistsImportState.value = BulkImportState()
        }
    }

    fun adminBulkImportSongs(
        rows: List<BulkSongRow>,
        skipDuplicates: Boolean
    ) {
        if (!requirePrivilegedWrite()) {
            _bulkSongsImportState.value = BulkImportState(
                finished = true,
                summaryMessage = "Unlock Super Admin with Master Passcode to import songs."
            )
            return
        }
        if (_bulkSongsImportState.value.isRunning) return
        if (rows.isEmpty()) {
            _snackbarEvents.tryEmit("No songs staged for import.")
            return
        }

        viewModelScope.launch {
            val outcomes = mutableListOf<BulkRowOutcome>()
            var created = 0
            var skipped = 0
            var failed = 0

            _bulkSongsImportState.value = BulkImportState(
                isRunning = true,
                totalCount = rows.size,
                currentStatusText = "Starting bulk songs import (${rows.size} row(s))..."
            )

            rows.forEachIndexed { index, row ->
                val label = listOf(row.title, row.artist).filter { it.isNotBlank() }.joinToString(" — ")
                    .ifBlank { "Row ${row.rowNumber}" }

                if (row.validationError != null) {
                    failed++
                    outcomes.add(BulkRowOutcome(row.rowNumber, label, BulkRowStatus.INVALID, row.validationError))
                    _bulkSongsImportState.value = BulkImportState(
                        isRunning = true,
                        totalCount = rows.size,
                        processedCount = index + 1,
                        createdCount = created,
                        skippedCount = skipped,
                        failedCount = failed,
                        currentStatusText = "Row ${row.rowNumber} invalid: ${row.validationError}",
                        outcomes = outcomes.toList()
                    )
                    return@forEachIndexed
                }

                if (row.needsReview && !row.approved) {
                    skipped++
                    outcomes.add(
                        BulkRowOutcome(
                            row.rowNumber,
                            label,
                            BulkRowStatus.SKIPPED,
                            "Pending admin review — approve or select the artist before importing."
                        )
                    )
                    _bulkSongsImportState.value = BulkImportState(
                        isRunning = true,
                        totalCount = rows.size,
                        processedCount = index + 1,
                        createdCount = created,
                        skippedCount = skipped,
                        failedCount = failed,
                        currentStatusText = "Skipped \"$label\" (needs review)",
                        outcomes = outcomes.toList()
                    )
                    return@forEachIndexed
                }

                if (skipDuplicates && row.isDuplicate) {
                    skipped++
                    outcomes.add(BulkRowOutcome(row.rowNumber, label, BulkRowStatus.SKIPPED, "Duplicate skipped (already exists or repeated in batch)."))
                    _bulkSongsImportState.value = BulkImportState(
                        isRunning = true,
                        totalCount = rows.size,
                        processedCount = index + 1,
                        createdCount = created,
                        skippedCount = skipped,
                        failedCount = failed,
                        currentStatusText = "Skipped duplicate \"$label\"",
                        outcomes = outcomes.toList()
                    )
                    return@forEachIndexed
                }

                val draftId = firestore.collection("tracks").document().id
                var resolvedAudioUrl = row.audioHttpsUrl.trim()
                var resolvedDurationMs = 0L
                var audioPublicId: String? = null
                var audioFormat: String? = null
                var audioBytes: Long? = null

                if (row.matchedAudioUri != null) {
                    _bulkSongsImportState.value = _bulkSongsImportState.value.copy(
                        currentStatusText = "Uploading audio (${index + 1}/${rows.size}): $label"
                    )
                    val uploadResult = runCatching {
                        catalogueRepository.uploadAdminAudioAsset(
                            uri = row.matchedAudioUri,
                            trackId = draftId,
                            title = row.title,
                            artistName = row.artist
                        ) { pct ->
                            _bulkSongsImportState.value = _bulkSongsImportState.value.copy(
                                currentStatusText = "Uploading audio (${index + 1}/${rows.size}) ${(pct * 100).toInt()}%: $label"
                            )
                        }
                    }
                    val uploaded = uploadResult.getOrElse { err ->
                        if (err is CancellationException) throw err
                        failed++
                        val errMsg = "Audio upload failed: ${err.message ?: "Cloudinary error"}"
                        outcomes.add(BulkRowOutcome(row.rowNumber, label, BulkRowStatus.FAILED, errMsg))
                        _bulkSongsImportState.value = BulkImportState(
                            isRunning = true,
                            totalCount = rows.size,
                            processedCount = index + 1,
                            createdCount = created,
                            skippedCount = skipped,
                            failedCount = failed,
                            currentStatusText = errMsg,
                            outcomes = outcomes.toList()
                        )
                        return@forEachIndexed
                    }
                    resolvedAudioUrl = uploaded.secureUrl
                    resolvedDurationMs = uploaded.durationMs
                    audioPublicId = uploaded.publicId.takeIf { it.isNotBlank() }
                    audioFormat = uploaded.format
                    audioBytes = uploaded.bytes.takeIf { it > 0L }
                }

                _bulkSongsImportState.value = _bulkSongsImportState.value.copy(
                    currentStatusText = "Allocating Song ID (${index + 1}/${rows.size}): $label"
                )
                val allocatedSongCode = idAndLyricsRepo.allocatePermanentId(IdEntityType.SONG, draftId).getOrElse { err ->
                    failed++
                    outcomes.add(
                        BulkRowOutcome(row.rowNumber, label, BulkRowStatus.FAILED, "Song ID allocation failed (retry): ${err.message}")
                    )
                    _bulkSongsImportState.value = BulkImportState(
                        isRunning = true,
                        totalCount = rows.size,
                        processedCount = index + 1,
                        createdCount = created,
                        skippedCount = skipped,
                        failedCount = failed,
                        currentStatusText = "Row ${row.rowNumber} ID allocation failed",
                        outcomes = outcomes.toList()
                    )
                    return@forEachIndexed
                }
                val audioAssetId = if (resolvedAudioUrl.isNotBlank()) {
                    idAndLyricsRepo.registerMediaAsset(
                        entityType = IdEntityType.AUDIO,
                        parentType = "song",
                        parentDocId = draftId,
                        parentCode = allocatedSongCode,
                        url = resolvedAudioUrl,
                        publicId = audioPublicId,
                        format = audioFormat,
                        bytes = audioBytes
                    ).getOrElse { err ->
                        failed++
                        outcomes.add(
                            BulkRowOutcome(row.rowNumber, label, BulkRowStatus.FAILED, "Audio asset ID failed (retry): ${err.message}")
                        )
                        _bulkSongsImportState.value = BulkImportState(
                            isRunning = true,
                            totalCount = rows.size,
                            processedCount = index + 1,
                            createdCount = created,
                            skippedCount = skipped,
                            failedCount = failed,
                            currentStatusText = "Row ${row.rowNumber} audio asset registration failed",
                            outcomes = outcomes.toList()
                        )
                        return@forEachIndexed
                    }
                } else null
                val approvedCoverUrl = row.coverArtworkUrl?.takeIf { row.coverApproved && it.isNotBlank() }
                val coverAssetId = if (!approvedCoverUrl.isNullOrBlank()) {
                    idAndLyricsRepo.registerMediaAsset(
                        entityType = IdEntityType.COVER,
                        parentType = "song",
                        parentDocId = draftId,
                        parentCode = allocatedSongCode,
                        url = approvedCoverUrl.trim()
                    ).getOrElse { err ->
                        idAndLyricsRepo.markAssetFailed(audioAssetId)
                        failed++
                        outcomes.add(
                            BulkRowOutcome(row.rowNumber, label, BulkRowStatus.FAILED, "Cover asset ID failed (retry): ${err.message}")
                        )
                        _bulkSongsImportState.value = BulkImportState(
                            isRunning = true,
                            totalCount = rows.size,
                            processedCount = index + 1,
                            createdCount = created,
                            skippedCount = skipped,
                            failedCount = failed,
                            currentStatusText = "Row ${row.rowNumber} cover asset registration failed",
                            outcomes = outcomes.toList()
                        )
                        return@forEachIndexed
                    }
                } else null

                val currentArtists = (adminDashboardData.value as? UiState.Success)?.data?.artists.orEmpty()
                val matchedArtist = (row.primaryArtistId ?: row.matchedArtistId)
                    ?.takeIf { it.isNotBlank() }
                    ?.let { targetId -> currentArtists.firstOrNull { it.id == targetId } }
                    ?: com.example.data.bulkimport.BulkFilenameParser.resolveUniqueArtistByNormalizedName(
                        name = row.artist,
                        existingArtists = currentArtists
                    )

                _bulkSongsImportState.value = _bulkSongsImportState.value.copy(
                    currentStatusText = "Saving to Firestore (${index + 1}/${rows.size}): $label"
                )

                val resolvedStatus = if (row.published) TrackStatus.APPROVED.value else TrackStatus.DRAFT.value
                val resolvedPublic = row.published && row.publicAccess

                adminRepository.adminCreateTrack(
                    title = row.title,
                    artistName = row.artist,
                    genre = row.genre,
                    audioUrl = resolvedAudioUrl,
                    coverUrl = approvedCoverUrl,
                    lyrics = row.lyricsLrc,
                    durationMs = resolvedDurationMs,
                    featured = row.featured,
                    trending = row.trending,
                    downloadable = row.downloadable,
                    instrumental = row.instrumental,
                    album = row.album,
                    trackIdOverride = draftId,
                    audioPublicId = audioPublicId,
                    audioFormat = audioFormat,
                    audioBytes = audioBytes,
                    status = resolvedStatus,
                    publicAccess = resolvedPublic,
                    releaseDate = row.releaseDate,
                    songCode = allocatedSongCode,
                    audioAssetId = audioAssetId,
                    coverAssetId = coverAssetId,
                    artistId = matchedArtist?.id,
                    artistCode = matchedArtist?.artistCode,
                    writeActivityLog = false,
                    primaryArtistId = row.primaryArtistId ?: matchedArtist?.id,
                    artistCredits = row.artistCredits,
                    coverSourceUrl = if (approvedCoverUrl != null) row.coverSourceUrl else null,
                    coverSourceProvider = if (approvedCoverUrl != null) row.coverProvider else null,
                    coverAttribution = if (approvedCoverUrl != null) row.coverAttribution else null
                ).onSuccess {
                    if (!row.instrumental && !row.lyricsLrc.isNullOrBlank()) {
                        idAndLyricsRepo.saveLyricsForTrack(
                            track = Track(
                                id = draftId,
                                title = row.title,
                                artistName = row.artist,
                                songCode = allocatedSongCode
                            ),
                            content = row.lyricsLrc,
                            publishImmediately = true,
                            reason = "Bulk songs import"
                        )
                    }
                    created++
                    val idNote = listOfNotNull(allocatedSongCode, audioAssetId, coverAssetId).joinToString(", ")
                    val note = (if (resolvedPublic) "Published" else "Saved as draft") +
                        if (idNote.isNotBlank()) " • $idNote" else ""
                    outcomes.add(BulkRowOutcome(row.rowNumber, label, BulkRowStatus.SUCCEEDED, note, generatedCode = allocatedSongCode))
                }.onFailure { err ->
                    failed++
                    outcomes.add(
                        BulkRowOutcome(
                            row.rowNumber,
                            label,
                            BulkRowStatus.FAILED,
                            err.message ?: "Firestore write failed"
                        )
                    )
                }

                _bulkSongsImportState.value = BulkImportState(
                    isRunning = true,
                    totalCount = rows.size,
                    processedCount = index + 1,
                    createdCount = created,
                    skippedCount = skipped,
                    failedCount = failed,
                    currentStatusText = "Processed ${index + 1}/${rows.size} songs...",
                    outcomes = outcomes.toList()
                )
            }

            val summary = "Bulk songs import finished: $created created, $skipped skipped, $failed failed."
            adminRepository.logBulkImportSummary(
                action = "bulk_import_songs",
                targetType = "track",
                targetId = "bulk_${System.currentTimeMillis()}",
                details = summary
            )
            _bulkSongsImportState.value = BulkImportState(
                isRunning = false,
                totalCount = rows.size,
                processedCount = rows.size,
                createdCount = created,
                skippedCount = skipped,
                failedCount = failed,
                currentStatusText = summary,
                outcomes = outcomes.toList(),
                finished = true,
                summaryMessage = summary
            )
            _snackbarEvents.tryEmit(summary)
        }
    }

    fun adminBulkImportArtists(
        rows: List<BulkArtistRow>,
        updateExisting: Boolean
    ) {
        if (!requirePrivilegedWrite()) {
            _bulkArtistsImportState.value = BulkImportState(
                finished = true,
                summaryMessage = "Unlock Super Admin with Master Passcode to import artists."
            )
            return
        }
        if (_bulkArtistsImportState.value.isRunning) return
        if (rows.isEmpty()) {
            _snackbarEvents.tryEmit("No artists staged for import.")
            return
        }

        viewModelScope.launch {
            val outcomes = mutableListOf<BulkRowOutcome>()
            var created = 0
            var updated = 0
            var skipped = 0
            var failed = 0

            _bulkArtistsImportState.value = BulkImportState(
                isRunning = true,
                totalCount = rows.size,
                currentStatusText = "Starting bulk artists import (${rows.size} row(s))..."
            )

            rows.forEachIndexed { index, row ->
                val label = row.name.ifBlank { "Row ${row.rowNumber}" }

                if (row.validationError != null) {
                    failed++
                    outcomes.add(BulkRowOutcome(row.rowNumber, label, BulkRowStatus.INVALID, row.validationError))
                    _bulkArtistsImportState.value = BulkImportState(
                        isRunning = true,
                        totalCount = rows.size,
                        processedCount = index + 1,
                        createdCount = created,
                        updatedCount = updated,
                        skippedCount = skipped,
                        failedCount = failed,
                        currentStatusText = "Row ${row.rowNumber} invalid: ${row.validationError}",
                        outcomes = outcomes.toList()
                    )
                    return@forEachIndexed
                }

                if (row.isExisting && !updateExisting) {
                    skipped++
                    outcomes.add(BulkRowOutcome(row.rowNumber, label, BulkRowStatus.SKIPPED, "Existing artist skipped."))
                    _bulkArtistsImportState.value = BulkImportState(
                        isRunning = true,
                        totalCount = rows.size,
                        processedCount = index + 1,
                        createdCount = created,
                        updatedCount = updated,
                        skippedCount = skipped,
                        failedCount = failed,
                        currentStatusText = "Skipped existing artist \"$label\"",
                        outcomes = outcomes.toList()
                    )
                    return@forEachIndexed
                }

                _bulkArtistsImportState.value = _bulkArtistsImportState.value.copy(
                    currentStatusText = "Saving artist (${index + 1}/${rows.size}): $label"
                )

                val targetId = if (updateExisting) row.existingArtistId else null
                val newDocId = if (targetId == null) firestore.collection("artists").document().id else targetId
                val existingArtistObj = targetId?.let { id ->
                    (adminDashboardData.value as? UiState.Success)?.data?.artists?.firstOrNull { it.id == id }
                }
                val allocatedArtistCode = existingArtistObj?.artistCode?.takeIf { it.isNotBlank() }
                    ?: idAndLyricsRepo.allocatePermanentId(IdEntityType.ARTIST, newDocId).getOrElse { err ->
                        failed++
                        outcomes.add(
                            BulkRowOutcome(row.rowNumber, label, BulkRowStatus.FAILED, "Artist ID allocation failed (retry): ${err.message}")
                        )
                        _bulkArtistsImportState.value = BulkImportState(
                            isRunning = true,
                            totalCount = rows.size,
                            processedCount = index + 1,
                            createdCount = created,
                            updatedCount = updated,
                            skippedCount = skipped,
                            failedCount = failed,
                            currentStatusText = "Row ${row.rowNumber} Artist ID allocation failed",
                            outcomes = outcomes.toList()
                        )
                        return@forEachIndexed
                    }
                val replacingArtistImg = !row.artistPhotoUrl.isNullOrBlank() &&
                    (existingArtistObj?.imageAssetId.isNullOrBlank() || row.artistPhotoUrl.trim() != existingArtistObj?.imageUrl?.trim())
                val newImgAssetId = if (replacingArtistImg) {
                    idAndLyricsRepo.registerMediaAsset(
                        entityType = IdEntityType.ARTIST_IMAGE,
                        parentType = "artist",
                        parentDocId = newDocId,
                        parentCode = allocatedArtistCode,
                        url = row.artistPhotoUrl!!.trim(),
                        previousAssetCode = existingArtistObj?.imageAssetId
                    ).getOrElse { err ->
                        failed++
                        outcomes.add(
                            BulkRowOutcome(row.rowNumber, label, BulkRowStatus.FAILED, "Artist image ID failed (retry): ${err.message}")
                        )
                        _bulkArtistsImportState.value = BulkImportState(
                            isRunning = true,
                            totalCount = rows.size,
                            processedCount = index + 1,
                            createdCount = created,
                            updatedCount = updated,
                            skippedCount = skipped,
                            failedCount = failed,
                            currentStatusText = "Row ${row.rowNumber} image asset registration failed",
                            outcomes = outcomes.toList()
                        )
                        return@forEachIndexed
                    }
                } else {
                    existingArtistObj?.imageAssetId
                }

                adminRepository.createOrUpdateArtist(
                    artistId = targetId,
                    name = row.name,
                    primaryGenre = row.primaryGenre,
                    biography = row.biography,
                    imageUrl = row.artistPhotoUrl,
                    published = row.published,
                    verified = row.verified,
                    trending = row.popular,
                    country = row.country,
                    artistCode = allocatedArtistCode,
                    imageAssetId = newImgAssetId,
                    newArtistDocIdOverride = if (targetId == null) newDocId else null,
                    writeActivityLog = false
                ).onSuccess {
                    if (replacingArtistImg && !newImgAssetId.isNullOrBlank()) {
                        idAndLyricsRepo.confirmAssetReplacement(existingArtistObj?.imageAssetId, newImgAssetId)
                    }
                    val idNote = listOfNotNull(allocatedArtistCode, newImgAssetId).joinToString(", ")
                    if (targetId != null) {
                        updated++
                        outcomes.add(
                            BulkRowOutcome(
                                row.rowNumber,
                                label,
                                BulkRowStatus.UPDATED,
                                "Updated artist profile${if (idNote.isNotBlank()) " • $idNote" else ""}",
                                generatedCode = allocatedArtistCode
                            )
                        )
                    } else {
                        created++
                        outcomes.add(
                            BulkRowOutcome(
                                row.rowNumber,
                                label,
                                BulkRowStatus.SUCCEEDED,
                                "Created artist profile${if (idNote.isNotBlank()) " • $idNote" else ""}",
                                generatedCode = allocatedArtistCode
                            )
                        )
                    }
                }.onFailure { err ->
                    failed++
                    outcomes.add(
                        BulkRowOutcome(
                            row.rowNumber,
                            label,
                            BulkRowStatus.FAILED,
                            err.message ?: "Firestore write failed"
                        )
                    )
                }

                _bulkArtistsImportState.value = BulkImportState(
                    isRunning = true,
                    totalCount = rows.size,
                    processedCount = index + 1,
                    createdCount = created,
                    updatedCount = updated,
                    skippedCount = skipped,
                    failedCount = failed,
                    currentStatusText = "Processed ${index + 1}/${rows.size} artists...",
                    outcomes = outcomes.toList()
                )
            }

            val summary = "Bulk artists import finished: $created created, $updated updated, $skipped skipped, $failed failed."
            adminRepository.logBulkImportSummary(
                action = "bulk_import_artists",
                targetType = "artist",
                targetId = "bulk_${System.currentTimeMillis()}",
                details = summary
            )
            _bulkArtistsImportState.value = BulkImportState(
                isRunning = false,
                totalCount = rows.size,
                processedCount = rows.size,
                createdCount = created,
                updatedCount = updated,
                skippedCount = skipped,
                failedCount = failed,
                currentStatusText = summary,
                outcomes = outcomes.toList(),
                finished = true,
                summaryMessage = summary
            )
            _snackbarEvents.tryEmit(summary)
        }
    }

    // -------------------------------------------------------------------------
    // Super Admin ID Management, Legacy Migration, Lyrics & Catalogue Audit
    // -------------------------------------------------------------------------

    private val _migrationReportState = MutableStateFlow<LegacyMigrationReport?>(null)
    val migrationReportState: StateFlow<LegacyMigrationReport?> = _migrationReportState.asStateFlow()

    private val _isMigrationRunning = MutableStateFlow(false)
    val isMigrationRunning: StateFlow<Boolean> = _isMigrationRunning.asStateFlow()

    private val _migrationStatusText = MutableStateFlow("")
    val migrationStatusText: StateFlow<String> = _migrationStatusText.asStateFlow()

    private val _catalogueAuditState = MutableStateFlow(CatalogueAuditState())
    val catalogueAuditState: StateFlow<CatalogueAuditState> = _catalogueAuditState.asStateFlow()

    private val _lyricsBatchProgress = MutableStateFlow("")
    val lyricsBatchProgress: StateFlow<String> = _lyricsBatchProgress.asStateFlow()

    private val _isLyricsBatchRunning = MutableStateFlow(false)
    val isLyricsBatchRunning: StateFlow<Boolean> = _isLyricsBatchRunning.asStateFlow()

    fun runLegacyIdMigration() {
        if (!requirePrivilegedWrite()) return
        if (_isMigrationRunning.value) return
        val data = (adminDashboardData.value as? UiState.Success)?.data ?: return
        viewModelScope.launch {
            _isMigrationRunning.value = true
            _migrationStatusText.value = "Scanning legacy records & validating IDs..."
            idAndLyricsRepo.migrateLegacyCatalogue(
                tracks = data.tracks,
                artists = data.artists,
                onProgress = { msg -> _migrationStatusText.value = msg }
            ).onSuccess { report ->
                _migrationReportState.value = report
                val summary = "Migration complete: ${report.songsMigrated} songs & ${report.artistsMigrated} artists assigned IDs, ${report.assetsRegistered} assets registered, ${report.conflicts.size} conflict(s)."
                _migrationStatusText.value = summary
                _snackbarEvents.tryEmit(summary)
            }.onFailure { err ->
                val msg = err.message ?: "Migration failed"
                _migrationStatusText.value = msg
                _snackbarEvents.tryEmit(msg)
            }
            _isMigrationRunning.value = false
        }
    }

    fun loadPersistedCatalogueAudit() {
        if (!_adminAccess.value.isAdmin && !developerSecurityRepository.sessionState.value.isSessionValid()) return
        viewModelScope.launch {
            idAndLyricsRepo.loadCatalogueAuditSnapshot().onSuccess { snap ->
                if (snap != null) {
                    _catalogueAuditState.update { curr ->
                        curr.copy(
                            scannedCount = snap.scannedCount,
                            totalCount = maxOf(snap.totalCount, curr.totalCount),
                            lastScanTimestampMs = snap.lastScanTimestampMs.takeIf { it > 0L } ?: curr.lastScanTimestampMs,
                            nextCursorDocId = snap.nextCursorDocId,
                            isPaused = snap.isPaused,
                            availableCount = snap.availableCount,
                            missingCount = snap.missingCount,
                            draftCount = snap.draftCount,
                            needsReviewCount = snap.needsReviewCount,
                            instrumentalCount = snap.instrumentalCount
                        )
                    }
                }
            }
        }
    }

    fun runCatalogueAudit(fullRescan: Boolean, pageSize: Int = 25) {
        if (!requirePrivilegedWrite()) return
        val data = (adminDashboardData.value as? UiState.Success)?.data ?: return
        val lyricsBySongId = data.lyricsRecords.associateBy { it.songDocId }
        val prevState = _catalogueAuditState.value
        val cursor = if (fullRescan) null else prevState.nextCursorDocId
        val existingRows = if (fullRescan) emptyList() else prevState.rows
        val conflicts = LyricsManagementUtils.detectIdConflicts(data.tracks, data.artists)

        viewModelScope.launch {
            _catalogueAuditState.value = prevState.copy(
                isScanning = true,
                totalCount = maxOf(data.tracks.size, prevState.totalCount),
                conflicts = conflicts,
                isPaused = false,
                lastError = null
            )

            val pageResult = idAndLyricsRepo.fetchTracksPageForAudit(pageSize.toLong(), cursor)
            val (batch, nextCursor) = pageResult.getOrElse { err ->
                val msg = "Audit scan failed: ${err.message}"
                _catalogueAuditState.update { it.copy(isScanning = false, lastError = msg) }
                _snackbarEvents.tryEmit(msg)
                return@launch
            }

            val accumulated = existingRows.associateBy { it.trackDocId }.toMutableMap()
            batch.forEachIndexed { offset, track ->
                val rec = lyricsBySongId[track.id]
                accumulated[track.id] = LyricsManagementUtils.buildAuditRow(track, rec)
                if (offset % 5 == 0) {
                    delay(10L)
                }
            }

            val allRows = accumulated.values.toList()
            val scannedCount = if (fullRescan) batch.size else (prevState.scannedCount + batch.size)
            val availableCount = allRows.count { it.status == LyricsStatus.AVAILABLE }
            val missingCount = allRows.count { it.status == LyricsStatus.MISSING }
            val draftCount = allRows.count { it.status == LyricsStatus.DRAFT }
            val needsReviewCount = allRows.count { it.status == LyricsStatus.NEEDS_REVIEW }
            val instrumentalCount = data.tracks.count { it.instrumental }
            val totalCount = maxOf(data.tracks.size, scannedCount)
            val paused = nextCursor != null
            val nowMs = System.currentTimeMillis()

            _catalogueAuditState.value = CatalogueAuditState(
                isScanning = false,
                scannedCount = scannedCount,
                totalCount = totalCount,
                lastScanTimestampMs = nowMs,
                nextPageIndex = scannedCount,
                nextCursorDocId = nextCursor,
                isPaused = paused,
                availableCount = availableCount,
                missingCount = missingCount,
                draftCount = draftCount,
                needsReviewCount = needsReviewCount,
                instrumentalCount = instrumentalCount,
                rows = allRows,
                conflicts = conflicts,
                lastError = null
            )

            idAndLyricsRepo.saveCatalogueAuditSnapshot(
                CatalogueAuditSnapshot(
                    scannedCount = scannedCount,
                    totalCount = totalCount,
                    availableCount = availableCount,
                    missingCount = missingCount,
                    draftCount = draftCount,
                    needsReviewCount = needsReviewCount,
                    instrumentalCount = instrumentalCount,
                    conflictCount = conflicts.size,
                    nextCursorDocId = nextCursor,
                    isPaused = paused,
                    status = if (paused) "paused" else "completed",
                    lastScanTimestampMs = nowMs
                )
            )
            idAndLyricsRepo.logRichActivity(
                action = if (fullRescan) "catalogue_audit_start" else "catalogue_audit_resume",
                targetType = "catalogue",
                targetId = "audit_current",
                details = "Scanned ${batch.size} track(s) ($scannedCount/$totalCount) • Available: $availableCount, Missing: $missingCount, Draft: $draftCount, Review: $needsReviewCount",
                result = "success"
            )
        }
    }

    fun adminSaveLyricsRecord(
        track: Track,
        content: String,
        declaredFormat: String?,
        publishImmediately: Boolean,
        reason: String,
        existingRecord: LyricsRecord?,
        onDone: (Result<LyricsRecord>) -> Unit = {}
    ) {
        if (!requirePrivilegedWrite()) {
            onDone(Result.failure(IllegalStateException("Unlock Super Admin session first.")))
            return
        }
        viewModelScope.launch {
            val result = idAndLyricsRepo.saveLyricsForTrack(
                track = track,
                content = content,
                declaredFormat = declaredFormat,
                publishImmediately = publishImmediately,
                reason = reason,
                existingRecord = existingRecord
            )
            result.onSuccess { saved ->
                _snackbarEvents.tryEmit(
                    "Saved ${saved.lyricsCode} (v${saved.version}) • ${LyricsStatus.fromRaw(saved.status).label}"
                )
            }.onFailure { err ->
                _snackbarEvents.tryEmit(err.message ?: "Failed to save lyrics")
            }
            onDone(result)
        }
    }

    fun adminSetLyricsPublished(record: LyricsRecord, publish: Boolean, onDone: (Boolean) -> Unit = {}) {
        if (!requirePrivilegedWrite()) {
            onDone(false)
            return
        }
        viewModelScope.launch {
            idAndLyricsRepo.setLyricsPublishState(record, publish)
                .onSuccess {
                    _snackbarEvents.tryEmit(if (publish) "Published ${record.lyricsCode}" else "Moved ${record.lyricsCode} to Draft")
                    onDone(true)
                }
                .onFailure { err ->
                    _snackbarEvents.tryEmit(err.message ?: "Unable to update lyrics visibility")
                    onDone(false)
                }
        }
    }

    fun adminLoadLyricsVersions(lyricsDocId: String, onLoaded: (List<LyricsVersionEntry>) -> Unit) {
        viewModelScope.launch {
            idAndLyricsRepo.loadLyricsVersions(lyricsDocId)
                .onSuccess { onLoaded(it) }
                .onFailure { err ->
                    _snackbarEvents.tryEmit(err.message ?: "Unable to load version history")
                    onLoaded(emptyList())
                }
        }
    }

    fun adminRestoreLyricsVersion(
        record: LyricsRecord,
        version: LyricsVersionEntry,
        track: Track,
        onDone: (Result<LyricsRecord>) -> Unit = {}
    ) {
        if (!requirePrivilegedWrite()) {
            onDone(Result.failure(IllegalStateException("Unlock Super Admin session first.")))
            return
        }
        viewModelScope.launch {
            val result = idAndLyricsRepo.restoreLyricsVersion(record, version, track)
            result.onSuccess {
                _snackbarEvents.tryEmit("Restored ${record.lyricsCode} from v${version.versionNumber}")
            }.onFailure { err ->
                _snackbarEvents.tryEmit(err.message ?: "Restore failed")
            }
            onDone(result)
        }
    }

    fun adminRunLyricsImportBatch(
        candidates: List<LyricsImportCandidate>,
        sourceFile: String,
        sourceType: String,
        approvalMode: LyricsApprovalMode,
        allowOverwriteExisting: Boolean,
        existingBatch: LyricsImportBatch? = null,
        onDone: (Result<LyricsImportBatch>) -> Unit = {}
    ) {
        if (!requirePrivilegedWrite()) {
            onDone(Result.failure(IllegalStateException("Unlock Super Admin session first.")))
            return
        }
        if (_isLyricsBatchRunning.value) return
        val data = (adminDashboardData.value as? UiState.Success)?.data ?: return
        val existingBySongId = data.lyricsRecords.associateBy { it.songDocId }
        viewModelScope.launch {
            _isLyricsBatchRunning.value = true
            _lyricsBatchProgress.value = "Preparing lyrics batch..."
            val result = idAndLyricsRepo.processLyricsImportBatch(
                candidates = candidates,
                sourceFile = sourceFile,
                sourceType = sourceType,
                approvalMode = approvalMode,
                allowOverwriteExisting = allowOverwriteExisting,
                existingLyricsBySongDocId = existingBySongId,
                existingBatch = existingBatch,
                onProgress = { msg, _, _ -> _lyricsBatchProgress.value = msg }
            )
            result.onSuccess { batch ->
                val summary = "Batch ${batch.batchCode}: ${batch.matchedRecords} matched (${batch.publishedRecords} published, ${batch.draftRecords} draft), ${batch.failedRecords} failed."
                _lyricsBatchProgress.value = summary
                _snackbarEvents.tryEmit(summary)
            }.onFailure { err ->
                _lyricsBatchProgress.value = err.message ?: "Batch import failed"
                _snackbarEvents.tryEmit(err.message ?: "Batch import failed")
            }
            _isLyricsBatchRunning.value = false
            onDone(result)
        }
    }

    fun adminSetSongArtistLink(track: Track, artist: Artist?) {
        if (!requirePrivilegedWrite()) return
        viewModelScope.launch {
            idAndLyricsRepo.setSongArtistLink(track, artist)
                .onSuccess {
                    _snackbarEvents.tryEmit(
                        if (artist != null) "Linked \"${track.title}\" to ${artist.artistCode ?: artist.name}"
                        else "Unlinked \"${track.title}\" from Artist ID"
                    )
                }
                .onFailure { _snackbarEvents.tryEmit(it.message ?: "Failed to update artist link") }
        }
    }

    fun adminRecordExportHistory(entry: ExportHistoryEntry) {
        if (!requirePrivilegedWrite()) return
        viewModelScope.launch {
            idAndLyricsRepo.recordExportHistoryEntry(entry)
                .onFailure { err ->
                    Log.w(TAG, "Export history write failed: ${err.message}")
                    _snackbarEvents.tryEmit("Export saved locally, but failed to log history: ${err.message}")
                }
        }
    }

    fun adminApplyAiImportBatch(
        previews: List<AiImportRowPreview>,
        lyricsApprovalMode: LyricsApprovalMode,
        sourceFileName: String,
        onProgress: (String) -> Unit = {},
        onDone: (AiImportApplyResult) -> Unit
    ) {
        if (!requirePrivilegedWrite()) {
            onDone(AiImportApplyResult(0, 0, 0, 0, 1, listOf("Super Admin session required.")))
            return
        }
        val dashData = (adminDashboardData.value as? UiState.Success)?.data
        val lyricsBySongId = dashData?.lyricsRecords?.associateBy { it.songDocId }.orEmpty()

        viewModelScope.launch {
            val actionable = previews.filter { it.hasAnyAcceptedChange }
            var appliedTracks = 0
            var metadataUpdated = 0
            var coversUpdated = 0
            var lyricsUpdated = 0
            var failedTracks = 0
            val errors = mutableListOf<String>()

            actionable.forEachIndexed { idx, row ->
                val track = row.matchedTrack ?: return@forEachIndexed
                val cleanSongCode = track.songCode?.takeIf { it.isNotBlank() }
                if (cleanSongCode == null) {
                    failedTracks++
                    errors.add("${row.sourceLabel}: Missing permanent SNG ID on target track.")
                    return@forEachIndexed
                }
                onProgress("Applying ${idx + 1}/${actionable.size}: $cleanSongCode ${track.title}")
                val accepted = row.fieldChanges.filter { it.isAccepted && it.validationWarning == null }
                var trackHadSuccess = false
                var trackHadError = false

                // 1. Metadata fields (never touches songCode, artistCode, or audioUrl)
                val metaUpdates = mutableMapOf<String, String>()
                accepted.forEach { change ->
                    when (change.fieldName) {
                        "song_title" -> metaUpdates["title"] = change.proposedValue
                        "artist_name" -> metaUpdates["artistName"] = change.proposedValue
                        "genre" -> metaUpdates["genre"] = change.proposedValue
                        "album_name" -> metaUpdates["album"] = change.proposedValue
                        "release_year" -> metaUpdates["releaseDate"] = change.proposedValue
                    }
                }
                if (metaUpdates.isNotEmpty()) {
                    adminRepository.patchTrackMetadataFields(track, metaUpdates)
                        .onSuccess {
                            metadataUpdated++
                            trackHadSuccess = true
                        }
                        .onFailure { err ->
                            trackHadError = true
                            errors.add("$cleanSongCode metadata: ${err.message}")
                        }
                }

                // 2. Cover artwork routed through existing COVxxx workflow with strict HTTPS validation
                val coverChange = accepted.firstOrNull { it.fieldName == "cover_url" }
                if (coverChange != null) {
                    val proposedUrl = coverChange.proposedValue.trim()
                    if (!CatalogueExportEngine.isValidStrictHttpsUrl(proposedUrl)) {
                        trackHadError = true
                        errors.add("$cleanSongCode cover: Invalid HTTPS URL rejected.")
                    } else {
                        val newCovRes = idAndLyricsRepo.registerMediaAsset(
                            entityType = IdEntityType.COVER,
                            parentType = "song",
                            parentDocId = track.id,
                            parentCode = cleanSongCode,
                            url = proposedUrl,
                            previousAssetCode = track.coverAssetId
                        )
                        val newCovId = newCovRes.getOrNull()
                        if (newCovId == null) {
                            trackHadError = true
                            errors.add("$cleanSongCode cover ID allocation failed: ${newCovRes.exceptionOrNull()?.message}")
                        } else {
                            adminRepository.replaceTrackCoverAdmin(track, proposedUrl, coverAssetId = newCovId)
                                .onSuccess {
                                    idAndLyricsRepo.confirmAssetReplacement(track.coverAssetId, newCovId)
                                    coversUpdated++
                                    trackHadSuccess = true
                                }
                                .onFailure { err ->
                                    idAndLyricsRepo.markAssetFailed(newCovId)
                                    trackHadError = true
                                    errors.add("$cleanSongCode cover update failed: ${err.message}")
                                }
                        }
                    }
                }

                // 3. Lyrics routed through existing lyrics approval & versioning workflow
                val lyricsChange = accepted.firstOrNull { it.fieldName == "lyrics" }
                val langChange = accepted.firstOrNull { it.fieldName == "lyrics_language" }
                if (lyricsChange != null || langChange != null) {
                    val existingRec = lyricsBySongId[track.id]
                    val contentToSave = lyricsChange?.proposedValue ?: existingRec?.content ?: track.lyrics.orEmpty()
                    if (contentToSave.isNotBlank()) {
                        val publishNow = lyricsApprovalMode == LyricsApprovalMode.AUTO
                        idAndLyricsRepo.saveLyricsForTrack(
                            track = track,
                            content = contentToSave,
                            declaredFormat = null,
                            publishImmediately = publishNow,
                            reason = "AI Result Reimport ($sourceFileName)",
                            sourceFile = sourceFileName.take(200),
                            language = langChange?.proposedValue ?: existingRec?.language,
                            source = "ai_reimport",
                            existingRecord = existingRec
                        ).onSuccess {
                            lyricsUpdated++
                            trackHadSuccess = true
                        }.onFailure { err ->
                            trackHadError = true
                            errors.add("$cleanSongCode lyrics: ${err.message}")
                        }
                    }
                }

                if (trackHadSuccess) appliedTracks++
                if (trackHadError) failedTracks++
            }

            idAndLyricsRepo.logRichActivity(
                action = "ai_result_reimport",
                targetType = "catalogue",
                targetId = sourceFileName.take(80),
                details = "AI reimport ($sourceFileName, ${lyricsApprovalMode.label}): $appliedTracks tracks updated ($metadataUpdated metadata, $coversUpdated covers, $lyricsUpdated lyrics, $failedTracks failed)",
                result = when {
                    failedTracks == 0 -> "success"
                    appliedTracks > 0 -> "partial"
                    else -> "failed"
                }
            )

            val summary = AiImportApplyResult(
                appliedTracks = appliedTracks,
                metadataUpdated = metadataUpdated,
                coversUpdated = coversUpdated,
                lyricsUpdated = lyricsUpdated,
                failedTracks = failedTracks,
                errors = errors
            )
            _snackbarEvents.tryEmit(
                "AI import applied: $appliedTracks track(s) updated" +
                    if (failedTracks > 0) " ($failedTracks error(s))" else ""
            )
            onDone(summary)
        }
    }

    companion object {
        const val TAG = "MainViewModel"

        fun applyPlaylistOrderOverrides(
            playlists: List<Playlist>,
            overrides: Map<String, List<String>>
        ): List<Playlist> {
            if (overrides.isEmpty()) return playlists
            return playlists.map { pl ->
                val custom = overrides[pl.id]
                if (custom != null) pl.copy(trackIds = custom) else pl
            }
        }

        fun applyArtistOrderPreference(
            artists: List<Artist>,
            preferredOrderIds: List<String>
        ): List<Artist> {
            if (artists.isEmpty() || preferredOrderIds.isEmpty()) return artists
            val rankMap = preferredOrderIds.withIndex().associate { (index, id) -> id to index }
            return artists.sortedWith(
                compareBy<Artist> { rankMap[it.id] ?: Int.MAX_VALUE }
                    .thenByDescending { it.trending }
                    .thenBy { it.popularOrder ?: Int.MAX_VALUE }
                    .thenByDescending { it.playCount }
                    .thenBy { it.name.lowercase() }
            )
        }
    }
}
