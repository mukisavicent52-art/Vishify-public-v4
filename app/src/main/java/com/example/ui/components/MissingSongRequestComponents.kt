package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.LibraryAdd
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.data.local.FloatingBubblePreferences
import com.example.data.model.MissingSongRequest
import com.example.data.model.MissingSongRequestStatus
import com.example.data.model.MissingSongRequestValidation
import com.example.ui.theme.BgElevated
import com.example.ui.theme.BgSecondary
import com.example.ui.theme.ErrorAccent
import com.example.ui.theme.GlassStroke
import com.example.ui.theme.MintAccent
import com.example.ui.theme.OnMint
import com.example.ui.theme.PurpleAccent
import com.example.ui.theme.PurpleContainer
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarningAccent
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Floating draggable Missing Song Request bubble overlaid above main app content.
 * Snaps to the nearest screen edge, remembers position/minimized state, and
 * automatically respects top and bottom safe zones (navigation bar + mini-player).
 */
@Composable
fun FloatingMissingSongBubble(
    preferences: FloatingBubblePreferences,
    bottomAvoidanceDp: Dp,
    topAvoidanceDp: Dp = 76.dp,
    onOpenSheet: () -> Unit,
    onPersistPosition: (xFraction: Float, yFraction: Float, isMinimized: Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    BoxWithConstraints(
        modifier = modifier.fillMaxSize()
    ) {
        val density = LocalDensity.current
        val edgeMarginPx = with(density) { 12.dp.toPx() }
        val bubbleWidthDp = if (preferences.isMinimized) 48.dp else 56.dp
        val bubbleHeightDp = if (preferences.isMinimized) 56.dp else 56.dp
        val bubbleWidthPx = with(density) { bubbleWidthDp.toPx() }
        val bubbleHeightPx = with(density) { bubbleHeightDp.toPx() }
        val topMinPx = with(density) { topAvoidanceDp.toPx() }
        val bottomAvoidPx = with(density) { (bottomAvoidanceDp + 12.dp).toPx() }

        val containerWidthPx = with(density) { maxWidth.toPx() }
        val containerHeightPx = with(density) { maxHeight.toPx() }

        val minX = if (preferences.isMinimized) 0f else edgeMarginPx
        val maxX = if (preferences.isMinimized) {
            (containerWidthPx - bubbleWidthPx).coerceAtLeast(minX)
        } else {
            (containerWidthPx - bubbleWidthPx - edgeMarginPx).coerceAtLeast(minX)
        }
        val minY = topMinPx.coerceAtMost((containerHeightPx - bubbleHeightPx).coerceAtLeast(0f))
        val maxY = (containerHeightPx - bubbleHeightPx - bottomAvoidPx).coerceAtLeast(minY)

        var isDragging by remember { mutableStateOf(false) }
        var dragX by remember {
            mutableFloatStateOf(
                minX + (maxX - minX) * preferences.xFraction.coerceIn(0f, 1f)
            )
        }
        var dragY by remember {
            mutableFloatStateOf(
                minY + (maxY - minY) * preferences.yFraction.coerceIn(0f, 1f)
            )
        }

        LaunchedEffect(preferences.xFraction, preferences.yFraction, minX, maxX, minY, maxY) {
            if (!isDragging) {
                val snappedX = if (preferences.xFraction >= 0.5f) maxX else minX
                dragX = snappedX
                dragY = (minY + (maxY - minY) * preferences.yFraction.coerceIn(0f, 1f))
                    .coerceIn(minY, maxY)
            }
        }

        val animatedX by animateFloatAsState(
            targetValue = dragX.coerceIn(minX, maxX),
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessMediumLow
            ),
            label = "floating_bubble_x"
        )
        val animatedY by animateFloatAsState(
            targetValue = dragY.coerceIn(minY, maxY),
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = Spring.StiffnessMedium
            ),
            label = "floating_bubble_y"
        )

        val currentX = if (isDragging) dragX.coerceIn(minX, maxX) else animatedX
        val currentY = if (isDragging) dragY.coerceIn(minY, maxY) else animatedY
        val dockedRight = (currentX - minX) >= ((maxX - minX) / 2f)

        Box(
            modifier = Modifier
                .offset { IntOffset(currentX.roundToInt(), currentY.roundToInt()) }
                .pointerInput(minX, maxX, minY, maxY, preferences.isMinimized) {
                    detectDragGestures(
                        onDragStart = {
                            isDragging = true
                        },
                        onDragEnd = {
                            isDragging = false
                            val midX = (minX + maxX) / 2f
                            val snapRight = dragX >= midX
                            dragX = if (snapRight) maxX else minX
                            dragY = dragY.coerceIn(minY, maxY)
                            val yRange = (maxY - minY).coerceAtLeast(1f)
                            val yFrac = ((dragY - minY) / yRange).coerceIn(0f, 1f)
                            onPersistPosition(if (snapRight) 1f else 0f, yFrac, preferences.isMinimized)
                        },
                        onDragCancel = {
                            isDragging = false
                            val midX = (minX + maxX) / 2f
                            val snapRight = dragX >= midX
                            dragX = if (snapRight) maxX else minX
                            dragY = dragY.coerceIn(minY, maxY)
                        },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            dragX = (dragX + dragAmount.x).coerceIn(minX, maxX)
                            dragY = (dragY + dragAmount.y).coerceIn(minY, maxY)
                        }
                    )
                }
        ) {
            if (preferences.isMinimized) {
                val edgeShape = if (dockedRight) {
                    RoundedCornerShape(topStart = 24.dp, bottomStart = 24.dp)
                } else {
                    RoundedCornerShape(topEnd = 24.dp, bottomEnd = 24.dp)
                }
                Box(
                    modifier = Modifier
                        .size(width = 48.dp, height = 56.dp)
                        .shadow(10.dp, edgeShape)
                        .clip(edgeShape)
                        .background(
                            Brush.verticalGradient(
                                listOf(PurpleContainer, PurpleAccent.copy(alpha = 0.92f))
                            )
                        )
                        .border(1.dp, MintAccent.copy(alpha = 0.55f), edgeShape)
                        .clickable {
                            val yRange = (maxY - minY).coerceAtLeast(1f)
                            val yFrac = ((dragY - minY) / yRange).coerceIn(0f, 1f)
                            onPersistPosition(if (dockedRight) 1f else 0f, yFrac, false)
                        }
                        .semantics { contentDescription = "Expand missing song request button" }
                        .testTag("missing_song_bubble_minimized"),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        if (dockedRight) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                                contentDescription = "Expand",
                                tint = MintAccent,
                                modifier = Modifier.size(16.dp)
                            )
                            Icon(
                                imageVector = Icons.Rounded.MusicNote,
                                contentDescription = null,
                                tint = TextPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.MusicNote,
                                contentDescription = null,
                                tint = TextPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                contentDescription = "Expand",
                                tint = MintAccent,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            } else {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .shadow(12.dp, CircleShape)
                            .clip(CircleShape)
                            .background(
                                Brush.linearGradient(
                                    listOf(PurpleAccent, PurpleContainer)
                                )
                            )
                            .border(1.5.dp, MintAccent.copy(alpha = 0.72f), CircleShape)
                            .clickable(onClick = onOpenSheet)
                            .semantics { contentDescription = "Request a missing song" }
                            .testTag("missing_song_bubble_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.LibraryAdd,
                            contentDescription = "Request Missing Song",
                            tint = TextPrimary,
                            modifier = Modifier.size(25.dp)
                        )
                    }
                    Surface(
                        color = BgSecondary.copy(alpha = 0.92f),
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(1.dp, PurpleAccent.copy(alpha = 0.55f)),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clickable {
                                val yRange = (maxY - minY).coerceAtLeast(1f)
                                val yFrac = ((dragY - minY) / yRange).coerceIn(0f, 1f)
                                onPersistPosition(if (dockedRight) 1f else 0f, yFrac, true)
                            }
                            .testTag("missing_song_bubble_minimize_button")
                    ) {
                        Text(
                            text = "Hide",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MissingSongRequestSheet(
    userRequests: List<MissingSongRequest>,
    currentUserUid: String = "",
    isGuestMode: Boolean = false,
    onRequestSignIn: () -> Unit = {},
    onSubmitRequest: (
        songTitle: String,
        artistName: String,
        album: String,
        songUrl: String,
        description: String,
        onComplete: (Boolean, String?) -> Unit
    ) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var songTitle by remember { mutableStateOf("") }
    var artistName by remember { mutableStateOf("") }
    var album by remember { mutableStateOf("") }
    var songUrl by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }

    var isSubmitting by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var successMessage by remember { mutableStateOf<String?>(null) }

    val resolvedUid = remember(currentUserUid, userRequests) {
        currentUserUid.ifBlank { userRequests.firstOrNull()?.user_uid.orEmpty() }
    }
    val matchingDuplicate = remember(songTitle, artistName, userRequests, resolvedUid) {
        if (songTitle.isBlank() || artistName.isBlank()) null
        else MissingSongRequestValidation.findDuplicateRequest(
            songTitle = songTitle,
            artistName = artistName,
            existingRequests = userRequests,
            currentUserUid = resolvedUid
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = BgSecondary,
        contentColor = TextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 620.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 10.dp)
                .testTag("missing_song_request_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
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
                            .background(PurpleAccent.copy(alpha = 0.2f))
                            .border(1.dp, PurpleAccent.copy(alpha = 0.6f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.QueueMusic, contentDescription = null, tint = PurpleAccent)
                    }
                    Column {
                        Text(
                            text = "Request a Missing Song",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary
                        )
                        Text(
                            text = "Send tracks you'd love to see on Vishify UG",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close", tint = TextSecondary)
                }
            }

            if (isGuestMode) {
                GlassCard(cornerRadius = 16.dp) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Sign in to submit song requests",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Guest browsing is read-only. Sign in with Google or Email to submit requests and track when admins fulfill them.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                        Button(
                            onClick = {
                                onDismiss()
                                onRequestSignIn()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = MintAccent, contentColor = OnMint),
                            modifier = Modifier.fillMaxWidth().height(48.dp)
                        ) {
                            Text("Sign In Now", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            } else {
                OutlinedTextField(
                    value = songTitle,
                    onValueChange = {
                        songTitle = it
                        errorMessage = null
                        successMessage = null
                    },
                    label = { Text("Song title *") },
                    placeholder = { Text("e.g., Sitya Loss") },
                    singleLine = true,
                    enabled = !isSubmitting,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                    modifier = Modifier.fillMaxWidth().testTag("input_missing_song_title")
                )
                OutlinedTextField(
                    value = artistName,
                    onValueChange = {
                        artistName = it
                        errorMessage = null
                        successMessage = null
                    },
                    label = { Text("Artist name *") },
                    placeholder = { Text("e.g., Eddy Kenzo") },
                    singleLine = true,
                    enabled = !isSubmitting,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                    modifier = Modifier.fillMaxWidth().testTag("input_missing_artist_name")
                )
                OutlinedTextField(
                    value = album,
                    onValueChange = { album = it },
                    label = { Text("Album (optional)") },
                    singleLine = true,
                    enabled = !isSubmitting,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                    modifier = Modifier.fillMaxWidth().testTag("input_missing_album")
                )
                OutlinedTextField(
                    value = songUrl,
                    onValueChange = {
                        songUrl = it
                        errorMessage = null
                    },
                    label = { Text("Song URL / Reference link (optional)") },
                    placeholder = { Text("https://...") },
                    singleLine = true,
                    enabled = !isSubmitting,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next),
                    modifier = Modifier.fillMaxWidth().testTag("input_missing_song_url")
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Additional description (optional)") },
                    placeholder = { Text("Version, remix, year, or featured artists") },
                    minLines = 2,
                    maxLines = 4,
                    enabled = !isSubmitting,
                    modifier = Modifier.fillMaxWidth().testTag("input_missing_description")
                )

                if (matchingDuplicate != null) {
                    Surface(
                        color = WarningAccent.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, WarningAccent.copy(alpha = 0.55f))
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = WarningAccent, modifier = Modifier.size(18.dp))
                            Text(
                                text = "You already requested \"${matchingDuplicate.song_title}\" (${matchingDuplicate.parsedStatus.label}).",
                                style = MaterialTheme.typography.bodySmall,
                                color = WarningAccent
                            )
                        }
                    }
                }

                AnimatedVisibility(visible = !errorMessage.isNullOrBlank(), enter = fadeIn(), exit = fadeOut()) {
                    Surface(
                        color = ErrorAccent.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, ErrorAccent.copy(alpha = 0.5f))
                    ) {
                        Text(
                            text = errorMessage.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = ErrorAccent,
                            modifier = Modifier.fillMaxWidth().padding(10.dp)
                        )
                    }
                }

                AnimatedVisibility(visible = !successMessage.isNullOrBlank(), enter = fadeIn(), exit = fadeOut()) {
                    Surface(
                        color = MintAccent.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, MintAccent.copy(alpha = 0.55f))
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = MintAccent, modifier = Modifier.size(18.dp))
                            Text(
                                text = successMessage.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MintAccent
                            )
                        }
                    }
                }

                Button(
                    onClick = {
                        val validation = MissingSongRequestValidation.validate(songTitle, artistName, songUrl)
                        if (validation != null) {
                            errorMessage = validation
                            return@Button
                        }
                        if (matchingDuplicate != null) {
                            errorMessage = "Duplicate request prevented: this song already has an open request."
                            return@Button
                        }
                        isSubmitting = true
                        errorMessage = null
                        successMessage = null
                        onSubmitRequest(
                            songTitle.trim(),
                            artistName.trim(),
                            album.trim(),
                            songUrl.trim(),
                            description.trim()
                        ) { ok, err ->
                            isSubmitting = false
                            if (ok) {
                                songTitle = ""
                                artistName = ""
                                album = ""
                                songUrl = ""
                                description = ""
                                successMessage = "Submitted! Our curation team will review your request."
                            } else {
                                errorMessage = err ?: "Could not submit song request."
                            }
                        }
                    },
                    enabled = !isSubmitting,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(containerColor = PurpleAccent, contentColor = TextPrimary),
                    modifier = Modifier.fillMaxWidth().height(50.dp).testTag("btn_submit_missing_song")
                ) {
                    if (isSubmitting) {
                        CircularProgressIndicator(color = TextPrimary, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Submitting...", fontWeight = FontWeight.Bold)
                    } else {
                        Icon(Icons.Rounded.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Submit Song Request", fontWeight = FontWeight.Bold)
                    }
                }

                if (userRequests.isNotEmpty()) {
                    HorizontalDivider(color = GlassStroke, modifier = Modifier.padding(vertical = 4.dp))
                    Text(
                        text = "Your Recent Requests (${userRequests.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = TextPrimary
                    )
                    userRequests.take(5).forEach { req ->
                        val statusColor = when (req.parsedStatus) {
                            MissingSongRequestStatus.PENDING -> WarningAccent
                            MissingSongRequestStatus.APPROVED -> PurpleAccent
                            MissingSongRequestStatus.FULFILLED -> MintAccent
                            MissingSongRequestStatus.REJECTED -> ErrorAccent
                        }
                        Surface(
                            color = BgElevated.copy(alpha = 0.85f),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, GlassStroke)
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${req.song_title} • ${req.artist_name}",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f).padding(end = 8.dp)
                                    )
                                    Surface(
                                        color = statusColor.copy(alpha = 0.16f),
                                        shape = RoundedCornerShape(999.dp),
                                        border = BorderStroke(1.dp, statusColor.copy(alpha = 0.5f))
                                    ) {
                                        Text(
                                            text = req.parsedStatus.label,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = statusColor,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                if (!req.admin_note.isNullOrBlank()) {
                                    Text(
                                        text = "Admin note: ${req.admin_note}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary
                                    )
                                }
                                Text(
                                    text = formatRequestDate(req.created_at?.toDate()?.time ?: 0L),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextMuted
                                )
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
        }
    }
}

private fun formatRequestDate(epochMs: Long): String {
    if (epochMs <= 0L) return "Submitted recently"
    return SimpleDateFormat("MMM d, yyyy • HH:mm", Locale.US).format(Date(epochMs))
}
