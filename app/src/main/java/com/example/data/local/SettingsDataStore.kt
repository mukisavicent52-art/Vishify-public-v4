package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.EqualizerPreset
import com.example.data.model.UserSettings
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

data class AuthRememberPreferences(
    val rememberMe: Boolean = true,
    val rememberedEmail: String = ""
)

data class FloatingBubblePreferences(
    val xFraction: Float = 1f,
    val yFraction: Float = 0.62f,
    val isMinimized: Boolean = false
)

object AuthSessionPolicy {
    fun shouldSignOutOnAppLaunch(
        isFreshTaskLaunch: Boolean,
        launchSessionEvaluated: Boolean,
        rememberMe: Boolean,
        hasSignedInUser: Boolean
    ): Boolean = isFreshTaskLaunch && !launchSessionEvaluated && !rememberMe && hasSignedInUser

    fun resolveEmailForPersistence(rememberMe: Boolean, candidateEmail: String?): String? =
        if (rememberMe) candidateEmail?.trim()?.takeIf { it.isNotBlank() } else null
}

private val Context.vishifyDataStore: DataStore<Preferences> by preferencesDataStore(name = "vishify_settings")

class SettingsDataStore(private val context: Context) {
    private object Keys {
        val STREAMING_QUALITY = stringPreferencesKey("streaming_quality")
        val HIGH_QUALITY_AUDIO = booleanPreferencesKey("high_quality_audio")
        val GAPLESS_PLAYBACK = booleanPreferencesKey("gapless_playback")
        val AUTOPLAY = booleanPreferencesKey("autoplay")
        val WIFI_ONLY = booleanPreferencesKey("wifi_only")
        val EXPLICIT_FILTER = booleanPreferencesKey("explicit_content_filter")
        val NOTIFICATIONS_ENABLED = booleanPreferencesKey("notifications_enabled")
        val DARK_MODE_ENABLED = booleanPreferencesKey("dark_mode_enabled")
        val CROSSFADE_DURATION_SEC = intPreferencesKey("crossfade_duration_sec")
        val EQUALIZER_ENABLED = booleanPreferencesKey("equalizer_enabled")
        val EQUALIZER_PRESET = stringPreferencesKey("equalizer_preset")
        val EQUALIZER_BAND_GAINS = stringPreferencesKey("equalizer_band_gains")
        val BASS_BOOST_STRENGTH = intPreferencesKey("bass_boost_strength")
        val REMEMBER_ME_ENABLED = booleanPreferencesKey("remember_me_enabled")
        val REMEMBERED_EMAIL = stringPreferencesKey("remembered_email")
        val LYRICS_FONT_SIZE_LEVEL = intPreferencesKey("lyrics_font_size_level")
        val LYRICS_SIMPLE_MODE = booleanPreferencesKey("lyrics_simple_mode")
        val REQUEST_BUBBLE_X_FRACTION = floatPreferencesKey("request_bubble_x_fraction")
        val REQUEST_BUBBLE_Y_FRACTION = floatPreferencesKey("request_bubble_y_fraction")
        val REQUEST_BUBBLE_MINIMIZED = booleanPreferencesKey("request_bubble_minimized")
        val LOCAL_ARTIST_ORDER_IDS = stringPreferencesKey("local_artist_order_ids")
        val REWARDED_DOWNLOAD_CREDITS = intPreferencesKey("rewarded_download_credits")
        val PENDING_FIRST_SIGNUP_GUIDE_UID = stringPreferencesKey("pending_first_signup_guide_uid")
        val COMPLETED_FEATURE_GUIDE_UIDS = stringPreferencesKey("completed_feature_guide_uids")
        val ADMIN_DASHBOARD_TILE_ORDER = stringPreferencesKey("admin_dashboard_tile_order")
    }

    val authRememberFlow: Flow<AuthRememberPreferences> = context.vishifyDataStore.data.map { prefs ->
        val enabled = prefs[Keys.REMEMBER_ME_ENABLED] ?: true
        AuthRememberPreferences(
            rememberMe = enabled,
            rememberedEmail = if (enabled) (prefs[Keys.REMEMBERED_EMAIL] ?: "") else ""
        )
    }

    val floatingBubbleFlow: Flow<FloatingBubblePreferences> = context.vishifyDataStore.data.map { prefs ->
        FloatingBubblePreferences(
            xFraction = (prefs[Keys.REQUEST_BUBBLE_X_FRACTION] ?: 1f).coerceIn(0f, 1f),
            yFraction = (prefs[Keys.REQUEST_BUBBLE_Y_FRACTION] ?: 0.62f).coerceIn(0.05f, 0.92f),
            isMinimized = prefs[Keys.REQUEST_BUBBLE_MINIMIZED] ?: false
        )
    }

    val localArtistOrderFlow: Flow<List<String>> = context.vishifyDataStore.data.map { prefs ->
        prefs[Keys.LOCAL_ARTIST_ORDER_IDS]
            ?.split(",")
            ?.map { it.trim() }
            ?.filter { it.isNotEmpty() }
            ?: emptyList()
    }

    val rewardedDownloadCreditsFlow: Flow<Int> = context.vishifyDataStore.data.map { prefs ->
        (prefs[Keys.REWARDED_DOWNLOAD_CREDITS] ?: 0).coerceAtLeast(0)
    }

    val pendingFirstSignupGuideUidFlow: Flow<String?> = context.vishifyDataStore.data.map { prefs ->
        prefs[Keys.PENDING_FIRST_SIGNUP_GUIDE_UID]?.takeIf { it.isNotBlank() }
    }

    val completedFeatureGuideUidsFlow: Flow<Set<String>> = context.vishifyDataStore.data.map { prefs ->
        prefs[Keys.COMPLETED_FEATURE_GUIDE_UIDS]
            ?.split(",")
            ?.map { it.trim() }
            ?.filter { it.isNotEmpty() }
            ?.toSet()
            ?: emptySet()
    }

    val adminDashboardTileOrderFlow: Flow<List<String>> = context.vishifyDataStore.data.map { prefs ->
        prefs[Keys.ADMIN_DASHBOARD_TILE_ORDER]
            ?.split(",")
            ?.map { it.trim() }
            ?.filter { it.isNotEmpty() }
            ?: emptyList()
    }

    val settingsFlow: Flow<UserSettings> = context.vishifyDataStore.data.map { prefs ->
        val preset = EqualizerPreset.fromName(prefs[Keys.EQUALIZER_PRESET])
        val parsedGains = parseBandGains(prefs[Keys.EQUALIZER_BAND_GAINS]) ?: preset.bandGainsDb
        UserSettings(
            streamingQuality = prefs[Keys.STREAMING_QUALITY] ?: "High (320 kbps)",
            highQualityAudio = prefs[Keys.HIGH_QUALITY_AUDIO] ?: true,
            gaplessPlayback = prefs[Keys.GAPLESS_PLAYBACK] ?: true,
            autoplay = prefs[Keys.AUTOPLAY] ?: true,
            wifiOnly = prefs[Keys.WIFI_ONLY] ?: false,
            explicitContentFilter = prefs[Keys.EXPLICIT_FILTER] ?: false,
            notificationsEnabled = prefs[Keys.NOTIFICATIONS_ENABLED] ?: true,
            darkModeEnabled = prefs[Keys.DARK_MODE_ENABLED] ?: true,
            crossfadeDurationSec = (prefs[Keys.CROSSFADE_DURATION_SEC] ?: 3).coerceIn(0, 12),
            equalizerEnabled = prefs[Keys.EQUALIZER_ENABLED] ?: false,
            equalizerPreset = preset.name,
            equalizerBandGainsDb = parsedGains,
            bassBoostStrength = (prefs[Keys.BASS_BOOST_STRENGTH] ?: preset.bassBoostStrength).coerceIn(0, 1000),
            lyricsFontSizeLevel = (prefs[Keys.LYRICS_FONT_SIZE_LEVEL] ?: 1).coerceIn(0, 3),
            lyricsSimpleMode = prefs[Keys.LYRICS_SIMPLE_MODE] ?: false
        )
    }

    private fun parseBandGains(raw: String?): List<Float>? {
        if (raw.isNullOrBlank()) return null
        val values = raw.split(",").mapNotNull { it.trim().toFloatOrNull()?.coerceIn(-12f, 12f) }
        return if (values.size == 5) values else null
    }

    suspend fun updateStreamingQuality(quality: String) {
        context.vishifyDataStore.edit { it[Keys.STREAMING_QUALITY] = quality }
    }

    suspend fun updateHighQualityAudio(enabled: Boolean) {
        context.vishifyDataStore.edit { it[Keys.HIGH_QUALITY_AUDIO] = enabled }
    }

    suspend fun updateGaplessPlayback(enabled: Boolean) {
        context.vishifyDataStore.edit { it[Keys.GAPLESS_PLAYBACK] = enabled }
    }

    suspend fun updateAutoplay(enabled: Boolean) {
        context.vishifyDataStore.edit { it[Keys.AUTOPLAY] = enabled }
    }

    suspend fun updateWifiOnly(enabled: Boolean) {
        context.vishifyDataStore.edit { it[Keys.WIFI_ONLY] = enabled }
    }

    suspend fun updateExplicitFilter(enabled: Boolean) {
        context.vishifyDataStore.edit { it[Keys.EXPLICIT_FILTER] = enabled }
    }

    suspend fun updateNotificationsEnabled(enabled: Boolean) {
        context.vishifyDataStore.edit { it[Keys.NOTIFICATIONS_ENABLED] = enabled }
    }

    suspend fun updateDarkModeEnabled(enabled: Boolean) {
        context.vishifyDataStore.edit { it[Keys.DARK_MODE_ENABLED] = enabled }
    }

    suspend fun updateCrossfadeDurationSec(seconds: Int) {
        context.vishifyDataStore.edit { it[Keys.CROSSFADE_DURATION_SEC] = seconds.coerceIn(0, 12) }
    }

    suspend fun updateEqualizerEnabled(enabled: Boolean) {
        context.vishifyDataStore.edit { it[Keys.EQUALIZER_ENABLED] = enabled }
    }

    suspend fun selectEqualizerPreset(preset: EqualizerPreset) {
        context.vishifyDataStore.edit { prefs ->
            prefs[Keys.EQUALIZER_ENABLED] = preset != EqualizerPreset.NORMAL || (prefs[Keys.EQUALIZER_ENABLED] ?: true)
            prefs[Keys.EQUALIZER_PRESET] = preset.name
            prefs[Keys.EQUALIZER_BAND_GAINS] = preset.bandGainsDb.joinToString(",")
            prefs[Keys.BASS_BOOST_STRENGTH] = preset.bassBoostStrength
        }
    }

    suspend fun updateEqualizerBandGains(gainsDb: List<Float>) {
        val normalized = List(5) { idx -> (gainsDb.getOrNull(idx) ?: 0f).coerceIn(-12f, 12f) }
        context.vishifyDataStore.edit { prefs ->
            prefs[Keys.EQUALIZER_ENABLED] = true
            prefs[Keys.EQUALIZER_PRESET] = EqualizerPreset.CUSTOM.name
            prefs[Keys.EQUALIZER_BAND_GAINS] = normalized.joinToString(",")
        }
    }

    suspend fun updateBassBoostStrength(strength: Int) {
        val clamped = strength.coerceIn(0, 1000)
        context.vishifyDataStore.edit { prefs ->
            prefs[Keys.EQUALIZER_ENABLED] = true
            prefs[Keys.EQUALIZER_PRESET] = EqualizerPreset.CUSTOM.name
            prefs[Keys.BASS_BOOST_STRENGTH] = clamped
        }
    }

    suspend fun persistAuthRememberState(enabled: Boolean, email: String? = null) {
        withContext(NonCancellable) {
            context.vishifyDataStore.edit { prefs ->
                prefs[Keys.REMEMBER_ME_ENABLED] = enabled
                val resolvedEmail = AuthSessionPolicy.resolveEmailForPersistence(enabled, email)
                if (resolvedEmail != null) {
                    prefs[Keys.REMEMBERED_EMAIL] = resolvedEmail
                } else if (!enabled) {
                    prefs.remove(Keys.REMEMBERED_EMAIL)
                }
            }
        }
    }

    suspend fun updateRememberMe(enabled: Boolean) {
        withContext(NonCancellable) {
            context.vishifyDataStore.edit { prefs ->
                prefs[Keys.REMEMBER_ME_ENABLED] = enabled
                if (!enabled) {
                    prefs.remove(Keys.REMEMBERED_EMAIL)
                }
            }
        }
    }

    suspend fun saveRememberedEmail(email: String) {
        val clean = email.trim()
        withContext(NonCancellable) {
            context.vishifyDataStore.edit { prefs ->
                if (prefs[Keys.REMEMBER_ME_ENABLED] != false && clean.isNotBlank()) {
                    prefs[Keys.REMEMBERED_EMAIL] = clean
                } else if (clean.isBlank()) {
                    prefs.remove(Keys.REMEMBERED_EMAIL)
                }
            }
        }
    }

    suspend fun clearRememberedEmail() {
        withContext(NonCancellable) {
            context.vishifyDataStore.edit { prefs ->
                prefs.remove(Keys.REMEMBERED_EMAIL)
            }
        }
    }

    suspend fun updateLyricsFontSizeLevel(level: Int) {
        context.vishifyDataStore.edit { prefs ->
            prefs[Keys.LYRICS_FONT_SIZE_LEVEL] = level.coerceIn(0, 3)
        }
    }

    suspend fun updateLyricsSimpleMode(enabled: Boolean) {
        context.vishifyDataStore.edit { prefs ->
            prefs[Keys.LYRICS_SIMPLE_MODE] = enabled
        }
    }

    suspend fun updateFloatingBubbleState(
        xFraction: Float,
        yFraction: Float,
        isMinimized: Boolean
    ) {
        context.vishifyDataStore.edit { prefs ->
            prefs[Keys.REQUEST_BUBBLE_X_FRACTION] = xFraction.coerceIn(0f, 1f)
            prefs[Keys.REQUEST_BUBBLE_Y_FRACTION] = yFraction.coerceIn(0.05f, 0.92f)
            prefs[Keys.REQUEST_BUBBLE_MINIMIZED] = isMinimized
        }
    }

    suspend fun updateLocalArtistOrder(orderedArtistIds: List<String>) {
        val cleaned = orderedArtistIds.map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(200)
        context.vishifyDataStore.edit { prefs ->
            prefs[Keys.LOCAL_ARTIST_ORDER_IDS] = cleaned.joinToString(",")
        }
    }

    suspend fun grantRewardedDownloadCredit(): Int {
        var updatedCount = 0
        withContext(NonCancellable) {
            context.vishifyDataStore.edit { prefs ->
                val current = (prefs[Keys.REWARDED_DOWNLOAD_CREDITS] ?: 0).coerceAtLeast(0)
                updatedCount = (current + 1).coerceAtMost(99)
                prefs[Keys.REWARDED_DOWNLOAD_CREDITS] = updatedCount
            }
        }
        return updatedCount
    }

    suspend fun consumeRewardedDownloadCredit(): Boolean {
        var consumed = false
        withContext(NonCancellable) {
            context.vishifyDataStore.edit { prefs ->
                val current = (prefs[Keys.REWARDED_DOWNLOAD_CREDITS] ?: 0).coerceAtLeast(0)
                if (current > 0) {
                    prefs[Keys.REWARDED_DOWNLOAD_CREDITS] = current - 1
                    consumed = true
                }
            }
        }
        return consumed
    }

    suspend fun markFirstSignUpPending(uid: String) {
        val cleanUid = uid.trim()
        if (cleanUid.isBlank()) return
        withContext(NonCancellable) {
            context.vishifyDataStore.edit { prefs ->
                val completed = prefs[Keys.COMPLETED_FEATURE_GUIDE_UIDS]
                    ?.split(",")
                    ?.map { it.trim() }
                    ?.filter { it.isNotEmpty() }
                    ?.toSet()
                    ?: emptySet()
                if (cleanUid !in completed) {
                    prefs[Keys.PENDING_FIRST_SIGNUP_GUIDE_UID] = cleanUid
                }
            }
        }
    }

    suspend fun markFeatureGuideCompleted(uid: String) {
        val cleanUid = uid.trim()
        if (cleanUid.isBlank()) return
        withContext(NonCancellable) {
            context.vishifyDataStore.edit { prefs ->
                val updated = prefs[Keys.COMPLETED_FEATURE_GUIDE_UIDS]
                    ?.split(",")
                    ?.map { it.trim() }
                    ?.filter { it.isNotEmpty() }
                    ?.toMutableSet()
                    ?: mutableSetOf()
                updated.add(cleanUid)
                prefs[Keys.COMPLETED_FEATURE_GUIDE_UIDS] = updated.joinToString(",")
                if (prefs[Keys.PENDING_FIRST_SIGNUP_GUIDE_UID] == cleanUid) {
                    prefs.remove(Keys.PENDING_FIRST_SIGNUP_GUIDE_UID)
                }
            }
        }
    }

    suspend fun updateAdminDashboardTileOrder(orderedTileIds: List<String>) {
        val cleaned = orderedTileIds.map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(40)
        withContext(NonCancellable) {
            context.vishifyDataStore.edit { prefs ->
                prefs[Keys.ADMIN_DASHBOARD_TILE_ORDER] = cleaned.joinToString(",")
            }
        }
    }

    suspend fun resetAdminDashboardTileOrder() {
        withContext(NonCancellable) {
            context.vishifyDataStore.edit { prefs ->
                prefs.remove(Keys.ADMIN_DASHBOARD_TILE_ORDER)
            }
        }
    }
}
