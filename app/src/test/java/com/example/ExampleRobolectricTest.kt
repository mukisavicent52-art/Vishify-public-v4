package com.example

import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.core.content.ContextCompat
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.PasscodeKeystoreVault
import com.example.data.local.PersistedPasscodeVerifier
import com.example.data.model.AdminRoleAccess
import com.example.data.model.PlatformConfig
import com.example.data.model.UiState
import com.example.data.repository.DeveloperSecurityRepository
import com.example.data.repository.DeveloperSessionState
import com.example.notifications.VishifyPushManager
import com.example.ui.screens.AdminDashboardScreen
import com.example.ui.screens.DeveloperPasscodeDialog
import com.example.ui.theme.VishifyTheme
import com.example.viewmodel.AdminDashboardData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31, 34])
class ExampleRobolectricTest {

  @get:Rule
  val composeRule = createComposeRule()

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("Vishify UG", appName)
  }

  @Test
  fun `notifications use dedicated ic_notification small icon channel and manifest metadata on Android 12+`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val nm = context.getSystemService(NotificationManager::class.java)
    assertNotNull(nm)

    // Ensure channel configuration
    VishifyPushManager.ensureChannel(context)
    val channel = nm!!.getNotificationChannel(VishifyPushManager.CHANNEL_ID)
    assertNotNull(channel)
    assertEquals(VishifyPushManager.CHANNEL_NAME, channel!!.name.toString())
    assertEquals(NotificationManager.IMPORTANCE_HIGH, channel.importance)

    // On Android 13+, grant runtime permission in Robolectric shadow so notification posts
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      val app = context as android.app.Application
      Shadows.shadowOf(app).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
    }

    val posted = VishifyPushManager.showSystemNotification(
      context = context,
      title = "Track Approved",
      message = "Kampala Dawn is now live on Vishify UG.",
      alertKey = "test_notif_android_12_plus",
      category = "upload_approved",
      bypassEnabledSetting = true
    )
    assertTrue(posted)

    val notifications = Shadows.shadowOf(nm).allNotifications
    assertTrue(notifications.isNotEmpty())
    val postedNotif = notifications.last()
    assertEquals(R.drawable.ic_notification, postedNotif.smallIcon.resId)
    assertEquals(VishifyPushManager.CHANNEL_ID, postedNotif.channelId)
    assertEquals("Track Approved", postedNotif.extras.getString(Notification.EXTRA_TITLE))
    assertEquals(
      "Kampala Dawn is now live on Vishify UG.",
      postedNotif.extras.getString(Notification.EXTRA_TEXT)
    )
    assertNotNull(postedNotif.contentIntent)

    // Verify FCM manifest metadata points to ic_notification and NOT launcher icon
    val appInfo = context.packageManager.getApplicationInfo(
      context.packageName,
      PackageManager.GET_META_DATA
    )
    val fcmIconRes = appInfo.metaData.getInt("com.google.firebase.messaging.default_notification_icon")
    val fcmChannel = appInfo.metaData.getString("com.google.firebase.messaging.default_notification_channel_id")
    assertEquals(R.drawable.ic_notification, fcmIconRes)
    assertEquals(VishifyPushManager.CHANNEL_ID, fcmChannel)
    assertNotEquals(R.mipmap.ic_launcher, fcmIconRes)
    assertNotEquals(R.mipmap.ic_launcher_round, fcmIconRes)

    // Colorful launcher icon remains intact
    assertNotNull(ContextCompat.getDrawable(context, R.mipmap.ic_launcher))
    assertNotNull(ContextCompat.getDrawable(context, R.drawable.ic_notification))
  }

  @Test
  @Config(sdk = [34])
  fun `developer tools passcode dialog accepts master passcode for immediate unlock without extra prompts`() {
    var submittedPasscode: String? = null
    composeRule.setContent {
      VishifyTheme {
        DeveloperPasscodeDialog(
          sessionState = DeveloperSessionState(
            passcodeConfigured = true,
            passcodeEnabled = true,
            usingDefaultPasscode = true
          ),
          onDismiss = {},
          onVerifyPasscode = { submittedPasscode = it }
        )
      }
    }

    composeRule.onNodeWithTag("input_developer_passcode").assertIsDisplayed()
    composeRule.onNodeWithTag("input_developer_passcode").performTextInput("admin@2026")
    composeRule.onNodeWithTag("btn_verify_developer_passcode").assertIsEnabled()
    composeRule.onNodeWithTag("btn_verify_developer_passcode").performClick()
    composeRule.waitForIdle()
    assertEquals("admin@2026", submittedPasscode)
    composeRule.onNodeWithTag("btn_toggle_forgot_passcode_reset").assertDoesNotExist()
    composeRule.onNodeWithTag("btn_developer_restricted_preview").assertDoesNotExist()
  }

  @Test
  @Config(sdk = [34])
  fun `admin dashboard grants unrestricted access immediately when passcode is verified`() {
    composeRule.setContent {
      VishifyTheme {
        AdminDashboardScreen(
          adminAccess = AdminRoleAccess.unlockedSuperAdmin(),
          developerSession = DeveloperSessionState(
            isUnlocked = true,
            isRestrictedPreview = false,
            sessionToken = "vsh_admin_verified",
            passcodeConfigured = true,
            passcodeEnabled = true
          ),
          adminState = UiState.Success(AdminDashboardData(platformConfig = PlatformConfig())),
          onBack = {},
          onRefreshSecurityStatus = {},
          onVerifyPasscode = {},
          onLockSession = {},
          onSetUnderReview = {},
          onApproveTrack = { _, _, _ -> },
          onRejectTrack = { _, _ -> },
          onUpdateTrackFlags = { _, _, _, _ -> },
          onEditTrackMetadata = { _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _ -> },
          onReplaceTrackCover = { _, _ -> },
          onAuditMediaUrl = { _, _, _ -> },
          onDeleteTrack = {},
          onCreateTrack = { _, _, _, _, _, _, _, _, _, _, _ -> },
          onSaveMusicTrack = { _, _, _, _, _, _ -> },
          onUpdatePlaylist = { _, _, _, _ -> },
          onDeletePlaylist = {},
          onSaveArtist = { _, _, _, _, _, _, _, _ -> },
          onDeleteArtist = {},
          onCreateGenre = {},
          onDeleteGenre = {},
          onManageAnnouncement = { _, _, _, _, _ -> },
          onSendNotification = { _, _, _, _ -> },
          onUpsertAdminMember = { _, _, _, _ -> },
          onRevokeAdminMember = {},
          onSavePlatformConfig = {},
          onChangePasscode = { _, _ -> },
          onResolveReport = { _, _ -> }
        )
      }
    }

    composeRule.onNodeWithTag("admin_dashboard_screen").assertIsDisplayed()
    composeRule.onNodeWithTag("btn_listener_protected_admin_status").assertDoesNotExist()
    composeRule.onNodeWithText("Full Access", substring = true).assertIsDisplayed()
    composeRule.onNodeWithText("Read-Only", substring = true).assertDoesNotExist()
  }

  @Test
  @Config(sdk = [34])
  fun `rotated master passcode verifier persists encrypted across simulated app restarts without plaintext`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val vault = PasscodeKeystoreVault(context)
    vault.clear()

    val newPasscode = "KampalaSuper#2027"
    val (newSalt, newHash) = DeveloperSecurityRepository.hashPasscode(newPasscode)
    val saved = vault.saveVerifier(
      PersistedPasscodeVerifier(
        saltHex = newSalt,
        hashHex = newHash,
        iterations = DeveloperSecurityRepository.DEFAULT_ITERATIONS,
        codeSha256 = DeveloperSecurityRepository.sha256Hex(newPasscode),
        passcodeVersion = 2,
        enabled = true,
        pendingFirestoreSync = false
      )
    )
    assertTrue(saved)

    // Verify stored SharedPreferences blob does not expose plaintext passcode or raw hash/salt
    val prefs = context.getSharedPreferences("vishify_super_admin_vault", Context.MODE_PRIVATE)
    val dumpedPrefs = prefs.all.values.joinToString("|")
    assertFalse(dumpedPrefs.contains(newPasscode))
    assertFalse(dumpedPrefs.contains(newHash))
    assertFalse(dumpedPrefs.contains(newSalt))

    // Simulate app restart with a fresh PasscodeKeystoreVault instance
    val restartedVault = PasscodeKeystoreVault(context)
    val loaded = restartedVault.loadVerifier()
    assertNotNull(loaded)
    assertEquals(2, loaded!!.passcodeVersion)
    assertEquals(newSalt, loaded.saltHex)
    assertEquals(newHash, loaded.hashHex)

    assertTrue(
      DeveloperSecurityRepository.verifyPbkdf2Hash(
        candidatePasscode = newPasscode,
        saltHex = loaded.saltHex,
        expectedHashHex = loaded.hashHex,
        iterations = loaded.iterations
      )
    )
    assertFalse(
      DeveloperSecurityRepository.verifyPbkdf2Hash(
        candidatePasscode = "admin@2026",
        saltHex = loaded.saltHex,
        expectedHashHex = loaded.hashHex,
        iterations = loaded.iterations
      )
    )
  }
}
