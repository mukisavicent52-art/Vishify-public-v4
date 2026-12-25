package com.example.ui.screens

import android.content.Intent
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.model.EqualizerPreset
import com.example.data.model.Track
import com.example.data.model.UserSettings
import com.example.data.repository.DownloadBannerState
import com.example.player.EqualizerUiState
import com.example.player.PlaybackController
import com.example.player.PlaybackState
import com.example.player.RepeatMode
import com.example.player.SleepTimerPresets
import com.example.ui.components.DownloadProgressBanner
import com.example.ui.components.EqualizerBottomSheet
import com.example.ui.components.MusicWaveBars
import com.example.ui.components.PlaybackSettingsBottomSheet
import com.example.ui.components.SleepTimerBottomSheet
import com.example.ui.components.TrackArtwork
import com.example.ui.components.formatDuration
import com.example.ui.theme.BgElevated
import com.example.ui.theme.BgSecondary
import com.example.ui.theme.ErrorAccent
import com.example.ui.theme.GlassStroke
import com.example.ui.theme.MintAccent
import com.example.ui.theme.OnMint
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VishifyBrightMint
import com.example.ui.theme.VishifyDarkNavy
import com.example.ui.theme.VishifyDeepPurple
import com.example.ui.theme.VishifyDeepTeal
import com.example.ui.theme.VishifyMintGreen
import com.example.ui.theme.VishifyNavy
import com.example.ui.theme.VishifySecondaryText
import com.example.ui.theme.VishifyTeal
import com.example.ui.theme.VishifyViolet
import com.example.ui.theme.VishifyWhite
import kotlinx.coroutines.isActive
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FullPlayerScreen(
    playbackState: PlaybackState,
    isLiked: Boolean,
    isDownloaded: Boolean,
    isGuestMode: Boolean,
    onDismiss: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSeekToFraction: (Int) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleLike: (Track) -> Unit,
    onAddToPlaylist: (Track) -> Unit,
    onDownloadTrack: (Track) -> Unit,
    onOpenTrackDetails: (Track) -> Unit,
    onJumpToQueueIndex: (Int) -> Unit,
    onRemoveFromQueue: (Int) -> Unit,
    equalizerState: EqualizerUiState = EqualizerUiState(),
    resolvedLyrics: String? = null,
    isFetchingLyrics: Boolean = false,
    onFetchLyrics: () -> Unit = {},
    onSeekToPositionMs: (Long) -> Unit = { pos ->
        val dur = playbackState.durationMs
        if (dur > 0L) onSeekToFraction(((pos * 1000L) / dur).toInt().coerceIn(0, 1000))
    },
    onSetEqualizerEnabled: (Boolean) -> Unit = {},
    onSelectEqualizerPreset: (EqualizerPreset) -> Unit = {},
    onSetEqualizerBandGain: (Int, Float) -> Unit = { _, _ -> },
    onSetBassBoost: (Int) -> Unit = {},
    onSetCrossfadeDurationSec: (Int) -> Unit = {},
    settings: UserSettings = UserSettings(),
    currentUserId: String = "",
    onStartSleepTimer: (Int) -> Unit = {},
    onAddSleepTimerMinutes: (Int) -> Unit = {},
    onCancelSleepTimer: () -> Unit = {},
    onSetStreamingQuality: (String) -> Unit = {},
    onSetAutoplay: (Boolean) -> Unit = {},
    onSetGaplessPlayback: (Boolean) -> Unit = {},
    onSetWifiOnly: (Boolean) -> Unit = {},
    onSetDarkModeEnabled: (Boolean) -> Unit = {},
    onSetLyricsFontSizeLevel: (Int) -> Unit = {},
    onSetLyricsSimpleMode: (Boolean) -> Unit = {},
    onSetPlaybackSpeed: (Float) -> Unit = {},
    downloadBanner: DownloadBannerState? = null,
    onCancelDownload: (String) -> Unit = {},
    onDismissDownloadBanner: () -> Unit = {},
    onMoveQueueItem: (Int, Int) -> Unit = { _, _ -> },
    onClearQueue: () -> Unit = {},
    onSetVirtualizer: (Int) -> Unit = {},
    onOpenArtistProfile: (String) -> Unit = {},
    availableRemixTracks: List<Track> = emptyList(),
    onPlayVersionTrack: (Track) -> Unit = {}
) {
    val context = LocalContext.current
    val track = playbackState.currentTrack
    var showFullScreenLyrics by rememberSaveable { mutableStateOf(false) }
    var showQueueSheet by remember { mutableStateOf(false) }
    var showEqualizerSheet by remember { mutableStateOf(false) }
    var showSleepTimerSheet by remember { mutableStateOf(false) }
    var showPlaybackSettingsSheet by remember { mutableStateOf(false) }
    var showClearQueueDialog by remember { mutableStateOf(false) }
    var showVersionsSheet by remember { mutableStateOf(false) }

    if (showFullScreenLyrics && track != null) {
        FullScreenLyricsScreen(
            track = track,
            resolvedLyrics = resolvedLyrics,
            positionMs = playbackState.positionMs,
            durationMs = playbackState.durationMs.takeIf { it > 0L } ?: track.durationMs,
            isPlaying = playbackState.isPlaying,
            isFetchingLyrics = isFetchingLyrics,
            fontSizeLevel = settings.lyricsFontSizeLevel,
            simpleMode = settings.lyricsSimpleMode,
            onChangeFontSizeLevel = onSetLyricsFontSizeLevel,
            onToggleSimpleMode = onSetLyricsSimpleMode,
            onFetchLyrics = onFetchLyrics,
            onSeekToPositionMs = onSeekToPositionMs,
            onTogglePlayPause = onTogglePlayPause,
            onPrevious = onPrevious,
            onNext = onNext,
            onClose = { showFullScreenLyrics = false }
        )
        return
    }

    BackHandler(onBack = onDismiss)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(VishifyDarkNavy)
            .testTag("full_player_screen")
    ) {
        // Full-bleed blurred album artwork backdrop matching the reference design
        if (track?.coverUrl?.isNotBlank() == true) {
            AsyncImage(
                model = track.coverUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = 1.18f
                        scaleY = 1.18f
                        alpha = 0.72f
                    }
                    .then(
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            Modifier.blur(radius = 38.dp)
                        } else {
                            Modifier
                        }
                    )
            )
        }

        // Layered ambient gradient wash (deep navy top, deep teal/violet/mint glow bottom)
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawRect(
                brush = Brush.verticalGradient(
                    0.0f to VishifyDeepTeal.copy(alpha = 0.56f),
                    0.42f to VishifyDarkNavy.copy(alpha = 0.52f),
                    0.72f to VishifyDeepPurple.copy(alpha = 0.84f),
                    1.0f to VishifyDarkNavy.copy(alpha = 0.94f)
                )
            )
            // Bottom-right violet atmospheric bloom
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(VishifyViolet.copy(alpha = 0.52f), Color.Transparent),
                    center = Offset(size.width * 0.92f, size.height * 0.76f),
                    radius = size.width * 0.85f
                ),
                radius = size.width * 0.85f,
                center = Offset(size.width * 0.92f, size.height * 0.76f)
            )
            // Bottom-left mint atmospheric bloom
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(VishifyTeal.copy(alpha = 0.55f), Color.Transparent),
                    center = Offset(size.width * 0.12f, size.height * 1.0f),
                    radius = size.width * 0.78f
                ),
                radius = size.width * 0.78f,
                center = Offset(size.width * 0.12f, size.height * 1.0f)
            )
            // Subtle dark scrim for low-API devices where Modifier.blur isn't active
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
                drawRect(color = VishifyDarkNavy.copy(alpha = 0.52f))
            }
        }

        if (track == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .safeDrawingPadding(),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("No track loaded", style = MaterialTheme.typography.headlineMedium, color = VishifyWhite)
                    Spacer(Modifier.height(12.dp))
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Text("Close Player", color = VishifyMintGreen)
                    }
                }
            }
            return@Box
        }

        // Foreground Player Layout
        Box(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding(),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 520.dp)
                    .padding(horizontal = 22.dp, vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // 1. Minimal Top Bar: Back Arrow | Animated Mint Waveform + "Now Playing" | Balance Spacer
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("full_player_collapse_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                            tint = VishifyWhite,
                            modifier = Modifier.size(26.dp)
                        )
                    }

                    if (playbackState.isSleepTimerActive) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            MusicWaveBars(
                                isPlaying = playbackState.isPlaying,
                                isPreparing = playbackState.isPreparing,
                                playbackSpeed = playbackState.playbackSpeed,
                                barCount = 5,
                                barWidth = 3.dp,
                                barSpacing = 2.dp,
                                maxHeight = 16.dp,
                                modifier = Modifier.testTag("full_player_wave_bars")
                            )
                            Surface(
                                color = VishifyMintGreen.copy(alpha = 0.16f),
                                shape = CircleShape,
                                border = BorderStroke(1.dp, VishifyMintGreen.copy(alpha = 0.55f)),
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable { showSleepTimerSheet = true }
                                    .testTag("full_player_sleep_timer_pill")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Bedtime,
                                        contentDescription = null,
                                        tint = VishifyMintGreen,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = SleepTimerPresets.formatCountdown(playbackState.sleepTimerRemainingMs ?: 0L),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = VishifyMintGreen,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    } else {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            MusicWaveBars(
                                isPlaying = playbackState.isPlaying,
                                isPreparing = playbackState.isPreparing,
                                playbackSpeed = playbackState.playbackSpeed,
                                barCount = 5,
                                barWidth = 3.5.dp,
                                barSpacing = 3.dp,
                                maxHeight = 20.dp,
                                modifier = Modifier.testTag("full_player_wave_bars")
                            )
                            Text(
                                text = "Now Playing",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    letterSpacing = 0.2.sp
                                ),
                                color = VishifyWhite
                            )
                        }
                    }

                    // Keep optical centering with back button
                    Spacer(modifier = Modifier.size(48.dp))
                }

                // Responsive Hero & Controls Region
                var isScrubbing by remember(track.id) { mutableStateOf(false) }
                var scrubProgress by remember(track.id) {
                    mutableFloatStateOf(playbackState.seekBarProgress.toFloat().coerceIn(0f, 1000f))
                }
                val seekDurationMs = playbackState.durationMs.takeIf { it > 0L }
                    ?: track.durationMs.coerceAtLeast(0L)
                val displayedProgress = if (isScrubbing) {
                    scrubProgress.coerceIn(0f, 1000f)
                } else {
                    playbackState.seekBarProgress.toFloat().coerceIn(0f, 1000f)
                }
                val displayedPositionMs = if (isScrubbing && seekDurationMs > 0L) {
                    ((seekDurationMs * displayedProgress.toLong()) / 1000L).coerceIn(0L, seekDurationMs)
                } else {
                    playbackState.positionMs.coerceAtLeast(0L)
                }
                val remainingMs = (seekDurationMs - displayedPositionMs).coerceAtLeast(0L)
                val progressFraction = (displayedProgress / 1000f).coerceIn(0f, 1f)

                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {
                    val artworkOuterSize = (maxHeight * 0.45f).coerceIn(210.dp, 292.dp)

                    Column(
                        modifier = Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.SpaceEvenly
                    ) {
                        // 2. Large Circular Rotating Artwork with Glowing Mint Progress Arc Ring
                        var artworkRotationDeg by remember(track.id) { mutableFloatStateOf(0f) }
                        LaunchedEffect(
                            track.id,
                            playbackState.isPlaying,
                            playbackState.isPreparing,
                            playbackState.playbackSpeed
                        ) {
                            if (!playbackState.isPlaying || playbackState.isPreparing) {
                                return@LaunchedEffect
                            }
                            val degPerSec = PlaybackController.coverRotationDegreesPerSecond(playbackState.playbackSpeed)
                            var lastFrameMs = withFrameMillis { it }
                            while (isActive) {
                                val nowMs = withFrameMillis { it }
                                val dtSec = ((nowMs - lastFrameMs).coerceIn(0L, 64L)) / 1000f
                                lastFrameMs = nowMs
                                artworkRotationDeg = (artworkRotationDeg + dtSec * degPerSec) % 360f
                            }
                        }

                        Box(
                            modifier = Modifier
                                .size(artworkOuterSize)
                                .testTag("full_player_artwork"),
                            contentAlignment = Alignment.Center
                        ) {
                            // Glowing circular progress ring around album art
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val strokePx = 4.5.dp.toPx()
                                val inset = strokePx / 2f + 3.dp.toPx()
                                val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)
                                val topLeft = Offset(inset, inset)

                                // Soft outer aura halo
                                drawCircle(
                                    brush = Brush.radialGradient(
                                        colors = listOf(
                                            Color.Transparent,
                                            VishifyBrightMint.copy(alpha = 0.22f),
                                            Color.Transparent
                                        )
                                    ),
                                    radius = size.minDimension / 2f
                                )
                                // Full subtle glass ring track
                                drawArc(
                                    color = VishifyWhite.copy(alpha = 0.22f),
                                    startAngle = -90f,
                                    sweepAngle = 360f,
                                    useCenter = false,
                                    topLeft = topLeft,
                                    size = arcSize,
                                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                                )
                                // Live mint-to-teal playback progress arc
                                val sweep = (progressFraction * 360f).coerceAtLeast(if (progressFraction > 0f) 4f else 0f)
                                if (sweep > 0f) {
                                    // Soft glow behind arc
                                    drawArc(
                                        color = VishifyMintGreen.copy(alpha = 0.35f),
                                        startAngle = -90f,
                                        sweepAngle = sweep,
                                        useCenter = false,
                                        topLeft = topLeft,
                                        size = arcSize,
                                        style = Stroke(width = strokePx * 2.2f, cap = StrokeCap.Round)
                                    )
                                    drawArc(
                                        brush = Brush.sweepGradient(
                                            listOf(
                                                VishifyBrightMint,
                                                VishifyTeal,
                                                VishifyMintGreen,
                                                VishifyBrightMint
                                            )
                                        ),
                                        startAngle = -90f,
                                        sweepAngle = sweep,
                                        useCenter = false,
                                        topLeft = topLeft,
                                        size = arcSize,
                                        style = Stroke(width = strokePx, cap = StrokeCap.Round)
                                    )
                                }
                            }

                            // Rotating circular album artwork inside the ring
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(14.dp)
                                    .clip(CircleShape)
                                    .background(VishifyNavy)
                                    .border(1.5.dp, VishifyMintGreen.copy(alpha = 0.35f), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                TrackArtwork(
                                    coverUrl = track.coverUrl,
                                    contentDescription = "${track.title} album artwork",
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .graphicsLayer { rotationZ = artworkRotationDeg },
                                    cornerRadius = 999.dp
                                )
                            }
                        }

                        // 3. Centered Title + Clickable Artist Name(s) + optional Remix Switcher
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp)
                                .testTag("full_player_track_header"),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = track.title,
                                style = MaterialTheme.typography.headlineLarge.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 30.sp
                                ),
                                color = VishifyWhite,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.then(
                                    if (!isGuestMode) {
                                        Modifier.clickable { onOpenTrackDetails(track) }
                                    } else {
                                        Modifier
                                    }
                                )
                            )
                            Text(
                                text = track.displayArtistsText,
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.Normal,
                                    fontSize = 18.sp
                                ),
                                color = VishifySecondaryText,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable(enabled = !isGuestMode) {
                                        val primaryId = track.resolvedPrimaryArtistId
                                        if (!primaryId.isNullOrBlank()) {
                                            onOpenArtistProfile(primaryId)
                                        } else {
                                            onOpenTrackDetails(track)
                                        }
                                    }
                                    .padding(horizontal = 10.dp, vertical = 2.dp)
                            )

                            if (availableRemixTracks.size > 1) {
                                Surface(
                                    color = VishifyWhite.copy(alpha = 0.09f),
                                    shape = CircleShape,
                                    border = BorderStroke(1.dp, VishifyMintGreen.copy(alpha = 0.45f)),
                                    modifier = Modifier
                                        .padding(top = 2.dp)
                                        .clip(CircleShape)
                                        .clickable { showVersionsSheet = true }
                                        .testTag("full_player_remix_switcher")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            Icons.Rounded.SwapHoriz,
                                            contentDescription = "Switch version",
                                            tint = VishifyMintGreen,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = if (track.isRemix) "Remix • ${availableRemixTracks.size} versions" else "${availableRemixTracks.size} versions",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = VishifyMintGreen,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                        }

                        // 4. Three Circular Glass Quick-Action Buttons: Like | Share | Download
                        val canDownload = !isGuestMode &&
                            (track.downloadable || (currentUserId.isNotBlank() && track.uploaderId == currentUserId))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(18.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularGlassActionButton(
                                icon = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                contentDescription = if (isLiked) "Unlike" else "Like",
                                tint = if (isLiked) VishifyMintGreen else VishifyWhite,
                                highlighted = isLiked,
                                enabled = !isGuestMode,
                                onClick = { onToggleLike(track) },
                                modifier = Modifier.testTag("full_player_like_button")
                            )
                            CircularGlassActionButton(
                                icon = Icons.Rounded.Share,
                                contentDescription = "Share track",
                                tint = VishifyWhite,
                                highlighted = false,
                                enabled = true,
                                onClick = {
                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(
                                            Intent.EXTRA_TEXT,
                                            "Listening to \"${track.title}\" by ${track.displayArtistsText} on Vishify UG!"
                                        )
                                    }
                                    context.startActivity(Intent.createChooser(shareIntent, "Share Track"))
                                },
                                modifier = Modifier.testTag("full_player_share_button")
                            )
                            if (canDownload || isDownloaded || isGuestMode) {
                                CircularGlassActionButton(
                                    icon = if (isDownloaded) Icons.Rounded.CheckCircle else Icons.Rounded.Download,
                                    contentDescription = if (isDownloaded) "Downloaded" else "Download",
                                    tint = if (isDownloaded) VishifyMintGreen else VishifyWhite,
                                    highlighted = isDownloaded,
                                    enabled = !isGuestMode && (canDownload || isDownloaded),
                                    onClick = { onDownloadTrack(track) },
                                    modifier = Modifier.testTag("full_player_download_button")
                                )
                            }
                        }

                        // Error banner if playback encounters an issue
                        if (!playbackState.errorMessage.isNullOrBlank()) {
                            Text(
                                text = playbackState.errorMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = ErrorAccent,
                                textAlign = TextAlign.Center,
                                maxLines = 2
                            )
                        }

                        // 5. Glassmorphic Seekbar Capsule with Elapsed & Remaining Time inside
                        Surface(
                            color = VishifyNavy.copy(alpha = 0.56f),
                            shape = RoundedCornerShape(22.dp),
                            border = BorderStroke(1.dp, VishifyWhite.copy(alpha = 0.22f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 10.dp)
                            ) {
                                Slider(
                                    value = displayedProgress,
                                    onValueChange = { newValue ->
                                        isScrubbing = true
                                        scrubProgress = newValue.coerceIn(0f, 1000f)
                                    },
                                    onValueChangeFinished = {
                                        val target = scrubProgress.roundToInt().coerceIn(0, 1000)
                                        isScrubbing = false
                                        onSeekToFraction(target)
                                    },
                                    enabled = seekDurationMs > 0L && !playbackState.isPreparing,
                                    valueRange = 0f..1000f,
                                    colors = SliderDefaults.colors(
                                        thumbColor = VishifyMintGreen,
                                        activeTrackColor = VishifyMintGreen,
                                        inactiveTrackColor = VishifyWhite.copy(alpha = 0.26f),
                                        disabledThumbColor = TextMuted,
                                        disabledActiveTrackColor = TextMuted.copy(alpha = 0.45f),
                                        disabledInactiveTrackColor = VishifyWhite.copy(alpha = 0.14f)
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(28.dp)
                                        .testTag("full_player_seekbar")
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = formatDuration(displayedPositionMs),
                                        style = MaterialTheme.typography.labelLarge.copy(
                                            fontWeight = FontWeight.Medium
                                        ),
                                        color = if (isScrubbing) VishifyMintGreen else VishifyWhite,
                                        modifier = Modifier.testTag("full_player_position_time")
                                    )
                                    Text(
                                        text = if (seekDurationMs > 0L) "-${formatDuration(remainingMs)}" else "0:00",
                                        style = MaterialTheme.typography.labelLarge.copy(
                                            fontWeight = FontWeight.Medium
                                        ),
                                        color = VishifyWhite.copy(alpha = 0.88f),
                                        modifier = Modifier.testTag("full_player_duration_time")
                                    )
                                }
                            }
                        }

                        // 6. Primary Playback Controls Row: Shuffle | Prev | Large Mint Play/Pause | Next | Repeat
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = onToggleShuffle,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("full_player_shuffle_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Shuffle,
                                    contentDescription = "Shuffle",
                                    tint = if (playbackState.shuffleEnabled) VishifyMintGreen else VishifyWhite,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                            IconButton(
                                onClick = onPrevious,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("full_player_previous_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.SkipPrevious,
                                    contentDescription = "Previous",
                                    tint = VishifyWhite,
                                    modifier = Modifier.size(36.dp)
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .size(72.dp)
                                    .clip(CircleShape)
                                    .background(
                                        Brush.linearGradient(
                                            listOf(VishifyMintGreen, VishifyBrightMint)
                                        )
                                    )
                                    .clickable(onClick = onTogglePlayPause)
                                    .testTag("full_player_play_pause"),
                                contentAlignment = Alignment.Center
                            ) {
                                if (playbackState.isPreparing) {
                                    CircularProgressIndicator(
                                        color = VishifyDarkNavy,
                                        strokeWidth = 2.5.dp,
                                        modifier = Modifier.size(28.dp)
                                    )
                                } else {
                                    Icon(
                                        imageVector = if (playbackState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                        contentDescription = if (playbackState.isPlaying) "Pause" else "Play",
                                        tint = VishifyDarkNavy,
                                        modifier = Modifier.size(38.dp)
                                    )
                                }
                            }
                            IconButton(
                                onClick = onNext,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("full_player_next_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.SkipNext,
                                    contentDescription = "Next",
                                    tint = VishifyWhite,
                                    modifier = Modifier.size(36.dp)
                                )
                            }
                            IconButton(
                                onClick = onCycleRepeat,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("full_player_repeat_button")
                            ) {
                                Icon(
                                    imageVector = if (playbackState.repeatMode == RepeatMode.ONE) {
                                        Icons.Rounded.RepeatOne
                                    } else {
                                        Icons.Rounded.Repeat
                                    },
                                    contentDescription = "Repeat",
                                    tint = if (playbackState.repeatMode == RepeatMode.OFF) VishifyWhite else VishifyMintGreen,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                        }
                    }
                }

                DownloadProgressBanner(
                    bannerState = downloadBanner,
                    onCancelDownload = onCancelDownload,
                    onDismiss = onDismissDownloadBanner,
                    modifier = Modifier.padding(bottom = 8.dp)
                )

                // 7. Glassmorphic Bottom Dock Bar: Lyrics | Queue | EQ | Options with vertical hairline dividers
                Surface(
                    color = VishifyNavy.copy(alpha = 0.54f),
                    shape = RoundedCornerShape(24.dp),
                    border = BorderStroke(1.dp, VishifyWhite.copy(alpha = 0.2f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 6.dp)
                        .testTag("full_player_bottom_nav")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PlayerBottomNavAction(
                            icon = Icons.Rounded.Lyrics,
                            label = "Lyrics",
                            highlighted = false,
                            onClick = { showFullScreenLyrics = true },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("full_player_nav_lyrics")
                        )
                        DockDivider()
                        PlayerBottomNavAction(
                            icon = Icons.AutoMirrored.Rounded.QueueMusic,
                            label = "Queue",
                            highlighted = false,
                            onClick = { showQueueSheet = true },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("full_player_nav_queue")
                        )
                        DockDivider()
                        PlayerBottomNavAction(
                            icon = Icons.Rounded.Equalizer,
                            label = "EQ",
                            highlighted = equalizerState.enabled || playbackState.crossfadeDurationSec > 0,
                            onClick = { showEqualizerSheet = true },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("full_player_equalizer_button")
                        )
                        DockDivider()
                        PlayerBottomNavAction(
                            icon = Icons.Rounded.Tune,
                            label = "Options",
                            highlighted = playbackState.isSleepTimerActive,
                            onClick = { showPlaybackSettingsSheet = true },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("full_player_settings_button")
                        )
                    }
                }
            }
        }
    }

    if (showSleepTimerSheet) {
        SleepTimerBottomSheet(
            sleepTimerDurationMinutes = playbackState.sleepTimerDurationMinutes,
            sleepTimerRemainingMs = playbackState.sleepTimerRemainingMs,
            onStartSleepTimer = onStartSleepTimer,
            onAddSleepTimerMinutes = onAddSleepTimerMinutes,
            onCancelSleepTimer = onCancelSleepTimer,
            onDismiss = { showSleepTimerSheet = false }
        )
    }

    if (showPlaybackSettingsSheet) {
        PlaybackSettingsBottomSheet(
            settings = settings,
            equalizerState = equalizerState,
            sleepTimerDurationMinutes = playbackState.sleepTimerDurationMinutes,
            sleepTimerRemainingMs = playbackState.sleepTimerRemainingMs,
            isGuestMode = isGuestMode,
            onStartSleepTimer = onStartSleepTimer,
            onCancelSleepTimer = onCancelSleepTimer,
            onOpenEqualizer = { showEqualizerSheet = true },
            onSetCrossfadeDurationSec = onSetCrossfadeDurationSec,
            onSetStreamingQuality = onSetStreamingQuality,
            onSetAutoplay = onSetAutoplay,
            onSetGaplessPlayback = onSetGaplessPlayback,
            onSetWifiOnly = onSetWifiOnly,
            onSetDarkModeEnabled = onSetDarkModeEnabled,
            onAddToPlaylist = if (!isGuestMode && track != null) {
                { onAddToPlaylist(track) }
            } else {
                null
            },
            onShareTrack = if (track != null) {
                {
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(
                            Intent.EXTRA_TEXT,
                            "Listening to \"${track.title}\" by ${track.displayArtistsText} on Vishify UG!"
                        )
                    }
                    context.startActivity(Intent.createChooser(shareIntent, "Share Track"))
                }
            } else {
                null
            },
            onOpenTrackDetails = if (!isGuestMode && track != null) {
                { onOpenTrackDetails(track) }
            } else {
                null
            },
            playbackSpeed = playbackState.playbackSpeed,
            onSetPlaybackSpeed = onSetPlaybackSpeed,
            onDismiss = { showPlaybackSettingsSheet = false }
        )
    }

    if (showEqualizerSheet) {
        EqualizerBottomSheet(
            equalizerState = equalizerState,
            crossfadeDurationSec = playbackState.crossfadeDurationSec,
            onSetEqualizerEnabled = onSetEqualizerEnabled,
            onSelectPreset = onSelectEqualizerPreset,
            onSetBandGain = onSetEqualizerBandGain,
            onSetBassBoost = onSetBassBoost,
            onSetCrossfadeDurationSec = onSetCrossfadeDurationSec,
            onDismiss = { showEqualizerSheet = false },
            onSetVirtualizer = onSetVirtualizer
        )
    }

    if (showVersionsSheet && availableRemixTracks.isNotEmpty()) {
        ModalBottomSheet(
            onDismissRequest = { showVersionsSheet = false },
            containerColor = BgSecondary,
            contentColor = TextPrimary
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp)
            ) {
                Text("Song Versions & Remixes", style = MaterialTheme.typography.titleLarge, color = TextPrimary, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(10.dp))
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 28.dp)) {
                    itemsIndexed(availableRemixTracks) { _, ver ->
                        val isCurrent = ver.id == track?.id
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (isCurrent) MintAccent.copy(alpha = 0.14f) else BgElevated)
                                .border(1.dp, if (isCurrent) MintAccent else GlassStroke, RoundedCornerShape(14.dp))
                                .clickable {
                                    onPlayVersionTrack(ver)
                                    showVersionsSheet = false
                                }
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TrackArtwork(ver.coverUrl, ver.title, Modifier.size(44.dp), 10.dp)
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(ver.title, style = MaterialTheme.typography.titleSmall, color = if (isCurrent) MintAccent else TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                val label = if (ver.isRemix) {
                                    "Remix${ver.remixCreator?.let { " by $it" }.orEmpty()} • ${ver.displayArtistsText}"
                                } else {
                                    "Original • ${ver.displayArtistsText}"
                                }
                                Text(label, style = MaterialTheme.typography.labelSmall, color = TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showQueueSheet) {
        ModalBottomSheet(
            onDismissRequest = { showQueueSheet = false },
            containerColor = BgSecondary,
            contentColor = TextPrimary
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Playback Queue (${playbackState.queue.size})", style = MaterialTheme.typography.headlineMedium, color = TextPrimary)
                    if (playbackState.queue.isNotEmpty()) {
                        TextButton(
                            onClick = { showClearQueueDialog = true },
                            modifier = Modifier.minimumInteractiveComponentSize().testTag("btn_clear_queue")
                        ) {
                            Icon(Icons.Rounded.DeleteSweep, contentDescription = "Clear queue", tint = ErrorAccent, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Clear", color = ErrorAccent)
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 28.dp)
                ) {
                    itemsIndexed(playbackState.queue) { idx, item ->
                        val isCurrent = idx == playbackState.currentIndex
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (isCurrent) MintAccent.copy(alpha = 0.14f) else BgElevated)
                                .border(1.dp, if (isCurrent) MintAccent else GlassStroke, RoundedCornerShape(14.dp))
                                .clickable { onJumpToQueueIndex(idx) }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Rounded.MusicNote,
                                contentDescription = null,
                                tint = if (isCurrent) MintAccent else TextMuted
                            )
                            Spacer(Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    item.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = if (isCurrent) MintAccent else TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    item.displayArtistsText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (idx > 0) {
                                IconButton(
                                    onClick = { onMoveQueueItem(idx, idx - 1) },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(Icons.Rounded.ArrowUpward, contentDescription = "Move up", tint = TextSecondary, modifier = Modifier.size(18.dp))
                                }
                            }
                            if (idx < playbackState.queue.lastIndex) {
                                IconButton(
                                    onClick = { onMoveQueueItem(idx, idx + 1) },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(Icons.Rounded.ArrowDownward, contentDescription = "Move down", tint = TextSecondary, modifier = Modifier.size(18.dp))
                                }
                            }
                            IconButton(
                                onClick = { onRemoveFromQueue(idx) },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = "Remove from queue", tint = TextMuted)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showClearQueueDialog) {
        AlertDialog(
            onDismissRequest = { showClearQueueDialog = false },
            containerColor = BgSecondary,
            title = { Text("Clear playback queue?", color = TextPrimary, fontWeight = FontWeight.Bold) },
            text = { Text("This stops playback and removes all queued songs.", color = TextSecondary) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearQueueDialog = false
                        showQueueSheet = false
                        onClearQueue()
                    }
                ) {
                    Text("Clear Queue", color = ErrorAccent, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearQueueDialog = false }) {
                    Text("Cancel", color = TextSecondary)
                }
            }
        )
    }
}

@Composable
private fun CircularGlassActionButton(
    icon: ImageVector,
    contentDescription: String,
    tint: Color,
    highlighted: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = if (highlighted) VishifyMintGreen.copy(alpha = 0.2f) else VishifyNavy.copy(alpha = 0.45f),
        shape = CircleShape,
        border = BorderStroke(
            width = 1.dp,
            color = if (highlighted) VishifyMintGreen.copy(alpha = 0.7f) else VishifyWhite.copy(alpha = 0.26f)
        ),
        modifier = modifier
            .size(50.dp)
            .minimumInteractiveComponentSize()
            .clip(CircleShape)
            .clickable(enabled = enabled, onClick = onClick)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = if (enabled) tint else tint.copy(alpha = 0.42f),
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

@Composable
private fun DockDivider() {
    Box(
        modifier = Modifier
            .width(1.dp)
            .height(28.dp)
            .background(VishifyWhite.copy(alpha = 0.16f))
    )
}

@Composable
private fun PlayerBottomNavAction(
    icon: ImageVector,
    label: String,
    highlighted: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tint = if (highlighted) VishifyMintGreen else VishifyWhite
    Column(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(22.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = if (highlighted) FontWeight.Bold else FontWeight.Medium
            ),
            color = tint,
            maxLines = 1
        )
    }
}
