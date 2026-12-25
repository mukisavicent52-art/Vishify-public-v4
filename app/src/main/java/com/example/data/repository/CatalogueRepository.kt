package com.example.data.repository

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import com.example.R
import com.example.data.model.AdminMember
import com.example.data.model.AdminRoleAccess
import com.example.data.model.Announcement
import com.example.data.model.Artist
import com.example.data.model.Genre
import com.example.data.model.LikedTrack
import com.example.data.model.ListeningHistoryEntry
import com.example.data.model.MissingSongRequest
import com.example.data.model.MissingSongRequestStatus
import com.example.data.model.MissingSongRequestValidation
import com.example.data.model.PlatformConfig
import com.example.data.model.Playlist
import com.example.data.model.PlaylistEntry
import com.example.data.model.RecentSearch
import com.example.data.model.StagedUploadMedia
import com.example.data.model.StagedUploadState
import com.example.data.model.Track
import com.example.data.model.TrackFileNaming
import com.example.data.model.TrackStatus
import com.example.data.model.UploadStage
import com.example.data.model.UserArtistOrderPreference
import com.example.data.model.UserNotification
import com.example.data.model.UserProfile
import com.example.data.remote.CloudinaryAudioUploadResult
import com.example.data.remote.CloudinaryCoverUploadResult
import com.example.data.remote.CloudinaryMediaUploader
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
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.snapshots
import com.google.firebase.storage.FirebaseStorage
import com.google.firebase.storage.storage
import com.google.firebase.storage.storageMetadata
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
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class ExtractedAudioMetadata(
    val title: String? = null,
    val artistName: String? = null,
    val album: String? = null,
    val genre: String? = null,
    val releaseDate: String? = null,
    val trackNumber: Int? = null,
    val durationMs: Long = 0L
)

class CatalogueRepository(
    private val db: FirebaseFirestore,
    private val appContext: Context,
    private val auth: FirebaseAuth = Firebase.auth,
    private val storage: FirebaseStorage = Firebase.storage,
    private val cloudinaryUploader: CloudinaryMediaUploader = CloudinaryMediaUploader(appContext.applicationContext)
) {
    constructor(context: Context) : this(
        db = FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        ),
        appContext = context.applicationContext
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in before accessing Firestore.")
    }

    private fun <T> safeSnapshotsFlow(
        uid: String,
        path: String,
        operationType: OperationType = OperationType.LIST,
        flowProvider: () -> Flow<T>
    ): Flow<T> = flow {
        require(uid.isNotBlank()) { "Authenticated UID required for $path" }
        emitAll(
            flowProvider().catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val exceptionToLog = firestoreError ?: (error as? Exception)
                if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                    handleFirestoreError(exceptionToLog, operationType, path)
                }
                throw error
            }
        )
    }

    fun observeUserProfile(userId: String): Flow<UserProfile?> =
        safeSnapshotsFlow(userId, "users/$userId", OperationType.GET) {
            db.collection("users").document(userId).snapshots()
                .map { snap -> snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
        }

    fun observePublicTracks(userId: String): Flow<List<Track>> =
        safeSnapshotsFlow(userId, "tracks") {
            db.collection("tracks")
                .whereEqualTo("publicAccess", true)
                .whereEqualTo("status", TrackStatus.APPROVED.value)
                .snapshots()
                .map { snap ->
                    snap.documents
                        .mapNotNull { Track.fromDocumentSnapshot(it) }
                        .filter { it.isPublishedPublicTrack }
                        .distinctBy { it.id }
                        .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                }
        }

    suspend fun fetchPublicTracks(userId: String): Result<List<Track>> {
        val path = "tracks"
        return try {
            require(userId.isNotBlank() && auth.currentUser?.uid == userId) {
                "Authenticated user required to refresh catalogue."
            }
            val query = db.collection("tracks")
                .whereEqualTo("publicAccess", true)
                .whereEqualTo("status", TrackStatus.APPROVED.value)
            val snap = try {
                query.get(Source.SERVER).await()
            } catch (e: FirebaseFirestoreException) {
                if (e.code != FirebaseFirestoreException.Code.UNAVAILABLE) throw e
                query.get().await()
            }
            val parsed = snap.documents
                .mapNotNull { Track.fromDocumentSnapshot(it) }
                .filter { it.isPublishedPublicTrack }
                .distinctBy { it.id }
                .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
            Result.success(parsed)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    suspend fun fetchArtists(userId: String): Result<List<Artist>> {
        return try {
            require(userId.isNotBlank() && auth.currentUser?.uid == userId) {
                "Authenticated user required to refresh artists."
            }
            val query = db.collection("artists").whereEqualTo("published", true)
            val snap = try {
                query.get(Source.SERVER).await()
            } catch (e: FirebaseFirestoreException) {
                if (e.code != FirebaseFirestoreException.Code.UNAVAILABLE) throw e
                query.get().await()
            }
            val parsed = snap.toObjects(Artist::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                .distinctBy { it.id }
                .sortedWith(
                    compareByDescending<Artist> { it.trending }
                        .thenBy { it.popularOrder ?: Int.MAX_VALUE }
                        .thenBy { it.name.lowercase() }
                )
            Result.success(parsed)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, "artists")
            Result.failure(e)
        }
    }

    suspend fun fetchGenres(userId: String): Result<List<Genre>> {
        return try {
            require(userId.isNotBlank() && auth.currentUser?.uid == userId) {
                "Authenticated user required to refresh genres."
            }
            val query = db.collection("genres").whereEqualTo("published", true)
            val snap = try {
                query.get(Source.SERVER).await()
            } catch (e: FirebaseFirestoreException) {
                if (e.code != FirebaseFirestoreException.Code.UNAVAILABLE) throw e
                query.get().await()
            }
            val parsed = snap.toObjects(Genre::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                .distinctBy { it.id }
                .sortedBy { it.name.lowercase() }
            Result.success(parsed)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, "genres")
            Result.failure(e)
        }
    }

    suspend fun fetchPublicPlaylists(userId: String): Result<List<Playlist>> {
        return try {
            require(userId.isNotBlank() && auth.currentUser?.uid == userId) {
                "Authenticated user required to refresh playlists."
            }
            val query = db.collection("playlists").whereEqualTo("visibility", "public")
            val snap = try {
                query.get(Source.SERVER).await()
            } catch (e: FirebaseFirestoreException) {
                if (e.code != FirebaseFirestoreException.Code.UNAVAILABLE) throw e
                query.get().await()
            }
            val parsed = snap.toObjects(Playlist::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                .distinctBy { it.id }
                .sortedWith(
                    compareByDescending<Playlist> { it.updatedAt?.toDate()?.time ?: 0L }
                        .thenBy { it.name.lowercase() }
                )
            Result.success(parsed)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, "playlists")
            Result.failure(e)
        }
    }

    suspend fun fetchAnnouncements(userId: String): Result<List<Announcement>> {
        return try {
            require(userId.isNotBlank() && auth.currentUser?.uid == userId) {
                "Authenticated user required to refresh announcements."
            }
            val query = db.collection("announcements").whereEqualTo("published", true)
            val snap = try {
                query.get(Source.SERVER).await()
            } catch (e: FirebaseFirestoreException) {
                if (e.code != FirebaseFirestoreException.Code.UNAVAILABLE) throw e
                query.get().await()
            }
            val parsed = snap.toObjects(Announcement::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                .distinctBy { it.id }
                .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
            Result.success(parsed)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, "announcements")
            Result.failure(e)
        }
    }

    private val lyricsHttpClient: OkHttpClient by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        OkHttpClient.Builder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(6, TimeUnit.SECONDS)
            .build()
    }

    suspend fun fetchTrackLyrics(track: Track, forceRefresh: Boolean = false): String? {
        if (track.instrumental) return null
        val existing = track.lyrics?.trim()?.takeIf { it.isNotBlank() }
        val existingHasTimestamps = existing != null &&
            com.example.data.model.LyricsParser.parse(existing).any { it.timestampMs != null }
        if (existingHasTimestamps || (existing != null && !forceRefresh)) {
            return existing
        }

        // 1. Check Firestore tracks/{trackId} in case synced lyrics were added recently
        val firestoreLyrics = withContext(Dispatchers.IO) {
            runCatching {
                val doc = db.collection("tracks").document(track.id).get().await()
                doc.getString("lyrics")?.trim()?.takeIf { it.isNotBlank() }
            }.getOrNull()
        }
        if (!firestoreLyrics.isNullOrBlank()) {
            val fsHasTimestamps = com.example.data.model.LyricsParser.parse(firestoreLyrics).any { it.timestampMs != null }
            if (fsHasTimestamps || (!forceRefresh && existing == null)) {
                return firestoreLyrics
            }
        }

        // 2. Fetch synced LRC (preferred) or plain lyrics from LRCLIB public API
        val remoteLyrics = withContext(Dispatchers.IO) {
            runCatching {
                val title = URLEncoder.encode(track.title.trim(), "UTF-8")
                val artist = URLEncoder.encode(track.artistName.trim(), "UTF-8")
                val durParam = (track.durationMs / 1000L).takeIf { it > 0L }?.let { "&duration=$it" } ?: ""
                val url = "https://lrclib.net/api/get?track_name=$title&artist_name=$artist$durParam"
                val req = Request.Builder()
                    .url(url)
                    .header("User-Agent", "VishifyUG/1.0 (Android)")
                    .build()
                lyricsHttpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use null
                    val body = resp.body?.string()?.takeIf { it.isNotBlank() } ?: return@use null
                    val json = JSONObject(body)
                    val synced = json.optString("syncedLyrics").trim().takeIf { it.isNotBlank() }
                    val plain = json.optString("plainLyrics").trim().takeIf { it.isNotBlank() }
                    synced ?: plain
                }
            }.getOrNull()
        }
        return remoteLyrics ?: firestoreLyrics ?: existing
    }

    fun observeUserUploads(userId: String): Flow<List<Track>> =
        safeSnapshotsFlow(userId, "tracks") {
            db.collection("tracks")
                .whereEqualTo("uploaderId", userId)
                .snapshots()
                .map { snap ->
                    snap.documents
                        .mapNotNull { Track.fromDocumentSnapshot(it) }
                        .distinctBy { it.id }
                        .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                }
        }

    fun observeArtists(userId: String): Flow<List<Artist>> =
        safeSnapshotsFlow(userId, "artists") {
            db.collection("artists")
                .whereEqualTo("published", true)
                .snapshots()
                .map { snap ->
                    snap.toObjects(Artist::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .distinctBy { it.id }
                        .sortedWith(
                            compareByDescending<Artist> { it.trending }
                                .thenBy { it.popularOrder ?: Int.MAX_VALUE }
                                .thenBy { it.name.lowercase() }
                        )
                }
        }

    fun observeGenres(userId: String): Flow<List<Genre>> =
        safeSnapshotsFlow(userId, "genres") {
            db.collection("genres")
                .whereEqualTo("published", true)
                .snapshots()
                .map { snap ->
                    snap.toObjects(Genre::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .distinctBy { it.id }
                        .sortedBy { it.name.lowercase() }
                }
        }

    fun observePublicPlaylists(userId: String): Flow<List<Playlist>> =
        safeSnapshotsFlow(userId, "playlists") {
            db.collection("playlists")
                .whereEqualTo("visibility", "public")
                .snapshots()
                .map { snap ->
                    snap.toObjects(Playlist::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .distinctBy { it.id }
                        .sortedWith(
                            compareByDescending<Playlist> { it.updatedAt?.toDate()?.time ?: 0L }
                                .thenBy { it.name.lowercase() }
                        )
                }
        }

    fun observeUserPlaylists(userId: String): Flow<List<Playlist>> =
        safeSnapshotsFlow(userId, "playlists") {
            db.collection("playlists")
                .whereEqualTo("ownerId", userId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(Playlist::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .distinctBy { it.id }
                        .sortedWith(
                            compareByDescending<Playlist> { it.updatedAt?.toDate()?.time ?: 0L }
                                .thenBy { it.name.lowercase() }
                        )
                }
        }

    fun observeLikedTracks(userId: String): Flow<List<LikedTrack>> =
        safeSnapshotsFlow(userId, "users/$userId/liked") {
            db.collection("users").document(userId).collection("liked")
                .snapshots()
                .map { snap -> snap.toObjects(LikedTrack::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
        }

    fun observeRecentSearches(userId: String): Flow<List<RecentSearch>> =
        safeSnapshotsFlow(userId, "users/$userId/recentSearches") {
            db.collection("users").document(userId).collection("recentSearches")
                .snapshots()
                .map { snap -> snap.toObjects(RecentSearch::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
        }

    fun observeListeningHistory(userId: String): Flow<List<ListeningHistoryEntry>> =
        safeSnapshotsFlow(userId, "users/$userId/listeningHistory") {
            db.collection("users").document(userId).collection("listeningHistory")
                .snapshots()
                .map { snap -> snap.toObjects(ListeningHistoryEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
        }

    fun observeNotifications(userId: String): Flow<List<UserNotification>> =
        safeSnapshotsFlow(userId, "users/$userId/notifications") {
            db.collection("users").document(userId).collection("notifications")
                .snapshots()
                .map { snap -> snap.toObjects(UserNotification::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
        }

    fun observeAnnouncements(userId: String): Flow<List<Announcement>> =
        safeSnapshotsFlow(userId, "announcements") {
            db.collection("announcements")
                .whereEqualTo("published", true)
                .snapshots()
                .map { snap ->
                    snap.toObjects(Announcement::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .distinctBy { it.id }
                        .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                }
        }

    suspend fun ensureUserProfile(
        displayName: String,
        email: String,
        avatarUrl: String?
    ): Result<Unit> {
        var docPath = "users/unknown"
        return try {
            val uid = requireUserId()
            docPath = "users/$uid"
            val docRef = db.collection("users").document(uid)
            val snapshot = docRef.get().await()
            val authUser = auth.currentUser
            val authDisplayName = authUser?.displayName?.trim().orEmpty()
            val resolvedEmail = email.trim().ifEmpty { authUser?.email.orEmpty() }.take(120)
            val fallbackName = resolvedEmail.substringBefore("@").trim().take(60)
            val safeName = authDisplayName.take(60)
                .ifEmpty { displayName.trim().take(60) }
                .ifEmpty { fallbackName }
                .ifEmpty { "Vishify Listener" }
            val safeAvatar = avatarUrl?.trim()?.take(600)?.takeIf { it.isNotEmpty() }

            if (!snapshot.exists()) {
                val payload = buildMap<String, Any> {
                    put("userId", uid)
                    put("displayName", safeName)
                    put("email", resolvedEmail)
                    safeAvatar?.let { put("avatarUrl", it) }
                    put("createdAt", FieldValue.serverTimestamp())
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                docRef.set(payload).await()
            } else {
                val existingName = snapshot.getString("displayName")?.trim().orEmpty()
                val existingAvatar = snapshot.getString("avatarUrl")?.trim().orEmpty()
                val updates = buildMap<String, Any> {
                    if (existingName.isEmpty() || (existingName == "Vishify Listener" && safeName != "Vishify Listener")) {
                        put("displayName", safeName)
                    }
                    if (resolvedEmail.isNotEmpty()) {
                        put("email", resolvedEmail)
                    }
                    if (existingAvatar.isEmpty()) {
                        safeAvatar?.let { put("avatarUrl", it) }
                    }
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                docRef.update(updates).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateUserProfileDisplayName(newDisplayName: String): Result<Unit> {
        var docPath = "users/unknown"
        return try {
            val uid = requireUserId()
            docPath = "users/$uid"
            val cleanName = newDisplayName.trim().take(60)
            require(cleanName.length >= 2) { "Display name must be at least 2 characters." }
            db.collection("users").document(uid).update(
                mapOf(
                    "displayName" to cleanName,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun checkIsAdmin(): Boolean = checkAdminAccess().isAdmin

    suspend fun checkAdminAccess(forceRefreshToken: Boolean = true): AdminRoleAccess {
        val user = auth.currentUser ?: return AdminRoleAccess()
        val tokenClaims = if (forceRefreshToken) {
            runCatching { user.getIdToken(true).await()?.claims }.getOrNull()
                ?: runCatching { user.getIdToken(false).await()?.claims }.getOrNull().orEmpty()
        } else {
            runCatching { user.getIdToken(false).await()?.claims }.getOrNull().orEmpty()
        }

        val adminDoc = runCatching { db.collection("admins").document(user.uid).get().await() }.getOrNull()
        val docExists = adminDoc?.exists() == true
        val member = if (docExists && adminDoc != null) {
            AdminMember.fromDocumentSnapshot(adminDoc)
        } else {
            null
        }
        val activeInDoc = if (docExists) {
            adminDoc?.getBoolean("active") ?: true
        } else {
            false
        }

        return AdminRoleAccess.resolveAccess(
            email = user.email,
            emailVerified = user.isEmailVerified,
            tokenClaims = tokenClaims,
            adminMember = member,
            adminDocActive = activeInDoc
        )
    }

    fun observePlatformConfig(): Flow<PlatformConfig> = flow {
        emitAll(
            db.collection("platformConfig").document("settings").snapshots()
                .map { snap ->
                    snap.toObject(PlatformConfig::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        ?: PlatformConfig()
                }
                .catch {
                    emit(PlatformConfig())
                }
        )
    }

    private companion object {
        const val PRIMARY_SUPER_ADMIN_EMAIL = AdminRoleAccess.PRIMARY_SUPER_ADMIN_EMAIL
    }

    suspend fun toggleLikeTrack(track: Track, currentlyLiked: Boolean): Result<Unit> {
        var docPath = "users/unknown/liked/${track.id}"
        return try {
            val uid = requireUserId()
            require(track.id.isNotBlank()) { "Track ID required" }
            val docRef = db.collection("users").document(uid).collection("liked").document(track.id)
            docPath = docRef.path
            if (currentlyLiked) {
                docRef.delete().await()
            } else {
                val payload = buildMap<String, Any> {
                    put("userId", uid)
                    put("trackId", track.id)
                    put("title", track.title.trim().take(120).ifEmpty { "Untitled" })
                    put("artistName", track.artistName.trim().take(100).ifEmpty { "Unknown Artist" })
                    track.coverUrl?.takeIf { it.isNotBlank() }?.let { put("coverUrl", it.take(600)) }
                    put("genre", track.genre.trim().take(60).ifEmpty { "Afrobeat" })
                    put("createdAt", FieldValue.serverTimestamp())
                }
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun recordListeningHistory(track: Track): Result<Unit> {
        var docPath = "users/unknown/listeningHistory/${track.id}"
        return try {
            val uid = requireUserId()
            if (track.id.isBlank()) return Result.success(Unit)
            val docRef = db.collection("users").document(uid).collection("listeningHistory").document(track.id)
            docPath = docRef.path
            val payload = buildMap<String, Any> {
                put("userId", uid)
                put("trackId", track.id)
                put("title", track.title.trim().take(120).ifEmpty { "Untitled" })
                put("artistName", track.artistName.trim().take(100).ifEmpty { "Unknown Artist" })
                track.coverUrl?.takeIf { it.isNotBlank() }?.let { put("coverUrl", it.take(600)) }
                put("playedAt", FieldValue.serverTimestamp())
            }
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveRecentSearch(queryText: String): Result<Unit> {
        val normalized = queryText.trim().take(100)
        if (normalized.isBlank()) return Result.success(Unit)
        var docPath = "users/unknown/recentSearches"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("recentSearches").document()
            docPath = docRef.path
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "query" to normalized,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteRecentSearch(searchId: String): Result<Unit> {
        var docPath = "users/unknown/recentSearches/$searchId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("recentSearches").document(searchId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun createPlaylist(
        name: String,
        isPublic: Boolean,
        ownerName: String,
        isAdminPlaylist: Boolean = false
    ): Result<String> {
        var docPath = "playlists"
        return try {
            val uid = requireUserId()
            val cleanName = name.trim().take(80)
            require(cleanName.isNotEmpty()) { "Playlist name is required" }
            val docRef = db.collection("playlists").document()
            docPath = docRef.path
            val playlist = Playlist(
                id = docRef.id,
                name = cleanName,
                trackIds = emptyList(),
                ownerId = uid,
                ownerName = ownerName.trim().take(60).ifEmpty { "Vishify Listener" },
                visibility = if (isPublic) "public" else "private",
                ownerType = if (isAdminPlaylist) "admin" else "user",
                isAdminPlaylist = isAdminPlaylist
            )
            docRef.set(playlist.toCreateMap()).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun renamePlaylist(
        playlistId: String,
        newName: String,
        isAdminUser: Boolean = false
    ): Result<Unit> {
        var docPath = "playlists/$playlistId"
        return try {
            val uid = requireUserId()
            val cleanName = newName.trim().take(80)
            require(cleanName.isNotEmpty()) { "Playlist name is required" }
            val docRef = db.collection("playlists").document(playlistId)
            docPath = docRef.path
            val snap = docRef.get().await()
            val existing = snap.toObject(Playlist::class.java)
            if (existing != null && !existing.canUserEdit(uid, isAdminUser)) {
                throw SecurityException("Official Vishify playlists cannot be renamed by listeners.")
            }
            docRef.update(
                mapOf(
                    "name" to cleanName,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deletePlaylist(
        playlistId: String,
        isAdminUser: Boolean = false
    ): Result<Unit> {
        var docPath = "playlists/$playlistId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("playlists").document(playlistId)
            docPath = docRef.path
            val snap = docRef.get().await()
            val existing = snap.toObject(Playlist::class.java)
            if (existing != null && !existing.canUserEdit(uid, isAdminUser)) {
                throw SecurityException("Official Vishify playlists cannot be deleted by listeners.")
            }
            runCatching {
                val entriesSnap = docRef.collection("entries").get().await()
                if (!entriesSnap.isEmpty) {
                    val batch = db.batch()
                    entriesSnap.documents.forEach { batch.delete(it.reference) }
                    batch.commit().await()
                }
            }
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updatePlaylistTracks(
        playlist: Playlist,
        newTrackIds: List<String>,
        isAdminUser: Boolean = false
    ): Result<Unit> {
        var docPath = "playlists/${playlist.id}"
        return try {
            val uid = requireUserId()
            if (!playlist.canUserEdit(uid, isAdminUser)) {
                throw SecurityException("Official Vishify playlists cannot be edited by listeners.")
            }
            val bounded = newTrackIds.distinct().take(100)
            val docRef = db.collection("playlists").document(playlist.id)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "trackIds" to bounded,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            syncPlaylistEntriesInternal(playlist.id, bounded, uid)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    private suspend fun syncPlaylistEntriesInternal(
        playlistId: String,
        orderedTrackIds: List<String>,
        addedByUid: String
    ) {
        runCatching {
            val entriesCol = db.collection("playlists").document(playlistId).collection("entries")
            val existingDocs = entriesCol.get().await().documents
            val keepIds = orderedTrackIds.toSet()
            val batch = db.batch()
            existingDocs.filter { it.id !in keepIds }.forEach { batch.delete(it.reference) }
            orderedTrackIds.forEachIndexed { index, songId ->
                val entryRef = entriesCol.document(songId)
                val entry = PlaylistEntry(
                    entryId = songId,
                    playlistId = playlistId,
                    songId = songId,
                    position = index,
                    addedBy = addedByUid
                )
                batch.set(entryRef, entry.toCreateMap())
            }
            batch.commit().await()
        }
    }

    fun observeUserMissingSongRequests(userId: String): Flow<List<MissingSongRequest>> =
        safeSnapshotsFlow(userId, "missing_song_requests") {
            db.collection("missing_song_requests")
                .whereEqualTo("user_uid", userId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(MissingSongRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.created_at }
                }
        }

    suspend fun submitMissingSongRequest(
        songTitle: String,
        artistName: String,
        album: String,
        songUrl: String,
        description: String,
        existingUserRequests: List<MissingSongRequest> = emptyList()
    ): Result<MissingSongRequest> {
        var docPath = "missing_song_requests"
        return try {
            val uid = requireUserId()
            val validationError = MissingSongRequestValidation.validate(
                songTitle = songTitle,
                artistName = artistName,
                songUrl = songUrl
            )
            require(validationError == null) { validationError ?: "Invalid song request." }

            val cleanTitle = songTitle.trim().take(120)
            val cleanArtist = artistName.trim().take(100)
            val cleanAlbum = album.trim().take(120)
            val cleanUrl = songUrl.trim().take(600)
            val cleanDesc = description.trim().take(800)
            val normalizedKey = MissingSongRequestValidation.normalizedKey(cleanTitle, cleanArtist)

            // Check both in-memory active requests and Firestore to prevent duplicates
            val localDup = MissingSongRequestValidation.findDuplicateRequest(
                songTitle = cleanTitle,
                artistName = cleanArtist,
                existingRequests = existingUserRequests,
                currentUserUid = uid
            )
            if (localDup != null) {
                throw IllegalStateException("You already submitted an open request for \"${localDup.song_title}\" by ${localDup.artist_name}.")
            }

            val remoteSnap = runCatching {
                db.collection("missing_song_requests")
                    .whereEqualTo("user_uid", uid)
                    .whereEqualTo("normalized_key", normalizedKey)
                    .get()
                    .await()
            }.getOrNull()
            val remoteDup = remoteSnap
                ?.toObjects(MissingSongRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?.firstOrNull {
                    it.parsedStatus != MissingSongRequestStatus.REJECTED
                }
            if (remoteDup != null) {
                throw IllegalStateException("A request for \"${remoteDup.song_title}\" by ${remoteDup.artist_name} is already ${remoteDup.parsedStatus.label.lowercase()}.")
            }

            val docRef = db.collection("missing_song_requests").document()
            docPath = docRef.path
            val userDisplayName = auth.currentUser?.displayName?.trim()?.take(80)?.ifEmpty { null }
                ?: auth.currentUser?.email?.substringBefore('@')?.take(60)
                ?: "Vishify Listener"

            val payload = buildMap<String, Any> {
                put("request_id", docRef.id)
                put("user_uid", uid)
                put("user_name", userDisplayName)
                put("song_title", cleanTitle)
                put("artist_name", cleanArtist)
                cleanAlbum.takeIf { it.isNotEmpty() }?.let { put("album", it) }
                cleanUrl.takeIf { it.isNotEmpty() }?.let { put("song_url", it) }
                cleanDesc.takeIf { it.isNotEmpty() }?.let { put("description", it) }
                put("status", MissingSongRequestStatus.PENDING.value)
                put("normalized_key", normalizedKey.take(250))
                put("created_at", FieldValue.serverTimestamp())
                put("updated_at", FieldValue.serverTimestamp())
            }
            docRef.set(payload).await()
            val nowTs = com.google.firebase.Timestamp.now()
            val request = MissingSongRequest(
                id = docRef.id,
                request_id = docRef.id,
                user_uid = uid,
                user_name = userDisplayName,
                song_title = cleanTitle,
                artist_name = cleanArtist,
                album = cleanAlbum.ifEmpty { null },
                song_url = cleanUrl.ifEmpty { null },
                description = cleanDesc.ifEmpty { null },
                status = MissingSongRequestStatus.PENDING.value,
                normalized_key = normalizedKey,
                created_at = nowTs,
                updated_at = nowTs
            )
            Result.success(request)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    fun observeUserArtistOrder(userId: String): Flow<List<String>> =
        safeSnapshotsFlow(userId, "users/$userId/preferences/artistOrder", OperationType.GET) {
            db.collection("users")
                .document(userId)
                .collection("preferences")
                .document("artistOrder")
                .snapshots()
                .map { snap ->
                    snap.toObject(UserArtistOrderPreference::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        ?.orderedArtistIds
                        .orEmpty()
                }
        }

    suspend fun saveUserArtistOrder(orderedArtistIds: List<String>): Result<Unit> {
        var docPath = "users/unknown/preferences/artistOrder"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users")
                .document(uid)
                .collection("preferences")
                .document("artistOrder")
            docPath = docRef.path
            val clean = orderedArtistIds.map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(200)
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "orderedArtistIds" to clean,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun extractAudioMetadata(uri: Uri): ExtractedAudioMetadata = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(appContext, uri)
            val title = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
                ?.trim()?.take(120)?.takeIf { it.isNotEmpty() }
            val artist = (
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                    ?: retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST)
                )?.trim()?.take(100)?.takeIf { it.isNotEmpty() }
            val album = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)
                ?.trim()?.take(120)?.takeIf { it.isNotEmpty() }
            val genre = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_GENRE)
                ?.trim()?.take(60)?.takeIf { it.isNotEmpty() }
            val rawDate = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DATE)
                ?: retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_YEAR)
            val releaseDate = rawDate?.trim()?.take(40)?.takeIf { it.isNotEmpty() }
            val rawTrackNum = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_CD_TRACK_NUMBER)
            val trackNumber = rawTrackNum?.substringBefore('/')?.trim()?.toIntOrNull()?.takeIf { it in 1..999 }
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
            ExtractedAudioMetadata(
                title = title,
                artistName = artist,
                album = album,
                genre = genre,
                releaseDate = releaseDate,
                trackNumber = trackNumber,
                durationMs = durationMs
            )
        } catch (_: Exception) {
            ExtractedAudioMetadata()
        } finally {
            runCatching { retriever.release() }
        }
    }

    suspend fun readLyricsFromUri(uri: Uri): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val content = appContext.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use {
                it.readText()
            } ?: throw IllegalStateException("Unable to read selected lyrics file.")
            val trimmed = content.trim()
            require(trimmed.isNotEmpty()) { "Selected lyrics file is empty." }
            trimmed.take(20000)
        }
    }

    suspend fun uploadAdminAudioAsset(
        uri: Uri,
        trackId: String,
        title: String,
        artistName: String,
        onProgress: (Float) -> Unit = {}
    ): CloudinaryAudioUploadResult = cloudinaryUploader.uploadAudio(
        uri = uri,
        trackId = trackId,
        trackTitle = title.trim().ifEmpty { "track" },
        artistName = artistName.trim().ifEmpty { "Vishify Artist" },
        onProgress = onProgress
    )

    suspend fun uploadAdminCoverAsset(
        uri: Uri,
        assetId: String,
        title: String,
        onProgress: (Float) -> Unit = {}
    ): CloudinaryCoverUploadResult = cloudinaryUploader.uploadCover(
        uri = uri,
        trackId = assetId,
        trackTitle = title.trim().ifEmpty { "artwork" },
        onProgress = onProgress
    )

    suspend fun uploadUserTrack(
        title: String,
        artistName: String,
        genre: String,
        audioUri: Uri?,
        remoteAudioUrl: String?,
        coverUri: Uri?,
        lyrics: String?,
        isPublic: Boolean,
        isInstrumental: Boolean,
        isAdminUser: Boolean,
        album: String? = null,
        releaseDate: String? = null,
        trackNumber: Int? = null,
        description: String? = null,
        explicitContent: Boolean = false,
        audioQuality: String? = null,
        stagedMedia: StagedUploadMedia? = null,
        onProgress: (Float, String) -> Unit = { _, _ -> },
        onStageUpdate: (StagedUploadState) -> Unit = {}
    ): Result<String> {
        var docPath = "tracks"
        var activeStage = UploadStage.VALIDATING
        var currentStaged: StagedUploadMedia? = stagedMedia

        fun emitStage(
            stage: UploadStage,
            progress: Float,
            status: String,
            staged: StagedUploadMedia? = currentStaged
        ) {
            activeStage = stage
            onProgress(progress.coerceIn(0f, 1f), status)
            onStageUpdate(
                StagedUploadState(
                    isUploading = true,
                    stage = stage,
                    progress = progress.coerceIn(0f, 1f),
                    statusText = status,
                    stagedMedia = staged
                )
            )
        }

        return try {
            val uid = requireUserId()
            val cleanTitle = title.trim().take(120)
            val cleanArtist = artistName.trim().take(100)
            val cleanGenre = genre.trim().take(60)
            val cleanAlbum = album?.trim()?.take(120)?.takeIf { it.isNotEmpty() }
            val cleanReleaseDate = releaseDate?.trim()?.take(40)?.takeIf { it.isNotEmpty() }
            val cleanTrackNum = trackNumber?.takeIf { it in 1..999 }
            val cleanDesc = description?.trim()?.take(1000)?.takeIf { it.isNotEmpty() }
            val cleanQuality = audioQuality?.trim()?.take(60)?.takeIf { it.isNotEmpty() }

            require(cleanTitle.isNotEmpty()) { "Song title is required." }
            require(cleanArtist.isNotEmpty()) { "Artist name is required." }
            require(cleanGenre.isNotEmpty()) { "Genre is required." }
            require(audioUri != null || !remoteAudioUrl.isNullOrBlank()) {
                "Select an audio file or provide an HTTPS audio stream URL."
            }
            if (audioUri == null) {
                val safeRemote = remoteAudioUrl!!.trim()
                require(safeRemote.startsWith("https://", ignoreCase = true)) {
                    "Audio stream URL must start with https://"
                }
            }

            emitStage(UploadStage.VALIDATING, 0.04f, "Validating audio, artwork, and metadata...")

            val audioSignature = if (audioUri != null) {
                "uri:${audioUri}|public:$isPublic"
            } else {
                "remote:${remoteAudioUrl.orEmpty().trim()}"
            }
            val coverSignature = if (coverUri != null) {
                "uri:${coverUri}|public:$isPublic"
            } else {
                "default_app_icon|public:$isPublic"
            }

            val reusableAudio = currentStaged?.takeIf {
                it.audioSourceSignature == audioSignature && it.audioUrl.isNotBlank()
            }
            val docRef = if (reusableAudio != null) {
                val candidateRef = db.collection("tracks").document(reusableAudio.draftTrackId)
                val alreadyExists = runCatching { candidateRef.get().await().exists() }.getOrDefault(false)
                if (alreadyExists) db.collection("tracks").document() else candidateRef
            } else {
                db.collection("tracks").document()
            }
            docPath = docRef.path
            val trackId = docRef.id

            if (reusableAudio == null) {
                activeStage = UploadStage.UPLOADING_AUDIO
                if (audioUri != null) {
                    emitStage(UploadStage.UPLOADING_AUDIO, 0.08f, "Preparing audio file...")
                    if (isPublic) {
                        val uploadedAudio = cloudinaryUploader.uploadAudio(
                            uri = audioUri,
                            trackId = trackId,
                            trackTitle = cleanTitle,
                            artistName = cleanArtist
                        ) { fraction ->
                            val scaled = 0.08f + (fraction.coerceIn(0f, 1f) * 0.62f)
                            val pct = (fraction.coerceIn(0f, 1f) * 100).toInt()
                            emitStage(UploadStage.UPLOADING_AUDIO, scaled, "Uploading audio to Cloudinary ($pct%)...")
                        }
                        currentStaged = StagedUploadMedia(
                            draftTrackId = trackId,
                            audioSourceSignature = audioSignature,
                            audioUrl = uploadedAudio.secureUrl,
                            audioDurationMs = uploadedAudio.durationMs,
                            audioPublicId = uploadedAudio.publicId.takeIf { it.isNotBlank() },
                            audioFormat = uploadedAudio.format,
                            audioBytes = uploadedAudio.bytes.takeIf { it > 0L }
                        )
                    } else {
                        val (storageUrl, durMs, ext, bytes) = uploadAudioToFirebaseStorage(
                            uri = audioUri,
                            userId = uid,
                            trackId = trackId,
                            trackTitle = cleanTitle,
                            artistName = cleanArtist
                        ) { fraction ->
                            val scaled = 0.08f + (fraction.coerceIn(0f, 1f) * 0.62f)
                            val pct = (fraction.coerceIn(0f, 1f) * 100).toInt()
                            emitStage(UploadStage.UPLOADING_AUDIO, scaled, "Uploading private audio securely ($pct%)...")
                        }
                        currentStaged = StagedUploadMedia(
                            draftTrackId = trackId,
                            audioSourceSignature = audioSignature,
                            audioUrl = storageUrl,
                            audioDurationMs = durMs,
                            audioFormat = ext,
                            audioBytes = bytes.takeIf { it > 0L }
                        )
                    }
                } else {
                    val cleanRemote = remoteAudioUrl!!.trim().take(1000)
                    emitStage(UploadStage.UPLOADING_AUDIO, 0.55f, "Validating remote audio URL...")
                    currentStaged = StagedUploadMedia(
                        draftTrackId = trackId,
                        audioSourceSignature = audioSignature,
                        audioUrl = cleanRemote,
                        audioDurationMs = 0L
                    )
                }
            } else {
                emitStage(UploadStage.UPLOADING_COVER, 0.72f, "Reusing already uploaded audio...")
            }

            val audioStageData = requireNotNull(currentStaged) { "Audio upload did not complete." }

            val reusableCover = audioStageData.takeIf {
                it.coverSourceSignature == coverSignature && !it.coverUrl.isNullOrBlank()
            }
            if (reusableCover == null) {
                activeStage = UploadStage.UPLOADING_COVER
                if (coverUri != null) {
                    emitStage(UploadStage.UPLOADING_COVER, 0.76f, "Uploading cover artwork...")
                    if (isPublic) {
                        val uploadedCover = cloudinaryUploader.uploadCover(
                            uri = coverUri,
                            trackId = trackId,
                            trackTitle = cleanTitle
                        ) { fraction ->
                            val scaled = 0.76f + (fraction.coerceIn(0f, 1f) * 0.14f)
                            emitStage(UploadStage.UPLOADING_COVER, scaled, "Uploading cover artwork to Cloudinary...")
                        }
                        currentStaged = audioStageData.copy(
                            coverSourceSignature = coverSignature,
                            coverUrl = uploadedCover.secureUrl,
                            coverPublicId = uploadedCover.publicId.takeIf { it.isNotBlank() },
                            artworkStorageRef = uploadedCover.publicId.takeIf { it.isNotBlank() }
                        )
                    } else {
                        val (coverUrl, storagePath) = uploadCoverToFirebaseStorage(coverUri, uid, trackId, cleanTitle)
                        currentStaged = audioStageData.copy(
                            coverSourceSignature = coverSignature,
                            coverUrl = coverUrl,
                            artworkStorageRef = storagePath
                        )
                    }
                } else {
                    emitStage(UploadStage.UPLOADING_COVER, 0.76f, "Uploading Vishify UG app icon cover...")
                    if (isPublic) {
                        val uploadedCover = cloudinaryUploader.uploadDefaultAppIconCover(
                            trackId = trackId,
                            trackTitle = cleanTitle
                        )
                        currentStaged = audioStageData.copy(
                            coverSourceSignature = coverSignature,
                            coverUrl = uploadedCover.secureUrl,
                            coverPublicId = uploadedCover.publicId.takeIf { it.isNotBlank() },
                            artworkStorageRef = uploadedCover.publicId.takeIf { it.isNotBlank() }
                        )
                    } else {
                        val (coverUrl, storagePath) = uploadDefaultAppIconCoverToFirebaseStorage(uid, trackId, cleanTitle)
                        currentStaged = audioStageData.copy(
                            coverSourceSignature = coverSignature,
                            coverUrl = coverUrl,
                            artworkStorageRef = storagePath
                        )
                    }
                }
            } else {
                emitStage(UploadStage.SAVING_RECORD, 0.90f, "Reusing already uploaded artwork...")
            }

            val completedMedia = requireNotNull(currentStaged)
            activeStage = UploadStage.SAVING_RECORD
            emitStage(UploadStage.SAVING_RECORD, 0.92f, "Saving song metadata to Firestore...")

            val initialStatus = when {
                !isPublic -> TrackStatus.PRIVATE.value
                isAdminUser -> TrackStatus.APPROVED.value
                else -> TrackStatus.PENDING.value
            }

            val cleanSlugArtist = cleanArtist.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_').take(64)
            val cleanSlugGenre = cleanGenre.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_').take(64)
            val cleanSlugAlbum = cleanAlbum?.lowercase()?.replace(Regex("[^a-z0-9]+"), "_")?.trim('_')?.take(64)

            val track = Track(
                id = trackId,
                title = cleanTitle,
                artistId = cleanSlugArtist.takeIf { it.isNotEmpty() },
                artistName = cleanArtist,
                albumId = cleanSlugAlbum?.takeIf { it.isNotEmpty() },
                album = cleanAlbum ?: "",
                genreId = cleanSlugGenre.takeIf { it.isNotEmpty() },
                genre = cleanGenre,
                releaseDate = cleanReleaseDate,
                trackNumber = cleanTrackNum,
                description = cleanDesc,
                explicitContent = explicitContent,
                audioQuality = cleanQuality ?: (completedMedia.audioFormat?.uppercase()?.let { "$it Studio" } ?: "Standard"),
                coverUrl = completedMedia.coverUrl,
                artworkStorageRef = completedMedia.artworkStorageRef,
                audioUrl = completedMedia.audioUrl,
                durationMs = completedMedia.audioDurationMs,
                lyrics = if (isInstrumental) null else lyrics?.trim()?.take(20000),
                uploaderId = uid,
                publicAccess = isPublic,
                instrumental = isInstrumental,
                featured = false,
                trending = false,
                downloadable = !isPublic || isAdminUser,
                status = initialStatus,
                audioPublicId = completedMedia.audioPublicId,
                coverPublicId = completedMedia.coverPublicId,
                audioFormat = completedMedia.audioFormat,
                audioBytes = completedMedia.audioBytes,
                ownerType = if (isAdminUser) "admin" else "user",
                ownerUid = uid,
                isAdminUploaded = isAdminUser
            )

            docRef.set(track.toCreateMap()).await()

            runCatching {
                val notifRef = db.collection("users").document(uid).collection("notifications").document()
                val statusMessage = when (initialStatus) {
                    TrackStatus.APPROVED.value -> "\"$cleanTitle\" is live in the Vishify UG catalogue."
                    TrackStatus.PENDING.value -> "\"$cleanTitle\" was submitted for catalogue moderation."
                    else -> "\"$cleanTitle\" was saved to your private uploads."
                }
                notifRef.set(
                    mapOf(
                        "userId" to uid,
                        "title" to "Upload Complete",
                        "message" to statusMessage,
                        "category" to "system",
                        "readFlag" to false,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            onProgress(1f, "Upload complete!")
            onStageUpdate(
                StagedUploadState(
                    isUploading = false,
                    stage = UploadStage.COMPLETED,
                    progress = 1f,
                    statusText = "Upload complete!",
                    stagedMedia = null
                )
            )
            Result.success(trackId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            val detailedError = "${activeStage.label} failed: ${e.message ?: "Unexpected error"}"
            onStageUpdate(
                StagedUploadState(
                    isUploading = false,
                    stage = activeStage,
                    progress = 0f,
                    statusText = detailedError,
                    failedStage = activeStage,
                    errorMessage = detailedError,
                    stagedMedia = currentStaged
                )
            )
            Result.failure(IllegalStateException(detailedError, e))
        }
    }

    private fun queryUriDisplayName(uri: Uri): String? {
        return runCatching {
            appContext.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx) else null
                } else {
                    null
                }
            }
        }.getOrNull()
    }

    private data class FirebaseAudioUploadResult(
        val downloadUrl: String,
        val durationMs: Long,
        val format: String,
        val bytes: Long
    )

    private suspend fun uploadAudioToFirebaseStorage(
        uri: Uri,
        userId: String,
        trackId: String,
        trackTitle: String,
        artistName: String,
        onTransferProgress: (Float) -> Unit = {}
    ): FirebaseAudioUploadResult {
        val staging = withContext(Dispatchers.IO) {
            val cacheUploadsDir = File(appContext.cacheDir, "upload_staging").apply { mkdirs() }
            val rawMime = appContext.contentResolver.getType(uri)?.lowercase().orEmpty()
            val displayName = queryUriDisplayName(uri)
            val ext = when {
                rawMime.contains("wav") -> "wav"
                rawMime.contains("ogg") -> "ogg"
                rawMime.contains("flac") -> "flac"
                rawMime.contains("mp4") || rawMime.contains("m4a") || rawMime.contains("aac") -> "m4a"
                else -> {
                    val lastSeg = (displayName ?: uri.lastPathSegment).orEmpty().lowercase()
                    when {
                        lastSeg.endsWith(".wav") -> "wav"
                        lastSeg.endsWith(".ogg") -> "ogg"
                        lastSeg.endsWith(".flac") -> "flac"
                        lastSeg.endsWith(".m4a") || lastSeg.endsWith(".aac") -> "m4a"
                        else -> "mp3"
                    }
                }
            }
            val safeAudioMime = if (rawMime.startsWith("audio/")) {
                rawMime
            } else {
                when (ext) {
                    "wav" -> "audio/wav"
                    "ogg" -> "audio/ogg"
                    "flac" -> "audio/flac"
                    "m4a" -> "audio/mp4"
                    else -> "audio/mpeg"
                }
            }
            val brandedFileName = TrackFileNaming.sanitizeMultipartSafeFileName(
                TrackFileNaming.buildBrandedAudioFileName(
                    appName = TrackFileNaming.resolveAppName(appContext),
                    title = trackTitle,
                    artistName = artistName,
                    extension = ext,
                    fallbackFileName = displayName ?: uri.lastPathSegment
                )
            )
            val brandedBase = brandedFileName.substringBeforeLast('.')
            val storageFileName = "${brandedBase}__${trackId}.$ext"
            val tempFile = File(cacheUploadsDir, storageFileName)
            appContext.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(tempFile).use { output ->
                    input.copyTo(output)
                }
            } ?: throw IllegalStateException("Unable to read selected audio file.")

            val maxAudioBytes = 50L * 1024L * 1024L
            val fileLength = tempFile.length()
            if (fileLength <= 0L) {
                runCatching { tempFile.delete() }
                throw IllegalStateException("Selected audio file is empty.")
            }
            if (fileLength > maxAudioBytes) {
                runCatching { tempFile.delete() }
                throw IllegalStateException("Audio file exceeds the 50 MB upload limit.")
            }

            var durationMs = 0L
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(tempFile.absolutePath)
                val durStr = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                durationMs = durStr?.toLongOrNull() ?: 0L
            } catch (_: Exception) {
            } finally {
                runCatching { retriever.release() }
            }
            Triple(tempFile, storageFileName, Triple(safeAudioMime, durationMs, ext to fileLength))
        }

        val (tempFile, storageFileName, details) = staging
        val (mime, durationMs, formatAndLength) = details
        val (ext, fileLength) = formatAndLength
        return try {
            val storageRef = storage.reference.child("tracks/$userId/$storageFileName")
            val metadata = storageMetadata { contentType = mime }
            val task = storageRef.putFile(Uri.fromFile(tempFile), metadata)
            task.addOnProgressListener { snap ->
                val total = snap.totalByteCount
                if (total > 0L) {
                    onTransferProgress(snap.bytesTransferred.toFloat() / total.toFloat())
                }
            }
            task.await()
            val downloadUrl = storageRef.downloadUrl.await().toString().take(1000)
            FirebaseAudioUploadResult(downloadUrl, durationMs, ext, fileLength)
        } finally {
            runCatching { tempFile.delete() }
        }
    }

    private suspend fun uploadCoverToFirebaseStorage(
        uri: Uri,
        userId: String,
        trackId: String,
        trackTitle: String
    ): Pair<String, String> {
        val staging = withContext(Dispatchers.IO) {
            val cacheCoversDir = File(appContext.cacheDir, "cover_staging").apply { mkdirs() }
            val rawMime = appContext.contentResolver.getType(uri)
            val displayName = queryUriDisplayName(uri)
            var transcodedToJpeg = false
            val descriptor = try {
                CloudinaryMediaUploader.validateCoverFormat(rawMime, displayName ?: uri.lastPathSegment)
            } catch (formatErr: Exception) {
                val cleanMime = rawMime?.substringBefore(';')?.trim()?.lowercase().orEmpty()
                if (cleanMime.isNotBlank() && !cleanMime.startsWith("image/")) {
                    throw formatErr
                }
                transcodedToJpeg = true
                com.example.data.remote.ValidatedMediaDescriptor(extension = "jpg", mimeType = "image/jpeg")
            }
            val brandedCoverName = TrackFileNaming.sanitizeMultipartSafeFileName(
                TrackFileNaming.buildBrandedCoverFileName(
                    appName = TrackFileNaming.resolveAppName(appContext),
                    title = trackTitle,
                    extension = descriptor.extension,
                    fallbackFileName = displayName ?: uri.lastPathSegment
                )
            )
            val storageFileName = "${brandedCoverName.substringBeforeLast('.')}__${trackId}.${descriptor.extension}"
            val tempFile = File(cacheCoversDir, storageFileName)
            if (transcodedToJpeg) {
                if (!CloudinaryMediaUploader.transcodeCoverUriToJpeg(appContext, uri, tempFile)) {
                    throw IllegalStateException("Unable to read or decode selected cover image.")
                }
            } else {
                appContext.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(tempFile).use { output ->
                        input.copyTo(output)
                    }
                } ?: throw IllegalStateException("Unable to read selected cover image.")
            }

            val maxCoverBytes = CloudinaryMediaUploader.MAX_COVER_BYTES
            if (tempFile.length() <= 0L) {
                runCatching { tempFile.delete() }
                throw IllegalStateException("Selected cover artwork is empty.")
            }
            if (tempFile.length() > maxCoverBytes) {
                runCatching { tempFile.delete() }
                throw IllegalStateException("Cover artwork exceeds the 10 MB upload limit.")
            }
            Triple(tempFile, storageFileName, descriptor.mimeType)
        }

        val (tempFile, storageFileName, mime) = staging
        val storagePath = "covers/$userId/$storageFileName"
        return try {
            val storageRef = storage.reference.child(storagePath)
            val metadata = storageMetadata { contentType = mime }
            storageRef.putFile(Uri.fromFile(tempFile), metadata).await()
            val url = storageRef.downloadUrl.await().toString().take(800)
            url to storagePath
        } finally {
            runCatching { tempFile.delete() }
        }
    }

    private suspend fun uploadDefaultAppIconCoverToFirebaseStorage(
        userId: String,
        trackId: String,
        trackTitle: String
    ): Pair<String, String> {
        val staging = withContext(Dispatchers.IO) {
            val cacheCoversDir = File(appContext.cacheDir, "cover_staging").apply { mkdirs() }
            val brandedCoverName = TrackFileNaming.sanitizeMultipartSafeFileName(
                TrackFileNaming.buildBrandedCoverFileName(
                    appName = TrackFileNaming.resolveAppName(appContext),
                    title = trackTitle,
                    extension = "jpg"
                )
            )
            val storageFileName = "${brandedCoverName.substringBeforeLast('.')}__${trackId}.jpg"
            val tempFile = File(cacheCoversDir, storageFileName)
            val rawCopied = runCatching {
                appContext.resources.openRawResource(R.drawable.vishify_launcher_mark_1796690134778).use { input ->
                    FileOutputStream(tempFile).use { output ->
                        input.copyTo(output)
                    }
                }
                tempFile.exists() && tempFile.length() > 0L
            }.getOrDefault(false)
            if (!rawCopied) {
                val bmp = BitmapFactory.decodeResource(appContext.resources, R.drawable.vishify_launcher_mark_1796690134778)
                    ?: throw IllegalStateException("App icon cover unavailable.")
                try {
                    FileOutputStream(tempFile).use { out ->
                        bmp.compress(Bitmap.CompressFormat.JPEG, 95, out)
                    }
                } finally {
                    bmp.recycle()
                }
            }
            tempFile to storageFileName
        }

        val (tempFile, storageFileName) = staging
        val storagePath = "covers/$userId/$storageFileName"
        return try {
            val storageRef = storage.reference.child(storagePath)
            val metadata = storageMetadata { contentType = "image/jpeg" }
            storageRef.putFile(Uri.fromFile(tempFile), metadata).await()
            val url = storageRef.downloadUrl.await().toString().take(800)
            url to storagePath
        } finally {
            runCatching { tempFile.delete() }
        }
    }

    suspend fun updateUserTrackMetadata(
        track: Track,
        title: String,
        artistName: String,
        genre: String,
        lyrics: String?,
        isPublic: Boolean,
        isInstrumental: Boolean,
        isAdminUser: Boolean = false
    ): Result<Unit> {
        var docPath = "tracks/${track.id}"
        return try {
            val uid = requireUserId()
            if (!track.canUserEdit(uid, isAdminUser)) {
                throw SecurityException("Official Vishify tracks cannot be modified by listeners.")
            }
            val cleanTitle = title.trim().take(120)
            val cleanArtist = artistName.trim().take(100)
            val cleanGenre = genre.trim().take(60)
            require(cleanTitle.isNotEmpty() && cleanArtist.isNotEmpty() && cleanGenre.isNotEmpty()) {
                "Title, artist, and genre are required."
            }
            val nextStatus = when {
                !isPublic -> TrackStatus.PRIVATE.value
                track.parsedStatus == TrackStatus.APPROVED -> TrackStatus.APPROVED.value
                else -> TrackStatus.PENDING.value
            }
            val docRef = db.collection("tracks").document(track.id)
            docPath = docRef.path
            val updates = buildMap<String, Any> {
                put("title", cleanTitle)
                put("artistName", cleanArtist)
                put("genre", cleanGenre)
                put("lyrics", if (isInstrumental) "" else (lyrics?.trim()?.take(20000) ?: ""))
                put("publicAccess", isPublic)
                put("instrumental", isInstrumental)
                put("status", nextStatus)
                put("updatedAt", FieldValue.serverTimestamp())
            }
            docRef.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteTrack(trackId: String, isAdminUser: Boolean = false): Result<Unit> {
        var docPath = "tracks/$trackId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("tracks").document(trackId)
            docPath = docRef.path
            val snapshot = runCatching { docRef.get().await() }.getOrNull()
            val trackObj = snapshot?.let { Track.fromDocumentSnapshot(it) }
            if (trackObj != null && !trackObj.canUserEdit(uid, isAdminUser)) {
                throw SecurityException("Official Vishify tracks cannot be deleted by listeners.")
            }
            val audioUrl = snapshot?.getString("audioUrl")
            val coverUrl = snapshot?.getString("coverUrl")
            docRef.delete().await()
            listOfNotNull(audioUrl, coverUrl)
                .filter { it.startsWith("https://firebasestorage.googleapis.com/") || it.startsWith("gs://") }
                .forEach { url ->
                    runCatching { storage.getReferenceFromUrl(url).delete().await() }
                }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun markNotificationRead(notificationId: String): Result<Unit> {
        var docPath = "users/unknown/notifications/$notificationId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("notifications").document(notificationId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "readFlag" to true,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun submitTrackReport(trackId: String, reason: String): Result<Unit> {
        var docPath = "reports"
        return try {
            val uid = requireUserId()
            val cleanReason = reason.trim().take(500)
            require(cleanReason.length >= 3) { "Please provide at least 3 characters describing the issue." }
            val docRef = db.collection("reports").document()
            docPath = docRef.path
            docRef.set(
                mapOf(
                    "trackId" to trackId,
                    "reporterId" to uid,
                    "reason" to cleanReason,
                    "status" to "open",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }
}
