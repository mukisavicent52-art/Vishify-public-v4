package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.Playlist
import com.example.ui.theme.BgPrimary
import com.example.ui.theme.BgSecondary
import com.example.ui.theme.ErrorAccent
import com.example.ui.theme.MintAccent
import com.example.ui.theme.OnMint
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun CreatePlaylistDialog(
    onDismiss: () -> Unit,
    onCreate: (name: String, isPublic: Boolean) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var isPublic by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = BgSecondary,
        titleContentColor = TextPrimary,
        icon = {
            Icon(
                imageVector = Icons.Rounded.LibraryMusic,
                contentDescription = null,
                tint = MintAccent
            )
        },
        title = { Text("Create Custom Playlist") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it.take(80)
                        errorText = null
                    },
                    label = { Text("Playlist name") },
                    placeholder = { Text("e.g. Kampala Late Nights") },
                    supportingText = {
                        Text(
                            text = errorText ?: "${name.trim().length}/80 characters",
                            color = if (errorText != null) ErrorAccent else TextMuted
                        )
                    },
                    isError = errorText != null,
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("create_playlist_name_input")
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Public Playlist", color = TextPrimary, style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Visible to other Vishify UG listeners",
                            color = TextMuted,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                    Switch(
                        checked = isPublic,
                        onCheckedChange = { isPublic = it },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = OnMint,
                            checkedTrackColor = MintAccent,
                            uncheckedThumbColor = TextSecondary,
                            uncheckedTrackColor = BgPrimary
                        ),
                        modifier = Modifier.testTag("create_playlist_public_switch")
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmed = name.trim()
                    if (trimmed.isEmpty()) {
                        errorText = "Enter a playlist name"
                    } else {
                        onCreate(trimmed, isPublic)
                        onDismiss()
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = MintAccent, contentColor = OnMint),
                modifier = Modifier.testTag("confirm_create_playlist_button")
            ) {
                Text("Create", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = TextSecondary)
            }
        },
        modifier = Modifier.testTag("create_playlist_dialog")
    )
}

@Composable
fun RenamePlaylistDialog(
    playlist: Playlist,
    onDismiss: () -> Unit,
    onRename: (playlistId: String, newName: String) -> Unit
) {
    var newName by remember(playlist.id) { mutableStateOf(playlist.name) }
    var errorText by remember(playlist.id) { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = BgSecondary,
        titleContentColor = TextPrimary,
        icon = {
            Icon(
                imageVector = Icons.Rounded.Edit,
                contentDescription = null,
                tint = MintAccent
            )
        },
        title = { Text("Rename Playlist") },
        text = {
            OutlinedTextField(
                value = newName,
                onValueChange = {
                    newName = it.take(80)
                    errorText = null
                },
                label = { Text("Playlist name") },
                supportingText = {
                    Text(
                        text = errorText ?: "${newName.trim().length}/80 characters",
                        color = if (errorText != null) ErrorAccent else TextMuted
                    )
                },
                isError = errorText != null,
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("rename_playlist_name_input")
            )
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmed = newName.trim()
                    if (trimmed.isEmpty()) {
                        errorText = "Playlist name cannot be empty"
                    } else {
                        onRename(playlist.id, trimmed)
                        onDismiss()
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = MintAccent, contentColor = OnMint),
                modifier = Modifier.testTag("confirm_rename_playlist_button")
            ) {
                Text("Save", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = TextSecondary)
            }
        },
        modifier = Modifier.testTag("rename_playlist_dialog")
    )
}

@Composable
fun DeletePlaylistDialog(
    playlist: Playlist,
    onDismiss: () -> Unit,
    onConfirmDelete: (playlistId: String) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = BgSecondary,
        titleContentColor = TextPrimary,
        icon = {
            Icon(
                imageVector = Icons.Rounded.Delete,
                contentDescription = null,
                tint = ErrorAccent
            )
        },
        title = { Text("Delete Playlist?") },
        text = {
            Text(
                text = "\"${playlist.name}\" (${playlist.trackIds.size} tracks) will be permanently removed from your Firestore library.",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary
            )
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirmDelete(playlist.id)
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = ErrorAccent, contentColor = TextPrimary),
                modifier = Modifier.testTag("confirm_delete_playlist_button")
            ) {
                Icon(Icons.Rounded.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Delete", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = TextSecondary)
            }
        },
        modifier = Modifier.testTag("delete_playlist_dialog")
    )
}
