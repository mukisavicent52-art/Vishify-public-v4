package com.example

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import com.example.data.model.Track
import com.example.player.PlaybackState
import com.example.ui.screens.FullPlayerScreen
import com.example.ui.theme.VishifyTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FullPlayerSeekBarTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val sampleTrack = Track(
        id = "track_1",
        title = "Kampala Nights",
        artistName = "Vishify Artist",
        genre = "Afrobeats",
        durationMs = 180_000L,
        audioUrl = "https://example.com/song.mp3"
    )

    @Test
    fun `full player displays clean layout order elapsed and remaining time and seeks`() {
        var seekedFraction: Int? = null
        val playbackState = PlaybackState(
            currentTrack = sampleTrack,
            queue = listOf(sampleTrack),
            currentIndex = 0,
            isPlaying = true,
            isPreparing = false,
            positionMs = 60_000L,
            durationMs = 180_000L,
            seekBarProgress = 333
        )

        composeRule.setContent {
            VishifyTheme {
                FullPlayerScreen(
                    playbackState = playbackState,
                    isLiked = false,
                    isDownloaded = false,
                    isGuestMode = false,
                    onDismiss = {},
                    onTogglePlayPause = {},
                    onNext = {},
                    onPrevious = {},
                    onSeekToFraction = { seekedFraction = it },
                    onToggleShuffle = {},
                    onCycleRepeat = {},
                    onToggleLike = {},
                    onAddToPlaylist = {},
                    onDownloadTrack = {},
                    onOpenTrackDetails = {},
                    onJumpToQueueIndex = {},
                    onRemoveFromQueue = {}
                )
            }
        }

        composeRule.onNodeWithTag("full_player_artwork").assertIsDisplayed()
        composeRule.onNodeWithText("Kampala Nights").assertIsDisplayed()
        composeRule.onNodeWithText("Vishify Artist").assertIsDisplayed()
        composeRule.onNodeWithText("Afrobeats • 3:00").assertIsDisplayed()
        composeRule.onNodeWithText("1:00").assertIsDisplayed()
        composeRule.onNodeWithText("-2:00").assertIsDisplayed()
        composeRule.onNodeWithTag("full_player_play_pause").assertIsDisplayed()
        composeRule.onNodeWithTag("full_player_like_button").assertIsDisplayed()
        composeRule.onNodeWithTag("full_player_bottom_nav").assertIsDisplayed()

        composeRule.onNodeWithTag("full_player_seekbar")
            .assertIsDisplayed()
            .performSemanticsAction(SemanticsActions.SetProgress) { action ->
                action(750f)
            }

        assertEquals(750, seekedFraction)
    }

    @Test
    fun `full screen lyrics syncs to playback position adjusts font size and closes back to player`() {
        val syncedLyrics = """
            [00:04.00] First line above
            [00:12.00] Active synchronized line
            [00:25.00] Upcoming line below
        """.trimIndent()
        val trackWithSyncedLyrics = sampleTrack.copy(lyrics = syncedLyrics)
        val playbackState = PlaybackState(
            currentTrack = trackWithSyncedLyrics,
            queue = listOf(trackWithSyncedLyrics),
            currentIndex = 0,
            isPlaying = true,
            isPreparing = false,
            positionMs = 15_000L,
            durationMs = 180_000L,
            seekBarProgress = 83
        )

        var selectedFontLevel = 1
        var selectedSimpleMode = false

        composeRule.setContent {
            VishifyTheme {
                FullPlayerScreen(
                    playbackState = playbackState,
                    isLiked = false,
                    isDownloaded = false,
                    isGuestMode = false,
                    onDismiss = {},
                    onTogglePlayPause = {},
                    onNext = {},
                    onPrevious = {},
                    onSeekToFraction = {},
                    onToggleShuffle = {},
                    onCycleRepeat = {},
                    onToggleLike = {},
                    onAddToPlaylist = {},
                    onDownloadTrack = {},
                    onOpenTrackDetails = {},
                    onJumpToQueueIndex = {},
                    onRemoveFromQueue = {},
                    onSetLyricsFontSizeLevel = { selectedFontLevel = it },
                    onSetLyricsSimpleMode = { selectedSimpleMode = it }
                )
            }
        }

        composeRule.onNodeWithTag("full_player_toggle_lyrics").performClick()
        composeRule.onNodeWithTag("full_screen_lyrics").assertIsDisplayed()
        composeRule.onNodeWithText("Synced Karaoke").assertIsDisplayed()
        composeRule.onNodeWithTag("full_lyrics_active_line").assertIsDisplayed()
        composeRule.onNodeWithText("Active synchronized line").assertIsDisplayed()
        composeRule.onNodeWithText("Upcoming line below").assertIsDisplayed()

        composeRule.onNodeWithTag("lyrics_font_increase").performClick()
        assertEquals(2, selectedFontLevel)

        composeRule.onNodeWithTag("lyrics_simple_mode_toggle").performClick()
        assertTrue(selectedSimpleMode)

        composeRule.onNodeWithTag("full_lyrics_close_button").performClick()
        composeRule.onNodeWithTag("full_player_screen").assertIsDisplayed()
    }

    @Test
    fun `full screen lyrics clearly indicates when synchronization is unavailable for static lyrics`() {
        val staticTrack = sampleTrack.copy(lyrics = "First static verse\nSecond static verse")
        val playbackState = PlaybackState(
            currentTrack = staticTrack,
            queue = listOf(staticTrack),
            currentIndex = 0,
            isPlaying = true,
            isPreparing = false,
            positionMs = 15_000L,
            durationMs = 180_000L
        )

        composeRule.setContent {
            VishifyTheme {
                FullPlayerScreen(
                    playbackState = playbackState,
                    isLiked = false,
                    isDownloaded = false,
                    isGuestMode = false,
                    onDismiss = {},
                    onTogglePlayPause = {},
                    onNext = {},
                    onPrevious = {},
                    onSeekToFraction = {},
                    onToggleShuffle = {},
                    onCycleRepeat = {},
                    onToggleLike = {},
                    onAddToPlaylist = {},
                    onDownloadTrack = {},
                    onOpenTrackDetails = {},
                    onJumpToQueueIndex = {},
                    onRemoveFromQueue = {}
                )
            }
        }

        composeRule.onNodeWithTag("full_player_toggle_lyrics").performClick()
        composeRule.onNodeWithTag("full_screen_lyrics").assertIsDisplayed()
        composeRule.onNodeWithText("Static Lyrics").assertIsDisplayed()
        composeRule.onNodeWithTag("lyrics_sync_unavailable_notice").assertIsDisplayed()
        composeRule.onNodeWithText("First static verse").assertIsDisplayed()
        composeRule.onNodeWithText("Second static verse").assertIsDisplayed()
    }
}
