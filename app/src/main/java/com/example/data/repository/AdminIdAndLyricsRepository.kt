package com.example.data.repository

import android.util.Log
import com.example.data.export.ExportHistoryEntry
import com.example.data.idmanagement.CatalogueAuditSnapshot
import com.example.data.idmanagement.DeletedRecordEntry
import com.example.data.idmanagement.IdEntityType
import com.example.data.idmanagement.LegacyMigrationReport
import com.example.data.idmanagement.LyricsApprovalMode
import com.example.data.idmanagement.LyricsImportBatch
import com.example.data.idmanagement.LyricsRecord
import com.example.data.idmanagement.LyricsStatus
import com.example.data.idmanagement.LyricsVersionEntry
import com.example.data.idmanagement.MediaAssetRecord
import com.example.data.lyrics.LyricsImportCandidate
import com.example.data.lyrics.LyricsManagementUtils
import com.example.data.model.Artist
import com.example.data.model.Track
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class AdminIdAndLyricsRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth,
    private val hasUnlockedSession: () -> Boolean
) {
    private fun requireAdmin(): String {
        val uid = auth.currentUser?.uid
        check(!uid.isNullOrBlank()) { "Sign in required." }
        check(hasUnlockedSession()) { "Unlock Super Admin session with Master Passcode." }
        return uid
    }

    private fun currentEmail(): String = auth.currentUser?.email.orEmpty().take(160)

    private inline fun <reified T> observeCollection(
        collection: String,
        orderField: String? = null,
        descending: Boolean = true,
        limit: Long = 300L
    ): Flow<List<T>> {
        val base: Query = db.collection(collection).let { ref ->
            val ordered = if (orderField != null) {
                ref.orderBy(orderField, if (descending) Query.Direction.DESCENDING else Query.Direction.ASCENDING)
            } else {
                ref
            }
            ordered.limit(limit)
        }
        return base.snapshots()
            .map { snap ->
                snap.documents.mapNotNull { doc ->
                    runCatching {
                        doc.toObject(T::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    }.getOrNull()
                }
            }
            .catch { err ->
                if (err is CancellationException) throw err
                Log.w(TAG, "Failed observing $collection: ${err.message}")
                emit(emptyList())
            }
    }

    fun observeMediaAssets(): Flow<List<MediaAssetRecord>> =
        observeCollection("mediaAssets", orderField = "createdAt", descending = true, limit = 400L)

    fun observeLyricsRecords(): Flow<List<LyricsRecord>> =
        observeCollection("lyricsRecords", orderField = "updatedAt", descending = true, limit = 400L)

    fun observeLyricsBatches(): Flow<List<LyricsImportBatch>> =
        observeCollection("lyricsImportBatches", orderField = "createdAt", descending = true, limit = 150L)

    fun observeDeletedRecords(): Flow<List<DeletedRecordEntry>> =
        observeCollection("deletedRecords", orderField = "deletedAt", descending = true, limit = 250L)

    fun observeExportHistory(): Flow<List<ExportHistoryEntry>> =
        observeCollection("catalogueExportHistory", orderField = "createdAt", descending = true, limit = 150L)

    suspend fun recordExportHistoryEntry(entry: ExportHistoryEntry): Result<String> {
        return try {
            val uid = requireAdmin()
            val docRef = db.collection("catalogueExportHistory").document()
            val sanitized = entry.copy(id = docRef.id, adminUid = uid)
            docRef.set(sanitized.toCreateMap()).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "recordExportHistoryEntry failed: ${e.message}")
            Result.failure(e)
        }
    }

    /**
     * Atomically allocates the next permanent sequential ID using a Firestore transaction
     * and reserves it permanently in /idRegistry/{code}. Deleted/replaced IDs are never reused.
     */
    suspend fun allocatePermanentId(
        entityType: IdEntityType,
        targetDocId: String
    ): Result<String> {
        return try {
            requireAdmin()
            val counterRef = db.collection("idCounters").document(entityType.counterKey)
            val allocated = db.runTransaction { tx ->
                val snap = tx.get(counterRef)
                val currentNext = (snap.getLong("nextNumber") ?: 1L).toInt().coerceAtLeast(1)
                var candidateNumber = currentNext
                var candidateCode = entityType.formatCode(candidateNumber)

                // Guard against legacy pre-populated IDs in idRegistry without looping excessively.
                var registryRef = db.collection("idRegistry").document(candidateCode)
                var guard = 0
                while (tx.get(registryRef).exists() && guard < 25) {
                    candidateNumber++
                    candidateCode = entityType.formatCode(candidateNumber)
                    registryRef = db.collection("idRegistry").document(candidateCode)
                    guard++
                }
                check(guard < 25) { "Counter drift detected for ${entityType.label}; run Legacy Migration to sync counters." }

                tx.set(
                    counterRef,
                    mapOf(
                        "prefix" to entityType.prefix,
                        "counterKey" to entityType.counterKey,
                        "nextNumber" to (candidateNumber + 1),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                tx.set(
                    registryRef,
                    mapOf(
                        "code" to candidateCode,
                        "entityType" to entityType.counterKey,
                        "targetDocId" to targetDocId.take(128),
                        "status" to "active",
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                candidateCode
            }.await()
            Result.success(allocated)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "allocatePermanentId(${entityType.prefix}) failed", e)
            Result.failure(e)
        }
    }

    /**
     * Marks a previously allocated ID as deleted or replaced inside /idRegistry/{code}.
     * The document is NEVER deleted so that the ID can never be reallocated.
     */
    suspend fun markRegistryStatus(code: String?, status: String): Result<Unit> {
        val clean = code?.trim()?.uppercase().orEmpty()
        if (clean.isEmpty()) return Result.success(Unit)
        return try {
            requireAdmin()
            db.collection("idRegistry").document(clean).update(
                mapOf(
                    "status" to status,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "markRegistryStatus($clean -> $status) failed: ${e.message}")
            Result.failure(e)
        }
    }

    /**
     * Registers a new media asset record (AUD/COV/IMG/LYR) linked to its parent Song/Artist ID.
     * By default, the previous asset is NOT marked 'replaced' until the caller verifies the parent
     * Song/Artist document update and invokes [confirmAssetReplacement].
     */
    suspend fun registerMediaAsset(
        entityType: IdEntityType,
        parentType: String,
        parentDocId: String,
        parentCode: String,
        url: String,
        publicId: String? = null,
        format: String? = null,
        bytes: Long? = null,
        previousAssetCode: String? = null,
        markOldReplacedImmediately: Boolean = false
    ): Result<String> {
        return try {
            val uid = requireAdmin()
            val normalizedParentType = if (parentType.trim().equals("track", true)) "song" else parentType.trim().lowercase()
            require(normalizedParentType == "song" || normalizedParentType == "artist") {
                "Invalid parent type '$parentType' for media asset."
            }
            val cleanParentCode = parentCode.trim().uppercase()
            require(cleanParentCode.isNotBlank()) { "Parent permanent ID is required to register ${entityType.label}." }
            require(url.trim().isNotBlank()) { "Asset URL is required to register ${entityType.label}." }

            val assetDocRef = db.collection("mediaAssets").document()
            val assetCode = allocatePermanentId(entityType, assetDocRef.id).getOrThrow()

            val record = MediaAssetRecord(
                id = assetDocRef.id,
                assetCode = assetCode,
                assetType = entityType.counterKey,
                parentType = normalizedParentType,
                parentDocId = parentDocId,
                parentCode = cleanParentCode,
                url = url,
                publicId = publicId,
                format = format,
                bytes = bytes,
                status = "active",
                previousAssetCode = previousAssetCode?.takeIf { it.isNotBlank() },
                createdByUid = uid
            )
            assetDocRef.set(record.toCreateMap()).await()

            if (markOldReplacedImmediately && !previousAssetCode.isNullOrBlank()) {
                confirmAssetReplacement(previousAssetCode, assetCode)
            }

            Result.success(assetCode)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "registerMediaAsset failed", e)
            Result.failure(e)
        }
    }

    /**
     * Marks the previous media asset as 'replaced' AFTER the new asset has been attached to
     * and verified on the parent Song or Artist document.
     */
    suspend fun confirmAssetReplacement(
        previousAssetCode: String?,
        newAssetCode: String
    ): Result<Unit> {
        val prev = previousAssetCode?.trim()?.uppercase().orEmpty()
        val next = newAssetCode.trim().uppercase()
        if (prev.isEmpty() || prev == next) return Result.success(Unit)
        return try {
            requireAdmin()
            val oldDocs = db.collection("mediaAssets")
                .whereEqualTo("assetCode", prev)
                .limit(5)
                .get()
                .await()
                .documents
            oldDocs.forEach { oldDoc ->
                oldDoc.reference.update(
                    mapOf(
                        "status" to "replaced",
                        "replacedByAssetCode" to next,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            markRegistryStatus(prev, "replaced").getOrThrow()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "confirmAssetReplacement($prev -> $next) failed", e)
            Result.failure(e)
        }
    }

    /**
     * Marks a newly registered asset as 'failed' if attaching it to the parent record failed,
     * preserving the old active asset and reserving the failed asset ID permanently.
     */
    suspend fun markAssetFailed(assetCode: String?): Result<Unit> {
        val clean = assetCode?.trim()?.uppercase().orEmpty()
        if (clean.isEmpty()) return Result.success(Unit)
        return try {
            requireAdmin()
            val docs = db.collection("mediaAssets")
                .whereEqualTo("assetCode", clean)
                .limit(5)
                .get()
                .await()
                .documents
            docs.forEach { doc ->
                doc.reference.update(
                    mapOf(
                        "status" to "failed",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            markRegistryStatus(clean, "deleted")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "markAssetFailed($clean) failed: ${e.message}")
            Result.failure(e)
        }
    }

    /**
     * Records a traceable admin activity entry with a mandatory permanent ACTxxx identifier.
     */
    suspend fun logRichActivity(
        action: String,
        targetType: String,
        targetId: String,
        details: String,
        previousValue: String? = null,
        newValue: String? = null,
        result: String = "success"
    ): Result<String> {
        val user = auth.currentUser ?: return Result.failure(IllegalStateException("Sign in required to log activity."))
        return try {
            requireAdmin()
            val docRef = db.collection("activityLogs").document()
            val actCode = allocatePermanentId(IdEntityType.ACTIVITY, docRef.id).getOrThrow()
            val payload = buildMap<String, Any> {
                put("activityCode", actCode)
                put("actorUid", user.uid)
                put("actorEmail", (user.email ?: "").take(160))
                put("action", action.take(60))
                put("targetType", targetType.take(40))
                put("targetId", targetId.take(128))
                put("details", details.take(400))
                previousValue?.takeIf { it.isNotBlank() }?.let { put("previousValue", it.take(500)) }
                newValue?.takeIf { it.isNotBlank() }?.let { put("newValue", it.take(500)) }
                put("result", result.take(24))
                put("createdAt", FieldValue.serverTimestamp())
            }
            docRef.set(payload).await()
            Result.success(actCode)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "logRichActivity($action) failed: ${e.message}")
            Result.failure(e)
        }
    }

    /**
     * Records a permanent tombstone for a deleted Song/Artist/Asset so the retired ID
     * stays traceable in Deleted Records Management and is never reused.
     */
    suspend fun recordDeletionTombstone(
        entityType: IdEntityType,
        entityCode: String,
        entityDocId: String,
        displayName: String,
        relatedSummary: String,
        restorableJson: String? = null
    ): Result<String> {
        return try {
            val uid = requireAdmin()
            val docRef = db.collection("deletedRecords").document()
            val delCode = allocatePermanentId(IdEntityType.DELETED, docRef.id).getOrThrow()
            val entry = DeletedRecordEntry(
                id = docRef.id,
                deletedCode = delCode,
                entityType = entityType.counterKey,
                entityCode = entityCode.ifBlank { entityDocId },
                entityDocId = entityDocId,
                displayName = displayName,
                relatedSummary = relatedSummary,
                restorableJson = restorableJson,
                deletedByUid = uid,
                deletedByEmail = currentEmail()
            )
            docRef.set(entry.toCreateMap()).await()
            if (entityCode.isNotBlank()) {
                val regRes = markRegistryStatus(entityCode, "deleted")
                if (regRes.isFailure) {
                    Log.w(TAG, "Tombstone $delCode saved, but registry retirement warning for $entityCode: ${regRes.exceptionOrNull()?.message}")
                }
            }
            Result.success(delCode)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "recordDeletionTombstone failed", e)
            Result.failure(e)
        }
    }

    /**
     * Safe legacy migration: preserves valid existing SNG/ART IDs, flags duplicate/conflicting
     * IDs for Super Admin review, assigns sequential permanent IDs to unmigrated records,
     * registers missing active audio/cover/image asset records, and links songs to unique artists.
     */
    suspend fun migrateLegacyCatalogue(
        tracks: List<Track>,
        artists: List<Artist>,
        onProgress: (String) -> Unit = {}
    ): Result<LegacyMigrationReport> {
        return try {
            val uid = requireAdmin()
            val conflicts = LyricsManagementUtils.detectIdConflicts(tracks, artists)
            val errors = mutableListOf<String>()
            var songsMigrated = 0
            var artistsMigrated = 0
            var assetsRegistered = 0
            var tracksLinked = 0

            // Sync counters above the highest valid existing code before allocating new ones.
            onProgress("Checking existing IDs and syncing counters...")
            ensureCounterAtLeast(IdEntityType.ARTIST, artists.mapNotNull { IdEntityType.ARTIST.extractNumber(it.artistCode) }.maxOrNull() ?: 0)
            ensureCounterAtLeast(IdEntityType.SONG, tracks.mapNotNull { IdEntityType.SONG.extractNumber(it.songCode) }.maxOrNull() ?: 0)
            ensureCounterAtLeast(IdEntityType.AUDIO, tracks.mapNotNull { IdEntityType.AUDIO.extractNumber(it.audioAssetId) }.maxOrNull() ?: 0)
            ensureCounterAtLeast(IdEntityType.COVER, tracks.mapNotNull { IdEntityType.COVER.extractNumber(it.coverAssetId) }.maxOrNull() ?: 0)
            ensureCounterAtLeast(IdEntityType.ARTIST_IMAGE, artists.mapNotNull { IdEntityType.ARTIST_IMAGE.extractNumber(it.imageAssetId) }.maxOrNull() ?: 0)

            val artistCodesById = mutableMapOf<String, String>()
            val uniqueArtistsByName = artists.groupBy { it.name.trim().lowercase() }
                .filterValues { it.size == 1 }
                .mapValues { it.value.first() }

            // 1. Migrate artists lacking valid ARTxxx codes
            val conflictedArtistIds = conflicts.filter { it.entityType == IdEntityType.ARTIST }
                .flatMap { it.conflictingDocIds }.toSet()

            artists.forEachIndexed { idx, artist ->
                if (artist.id in conflictedArtistIds) return@forEachIndexed
                var artistCode = artist.artistCode?.takeIf { IdEntityType.ARTIST.isValidCode(it) }
                var imageAssetId = artist.imageAssetId?.takeIf { IdEntityType.ARTIST_IMAGE.isValidCode(it) }
                val updates = mutableMapOf<String, Any>()

                if (artistCode == null) {
                    onProgress("Assigning Artist ID (${idx + 1}/${artists.size}): ${artist.name}")
                    val allocated = allocatePermanentId(IdEntityType.ARTIST, artist.id).getOrElse {
                        errors.add("Artist ${artist.name}: ${it.message}")
                        return@forEachIndexed
                    }
                    artistCode = allocated
                    updates["artistCode"] = allocated
                    artistsMigrated++
                }
                artistCodesById[artist.id] = artistCode

                if (imageAssetId == null && !artist.imageUrl.isNullOrBlank()) {
                    val imgRes = registerMediaAsset(
                        entityType = IdEntityType.ARTIST_IMAGE,
                        parentType = "artist",
                        parentDocId = artist.id,
                        parentCode = artistCode,
                        url = artist.imageUrl
                    )
                    imgRes.onSuccess { imgCode ->
                        imageAssetId = imgCode
                        updates["imageAssetId"] = imgCode
                        assetsRegistered++
                    }.onFailure { err ->
                        errors.add("Artist image for ${artist.name}: ${err.message}")
                    }
                }

                if (updates.isNotEmpty()) {
                    updates["updatedAt"] = FieldValue.serverTimestamp()
                    runCatching {
                        db.collection("artists").document(artist.id).update(updates).await()
                    }.onFailure { err ->
                        if (err is CancellationException) throw err
                        errors.add("Failed updating artist ${artist.name}: ${err.message}")
                    }
                }
            }

            // 2. Migrate tracks lacking valid SNGxxx codes and register active assets
            val conflictedTrackIds = conflicts.filter { it.entityType == IdEntityType.SONG }
                .flatMap { it.conflictingDocIds }.toSet()

            tracks.forEachIndexed { idx, track ->
                if (track.id in conflictedTrackIds) return@forEachIndexed
                var songCode = track.songCode?.takeIf { IdEntityType.SONG.isValidCode(it) }
                var audioAssetId = track.audioAssetId?.takeIf { IdEntityType.AUDIO.isValidCode(it) }
                var coverAssetId = track.coverAssetId?.takeIf { IdEntityType.COVER.isValidCode(it) }
                val updates = mutableMapOf<String, Any>()

                if (songCode == null) {
                    onProgress("Assigning Song ID (${idx + 1}/${tracks.size}): ${track.title}")
                    val allocated = allocatePermanentId(IdEntityType.SONG, track.id).getOrElse {
                        errors.add("Track ${track.title}: ${it.message}")
                        return@forEachIndexed
                    }
                    songCode = allocated
                    updates["songCode"] = allocated
                    songsMigrated++
                }

                // Link to artist by unique exact name only (never merge ambiguous names)
                if (track.artistCode.isNullOrBlank() || track.artistId.isNullOrBlank()) {
                    val uniqueArtist = uniqueArtistsByName[track.artistName.trim().lowercase()]
                    val matchedCode = uniqueArtist?.let { artistCodesById[it.id] ?: it.artistCode }
                    if (uniqueArtist != null && !matchedCode.isNullOrBlank()) {
                        updates["artistId"] = uniqueArtist.id
                        updates["artistCode"] = matchedCode
                        tracksLinked++
                    }
                }

                if (audioAssetId == null && track.audioUrl.isNotBlank()) {
                    val audRes = registerMediaAsset(
                        entityType = IdEntityType.AUDIO,
                        parentType = "song",
                        parentDocId = track.id,
                        parentCode = songCode,
                        url = track.audioUrl,
                        publicId = track.audioPublicId,
                        format = track.audioFormat,
                        bytes = track.audioBytes
                    )
                    audRes.onSuccess { audCode ->
                        audioAssetId = audCode
                        updates["audioAssetId"] = audCode
                        assetsRegistered++
                    }.onFailure { err ->
                        errors.add("Audio asset for ${track.title}: ${err.message}")
                    }
                }

                if (coverAssetId == null && !track.coverUrl.isNullOrBlank()) {
                    val covRes = registerMediaAsset(
                        entityType = IdEntityType.COVER,
                        parentType = "song",
                        parentDocId = track.id,
                        parentCode = songCode,
                        url = track.coverUrl,
                        publicId = track.coverPublicId
                    )
                    covRes.onSuccess { covCode ->
                        coverAssetId = covCode
                        updates["coverAssetId"] = covCode
                        assetsRegistered++
                    }.onFailure { err ->
                        errors.add("Cover asset for ${track.title}: ${err.message}")
                    }
                }

                if (track.lyricsStatus.isNullOrBlank()) {
                    val (status, _) = LyricsManagementUtils.evaluateTrackLyricsStatus(track, null)
                    updates["lyricsStatus"] = status.value
                }

                if (updates.isNotEmpty()) {
                    updates["updatedAt"] = FieldValue.serverTimestamp()
                    runCatching {
                        db.collection("tracks").document(track.id).update(updates).await()
                    }.onFailure { err ->
                        if (err is CancellationException) throw err
                        errors.add("Failed updating track ${track.title}: ${err.message}")
                    }
                }
            }

            logRichActivity(
                action = "legacy_id_migration",
                targetType = "catalogue",
                targetId = "migration_$uid",
                details = "Migrated $songsMigrated songs, $artistsMigrated artists, $assetsRegistered assets, linked $tracksLinked songs (${conflicts.size} conflicts, ${errors.size} errors)",
                result = if (errors.isEmpty()) "success" else "partial"
            )

            Result.success(
                LegacyMigrationReport(
                    songsMigrated = songsMigrated,
                    artistsMigrated = artistsMigrated,
                    assetsRegistered = assetsRegistered,
                    tracksLinkedToArtists = tracksLinked,
                    conflicts = conflicts,
                    errors = errors
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "migrateLegacyCatalogue failed", e)
            Result.failure(e)
        }
    }

    private suspend fun ensureCounterAtLeast(entityType: IdEntityType, highestExisting: Int) {
        if (highestExisting <= 0) return
        val counterRef = db.collection("idCounters").document(entityType.counterKey)
        runCatching {
            db.runTransaction { tx ->
                val snap = tx.get(counterRef)
                val currentNext = (snap.getLong("nextNumber") ?: 1L).toInt()
                val desiredNext = highestExisting + 1
                if (desiredNext > currentNext) {
                    tx.set(
                        counterRef,
                        mapOf(
                            "prefix" to entityType.prefix,
                            "counterKey" to entityType.counterKey,
                            "nextNumber" to desiredNext,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }.await()
        }
    }

    /**
     * Fetches version history for a given lyricsRecord document ID, newest first.
     */
    suspend fun loadLyricsVersions(lyricsDocId: String): Result<List<LyricsVersionEntry>> {
        return try {
            requireAdmin()
            val snap = db.collection("lyricsRecords")
                .document(lyricsDocId)
                .collection("versions")
                .orderBy("versionNumber", Query.Direction.DESCENDING)
                .limit(50)
                .get()
                .await()
            val list = snap.documents.mapNotNull { doc ->
                runCatching {
                    doc.toObject(LyricsVersionEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }.getOrNull()
            }
            Result.success(list)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Saves/updates a lyrics record linked to a Song ID, writes a new immutable version snapshot,
     * and synchronizes the Track document's lyrics/lyricsCode/lyricsStatus fields cleanly.
     */
    suspend fun saveLyricsForTrack(
        track: Track,
        content: String,
        declaredFormat: String? = null,
        publishImmediately: Boolean,
        reason: String = "Manual edit",
        sourceFile: String? = null,
        batchCode: String? = null,
        language: String? = null,
        source: String? = null,
        rightsStatus: String? = null,
        existingRecord: LyricsRecord? = null
    ): Result<LyricsRecord> {
        return try {
            val uid = requireAdmin()
            val email = currentEmail()
            val validation = LyricsManagementUtils.validateLyrics(content, declaredFormat)
            val resolvedStatus = when {
                !validation.isValid -> LyricsStatus.NEEDS_REVIEW
                publishImmediately -> LyricsStatus.AVAILABLE
                else -> LyricsStatus.DRAFT
            }
            val effectivePublished = validation.isValid && publishImmediately
            val docId = existingRecord?.id?.takeIf { it.isNotBlank() } ?: track.id
            val docRef = db.collection("lyricsRecords").document(docId)
            val existingSnap = docRef.get().await()

            val lyricsCode: String
            val nextVersion: Int
            val prevSummary: String?
            val previousContent: String?

            if (existingSnap.exists()) {
                lyricsCode = existingSnap.getString("lyricsCode")?.takeIf { it.isNotBlank() }
                    ?: existingRecord?.lyricsCode?.takeIf { it.isNotBlank() }
                    ?: allocatePermanentId(IdEntityType.LYRICS, docId).getOrThrow()
                val prevVersion = (existingSnap.getLong("version") ?: 1L).toInt()
                nextVersion = prevVersion + 1
                previousContent = existingSnap.getString("content")
                prevSummary = "v$prevVersion (${existingSnap.getString("status") ?: "unknown"})"

                val updates = buildMap<String, Any> {
                    put("lyricsCode", lyricsCode)
                    put("songDocId", track.id)
                    put("songCode", track.songCode?.takeIf { it.isNotBlank() } ?: track.id)
                    put("songTitle", track.title.take(120))
                    put("artistName", track.artistName.take(100))
                    put("format", validation.detectedFormat)
                    language?.trim()?.takeIf { it.isNotBlank() }?.let { put("language", it.take(40)) }
                    put("content", content.trim().take(20_000))
                    put("status", resolvedStatus.value)
                    put("published", effectivePublished)
                    put("version", nextVersion)
                    source?.trim()?.takeIf { it.isNotBlank() }?.let { put("source", it.take(80)) }
                    rightsStatus?.trim()?.takeIf { it.isNotBlank() }?.let { put("rightsStatus", it.take(40)) }
                    if (validation.message != null) {
                        put("validationNotes", validation.message.take(500))
                    } else {
                        put("validationNotes", FieldValue.delete())
                    }
                    sourceFile?.takeIf { it.isNotBlank() }?.let { put("sourceFile", it.take(200)) }
                    batchCode?.takeIf { it.isNotBlank() }?.let { put("batchCode", it.uppercase().take(32)) }
                    put("updatedByUid", uid)
                    put("updatedByEmail", email)
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                docRef.update(updates).await()
            } else {
                lyricsCode = allocatePermanentId(IdEntityType.LYRICS, docId).getOrThrow()
                nextVersion = 1
                previousContent = track.lyrics?.takeIf { it.isNotBlank() }
                prevSummary = if (previousContent != null) "legacy inline lyrics" else null
                val newRec = LyricsRecord(
                    id = docId,
                    lyricsCode = lyricsCode,
                    songDocId = track.id,
                    songCode = track.songCode?.takeIf { it.isNotBlank() } ?: track.id,
                    songTitle = track.title,
                    artistName = track.artistName,
                    format = validation.detectedFormat,
                    language = language,
                    content = content.trim(),
                    status = resolvedStatus.value,
                    published = effectivePublished,
                    version = nextVersion,
                    source = source ?: if (!batchCode.isNullOrBlank()) "bulk_import" else "admin_manual",
                    rightsStatus = rightsStatus,
                    validationNotes = validation.message,
                    sourceFile = sourceFile,
                    batchCode = batchCode,
                    createdByUid = uid,
                    createdByEmail = email,
                    updatedByUid = uid,
                    updatedByEmail = email
                )
                docRef.set(newRec.toCreateMap()).await()
            }

            // Write immutable version snapshot preserving both previous and new content.
            val versionEntry = LyricsVersionEntry(
                versionNumber = nextVersion,
                content = content.trim(),
                previousContent = previousContent,
                format = validation.detectedFormat,
                status = resolvedStatus.value,
                editedByUid = uid,
                editedByEmail = email,
                reason = reason
            )
            docRef.collection("versions").document("v$nextVersion").set(versionEntry.toCreateMap()).await()

            // Sync Track document so listener player sees only published valid lyrics.
            val trackUpdates = mutableMapOf<String, Any>(
                "lyricsCode" to lyricsCode,
                "lyricsStatus" to resolvedStatus.value,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (effectivePublished) {
                trackUpdates["lyrics"] = content.trim().take(20_000)
            }
            db.collection("tracks").document(track.id).update(trackUpdates).await()

            logRichActivity(
                action = if (effectivePublished) "publish_lyrics" else "save_lyrics_draft",
                targetType = "lyrics",
                targetId = lyricsCode,
                details = "Saved lyrics $lyricsCode (v$nextVersion, ${resolvedStatus.label}) for ${track.songCode ?: track.id} \"${track.title}\"",
                previousValue = prevSummary,
                newValue = "v$nextVersion (${resolvedStatus.value}, ${validation.detectedFormat})"
            )

            Result.success(
                LyricsRecord(
                    id = docId,
                    lyricsCode = lyricsCode,
                    songDocId = track.id,
                    songCode = track.songCode.orEmpty(),
                    songTitle = track.title,
                    artistName = track.artistName,
                    format = validation.detectedFormat,
                    language = language ?: existingRecord?.language,
                    content = content.trim(),
                    status = resolvedStatus.value,
                    published = effectivePublished,
                    version = nextVersion,
                    source = source ?: existingRecord?.source,
                    rightsStatus = rightsStatus ?: existingRecord?.rightsStatus,
                    validationNotes = validation.message,
                    sourceFile = sourceFile,
                    batchCode = batchCode,
                    createdByUid = existingRecord?.createdByUid ?: uid,
                    createdByEmail = existingRecord?.createdByEmail ?: email,
                    updatedByUid = uid,
                    updatedByEmail = email
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "saveLyricsForTrack failed", e)
            Result.failure(e)
        }
    }

    suspend fun setLyricsPublishState(
        record: LyricsRecord,
        publish: Boolean
    ): Result<Unit> {
        return try {
            val uid = requireAdmin()
            val email = currentEmail()
            val validation = LyricsManagementUtils.validateLyrics(record.content, record.format)
            if (publish && !validation.isValid) {
                return Result.failure(IllegalArgumentException(validation.message ?: "Lyrics failed validation and cannot be published."))
            }
            val newStatus = if (publish) LyricsStatus.AVAILABLE else LyricsStatus.DRAFT
            db.collection("lyricsRecords").document(record.id).update(
                mapOf(
                    "published" to publish,
                    "status" to newStatus.value,
                    "updatedByUid" to uid,
                    "updatedByEmail" to email,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            val trackUpdates = mutableMapOf<String, Any>(
                "lyricsStatus" to newStatus.value,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (publish) {
                trackUpdates["lyrics"] = record.content.trim().take(20_000)
            } else {
                trackUpdates["lyrics"] = FieldValue.delete()
            }
            db.collection("tracks").document(record.songDocId).update(trackUpdates).await()

            logRichActivity(
                action = if (publish) "publish_lyrics" else "unpublish_lyrics",
                targetType = "lyrics",
                targetId = record.lyricsCode.ifBlank { record.id },
                details = "${if (publish) "Published" else "Unpublished"} lyrics for ${record.songCode} \"${record.songTitle}\"",
                previousValue = record.status,
                newValue = newStatus.value
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun restoreLyricsVersion(
        record: LyricsRecord,
        version: LyricsVersionEntry,
        track: Track
    ): Result<LyricsRecord> {
        return saveLyricsForTrack(
            track = track,
            content = version.content,
            declaredFormat = version.format,
            publishImmediately = record.published,
            reason = "Restored from v${version.versionNumber}",
            existingRecord = record
        )
    }

    /**
     * Processes a batch of lyrics import candidates with Manual or Automatic approval mode.
     * Existing lyrics are never silently overwritten unless allowOverwriteExisting = true.
     * Already-processed keys are skipped on retries so retries never duplicate records.
     */
    suspend fun processLyricsImportBatch(
        candidates: List<LyricsImportCandidate>,
        sourceFile: String,
        sourceType: String,
        approvalMode: LyricsApprovalMode,
        allowOverwriteExisting: Boolean,
        existingLyricsBySongDocId: Map<String, LyricsRecord>,
        existingBatch: LyricsImportBatch? = null,
        onProgress: (String, Int, Int) -> Unit = { _, _, _ -> }
    ): Result<LyricsImportBatch> {
        return try {
            val uid = requireAdmin()
            val email = currentEmail()
            val batchDocRef = if (existingBatch != null && existingBatch.id.isNotBlank()) {
                db.collection("lyricsImportBatches").document(existingBatch.id)
            } else {
                db.collection("lyricsImportBatches").document()
            }
            val batchCode = existingBatch?.batchCode?.takeIf { it.isNotBlank() }
                ?: allocatePermanentId(IdEntityType.BATCH, batchDocRef.id).getOrThrow()

            val checkedCandidates = LyricsManagementUtils.markInBatchDuplicates(candidates)
            val liveExistingByTrackId = existingLyricsBySongDocId.toMutableMap()
            val alreadyProcessed = existingBatch?.processedKeys?.toMutableSet() ?: mutableSetOf()
            val failedDetails = mutableListOf<String>()
            var matchedCount = existingBatch?.matchedRecords ?: 0
            var draftCount = existingBatch?.draftRecords ?: 0
            var publishedCount = existingBatch?.publishedRecords ?: 0
            var failedCount = 0

            checkedCandidates.forEachIndexed { idx, candidate ->
                if (candidate.key in alreadyProcessed) {
                    return@forEachIndexed
                }
                onProgress("Processing ${idx + 1}/${checkedCandidates.size}: ${candidate.sourceLabel}", idx + 1, checkedCandidates.size)

                val track = candidate.matchedTrack
                if (track == null || candidate.validationError != null || candidate.isAmbiguous) {
                    failedCount++
                    val err = candidate.validationError ?: "Unmatched or ambiguous record."
                    failedDetails.add("${candidate.sourceLabel}: $err")
                    return@forEachIndexed
                }

                // Always verify live Firestore state before deciding overwrite or auto-publish.
                val cachedExisting = liveExistingByTrackId[track.id]
                val existingDocExists = cachedExisting != null ||
                    runCatching { db.collection("lyricsRecords").document(track.id).get().await().exists() }.getOrDefault(false)
                val hasExistingNow = candidate.hasExistingLyrics || existingDocExists || !track.lyrics.isNullOrBlank()

                if (hasExistingNow && !allowOverwriteExisting) {
                    failedCount++
                    failedDetails.add("${candidate.sourceLabel} (${track.songCode ?: track.title}): Existing lyrics found (overwrite confirmation disabled).")
                    return@forEachIndexed
                }

                val shouldPublish = approvalMode == LyricsApprovalMode.AUTO &&
                    !hasExistingNow &&
                    candidate.isValidAndMatched

                val saveResult = saveLyricsForTrack(
                    track = track,
                    content = candidate.content,
                    declaredFormat = candidate.detectedFormat,
                    publishImmediately = shouldPublish,
                    reason = "Batch $batchCode (${approvalMode.label})",
                    sourceFile = sourceFile,
                    batchCode = batchCode,
                    language = candidate.language,
                    source = candidate.source ?: "bulk_$sourceType",
                    rightsStatus = candidate.rightsStatus,
                    existingRecord = cachedExisting
                )
                saveResult.onSuccess { savedRec ->
                    liveExistingByTrackId[track.id] = savedRec
                    matchedCount++
                    if (shouldPublish) publishedCount++ else draftCount++
                    alreadyProcessed.add(candidate.key)
                }.onFailure { err ->
                    failedCount++
                    failedDetails.add("${candidate.sourceLabel}: ${err.message ?: "Write failed"}")
                }
            }

            val completionStatus = when {
                failedCount == 0 -> "completed"
                matchedCount > 0 -> "completed_with_errors"
                else -> "failed"
            }

            val batch = LyricsImportBatch(
                id = batchDocRef.id,
                batchCode = batchCode,
                adminUid = uid,
                adminEmail = email,
                sourceFile = sourceFile.take(200),
                sourceType = sourceType,
                approvalMode = approvalMode.value,
                totalRecords = candidates.size,
                matchedRecords = matchedCount,
                failedRecords = failedCount,
                draftRecords = draftCount,
                publishedRecords = publishedCount,
                completionStatus = completionStatus,
                failedDetails = failedDetails.take(200),
                processedKeys = alreadyProcessed.toList().take(500)
            )
            batchDocRef.set(batch.toCreateMap()).await()

            logRichActivity(
                action = "lyrics_import_batch",
                targetType = "batch",
                targetId = batchCode,
                details = "Batch $batchCode ($sourceFile, ${approvalMode.label}): $matchedCount matched, $publishedCount published, $draftCount draft, $failedCount failed",
                result = if (failedCount == 0) "success" else "partial"
            )

            Result.success(batch)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "processLyricsImportBatch failed", e)
            Result.failure(e)
        }
    }

    /**
     * Links or unlinks a song to/from an artist using Artist ID (never deleting the song!).
     */
    suspend fun setSongArtistLink(
        track: Track,
        artist: Artist?
    ): Result<Unit> {
        return try {
            requireAdmin()
            val updates = if (artist != null) {
                mapOf<String, Any>(
                    "artistId" to artist.id,
                    "artistCode" to (artist.artistCode?.takeIf { it.isNotBlank() } ?: artist.id),
                    "artistName" to artist.name.take(100),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            } else {
                mapOf<String, Any>(
                    "artistId" to FieldValue.delete(),
                    "artistCode" to FieldValue.delete(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            }
            db.collection("tracks").document(track.id).update(updates).await()
            logRichActivity(
                action = if (artist != null) "link_song_artist" else "unlink_song_artist",
                targetType = "track",
                targetId = track.songCode ?: track.id,
                details = if (artist != null) {
                    "Linked ${track.songCode ?: track.id} \"${track.title}\" to ${artist.artistCode ?: artist.id} \"${artist.name}\""
                } else {
                    "Unlinked ${track.songCode ?: track.id} \"${track.title}\" from artist ID"
                },
                previousValue = track.artistCode ?: track.artistId,
                newValue = artist?.artistCode ?: artist?.id
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Loads the persisted Catalogue Audit progress/summary snapshot from Firestore so interrupted
     * scans and last-scan timestamps survive app restarts.
     */
    suspend fun loadCatalogueAuditSnapshot(): Result<CatalogueAuditSnapshot?> {
        return try {
            requireAdmin()
            val snap = db.collection("catalogueAuditState").document("current").get().await()
            if (!snap.exists()) return Result.success(null)
            Result.success(snap.toObject(CatalogueAuditSnapshot::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "loadCatalogueAuditSnapshot failed: ${e.message}")
            Result.failure(e)
        }
    }

    suspend fun saveCatalogueAuditSnapshot(snapshot: CatalogueAuditSnapshot): Result<Unit> {
        return try {
            val uid = requireAdmin()
            val enriched = snapshot.copy(updatedByUid = uid)
            db.collection("catalogueAuditState").document("current").set(enriched.toWriteMap()).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "saveCatalogueAuditSnapshot failed: ${e.message}")
            Result.failure(e)
        }
    }

    /**
     * Fetches a bounded page of tracks ordered by document ID for paginated metadata-only audit
     * without loading the entire catalogue into memory at once.
     */
    suspend fun fetchTracksPageForAudit(
        pageSize: Long = 25L,
        startAfterDocId: String? = null
    ): Result<Pair<List<Track>, String?>> {
        return try {
            requireAdmin()
            val base = db.collection("tracks")
                .orderBy(com.google.firebase.firestore.FieldPath.documentId())
                .limit(pageSize.coerceIn(1L, 100L))
            val query = if (!startAfterDocId.isNullOrBlank()) {
                base.startAfter(startAfterDocId)
            } else {
                base
            }
            val snap = query.get().await()
            val docs = snap.documents
            val tracks = docs.mapNotNull { doc ->
                runCatching {
                    doc.toObject(Track::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }.getOrNull()
            }
            val nextCursor = if (docs.size >= pageSize.toInt()) docs.lastOrNull()?.id else null
            Result.success(tracks to nextCursor)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    companion object {
        private const val TAG = "AdminIdAndLyricsRepo"
    }
}
