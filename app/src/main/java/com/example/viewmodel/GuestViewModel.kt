package com.example.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.DownloadedTrackEntity
import com.example.data.local.SettingsDataStore
import com.example.data.model.EqualizerPreset
import com.example.data.model.Track
import com.example.data.model.TrackStatus
import com.example.data.model.UserSettings
import com.example.data.repository.DownloadRepository
import com.example.player.EqualizerUiState
import com.example.player.PlaybackController
import com.example.player.PlaybackState
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Local-only ViewModel used strictly in Guest preview mode (when FirebaseAuth.currentUser == null).
 * Never queries or listens to Firestore.
 */
class GuestViewModel(
    downloadRepository: DownloadRepository,
    private val settingsDataStore: SettingsDataStore,
    val playbackController: PlaybackController
) : ViewModel() {

    val playbackState: StateFlow<PlaybackState> = playbackController.state
    val equalizerState: StateFlow<EqualizerUiState> = playbackController.equalizerState

    val offlineDownloads: StateFlow<List<DownloadedTrackEntity>> =
        downloadRepository.completedDownloads.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyList()
        )

    val settings: StateFlow<UserSettings> = settingsDataStore.settingsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = UserSettings()
    )

    init {
        viewModelScope.launch {
            settingsDataStore.settingsFlow.collect { playbackController.updateSettings(it) }
        }
    }

    fun playOfflineDownload(entity: DownloadedTrackEntity, all: List<DownloadedTrackEntity>) {
        val queue = all.map { it.toTrack() }
        playbackController.playTrack(entity.toTrack(), queue)
    }

    fun setDarkModeEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsDataStore.updateDarkModeEnabled(enabled) }
    }

    fun setLyricsFontSizeLevel(level: Int) {
        viewModelScope.launch { settingsDataStore.updateLyricsFontSizeLevel(level) }
    }

    fun setLyricsSimpleMode(enabled: Boolean) {
        viewModelScope.launch { settingsDataStore.updateLyricsSimpleMode(enabled) }
    }

    fun setCrossfadeDurationSec(seconds: Int) {
        playbackController.setCrossfadeDurationSec(seconds)
        viewModelScope.launch { settingsDataStore.updateCrossfadeDurationSec(seconds) }
    }

    fun setEqualizerEnabled(enabled: Boolean) {
        playbackController.setEqualizerEnabled(enabled)
        viewModelScope.launch { settingsDataStore.updateEqualizerEnabled(enabled) }
    }

    fun selectEqualizerPreset(preset: EqualizerPreset) {
        playbackController.selectEqualizerPreset(preset)
        viewModelScope.launch { settingsDataStore.selectEqualizerPreset(preset) }
    }

    fun setEqualizerBandGain(bandIndex: Int, gainDb: Float) {
        playbackController.updateEqualizerBandGain(bandIndex, gainDb)
        val updated = playbackController.equalizerState.value.bandGainsDb
        viewModelScope.launch { settingsDataStore.updateEqualizerBandGains(updated) }
    }

    fun setBassBoostStrength(strength: Int) {
        playbackController.updateBassBoostStrength(strength)
        viewModelScope.launch { settingsDataStore.updateBassBoostStrength(strength) }
    }

    fun startSleepTimer(minutes: Int) {
        playbackController.startSleepTimer(minutes)
    }

    fun addSleepTimerMinutes(extraMinutes: Int) {
        playbackController.addSleepTimerMinutes(extraMinutes)
    }

    fun cancelSleepTimer() {
        playbackController.cancelSleepTimer()
    }
}

fun DownloadedTrackEntity.toTrack(): Track {
    val validOfflineCover = offlineCoverPath
        ?.takeIf { path ->
            val clean = if (path.startsWith("file://")) android.net.Uri.parse(path).path else path
            clean != null && java.io.File(clean).let { it.exists() && it.length() > 0L }
        }
    val resolvedCover = validOfflineCover ?: coverUrl
    return Track(
        id = trackId,
        title = title,
        artistName = artistName,
        album = album,
        genre = genre,
        explicitContent = explicitContent,
        audioQuality = audioQuality,
        coverUrl = resolvedCover,
        artworkStorageRef = artworkStorageRef,
        audioUrl = localFilePath,
        durationMs = durationMs,
        lyrics = lyrics,
        instrumental = instrumental,
        downloadable = true,
        status = TrackStatus.APPROVED.value
    )
}
