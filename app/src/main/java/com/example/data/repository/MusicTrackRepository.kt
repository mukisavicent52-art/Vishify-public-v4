package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.model.MusicTrack
import com.example.data.model.Track
import com.example.data.model.TrackStatus
import com.example.data.remote.OperationType
import com.example.data.remote.handleFirestoreError
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

/**
 * Repository layer responsible for storing and fetching [MusicTrack] records in Cloud Firestore.
 */
class MusicTrackRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        db = FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in before accessing Firestore.")
    }

    private fun <T> safeSnapshotsFlow(
        uid: String,
        path: String,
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
                    handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                }
                throw error
            }
        )
    }

    /**
     * Observes approved public [MusicTrack] records stored in Firestore `/tracks` sorted newest-first.
     */
    fun observeApprovedMusicTracks(userId: String): Flow<List<MusicTrack>> =
        safeSnapshotsFlow(userId, "tracks") {
            db.collection("tracks")
                .whereEqualTo("publicAccess", true)
                .whereEqualTo("status", TrackStatus.APPROVED.value)
                .snapshots()
                .map { snap ->
                    snap.documents
                        .mapNotNull { Track.fromDocumentSnapshot(it) }
                        .filter { it.isPublishedPublicTrack }
                        .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                        .map { it.toMusicTrack() }
                }
        }

    /**
     * Observes all [MusicTrack] records owned/uploaded by [userId] sorted newest-first.
     */
    fun observeUserMusicTracks(userId: String): Flow<List<MusicTrack>> =
        safeSnapshotsFlow(userId, "tracks") {
            db.collection("tracks")
                .whereEqualTo("uploaderId", userId)
                .snapshots()
                .map { snap ->
                    snap.documents
                        .mapNotNull { Track.fromDocumentSnapshot(it) }
                        .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                        .map { it.toMusicTrack() }
                }
        }

    /**
     * Combines approved public catalogue tracks and the signed-in user's uploads into one
     * deduplicated real-time stream sorted newest-first.
     */
    fun observeAllAccessibleMusicTracks(userId: String): Flow<List<MusicTrack>> =
        combine(
            observeApprovedMusicTracks(userId),
            observeUserMusicTracks(userId)
        ) { publicList, userList ->
            (publicList + userList)
                .distinctBy { it.id }
                .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
        }

    /**
     * Performs a one-shot Firestore query for shared approved public songs sorted newest-first.
     */
    suspend fun fetchApprovedMusicTracks(userId: String): Result<List<MusicTrack>> {
        val path = "tracks"
        return try {
            require(userId.isNotBlank() && auth.currentUser?.uid == userId) {
                "Authenticated user required to fetch music tracks."
            }
            val publicQuery = db.collection("tracks")
                .whereEqualTo("publicAccess", true)
                .whereEqualTo("status", TrackStatus.APPROVED.value)
            val publicSnap = try {
                publicQuery.get(Source.SERVER).await()
            } catch (e: FirebaseFirestoreException) {
                if (e.code != FirebaseFirestoreException.Code.UNAVAILABLE) throw e
                publicQuery.get().await()
            }
            val tracks = publicSnap.documents
                .mapNotNull { Track.fromDocumentSnapshot(it) }
                .filter { it.isPublishedPublicTrack }
                .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                .map { it.toMusicTrack() }
            Result.success(tracks)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    /**
     * Performs a one-shot Firestore query for approved public songs and user uploads.
     */
    suspend fun fetchMusicTracks(userId: String): Result<List<MusicTrack>> {
        val path = "tracks"
        return try {
            require(userId.isNotBlank() && auth.currentUser?.uid == userId) {
                "Authenticated user required to fetch music tracks."
            }
            val publicQuery = db.collection("tracks")
                .whereEqualTo("publicAccess", true)
                .whereEqualTo("status", TrackStatus.APPROVED.value)
            val userQuery = db.collection("tracks")
                .whereEqualTo("uploaderId", userId)

            val publicSnap = try {
                publicQuery.get(Source.SERVER).await()
            } catch (e: FirebaseFirestoreException) {
                if (e.code != FirebaseFirestoreException.Code.UNAVAILABLE) throw e
                publicQuery.get().await()
            }
            val userSnap = try {
                userQuery.get(Source.SERVER).await()
            } catch (e: FirebaseFirestoreException) {
                if (e.code != FirebaseFirestoreException.Code.UNAVAILABLE) throw e
                userQuery.get().await()
            }
            val combined = (
                publicSnap.documents.mapNotNull { Track.fromDocumentSnapshot(it) }.filter { it.isPublishedPublicTrack } +
                    userSnap.documents.mapNotNull { Track.fromDocumentSnapshot(it) }
                )
                .distinctBy { it.id }
                .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                .map { it.toMusicTrack() }
            Result.success(combined)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    /**
     * Persists a [MusicTrack] document in Firestore `/tracks/{trackId}` while honoring
     * moderation and ownership rules.
     */
    suspend fun storeMusicTrack(
        musicTrack: MusicTrack,
        isAdminUser: Boolean = false
    ): Result<String> {
        var docPath = "tracks"
        return try {
            val uid = requireUserId()
            val cleanTitle = musicTrack.title.trim().take(120)
            val cleanArtist = musicTrack.artist.trim().take(100)
            val cleanAudioUrl = musicTrack.audioUrl.trim().take(1000)
            require(cleanTitle.isNotEmpty()) { "Track title is required." }
            require(cleanArtist.isNotEmpty()) { "Artist name is required." }
            require(cleanAudioUrl.isNotEmpty()) { "Audio stream URL or file URI is required." }

            val resolvedStatus = when {
                !musicTrack.publicAccess -> TrackStatus.PRIVATE.value
                isAdminUser -> TrackStatus.APPROVED.value
                else -> TrackStatus.PENDING.value
            }

            val docRef = if (musicTrack.id.isNotBlank()) {
                db.collection("tracks").document(musicTrack.id)
            } else {
                db.collection("tracks").document()
            }
            docPath = docRef.path

            val sanitized = musicTrack.copy(
                title = cleanTitle,
                artist = cleanArtist,
                album = musicTrack.album.trim().take(120),
                audioUrl = cleanAudioUrl,
                duration = musicTrack.duration.coerceIn(0L, 36_000_000L),
                downloadable = !musicTrack.publicAccess || isAdminUser
            )

            docRef.set(
                sanitized.toCreateMap(
                    resolvedUploaderId = uid,
                    resolvedStatus = resolvedStatus,
                    isAdminOwner = isAdminUser
                )
            ).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteMusicTrack(trackId: String, isAdminUser: Boolean = false): Result<Unit> {
        var docPath = "tracks/$trackId"
        return try {
            val uid = requireUserId()
            require(trackId.isNotBlank()) { "Track ID is required." }
            val docRef = db.collection("tracks").document(trackId)
            docPath = docRef.path
            val snap = runCatching { docRef.get().await() }.getOrNull()
            val existing = snap?.let { Track.fromDocumentSnapshot(it) }
            if (existing != null && !existing.canUserEdit(uid, isAdminUser)) {
                throw SecurityException("Official Vishify tracks cannot be deleted by listeners.")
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
}
