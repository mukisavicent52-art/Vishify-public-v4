package com.example.data.repository

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import com.example.R
import com.example.data.model.FavoriteLocalTrack
import com.example.data.model.LocalSyncStatus
import com.example.data.remote.OperationType
import com.example.data.remote.handleFirestoreError
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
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
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest

class LocalTrackSyncRepository(
    private val db: FirebaseFirestore,
    private val appContext: Context,
    private val auth: FirebaseAuth = Firebase.auth,
    private val storage: FirebaseStorage = Firebase.storage
) {
    constructor(context: Context) : this(
        db = FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        ),
        appContext = context.applicationContext
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Please sign in to sync your favorite local tracks across devices.")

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

    fun observeFavoriteLocalTracks(userId: String): Flow<List<FavoriteLocalTrack>> =
        safeSnapshotsFlow(userId, "users/$userId/favoriteLocalTracks") {
            db.collection("users")
                .document(userId)
                .collection("favoriteLocalTracks")
                .snapshots()
                .map { snap ->
                    snap.documents
                        .mapNotNull { doc ->
                            runCatching {
                                doc.toObject(
                                    FavoriteLocalTrack::class.java,
                                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                                )?.let { parsed ->
                                    if (parsed.trackId.isBlank()) parsed.copy(trackId = doc.id) else parsed
                                }
                            }.getOrNull()
                        }
                        .sortedByDescending { it.updatedAt?.toDate()?.time ?: it.createdAt?.toDate()?.time ?: 0L }
                }
        }

    suspend fun importAndSyncFavoriteLocalTrack(
        uri: Uri,
        onProgress: (Float, String) -> Unit = { _, _ -> }
    ): Result<FavoriteLocalTrack> {
        var docPath = "users/unknown/favoriteLocalTracks"
        return try {
            val uid = requireUserId()
            onProgress(0.08f, "Reading local audio file...")
            val staged = withContext(Dispatchers.IO) { stageLocalAudio(uri) }
            val trackId = "lfav_${staged.fingerprint.take(24)}"
            val collectionRef = db.collection("users").document(uid).collection("favoriteLocalTracks")
            val docRef = collectionRef.document(trackId)
            docPath = docRef.path

            val existingDoc = runCatching { docRef.get().await() }.getOrNull()
            val storagePath = "tracks/$uid/$trackId.${staged.extension}"
            var cloudAudioUrl: String? = existingDoc?.getString("cloudAudioUrl")?.takeIf { it.isNotBlank() }
            var coverUrl: String? = existingDoc?.getString("coverUrl")?.takeIf { it.isNotBlank() }
            var coverStoragePath: String? = existingDoc?.getString("coverStoragePath")?.takeIf { it.isNotBlank() }

            try {
                if (cloudAudioUrl.isNullOrBlank()) {
                    onProgress(0.22f, "Syncing \"${staged.title}\" to cloud...")
                    val audioRef = storage.reference.child(storagePath)
                    val metadata = storageMetadata { contentType = staged.mimeType }
                    val uploadTask = audioRef.putFile(Uri.fromFile(staged.tempAudioFile), metadata)
                    uploadTask.addOnProgressListener { snap ->
                        val total = snap.totalByteCount
                        if (total > 0L) {
                            val pct = (snap.bytesTransferred.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                            onProgress(0.22f + pct * 0.56f, "Uploading audio (${(pct * 100).toInt()}%)...")
                        }
                    }
                    uploadTask.await()
                    cloudAudioUrl = audioRef.downloadUrl.await().toString().take(1000)
                }

                if (coverUrl.isNullOrBlank() && staged.tempCoverFile != null) {
                    onProgress(0.82f, "Syncing album cover...")
                    val candidateCoverPath = "covers/$uid/${trackId}_cover.jpg"
                    val coverRef = storage.reference.child(candidateCoverPath)
                    val coverMeta = storageMetadata { contentType = "image/jpeg" }
                    coverRef.putFile(Uri.fromFile(staged.tempCoverFile), coverMeta).await()
                    coverUrl = coverRef.downloadUrl.await().toString().take(800)
                    coverStoragePath = candidateCoverPath
                }

                onProgress(0.92f, "Saving sync record to Firestore...")
                val deviceName = buildDeviceLabel()
                val model = FavoriteLocalTrack(
                    id = trackId,
                    userId = uid,
                    trackId = trackId,
                    title = staged.title,
                    artistName = staged.artistName,
                    album = staged.album,
                    genre = staged.genre,
                    durationMs = staged.durationMs,
                    fileName = staged.fileName,
                    fileSizeBytes = staged.fileSizeBytes,
                    audioFormat = staged.extension,
                    deviceName = deviceName,
                    contentFingerprint = staged.fingerprint,
                    cloudAudioUrl = cloudAudioUrl,
                    storagePath = storagePath,
                    coverUrl = coverUrl,
                    coverStoragePath = coverStoragePath,
                    favorite = true,
                    syncStatus = LocalSyncStatus.SYNCED.value
                )

                if (existingDoc != null && existingDoc.exists()) {
                    val updates = buildMap<String, Any> {
                        put("title", model.title.take(120))
                        put("artistName", model.artistName.take(100))
                        model.album?.takeIf { it.isNotBlank() }?.let { put("album", it.take(120)) }
                        put("genre", model.genre.take(60))
                        put("durationMs", model.durationMs.coerceIn(0L, 36_000_000L))
                        put("fileName", model.fileName.take(200))
                        put("fileSizeBytes", model.fileSizeBytes.coerceIn(0L, 524_288_000L))
                        put("audioFormat", staged.extension.take(24))
                        deviceName.takeIf { it.isNotBlank() }?.let { put("deviceName", it) }
                        cloudAudioUrl?.let { put("cloudAudioUrl", it) }
                        put("storagePath", storagePath)
                        coverUrl?.let { put("coverUrl", it) }
                        coverStoragePath?.let { put("coverStoragePath", it) }
                        put("favorite", true)
                        put("syncStatus", LocalSyncStatus.SYNCED.value)
                        put("lastSyncedAt", FieldValue.serverTimestamp())
                        put("updatedAt", FieldValue.serverTimestamp())
                    }
                    docRef.update(updates).await()
                } else {
                    docRef.set(model.toCreateMap(uid, trackId)).await()
                }

                onProgress(1f, "Synced \"${staged.title}\" across devices!")
                Result.success(model)
            } finally {
                runCatching { staged.tempAudioFile.delete() }
                runCatching { staged.tempCoverFile?.delete() }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun toggleFavorite(track: FavoriteLocalTrack): Result<Boolean> {
        var docPath = "users/unknown/favoriteLocalTracks/${track.effectiveId}"
        return try {
            val uid = requireUserId()
            val targetId = track.effectiveId
            val docRef = db.collection("users").document(uid).collection("favoriteLocalTracks").document(targetId)
            docPath = docRef.path
            val nextFavorite = !track.favorite
            docRef.update(
                mapOf(
                    "favorite" to nextFavorite,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(nextFavorite)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateMetadata(
        track: FavoriteLocalTrack,
        title: String,
        artistName: String,
        album: String?,
        genre: String
    ): Result<Unit> {
        var docPath = "users/unknown/favoriteLocalTracks/${track.effectiveId}"
        return try {
            val uid = requireUserId()
            val cleanTitle = title.trim().take(120)
            val cleanArtist = artistName.trim().take(100)
            val cleanGenre = genre.trim().take(60).ifEmpty { "Local Favorite" }
            require(cleanTitle.isNotEmpty() && cleanArtist.isNotEmpty()) {
                "Title and artist name are required."
            }
            val docRef = db.collection("users").document(uid).collection("favoriteLocalTracks").document(track.effectiveId)
            docPath = docRef.path
            val updates = buildMap<String, Any> {
                put("title", cleanTitle)
                put("artistName", cleanArtist)
                album?.trim()?.take(120)?.let { if (it.isNotEmpty()) put("album", it) }
                put("genre", cleanGenre)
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

    suspend fun removeFavoriteLocalTrack(track: FavoriteLocalTrack): Result<Unit> {
        var docPath = "users/unknown/favoriteLocalTracks/${track.effectiveId}"
        return try {
            val uid = requireUserId()
            val targetId = track.effectiveId
            val docRef = db.collection("users").document(uid).collection("favoriteLocalTracks").document(targetId)
            docPath = docRef.path
            docRef.delete().await()

            track.storagePath?.takeIf { it.isNotBlank() }?.let { path ->
                runCatching { storage.reference.child(path).delete().await() }
            }
            track.coverStoragePath?.takeIf { it.isNotBlank() }?.let { path ->
                runCatching { storage.reference.child(path).delete().await() }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    private data class StagedLocalAudio(
        val tempAudioFile: File,
        val tempCoverFile: File?,
        val fileName: String,
        val fileSizeBytes: Long,
        val extension: String,
        val mimeType: String,
        val fingerprint: String,
        val title: String,
        val artistName: String,
        val album: String?,
        val genre: String,
        val durationMs: Long
    )

    private fun stageLocalAudio(uri: Uri): StagedLocalAudio {
        val stagingDir = File(appContext.cacheDir, "local_sync_staging").apply { mkdirs() }
        val displayName = queryUriDisplayName(uri)?.trim()?.takeIf { it.isNotBlank() }
            ?: uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
            ?: "local_track.mp3"
        val rawMime = appContext.contentResolver.getType(uri)?.lowercase().orEmpty()
        val ext = resolveAudioExtension(rawMime, displayName)
        val mimeType = if (rawMime.startsWith("audio/")) rawMime else extensionToMime(ext)

        val tempAudioFile = File(stagingDir, "stage_${System.currentTimeMillis()}.$ext")
        val digest = MessageDigest.getInstance("SHA-256")
        var totalBytes = 0L

        appContext.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(tempAudioFile).use { output ->
                val buf = ByteArray(16 * 1024)
                while (true) {
                    val read = input.read(buf)
                    if (read == -1) break
                    output.write(buf, 0, read)
                    digest.update(buf, 0, read)
                    totalBytes += read
                }
            }
        } ?: throw IllegalStateException("Unable to read selected local audio file.")

        if (totalBytes <= 0L) {
            runCatching { tempAudioFile.delete() }
            throw IllegalStateException("Selected local audio file is empty.")
        }
        val maxAudioBytes = 50L * 1024L * 1024L
        if (totalBytes > maxAudioBytes) {
            runCatching { tempAudioFile.delete() }
            throw IllegalStateException("Local audio exceeds the 50 MB cloud sync limit.")
        }

        val fingerprint = digest.digest().joinToString("") { "%02x".format(it) }
        var extractedTitle: String? = null
        var extractedArtist: String? = null
        var extractedAlbum: String? = null
        var extractedGenre: String? = null
        var durationMs = 0L
        var tempCoverFile: File? = null

        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(tempAudioFile.absolutePath)
            extractedTitle = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)?.trim()
            extractedArtist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)?.trim()
                ?: retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST)?.trim()
            extractedAlbum = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)?.trim()
            extractedGenre = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_GENRE)?.trim()
            durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            val artBytes = retriever.embeddedPicture
            if (artBytes != null && artBytes.isNotEmpty() && artBytes.size <= 10 * 1024 * 1024) {
                val coverCandidate = File(stagingDir, "cover_${System.currentTimeMillis()}.jpg")
                FileOutputStream(coverCandidate).use { it.write(artBytes) }
                tempCoverFile = coverCandidate
            }
        } catch (_: Exception) {
        } finally {
            runCatching { retriever.release() }
        }

        val cleanFallbackTitle = displayName.substringBeforeLast('.').replace('_', ' ').trim().ifEmpty { "Local Track" }
        val resolvedTitle = extractedTitle?.takeIf { it.isNotBlank() }?.take(120) ?: cleanFallbackTitle.take(120)
        val resolvedArtist = extractedArtist?.takeIf { it.isNotBlank() }?.take(100) ?: "Local Device"
        val resolvedGenre = extractedGenre?.takeIf { it.isNotBlank() }?.take(60) ?: "Local Favorite"

        return StagedLocalAudio(
            tempAudioFile = tempAudioFile,
            tempCoverFile = tempCoverFile,
            fileName = displayName.take(200),
            fileSizeBytes = totalBytes,
            extension = ext,
            mimeType = mimeType,
            fingerprint = fingerprint,
            title = resolvedTitle,
            artistName = resolvedArtist,
            album = extractedAlbum?.takeIf { it.isNotBlank() }?.take(120),
            genre = resolvedGenre,
            durationMs = durationMs.coerceIn(0L, 36_000_000L)
        )
    }

    private fun queryUriDisplayName(uri: Uri): String? = runCatching {
        appContext.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) cursor.getString(idx) else null
            } else null
        }
    }.getOrNull()

    private fun resolveAudioExtension(mime: String, fileName: String): String {
        val lowerName = fileName.lowercase()
        return when {
            mime.contains("wav") || lowerName.endsWith(".wav") -> "wav"
            mime.contains("ogg") || lowerName.endsWith(".ogg") -> "ogg"
            mime.contains("flac") || lowerName.endsWith(".flac") -> "flac"
            mime.contains("mp4") || mime.contains("m4a") || mime.contains("aac") ||
                lowerName.endsWith(".m4a") || lowerName.endsWith(".aac") -> "m4a"
            mime.contains("webm") || lowerName.endsWith(".webm") -> "webm"
            else -> "mp3"
        }
    }

    private fun extensionToMime(ext: String): String = when (ext) {
        "wav" -> "audio/wav"
        "ogg" -> "audio/ogg"
        "flac" -> "audio/flac"
        "m4a" -> "audio/mp4"
        "webm" -> "audio/webm"
        else -> "audio/mpeg"
    }

    private fun buildDeviceLabel(): String {
        val manu = Build.MANUFACTURER.orEmpty().trim()
        val model = Build.MODEL.orEmpty().trim()
        val label = when {
            model.isBlank() -> manu
            model.startsWith(manu, ignoreCase = true) -> model
            else -> "$manu $model"
        }.trim().ifEmpty { "Android Device" }
        return label.take(80)
    }
}
