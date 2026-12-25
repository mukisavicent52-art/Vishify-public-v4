package com.example.player

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState as PlatformPlaybackState
import android.net.Uri
import android.os.Build
import android.os.IBinder
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.local.VishifyDatabase
import com.example.data.model.Track
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit

class PlaybackService : Service() {

    private lateinit var controller: PlaybackController
    private lateinit var mediaSession: MediaSession
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val artworkClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .build()
    }

    private var cachedArtworkKey: String? = null
    private var cachedArtworkBitmap: Bitmap? = null
    private var artworkLoadJob: Job? = null
    private var lastNotifTrackId: String? = null
    private var lastNotifPlaying: Boolean? = null
    private var lastNotifArtworkKey: String? = null

    private val becomingNoisyReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) {
                controller.pause()
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        val dao = VishifyDatabase.getInstance(this).downloadDao()
        controller = PlaybackController.getInstance(this, dao)
        createChannel()

        val playback = controller
        mediaSession = MediaSession(this, "VishifyMediaSession").apply {
            setCallback(object : MediaSession.Callback() {
                override fun onPlay() {
                    playback.resume()
                }

                override fun onPause() {
                    playback.pause()
                }

                override fun onSkipToNext() {
                    playback.next()
                }

                override fun onSkipToPrevious() {
                    playback.previous()
                }

                override fun onSeekTo(pos: Long) {
                    playback.seekTo(pos)
                }

                override fun onStop() {
                    playback.stop()
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                }
            })
            isActive = true
        }

        ContextCompat.registerReceiver(
            this,
            becomingNoisyReceiver,
            IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )

        serviceScope.launch {
            controller.state.collect { state ->
                syncMediaSession(state)
                val track = state.currentTrack
                if (track != null && (
                        track.id != lastNotifTrackId ||
                            state.isPlaying != lastNotifPlaying ||
                            cachedArtworkKey != lastNotifArtworkKey
                        )
                ) {
                    lastNotifTrackId = track.id
                    lastNotifPlaying = state.isPlaying
                    lastNotifArtworkKey = cachedArtworkKey
                    val nm = getSystemService(NotificationManager::class.java)
                    nm?.notify(NOTIFICATION_ID, buildNotification(state))
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_PLAY_PAUSE -> controller.togglePlayPause()
            ACTION_NEXT -> controller.next()
            ACTION_PREVIOUS -> controller.previous()
            ACTION_STOP -> {
                controller.stop()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
        }
        val state = controller.state.value
        syncMediaSession(state)
        val notification = buildNotification(state)
        startForeground(NOTIFICATION_ID, notification)
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        artworkLoadJob?.cancel()
        runCatching { unregisterReceiver(becomingNoisyReceiver) }
        runCatching {
            mediaSession.isActive = false
            mediaSession.release()
        }
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun syncMediaSession(state: PlaybackState) {
        val track = state.currentTrack
        val sessionState = when {
            state.isPreparing -> PlatformPlaybackState.STATE_BUFFERING
            state.isPlaying -> PlatformPlaybackState.STATE_PLAYING
            track != null -> PlatformPlaybackState.STATE_PAUSED
            else -> PlatformPlaybackState.STATE_STOPPED
        }
        val actions = PlatformPlaybackState.ACTION_PLAY_PAUSE or
            PlatformPlaybackState.ACTION_PLAY or
            PlatformPlaybackState.ACTION_PAUSE or
            PlatformPlaybackState.ACTION_SKIP_TO_NEXT or
            PlatformPlaybackState.ACTION_SKIP_TO_PREVIOUS or
            PlatformPlaybackState.ACTION_SEEK_TO or
            PlatformPlaybackState.ACTION_STOP

        mediaSession.setPlaybackState(
            PlatformPlaybackState.Builder()
                .setActions(actions)
                .setState(sessionState, state.positionMs.coerceAtLeast(0L), state.playbackSpeed)
                .build()
        )

        if (track != null) {
            val artKey = "${track.id}|${track.coverUrl.orEmpty()}"
            if (artKey != cachedArtworkKey) {
                loadArtworkAsync(track, artKey)
            }
            val metaBuilder = MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE, track.title.ifBlank { getString(R.string.app_name) })
                .putString(MediaMetadata.METADATA_KEY_ARTIST, track.artistName.ifBlank { "Vishify UG" })
                .putString(MediaMetadata.METADATA_KEY_ALBUM, track.album.ifBlank { "Vishify UG" })
                .putLong(MediaMetadata.METADATA_KEY_DURATION, state.durationMs.coerceAtLeast(0L))
            val art = cachedArtworkBitmap ?: fallbackIconBitmap()
            if (art != null) {
                metaBuilder.putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, art)
            }
            mediaSession.setMetadata(metaBuilder.build())
        }
    }

    private fun loadArtworkAsync(track: Track, artKey: String) {
        artworkLoadJob?.cancel()
        artworkLoadJob = serviceScope.launch {
            val bmp = withContext(Dispatchers.IO) {
                resolveTrackBitmap(track.coverUrl) ?: fallbackIconBitmap()
            }
            cachedArtworkKey = artKey
            cachedArtworkBitmap = bmp
            val currentState = controller.state.value
            if (currentState.currentTrack?.id == track.id) {
                syncMediaSession(currentState)
                val nm = getSystemService(NotificationManager::class.java)
                nm?.notify(NOTIFICATION_ID, buildNotification(currentState))
            }
        }
    }

    private fun resolveTrackBitmap(coverUrl: String?): Bitmap? {
        val raw = coverUrl?.trim()?.takeIf { it.isNotBlank() } ?: return null
        return runCatching {
            when {
                raw.startsWith("file://") || raw.startsWith("/") -> {
                    val path = if (raw.startsWith("file://")) Uri.parse(raw).path else raw
                    path?.let { BitmapFactory.decodeFile(it) }
                }
                raw.startsWith("content://") -> {
                    contentResolver.openInputStream(Uri.parse(raw))?.use { input ->
                        BitmapFactory.decodeStream(input)
                    }
                }
                raw.startsWith("http://") || raw.startsWith("https://") -> {
                    val req = Request.Builder().url(raw).build()
                    artworkClient.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) return null
                        val bytes = resp.body?.bytes() ?: return null
                        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                    }
                }
                else -> {
                    val f = File(raw)
                    if (f.exists()) BitmapFactory.decodeFile(f.absolutePath) else null
                }
            }
        }.getOrNull()
    }

    private fun fallbackIconBitmap(): Bitmap? =
        runCatching { BitmapFactory.decodeResource(resources, R.drawable.vishify_launcher_mark_1796690134778) }.getOrNull()

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java) ?: return
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "Vishify UG Playback",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Media playback controls for Vishify UG"
                    setShowBadge(false)
                }
                nm.createNotificationChannel(channel)
            }
        }
    }

    private fun buildNotification(state: PlaybackState): Notification {
        val track = state.currentTrack

        val contentIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                this.flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val prevPending = PendingIntent.getService(
            this,
            1,
            Intent(this, PlaybackService::class.java).apply { action = ACTION_PREVIOUS },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val playPausePending = PendingIntent.getService(
            this,
            2,
            Intent(this, PlaybackService::class.java).apply { action = ACTION_PLAY_PAUSE },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val nextPending = PendingIntent.getService(
            this,
            3,
            Intent(this, PlaybackService::class.java).apply { action = ACTION_NEXT },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val stopPending = PendingIntent.getService(
            this,
            4,
            Intent(this, PlaybackService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val largeIcon = cachedArtworkBitmap ?: fallbackIconBitmap()
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }

        builder
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(ContextCompat.getColor(this, R.color.vishify_notification_accent))
            .setContentTitle(track?.title ?: getString(R.string.app_name))
            .setContentText(track?.artistName ?: getString(R.string.app_tagline))
            .setSubText(track?.album?.takeIf { it.isNotBlank() })
            .setContentIntent(contentIntent)
            .setOngoing(state.isPlaying)
            .setOnlyAlertOnce(true)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setStyle(
                Notification.MediaStyle()
                    .setMediaSession(mediaSession.sessionToken)
                    .setShowActionsInCompactView(0, 1, 2)
            )
            .addAction(
                Notification.Action.Builder(
                    android.R.drawable.ic_media_previous,
                    "Previous",
                    prevPending
                ).build()
            )
            .addAction(
                Notification.Action.Builder(
                    if (state.isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play,
                    if (state.isPlaying) "Pause" else "Play",
                    playPausePending
                ).build()
            )
            .addAction(
                Notification.Action.Builder(
                    android.R.drawable.ic_media_next,
                    "Next",
                    nextPending
                ).build()
            )
            .addAction(
                Notification.Action.Builder(
                    android.R.drawable.ic_menu_close_clear_cancel,
                    "Stop",
                    stopPending
                ).build()
            )

        if (largeIcon != null) {
            builder.setLargeIcon(largeIcon)
        }
        return builder.build()
    }

    companion object {
        const val CHANNEL_ID = "vishify_playback_channel"
        const val NOTIFICATION_ID = 4091
        const val ACTION_START = "com.example.player.ACTION_START"
        const val ACTION_REFRESH = "com.example.player.ACTION_REFRESH"
        const val ACTION_PLAY_PAUSE = "com.example.player.ACTION_PLAY_PAUSE"
        const val ACTION_NEXT = "com.example.player.ACTION_NEXT"
        const val ACTION_PREVIOUS = "com.example.player.ACTION_PREVIOUS"
        const val ACTION_STOP = "com.example.player.ACTION_STOP"
    }
}
