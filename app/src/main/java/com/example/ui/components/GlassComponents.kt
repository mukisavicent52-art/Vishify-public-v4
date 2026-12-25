package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Info
import com.example.ads.RewardedAdState
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas as ComposeCanvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.compose.SubcomposeAsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.example.R
import com.example.data.local.VishifyCacheConfig
import kotlin.math.roundToInt
import com.example.data.model.Playlist
import com.example.data.model.Track
import com.example.data.model.TrackFileNaming
import com.example.data.repository.DownloadBannerStage
import com.example.data.repository.DownloadBannerState
import com.example.player.PlaybackController
import com.example.player.PlaybackState
import com.example.player.SleepTimerPresets
import com.example.ui.theme.BgDeepPurple
import com.example.ui.theme.BgElevated
import com.example.ui.theme.BgGlass
import com.example.ui.theme.BgPrimary
import com.example.ui.theme.BgSecondary
import com.example.ui.theme.BrightMint
import com.example.ui.theme.DeepTeal
import com.example.ui.theme.ErrorAccent
import com.example.ui.theme.GlassStroke
import com.example.ui.theme.MintAccent
import com.example.ui.theme.MintContainer
import com.example.ui.theme.OnMint
import com.example.ui.theme.PurpleAccent
import com.example.ui.theme.TealAccent
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VishifyGradients
import com.example.ui.theme.isDarkThemeEnabled
import kotlinx.coroutines.isActive

private object VishifyBackdropCache {
    @Volatile
    private var cachedDarkBitmap: ImageBitmap? = null

    @Volatile
    private var cachedLightBitmap: ImageBitmap? = null

    fun getOrCreate(
        density: androidx.compose.ui.unit.Density,
        layoutDirection: androidx.compose.ui.unit.LayoutDirection,
        isDark: Boolean
    ): ImageBitmap {
        val current = if (isDark) cachedDarkBitmap else cachedLightBitmap
        current?.let { return it }
        synchronized(this) {
            val rechecked = if (isDark) cachedDarkBitmap else cachedLightBitmap
            rechecked?.let { return it }
            val bmpWidth = 120
            val bmpHeight = 240
            val bitmap = ImageBitmap(bmpWidth, bmpHeight)
            val bmpSize = Size(bmpWidth.toFloat(), bmpHeight.toFloat())
            val tealAlpha = if (isDark) 0.28f else 0.14f
            val mintAlpha = if (isDark) 0.16f else 0.12f
            val purpleAlpha = if (isDark) 0.26f else 0.12f
            CanvasDrawScope().draw(
                density = density,
                layoutDirection = layoutDirection,
                canvas = ComposeCanvas(bitmap),
                size = bmpSize
            ) {
                // Deep navy to subtle deep-purple atmospheric vertical gradient
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = if (isDark) {
                            listOf(BgPrimary, BgSecondary, BgDeepPurple.copy(alpha = 0.85f), BgPrimary)
                        } else {
                            listOf(BgPrimary, BgSecondary, BgDeepPurple.copy(alpha = 0.45f), BgPrimary)
                        }
                    )
                )
                // Top-left deep teal ambient wash
                val c1 = Offset(bmpSize.width * 0.12f, bmpSize.height * 0.08f)
                val r1 = bmpSize.maxDimension * 0.62f
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            (if (isDark) DeepTeal else TealAccent).copy(alpha = if (isDark) 0.72f else tealAlpha),
                            TealAccent.copy(alpha = tealAlpha * 0.5f),
                            Color.Transparent
                        ),
                        center = c1,
                        radius = r1
                    ),
                    radius = r1,
                    center = c1
                )
                // Right-side mint-green soft radial glow
                val c2 = Offset(bmpSize.width * 0.92f, bmpSize.height * 0.30f)
                val r2 = bmpSize.maxDimension * 0.50f
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(MintAccent.copy(alpha = mintAlpha), Color.Transparent),
                        center = c2,
                        radius = r2
                    ),
                    radius = r2,
                    center = c2
                )
                // Bottom violet/deep-purple transition glow
                val c3 = Offset(bmpSize.width * 0.48f, bmpSize.height * 0.88f)
                val r3 = bmpSize.maxDimension * 0.54f
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(PurpleAccent.copy(alpha = purpleAlpha), Color.Transparent),
                        center = c3,
                        radius = r3
                    ),
                    radius = r3,
                    center = c3
                )
                // Lower-left subtle teal counter-light
                val c4 = Offset(bmpSize.width * 0.10f, bmpSize.height * 0.70f)
                val r4 = bmpSize.maxDimension * 0.42f
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(TealAccent.copy(alpha = tealAlpha * 0.55f), Color.Transparent),
                        center = c4,
                        radius = r4
                    ),
                    radius = r4,
                    center = c4
                )
            }
            if (isDark) {
                cachedDarkBitmap = bitmap
            } else {
                cachedLightBitmap = bitmap
            }
            return bitmap
        }
    }
}

@Composable
fun VishifyBackground(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val isDark = isDarkThemeEnabled
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(BgPrimary)
    ) {
        key(isDark) {
            Spacer(
                modifier = Modifier
                    .matchParentSize()
                    .drawWithCache {
                        val cachedBackdrop = VishifyBackdropCache.getOrCreate(this, layoutDirection, isDark)
                        onDrawBehind {
                            drawImage(
                                image = cachedBackdrop,
                                dstSize = IntSize(
                                    width = size.width.roundToInt().coerceAtLeast(1),
                                    height = size.height.roundToInt().coerceAtLeast(1)
                                ),
                                filterQuality = FilterQuality.Medium
                            )
                        }
                    }
            )
        }
        content()
    }
}

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 20.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val shape = RoundedCornerShape(cornerRadius)
    val clickableModifier = if (onClick != null) {
        modifier
            .clip(shape)
            .clickable(onClick = onClick)
    } else {
        modifier.clip(shape)
    }
    Box(
        modifier = clickableModifier
            .background(VishifyGradients.glassCard(), shape)
            .border(1.dp, VishifyGradients.cardBorder(), shape),
        content = content
    )
}

@Composable
fun PlayNowGradientButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector = Icons.Rounded.PlayArrow
) {
    val brush = VishifyGradients.primaryAction()
    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(CircleShape)
            .background(brush, CircleShape)
            .border(1.dp, MintAccent.copy(alpha = 0.6f), CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = OnMint,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = OnMint
            )
        }
    }
}

@Composable
fun rememberIsOnline(): Boolean {
    val context = LocalContext.current
    val flow = remember(context) { VishifyCacheConfig.onlineStateFlow(context) }
    val isOnline by flow.collectAsStateWithLifecycle()
    return isOnline
}

@Composable
fun rememberOfflineAwareImageRequest(
    imageUrl: String?,
    isOnline: Boolean
): ImageRequest? {
    val context = LocalContext.current
    return remember(context, imageUrl, isOnline) {
        val clean = imageUrl?.trim()?.takeIf { it.isNotEmpty() } ?: return@remember null
        val isRemote = clean.startsWith("http://", ignoreCase = true) ||
            clean.startsWith("https://", ignoreCase = true)
        ImageRequest.Builder(context)
            .data(clean)
            .crossfade(true)
            .memoryCachePolicy(CachePolicy.ENABLED)
            .diskCachePolicy(if (isRemote && !isOnline) CachePolicy.READ_ONLY else CachePolicy.ENABLED)
            .networkCachePolicy(if (isRemote && !isOnline) CachePolicy.DISABLED else CachePolicy.ENABLED)
            .build()
    }
}

@Composable
fun SkeletonImagePlaceholder(
    modifier: Modifier = Modifier,
    isOfflineUncached: Boolean = false,
    isFailed: Boolean = false,
    fallbackIcon: ImageVector = Icons.Rounded.MusicNote
) {
    val transition = rememberInfiniteTransition(label = "image_skeleton_shimmer")
    val shimmerProgress by transition.animateFloat(
        initialValue = -0.6f,
        targetValue = 1.6f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = if (isOfflineUncached) 1800 else 1150,
                easing = LinearEasing
            ),
            repeatMode = RepeatMode.Restart
        ),
        label = "skeleton_shimmer_progress"
    )

    val density = LocalDensity.current
    val badgeMinWidthPx = remember(density) { with(density) { 80.dp.roundToPx() } }
    var widthPxState by remember { mutableIntStateOf(0) }

    val baseColor = BgElevated
    val highlightColor = when {
        isOfflineUncached -> GlassStroke.copy(alpha = 0.5f)
        isFailed -> PurpleAccent.copy(alpha = 0.24f)
        else -> MintAccent.copy(alpha = 0.18f)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { widthPxState = it.width }
            .background(baseColor)
            .drawWithCache {
                val widthPx = size.width.coerceAtLeast(1f)
                val heightPx = size.height.coerceAtLeast(1f)
                onDrawBehind {
                    val startX = widthPx * shimmerProgress
                    drawRect(
                        brush = Brush.linearGradient(
                            colors = listOf(baseColor, highlightColor, baseColor),
                            start = Offset(startX - widthPx * 0.45f, 0f),
                            end = Offset(startX + widthPx * 0.45f, heightPx)
                        )
                    )
                }
            },
        contentAlignment = Alignment.Center
    ) {
        val widthDp = with(density) { widthPxState.toDp() }
        val showOfflineBadge = isOfflineUncached && widthPxState >= badgeMinWidthPx
        val iconSize = if (widthPxState > 0) (widthDp * 0.34f).coerceIn(18.dp, 36.dp) else 24.dp
        if (isOfflineUncached) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.padding(4.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.CloudOff,
                    contentDescription = "Offline, image not cached",
                    tint = TextMuted,
                    modifier = Modifier.size(iconSize)
                )
                if (showOfflineBadge) {
                    Text(
                        text = "Offline",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted,
                        maxLines = 1
                    )
                }
            }
        } else if (isFailed) {
            Icon(
                imageVector = fallbackIcon,
                contentDescription = "Image unavailable",
                tint = MintAccent.copy(alpha = 0.65f),
                modifier = Modifier.size(iconSize)
            )
        }
    }
}

@Composable
fun TrackArtwork(
    coverUrl: String?,
    contentDescription: String,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 14.dp
) {
    val shape = RoundedCornerShape(cornerRadius)
    val isOnline = rememberIsOnline()
    val request = rememberOfflineAwareImageRequest(coverUrl, isOnline)
    if (request == null) {
        AsyncImage(
            model = R.drawable.vishify_launcher_mark_1796690134778,
            contentDescription = contentDescription,
            contentScale = ContentScale.Crop,
            modifier = modifier
                .clip(shape)
                .border(1.dp, GlassStroke, shape)
        )
    } else {
        SubcomposeAsyncImage(
            model = request,
            contentDescription = contentDescription,
            contentScale = ContentScale.Crop,
            modifier = modifier
                .clip(shape)
                .border(1.dp, GlassStroke, shape),
            loading = {
                SkeletonImagePlaceholder(
                    isOfflineUncached = false,
                    isFailed = false
                )
            },
            error = {
                AsyncImage(
                    model = R.drawable.vishify_launcher_mark_1796690134778,
                    contentDescription = contentDescription,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
        )
    }
}

@Composable
fun AvatarArtwork(
    avatarUrl: String?,
    contentDescription: String,
    modifier: Modifier = Modifier,
    iconSize: Dp = 24.dp
) {
    val isOnline = rememberIsOnline()
    val request = rememberOfflineAwareImageRequest(avatarUrl, isOnline)
    if (request == null) {
        Icon(
            imageVector = Icons.Rounded.Person,
            contentDescription = contentDescription,
            tint = MintAccent,
            modifier = modifier.size(iconSize)
        )
    } else {
        SubcomposeAsyncImage(
            model = request,
            contentDescription = contentDescription,
            contentScale = ContentScale.Crop,
            modifier = modifier.fillMaxSize(),
            loading = {
                SkeletonImagePlaceholder(
                    isOfflineUncached = false,
                    isFailed = false,
                    fallbackIcon = Icons.Rounded.Person
                )
            },
            error = {
                SkeletonImagePlaceholder(
                    isOfflineUncached = !isOnline,
                    isFailed = true,
                    fallbackIcon = Icons.Rounded.Person
                )
            }
        )
    }
}

@Composable
fun ArtistCircleAvatar(
    imageUrl: String?,
    contentDescription: String,
    modifier: Modifier = Modifier,
    borderColor: Color = MintAccent.copy(alpha = 0.55f),
    borderWidth: Dp = 1.5.dp
) {
    val isOnline = rememberIsOnline()
    val request = rememberOfflineAwareImageRequest(imageUrl, isOnline)
    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(BgElevated)
            .border(borderWidth, borderColor, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        if (request == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.radialGradient(
                            listOf(
                                PurpleAccent.copy(alpha = 0.28f),
                                BgSecondary.copy(alpha = 0.92f)
                            )
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Person,
                    contentDescription = contentDescription,
                    tint = MintAccent,
                    modifier = Modifier.fillMaxSize(0.5f)
                )
            }
        } else {
            SubcomposeAsyncImage(
                model = request,
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CircleShape),
                loading = {
                    SkeletonImagePlaceholder(
                        isOfflineUncached = false,
                        isFailed = false,
                        fallbackIcon = Icons.Rounded.Person
                    )
                },
                error = {
                    SkeletonImagePlaceholder(
                        isOfflineUncached = !isOnline,
                        isFailed = true,
                        fallbackIcon = Icons.Rounded.Person
                    )
                }
            )
        }
    }
}

@Composable
fun DownloadProgressBanner(
    bannerState: DownloadBannerState?,
    onCancelDownload: (String) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = bannerState != null,
        enter = slideInVertically(tween(220)) { it / 2 } + fadeIn(tween(180)),
        exit = slideOutVertically(tween(200)) { it / 2 } + fadeOut(tween(160)),
        modifier = modifier.fillMaxWidth()
    ) {
        val banner = bannerState ?: return@AnimatedVisibility
        val shape = RoundedCornerShape(16.dp)
        val borderColor = when (banner.stage) {
            DownloadBannerStage.COMPLETED -> MintAccent.copy(alpha = 0.65f)
            DownloadBannerStage.FINISHING -> PurpleAccent.copy(alpha = 0.65f)
            DownloadBannerStage.FAILED -> ErrorAccent.copy(alpha = 0.7f)
            DownloadBannerStage.DOWNLOADING -> GlassStroke
        }
        val progressTint = when (banner.stage) {
            DownloadBannerStage.COMPLETED -> MintAccent
            DownloadBannerStage.FINISHING -> PurpleAccent
            DownloadBannerStage.FAILED -> ErrorAccent
            DownloadBannerStage.DOWNLOADING -> MintAccent
        }
        val statusText = when (banner.stage) {
            DownloadBannerStage.DOWNLOADING -> if (banner.isIndeterminate) {
                "Downloading..."
            } else {
                "Downloading • ${banner.progressPercent}%"
            }
            DownloadBannerStage.FINISHING -> "Finishing..."
            DownloadBannerStage.COMPLETED -> "Download Finished"
            DownloadBannerStage.FAILED -> "Download Failed"
        }
        val animatedProgress by animateFloatAsState(
            targetValue = (banner.progressPercent.coerceIn(0, 100)) / 100f,
            animationSpec = tween(durationMillis = 180),
            label = "download_banner_progress"
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 2.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 640.dp)
                    .clip(shape)
                    .background(
                        Brush.horizontalGradient(
                            listOf(
                                BgElevated.copy(alpha = 0.96f),
                                BgSecondary.copy(alpha = 0.98f)
                            )
                        ),
                        shape
                    )
                    .border(1.dp, borderColor, shape)
                    .testTag("download_progress_banner")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 10.dp, end = 4.dp, top = 7.dp, bottom = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TrackArtwork(
                        coverUrl = banner.coverUrl,
                        contentDescription = "${banner.title} download artwork",
                        modifier = Modifier.size(34.dp),
                        cornerRadius = 8.dp
                    )

                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = banner.title,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            Surface(
                                color = progressTint.copy(alpha = 0.16f),
                                shape = CircleShape,
                                border = BorderStroke(1.dp, progressTint.copy(alpha = 0.45f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    if (banner.stage == DownloadBannerStage.COMPLETED) {
                                        Icon(
                                            imageVector = Icons.Rounded.CheckCircle,
                                            contentDescription = null,
                                            tint = MintAccent,
                                            modifier = Modifier.size(11.dp)
                                        )
                                    }
                                    Text(
                                        text = statusText,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = progressTint,
                                        maxLines = 1,
                                        modifier = Modifier.testTag("download_banner_status")
                                    )
                                }
                            }
                        }

                        val detailText = when (banner.stage) {
                            DownloadBannerStage.FAILED -> banner.errorMessage ?: "Unable to complete download."
                            DownloadBannerStage.FINISHING -> "Finalizing ${banner.fileName.ifBlank { banner.destinationLabel }}..."
                            DownloadBannerStage.COMPLETED -> "Saved ${banner.fileName.ifBlank { banner.destinationLabel }}"
                            DownloadBannerStage.DOWNLOADING -> buildString {
                                if (banner.totalBytes > 0L) {
                                    append("${formatBytes(banner.bytesLoaded)} / ${formatBytes(banner.totalBytes)}")
                                } else if (banner.bytesLoaded > 0L) {
                                    append(formatBytes(banner.bytesLoaded))
                                } else {
                                    append(banner.destinationLabel)
                                }
                                if (banner.fileName.isNotBlank()) {
                                    append(" • ")
                                    append(banner.fileName)
                                }
                            }
                        }
                        Text(
                            text = detailText,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (banner.stage == DownloadBannerStage.FAILED) ErrorAccent else TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    if (banner.stage == DownloadBannerStage.DOWNLOADING) {
                        IconButton(
                            onClick = { onCancelDownload(banner.trackId) },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("download_banner_cancel_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Cancel download",
                                tint = TextSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    } else if (banner.stage == DownloadBannerStage.COMPLETED || banner.stage == DownloadBannerStage.FAILED) {
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("download_banner_dismiss_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Dismiss download notice",
                                tint = TextSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                if (banner.stage == DownloadBannerStage.DOWNLOADING && banner.isIndeterminate) {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                            .testTag("download_banner_progress_bar"),
                        color = progressTint,
                        trackColor = GlassStroke
                    )
                } else {
                    LinearProgressIndicator(
                        progress = {
                            when (banner.stage) {
                                DownloadBannerStage.COMPLETED -> 1f
                                DownloadBannerStage.FAILED -> 0f
                                else -> animatedProgress
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                            .testTag("download_banner_progress_bar"),
                        color = progressTint,
                        trackColor = GlassStroke
                    )
                }
            }
        }
    }
}

@Composable
fun GlobalMiniPlayer(
    playbackState: PlaybackState,
    onExpand: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    onToggleShuffle: () -> Unit,
    modifier: Modifier = Modifier,
    idleFallbackTrack: Track? = null,
    onPlayIdleTrack: ((Track) -> Unit)? = null,
    onOpenIdleDestination: (() -> Unit)? = null,
    onPrevious: (() -> Unit)? = null,
    onOpenCurrentPlaylist: (() -> Unit)? = null,
    isCurrentTrackDownloaded: Boolean = false
) {
    val activeTrack = playbackState.currentTrack
    val displayTrack = activeTrack ?: idleFallbackTrack
    val progress = if (activeTrack != null) {
        (playbackState.seekBarProgress / 1000f).coerceIn(0f, 1f)
    } else {
        0f
    }
    val shape = RoundedCornerShape(18.dp)
    val borderColor = if (playbackState.isPlaying) {
        MintAccent.copy(alpha = 0.48f)
    } else {
        GlassStroke
    }
    var dragAccumulated by remember { mutableStateOf(0f) }

    var miniRotationDeg by remember(activeTrack?.id) { mutableFloatStateOf(0f) }
    LaunchedEffect(
        activeTrack?.id,
        playbackState.isPlaying,
        playbackState.isPreparing,
        playbackState.playbackSpeed
    ) {
        if (activeTrack == null || !playbackState.isPlaying || playbackState.isPreparing) {
            return@LaunchedEffect
        }
        val degreesPerSecond = PlaybackController.coverRotationDegreesPerSecond(playbackState.playbackSpeed)
        var lastFrameMs = withFrameMillis { it }
        while (isActive) {
            val nowMs = withFrameMillis { it }
            val dtSec = ((nowMs - lastFrameMs).coerceIn(0L, 64L)) / 1000f
            lastFrameMs = nowMs
            miniRotationDeg = (miniRotationDeg + dtSec * degreesPerSecond) % 360f
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 640.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(shape)
                    .background(
                        Brush.horizontalGradient(
                            listOf(
                                BgElevated.copy(alpha = 0.94f),
                                BgSecondary.copy(alpha = 0.96f)
                            )
                        ),
                        shape
                    )
                    .border(1.dp, borderColor, shape)
                    .pointerInput(activeTrack?.id) {
                        if (activeTrack == null) return@pointerInput
                        detectHorizontalDragGestures(
                            onDragStart = { dragAccumulated = 0f },
                            onDragEnd = {
                                if (dragAccumulated < -64f) {
                                    onNext()
                                } else if (dragAccumulated > 64f) {
                                    onPrevious?.invoke()
                                }
                                dragAccumulated = 0f
                            },
                            onDragCancel = { dragAccumulated = 0f },
                            onHorizontalDrag = { _, dragAmount ->
                                dragAccumulated += dragAmount
                            }
                        )
                    }
                    .clickable {
                        if (activeTrack != null) {
                            onExpand()
                        } else if (idleFallbackTrack != null && onPlayIdleTrack != null) {
                            onPlayIdleTrack(idleFallbackTrack)
                        } else {
                            onOpenIdleDestination?.invoke()
                        }
                    }
                    .testTag("global_mini_player")
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 8.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .then(
                                    if (activeTrack != null) {
                                        Modifier.graphicsLayer { rotationZ = miniRotationDeg }
                                    } else {
                                        Modifier
                                    }
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (displayTrack != null) {
                                TrackArtwork(
                                    coverUrl = displayTrack.coverUrl,
                                    contentDescription = "${displayTrack.title} artwork",
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .border(
                                            width = if (playbackState.isPlaying) 1.5.dp else 1.dp,
                                            color = if (playbackState.isPlaying) MintAccent.copy(alpha = 0.75f) else GlassStroke,
                                            shape = CircleShape
                                        ),
                                    cornerRadius = 999.dp
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(CircleShape)
                                        .background(PurpleAccent.copy(alpha = 0.16f))
                                        .border(1.dp, GlassStroke, CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.MusicNote,
                                        contentDescription = "No track playing",
                                        tint = MintAccent,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.width(8.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = displayTrack?.title ?: stringResource(R.string.mini_player_idle_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = if (activeTrack != null) TextPrimary else TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .basicMarquee()
                                    .testTag("mini_player_title")
                            )
                            Spacer(modifier = Modifier.height(1.dp))
                            val subtitleText = when {
                                activeTrack != null -> buildString {
                                    append(activeTrack.displayArtistsText)
                                    if (playbackState.durationMs > 0L) {
                                        append(" • ")
                                        append(formatDuration(playbackState.positionMs))
                                        append("/")
                                        append(formatDuration(playbackState.durationMs))
                                    }
                                }
                                idleFallbackTrack != null -> "${stringResource(R.string.mini_player_tap_resume_prefix)}${idleFallbackTrack.displayArtistsText}"
                                else -> stringResource(R.string.mini_player_idle_subtitle)
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Text(
                                    text = subtitleText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (activeTrack != null) TextSecondary else TextMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .weight(1f, fill = false)
                                        .testTag("mini_player_subtitle")
                                )
                                if (displayTrack != null && (isCurrentTrackDownloaded || playbackState.isPlayingOfflineFile)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                                        modifier = Modifier.testTag("mini_player_downloaded_badge")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.CheckCircle,
                                            contentDescription = "Downloaded",
                                            tint = MintAccent,
                                            modifier = Modifier.size(12.dp)
                                        )
                                        Text(
                                            text = "Downloaded",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MintAccent,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1
                                        )
                                    }
                                }
                                if (playbackState.isSleepTimerActive) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                                        modifier = Modifier.testTag("mini_player_sleep_timer_badge")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Bedtime,
                                            contentDescription = "Sleep timer active",
                                            tint = PurpleAccent,
                                            modifier = Modifier.size(12.dp)
                                        )
                                        Text(
                                            text = SleepTimerPresets.formatCountdown(playbackState.sleepTimerRemainingMs ?: 0L),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = PurpleAccent,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }

                        if (activeTrack != null) {
                            Spacer(modifier = Modifier.width(6.dp))
                            MusicWaveBars(
                                isPlaying = playbackState.isPlaying,
                                isPreparing = playbackState.isPreparing,
                                playbackSpeed = playbackState.playbackSpeed,
                                barCount = 4,
                                barWidth = 3.dp,
                                barSpacing = 2.dp,
                                maxHeight = 14.dp,
                                modifier = Modifier.testTag("mini_player_wave_bars")
                            )
                        }

                        IconButton(
                            onClick = onToggleShuffle,
                            enabled = displayTrack != null || playbackState.queue.isNotEmpty(),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("mini_player_shuffle")
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (playbackState.shuffleEnabled) MintAccent.copy(alpha = 0.18f)
                                        else Color.Transparent
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Shuffle,
                                    contentDescription = if (playbackState.shuffleEnabled) {
                                        "Shuffle enabled, tap to restore order"
                                    } else {
                                        "Shuffle current playlist"
                                    },
                                    tint = when {
                                        playbackState.shuffleEnabled -> MintAccent
                                        displayTrack != null || playbackState.queue.isNotEmpty() -> TextSecondary
                                        else -> TextMuted
                                    },
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }

                        if (playbackState.isPreparing) {
                            Box(
                                modifier = Modifier.size(48.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(22.dp),
                                    strokeWidth = 2.dp,
                                    color = MintAccent
                                )
                            }
                        } else {
                            val canPlay = activeTrack != null || (idleFallbackTrack != null && onPlayIdleTrack != null) || onOpenIdleDestination != null
                            IconButton(
                                onClick = {
                                    when {
                                        activeTrack != null -> onTogglePlayPause()
                                        idleFallbackTrack != null && onPlayIdleTrack != null -> onPlayIdleTrack(idleFallbackTrack)
                                        else -> onOpenIdleDestination?.invoke()
                                    }
                                },
                                enabled = canPlay,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("mini_player_play_pause")
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (activeTrack != null) MintAccent
                                            else if (idleFallbackTrack != null) MintContainer
                                            else BgElevated
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = if (playbackState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                        contentDescription = if (playbackState.isPlaying) "Pause" else "Play",
                                        tint = if (activeTrack != null) OnMint else MintAccent,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                        }

                        IconButton(
                            onClick = onNext,
                            enabled = activeTrack != null,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("mini_player_next")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SkipNext,
                                contentDescription = "Next track",
                                tint = if (activeTrack != null) TextPrimary else TextMuted
                            )
                        }
                    }
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.5.dp),
                        color = MintAccent,
                        trackColor = GlassStroke
                    )
                }
            }

            if (onOpenCurrentPlaylist != null) {
                IconButton(
                    onClick = onOpenCurrentPlaylist,
                    modifier = Modifier
                        .size(48.dp)
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(16.dp))
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    BgElevated.copy(alpha = 0.94f),
                                    BgSecondary.copy(alpha = 0.96f)
                                )
                            )
                        )
                        .border(
                            1.dp,
                            if (playbackState.queue.isNotEmpty()) PurpleAccent.copy(alpha = 0.55f) else GlassStroke,
                            RoundedCornerShape(16.dp)
                        )
                        .testTag("mini_player_playlist_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                        contentDescription = "Show current playing playlist",
                        tint = if (playbackState.queue.isNotEmpty() || displayTrack != null) MintAccent else TextSecondary,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CurrentPlaybackQueueSheet(
    playbackState: PlaybackState,
    idleFallbackTrack: Track?,
    onDismiss: () -> Unit,
    onPlayIdleTrack: ((Track) -> Unit)?,
    onTogglePlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onToggleShuffle: () -> Unit,
    onJumpToQueueIndex: (Int) -> Unit,
    onRemoveFromQueue: (Int) -> Unit
) {
    val queue = playbackState.queue
    val currentIndex = playbackState.currentIndex
    val listState = rememberLazyListState()

    val previousTrack = when {
        queue.isEmpty() -> null
        currentIndex - 1 in queue.indices -> queue[currentIndex - 1]
        queue.size > 1 -> queue.last()
        else -> null
    }
    val nextTrack = when {
        queue.isEmpty() -> null
        currentIndex + 1 in queue.indices -> queue[currentIndex + 1]
        queue.size > 1 -> queue.first()
        else -> null
    }

    LaunchedEffect(queue.size, currentIndex) {
        if (currentIndex in queue.indices) {
            listState.animateScrollToItem((currentIndex - 1).coerceAtLeast(0))
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = BgSecondary,
        contentColor = TextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 10.dp)
                .testTag("current_playlist_sheet")
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (queue.isNotEmpty()) "Playing Playlist (${queue.size})" else "Playing Playlist",
                        style = MaterialTheme.typography.headlineSmall,
                        color = TextPrimary
                    )
                    val subtitle = if (queue.isNotEmpty() && currentIndex in queue.indices) {
                        "Track ${currentIndex + 1} of ${queue.size} • ${if (playbackState.shuffleEnabled) "Shuffled order" else "In order"}"
                    } else {
                        "Your active song queue"
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
                IconButton(
                    onClick = onToggleShuffle,
                    enabled = queue.isNotEmpty() || idleFallbackTrack != null,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("queue_sheet_shuffle")
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(
                                if (playbackState.shuffleEnabled) MintAccent.copy(alpha = 0.18f)
                                else BgElevated
                            )
                            .border(
                                1.dp,
                                if (playbackState.shuffleEnabled) MintAccent else GlassStroke,
                                CircleShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Shuffle,
                            contentDescription = "Shuffle playlist",
                            tint = if (playbackState.shuffleEnabled) MintAccent else TextSecondary,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
            }

            if (queue.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                GlassCard(cornerRadius = 16.dp) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TextButton(
                                onClick = onPrevious,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("queue_sheet_previous")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.SkipPrevious,
                                    contentDescription = "Previous song",
                                    tint = TextPrimary
                                )
                                Spacer(Modifier.width(4.dp))
                                Text("Previous", color = TextPrimary)
                            }

                            IconButton(
                                onClick = onTogglePlayPause,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("queue_sheet_play_pause")
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(42.dp)
                                        .clip(CircleShape)
                                        .background(MintAccent),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (playbackState.isPreparing) {
                                        CircularProgressIndicator(
                                            color = OnMint,
                                            strokeWidth = 2.dp,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    } else {
                                        Icon(
                                            imageVector = if (playbackState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                            contentDescription = if (playbackState.isPlaying) "Pause" else "Play",
                                            tint = OnMint
                                        )
                                    }
                                }
                            }

                            TextButton(
                                onClick = onNext,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("queue_sheet_next")
                            ) {
                                Text("Next", color = MintAccent)
                                Spacer(Modifier.width(4.dp))
                                Icon(
                                    imageVector = Icons.Rounded.SkipNext,
                                    contentDescription = "Next song",
                                    tint = MintAccent
                                )
                            }
                        }

                        if (previousTrack != null || nextTrack != null) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (previousTrack != null) {
                                    Surface(
                                        color = BgElevated,
                                        shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(1.dp, GlassStroke),
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable(onClick = onPrevious)
                                    ) {
                                        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)) {
                                            Text(
                                                text = "PREVIOUS",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = TextMuted
                                            )
                                            Text(
                                                text = previousTrack.title,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = TextPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                                if (nextTrack != null) {
                                    Surface(
                                        color = BgElevated,
                                        shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(1.dp, PurpleAccent.copy(alpha = 0.5f)),
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable(onClick = onNext)
                                    ) {
                                        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)) {
                                            Text(
                                                text = "NEXT",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MintAccent
                                            )
                                            Text(
                                                text = nextTrack.title,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = TextPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            if (queue.isEmpty()) {
                EmptyGlassState(
                    icon = Icons.AutoMirrored.Rounded.QueueMusic,
                    title = "No songs playing yet",
                    subtitle = "Play any track to see the current playlist order, previous songs, and what plays next.",
                    actionLabel = idleFallbackTrack?.let { "Play ${it.title}" },
                    onAction = if (idleFallbackTrack != null && onPlayIdleTrack != null) {
                        {
                            onPlayIdleTrack(idleFallbackTrack)
                        }
                    } else {
                        null
                    },
                    modifier = Modifier.padding(bottom = 24.dp)
                )
            } else {
                LazyColumn(
                    state = listState,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 28.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    itemsIndexed(queue, key = { idx, t -> "${idx}_${t.id}" }) { idx, item ->
                        val isCurrent = idx == currentIndex
                        val isPreviousItem = currentIndex >= 0 && idx < currentIndex
                        val isNextItem = currentIndex >= 0 && idx == currentIndex + 1
                        val statusBadge = when {
                            isCurrent -> "NOW PLAYING"
                            isNextItem -> "NEXT"
                            isPreviousItem -> "PREVIOUS"
                            else -> "#${idx + 1}"
                        }
                        val badgeColor = when {
                            isCurrent -> MintAccent
                            isNextItem -> PurpleAccent
                            else -> TextMuted
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(
                                    when {
                                        isCurrent -> MintAccent.copy(alpha = 0.14f)
                                        isNextItem -> PurpleAccent.copy(alpha = 0.10f)
                                        else -> BgElevated
                                    }
                                )
                                .border(
                                    1.dp,
                                    when {
                                        isCurrent -> MintAccent
                                        isNextItem -> PurpleAccent.copy(alpha = 0.45f)
                                        else -> GlassStroke
                                    },
                                    RoundedCornerShape(14.dp)
                                )
                                .clickable { onJumpToQueueIndex(idx) }
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                                .testTag("queue_item_${idx}_${item.id}"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TrackArtwork(
                                coverUrl = item.coverUrl,
                                contentDescription = "${item.title} cover",
                                modifier = Modifier.size(42.dp),
                                cornerRadius = 10.dp
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (isCurrent) {
                                        Icon(
                                            imageVector = Icons.Rounded.GraphicEq,
                                            contentDescription = "Now playing",
                                            tint = MintAccent,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                    Text(
                                        text = item.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = if (isCurrent) MintAccent else if (isPreviousItem) TextSecondary else TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = statusBadge,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = badgeColor
                                    )
                                    Text(
                                        text = "• ${item.displayArtistsText}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            IconButton(
                                onClick = { onRemoveFromQueue(idx) },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Remove from playing playlist",
                                    tint = TextMuted
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun TrackRowItem(
    track: Track,
    isLiked: Boolean,
    isPlayingCurrent: Boolean,
    isDownloaded: Boolean,
    onPlay: () -> Unit,
    onToggleLike: () -> Unit,
    onAddToQueue: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onDownloadToApp: () -> Unit,
    onOpenDetails: () -> Unit,
    onReport: (() -> Unit)? = null,
    canDownload: Boolean = track.downloadable && track.audioUrl.isNotBlank(),
    modifier: Modifier = Modifier
) {
    var menuExpanded by remember { mutableStateOf(false) }

    GlassCard(
        modifier = modifier.fillMaxWidth(),
        cornerRadius = 16.dp,
        onClick = onPlay
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TrackArtwork(
                coverUrl = track.coverUrl,
                contentDescription = "${track.title} cover",
                modifier = Modifier.size(52.dp),
                cornerRadius = 12.dp
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (isPlayingCurrent) MintAccent else TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = track.displayArtistsText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (isDownloaded) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = "Downloaded offline",
                            tint = MintAccent,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
                if (track.durationMs > 0L) {
                    Text(
                        text = "${track.genre} • ${formatDuration(track.durationMs)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted
                    )
                } else {
                    Text(
                        text = track.genre,
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted
                    )
                }
            }
            if (canDownload) {
                IconButton(
                    onClick = onDownloadToApp,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("download_track_${track.id}")
                ) {
                    Icon(
                        imageVector = if (isDownloaded) Icons.Rounded.CheckCircle else Icons.Rounded.Download,
                        contentDescription = if (isDownloaded) "Download options (Saved offline)" else "Download track",
                        tint = if (isDownloaded) MintAccent else TextSecondary
                    )
                }
            }
            IconButton(
                onClick = onAddToPlaylist,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("add_to_playlist_${track.id}")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.PlaylistAdd,
                    contentDescription = "Add to playlist",
                    tint = PurpleAccent
                )
            }
            IconButton(
                onClick = onToggleLike,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("like_track_${track.id}")
            ) {
                Icon(
                    imageVector = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    contentDescription = if (isLiked) "Unlike" else "Like",
                    tint = if (isLiked) MintAccent else TextSecondary
                )
            }
            Box {
                IconButton(onClick = { menuExpanded = true }) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = "Track options",
                        tint = TextSecondary
                    )
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                    containerColor = BgSecondary
                ) {
                    DropdownMenuItem(
                        text = { Text("Add to Queue", color = TextPrimary) },
                        leadingIcon = {
                            Icon(Icons.AutoMirrored.Rounded.QueueMusic, null, tint = MintAccent)
                        },
                        onClick = {
                            menuExpanded = false
                            onAddToQueue()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Add to Playlist", color = TextPrimary) },
                        leadingIcon = {
                            Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, null, tint = PurpleAccent)
                        },
                        onClick = {
                            menuExpanded = false
                            onAddToPlaylist()
                        }
                    )
                    if (canDownload) {
                        DropdownMenuItem(
                            text = {
                                Text(
                                    if (isDownloaded) "Download Options (Saved Offline)" else "Download Options",
                                    color = TextPrimary
                                )
                            },
                            leadingIcon = {
                                Icon(Icons.Rounded.Download, null, tint = MintAccent)
                            },
                            onClick = {
                                menuExpanded = false
                                onDownloadToApp()
                            }
                        )
                    }
                    DropdownMenuItem(
                        text = { Text("Track Details", color = TextPrimary) },
                        leadingIcon = {
                            Icon(Icons.Rounded.Info, null, tint = TextSecondary)
                        },
                        onClick = {
                            menuExpanded = false
                            onOpenDetails()
                        }
                    )
                    if (onReport != null) {
                        DropdownMenuItem(
                            text = { Text("Report Track", color = ErrorAccent) },
                            leadingIcon = {
                                Icon(Icons.Rounded.Flag, null, tint = ErrorAccent)
                            },
                            onClick = {
                                menuExpanded = false
                                onReport()
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun EmptyGlassState(
    icon: ImageVector,
    title: String,
    subtitle: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    GlassCard(
        modifier = modifier.fillMaxWidth(),
        cornerRadius = 22.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(PurpleAccent.copy(alpha = 0.16f))
                    .border(1.dp, PurpleAccent.copy(alpha = 0.4f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MintAccent,
                    modifier = Modifier.size(28.dp)
                )
            }
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = TextPrimary,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary,
                textAlign = TextAlign.Center
            )
            if (actionLabel != null && onAction != null) {
                Spacer(modifier = Modifier.height(16.dp))
                OutlinedButton(
                    onClick = onAction,
                    border = BorderStroke(1.dp, MintAccent),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MintAccent)
                ) {
                    Text(actionLabel)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddToPlaylistSheet(
    playlists: List<Playlist>,
    track: Track? = null,
    onDismiss: () -> Unit,
    onSelectPlaylist: (Playlist) -> Unit = {},
    onConfirmPlaylists: ((List<Playlist>) -> Unit)? = null,
    onCreatePlaylist: (String, Boolean) -> Unit
) {
    var showCreate by remember { mutableStateOf(false) }
    var newName by remember { mutableStateOf("") }
    var selectedPlaylistIds by remember(track?.id, playlists) { mutableStateOf(emptySet<String>()) }
    val trackId = track?.id

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = BgSecondary,
        contentColor = TextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp)
                .testTag("add_to_playlist_sheet")
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Add to Playlist", style = MaterialTheme.typography.headlineMedium, color = TextPrimary)
                    if (track != null) {
                        Text(
                            text = "${track.title} • ${track.artistName}",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                TextButton(
                    onClick = { showCreate = !showCreate },
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(Icons.Rounded.Add, null, tint = MintAccent)
                    Spacer(Modifier.width(4.dp))
                    Text("New", color = MintAccent)
                }
            }
            if (showCreate) {
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it },
                        label = { Text("Playlist name") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = {
                            if (newName.isNotBlank()) {
                                onCreatePlaylist(newName.trim(), false)
                                newName = ""
                                showCreate = false
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MintAccent, contentColor = OnMint),
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Text("Create")
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            if (playlists.isEmpty()) {
                Text(
                    "No editable playlists yet. Tap \"New\" to create your personal playlist.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                    modifier = Modifier.padding(vertical = 20.dp)
                )
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f, fill = false),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 12.dp)
                ) {
                    items(playlists, key = { it.id }) { pl ->
                        val alreadyAdded = trackId != null && pl.trackIds.contains(trackId)
                        val isSelected = pl.id in selectedPlaylistIds
                        Surface(
                            color = if (isSelected) PurpleAccent.copy(alpha = 0.16f) else BgElevated,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(
                                1.dp,
                                when {
                                    isSelected -> PurpleAccent.copy(alpha = 0.7f)
                                    alreadyAdded -> MintAccent.copy(alpha = 0.45f)
                                    else -> GlassStroke
                                }
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = !alreadyAdded) {
                                    if (onConfirmPlaylists != null) {
                                        selectedPlaylistIds = if (isSelected) {
                                            selectedPlaylistIds - pl.id
                                        } else {
                                            selectedPlaylistIds + pl.id
                                        }
                                    } else {
                                        onSelectPlaylist(pl)
                                    }
                                }
                                .testTag("playlist_sheet_item_${pl.id}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (onConfirmPlaylists != null) {
                                    Checkbox(
                                        checked = alreadyAdded || isSelected,
                                        onCheckedChange = if (alreadyAdded) {
                                            null
                                        } else {
                                            { checked ->
                                                selectedPlaylistIds = if (checked) {
                                                    selectedPlaylistIds + pl.id
                                                } else {
                                                    selectedPlaylistIds - pl.id
                                                }
                                            }
                                        },
                                        enabled = !alreadyAdded,
                                        colors = CheckboxDefaults.colors(
                                            checkedColor = if (alreadyAdded) MintAccent else PurpleAccent,
                                            checkmarkColor = OnMint,
                                            disabledCheckedColor = MintAccent.copy(alpha = 0.65f)
                                        )
                                    )
                                    Spacer(Modifier.width(6.dp))
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = pl.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = if (alreadyAdded) {
                                            "Already added • ${pl.trackIds.size} tracks"
                                        } else {
                                            "${pl.trackIds.size} tracks • ${pl.visibility.replaceFirstChar { it.uppercase() }}"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (alreadyAdded) MintAccent else TextSecondary
                                    )
                                }
                                if (alreadyAdded) {
                                    Icon(
                                        imageVector = Icons.Rounded.CheckCircle,
                                        contentDescription = "Already in playlist",
                                        tint = MintAccent,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }
                if (onConfirmPlaylists != null) {
                    val chosen = playlists.filter { it.id in selectedPlaylistIds && (trackId == null || !it.trackIds.contains(trackId)) }
                    Spacer(Modifier.height(6.dp))
                    Button(
                        onClick = { onConfirmPlaylists(chosen) },
                        enabled = chosen.isNotEmpty(),
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(containerColor = MintAccent, contentColor = OnMint),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("btn_confirm_add_to_playlists")
                    ) {
                        Text(
                            text = when (chosen.size) {
                                0 -> "Select playlists above"
                                1 -> "Add to 1 Playlist"
                                else -> "Add to ${chosen.size} Playlists"
                            },
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                }
            }
        }
    }
}

@Composable
fun ReportTrackDialog(
    trackTitle: String,
    onDismiss: () -> Unit,
    onSubmit: (String) -> Unit
) {
    var reason by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = BgSecondary,
        titleContentColor = TextPrimary,
        textContentColor = TextSecondary,
        title = { Text("Report \"$trackTitle\"") },
        text = {
            Column {
                Text(
                    "Tell our moderators about copyright, metadata, or audio quality issues.",
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it },
                    label = { Text("Reason") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { if (reason.trim().length >= 3) onSubmit(reason.trim()) },
                colors = ButtonDefaults.buttonColors(containerColor = ErrorAccent, contentColor = TextPrimary)
            ) {
                Text("Submit Report")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = TextSecondary) }
        }
    )
}

@Composable
fun DownloadOptionsDialog(
    track: Track,
    isDownloadedOffline: Boolean,
    onDownloadToApp: () -> Unit,
    onDownloadDirectToPhone: () -> Unit,
    onSaveToCustomFolder: () -> Unit,
    onRemoveOfflineDownload: (() -> Unit)? = null,
    canDownloadTrack: Boolean = true,
    rewardedDownloadCredits: Int = 0,
    rewardedAdState: RewardedAdState = RewardedAdState.Ready,
    onWatchRewardedAd: () -> Unit = {},
    onRetryRewardedAd: () -> Unit = onWatchRewardedAd,
    onCancelAdWatch: () -> Unit = {},
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var lockedNotice by remember { mutableStateOf<String?>(null) }
    val hasCredit = rewardedDownloadCredits > 0
    val isAdBusy = rewardedAdState is RewardedAdState.Loading || rewardedAdState is RewardedAdState.Showing
    val downloadFileName = remember(track.id, track.title, track.artistName, track.audioUrl) {
        val rawUrl = track.audioUrl.substringBefore('?').lowercase()
        val ext = listOf("mp3", "wav", "m4a", "aac", "ogg", "flac", "webm")
            .firstOrNull { rawUrl.endsWith(".$it") }
            ?: "mp3"
        TrackFileNaming.buildBrandedAudioFileName(
            appName = TrackFileNaming.resolveAppName(context),
            title = track.title,
            artistName = track.artistName,
            extension = ext
        )
    }
    AlertDialog(
        onDismissRequest = {
            onCancelAdWatch()
            onDismiss()
        },
        containerColor = BgSecondary,
        titleContentColor = TextPrimary,
        textContentColor = TextSecondary,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Download Options",
                    style = MaterialTheme.typography.headlineSmall,
                    color = TextPrimary
                )
                Text(
                    text = "${track.title} • ${track.artistName}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MintAccent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.testTag("download_dialog_file_name")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AudioFile,
                        contentDescription = null,
                        tint = TextSecondary,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = downloadFileName,
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (!canDownloadTrack) {
                    Surface(
                        color = BgElevated,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, GlassStroke),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Rounded.Lock, contentDescription = null, tint = TextSecondary)
                            Text(
                                text = "This track is streaming-only and is not enabled for downloading.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }
                } else {
                    Surface(
                        color = if (hasCredit) MintAccent.copy(alpha = 0.14f) else PurpleAccent.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(
                            1.dp,
                            if (hasCredit) MintAccent.copy(alpha = 0.55f) else PurpleAccent.copy(alpha = 0.6f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("download_reward_status_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = if (hasCredit) Icons.Rounded.CheckCircle else Icons.Rounded.PlayCircle,
                                    contentDescription = null,
                                    tint = if (hasCredit) MintAccent else PurpleAccent,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = if (hasCredit) {
                                        "$rewardedDownloadCredits Download Credit${if (rewardedDownloadCredits > 1) "s" else ""} Ready"
                                    } else {
                                        "Watch 1 Short Video to Earn a Download"
                                    },
                                    style = MaterialTheme.typography.titleSmall,
                                    color = TextPrimary,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }

                            val statusText = when {
                                hasCredit -> "Single-use credit unlocks 1 track download. Your credit is only spent if the download succeeds."
                                rewardedAdState is RewardedAdState.Loading -> "Loading rewarded video..."
                                rewardedAdState is RewardedAdState.Showing -> "Playing rewarded video — watch to the end to unlock 1 download."
                                rewardedAdState is RewardedAdState.AdAvailable -> "Rewarded video ready. Watch to unlock 1 track download."
                                rewardedAdState is RewardedAdState.NotAvailable -> rewardedAdState.message
                                rewardedAdState is RewardedAdState.Failed -> rewardedAdState.message
                                rewardedAdState is RewardedAdState.RewardEarned -> "Download unlocked!"
                                else -> "1 completed rewarded video = 1 single-use download credit."
                            }
                            Text(
                                text = statusText,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (rewardedAdState is RewardedAdState.Failed) ErrorAccent else TextSecondary
                            )

                            if (!hasCredit) {
                                val needsRetry = rewardedAdState is RewardedAdState.NotAvailable ||
                                    rewardedAdState is RewardedAdState.Failed
                                Button(
                                    onClick = {
                                        lockedNotice = null
                                        if (needsRetry) {
                                            onRetryRewardedAd()
                                        } else {
                                            onWatchRewardedAd()
                                        }
                                    },
                                    enabled = !isAdBusy,
                                    shape = CircleShape,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = PurpleAccent,
                                        contentColor = OnMint
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .minimumInteractiveComponentSize()
                                        .testTag("download_watch_ad_button")
                                ) {
                                    if (isAdBusy) {
                                        CircularProgressIndicator(
                                            color = OnMint,
                                            strokeWidth = 2.dp,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            text = if (rewardedAdState is RewardedAdState.Showing) "Watching Video..." else "Loading Ad...",
                                            fontWeight = FontWeight.Bold
                                        )
                                    } else {
                                        Icon(Icons.Rounded.PlayCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = if (needsRetry) "Try Again" else "Watch Ad & Earn Download",
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (!lockedNotice.isNullOrBlank()) {
                        Text(
                            text = lockedNotice!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = PurpleAccent
                        )
                    }

                    Surface(
                        color = BgElevated,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(
                            1.dp,
                            when {
                                isDownloadedOffline -> MintAccent
                                hasCredit -> MintAccent.copy(alpha = 0.45f)
                                else -> GlassStroke
                            }
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                if (isDownloadedOffline) {
                                    onDismiss()
                                } else if (hasCredit) {
                                    onDismiss()
                                    onDownloadToApp()
                                } else {
                                    lockedNotice = "Tap \"Watch Ad & Earn Download\" above to unlock this download."
                                }
                            }
                            .testTag("download_option_app_offline")
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = when {
                                    isDownloadedOffline -> Icons.Rounded.OfflinePin
                                    hasCredit -> Icons.Rounded.Download
                                    else -> Icons.Rounded.Lock
                                },
                                contentDescription = null,
                                tint = if (isDownloadedOffline || hasCredit) MintAccent else TextSecondary
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (isDownloadedOffline) "Saved Offline in App" else "Save Offline in App",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TextPrimary
                                )
                                Text(
                                    text = when {
                                        isDownloadedOffline -> "Audio & cover stored locally inside Vishify UG."
                                        hasCredit -> "Store audio & cover art inside Vishify UG for zero-data playback."
                                        else -> "Requires 1 download credit • Watch a rewarded video above."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                        }
                    }

                    Surface(
                        color = BgElevated,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(
                            1.dp,
                            if (hasCredit) PurpleAccent.copy(alpha = 0.6f) else GlassStroke
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                if (hasCredit) {
                                    onDismiss()
                                    onDownloadDirectToPhone()
                                } else {
                                    lockedNotice = "Tap \"Watch Ad & Earn Download\" above to unlock Phone Sound download."
                                }
                            }
                            .testTag("download_option_phone_sound")
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (hasCredit) Icons.Rounded.PhoneAndroid else Icons.Rounded.Lock,
                                contentDescription = null,
                                tint = if (hasCredit) PurpleAccent else TextSecondary
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Download to Phone Sound",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TextPrimary
                                )
                                Text(
                                    text = if (hasCredit) {
                                        "Save audio directly into Music/Vishify UG for any phone player."
                                    } else {
                                        "Requires 1 download credit • Watch a rewarded video above."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                        }
                    }

                    Surface(
                        color = BgElevated,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, GlassStroke),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                if (hasCredit) {
                                    onDismiss()
                                    onSaveToCustomFolder()
                                } else {
                                    lockedNotice = "Tap \"Watch Ad & Earn Download\" above to unlock custom folder export."
                                }
                            }
                            .testTag("download_option_custom_folder")
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (hasCredit) Icons.Rounded.FolderOpen else Icons.Rounded.Lock,
                                contentDescription = null,
                                tint = TextSecondary
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Save to Custom Folder...",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TextPrimary
                                )
                                Text(
                                    text = if (hasCredit) {
                                        "Choose a specific destination folder on your device."
                                    } else {
                                        "Requires 1 download credit • Watch a rewarded video above."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                        }
                    }
                }

                if (isDownloadedOffline && onRemoveOfflineDownload != null) {
                    TextButton(
                        onClick = {
                            onDismiss()
                            onRemoveOfflineDownload()
                        },
                        modifier = Modifier.align(Alignment.End)
                    ) {
                        Icon(Icons.Rounded.Delete, null, tint = ErrorAccent, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Remove In-App Offline Copy", color = ErrorAccent)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onCancelAdWatch()
                onDismiss()
            }) {
                Text("Close", color = TextSecondary)
            }
        }
    )
}

fun formatDuration(ms: Long): String {
    if (ms <= 0L) return "0:00"
    val totalSec = ms / 1000L
    val mins = totalSec / 60L
    val secs = totalSec % 60L
    return "%d:%02d".format(mins, secs)
}

fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    val kb = bytes / 1024.0
    val mb = kb / 1024.0
    val gb = mb / 1024.0
    return when {
        gb >= 1.0 -> "%.2f GB".format(gb)
        mb >= 1.0 -> "%.1f MB".format(mb)
        kb >= 1.0 -> "%.0f KB".format(kb)
        else -> "$bytes B"
    }
}
