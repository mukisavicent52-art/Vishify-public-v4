package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class TrackStatus(val value: String) {
    DRAFT("draft"),
    PENDING("pending"),
    UNDER_REVIEW("under_review"),
    APPROVED("approved"),
    UNPUBLISHED("unpublished"),
    REJECTED("rejected"),
    PRIVATE("private");

    companion object {
        fun fromRaw(raw: String): TrackStatus {
            val cleaned = raw.trim()
            return entries.firstOrNull { it.value.equals(cleaned, ignoreCase = true) } ?: PENDING
        }
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String = "",
    val avatarUrl: String? = null,
    val accountStatus: String = "active",
    val restrictionReason: String? = null,
    val restrictedAt: Timestamp? = null,
    val restrictedBy: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val isRestricted: Boolean
        get() = accountStatus.equals("restricted", ignoreCase = true)
}

@Keep
@IgnoreExtraProperties
data class MusicTrack(
    @DocumentId val id: String = "",
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val duration: Long = 0L,
    val genre: String = "Afrobeat",
    val coverUrl: String? = null,
    val audioUrl: String = "",
    val uploaderId: String = "",
    val ownerType: String = "",
    val ownerUid: String = "",
    val isAdminUploaded: Boolean = false,
    val publicAccess: Boolean = true,
    val downloadable: Boolean = true,
    val status: String = TrackStatus.PENDING.value,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toTrack(): Track = Track(
        id = id,
        title = title,
        artistName = artist,
        album = album,
        genre = genre,
        coverUrl = coverUrl,
        audioUrl = audioUrl,
        durationMs = duration,
        uploaderId = uploaderId,
        ownerType = ownerType,
        ownerUid = ownerUid,
        isAdminUploaded = isAdminUploaded,
        publicAccess = publicAccess,
        downloadable = downloadable,
        status = status,
        createdAt = createdAt,
        updatedAt = updatedAt
    )

    fun toCreateMap(
        resolvedUploaderId: String,
        resolvedStatus: String,
        isAdminOwner: Boolean = isAdminUploaded || ownerType.equals("admin", ignoreCase = true)
    ): Map<String, Any> = buildMap {
        put("title", title.trim().take(120))
        put("artistName", artist.trim().take(100))
        album.trim().take(120).takeIf { it.isNotEmpty() }?.let { put("album", it) }
        put("genre", genre.trim().take(60).ifEmpty { "Afrobeat" })
        coverUrl?.trim()?.takeIf { it.isNotBlank() }?.let { put("coverUrl", it.take(800)) }
        put("audioUrl", audioUrl.trim().take(1000))
        put("durationMs", duration.coerceIn(0L, 36_000_000L))
        put("uploaderId", resolvedUploaderId)
        put("ownerUid", ownerUid.ifBlank { resolvedUploaderId })
        put("ownerType", if (isAdminOwner) "admin" else "user")
        put("isAdminUploaded", isAdminOwner)
        put("publicAccess", publicAccess)
        put("instrumental", false)
        put("featured", false)
        put("trending", false)
        put("downloadable", downloadable)
        put("explicitContent", false)
        put("status", resolvedStatus)
        put("createdAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
    }
}

@Keep
@IgnoreExtraProperties
data class Track(
    @DocumentId val id: String = "",
    val title: String = "",
    val artistId: String? = null,
    val artistName: String = "",
    val albumId: String? = null,
    val album: String = "",
    val genreId: String? = null,
    val genre: String = "",
    val releaseDate: String? = null,
    val trackNumber: Int? = null,
    val description: String? = null,
    val explicitContent: Boolean = false,
    val audioQuality: String? = null,
    val coverUrl: String? = null,
    val artworkStorageRef: String? = null,
    val audioUrl: String = "",
    val durationMs: Long = 0L,
    val lyrics: String? = null,
    val lyricsRef: String? = null,
    val uploaderId: String = "",
    val ownerType: String = "",
    val ownerUid: String = "",
    val isAdminUploaded: Boolean = false,
    val publicAccess: Boolean = false,
    val instrumental: Boolean = false,
    val featured: Boolean = false,
    val trending: Boolean = false,
    val trendingOrder: Int? = null,
    val downloadable: Boolean = false,
    val playCount: Long = 0L,
    val status: String = TrackStatus.PENDING.value,
    val rejectionReason: String? = null,
    val audioPublicId: String? = null,
    val coverPublicId: String? = null,
    val audioFormat: String? = null,
    val audioBytes: Long? = null,
    val songCode: String? = null,
    val audioAssetId: String? = null,
    val coverAssetId: String? = null,
    val artistCode: String? = null,
    val lyricsCode: String? = null,
    val lyricsStatus: String? = null,
    val primaryArtistId: String? = null,
    val artists: List<TrackArtistCredit> = emptyList(),
    val coverSourceUrl: String? = null,
    val coverSourceProvider: String? = null,
    val coverAttribution: String? = null,
    val originalSongId: String? = null,
    val isRemix: Boolean = false,
    val remixCreator: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val parsedStatus: TrackStatus get() = TrackStatus.fromRaw(status)

    val resolvedPrimaryArtistId: String?
        get() = primaryArtistId?.takeIf { it.isNotBlank() }
            ?: artists.firstOrNull { it.isPrimary }?.artistId?.takeIf { it.isNotBlank() }
            ?: artistId?.takeIf { it.isNotBlank() }

    val displayArtistsText: String
        get() = TrackArtistFormatter.formatDisplayNames(artists, artistName)

    fun resolvedArtistCredits(): List<TrackArtistCredit> =
        TrackArtistFormatter.creditsForTrack(this)

    fun includesArtist(targetArtistId: String?, targetArtistName: String?): Boolean =
        TrackArtistFormatter.trackIncludesArtist(this, targetArtistId, targetArtistName)

    /**
     * Explicit ownership classification distinguishing administrator-uploaded official songs
     * from listener-created uploads.
     */
    val isOfficialAdminTrack: Boolean
        get() = isAdminUploaded || ownerType.equals("admin", ignoreCase = true)

    val resolvedOwnerType: String
        get() = if (isOfficialAdminTrack) "admin" else "user"

    fun isOwnedByUser(uid: String?): Boolean =
        !uid.isNullOrBlank() && (uploaderId == uid || ownerUid == uid)

    fun canUserEdit(uid: String?, isAdmin: Boolean): Boolean =
        isAdmin || (!isOfficialAdminTrack && isOwnedByUser(uid))

    /**
     * Shared public catalogue visibility contract enforced identically across Listener APK,
     * Admin APK, and Firestore Security Rules.
     */
    val isPublishedPublicTrack: Boolean
        get() = publicAccess && parsedStatus == TrackStatus.APPROVED

    fun toMusicTrack(): MusicTrack = MusicTrack(
        id = id,
        title = title,
        artist = artistName,
        album = album,
        duration = durationMs,
        genre = genre,
        coverUrl = coverUrl,
        audioUrl = audioUrl,
        uploaderId = uploaderId,
        ownerType = resolvedOwnerType,
        ownerUid = ownerUid.ifBlank { uploaderId },
        isAdminUploaded = isOfficialAdminTrack,
        publicAccess = publicAccess,
        downloadable = downloadable,
        status = status,
        createdAt = createdAt,
        updatedAt = updatedAt
    )

    fun toCreateMap(): Map<String, Any> = buildMap {
        put("title", title.trim().take(120))
        artistId?.trim()?.takeIf { it.isNotBlank() }?.let { put("artistId", it.take(128)) }
        put("artistName", artistName.trim().take(100))
        albumId?.trim()?.takeIf { it.isNotBlank() }?.let { put("albumId", it.take(128)) }
        album.trim().take(120).takeIf { it.isNotEmpty() }?.let { put("album", it) }
        genreId?.trim()?.takeIf { it.isNotBlank() }?.let { put("genreId", it.take(128)) }
        put("genre", genre.trim().take(60))
        releaseDate?.trim()?.takeIf { it.isNotBlank() }?.let { put("releaseDate", it.take(40)) }
        trackNumber?.takeIf { it in 1..999 }?.let { put("trackNumber", it) }
        description?.trim()?.takeIf { it.isNotBlank() }?.let { put("description", it.take(1000)) }
        put("explicitContent", explicitContent)
        audioQuality?.trim()?.takeIf { it.isNotBlank() }?.let { put("audioQuality", it.take(60)) }
        coverUrl?.trim()?.takeIf { it.isNotBlank() }?.let { put("coverUrl", it.take(800)) }
        artworkStorageRef?.trim()?.takeIf { it.isNotBlank() }?.let { put("artworkStorageRef", it.take(500)) }
        put("audioUrl", audioUrl.trim().take(1000))
        put("durationMs", durationMs.coerceIn(0L, 36_000_000L))
        lyrics?.trim()?.takeIf { it.isNotBlank() }?.let { put("lyrics", it.take(20000)) }
        lyricsRef?.trim()?.takeIf { it.isNotBlank() }?.let { put("lyricsRef", it.take(500)) }
        put("uploaderId", uploaderId)
        put("ownerUid", ownerUid.ifBlank { uploaderId })
        put("ownerType", resolvedOwnerType)
        put("isAdminUploaded", isOfficialAdminTrack)
        put("publicAccess", publicAccess)
        put("instrumental", instrumental)
        put("featured", featured)
        put("trending", trending)
        trendingOrder?.takeIf { it in 0..10_000 }?.let { put("trendingOrder", it) }
        put("downloadable", downloadable)
        if (playCount > 0L) put("playCount", playCount)
        put("status", status)
        rejectionReason?.trim()?.takeIf { it.isNotBlank() }?.let { put("rejectionReason", it.take(300)) }
        audioPublicId?.trim()?.takeIf { it.isNotBlank() }?.let { put("audioPublicId", it.take(300)) }
        coverPublicId?.trim()?.takeIf { it.isNotBlank() }?.let { put("coverPublicId", it.take(300)) }
        audioFormat?.trim()?.takeIf { it.isNotBlank() }?.let { put("audioFormat", it.take(24)) }
        audioBytes?.takeIf { it > 0L }?.let { put("audioBytes", it) }
        songCode?.trim()?.takeIf { it.isNotBlank() }?.let { put("songCode", it.uppercase().take(32)) }
        audioAssetId?.trim()?.takeIf { it.isNotBlank() }?.let { put("audioAssetId", it.uppercase().take(32)) }
        coverAssetId?.trim()?.takeIf { it.isNotBlank() }?.let { put("coverAssetId", it.uppercase().take(32)) }
        artistCode?.trim()?.takeIf { it.isNotBlank() }?.let { put("artistCode", it.uppercase().take(32)) }
        lyricsCode?.trim()?.takeIf { it.isNotBlank() }?.let { put("lyricsCode", it.uppercase().take(32)) }
        lyricsStatus?.trim()?.takeIf { it.isNotBlank() }?.let { put("lyricsStatus", it.lowercase().take(24)) }
        resolvedPrimaryArtistId?.let { put("primaryArtistId", it.take(128)) }
        if (artists.isNotEmpty()) {
            put("artists", TrackArtistFormatter.normalizeCredits(artists).map { it.toMap() })
        }
        coverSourceUrl?.trim()?.takeIf { it.isNotBlank() }?.let { put("coverSourceUrl", it.take(1000)) }
        coverSourceProvider?.trim()?.takeIf { it.isNotBlank() }?.let { put("coverSourceProvider", it.take(80)) }
        coverAttribution?.trim()?.takeIf { it.isNotBlank() }?.let { put("coverAttribution", it.take(240)) }
        originalSongId?.trim()?.takeIf { it.isNotBlank() }?.let { put("originalSongId", it.take(128)) }
        if (isRemix) put("isRemix", true)
        remixCreator?.trim()?.takeIf { it.isNotBlank() }?.let { put("remixCreator", it.take(120)) }
        put("createdAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
    }

    companion object {
        fun fromDocumentSnapshot(doc: DocumentSnapshot): Track? {
            if (!doc.exists()) return null
            val base = runCatching {
                doc.toObject(Track::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }.getOrNull() ?: return null

            val resolvedArtist = base.artistName.trim().ifEmpty {
                doc.getString("artist")?.trim().orEmpty()
            }
            val resolvedDurationMs = if (base.durationMs > 0L) {
                base.durationMs
            } else {
                (doc.getLong("duration") ?: 0L).coerceAtLeast(0L)
            }
            val resolvedPublic = doc.getBoolean("publicAccess")
                ?: doc.getBoolean("published")
                ?: base.publicAccess
            val rawStatus = doc.getString("status")?.trim()?.lowercase().orEmpty()
            val normalizedStatus = if (rawStatus.isNotEmpty()) {
                TrackStatus.fromRaw(rawStatus).value
            } else {
                base.parsedStatus.value
            }
            val resolvedCover = (doc.getString("coverUrl") ?: base.coverUrl)
                ?.trim()
                ?.takeIf { it.isNotEmpty() }
            val resolvedIsAdminUploaded = doc.getBoolean("isAdminUploaded")
                ?: base.isAdminUploaded
                || doc.getString("ownerType").equals("admin", ignoreCase = true)
            val resolvedOwnerType = (doc.getString("ownerType") ?: base.ownerType)
                .trim()
                .lowercase()
                .ifEmpty { if (resolvedIsAdminUploaded) "admin" else "user" }
            val resolvedOwnerUid = (doc.getString("ownerUid") ?: base.ownerUid)
                .trim()
                .ifEmpty { base.uploaderId }
            val rawArtistsList = doc.get("artists") as? List<*>
            val parsedArtists = rawArtistsList?.mapNotNull { entry ->
                (entry as? Map<*, *>)?.let { TrackArtistCredit.fromMap(it) }
            }.orEmpty().let { TrackArtistFormatter.normalizeCredits(it) }
            val resolvedPrimaryArtistId = (doc.getString("primaryArtistId") ?: base.primaryArtistId)
                ?.trim()
                ?.takeIf { it.isNotEmpty() }
                ?: parsedArtists.firstOrNull { it.isPrimary }?.artistId?.takeIf { it.isNotBlank() }
                ?: base.artistId?.takeIf { it.isNotBlank() }

            return base.copy(
                id = base.id.ifBlank { doc.id },
                title = base.title.trim(),
                artistName = resolvedArtist,
                genre = base.genre.trim().ifEmpty { "Afrobeat" },
                coverUrl = resolvedCover,
                audioUrl = base.audioUrl.trim(),
                durationMs = resolvedDurationMs,
                ownerType = resolvedOwnerType,
                ownerUid = resolvedOwnerUid,
                isAdminUploaded = resolvedIsAdminUploaded,
                publicAccess = resolvedPublic,
                status = normalizedStatus,
                primaryArtistId = resolvedPrimaryArtistId,
                artists = parsedArtists
            )
        }
    }
}

@Keep
@IgnoreExtraProperties
data class Artist(
    @DocumentId val id: String = "",
    val name: String = "",
    val imageUrl: String? = null,
    val biography: String = "",
    val country: String? = null,
    val primaryGenre: String = "",
    val published: Boolean = true,
    val verified: Boolean = false,
    val trending: Boolean = false,
    val popularOrder: Int? = null,
    val playCount: Long = 0L,
    val artistCode: String? = null,
    val imageAssetId: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(): Map<String, Any> = buildMap {
        put("name", name.trim().take(100))
        imageUrl?.takeIf { it.isNotBlank() }?.let { put("imageUrl", it.take(600)) }
        put("biography", biography.trim().take(2000))
        country?.trim()?.takeIf { it.isNotEmpty() }?.let { put("country", it.take(80)) }
        put("primaryGenre", primaryGenre.trim().take(60))
        put("published", published)
        put("verified", verified)
        put("trending", trending)
        popularOrder?.takeIf { it in 0..10_000 }?.let { put("popularOrder", it) }
        if (playCount > 0L) put("playCount", playCount)
        artistCode?.trim()?.takeIf { it.isNotBlank() }?.let { put("artistCode", it.uppercase().take(32)) }
        imageAssetId?.trim()?.takeIf { it.isNotBlank() }?.let { put("imageAssetId", it.uppercase().take(32)) }
        put("createdAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
    }
}

@Keep
@IgnoreExtraProperties
data class Playlist(
    @DocumentId val id: String = "",
    val name: String = "",
    val description: String = "",
    val coverUrl: String? = null,
    val trackIds: List<String> = emptyList(),
    val ownerId: String = "",
    val ownerName: String = "",
    val visibility: String = "private",
    val ownerType: String = "",
    val isAdminPlaylist: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val isOfficialAdminPlaylist: Boolean
        get() = isAdminPlaylist || ownerType.equals("admin", ignoreCase = true)

    val resolvedOwnerType: String
        get() = if (isOfficialAdminPlaylist) "admin" else "user"

    fun canUserEdit(uid: String?, isAdmin: Boolean): Boolean =
        isAdmin || (!isOfficialAdminPlaylist && !uid.isNullOrBlank() && ownerId == uid)

    fun toCreateMap(): Map<String, Any> = buildMap {
        put("name", name.trim().take(80))
        description.trim().take(500).takeIf { it.isNotEmpty() }?.let { put("description", it) }
        coverUrl?.takeIf { it.isNotBlank() }?.let { put("coverUrl", it.take(600)) }
        put("trackIds", trackIds.take(100))
        put("ownerId", ownerId)
        put("ownerName", ownerName.trim().take(60).ifEmpty { "Listener" })
        put("visibility", if (visibility == "public") "public" else "private")
        put("ownerType", resolvedOwnerType)
        put("isAdminPlaylist", isOfficialAdminPlaylist)
        put("createdAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
    }
}

@Keep
@IgnoreExtraProperties
data class PlaylistEntry(
    @DocumentId val entryId: String = "",
    val playlistId: String = "",
    val songId: String = "",
    val position: Int = 0,
    val addedBy: String = "",
    @ServerTimestamp val addedAt: Timestamp? = null
) {
    fun toCreateMap(): Map<String, Any> = buildMap {
        put("entryId", entryId)
        put("playlistId", playlistId)
        put("songId", songId)
        put("position", position.coerceAtLeast(0))
        put("addedBy", addedBy)
        put("addedAt", FieldValue.serverTimestamp())
    }
}

enum class MissingSongRequestStatus(val value: String, val label: String) {
    PENDING("pending", "Pending"),
    APPROVED("approved", "Approved"),
    REJECTED("rejected", "Rejected"),
    FULFILLED("fulfilled", "Fulfilled");

    companion object {
        fun fromRaw(raw: String?): MissingSongRequestStatus {
            val cleaned = raw?.trim().orEmpty()
            return entries.firstOrNull { it.value.equals(cleaned, ignoreCase = true) } ?: PENDING
        }
    }
}

@Keep
@IgnoreExtraProperties
data class MissingSongRequest(
    @DocumentId val id: String = "",
    val request_id: String = "",
    val user_uid: String = "",
    val user_name: String = "",
    val song_title: String = "",
    val artist_name: String = "",
    val album: String? = null,
    val song_url: String? = null,
    val description: String? = null,
    val status: String = MissingSongRequestStatus.PENDING.value,
    val admin_note: String? = null,
    val fulfilled_track_id: String? = null,
    val duplicate_of: String? = null,
    val normalized_key: String = "",
    @ServerTimestamp val created_at: Timestamp? = null,
    @ServerTimestamp val updated_at: Timestamp? = null
) {
    val effectiveId: String get() = request_id.ifBlank { id }
    val parsedStatus: MissingSongRequestStatus get() = MissingSongRequestStatus.fromRaw(status)
    val resolvedNormalizedKey: String
        get() = normalized_key.ifBlank {
            MissingSongRequestValidation.normalizedKey(song_title, artist_name)
        }
}

object MissingSongRequestValidation {
    fun normalizedKey(songTitle: String, artistName: String): String {
        val cleanTitle = songTitle.trim().lowercase().replace(Regex("[^a-z0-9]+"), " ").trim()
        val cleanArtist = artistName.trim().lowercase().replace(Regex("[^a-z0-9]+"), " ").trim()
        return "$cleanTitle::$cleanArtist"
    }

    fun validate(
        songTitle: String,
        artistName: String,
        songUrl: String?
    ): String? {
        if (songTitle.trim().isEmpty()) return "Song title is required."
        if (artistName.trim().isEmpty()) return "Artist name is required."
        val trimmedUrl = songUrl?.trim().orEmpty()
        if (trimmedUrl.isNotEmpty() &&
            !trimmedUrl.startsWith("https://", ignoreCase = true) &&
            !trimmedUrl.startsWith("http://", ignoreCase = true)
        ) {
            return "Song URL must start with https:// or http://."
        }
        return null
    }

    fun findDuplicateRequest(
        songTitle: String,
        artistName: String,
        existingRequests: List<MissingSongRequest>,
        currentUserUid: String
    ): MissingSongRequest? {
        val key = normalizedKey(songTitle, artistName)
        return existingRequests.firstOrNull { req ->
            req.resolvedNormalizedKey == key &&
                req.parsedStatus != MissingSongRequestStatus.REJECTED &&
                (req.user_uid == currentUserUid || req.parsedStatus == MissingSongRequestStatus.PENDING || req.parsedStatus == MissingSongRequestStatus.APPROVED)
        }
    }
}

@Keep
@IgnoreExtraProperties
data class UserArtistOrderPreference(
    @DocumentId val id: String = "artistOrder",
    val userId: String = "",
    val orderedArtistIds: List<String> = emptyList(),
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Genre(
    @DocumentId val id: String = "",
    val name: String = "",
    val description: String = "",
    val published: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class LikedTrack(
    @DocumentId val id: String = "",
    val userId: String = "",
    val trackId: String = "",
    val title: String = "",
    val artistName: String = "",
    val coverUrl: String? = null,
    val genre: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

enum class LocalSyncStatus(val value: String) {
    LOCAL_ONLY("local_only"),
    SYNCING("syncing"),
    SYNCED("synced"),
    SYNC_ERROR("sync_error");

    companion object {
        fun fromRaw(raw: String): LocalSyncStatus =
            entries.firstOrNull { it.value.equals(raw.trim(), ignoreCase = true) } ?: LOCAL_ONLY
    }
}

@Keep
@IgnoreExtraProperties
data class FavoriteLocalTrack(
    @DocumentId val id: String = "",
    val userId: String = "",
    val trackId: String = "",
    val title: String = "",
    val artistName: String = "",
    val album: String? = null,
    val genre: String = "Local Favorite",
    val durationMs: Long = 0L,
    val fileName: String = "",
    val fileSizeBytes: Long = 0L,
    val audioFormat: String? = null,
    val deviceName: String? = null,
    val contentFingerprint: String = "",
    val cloudAudioUrl: String? = null,
    val storagePath: String? = null,
    val coverUrl: String? = null,
    val coverStoragePath: String? = null,
    val favorite: Boolean = true,
    val syncStatus: String = LocalSyncStatus.SYNCED.value,
    @ServerTimestamp val lastSyncedAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val parsedSyncStatus: LocalSyncStatus
        get() = LocalSyncStatus.fromRaw(syncStatus)

    val effectiveId: String
        get() = trackId.ifBlank { id }

    val isPlayableFromCloud: Boolean
        get() = !cloudAudioUrl.isNullOrBlank()

    fun toTrack(): Track = Track(
        id = effectiveId,
        title = title.ifBlank { fileName.substringBeforeLast('.') },
        artistName = artistName.ifBlank { "Local Device" },
        album = album.orEmpty(),
        genre = genre.ifBlank { "Local Favorite" },
        coverUrl = coverUrl,
        artworkStorageRef = coverStoragePath,
        audioUrl = cloudAudioUrl.orEmpty(),
        durationMs = durationMs.coerceAtLeast(0L),
        uploaderId = userId,
        publicAccess = false,
        instrumental = false,
        featured = false,
        trending = false,
        downloadable = true,
        status = TrackStatus.PRIVATE.value,
        audioFormat = audioFormat,
        audioBytes = fileSizeBytes.takeIf { it > 0L },
        createdAt = createdAt,
        updatedAt = updatedAt
    )

    fun toCreateMap(resolvedUserId: String, resolvedTrackId: String): Map<String, Any> = buildMap {
        put("userId", resolvedUserId)
        put("trackId", resolvedTrackId)
        put("title", title.trim().take(120).ifEmpty { "Local Track" })
        put("artistName", artistName.trim().take(100).ifEmpty { "Unknown Artist" })
        album?.trim()?.take(120)?.takeIf { it.isNotEmpty() }?.let { put("album", it) }
        put("genre", genre.trim().take(60).ifEmpty { "Local Favorite" })
        put("durationMs", durationMs.coerceIn(0L, 36_000_000L))
        put("fileName", fileName.trim().take(200).ifEmpty { "$resolvedTrackId.mp3" })
        put("fileSizeBytes", fileSizeBytes.coerceIn(0L, 524_288_000L))
        audioFormat?.trim()?.take(24)?.takeIf { it.isNotEmpty() }?.let { put("audioFormat", it) }
        deviceName?.trim()?.take(80)?.takeIf { it.isNotEmpty() }?.let { put("deviceName", it) }
        put("contentFingerprint", contentFingerprint.trim().take(128))
        cloudAudioUrl?.trim()?.take(1000)?.takeIf { it.isNotEmpty() }?.let { put("cloudAudioUrl", it) }
        storagePath?.trim()?.take(500)?.takeIf { it.isNotEmpty() }?.let { put("storagePath", it) }
        coverUrl?.trim()?.take(800)?.takeIf { it.isNotEmpty() }?.let { put("coverUrl", it) }
        coverStoragePath?.trim()?.take(500)?.takeIf { it.isNotEmpty() }?.let { put("coverStoragePath", it) }
        put("favorite", favorite)
        put("syncStatus", parsedSyncStatus.value)
        if (parsedSyncStatus == LocalSyncStatus.SYNCED) {
            put("lastSyncedAt", FieldValue.serverTimestamp())
        }
        put("createdAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
    }
}

@Keep
@IgnoreExtraProperties
data class RecentSearch(
    @DocumentId val id: String = "",
    val userId: String = "",
    val query: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ListeningHistoryEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val trackId: String = "",
    val title: String = "",
    val artistName: String = "",
    val coverUrl: String? = null,
    @ServerTimestamp val playedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class UserNotification(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val message: String = "",
    val category: String = "system",
    val readFlag: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AdminNotificationLog(
    @DocumentId val id: String = "",
    val title: String = "",
    val message: String = "",
    val category: String = "system",
    val audience: String = "all_listeners",
    val targetUserId: String? = null,
    val recipientCount: Int = 0,
    val deliveryStatus: String = "stored_in_firestore_only",
    val deliveryDetail: String = "",
    val sentByUid: String = "",
    val sentByEmail: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Announcement(
    @DocumentId val id: String = "",
    val title: String = "",
    val message: String = "",
    val published: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Report(
    @DocumentId val id: String = "",
    val trackId: String = "",
    val reporterId: String = "",
    val reason: String = "",
    val status: String = "open",
    val resolutionNote: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AdminMember(
    val uid: String = "",
    val email: String = "",
    val role: String = "moderator",
    val active: Boolean = true,
    val passcodeVerified: Boolean = false,
    val permissions: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    /**
     * Firestore /admins/{uid} documents authorize delegated admin roles ('moderator', 'editor')
     * or passcode-verified Super Admin enrollments ('super_admin' with passcodeVerified == true).
     */
    val isDelegatedAdmin: Boolean
        get() = active && (role.equals("moderator", ignoreCase = true) || role.equals("editor", ignoreCase = true))

    companion object {
        fun fromDocumentSnapshot(
            doc: DocumentSnapshot,
            serverTimestampBehavior: DocumentSnapshot.ServerTimestampBehavior =
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
        ): AdminMember? {
            if (!doc.exists()) return null
            val parsed = runCatching {
                doc.toObject(AdminMember::class.java, serverTimestampBehavior)
            }.getOrNull() ?: return null
            val resolvedUid = parsed.uid.trim().ifBlank { doc.id }
            return parsed.copy(uid = resolvedUid)
        }
    }
}

data class AdminRoleAccess(
    val isAdmin: Boolean = false,
    val isSuperAdmin: Boolean = false,
    val role: String = "listener",
    val active: Boolean = false,
    val permissions: List<String> = emptyList(),
    val isRestrictedPreview: Boolean = true
) {
    companion object {
        const val PRIMARY_SUPER_ADMIN_EMAIL = "birungicatherine069@gmail.com"

        private val SUPER_ADMIN_PERMISSIONS = listOf(
            "catalogue_moderate",
            "catalogue_edit",
            "media_manage",
            "announcements",
            "notifications",
            "admins_manage",
            "platform_settings",
            "passcode_manage",
            "analytics_view",
            "audit_logs"
        )

        private val DELEGATED_ADMIN_PERMISSIONS = listOf(
            "catalogue_moderate",
            "catalogue_edit",
            "media_manage",
            "announcements",
            "analytics_view"
        )

        /**
         * Super Admin & Admin resolution matching Firestore Security Rules:
         * - Verified primary owner email OR explicit triple-verified custom claims
         *   ({ superAdmin: true, admin: true, role: "super_admin" }) grant Super Admin.
         * - Active /admins/{uid} enrollment verified with the active Admin Passcode
         *   (role == "super_admin" && passcodeVerified == true) also grants Super Admin.
         * - Delegated /admins/{uid} docs without passcodeVerified grant 'moderator' or 'editor' only.
         */
        fun resolveAccess(
            email: String?,
            emailVerified: Boolean,
            tokenClaims: Map<String, Any?>,
            adminMember: AdminMember?,
            adminDocActive: Boolean
        ): AdminRoleAccess {
            val isPrimaryVerifiedSuperEmail = emailVerified &&
                email.equals(PRIMARY_SUPER_ADMIN_EMAIL, ignoreCase = true)
            val claimSuperAdminStrict = (tokenClaims["superAdmin"] as? Boolean == true) &&
                (tokenClaims["admin"] as? Boolean == true) &&
                (tokenClaims["role"] as? String).equals("super_admin", ignoreCase = true)
            val hasPasscodeSuperAdminDoc = adminMember != null &&
                adminDocActive &&
                adminMember.role.equals("super_admin", ignoreCase = true) &&
                adminMember.passcodeVerified
            val claimAdmin = tokenClaims["admin"] as? Boolean == true

            val isSuperAdmin = isPrimaryVerifiedSuperEmail || claimSuperAdminStrict || hasPasscodeSuperAdminDoc
            val hasDelegatedAdminDoc = adminMember != null && adminDocActive
            val isAdmin = isSuperAdmin || claimAdmin || hasDelegatedAdminDoc

            val resolvedRole = when {
                isSuperAdmin -> "super_admin"
                isAdmin -> when (adminMember?.role?.lowercase()?.trim()) {
                    "editor" -> "editor"
                    else -> "moderator"
                }
                else -> "listener"
            }

            val permissions = when {
                isSuperAdmin -> SUPER_ADMIN_PERMISSIONS
                isAdmin -> adminMember?.permissions?.takeIf { it.isNotEmpty() } ?: DELEGATED_ADMIN_PERMISSIONS
                else -> emptyList()
            }

            return AdminRoleAccess(
                isAdmin = isAdmin,
                isSuperAdmin = isSuperAdmin,
                role = resolvedRole,
                active = isAdmin,
                permissions = permissions,
                isRestrictedPreview = !isAdmin
            )
        }

        fun unlockedSuperAdmin(): AdminRoleAccess = AdminRoleAccess(
            isAdmin = true,
            isSuperAdmin = true,
            role = "super_admin",
            active = true,
            permissions = SUPER_ADMIN_PERMISSIONS,
            isRestrictedPreview = false
        )
    }
}

@Keep
@IgnoreExtraProperties
data class PlatformConfig(
    @DocumentId val id: String = "settings",
    val uploadsEnabled: Boolean = true,
    val moderationRequired: Boolean = true,
    val allowListenerDownloads: Boolean = true,
    val maintenanceMode: Boolean = false,
    val maintenanceMessage: String = "",
    val minSupportedVersion: String = "1.0",
    val updatedBy: String? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ActivityLog(
    @DocumentId val id: String = "",
    val activityCode: String? = null,
    val actorUid: String = "",
    val actorEmail: String = "",
    val action: String = "",
    val targetType: String = "",
    val targetId: String = "",
    val details: String = "",
    val previousValue: String? = null,
    val newValue: String? = null,
    val result: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AnalyticsSummary(
    @DocumentId val id: String = "summary",
    val totalPlays: Long = 0L,
    val totalDownloads: Long = 0L,
    val totalTracks: Long = 0L,
    val approvedTracks: Long = 0L,
    val pendingTracks: Long = 0L,
    val underReviewTracks: Long = 0L,
    val rejectedTracks: Long = 0L,
    val totalUsers: Long = 0L,
    val openReports: Long = 0L,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

enum class UploadStage(val label: String) {
    IDLE("Ready"),
    VALIDATING("Validating files"),
    UPLOADING_AUDIO("Uploading audio"),
    UPLOADING_COVER("Uploading cover artwork"),
    SAVING_RECORD("Saving song record"),
    COMPLETED("Submitted")
}

data class StagedUploadMedia(
    val draftTrackId: String,
    val audioSourceSignature: String,
    val audioUrl: String,
    val audioDurationMs: Long,
    val audioPublicId: String? = null,
    val audioFormat: String? = null,
    val audioBytes: Long? = null,
    val coverSourceSignature: String? = null,
    val coverUrl: String? = null,
    val coverPublicId: String? = null,
    val artworkStorageRef: String? = null
)

data class StagedUploadState(
    val isUploading: Boolean = false,
    val stage: UploadStage = UploadStage.IDLE,
    val progress: Float = 0f,
    val statusText: String = "",
    val failedStage: UploadStage? = null,
    val errorMessage: String? = null,
    val stagedMedia: StagedUploadMedia? = null
)

enum class EqualizerPreset(
    val displayName: String,
    val bandGainsDb: List<Float>,
    val bassBoostStrength: Int
) {
    NORMAL("Normal", listOf(0f, 0f, 0f, 0f, 0f), 0),
    BASS_BOOST("Bass Boost", listOf(8.5f, 5.5f, 0.5f, 1.5f, 3.0f), 780),
    ROCK("Rock", listOf(5.0f, 3.0f, -1.5f, 3.5f, 5.5f), 450),
    POP("Pop", listOf(-1.5f, 3.0f, 5.0f, 2.5f, -1.5f), 250),
    AFROBEAT("Afrobeat", listOf(7.0f, 4.0f, 1.5f, 3.5f, 5.0f), 650),
    JAZZ("Jazz", listOf(4.0f, 2.5f, -1.5f, 2.5f, 4.5f), 300),
    VOCAL("Vocal Boost", listOf(-2.5f, -1.0f, 4.5f, 5.5f, 2.0f), 100),
    CUSTOM("Custom", listOf(0f, 0f, 0f, 0f, 0f), 0);

    companion object {
        fun fromName(name: String?): EqualizerPreset =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: NORMAL
    }
}

data class UserSettings(
    val streamingQuality: String = "High (320 kbps)",
    val highQualityAudio: Boolean = true,
    val gaplessPlayback: Boolean = true,
    val autoplay: Boolean = true,
    val wifiOnly: Boolean = false,
    val explicitContentFilter: Boolean = false,
    val notificationsEnabled: Boolean = true,
    val darkModeEnabled: Boolean = true,
    val crossfadeDurationSec: Int = 3,
    val equalizerEnabled: Boolean = false,
    val equalizerPreset: String = EqualizerPreset.NORMAL.name,
    val equalizerBandGainsDb: List<Float> = EqualizerPreset.NORMAL.bandGainsDb,
    val bassBoostStrength: Int = 0,
    val lyricsFontSizeLevel: Int = 1,
    val lyricsSimpleMode: Boolean = false
)

data class LyricLine(
    val timestampMs: Long?,
    val text: String
)

data class LyricsTimeline(
    val lines: List<LyricLine>,
    val hasExactTimestamps: Boolean,
    val lineStartTimesMs: List<Long>,
    val lineEndTimesMs: List<Long>
) {
    val hasTimedPlayback: Boolean
        get() = lines.isNotEmpty() && lineStartTimesMs.size == lines.size && lineEndTimesMs.size == lines.size
}

object LyricsParser {
    private val timestampTagRegex = Regex("""\[(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?]""")
    private val metadataTagRegex = Regex("""^\[(ar|ti|al|au|by|length|re|ve|id):([^\]]*)]$""", RegexOption.IGNORE_CASE)
    private val offsetTagRegex = Regex("""^\[offset:\s*([+-]?\d+)\s*]$""", RegexOption.IGNORE_CASE)
    private val inlineWordTagRegex = Regex("""<\d{1,3}:\d{2}(?:[.:]\d{1,3})?>""")

    fun parse(rawLyrics: String?): List<LyricLine> {
        if (rawLyrics.isNullOrBlank()) return emptyList()

        var globalOffsetMs = 0L
        val rawLines = rawLyrics.lines()
        for (line in rawLines) {
            val trimmed = line.trim()
            val offsetMatch = offsetTagRegex.matchEntire(trimmed)
            if (offsetMatch != null) {
                globalOffsetMs = offsetMatch.groupValues[1].toLongOrNull() ?: 0L
                break
            }
        }

        val timestampedEntries = mutableListOf<LyricLine>()
        val plainEntries = mutableListOf<LyricLine>()

        for (line in rawLines) {
            val trimmed = line.trim()
            if (trimmed.isEmpty()) continue
            if (offsetTagRegex.matches(trimmed) || metadataTagRegex.matches(trimmed)) continue

            val matches = timestampTagRegex.findAll(trimmed).toList()
            if (matches.isNotEmpty() && matches.first().range.first == 0) {
                val contentStart = matches.last().range.last + 1
                val lyricText = trimmed.substring(contentStart)
                    .replace(inlineWordTagRegex, "")
                    .replace(Regex("\\s{2,}"), " ")
                    .trim()
                    .ifBlank { "♪" }

                for (match in matches) {
                    val mins = match.groupValues[1].toLongOrNull() ?: 0L
                    val secs = match.groupValues[2].toLongOrNull() ?: 0L
                    val msStr = match.groupValues[3]
                    val millis = when (msStr.length) {
                        1 -> (msStr.toLongOrNull() ?: 0L) * 100L
                        2 -> (msStr.toLongOrNull() ?: 0L) * 10L
                        3 -> msStr.toLongOrNull() ?: 0L
                        else -> 0L
                    }
                    // LRC positive offset shifts lyrics earlier (subtract offset)
                    val ts = ((mins * 60_000L) + (secs * 1_000L) + millis - globalOffsetMs).coerceAtLeast(0L)
                    timestampedEntries += LyricLine(timestampMs = ts, text = lyricText)
                }
            } else {
                val cleaned = trimmed.replace(inlineWordTagRegex, "").trim()
                if (cleaned.isNotEmpty()) {
                    plainEntries += LyricLine(timestampMs = null, text = cleaned)
                }
            }
        }

        return if (timestampedEntries.isNotEmpty()) {
            timestampedEntries.sortedBy { it.timestampMs ?: Long.MAX_VALUE }
        } else {
            plainEntries
        }
    }

    fun resolveTimeline(
        rawLyrics: String?,
        durationMs: Long,
        enableEstimatedPacing: Boolean = true
    ): LyricsTimeline {
        val lines = parse(rawLyrics)
        if (lines.isEmpty()) {
            return LyricsTimeline(emptyList(), hasExactTimestamps = false, emptyList(), emptyList())
        }

        val hasExact = lines.any { it.timestampMs != null }
        if (hasExact) {
            val starts = ArrayList<Long>(lines.size)
            val ends = ArrayList<Long>(lines.size)
            val safeDuration = durationMs.coerceAtLeast(0L)
            var lastKnownStart = 0L
            for (i in lines.indices) {
                val start = (lines[i].timestampMs ?: lastKnownStart).coerceAtLeast(lastKnownStart)
                lastKnownStart = start
                starts += start
            }
            for (i in lines.indices) {
                val start = starts[i]
                val nextStart = if (i < lines.lastIndex) {
                    starts[i + 1].coerceAtLeast(start + 400L)
                } else {
                    maxOf(safeDuration, start + 4_000L)
                }
                ends += nextStart
            }
            return LyricsTimeline(
                lines = lines,
                hasExactTimestamps = true,
                lineStartTimesMs = starts,
                lineEndTimesMs = ends
            )
        }

        if (!enableEstimatedPacing || durationMs <= 0L) {
            return LyricsTimeline(
                lines = lines,
                hasExactTimestamps = false,
                lineStartTimesMs = emptyList(),
                lineEndTimesMs = emptyList()
            )
        }

        // Proportional auto-paced timeline across track duration when LRC timestamps are absent.
        val introMs = (durationMs * 0.04f).toLong().coerceIn(500L, 6_000L).coerceAtMost(durationMs / 4L)
        val outroMs = (durationMs * 0.04f).toLong().coerceIn(500L, 6_000L).coerceAtMost(durationMs / 4L)
        val singingWindowMs = (durationMs - introMs - outroMs).coerceAtLeast(lines.size * 500L)

        val weights = lines.map { line ->
            val chars = line.text.length.coerceIn(10, 72)
            chars.toFloat()
        }
        val totalWeight = weights.sum().coerceAtLeast(1f)

        val starts = ArrayList<Long>(lines.size)
        val ends = ArrayList<Long>(lines.size)
        var cursorMs = introMs.toDouble()
        for (i in lines.indices) {
            val start = cursorMs.toLong().coerceIn(0L, durationMs)
            val slice = singingWindowMs.toDouble() * (weights[i] / totalWeight)
            cursorMs += slice
            val end = if (i == lines.lastIndex) {
                (durationMs - outroMs).coerceAtLeast(start + 500L).coerceAtMost(durationMs)
            } else {
                cursorMs.toLong().coerceAtLeast(start + 400L).coerceAtMost(durationMs)
            }
            starts += start
            ends += end
        }

        return LyricsTimeline(
            lines = lines,
            hasExactTimestamps = false,
            lineStartTimesMs = starts,
            lineEndTimesMs = ends
        )
    }

    fun activeLineIndex(lines: List<LyricLine>, positionMs: Long): Int {
        var active = -1
        for (i in lines.indices) {
            val ts = lines[i].timestampMs ?: continue
            if (ts <= positionMs) active = i else break
        }
        return active
    }

    fun activeLineIndex(timeline: LyricsTimeline, positionMs: Long): Int {
        if (!timeline.hasTimedPlayback) return -1
        var active = -1
        for (i in timeline.lineStartTimesMs.indices) {
            if (timeline.lineStartTimesMs[i] <= positionMs) {
                active = i
            } else {
                break
            }
        }
        return active
    }

    fun lineProgress(timeline: LyricsTimeline, index: Int, positionMs: Long): Float {
        if (!timeline.hasTimedPlayback || index !in timeline.lines.indices) return 0f
        val start = timeline.lineStartTimesMs[index]
        val end = timeline.lineEndTimesMs[index]
        val span = (end - start).coerceAtLeast(1L)
        return ((positionMs - start).toFloat() / span.toFloat()).coerceIn(0f, 1f)
    }
}
