package com.example.data.repository

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.MediaStore
import com.example.R
import com.example.data.local.AudioCacheManager
import com.example.data.local.DownloadDao
import com.example.data.local.DownloadStatus
import com.example.data.local.DownloadedTrackEntity
import com.example.data.local.VishifyCacheConfig
import com.example.data.model.Track
import com.example.data.model.TrackFileNaming
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

data class StorageStats(
    val downloadsBytes: Long = 0L,
    val uploadsBytes: Long = 0L,
    val coverCacheBytes: Long = 0L,
    val audioCacheBytes: Long = 0L,
    val cacheBytes: Long = 0L,
    val availableBytes: Long = 0L
)

sealed interface PhoneDownloadResult {
    data class SavedToMusic(val displayPath: String, val uri: Uri) : PhoneDownloadResult
    data class RequiresFolderPicker(val suggestedFileName: String, val mimeType: String) : PhoneDownloadResult
}

enum class DownloadBannerStage {
    DOWNLOADING,
    FINISHING,
    COMPLETED,
    FAILED
}

data class DownloadBannerState(
    val trackId: String,
    val title: String,
    val artistName: String,
    val coverUrl: String? = null,
    val fileName: String = "",
    val stage: DownloadBannerStage = DownloadBannerStage.DOWNLOADING,
    val progressPercent: Int = 0,
    val bytesLoaded: Long = 0L,
    val totalBytes: Long = 0L,
    val isIndeterminate: Boolean = false,
    val destinationLabel: String = "Offline Library",
    val errorMessage: String? = null
)

class DownloadRepository(
    private val context: Context,
    private val downloadDao: DownloadDao,
    private val audioCacheManager: AudioCacheManager = AudioCacheManager.getInstance(context),
    providedHttpClient: OkHttpClient? = null
) {
    private val httpClient: OkHttpClient by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        providedHttpClient ?: OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }
    private val activeJobs = ConcurrentHashMap<String, Job>()
    private val _activeDownloadBanner = MutableStateFlow<DownloadBannerState?>(null)
    val activeDownloadBanner: StateFlow<DownloadBannerState?> = _activeDownloadBanner.asStateFlow()

    val allDownloads: Flow<List<DownloadedTrackEntity>> = downloadDao.observeDownloads()
    val completedDownloads: Flow<List<DownloadedTrackEntity>> = downloadDao.observeCompletedDownloads()

    fun dismissDownloadBanner(expectedTrackId: String? = null) {
        val current = _activeDownloadBanner.value ?: return
        if (expectedTrackId == null || current.trackId == expectedTrackId) {
            _activeDownloadBanner.value = null
        }
    }

    suspend fun downloadToAppStorage(
        track: Track,
        allowOwnerOverride: Boolean = false
    ): Result<String> {
        if (!track.downloadable && !allowOwnerOverride) {
            return Result.failure(IllegalStateException("Rights holder has not enabled downloads for this track."))
        }
        if (activeJobs.containsKey(track.id)) {
            return Result.failure(IllegalStateException("\"${track.title}\" is already downloading."))
        }

        val downloadsDir = File(context.filesDir, DOWNLOADS_FOLDER).apply { mkdirs() }
        val appName = TrackFileNaming.resolveAppName(context)
        var savedFileName = TrackFileNaming.buildBrandedAudioFileName(
            appName = appName,
            title = track.title,
            artistName = track.artistName,
            extension = "mp3"
        )

        val existingCompleted = downloadDao.getDownloadById(track.id)
        val existingAudioFile = existingCompleted
            ?.takeIf { it.status == DownloadStatus.COMPLETED.name }
            ?.let { File(it.localFilePath) }
            ?.takeIf { it.exists() && it.length() > 0L }

        if (existingCompleted != null && existingAudioFile != null) {
            return withContext(Dispatchers.IO) {
                val safeId = sanitizeFileSegment(track.id)
                _activeDownloadBanner.value = DownloadBannerState(
                    trackId = track.id,
                    title = track.title,
                    artistName = track.artistName,
                    coverUrl = track.coverUrl ?: existingCompleted.offlineCoverPath ?: existingCompleted.coverUrl,
                    fileName = existingAudioFile.name,
                    stage = DownloadBannerStage.FINISHING,
                    progressPercent = 96,
                    bytesLoaded = existingAudioFile.length(),
                    totalBytes = existingAudioFile.length(),
                    isIndeterminate = false,
                    destinationLabel = "Offline Library"
                )
                val coverMissingOnDisk = existingCompleted.offlineCoverPath
                    ?.let { path ->
                        val f = if (path.startsWith("file://")) Uri.parse(path).path?.let(::File) else File(path)
                        f == null || !f.exists() || f.length() <= 0L
                    } ?: true
                val coverUrlChanged = !track.coverUrl.isNullOrBlank() &&
                    track.coverUrl != existingCompleted.artworkStorageRef
                val repairedCoverPath = if (coverMissingOnDisk || coverUrlChanged) {
                    cacheOfflineCover(track.id, track.coverUrl)
                        ?: existingCompleted.offlineCoverPath?.takeIf { !coverMissingOnDisk }
                        ?: cacheAppIconOfflineCover(track.id)
                        ?: existingCompleted.coverUrl
                } else {
                    existingCompleted.offlineCoverPath ?: existingCompleted.coverUrl
                }
                embedMp3MetadataAndCover(
                    mp3File = existingAudioFile,
                    track = track,
                    offlineCoverUri = repairedCoverPath
                )
                val updated = existingCompleted.copy(
                    title = track.title,
                    artistName = track.artistName,
                    album = track.album,
                    genre = track.genre,
                    explicitContent = track.explicitContent,
                    audioQuality = track.audioQuality ?: existingCompleted.audioQuality,
                    artworkStorageRef = track.coverUrl ?: existingCompleted.artworkStorageRef,
                    offlineCoverPath = repairedCoverPath,
                    coverUrl = repairedCoverPath ?: existingCompleted.coverUrl,
                    lyrics = track.lyrics ?: existingCompleted.lyrics,
                    instrumental = track.instrumental,
                    fileSizeBytes = existingAudioFile.length()
                )
                downloadDao.upsertDownload(updated)
                _activeDownloadBanner.value = DownloadBannerState(
                    trackId = track.id,
                    title = track.title,
                    artistName = track.artistName,
                    coverUrl = repairedCoverPath,
                    fileName = existingAudioFile.name,
                    stage = DownloadBannerStage.COMPLETED,
                    progressPercent = 100,
                    bytesLoaded = existingAudioFile.length(),
                    totalBytes = existingAudioFile.length(),
                    isIndeterminate = false,
                    destinationLabel = "Offline Library"
                )
                Result.success(existingAudioFile.name)
            }
        }

        return try {
            coroutineScope {
                val job = launch(Dispatchers.IO) {
                    val safeId = sanitizeFileSegment(track.id)
                    val previousPath = downloadDao.getDownloadById(track.id)?.localFilePath
                    val tempFile = File(downloadsDir, "$safeId.tmp")
                    var destFile = resolveUniqueDownloadFile(
                        downloadsDir = downloadsDir,
                        safeId = safeId,
                        preferredFileName = savedFileName,
                        previousPath = previousPath
                    )

                    val initial = DownloadedTrackEntity(
                        trackId = track.id,
                        title = track.title,
                        artistName = track.artistName,
                        genre = track.genre,
                        coverUrl = track.coverUrl,
                        sourceUrl = track.audioUrl,
                        localFilePath = destFile.absolutePath,
                        durationMs = track.durationMs,
                        fileSizeBytes = 0L,
                        status = DownloadStatus.DOWNLOADING.name,
                        progressPercent = 0,
                        lyrics = track.lyrics,
                        instrumental = track.instrumental,
                        album = track.album,
                        explicitContent = track.explicitContent,
                        audioQuality = track.audioQuality,
                        artworkStorageRef = track.coverUrl
                    )
                    downloadDao.upsertDownload(initial)
                    _activeDownloadBanner.value = DownloadBannerState(
                        trackId = track.id,
                        title = track.title,
                        artistName = track.artistName,
                        coverUrl = track.coverUrl,
                        fileName = destFile.name,
                        stage = DownloadBannerStage.DOWNLOADING,
                        progressPercent = 0,
                        isIndeterminate = true,
                        destinationLabel = "Offline Library"
                    )

                    try {
                        val cachedAudio = audioCacheManager.getCachedAudioFile(track.id)
                        val source = track.audioUrl.trim()

                        val resolvedExt: String = when {
                            cachedAudio != null -> {
                                val ext = cachedAudio.extension.ifBlank { "mp3" }
                                copyStreamWithProgress(
                                    input = FileInputStream(cachedAudio),
                                    destFile = tempFile,
                                    totalBytes = cachedAudio.length(),
                                    trackId = track.id
                                )
                                ext
                            }
                            source.startsWith("http://") || source.startsWith("https://") -> {
                                val req = Request.Builder().url(source).build()
                                httpClient.newCall(req).execute().use { response ->
                                    if (!response.isSuccessful) {
                                        throw IllegalStateException("HTTP ${response.code} while downloading track")
                                    }
                                    val body = response.body ?: throw IllegalStateException("Empty audio response")
                                    val ext = resolveExtension(response.header("Content-Type"), source)
                                    copyStreamWithProgress(
                                        input = body.byteStream(),
                                        destFile = tempFile,
                                        totalBytes = body.contentLength(),
                                        trackId = track.id
                                    )
                                    ext
                                }
                            }
                            else -> {
                                val parsed = Uri.parse(source)
                                val mime = context.contentResolver.getType(parsed)
                                val ext = resolveExtension(mime, source)
                                val stream = if (parsed.scheme == "file" && parsed.path != null) {
                                    val localSource = File(parsed.path!!)
                                    if (!localSource.exists() || localSource.length() <= 0L) {
                                        throw IllegalStateException("Local audio file is no longer available on this device.")
                                    }
                                    FileInputStream(localSource)
                                } else {
                                    context.contentResolver.openInputStream(parsed)
                                        ?: throw IllegalStateException("Source audio unavailable")
                                }
                                copyStreamWithProgress(
                                    input = stream,
                                    destFile = tempFile,
                                    totalBytes = -1L,
                                    trackId = track.id
                                )
                                ext
                            }
                        }

                        if (!isActive) throw CancellationException("Download cancelled")
                        if (!tempFile.exists() || tempFile.length() <= 0L) {
                            throw IllegalStateException("Downloaded audio file was empty.")
                        }

                        val finalBrandedName = TrackFileNaming.buildBrandedAudioFileName(
                            appName = appName,
                            title = track.title,
                            artistName = track.artistName,
                            extension = resolvedExt
                        )
                        destFile = resolveUniqueDownloadFile(
                            downloadsDir = downloadsDir,
                            safeId = safeId,
                            preferredFileName = finalBrandedName,
                            previousPath = previousPath
                        )
                        _activeDownloadBanner.value = DownloadBannerState(
                            trackId = track.id,
                            title = track.title,
                            artistName = track.artistName,
                            coverUrl = track.coverUrl,
                            fileName = destFile.name,
                            stage = DownloadBannerStage.FINISHING,
                            progressPercent = 96,
                            bytesLoaded = tempFile.length(),
                            totalBytes = tempFile.length(),
                            isIndeterminate = false,
                            destinationLabel = "Offline Library"
                        )
                        if (destFile.exists()) destFile.delete()
                        if (!tempFile.renameTo(destFile)) {
                            tempFile.copyTo(destFile, overwrite = true)
                            tempFile.delete()
                        }
                        if (!previousPath.isNullOrBlank() && previousPath != destFile.absolutePath) {
                            runCatching { File(previousPath).delete() }
                        }
                        savedFileName = destFile.name

                        val resolvedDurationMs = track.durationMs.takeIf { it > 0L }
                            ?: extractDurationMs(destFile.absolutePath)
                        val offlineCoverPath = cacheOfflineCover(track.id, track.coverUrl)
                            ?: cacheAppIconOfflineCover(track.id)
                            ?: track.coverUrl

                        if (resolvedExt.equals("mp3", ignoreCase = true)) {
                            embedMp3MetadataAndCover(
                                mp3File = destFile,
                                track = track,
                                offlineCoverUri = offlineCoverPath
                            )
                        }

                        val savedSize = destFile.length()
                        downloadDao.upsertDownload(
                            initial.copy(
                                coverUrl = offlineCoverPath,
                                offlineCoverPath = offlineCoverPath,
                                artworkStorageRef = track.coverUrl,
                                localFilePath = destFile.absolutePath,
                                durationMs = resolvedDurationMs,
                                fileSizeBytes = savedSize,
                                status = DownloadStatus.COMPLETED.name,
                                progressPercent = 100
                            )
                        )
                        _activeDownloadBanner.value = DownloadBannerState(
                            trackId = track.id,
                            title = track.title,
                            artistName = track.artistName,
                            coverUrl = offlineCoverPath,
                            fileName = savedFileName,
                            stage = DownloadBannerStage.COMPLETED,
                            progressPercent = 100,
                            bytesLoaded = savedSize,
                            totalBytes = savedSize,
                            isIndeterminate = false,
                            destinationLabel = "Offline Library"
                        )
                    } catch (e: CancellationException) {
                        tempFile.delete()
                        destFile.delete()
                        downloadDao.deleteDownload(track.id)
                        dismissDownloadBanner(track.id)
                        throw e
                    } catch (e: Exception) {
                        tempFile.delete()
                        destFile.delete()
                        downloadDao.updateProgress(track.id, 0, DownloadStatus.FAILED.name, 0L)
                        _activeDownloadBanner.value = DownloadBannerState(
                            trackId = track.id,
                            title = track.title,
                            artistName = track.artistName,
                            coverUrl = track.coverUrl,
                            fileName = savedFileName,
                            stage = DownloadBannerStage.FAILED,
                            progressPercent = 0,
                            destinationLabel = "Offline Library",
                            errorMessage = e.localizedMessage ?: "Download failed"
                        )
                        throw e
                    } finally {
                        activeJobs.remove(track.id)
                    }
                }
                activeJobs[track.id] = job
                job.join()
            }
            Result.success(savedFileName)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun downloadDirectToPhoneSound(
        track: Track,
        allowOwnerOverride: Boolean = false
    ): Result<PhoneDownloadResult> = withContext(Dispatchers.IO) {
        if (!track.downloadable && !allowOwnerOverride) {
            return@withContext Result.failure(IllegalStateException("Download not permitted for this track."))
        }

        return@withContext try {
            val appName = TrackFileNaming.resolveAppName(context)
            val resolvedExt = detectTrackExtension(track)
            val mimeType = extensionToMimeType(resolvedExt)
            val fileName = TrackFileNaming.buildBrandedAudioFileName(
                appName = appName,
                title = track.title,
                artistName = track.artistName,
                extension = resolvedExt
            )

            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
                return@withContext Result.success(
                    PhoneDownloadResult.RequiresFolderPicker(
                        suggestedFileName = fileName,
                        mimeType = mimeType
                    )
                )
            }

            val resolver = context.contentResolver
            val relativePath = "${Environment.DIRECTORY_MUSIC}/$appName"
            val collection = MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)

            // Duplicate check: reuse or report existing non-empty export in MediaStore
            val existingMediaUri = findExistingMediaStoreTrack(resolver, collection, fileName, relativePath)
            if (existingMediaUri != null) {
                _activeDownloadBanner.value = DownloadBannerState(
                    trackId = track.id,
                    title = track.title,
                    artistName = track.artistName,
                    coverUrl = track.coverUrl,
                    fileName = fileName,
                    stage = DownloadBannerStage.COMPLETED,
                    progressPercent = 100,
                    isIndeterminate = false,
                    destinationLabel = "Phone Music"
                )
                return@withContext Result.success(
                    PhoneDownloadResult.SavedToMusic(
                        displayPath = "$relativePath/$fileName",
                        uri = existingMediaUri
                    )
                )
            }

            val values = ContentValues().apply {
                put(MediaStore.Audio.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Audio.Media.TITLE, track.title.ifBlank { fileName })
                put(MediaStore.Audio.Media.ARTIST, track.artistName.ifBlank { appName })
                put(MediaStore.Audio.Media.ALBUM, track.album.ifBlank { appName })
                put(MediaStore.Audio.Media.MIME_TYPE, mimeType)
                put(MediaStore.Audio.Media.RELATIVE_PATH, relativePath)
                put(MediaStore.Audio.Media.IS_MUSIC, 1)
                put(MediaStore.Audio.Media.IS_PENDING, 1)
            }

            val itemUri = resolver.insert(collection, values)
                ?: throw IllegalStateException("Could not create audio file in Phone Music library.")

            _activeDownloadBanner.value = DownloadBannerState(
                trackId = track.id,
                title = track.title,
                artistName = track.artistName,
                coverUrl = track.coverUrl,
                fileName = fileName,
                stage = DownloadBannerStage.DOWNLOADING,
                progressPercent = 0,
                isIndeterminate = true,
                destinationLabel = "Phone Music"
            )

            try {
                var lastBytes = 0L
                resolver.openOutputStream(itemUri)?.use { output ->
                    lastBytes = writeTrackAudioToOutput(track, output) { copied, total ->
                        val pct = if (total > 0L) ((copied * 94L) / total).toInt().coerceIn(0, 94) else 0
                        _activeDownloadBanner.value = DownloadBannerState(
                            trackId = track.id,
                            title = track.title,
                            artistName = track.artistName,
                            coverUrl = track.coverUrl,
                            fileName = fileName,
                            stage = DownloadBannerStage.DOWNLOADING,
                            progressPercent = pct,
                            bytesLoaded = copied,
                            totalBytes = total.coerceAtLeast(0L),
                            isIndeterminate = total <= 0L,
                            destinationLabel = "Phone Music"
                        )
                    }
                } ?: throw IllegalStateException("Could not write audio to Phone Music folder.")

                _activeDownloadBanner.value = DownloadBannerState(
                    trackId = track.id,
                    title = track.title,
                    artistName = track.artistName,
                    coverUrl = track.coverUrl,
                    fileName = fileName,
                    stage = DownloadBannerStage.FINISHING,
                    progressPercent = 97,
                    bytesLoaded = lastBytes,
                    totalBytes = lastBytes,
                    isIndeterminate = false,
                    destinationLabel = "Phone Music"
                )
                val completedValues = ContentValues().apply {
                    put(MediaStore.Audio.Media.IS_PENDING, 0)
                }
                resolver.update(itemUri, completedValues, null, null)
                _activeDownloadBanner.value = DownloadBannerState(
                    trackId = track.id,
                    title = track.title,
                    artistName = track.artistName,
                    coverUrl = track.coverUrl,
                    fileName = fileName,
                    stage = DownloadBannerStage.COMPLETED,
                    progressPercent = 100,
                    bytesLoaded = lastBytes,
                    totalBytes = lastBytes,
                    isIndeterminate = false,
                    destinationLabel = "Phone Music"
                )
                Result.success(
                    PhoneDownloadResult.SavedToMusic(
                        displayPath = "$relativePath/$fileName",
                        uri = itemUri
                    )
                )
            } catch (e: Exception) {
                runCatching { resolver.delete(itemUri, null, null) }
                _activeDownloadBanner.value = DownloadBannerState(
                    trackId = track.id,
                    title = track.title,
                    artistName = track.artistName,
                    coverUrl = track.coverUrl,
                    fileName = fileName,
                    stage = DownloadBannerStage.FAILED,
                    progressPercent = 0,
                    destinationLabel = "Phone Music",
                    errorMessage = e.localizedMessage ?: "Phone download failed"
                )
                throw e
            }
        } catch (e: CancellationException) {
            dismissDownloadBanner(track.id)
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun exportTrackToPhoneUri(
        track: Track,
        targetUri: Uri,
        allowOwnerOverride: Boolean = false
    ): Result<Unit> = withContext(Dispatchers.IO) {
        if (!track.downloadable && !allowOwnerOverride) {
            return@withContext Result.failure(IllegalStateException("Download not permitted for this track."))
        }
        val fileName = suggestedFileName(track)
        _activeDownloadBanner.value = DownloadBannerState(
            trackId = track.id,
            title = track.title,
            artistName = track.artistName,
            coverUrl = track.coverUrl,
            fileName = fileName,
            stage = DownloadBannerStage.DOWNLOADING,
            progressPercent = 0,
            isIndeterminate = true,
            destinationLabel = "Phone Folder"
        )
        return@withContext try {
            var writtenBytes = 0L
            context.contentResolver.openOutputStream(targetUri)?.use { output ->
                writtenBytes = writeTrackAudioToOutput(track, output) { copied, total ->
                    val pct = if (total > 0L) ((copied * 94L) / total).toInt().coerceIn(0, 94) else 0
                    _activeDownloadBanner.value = DownloadBannerState(
                        trackId = track.id,
                        title = track.title,
                        artistName = track.artistName,
                        coverUrl = track.coverUrl,
                        fileName = fileName,
                        stage = DownloadBannerStage.DOWNLOADING,
                        progressPercent = pct,
                        bytesLoaded = copied,
                        totalBytes = total.coerceAtLeast(0L),
                        isIndeterminate = total <= 0L,
                        destinationLabel = "Phone Folder"
                    )
                }
            } ?: throw IllegalStateException("Could not open target phone destination.")
            _activeDownloadBanner.value = DownloadBannerState(
                trackId = track.id,
                title = track.title,
                artistName = track.artistName,
                coverUrl = track.coverUrl,
                fileName = fileName,
                stage = DownloadBannerStage.FINISHING,
                progressPercent = 98,
                bytesLoaded = writtenBytes,
                totalBytes = writtenBytes,
                isIndeterminate = false,
                destinationLabel = "Phone Folder"
            )
            _activeDownloadBanner.value = DownloadBannerState(
                trackId = track.id,
                title = track.title,
                artistName = track.artistName,
                coverUrl = track.coverUrl,
                fileName = fileName,
                stage = DownloadBannerStage.COMPLETED,
                progressPercent = 100,
                bytesLoaded = writtenBytes,
                totalBytes = writtenBytes,
                isIndeterminate = false,
                destinationLabel = "Phone Folder"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            dismissDownloadBanner(track.id)
            throw e
        } catch (e: Exception) {
            _activeDownloadBanner.value = DownloadBannerState(
                trackId = track.id,
                title = track.title,
                artistName = track.artistName,
                coverUrl = track.coverUrl,
                fileName = fileName,
                stage = DownloadBannerStage.FAILED,
                progressPercent = 0,
                destinationLabel = "Phone Folder",
                errorMessage = e.localizedMessage ?: "Export failed"
            )
            Result.failure(e)
        }
    }

    fun suggestedFileName(track: Track): String {
        val ext = detectTrackExtension(track)
        return TrackFileNaming.buildBrandedAudioFileName(
            appName = TrackFileNaming.resolveAppName(context),
            title = track.title,
            artistName = track.artistName,
            extension = ext
        )
    }

    suspend fun prefetchCovers(coverUrls: List<String?>) {
        VishifyCacheConfig.prefetchCoversAsync(context, coverUrls)
    }

    fun cancelDownload(trackId: String) {
        activeJobs[trackId]?.cancel()
        dismissDownloadBanner(trackId)
    }

    suspend fun deleteDownload(trackId: String) = withContext(Dispatchers.IO) {
        activeJobs[trackId]?.cancel()
        val existing = downloadDao.getDownloadById(trackId)
        existing?.localFilePath?.let { path ->
            runCatching { File(path).delete() }
        }
        listOfNotNull(existing?.offlineCoverPath, existing?.coverUrl).forEach { rawCover ->
            val filePath = if (rawCover.startsWith("file://")) Uri.parse(rawCover).path else rawCover
            if (!filePath.isNullOrBlank() && filePath.startsWith(context.filesDir.absolutePath)) {
                runCatching { File(filePath).delete() }
            }
        }
        val safeId = sanitizeFileSegment(trackId)
        val offlineCover = File(File(context.filesDir, OFFLINE_COVERS_FOLDER), "$safeId.jpg")
        if (offlineCover.exists()) {
            runCatching { offlineCover.delete() }
        }
        downloadDao.deleteDownload(trackId)
    }

    suspend fun getStorageStats(): StorageStats = withContext(Dispatchers.IO) {
        val downloadsBytes = folderSize(File(context.filesDir, DOWNLOADS_FOLDER)) +
            folderSize(File(context.filesDir, OFFLINE_COVERS_FOLDER))
        val uploadsBytes = folderSize(File(context.filesDir, "uploads")) +
            folderSize(File(context.filesDir, "covers"))
        val coverCacheBytes = VishifyCacheConfig.getCoverCacheSizeBytes(context)
        val audioCacheBytes = audioCacheManager.getCacheSizeBytes()
        val totalCacheBytes = maxOf(folderSize(context.cacheDir), coverCacheBytes + audioCacheBytes)
        val statFs = StatFs(context.filesDir.absolutePath)
        val availableBytes = statFs.availableBytes
        StorageStats(
            downloadsBytes = downloadsBytes,
            uploadsBytes = uploadsBytes,
            coverCacheBytes = coverCacheBytes,
            audioCacheBytes = audioCacheBytes,
            cacheBytes = totalCacheBytes,
            availableBytes = availableBytes
        )
    }

    suspend fun clearAppCache(): Long = withContext(Dispatchers.IO) {
        val before = maxOf(
            folderSize(context.cacheDir),
            VishifyCacheConfig.getCoverCacheSizeBytes(context) + audioCacheManager.getCacheSizeBytes()
        )
        audioCacheManager.clearCache()
        VishifyCacheConfig.clearCoverCache(context)
        context.cacheDir.listFiles()?.forEach { file ->
            runCatching { file.deleteRecursively() }
        }
        before
    }

    private suspend fun copyStreamWithProgress(
        input: InputStream,
        destFile: File,
        totalBytes: Long,
        trackId: String
    ) = coroutineScope {
        var copied = 0L
        var lastPercent = -1
        var lastBannerUpdateMs = 0L
        input.use { stream ->
            FileOutputStream(destFile).use { output ->
                val buf = ByteArray(8192)
                while (isActive) {
                    val read = stream.read(buf)
                    if (read == -1) break
                    output.write(buf, 0, read)
                    copied += read
                    val percent = if (totalBytes > 0L) {
                        ((copied * 94L) / totalBytes).toInt().coerceIn(0, 94)
                    } else {
                        50
                    }
                    val nowMs = System.currentTimeMillis()
                    if (percent != lastPercent || (totalBytes <= 0L && nowMs - lastBannerUpdateMs >= 160L)) {
                        lastPercent = percent
                        lastBannerUpdateMs = nowMs
                        downloadDao.updateProgress(
                            trackId,
                            percent,
                            DownloadStatus.DOWNLOADING.name,
                            copied
                        )
                        val current = _activeDownloadBanner.value
                        if (current != null && current.trackId == trackId) {
                            _activeDownloadBanner.value = current.copy(
                                stage = DownloadBannerStage.DOWNLOADING,
                                progressPercent = percent,
                                bytesLoaded = copied,
                                totalBytes = totalBytes.coerceAtLeast(0L),
                                isIndeterminate = totalBytes <= 0L
                            )
                        }
                    }
                }
            }
        }
    }

    private suspend fun writeTrackAudioToOutput(
        track: Track,
        output: OutputStream,
        onProgress: (copiedBytes: Long, totalBytes: Long) -> Unit = { _, _ -> }
    ): Long {
        val existingLocal = downloadDao.getDownloadById(track.id)
        val localDownloadedFile = existingLocal
            ?.takeIf { it.status == DownloadStatus.COMPLETED.name }
            ?.let { File(it.localFilePath) }
            ?.takeIf { it.exists() && it.length() > 0L }
        val cachedFile = audioCacheManager.getCachedAudioFile(track.id)
        val source = track.audioUrl.trim()

        suspend fun copyWithCallbacks(stream: InputStream, totalBytes: Long): Long = coroutineScope {
            var copied = 0L
            var lastPercent = -1
            var lastNotifyMs = 0L
            val buf = ByteArray(8192)
            stream.use { input ->
                while (isActive) {
                    val read = input.read(buf)
                    if (read == -1) break
                    output.write(buf, 0, read)
                    copied += read
                    val percent = if (totalBytes > 0L) ((copied * 100L) / totalBytes).toInt() else -1
                    val nowMs = System.currentTimeMillis()
                    if (percent != lastPercent || nowMs - lastNotifyMs >= 160L) {
                        lastPercent = percent
                        lastNotifyMs = nowMs
                        onProgress(copied, totalBytes)
                    }
                }
            }
            copied
        }

        return when {
            localDownloadedFile != null -> {
                copyWithCallbacks(FileInputStream(localDownloadedFile), localDownloadedFile.length())
            }
            cachedFile != null -> {
                copyWithCallbacks(FileInputStream(cachedFile), cachedFile.length())
            }
            source.startsWith("http://") || source.startsWith("https://") -> {
                val req = Request.Builder().url(source).build()
                httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) throw IllegalStateException("HTTP ${resp.code}")
                    val body = resp.body ?: throw IllegalStateException("Empty audio stream")
                    copyWithCallbacks(body.byteStream(), body.contentLength())
                }
            }
            else -> {
                val parsed = Uri.parse(source)
                if (parsed.scheme == "file" && parsed.path != null) {
                    val f = File(parsed.path!!)
                    copyWithCallbacks(FileInputStream(f), f.length())
                } else {
                    val stream = context.contentResolver.openInputStream(parsed)
                        ?: throw IllegalStateException("Unable to read source audio")
                    copyWithCallbacks(stream, -1L)
                }
            }
        }
    }

    private fun cacheOfflineCover(trackId: String, coverUrl: String?): String? {
        val raw = coverUrl?.trim()?.takeIf { it.isNotBlank() } ?: return null
        val dir = File(context.filesDir, OFFLINE_COVERS_FOLDER).apply { mkdirs() }
        val destFile = File(dir, "${sanitizeFileSegment(trackId)}.jpg")
        return try {
            when {
                raw.startsWith("http://") || raw.startsWith("https://") -> {
                    val req = Request.Builder().url(raw).build()
                    httpClient.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) return null
                        val bytes = resp.body?.bytes() ?: return null
                        if (bytes.isEmpty()) return null
                        FileOutputStream(destFile).use { it.write(bytes) }
                    }
                    Uri.fromFile(destFile).toString()
                }
                raw.startsWith("file://") -> {
                    val src = Uri.parse(raw).path?.let { File(it) } ?: return null
                    if (!src.exists()) return null
                    src.copyTo(destFile, overwrite = true)
                    Uri.fromFile(destFile).toString()
                }
                raw.startsWith("content://") -> {
                    context.contentResolver.openInputStream(Uri.parse(raw))?.use { input ->
                        FileOutputStream(destFile).use { output -> input.copyTo(output) }
                    } ?: return null
                    Uri.fromFile(destFile).toString()
                }
                else -> null
            }
        } catch (_: Exception) {
            runCatching { destFile.delete() }
            null
        }
    }

    private fun cacheAppIconOfflineCover(trackId: String): String? {
        val dir = File(context.filesDir, OFFLINE_COVERS_FOLDER).apply { mkdirs() }
        val destFile = File(dir, "${sanitizeFileSegment(trackId)}.jpg")
        return try {
            val rawCopied = runCatching {
                context.resources.openRawResource(R.drawable.vishify_launcher_mark_1796690134778).use { input ->
                    FileOutputStream(destFile).use { output -> input.copyTo(output) }
                }
                destFile.exists() && destFile.length() > 0L
            }.getOrDefault(false)
            if (!rawCopied) {
                val bmp = BitmapFactory.decodeResource(context.resources, R.drawable.vishify_launcher_mark_1796690134778)
                    ?: return null
                try {
                    FileOutputStream(destFile).use { out ->
                        bmp.compress(Bitmap.CompressFormat.JPEG, 95, out)
                    }
                } finally {
                    bmp.recycle()
                }
            }
            Uri.fromFile(destFile).toString()
        } catch (_: Exception) {
            runCatching { destFile.delete() }
            null
        }
    }

    private fun resolveUniqueDownloadFile(
        downloadsDir: File,
        safeId: String,
        preferredFileName: String,
        previousPath: String?
    ): File {
        val candidate = File(downloadsDir, preferredFileName)
        if (!candidate.exists() || previousPath == candidate.absolutePath) {
            return candidate
        }
        val base = candidate.nameWithoutExtension
        val ext = candidate.extension.ifBlank { "mp3" }
        return File(downloadsDir, "${base}_${safeId.take(6)}.$ext")
    }

    private fun detectTrackExtension(track: Track): String {
        val cached = audioCacheManager.getCachedAudioFile(track.id)
        if (cached != null && cached.extension.isNotBlank()) return cached.extension
        val source = track.audioUrl.trim()
        return resolveExtension(null, source)
    }

    private fun resolveExtension(contentType: String?, url: String): String {
        val mime = contentType?.lowercase().orEmpty()
        val lowerUrl = url.substringBefore('?').lowercase()
        return when {
            mime.contains("wav") || lowerUrl.endsWith(".wav") -> "wav"
            mime.contains("mp4") || mime.contains("m4a") || mime.contains("aac") ||
                lowerUrl.endsWith(".m4a") || lowerUrl.endsWith(".aac") -> "m4a"
            mime.contains("ogg") || lowerUrl.endsWith(".ogg") -> "ogg"
            mime.contains("flac") || lowerUrl.endsWith(".flac") -> "flac"
            mime.contains("webm") || lowerUrl.endsWith(".webm") -> "webm"
            else -> "mp3"
        }
    }

    private fun extensionToMimeType(ext: String): String = when (ext.lowercase()) {
        "wav" -> "audio/wav"
        "m4a", "mp4", "aac" -> "audio/mp4"
        "ogg" -> "audio/ogg"
        "flac" -> "audio/flac"
        "webm" -> "audio/webm"
        else -> "audio/mpeg"
    }

    private fun extractDurationMs(path: String): Long {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(path)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        } catch (_: Exception) {
            0L
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun findExistingMediaStoreTrack(
        resolver: android.content.ContentResolver,
        collection: Uri,
        displayName: String,
        relativePath: String
    ): Uri? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        return runCatching {
            val projection = arrayOf(MediaStore.Audio.Media._ID, MediaStore.Audio.Media.SIZE)
            val selection = "${MediaStore.Audio.Media.DISPLAY_NAME} = ? AND ${MediaStore.Audio.Media.RELATIVE_PATH} LIKE ?"
            val args = arrayOf(displayName, "$relativePath%")
            resolver.query(collection, projection, selection, args, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idIdx = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                    val sizeIdx = cursor.getColumnIndex(MediaStore.Audio.Media.SIZE)
                    val size = if (sizeIdx >= 0) cursor.getLong(sizeIdx) else 1L
                    if (size > 0L) {
                        Uri.withAppendedPath(collection, cursor.getLong(idIdx).toString())
                    } else null
                } else null
            }
        }.getOrNull()
    }

    private fun embedMp3MetadataAndCover(
        mp3File: File,
        track: Track,
        offlineCoverUri: String?
    ) {
        if (!mp3File.exists() || mp3File.length() < 64L) return
        if (!mp3File.extension.equals("mp3", ignoreCase = true)) return
        val coverBytes = loadCoverJpegBytesForEmbedding(offlineCoverUri) ?: return
        runCatching {
            val rawBytes = mp3File.readBytes()
            if (rawBytes.size < 10) return
            val existingHasId3 = rawBytes[0] == 'I'.code.toByte() &&
                rawBytes[1] == 'D'.code.toByte() &&
                rawBytes[2] == '3'.code.toByte()
            val audioStartOffset = if (existingHasId3) {
                val tagSize = ((rawBytes[6].toInt() and 0x7F) shl 21) or
                    ((rawBytes[7].toInt() and 0x7F) shl 14) or
                    ((rawBytes[8].toInt() and 0x7F) shl 7) or
                    (rawBytes[9].toInt() and 0x7F)
                (10 + tagSize).coerceIn(10, rawBytes.size)
            } else {
                0
            }
            if (audioStartOffset >= rawBytes.size) return

            val framesOut = java.io.ByteArrayOutputStream()
            fun writeTextFrame(id: String, value: String) {
                val clean = value.trim()
                if (clean.isEmpty()) return
                val textBytes = clean.toByteArray(Charsets.UTF_8)
                val payloadSize = 1 + textBytes.size
                framesOut.write(id.toByteArray(Charsets.US_ASCII))
                framesOut.write(intToBigEndian(payloadSize))
                framesOut.write(0)
                framesOut.write(0)
                framesOut.write(3) // UTF-8
                framesOut.write(textBytes)
            }

            writeTextFrame("TIT2", track.title)
            writeTextFrame("TPE1", track.artistName)
            writeTextFrame("TALB", track.album.ifBlank { "Vishify UG" })
            writeTextFrame("TCON", track.genre.ifBlank { "Music" })

            // APIC frame: [encoding=0 (ISO-8859-1)][mime "image/jpeg\0"][picType=3 (front cover)][desc "\0"][image bytes]
            val mimeBytes = "image/jpeg\u0000".toByteArray(Charsets.ISO_8859_1)
            val apicSize = 1 + mimeBytes.size + 1 + 1 + coverBytes.size
            framesOut.write("APIC".toByteArray(Charsets.US_ASCII))
            framesOut.write(intToBigEndian(apicSize))
            framesOut.write(0)
            framesOut.write(0)
            framesOut.write(0) // ISO-8859-1
            framesOut.write(mimeBytes)
            framesOut.write(3) // Front cover
            framesOut.write(0) // empty description
            framesOut.write(coverBytes)

            val allFrames = framesOut.toByteArray()
            val tmpOut = File(mp3File.parentFile, "${mp3File.name}.id3tmp")
            FileOutputStream(tmpOut).use { out ->
                out.write("ID3".toByteArray(Charsets.US_ASCII))
                out.write(3) // v2.3
                out.write(0)
                out.write(0)
                out.write(intToSyncSafe(allFrames.size))
                out.write(allFrames)
                out.write(rawBytes, audioStartOffset, rawBytes.size - audioStartOffset)
            }
            if (tmpOut.exists() && tmpOut.length() > allFrames.size) {
                if (mp3File.delete()) {
                    tmpOut.renameTo(mp3File)
                } else {
                    tmpOut.copyTo(mp3File, overwrite = true)
                    tmpOut.delete()
                }
            } else {
                tmpOut.delete()
            }
        }
    }

    private fun loadCoverJpegBytesForEmbedding(offlineCoverUri: String?): ByteArray? {
        val raw = offlineCoverUri?.trim()?.takeIf { it.isNotBlank() } ?: return null
        val path = if (raw.startsWith("file://")) Uri.parse(raw).path else raw
        val file = path?.let(::File)?.takeIf { it.exists() && it.length() > 0L } ?: return null
        val decoded = BitmapFactory.decodeFile(file.absolutePath) ?: return null
        return try {
            val scaled = if (decoded.width > 512 || decoded.height > 512) {
                val ratio = minOf(512f / decoded.width, 512f / decoded.height)
                Bitmap.createScaledBitmap(
                    decoded,
                    (decoded.width * ratio).toInt().coerceAtLeast(1),
                    (decoded.height * ratio).toInt().coerceAtLeast(1),
                    true
                )
            } else {
                decoded
            }
            try {
                java.io.ByteArrayOutputStream().use { out ->
                    scaled.compress(Bitmap.CompressFormat.JPEG, 88, out)
                    out.toByteArray().takeIf { it.isNotEmpty() && it.size <= 512_000 }
                }
            } finally {
                if (scaled !== decoded) scaled.recycle()
            }
        } finally {
            decoded.recycle()
        }
    }

    private fun intToBigEndian(value: Int): ByteArray = byteArrayOf(
        ((value ushr 24) and 0xFF).toByte(),
        ((value ushr 16) and 0xFF).toByte(),
        ((value ushr 8) and 0xFF).toByte(),
        (value and 0xFF).toByte()
    )

    private fun intToSyncSafe(value: Int): ByteArray = byteArrayOf(
        ((value ushr 21) and 0x7F).toByte(),
        ((value ushr 14) and 0x7F).toByte(),
        ((value ushr 7) and 0x7F).toByte(),
        (value and 0x7F).toByte()
    )

    private fun sanitizeFileSegment(id: String): String =
        id.replace(Regex("[^A-Za-z0-9_-]"), "_").ifBlank { "track" }

    private fun folderSize(dir: File): Long {
        if (!dir.exists()) return 0L
        return dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }

    companion object {
        private const val DOWNLOADS_FOLDER = "downloads"
        private const val OFFLINE_COVERS_FOLDER = "cover_offline"
    }
}
