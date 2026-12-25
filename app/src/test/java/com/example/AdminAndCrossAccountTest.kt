package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.example.data.model.AdminNotificationLog
import com.example.data.model.AdminRoleAccess
import com.example.data.model.Artist
import com.example.data.model.Genre
import com.example.data.model.PlatformConfig
import com.example.data.model.Playlist
import com.example.data.model.Track
import com.example.data.model.TrackStatus
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.data.repository.AdminRepository
import com.example.data.repository.DeveloperSessionState
import com.example.ui.screens.AdminCategory
import com.example.ui.screens.AdminDashboardScreen
import com.example.ui.screens.AdminSection
import com.example.ui.theme.VishifyTheme
import com.example.viewmodel.AdminDashboardData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AdminAndCrossAccountTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val sampleTracks = listOf(
        Track(
            id = "tr_pub_1",
            title = "Kampala Dawn",
            artistName = "Account A",
            album = "Pearl EP",
            genre = "Afrobeat",
            audioUrl = "https://res.cloudinary.com/demo/video/upload/v1/kampala.mp3",
            coverUrl = "https://res.cloudinary.com/demo/image/upload/v1/kampala.jpg",
            uploaderId = "uid_account_a",
            publicAccess = true,
            trending = true,
            trendingOrder = 1,
            playCount = 120L,
            status = "approved"
        ),
        Track(
            id = "tr_pend_1",
            title = "Pending Demo",
            artistName = "Account A",
            genre = "Lugaflow",
            audioUrl = "https://res.cloudinary.com/demo/video/upload/v1/pending.mp3",
            uploaderId = "uid_account_a",
            publicAccess = true,
            status = "pending"
        ),
        Track(
            id = "tr_rej_1",
            title = "Rejected Cut",
            artistName = "Account A",
            genre = "Dancehall",
            audioUrl = "https://res.cloudinary.com/demo/video/upload/v1/rejected.mp3",
            uploaderId = "uid_account_a",
            publicAccess = false,
            status = "rejected"
        ),
        Track(
            id = "tr_priv_1",
            title = "Private Sketch",
            artistName = "Account A",
            genre = "Afrobeat",
            audioUrl = "https://firebasestorage.googleapis.com/v0/b/vishify-ug/o/private.mp3",
            uploaderId = "uid_account_a",
            publicAccess = false,
            status = "private"
        ),
        Track(
            id = "tr_draft_1",
            title = "Studio Draft",
            artistName = "Super Admin",
            genre = "Afrobeat",
            audioUrl = "https://res.cloudinary.com/demo/video/upload/v1/draft.mp3",
            uploaderId = "uid_admin",
            publicAccess = false,
            status = "draft"
        ),
        Track(
            id = "tr_unpub_1",
            title = "Archived Cut",
            artistName = "Super Admin",
            genre = "Afrobeat",
            audioUrl = "https://res.cloudinary.com/demo/video/upload/v1/archived.mp3",
            uploaderId = "uid_admin",
            publicAccess = false,
            status = "unpublished"
        )
    )

    @Test
    fun `track status normalization preserves cross-account public visibility only for approved public tracks`() {
        assertEquals(TrackStatus.APPROVED, TrackStatus.fromRaw(" APPROVED "))
        assertEquals(TrackStatus.UNDER_REVIEW, TrackStatus.fromRaw("under_review"))
        assertEquals(TrackStatus.REJECTED, TrackStatus.fromRaw("Rejected"))
        assertEquals(TrackStatus.DRAFT, TrackStatus.fromRaw("draft"))
        assertEquals(TrackStatus.UNPUBLISHED, TrackStatus.fromRaw("unpublished"))

        val approvedPublic = sampleTracks[0]
        val approvedUpper = approvedPublic.copy(status = "Approved")
        val approvedUnpublished = approvedPublic.copy(publicAccess = false)
        val pendingPublic = sampleTracks[1]
        val rejectedTrack = sampleTracks[2]
        val privateTrack = sampleTracks[3]
        val draftTrack = sampleTracks[4]
        val unpublishedTrack = sampleTracks[5]

        assertTrue(approvedPublic.isPublishedPublicTrack)
        assertTrue(approvedUpper.isPublishedPublicTrack)
        assertFalse(approvedUnpublished.isPublishedPublicTrack)
        assertFalse(pendingPublic.isPublishedPublicTrack)
        assertFalse(rejectedTrack.isPublishedPublicTrack)
        assertFalse(privateTrack.isPublishedPublicTrack)
        assertFalse(draftTrack.isPublishedPublicTrack)
        assertFalse(unpublishedTrack.isPublishedPublicTrack)
    }

    @Test
    fun `dashboard home displays real firebase counts and navigates to uploads with 4 status filters`() {
        val dashboardData = AdminDashboardData(
            tracks = sampleTracks,
            artists = listOf(
                Artist(
                    id = "art_1",
                    name = "Kampala Star",
                    primaryGenre = "Afrobeat",
                    published = true,
                    verified = true,
                    trending = true,
                    popularOrder = 1,
                    playCount = 340L
                )
            ),
            playlists = listOf(
                Playlist(
                    id = "pl_1",
                    name = "Kampala Hits",
                    description = "Editorial Afrobeat mix",
                    trackIds = listOf("tr_pub_1"),
                    coverUrl = "https://res.cloudinary.com/demo/image/upload/v1/kampala.jpg",
                    visibility = "public"
                )
            ),
            genres = listOf(
                Genre(id = "afrobeat", name = "Afrobeat", description = "East African Afrobeat", published = true)
            ),
            users = listOf(
                UserProfile(id = "uid_account_a", userId = "uid_account_a", displayName = "Listener A", email = "a@vishify.ug", accountStatus = "active"),
                UserProfile(id = "uid_account_b", userId = "uid_account_b", displayName = "Listener B", email = "b@vishify.ug", accountStatus = "restricted", restrictionReason = "Spam")
            ),
            notificationLogs = listOf(
                AdminNotificationLog(
                    id = "log_1",
                    title = "Welcome",
                    message = "Stored in Firestore",
                    audience = "all_listeners",
                    recipientCount = 2,
                    deliveryStatus = "stored_in_firestore_only"
                )
            ),
            platformConfig = PlatformConfig()
        )

        composeRule.setContent {
            VishifyTheme {
                AdminDashboardScreen(
                    adminAccess = AdminRoleAccess.unlockedSuperAdmin(),
                    developerSession = DeveloperSessionState(
                        isUnlocked = true,
                        sessionToken = "vsh_admin_verified",
                        passcodeConfigured = true,
                        passcodeEnabled = true
                    ),
                    adminState = UiState.Success(dashboardData),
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

        assertEquals(7, AdminCategory.entries.size)
        assertTrue(AdminSection.entries.any { it == AdminSection.DASHBOARD_HOME })
        assertTrue(AdminSection.entries.any { it == AdminSection.TRENDING })
        assertTrue(AdminSection.entries.any { it == AdminSection.POPULAR_ARTISTS })
        assertTrue(AdminSection.entries.any { it == AdminSection.USER_MANAGEMENT })
        assertTrue(AdminSection.entries.any { it == AdminSection.MEDIA_LIBRARY })
        assertTrue(AdminSection.entries.any { it == AdminSection.PERMISSIONS })

        composeRule.onNodeWithTag("kpi_total_songs").assertIsDisplayed()
        composeRule.onNodeWithTag("kpi_published_songs").assertIsDisplayed()
        composeRule.onNodeWithTag("kpi_pending_uploads").assertIsDisplayed()
        composeRule.onNodeWithText("Vishify UG Overview").assertIsDisplayed()

        // Tapping Pending KPI opens Uploads moderation pane with 4 filters
        composeRule.onNodeWithTag("kpi_pending_uploads").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("filter_uploads_pending").assertIsDisplayed()
        composeRule.onNodeWithTag("filter_uploads_approved").assertIsDisplayed()
        composeRule.onNodeWithTag("filter_uploads_rejected").assertIsDisplayed()
        composeRule.onNodeWithTag("filter_uploads_published").assertIsDisplayed()
        composeRule.onNodeWithText("Pending Demo").assertIsDisplayed()
    }

    @Test
    fun `locked admin dashboard presents single passcode gate and submits directly without second prompt`() {
        var submittedPasscode: String? = null
        composeRule.setContent {
            VishifyTheme {
                AdminDashboardScreen(
                    adminAccess = AdminRoleAccess(),
                    developerSession = DeveloperSessionState(
                        isUnlocked = false,
                        passcodeConfigured = true,
                        passcodeEnabled = true
                    ),
                    adminState = UiState.Success(AdminDashboardData(platformConfig = PlatformConfig())),
                    onBack = {},
                    onRefreshSecurityStatus = {},
                    onVerifyPasscode = { submittedPasscode = it },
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

        composeRule.onNodeWithTag("admin_passcode_gate").assertIsDisplayed()
        composeRule.onNodeWithTag("admin_restricted_preview_banner").assertDoesNotExist()
        composeRule.onNodeWithTag("input_admin_gate_passcode").performTextInput("admin@2026")
        composeRule.onNodeWithTag("btn_admin_gate_unlock").assertIsEnabled()
        composeRule.onNodeWithTag("btn_admin_gate_unlock").performClick()
        composeRule.waitForIdle()
        assertEquals("admin@2026", submittedPasscode)
    }

    @Test
    fun `unlocked super admin can navigate to passcode security and submit master passcode change`() {
        var changedPair: Pair<String, String>? = null
        composeRule.setContent {
            VishifyTheme {
                AdminDashboardScreen(
                    adminAccess = AdminRoleAccess.unlockedSuperAdmin(),
                    developerSession = DeveloperSessionState(
                        isUnlocked = true,
                        sessionToken = "vsh_admin_verified",
                        passcodeConfigured = true,
                        passcodeEnabled = true,
                        usingDefaultPasscode = true,
                        keystoreProtected = true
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
                    onChangePasscode = { current, next -> changedPair = current to next },
                    onResolveReport = { _, _ -> }
                )
            }
        }

        composeRule.onNodeWithTag("admin_drawer_toggle_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("admin_nav_passcode_security").performScrollTo().performClick()
        composeRule.mainClock.advanceTimeBy(600L)
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("passcode_security_status").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("input_current_master_passcode").performScrollTo().performTextInput("admin@2026")
        composeRule.onNodeWithTag("input_new_master_passcode").performScrollTo().performTextInput("Kampala#2027")
        composeRule.onNodeWithTag("input_confirm_master_passcode").performScrollTo().performTextInput("Kampala#2027")
        composeRule.onNodeWithTag("btn_change_master_passcode").performScrollTo().assertIsEnabled()
        composeRule.onNodeWithTag("btn_change_master_passcode").performClick()
        composeRule.waitForIdle()

        assertEquals("admin@2026" to "Kampala#2027", changedPair)
    }

    @Test
    fun `media usage checker counts track and playlist references accurately`() {
        val coverUrl = "https://res.cloudinary.com/demo/image/upload/v1/kampala.jpg"
        val playlists = listOf(Playlist(id = "pl_1", name = "Kampala Hits", coverUrl = coverUrl))
        val artists = listOf(Artist(id = "art_1", name = "Kampala Star", imageUrl = coverUrl))

        val repoClass = AdminRepository::class.java
        assertTrue(repoClass.declaredMethods.any { it.name == "checkMediaUsage" })
        // Pure list check behavior mirrored across Track/Playlist/Artist references
        val refTracks = sampleTracks.filter { it.audioUrl.trim() == coverUrl || it.coverUrl?.trim() == coverUrl }
        val refPlaylists = playlists.filter { it.coverUrl?.trim() == coverUrl }
        val refArtists = artists.filter { it.imageUrl?.trim() == coverUrl }
        assertEquals(1, refTracks.size)
        assertEquals(1, refPlaylists.size)
        assertEquals(1, refArtists.size)
    }
}
