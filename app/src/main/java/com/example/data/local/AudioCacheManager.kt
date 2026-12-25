package com.example.data.local

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

class AudioCacheManager private constructor(
    private val context: Context,
    private val httpClientProvider: () -> OkHttpClient
) {
    private val cacheDir: File by lazy { File(context.cacheDir, AUDIO_CACHE_FOLDER) }
    private val httpClient: OkHttpClient by lazy(LazyThreadSafetyMode.SYNCHRONIZED, httpClientProvider)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeJobs = ConcurrentHashMap<String, Job>()

    fun getCachedAudioFile(trackId: String): File? {
        if (trackId.isBlank()) return null
        val safeId = sanitizeId(trackId)
        val match = cacheDir.listFiles()?.firstOrNull { file ->
            file.isFile &&
                !file.name.endsWith(".tmp") &&
                file.nameWithoutExtension == safeId &&
                file.length() > 0L
        }
        if (match != null) {
            runCatching { match.setLastModified(System.currentTimeMillis()) }
        }
        return match
    }

    fun cacheRemoteAudioAsync(trackId: String, remoteUrl: String) {
        val url = remoteUrl.trim()
        if (trackId.isBlank() || (!url.startsWith("http://") && !url.startsWith("https://"))) return
        if (getCachedAudioFile(trackId) != null) return
        if (activeJobs.containsKey(trackId)) return

        val job = scope.launch {
            val safeId = sanitizeId(trackId)
            val tempFile = File(cacheDir, "$safeId.tmp")
            try {
                cacheDir.mkdirs()
                val req = Request.Builder().url(url).build()
                httpClient.newCall(req).execute().use { response ->
                    if (!response.isSuccessful) return@use
                    val body = response.body ?: return@use
                    val contentLength = body.contentLength()
                    if (contentLength > MAX_SINGLE_FILE_BYTES) return@use

                    val ext = resolveExtension(response.header("Content-Type"), url)
                    val destFile = File(cacheDir, "$safeId.$ext")
                    body.byteStream().use { input ->
                        FileOutputStream(tempFile).use { output ->
                            val buf = ByteArray(8192)
                            var total = 0L
                            while (isActive) {
                                val read = input.read(buf)
                                if (read == -1) break
                                total += read
                                if (total > MAX_SINGLE_FILE_BYTES) {
                                    tempFile.delete()
                                    return@use
                                }
                                output.write(buf, 0, read)
                            }
                        }
                    }
                    if (!isActive || tempFile.length() <= 0L) {
                        tempFile.delete()
                        return@use
                    }
                    if (destFile.exists()) destFile.delete()
                    if (!tempFile.renameTo(destFile)) {
                        tempFile.copyTo(destFile, overwrite = true)
                        tempFile.delete()
                    }
                    trimToMaxSize()
                }
            } catch (e: CancellationException) {
                tempFile.delete()
                throw e
            } catch (_: Exception) {
                tempFile.delete()
            } finally {
                activeJobs.remove(trackId)
            }
        }
        activeJobs[trackId] = job
    }

    fun evictTrack(trackId: String) {
        activeJobs.remove(trackId)?.cancel()
        val safeId = sanitizeId(trackId)
        cacheDir.listFiles()?.forEach { file ->
            if (file.nameWithoutExtension == safeId) {
                runCatching { file.delete() }
            }
        }
    }

    suspend fun clearCache(): Long = withContext(Dispatchers.IO) {
        activeJobs.values.forEach { it.cancel() }
        activeJobs.clear()
        val size = getCacheSizeBytes()
        cacheDir.listFiles()?.forEach { runCatching { it.deleteRecursively() } }
        size
    }

    fun getCacheSizeBytes(): Long {
        if (!cacheDir.exists()) return 0L
        return cacheDir.listFiles()?.filter { it.isFile }?.sumOf { it.length() } ?: 0L
    }

    private fun trimToMaxSize() {
        val files = cacheDir.listFiles()
            ?.filter { it.isFile && !it.name.endsWith(".tmp") }
            ?.sortedBy { it.lastModified() }
            ?: return
        var total = files.sumOf { it.length() }
        for (file in files) {
            if (total <= MAX_CACHE_BYTES) break
            val len = file.length()
            if (file.delete()) {
                total -= len
            }
        }
    }

    private fun sanitizeId(id: String): String =
        id.replace(Regex("[^A-Za-z0-9_-]"), "_").ifBlank { "track" }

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

    companion object {
        const val AUDIO_CACHE_FOLDER = "audio_cache"
        private const val MAX_CACHE_BYTES = 200L * 1024L * 1024L
        private const val MAX_SINGLE_FILE_BYTES = 50L * 1024L * 1024L

        @Volatile
        private var INSTANCE: AudioCacheManager? = null

        fun getInstance(context: Context): AudioCacheManager =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: AudioCacheManager(
                    context = context.applicationContext,
                    httpClientProvider = {
                        OkHttpClient.Builder()
                            .connectTimeout(20, TimeUnit.SECONDS)
                            .readTimeout(60, TimeUnit.SECONDS)
                            .followRedirects(true)
                            .followSslRedirects(true)
                            .build()
                    }
                ).also { INSTANCE = it }
            }
    }
}
