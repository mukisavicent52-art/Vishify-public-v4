package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.BgElevated
import com.example.ui.theme.BgPrimary
import com.example.ui.theme.BgSecondary
import com.example.ui.theme.GlassStroke
import com.example.ui.theme.MintAccent
import com.example.ui.theme.OnMint
import com.example.ui.theme.PurpleAccent
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlin.math.abs
import kotlin.math.sin
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Compact animated equalizer wave sticks whose bounce speed scales directly
 * with [playbackSpeed]. Settles gently down to resting dashes when paused
 * or preparing, using Compose frame deltas (no RECORD_AUDIO permission needed).
 */
@Composable
fun MusicWaveBars(
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
    isPreparing: Boolean = false,
    playbackSpeed: Float = 1.0f,
    barCount: Int = 5,
    barWidth: Dp = 3.dp,
    barSpacing: Dp = 2.dp,
    maxHeight: Dp = 16.dp,
    activeColor: Color = MintAccent,
    secondaryColor: Color = PurpleAccent,
    inactiveColor: Color = TextMuted.copy(alpha = 0.55f),
    contentDesc: String? = null
) {
    val activelyAnimating = isPlaying && !isPreparing
    val safeBarCount = barCount.coerceIn(3, 9)
    val clampedSpeed = playbackSpeed.coerceIn(0.25f, 3.0f)

    var phase by remember { mutableFloatStateOf(0f) }
    var energy by remember { mutableFloatStateOf(if (activelyAnimating) 1f else 0f) }

    LaunchedEffect(activelyAnimating, clampedSpeed) {
        var lastFrameMs = withFrameMillis { it }
        while (isActive) {
            val nowMs = withFrameMillis { it }
            val dtSec = ((nowMs - lastFrameMs).coerceIn(0L, 64L)) / 1000f
            lastFrameMs = nowMs

            if (activelyAnimating) {
                energy = (energy + dtSec * 6.0f).coerceAtMost(1f)
                phase = (phase + dtSec * (clampedSpeed * 7.2f)) % 628.3185f
            } else {
                energy = (energy - dtSec * 4.2f).coerceAtLeast(0f)
                if (energy <= 0.001f) {
                    energy = 0f
                    break
                }
            }
        }
    }

    val totalWidth = barWidth * safeBarCount + barSpacing * (safeBarCount - 1)
    val semanticsModifier = if (!contentDesc.isNullOrBlank()) {
        Modifier.semantics { contentDescription = contentDesc }
    } else {
        Modifier
    }

    Canvas(
        modifier = modifier
            .then(semanticsModifier)
            .width(totalWidth)
            .height(maxHeight)
    ) {
        val barW = barWidth.toPx()
        val gap = barSpacing.toPx()
        val h = size.height
        val minBarH = (h * 0.22f).coerceAtLeast(barW * 0.85f)
        val radius = CornerRadius(barW / 2f, barW / 2f)

        val brush = if (energy > 0.04f) {
            Brush.verticalGradient(
                colors = listOf(activeColor, secondaryColor.copy(alpha = 0.88f)),
                startY = 0f,
                endY = h
            )
        } else {
            null
        }

        for (i in 0 until safeBarCount) {
            // Asymmetric harmonic wave per stick so bars rise/fall like real music
            val offset = i * 1.18f
            val waveA = abs(sin(phase + offset))
            val waveB = abs(sin(phase * 1.63f - offset * 0.72f + 0.9f))
            val centerBias = 1f - (abs(i - (safeBarCount - 1) / 2f) / (safeBarCount / 2f + 0.5f)) * 0.28f
            val targetFraction = ((waveA * 0.62f + waveB * 0.38f) * centerBias).coerceIn(0.08f, 1f)
            val blendedFraction = (targetFraction * energy).coerceIn(0f, 1f)
            val barH = (minBarH + (h - minBarH) * blendedFraction).coerceAtMost(h)
            val x = i * (barW + gap)
            val y = (h - barH) / 2f

            if (brush != null) {
                drawRoundRect(
                    brush = brush,
                    topLeft = Offset(x, y),
                    size = Size(barW, barH),
                    cornerRadius = radius
                )
            } else {
                drawRoundRect(
                    color = inactiveColor,
                    topLeft = Offset(x, y),
                    size = Size(barW, barH),
                    cornerRadius = radius
                )
            }
        }
    }
}

private data class InstructorStep(
    val badge: String,
    val title: String,
    val description: String,
    val tip: String,
    val icon: ImageVector,
    val accentColor: Color,
    val showWaveDemo: Boolean = false
)

private val FIRST_SIGNUP_STEPS = listOf(
    InstructorStep(
        badge = "HOME DISCOVERY",
        title = "Explore Fresh Music",
        description = "Your Home feed highlights trending songs, curated playlists, and auto-sliding spotlight banners tailored to Ugandan and global vibes.",
        tip = "Swipe spotlight banners anytime or filter tracks instantly by genre.",
        icon = Icons.Rounded.Home,
        accentColor = MintAccent
    ),
    InstructorStep(
        badge = "LIVE PLAYER",
        title = "Speed-Synced Sound & Lyrics",
        description = "Tap any song to open the full player with rotating artwork, music-speed wave sticks, synced lyrics, equalizer controls, and a sleep timer.",
        tip = "Try changing the demo speed below to see the wave sticks react!",
        icon = Icons.Rounded.GraphicEq,
        accentColor = PurpleAccent,
        showWaveDemo = true
    ),
    InstructorStep(
        badge = "SEARCH & REQUESTS",
        title = "Find or Request Any Song",
        description = "Search by song title, artist, or album. Can't find a track? Tap the floating request bubble to ask the team to add it.",
        tip = "Drag the floating request bubble anywhere along the screen edge.",
        icon = Icons.Rounded.Search,
        accentColor = MintAccent
    ),
    InstructorStep(
        badge = "OFFLINE & LIBRARY",
        title = "Save Tracks & Build Playlists",
        description = "Like songs, build custom playlists, and download tracks for offline playback using rewarded download credits right from any song menu.",
        tip = "Your playlists and offline library stay organized inside the Library tab.",
        icon = Icons.Rounded.OfflinePin,
        accentColor = PurpleAccent
    ),
    InstructorStep(
        badge = "PROFILE & STUDIO",
        title = "Customize & Share Your Sound",
        description = "Update your profile, control audio quality, notifications, and dark mode, or upload your own original tracks from the Profile tab.",
        tip = "You're all set — enjoy listening on VISHIFY!",
        icon = Icons.Rounded.CloudUpload,
        accentColor = MintAccent
    )
)

/**
 * Full-screen interactive walkthrough shown strictly once on a user's very first sign-up.
 */
@Composable
fun FirstSignUpInstructorOverlay(
    userName: String?,
    onComplete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val pagerState = rememberPagerState(pageCount = { FIRST_SIGNUP_STEPS.size })
    val scope = rememberCoroutineScope()
    val firstName = remember(userName) {
        userName
            ?.trim()
            ?.substringBefore(" ")
            ?.takeIf { it.isNotBlank() }
    }
    var demoSpeed by remember { mutableFloatStateOf(1.0f) }

    BackHandler(enabled = true) {
        if (pagerState.currentPage > 0) {
            scope.launch { pagerState.animateScrollToPage(pagerState.currentPage - 1) }
        } else {
            onComplete()
        }
    }

    val isLastStep = pagerState.currentPage == FIRST_SIGNUP_STEPS.lastIndex
    val activeStep = FIRST_SIGNUP_STEPS[pagerState.currentPage]

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(BgPrimary.copy(alpha = 0.92f))
            .clickable(enabled = true, onClick = {}) // consume taps behind overlay
            .safeDrawingPadding()
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .testTag("first_signup_instructor_overlay"),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 460.dp)
                .clip(RoundedCornerShape(28.dp))
                .background(
                    Brush.verticalGradient(
                        listOf(
                            BgElevated.copy(alpha = 0.98f),
                            BgSecondary.copy(alpha = 0.98f)
                        )
                    )
                )
                .border(
                    width = 1.dp,
                    brush = Brush.linearGradient(
                        listOf(
                            MintAccent.copy(alpha = 0.45f),
                            PurpleAccent.copy(alpha = 0.45f)
                        )
                    ),
                    shape = RoundedCornerShape(28.dp)
                )
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top bar: First-time badge + Skip
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Surface(
                    color = MintAccent.copy(alpha = 0.14f),
                    shape = CircleShape,
                    border = BorderStroke(1.dp, MintAccent.copy(alpha = 0.35f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = MintAccent,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = if (firstName != null) "Welcome, $firstName" else "Quick Tour",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MintAccent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                TextButton(
                    onClick = onComplete,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("instructor_skip_button")
                ) {
                    Text(
                        text = if (isLastStep) "Close" else "Skip",
                        style = MaterialTheme.typography.labelLarge,
                        color = TextSecondary
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = "Step ${pagerState.currentPage + 1} of ${FIRST_SIGNUP_STEPS.size}",
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted,
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Start
            )

            Spacer(modifier = Modifier.height(10.dp))

            // Swipeable instructional slides
            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
            ) { pageIndex ->
                val step = FIRST_SIGNUP_STEPS[pageIndex]
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 4.dp, vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .size(92.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.radialGradient(
                                    listOf(
                                        step.accentColor.copy(alpha = 0.28f),
                                        step.accentColor.copy(alpha = 0.06f)
                                    )
                                )
                            )
                            .border(
                                width = 1.5.dp,
                                color = step.accentColor.copy(alpha = 0.55f),
                                shape = CircleShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = step.icon,
                            contentDescription = step.title,
                            tint = step.accentColor,
                            modifier = Modifier.size(44.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(18.dp))

                    Surface(
                        color = step.accentColor.copy(alpha = 0.14f),
                        shape = CircleShape
                    ) {
                        Text(
                            text = step.badge,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = step.accentColor,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Text(
                        text = step.title,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary,
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    Text(
                        text = step.description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary,
                        textAlign = TextAlign.Center
                    )

                    if (step.showWaveDemo) {
                        Spacer(modifier = Modifier.height(16.dp))
                        Surface(
                            color = BgPrimary.copy(alpha = 0.65f),
                            shape = RoundedCornerShape(18.dp),
                            border = BorderStroke(1.dp, GlassStroke),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    MusicWaveBars(
                                        isPlaying = true,
                                        playbackSpeed = demoSpeed,
                                        barCount = 7,
                                        barWidth = 4.dp,
                                        barSpacing = 3.dp,
                                        maxHeight = 26.dp,
                                        contentDesc = "Live wave sticks preview at ${demoSpeed}x speed"
                                    )
                                    Text(
                                        text = "${demoSpeed}x speed",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MintAccent,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    listOf(0.75f, 1.0f, 1.5f, 2.0f).forEach { speed ->
                                        val selected = abs(demoSpeed - speed) < 0.01f
                                        val label = if (speed == 1.0f) "1x" else "${speed}x"
                                        Surface(
                                            color = if (selected) MintAccent else BgSecondary,
                                            shape = CircleShape,
                                            border = BorderStroke(
                                                1.dp,
                                                if (selected) MintAccent else GlassStroke
                                            ),
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .clip(CircleShape)
                                                .clickable { demoSpeed = speed }
                                                .testTag("instructor_speed_demo_$label")
                                        ) {
                                            Box(
                                                contentAlignment = Alignment.Center,
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                            ) {
                                                Text(
                                                    text = label,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (selected) OnMint else TextSecondary
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Surface(
                        color = BgPrimary.copy(alpha = 0.50f),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, GlassStroke),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Tip: ${step.tip}",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Animated pill progress indicators
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                repeat(FIRST_SIGNUP_STEPS.size) { index ->
                    val selected = pagerState.currentPage == index
                    val dotWidth by animateDpAsState(
                        targetValue = if (selected) 24.dp else 7.dp,
                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                        label = "instructor_dot_width"
                    )
                    val dotColor by animateColorAsState(
                        targetValue = if (selected) activeStep.accentColor else GlassStroke,
                        animationSpec = tween(220),
                        label = "instructor_dot_color"
                    )
                    Box(
                        modifier = Modifier
                            .height(7.dp)
                            .width(dotWidth)
                            .clip(CircleShape)
                            .background(dotColor)
                    )
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            // Navigation buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (pagerState.currentPage > 0) {
                    OutlinedButton(
                        onClick = {
                            scope.launch { pagerState.animateScrollToPage(pagerState.currentPage - 1) }
                        },
                        border = BorderStroke(1.dp, GlassStroke),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .height(48.dp)
                            .testTag("instructor_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Previous step",
                            tint = TextPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Back",
                            color = TextPrimary,
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }

                Button(
                    onClick = {
                        if (isLastStep) {
                            onComplete()
                        } else {
                            scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MintAccent,
                        contentColor = OnMint
                    ),
                    shape = CircleShape,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("instructor_next_button")
                ) {
                    Text(
                        text = if (isLastStep) "Start Listening" else "Next",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(
                        imageVector = if (isLastStep) Icons.Rounded.Check else Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}
