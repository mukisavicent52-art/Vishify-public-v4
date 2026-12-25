package com.example.data.repository

import android.content.Context
import android.util.Log
import com.example.R
import com.example.data.model.ActivityLog
import com.example.data.model.AdminMember
import com.example.data.model.AdminNotificationLog
import com.example.data.model.AnalyticsSummary
import com.example.data.model.Announcement
import com.example.data.model.Artist
import com.example.data.model.Genre
import com.example.data.model.MissingSongRequest
import com.example.data.model.MissingSongRequestStatus
import com.example.data.model.PlatformConfig
import com.example.data.model.Playlist
import com.example.data.model.PlaylistEntry
import com.example.data.model.Report
import com.example.data.model.Track
import com.example.data.model.TrackStatus
import com.example.data.model.UserProfile
import com.example.data.remote.OperationType
import com.example.data.remote.handleFirestoreError
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

data class MediaUsageReport(
    val url: String,
    val referencingTracks: List<Track> = emptyList(),
    val referencingPlaylists: List<Playlist> = emptyList(),
    val referencingArtists: List<Artist> = emptyList()
) {
    val totalReferences: Int
        get() = referencingTracks.size + referencingPlaylists.size + referencingArtists.size
}

class AdminRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
    private val httpClient: OkHttpClient = defaultAuditHttpClient()
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireAdminSession(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("Admin must be signed in.")
    }

    private fun <T> adminFlow(path: String, provider: () -> Flow<T>): Flow<T> = flow {
        val uid = requireAdminSession()
        emitAll(
            provider().catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val exceptionToLog = firestoreError ?: (error as? Exception)
                if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                    handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                }
                throw error
            }
        )
    }

    fun observeAllTracks(): Flow<List<Track>> = adminFlow("tracks") {
        db.collection("tracks").snapshots()
            .map { snap ->
                snap.documents
                    .mapNotNull { Track.fromDocumentSnapshot(it) }
                    .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
            }
    }

    fun observeAllArtists(): Flow<List<Artist>> = adminFlow("artists") {
        db.collection("artists").snapshots()
            .map { it.toObjects(Artist::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
    }

    fun observeAllPlaylists(): Flow<List<Playlist>> = adminFlow("playlists") {
        db.collection("playlists").snapshots()
            .map { it.toObjects(Playlist::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
    }

    fun observeAllGenres(): Flow<List<Genre>> = adminFlow("genres") {
        db.collection("genres").snapshots()
            .map { it.toObjects(Genre::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
    }

    fun observeAllUsers(): Flow<List<UserProfile>> = adminFlow("users") {
        db.collection("users").snapshots()
            .map { it.toObjects(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
    }

    fun observeAllReports(): Flow<List<Report>> = adminFlow("reports") {
        db.collection("reports").snapshots()
            .map { it.toObjects(Report::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
    }

    fun observeAllAnnouncements(): Flow<List<Announcement>> = adminFlow("announcements") {
        db.collection("announcements")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .snapshots()
            .map { it.toObjects(Announcement::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
    }

    fun observeAdminMembers(): Flow<List<AdminMember>> = adminFlow("admins") {
        db.collection("admins").snapshots()
            .map { snap -> snap.documents.mapNotNull { AdminMember.fromDocumentSnapshot(it) } }
    }

    fun observePlatformConfig(): Flow<PlatformConfig> = adminFlow("platformConfig/settings") {
        db.collection("platformConfig").document("settings").snapshots()
            .map { snap ->
                snap.toObject(PlatformConfig::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?: PlatformConfig()
            }
    }

    fun observeActivityLogs(): Flow<List<ActivityLog>> = adminFlow("activityLogs") {
        db.collection("activityLogs")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(80)
            .snapshots()
            .map { it.toObjects(ActivityLog::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
    }

    fun observeNotificationLogs(): Flow<List<AdminNotificationLog>> = adminFlow("adminNotificationLogs") {
        db.collection("adminNotificationLogs")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(50)
            .snapshots()
            .map { it.toObjects(AdminNotificationLog::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
    }

    fun observeAnalyticsSummary(): Flow<AnalyticsSummary> = adminFlow("analytics/summary") {
        db.collection("analytics").document("summary").snapshots()
            .map { snap ->
                snap.toObject(AnalyticsSummary::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?: AnalyticsSummary()
            }
    }

    fun observeAllMissingSongRequests(): Flow<List<MissingSongRequest>> = adminFlow("missing_song_requests") {
        db.collection("missing_song_requests")
            .orderBy("created_at", Query.Direction.DESCENDING)
            .snapshots()
            .map { snap ->
                snap.toObjects(MissingSongRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.created_at }
            }
    }

    suspend fun setTrackUnderReview(track: Track): Result<Unit> {
        val path = "tracks/${track.id}"
        return try {
            requireAdminSession()
            db.collection("tracks").document(track.id).update(
                mapOf(
                    "status" to TrackStatus.UNDER_REVIEW.value,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            if (track.uploaderId.isNotBlank()) {
                runCatching {
                    sendUserNotificationRecord(
                        userId = track.uploaderId,
                        title = "Submission Under Review",
                        message = "\"${track.title}\" is currently being reviewed by Vishify UG moderators.",
                        category = "upload_under_review"
                    )
                }.onFailure { err ->
                    Log.w("AdminRepository", "Skipped review notification for ${track.uploaderId}: ${err.message}")
                }
            }
            logActivity("track_under_review", "track", track.id, "Marked \"${track.title}\" under review")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun approveTrack(
        track: Track,
        downloadable: Boolean,
        publishImmediately: Boolean = true
    ): Result<Unit> {
        val path = "tracks/${track.id}"
        return try {
            requireAdminSession()
            val updates = buildMap<String, Any> {
                put("status", TrackStatus.APPROVED.value)
                put("publicAccess", publishImmediately)
                put("downloadable", downloadable)
                put("rejectionReason", "")
                track.artistName.trim().take(100).takeIf { it.isNotEmpty() }?.let { put("artistName", it) }
                track.genre.trim().take(60).takeIf { it.isNotEmpty() }?.let { put("genre", it) }
                put("updatedAt", FieldValue.serverTimestamp())
            }
            db.collection("tracks").document(track.id).update(updates).await()

            if (track.uploaderId.isNotBlank()) {
                val msg = if (publishImmediately) {
                    "\"${track.title}\" has been approved and published to the Vishify UG catalogue."
                } else {
                    "\"${track.title}\" has been approved by Vishify UG administration and queued for release."
                }
                runCatching {
                    sendUserNotificationRecord(
                        userId = track.uploaderId,
                        title = if (publishImmediately) "Upload Approved & Live" else "Upload Approved",
                        message = msg,
                        category = "upload_approved"
                    )
                }.onFailure { err ->
                    Log.w("AdminRepository", "Skipped approval notification for ${track.uploaderId}: ${err.message}")
                }
            }
            logActivity(
                "approve_track",
                "track",
                track.id,
                "Approved \"${track.title}\" (public=$publishImmediately, downloadable=$downloadable)"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun rejectTrack(track: Track, reason: String): Result<Unit> {
        val path = "tracks/${track.id}"
        return try {
            requireAdminSession()
            val cleanReason = reason.trim().take(300).ifEmpty { "Metadata or rights verification required." }
            db.collection("tracks").document(track.id).update(
                mapOf(
                    "status" to TrackStatus.REJECTED.value,
                    "featured" to false,
                    "trending" to false,
                    "rejectionReason" to cleanReason,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            if (track.uploaderId.isNotBlank()) {
                runCatching {
                    sendUserNotificationRecord(
                        userId = track.uploaderId,
                        title = "Upload Needs Attention",
                        message = "\"${track.title}\" was not published: $cleanReason",
                        category = "upload_rejected"
                    )
                }.onFailure { err ->
                    Log.w("AdminRepository", "Skipped rejection notification for ${track.uploaderId}: ${err.message}")
                }
            }
            logActivity("reject_track", "track", track.id, "Rejected \"${track.title}\": $cleanReason")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun publishApprovedTrack(track: Track): Result<Unit> {
        val path = "tracks/${track.id}"
        return try {
            requireAdminSession()
            val updates = buildMap<String, Any> {
                put("status", TrackStatus.APPROVED.value)
                put("publicAccess", true)
                put("rejectionReason", "")
                track.artistName.trim().take(100).takeIf { it.isNotEmpty() }?.let { put("artistName", it) }
                track.genre.trim().take(60).takeIf { it.isNotEmpty() }?.let { put("genre", it) }
                put("updatedAt", FieldValue.serverTimestamp())
            }
            db.collection("tracks").document(track.id).update(updates).await()
            if (track.uploaderId.isNotBlank()) {
                runCatching {
                    sendUserNotificationRecord(
                        userId = track.uploaderId,
                        title = "Track Published",
                        message = "\"${track.title}\" is now live in the Vishify UG public catalogue.",
                        category = "upload_approved"
                    )
                }.onFailure { err ->
                    Log.w("AdminRepository", "Skipped publish notification for ${track.uploaderId}: ${err.message}")
                }
            }
            logActivity("publish_track", "track", track.id, "Published \"${track.title}\" to public catalogue")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun unpublishTrack(track: Track): Result<Unit> {
        val path = "tracks/${track.id}"
        return try {
            requireAdminSession()
            db.collection("tracks").document(track.id).update(
                mapOf(
                    "publicAccess" to false,
                    "featured" to false,
                    "trending" to false,
                    "trendingOrder" to FieldValue.delete(),
                    "status" to TrackStatus.UNPUBLISHED.value,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            logActivity("unpublish_track", "track", track.id, "Unpublished \"${track.title}\" from public catalogue")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateTrackTrending(
        track: Track,
        trending: Boolean,
        trendingOrder: Int? = null
    ): Result<Unit> {
        val path = "tracks/${track.id}"
        return try {
            requireAdminSession()
            if (trending) {
                require(track.isPublishedPublicTrack) {
                    "Only published and approved tracks can appear in Trending."
                }
            }
            val updates = buildMap<String, Any> {
                put("trending", trending)
                if (trending && trendingOrder != null) {
                    put("trendingOrder", trendingOrder.coerceIn(0, 10_000))
                } else if (!trending) {
                    put("trendingOrder", FieldValue.delete())
                }
                put("updatedAt", FieldValue.serverTimestamp())
            }
            db.collection("tracks").document(track.id).update(updates).await()
            logActivity(
                if (trending) "add_trending_track" else "remove_trending_track",
                "track",
                track.id,
                "${if (trending) "Added" else "Removed"} \"${track.title}\" ${if (trending) "to" else "from"} Trending"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun reorderTrendingTracks(orderedTrackIds: List<String>): Result<Unit> {
        return try {
            requireAdminSession()
            val cleanIds = orderedTrackIds.distinct().take(100)
            if (cleanIds.isEmpty()) return Result.success(Unit)
            val batch = db.batch()
            cleanIds.forEachIndexed { index, trackId ->
                val ref = db.collection("tracks").document(trackId)
                batch.update(
                    ref,
                    mapOf(
                        "trending" to true,
                        "trendingOrder" to index,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            logActivity("reorder_trending", "track", "trending", "Reordered ${cleanIds.size} trending tracks")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "tracks")
            Result.failure(e)
        }
    }

    suspend fun toggleTrackSectionFlags(
        track: Track,
        featured: Boolean,
        trending: Boolean,
        downloadable: Boolean
    ): Result<Unit> {
        val path = "tracks/${track.id}"
        return try {
            requireAdminSession()
            db.collection("tracks").document(track.id).update(
                mapOf(
                    "featured" to featured,
                    "trending" to trending,
                    "downloadable" to downloadable,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            logActivity(
                "update_track_flags",
                "track",
                track.id,
                "Flags for \"${track.title}\": featured=$featured, trending=$trending, downloadable=$downloadable"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateTrackMetadataAdmin(
        track: Track,
        title: String,
        artistName: String,
        album: String,
        genre: String,
        releaseDate: String,
        trackNumber: Int?,
        description: String,
        lyrics: String?,
        coverUrl: String?,
        explicitContent: Boolean,
        instrumental: Boolean,
        publicAccess: Boolean,
        downloadable: Boolean,
        featured: Boolean,
        trending: Boolean,
        status: String
    ): Result<Unit> {
        val path = "tracks/${track.id}"
        return try {
            requireAdminSession()
            val cleanTitle = title.trim().take(120)
            val cleanArtist = artistName.trim().take(100)
            val cleanGenre = genre.trim().take(60)
            require(cleanTitle.isNotEmpty() && cleanArtist.isNotEmpty() && cleanGenre.isNotEmpty()) {
                "Title, artist name, and genre are required."
            }
            val normalizedStatus = TrackStatus.fromRaw(status).value
            val resolvedPublicAccess = when (normalizedStatus) {
                TrackStatus.APPROVED.value -> publicAccess
                else -> false
            }
            val resolvedFeatured = if (normalizedStatus == TrackStatus.APPROVED.value && resolvedPublicAccess) featured else false
            val resolvedTrending = if (normalizedStatus == TrackStatus.APPROVED.value && resolvedPublicAccess) trending else false
            val updates = buildMap<String, Any> {
                put("title", cleanTitle)
                put("artistName", cleanArtist)
                put("album", album.trim().take(120))
                put("genre", cleanGenre)
                put("releaseDate", releaseDate.trim().take(40))
                trackNumber?.takeIf { it in 1..999 }?.let { put("trackNumber", it) }
                put("description", description.trim().take(1000))
                put("lyrics", if (instrumental) "" else lyrics?.trim()?.take(20000).orEmpty())
                coverUrl?.trim()?.take(800)?.let { put("coverUrl", it) }
                put("explicitContent", explicitContent)
                put("instrumental", instrumental)
                put("durationMs", track.durationMs.coerceIn(0L, 36_000_000L))
                put("publicAccess", resolvedPublicAccess)
                put("downloadable", downloadable)
                put("featured", resolvedFeatured)
                put("trending", resolvedTrending)
                if (!resolvedTrending) {
                    put("trendingOrder", FieldValue.delete())
                }
                put("status", normalizedStatus)
                if (normalizedStatus == TrackStatus.APPROVED.value) {
                    put("rejectionReason", "")
                }
                put("updatedAt", FieldValue.serverTimestamp())
            }
            db.collection("tracks").document(track.id).update(updates).await()
            logActivity("edit_track_metadata", "track", track.id, "Updated metadata for \"$cleanTitle\"")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    /**
     * Surgically updates only explicitly approved metadata fields on an existing track document.
     * Permanent IDs (songCode, artistCode, asset IDs) and audioUrl are strictly forbidden here.
     */
    suspend fun patchTrackMetadataFields(
        track: Track,
        allowedUpdates: Map<String, String>
    ): Result<Unit> {
        val path = "tracks/${track.id}"
        return try {
            requireAdminSession()
            val updates = buildMap<String, Any> {
                allowedUpdates["title"]?.trim()?.take(120)?.takeIf { it.isNotEmpty() }?.let { put("title", it) }
                allowedUpdates["artistName"]?.trim()?.take(100)?.takeIf { it.isNotEmpty() }?.let { put("artistName", it) }
                allowedUpdates["genre"]?.trim()?.take(60)?.takeIf { it.isNotEmpty() }?.let { put("genre", it) }
                allowedUpdates["album"]?.trim()?.take(120)?.let { put("album", it) }
                allowedUpdates["releaseDate"]?.trim()?.take(40)?.takeIf { it.isNotEmpty() }?.let { put("releaseDate", it) }
                if (isNotEmpty()) {
                    put("updatedAt", FieldValue.serverTimestamp())
                }
            }
            if (updates.isEmpty()) return Result.success(Unit)
            db.collection("tracks").document(track.id).update(updates).await()
            logActivity(
                "ai_import_metadata_patch",
                "track",
                track.songCode ?: track.id,
                "Applied approved metadata fields (${updates.keys.filterNot { it == "updatedAt" }.joinToString(", ")}) to \"${track.title}\""
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun replaceTrackCoverAdmin(
        track: Track,
        newCoverUrl: String,
        coverPublicId: String? = null,
        coverAssetId: String? = null,
        coverSourceUrl: String? = null,
        coverSourceProvider: String? = null,
        coverAttribution: String? = null
    ): Result<Unit> {
        val path = "tracks/${track.id}"
        return try {
            requireAdminSession()
            val cleanCover = newCoverUrl.trim().take(800)
            require(cleanCover.startsWith("https://")) {
                "Cover artwork URL must use HTTPS."
            }
            val updates = buildMap<String, Any> {
                put("coverUrl", cleanCover)
                coverPublicId?.trim()?.take(300)?.takeIf { it.isNotEmpty() }?.let { put("coverPublicId", it) }
                coverAssetId?.trim()?.uppercase()?.take(32)?.takeIf { it.isNotEmpty() }?.let { put("coverAssetId", it) }
                coverSourceUrl?.trim()?.take(800)?.takeIf { it.isNotEmpty() }?.let { put("coverSourceUrl", it) }
                coverSourceProvider?.trim()?.take(80)?.takeIf { it.isNotEmpty() }?.let { put("coverSourceProvider", it) }
                coverAttribution?.trim()?.take(400)?.takeIf { it.isNotEmpty() }?.let { put("coverAttribution", it) }
                put("updatedAt", FieldValue.serverTimestamp())
            }
            db.collection("tracks").document(track.id).update(updates).await()
            logActivity(
                "replace_cover_art",
                "track",
                track.songCode ?: track.id,
                "Updated cover artwork for \"${track.title}\"${coverAssetId?.let { " ($it)" }.orEmpty()}"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun replaceTrackAudioAdmin(
        track: Track,
        newAudioUrl: String,
        audioPublicId: String? = null,
        audioFormat: String? = null,
        audioBytes: Long? = null,
        durationMs: Long? = null,
        newAudioAssetId: String? = null
    ): Result<Unit> {
        val path = "tracks/${track.id}"
        return try {
            requireAdminSession()
            val cleanAudio = newAudioUrl.trim().take(1000)
            require(cleanAudio.startsWith("https://")) {
                "Audio URL must use HTTPS."
            }
            val updates = buildMap<String, Any> {
                put("audioUrl", cleanAudio)
                audioPublicId?.trim()?.take(300)?.takeIf { it.isNotEmpty() }?.let { put("audioPublicId", it) }
                audioFormat?.trim()?.take(20)?.takeIf { it.isNotEmpty() }?.let { put("audioFormat", it) }
                audioBytes?.takeIf { it > 0L }?.let { put("audioBytes", it) }
                durationMs?.takeIf { it > 0L }?.let { put("durationMs", it.coerceIn(0L, 36_000_000L)) }
                newAudioAssetId?.trim()?.uppercase()?.take(32)?.takeIf { it.isNotEmpty() }?.let { put("audioAssetId", it) }
                put("updatedAt", FieldValue.serverTimestamp())
            }
            db.collection("tracks").document(track.id).update(updates).await()
            logActivity(
                "replace_audio_file",
                "track",
                track.songCode ?: track.id,
                "Replaced audio file for \"${track.title}\"${newAudioAssetId?.let { " ($it)" }.orEmpty()}"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun auditTrackMediaUrl(url: String): Result<Pair<Int, String>> = withContext(Dispatchers.IO) {
        runCatching {
            val clean = url.trim()
            require(clean.startsWith("https://") || clean.startsWith("http://")) {
                "Non-HTTP media reference ($clean)"
            }
            val headReq = Request.Builder()
                .url(clean)
                .head()
                .build()
            httpClient.newCall(headReq).execute().use { resp ->
                if (resp.isSuccessful) {
                    val cType = resp.header("Content-Type").orEmpty()
                    val len = resp.header("Content-Length")?.toLongOrNull()
                    val sizeLabel = len?.let { "${it / 1024} KB" } ?: "size unknown"
                    return@runCatching resp.code to "Healthy ($cType, $sizeLabel)"
                }
                if (resp.code == 405) {
                    val rangeReq = Request.Builder()
                        .url(clean)
                        .header("Range", "bytes=0-1023")
                        .get()
                        .build()
                    httpClient.newCall(rangeReq).execute().use { rangeResp ->
                        if (rangeResp.isSuccessful || rangeResp.code == 206) {
                            return@runCatching rangeResp.code to "Healthy (Range verified)"
                        }
                        throw IllegalStateException("HTTP ${rangeResp.code} ${rangeResp.message}")
                    }
                }
                throw IllegalStateException("HTTP ${resp.code} ${resp.message}")
            }
        }
    }

    suspend fun adminCreateTrack(
        title: String,
        artistName: String,
        genre: String,
        audioUrl: String,
        coverUrl: String?,
        lyrics: String?,
        durationMs: Long,
        featured: Boolean,
        trending: Boolean,
        downloadable: Boolean,
        instrumental: Boolean,
        album: String = "",
        trackIdOverride: String? = null,
        audioPublicId: String? = null,
        coverPublicId: String? = null,
        audioFormat: String? = null,
        audioBytes: Long? = null,
        genreId: String? = null,
        trendingOrder: Int? = null,
        status: String = TrackStatus.APPROVED.value,
        publicAccess: Boolean = true,
        releaseDate: String? = null,
        songCode: String? = null,
        audioAssetId: String? = null,
        coverAssetId: String? = null,
        artistId: String? = null,
        artistCode: String? = null,
        lyricsCode: String? = null,
        lyricsStatus: String? = null,
        writeActivityLog: Boolean = true,
        primaryArtistId: String? = null,
        artistCredits: List<com.example.data.model.TrackArtistCredit> = emptyList(),
        coverSourceUrl: String? = null,
        coverSourceProvider: String? = null,
        coverAttribution: String? = null
    ): Result<String> {
        val uid = requireAdminSession()
        val docRef = if (!trackIdOverride.isNullOrBlank()) {
            db.collection("tracks").document(trackIdOverride)
        } else {
            db.collection("tracks").document()
        }
        return try {
            val cleanTitle = title.trim().take(120)
            val cleanArtist = artistName.trim().take(100)
            val cleanGenre = genre.trim().take(60)
            val cleanAudio = audioUrl.trim().take(1000)
            require(cleanTitle.isNotEmpty() && cleanArtist.isNotEmpty() && cleanGenre.isNotEmpty() && cleanAudio.isNotEmpty()) {
                "Title, artist, genre, and audio URL are required."
            }
            val cleanSlugGenre = genreId?.trim()?.takeIf { it.isNotBlank() }
                ?: cleanGenre.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_').take(64).ifEmpty { null }
            val normalizedStatus = TrackStatus.fromRaw(status).value
            val resolvedPublic = normalizedStatus == TrackStatus.APPROVED.value && publicAccess
            val cleanLyrics = if (instrumental) null else lyrics?.trim()?.take(20000)?.takeIf { it.isNotEmpty() }
            val resolvedLyricsStatus = lyricsStatus?.trim()?.takeIf { it.isNotEmpty() }
                ?: if (cleanLyrics != null) "available" else "missing"
            val normalizedCredits = if (artistCredits.isNotEmpty()) {
                com.example.data.model.TrackArtistFormatter.normalizeCredits(artistCredits)
            } else {
                emptyList()
            }
            val effectivePrimaryArtistId = primaryArtistId?.trim()?.takeIf { it.isNotEmpty() }
                ?: normalizedCredits.firstOrNull { it.isPrimary }?.artistId?.takeIf { it.isNotBlank() }
                ?: artistId?.trim()?.takeIf { it.isNotEmpty() }
            val effectiveArtistDisplay = if (normalizedCredits.isNotEmpty()) {
                com.example.data.model.TrackArtistFormatter.formatDisplayNames(normalizedCredits, cleanArtist).take(160)
            } else {
                cleanArtist
            }
            val track = Track(
                id = docRef.id,
                title = cleanTitle,
                artistId = effectivePrimaryArtistId,
                primaryArtistId = effectivePrimaryArtistId,
                artistName = effectiveArtistDisplay,
                artists = normalizedCredits,
                album = album.trim().take(120),
                genreId = cleanSlugGenre,
                genre = cleanGenre,
                releaseDate = releaseDate?.trim()?.take(40)?.takeIf { it.isNotEmpty() },
                coverUrl = coverUrl?.trim()?.take(800)?.takeIf { it.isNotEmpty() },
                coverSourceUrl = coverSourceUrl?.trim()?.take(800)?.takeIf { it.isNotEmpty() },
                coverSourceProvider = coverSourceProvider?.trim()?.take(80)?.takeIf { it.isNotEmpty() },
                coverAttribution = coverAttribution?.trim()?.take(400)?.takeIf { it.isNotEmpty() },
                audioUrl = cleanAudio,
                durationMs = durationMs.coerceIn(0L, 36_000_000L),
                lyrics = cleanLyrics,
                uploaderId = uid,
                publicAccess = resolvedPublic,
                instrumental = instrumental,
                featured = if (resolvedPublic) featured else false,
                trending = if (resolvedPublic) trending else false,
                trendingOrder = if (resolvedPublic && trending) trendingOrder else null,
                downloadable = downloadable,
                status = normalizedStatus,
                audioPublicId = audioPublicId,
                coverPublicId = coverPublicId,
                audioFormat = audioFormat,
                audioBytes = audioBytes,
                ownerType = "admin",
                ownerUid = uid,
                isAdminUploaded = true,
                songCode = songCode?.trim()?.uppercase()?.take(32)?.takeIf { it.isNotEmpty() },
                audioAssetId = audioAssetId?.trim()?.uppercase()?.take(32)?.takeIf { it.isNotEmpty() },
                coverAssetId = coverAssetId?.trim()?.uppercase()?.take(32)?.takeIf { it.isNotEmpty() },
                artistCode = artistCode?.trim()?.uppercase()?.take(32)?.takeIf { it.isNotEmpty() },
                lyricsCode = lyricsCode?.trim()?.uppercase()?.take(32)?.takeIf { it.isNotEmpty() },
                lyricsStatus = resolvedLyricsStatus
            )
            docRef.set(track.toCreateMap()).await()
            if (writeActivityLog) {
                val logVerb = when {
                    resolvedPublic -> "Created & published track"
                    normalizedStatus == TrackStatus.DRAFT.value -> "Saved draft track"
                    normalizedStatus == TrackStatus.APPROVED.value -> "Created approved (unpublished) track"
                    else -> "Created track ($normalizedStatus)"
                }
                val codeSuffix = track.songCode?.let { " [$it]" }.orEmpty()
                logActivity("admin_create_track", "track", track.songCode ?: docRef.id, "$logVerb \"$cleanTitle\"$codeSuffix")
            }
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun clearTrackMediaReference(
        track: Track,
        clearCover: Boolean,
        clearAudio: Boolean
    ): Result<Unit> {
        val path = "tracks/${track.id}"
        return try {
            requireAdminSession()
            require(clearCover || clearAudio) { "Specify at least one media field to clear." }
            val updates = buildMap<String, Any> {
                if (clearCover) {
                    put("coverUrl", FieldValue.delete())
                    put("coverPublicId", FieldValue.delete())
                    put("artworkStorageRef", FieldValue.delete())
                }
                if (clearAudio) {
                    require(track.parsedStatus != TrackStatus.APPROVED) {
                        "Unpublish the track before removing its primary audio URL."
                    }
                    put("audioUrl", "")
                    put("audioPublicId", FieldValue.delete())
                }
                put("updatedAt", FieldValue.serverTimestamp())
            }
            db.collection("tracks").document(track.id).update(updates).await()
            logActivity(
                "clear_track_media",
                "track",
                track.id,
                "Cleared media on \"${track.title}\" (cover=$clearCover, audio=$clearAudio)"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    fun checkMediaUsage(
        mediaUrl: String,
        tracks: List<Track>,
        playlists: List<Playlist>,
        artists: List<Artist> = emptyList()
    ): MediaUsageReport {
        val target = mediaUrl.trim()
        if (target.isEmpty()) return MediaUsageReport(url = target)
        return MediaUsageReport(
            url = target,
            referencingTracks = tracks.filter { it.audioUrl.trim() == target || it.coverUrl?.trim() == target },
            referencingPlaylists = playlists.filter { it.coverUrl?.trim() == target },
            referencingArtists = artists.filter { it.imageUrl?.trim() == target }
        )
    }

    suspend fun createOrUpdatePlaylistAdmin(
        playlistId: String?,
        name: String,
        description: String,
        coverUrl: String?,
        visibility: String,
        trackIds: List<String>
    ): Result<String> {
        val docRef = if (playlistId.isNullOrBlank()) {
            db.collection("playlists").document()
        } else {
            db.collection("playlists").document(playlistId)
        }
        return try {
            val uid = requireAdminSession()
            val cleanName = name.trim().take(80)
            val cleanDesc = description.trim().take(500)
            require(cleanName.isNotEmpty()) { "Playlist title is required." }
            val normalizedVisibility = if (visibility.equals("public", ignoreCase = true)) "public" else "private"
            val cleanTrackIds = trackIds.distinct().take(100)
            val cleanCover = coverUrl?.trim()?.take(600)?.takeIf { it.isNotEmpty() }

            if (playlistId.isNullOrBlank()) {
                val ownerLabel = auth.currentUser?.displayName?.trim()?.take(60)?.ifEmpty { null }
                    ?: "Vishify UG Curators"
                val playlist = Playlist(
                    id = docRef.id,
                    name = cleanName,
                    description = cleanDesc,
                    coverUrl = cleanCover,
                    trackIds = cleanTrackIds,
                    ownerId = uid,
                    ownerName = ownerLabel,
                    visibility = normalizedVisibility,
                    ownerType = "admin",
                    isAdminPlaylist = true
                )
                docRef.set(playlist.toCreateMap()).await()
                syncAdminPlaylistEntries(docRef.id, cleanTrackIds, uid)
                logActivity(
                    "admin_create_playlist",
                    "playlist",
                    docRef.id,
                    "Created curated playlist \"$cleanName\" ($normalizedVisibility, ${cleanTrackIds.size} tracks)"
                )
            } else {
                val updates = buildMap<String, Any> {
                    put("name", cleanName)
                    put("description", cleanDesc)
                    put("visibility", normalizedVisibility)
                    put("trackIds", cleanTrackIds)
                    put("ownerType", "admin")
                    put("isAdminPlaylist", true)
                    if (cleanCover != null) {
                        put("coverUrl", cleanCover)
                    } else if (coverUrl != null) {
                        put("coverUrl", FieldValue.delete())
                    }
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                docRef.update(updates).await()
                syncAdminPlaylistEntries(docRef.id, cleanTrackIds, uid)
                logActivity(
                    "admin_update_playlist",
                    "playlist",
                    playlistId,
                    "Updated playlist \"$cleanName\" ($normalizedVisibility, ${cleanTrackIds.size} tracks)"
                )
            }
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            Result.failure(e)
        }
    }

    private suspend fun syncAdminPlaylistEntries(
        playlistId: String,
        orderedTrackIds: List<String>,
        addedByUid: String
    ) {
        runCatching {
            val entriesCol = db.collection("playlists").document(playlistId).collection("entries")
            val existing = entriesCol.get().await().documents
            val keep = orderedTrackIds.toSet()
            val batch = db.batch()
            existing.filter { it.id !in keep }.forEach { batch.delete(it.reference) }
            orderedTrackIds.forEachIndexed { index, songId ->
                val entry = PlaylistEntry(
                    entryId = songId,
                    playlistId = playlistId,
                    songId = songId,
                    position = index,
                    addedBy = addedByUid
                )
                batch.set(entriesCol.document(songId), entry.toCreateMap())
            }
            batch.commit().await()
        }
    }

    suspend fun updatePlaylistAdmin(
        playlistId: String,
        name: String,
        coverUrl: String?,
        visibility: String,
        trackIds: List<String>? = null
    ): Result<Unit> {
        val path = "playlists/$playlistId"
        return try {
            requireAdminSession()
            val cleanName = name.trim().take(80)
            require(cleanName.isNotEmpty()) { "Playlist name is required." }
            val normalizedVisibility = if (visibility.equals("public", ignoreCase = true)) "public" else "private"
            val updates = buildMap<String, Any> {
                put("name", cleanName)
                put("visibility", normalizedVisibility)
                coverUrl?.trim()?.take(600)?.let { put("coverUrl", it) }
                if (trackIds != null) {
                    put("trackIds", trackIds.distinct().take(100))
                }
                put("updatedAt", FieldValue.serverTimestamp())
            }
            db.collection("playlists").document(playlistId).update(updates).await()
            logActivity("admin_update_playlist", "playlist", playlistId, "Updated playlist \"$cleanName\" ($normalizedVisibility)")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deletePlaylistAdmin(playlistId: String): Result<Unit> {
        val path = "playlists/$playlistId"
        return try {
            requireAdminSession()
            db.collection("playlists").document(playlistId).delete().await()
            logActivity("admin_delete_playlist", "playlist", playlistId, "Removed playlist")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun createOrUpdateArtist(
        artistId: String?,
        name: String,
        primaryGenre: String,
        biography: String,
        imageUrl: String?,
        published: Boolean = true,
        verified: Boolean = false,
        trending: Boolean = false,
        country: String? = null,
        artistCode: String? = null,
        imageAssetId: String? = null,
        newArtistDocIdOverride: String? = null,
        writeActivityLog: Boolean = true
    ): Result<Unit> {
        val docRef = when {
            !artistId.isNullOrBlank() -> db.collection("artists").document(artistId)
            !newArtistDocIdOverride.isNullOrBlank() -> db.collection("artists").document(newArtistDocIdOverride)
            else -> db.collection("artists").document()
        }
        return try {
            requireAdminSession()
            val cleanName = name.trim().take(100)
            val cleanGenre = primaryGenre.trim().take(60).ifEmpty { "Afrobeat" }
            val cleanBio = biography.trim().take(2000)
            val cleanImg = imageUrl?.trim()?.take(600)?.takeIf { it.isNotEmpty() }
            val cleanCountry = country?.trim()?.take(80)?.takeIf { it.isNotEmpty() }
            val cleanArtistCode = artistCode?.trim()?.uppercase()?.take(32)?.takeIf { it.isNotEmpty() }
            val cleanImageAssetId = imageAssetId?.trim()?.uppercase()?.take(32)?.takeIf { it.isNotEmpty() }
            require(cleanName.isNotEmpty()) { "Artist name is required." }

            if (artistId.isNullOrBlank()) {
                val artist = Artist(
                    name = cleanName,
                    primaryGenre = cleanGenre,
                    biography = cleanBio,
                    country = cleanCountry,
                    imageUrl = cleanImg,
                    published = published,
                    verified = verified,
                    trending = trending,
                    artistCode = cleanArtistCode,
                    imageAssetId = cleanImageAssetId
                )
                docRef.set(artist.toCreateMap()).await()
                if (writeActivityLog) {
                    val codeSuffix = cleanArtistCode?.let { " [$it]" }.orEmpty()
                    logActivity("create_artist", "artist", cleanArtistCode ?: docRef.id, "Created artist \"$cleanName\"$codeSuffix")
                }
            } else {
                val updates = buildMap<String, Any> {
                    put("name", cleanName)
                    put("primaryGenre", cleanGenre)
                    put("biography", cleanBio)
                    cleanCountry?.let { put("country", it) }
                    put("published", published)
                    put("verified", verified)
                    put("trending", trending)
                    cleanImg?.let { put("imageUrl", it) }
                    cleanArtistCode?.let { put("artistCode", it) }
                    cleanImageAssetId?.let { put("imageAssetId", it) }
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                docRef.update(updates).await()
                if (writeActivityLog) {
                    logActivity("update_artist", "artist", cleanArtistCode ?: artistId, "Updated artist \"$cleanName\"")
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun updateArtistPopular(
        artist: Artist,
        trending: Boolean,
        popularOrder: Int? = null
    ): Result<Unit> {
        val path = "artists/${artist.id}"
        return try {
            requireAdminSession()
            val updates = buildMap<String, Any> {
                put("trending", trending)
                if (trending && popularOrder != null) {
                    put("popularOrder", popularOrder.coerceIn(0, 10_000))
                } else if (!trending) {
                    put("popularOrder", FieldValue.delete())
                }
                put("updatedAt", FieldValue.serverTimestamp())
            }
            db.collection("artists").document(artist.id).update(updates).await()
            logActivity(
                if (trending) "add_popular_artist" else "remove_popular_artist",
                "artist",
                artist.id,
                "${if (trending) "Featured" else "Removed"} \"${artist.name}\" in Popular Artists"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun reorderPopularArtists(orderedArtistIds: List<String>): Result<Unit> {
        return try {
            requireAdminSession()
            val cleanIds = orderedArtistIds.distinct().take(100)
            if (cleanIds.isEmpty()) return Result.success(Unit)
            val batch = db.batch()
            cleanIds.forEachIndexed { index, artistId ->
                val ref = db.collection("artists").document(artistId)
                batch.update(
                    ref,
                    mapOf(
                        "trending" to true,
                        "popularOrder" to index,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            logActivity("reorder_popular_artists", "artist", "popular", "Reordered ${cleanIds.size} popular artists")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "artists")
            Result.failure(e)
        }
    }

    suspend fun deleteArtist(artistId: String): Result<Unit> {
        val path = "artists/$artistId"
        return try {
            requireAdminSession()
            db.collection("artists").document(artistId).delete().await()
            logActivity("delete_artist", "artist", artistId, "Deleted artist profile")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun saveGenre(
        genreId: String?,
        name: String,
        description: String = "",
        published: Boolean = true
    ): Result<String> {
        val cleanName = name.trim().take(60)
        val cleanDesc = description.trim().take(300)
        val slug = cleanName.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_').ifEmpty { "genre" }
        val docRef = if (genreId.isNullOrBlank()) {
            db.collection("genres").document(slug)
        } else {
            db.collection("genres").document(genreId)
        }
        return try {
            requireAdminSession()
            require(cleanName.isNotEmpty()) { "Genre name is required." }

            val existingGenres = db.collection("genres").get().await()
                .toObjects(Genre::class.java)
            val duplicate = existingGenres.firstOrNull { existing ->
                existing.name.trim().equals(cleanName, ignoreCase = true) && existing.id != genreId
            }
            require(duplicate == null) {
                "Genre \"${duplicate?.name}\" already exists."
            }

            if (genreId.isNullOrBlank()) {
                docRef.set(
                    buildMap<String, Any> {
                        put("name", cleanName)
                        if (cleanDesc.isNotEmpty()) put("description", cleanDesc)
                        put("published", published)
                        put("createdAt", FieldValue.serverTimestamp())
                        put("updatedAt", FieldValue.serverTimestamp())
                    }
                ).await()
                logActivity("create_genre", "genre", docRef.id, "Created genre \"$cleanName\" (published=$published)")
            } else {
                docRef.update(
                    mapOf(
                        "name" to cleanName,
                        "description" to cleanDesc,
                        "published" to published,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                logActivity("update_genre", "genre", genreId, "Updated genre \"$cleanName\" (published=$published)")
            }
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun createGenre(name: String): Result<Unit> {
        return saveGenre(genreId = null, name = name, description = "", published = true).map { }
    }

    suspend fun deleteGenre(genreId: String): Result<Unit> {
        val path = "genres/$genreId"
        return try {
            requireAdminSession()
            db.collection("genres").document(genreId).delete().await()
            logActivity("delete_genre", "genre", genreId, "Deleted genre")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun publishAnnouncement(title: String, message: String): Result<Unit> {
        return manageAnnouncement(null, title, message, published = true, delete = false)
    }

    suspend fun manageAnnouncement(
        announcementId: String?,
        title: String,
        message: String,
        published: Boolean,
        delete: Boolean = false
    ): Result<Unit> {
        val docRef = if (announcementId.isNullOrBlank()) {
            db.collection("announcements").document()
        } else {
            db.collection("announcements").document(announcementId)
        }
        return try {
            requireAdminSession()
            if (delete) {
                require(!announcementId.isNullOrBlank()) { "Announcement ID required for deletion." }
                docRef.delete().await()
                logActivity("delete_announcement", "announcement", announcementId, "Deleted announcement")
                return Result.success(Unit)
            }
            val cleanTitle = title.trim().take(120)
            val cleanMessage = message.trim().take(500)
            require(cleanTitle.isNotEmpty() && cleanMessage.isNotEmpty()) {
                "Announcement title and message are required."
            }
            if (announcementId.isNullOrBlank()) {
                docRef.set(
                    mapOf(
                        "title" to cleanTitle,
                        "message" to cleanMessage,
                        "published" to published,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                logActivity("publish_announcement", "announcement", docRef.id, "Published \"$cleanTitle\"")
            } else {
                docRef.update(
                    mapOf(
                        "title" to cleanTitle,
                        "message" to cleanMessage,
                        "published" to published,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                logActivity("update_announcement", "announcement", announcementId, "Updated \"$cleanTitle\" (published=$published)")
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun restrictUserAccount(userId: String, reason: String): Result<Unit> {
        val path = "users/$userId"
        return try {
            val actorUid = requireAdminSession()
            require(userId.isNotBlank() && userId != actorUid) {
                "You cannot restrict your own active account."
            }
            val cleanReason = reason.trim().take(300).ifEmpty {
                "Account restricted by Vishify UG administration."
            }
            db.collection("users").document(userId).update(
                mapOf(
                    "accountStatus" to "restricted",
                    "restrictionReason" to cleanReason,
                    "restrictedAt" to FieldValue.serverTimestamp(),
                    "restrictedBy" to actorUid,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            runCatching {
                sendUserNotificationRecord(
                    userId = userId,
                    title = "Account Restricted",
                    message = "Uploads & community submissions have been restricted: $cleanReason",
                    category = "account"
                )
            }
            logActivity("restrict_user", "user", userId, "Restricted user $userId: $cleanReason")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun restoreUserAccount(userId: String): Result<Unit> {
        val path = "users/$userId"
        return try {
            requireAdminSession()
            require(userId.isNotBlank()) { "User ID is required." }
            db.collection("users").document(userId).update(
                mapOf(
                    "accountStatus" to "active",
                    "restrictionReason" to "",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            runCatching {
                sendUserNotificationRecord(
                    userId = userId,
                    title = "Account Restored",
                    message = "Your Vishify UG account permissions have been restored.",
                    category = "account"
                )
            }
            logActivity("restore_user", "user", userId, "Restored active status for user $userId")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun sendNotificationToListeners(
        targetUserId: String?,
        title: String,
        message: String,
        category: String = "system"
    ): Result<Int> {
        val audience = if (!targetUserId.isNullOrBlank()) "specific_listener" else "all_listeners"
        return sendAudienceNotification(
            audience = audience,
            targetUserId = targetUserId,
            title = title,
            message = message,
            category = category
        )
    }

    suspend fun sendAudienceNotification(
        audience: String,
        targetUserId: String?,
        title: String,
        message: String,
        category: String = "system"
    ): Result<Int> {
        return try {
            val actorUid = requireAdminSession()
            val cleanTitle = title.trim().take(120)
            val cleanMessage = message.trim().take(500)
            val cleanCategory = category.trim().take(40).ifEmpty { "system" }
            require(cleanTitle.isNotEmpty() && cleanMessage.isNotEmpty()) {
                "Notification title and message are required."
            }
            val normalizedAudience = when (audience.lowercase().trim()) {
                "specific_listener" -> "specific_listener"
                "admins_moderators" -> "admins_moderators"
                else -> "all_listeners"
            }

            val recipientIds: List<String> = when (normalizedAudience) {
                "specific_listener" -> {
                    val cleanTarget = targetUserId?.trim().orEmpty()
                    require(cleanTarget.isNotEmpty()) { "Select a target listener UID for specific delivery." }
                    listOf(cleanTarget)
                }
                "admins_moderators" -> {
                    db.collection("admins").get().await()
                        .documents
                        .mapNotNull { AdminMember.fromDocumentSnapshot(it) }
                        .filter { it.active && it.uid.isNotBlank() }
                        .map { it.uid }
                        .ifEmpty { listOf(actorUid) }
                }
                else -> {
                    db.collection("users").limit(200).get().await()
                        .documents
                        .map { it.id }
                        .filter { it.isNotBlank() }
                }
            }

            var sent = 0
            recipientIds.distinct().forEach { uid ->
                if (normalizedAudience == "specific_listener") {
                    sendUserNotificationRecord(uid, cleanTitle, cleanMessage, cleanCategory)
                    sent++
                } else {
                    runCatching {
                        sendUserNotificationRecord(uid, cleanTitle, cleanMessage, cleanCategory)
                        sent++
                    }.onFailure { err ->
                        Log.w("AdminRepository", "Skipped broadcast notification for $uid: ${err.message}")
                    }
                }
            }

            val deliveryDetail = "Stored $sent in-app alert(s) in Firestore. Background FCM push dispatch requires a trusted server sender."
            db.collection("adminNotificationLogs").document().set(
                buildMap<String, Any> {
                    put("title", cleanTitle)
                    put("message", cleanMessage)
                    put("category", cleanCategory)
                    put("audience", normalizedAudience)
                    targetUserId?.trim()?.takeIf { it.isNotEmpty() }?.let { put("targetUserId", it.take(128)) }
                    put("recipientCount", sent)
                    put("deliveryStatus", "stored_in_firestore_only")
                    put("deliveryDetail", deliveryDetail)
                    put("sentByUid", actorUid)
                    auth.currentUser?.email?.takeIf { it.isNotBlank() }?.let { put("sentByEmail", it.take(160)) }
                    put("createdAt", FieldValue.serverTimestamp())
                }
            ).await()

            logActivity(
                "send_notification",
                "notifications",
                normalizedAudience,
                "Stored \"$cleanTitle\" for $sent recipient(s) ($normalizedAudience)"
            )
            Result.success(sent)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "users/notifications")
            Result.failure(e)
        }
    }

    suspend fun resolveReport(reportId: String, resolutionNote: String = "Reviewed by Vishify UG Admin"): Result<Unit> {
        val path = "reports/$reportId"
        return try {
            requireAdminSession()
            val cleanNote = resolutionNote.trim().take(300).ifEmpty { "Reviewed by Admin" }
            db.collection("reports").document(reportId).update(
                mapOf(
                    "status" to "resolved",
                    "resolutionNote" to cleanNote,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            logActivity("resolve_report", "report", reportId, cleanNote)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateMissingSongRequestStatus(
        request: MissingSongRequest,
        status: MissingSongRequestStatus,
        adminNote: String,
        fulfilledTrackId: String? = null
    ): Result<Unit> {
        val reqId = request.effectiveId
        val path = "missing_song_requests/$reqId"
        return try {
            requireAdminSession()
            require(reqId.isNotBlank()) { "Request ID is required." }
            val cleanNote = adminNote.trim().take(500)
            val updates = buildMap<String, Any> {
                put("status", status.value)
                put("admin_note", cleanNote)
                put("updated_at", FieldValue.serverTimestamp())
                if (!fulfilledTrackId.isNullOrBlank()) {
                    put("fulfilled_track_id", fulfilledTrackId.trim().take(128))
                }
            }
            db.collection("missing_song_requests").document(reqId).update(updates).await()
            if (request.user_uid.isNotBlank()) {
                val noteSuffix = if (cleanNote.isNotEmpty()) " Note: $cleanNote" else ""
                val msg = when (status) {
                    MissingSongRequestStatus.APPROVED ->
                        "Your request for \"${request.song_title}\" by ${request.artist_name} was approved.$noteSuffix"
                    MissingSongRequestStatus.FULFILLED ->
                        "\"${request.song_title}\" by ${request.artist_name} has been added to Vishify UG!$noteSuffix"
                    MissingSongRequestStatus.REJECTED ->
                        "Update on your request for \"${request.song_title}\": ${cleanNote.ifEmpty { "Could not be added at this time." }}"
                    MissingSongRequestStatus.PENDING ->
                        "Your request for \"${request.song_title}\" is pending review.$noteSuffix"
                }
                runCatching {
                    sendUserNotificationRecord(
                        userId = request.user_uid,
                        title = "Song Request ${status.label}",
                        message = msg,
                        category = "song_request"
                    )
                }
            }
            logActivity(
                "update_missing_song_request",
                "missing_song_request",
                reqId,
                "Marked \"${request.song_title}\" (${request.artist_name}) as ${status.label}"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteMissingSongRequest(requestId: String): Result<Unit> {
        val path = "missing_song_requests/$requestId"
        return try {
            requireAdminSession()
            require(requestId.isNotBlank()) { "Request ID is required." }
            db.collection("missing_song_requests").document(requestId).delete().await()
            logActivity("delete_missing_song_request", "missing_song_request", requestId, "Deleted missing song request")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun upsertAdminMember(
        uid: String,
        email: String,
        role: String,
        active: Boolean,
        permissions: List<String> = listOf("moderate", "metadata", "analytics")
    ): Result<Unit> {
        val cleanUid = uid.trim()
        val path = "admins/$cleanUid"
        return try {
            requireAdminSession()
            require(cleanUid.isNotEmpty() && email.isNotBlank()) {
                "Admin UID and email are required."
            }
            val normalizedRole = "super_admin"
            val docRef = db.collection("admins").document(cleanUid)
            val existingSnap = docRef.get().await()
            val normalizedEmail = email.trim().lowercase().take(160)
            val normalizedPerms = permissions.distinct().take(20).ifEmpty {
                DeveloperSecurityRepository.DEFAULT_SUPER_ADMIN_PERMISSIONS
            }
            if (existingSnap.exists()) {
                docRef.update(
                    mapOf(
                        "uid" to cleanUid,
                        "email" to normalizedEmail,
                        "role" to normalizedRole,
                        "active" to active,
                        "passcodeVerified" to true,
                        "permissions" to normalizedPerms,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "uid" to cleanUid,
                        "email" to normalizedEmail,
                        "role" to normalizedRole,
                        "active" to active,
                        "passcodeVerified" to true,
                        "permissions" to normalizedPerms,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            logActivity("upsert_admin", "admin", cleanUid, "Updated admin $email ($normalizedRole, active=$active)")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun revokeAdminMember(uid: String): Result<Unit> {
        val cleanUid = uid.trim()
        val path = "admins/$cleanUid"
        return try {
            val actorUid = requireAdminSession()
            require(cleanUid.isNotEmpty()) { "Admin UID is required." }
            require(cleanUid != actorUid) { "You cannot revoke your own active Super Admin record." }
            db.collection("admins").document(cleanUid).delete().await()
            logActivity("revoke_admin", "admin", cleanUid, "Revoked admin access")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun updatePlatformConfig(config: PlatformConfig): Result<Unit> {
        val path = "platformConfig/settings"
        return try {
            val uid = requireAdminSession()
            val payload = mapOf(
                "uploadsEnabled" to config.uploadsEnabled,
                "moderationRequired" to config.moderationRequired,
                "allowListenerDownloads" to config.allowListenerDownloads,
                "maintenanceMode" to config.maintenanceMode,
                "maintenanceMessage" to config.maintenanceMessage.trim().take(300),
                "minSupportedVersion" to config.minSupportedVersion.trim().take(24).ifEmpty { "1.0" },
                "updatedBy" to uid,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("platformConfig").document("settings").set(payload).await()
            logActivity(
                "update_platform_config",
                "platformConfig",
                "settings",
                "uploads=${config.uploadsEnabled}, moderation=${config.moderationRequired}, maintenance=${config.maintenanceMode}"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    private suspend fun sendUserNotificationRecord(
        userId: String,
        title: String,
        message: String,
        category: String
    ) {
        db.collection("users").document(userId).collection("notifications").document().set(
            mapOf(
                "userId" to userId,
                "title" to title.take(120),
                "message" to message.take(500),
                "category" to category.take(40),
                "readFlag" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
    }

    suspend fun logBulkImportSummary(
        action: String,
        targetType: String,
        targetId: String,
        details: String
    ) {
        logActivity(action, targetType, targetId, details)
    }

    private suspend fun logActivity(
        action: String,
        targetType: String,
        targetId: String,
        details: String
    ) {
        val user = auth.currentUser ?: return
        runCatching {
            db.collection("activityLogs").document().set(
                mapOf(
                    "actorUid" to user.uid,
                    "actorEmail" to (user.email ?: "").take(160),
                    "action" to action.take(60),
                    "targetType" to targetType.take(40),
                    "targetId" to targetId.take(128),
                    "details" to details.take(400),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
    }

    companion object {
        private fun defaultAuditHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .build()
    }
}

