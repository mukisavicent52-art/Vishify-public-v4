package com.example.player

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.Virtualizer
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.data.local.AudioCacheManager
import com.example.data.local.DownloadDao
import com.example.data.local.DownloadStatus
import com.example.data.model.EqualizerPreset
import com.example.data.model.Track
import com.example.data.model.UserSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.roundToInt

enum class RepeatMode {
    OFF,
    ALL,
    ONE
}

object SleepTimerPresets {
    val DEFAULT_MINUTES = listOf(15, 30, 45, 60)

    fun computeRemainingMs(endTimeMs: Long, nowMs: Long): Long =
        (endTimeMs - nowMs).coerceAtLeast(0L)

    fun formatCountdown(remainingMs: Long): String {
        val clamped = remainingMs.coerceAtLeast(0L)
        if (clamped <= 0L) return "0:00"
        val totalSec = (clamped + 999L) / 1000L
        val hours = totalSec / 3600L
        val mins = (totalSec % 3600L) / 60L
        val secs = totalSec % 60L
        return if (hours > 0L) {
            "%d:%02d:%02d".format(hours, mins, secs)
        } else {
            "%d:%02d".format(mins, secs)
        }
    }
}

data class PlaybackState(
    val currentTrack: Track? = null,
    val queue: List<Track> = emptyList(),
    val currentIndex: Int = -1,
    val isPlaying: Boolean = false,
    val isPreparing: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val seekBarProgress: Int = 0, // 0..1000 per blueprint spec
    val shuffleEnabled: Boolean = false,
    val repeatMode: RepeatMode = RepeatMode.OFF,
    val isPlayingOfflineFile: Boolean = false,
    val isPlayingCachedFile: Boolean = false,
    val isCrossfading: Boolean = false,
    val crossfadeDurationSec: Int = 3,
    val sleepTimerDurationMinutes: Int? = null,
    val sleepTimerRemainingMs: Long? = null,
    val playbackSpeed: Float = 1.0f,
    val errorMessage: String? = null
) {
    val isSleepTimerActive: Boolean
        get() = (sleepTimerRemainingMs ?: 0L) > 0L
}

data class EqualizerUiState(
    val enabled: Boolean = false,
    val preset: EqualizerPreset = EqualizerPreset.NORMAL,
    val bandGainsDb: List<Float> = EqualizerPreset.NORMAL.bandGainsDb,
    val bandLabels: List<String> = listOf("60 Hz", "230 Hz", "910 Hz", "3.6 kHz", "14 kHz"),
    val bassBoostStrength: Int = 0,
    val hardwareAttached: Boolean = false,
    val virtualizerStrength: Int = 0,
    val virtualizerSupported: Boolean = false
)

class PlaybackController private constructor(
    private val context: Context,
    private val downloadDao: DownloadDao,
    private val audioCacheManager: AudioCacheManager = AudioCacheManager.getInstance(context)
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    private val _state = MutableStateFlow(PlaybackState())
    val state: StateFlow<PlaybackState> = _state.asStateFlow()

    private val _equalizerState = MutableStateFlow(EqualizerUiState())
    val equalizerState: StateFlow<EqualizerUiState> = _equalizerState.asStateFlow()

    private val _trackStartedEvents = MutableSharedFlow<Track>(extraBufferCapacity = 8)
    val trackStartedEvents: SharedFlow<Track> = _trackStartedEvents.asSharedFlow()

    private val _sleepTimerEvents = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val sleepTimerEvents: SharedFlow<String> = _sleepTimerEvents.asSharedFlow()

    private val playerLock = Any()
    private val playbackSessionSeq = AtomicLong(0L)
    private var mediaPlayer: MediaPlayer? = null
    private var preparingPlayer: MediaPlayer? = null
    private var nextGaplessPlayer: MediaPlayer? = null
    private var nextGaplessTrack: Track? = null
    private var nextGaplessIndex: Int = -1
    private var nextGaplessPrepared: Boolean = false
    private var nextGaplessPrepareJob: Job? = null
    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null
    private var virtualizer: Virtualizer? = null
    private var prepareJob: Job? = null
    private var progressJob: Job? = null
    private var sleepTimerJob: Job? = null
    private var sleepTimerEndElapsedMs: Long = 0L
    private var originalQueue: List<Track> = emptyList()
    @Volatile
    private var isPlayerPrepared: Boolean = false
    @Volatile
    private var isPlayerErrored: Boolean = false
    @Volatile
    private var pauseRequestedDuringPrepare: Boolean = false
    private var currentSettings: UserSettings = UserSettings()
    private var focusRequest: AudioFocusRequest? = null

    private val focusChangeListener = AudioManager.OnAudioFocusChangeListener { change ->
        when (change) {
            AudioManager.AUDIOFOCUS_LOSS,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> pause()
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                val player = synchronized(playerLock) { mediaPlayer }
                if (player != null && isPlayerPrepared && !isPlayerErrored) {
                    runCatching { player.setVolume(0.35f, 0.35f) }
                }
            }
            AudioManager.AUDIOFOCUS_GAIN -> {
                val player = synchronized(playerLock) { mediaPlayer }
                if (player != null && isPlayerPrepared && !isPlayerErrored) {
                    runCatching { player.setVolume(1f, 1f) }
                }
            }
        }
    }

    fun updateSettings(settings: UserSettings) {
        currentSettings = settings
        val preset = EqualizerPreset.fromName(settings.equalizerPreset)
        _state.update { it.copy(crossfadeDurationSec = settings.crossfadeDurationSec) }
        _equalizerState.update { current ->
            current.copy(
                enabled = settings.equalizerEnabled,
                preset = preset,
                bandGainsDb = settings.equalizerBandGainsDb.takeIf { it.size == 5 } ?: preset.bandGainsDb,
                bassBoostStrength = settings.bassBoostStrength.coerceIn(0, 1000)
            )
        }
        applyAudioEffectsToActivePlayer()
    }

    fun playTrack(track: Track, newQueue: List<Track> = listOf(track)) {
        val baseQueue = if (newQueue.any { it.id == track.id }) newQueue else listOf(track) + newQueue
        originalQueue = baseQueue
        val activeQueue = if (_state.value.shuffleEnabled && baseQueue.size > 1) {
            listOf(track) + shuffledExceptCurrent(baseQueue, track)
        } else {
            baseQueue
        }
        val idx = activeQueue.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
        _state.update {
            it.copy(
                queue = activeQueue,
                currentIndex = idx,
                errorMessage = null
            )
        }
        startTrackInternal(track)
    }

    fun playQueue(tracks: List<Track>, shuffle: Boolean = false) {
        if (tracks.isEmpty()) return
        originalQueue = tracks
        val ordered = if (shuffle && tracks.size > 1) shuffledQueue(tracks) else tracks
        _state.update {
            it.copy(
                queue = ordered,
                currentIndex = 0,
                shuffleEnabled = shuffle,
                errorMessage = null
            )
        }
        startTrackInternal(ordered.first())
    }

    fun addToQueue(track: Track) {
        if (originalQueue.none { it.id == track.id }) {
            originalQueue = originalQueue + track
        }
        _state.update { current ->
            if (current.queue.isEmpty()) {
                current.copy(queue = listOf(track), currentIndex = 0)
            } else if (current.queue.any { it.id == track.id }) {
                current
            } else {
                current.copy(queue = current.queue + track)
            }
        }
        if (_state.value.currentTrack == null) {
            startTrackInternal(track)
        }
    }

    fun jumpToQueueIndex(index: Int) {
        val queue = _state.value.queue
        if (index !in queue.indices) return
        _state.update { it.copy(currentIndex = index, errorMessage = null) }
        startTrackInternal(queue[index])
    }

    fun removeFromQueue(index: Int) {
        val current = _state.value
        if (index !in current.queue.indices) return
        val removedTrack = current.queue[index]
        originalQueue = originalQueue.filterNot { it.id == removedTrack.id }
        val updated = current.queue.toMutableList().apply { removeAt(index) }
        if (updated.isEmpty()) {
            stop()
            return
        }
        if (index == current.currentIndex) {
            val nextIdx = index.coerceAtMost(updated.lastIndex)
            _state.update { it.copy(queue = updated, currentIndex = nextIdx) }
            startTrackInternal(updated[nextIdx])
        } else {
            val adjustedIdx = if (index < current.currentIndex) current.currentIndex - 1 else current.currentIndex
            _state.update { it.copy(queue = updated, currentIndex = adjustedIdx) }
        }
    }

    fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        val current = _state.value
        val queue = current.queue.toMutableList()
        if (fromIndex !in queue.indices || toIndex !in queue.indices || fromIndex == toIndex) return
        val moved = queue.removeAt(fromIndex)
        queue.add(toIndex, moved)
        val newCurrentIdx = when (current.currentIndex) {
            fromIndex -> toIndex
            in (toIndex until fromIndex) -> current.currentIndex + 1
            in (fromIndex + 1..toIndex) -> current.currentIndex - 1
            else -> current.currentIndex
        }.coerceIn(0, queue.lastIndex)
        _state.update { it.copy(queue = queue, currentIndex = newCurrentIdx) }
    }

    fun playNext(track: Track) {
        val current = _state.value
        if (current.queue.isEmpty() || current.currentTrack == null) {
            playTrack(track, listOf(track))
            return
        }
        val queue = current.queue.toMutableList()
        val insertIdx = (current.currentIndex + 1).coerceIn(0, queue.size)
        queue.add(insertIdx, track)
        _state.update { it.copy(queue = queue) }
    }

    fun clearQueue() {
        originalQueue = emptyList()
        stop()
    }

    /**
     * Synchronizes the playback queue order after a playlist drag-and-drop reorder or track addition
     * without stopping, restarting, or seeking the currently playing track.
     */
    fun updateQueueForReorderedPlaylist(reorderedTracks: List<Track>) {
        if (reorderedTracks.isEmpty()) return
        val current = _state.value
        val activeTrack = current.currentTrack ?: return
        val reorderedIds = reorderedTracks.map { it.id }.toSet()
        // Only update if the currently playing track belongs to the edited playlist queue
        if (activeTrack.id !in reorderedIds && current.queue.none { it.id in reorderedIds }) return

        originalQueue = reorderedTracks
        if (current.shuffleEnabled) {
            // Preserve active shuffled queue membership while adding any new items cleanly
            val activeIds = current.queue.map { it.id }.toSet()
            val addedTracks = reorderedTracks.filter { it.id !in activeIds }
            if (addedTracks.isNotEmpty()) {
                _state.update { st ->
                    val updatedQueue = (st.queue + addedTracks).distinctBy { it.id }
                    val newIdx = updatedQueue.indexOfFirst { it.id == activeTrack.id }
                        .takeIf { it >= 0 } ?: st.currentIndex
                    st.copy(queue = updatedQueue, currentIndex = newIdx)
                }
            }
            return
        }

        val updatedQueue = reorderedTracks.distinctBy { it.id }
        val newCurrentIdx = updatedQueue.indexOfFirst { it.id == activeTrack.id }
        if (newCurrentIdx < 0) return

        _state.update { st ->
            st.copy(
                queue = updatedQueue,
                currentIndex = newCurrentIdx
            )
        }
        val activePlayer = synchronized(playerLock) { mediaPlayer }
        if (activePlayer != null && isPlayerPrepared && !isPlayerErrored) {
            scheduleNextGaplessPreparation(activePlayer, playbackSessionSeq.get())
        }
    }

    fun togglePlayPause() {
        val player = synchronized(playerLock) { mediaPlayer }
        val current = _state.value
        if (current.isPreparing) {
            if (pauseRequestedDuringPrepare) resume() else pause()
            return
        }
        if (player == null || !isPlayerPrepared || isPlayerErrored) {
            current.currentTrack?.let { startTrackInternal(it) }
            return
        }
        val playing = runCatching { player.isPlaying }.getOrDefault(false)
        if (playing) {
            pause()
        } else {
            resume()
        }
    }

    fun pause() {
        progressJob?.cancel()
        progressJob = null
        if (_state.value.isPreparing) {
            pauseRequestedDuringPrepare = true
        }
        val player = synchronized(playerLock) { mediaPlayer }
        if (player != null && isPlayerPrepared && !isPlayerErrored) {
            runCatching {
                if (player.isPlaying) {
                    player.pause()
                }
            }
        }
        _state.update { it.copy(isPlaying = false) }
        updateServiceNotification()
    }

    fun resume() {
        if (_state.value.isPreparing) {
            pauseRequestedDuringPrepare = false
            return
        }
        val player = synchronized(playerLock) { mediaPlayer }
        if (player == null || !isPlayerPrepared || isPlayerErrored) {
            _state.value.currentTrack?.let { startTrackInternal(it) }
            return
        }
        if (!requestAudioFocus()) return
        val started = runCatching {
            player.start()
            true
        }.getOrDefault(false)
        if (started) {
            applyPlaybackSpeedToActivePlayer(player, _state.value.playbackSpeed)
            _state.update { it.copy(isPlaying = true, errorMessage = null) }
            startProgressPolling()
            ensureForegroundServiceRunning()
            updateServiceNotification()
        } else {
            stopAndReleaseAllPlayersInternal()
            _state.update { it.copy(isPlaying = false, errorMessage = "Unable to resume playback.") }
            updateServiceNotification()
        }
    }

    fun next(fromAutoCompletion: Boolean = false) {
        val current = _state.value
        val queue = current.queue
        if (queue.isEmpty()) return

        if (fromAutoCompletion && !currentSettings.autoplay && current.repeatMode == RepeatMode.OFF) {
            progressJob?.cancel()
            progressJob = null
            _state.update { it.copy(isPlaying = false, positionMs = 0L, seekBarProgress = 0) }
            updateServiceNotification()
            return
        }

        val nextIdx = when {
            current.currentIndex + 1 < queue.size -> current.currentIndex + 1
            current.repeatMode == RepeatMode.ALL -> 0
            else -> {
                if (fromAutoCompletion) {
                    progressJob?.cancel()
                    progressJob = null
                    _state.update { it.copy(isPlaying = false, positionMs = 0L, seekBarProgress = 0) }
                    updateServiceNotification()
                    return
                }
                0
            }
        }
        _state.update { it.copy(currentIndex = nextIdx, errorMessage = null) }
        startTrackInternal(queue[nextIdx])
    }

    fun previous() {
        val current = _state.value
        val queue = current.queue
        if (queue.isEmpty()) return
        if (current.positionMs > 3000L) {
            seekTo(0L)
            return
        }
        val prevIdx = if (current.currentIndex - 1 >= 0) {
            current.currentIndex - 1
        } else {
            queue.lastIndex
        }
        _state.update { it.copy(currentIndex = prevIdx, errorMessage = null) }
        startTrackInternal(queue[prevIdx])
    }

    fun seekToFraction(progress0To1000: Int) {
        val duration = _state.value.durationMs
        if (duration <= 0L) return
        val clamped = progress0To1000.coerceIn(0, 1000)
        val targetMs = (duration * clamped) / 1000L
        seekTo(targetMs)
    }

    fun seekTo(positionMs: Long) {
        val player = synchronized(playerLock) { mediaPlayer } ?: return
        if (!isPlayerPrepared || isPlayerErrored || _state.value.isPreparing) return
        val duration = _state.value.durationMs.takeIf { it > 0L }
            ?: runCatching { player.duration.toLong() }.getOrDefault(0L)
        if (duration <= 0L) return
        val clamped = positionMs.coerceIn(0L, duration)
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                player.seekTo(clamped, MediaPlayer.SEEK_CLOSEST)
            } else {
                player.seekTo(clamped.toInt())
            }
            val progress = ((clamped * 1000L) / duration).toInt().coerceIn(0, 1000)
            _state.update {
                it.copy(
                    positionMs = clamped,
                    durationMs = duration,
                    seekBarProgress = progress
                )
            }
            updateServiceNotification()
        }
    }

    fun toggleShuffle() {
        _state.update { current ->
            val enableShuffle = !current.shuffleEnabled
            val activeQueue = current.queue
            val playingTrack = current.currentTrack ?: activeQueue.getOrNull(current.currentIndex)

            if (enableShuffle) {
                if (originalQueue.isEmpty() && activeQueue.isNotEmpty()) {
                    originalQueue = activeQueue
                }
                if (activeQueue.size > 1 && playingTrack != null) {
                    val randomized = listOf(playingTrack) + shuffledExceptCurrent(activeQueue, playingTrack)
                    current.copy(
                        queue = randomized,
                        currentIndex = 0,
                        shuffleEnabled = true
                    )
                } else {
                    current.copy(shuffleEnabled = true)
                }
            } else {
                if (originalQueue.isNotEmpty() && activeQueue.isNotEmpty()) {
                    val activeIds = activeQueue.map { it.id }.toSet()
                    val restored = originalQueue.filter { it.id in activeIds }
                        .ifEmpty { activeQueue }
                    val restoredIdx = playingTrack?.let { target ->
                        restored.indexOfFirst { it.id == target.id }
                    }?.takeIf { it >= 0 } ?: 0
                    current.copy(
                        queue = restored,
                        currentIndex = restoredIdx,
                        shuffleEnabled = false
                    )
                } else {
                    current.copy(shuffleEnabled = false)
                }
            }
        }
    }

    private fun shuffledExceptCurrent(queue: List<Track>, current: Track): List<Track> {
        val remaining = queue.filter { it.id != current.id }
        if (remaining.size <= 1) return remaining
        val candidate = remaining.shuffled()
        return if (candidate == remaining) remaining.drop(1) + remaining.first() else candidate
    }

    private fun shuffledQueue(tracks: List<Track>): List<Track> {
        if (tracks.size <= 1) return tracks
        val candidate = tracks.shuffled()
        return if (candidate == tracks) tracks.drop(1) + tracks.first() else candidate
    }

    fun cycleRepeat() {
        val next = when (_state.value.repeatMode) {
            RepeatMode.OFF -> RepeatMode.ALL
            RepeatMode.ALL -> RepeatMode.ONE
            RepeatMode.ONE -> RepeatMode.OFF
        }
        val player = synchronized(playerLock) { mediaPlayer }
        if (player != null && !isPlayerErrored) {
            runCatching { player.isLooping = (next == RepeatMode.ONE) }
        }
        _state.update { it.copy(repeatMode = next) }
        if (next == RepeatMode.ONE) {
            releaseNextGaplessPlayerInternal()
        } else if (player != null && isPlayerPrepared && !isPlayerErrored) {
            scheduleNextGaplessPreparation(player, playbackSessionSeq.get())
        }
    }

    fun clearError() {
        _state.update { it.copy(errorMessage = null) }
    }

    fun setEqualizerEnabled(enabled: Boolean) {
        _equalizerState.update { it.copy(enabled = enabled) }
        applyAudioEffectsToActivePlayer()
    }

    fun selectEqualizerPreset(preset: EqualizerPreset) {
        _equalizerState.update {
            it.copy(
                enabled = preset != EqualizerPreset.NORMAL || it.enabled,
                preset = preset,
                bandGainsDb = preset.bandGainsDb,
                bassBoostStrength = preset.bassBoostStrength
            )
        }
        applyAudioEffectsToActivePlayer()
    }

    fun updateEqualizerBandGain(bandIndex: Int, gainDb: Float) {
        val currentGains = _equalizerState.value.bandGainsDb.toMutableList()
        if (bandIndex in 0 until 5) {
            while (currentGains.size < 5) currentGains.add(0f)
            currentGains[bandIndex] = gainDb.coerceIn(-12f, 12f)
            _equalizerState.update {
                it.copy(
                    enabled = true,
                    preset = EqualizerPreset.CUSTOM,
                    bandGainsDb = currentGains
                )
            }
            applyAudioEffectsToActivePlayer()
        }
    }

    fun updateBassBoostStrength(strength: Int) {
        _equalizerState.update {
            it.copy(
                enabled = true,
                preset = EqualizerPreset.CUSTOM,
                bassBoostStrength = strength.coerceIn(0, 1000)
            )
        }
        applyAudioEffectsToActivePlayer()
    }

    fun updateVirtualizerStrength(strength: Int) {
        _equalizerState.update {
            it.copy(
                enabled = true,
                virtualizerStrength = strength.coerceIn(0, 1000)
            )
        }
        applyAudioEffectsToActivePlayer()
    }

    fun setCrossfadeDurationSec(seconds: Int) {
        _state.update { it.copy(crossfadeDurationSec = seconds.coerceIn(0, 12)) }
    }

    fun setPlaybackSpeed(speed: Float) {
        val clamped = clampPlaybackSpeed(speed)
        _state.update { it.copy(playbackSpeed = clamped) }
        val player = synchronized(playerLock) { mediaPlayer }
        if (player != null &&
            isPlayerPrepared &&
            !isPlayerErrored &&
            !_state.value.isPreparing &&
            runCatching { player.isPlaying }.getOrDefault(false)
        ) {
            applyPlaybackSpeedToActivePlayer(player, clamped)
        }
    }

    private fun applyPlaybackSpeedToActivePlayer(player: MediaPlayer, speed: Float) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return
        val clamped = clampPlaybackSpeed(speed)
        runCatching {
            val currentParams = player.playbackParams
            if (kotlin.math.abs(currentParams.speed - clamped) > 0.01f) {
                player.playbackParams = currentParams.setSpeed(clamped)
            }
        }.onFailure { err ->
            Log.w("PlaybackController", "Unable to apply playback speed ${clamped}x", err)
        }
    }

    fun startSleepTimer(durationMinutes: Int) {
        if (durationMinutes <= 0) {
            cancelSleepTimer()
            return
        }
        val clampedMinutes = durationMinutes.coerceIn(1, 240)
        val totalMs = clampedMinutes * 60_000L
        launchSleepTimerCountdown(totalDurationMinutes = clampedMinutes, targetDurationMs = totalMs)
    }

    fun addSleepTimerMinutes(extraMinutes: Int) {
        if (extraMinutes <= 0) return
        val currentRemaining = _state.value.sleepTimerRemainingMs ?: 0L
        if (currentRemaining <= 0L) {
            startSleepTimer(extraMinutes)
            return
        }
        val newRemainingMs = (currentRemaining + extraMinutes * 60_000L).coerceAtMost(240L * 60_000L)
        val updatedTotalMinutes = ((newRemainingMs + 59_999L) / 60_000L).toInt().coerceAtLeast(1)
        launchSleepTimerCountdown(totalDurationMinutes = updatedTotalMinutes, targetDurationMs = newRemainingMs)
    }

    fun cancelSleepTimer() {
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        sleepTimerEndElapsedMs = 0L
        _state.update {
            it.copy(
                sleepTimerDurationMinutes = null,
                sleepTimerRemainingMs = null
            )
        }
    }

    private fun launchSleepTimerCountdown(totalDurationMinutes: Int, targetDurationMs: Long) {
        sleepTimerJob?.cancel()
        sleepTimerEndElapsedMs = SystemClock.elapsedRealtime() + targetDurationMs
        _state.update {
            it.copy(
                sleepTimerDurationMinutes = totalDurationMinutes,
                sleepTimerRemainingMs = targetDurationMs
            )
        }
        sleepTimerJob = scope.launch {
            while (isActive) {
                val remaining = SleepTimerPresets.computeRemainingMs(
                    endTimeMs = sleepTimerEndElapsedMs,
                    nowMs = SystemClock.elapsedRealtime()
                )
                if (remaining <= 0L) {
                    stopPlaybackFromSleepTimer()
                    break
                }
                _state.update { it.copy(sleepTimerRemainingMs = remaining) }
                delay(minOf(remaining, 1000L))
            }
        }
    }

    private suspend fun stopPlaybackFromSleepTimer() {
        sleepTimerJob = null
        sleepTimerEndElapsedMs = 0L
        val player = synchronized(playerLock) { mediaPlayer }
        val wasPlaying = isPlayerPrepared && !isPlayerErrored &&
            runCatching { player?.isPlaying == true }.getOrDefault(false)

        if (wasPlaying && player != null) {
            for (step in 8 downTo 1) {
                if (player !== synchronized(playerLock) { mediaPlayer } || isPlayerErrored) break
                val vol = step / 10f
                runCatching { player.setVolume(vol, vol) }
                delay(45L)
            }
        }

        progressJob?.cancel()
        progressJob = null
        prepareJob?.cancel()
        prepareJob = null
        val stalePreparing = synchronized(playerLock) {
            val p = preparingPlayer
            preparingPlayer = null
            p
        }
        stalePreparing?.let { safelyStopAndReleaseSinglePlayer(it) }
        val activePlayer = synchronized(playerLock) { mediaPlayer }
        if (activePlayer != null && isPlayerPrepared && !isPlayerErrored) {
            runCatching {
                if (activePlayer.isPlaying) {
                    activePlayer.pause()
                }
                activePlayer.setVolume(1f, 1f)
            }
        }
        abandonAudioFocus()
        _state.update {
            it.copy(
                isPlaying = false,
                isPreparing = false,
                isCrossfading = false,
                sleepTimerDurationMinutes = null,
                sleepTimerRemainingMs = null
            )
        }
        runCatching { context.stopService(Intent(context, PlaybackService::class.java)) }
        _sleepTimerEvents.tryEmit("Sleep timer ended — playback stopped")
    }

    fun stop() {
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        sleepTimerEndElapsedMs = 0L
        originalQueue = emptyList()
        stopAndReleaseAllPlayersInternal()
        abandonAudioFocus()
        _state.value = PlaybackState(
            shuffleEnabled = _state.value.shuffleEnabled,
            repeatMode = _state.value.repeatMode,
            crossfadeDurationSec = _state.value.crossfadeDurationSec,
            playbackSpeed = _state.value.playbackSpeed
        )
        runCatching { context.stopService(Intent(context, PlaybackService::class.java)) }
    }

    private fun releaseAudioEffects() {
        runCatching { equalizer?.release() }
        equalizer = null
        runCatching { bassBoost?.release() }
        bassBoost = null
        runCatching { virtualizer?.release() }
        virtualizer = null
        _equalizerState.update { it.copy(hardwareAttached = false, virtualizerSupported = false) }
    }

    private fun safelyStopAndReleaseSinglePlayer(player: MediaPlayer) {
        runCatching {
            player.setOnPreparedListener(null)
            player.setOnCompletionListener(null)
            player.setOnErrorListener(null)
            if (player.isPlaying) {
                player.pause()
            }
            player.stop()
        }
        runCatching { player.reset() }
        runCatching { player.release() }
    }

    private fun releaseNextGaplessPlayerInternal() {
        nextGaplessPrepareJob?.cancel()
        nextGaplessPrepareJob = null
        val staleNext = synchronized(playerLock) {
            runCatching { mediaPlayer?.setNextMediaPlayer(null) }
            val nextP = nextGaplessPlayer
            nextGaplessPlayer = null
            nextGaplessTrack = null
            nextGaplessIndex = -1
            nextGaplessPrepared = false
            nextP
        }
        staleNext?.let { safelyStopAndReleaseSinglePlayer(it) }
    }

    private fun stopAndReleaseAllPlayersInternal() {
        playbackSessionSeq.incrementAndGet()
        prepareJob?.cancel()
        prepareJob = null
        nextGaplessPrepareJob?.cancel()
        nextGaplessPrepareJob = null
        progressJob?.cancel()
        progressJob = null
        releaseAudioEffects()

        val playersToRelease = synchronized(playerLock) {
            isPlayerPrepared = false
            isPlayerErrored = false
            pauseRequestedDuringPrepare = false
            runCatching { mediaPlayer?.setNextMediaPlayer(null) }
            val list = listOfNotNull(mediaPlayer, preparingPlayer, nextGaplessPlayer).distinct()
            mediaPlayer = null
            preparingPlayer = null
            nextGaplessPlayer = null
            nextGaplessTrack = null
            nextGaplessIndex = -1
            nextGaplessPrepared = false
            list
        }
        playersToRelease.forEach { safelyStopAndReleaseSinglePlayer(it) }
    }

    private fun attachAudioEffects(audioSessionId: Int) {
        releaseAudioEffects()
        if (audioSessionId == AudioManager.ERROR || audioSessionId <= 0) return

        var attachedAny = false
        runCatching {
            val eq = Equalizer(0, audioSessionId)
            equalizer = eq
            attachedAny = true
            val bandsCount = eq.numberOfBands.toInt().coerceAtLeast(1)
            val labels = List(5) { idx ->
                val hwBand = ((idx.toFloat() / 4f) * (bandsCount - 1)).roundToInt().coerceIn(0, bandsCount - 1).toShort()
                val hz = eq.getCenterFreq(hwBand) / 1000
                if (hz >= 1000) "${"%.1f".format(hz / 1000f)} kHz" else "$hz Hz"
            }
            _equalizerState.update { it.copy(bandLabels = labels) }
        }

        runCatching {
            val bb = BassBoost(0, audioSessionId)
            bassBoost = bb
            attachedAny = true
        }

        var virtSupported = false
        runCatching {
            val vz = Virtualizer(0, audioSessionId)
            virtualizer = vz
            virtSupported = vz.strengthSupported
            attachedAny = true
        }

        _equalizerState.update {
            it.copy(hardwareAttached = attachedAny, virtualizerSupported = virtSupported)
        }
        applyAudioEffectsToActivePlayer()
    }

    private fun applyAudioEffectsToActivePlayer() {
        val eqUi = _equalizerState.value
        val eq = equalizer
        if (eq != null) {
            runCatching {
                eq.enabled = eqUi.enabled
                if (eqUi.enabled) {
                    val range = eq.bandLevelRange
                    val minMb = range[0].toInt()
                    val maxMb = range[1].toInt()
                    val hwBands = eq.numberOfBands.toInt().coerceAtLeast(1)
                    val gains = eqUi.bandGainsDb
                    for (b in 0 until hwBands) {
                        val logicalPos = if (hwBands == 1) 0f else (b.toFloat() / (hwBands - 1)) * 4f
                        val lo = logicalPos.toInt().coerceIn(0, 4)
                        val hi = (lo + 1).coerceIn(0, 4)
                        val frac = logicalPos - lo
                        val interpDb = (gains.getOrElse(lo) { 0f } * (1f - frac)) +
                            (gains.getOrElse(hi) { 0f } * frac)
                        val targetMb = (interpDb * 100f).roundToInt().coerceIn(minMb, maxMb)
                        eq.setBandLevel(b.toShort(), targetMb.toShort())
                    }
                }
            }
        }

        val bb = bassBoost
        if (bb != null) {
            runCatching {
                val shouldBoost = eqUi.enabled && eqUi.bassBoostStrength > 0
                bb.enabled = shouldBoost
                if (bb.strengthSupported && shouldBoost) {
                    bb.setStrength(eqUi.bassBoostStrength.coerceIn(0, 1000).toShort())
                }
            }
        }

        val vz = virtualizer
        if (vz != null) {
            runCatching {
                val shouldVirt = eqUi.enabled && eqUi.virtualizerStrength > 0
                vz.enabled = shouldVirt
                if (vz.strengthSupported && shouldVirt) {
                    vz.setStrength(eqUi.virtualizerStrength.coerceIn(0, 1000).toShort())
                }
            }
        }
    }

    private fun startTrackInternal(track: Track) {
        // Immediately stop and release any previous playing or preparing track so two songs can never play at once.
        stopAndReleaseAllPlayersInternal()
        val sessionId = playbackSessionSeq.get()
        val crossfadeSec = currentSettings.crossfadeDurationSec.coerceIn(0, 12)

        _state.update {
            it.copy(
                currentTrack = track,
                isPlaying = false,
                isPreparing = true,
                positionMs = 0L,
                durationMs = track.durationMs,
                seekBarProgress = 0,
                isCrossfading = false,
                crossfadeDurationSec = crossfadeSec,
                errorMessage = null
            )
        }

        prepareJob = scope.launch {
            fun isStaleSession(): Boolean = !isActive || sessionId != playbackSessionSeq.get()

            val localEntity = runCatching { downloadDao.getDownloadById(track.id) }.getOrNull()
            val localFile = localEntity
                ?.takeIf { it.status == DownloadStatus.COMPLETED.name }
                ?.let { File(it.localFilePath) }
                ?.takeIf { it.exists() && it.length() > 0L }

            val cachedFile = if (localFile == null) {
                audioCacheManager.getCachedAudioFile(track.id)
            } else {
                null
            }

            if (isStaleSession()) return@launch

            val isRemote = localFile == null &&
                cachedFile == null &&
                (track.audioUrl.startsWith("http://") || track.audioUrl.startsWith("https://"))

            if (isRemote && currentSettings.wifiOnly && !isOnWifi()) {
                _state.update {
                    it.copy(
                        isPreparing = false,
                        isPlaying = false,
                        isPlayingOfflineFile = false,
                        isPlayingCachedFile = false,
                        errorMessage = "Wi-Fi only streaming is enabled in Profile Settings."
                    )
                }
                return@launch
            }

            val src = track.audioUrl.trim()
            if (localFile == null && cachedFile == null && src.isBlank()) {
                _state.update {
                    it.copy(
                        isPreparing = false,
                        isPlaying = false,
                        isPlayingOfflineFile = false,
                        isPlayingCachedFile = false,
                        errorMessage = "Audio source is unavailable for this track."
                    )
                }
                return@launch
            }

            if (localFile == null && cachedFile == null) {
                when {
                    src.startsWith("file://") || src.startsWith("/") -> {
                        val targetFile = if (src.startsWith("file://")) {
                            Uri.parse(src).path?.let(::File)
                        } else {
                            File(src)
                        }
                        if (targetFile == null || !targetFile.exists() || !targetFile.canRead() || targetFile.length() <= 0L) {
                            Log.w("PlaybackController", "Local audio file missing on device: $src")
                            _state.update {
                                it.copy(
                                    isPreparing = false,
                                    isPlaying = false,
                                    isPlayingOfflineFile = false,
                                    isPlayingCachedFile = false,
                                    errorMessage = "Audio file for \"${track.title}\" is not on this device."
                                )
                            }
                            return@launch
                        }
                    }
                    src.startsWith("content://") -> {
                        val canOpen = runCatching {
                            context.contentResolver.openAssetFileDescriptor(Uri.parse(src), "r")?.use { true } ?: false
                        }.getOrDefault(false)
                        if (!canOpen) {
                            Log.w("PlaybackController", "Content audio URI inaccessible: $src")
                            _state.update {
                                it.copy(
                                    isPreparing = false,
                                    isPlaying = false,
                                    isPlayingOfflineFile = false,
                                    isPlayingCachedFile = false,
                                    errorMessage = "Audio file for \"${track.title}\" is unavailable."
                                )
                            }
                            return@launch
                        }
                    }
                }
            }

            if (isStaleSession()) return@launch

            if (!requestAudioFocus()) {
                if (!isStaleSession()) {
                    _state.update {
                        it.copy(
                            isPreparing = false,
                            isPlaying = false,
                            errorMessage = "Audio focus unavailable."
                        )
                    }
                }
                return@launch
            }

            if (isStaleSession()) return@launch

            val player = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                isLooping = (_state.value.repeatMode == RepeatMode.ONE)
            }

            val registered = synchronized(playerLock) {
                if (sessionId != playbackSessionSeq.get()) {
                    false
                } else {
                    mediaPlayer?.let { safelyStopAndReleaseSinglePlayer(it) }
                    mediaPlayer = null
                    preparingPlayer?.let { safelyStopAndReleaseSinglePlayer(it) }
                    preparingPlayer = player
                    isPlayerPrepared = false
                    isPlayerErrored = false
                    true
                }
            }
            if (!registered) {
                safelyStopAndReleaseSinglePlayer(player)
                return@launch
            }

            player.setOnPreparedListener { mp ->
                val isPausedBeforeReady: Boolean
                val canActivate = synchronized(playerLock) {
                    if (sessionId != playbackSessionSeq.get() || mp !== preparingPlayer || isPlayerErrored) {
                        if (preparingPlayer === mp) preparingPlayer = null
                        isPausedBeforeReady = false
                        false
                    } else {
                        mediaPlayer?.takeIf { it !== mp }?.let { safelyStopAndReleaseSinglePlayer(it) }
                        preparingPlayer = null
                        mediaPlayer = mp
                        isPlayerPrepared = true
                        isPausedBeforeReady = pauseRequestedDuringPrepare
                        true
                    }
                }
                if (!canActivate) {
                    safelyStopAndReleaseSinglePlayer(mp)
                    return@setOnPreparedListener
                }

                val dur = runCatching { mp.duration.toLong() }.getOrDefault(0L)
                    .takeIf { it > 0L } ?: track.durationMs
                attachAudioEffects(runCatching { mp.audioSessionId }.getOrDefault(AudioManager.ERROR))

                if (isPausedBeforeReady) {
                    _state.update {
                        it.copy(
                            isPreparing = false,
                            isPlaying = false,
                            durationMs = dur,
                            isPlayingOfflineFile = localFile != null,
                            isPlayingCachedFile = cachedFile != null,
                            errorMessage = null
                        )
                    }
                    updateServiceNotification()
                    return@setOnPreparedListener
                }

                runCatching { mp.start() }.onFailure { err ->
                    Log.e("PlaybackController", "MediaPlayer start failed after prepare", err)
                    stopAndReleaseAllPlayersInternal()
                    _state.update {
                        it.copy(
                            isPreparing = false,
                            isPlaying = false,
                            errorMessage = "Unable to start audio playback."
                        )
                    }
                    return@setOnPreparedListener
                }
                applyPlaybackSpeedToActivePlayer(mp, _state.value.playbackSpeed)

                _state.update {
                    it.copy(
                        isPreparing = false,
                        isPlaying = true,
                        durationMs = dur,
                        isPlayingOfflineFile = localFile != null,
                        isPlayingCachedFile = cachedFile != null,
                        errorMessage = null
                    )
                }
                _trackStartedEvents.tryEmit(track)
                startProgressPolling()
                ensureForegroundServiceRunning()
                updateServiceNotification()
                scheduleNextGaplessPreparation(mp, sessionId)
            }

            player.setOnCompletionListener { mp ->
                val gaplessPromotion = synchronized(playerLock) {
                    if (sessionId != playbackSessionSeq.get() || mp !== mediaPlayer) {
                        null
                    } else {
                        val candidateNext = nextGaplessPlayer
                        val candidateTrack = nextGaplessTrack
                        val candidateIdx = nextGaplessIndex
                        if (candidateNext != null && nextGaplessPrepared && candidateTrack != null && candidateIdx >= 0) {
                            nextGaplessPlayer = null
                            nextGaplessTrack = null
                            nextGaplessIndex = -1
                            nextGaplessPrepared = false
                            mediaPlayer = candidateNext
                            isPlayerPrepared = true
                            isPlayerErrored = false
                            Triple(candidateNext, candidateTrack, candidateIdx)
                        } else {
                            null
                        }
                    }
                }
                if (gaplessPromotion != null) {
                    safelyStopAndReleaseSinglePlayer(mp)
                    val (promotedPlayer, promotedTrack, promotedIdx) = gaplessPromotion
                    val dur = runCatching { promotedPlayer.duration.toLong() }.getOrDefault(0L)
                        .takeIf { it > 0L } ?: promotedTrack.durationMs
                    attachGaplessPlayerListeners(promotedPlayer, promotedTrack, sessionId)
                    attachAudioEffects(runCatching { promotedPlayer.audioSessionId }.getOrDefault(AudioManager.ERROR))
                    applyPlaybackSpeedToActivePlayer(promotedPlayer, _state.value.playbackSpeed)
                    _state.update {
                        it.copy(
                            currentTrack = promotedTrack,
                            currentIndex = promotedIdx,
                            isPreparing = false,
                            isPlaying = runCatching { promotedPlayer.isPlaying }.getOrDefault(true),
                            positionMs = 0L,
                            durationMs = dur,
                            seekBarProgress = 0,
                            errorMessage = null
                        )
                    }
                    _trackStartedEvents.tryEmit(promotedTrack)
                    startProgressPolling()
                    updateServiceNotification()
                    scheduleNextGaplessPreparation(promotedPlayer, sessionId)
                    return@setOnCompletionListener
                }

                val isActiveTrack = synchronized(playerLock) {
                    sessionId == playbackSessionSeq.get() && mp === mediaPlayer
                }
                if (!isActiveTrack) return@setOnCompletionListener
                if (_state.value.repeatMode != RepeatMode.ONE) {
                    next(fromAutoCompletion = true)
                }
            }

            player.setOnErrorListener { mp, what, extra ->
                Log.e("PlaybackController", "MediaPlayer error what=$what extra=$extra")
                if (cachedFile != null) {
                    audioCacheManager.evictTrack(track.id)
                }
                val isActiveSession = synchronized(playerLock) {
                    sessionId == playbackSessionSeq.get() && (mp === mediaPlayer || mp === preparingPlayer)
                }
                if (isActiveSession) {
                    stopAndReleaseAllPlayersInternal()
                    _state.update {
                        it.copy(
                            isPreparing = false,
                            isPlaying = false,
                            isPlayingCachedFile = false,
                            errorMessage = "Unable to stream this audio source right now."
                        )
                    }
                    updateServiceNotification()
                } else {
                    safelyStopAndReleaseSinglePlayer(mp)
                }
                true
            }

            try {
                when {
                    localFile != null -> player.setDataSource(localFile.absolutePath)
                    cachedFile != null -> player.setDataSource(cachedFile.absolutePath)
                    else -> {
                        val audioSrc = track.audioUrl.trim()
                        when {
                            audioSrc.startsWith("http://") || audioSrc.startsWith("https://") -> {
                                player.setDataSource(audioSrc)
                                audioCacheManager.cacheRemoteAudioAsync(track.id, audioSrc)
                            }
                            audioSrc.startsWith("file://") -> {
                                val filePath = Uri.parse(audioSrc).path ?: throw IllegalStateException("Invalid local audio path")
                                player.setDataSource(filePath)
                            }
                            audioSrc.startsWith("content://") -> player.setDataSource(context, Uri.parse(audioSrc))
                            else -> player.setDataSource(audioSrc)
                        }
                    }
                }
                val stillValid = synchronized(playerLock) {
                    sessionId == playbackSessionSeq.get() && preparingPlayer === player
                }
                if (!stillValid) {
                    safelyStopAndReleaseSinglePlayer(player)
                    return@launch
                }
                player.prepareAsync()
            } catch (e: Exception) {
                Log.w("PlaybackController", "Failed to prepare audio: ${e.message}")
                if (cachedFile != null) {
                    audioCacheManager.evictTrack(track.id)
                }
                val isCurrentSession = synchronized(playerLock) {
                    sessionId == playbackSessionSeq.get() && (preparingPlayer === player || mediaPlayer === player)
                }
                if (isCurrentSession) {
                    stopAndReleaseAllPlayersInternal()
                    _state.update {
                        it.copy(
                            isPreparing = false,
                            isPlaying = false,
                            isPlayingCachedFile = false,
                            errorMessage = e.localizedMessage ?: "Failed to load audio track."
                        )
                    }
                } else {
                    safelyStopAndReleaseSinglePlayer(player)
                }
            }
        }
    }

    private fun scheduleNextGaplessPreparation(currentMp: MediaPlayer, sessionId: Long) {
        nextGaplessPrepareJob?.cancel()
        if (!currentSettings.gaplessPlayback ||
            _state.value.crossfadeDurationSec > 0 ||
            _state.value.repeatMode == RepeatMode.ONE
        ) {
            return
        }
        val current = _state.value
        val queue = current.queue
        if (queue.size <= 1) return
        val nextIdx = when {
            current.currentIndex + 1 < queue.size -> current.currentIndex + 1
            current.repeatMode == RepeatMode.ALL -> 0
            else -> return
        }
        val nextTrack = queue.getOrNull(nextIdx) ?: return
        if (nextTrack.id == current.currentTrack?.id) return

        nextGaplessPrepareJob = scope.launch {
            val localEntity = runCatching { downloadDao.getDownloadById(nextTrack.id) }.getOrNull()
            val localFile = localEntity
                ?.takeIf { it.status == DownloadStatus.COMPLETED.name }
                ?.let { File(it.localFilePath) }
                ?.takeIf { it.exists() && it.length() > 0L }
            val cachedFile = localFile ?: audioCacheManager.getCachedAudioFile(nextTrack.id)
            if (cachedFile == null || !isActive || sessionId != playbackSessionSeq.get()) return@launch

            val nextPlayer = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
            }
            val registered = synchronized(playerLock) {
                if (sessionId != playbackSessionSeq.get() || mediaPlayer !== currentMp) {
                    false
                } else {
                    nextGaplessPlayer?.let { safelyStopAndReleaseSinglePlayer(it) }
                    nextGaplessPlayer = nextPlayer
                    nextGaplessTrack = nextTrack
                    nextGaplessIndex = nextIdx
                    nextGaplessPrepared = false
                    true
                }
            }
            if (!registered) {
                safelyStopAndReleaseSinglePlayer(nextPlayer)
                return@launch
            }
            nextPlayer.setOnPreparedListener { mp ->
                val attached = synchronized(playerLock) {
                    if (sessionId != playbackSessionSeq.get() ||
                        mediaPlayer !== currentMp ||
                        nextGaplessPlayer !== mp
                    ) {
                        false
                    } else {
                        runCatching {
                            currentMp.setNextMediaPlayer(mp)
                            nextGaplessPrepared = true
                            true
                        }.getOrDefault(false)
                    }
                }
                if (!attached) {
                    synchronized(playerLock) {
                        if (nextGaplessPlayer === mp) {
                            nextGaplessPlayer = null
                            nextGaplessTrack = null
                            nextGaplessIndex = -1
                            nextGaplessPrepared = false
                        }
                    }
                    safelyStopAndReleaseSinglePlayer(mp)
                }
            }
            nextPlayer.setOnErrorListener { mp, _, _ ->
                synchronized(playerLock) {
                    if (nextGaplessPlayer === mp) {
                        runCatching { mediaPlayer?.setNextMediaPlayer(null) }
                        nextGaplessPlayer = null
                        nextGaplessTrack = null
                        nextGaplessIndex = -1
                        nextGaplessPrepared = false
                    }
                }
                safelyStopAndReleaseSinglePlayer(mp)
                true
            }
            runCatching {
                nextPlayer.setDataSource(cachedFile.absolutePath)
                nextPlayer.prepareAsync()
            }.onFailure {
                synchronized(playerLock) {
                    if (nextGaplessPlayer === nextPlayer) {
                        nextGaplessPlayer = null
                        nextGaplessTrack = null
                        nextGaplessIndex = -1
                        nextGaplessPrepared = false
                    }
                }
                safelyStopAndReleaseSinglePlayer(nextPlayer)
            }
        }
    }

    private fun attachGaplessPlayerListeners(
        mp: MediaPlayer,
        track: Track,
        sessionId: Long
    ) {
        mp.setOnCompletionListener { finishedMp ->
            val gaplessPromotion = synchronized(playerLock) {
                if (sessionId != playbackSessionSeq.get() || finishedMp !== mediaPlayer) {
                    null
                } else {
                    val candidateNext = nextGaplessPlayer
                    val candidateTrack = nextGaplessTrack
                    val candidateIdx = nextGaplessIndex
                    if (candidateNext != null && nextGaplessPrepared && candidateTrack != null && candidateIdx >= 0) {
                        nextGaplessPlayer = null
                        nextGaplessTrack = null
                        nextGaplessIndex = -1
                        nextGaplessPrepared = false
                        mediaPlayer = candidateNext
                        isPlayerPrepared = true
                        isPlayerErrored = false
                        Triple(candidateNext, candidateTrack, candidateIdx)
                    } else {
                        null
                    }
                }
            }
            if (gaplessPromotion != null) {
                safelyStopAndReleaseSinglePlayer(finishedMp)
                val (promotedPlayer, promotedTrack, promotedIdx) = gaplessPromotion
                val dur = runCatching { promotedPlayer.duration.toLong() }.getOrDefault(0L)
                    .takeIf { it > 0L } ?: promotedTrack.durationMs
                attachGaplessPlayerListeners(promotedPlayer, promotedTrack, sessionId)
                attachAudioEffects(runCatching { promotedPlayer.audioSessionId }.getOrDefault(AudioManager.ERROR))
                applyPlaybackSpeedToActivePlayer(promotedPlayer, _state.value.playbackSpeed)
                _state.update {
                    it.copy(
                        currentTrack = promotedTrack,
                        currentIndex = promotedIdx,
                        isPreparing = false,
                        isPlaying = runCatching { promotedPlayer.isPlaying }.getOrDefault(true),
                        positionMs = 0L,
                        durationMs = dur,
                        seekBarProgress = 0,
                        errorMessage = null
                    )
                }
                _trackStartedEvents.tryEmit(promotedTrack)
                startProgressPolling()
                updateServiceNotification()
                scheduleNextGaplessPreparation(promotedPlayer, sessionId)
                return@setOnCompletionListener
            }
            val isActiveTrack = synchronized(playerLock) {
                sessionId == playbackSessionSeq.get() && finishedMp === mediaPlayer
            }
            if (isActiveTrack && _state.value.repeatMode != RepeatMode.ONE) {
                next(fromAutoCompletion = true)
            }
        }
        mp.setOnErrorListener { erroredMp, what, extra ->
            Log.e("PlaybackController", "Gapless MediaPlayer error what=$what extra=$extra")
            val isActiveSession = synchronized(playerLock) {
                sessionId == playbackSessionSeq.get() && erroredMp === mediaPlayer
            }
            if (isActiveSession) {
                stopAndReleaseAllPlayersInternal()
                _state.update {
                    it.copy(
                        isPreparing = false,
                        isPlaying = false,
                        errorMessage = "Playback stopped due to an audio error on \"${track.title}\"."
                    )
                }
                updateServiceNotification()
            } else {
                safelyStopAndReleaseSinglePlayer(erroredMp)
            }
            true
        }
    }

    private fun startProgressPolling() {
        progressJob?.cancel()
        val sessionId = playbackSessionSeq.get()
        progressJob = scope.launch {
            while (isActive && sessionId == playbackSessionSeq.get()) {
                val player = synchronized(playerLock) { mediaPlayer }
                val currentState = _state.value
                if (player == null || !isPlayerPrepared || isPlayerErrored || currentState.isPreparing) {
                    break
                }
                val snapshot = runCatching {
                    val playing = player.isPlaying
                    val pos = player.currentPosition.toLong().coerceAtLeast(0L)
                    playing to pos
                }.getOrNull() ?: break

                val (playing, pos) = snapshot
                val dur = currentState.durationMs.takeIf { it > 0L }
                    ?: runCatching { player.duration.toLong() }.getOrDefault(0L).coerceAtLeast(0L)
                val progress = if (dur > 0L) ((pos * 1000L) / dur).toInt().coerceIn(0, 1000) else 0
                _state.update {
                    it.copy(
                        positionMs = pos,
                        durationMs = dur,
                        seekBarProgress = progress,
                        isPlaying = playing
                    )
                }

                if (!playing) {
                    break
                }
                delay(100L)
            }
        }
    }

    private fun requestAudioFocus(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val req = focusRequest ?: AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                .setOnAudioFocusChangeListener(focusChangeListener)
                .build()
                .also { focusRequest = it }
            audioManager.requestAudioFocus(req) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        } else {
            @Suppress("DEPRECATION")
            audioManager.requestAudioFocus(
                focusChangeListener,
                AudioManager.STREAM_MUSIC,
                AudioManager.AUDIOFOCUS_GAIN
            ) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        }
    }

    private fun abandonAudioFocus() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            focusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
        } else {
            @Suppress("DEPRECATION")
            audioManager.abandonAudioFocus(focusChangeListener)
        }
    }

    private fun isOnWifi(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    }

    private fun ensureForegroundServiceRunning() {
        val intent = Intent(context, PlaybackService::class.java).apply {
            action = PlaybackService.ACTION_START
        }
        runCatching { ContextCompat.startForegroundService(context, intent) }
    }

    private fun updateServiceNotification() {
        if (_state.value.currentTrack == null) return
        val intent = Intent(context, PlaybackService::class.java).apply {
            action = PlaybackService.ACTION_REFRESH
        }
        runCatching { context.startService(intent) }
    }

    companion object {
        const val MIN_PLAYBACK_SPEED = 0.5f
        const val MAX_PLAYBACK_SPEED = 2.0f
        const val BASE_COVER_ROTATION_DEG_PER_SEC = 36f
        val SPEED_PRESETS = listOf(0.75f, 1.0f, 1.25f, 1.5f)

        fun clampPlaybackSpeed(speed: Float): Float =
            if (speed.isNaN()) 1.0f else speed.coerceIn(MIN_PLAYBACK_SPEED, MAX_PLAYBACK_SPEED)

        fun coverRotationDegreesPerSecond(speed: Float): Float =
            BASE_COVER_ROTATION_DEG_PER_SEC * clampPlaybackSpeed(speed)

        @Volatile
        private var INSTANCE: PlaybackController? = null

        fun getInstance(context: Context, downloadDao: DownloadDao): PlaybackController =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: PlaybackController(context.applicationContext, downloadDao)
                    .also { INSTANCE = it }
            }
    }
}
