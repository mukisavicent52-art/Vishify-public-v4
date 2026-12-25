package com.example.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import java.io.File
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.R
import com.example.ads.AdMobCoordinator
import com.example.auth.clearCredentialStateSafely
import com.example.auth.signOutUser
import com.example.data.local.AudioCacheManager
import com.example.data.local.AuthRememberPreferences
import com.example.data.local.AuthSessionPolicy
import com.example.data.local.DownloadStatus
import com.example.data.local.FloatingBubblePreferences
import com.example.data.local.SettingsDataStore
import com.example.data.local.VishifyCacheConfig
import com.example.data.local.VishifyDatabase
import com.example.data.model.Track
import com.example.data.model.TrackFileNaming
import com.example.data.model.UiState
import com.example.data.repository.AdminRepository
import com.example.data.repository.CatalogueRepository
import com.example.data.repository.DeveloperSecurityRepository
import com.example.data.repository.DownloadRepository
import com.example.data.repository.MusicTrackRepository
import com.example.player.PlaybackController
import com.example.ui.components.AddToPlaylistSheet
import com.example.ui.components.CurrentPlaybackQueueSheet
import com.example.ui.components.DownloadOptionsDialog
import com.example.ui.components.DownloadProgressBanner
import com.example.ui.components.EmptyGlassState
import com.example.ui.components.FirstSignUpInstructorOverlay
import com.example.ui.components.FloatingMissingSongBubble
import com.example.ui.components.GlassCard
import com.example.ui.components.GlobalMiniPlayer
import com.example.ui.components.MissingSongRequestSheet
import com.example.ui.components.ReportTrackDialog
import com.example.ui.components.TrackArtwork
import com.example.ui.components.VishifyBackground
import com.example.ui.components.formatBytes
import com.example.ui.screens.AdminDashboardScreen
import com.example.ui.screens.ArtistDetailScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.FullPlayerScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.NotificationsScreen
import com.example.ui.screens.PlaylistDetailScreen
import com.example.ui.screens.ProfileAndUploadScreen
import com.example.ui.screens.SearchScreen
import com.example.ui.screens.SongsCatalogScreen
import com.example.ui.screens.SplashScreen
import com.example.ui.screens.TrackDetailScreen
import com.example.ui.screens.UploadManagementScreen
import com.example.ui.theme.BgSecondary
import com.example.ui.theme.GlassStroke
import com.example.ui.theme.MintAccent
import com.example.ui.theme.MintContainer
import com.example.ui.theme.OnMint
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.GuestViewModel
import com.example.viewmodel.MainViewModel
import com.example.viewmodel.toTrack
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

object VishifyRoutes {
    const val HOME = "home"
    const val SEARCH = "search"
    const val LIBRARY = "library"
    const val PROFILE = "profile/{section}"
    const val PLAYLIST_DETAIL = "playlist/{playlistId}"
    const val ARTIST_DETAIL = "artist/{artistId}"
    const val TRACK_DETAIL = "track/{trackId}"
    const val NOTIFICATIONS = "notifications"
    const val UPLOAD_MANAGE = "upload_manage/{trackId}"
    const val ADMIN_DASHBOARD = "admin_dashboard"
    const val SONGS_CATALOG = "songs_catalog"

    fun profile(section: Int = 0) = "profile/$section"
    fun playlistDetail(id: String) = "playlist/$id"
    fun artistDetail(id: String) = "artist/$id"
    fun trackDetail(id: String) = "track/$id"
    fun uploadManage(id: String) = "upload_manage/$id"
}

private data class NavTab(
    val label: String,
    val route: String,
    val icon: ImageVector,
    val testTag: String
)

private val mainTabs = listOf(
    NavTab("Home", VishifyRoutes.HOME, Icons.Rounded.Home, "nav_home"),
    NavTab("Search", VishifyRoutes.SEARCH, Icons.Rounded.Search, "nav_search"),
    NavTab("Library", VishifyRoutes.LIBRARY, Icons.Rounded.LibraryMusic, "nav_library"),
    NavTab("Profile", VishifyRoutes.profile(0), Icons.Rounded.Person, "nav_profile")
)

fun routeToTabIndex(route: String?): Int = when {
    route == null -> -1
    route == VishifyRoutes.HOME -> 0
    route == VishifyRoutes.SEARCH -> 1
    route == VishifyRoutes.LIBRARY -> 2
    route.startsWith("profile") -> 3
    else -> -1
}

@Composable
fun VishifyApp(
    isFreshTaskLaunch: Boolean = true
) {
    val appContext = LocalContext.current.applicationContext
    var isAuthChecked by rememberSaveable { mutableStateOf(false) }
    var launchSessionEvaluated by rememberSaveable { mutableStateOf(false) }
    var isGuestMode by rememberSaveable { mutableStateOf(false) }
    var initialRememberPrefs by remember { mutableStateOf(AuthRememberPreferences()) }
    var currentUser by remember { mutableStateOf<FirebaseUser?>(null) }

    LaunchedEffect(Unit) {
        val firebaseReady = FirebaseApp.getApps(appContext).isNotEmpty()
        launch(Dispatchers.IO) {
            VishifyCacheConfig.warmUp(appContext)
            if (firebaseReady) {
                val dbId = appContext.getString(R.string.firestore_database_id)
                val firestore = FirebaseFirestore.getInstance(dbId)
                VishifyCacheConfig.configureFirestorePersistence(firestore)
            }
            VishifyDatabase.getInstance(appContext).downloadDao()
            AudioCacheManager.getInstance(appContext)
        }
        val settingsDataStore = SettingsDataStore(appContext)
        val rememberPrefs = runCatching {
            withContext(Dispatchers.IO) { settingsDataStore.authRememberFlow.first() }
        }.getOrDefault(AuthRememberPreferences())
        initialRememberPrefs = rememberPrefs

        if (!firebaseReady) {
            launchSessionEvaluated = true
            currentUser = null
            isAuthChecked = true
            return@LaunchedEffect
        }

        val authInstance = withContext(Dispatchers.IO) { Firebase.auth }
        if (AuthSessionPolicy.shouldSignOutOnAppLaunch(
                isFreshTaskLaunch = isFreshTaskLaunch,
                launchSessionEvaluated = launchSessionEvaluated,
                rememberMe = rememberPrefs.rememberMe,
                hasSignedInUser = authInstance.currentUser != null
            )
        ) {
            withContext(Dispatchers.IO) { authInstance.signOut() }
            clearCredentialStateSafely(appContext)
        }
        launchSessionEvaluated = true

        val initialUser = authInstance.currentUser
        if (initialUser != null) {
            isGuestMode = false
        }
        currentUser = initialUser
        isAuthChecked = true
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
            if (auth.currentUser != null) {
                isGuestMode = false
            }
        }
        authInstance.addAuthStateListener(listener)
        try {
            awaitCancellation()
        } finally {
            authInstance.removeAuthStateListener(listener)
        }
    }

    val rememberPrefsFlow = remember(appContext) {
        SettingsDataStore(appContext).authRememberFlow
    }
    val liveRememberPrefs by rememberPrefsFlow.collectAsStateWithLifecycle(
        initialValue = initialRememberPrefs
    )

    val user = currentUser
    val rootStageKey = when {
        !isAuthChecked -> "splash"
        user == null && !isGuestMode -> "auth"
        user == null -> "guest"
        else -> "app_${user.uid}"
    }
    AnimatedContent(
        targetState = rootStageKey,
        transitionSpec = {
            fadeIn(animationSpec = tween(360, easing = FastOutSlowInEasing))
                .togetherWith(fadeOut(animationSpec = tween(240)))
        },
        label = "vishify_root_stage_transition"
    ) { stage ->
        when {
            stage == "splash" -> SplashScreen()
            stage == "auth" -> AuthScreen(
                initialRememberPrefs = liveRememberPrefs,
                onAuthSuccess = { currentUser = runCatching { Firebase.auth.currentUser }.getOrNull() },
                onContinueAsGuest = { isGuestMode = true }
            )
            stage == "guest" -> GuestShell(
                onExitGuestToAuth = { isGuestMode = false }
            )
            user != null -> key(user.uid) {
                AuthenticatedShell(
                    user = user,
                    onSignedOut = { currentUser = null }
                )
            }
        }
    }
}

@Composable
private fun AuthenticatedShell(
    user: FirebaseUser,
    onSignedOut: () -> Unit
) {
    val context = LocalContext.current

    val viewModel: MainViewModel = viewModel(
        key = user.uid,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val dbId = app.getString(R.string.firestore_database_id)
                val firestore = FirebaseFirestore.getInstance(dbId)
                VishifyCacheConfig.configureFirestorePersistence(firestore)
                val dao = VishifyDatabase.getInstance(app).downloadDao()
                MainViewModel(
                    appContext = app.applicationContext,
                    firestore = firestore,
                    catalogueRepository = CatalogueRepository(firestore, app),
                    musicTrackRepository = MusicTrackRepository(firestore),
                    adminRepository = AdminRepository(firestore),
                    downloadRepository = DownloadRepository(app, dao),
                    settingsDataStore = SettingsDataStore(app),
                    playbackController = PlaybackController.getInstance(app, dao),
                    currentUserId = user.uid,
                    initialDisplayName = user.displayName?.takeIf { it.isNotBlank() }
                        ?: user.email?.substringBefore("@")?.takeIf { it.isNotBlank() }
                        ?: "Vishify Listener",
                    initialEmail = user.email ?: "",
                    initialAvatarUrl = user.photoUrl?.toString(),
                    developerSecurityRepository = DeveloperSecurityRepository(
                        db = firestore,
                        context = app.applicationContext
                    )
                )
            }
        }
    )

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshCatalogue(silent = true)
                viewModel.refreshDeveloperSecurityStatus()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ -> }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            delay(1200L)
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    var showFullPlayer by rememberSaveable { mutableStateOf(false) }
    var showCurrentQueueSheet by rememberSaveable { mutableStateOf(false) }
    var showMissingSongSheet by rememberSaveable { mutableStateOf(false) }
    var focusSearchOnEntry by remember { mutableStateOf(false) }
    var trackForPlaylistSheet by remember { mutableStateOf<Track?>(null) }
    var trackForReport by remember { mutableStateOf<Track?>(null) }
    var trackForDownloadOptions by remember { mutableStateOf<Track?>(null) }
    var trackPendingPhoneExport by remember { mutableStateOf<Track?>(null) }
    val playAndOpenLivePlayer: (Track, List<Track>) -> Unit = { track, queue ->
        viewModel.playTrack(track, queue)
        showFullPlayer = true
    }

    val createPhoneAudioDocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("audio/*")
    ) { uri ->
        val track = trackPendingPhoneExport
        trackPendingPhoneExport = null
        if (uri != null && track != null) {
            viewModel.exportTrackToPhone(track, uri)
        }
    }

    val launchCustomFolderExport: (Track) -> Unit = { target ->
        if (!viewModel.canDownloadTrack(target)) {
            viewModel.emitMessage("This track is not enabled for downloading.")
        } else if (!viewModel.hasDownloadEntitlement()) {
            trackForDownloadOptions = target
            viewModel.preloadRewardedAd()
            viewModel.emitMessage("Watch a rewarded video first to unlock 1 download credit.")
        } else {
            trackPendingPhoneExport = target
            createPhoneAudioDocLauncher.launch(viewModel.suggestedPhoneFileName(target))
        }
    }

    val launchDirectPhoneDownload: (Track) -> Unit = { target ->
        if (!viewModel.canDownloadTrack(target)) {
            viewModel.emitMessage("This track is not enabled for downloading.")
        } else if (!viewModel.hasDownloadEntitlement()) {
            trackForDownloadOptions = target
            viewModel.preloadRewardedAd()
            viewModel.emitMessage("Watch a rewarded video first to unlock 1 download credit.")
        } else {
            viewModel.downloadTrackDirectToPhone(target) { fallbackTrack, fileName, _ ->
                trackPendingPhoneExport = fallbackTrack
                createPhoneAudioDocLauncher.launch(fileName)
            }
        }
    }

    LaunchedEffect(Unit) {
        viewModel.snackbarEvents.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    val userProfileState by viewModel.userProfile.collectAsStateWithLifecycle()
    val publicTracksState by viewModel.publicTracks.collectAsStateWithLifecycle()
    val musicTracksState by viewModel.musicTracks.collectAsStateWithLifecycle()
    val userUploadsState by viewModel.userUploads.collectAsStateWithLifecycle()
    val artistsState by viewModel.artists.collectAsStateWithLifecycle()
    val genresState by viewModel.genres.collectAsStateWithLifecycle()
    val publicPlaylistsState by viewModel.publicPlaylists.collectAsStateWithLifecycle()
    val userPlaylistsState by viewModel.userPlaylists.collectAsStateWithLifecycle()
    val likedState by viewModel.likedTracks.collectAsStateWithLifecycle()
    val favoriteLocalTracksState by viewModel.favoriteLocalTracks.collectAsStateWithLifecycle()
    val localSyncProgress by viewModel.localSyncProgress.collectAsStateWithLifecycle()
    val recentSearchesState by viewModel.recentSearches.collectAsStateWithLifecycle()
    val historyState by viewModel.listeningHistory.collectAsStateWithLifecycle()
    val suggestedForYouState by viewModel.suggestedForYou.collectAsStateWithLifecycle()
    val notificationsState by viewModel.notifications.collectAsStateWithLifecycle()
    val announcementsState by viewModel.announcements.collectAsStateWithLifecycle()
    val downloads by viewModel.downloads.collectAsStateWithLifecycle()
    val downloadBanner by viewModel.downloadBanner.collectAsStateWithLifecycle()
    val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
    val equalizerState by viewModel.equalizerState.collectAsStateWithLifecycle()
    val fetchedLyricsByTrackId by viewModel.fetchedLyricsByTrackId.collectAsStateWithLifecycle()
    val isFetchingLyricsForTrackId by viewModel.isFetchingLyricsForTrackId.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val authRememberPrefs by viewModel.authRememberPreferences.collectAsStateWithLifecycle()
    val storageStats by viewModel.storageStats.collectAsStateWithLifecycle()
    val selectedGenre by viewModel.selectedGenre.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val isRefreshingCatalogue by viewModel.isRefreshingCatalogue.collectAsStateWithLifecycle()
    val uploadProgress by viewModel.uploadProgress.collectAsStateWithLifecycle()
    val isAdmin by viewModel.isAdmin.collectAsStateWithLifecycle()
    val adminAccess by viewModel.adminAccess.collectAsStateWithLifecycle()
    val developerSession by viewModel.developerSession.collectAsStateWithLifecycle()
    val floatingBubblePrefs by viewModel.floatingBubblePreferences.collectAsStateWithLifecycle()
    val missingSongRequestsState by viewModel.missingSongRequests.collectAsStateWithLifecycle()
    val editableUserPlaylists by viewModel.editableUserPlaylists.collectAsStateWithLifecycle()
    val rewardedAdState by viewModel.rewardedAdState.collectAsStateWithLifecycle()
    val rewardedDownloadCredits by viewModel.rewardedDownloadCredits.collectAsStateWithLifecycle()
    val hasAdminUnlocked = isAdmin && developerSession.isSessionValid()
    val onboardingSettingsDataStore = remember(context) { SettingsDataStore(context.applicationContext) }
    val onboardingScope = rememberCoroutineScope()
    val pendingGuideUid by onboardingSettingsDataStore.pendingFirstSignupGuideUidFlow.collectAsStateWithLifecycle(
        initialValue = null
    )
    val completedGuideUids by onboardingSettingsDataStore.completedFeatureGuideUidsFlow.collectAsStateWithLifecycle(
        initialValue = emptySet()
    )
    val showFirstSignUpInstructor = pendingGuideUid == user.uid && user.uid !in completedGuideUids

    LaunchedEffect(trackForDownloadOptions, rewardedDownloadCredits) {
        val target = trackForDownloadOptions
        if (target != null && viewModel.canDownloadTrack(target) && rewardedDownloadCredits <= 0) {
            viewModel.preloadRewardedAd()
        }
    }

    val userProfile = (userProfileState as? UiState.Success)?.data
    val publicTracks = (publicTracksState as? UiState.Success)?.data.orEmpty()
    val userUploads = (userUploadsState as? UiState.Success)?.data.orEmpty()
    val favoriteLocalTracks = (favoriteLocalTracksState as? UiState.Success)?.data.orEmpty()
    val syncedLocalTracksAsTracks = remember(favoriteLocalTracks) {
        favoriteLocalTracks.filter { it.isPlayableFromCloud }.map { it.toTrack() }
    }
    val allAccessibleTracks = remember(publicTracks, userUploads) {
        (publicTracks + userUploads).distinctBy { it.id }
    }
    val artists = (artistsState as? UiState.Success)?.data.orEmpty()
    val genres = (genresState as? UiState.Success)?.data.orEmpty()
    val publicPlaylists = (publicPlaylistsState as? UiState.Success)?.data.orEmpty()
    val userPlaylists = (userPlaylistsState as? UiState.Success)?.data.orEmpty()
    val allPlaylists = remember(publicPlaylists, userPlaylists) {
        (userPlaylists + publicPlaylists).distinctBy { it.id }
    }
    val likedEntries = (likedState as? UiState.Success)?.data.orEmpty()
    val likedIds = remember(likedEntries) { likedEntries.map { it.trackId }.toSet() }
    val downloadedIds = remember(downloads) {
        downloads.filter { it.status == DownloadStatus.COMPLETED.name }.map { it.trackId }.toSet()
    }
    val allPlayableTracks = remember(allAccessibleTracks, syncedLocalTracksAsTracks, downloads) {
        val offlineTracks = downloads
            .filter { it.status == DownloadStatus.COMPLETED.name }
            .map { it.toTrack() }
        (allAccessibleTracks + syncedLocalTracksAsTracks + offlineTracks).distinctBy { it.id }
    }
    // Discovery feeds (Home inline search, SearchScreen) display strictly the shared published catalogue
    // so pending/rejected/private uploads are never mistaken for published cross-account tracks.
    val searchableTracksState = publicTracksState
    val searchablePlaylistsState = remember(publicPlaylistsState, userPlaylistsState, allPlaylists) {
        if (allPlaylists.isNotEmpty() || publicPlaylistsState is UiState.Success || userPlaylistsState is UiState.Success) {
            UiState.Success(allPlaylists)
        } else {
            publicPlaylistsState
        }
    }
    val notifications = (notificationsState as? UiState.Success)?.data.orEmpty()
    val announcements = (announcementsState as? UiState.Success)?.data.orEmpty()
    val unreadNotifCount = remember(notifications) { notifications.count { !it.readFlag } }
    val idleFallbackTrack = remember(historyState, allPlayableTracks, publicTracks, userUploads, downloads, downloadedIds) {
        fun isSourceAvailable(track: Track): Boolean {
            if (track.id in downloadedIds) return true
            val src = track.audioUrl.trim()
            if (src.isBlank()) return false
            return when {
                src.startsWith("http://") || src.startsWith("https://") -> true
                src.startsWith("file://") -> Uri.parse(src).path?.let { File(it).exists() } == true
                src.startsWith("/") -> File(src).exists()
                else -> true
            }
        }
        val historyEntries = (historyState as? UiState.Success)?.data.orEmpty()
        val latestHistoryId = historyEntries.maxByOrNull { it.playedAt?.toDate()?.time ?: 0L }?.trackId
        allPlayableTracks.firstOrNull { it.id == latestHistoryId && isSourceAvailable(it) }
            ?: publicTracks.firstOrNull { isSourceAvailable(it) }
            ?: userUploads.firstOrNull { isSourceAvailable(it) }
            ?: downloads.firstOrNull { it.status == DownloadStatus.COMPLETED.name }?.toTrack()
    }

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val isCurrentTrackDownloaded = remember(playbackState.currentTrack?.id, idleFallbackTrack?.id, downloadedIds) {
        val id = playbackState.currentTrack?.id ?: idleFallbackTrack?.id
        id != null && id in downloadedIds
    }
    val adCoordinator = remember(context) { AdMobCoordinator.getInstance(context.applicationContext) }
    val runAtNaturalNavigationBreak: (() -> Unit) -> Unit = { action ->
        val isCriticalFlow = trackForDownloadOptions != null ||
            trackPendingPhoneExport != null ||
            showFullPlayer ||
            showMissingSongSheet ||
            currentRoute == VishifyRoutes.ADMIN_DASHBOARD ||
            currentRoute?.startsWith("upload_manage") == true ||
            currentRoute == VishifyRoutes.profile(1)
        adCoordinator.showInterstitialAtNaturalBreak(
            activity = context.findActivity(),
            isPlaybackActive = playbackState.isPlaying,
            isCriticalFlowActive = isCriticalFlow,
            onContinue = action
        )
    }
    val navigateToMainTab: (String) -> Unit = { route ->
        val currentTabIdx = routeToTabIndex(currentRoute)
        val targetTabIdx = routeToTabIndex(route)
        if (currentTabIdx != targetTabIdx || currentRoute == null) {
            runAtNaturalNavigationBreak {
                val startDestId = navController.graph.findStartDestination().id
                navController.navigate(route) {
                    popUpTo(startDestId) {
                        saveState = currentTabIdx >= 0
                    }
                    launchSingleTop = true
                    restoreState = currentTabIdx >= 0
                }
            }
        }
    }

    VishifyBackground {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val isWideScreen = maxWidth >= 600.dp
            val density = LocalDensity.current
            val imeInsets = WindowInsets.ime
            val isImeVisible by remember(density, imeInsets) {
                derivedStateOf { imeInsets.getBottom(density) > 0 }
            }
            val listBottomPadding = if (isWideScreen && !isImeVisible) 96.dp else 20.dp

            Scaffold(
                containerColor = androidx.compose.ui.graphics.Color.Transparent,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                bottomBar = {
                    if (!isWideScreen && !isImeVisible) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            DownloadProgressBanner(
                                bannerState = downloadBanner,
                                onCancelDownload = viewModel::cancelDownload,
                                onDismiss = viewModel::dismissDownloadBanner
                            )
                            GlobalMiniPlayer(
                                playbackState = playbackState,
                                onExpand = { showFullPlayer = true },
                                onTogglePlayPause = { viewModel.playbackController.togglePlayPause() },
                                onNext = { viewModel.playbackController.next() },
                                onToggleShuffle = { viewModel.playbackController.toggleShuffle() },
                                idleFallbackTrack = idleFallbackTrack,
                                onPlayIdleTrack = { t ->
                                    viewModel.playTrack(t, allPlayableTracks.ifEmpty { listOf(t) })
                                },
                                onOpenIdleDestination = {
                                    focusSearchOnEntry = true
                                    navigateToMainTab(VishifyRoutes.SEARCH)
                                },
                                onPrevious = { viewModel.playbackController.previous() },
                                onOpenCurrentPlaylist = { showCurrentQueueSheet = true },
                                isCurrentTrackDownloaded = isCurrentTrackDownloaded
                            )
                            VishifyBottomBar(
                                currentRoute = currentRoute,
                                onSelectTab = navigateToMainTab
                            )
                        }
                    }
                }
            ) { innerPadding ->
                val safeTopHorizontal = WindowInsets.safeDrawing.only(
                    WindowInsetsSides.Top + WindowInsetsSides.Horizontal
                )
                val wideBottomNavInsets = if (isWideScreen && !isImeVisible) {
                    WindowInsets.navigationBars.only(WindowInsetsSides.Bottom)
                } else {
                    WindowInsets(0, 0, 0, 0)
                }
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .consumeWindowInsets(innerPadding)
                        .windowInsetsPadding(safeTopHorizontal)
                        .windowInsetsPadding(wideBottomNavInsets)
                        .consumeWindowInsets(wideBottomNavInsets)
                        .imePadding()
                ) {
                    if (isWideScreen) {
                        VishifyNavRail(
                            currentRoute = currentRoute,
                            onSelectTab = navigateToMainTab
                        )
                    }

                    Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                        NavHost(
                            navController = navController,
                            startDestination = VishifyRoutes.HOME,
                            enterTransition = {
                                val fromIdx = routeToTabIndex(initialState.destination.route)
                                val toIdx = routeToTabIndex(targetState.destination.route)
                                val spec = tween<androidx.compose.ui.unit.IntOffset>(220, easing = FastOutSlowInEasing)
                                val fadeSpec = tween<Float>(180)
                                when {
                                    fromIdx >= 0 && toIdx >= 0 && toIdx > fromIdx ->
                                        slideInHorizontally(spec) { it / 5 } + fadeIn(fadeSpec)
                                    fromIdx >= 0 && toIdx >= 0 && toIdx < fromIdx ->
                                        slideInHorizontally(spec) { -it / 5 } + fadeIn(fadeSpec)
                                    else ->
                                        slideInHorizontally(spec) { it / 4 } + fadeIn(fadeSpec)
                                }
                            },
                            exitTransition = {
                                val fromIdx = routeToTabIndex(initialState.destination.route)
                                val toIdx = routeToTabIndex(targetState.destination.route)
                                val spec = tween<androidx.compose.ui.unit.IntOffset>(220, easing = FastOutSlowInEasing)
                                val fadeSpec = tween<Float>(180)
                                when {
                                    fromIdx >= 0 && toIdx >= 0 && toIdx > fromIdx ->
                                        slideOutHorizontally(spec) { -it / 6 } + fadeOut(fadeSpec)
                                    fromIdx >= 0 && toIdx >= 0 && toIdx < fromIdx ->
                                        slideOutHorizontally(spec) { it / 6 } + fadeOut(fadeSpec)
                                    else ->
                                        slideOutHorizontally(spec) { -it / 6 } + fadeOut(fadeSpec)
                                }
                            },
                            popEnterTransition = {
                                val fromIdx = routeToTabIndex(initialState.destination.route)
                                val toIdx = routeToTabIndex(targetState.destination.route)
                                val spec = tween<androidx.compose.ui.unit.IntOffset>(220, easing = FastOutSlowInEasing)
                                val fadeSpec = tween<Float>(180)
                                if (fromIdx >= 0 && toIdx >= 0 && toIdx > fromIdx) {
                                    slideInHorizontally(spec) { it / 5 } + fadeIn(fadeSpec)
                                } else {
                                    slideInHorizontally(spec) { -it / 5 } + fadeIn(fadeSpec)
                                }
                            },
                            popExitTransition = {
                                val fromIdx = routeToTabIndex(initialState.destination.route)
                                val toIdx = routeToTabIndex(targetState.destination.route)
                                val spec = tween<androidx.compose.ui.unit.IntOffset>(220, easing = FastOutSlowInEasing)
                                val fadeSpec = tween<Float>(180)
                                if (fromIdx >= 0 && toIdx >= 0 && toIdx > fromIdx) {
                                    slideOutHorizontally(spec) { -it / 6 } + fadeOut(fadeSpec)
                                } else {
                                    slideOutHorizontally(spec) { it / 4 } + fadeOut(fadeSpec)
                                }
                            },
                            modifier = Modifier.fillMaxSize()
                        ) {
                            composable(VishifyRoutes.HOME) {
                                HomeScreen(
                                    userProfile = userProfile,
                                    unreadNotificationsCount = unreadNotifCount,
                                    tracksState = publicTracksState,
                                    artistsState = artistsState,
                                    playlistsState = publicPlaylistsState,
                                    genresState = genresState,
                                    historyState = historyState,
                                    suggestedForYouState = suggestedForYouState,
                                    likedTrackIds = likedIds,
                                    downloadedTrackIds = downloadedIds,
                                    playingTrackId = playbackState.currentTrack?.id,
                                    selectedGenre = selectedGenre,
                                    onSelectGenre = viewModel::selectGenre,
                                    onOpenSearch = {
                                        focusSearchOnEntry = true
                                        navigateToMainTab(VishifyRoutes.SEARCH)
                                    },
                                    onOpenNotifications = { navController.navigate(VishifyRoutes.NOTIFICATIONS) },
                                    onOpenProfile = { navigateToMainTab(VishifyRoutes.profile(0)) },
                                    onOpenUploadStudio = {
                                        navController.navigate(VishifyRoutes.profile(1)) {
                                            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                            launchSingleTop = true
                                        }
                                    },
                                    onOpenAllSongs = { navController.navigate(VishifyRoutes.SONGS_CATALOG) },
                                    onPlayTrack = playAndOpenLivePlayer,
                                    onToggleLike = { track -> viewModel.toggleLike(track, track.id in likedIds) },
                                    onAddToQueue = viewModel::addToQueue,
                                    onAddToPlaylist = { trackForPlaylistSheet = it },
                                    onDownloadTrack = { trackForDownloadOptions = it },
                                    onOpenTrackDetails = { navController.navigate(VishifyRoutes.trackDetail(it.id)) },
                                    onOpenArtist = { navController.navigate(VishifyRoutes.artistDetail(it.id)) },
                                    onOpenPlaylist = { navController.navigate(VishifyRoutes.playlistDetail(it.id)) },
                                    onReorderArtists = viewModel::reorderArtistTiles,
                                    onReportTrack = { trackForReport = it },
                                    playableTracks = publicTracks,
                                    currentUserId = user.uid,
                                    isRefreshing = isRefreshingCatalogue,
                                    onRefresh = viewModel::refreshCatalogue,
                                    onTrackUnavailable = viewModel::emitMessage,
                                    searchQuery = searchQuery,
                                    onSearchQueryChange = viewModel::updateSearchQuery,
                                    onSaveRecentSearch = viewModel::saveRecentSearch,
                                    bottomContentPadding = listBottomPadding
                                )
                            }

                            composable(VishifyRoutes.SEARCH) {
                                SearchScreen(
                                    requestFocusOnEntry = focusSearchOnEntry,
                                    onFocusHandled = { focusSearchOnEntry = false },
                                    tracksState = searchableTracksState,
                                    artistsState = artistsState,
                                    playlistsState = searchablePlaylistsState,
                                    genresState = genresState,
                                    recentSearchesState = recentSearchesState,
                                    likedTrackIds = likedIds,
                                    downloadedTrackIds = downloadedIds,
                                    playingTrackId = playbackState.currentTrack?.id,
                                    onPlayTrack = playAndOpenLivePlayer,
                                    onToggleLike = { track -> viewModel.toggleLike(track, track.id in likedIds) },
                                    onAddToQueue = viewModel::addToQueue,
                                    onAddToPlaylist = { trackForPlaylistSheet = it },
                                    onDownloadTrack = { trackForDownloadOptions = it },
                                    onOpenTrackDetails = { navController.navigate(VishifyRoutes.trackDetail(it.id)) },
                                    onOpenArtist = { navController.navigate(VishifyRoutes.artistDetail(it.id)) },
                                    onOpenPlaylist = { navController.navigate(VishifyRoutes.playlistDetail(it.id)) },
                                    onSaveRecentSearch = viewModel::saveRecentSearch,
                                    onDeleteRecentSearch = viewModel::deleteRecentSearch,
                                    query = searchQuery,
                                    onQueryChange = viewModel::updateSearchQuery,
                                    currentUserId = user.uid,
                                    onReportTrack = { trackForReport = it },
                                    bottomContentPadding = listBottomPadding
                                )
                            }

                            composable(VishifyRoutes.LIBRARY) {
                                LibraryScreen(
                                    playlistsState = userPlaylistsState,
                                    likedState = likedState,
                                    allCatalogueTracks = allPlayableTracks,
                                    downloads = downloads,
                                    uploadsState = userUploadsState,
                                    storageStats = storageStats,
                                    playingTrackId = playbackState.currentTrack?.id,
                                    onCreatePlaylist = { name, pub ->
                                        viewModel.createPlaylist(name, pub, userProfile?.displayName ?: "Vishify Listener")
                                    },
                                    onRenamePlaylist = viewModel::renamePlaylist,
                                    onDeletePlaylist = viewModel::deletePlaylist,
                                    onOpenPlaylist = { navController.navigate(VishifyRoutes.playlistDetail(it.id)) },
                                    onPlayPlaylist = { playlist, shuffle ->
                                        val list = playlist.trackIds.mapNotNull { id -> allPlayableTracks.firstOrNull { it.id == id } }
                                        if (list.isNotEmpty()) {
                                            viewModel.playQueue(list, shuffle)
                                            showFullPlayer = true
                                        } else {
                                            viewModel.emitMessage("No playable tracks found in this playlist.")
                                        }
                                    },
                                    onPlayTrack = playAndOpenLivePlayer,
                                    onToggleLike = { track -> viewModel.toggleLike(track, track.id in likedIds) },
                                    onAddToQueue = viewModel::addToQueue,
                                    onAddToPlaylist = { trackForPlaylistSheet = it },
                                    onDownloadTrack = { trackForDownloadOptions = it },
                                    onExportToPhone = launchDirectPhoneDownload,
                                    onCancelDownload = viewModel::cancelDownload,
                                    onDeleteDownload = viewModel::deleteDownload,
                                    onOpenTrackDetails = { navController.navigate(VishifyRoutes.trackDetail(it.id)) },
                                    onOpenUploadManagement = { navController.navigate(VishifyRoutes.uploadManage(it.id)) },
                                    onOpenUploadStudio = { navController.navigate(VishifyRoutes.profile(1)) },
                                    currentUserId = user.uid,
                                    isAdminUser = hasAdminUnlocked,
                                    onRefreshStorage = viewModel::refreshStorageStats,
                                    onTrackUnavailable = viewModel::emitMessage,
                                    favoriteLocalTracksState = favoriteLocalTracksState,
                                    localSyncProgress = localSyncProgress,
                                    onSyncLocalTracks = viewModel::importAndSyncLocalTracks,
                                    onToggleFavoriteLocalTrack = viewModel::toggleFavoriteLocalTrack,
                                    onEditLocalTrackMetadata = viewModel::updateFavoriteLocalTrackMetadata,
                                    onRemoveLocalTrack = viewModel::removeFavoriteLocalTrack,
                                    onResubmitForApproval = { t -> viewModel.resubmitTrackForApproval(t) },
                                    bottomContentPadding = listBottomPadding
                                )
                            }

                            composable(
                                route = VishifyRoutes.PROFILE,
                                arguments = listOf(navArgument("section") { type = NavType.IntType; defaultValue = 0 })
                            ) { entry ->
                                val section = entry.arguments?.getInt("section") ?: 0
                                ProfileAndUploadScreen(
                                    initialSection = section,
                                    userProfile = userProfile,
                                    playlistsCount = userPlaylists.size,
                                    likedCount = likedEntries.size,
                                    downloadsCount = downloadedIds.size,
                                    uploadsCount = userUploads.size,
                                    settings = settings,
                                    storageStats = storageStats,
                                    genres = genres,
                                    onUpdateDisplayName = { newName -> viewModel.updateDisplayName(newName) },
                                    onRefreshStorage = viewModel::refreshStorageStats,
                                    onSetStreamingQuality = viewModel::setStreamingQuality,
                                    onSetHighQualityAudio = viewModel::setHighQualityAudio,
                                    onSetGaplessPlayback = viewModel::setGaplessPlayback,
                                    onSetAutoplay = viewModel::setAutoplay,
                                    onSetWifiOnly = viewModel::setWifiOnly,
                                    onSetExplicitFilter = viewModel::setExplicitFilter,
                                    onSetDarkModeEnabled = viewModel::setDarkModeEnabled,
                                    authRememberPreferences = authRememberPrefs,
                                    onSetRememberMe = viewModel::setRememberMe,
                                    onClearCache = viewModel::clearCache,
                                    onOpenNotifications = { navController.navigate(VishifyRoutes.NOTIFICATIONS) },
                                    onSignOut = {
                                        viewModel.playbackController.stop()
                                        signOutUser(CredentialManager.create(context)) {
                                            onSignedOut()
                                        }
                                    },
                                    onUploadTrack = viewModel::uploadTrack,
                                    onExtractAudioMetadata = viewModel::extractAudioMetadataForForm,
                                    onImportLyricsUri = viewModel::importLyricsFromUri,
                                    onResetStagedUpload = viewModel::resetStagedUpload,
                                    uploadProgress = uploadProgress,
                                    adminAccess = adminAccess,
                                    developerSession = developerSession,
                                    isAdminUploadMode = isAdmin,
                                    onRefreshDeveloperSecurity = viewModel::refreshDeveloperSecurityStatus,
                                    onVerifyDeveloperPasscode = viewModel::verifyDeveloperPasscode,
                                    onOpenAdminDashboard = { navController.navigate(VishifyRoutes.ADMIN_DASHBOARD) },
                                    equalizerState = equalizerState,
                                    onSetEqualizerEnabled = viewModel::setEqualizerEnabled,
                                    onSelectEqualizerPreset = viewModel::selectEqualizerPreset,
                                    onSetEqualizerBandGain = viewModel::setEqualizerBandGain,
                                    onSetBassBoost = viewModel::setBassBoostStrength,
                                    onSetCrossfadeDurationSec = viewModel::setCrossfadeDurationSec,
                                    sleepTimerDurationMinutes = playbackState.sleepTimerDurationMinutes,
                                    sleepTimerRemainingMs = playbackState.sleepTimerRemainingMs,
                                    onStartSleepTimer = viewModel::startSleepTimer,
                                    onCancelSleepTimer = viewModel::cancelSleepTimer,
                                    bottomContentPadding = listBottomPadding
                                )
                            }

                            composable(VishifyRoutes.PLAYLIST_DETAIL) { entry ->
                                val pid = entry.arguments?.getString("playlistId") ?: ""
                                val playlist = allPlaylists.firstOrNull { it.id == pid }
                                PlaylistDetailScreen(
                                    playlist = playlist,
                                    allTracks = allPlayableTracks,
                                    currentUserId = user.uid,
                                    isAdminUser = hasAdminUnlocked,
                                    likedTrackIds = likedIds,
                                    downloadedTrackIds = downloadedIds,
                                    playingTrackId = playbackState.currentTrack?.id,
                                    onBack = { runAtNaturalNavigationBreak { navController.popBackStack() } },
                                    onPlayTracks = { list, shuffle ->
                                        viewModel.playQueue(list, shuffle)
                                        showFullPlayer = true
                                    },
                                    onPlayTrack = playAndOpenLivePlayer,
                                    onToggleLike = { track -> viewModel.toggleLike(track, track.id in likedIds) },
                                    onRemoveTrackFromPlaylist = viewModel::removeTrackFromPlaylist,
                                    onReorderTracks = viewModel::reorderPlaylistTracks,
                                    onAddToQueue = viewModel::addToQueue,
                                    onAddToPlaylist = { trackForPlaylistSheet = it },
                                    onDownloadTrack = { trackForDownloadOptions = it },
                                    onOpenTrackDetails = { navController.navigate(VishifyRoutes.trackDetail(it.id)) },
                                    onRenamePlaylist = viewModel::renamePlaylist,
                                    onDeletePlaylist = viewModel::deletePlaylist,
                                    bottomContentPadding = listBottomPadding
                                )
                            }

                            composable(VishifyRoutes.ARTIST_DETAIL) { entry ->
                                val aid = entry.arguments?.getString("artistId") ?: ""
                                val artist = artists.firstOrNull { it.id == aid }
                                ArtistDetailScreen(
                                    artist = artist,
                                    allTracks = publicTracks,
                                    likedTrackIds = likedIds,
                                    downloadedTrackIds = downloadedIds,
                                    playingTrackId = playbackState.currentTrack?.id,
                                    onBack = { runAtNaturalNavigationBreak { navController.popBackStack() } },
                                    onPlayTrack = playAndOpenLivePlayer,
                                    onPlayAll = { list ->
                                        viewModel.playQueue(list, false)
                                        showFullPlayer = true
                                    },
                                    onToggleLike = { track -> viewModel.toggleLike(track, track.id in likedIds) },
                                    onAddToQueue = viewModel::addToQueue,
                                    onAddToPlaylist = { trackForPlaylistSheet = it },
                                    onDownloadTrack = { trackForDownloadOptions = it },
                                    onOpenTrackDetails = { navController.navigate(VishifyRoutes.trackDetail(it.id)) },
                                    bottomContentPadding = listBottomPadding
                                )
                            }

                            composable(VishifyRoutes.TRACK_DETAIL) { entry ->
                                val tid = entry.arguments?.getString("trackId") ?: ""
                                val track = allPlayableTracks.firstOrNull { it.id == tid }
                                TrackDetailScreen(
                                    track = track,
                                    isLiked = tid in likedIds,
                                    isDownloaded = tid in downloadedIds,
                                    onBack = { runAtNaturalNavigationBreak { navController.popBackStack() } },
                                    onPlay = { t -> playAndOpenLivePlayer(t, allPlayableTracks) },
                                    onToggleLike = { t -> viewModel.toggleLike(t, t.id in likedIds) },
                                    onAddToPlaylist = { trackForPlaylistSheet = it },
                                    onDownloadToApp = viewModel::downloadTrackToApp,
                                    onExportToPhone = launchDirectPhoneDownload,
                                    onReport = { trackForReport = it },
                                    currentUserId = user.uid,
                                    onSaveToCustomFolder = launchCustomFolderExport,
                                    playbackState = playbackState,
                                    onTogglePlayPause = { viewModel.playbackController.togglePlayPause() },
                                    onNext = { viewModel.playbackController.next() },
                                    onPrevious = { viewModel.playbackController.previous() },
                                    onSeekToFraction = { viewModel.playbackController.seekToFraction(it) },
                                    onOpenLivePlayer = { showFullPlayer = true },
                                    settings = settings,
                                    equalizerState = equalizerState,
                                    onStartSleepTimer = viewModel::startSleepTimer,
                                    onAddSleepTimerMinutes = viewModel::addSleepTimerMinutes,
                                    onCancelSleepTimer = viewModel::cancelSleepTimer,
                                    onSetEqualizerEnabled = viewModel::setEqualizerEnabled,
                                    onSelectEqualizerPreset = viewModel::selectEqualizerPreset,
                                    onSetEqualizerBandGain = viewModel::setEqualizerBandGain,
                                    onSetBassBoost = viewModel::setBassBoostStrength,
                                    onSetCrossfadeDurationSec = viewModel::setCrossfadeDurationSec,
                                    onSetStreamingQuality = viewModel::setStreamingQuality,
                                    onSetAutoplay = viewModel::setAutoplay,
                                    onSetGaplessPlayback = viewModel::setGaplessPlayback,
                                    onSetWifiOnly = viewModel::setWifiOnly,
                                    onSetDarkModeEnabled = viewModel::setDarkModeEnabled,
                                    resolvedLyrics = fetchedLyricsByTrackId[tid],
                                    isFetchingLyrics = tid.isNotBlank() && isFetchingLyricsForTrackId == tid,
                                    onAutoFetchLyrics = { track?.let { viewModel.loadLyricsForTrack(it, forceRefresh = false) } },
                                    onFetchLyrics = { track?.let { viewModel.loadLyricsForTrack(it, forceRefresh = true) } },
                                    onSeekToPositionMs = { posMs ->
                                        if (playbackState.currentTrack?.id == tid) {
                                            viewModel.playbackController.seekTo(posMs)
                                        }
                                    },
                                    onPlayInPlace = { t -> viewModel.playTrack(t, allPlayableTracks) },
                                    rewardedDownloadCredits = rewardedDownloadCredits,
                                    rewardedAdState = rewardedAdState,
                                    onWatchRewardedAd = {
                                        viewModel.watchRewardedAdForDownload(context.findActivity())
                                    },
                                    onRetryRewardedAd = viewModel::retryLoadRewardedAd,
                                    bottomContentPadding = listBottomPadding
                                )
                            }

                            composable(VishifyRoutes.NOTIFICATIONS) {
                                NotificationsScreen(
                                    notifications = notifications,
                                    announcements = announcements,
                                    settings = settings,
                                    onToggleNotificationsEnabled = viewModel::setNotificationsEnabled,
                                    onRefreshPushToken = viewModel::refreshPushRegistration,
                                    onMarkRead = viewModel::markNotificationRead,
                                    onBack = { runAtNaturalNavigationBreak { navController.popBackStack() } },
                                    bottomContentPadding = listBottomPadding
                                )
                            }

                            composable(VishifyRoutes.UPLOAD_MANAGE) { entry ->
                                val tid = entry.arguments?.getString("trackId") ?: ""
                                val track = allAccessibleTracks.firstOrNull { it.id == tid }
                                UploadManagementScreen(
                                    track = track,
                                    currentUserId = user.uid,
                                    isAdminUser = hasAdminUnlocked,
                                    onBack = { navController.popBackStack() },
                                    onPlay = { t -> playAndOpenLivePlayer(t, userUploads.ifEmpty { allAccessibleTracks }) },
                                    onSaveChanges = viewModel::updateUpload,
                                    onDelete = viewModel::deleteTrack,
                                    onAddToPlaylist = { trackForPlaylistSheet = it },
                                    onDownloadTrack = { trackForDownloadOptions = it },
                                    bottomContentPadding = listBottomPadding
                                )
                            }

                            composable(VishifyRoutes.ADMIN_DASHBOARD) {
                                val adminState by viewModel.adminDashboardData.collectAsStateWithLifecycle()
                                val bulkSongsImportState by viewModel.bulkSongsImportState.collectAsStateWithLifecycle()
                                val bulkArtistsImportState by viewModel.bulkArtistsImportState.collectAsStateWithLifecycle()
                                val catalogueAuditState by viewModel.catalogueAuditState.collectAsStateWithLifecycle()
                                val isMigrationRunning by viewModel.isMigrationRunning.collectAsStateWithLifecycle()
                                val migrationStatusText by viewModel.migrationStatusText.collectAsStateWithLifecycle()
                                val migrationReport by viewModel.migrationReportState.collectAsStateWithLifecycle()
                                val isLyricsBatchRunning by viewModel.isLyricsBatchRunning.collectAsStateWithLifecycle()
                                val lyricsBatchProgress by viewModel.lyricsBatchProgress.collectAsStateWithLifecycle()
                                AdminDashboardScreen(
                                    adminAccess = adminAccess,
                                    developerSession = developerSession,
                                    adminState = adminState,
                                    onBack = { navController.popBackStack() },
                                    onRefreshSecurityStatus = viewModel::refreshDeveloperSecurityStatus,
                                    onVerifyPasscode = { passcode ->
                                        viewModel.verifyDeveloperPasscode(passcode) {}
                                    },
                                    onLockSession = viewModel::lockDeveloperTools,
                                    onSetUnderReview = viewModel::adminSetUnderReview,
                                    onApproveTrack = viewModel::adminApproveTrack,
                                    onRejectTrack = viewModel::adminRejectTrack,
                                    onUpdateTrackFlags = viewModel::adminUpdateTrackFlags,
                                    onEditTrackMetadata = viewModel::adminEditTrackMetadata,
                                    onReplaceTrackCover = viewModel::adminReplaceTrackCover,
                                    onAuditMediaUrl = viewModel::adminAuditMediaUrl,
                                    onDeleteTrack = viewModel::deleteTrack,
                                    onCreateTrack = viewModel::adminCreateTrack,
                                    onSaveMusicTrack = { t, a, alb, dur, url, pub ->
                                        viewModel.saveMusicTrack(t, a, alb, dur, url, pub)
                                    },
                                    onUpdatePlaylist = viewModel::adminUpdatePlaylist,
                                    onDeletePlaylist = viewModel::adminDeletePlaylist,
                                    onSaveArtist = viewModel::adminSaveArtist,
                                    onDeleteArtist = viewModel::adminDeleteArtist,
                                    onCreateGenre = viewModel::adminCreateGenre,
                                    onDeleteGenre = viewModel::adminDeleteGenre,
                                    onManageAnnouncement = viewModel::adminManageAnnouncement,
                                    onSendNotification = viewModel::adminSendNotification,
                                    onUpsertAdminMember = viewModel::adminUpsertMember,
                                    onRevokeAdminMember = viewModel::adminRevokeMember,
                                    onSavePlatformConfig = viewModel::adminUpdatePlatformConfig,
                                    onChangePasscode = viewModel::changeDeveloperPasscode,
                                    onResolveReport = viewModel::adminResolveReport,
                                    onRefreshDashboard = viewModel::adminRefreshDashboard,
                                    playingTrackId = playbackState.currentTrack?.id,
                                    isPlaybackPlaying = playbackState.isPlaying,
                                    onTogglePreviewTrack = viewModel::adminTogglePreviewTrack,
                                    onPublishTrack = viewModel::adminPublishTrack,
                                    onUnpublishTrack = viewModel::adminUnpublishTrack,
                                    onCreateTrackWithMedia = viewModel::adminCreateTrackWithMedia,
                                    onCreateTrackWithCollaboration = viewModel::adminCreateTrackWithCollaboration,
                                    onReplaceTrackCoverWithAttribution = viewModel::adminReplaceTrackCoverWithAttribution,
                                    onUploadAndReplaceTrackCover = viewModel::adminUploadAndReplaceTrackCover,
                                    onClearTrackMedia = viewModel::adminClearTrackMedia,
                                    onUpdateTrackTrending = viewModel::adminUpdateTrackTrending,
                                    onMoveTrendingOrder = viewModel::adminMoveTrendingOrder,
                                    onSavePlaylistWithMedia = viewModel::adminSavePlaylistWithMedia,
                                    onSaveArtistWithMedia = viewModel::adminSaveArtistWithMedia,
                                    onUpdatePopularArtist = viewModel::adminUpdatePopularArtist,
                                    onMovePopularArtistOrder = viewModel::adminMovePopularArtistOrder,
                                    onSaveGenre = viewModel::adminSaveGenre,
                                    onSaveMusicTrackWithMedia = { t, a, alb, dur, url, pub, gen, cov ->
                                        viewModel.saveMusicTrack(t, a, alb, dur, url, pub, gen, cov)
                                    },
                                    onRestrictUser = viewModel::adminRestrictUser,
                                    onRestoreUser = viewModel::adminRestoreUser,
                                    onSendAudienceNotification = viewModel::adminSendAudienceNotification,
                                    onUpdateMissingSongRequest = viewModel::adminUpdateMissingSongRequest,
                                    onDeleteMissingSongRequest = viewModel::adminDeleteMissingSongRequest,
                                    bulkSongsImportState = bulkSongsImportState,
                                    onStartBulkSongsImport = viewModel::adminBulkImportSongs,
                                    onResetBulkSongsImport = viewModel::resetBulkSongsImportState,
                                    bulkArtistsImportState = bulkArtistsImportState,
                                    onStartBulkArtistsImport = viewModel::adminBulkImportArtists,
                                    onResetBulkArtistsImport = viewModel::resetBulkArtistsImportState,
                                    onUploadAndReplaceTrackAudio = viewModel::adminUploadAndReplaceTrackAudio,
                                    catalogueAuditState = catalogueAuditState,
                                    isMigrationRunning = isMigrationRunning,
                                    migrationStatusText = migrationStatusText,
                                    migrationReport = migrationReport,
                                    isLyricsBatchRunning = isLyricsBatchRunning,
                                    lyricsBatchProgress = lyricsBatchProgress,
                                    onRunFullCatalogueAudit = { viewModel.runCatalogueAudit(fullRescan = true) },
                                    onResumeCatalogueAudit = { viewModel.runCatalogueAudit(fullRescan = false) },
                                    onRunLegacyMigration = viewModel::runLegacyIdMigration,
                                    onSaveLyricsRecord = viewModel::adminSaveLyricsRecord,
                                    onSetLyricsPublished = { rec, pub -> viewModel.adminSetLyricsPublished(rec, pub) },
                                    onLoadLyricsVersions = viewModel::adminLoadLyricsVersions,
                                    onRestoreLyricsVersion = viewModel::adminRestoreLyricsVersion,
                                    onRunLyricsBatchImport = { cands, file, type, mode, overwrite, cb ->
                                        viewModel.adminRunLyricsImportBatch(cands, file, type, mode, overwrite, null, cb)
                                    },
                                    onLoadPersistedCatalogueAudit = viewModel::loadPersistedCatalogueAudit,
                                    onRestoreDeletedRecord = viewModel::adminRestoreDeletedRecord,
                                    onRecordExportHistory = viewModel::adminRecordExportHistory,
                                    onApplyAiImportBatch = viewModel::adminApplyAiImportBatch
                                )
                            }

                            composable(VishifyRoutes.SONGS_CATALOG) {
                                SongsCatalogScreen(
                                    musicTracksState = musicTracksState,
                                    playingTrackId = playbackState.currentTrack?.id,
                                    likedTrackIds = likedIds,
                                    downloadedTrackIds = downloadedIds,
                                    isRefreshing = isRefreshingCatalogue,
                                    onRefresh = viewModel::refreshCatalogue,
                                    onBack = { navController.popBackStack() },
                                    onPlayMusicTrack = { selected, list ->
                                        playAndOpenLivePlayer(selected.toTrack(), list.map { it.toTrack() })
                                    },
                                    onToggleLike = { track ->
                                        viewModel.toggleLike(track.toTrack(), track.id in likedIds)
                                    },
                                    onAddToPlaylist = { musicTrack ->
                                        trackForPlaylistSheet = musicTrack.toTrack()
                                    },
                                    onDownloadMusicTrack = { musicTrack ->
                                        trackForDownloadOptions = musicTrack.toTrack()
                                    },
                                    onSaveMusicTrack = { t, a, alb, dur, url, pub, gen, cov, onDone ->
                                        viewModel.saveMusicTrack(t, a, alb, dur, url, pub, gen, cov, onDone)
                                    },
                                    bottomContentPadding = listBottomPadding
                                )
                            }
                        }

                        if (isWideScreen && !isImeVisible) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .align(Alignment.BottomCenter)
                            ) {
                                DownloadProgressBanner(
                                    bannerState = downloadBanner,
                                    onCancelDownload = viewModel::cancelDownload,
                                    onDismiss = viewModel::dismissDownloadBanner
                                )
                                GlobalMiniPlayer(
                                    playbackState = playbackState,
                                    onExpand = { showFullPlayer = true },
                                    onTogglePlayPause = { viewModel.playbackController.togglePlayPause() },
                                    onNext = { viewModel.playbackController.next() },
                                    onToggleShuffle = { viewModel.playbackController.toggleShuffle() },
                                    idleFallbackTrack = idleFallbackTrack,
                                    onPlayIdleTrack = { t ->
                                        viewModel.playTrack(t, allPlayableTracks.ifEmpty { listOf(t) })
                                    },
                                    onOpenIdleDestination = {
                                        focusSearchOnEntry = true
                                        navigateToMainTab(VishifyRoutes.SEARCH)
                                    },
                                    onPrevious = { viewModel.playbackController.previous() },
                                    onOpenCurrentPlaylist = { showCurrentQueueSheet = true },
                                    isCurrentTrackDownloaded = isCurrentTrackDownloaded
                                )
                            }
                        }
                    }
                }
            }

            if (!showFullPlayer && currentRoute != VishifyRoutes.ADMIN_DASHBOARD) {
                val bubbleBottomAvoidance = when {
                    isImeVisible -> 12.dp
                    isWideScreen -> 88.dp
                    else -> 154.dp
                }
                FloatingMissingSongBubble(
                    preferences = floatingBubblePrefs,
                    bottomAvoidanceDp = bubbleBottomAvoidance,
                    onOpenSheet = { showMissingSongSheet = true },
                    onPersistPosition = viewModel::saveFloatingBubbleState
                )
            }
        }

        AnimatedVisibility(
            visible = showFullPlayer,
            enter = slideInVertically { it },
            exit = slideOutVertically { it }
        ) {
            val activeTrack = playbackState.currentTrack
            val activeTrackId = activeTrack?.id ?: ""
            FullPlayerScreen(
                playbackState = playbackState,
                isLiked = activeTrackId in likedIds,
                isDownloaded = activeTrackId in downloadedIds,
                isGuestMode = false,
                onDismiss = { showFullPlayer = false },
                onTogglePlayPause = { viewModel.playbackController.togglePlayPause() },
                onNext = { viewModel.playbackController.next() },
                onPrevious = { viewModel.playbackController.previous() },
                onSeekToFraction = { viewModel.playbackController.seekToFraction(it) },
                onToggleShuffle = { viewModel.playbackController.toggleShuffle() },
                onCycleRepeat = { viewModel.playbackController.cycleRepeat() },
                onToggleLike = { track -> viewModel.toggleLike(track, track.id in likedIds) },
                onAddToPlaylist = { trackForPlaylistSheet = it },
                onDownloadTrack = { trackForDownloadOptions = it },
                onOpenTrackDetails = { track ->
                    showFullPlayer = false
                    navController.navigate(VishifyRoutes.trackDetail(track.id))
                },
                onJumpToQueueIndex = { viewModel.playbackController.jumpToQueueIndex(it) },
                onRemoveFromQueue = { viewModel.playbackController.removeFromQueue(it) },
                equalizerState = equalizerState,
                resolvedLyrics = fetchedLyricsByTrackId[activeTrackId],
                isFetchingLyrics = activeTrackId.isNotBlank() && isFetchingLyricsForTrackId == activeTrackId,
                onFetchLyrics = { activeTrack?.let { viewModel.loadLyricsForTrack(it, forceRefresh = true) } },
                onSeekToPositionMs = { viewModel.playbackController.seekTo(it) },
                onSetEqualizerEnabled = viewModel::setEqualizerEnabled,
                onSelectEqualizerPreset = viewModel::selectEqualizerPreset,
                onSetEqualizerBandGain = viewModel::setEqualizerBandGain,
                onSetBassBoost = viewModel::setBassBoostStrength,
                onSetCrossfadeDurationSec = viewModel::setCrossfadeDurationSec,
                settings = settings,
                currentUserId = user.uid,
                onStartSleepTimer = viewModel::startSleepTimer,
                onAddSleepTimerMinutes = viewModel::addSleepTimerMinutes,
                onCancelSleepTimer = viewModel::cancelSleepTimer,
                onSetStreamingQuality = viewModel::setStreamingQuality,
                onSetAutoplay = viewModel::setAutoplay,
                onSetGaplessPlayback = viewModel::setGaplessPlayback,
                onSetWifiOnly = viewModel::setWifiOnly,
                onSetDarkModeEnabled = viewModel::setDarkModeEnabled,
                onSetLyricsFontSizeLevel = viewModel::setLyricsFontSizeLevel,
                onSetLyricsSimpleMode = viewModel::setLyricsSimpleMode,
                onSetPlaybackSpeed = { viewModel.playbackController.setPlaybackSpeed(it) },
                downloadBanner = downloadBanner,
                onCancelDownload = viewModel::cancelDownload,
                onDismissDownloadBanner = viewModel::dismissDownloadBanner,
                onMoveQueueItem = { from, to -> viewModel.playbackController.moveQueueItem(from, to) },
                onClearQueue = { viewModel.playbackController.clearQueue() },
                onSetVirtualizer = { strength -> viewModel.playbackController.updateVirtualizerStrength(strength) },
                onOpenArtistProfile = { artistId ->
                    showFullPlayer = false
                    navController.navigate(VishifyRoutes.artistDetail(artistId))
                },
                availableRemixTracks = remember(activeTrack, allPlayableTracks) {
                    if (activeTrack == null) emptyList()
                    else {
                        val rootId = activeTrack.originalSongId?.takeIf { it.isNotBlank() } ?: activeTrack.id
                        allPlayableTracks.filter {
                            it.id == rootId || it.originalSongId == rootId
                        }.distinctBy { it.id }
                    }
                },
                onPlayVersionTrack = { versionTrack ->
                    viewModel.playTrack(versionTrack, allPlayableTracks.ifEmpty { listOf(versionTrack) })
                }
            )
        }

        if (showCurrentQueueSheet) {
            CurrentPlaybackQueueSheet(
                playbackState = playbackState,
                idleFallbackTrack = idleFallbackTrack,
                onDismiss = { showCurrentQueueSheet = false },
                onPlayIdleTrack = { t ->
                    viewModel.playTrack(t, allPlayableTracks.ifEmpty { listOf(t) })
                },
                onTogglePlayPause = { viewModel.playbackController.togglePlayPause() },
                onPrevious = { viewModel.playbackController.previous() },
                onNext = { viewModel.playbackController.next() },
                onToggleShuffle = { viewModel.playbackController.toggleShuffle() },
                onJumpToQueueIndex = { viewModel.playbackController.jumpToQueueIndex(it) },
                onRemoveFromQueue = { viewModel.playbackController.removeFromQueue(it) }
            )
        }

        trackForPlaylistSheet?.let { track ->
            AddToPlaylistSheet(
                playlists = editableUserPlaylists,
                track = track,
                onDismiss = { trackForPlaylistSheet = null },
                onSelectPlaylist = { pl ->
                    viewModel.addTrackToPlaylist(pl, track.id)
                    trackForPlaylistSheet = null
                },
                onConfirmPlaylists = { chosen ->
                    viewModel.addTrackToPlaylists(track, chosen)
                    trackForPlaylistSheet = null
                },
                onCreatePlaylist = { name, isPub ->
                    viewModel.createPlaylist(name, isPub, userProfile?.displayName ?: "Vishify Listener")
                }
            )
        }

        if (showMissingSongSheet) {
            MissingSongRequestSheet(
                userRequests = (missingSongRequestsState as? UiState.Success)?.data.orEmpty(),
                currentUserUid = user.uid,
                isGuestMode = false,
                onSubmitRequest = viewModel::submitMissingSongRequest,
                onDismiss = { showMissingSongSheet = false }
            )
        }

        trackForDownloadOptions?.let { track ->
            DownloadOptionsDialog(
                track = track,
                isDownloadedOffline = track.id in downloadedIds,
                onDownloadToApp = { viewModel.downloadTrackToApp(track) },
                onDownloadDirectToPhone = { launchDirectPhoneDownload(track) },
                onSaveToCustomFolder = { launchCustomFolderExport(track) },
                onRemoveOfflineDownload = if (track.id in downloadedIds) {
                    { viewModel.deleteDownload(track.id) }
                } else {
                    null
                },
                canDownloadTrack = viewModel.canDownloadTrack(track),
                rewardedDownloadCredits = rewardedDownloadCredits,
                rewardedAdState = rewardedAdState,
                onWatchRewardedAd = {
                    viewModel.watchRewardedAdForDownload(context.findActivity())
                },
                onRetryRewardedAd = viewModel::retryLoadRewardedAd,
                onCancelAdWatch = viewModel::cancelPendingRewardedAdWatch,
                onDismiss = {
                    viewModel.cancelPendingRewardedAdWatch()
                    trackForDownloadOptions = null
                }
            )
        }

        trackForReport?.let { track ->
            ReportTrackDialog(
                trackTitle = track.title,
                onDismiss = { trackForReport = null },
                onSubmit = { reason ->
                    viewModel.submitReport(track.id, reason)
                    trackForReport = null
                }
            )
        }

        AnimatedVisibility(
            visible = showFirstSignUpInstructor,
            enter = fadeIn(animationSpec = tween(260)),
            exit = fadeOut(animationSpec = tween(220))
        ) {
            FirstSignUpInstructorOverlay(
                userName = userProfile?.displayName ?: user.displayName,
                onComplete = {
                    onboardingScope.launch {
                        onboardingSettingsDataStore.markFeatureGuideCompleted(user.uid)
                    }
                }
            )
        }
    }
}

@Composable
private fun GuestShell(
    onExitGuestToAuth: () -> Unit
) {
    val guestViewModel: GuestViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val dao = VishifyDatabase.getInstance(app).downloadDao()
                GuestViewModel(
                    downloadRepository = DownloadRepository(app, dao),
                    settingsDataStore = SettingsDataStore(app),
                    playbackController = PlaybackController.getInstance(app, dao)
                )
            }
        }
    )

    val downloads by guestViewModel.offlineDownloads.collectAsStateWithLifecycle()
    val playbackState by guestViewModel.playbackState.collectAsStateWithLifecycle()
    val guestEqualizerState by guestViewModel.equalizerState.collectAsStateWithLifecycle()
    val guestSettings by guestViewModel.settings.collectAsStateWithLifecycle()
    val guestFallbackTrack = remember(downloads) { downloads.firstOrNull()?.toTrack() }
    val guestContext = LocalContext.current.applicationContext
    val guestSettingsDataStore = remember(guestContext) { SettingsDataStore(guestContext) }
    val guestScope = rememberCoroutineScope()
    val guestBubblePrefs by guestSettingsDataStore.floatingBubbleFlow.collectAsStateWithLifecycle(
        initialValue = FloatingBubblePreferences()
    )
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var guestSearchQuery by rememberSaveable { mutableStateOf("") }
    var showFullPlayer by rememberSaveable { mutableStateOf(false) }
    var showCurrentQueueSheet by rememberSaveable { mutableStateOf(false) }
    var showGuestMissingSongSheet by rememberSaveable { mutableStateOf(false) }
    val guestKeyboard = LocalSoftwareKeyboardController.current
    val guestDensity = LocalDensity.current
    val guestImeInsets = WindowInsets.ime
    val isGuestImeVisible by remember(guestDensity, guestImeInsets) {
        derivedStateOf { guestImeInsets.getBottom(guestDensity) > 0 }
    }

    VishifyBackground {
        Box(modifier = Modifier.fillMaxSize()) {
            Scaffold(
                containerColor = androidx.compose.ui.graphics.Color.Transparent,
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
            bottomBar = {
                if (!isGuestImeVisible) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        GlobalMiniPlayer(
                            playbackState = playbackState,
                            onExpand = { showFullPlayer = true },
                            onTogglePlayPause = { guestViewModel.playbackController.togglePlayPause() },
                            onNext = { guestViewModel.playbackController.next() },
                            onToggleShuffle = { guestViewModel.playbackController.toggleShuffle() },
                            idleFallbackTrack = guestFallbackTrack,
                            onPlayIdleTrack = { t ->
                                guestViewModel.playbackController.playTrack(t, downloads.map { it.toTrack() })
                            },
                            onOpenIdleDestination = { selectedTab = 1 },
                            onPrevious = { guestViewModel.playbackController.previous() },
                            onOpenCurrentPlaylist = { showCurrentQueueSheet = true },
                            isCurrentTrackDownloaded = (playbackState.currentTrack ?: guestFallbackTrack) != null
                        )
                        NavigationBar(
                            containerColor = BgSecondary.copy(alpha = 0.94f),
                            windowInsets = WindowInsets.navigationBars
                        ) {
                            mainTabs.forEachIndexed { idx, tab ->
                                NavigationBarItem(
                                    selected = selectedTab == idx,
                                    onClick = { selectedTab = idx },
                                    icon = { Icon(tab.icon, contentDescription = tab.label) },
                                    label = { Text(tab.label) },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = OnMint,
                                        selectedTextColor = MintAccent,
                                        indicatorColor = MintAccent,
                                        unselectedIconColor = TextMuted,
                                        unselectedTextColor = TextMuted
                                    )
                                )
                            }
                        }
                    }
                }
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .consumeWindowInsets(innerPadding)
                    .windowInsetsPadding(
                        WindowInsets.safeDrawing.only(
                            WindowInsetsSides.Top + WindowInsetsSides.Horizontal
                        )
                    )
                    .imePadding()
            ) {
                GlassCard(
                    cornerRadius = 22.dp,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Guest Preview Mode", style = MaterialTheme.typography.headlineMedium, color = MintAccent)
                            IconButton(
                                onClick = { guestViewModel.setDarkModeEnabled(!guestSettings.darkModeEnabled) },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("guest_theme_toggle")
                            ) {
                                Icon(
                                    imageVector = if (guestSettings.darkModeEnabled) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                                    contentDescription = if (guestSettings.darkModeEnabled) "Switch to Light Mode" else "Switch to Dark Mode",
                                    tint = MintAccent
                                )
                            }
                        }
                        Text(
                            "Sign in to browse the live Firestore catalogue, stream online tracks, sync playlists, like songs, and upload music.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                        Button(
                            onClick = onExitGuestToAuth,
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(containerColor = MintAccent, contentColor = OnMint),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.AccountCircle, null)
                            Spacer(Modifier.width(8.dp))
                            Text("Sign In / Create Account")
                        }
                    }
                }

                AnimatedContent(
                    targetState = selectedTab,
                    transitionSpec = {
                        val spec = tween<androidx.compose.ui.unit.IntOffset>(220, easing = FastOutSlowInEasing)
                        val fadeSpec = tween<Float>(180)
                        if (targetState > initialState) {
                            (slideInHorizontally(spec) { it / 5 } + fadeIn(fadeSpec))
                                .togetherWith(slideOutHorizontally(spec) { -it / 6 } + fadeOut(fadeSpec))
                        } else {
                            (slideInHorizontally(spec) { -it / 5 } + fadeIn(fadeSpec))
                                .togetherWith(slideOutHorizontally(spec) { it / 6 } + fadeOut(fadeSpec))
                        }
                    },
                    label = "guest_tab_transition",
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) { activeTab ->
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        if (activeTab == 0 || activeTab == 2) {
                            item {
                                Text("Offline Device Library (${downloads.size})", style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                            }
                            if (downloads.isEmpty()) {
                                item {
                                    EmptyGlassState(
                                        icon = Icons.Rounded.OfflinePin,
                                        title = "No offline tracks on device",
                                        subtitle = "Sign in to discover and download music for offline listening.",
                                        actionLabel = "Sign In",
                                        onAction = onExitGuestToAuth
                                    )
                                }
                            } else {
                                items(downloads, key = { it.trackId }) { entity ->
                                    GlassCard(
                                        cornerRadius = 16.dp,
                                        onClick = {
                                            guestViewModel.playOfflineDownload(entity, downloads)
                                            showFullPlayer = true
                                        }
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            TrackArtwork(
                                                coverUrl = entity.coverUrl,
                                                contentDescription = entity.title,
                                                modifier = Modifier.size(48.dp),
                                                cornerRadius = 10.dp
                                            )
                                            Spacer(Modifier.width(12.dp))
                                            Column(Modifier.weight(1f)) {
                                                Text(entity.title, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                                                Text(
                                                    "${entity.artistName} • ${entity.genre} • ${formatBytes(entity.fileSizeBytes)}",
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = TextSecondary
                                                )
                                                val guestFileName = remember(entity.localFilePath, entity.title, entity.artistName) {
                                                    TrackFileNaming.extractFileNameFromPath(entity.localFilePath)
                                                        ?: TrackFileNaming.buildBrandedAudioFileName(
                                                            title = entity.title,
                                                            artistName = entity.artistName
                                                        )
                                                }
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.AudioFile,
                                                        contentDescription = null,
                                                        tint = MintAccent,
                                                        modifier = Modifier.size(13.dp)
                                                    )
                                                    Text(
                                                        text = guestFileName,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MintAccent,
                                                        maxLines = 1,
                                                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                            Icon(Icons.Rounded.PlayArrow, contentDescription = "Play offline", tint = MintAccent)
                                        }
                                    }
                                }
                            }
                        } else if (activeTab == 1) {
                            item {
                                OutlinedTextField(
                                    value = guestSearchQuery,
                                    onValueChange = { guestSearchQuery = it },
                                    placeholder = { Text("Search offline downloads...", color = TextMuted) },
                                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = MintAccent) },
                                    trailingIcon = {
                                        if (guestSearchQuery.isNotEmpty()) {
                                            IconButton(
                                                onClick = { guestSearchQuery = "" },
                                                modifier = Modifier.minimumInteractiveComponentSize()
                                            ) {
                                                Icon(Icons.Rounded.Clear, contentDescription = "Clear search", tint = TextSecondary)
                                            }
                                        }
                                    },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                    keyboardActions = KeyboardActions(onSearch = { guestKeyboard?.hide() }),
                                    shape = CircleShape,
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = MintAccent,
                                        unfocusedBorderColor = GlassStroke,
                                        focusedContainerColor = BgSecondary.copy(alpha = 0.85f),
                                        unfocusedContainerColor = BgSecondary.copy(alpha = 0.7f),
                                        focusedTextColor = TextPrimary,
                                        unfocusedTextColor = TextPrimary
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("guest_search_input")
                                )
                            }
                            val trimmedGuest = guestSearchQuery.trim()
                            val matchedGuestDownloads = downloads.filter {
                                trimmedGuest.isEmpty() ||
                                    it.title.contains(trimmedGuest, ignoreCase = true) ||
                                    it.artistName.contains(trimmedGuest, ignoreCase = true) ||
                                    it.genre.contains(trimmedGuest, ignoreCase = true) ||
                                    it.localFilePath.contains(trimmedGuest, ignoreCase = true)
                            }
                            if (matchedGuestDownloads.isEmpty()) {
                                item {
                                    EmptyGlassState(
                                        icon = if (trimmedGuest.isEmpty()) Icons.Rounded.Lock else Icons.Rounded.SearchOff,
                                        title = if (trimmedGuest.isEmpty()) "Cloud Search Requires Account" else "No offline matches",
                                        subtitle = if (trimmedGuest.isEmpty()) {
                                            "Sign in to search the full online Vishify UG catalogue, or download tracks for offline search."
                                        } else {
                                            "No offline downloads match \"$trimmedGuest\". Sign in to search cloud songs."
                                        },
                                        actionLabel = "Sign In",
                                        onAction = onExitGuestToAuth
                                    )
                                }
                            } else {
                                items(matchedGuestDownloads, key = { "guest_search_${it.trackId}" }) { entity ->
                                    GlassCard(
                                        cornerRadius = 16.dp,
                                        onClick = {
                                            guestViewModel.playOfflineDownload(entity, matchedGuestDownloads)
                                            showFullPlayer = true
                                        }
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(Modifier.weight(1f)) {
                                                Text(entity.title, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                                                Text("${entity.artistName} • ${entity.genre}", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                                                val guestSearchFileName = remember(entity.localFilePath, entity.title, entity.artistName) {
                                                    TrackFileNaming.extractFileNameFromPath(entity.localFilePath)
                                                        ?: TrackFileNaming.buildBrandedAudioFileName(
                                                            title = entity.title,
                                                            artistName = entity.artistName
                                                        )
                                                }
                                                Text(
                                                    text = guestSearchFileName,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MintAccent,
                                                    maxLines = 1,
                                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                                )
                                            }
                                            Icon(Icons.Rounded.PlayArrow, null, tint = MintAccent)
                                        }
                                    }
                                }
                            }
                        } else {
                            item {
                                EmptyGlassState(
                                    icon = Icons.Rounded.Lock,
                                    title = "Account Required",
                                    subtitle = "Profile sync, playlists, likes, and Upload Studio require an account.",
                                    actionLabel = "Sign In",
                                    onAction = onExitGuestToAuth
                                )
                            }
                        }
                    }
                }
            }
        }

            if (!showFullPlayer) {
                FloatingMissingSongBubble(
                    preferences = guestBubblePrefs,
                    bottomAvoidanceDp = if (isGuestImeVisible) 12.dp else 154.dp,
                    onOpenSheet = { showGuestMissingSongSheet = true },
                    onPersistPosition = { x, y, minimized ->
                        guestScope.launch {
                            guestSettingsDataStore.updateFloatingBubbleState(x, y, minimized)
                        }
                    }
                )
            }
        }

        if (showGuestMissingSongSheet) {
            MissingSongRequestSheet(
                userRequests = emptyList(),
                isGuestMode = true,
                onRequestSignIn = {
                    showGuestMissingSongSheet = false
                    onExitGuestToAuth()
                },
                onSubmitRequest = { _, _, _, _, _, done ->
                    done(false, "Sign in with Google or email to submit a song request.")
                },
                onDismiss = { showGuestMissingSongSheet = false }
            )
        }

        AnimatedVisibility(
            visible = showFullPlayer,
            enter = slideInVertically { it },
            exit = slideOutVertically { it }
        ) {
            FullPlayerScreen(
                playbackState = playbackState,
                isLiked = false,
                isDownloaded = true,
                isGuestMode = true,
                onDismiss = { showFullPlayer = false },
                onTogglePlayPause = { guestViewModel.playbackController.togglePlayPause() },
                onNext = { guestViewModel.playbackController.next() },
                onPrevious = { guestViewModel.playbackController.previous() },
                onSeekToFraction = { guestViewModel.playbackController.seekToFraction(it) },
                onToggleShuffle = { guestViewModel.playbackController.toggleShuffle() },
                onCycleRepeat = { guestViewModel.playbackController.cycleRepeat() },
                onToggleLike = {},
                onAddToPlaylist = {},
                onDownloadTrack = {},
                onOpenTrackDetails = {},
                onJumpToQueueIndex = { guestViewModel.playbackController.jumpToQueueIndex(it) },
                onRemoveFromQueue = { guestViewModel.playbackController.removeFromQueue(it) },
                equalizerState = guestEqualizerState,
                onSeekToPositionMs = { guestViewModel.playbackController.seekTo(it) },
                onSetEqualizerEnabled = guestViewModel::setEqualizerEnabled,
                onSelectEqualizerPreset = guestViewModel::selectEqualizerPreset,
                onSetEqualizerBandGain = guestViewModel::setEqualizerBandGain,
                onSetBassBoost = guestViewModel::setBassBoostStrength,
                onSetCrossfadeDurationSec = guestViewModel::setCrossfadeDurationSec,
                settings = guestSettings,
                onStartSleepTimer = guestViewModel::startSleepTimer,
                onAddSleepTimerMinutes = guestViewModel::addSleepTimerMinutes,
                onCancelSleepTimer = guestViewModel::cancelSleepTimer,
                onSetDarkModeEnabled = guestViewModel::setDarkModeEnabled,
                onSetLyricsFontSizeLevel = guestViewModel::setLyricsFontSizeLevel,
                onSetLyricsSimpleMode = guestViewModel::setLyricsSimpleMode,
                onSetPlaybackSpeed = { guestViewModel.playbackController.setPlaybackSpeed(it) },
                onMoveQueueItem = { from, to -> guestViewModel.playbackController.moveQueueItem(from, to) },
                onClearQueue = { guestViewModel.playbackController.clearQueue() },
                onSetVirtualizer = { strength -> guestViewModel.playbackController.updateVirtualizerStrength(strength) }
            )
        }

        if (showCurrentQueueSheet) {
            CurrentPlaybackQueueSheet(
                playbackState = playbackState,
                idleFallbackTrack = guestFallbackTrack,
                onDismiss = { showCurrentQueueSheet = false },
                onPlayIdleTrack = { t ->
                    guestViewModel.playbackController.playTrack(t, downloads.map { it.toTrack() })
                },
                onTogglePlayPause = { guestViewModel.playbackController.togglePlayPause() },
                onPrevious = { guestViewModel.playbackController.previous() },
                onNext = { guestViewModel.playbackController.next() },
                onToggleShuffle = { guestViewModel.playbackController.toggleShuffle() },
                onJumpToQueueIndex = { guestViewModel.playbackController.jumpToQueueIndex(it) },
                onRemoveFromQueue = { guestViewModel.playbackController.removeFromQueue(it) }
            )
        }
    }
}

@Composable
private fun VishifyBottomBar(
    currentRoute: String?,
    onSelectTab: (String) -> Unit
) {
    NavigationBar(
        containerColor = BgSecondary.copy(alpha = 0.94f),
        windowInsets = WindowInsets.navigationBars
    ) {
        mainTabs.forEach { tab ->
            val selected = when (tab.route) {
                VishifyRoutes.profile(0) -> currentRoute?.startsWith("profile") == true
                else -> currentRoute == tab.route
            }
            NavigationBarItem(
                selected = selected,
                onClick = { onSelectTab(tab.route) },
                icon = { Icon(tab.icon, contentDescription = tab.label) },
                label = { Text(tab.label) },
                modifier = Modifier.testTag(tab.testTag),
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = OnMint,
                    selectedTextColor = MintAccent,
                    indicatorColor = MintAccent,
                    unselectedIconColor = TextMuted,
                    unselectedTextColor = TextMuted
                )
            )
        }
    }
}

@Composable
private fun VishifyNavRail(
    currentRoute: String?,
    onSelectTab: (String) -> Unit
) {
    NavigationRail(
        containerColor = BgSecondary.copy(alpha = 0.9f),
        modifier = Modifier.width(80.dp)
    ) {
        Spacer(Modifier.height(16.dp))
        mainTabs.forEach { tab ->
            val selected = when (tab.route) {
                VishifyRoutes.profile(0) -> currentRoute?.startsWith("profile") == true
                else -> currentRoute == tab.route
            }
            NavigationRailItem(
                selected = selected,
                onClick = { onSelectTab(tab.route) },
                icon = { Icon(tab.icon, contentDescription = tab.label) },
                label = { Text(tab.label) },
                colors = NavigationRailItemDefaults.colors(
                    selectedIconColor = OnMint,
                    selectedTextColor = MintAccent,
                    indicatorColor = MintAccent,
                    unselectedIconColor = TextMuted,
                    unselectedTextColor = TextMuted
                )
            )
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

