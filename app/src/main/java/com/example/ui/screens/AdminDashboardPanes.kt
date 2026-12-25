package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.repository.DeveloperSessionState
import com.example.ui.theme.BgSecondary
import com.example.ui.theme.ErrorAccent
import com.example.ui.theme.MintAccent
import com.example.ui.theme.OnMint
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarningAccent
import kotlinx.coroutines.delay

enum class AdminCategory(val title: String) {
    OVERVIEW("Overview"),
    CONTENT("Content Management"),
    MEDIA("Media Management"),
    LISTENERS("Listener Management"),
    COMMUNICATION("Communication"),
    SECURITY("Administration"),
    MONITORING("Monitoring")
}

enum class AdminSection(val category: AdminCategory, val label: String) {
    DASHBOARD_HOME(AdminCategory.OVERVIEW, "Dashboard Home"),
    CATALOGUE(AdminCategory.CONTENT, "Music Catalogue"),
    MODERATION(AdminCategory.CONTENT, "Uploads"),
    GENRES(AdminCategory.CONTENT, "Genres"),
    TRENDING(AdminCategory.CONTENT, "Trending"),
    ARTISTS(AdminCategory.CONTENT, "Artists"),
    POPULAR_ARTISTS(AdminCategory.CONTENT, "Popular Artists"),
    PLAYLISTS(AdminCategory.CONTENT, "Playlists"),
    MISSING_SONG_REQUESTS(AdminCategory.CONTENT, "Missing Song Requests"),
    LYRICS_MANAGEMENT(AdminCategory.CONTENT, "Lyrics Management"),
    LYRICS_IMPORT_HISTORY(AdminCategory.CONTENT, "Lyrics Import History"),
    BULK_SONGS_IMPORT(AdminCategory.CONTENT, "Bulk Songs Import"),
    BULK_ARTISTS_IMPORT(AdminCategory.CONTENT, "Bulk Artists Import"),
    EXPORT_AI_PREP(AdminCategory.CONTENT, "Export & AI Preparation"),
    MEDIA_LIBRARY(AdminCategory.MEDIA, "Media Library"),
    AUDIO_AUDIT(AdminCategory.MEDIA, "Audio"),
    COVERS(AdminCategory.MEDIA, "Cover Artwork"),
    METADATA_EDITOR(AdminCategory.MEDIA, "Metadata"),
    MUSIC_RECORDS(AdminCategory.MEDIA, "Music Records"),
    USER_MANAGEMENT(AdminCategory.LISTENERS, "User Management"),
    ANNOUNCEMENTS(AdminCategory.COMMUNICATION, "Announcements"),
    NOTIFICATIONS(AdminCategory.COMMUNICATION, "Notifications"),
    ADMIN_ROLES(AdminCategory.SECURITY, "Super Admin Access"),
    PERMISSIONS(AdminCategory.SECURITY, "Permissions"),
    PASSCODE_SECURITY(AdminCategory.SECURITY, "Passcode"),
    PLATFORM_SETTINGS(AdminCategory.SECURITY, "Platform Settings"),
    ANALYTICS(AdminCategory.MONITORING, "Streaming Analytics"),
    CATALOGUE_AUDIT(AdminCategory.MONITORING, "Catalogue Audit"),
    DELETED_RECORDS(AdminCategory.MONITORING, "Deleted Records"),
    ACTIVITY_LOGS(AdminCategory.MONITORING, "Activity Logs"),
    REPORTS(AdminCategory.MONITORING, "Track Reports")
}

@Composable
fun DeveloperPasscodeDialog(
    sessionState: DeveloperSessionState,
    onDismiss: () -> Unit,
    onVerifyPasscode: (String) -> Unit
) {
    var passcode by remember { mutableStateOf("") }
    var showPasscode by remember { mutableStateOf(false) }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(sessionState.lockoutUntilMillis) {
        while (sessionState.isLockedOut(nowMs)) {
            delay(1000L)
            nowMs = System.currentTimeMillis()
        }
    }

    val isLockedOut = sessionState.isLockedOut(nowMs)
    val lockoutRemaining = sessionState.remainingLockoutSeconds(nowMs)
    val canSubmit = !sessionState.isLoading && !isLockedOut && passcode.trim().length >= 6

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = BgSecondary,
        titleContentColor = TextPrimary,
        textContentColor = TextSecondary,
        icon = {
            Icon(
                imageVector = Icons.Rounded.Security,
                contentDescription = null,
                tint = MintAccent
            )
        },
        title = {
            Text("Super Admin Access", fontWeight = FontWeight.Bold)
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("developer_passcode_dialog"),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    color = MintAccent.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, MintAccent.copy(alpha = 0.5f))
                ) {
                    Text(
                        text = "Enter the Master Passcode to immediately unlock the complete Vishify UG Super Admin dashboard.",
                        style = MaterialTheme.typography.labelMedium,
                        color = TextPrimary,
                        modifier = Modifier.padding(10.dp)
                    )
                }

                if (!sessionState.backendAvailable) {
                    Text(
                        text = "Offline mode: verifying against Android Keystore protected passcode verifier.",
                        style = MaterialTheme.typography.bodySmall,
                        color = WarningAccent
                    )
                }

                OutlinedTextField(
                    value = passcode,
                    onValueChange = { passcode = it },
                    label = { Text("Master Passcode") },
                    singleLine = true,
                    enabled = !sessionState.isLoading && !isLockedOut,
                    visualTransformation = if (showPasscode) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = {
                            if (canSubmit) {
                                onVerifyPasscode(passcode.trim())
                            }
                        }
                    ),
                    trailingIcon = {
                        IconButton(
                            onClick = { showPasscode = !showPasscode },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                imageVector = if (showPasscode) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = if (showPasscode) "Hide passcode" else "Show passcode",
                                tint = TextSecondary
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("input_developer_passcode")
                )

                if (isLockedOut) {
                    Text(
                        text = "Locked out after repeated failures. Retry in ${lockoutRemaining}s.",
                        style = MaterialTheme.typography.labelMedium,
                        color = ErrorAccent
                    )
                } else if (!sessionState.statusMessage.isNullOrBlank()) {
                    Text(
                        text = sessionState.statusMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (sessionState.failedAttempts > 0) ErrorAccent else TextSecondary
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onVerifyPasscode(passcode.trim()) },
                enabled = canSubmit,
                colors = ButtonDefaults.buttonColors(containerColor = MintAccent, contentColor = OnMint),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("btn_verify_developer_passcode")
            ) {
                if (sessionState.isLoading) {
                    CircularProgressIndicator(color = OnMint, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                }
                Text("Verify & Unlock", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Text("Cancel", color = TextSecondary)
            }
        }
    )
}
