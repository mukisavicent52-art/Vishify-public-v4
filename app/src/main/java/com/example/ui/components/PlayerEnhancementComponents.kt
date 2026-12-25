package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.TimerOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.EqualizerPreset
import com.example.data.model.LyricsParser
import com.example.data.model.Track
import com.example.data.model.UserSettings
import com.example.player.EqualizerUiState
import com.example.player.PlaybackController
import com.example.player.SleepTimerPresets
import com.example.ui.theme.BgElevated
import com.example.ui.theme.BgSecondary
import com.example.ui.theme.GlassStroke
import com.example.ui.theme.MintAccent
import com.example.ui.theme.OnMint
import com.example.ui.theme.OnPurple
import com.example.ui.theme.PurpleAccent
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.isDarkThemeEnabled
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EqualizerBottomSheet(
    equalizerState: EqualizerUiState,
    crossfadeDurationSec: Int,
    onSetEqualizerEnabled: (Boolean) -> Unit,
    onSelectPreset: (EqualizerPreset) -> Unit,
    onSetBandGain: (Int, Float) -> Unit,
    onSetBassBoost: (Int) -> Unit,
    onSetCrossfadeDurationSec: (Int) -> Unit,
    onDismiss: () -> Unit,
    onSetVirtualizer: (Int) -> Unit = {}
) {
    val crossfadeOptions = listOf(0, 2, 3, 5, 8)
    val darkTheme = isDarkThemeEnabled
    val curveBrush = remember(darkTheme) {
        Brush.horizontalGradient(listOf(MintAccent, PurpleAccent))
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = BgSecondary,
        contentColor = TextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp)
                .testTag("equalizer_bottom_sheet"),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(MintAccent.copy(alpha = 0.18f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.Equalizer, contentDescription = null, tint = MintAccent)
                    }
                    Column {
                        Text("Audio Equalizer & Cross-Fade", style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                        Text(
                            text = if (equalizerState.enabled) {
                                "${equalizerState.preset.displayName} • ${if (equalizerState.hardwareAttached) "DSP Active" else "Profile Active"}"
                            } else {
                                "Equalizer bypassed (Flat)"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (equalizerState.enabled) MintAccent else TextMuted
                        )
                    }
                }
                Switch(
                    checked = equalizerState.enabled,
                    onCheckedChange = onSetEqualizerEnabled,
                    colors = SwitchDefaults.colors(checkedThumbColor = OnMint, checkedTrackColor = MintAccent),
                    modifier = Modifier.testTag("eq_master_switch")
                )
            }

            // Live EQ Response Curve Preview
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(84.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(BgElevated.copy(alpha = 0.7f))
                    .border(1.dp, if (equalizerState.enabled) MintAccent.copy(alpha = 0.4f) else GlassStroke, RoundedCornerShape(16.dp))
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val gains = if (equalizerState.enabled) equalizerState.bandGainsDb else listOf(0f, 0f, 0f, 0f, 0f)
                    val w = size.width
                    val h = size.height
                    val midY = h / 2f

                    // Center 0dB reference line
                    drawLine(
                        color = GlassStroke,
                        start = Offset(0f, midY),
                        end = Offset(w, midY),
                        strokeWidth = 1.dp.toPx()
                    )

                    val points = List(5) { idx ->
                        val x = (idx.toFloat() / 4f) * w
                        val norm = (gains.getOrElse(idx) { 0f } / 12f).coerceIn(-1f, 1f)
                        val y = midY - (norm * (h * 0.42f))
                        Offset(x, y)
                    }

                    val linePath = Path().apply {
                        moveTo(points.first().x, points.first().y)
                        for (i in 0 until points.lastIndex) {
                            val p0 = points[i]
                            val p1 = points[i + 1]
                            val cx = (p0.x + p1.x) / 2f
                            cubicTo(cx, p0.y, cx, p1.y, p1.x, p1.y)
                        }
                    }

                    drawPath(
                        path = linePath,
                        brush = if (equalizerState.enabled) curveBrush else Brush.horizontalGradient(listOf(TextMuted, TextMuted)),
                        style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                    )

                    points.forEach { pt ->
                        drawCircle(
                            color = if (equalizerState.enabled) MintAccent else TextMuted,
                            radius = 4.dp.toPx(),
                            center = pt
                        )
                    }
                }
            }

            // Preset Modes
            Text("Preset Modes", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(EqualizerPreset.entries, key = { it.name }) { preset ->
                    val selected = equalizerState.preset == preset
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectPreset(preset) },
                        label = { Text(preset.displayName) },
                        shape = CircleShape,
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MintAccent,
                            selectedLabelColor = OnMint,
                            containerColor = BgElevated,
                            labelColor = TextSecondary
                        ),
                        modifier = Modifier.testTag("eq_preset_${preset.name.lowercase()}")
                    )
                }
            }

            // 5-Band Frequency Controls
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Frequency Bands (-12 dB to +12 dB)", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                for (bandIdx in 0 until 5) {
                    val label = equalizerState.bandLabels.getOrElse(bandIdx) { "${bandIdx + 1}" }
                    val gain = equalizerState.bandGainsDb.getOrElse(bandIdx) { 0f }
                    val formattedDb = (if (gain >= 0f) "+" else "") + "%.1f dB".format(gain)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelMedium,
                            color = TextSecondary,
                            modifier = Modifier.width(62.dp)
                        )
                        Slider(
                            value = gain,
                            onValueChange = { onSetBandGain(bandIdx, it) },
                            valueRange = -12f..12f,
                            colors = SliderDefaults.colors(
                                thumbColor = MintAccent,
                                activeTrackColor = MintAccent,
                                inactiveTrackColor = GlassStroke
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("eq_band_slider_$bandIdx")
                        )
                        Text(
                            text = formattedDb,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (gain != 0f && equalizerState.enabled) MintAccent else TextMuted,
                            modifier = Modifier.width(56.dp),
                            textAlign = TextAlign.End
                        )
                    }
                }
            }

            // Bass Boost Slider
            val bassPct = (equalizerState.bassBoostStrength / 10f).roundToInt().coerceIn(0, 100)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Bass Boost", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    Text("$bassPct%", style = MaterialTheme.typography.labelLarge, color = PurpleAccent, fontWeight = FontWeight.Bold)
                }
                Slider(
                    value = equalizerState.bassBoostStrength.toFloat(),
                    onValueChange = { onSetBassBoost(it.roundToInt()) },
                    valueRange = 0f..1000f,
                    colors = SliderDefaults.colors(
                        thumbColor = PurpleAccent,
                        activeTrackColor = PurpleAccent,
                        inactiveTrackColor = GlassStroke
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("eq_bass_boost_slider")
                )
            }

            // Virtualizer / 3D Surround (only active when supported by device DSP)
            val virtPct = (equalizerState.virtualizerStrength / 10f).roundToInt().coerceIn(0, 100)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (equalizerState.virtualizerSupported) "Virtualizer (3D Audio)" else "Virtualizer (Device N/A)",
                        style = MaterialTheme.typography.titleMedium,
                        color = if (equalizerState.virtualizerSupported) TextPrimary else TextMuted
                    )
                    Text(
                        text = if (equalizerState.virtualizerSupported) "$virtPct%" else "Unsupported",
                        style = MaterialTheme.typography.labelLarge,
                        color = if (equalizerState.virtualizerSupported) MintAccent else TextMuted,
                        fontWeight = FontWeight.Bold
                    )
                }
                Slider(
                    value = equalizerState.virtualizerStrength.toFloat(),
                    onValueChange = { onSetVirtualizer(it.roundToInt()) },
                    enabled = equalizerState.virtualizerSupported,
                    valueRange = 0f..1000f,
                    colors = SliderDefaults.colors(
                        thumbColor = MintAccent,
                        activeTrackColor = MintAccent,
                        inactiveTrackColor = GlassStroke
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("eq_virtualizer_slider")
                )
            }

            HorizontalDivider(color = GlassStroke)

            // Cross-Fade Controls
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Track Cross-Fade", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                        Text(
                            "Smoothly blends outgoing and incoming tracks",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                    Text(
                        text = if (crossfadeDurationSec == 0) "Off" else "${crossfadeDurationSec}s",
                        style = MaterialTheme.typography.labelLarge,
                        color = MintAccent,
                        fontWeight = FontWeight.Bold
                    )
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(crossfadeOptions, key = { it }) { sec ->
                        val selected = crossfadeDurationSec == sec
                        FilterChip(
                            selected = selected,
                            onClick = { onSetCrossfadeDurationSec(sec) },
                            label = { Text(if (sec == 0) "Off" else "${sec}s") },
                            shape = CircleShape,
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = PurpleAccent,
                                selectedLabelColor = OnPurple,
                                containerColor = BgElevated,
                                labelColor = TextSecondary
                            ),
                            modifier = Modifier.testTag("crossfade_chip_$sec")
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun DynamicSyncedLyricsCard(
    track: Track,
    resolvedLyrics: String?,
    positionMs: Long,
    isFetchingLyrics: Boolean,
    onFetchLyrics: () -> Unit,
    onSeekToPositionMs: (Long) -> Unit,
    modifier: Modifier = Modifier,
    durationMs: Long = track.durationMs,
    isTrackLoaded: Boolean = true,
    isPlaying: Boolean = false,
    onAutoFetchLyrics: (() -> Unit)? = null,
    onStartPlaybackAndSync: (() -> Unit)? = null
) {
    var autoScroll by rememberSaveable(track.id) { mutableStateOf(true) }
    var userScrolledAway by remember(track.id) { mutableStateOf(false) }
    val coroutineScope = rememberCoroutineScope()
    val effectiveDurationMs = durationMs.takeIf { it > 0L } ?: track.durationMs.coerceAtLeast(0L)
    val rawText = resolvedLyrics?.takeIf { it.isNotBlank() } ?: track.lyrics
    val timeline = remember(track.id, rawText, effectiveDurationMs, autoScroll) {
        LyricsParser.resolveTimeline(
            rawLyrics = rawText,
            durationMs = effectiveDurationMs,
            enableEstimatedPacing = autoScroll
        )
    }
    val parsedLines = timeline.lines
    val hasTimestamps = timeline.hasExactTimestamps
    val hasTimedPlayback = timeline.hasTimedPlayback
    val activeIdx = remember(timeline, positionMs, hasTimedPlayback, isTrackLoaded) {
        if (isTrackLoaded && hasTimedPlayback) {
            LyricsParser.activeLineIndex(timeline, positionMs)
        } else {
            -1
        }
    }
    val activeLineProgress = remember(timeline, activeIdx, positionMs, isTrackLoaded) {
        if (isTrackLoaded && activeIdx in parsedLines.indices) {
            LyricsParser.lineProgress(timeline, activeIdx, positionMs)
        } else {
            0f
        }
    }
    val listState = rememberLazyListState()

    LaunchedEffect(listState, track.id, isTrackLoaded, hasTimedPlayback, autoScroll) {
        listState.interactionSource.interactions.collect { interaction ->
            if (interaction is DragInteraction.Start && isTrackLoaded && hasTimedPlayback && autoScroll) {
                userScrolledAway = true
            }
        }
    }

    LaunchedEffect(userScrolledAway, track.id) {
        if (userScrolledAway) {
            delay(4500L)
            userScrolledAway = false
        }
    }

    LaunchedEffect(track.id) {
        userScrolledAway = false
        if (isTrackLoaded && hasTimedPlayback && activeIdx in parsedLines.indices) {
            scrollCardLineToCenter(listState, activeIdx, animate = false)
        } else {
            listState.scrollToItem(0)
        }
        if (rawText.isNullOrBlank() && !track.instrumental) {
            (onAutoFetchLyrics ?: onFetchLyrics).invoke()
        }
    }

    LaunchedEffect(activeIdx, autoScroll, userScrolledAway, isTrackLoaded, hasTimedPlayback) {
        if (autoScroll && !userScrolledAway && isTrackLoaded && hasTimedPlayback && activeIdx in parsedLines.indices) {
            scrollCardLineToCenter(listState, activeIdx, animate = true)
        }
    }

    GlassCard(
        modifier = modifier
            .fillMaxSize()
            .padding(vertical = 8.dp)
            .testTag("full_player_lyrics_card"),
        cornerRadius = 24.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(18.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("Lyrics", style = MaterialTheme.typography.titleLarge, color = MintAccent)
                        if (parsedLines.isNotEmpty()) {
                            val badgeLabel = when {
                                hasTimestamps -> "SYNCED"
                                hasTimedPlayback -> "AUTO"
                                else -> "STATIC"
                            }
                            Surface(
                                color = if (hasTimedPlayback) MintAccent.copy(alpha = 0.16f) else PurpleAccent.copy(alpha = 0.18f),
                                shape = CircleShape,
                                border = BorderStroke(1.dp, if (hasTimedPlayback) MintAccent.copy(alpha = 0.5f) else GlassStroke)
                            ) {
                                Text(
                                    text = badgeLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (hasTimedPlayback) MintAccent else TextSecondary,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    Text(
                        "${track.title} • ${track.artistName}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    if (!track.instrumental) {
                        IconButton(
                            onClick = onFetchLyrics,
                            enabled = !isFetchingLyrics,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("lyrics_refresh_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Fetch or refresh lyrics",
                                tint = if (isFetchingLyrics) TextMuted else MintAccent
                            )
                        }
                    }
                    if (hasTimestamps || (parsedLines.isNotEmpty() && effectiveDurationMs > 0L)) {
                        Text("Sync", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                        Switch(
                            checked = autoScroll,
                            onCheckedChange = {
                                autoScroll = it
                                userScrolledAway = false
                            },
                            colors = SwitchDefaults.colors(checkedThumbColor = OnMint, checkedTrackColor = MintAccent),
                            modifier = Modifier.testTag("lyrics_auto_scroll_switch")
                        )
                    }
                }
            }

            if (!isTrackLoaded && onStartPlaybackAndSync != null && !track.instrumental) {
                Spacer(Modifier.height(10.dp))
                Surface(
                    color = PurpleAccent.copy(alpha = 0.18f),
                    shape = CircleShape,
                    border = BorderStroke(1.dp, MintAccent.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(CircleShape)
                        .clickable { onStartPlaybackAndSync() }
                        .testTag("lyrics_play_and_sync_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.GraphicEq,
                            contentDescription = null,
                            tint = MintAccent,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Play this track to follow live scrolling lyrics",
                            style = MaterialTheme.typography.labelMedium,
                            color = MintAccent,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            AnimatedVisibility(visible = isTrackLoaded && activeIdx in parsedLines.indices) {
                if (isTrackLoaded && activeIdx in parsedLines.indices) {
                    Spacer(Modifier.height(10.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(PurpleAccent.copy(alpha = 0.22f))
                            .border(1.dp, MintAccent.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                            .testTag("lyrics_active_line_banner")
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = MintAccent, modifier = Modifier.size(16.dp))
                                Text(
                                    text = parsedLines[activeIdx].text,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MintAccent,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            val bannerProgress by animateFloatAsState(
                                targetValue = activeLineProgress,
                                animationSpec = tween(durationMillis = 120),
                                label = "card_lyric_progress"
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
                                        .fillMaxWidth(bannerProgress.coerceIn(0.03f, 1f))
                                        .fillMaxHeight()
                                        .clip(CircleShape)
                                        .background(MintAccent)
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            when {
                track.instrumental -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text = stringResource(id = R.string.lyrics_instrumental),
                            style = MaterialTheme.typography.titleLarge,
                            color = TextSecondary,
                            textAlign = TextAlign.Center
                        )
                    }
                }
                isFetchingLyrics && parsedLines.isEmpty() -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(color = MintAccent, strokeWidth = 2.5.dp)
                            Text(
                                text = "Fetching synchronized lyrics...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary
                            )
                        }
                    }
                }
                parsedLines.isEmpty() -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = stringResource(id = R.string.lyrics_not_added),
                                style = MaterialTheme.typography.titleLarge,
                                color = TextSecondary,
                                textAlign = TextAlign.Center
                            )
                            OutlinedButton(
                                onClick = onFetchLyrics,
                                shape = CircleShape,
                                border = BorderStroke(1.dp, MintAccent),
                                modifier = Modifier.testTag("lyrics_retry_fetch_button")
                            ) {
                                Icon(Icons.Rounded.Refresh, contentDescription = null, tint = MintAccent, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Fetch Synced Lyrics", color = MintAccent)
                            }
                        }
                    }
                }
                else -> {
                    Box(modifier = Modifier.fillMaxSize()) {
                        LazyColumn(
                            state = listState,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            contentPadding = PaddingValues(top = 12.dp, bottom = 56.dp),
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("synced_lyrics_lazy_column")
                        ) {
                            itemsIndexed(parsedLines) { idx, line ->
                                val isActive = isTrackLoaded && hasTimedPlayback && idx == activeIdx
                                val ts = line.timestampMs
                                val seekMs = ts ?: timeline.lineStartTimesMs.getOrNull(idx)
                                val textColor by animateColorAsState(
                                    targetValue = if (isActive) {
                                        MintAccent
                                    } else if (isTrackLoaded && activeIdx > idx) {
                                        TextMuted
                                    } else {
                                        TextSecondary
                                    },
                                    animationSpec = tween(durationMillis = 200),
                                    label = "card_lyric_color"
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (isActive) MintAccent.copy(alpha = 0.14f) else Color.Transparent)
                                        .then(
                                            if (seekMs != null) {
                                                Modifier.clickable {
                                                    userScrolledAway = false
                                                    onSeekToPositionMs(seekMs)
                                                }
                                            } else {
                                                Modifier
                                            }
                                        )
                                        .padding(horizontal = 8.dp, vertical = 6.dp)
                                        .testTag("lyric_line_$idx"),
                                    verticalAlignment = Alignment.Top,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    if (ts != null) {
                                        Text(
                                            text = formatDuration(ts),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (isActive) MintAccent else TextMuted,
                                            modifier = Modifier.padding(top = 3.dp)
                                        )
                                    }
                                    Text(
                                        text = line.text,
                                        style = if (isActive) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyLarge,
                                        color = textColor,
                                        fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }

                        if (userScrolledAway && isTrackLoaded && hasTimedPlayback && activeIdx in parsedLines.indices) {
                            Surface(
                                color = MintAccent,
                                shape = CircleShape,
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(bottom = 8.dp)
                                    .clip(CircleShape)
                                    .clickable {
                                        userScrolledAway = false
                                        autoScroll = true
                                        coroutineScope.launch {
                                            scrollCardLineToCenter(listState, activeIdx, animate = true)
                                        }
                                    }
                                    .testTag("card_lyrics_sync_live_button")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(Icons.Rounded.MyLocation, contentDescription = null, tint = OnMint, modifier = Modifier.size(14.dp))
                                    Text("Sync to Live", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = OnMint)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private suspend fun scrollCardLineToCenter(
    listState: LazyListState,
    targetIndex: Int,
    animate: Boolean
) {
    if (targetIndex < 0) return
    val layoutInfo = listState.layoutInfo
    val viewportHeight = layoutInfo.viewportSize.height
    val visibleItem = layoutInfo.visibleItemsInfo.firstOrNull { it.index == targetIndex }
    if (visibleItem != null && viewportHeight > 0) {
        val delta = (visibleItem.offset + visibleItem.size / 2f) - (viewportHeight / 2f)
        if (abs(delta) > 6f) {
            if (animate) {
                listState.animateScrollBy(
                    value = delta,
                    animationSpec = tween(durationMillis = 380, easing = FastOutSlowInEasing)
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
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SleepTimerBottomSheet(
    sleepTimerDurationMinutes: Int?,
    sleepTimerRemainingMs: Long?,
    onStartSleepTimer: (Int) -> Unit,
    onAddSleepTimerMinutes: (Int) -> Unit,
    onCancelSleepTimer: () -> Unit,
    onDismiss: () -> Unit
) {
    val presets = SleepTimerPresets.DEFAULT_MINUTES
    val extraPresets = listOf(5, 10, 90)
    val isActive = (sleepTimerRemainingMs ?: 0L) > 0L
    val totalMs = ((sleepTimerDurationMinutes ?: 0) * 60_000L).coerceAtLeast(1L)
    val progress = if (isActive) {
        ((sleepTimerRemainingMs ?: 0L).toFloat() / totalMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = BgSecondary,
        contentColor = TextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp)
                .testTag("sleep_timer_bottom_sheet"),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(PurpleAccent.copy(alpha = 0.2f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.Bedtime, contentDescription = null, tint = MintAccent)
                    }
                    Column {
                        Text("Sleep Timer", style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                        Text(
                            text = if (isActive) {
                                "Stops playback automatically in ${SleepTimerPresets.formatCountdown(sleepTimerRemainingMs ?: 0L)}"
                            } else {
                                "Automatically fade out and stop music playback"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isActive) MintAccent else TextSecondary
                        )
                    }
                }
                if (isActive) {
                    Surface(
                        color = MintAccent.copy(alpha = 0.16f),
                        shape = CircleShape,
                        border = BorderStroke(1.dp, MintAccent.copy(alpha = 0.55f)),
                        modifier = Modifier.testTag("sleep_timer_active_countdown")
                    ) {
                        Text(
                            text = SleepTimerPresets.formatCountdown(sleepTimerRemainingMs ?: 0L),
                            style = MaterialTheme.typography.labelLarge,
                            color = MintAccent,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            if (isActive) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(CircleShape)
                        .background(BgElevated)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(progress)
                            .height(6.dp)
                            .clip(CircleShape)
                            .background(Brush.horizontalGradient(listOf(MintAccent, PurpleAccent)))
                    )
                }
            }

            Text("Select Duration", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                presets.forEach { minutes ->
                    val selected = isActive && sleepTimerDurationMinutes == minutes
                    FilterChip(
                        selected = selected,
                        onClick = { onStartSleepTimer(minutes) },
                        label = {
                            Text(
                                text = "${minutes}m",
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                            )
                        },
                        shape = CircleShape,
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MintAccent,
                            selectedLabelColor = OnMint,
                            containerColor = BgElevated,
                            labelColor = TextPrimary
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selected,
                            borderColor = GlassStroke,
                            selectedBorderColor = MintAccent
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("sleep_timer_preset_$minutes")
                    )
                }
            }

            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(extraPresets, key = { it }) { minutes ->
                    val selected = isActive && sleepTimerDurationMinutes == minutes
                    FilterChip(
                        selected = selected,
                        onClick = { onStartSleepTimer(minutes) },
                        label = { Text("$minutes min") },
                        shape = CircleShape,
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = PurpleAccent,
                            selectedLabelColor = OnPurple,
                            containerColor = BgElevated,
                            labelColor = TextSecondary
                        ),
                        modifier = Modifier.testTag("sleep_timer_extra_$minutes")
                    )
                }
            }

            if (isActive) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { onAddSleepTimerMinutes(5) },
                        shape = CircleShape,
                        border = BorderStroke(1.dp, MintAccent),
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("sleep_timer_add_5_button")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, tint = MintAccent, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("5 min", color = MintAccent)
                    }
                    OutlinedButton(
                        onClick = onCancelSleepTimer,
                        shape = CircleShape,
                        border = BorderStroke(1.dp, GlassStroke),
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("sleep_timer_cancel_button")
                    ) {
                        Icon(Icons.Rounded.TimerOff, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Turn Off", color = TextSecondary)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaybackSettingsBottomSheet(
    settings: UserSettings,
    equalizerState: EqualizerUiState,
    sleepTimerDurationMinutes: Int?,
    sleepTimerRemainingMs: Long?,
    isGuestMode: Boolean,
    onStartSleepTimer: (Int) -> Unit,
    onCancelSleepTimer: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onSetCrossfadeDurationSec: (Int) -> Unit,
    onSetStreamingQuality: (String) -> Unit,
    onSetAutoplay: (Boolean) -> Unit,
    onSetGaplessPlayback: (Boolean) -> Unit,
    onSetWifiOnly: (Boolean) -> Unit,
    onSetDarkModeEnabled: (Boolean) -> Unit,
    onDismiss: () -> Unit,
    onShareTrack: (() -> Unit)? = null,
    onAddToPlaylist: (() -> Unit)? = null,
    onOpenTrackDetails: (() -> Unit)? = null,
    playbackSpeed: Float = 1.0f,
    onSetPlaybackSpeed: ((Float) -> Unit)? = null
) {
    val sleepOptions = SleepTimerPresets.DEFAULT_MINUTES
    val crossfadeOptions = listOf(0, 2, 3, 5, 8)
    val qualityOptions = listOf("Standard (128 kbps)", "High (320 kbps)", "Lossless")
    val isTimerActive = (sleepTimerRemainingMs ?: 0L) > 0L

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = BgSecondary,
        contentColor = TextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp)
                .testTag("playback_settings_bottom_sheet"),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(MintAccent.copy(alpha = 0.18f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.Settings, contentDescription = null, tint = MintAccent)
                }
                Column {
                    Text("Song & Playback Settings", style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                    Text("Customize sleep timer, audio quality, equalizer & theme", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                }
            }

            // Sleep Timer Quick Row
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Sleep Timer", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    Text(
                        text = if (isTimerActive) {
                            "Stops in ${SleepTimerPresets.formatCountdown(sleepTimerRemainingMs ?: 0L)}"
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
                                containerColor = BgElevated,
                                labelColor = TextSecondary
                            )
                        )
                    }
                    items(sleepOptions, key = { it }) { min ->
                        val selected = isTimerActive && sleepTimerDurationMinutes == min
                        FilterChip(
                            selected = selected,
                            onClick = { onStartSleepTimer(min) },
                            label = { Text("${min}m") },
                            shape = CircleShape,
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MintAccent,
                                selectedLabelColor = OnMint,
                                containerColor = BgElevated,
                                labelColor = TextSecondary
                            )
                        )
                    }
                }
            }

            HorizontalDivider(color = GlassStroke)

            // Equalizer Shortcut
            OutlinedButton(
                onClick = {
                    onDismiss()
                    onOpenEqualizer()
                },
                shape = CircleShape,
                border = BorderStroke(1.dp, MintAccent),
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("settings_sheet_equalizer_button")
            ) {
                Icon(Icons.Rounded.Equalizer, contentDescription = null, tint = MintAccent, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (equalizerState.enabled) {
                        "Audio Equalizer (${equalizerState.preset.displayName})"
                    } else {
                        "Open Audio Equalizer & Bass Boost"
                    },
                    color = MintAccent,
                    fontWeight = FontWeight.SemiBold
                )
            }

            // Cross-Fade
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Cross-Fade Between Tracks", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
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
                                containerColor = BgElevated,
                                labelColor = TextSecondary
                            )
                        )
                    }
                }
            }

            if (onSetPlaybackSpeed != null) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Playback Speed", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(PlaybackController.SPEED_PRESETS, key = { it }) { speed ->
                            val selected = kotlin.math.abs(playbackSpeed - speed) < 0.02f
                            val label = if (speed == 1.0f) "1.0x" else "${speed}x"
                            FilterChip(
                                selected = selected,
                                onClick = { onSetPlaybackSpeed(speed) },
                                label = { Text(label) },
                                shape = CircleShape,
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MintAccent,
                                    selectedLabelColor = OnMint,
                                    containerColor = BgElevated,
                                    labelColor = TextSecondary
                                )
                            )
                        }
                    }
                }
            }

            if (!isGuestMode) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Streaming Quality", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(qualityOptions, key = { it }) { quality ->
                            val selected = settings.streamingQuality == quality
                            FilterChip(
                                selected = selected,
                                onClick = { onSetStreamingQuality(quality) },
                                label = { Text(quality) },
                                shape = CircleShape,
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MintAccent,
                                    selectedLabelColor = OnMint,
                                    containerColor = BgElevated,
                                    labelColor = TextSecondary
                                )
                            )
                        }
                    }
                }

                SheetToggleRow("Autoplay next tracks", settings.autoplay, onSetAutoplay)
                SheetToggleRow("Gapless playback", settings.gaplessPlayback, onSetGaplessPlayback)
                SheetToggleRow("Wi-Fi only streaming", settings.wifiOnly, onSetWifiOnly)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = if (settings.darkModeEnabled) Icons.Rounded.DarkMode else Icons.Rounded.LightMode,
                        contentDescription = null,
                        tint = PurpleAccent,
                        modifier = Modifier.size(20.dp)
                    )
                    Text("Dark Mode", style = MaterialTheme.typography.bodyLarge, color = TextPrimary)
                }
                Switch(
                    checked = settings.darkModeEnabled,
                    onCheckedChange = onSetDarkModeEnabled,
                    colors = SwitchDefaults.colors(checkedThumbColor = OnMint, checkedTrackColor = MintAccent)
                )
            }

            if (onAddToPlaylist != null || onShareTrack != null || onOpenTrackDetails != null) {
                HorizontalDivider(color = GlassStroke)
                Text("Track Actions", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (onAddToPlaylist != null && !isGuestMode) {
                        OutlinedButton(
                            onClick = {
                                onDismiss()
                                onAddToPlaylist()
                            },
                            shape = CircleShape,
                            border = BorderStroke(1.dp, PurpleAccent),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, contentDescription = null, tint = PurpleAccent, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Playlist", color = PurpleAccent, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    if (onShareTrack != null) {
                        OutlinedButton(
                            onClick = {
                                onDismiss()
                                onShareTrack()
                            },
                            shape = CircleShape,
                            border = BorderStroke(1.dp, GlassStroke),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Share", color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    if (onOpenTrackDetails != null && !isGuestMode) {
                        OutlinedButton(
                            onClick = {
                                onDismiss()
                                onOpenTrackDetails()
                            },
                            shape = CircleShape,
                            border = BorderStroke(1.dp, GlassStroke),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("full_player_track_details_button")
                        ) {
                            Icon(Icons.Rounded.Info, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Details", color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SheetToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, color = TextPrimary)
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(checkedThumbColor = OnMint, checkedTrackColor = MintAccent)
        )
    }
}
