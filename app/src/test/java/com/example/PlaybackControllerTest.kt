package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.VishifyDatabase
import com.example.data.model.Track
import com.example.player.PlaybackController
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PlaybackControllerTest {

    private lateinit var controller: PlaybackController

    private val sampleTracks = listOf(
        Track(id = "t1", title = "Song One", artistName = "Artist A", audioUrl = "https://example.com/1.mp3"),
        Track(id = "t2", title = "Song Two", artistName = "Artist B", audioUrl = "https://example.com/2.mp3"),
        Track(id = "t3", title = "Song Three", artistName = "Artist C", audioUrl = "https://example.com/3.mp3"),
        Track(id = "t4", title = "Song Four", artistName = "Artist D", audioUrl = "https://example.com/4.mp3")
    )

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dao = VishifyDatabase.getInstance(context).downloadDao()
        controller = PlaybackController.getInstance(context, dao)
        controller.stop()
        if (controller.state.value.shuffleEnabled) {
            controller.toggleShuffle()
        }
    }

    @After
    fun tearDown() {
        controller.stop()
        if (controller.state.value.shuffleEnabled) {
            controller.toggleShuffle()
        }
    }

    @Test
    fun `toggleShuffle randomizes active queue order while keeping current track playing and restores order on toggle off`() {
        controller.playTrack(sampleTracks[1], sampleTracks)
        assertEquals("t2", controller.state.value.currentTrack?.id)
        assertEquals(1, controller.state.value.currentIndex)
        assertEquals(listOf("t1", "t2", "t3", "t4"), controller.state.value.queue.map { it.id })

        controller.toggleShuffle()
        val shuffledState = controller.state.value
        assertTrue(shuffledState.shuffleEnabled)
        assertEquals("t2", shuffledState.currentTrack?.id)
        assertEquals("t2", shuffledState.queue[shuffledState.currentIndex].id)
        assertEquals(0, shuffledState.currentIndex)
        assertEquals(setOf("t1", "t2", "t3", "t4"), shuffledState.queue.map { it.id }.toSet())
        assertNotEquals(listOf("t1", "t2", "t3", "t4"), shuffledState.queue.map { it.id })

        controller.toggleShuffle()
        val restoredState = controller.state.value
        assertFalse(restoredState.shuffleEnabled)
        assertEquals(listOf("t1", "t2", "t3", "t4"), restoredState.queue.map { it.id })
        assertEquals(1, restoredState.currentIndex)
    }

    @Test
    fun `next and previous step sequentially through current playback list`() {
        controller.playTrack(sampleTracks[0], sampleTracks)
        assertEquals(0, controller.state.value.currentIndex)

        controller.next()
        assertEquals(1, controller.state.value.currentIndex)
        assertEquals("t2", controller.state.value.currentTrack?.id)

        controller.next()
        assertEquals(2, controller.state.value.currentIndex)
        assertEquals("t3", controller.state.value.currentTrack?.id)

        controller.previous()
        assertEquals(1, controller.state.value.currentIndex)
        assertEquals("t2", controller.state.value.currentTrack?.id)
    }

    @Test
    fun `selecting a new track immediately stops previous track without overlapping crossfade`() {
        controller.setCrossfadeDurationSec(5)
        controller.playTrack(sampleTracks[0], sampleTracks)
        assertEquals("t1", controller.state.value.currentTrack?.id)
        assertFalse(controller.state.value.isCrossfading)

        controller.playTrack(sampleTracks[2], sampleTracks)
        val stateAfterSwitch = controller.state.value
        assertEquals("t3", stateAfterSwitch.currentTrack?.id)
        assertEquals(2, stateAfterSwitch.currentIndex)
        assertEquals(0L, stateAfterSwitch.positionMs)
        assertFalse(stateAfterSwitch.isPlaying)
        assertFalse(stateAfterSwitch.isCrossfading)
    }
}
