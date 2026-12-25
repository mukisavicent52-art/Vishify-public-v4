package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.TextDecrease
import androidx.compose.material.icons.rounded.TextIncrease
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.LyricsParser
import com.example.data.model.Track
import com.example.ui.components.TrackArtwork
import com.example.ui.components.VishifyBackground
import com.example.ui.components.formatDuration
import com.example.ui.theme.BgElevated
import com.example.ui.theme.BgSecondary
import com.example.ui.theme.GlassStroke
import com.example.ui.theme.MintAccent
import com.example.ui.theme.OnMint
import com.example.ui.theme.PurpleAccent
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import android.os.Build
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.draw.blur
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import coil.compose.AsyncImage
import com.example.ui.theme.VishifyDarkNavy
import com.example.ui.theme.VishifyDeepPurple
import com.example.ui.theme.VishifyDeepTeal
import com.example.ui.theme.VishifyMintGreen
import com.example.ui.theme.VishifyTeal
import com.example.ui.theme.VishifyViolet
import androidx.compose.material.icons.rounded.Palette
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToLong

@Composable
fun FullScreenLyricsScreen(
    track: Track,
    resolvedLyrics: String?,
    positionMs: Long,
    durationMs: Long,
    isPlaying: Boolean,
    isFetchingLyrics: Boolean,
    fontSizeLevel: Int,
    simpleMode: Boolean,
    onChangeFontSizeLevel: (Int) -> Unit,
    onToggleSimpleMode: (Boolean) -> Unit,
    onFetchLyrics: () -> Unit,
    onSeekToPositionMs: (Long) -> Unit,
    onTogglePlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onClose: () -> Unit
) {
    BackHandler(onBack = onClose)

    val coroutineScope = rememberCoroutineScope()
    val hostView = LocalView.current
    DisposableEffect(hostView) {
        val previousKeepScreenOn = hostView.keepScreenOn
        hostView.keepScreenOn = true
        onDispose {
            hostView.keepScreenOn = previousKeepScreenOn
        }
    }
    var backgroundPresetIndex by rememberSaveable { mutableIntStateOf(0) }
    var autoScrollEnabled by rememberSaveable(track.id) { mutableStateOf(true) }
    var userScrolledAway by remember(track.id) { mutableStateOf(false) }
    var resyncNonce by remember(track.id) { mutableIntStateOf(0) }

    val effectiveDurationMs = durationMs.takeIf { it > 0L } ?: track.durationMs.coerceAtLeast(0L)
    val rawText = resolvedLyrics?.takeIf { it.isNotBlank() } ?: track.lyrics
    val timeline = remember(track.id, rawText, effectiveDurationMs, autoScrollEnabled) {
        LyricsParser.resolveTimeline(
            rawLyrics = rawText,
            durationMs = effectiveDurationMs,
            enableEstimatedPacing = autoScrollEnabled
        )
    }
    val parsedLines = timeline.lines
    val hasExactTimestamps = timeline.hasExactTimestamps
    val hasTimedPlayback = timeline.hasTimedPlayback

    val activeIdx = remember(timeline, positionMs, hasTimedPlayback) {
        if (hasTimedPlayback) LyricsParser.activeLineIndex(timeline, positionMs) else -1
    }
    val activeLineProgress = remember(timeline, activeIdx, positionMs) {
        if (activeIdx in parsedLines.indices) {
            LyricsParser.lineProgress(timeline, activeIdx, positionMs)
        } else {
            0f
        }
    }
    val listState = rememberLazyListState()

    val clampedLevel = fontSizeLevel.coerceIn(0, 3)
    val baseFontSp = when (clampedLevel) {
        0 -> 16f
        1 -> 19f
        2 -> 22f
        else -> 26f
    }
    val fontSizeLabel = when (clampedLevel) {
        0 -> "Small"
        1 -> "Medium"
        2 -> "Large"
        else -> "XL"
    }

    // Pause automatic scrolling temporarily only when the user manually drags the list.
    LaunchedEffect(listState, track.id, hasTimedPlayback, autoScrollEnabled) {
        listState.interactionSource.interactions.collect { interaction ->
            if (interaction is DragInteraction.Start && hasTimedPlayback && autoScrollEnabled) {
                userScrolledAway = true
            }
        }
    }

    // Resume live auto-follow smoothly if the user stops scrolling for a moment.
    LaunchedEffect(userScrolledAway, track.id) {
        if (userScrolledAway) {
            delay(4500L)
            userScrolledAway = false
        }
    }

    LaunchedEffect(track.id) {
        userScrolledAway = false
        if (hasTimedPlayback && activeIdx in parsedLines.indices) {
            scrollLyricLineToCenter(listState, activeIdx, animate = false)
        } else {
            listState.scrollToItem(0)
        }
        if (rawText.isNullOrBlank() && !track.instrumental) {
            onFetchLyrics()
        }
    }

    // Smooth auto line-by-line live scrolling centered in the reading viewport.
    LaunchedEffect(activeIdx, track.id, hasTimedPlayback, autoScrollEnabled, userScrolledAway, resyncNonce) {
        if (autoScrollEnabled && !userScrolledAway && hasTimedPlayback && activeIdx in parsedLines.indices) {
            scrollLyricLineToCenter(listState, activeIdx, animate = true)
        }
    }

    val bgModifier = when (backgroundPresetIndex % 4) {
        1 -> Modifier.background(
            Brush.verticalGradient(listOf(VishifyDeepPurple, VishifyDarkNavy, VishifyViolet.copy(alpha = 0.55f)))
        )
        2 -> Modifier.background(
            Brush.verticalGradient(listOf(VishifyDeepTeal, VishifyDarkNavy, VishifyTeal.copy(alpha = 0.45f)))
        )
        else -> Modifier
    }

    VishifyBackground {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(bgModifier)
                .testTag("full_screen_lyrics"),
            contentAlignment = Alignment.TopCenter
        ) {
            if (backgroundPresetIndex % 4 == 3 && !track.coverUrl.isNullOrBlank()) {
                AsyncImage(
                    model = track.coverUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = 0.35f }
                        .then(
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) Modifier.blur(32.dp) else Modifier
                        )
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(VishifyDarkNavy.copy(alpha = 0.58f))
                )
            }
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .safeDrawingPadding()
                    .widthIn(max = 640.dp)
                    .padding(horizontal = 20.dp, vertical = 12.dp)
            ) {
                // Header: Close/Back button + Compact song artwork & info + Simple Mode toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(CircleShape)
                            .background(BgSecondary.copy(alpha = 0.72f))
                            .border(1.dp, GlassStroke, CircleShape)
                            .testTag("full_lyrics_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close lyrics and return to player",
                            tint = TextPrimary
                        )
                    }

                    if (!simpleMode) {
                        TrackArtwork(
                            coverUrl = track.coverUrl,
                            contentDescription = "${track.title} artwork",
                            modifier = Modifier.size(44.dp),
                            cornerRadius = 10.dp
                        )
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = track.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = track.displayArtistsText,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    IconButton(
                        onClick = { backgroundPresetIndex = (backgroundPresetIndex + 1) % 4 },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("full_lyrics_bg_preset_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Palette,
                            contentDescription = "Cycle lyrics background style",
                            tint = VishifyMintGreen
                        )
                    }

                    if (!track.instrumental && !simpleMode) {
                        IconButton(
                            onClick = onFetchLyrics,
                            enabled = !isFetchingLyrics,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("full_lyrics_refresh_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Refresh lyrics",
                                tint = if (isFetchingLyrics) TextMuted else MintAccent
                            )
                        }
                    }

                    FilterChip(
                        selected = simpleMode,
                        onClick = { onToggleSimpleMode(!simpleMode) },
                        label = { Text(if (simpleMode) "Simple" else "Rich", maxLines = 1) },
                        shape = CircleShape,
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = PurpleAccent,
                            selectedLabelColor = TextPrimary,
                            containerColor = BgSecondary.copy(alpha = 0.78f),
                            labelColor = TextSecondary
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = simpleMode,
                            borderColor = GlassStroke,
                            selectedBorderColor = MintAccent.copy(alpha = 0.6f)
                        ),
                        modifier = Modifier.testTag("lyrics_simple_mode_toggle")
                    )
                }

                Spacer(Modifier.height(10.dp))

                // Controls Row: Sync status + Live Auto-Scroll toggle + Font Size
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    if (parsedLines.isNotEmpty() && !track.instrumental) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            val badgeText = when {
                                hasExactTimestamps -> "Synced Karaoke"
                                hasTimedPlayback -> "Auto-Paced Live"
                                else -> "Static Lyrics"
                            }
                            Surface(
                                color = if (hasTimedPlayback) MintAccent.copy(alpha = 0.14f) else BgSecondary.copy(alpha = 0.75f),
                                shape = CircleShape,
                                border = BorderStroke(
                                    1.dp,
                                    if (hasTimedPlayback) MintAccent.copy(alpha = 0.5f) else GlassStroke
                                )
                            ) {
                                Text(
                                    text = badgeText,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (hasTimedPlayback) MintAccent else TextSecondary,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }

                            if (hasExactTimestamps || effectiveDurationMs > 0L) {
                                FilterChip(
                                    selected = autoScrollEnabled,
                                    onClick = {
                                        val next = !autoScrollEnabled
                                        autoScrollEnabled = next
                                        userScrolledAway = false
                                        if (next) resyncNonce++
                                    },
                                    label = {
                                        Text(
                                            text = if (autoScrollEnabled) "Auto On" else "Auto Off",
                                            maxLines = 1
                                        )
                                    },
                                    shape = CircleShape,
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MintAccent.copy(alpha = 0.2f),
                                        selectedLabelColor = MintAccent,
                                        containerColor = BgSecondary.copy(alpha = 0.78f),
                                        labelColor = TextSecondary
                                    ),
                                    border = FilterChipDefaults.filterChipBorder(
                                        enabled = true,
                                        selected = autoScrollEnabled,
                                        borderColor = GlassStroke,
                                        selectedBorderColor = MintAccent.copy(alpha = 0.65f)
                                    ),
                                    modifier = Modifier.testTag("full_lyrics_auto_scroll_toggle")
                                )
                            }
                        }
                    } else {
                        Spacer(Modifier.width(1.dp))
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        IconButton(
                            onClick = { onChangeFontSizeLevel((clampedLevel - 1).coerceAtLeast(0)) },
                            enabled = clampedLevel > 0,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("lyrics_font_decrease")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.TextDecrease,
                                contentDescription = "Decrease lyrics text size",
                                tint = if (clampedLevel > 0) TextPrimary else TextMuted
                            )
                        }
                        Text(
                            text = fontSizeLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = TextSecondary,
                            modifier = Modifier.testTag("lyrics_font_size_label")
                        )
                        IconButton(
                            onClick = { onChangeFontSizeLevel((clampedLevel + 1).coerceAtMost(3)) },
                            enabled = clampedLevel < 3,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("lyrics_font_increase")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.TextIncrease,
                                contentDescription = "Increase lyrics text size",
                                tint = if (clampedLevel < 3) TextPrimary else TextMuted
                            )
                        }
                    }
                }

                // Honest notice when LRC timestamps are unavailable
                if (parsedLines.isNotEmpty() && !hasExactTimestamps && !track.instrumental) {
                    Spacer(Modifier.height(8.dp))
                    Surface(
                        color = BgSecondary.copy(alpha = if (simpleMode) 0.45f else 0.78f),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, GlassStroke),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("lyrics_sync_unavailable_notice")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Info,
                                contentDescription = null,
                                tint = PurpleAccent,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = if (hasTimedPlayback) {
                                    "LRC timestamps unavailable. Using auto-paced live scrolling."
                                } else {
                                    "Synchronized lyrics unavailable for this track. Showing static lyrics."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))

                // Reading Surface
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .then(
                            if (!simpleMode) {
                                Modifier
                                    .clip(RoundedCornerShape(24.dp))
                                    .background(
                                        Brush.verticalGradient(
                                            listOf(
                                                PurpleAccent.copy(alpha = 0.14f),
                                                BgSecondary.copy(alpha = 0.62f),
                                                BgElevated.copy(alpha = 0.72f)
                                            )
                                        )
                                    )
                                    .border(1.dp, GlassStroke, RoundedCornerShape(24.dp))
                            } else {
                                Modifier
                            }
                        )
                ) {
                    when {
                        track.instrumental -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(24.dp),
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.MusicNote,
                                    contentDescription = null,
                                    tint = PurpleAccent,
                                    modifier = Modifier.size(40.dp)
                                )
                                Spacer(Modifier.height(10.dp))
                                Text(
                                    text = stringResource(id = R.string.lyrics_instrumental),
                                    style = MaterialTheme.typography.titleLarge,
                                    color = TextPrimary,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }

                        isFetchingLyrics && parsedLines.isEmpty() -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(24.dp),
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                CircularProgressIndicator(color = MintAccent)
                                Spacer(Modifier.height(12.dp))
                                Text(
                                    text = "Loading lyrics...",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = TextSecondary
                                )
                            }
                        }

                        parsedLines.isEmpty() -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(24.dp),
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = stringResource(id = R.string.lyrics_not_added),
                                    style = MaterialTheme.typography.titleLarge,
                                    color = TextSecondary,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(Modifier.height(12.dp))
                                OutlinedButton(
                                    onClick = onFetchLyrics,
                                    shape = CircleShape,
                                    border = BorderStroke(1.dp, MintAccent),
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Text("Check Again", color = MintAccent)
                                }
                            }
                        }

                        else -> {
                            LazyColumn(
                                state = listState,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .testTag("full_lyrics_list"),
                                contentPadding = PaddingValues(
                                    start = if (simpleMode) 4.dp else 18.dp,
                                    end = if (simpleMode) 4.dp else 18.dp,
                                    top = 28.dp,
                                    bottom = 96.dp
                                ),
                                verticalArrangement = Arrangement.spacedBy(if (simpleMode) 14.dp else 12.dp)
                            ) {
                                itemsIndexed(
                                    parsedLines,
                                    key = { idx, item -> "full_lyric_${idx}_${item.timestampMs ?: -1L}" }
                                ) { idx, line ->
                                    val isCurrent = hasTimedPlayback && idx == activeIdx
                                    val isPast = hasTimedPlayback && activeIdx >= 0 && idx < activeIdx
                                    val isNextUp = hasTimedPlayback && activeIdx >= 0 && idx == activeIdx + 1

                                    val lineScale by animateFloatAsState(
                                        targetValue = if (isCurrent) 1.02f else 1.0f,
                                        animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
                                        label = "lyric_line_scale"
                                    )
                                    val lineColor by animateColorAsState(
                                        targetValue = when {
                                            isCurrent -> MintAccent
                                            isPast -> TextSecondary.copy(alpha = 0.56f)
                                            isNextUp -> TextPrimary.copy(alpha = 0.92f)
                                            !hasTimedPlayback -> TextPrimary
                                            else -> TextSecondary.copy(alpha = 0.82f)
                                        },
                                        animationSpec = tween(durationMillis = 220),
                                        label = "lyric_line_color"
                                    )

                                    val lineFontSp = when {
                                        isCurrent -> (baseFontSp + 3f).sp
                                        else -> baseFontSp.sp
                                    }
                                    val lineHeightSp = (lineFontSp.value + 9f).sp

                                    val lineSeekMs = line.timestampMs
                                        ?: timeline.lineStartTimesMs.getOrNull(idx)

                                    val rowModifier = Modifier
                                        .fillMaxWidth()
                                        .graphicsLayer {
                                            scaleX = lineScale
                                            scaleY = lineScale
                                        }
                                        .clip(RoundedCornerShape(16.dp))
                                        .then(
                                            if (!simpleMode && isCurrent) {
                                                Modifier
                                                    .background(
                                                        Brush.horizontalGradient(
                                                            listOf(
                                                                PurpleAccent.copy(alpha = 0.30f),
                                                                MintAccent.copy(alpha = 0.16f)
                                                            )
                                                        )
                                                    )
                                                    .border(
                                                        1.dp,
                                                        MintAccent.copy(alpha = 0.65f),
                                                        RoundedCornerShape(16.dp)
                                                    )
                                            } else {
                                                Modifier
                                            }
                                        )
                                        .then(
                                            if (lineSeekMs != null) {
                                                Modifier.clickable {
                                                    userScrolledAway = false
                                                    onSeekToPositionMs(lineSeekMs)
                                                    resyncNonce++
                                                }
                                            } else {
                                                Modifier
                                            }
                                        )
                                        .padding(
                                            horizontal = if (simpleMode) 6.dp else 14.dp,
                                            vertical = if (isCurrent) 12.dp else 7.dp
                                        )
                                        .testTag(if (isCurrent) "full_lyrics_active_line" else "full_lyrics_line_$idx")

                                    Column(modifier = rowModifier) {
                                        Row(
                                            verticalAlignment = Alignment.Top,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            if (isCurrent) {
                                                Icon(
                                                    imageVector = Icons.Rounded.AutoAwesome,
                                                    contentDescription = "Active lyric line",
                                                    tint = MintAccent,
                                                    modifier = Modifier
                                                        .padding(top = 4.dp)
                                                        .size(16.dp)
                                                )
                                            }
                                            Text(
                                                text = line.text,
                                                style = MaterialTheme.typography.bodyLarge.copy(
                                                    fontSize = lineFontSp,
                                                    lineHeight = lineHeightSp
                                                ),
                                                fontWeight = when {
                                                    isCurrent -> FontWeight.Bold
                                                    isNextUp -> FontWeight.SemiBold
                                                    !hasTimedPlayback -> FontWeight.Normal
                                                    else -> FontWeight.Medium
                                                },
                                                color = lineColor,
                                                modifier = Modifier.weight(1f)
                                            )
                                        }

                                        if (isCurrent) {
                                            Spacer(Modifier.height(8.dp))
                                            val animatedProgress by animateFloatAsState(
                                                targetValue = activeLineProgress,
                                                animationSpec = tween(durationMillis = 120),
                                                label = "lyric_line_progress"
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(3.dp)
                                                    .clip(CircleShape)
                                                    .background(GlassStroke.copy(alpha = 0.55f))
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxWidth(animatedProgress.coerceIn(0.03f, 1f))
                                                        .fillMaxHeight()
                                                        .clip(CircleShape)
                                                        .background(
                                                            Brush.horizontalGradient(
                                                                listOf(PurpleAccent, MintAccent)
                                                            )
                                                        )
                                                )
                                            }
                                        }

                                        if (!simpleMode && line.timestampMs != null) {
                                            Text(
                                                text = formatDuration(line.timestampMs),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (isCurrent) MintAccent.copy(alpha = 0.85f) else TextMuted,
                                                modifier = Modifier.padding(top = 4.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            // Floating Follow-Live Pill when the user scrolled manually away from the active line
                            androidx.compose.animation.AnimatedVisibility(
                                visible = userScrolledAway && hasTimedPlayback && activeIdx in parsedLines.indices,
                                enter = fadeIn(),
                                exit = fadeOut(),
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(bottom = 14.dp)
                            ) {
                                Surface(
                                    color = MintAccent,
                                    shape = CircleShape,
                                    shadowElevation = 6.dp,
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .clickable {
                                            userScrolledAway = false
                                            autoScrollEnabled = true
                                            coroutineScope.launch {
                                                scrollLyricLineToCenter(listState, activeIdx, animate = true)
                                            }
                                        }
                                        .testTag("full_lyrics_sync_live_button")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.MyLocation,
                                            contentDescription = null,
                                            tint = OnMint,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = "Sync to Live Line",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = OnMint
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Interactive Auto-Slider & Playback Strip in Rich Mode
                if (!simpleMode) {
                    Spacer(Modifier.height(12.dp))
                    val safeDuration = effectiveDurationMs.coerceAtLeast(0L)
                    var isScrubbing by remember(track.id) { mutableStateOf(false) }
                    val computedSliderValue = if (safeDuration > 0L) {
                        ((positionMs.toFloat() / safeDuration.toFloat()) * 1000f).coerceIn(0f, 1000f)
                    } else {
                        0f
                    }
                    var scrubSliderValue by remember(track.id) { mutableFloatStateOf(computedSliderValue) }
                    val displayedSliderValue = if (isScrubbing) scrubSliderValue.coerceIn(0f, 1000f) else computedSliderValue
                    val displayedPosMs = if (isScrubbing && safeDuration > 0L) {
                        ((safeDuration * displayedSliderValue) / 1000f).roundToLong().coerceIn(0L, safeDuration)
                    } else {
                        positionMs.coerceAtLeast(0L)
                    }
                    Surface(
                        color = BgSecondary.copy(alpha = 0.86f),
                        shape = RoundedCornerShape(20.dp),
                        border = BorderStroke(1.dp, GlassStroke),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("full_lyrics_playback_bar")
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Slider(
                                value = displayedSliderValue,
                                onValueChange = { newValue ->
                                    isScrubbing = true
                                    scrubSliderValue = newValue.coerceIn(0f, 1000f)
                                },
                                onValueChangeFinished = {
                                    val targetMs = ((safeDuration * scrubSliderValue) / 1000f)
                                        .roundToLong()
                                        .coerceIn(0L, safeDuration)
                                    isScrubbing = false
                                    userScrolledAway = false
                                    if (safeDuration > 0L) {
                                        onSeekToPositionMs(targetMs)
                                    }
                                    resyncNonce++
                                },
                                enabled = safeDuration > 0L,
                                valueRange = 0f..1000f,
                                colors = SliderDefaults.colors(
                                    thumbColor = MintAccent,
                                    activeTrackColor = MintAccent,
                                    inactiveTrackColor = GlassStroke,
                                    disabledThumbColor = TextMuted,
                                    disabledActiveTrackColor = TextMuted.copy(alpha = 0.45f),
                                    disabledInactiveTrackColor = GlassStroke
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("full_lyrics_auto_slider")
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = formatDuration(displayedPosMs),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isScrubbing) MintAccent else TextSecondary
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    IconButton(
                                        onClick = onPrevious,
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Icon(Icons.Rounded.SkipPrevious, contentDescription = "Previous", tint = TextPrimary)
                                    }
                                    Box(
                                        modifier = Modifier
                                            .size(48.dp)
                                            .clip(CircleShape)
                                            .background(MintAccent)
                                            .clickable(onClick = onTogglePlayPause)
                                            .testTag("full_lyrics_play_pause"),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                            contentDescription = if (isPlaying) "Pause" else "Play",
                                            tint = OnMint
                                        )
                                    }
                                    IconButton(
                                        onClick = onNext,
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Icon(Icons.Rounded.SkipNext, contentDescription = "Next", tint = TextPrimary)
                                    }
                                }
                                Text(
                                    text = if (safeDuration > 0L) "-${formatDuration((safeDuration - displayedPosMs).coerceAtLeast(0L))}" else "0:00",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private suspend fun scrollLyricLineToCenter(
    listState: LazyListState,
    targetIndex: Int,
    animate: Boolean
) {
    if (targetIndex < 0) return
    val layoutInfo = listState.layoutInfo
    val viewportHeight = layoutInfo.viewportSize.height
    val visibleItem = layoutInfo.visibleItemsInfo.firstOrNull { it.index == targetIndex }

    if (visibleItem != null && viewportHeight > 0) {
        val itemCenter = visibleItem.offset + (visibleItem.size / 2f)
        val viewportCenter = viewportHeight / 2f
        val delta = itemCenter - viewportCenter
        if (abs(delta) > 6f) {
            if (animate) {
                listState.animateScrollBy(
                    value = delta,
                    animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing)
                )
            } else {
                listState.scrollToItem((targetIndex - 2).coerceAtLeast(0))
            }
        }
        return
    }

    val roughAnchor = (targetIndex - 2).coerceAtLeast(0)
    if (animate) {
        listState.animateScrollToItem(roughAnchor)
    } else {
        listState.scrollToItem(roughAnchor)
    }

    // Refine centering once the target item enters the laid-out viewport.
    val postInfo = listState.layoutInfo
    val postViewportHeight = postInfo.viewportSize.height
    val postItem = postInfo.visibleItemsInfo.firstOrNull { it.index == targetIndex }
    if (postItem != null && postViewportHeight > 0) {
        val delta = (postItem.offset + postItem.size / 2f) - (postViewportHeight / 2f)
        if (abs(delta) > 6f) {
            listState.animateScrollBy(
                value = delta,
                animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing)
            )
        }
    }
}
