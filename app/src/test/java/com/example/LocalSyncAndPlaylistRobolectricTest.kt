package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import com.example.data.model.FavoriteLocalTrack
import com.example.data.model.LocalSyncStatus
import com.example.data.model.Playlist
import com.example.data.model.Track
import com.example.data.model.TrackStatus
import com.example.data.model.UiState
import com.example.data.repository.StorageStats
import com.example.ui.screens.LibraryScreen
import com.example.ui.theme.VishifyTheme
import com.example.viewmodel.LocalSyncProgressState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LocalSyncAndPlaylistRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `library screen displays local sync tab toggles favorite and adds synced local track to playlist`() {
        val localTrack = FavoriteLocalTrack(
            id = "lfav_123456",
            userId = "user_a",
            trackId = "lfav_123456",
            title = "Nile Acoustic Demo",
            artistName = "Local Artist",
            album = "Studio Notes",
            genre = "Local Favorite",
            durationMs = 180_000L,
            fileName = "nile_acoustic.mp3",
            fileSizeBytes = 2_400_000L,
            audioFormat = "mp3",
            deviceName = "Pixel 9",
            contentFingerprint = "abc123",
            cloudAudioUrl = "https://firebasestorage.googleapis.com/v0/b/vishify-ug/o/nile.mp3",
            favorite = true,
            syncStatus = LocalSyncStatus.SYNCED.value
        )

        var toggledTrackId: String? = null
        var addedPlaylistTrackId: String? = null

        composeRule.setContent {
            VishifyTheme {
                LibraryScreen(
                    playlistsState = UiState.Success(
                        listOf(
                            Playlist(
                                id = "pl_1",
                                name = "Synced Mix",
                                trackIds = listOf("lfav_123456"),
                                ownerId = "user_a",
                                ownerName = "Listener"
                            )
                        )
                    ),
                    likedState = UiState.Success(emptyList()),
                    allCatalogueTracks = listOf(localTrack.toTrack()),
                    downloads = emptyList(),
                    uploadsState = UiState.Success(emptyList()),
                    storageStats = StorageStats(),
                    playingTrackId = null,
                    onCreatePlaylist = { _, _ -> },
                    onRenamePlaylist = { _, _ -> },
                    onDeletePlaylist = {},
                    onOpenPlaylist = {},
                    onPlayPlaylist = { _, _ -> },
                    onPlayTrack = { _, _ -> },
                    onToggleLike = {},
                    onAddToQueue = {},
                    onAddToPlaylist = { addedPlaylistTrackId = it.id },
                    onDownloadTrack = {},
                    onExportToPhone = {},
                    onCancelDownload = {},
                    onDeleteDownload = {},
                    onOpenTrackDetails = {},
                    onOpenUploadManagement = {},
                    onOpenUploadStudio = {},
                    currentUserId = "user_a",
                    favoriteLocalTracksState = UiState.Success(listOf(localTrack)),
                    localSyncProgress = LocalSyncProgressState(),
                    onToggleFavoriteLocalTrack = { toggledTrackId = it.effectiveId }
                )
            }
        }

        composeRule.onNodeWithText("Local Sync (1)").performScrollTo().assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("local_sync_pick_button").assertIsDisplayed()
        composeRule.onNodeWithTag("library_page_list_4").performScrollToNode(hasText("Nile Acoustic Demo"))
        composeRule.onNodeWithText("Nile Acoustic Demo").assertIsDisplayed()
        composeRule.onNodeWithText("Synced • Pixel 9").assertIsDisplayed()

        composeRule.onNodeWithTag("library_page_list_4").performScrollToNode(hasTestTag("local_sync_fav_lfav_123456"))
        composeRule.onNodeWithTag("local_sync_fav_lfav_123456").performClick()
        composeRule.onNodeWithTag("library_page_list_4").performScrollToNode(hasTestTag("local_sync_playlist_lfav_123456"))
        composeRule.onNodeWithTag("local_sync_playlist_lfav_123456").performClick()
        composeRule.waitForIdle()

        assertEquals("lfav_123456", toggledTrackId)
        assertEquals("lfav_123456", addedPlaylistTrackId)
    }

    @Test
    fun `library uploads tab shows approved playlist action and resubmit action for rejected track`() {
        val approvedUpload = Track(
            id = "up_approved",
            title = "Approved Hit",
            artistName = "Artist A",
            genre = "Afrobeat",
            audioUrl = "https://res.cloudinary.com/banurqu8/video/upload/v1/hit.mp3",
            uploaderId = "user_a",
            publicAccess = true,
            status = TrackStatus.APPROVED.value
        )
        val rejectedUpload = Track(
            id = "up_rejected",
            title = "Draft Take",
            artistName = "Artist A",
            genre = "Afrobeat",
            audioUrl = "https://res.cloudinary.com/banurqu8/video/upload/v1/draft.mp3",
            uploaderId = "user_a",
            publicAccess = false,
            status = TrackStatus.REJECTED.value
        )

        var playlistTrackId: String? = null
        var resubmittedTrackId: String? = null

        composeRule.setContent {
            VishifyTheme {
                LibraryScreen(
                    playlistsState = UiState.Success(emptyList()),
                    likedState = UiState.Success(emptyList()),
                    allCatalogueTracks = listOf(approvedUpload),
                    downloads = emptyList(),
                    uploadsState = UiState.Success(listOf(approvedUpload, rejectedUpload)),
                    storageStats = StorageStats(),
                    playingTrackId = null,
                    onCreatePlaylist = { _, _ -> },
                    onRenamePlaylist = { _, _ -> },
                    onDeletePlaylist = {},
                    onOpenPlaylist = {},
                    onPlayPlaylist = { _, _ -> },
                    onPlayTrack = { _, _ -> },
                    onToggleLike = {},
                    onAddToQueue = {},
                    onAddToPlaylist = { playlistTrackId = it.id },
                    onDownloadTrack = {},
                    onExportToPhone = {},
                    onCancelDownload = {},
                    onDeleteDownload = {},
                    onOpenTrackDetails = {},
                    onOpenUploadManagement = {},
                    onOpenUploadStudio = {},
                    currentUserId = "user_a",
                    onResubmitForApproval = { resubmittedTrackId = it.id }
                )
            }
        }

        composeRule.onNodeWithText("Uploads (2)").performScrollTo().assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("APPROVED • LIVE IN CATALOGUE").assertIsDisplayed()
        composeRule.onNodeWithTag("library_page_list_3").performScrollToNode(hasTestTag("upload_add_playlist_up_approved"))
        composeRule.onNodeWithTag("upload_add_playlist_up_approved").performClick()
        composeRule.onNodeWithTag("library_page_list_3").performScrollToNode(hasTestTag("upload_submit_approval_up_rejected"))
        composeRule.onNodeWithTag("upload_submit_approval_up_rejected").performClick()
        composeRule.waitForIdle()

        assertEquals("up_approved", playlistTrackId)
        assertEquals("up_rejected", resubmittedTrackId)
    }
}
