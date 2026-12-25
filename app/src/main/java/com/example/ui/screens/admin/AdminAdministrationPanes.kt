package com.example.ui.screens.admin

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.model.PlatformConfig
import com.example.data.repository.DeveloperSessionState
import com.example.ui.components.GlassCard
import com.example.ui.screens.AdminSection
import com.example.ui.theme.ErrorAccent
import com.example.ui.theme.MintAccent
import com.example.ui.theme.OnMint
import com.example.ui.theme.PurpleAccent
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarningAccent
import com.example.viewmodel.AdminDashboardData

fun LazyListScope.renderAdministrationPane(
    section: AdminSection,
    data: AdminDashboardData,
    sessionState: DeveloperSessionState,
    canWriteSuperAdmin: Boolean,
    onUpsertAdminMember: (uid: String, email: String, role: String, active: Boolean) -> Unit,
    onRevokeAdminMember: (uid: String) -> Unit,
    onSavePlatformConfig: (PlatformConfig) -> Unit,
    onChangePasscode: (currentPasscode: String, newPasscode: String) -> Unit,
    onLockSession: () -> Unit
) {
    when (section) {
        AdminSection.ADMIN_ROLES -> {
            item {
                var uid by remember { mutableStateOf("") }
                var email by remember { mutableStateOf("") }
                var active by remember { mutableStateOf(true) }
                GlassCard(cornerRadius = 18.dp) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.AdminPanelSettings, null, tint = MintAccent)
                            Text("Super Admin Access Control", style = MaterialTheme.typography.titleLarge, color = TextPrimary, fontWeight = FontWeight.Bold)
                        }
                        Surface(
                            color = MintAccent.copy(alpha = 0.12f),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, MintAccent.copy(alpha = 0.4f))
                        ) {
                            Text(
                                text = "Unified Super Admin model: unlocking with the active Master Passcode grants full administrative authority across every module.",
                                style = MaterialTheme.typography.labelMedium,
                                color = TextPrimary,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                        OutlinedTextField(
                            value = uid,
                            onValueChange = { uid = it },
                            enabled = canWriteSuperAdmin,
                            label = { Text("Firebase User UID *") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("input_admin_member_uid")
                        )
                        OutlinedTextField(
                            value = email,
                            onValueChange = { email = it },
                            enabled = canWriteSuperAdmin,
                            label = { Text("Super Admin Email *") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("input_admin_member_email")
                        )
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("Active Super Admin Access", color = TextSecondary)
                            Switch(checked = active, onCheckedChange = { active = it }, enabled = canWriteSuperAdmin)
                        }
                        Button(
                            onClick = {
                                if (uid.isNotBlank() && email.isNotBlank()) {
                                    onUpsertAdminMember(uid.trim(), email.trim(), "super_admin", active)
                                    uid = ""
                                    email = ""
                                }
                            },
                            enabled = canWriteSuperAdmin && uid.isNotBlank() && email.isNotBlank(),
                            colors = ButtonDefaults.buttonColors(containerColor = MintAccent, contentColor = OnMint),
                            modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("btn_save_admin_member")
                        ) {
                            Icon(Icons.Rounded.Add, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Grant Super Admin Access", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
            items(data.admins, key = { "adm_${it.uid}" }) { member ->
                GlassCard(cornerRadius = 14.dp) {
                    Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(member.email.ifBlank { member.uid }, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                            Text(
                                "UID: ${member.uid} • Super Admin • ${if (member.active) "Active" else "Suspended"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (member.active) MintAccent else ErrorAccent
                            )
                        }
                        IconButton(
                            onClick = { onRevokeAdminMember(member.uid) },
                            enabled = canWriteSuperAdmin,
                            modifier = Modifier.minimumInteractiveComponentSize().testTag("btn_revoke_admin_${member.uid}")
                        ) {
                            Icon(Icons.Rounded.Delete, "Revoke Super Admin access", tint = ErrorAccent)
                        }
                    }
                }
            }
        }

        AdminSection.PERMISSIONS -> item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                GlassCard(cornerRadius = 18.dp) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.Security, null, tint = MintAccent)
                            Text("Access & Authority Model", style = MaterialTheme.typography.titleLarge, color = TextPrimary, fontWeight = FontWeight.Bold)
                        }
                        Text(
                            "Vishify UG uses one Master Passcode Super Admin policy with no restricted sub-roles. Protected backend writes are validated server-side by Firestore Security Rules.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                        PermissionRoleRow(
                            "Super Admin (Passcode Unlocked)",
                            "Complete unrestricted access to music catalogue, uploads/moderation, artists, genres, playlists, trending, popular artists, media library, users, announcements, notifications, reports, analytics, platform settings, activity logs, and master passcode management.",
                            MintAccent
                        )
                        PermissionRoleRow(
                            "Listener Account",
                            "Stream published public catalogue, playlists, artists, genres, and announcements; manage personal liked tracks, playlists, and synced local favorites.",
                            PurpleAccent
                        )
                    }
                }
            }
        }

        AdminSection.PLATFORM_SETTINGS -> item {
            val initial = data.platformConfig
            var uploadsEnabled by remember(initial) { mutableStateOf(initial.uploadsEnabled) }
            var moderationRequired by remember(initial) { mutableStateOf(initial.moderationRequired) }
            var allowDownloads by remember(initial) { mutableStateOf(initial.allowListenerDownloads) }
            var maintenanceMode by remember(initial) { mutableStateOf(initial.maintenanceMode) }
            var maintenanceMessage by remember(initial) { mutableStateOf(initial.maintenanceMessage) }
            var minVersion by remember(initial) { mutableStateOf(initial.minSupportedVersion) }

            GlassCard(cornerRadius = 18.dp) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.Settings, null, tint = MintAccent)
                        Text("Platform Settings", style = MaterialTheme.typography.titleLarge, color = TextPrimary, fontWeight = FontWeight.Bold)
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Allow Listener Music Uploads", color = TextPrimary)
                        Switch(checked = uploadsEnabled, onCheckedChange = { uploadsEnabled = it }, enabled = canWriteSuperAdmin)
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Require Moderation Before Publish", color = TextPrimary)
                        Switch(checked = moderationRequired, onCheckedChange = { moderationRequired = it }, enabled = canWriteSuperAdmin)
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Enable Listener Downloads", color = TextPrimary)
                        Switch(checked = allowDownloads, onCheckedChange = { allowDownloads = it }, enabled = canWriteSuperAdmin)
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Maintenance Mode Banner", color = if (maintenanceMode) WarningAccent else TextPrimary)
                        Switch(checked = maintenanceMode, onCheckedChange = { maintenanceMode = it }, enabled = canWriteSuperAdmin)
                    }
                    OutlinedTextField(value = maintenanceMessage, onValueChange = { maintenanceMessage = it }, enabled = canWriteSuperAdmin, label = { Text("Maintenance Notice") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = minVersion, onValueChange = { minVersion = it }, enabled = canWriteSuperAdmin, label = { Text("Minimum App Version") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Button(
                        onClick = {
                            onSavePlatformConfig(
                                initial.copy(
                                    uploadsEnabled = uploadsEnabled,
                                    moderationRequired = moderationRequired,
                                    allowListenerDownloads = allowDownloads,
                                    maintenanceMode = maintenanceMode,
                                    maintenanceMessage = maintenanceMessage,
                                    minSupportedVersion = minVersion
                                )
                            )
                        },
                        enabled = canWriteSuperAdmin,
                        colors = ButtonDefaults.buttonColors(containerColor = MintAccent, contentColor = OnMint),
                        modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("btn_save_platform_settings")
                    ) { Text("Save Platform Settings", fontWeight = FontWeight.Bold) }
                }
            }
        }

        AdminSection.PASSCODE_SECURITY -> item {
            var currentPasscode by remember { mutableStateOf("") }
            var newPasscode by remember { mutableStateOf("") }
            var confirmPasscode by remember { mutableStateOf("") }
            var showCurrent by remember { mutableStateOf(false) }
            var showNew by remember { mutableStateOf(false) }

            val canChange = canWriteSuperAdmin &&
                !sessionState.isLoading &&
                currentPasscode.trim().length >= 6 &&
                newPasscode.trim().length >= 8 &&
                newPasscode.trim() == confirmPasscode.trim() &&
                currentPasscode.trim() != newPasscode.trim()

            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                GlassCard(cornerRadius = 18.dp) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.Shield, null, tint = MintAccent)
                            Text("Master Passcode Security", style = MaterialTheme.typography.titleLarge, color = TextPrimary, fontWeight = FontWeight.Bold)
                        }
                        Text(
                            text = if (sessionState.usingDefaultPasscode) {
                                "Status: Initial Master Passcode Active — Change It Below Now"
                            } else {
                                "Status: Custom Master Passcode Active (v${sessionState.passcodeVersion})"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            color = if (sessionState.usingDefaultPasscode) WarningAccent else MintAccent,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.testTag("passcode_security_status")
                        )
                        Text(
                            text = buildString {
                                append("Verifier: Salted PBKDF2-HMAC-SHA256 (120,000 iterations). ")
                                append(
                                    if (sessionState.keystoreProtected) {
                                        "Local verifier encrypted with Android Keystore (AES-256-GCM) and synced with Cloud Firestore."
                                    } else {
                                        "Local verifier synced with Cloud Firestore."
                                    }
                                )
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }

                GlassCard(cornerRadius = 18.dp) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Change Master Passcode", style = MaterialTheme.typography.titleMedium, color = TextPrimary, fontWeight = FontWeight.Bold)
                        Text(
                            text = "Current master passcode is required. New passcode takes effect immediately across restarts without rebuilding the APK.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                        OutlinedTextField(
                            value = currentPasscode,
                            onValueChange = { currentPasscode = it },
                            enabled = canWriteSuperAdmin && !sessionState.isLoading,
                            label = { Text("Current Master Passcode *") },
                            visualTransformation = if (showCurrent) VisualTransformation.None else PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            trailingIcon = {
                                IconButton(
                                    onClick = { showCurrent = !showCurrent },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(
                                        imageVector = if (showCurrent) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                        contentDescription = if (showCurrent) "Hide current passcode" else "Show current passcode",
                                        tint = TextSecondary
                                    )
                                }
                            },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("input_current_master_passcode")
                        )
                        OutlinedTextField(
                            value = newPasscode,
                            onValueChange = { newPasscode = it },
                            enabled = canWriteSuperAdmin && !sessionState.isLoading,
                            label = { Text("New Master Passcode (min 8 chars) *") },
                            visualTransformation = if (showNew) VisualTransformation.None else PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            trailingIcon = {
                                IconButton(
                                    onClick = { showNew = !showNew },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(
                                        imageVector = if (showNew) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                        contentDescription = if (showNew) "Hide new passcode" else "Show new passcode",
                                        tint = TextSecondary
                                    )
                                }
                            },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("input_new_master_passcode")
                        )
                        OutlinedTextField(
                            value = confirmPasscode,
                            onValueChange = { confirmPasscode = it },
                            enabled = canWriteSuperAdmin && !sessionState.isLoading,
                            label = { Text("Confirm New Master Passcode *") },
                            visualTransformation = if (showNew) VisualTransformation.None else PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("input_confirm_master_passcode")
                        )
                        if (newPasscode.isNotBlank() && confirmPasscode.isNotBlank() && newPasscode.trim() != confirmPasscode.trim()) {
                            Text("New passcodes do not match.", style = MaterialTheme.typography.bodySmall, color = ErrorAccent)
                        }
                        if (!sessionState.statusMessage.isNullOrBlank()) {
                            Text(
                                text = sessionState.statusMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = MintAccent
                            )
                        }
                        Button(
                            onClick = {
                                onChangePasscode(currentPasscode.trim(), newPasscode.trim())
                                currentPasscode = ""
                                newPasscode = ""
                                confirmPasscode = ""
                            },
                            enabled = canChange,
                            colors = ButtonDefaults.buttonColors(containerColor = MintAccent, contentColor = OnMint),
                            modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("btn_change_master_passcode")
                        ) {
                            if (sessionState.isLoading) {
                                CircularProgressIndicator(color = OnMint, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                            }
                            Text("Update Master Passcode", fontWeight = FontWeight.Bold)
                        }
                    }
                }

                OutlinedButton(
                    onClick = onLockSession,
                    border = BorderStroke(1.dp, ErrorAccent),
                    modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("btn_lock_super_admin_session")
                ) {
                    Icon(Icons.Rounded.Lock, null, tint = ErrorAccent, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Lock Super Admin Session Now", color = ErrorAccent)
                }
            }
        }
        else -> Unit
    }
}

@Composable
private fun PermissionRoleRow(role: String, summary: String, accent: androidx.compose.ui.graphics.Color) {
    Surface(
        color = accent.copy(alpha = 0.08f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(role, style = MaterialTheme.typography.titleSmall, color = accent, fontWeight = FontWeight.Bold)
            Text(summary, style = MaterialTheme.typography.bodySmall, color = TextPrimary)
        }
    }
}
