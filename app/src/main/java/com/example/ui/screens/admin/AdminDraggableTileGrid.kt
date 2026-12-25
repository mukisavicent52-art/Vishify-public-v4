package com.example.ui.screens.admin

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.example.ui.components.GlassCard
import com.example.ui.theme.BgSecondary
import com.example.ui.theme.GlassStroke
import com.example.ui.theme.MintAccent
import com.example.ui.theme.OnMint
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

data class AdminDashboardTile(
    val id: String,
    val label: String,
    val value: String,
    val icon: ImageVector,
    val accent: Color,
    val testTag: String,
    val onClick: () -> Unit
)

val DEFAULT_ADMIN_DASHBOARD_TILE_IDS: List<String> = listOf(
    "total_songs",
    "published_songs",
    "pending_uploads",
    "listeners",
    "artists",
    "genres",
    "playlists",
    "trending_songs",
    "popular_artists",
    "missing_song_requests",
    "lyrics_management",
    "catalogue_audit"
)

fun resolveOrderedDashboardTiles(
    allTiles: List<AdminDashboardTile>,
    savedOrderIds: List<String>
): List<AdminDashboardTile> {
    if (savedOrderIds.isEmpty()) return allTiles
    val byId = allTiles.associateBy { it.id }
    val ordered = mutableListOf<AdminDashboardTile>()
    val seen = mutableSetOf<String>()
    savedOrderIds.forEach { id ->
        val tile = byId[id]
        if (tile != null && seen.add(id)) {
            ordered.add(tile)
        }
    }
    allTiles.forEach { tile ->
        if (seen.add(tile.id)) {
            ordered.add(tile)
        }
    }
    return ordered
}

/**
 * 3-column draggable grid of Admin Dashboard KPI tiles (Songs, Artists, Playlists, Genres, etc.).
 * Supports both long-press-to-drag anytime and immediate drag while Reorder Mode is enabled.
 */
@Composable
fun AdminDraggableTileGrid(
    tiles: List<AdminDashboardTile>,
    savedOrderIds: List<String>,
    onPersistOrder: (List<String>) -> Unit,
    onResetOrder: () -> Unit,
    modifier: Modifier = Modifier,
    columns: Int = 3
) {
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    var isReorderMode by remember { mutableStateOf(false) }

    val orderedIds = remember { mutableStateListOf<String>() }
    val resolvedDefaultIds = remember(tiles) { tiles.map { it.id } }
    val resolvedTargetIds = remember(tiles, savedOrderIds) {
        resolveOrderedDashboardTiles(tiles, savedOrderIds).map { it.id }
    }
    var draggedId by remember { mutableStateOf<String?>(null) }
    var dragOffsetX by remember { mutableFloatStateOf(0f) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    var measuredTileSize by remember { mutableStateOf(IntSize.Zero) }

    LaunchedEffect(resolvedTargetIds, draggedId) {
        if (draggedId == null && orderedIds.toList() != resolvedTargetIds) {
            orderedIds.clear()
            orderedIds.addAll(resolvedTargetIds)
        }
    }

    val currentOrderIds = if (orderedIds.isEmpty()) resolvedTargetIds else orderedIds.toList()
    val tilesById = remember(tiles) { tiles.associateBy { it.id } }
    val displayedTiles = remember(currentOrderIds, tilesById) {
        currentOrderIds.mapNotNull { tilesById[it] }
    }
    val hasCustomOrder = savedOrderIds.isNotEmpty() && resolvedTargetIds != resolvedDefaultIds

    val spacingDp = 10.dp
    val spacingPx = with(density) { spacingDp.toPx() }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Reorder toolbar
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = if (isReorderMode) {
                    "Drag tiles to rearrange • Tap Done"
                } else {
                    "Hold & drag tiles to reorder"
                },
                style = MaterialTheme.typography.labelSmall,
                color = if (isReorderMode) MintAccent else TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (hasCustomOrder) {
                    TextButton(
                        onClick = {
                            onResetOrder()
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("btn_admin_reset_tile_order")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.RestartAlt,
                            contentDescription = "Reset tile order",
                            tint = TextSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("Reset", color = TextSecondary, style = MaterialTheme.typography.labelMedium)
                    }
                }
                FilterChip(
                    selected = isReorderMode,
                    onClick = {
                        isReorderMode = !isReorderMode
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    },
                    label = {
                        Text(
                            text = if (isReorderMode) "Done" else "Reorder",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = if (isReorderMode) Icons.Rounded.Check else Icons.Rounded.Tune,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp)
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MintAccent,
                        selectedLabelColor = OnMint,
                        selectedLeadingIconColor = OnMint,
                        containerColor = BgSecondary,
                        labelColor = TextSecondary,
                        iconColor = MintAccent
                    ),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("btn_admin_toggle_tile_reorder")
                )
            }
        }

        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val safeCols = columns.coerceAtLeast(2)
            val rows = displayedTiles.chunked(safeCols)
            val fallbackTileWidthPx = with(density) {
                ((maxWidth - spacingDp * (safeCols - 1)) / safeCols).toPx()
            }
            val tileStrideX = (if (measuredTileSize.width > 0) measuredTileSize.width.toFloat() else fallbackTileWidthPx) + spacingPx
            val tileStrideY = (if (measuredTileSize.height > 0) measuredTileSize.height.toFloat() else with(density) { 104.dp.toPx() }) + spacingPx

            val handleDragDelta: (String, Float, Float) -> Unit = { id, dx, dy ->
                dragOffsetX += dx
                dragOffsetY += dy
                val fromIdx = orderedIds.indexOf(id)
                if (fromIdx >= 0) {
                    val fromCol = fromIdx % safeCols
                    val fromRow = fromIdx / safeCols
                    val deltaCols = when {
                        dragOffsetX > tileStrideX * 0.55f -> 1
                        dragOffsetX < -tileStrideX * 0.55f -> -1
                        else -> 0
                    }
                    val deltaRows = when {
                        dragOffsetY > tileStrideY * 0.55f -> 1
                        dragOffsetY < -tileStrideY * 0.55f -> -1
                        else -> 0
                    }
                    if (deltaCols != 0 || deltaRows != 0) {
                        val targetCol = (fromCol + deltaCols).coerceIn(0, safeCols - 1)
                        val targetRow = (fromRow + deltaRows).coerceAtLeast(0)
                        val targetIdx = (targetRow * safeCols + targetCol).coerceIn(0, orderedIds.lastIndex)
                        if (targetIdx != fromIdx) {
                            val moved = orderedIds.removeAt(fromIdx)
                            orderedIds.add(targetIdx, moved)
                            val newCol = targetIdx % safeCols
                            val newRow = targetIdx / safeCols
                            dragOffsetX -= (newCol - fromCol) * tileStrideX
                            dragOffsetY -= (newRow - fromRow) * tileStrideY
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(spacingDp)) {
                rows.forEach { rowTiles ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(spacingDp)
                    ) {
                        rowTiles.forEach { tile ->
                            val isDragged = draggedId == tile.id
                            val targetScale by animateFloatAsState(
                                targetValue = when {
                                    isDragged -> 1.07f
                                    isReorderMode -> 0.985f
                                    else -> 1f
                                },
                                animationSpec = tween(140),
                                label = "admin_tile_scale"
                            )
                            val shape = RoundedCornerShape(16.dp)
                            val dragGestureModifier = if (isReorderMode) {
                                Modifier.pointerInput(tile.id, safeCols, displayedTiles.size, tileStrideX, tileStrideY) {
                                    detectDragGestures(
                                        onDragStart = {
                                            draggedId = tile.id
                                            dragOffsetX = 0f
                                            dragOffsetY = 0f
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        },
                                        onDragEnd = {
                                            val finalOrder = orderedIds.toList()
                                            draggedId = null
                                            dragOffsetX = 0f
                                            dragOffsetY = 0f
                                            if (finalOrder.isNotEmpty()) {
                                                onPersistOrder(finalOrder)
                                            }
                                        },
                                        onDragCancel = {
                                            draggedId = null
                                            dragOffsetX = 0f
                                            dragOffsetY = 0f
                                        },
                                        onDrag = { change, amount ->
                                            change.consume()
                                            handleDragDelta(tile.id, amount.x, amount.y)
                                        }
                                    )
                                }
                            } else {
                                Modifier.pointerInput(tile.id, safeCols, displayedTiles.size, tileStrideX, tileStrideY) {
                                    detectDragGesturesAfterLongPress(
                                        onDragStart = {
                                            draggedId = tile.id
                                            dragOffsetX = 0f
                                            dragOffsetY = 0f
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        },
                                        onDragEnd = {
                                            val finalOrder = orderedIds.toList()
                                            draggedId = null
                                            dragOffsetX = 0f
                                            dragOffsetY = 0f
                                            if (finalOrder.isNotEmpty()) {
                                                onPersistOrder(finalOrder)
                                            }
                                        },
                                        onDragCancel = {
                                            draggedId = null
                                            dragOffsetX = 0f
                                            dragOffsetY = 0f
                                        },
                                        onDrag = { change, amount ->
                                            change.consume()
                                            handleDragDelta(tile.id, amount.x, amount.y)
                                        }
                                    )
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .zIndex(if (isDragged) 10f else 0f)
                                    .onSizeChanged { size ->
                                        if (measuredTileSize.width == 0 && size.width > 0 && size.height > 0) {
                                            measuredTileSize = size
                                        }
                                    }
                                    .graphicsLayer {
                                        scaleX = targetScale
                                        scaleY = targetScale
                                        translationX = if (isDragged) dragOffsetX else 0f
                                        translationY = if (isDragged) dragOffsetY else 0f
                                        shadowElevation = if (isDragged) 20f else 0f
                                    }
                                    .then(
                                        when {
                                            isDragged -> Modifier.border(2.dp, MintAccent, shape)
                                            isReorderMode -> Modifier.border(1.dp, MintAccent.copy(alpha = 0.4f), shape)
                                            else -> Modifier
                                        }
                                    )
                                    .then(dragGestureModifier)
                            ) {
                                GlassCard(
                                    cornerRadius = 16.dp,
                                    onClick = {
                                        if (!isReorderMode && draggedId == null) {
                                            tile.onClick()
                                        }
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag(tile.testTag)
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Icon(
                                                imageVector = tile.icon,
                                                contentDescription = tile.label,
                                                tint = tile.accent,
                                                modifier = Modifier.size(20.dp)
                                            )
                                            Surface(
                                                color = if (isDragged || isReorderMode) {
                                                    MintAccent.copy(alpha = 0.16f)
                                                } else {
                                                    Color.Transparent
                                                },
                                                shape = CircleShape,
                                                border = if (isDragged || isReorderMode) {
                                                    BorderStroke(1.dp, MintAccent.copy(alpha = 0.45f))
                                                } else {
                                                    null
                                                }
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.DragIndicator,
                                                    contentDescription = "Drag to reorder ${tile.label}",
                                                    tint = if (isDragged || isReorderMode) MintAccent else TextMuted.copy(alpha = 0.65f),
                                                    modifier = Modifier
                                                        .padding(2.dp)
                                                        .size(14.dp)
                                                )
                                            }
                                        }
                                        Text(
                                            text = tile.value,
                                            style = MaterialTheme.typography.headlineSmall,
                                            color = TextPrimary,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = tile.label,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = TextSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                        repeat((safeCols - rowTiles.size).coerceAtLeast(0)) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}
