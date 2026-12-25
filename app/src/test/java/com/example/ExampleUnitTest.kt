package com.example

import com.example.auth.mapFirebaseAuthErrorMessage
import com.example.auth.sanitizeEmailInput
import com.example.auth.sanitizePasswordInput
import com.example.data.local.AuthRememberPreferences
import com.example.data.model.EqualizerPreset
import com.example.data.model.LikedTrack
import com.example.data.model.ListeningHistoryEntry
import com.example.data.model.LyricLine
import com.example.data.model.LyricsParser
import com.example.data.model.RecentSearch
import com.example.data.model.Track
import com.example.data.model.TrackFileNaming
import com.example.data.model.UserSettings
import com.example.data.recommendation.ListeningHabitAnalyzer
import com.example.data.remote.CloudinaryMediaUploader
import com.example.data.remote.CloudinaryUploadException
import com.example.notifications.VishifyPushManager
import com.example.player.PlaybackController
import com.example.player.PlaybackState
import com.example.player.SleepTimerPresets
import java.net.SocketTimeoutException
import com.example.ui.VishifyRoutes
import com.example.ui.routeToTabIndex
import com.example.ui.screens.resolveTimeGreeting
import com.example.ui.theme.DarkVishifyPalette
import com.example.ui.theme.LightVishifyPalette
import com.google.firebase.Timestamp
import org.junit.Assert.*
import org.junit.Test

/**
 * Example local unit test, which will execute on the development machine (host).
 *
 * See [testing documentation](http://d.android.com/tools/testing).
 */
class ExampleUnitTest {
  @Test
  fun addition_isCorrect() {
    assertEquals(4, 2 + 2)
  }

  @Test
  fun resolveTimeGreeting_matchesAllTimeFrames() {
    for (hour in 5..11) {
      assertEquals("Good morning", resolveTimeGreeting(hour))
    }
    for (hour in 12..16) {
      assertEquals("Good afternoon", resolveTimeGreeting(hour))
    }
    for (hour in 17..20) {
      assertEquals("Good evening", resolveTimeGreeting(hour))
    }
    for (hour in listOf(0, 1, 2, 3, 4, 21, 22, 23)) {
      assertEquals("Good night", resolveTimeGreeting(hour))
    }
  }

  @Test
  fun equalizerPreset_fromNameResolvesAllPresetsAndDefaultsToNormal() {
    assertEquals(EqualizerPreset.BASS_BOOST, EqualizerPreset.fromName("BASS_BOOST"))
    assertEquals(EqualizerPreset.ROCK, EqualizerPreset.fromName("rock"))
    assertEquals(EqualizerPreset.POP, EqualizerPreset.fromName("Pop"))
    assertEquals(EqualizerPreset.NORMAL, EqualizerPreset.fromName("unknown_preset"))
    assertEquals(5, EqualizerPreset.AFROBEAT.bandGainsDb.size)
  }

  @Test
  fun lyricsParser_parsesLrcTimestampsAndTracksActiveLine() {
    val sampleLrc = """
      [00:05.00] First verse line
      [00:12.50] Second verse line
      [01:02.00] Chorus drop
    """.trimIndent()

    val lines = LyricsParser.parse(sampleLrc)
    assertEquals(3, lines.size)
    assertEquals(5_000L, lines[0].timestampMs)
    assertEquals(12_500L, lines[1].timestampMs)
    assertEquals(62_000L, lines[2].timestampMs)

    assertEquals(-1, LyricsParser.activeLineIndex(lines, 2_000L))
    assertEquals(0, LyricsParser.activeLineIndex(lines, 6_000L))
    assertEquals(1, LyricsParser.activeLineIndex(lines, 20_000L))
    assertEquals(2, LyricsParser.activeLineIndex(lines, 75_000L))
  }

  @Test
  fun userSettings_andPalettes_supportGlobalLightAndDarkTheme() {
    val defaults = UserSettings()
    assertTrue(defaults.darkModeEnabled)
    assertTrue(defaults.notificationsEnabled)
    assertEquals(1, defaults.lyricsFontSizeLevel)
    assertFalse(defaults.lyricsSimpleMode)
    assertNotEquals(DarkVishifyPalette.bgPrimary, LightVishifyPalette.bgPrimary)
    assertNotEquals(DarkVishifyPalette.textPrimary, LightVishifyPalette.textPrimary)
  }

  @Test
  fun pushManager_normalizesCategoriesAndTokenDocIds() {
    assertEquals("upload_approved", VishifyPushManager.normalizeCategory("UPLOAD_APPROVED"))
    assertEquals("playlist", VishifyPushManager.normalizeCategory("playlist"))
    assertEquals("system", VishifyPushManager.normalizeCategory("unknown_type"))
    assertEquals("system", VishifyPushManager.normalizeCategory(null))

    val tokenDocA = VishifyPushManager.tokenDocumentId("fcm-token-sample-123456")
    val tokenDocB = VishifyPushManager.tokenDocumentId("fcm-token-sample-123456")
    assertEquals(tokenDocA, tokenDocB)
    assertEquals(32, tokenDocA.length)
    assertTrue(tokenDocA.matches(Regex("^[a-zA-Z0-9_\\-]+$")))

    val sanitized = VishifyPushManager.sanitizeFirestoreId("0:1700000000%abc#xyz")
    assertTrue(sanitized.matches(Regex("^[a-zA-Z0-9_\\-]+$")))
  }

  @Test
  fun listeningHabitAnalyzer_prioritizesMatchingGenresAndLocalTracks() {
    val afrobeatLocal = Track(
      id = "t_local_afro",
      title = "Kampala Dawn",
      artistName = "Azawi",
      genre = "Afrobeat",
      audioUrl = "file:///music/kampala_dawn.mp3",
      uploaderId = "user_1",
      downloadable = true,
      status = "approved"
    )
    val afrobeatHistoryTrack = Track(
      id = "t_hist_1",
      title = "Party Mood",
      artistName = "Eddy Kenzo",
      genre = "Afrobeat",
      audioUrl = "https://example.com/party.mp3",
      status = "approved"
    )
    val rockPublicTrack = Track(
      id = "t_rock_1",
      title = "Electric Skyline",
      artistName = "Rock Band",
      genre = "Rock",
      audioUrl = "https://example.com/rock.mp3",
      featured = true,
      status = "approved"
    )
    val gospelDownloaded = Track(
      id = "t_dl_gospel",
      title = "Morning Praise",
      artistName = "Levixone",
      genre = "Gospel",
      audioUrl = "file:///offline/praise.mp3",
      status = "approved"
    )

    val result = ListeningHabitAnalyzer.analyze(
      publicTracks = listOf(afrobeatHistoryTrack, rockPublicTrack),
      userUploads = listOf(afrobeatLocal),
      downloadedTracks = listOf(gospelDownloaded),
      downloadedIds = setOf("t_dl_gospel"),
      listeningHistory = listOf(
        ListeningHistoryEntry(
          id = "t_hist_1",
          userId = "user_1",
          trackId = "t_hist_1",
          title = "Party Mood",
          artistName = "Eddy Kenzo",
          playedAt = Timestamp(1_700_000_000L, 0)
        )
      ),
      likedTracks = listOf(
        LikedTrack(
          id = "t_local_afro",
          userId = "user_1",
          trackId = "t_local_afro",
          title = "Kampala Dawn",
          artistName = "Azawi",
          genre = "Afrobeat"
        )
      ),
      recentSearches = listOf(RecentSearch(id = "s1", userId = "user_1", query = "Afrobeat")),
      currentUserId = "user_1"
    )

    assertTrue(result.hasHabitSignals)
    assertEquals("Afrobeat", result.topGenres.firstOrNull())
    assertTrue(result.localTrackCount >= 2)
    assertEquals("t_local_afro", result.suggestions.first().track.id)
    assertTrue(result.suggestions.first().isLocalAsset)
    assertTrue(result.suggestions.first().matchPercent >= 74)
  }

  @Test
  fun listeningHabitAnalyzer_coldStartSurfacesLocalTracksWithoutCrash() {
    val offlineTrack = Track(
      id = "dl_1",
      title = "Nile Breeze",
      artistName = "Jose Chameleone",
      genre = "Kadongo Kamu",
      audioUrl = "file:///offline/nile.mp3"
    )
    val result = ListeningHabitAnalyzer.analyze(
      publicTracks = emptyList(),
      userUploads = emptyList(),
      downloadedTracks = listOf(offlineTrack),
      downloadedIds = setOf("dl_1"),
      listeningHistory = emptyList(),
      likedTracks = emptyList(),
      recentSearches = emptyList(),
      currentUserId = "user_2"
    )
    assertFalse(result.hasHabitSignals)
    assertEquals(1, result.suggestions.size)
    assertEquals("dl_1", result.suggestions.first().track.id)
    assertTrue(result.suggestions.first().isDownloaded)
  }

  @Test
  fun cloudinaryMediaUploader_configAndFormatValidationAreAccurate() {
    assertEquals("banurqu8", CloudinaryMediaUploader.CLOUD_NAME)
    assertEquals("vishify_covers", CloudinaryMediaUploader.PRESET_COVERS)
    assertEquals("vishify_audio", CloudinaryMediaUploader.PRESET_AUDIO)
    assertEquals("https://api.cloudinary.com/v1_1/banurqu8/image/upload", CloudinaryMediaUploader.COVER_UPLOAD_ENDPOINT)
    assertEquals("https://api.cloudinary.com/v1_1/banurqu8/video/upload", CloudinaryMediaUploader.AUDIO_UPLOAD_ENDPOINT)

    val mp3 = CloudinaryMediaUploader.validateAudioFormat("audio/mpeg", "song.mp3")
    assertEquals("mp3", mp3.extension)
    assertEquals("audio/mpeg", mp3.mimeType)

    val m4a = CloudinaryMediaUploader.validateAudioFormat("application/octet-stream", "kampala_mix.m4a")
    assertEquals("m4a", m4a.extension)
    assertEquals("audio/mp4", m4a.mimeType)

    val jpg = CloudinaryMediaUploader.validateCoverFormat("image/jpeg", "cover.jpg")
    assertEquals("jpg", jpg.extension)
    assertEquals("image/jpeg", jpg.mimeType)

    val webp = CloudinaryMediaUploader.validateCoverFormat("image/webp", "cover.webp")
    assertEquals("webp", webp.extension)
    assertEquals("image/webp", webp.mimeType)

    val png = CloudinaryMediaUploader.validateCoverFormat(null, "art.png")
    assertEquals("png", png.extension)
    assertEquals("image/png", png.mimeType)

    try {
      CloudinaryMediaUploader.validateAudioFormat("image/png", "not_audio.png")
      fail("Expected unsupported audio MIME exception")
    } catch (e: CloudinaryUploadException) {
      assertTrue(e.message!!.contains("Unsupported audio"))
    }

    try {
      CloudinaryMediaUploader.validateCoverFormat("image/gif", "animated.gif")
      fail("Expected unsupported cover image exception")
    } catch (e: CloudinaryUploadException) {
      assertTrue(e.message!!.contains("JPG, PNG, and WebP"))
    }

    try {
      CloudinaryMediaUploader.validateFileSize(0L, CloudinaryMediaUploader.MAX_AUDIO_BYTES, "Audio")
      fail("Expected empty file exception")
    } catch (e: CloudinaryUploadException) {
      assertTrue(e.message!!.contains("empty"))
    }

    try {
      CloudinaryMediaUploader.validateFileSize(CloudinaryMediaUploader.MAX_AUDIO_BYTES + 1L, CloudinaryMediaUploader.MAX_AUDIO_BYTES, "Audio")
      fail("Expected oversized audio exception")
    } catch (e: CloudinaryUploadException) {
      assertTrue(e.message!!.contains("50 MB"))
    }
  }

  @Test
  fun cloudinaryMediaUploader_parsesAudioAndCoverJsonAndPreventsUnsafeRetries() {
    val audioJson = """
      {
        "secure_url": "https://res.cloudinary.com/banurqu8/video/upload/v1700000000/vishify/audio/track_1.mp3",
        "public_id": "vishify/audio/track_1",
        "format": "mp3",
        "bytes": 4194304,
        "duration": 182.45
      }
    """.trimIndent()
    val audioParsed = CloudinaryMediaUploader.parseAudioResponse(audioJson, fallbackDurationMs = 0L)
    assertEquals("https://res.cloudinary.com/banurqu8/video/upload/v1700000000/vishify/audio/track_1.mp3", audioParsed.secureUrl)
    assertEquals("vishify/audio/track_1", audioParsed.publicId)
    assertEquals("mp3", audioParsed.format)
    assertEquals(4194304L, audioParsed.bytes)
    assertEquals(182450L, audioParsed.durationMs)

    val coverJson = """
      {
        "secure_url": "https://res.cloudinary.com/banurqu8/image/upload/v1700000000/vishify/covers/art_1.webp",
        "public_id": "vishify/covers/art_1",
        "format": "webp",
        "bytes": 245760
      }
    """.trimIndent()
    val coverParsed = CloudinaryMediaUploader.parseCoverResponse(coverJson)
    assertEquals("https://res.cloudinary.com/banurqu8/image/upload/v1700000000/vishify/covers/art_1.webp", coverParsed.secureUrl)
    assertEquals("vishify/covers/art_1", coverParsed.publicId)
    assertEquals("webp", coverParsed.format)

    val errJson = """{"error":{"message":"Invalid upload preset"}}"""
    assertEquals("Invalid upload preset", CloudinaryMediaUploader.parseCloudinaryErrorMessage(errJson))

    val escapedSlashJson = """
      {
        "secure_url": "https:\/\/res.cloudinary.com\/banurqu8\/video\/upload\/v1700000000\/vishify\/audio\/escaped.webm",
        "public_id": "vishify\/audio\/escaped",
        "format": "webm",
        "bytes": 1024000,
        "duration": 95.5
      }
    """.trimIndent()
    val escapedParsed = CloudinaryMediaUploader.parseAudioResponse(escapedSlashJson, fallbackDurationMs = 0L)
    assertEquals("https://res.cloudinary.com/banurqu8/video/upload/v1700000000/vishify/audio/escaped.webm", escapedParsed.secureUrl)
    assertEquals("vishify/audio/escaped", escapedParsed.publicId)
    assertEquals(95500L, escapedParsed.durationMs)

    try {
      CloudinaryMediaUploader.parseCoverResponse("{not valid json")
      fail("Expected CloudinaryUploadException on malformed JSON")
    } catch (e: CloudinaryUploadException) {
      assertTrue(e.message!!.contains("Invalid JSON"))
    }

    // Retries transient network errors only before body was completely sent
    assertTrue(CloudinaryMediaUploader.shouldRetryUpload(SocketTimeoutException("connect timed out"), bodyFullySent = false, attempt = 1, maxAttempts = 2))
    assertFalse(CloudinaryMediaUploader.shouldRetryUpload(SocketTimeoutException("read timed out"), bodyFullySent = true, attempt = 1, maxAttempts = 2))
    assertFalse(CloudinaryMediaUploader.shouldRetryUpload(CloudinaryUploadException("Bad preset", 400, false), bodyFullySent = false, attempt = 1, maxAttempts = 2))
  }

  @Test
  fun sleepTimerPresets_formatsCountdownAndTracksActiveState() {
    assertEquals(listOf(15, 30, 45, 60), SleepTimerPresets.DEFAULT_MINUTES)
    assertEquals(15_000L, SleepTimerPresets.computeRemainingMs(endTimeMs = 25_000L, nowMs = 10_000L))
    assertEquals(0L, SleepTimerPresets.computeRemainingMs(endTimeMs = 10_000L, nowMs = 25_000L))

    assertEquals("0:00", SleepTimerPresets.formatCountdown(0L))
    assertEquals("0:00", SleepTimerPresets.formatCountdown(-500L))
    assertEquals("15:00", SleepTimerPresets.formatCountdown(15 * 60_000L))
    assertEquals("0:45", SleepTimerPresets.formatCountdown(44_200L))
    assertEquals("1:30:00", SleepTimerPresets.formatCountdown(90 * 60_000L))

    val inactiveState = PlaybackState()
    assertFalse(inactiveState.isSleepTimerActive)
    val zeroRemainingState = PlaybackState(sleepTimerDurationMinutes = 15, sleepTimerRemainingMs = 0L)
    assertFalse(zeroRemainingState.isSleepTimerActive)
    val activeState = PlaybackState(sleepTimerDurationMinutes = 30, sleepTimerRemainingMs = 1_800_000L)
    assertTrue(activeState.isSleepTimerActive)
  }

  @Test
  fun routeToTabIndex_mapsRootTabsAndDetailRoutesCorrectly() {
    assertEquals(0, routeToTabIndex(VishifyRoutes.HOME))
    assertEquals(1, routeToTabIndex(VishifyRoutes.SEARCH))
    assertEquals(2, routeToTabIndex(VishifyRoutes.LIBRARY))
    assertEquals(3, routeToTabIndex(VishifyRoutes.PROFILE))
    assertEquals(3, routeToTabIndex(VishifyRoutes.profile(0)))
    assertEquals(3, routeToTabIndex(VishifyRoutes.profile(1)))
    assertEquals(-1, routeToTabIndex(VishifyRoutes.TRACK_DETAIL))
    assertEquals(-1, routeToTabIndex(VishifyRoutes.PLAYLIST_DETAIL))
    assertEquals(-1, routeToTabIndex(null))
  }

  @Test
  fun mapFirebaseAuthErrorMessage_handlesInvalidCredentialAndRecaptchaMessages() {
    val invalidCredMsg = mapFirebaseAuthErrorMessage(
      errorCode = "ERROR_INVALID_CREDENTIAL",
      localizedMessage = "The supplied auth credential is incorrect, malformed or has expired."
    )
    assertTrue(invalidCredMsg.contains("Create Account"))
    assertTrue(invalidCredMsg.contains("Forgot password"))

    val rawFallbackMsg = mapFirebaseAuthErrorMessage(
      errorCode = null,
      localizedMessage = "The supplied auth credential is incorrect, malformed or has expired."
    )
    assertTrue(rawFallbackMsg.contains("Create Account"))

    assertTrue(
      mapFirebaseAuthErrorMessage("ERROR_WRONG_PASSWORD", null)
        .contains("Incorrect password")
    )
    assertTrue(
      mapFirebaseAuthErrorMessage("ERROR_OPERATION_NOT_ALLOWED", null)
        .contains("Sign-in method")
    )
    assertTrue(
      mapFirebaseAuthErrorMessage("CONFIGURATION_NOT_FOUND", null)
        .contains("Sign-in method")
    )
    assertTrue(
      mapFirebaseAuthErrorMessage("ERROR_APP_NOT_AUTHORIZED", null)
        .contains("SHA-1/SHA-256")
    )
    assertTrue(
      mapFirebaseAuthErrorMessage("ERROR_INVALID_API_KEY", null)
        .contains("google-services.json")
    )
    assertTrue(
      mapFirebaseAuthErrorMessage("ERROR_INTERNAL_ERROR", null)
        .contains("internal error")
    )
  }

  @Test
  fun lyricsParser_returnsNullTimestampsAndNoActiveIndexForStaticLyrics() {
    val plainLines = LyricsParser.parse(
      """
      Line 1
      Line 2
      Line 3
      """.trimIndent()
    )
    assertEquals(3, plainLines.size)
    assertTrue(plainLines.all { it.timestampMs == null })
    assertEquals(-1, LyricsParser.activeLineIndex(plainLines, 30_000L))
  }

  @Test
  fun authRememberPreferences_hasExpectedDefaults() {
    val defaults = AuthRememberPreferences()
    assertTrue(defaults.rememberMe)
    assertEquals("", defaults.rememberedEmail)
  }

  @Test
  fun playbackSpeed_scalesCoverRotationProportionallyAndClampsSafely() {
    val defaultState = PlaybackState()
    assertEquals(1.0f, defaultState.playbackSpeed, 0.001f)
    assertEquals(36f, PlaybackController.coverRotationDegreesPerSecond(defaultState.playbackSpeed), 0.001f)

    assertEquals(1.0f, PlaybackController.clampPlaybackSpeed(Float.NaN), 0.001f)
    assertEquals(0.5f, PlaybackController.clampPlaybackSpeed(0.1f), 0.001f)
    assertEquals(2.0f, PlaybackController.clampPlaybackSpeed(4.0f), 0.001f)

    assertEquals(27f, PlaybackController.coverRotationDegreesPerSecond(0.75f), 0.001f)
    assertEquals(45f, PlaybackController.coverRotationDegreesPerSecond(1.25f), 0.001f)
    assertEquals(54f, PlaybackController.coverRotationDegreesPerSecond(1.5f), 0.001f)
  }

  @Test
  fun trackFileNaming_prefixesAppNameWithoutDuplicationAndSanitizes() {
    val branded = TrackFileNaming.buildBrandedAudioFileName(
      title = "Kampala Nights",
      artistName = "Azawi",
      extension = ".mp3"
    )
    assertEquals("Vishify UG - Kampala Nights - Azawi.mp3", branded)

    val alreadyPrefixed = TrackFileNaming.buildBrandedAudioFileName(
      title = "Vishify UG - Kampala Nights",
      artistName = "Azawi",
      extension = "m4a"
    )
    assertEquals("Vishify UG - Kampala Nights - Azawi.m4a", alreadyPrefixed)

    val fallbackFromUri = TrackFileNaming.buildBrandedAudioFileName(
      title = "   ",
      artistName = null,
      extension = "wav",
      fallbackFileName = "content://media/external/audio/my_demo_beat.wav"
    )
    assertEquals("Vishify UG - my demo beat.wav", fallbackFromUri)

    val cover = TrackFileNaming.buildBrandedCoverFileName(
      title = "Kampala: Nights?",
      extension = "png"
    )
    assertEquals("Vishify UG - Kampala Nights Cover.png", cover)

    val safeMultipart = TrackFileNaming.sanitizeMultipartSafeFileName("Vishify UG - Kampala / Nights?.mp3")
    assertEquals("Vishify UG - Kampala _ Nights.mp3", safeMultipart)

    assertEquals(
      "Vishify UG - Song.mp3",
      TrackFileNaming.extractFileNameFromPath("/data/user/0/com.example/files/downloads/Vishify UG - Song.mp3?token=123")
    )
    assertNull(TrackFileNaming.extractFileNameFromPath("   "))
  }

  @Test
  fun lyricsParser_handlesMultiTimestampsMetadataOffsetAndAutoPacedTimeline() {
    val lrc = """
      [ti:Kampala Nights]
      [ar:Azawi]
      [offset:500]
      [00:05.50][00:25.50] Chorus line
      [00:12.50] <00:12.50> Verse <00:13.10> line
    """.trimIndent()

    val parsed = LyricsParser.parse(lrc)
    assertEquals(3, parsed.size)
    // offset:500 shifts each timestamp 500ms earlier and sorts chronologically
    assertEquals(5_000L, parsed[0].timestampMs)
    assertEquals("Chorus line", parsed[0].text)
    assertEquals(12_000L, parsed[1].timestampMs)
    assertEquals("Verse line", parsed[1].text)
    assertEquals(25_000L, parsed[2].timestampMs)
    assertEquals("Chorus line", parsed[2].text)

    val syncedTimeline = LyricsParser.resolveTimeline(lrc, durationMs = 40_000L)
    assertTrue(syncedTimeline.hasExactTimestamps)
    assertTrue(syncedTimeline.hasTimedPlayback)
    assertEquals(1, LyricsParser.activeLineIndex(syncedTimeline, 15_000L))
    val midProgress = LyricsParser.lineProgress(syncedTimeline, 1, 18_500L)
    assertTrue(midProgress in 0.45f..0.55f)

    // Plain lyrics with track duration build proportional auto-paced timeline
    val plain = """
      First plain line
      Second plain line
      Third plain line
    """.trimIndent()
    val pacedTimeline = LyricsParser.resolveTimeline(plain, durationMs = 60_000L, enableEstimatedPacing = true)
    assertFalse(pacedTimeline.hasExactTimestamps)
    assertTrue(pacedTimeline.hasTimedPlayback)
    assertEquals(3, pacedTimeline.lines.size)
    assertEquals(-1, LyricsParser.activeLineIndex(pacedTimeline, 100L))
    val firstActive = LyricsParser.activeLineIndex(pacedTimeline, 5_000L)
    val lastActive = LyricsParser.activeLineIndex(pacedTimeline, 55_000L)
    assertEquals(0, firstActive)
    assertEquals(2, lastActive)
  }

  @Test
  fun downloadBannerState_tracksDownloadFinishingAndCompletedStages() {
    val initial = com.example.data.repository.DownloadBannerState(
      trackId = "t_dl",
      title = "Kampala Dawn",
      artistName = "Azawi",
      fileName = "Vishify UG - Kampala Dawn - Azawi.mp3"
    )
    assertEquals(com.example.data.repository.DownloadBannerStage.DOWNLOADING, initial.stage)
    assertEquals(0, initial.progressPercent)
    assertEquals("Offline Library", initial.destinationLabel)

    val finishing = initial.copy(
      stage = com.example.data.repository.DownloadBannerStage.FINISHING,
      progressPercent = 96,
      isIndeterminate = false
    )
    assertEquals(com.example.data.repository.DownloadBannerStage.FINISHING, finishing.stage)
    assertEquals(96, finishing.progressPercent)

    val completed = finishing.copy(
      stage = com.example.data.repository.DownloadBannerStage.COMPLETED,
      progressPercent = 100
    )
    assertEquals(com.example.data.repository.DownloadBannerStage.COMPLETED, completed.stage)
    assertEquals(100, completed.progressPercent)
  }

  @Test
  fun authSessionPolicy_enforcesRememberMeOnFreshLaunchAndRespectsConfigChanges() {
    // Fresh launch (cold start or Back-exit relaunch) with Remember Me OFF must sign out active user
    assertTrue(
      com.example.data.local.AuthSessionPolicy.shouldSignOutOnAppLaunch(
        isFreshTaskLaunch = true,
        launchSessionEvaluated = false,
        rememberMe = false,
        hasSignedInUser = true
      )
    )
    // Screen rotation / configuration change (savedInstanceState != null or already evaluated) must NOT sign out
    assertFalse(
      com.example.data.local.AuthSessionPolicy.shouldSignOutOnAppLaunch(
        isFreshTaskLaunch = false,
        launchSessionEvaluated = true,
        rememberMe = false,
        hasSignedInUser = true
      )
    )
    // Remember Me ON keeps signed-in user across fresh launches
    assertFalse(
      com.example.data.local.AuthSessionPolicy.shouldSignOutOnAppLaunch(
        isFreshTaskLaunch = true,
        launchSessionEvaluated = false,
        rememberMe = true,
        hasSignedInUser = true
      )
    )
    // Email persistence respects Remember Me toggle and trims whitespace
    assertEquals(
      "listener@vishify.ug",
      com.example.data.local.AuthSessionPolicy.resolveEmailForPersistence(true, "  listener@vishify.ug  ")
    )
    assertNull(
      com.example.data.local.AuthSessionPolicy.resolveEmailForPersistence(false, "listener@vishify.ug")
    )
    assertNull(
      com.example.data.local.AuthSessionPolicy.resolveEmailForPersistence(true, "   ")
    )
  }

  @Test
  fun trackAndArtist_metadataContractsIncludeAllBlueprintFieldsAndUnderReview() {
    assertEquals("under_review", com.example.data.model.TrackStatus.UNDER_REVIEW.value)
    assertEquals(
      com.example.data.model.TrackStatus.UNDER_REVIEW,
      com.example.data.model.TrackStatus.fromRaw("under_review")
    )

    val track = Track(
      id = "trk_01",
      title = "Victoria Breeze",
      artistId = "art_01",
      artistName = "Lydia Jazmine",
      albumId = "alb_01",
      album = "Kampala Sessions",
      genreId = "gen_afro",
      genre = "Afrobeat",
      releaseDate = "2026-06-01",
      trackNumber = 3,
      description = "Acoustic lakeside session",
      explicitContent = true,
      audioQuality = "320 kbps",
      coverUrl = "https://res.cloudinary.com/banurqu8/image/upload/v1/cover.jpg",
      artworkStorageRef = "vishify/covers/art_01",
      audioUrl = "https://res.cloudinary.com/banurqu8/video/upload/v1/audio.mp3",
      durationMs = 210_000L,
      lyrics = "[00:05.00] Line one",
      lyricsRef = "lyrics/trk_01.lrc",
      uploaderId = "uid_123",
      publicAccess = false,
      instrumental = false,
      featured = false,
      trending = false,
      downloadable = true,
      status = com.example.data.model.TrackStatus.UNDER_REVIEW.value,
      audioPublicId = "vishify/audio/trk_01",
      coverPublicId = "vishify/covers/trk_01",
      audioFormat = "mp3",
      audioBytes = 5_242_880L
    )

    val map = track.toCreateMap()
    assertEquals("art_01", map["artistId"])
    assertEquals("alb_01", map["albumId"])
    assertEquals("gen_afro", map["genreId"])
    assertEquals("2026-06-01", map["releaseDate"])
    assertEquals(3, map["trackNumber"])
    assertEquals("Acoustic lakeside session", map["description"])
    assertEquals(true, map["explicitContent"])
    assertEquals("320 kbps", map["audioQuality"])
    assertEquals("vishify/covers/art_01", map["artworkStorageRef"])
    assertEquals("lyrics/trk_01.lrc", map["lyricsRef"])
    assertEquals("vishify/audio/trk_01", map["audioPublicId"])
    assertEquals("vishify/covers/trk_01", map["coverPublicId"])
    assertEquals("mp3", map["audioFormat"])
    assertEquals(5_242_880L, map["audioBytes"])
    assertEquals("under_review", map["status"])

    val artistMap = com.example.data.model.Artist(
      name = "Azawi",
      primaryGenre = "Afrobeat",
      published = true,
      verified = true,
      trending = true
    ).toCreateMap()
    assertEquals(true, artistMap["published"])
    assertEquals(true, artistMap["verified"])
    assertEquals(true, artistMap["trending"])

    val delegatedModerator = com.example.data.model.AdminMember(
      uid = "u1",
      email = "mod@vishify.ug",
      role = "moderator",
      active = true
    )
    assertTrue(delegatedModerator.isDelegatedAdmin)
    assertFalse(delegatedModerator.copy(active = false).isDelegatedAdmin)
    assertFalse(delegatedModerator.copy(role = "super_admin").isDelegatedAdmin)
  }

  @Test
  fun classifyGoogleCredentialError_distinguishesCancelSha1MismatchAndNetwork() {
    val (genuineCancel, cancelMsg) = com.example.auth.classifyGoogleCredentialError(
      isCancellationException = true,
      isProviderConfigException = false,
      isNoCredentialException = false,
      rawMessage = "activity is cancelled by the user",
      appPackage = "com.vishify.ug",
      sha1Fingerprint = "9E:47:A3:3E"
    )
    assertTrue(genuineCancel)
    assertTrue(cancelMsg.contains("cancelled"))

    val (configCancel, configCancelMsg) = com.example.auth.classifyGoogleCredentialError(
      isCancellationException = true,
      isProviderConfigException = false,
      isNoCredentialException = false,
      rawMessage = "28444 developer config mismatch",
      appPackage = "com.vishify.ug",
      sha1Fingerprint = "9E:47:A3:3E"
    )
    assertFalse(configCancel)
    assertTrue(configCancelMsg.contains("com.vishify.ug"))
    assertTrue(configCancelMsg.contains("9E:47:A3:3E"))

    val (_, noCredMsg) = com.example.auth.classifyGoogleCredentialError(
      isCancellationException = false,
      isProviderConfigException = false,
      isNoCredentialException = true,
      rawMessage = "No credential",
      appPackage = "com.vishify.ug",
      sha1Fingerprint = "9E:47:A3:3E"
    )
    assertTrue(noCredMsg.contains("SHA-1"))
    assertTrue(noCredMsg.contains("9E:47:A3:3E"))

    val (_, netMsg) = com.example.auth.classifyGoogleCredentialError(
      isCancellationException = false,
      isProviderConfigException = false,
      isNoCredentialException = false,
      rawMessage = "7: Network connection failed"
    )
    assertTrue(netMsg.contains("Network error"))
  }

  @Test
  fun developerSessionState_andStagedUploadAndMigration_enforceLifecycle() {
    val now = 1_000_000L
    val active = com.example.data.repository.DeveloperSessionState(
      isUnlocked = true,
      isRestrictedPreview = false,
      sessionToken = "hmac.token.sig",
      lockoutUntilMillis = 0L
    )
    assertTrue(active.isSessionValid())
    assertFalse(active.copy(isUnlocked = false).isSessionValid())

    val preview = active.copy(isRestrictedPreview = true)
    assertFalse(preview.isSessionValid())

    val lockedOut = com.example.data.repository.DeveloperSessionState(
      failedAttempts = 5,
      lockoutUntilMillis = now + 120_000L
    )
    assertTrue(lockedOut.isLockedOut(now))
    assertEquals(120L, lockedOut.remainingLockoutSeconds(now))
    assertFalse(lockedOut.isLockedOut(now + 125_000L))

    val staged = com.example.data.model.StagedUploadState(
      isUploading = false,
      stage = com.example.data.model.UploadStage.SAVING_RECORD,
      failedStage = com.example.data.model.UploadStage.SAVING_RECORD,
      stagedMedia = com.example.data.model.StagedUploadMedia(
        draftTrackId = "draft_1",
        audioSourceSignature = "audio_sig",
        audioUrl = "https://res.cloudinary.com/banurqu8/video/upload/v1/song.mp3",
        audioDurationMs = 180_000L,
        coverSourceSignature = "cover_sig",
        coverUrl = "https://res.cloudinary.com/banurqu8/image/upload/v1/art.jpg"
      )
    )
    assertEquals(com.example.data.model.UploadStage.SAVING_RECORD, staged.failedStage)
    assertNotNull(staged.stagedMedia)

    assertEquals(1, com.example.data.local.VishifyDatabase.MIGRATION_1_2.startVersion)
    assertEquals(2, com.example.data.local.VishifyDatabase.MIGRATION_1_2.endVersion)
  }

  @Test
  fun adminRoleAccess_enforcesSingleOwnerSuperAdminAndBlocksDelegatedEscalation() {
    val ownerVerified = com.example.data.model.AdminRoleAccess.resolveAccess(
      email = com.example.data.model.AdminRoleAccess.PRIMARY_SUPER_ADMIN_EMAIL,
      emailVerified = true,
      tokenClaims = emptyMap(),
      adminMember = null,
      adminDocActive = false
    )
    assertTrue(ownerVerified.isSuperAdmin)
    assertTrue(ownerVerified.isAdmin)
    assertEquals("super_admin", ownerVerified.role)

    val ownerUnverified = com.example.data.model.AdminRoleAccess.resolveAccess(
      email = com.example.data.model.AdminRoleAccess.PRIMARY_SUPER_ADMIN_EMAIL,
      emailVerified = false,
      tokenClaims = emptyMap(),
      adminMember = null,
      adminDocActive = false
    )
    assertFalse(ownerUnverified.isSuperAdmin)
    assertFalse(ownerUnverified.isAdmin)

    val customClaimsSuperAdmin = com.example.data.model.AdminRoleAccess.resolveAccess(
      email = "owner_claims@vishify.ug",
      emailVerified = true,
      tokenClaims = mapOf("superAdmin" to true, "admin" to true, "role" to "super_admin"),
      adminMember = null,
      adminDocActive = false
    )
    assertTrue(customClaimsSuperAdmin.isSuperAdmin)
    assertEquals("super_admin", customClaimsSuperAdmin.role)

    // Delegated /admins/{uid} cannot self-promote to super_admin even if Firestore doc had role='super_admin'
    val spoofedDocMember = com.example.data.model.AdminMember(
      uid = "mod_1",
      email = "mod@vishify.ug",
      role = "super_admin",
      active = true
    )
    val resolvedDelegated = com.example.data.model.AdminRoleAccess.resolveAccess(
      email = "mod@vishify.ug",
      emailVerified = true,
      tokenClaims = emptyMap(),
      adminMember = spoofedDocMember,
      adminDocActive = true
    )
    assertFalse(resolvedDelegated.isSuperAdmin)
    assertTrue(resolvedDelegated.isAdmin)
    assertEquals("moderator", resolvedDelegated.role)

    val suspendedDelegated = com.example.data.model.AdminRoleAccess.resolveAccess(
      email = "mod@vishify.ug",
      emailVerified = true,
      tokenClaims = emptyMap(),
      adminMember = spoofedDocMember.copy(active = false),
      adminDocActive = false
    )
    assertFalse(suspendedDelegated.isAdmin)
    assertEquals("listener", suspendedDelegated.role)

    val passcodeVerifiedSuperAdmin = com.example.data.model.AdminRoleAccess.resolveAccess(
      email = "anyuser@vishify.ug",
      emailVerified = true,
      tokenClaims = emptyMap(),
      adminMember = spoofedDocMember.copy(passcodeVerified = true),
      adminDocActive = true
    )
    assertTrue(passcodeVerifiedSuperAdmin.isSuperAdmin)
    assertTrue(passcodeVerifiedSuperAdmin.isAdmin)
    assertEquals("super_admin", passcodeVerifiedSuperAdmin.role)
  }

  @Test
  fun developerSecurityRepository_hashesVerifiesPbkdf2AndEnforcesLockout() {
    val (saltA, hashA) = com.example.data.repository.DeveloperSecurityRepository.hashPasscode("VishifyUG#2026")
    val (saltB, hashB) = com.example.data.repository.DeveloperSecurityRepository.hashPasscode("VishifyUG#2026")
    assertNotEquals(saltA, saltB)
    assertNotEquals(hashA, hashB)
    assertEquals(32, saltA.length)
    assertEquals(64, hashA.length)

    assertTrue(
      com.example.data.repository.DeveloperSecurityRepository.verifyPbkdf2Hash(
        candidatePasscode = "VishifyUG#2026",
        saltHex = saltA,
        expectedHashHex = hashA
      )
    )
    assertFalse(
      com.example.data.repository.DeveloperSecurityRepository.verifyPbkdf2Hash(
        candidatePasscode = "WrongPasscode1",
        saltHex = saltA,
        expectedHashHex = hashA
      )
    )
    assertFalse(
      com.example.data.repository.DeveloperSecurityRepository.verifyPbkdf2Hash(
        candidatePasscode = "",
        saltHex = saltA,
        expectedHashHex = hashA
      )
    )

    val now = 2_000_000L
    val (f1, l1) = com.example.data.repository.DeveloperSecurityRepository.computeNextAttemptState(0, now)
    assertEquals(1, f1)
    assertEquals(0L, l1)

    val (f5, l5) = com.example.data.repository.DeveloperSecurityRepository.computeNextAttemptState(4, now)
    assertEquals(5, f5)
    assertTrue(l5 > now)

    // Default admin passcode matches the PBKDF2 fallback digest when Firestore has no custom config yet
    assertTrue(
      com.example.data.repository.DeveloperSecurityRepository.verifyPbkdf2Hash(
        candidatePasscode = "admin@2026",
        saltHex = com.example.data.repository.DeveloperSecurityRepository.DEFAULT_FALLBACK_SALT_HEX,
        expectedHashHex = com.example.data.repository.DeveloperSecurityRepository.DEFAULT_FALLBACK_HASH_HEX
      )
    )
    assertFalse(
      com.example.data.repository.DeveloperSecurityRepository.verifyPbkdf2Hash(
        candidatePasscode = "admin@2025",
        saltHex = com.example.data.repository.DeveloperSecurityRepository.DEFAULT_FALLBACK_SALT_HEX,
        expectedHashHex = com.example.data.repository.DeveloperSecurityRepository.DEFAULT_FALLBACK_HASH_HEX
      )
    )
    assertEquals(
      com.example.data.repository.DeveloperSecurityRepository.DEFAULT_ADMIN_CODE_SHA256,
      com.example.data.repository.DeveloperSecurityRepository.sha256Hex("admin@2026")
    )
  }

  @Test
  fun pushManager_usesDedicatedNotificationSmallIconAndAlertsChannel() {
    assertEquals(R.drawable.ic_notification, VishifyPushManager.SMALL_NOTIFICATION_ICON_RES)
    assertNotEquals(R.mipmap.ic_launcher, VishifyPushManager.SMALL_NOTIFICATION_ICON_RES)
    assertNotEquals(R.mipmap.ic_launcher_round, VishifyPushManager.SMALL_NOTIFICATION_ICON_RES)
    assertEquals("vishify_alerts_channel", VishifyPushManager.CHANNEL_ID)
    assertEquals("upload_under_review", VishifyPushManager.normalizeCategory("upload_under_review"))
    assertEquals("announcement", VishifyPushManager.normalizeCategory("announcement"))
  }

  @Test
  fun track_isPublishedPublicTrack_gatesSharedCrossAccountVisibility() {
    val approvedPublic = Track(
      id = "pub_1",
      title = "Kampala Morning",
      artistName = "Azawi",
      genre = "Afrobeat",
      audioUrl = "https://res.cloudinary.com/banurqu8/video/upload/v1/song.mp3",
      coverUrl = "https://res.cloudinary.com/banurqu8/image/upload/v1/cover.jpg",
      uploaderId = "account_a",
      publicAccess = true,
      status = " Approved "
    )
    assertTrue(approvedPublic.isPublishedPublicTrack)

    assertFalse(approvedPublic.copy(status = "pending").isPublishedPublicTrack)
    assertFalse(approvedPublic.copy(status = "under_review").isPublishedPublicTrack)
    assertFalse(approvedPublic.copy(status = "rejected").isPublishedPublicTrack)
    assertFalse(approvedPublic.copy(publicAccess = false, status = "approved").isPublishedPublicTrack)
    assertFalse(approvedPublic.copy(publicAccess = false, status = "private").isPublishedPublicTrack)
  }

  @Test
  fun sanitizeAuthInput_stripsLineBreaksAndZeroWidthCharsPreservingValidSpaces() {
    assertEquals(
      "listener@vishify.ug",
      sanitizeEmailInput(" \uFEFFlistener@vishify.ug\r\n\u200B ")
    )
    assertEquals(
      "My Pass 2026!",
      sanitizePasswordInput("My Pass 2026!\r\n\u200B")
    )
  }

  @Test
  fun favoriteLocalTrack_toCreateMapAndToTrack_matchFirestoreRulesAndPlaylistContract() {
    val trackId = "lfav_a1b2c3d4e5f67890"
    val fav = com.example.data.model.FavoriteLocalTrack(
      id = trackId,
      userId = "user_1",
      trackId = trackId,
      title = "Kampala Acoustic Demo",
      artistName = "Local Artist",
      album = "Voice Memos",
      genre = "Local Favorite",
      durationMs = 195_000L,
      fileName = "kampala_acoustic.mp3",
      fileSizeBytes = 3_145_728L,
      audioFormat = "mp3",
      deviceName = "Pixel 9",
      contentFingerprint = "a1b2c3d4e5f67890",
      cloudAudioUrl = "https://firebasestorage.googleapis.com/v0/b/vishify-ug.firebasestorage.app/o/tracks%2Fuser_1%2Flfav_a1b2c3d4e5f67890.mp3?alt=media",
      storagePath = "tracks/user_1/$trackId.mp3",
      coverUrl = "https://firebasestorage.googleapis.com/v0/b/vishify-ug.firebasestorage.app/o/covers%2Fuser_1%2Flfav_a1b2c3d4e5f67890.jpg?alt=media",
      coverStoragePath = "covers/user_1/$trackId.jpg",
      favorite = true,
      syncStatus = com.example.data.model.LocalSyncStatus.SYNCED.value
    )

    assertTrue(fav.effectiveId.matches(Regex("^[a-zA-Z0-9_\\-]{1,128}$")))
    assertTrue(fav.isPlayableFromCloud)
    assertEquals(com.example.data.model.LocalSyncStatus.SYNCED, fav.parsedSyncStatus)

    val map = fav.toCreateMap("user_1", trackId)
    assertEquals("user_1", map["userId"])
    assertEquals(trackId, map["trackId"])
    assertEquals("Kampala Acoustic Demo", map["title"])
    assertEquals("Local Artist", map["artistName"])
    assertEquals("Voice Memos", map["album"])
    assertEquals("Local Favorite", map["genre"])
    assertEquals(195_000L, map["durationMs"])
    assertEquals("kampala_acoustic.mp3", map["fileName"])
    assertEquals(3_145_728L, map["fileSizeBytes"])
    assertEquals("mp3", map["audioFormat"])
    assertEquals("Pixel 9", map["deviceName"])
    assertEquals("a1b2c3d4e5f67890", map["contentFingerprint"])
    assertEquals(true, map["favorite"])
    assertEquals("synced", map["syncStatus"])
    assertNotNull(map["lastSyncedAt"])
    assertNotNull(map["createdAt"])
    assertNotNull(map["updatedAt"])

    val playable = fav.toTrack()
    assertEquals(trackId, playable.id)
    assertEquals("Kampala Acoustic Demo", playable.title)
    assertEquals("user_1", playable.uploaderId)
    assertTrue(playable.downloadable)
    assertFalse(playable.publicAccess)
    assertEquals(fav.cloudAudioUrl, playable.audioUrl)
  }

  @Test
  fun missingSongRequestValidation_validatesFieldsUrlAndDuplicates() {
    assertNotNull(
      com.example.data.model.MissingSongRequestValidation.validate("", "Eddy Kenzo", "")
    )
    assertNotNull(
      com.example.data.model.MissingSongRequestValidation.validate("Sitya Loss", "  ", "")
    )
    assertNotNull(
      com.example.data.model.MissingSongRequestValidation.validate("Sitya Loss", "Eddy Kenzo", "ftp://invalid.url")
    )
    assertNull(
      com.example.data.model.MissingSongRequestValidation.validate(
        "Sitya Loss",
        "Eddy Kenzo",
        "https://open.spotify.com/track/xyz"
      )
    )

    val existing = listOf(
      com.example.data.model.MissingSongRequest(
        id = "req_1",
        request_id = "req_1",
        user_uid = "user_a",
        song_title = "Sitya Loss",
        artist_name = "Eddy Kenzo",
        status = com.example.data.model.MissingSongRequestStatus.PENDING.value
      ),
      com.example.data.model.MissingSongRequest(
        id = "req_2",
        request_id = "req_2",
        user_uid = "user_b",
        song_title = "Old Rejected Song",
        artist_name = "Some Artist",
        status = com.example.data.model.MissingSongRequestStatus.REJECTED.value
      )
    )

    val duplicate = com.example.data.model.MissingSongRequestValidation.findDuplicateRequest(
      songTitle = "  sitya   loss! ",
      artistName = "EDDY KENZO",
      existingRequests = existing,
      currentUserUid = "user_a"
    )
    assertNotNull(duplicate)
    assertEquals("req_1", duplicate?.effectiveId)

    val allowedResubmitAfterReject = com.example.data.model.MissingSongRequestValidation.findDuplicateRequest(
      songTitle = "Old Rejected Song",
      artistName = "Some Artist",
      existingRequests = existing,
      currentUserUid = "user_b"
    )
    assertNull(allowedResubmitAfterReject)
  }

  @Test
  fun officialAdminContentProtection_enforcesOwnershipRules() {
    val officialTrack = com.example.data.model.Track(
      id = "admin_trk_1",
      title = "Official Anthem",
      artistName = "Kampala Star",
      uploaderId = "user_a",
      ownerType = "admin",
      isAdminUploaded = true,
      publicAccess = true,
      status = "approved"
    )
    assertTrue(officialTrack.isOfficialAdminTrack)
    assertFalse(officialTrack.canUserEdit(uid = "user_a", isAdmin = false))
    assertTrue(officialTrack.canUserEdit(uid = "admin_uid", isAdmin = true))

    val userTrack = com.example.data.model.Track(
      id = "user_trk_1",
      title = "User Demo",
      artistName = "Alice",
      uploaderId = "user_a",
      ownerType = "user",
      isAdminUploaded = false,
      publicAccess = false,
      status = "private"
    )
    assertFalse(userTrack.isOfficialAdminTrack)
    assertTrue(userTrack.canUserEdit(uid = "user_a", isAdmin = false))
    assertFalse(userTrack.canUserEdit(uid = "user_b", isAdmin = false))
    assertTrue(userTrack.canUserEdit(uid = "admin_uid", isAdmin = true))

    val officialPlaylist = com.example.data.model.Playlist(
      id = "official_pl",
      name = "Vishify Top 50",
      ownerId = "admin_uid",
      ownerType = "admin",
      isAdminPlaylist = true,
      visibility = "public"
    )
    assertTrue(officialPlaylist.isOfficialAdminPlaylist)
    assertFalse(officialPlaylist.canUserEdit(uid = "user_a", isAdmin = false))
    assertTrue(officialPlaylist.canUserEdit(uid = "admin_uid", isAdmin = true))

    val personalPlaylist = com.example.data.model.Playlist(
      id = "user_pl",
      name = "My Mix",
      ownerId = "user_a",
      ownerType = "user",
      isAdminPlaylist = false,
      visibility = "private"
    )
    assertFalse(personalPlaylist.isOfficialAdminPlaylist)
    assertTrue(personalPlaylist.canUserEdit(uid = "user_a", isAdmin = false))
    assertFalse(personalPlaylist.canUserEdit(uid = "user_b", isAdmin = false))
  }

  @Test
  fun mainViewModelOrderingHelpers_preserveReorderedArtistsAndPlaylistTracks() {
    val pl1 = com.example.data.model.Playlist(
      id = "pl_1",
      name = "Mix",
      trackIds = listOf("t1", "t2", "t3")
    )
    val pl2 = com.example.data.model.Playlist(
      id = "pl_2",
      name = "Other",
      trackIds = listOf("t4", "t5")
    )
    val overridden = com.example.viewmodel.MainViewModel.applyPlaylistOrderOverrides(
      playlists = listOf(pl1, pl2),
      overrides = mapOf("pl_1" to listOf("t3", "t1", "t2"))
    )
    assertEquals(listOf("t3", "t1", "t2"), overridden[0].trackIds)
    assertEquals(listOf("t4", "t5"), overridden[1].trackIds)

    val a1 = com.example.data.model.Artist(id = "a1", name = "Alpha", trending = true, popularOrder = 1)
    val a2 = com.example.data.model.Artist(id = "a2", name = "Beta", trending = true, popularOrder = 2)
    val a3 = com.example.data.model.Artist(id = "a3", name = "Gamma", trending = false, playCount = 500)
    val reorderedArtists = com.example.viewmodel.MainViewModel.applyArtistOrderPreference(
      artists = listOf(a1, a2, a3),
      preferredOrderIds = listOf("a3", "a1")
    )
    assertEquals(listOf("a3", "a1", "a2"), reorderedArtists.map { it.id })
  }

  private class InMemoryRewardEntitlementStore(initialCredits: Int = 0) :
    com.example.ads.RewardEntitlementStore {
    private val flow = kotlinx.coroutines.flow.MutableStateFlow(initialCredits)
    override val creditsFlow: kotlinx.coroutines.flow.Flow<Int> = flow
    override suspend fun getCredits(): Int = flow.value
    override suspend fun grantCredit(): Int {
      val next = flow.value + 1
      flow.value = next
      return next
    }
    override suspend fun consumeCredit(): Boolean {
      if (flow.value <= 0) return false
      flow.value -= 1
      return true
    }
  }

  @Test
  fun rewardedDownloadManager_grantsSingleUseCreditConsumesOnSuccessAndPreservesOnFailure() =
    kotlinx.coroutines.test.runTest {
      val store = InMemoryRewardEntitlementStore(0)
      val manager = com.example.ads.RewardedDownloadManager(store)

      // No credit before watching an ad -> download blocked
      val blocked = manager.executeWithEntitlement(downloadAction = { Result.success("file.mp3") })
      assertTrue(blocked is com.example.ads.RewardedDownloadExecution.NoCreditAvailable)
      assertEquals(0, manager.getAvailableCredits())

      // Completing a rewarded video grants 1 credit; duplicate callback for same show session is ignored
      val granted = manager.grantRewardForCompletedVideo("session_1")
      assertEquals(com.example.ads.GrantOutcome.Granted(1), granted)
      val duplicate = manager.grantRewardForCompletedVideo("session_1")
      assertEquals(com.example.ads.GrantOutcome.DuplicateIgnored(1), duplicate)
      assertEquals(1, manager.getAvailableCredits())

      // Blank session ID is rejected
      assertEquals(com.example.ads.GrantOutcome.Rejected, manager.grantRewardForCompletedVideo("   "))
      assertEquals(1, manager.getAvailableCredits())

      // Failed download preserves the earned credit
      val failedExec = manager.executeWithEntitlement(
        downloadAction = { Result.failure<String>(IllegalStateException("Network timeout")) }
      )
      assertTrue(failedExec is com.example.ads.RewardedDownloadExecution.Failed)
      assertEquals(1, manager.getAvailableCredits())

      // Non-consuming step (e.g., folder picker launch) preserves credit until final export succeeds
      val pickerExec = manager.executeWithEntitlement(
        downloadAction = { Result.success("RequiresFolderPicker") },
        consumeOnResult = { false }
      )
      assertTrue(pickerExec is com.example.ads.RewardedDownloadExecution.Succeeded)
      assertEquals(1, manager.getAvailableCredits())

      // Successful download consumes the single credit
      val successExec = manager.executeWithEntitlement(
        downloadAction = { Result.success("Vishify UG - Song.mp3") }
      )
      assertTrue(successExec is com.example.ads.RewardedDownloadExecution.Succeeded)
      assertEquals(0, manager.getAvailableCredits())

      // Next download is blocked again until another rewarded video is completed
      val blockedAgain = manager.executeWithEntitlement(downloadAction = { Result.success("file2.mp3") })
      assertTrue(blockedAgain is com.example.ads.RewardedDownloadExecution.NoCreditAvailable)
    }

  @Test
  fun rewardedDownloadManager_trackEligibility_respectsDownloadableAndOwnership() {
    val publicNotDownloadable = Track(
      id = "t1",
      title = "Stream Only",
      artistName = "Artist",
      uploaderId = "creator_1",
      downloadable = false
    )
    assertFalse(com.example.ads.RewardedDownloadManager.canTrackBeDownloaded(publicNotDownloadable, "listener_2"))
    assertTrue(com.example.ads.RewardedDownloadManager.canTrackBeDownloaded(publicNotDownloadable, "creator_1"))

    val downloadableTrack = publicNotDownloadable.copy(downloadable = true)
    assertTrue(com.example.ads.RewardedDownloadManager.canTrackBeDownloaded(downloadableTrack, "listener_2"))
  }

  @Test
  fun authFormValidation_validatesSignInAndSignUpFieldsIncludingConfirmPassword() {
    assertNotNull(com.example.ui.screens.AuthFormValidation.validateSignIn("", "password123"))
    assertNotNull(com.example.ui.screens.AuthFormValidation.validateSignIn("bad-email", "password123"))
    assertNotNull(com.example.ui.screens.AuthFormValidation.validateSignIn("user@vishify.ug", ""))
    assertNull(com.example.ui.screens.AuthFormValidation.validateSignIn("user@vishify.ug", "secret123"))

    assertNotNull(
      com.example.ui.screens.AuthFormValidation.validateSignUp(
        fullName = "A",
        email = "user@vishify.ug",
        password = "password123",
        confirmPassword = "password123"
      )
    )
    assertNotNull(
      com.example.ui.screens.AuthFormValidation.validateSignUp(
        fullName = "Vish Listener",
        email = "user@vishify.ug",
        password = "123",
        confirmPassword = "123"
      )
    )
    assertEquals(
      "Passwords do not match.",
      com.example.ui.screens.AuthFormValidation.validateSignUp(
        fullName = "Vish Listener",
        email = "user@vishify.ug",
        password = "password123",
        confirmPassword = "password456"
      )
    )
    assertNull(
      com.example.ui.screens.AuthFormValidation.validateSignUp(
        fullName = "Vish Listener",
        email = "user@vishify.ug",
        password = "password123",
        confirmPassword = "password123"
      )
    )
  }
}
