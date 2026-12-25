package com.example.data.remote

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import com.example.R
import com.example.data.model.TrackFileNaming
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.MediaType
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okio.BufferedSink
import java.io.EOFException
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InterruptedIOException
import java.net.ConnectException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import kotlin.math.roundToLong

data class CloudinaryAudioUploadResult(
    val secureUrl: String,
    val publicId: String,
    val format: String?,
    val bytes: Long,
    val durationMs: Long
)

data class CloudinaryCoverUploadResult(
    val secureUrl: String,
    val publicId: String,
    val format: String?,
    val bytes: Long
)

data class ValidatedMediaDescriptor(
    val extension: String,
    val mimeType: String
)

class CloudinaryUploadException(
    message: String,
    val httpStatusCode: Int? = null,
    val isRetryableBeforeBodySent: Boolean = false,
    cause: Throwable? = null
) : IOException(message, cause)

class CloudinaryMediaUploader(
    private val appContext: Context,
    private val httpClient: OkHttpClient = defaultHttpClient()
) {
    suspend fun uploadAudio(
        uri: Uri,
        trackId: String,
        trackTitle: String? = null,
        artistName: String? = null,
        onProgress: (Float) -> Unit = {}
    ): CloudinaryAudioUploadResult = withContext(Dispatchers.IO) {
        val rawMime = appContext.contentResolver.getType(uri)
        val displayName = resolveDisplayName(uri)
        val descriptor = validateAudioFormat(rawMime, displayName ?: uri.lastPathSegment)
        val appName = TrackFileNaming.resolveAppName(appContext)
        val uploadFileName = TrackFileNaming.sanitizeMultipartSafeFileName(
            TrackFileNaming.buildBrandedAudioFileName(
                appName = appName,
                title = trackTitle,
                artistName = artistName,
                extension = descriptor.extension,
                fallbackFileName = displayName ?: uri.lastPathSegment
            )
        )

        val stagingDir = File(appContext.cacheDir, "cloudinary_staging/$trackId").apply { mkdirs() }
        val tempFile = File(stagingDir, uploadFileName)

        try {
            copyUriToTempFile(uri, tempFile, "Selected audio file could not be read.")
            validateFileSize(tempFile.length(), MAX_AUDIO_BYTES, "Audio")

            val localDurationMs = extractDurationMs(tempFile)
            val result = uploadWithSafeRetry(
                endpointUrl = AUDIO_UPLOAD_ENDPOINT,
                uploadPreset = PRESET_AUDIO,
                file = tempFile,
                fileName = uploadFileName,
                mimeType = descriptor.mimeType,
                onProgress = onProgress
            ) { responseBody ->
                parseAudioResponse(responseBody, fallbackDurationMs = localDurationMs)
            }
            result
        } finally {
            runCatching { tempFile.delete() }
            runCatching { stagingDir.deleteRecursively() }
        }
    }

    suspend fun uploadCover(
        uri: Uri,
        trackId: String,
        trackTitle: String? = null,
        onProgress: (Float) -> Unit = {}
    ): CloudinaryCoverUploadResult = withContext(Dispatchers.IO) {
        val rawMime = appContext.contentResolver.getType(uri)
        val displayName = resolveDisplayName(uri)
        var transcodedToJpeg = false
        val descriptor = try {
            validateCoverFormat(rawMime, displayName ?: uri.lastPathSegment)
        } catch (formatErr: CloudinaryUploadException) {
            val cleanMime = rawMime?.substringBefore(';')?.trim()?.lowercase().orEmpty()
            if (cleanMime.isNotBlank() && !cleanMime.startsWith("image/")) {
                throw formatErr
            }
            transcodedToJpeg = true
            ValidatedMediaDescriptor(extension = "jpg", mimeType = "image/jpeg")
        }
        val appName = TrackFileNaming.resolveAppName(appContext)
        val uploadFileName = TrackFileNaming.sanitizeMultipartSafeFileName(
            TrackFileNaming.buildBrandedCoverFileName(
                appName = appName,
                title = trackTitle,
                extension = descriptor.extension,
                fallbackFileName = displayName ?: uri.lastPathSegment
            )
        )

        val stagingDir = File(appContext.cacheDir, "cloudinary_staging/${trackId}_cover").apply { mkdirs() }
        val tempFile = File(stagingDir, uploadFileName)

        try {
            if (transcodedToJpeg) {
                if (!transcodeCoverUriToJpeg(appContext, uri, tempFile)) {
                    throw CloudinaryUploadException(
                        "Unsupported cover format (${rawMime ?: "unknown"}). Only JPG, PNG, and WebP images are supported."
                    )
                }
            } else {
                copyUriToTempFile(uri, tempFile, "Selected cover artwork could not be read.")
            }
            validateFileSize(tempFile.length(), MAX_COVER_BYTES, "Cover artwork")

            uploadWithSafeRetry(
                endpointUrl = COVER_UPLOAD_ENDPOINT,
                uploadPreset = PRESET_COVERS,
                file = tempFile,
                fileName = uploadFileName,
                mimeType = descriptor.mimeType,
                onProgress = onProgress
            ) { responseBody ->
                parseCoverResponse(responseBody)
            }
        } finally {
            runCatching { tempFile.delete() }
            runCatching { stagingDir.deleteRecursively() }
        }
    }

    suspend fun uploadDefaultAppIconCover(
        trackId: String,
        trackTitle: String? = null,
        onProgress: (Float) -> Unit = {}
    ): CloudinaryCoverUploadResult = withContext(Dispatchers.IO) {
        val appName = TrackFileNaming.resolveAppName(appContext)
        val uploadFileName = TrackFileNaming.sanitizeMultipartSafeFileName(
            TrackFileNaming.buildBrandedCoverFileName(
                appName = appName,
                title = trackTitle,
                extension = "jpg"
            )
        )
        val stagingDir = File(appContext.cacheDir, "cloudinary_staging/${trackId}_icon_cover").apply { mkdirs() }
        val tempFile = File(stagingDir, uploadFileName)

        try {
            writeAppIconJpeg(tempFile)
            validateFileSize(tempFile.length(), MAX_COVER_BYTES, "Cover artwork")

            uploadWithSafeRetry(
                endpointUrl = COVER_UPLOAD_ENDPOINT,
                uploadPreset = PRESET_COVERS,
                file = tempFile,
                fileName = uploadFileName,
                mimeType = "image/jpeg",
                onProgress = onProgress
            ) { responseBody ->
                parseCoverResponse(responseBody)
            }
        } finally {
            runCatching { tempFile.delete() }
            runCatching { stagingDir.deleteRecursively() }
        }
    }

    private fun writeAppIconJpeg(dest: File) {
        val rawCopied = runCatching {
            appContext.resources.openRawResource(R.drawable.vishify_launcher_mark_1796690134778).use { input ->
                FileOutputStream(dest).use { output ->
                    input.copyTo(output)
                }
            }
            dest.exists() && dest.length() > 0L
        }.getOrDefault(false)
        if (rawCopied) return

        val bitmap = BitmapFactory.decodeResource(appContext.resources, R.drawable.vishify_launcher_mark_1796690134778)
            ?: throw CloudinaryUploadException("Default app icon cover could not be loaded.")
        try {
            FileOutputStream(dest).use { out ->
                if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 95, out)) {
                    throw CloudinaryUploadException("Default app icon cover could not be encoded.")
                }
            }
        } finally {
            bitmap.recycle()
        }
    }

    private fun resolveDisplayName(uri: Uri): String? {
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

    private fun copyUriToTempFile(uri: Uri, dest: File, unreadableMessage: String) {
        val inputStream = appContext.contentResolver.openInputStream(uri)
            ?: throw CloudinaryUploadException(unreadableMessage)
        inputStream.use { input ->
            FileOutputStream(dest).use { output ->
                input.copyTo(output)
            }
        }
    }

    private fun extractDurationMs(file: File): Long {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()
                ?.coerceAtLeast(0L)
                ?: 0L
        } catch (_: Exception) {
            0L
        } finally {
            runCatching { retriever.release() }
        }
    }

    private suspend fun <T> uploadWithSafeRetry(
        endpointUrl: String,
        uploadPreset: String,
        file: File,
        fileName: String,
        mimeType: String,
        onProgress: (Float) -> Unit,
        maxAttempts: Int = 2,
        parser: (String) -> T
    ): T {
        var lastError: Throwable? = null
        val totalBytes = file.length()

        for (attempt in 1..maxAttempts) {
            var bodyFullySent = false
            try {
                val requestBody = ProgressFileRequestBody(
                    file = file,
                    contentType = mimeType.toMediaTypeOrNull(),
                    onProgress = { fraction -> onProgress(fraction) },
                    onBodyCompleted = { bodyFullySent = true }
                )

                val multipart = MultipartBody.Builder()
                    .setType(MultipartBody.FORM)
                    .addFormDataPart("upload_preset", uploadPreset)
                    .addFormDataPart("file", fileName, requestBody)
                    .build()

                val request = Request.Builder()
                    .url(endpointUrl)
                    .post(multipart)
                    .build()

                httpClient.newCall(request).execute().use { response ->
                    val rawBody = response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        val cloudErr = parseCloudinaryErrorMessage(rawBody)
                        val msg = cloudErr ?: "Cloudinary upload failed (HTTP ${response.code})."
                        val retryableHttp = response.code in listOf(408, 429, 502, 503, 504) && !bodyFullySent
                        throw CloudinaryUploadException(
                            message = msg,
                            httpStatusCode = response.code,
                            isRetryableBeforeBodySent = retryableHttp
                        )
                    }
                    if (rawBody.isBlank()) {
                        throw CloudinaryUploadException("Cloudinary returned an empty upload response.")
                    }
                    onProgress(1f)
                    return parser(rawBody)
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (err: Throwable) {
                lastError = err
                if (shouldRetryUpload(err, bodyFullySent || totalBytes <= 0L, attempt, maxAttempts)) {
                    onProgress(0f)
                    delay(700L * attempt)
                    continue
                }
                throw mapToUserFriendlyException(err, bodyFullySent)
            }
        }

        throw mapToUserFriendlyException(
            lastError ?: CloudinaryUploadException("Cloudinary upload failed."),
            bodyFullySent = false
        )
    }

    private fun mapToUserFriendlyException(error: Throwable, bodyFullySent: Boolean): CloudinaryUploadException {
        if (error is CloudinaryUploadException) return error
        val message = when (error) {
            is UnknownHostException -> "No internet connection. Please connect and try uploading again."
            is SocketTimeoutException, is InterruptedIOException -> if (bodyFullySent) {
                "Upload timed out waiting for confirmation from Cloudinary. Check your catalogue before retrying."
            } else {
                "Network timed out while uploading media to Cloudinary."
            }
            is ConnectException, is SocketException, is EOFException ->
                "Network connection was interrupted during upload. Please try again."
            else -> error.message?.takeIf { it.isNotBlank() } ?: "Media upload to Cloudinary failed."
        }
        return CloudinaryUploadException(message = message, cause = error)
    }

    private class ProgressFileRequestBody(
        private val file: File,
        private val contentType: MediaType?,
        private val onProgress: (Float) -> Unit,
        private val onBodyCompleted: () -> Unit
    ) : RequestBody() {
        override fun contentType(): MediaType? = contentType

        override fun contentLength(): Long = file.length()

        override fun writeTo(sink: BufferedSink) {
            val total = file.length().coerceAtLeast(1L)
            var uploaded = 0L
            var lastReportedPct = -1
            val buffer = ByteArray(8192)
            FileInputStream(file).use { input ->
                while (true) {
                    val read = input.read(buffer)
                    if (read == -1) break
                    sink.write(buffer, 0, read)
                    uploaded += read
                    val pct = ((uploaded * 100L) / total).toInt().coerceIn(0, 99)
                    if (pct != lastReportedPct) {
                        lastReportedPct = pct
                        onProgress(uploaded.toFloat() / total.toFloat())
                    }
                }
            }
            onBodyCompleted()
        }
    }

    companion object {
        const val CLOUD_NAME = "banurqu8"
        const val PRESET_COVERS = "vishify_covers"
        const val PRESET_AUDIO = "vishify_audio"
        const val COVER_UPLOAD_ENDPOINT = "https://api.cloudinary.com/v1_1/$CLOUD_NAME/image/upload"
        const val AUDIO_UPLOAD_ENDPOINT = "https://api.cloudinary.com/v1_1/$CLOUD_NAME/video/upload"
        const val MAX_AUDIO_BYTES = 50L * 1024L * 1024L
        const val MAX_COVER_BYTES = 10L * 1024L * 1024L

        private val SUPPORTED_AUDIO_EXTENSIONS = setOf("mp3", "wav", "m4a", "aac", "ogg", "flac", "webm")
        private val SUPPORTED_COVER_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp")

        fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(120, TimeUnit.SECONDS)
            .readTimeout(120, TimeUnit.SECONDS)
            .callTimeout(180, TimeUnit.SECONDS)
            .retryOnConnectionFailure(false)
            .build()

        fun validateFileSize(lengthBytes: Long, maxBytes: Long, label: String) {
            if (lengthBytes <= 0L) {
                throw CloudinaryUploadException("$label file is empty.")
            }
            if (lengthBytes > maxBytes) {
                val maxMb = maxBytes / (1024L * 1024L)
                throw CloudinaryUploadException("$label file exceeds the ${maxMb} MB upload limit.")
            }
        }

        fun validateAudioFormat(rawMimeType: String?, fileNameOrPath: String?): ValidatedMediaDescriptor {
            val mime = rawMimeType?.substringBefore(';')?.trim()?.lowercase().orEmpty()
            val extFromPath = fileNameOrPath
                ?.substringAfterLast('/')
                ?.substringAfterLast('\\')
                ?.substringBefore('?')
                ?.substringAfterLast('.', "")
                ?.lowercase()
                .orEmpty()

            if (mime.isNotBlank() &&
                mime != "application/octet-stream" &&
                mime != "application/ogg" &&
                !mime.startsWith("audio/") &&
                !mime.startsWith("video/mp4") &&
                !mime.startsWith("video/webm")
            ) {
                throw CloudinaryUploadException("Unsupported audio MIME type: $mime. Please pick MP3, WAV, M4A, OGG, or FLAC.")
            }

            val resolvedExt = when {
                mime.contains("wav") -> "wav"
                mime.contains("ogg") -> "ogg"
                mime.contains("flac") -> "flac"
                mime.contains("webm") -> "webm"
                mime.contains("aac") -> "aac"
                mime.contains("mp4") || mime.contains("m4a") -> "m4a"
                mime.contains("mpeg") || mime.contains("mp3") -> "mp3"
                extFromPath in SUPPORTED_AUDIO_EXTENSIONS -> extFromPath
                mime.startsWith("audio/") -> "mp3"
                else -> throw CloudinaryUploadException("Unsupported audio format. Choose an MP3, WAV, M4A, OGG, or FLAC file.")
            }

            val resolvedMime = when {
                mime.startsWith("audio/") || mime == "application/ogg" -> mime
                resolvedExt == "wav" -> "audio/wav"
                resolvedExt == "ogg" -> "audio/ogg"
                resolvedExt == "flac" -> "audio/flac"
                resolvedExt == "webm" -> "audio/webm"
                resolvedExt == "aac" -> "audio/aac"
                resolvedExt == "m4a" -> "audio/mp4"
                else -> "audio/mpeg"
            }

            return ValidatedMediaDescriptor(extension = resolvedExt, mimeType = resolvedMime)
        }

        fun validateCoverFormat(rawMimeType: String?, fileNameOrPath: String?): ValidatedMediaDescriptor {
            val mime = rawMimeType?.substringBefore(';')?.trim()?.lowercase().orEmpty()
            val extFromPath = fileNameOrPath
                ?.substringAfterLast('/')
                ?.substringAfterLast('\\')
                ?.substringBefore('?')
                ?.substringAfterLast('.', "")
                ?.lowercase()
                .orEmpty()

            if (mime.isNotBlank() && mime != "application/octet-stream") {
                val allowedCoverMime = mime == "image/jpeg" ||
                    mime == "image/jpg" ||
                    mime == "image/png" ||
                    mime == "image/webp"
                if (!allowedCoverMime) {
                    throw CloudinaryUploadException("Unsupported cover format ($mime). Only JPG, PNG, and WebP images are supported.")
                }
            }

            val resolvedExt = when {
                mime == "image/png" -> "png"
                mime == "image/webp" -> "webp"
                mime == "image/jpeg" || mime == "image/jpg" -> "jpg"
                extFromPath in SUPPORTED_COVER_EXTENSIONS -> if (extFromPath == "jpeg") "jpg" else extFromPath
                mime.isBlank() && extFromPath.isBlank() -> "jpg"
                else -> throw CloudinaryUploadException("Unsupported cover image format. Only JPG, PNG, and WebP are supported.")
            }

            val resolvedMime = when (resolvedExt) {
                "png" -> "image/png"
                "webp" -> "image/webp"
                else -> "image/jpeg"
            }

            return ValidatedMediaDescriptor(extension = resolvedExt, mimeType = resolvedMime)
        }

        fun transcodeCoverUriToJpeg(context: Context, uri: Uri, destFile: File, maxDimensionPx: Int = 1600): Boolean {
            return runCatching {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, bounds)
                }
                var sampleSize = 1
                val maxSide = maxOf(bounds.outWidth, bounds.outHeight)
                if (maxSide > maxDimensionPx) {
                    while ((maxSide / sampleSize) > maxDimensionPx) {
                        sampleSize *= 2
                    }
                }
                val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
                val bitmap = context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, decodeOpts)
                } ?: return@runCatching false
                try {
                    FileOutputStream(destFile).use { out ->
                        bitmap.compress(Bitmap.CompressFormat.JPEG, 92, out)
                    }
                    destFile.exists() && destFile.length() > 0L
                } finally {
                    bitmap.recycle()
                }
            }.getOrDefault(false)
        }

        fun parseAudioResponse(jsonBody: String, fallbackDurationMs: Long = 0L): CloudinaryAudioUploadResult {
            val json = try {
                parseJsonObject(jsonBody)
            } catch (e: Exception) {
                throw CloudinaryUploadException("Invalid JSON response from Cloudinary audio upload.", cause = e)
            }
            val secureUrl = json.stringValue("secure_url").orEmpty().trim()
            if (!secureUrl.startsWith("https://")) {
                val errMsg = json.nestedErrorMessage()
                throw CloudinaryUploadException(errMsg ?: "Cloudinary audio response is missing a valid HTTPS secure_url.")
            }
            val publicId = json.stringValue("public_id").orEmpty().trim()
            val format = json.stringValue("format")?.trim()?.takeIf { it.isNotBlank() }
            val bytes = json.longValue("bytes", 0L).coerceAtLeast(0L)
            val durationSec = json.doubleValue("duration", 0.0)
            val cloudinaryDurationMs = if (!durationSec.isNaN() && durationSec > 0.0) {
                (durationSec * 1000.0).roundToLong().coerceAtLeast(0L)
            } else {
                0L
            }
            val resolvedDurationMs = fallbackDurationMs.takeIf { it > 0L } ?: cloudinaryDurationMs

            return CloudinaryAudioUploadResult(
                secureUrl = secureUrl.take(1000),
                publicId = publicId,
                format = format,
                bytes = bytes,
                durationMs = resolvedDurationMs
            )
        }

        fun parseCoverResponse(jsonBody: String): CloudinaryCoverUploadResult {
            val json = try {
                parseJsonObject(jsonBody)
            } catch (e: Exception) {
                throw CloudinaryUploadException("Invalid JSON response from Cloudinary cover upload.", cause = e)
            }
            val secureUrl = json.stringValue("secure_url").orEmpty().trim()
            if (!secureUrl.startsWith("https://")) {
                val errMsg = json.nestedErrorMessage()
                throw CloudinaryUploadException(errMsg ?: "Cloudinary cover response is missing a valid HTTPS secure_url.")
            }
            val publicId = json.stringValue("public_id").orEmpty().trim()
            val format = json.stringValue("format")?.trim()?.takeIf { it.isNotBlank() }
            val bytes = json.longValue("bytes", 0L).coerceAtLeast(0L)

            return CloudinaryCoverUploadResult(
                secureUrl = secureUrl.take(800),
                publicId = publicId,
                format = format,
                bytes = bytes
            )
        }

        fun parseCloudinaryErrorMessage(rawBody: String): String? {
            if (rawBody.isBlank()) return null
            return runCatching {
                parseJsonObject(rawBody).nestedErrorMessage()
            }.getOrNull()
        }

        private fun Map<String, Any?>.stringValue(key: String): String? =
            this[key] as? String

        private fun Map<String, Any?>.longValue(key: String, defaultValue: Long): Long =
            when (val value = this[key]) {
                is Number -> value.toLong()
                is String -> value.toLongOrNull() ?: defaultValue
                else -> defaultValue
            }

        private fun Map<String, Any?>.doubleValue(key: String, defaultValue: Double): Double =
            when (val value = this[key]) {
                is Number -> value.toDouble()
                is String -> value.toDoubleOrNull() ?: defaultValue
                else -> defaultValue
            }

        @Suppress("UNCHECKED_CAST")
        private fun Map<String, Any?>.nestedErrorMessage(): String? {
            val errorObj = this["error"] as? Map<String, Any?> ?: return null
            return (errorObj["message"] as? String)?.trim()?.takeIf { it.isNotBlank() }
        }

        private fun parseJsonObject(raw: String): Map<String, Any?> {
            val parser = SimpleJsonParser(raw)
            val result = parser.parseRootObject()
            parser.skipWhitespace()
            if (!parser.isAtEnd()) {
                throw IllegalArgumentException("Unexpected trailing JSON content")
            }
            return result
        }

        private class SimpleJsonParser(private val input: String) {
            private var index = 0

            fun isAtEnd(): Boolean = index >= input.length

            fun skipWhitespace() {
                while (index < input.length && input[index].isWhitespace()) {
                    index++
                }
            }

            fun parseRootObject(): Map<String, Any?> {
                skipWhitespace()
                return parseObject()
            }

            private fun parseValue(): Any? {
                skipWhitespace()
                if (index >= input.length) throw IllegalArgumentException("Unexpected end of JSON")
                return when (val ch = input[index]) {
                    '{' -> parseObject()
                    '[' -> parseArray()
                    '"' -> parseString()
                    't' -> parseLiteral("true", true)
                    'f' -> parseLiteral("false", false)
                    'n' -> parseLiteral("null", null)
                    '-', in '0'..'9' -> parseNumber()
                    else -> throw IllegalArgumentException("Unexpected character '$ch' at $index")
                }
            }

            private fun parseObject(): Map<String, Any?> {
                expect('{')
                val map = LinkedHashMap<String, Any?>()
                skipWhitespace()
                if (peek('}')) {
                    index++
                    return map
                }
                while (true) {
                    skipWhitespace()
                    if (!peek('"')) throw IllegalArgumentException("Expected JSON key at $index")
                    val key = parseString()
                    skipWhitespace()
                    expect(':')
                    val value = parseValue()
                    map[key] = value
                    skipWhitespace()
                    when {
                        peek(',') -> index++
                        peek('}') -> {
                            index++
                            return map
                        }
                        else -> throw IllegalArgumentException("Expected ',' or '}' in JSON object at $index")
                    }
                }
            }

            private fun parseArray(): List<Any?> {
                expect('[')
                val list = ArrayList<Any?>()
                skipWhitespace()
                if (peek(']')) {
                    index++
                    return list
                }
                while (true) {
                    list.add(parseValue())
                    skipWhitespace()
                    when {
                        peek(',') -> index++
                        peek(']') -> {
                            index++
                            return list
                        }
                        else -> throw IllegalArgumentException("Expected ',' or ']' in JSON array at $index")
                    }
                }
            }

            private fun parseString(): String {
                expect('"')
                val sb = StringBuilder()
                while (index < input.length) {
                    val ch = input[index++]
                    when (ch) {
                        '"' -> return sb.toString()
                        '\\' -> {
                            if (index >= input.length) throw IllegalArgumentException("Unterminated JSON escape")
                            when (val esc = input[index++]) {
                                '"', '\\', '/' -> sb.append(esc)
                                'b' -> sb.append('\b')
                                'f' -> sb.append('\u000C')
                                'n' -> sb.append('\n')
                                'r' -> sb.append('\r')
                                't' -> sb.append('\t')
                                'u' -> {
                                    if (index + 4 > input.length) throw IllegalArgumentException("Invalid unicode escape")
                                    val hex = input.substring(index, index + 4)
                                    index += 4
                                    sb.append(hex.toInt(16).toChar())
                                }
                                else -> throw IllegalArgumentException("Invalid JSON escape '\\$esc'")
                            }
                        }
                        else -> sb.append(ch)
                    }
                }
                throw IllegalArgumentException("Unterminated JSON string")
            }

            private fun parseNumber(): Number {
                val start = index
                if (input[index] == '-') index++
                while (index < input.length && input[index] in '0'..'9') index++
                var isDecimal = false
                if (index < input.length && input[index] == '.') {
                    isDecimal = true
                    index++
                    if (index >= input.length || input[index] !in '0'..'9') {
                        throw IllegalArgumentException("Invalid decimal number at $index")
                    }
                    while (index < input.length && input[index] in '0'..'9') index++
                }
                if (index < input.length && (input[index] == 'e' || input[index] == 'E')) {
                    isDecimal = true
                    index++
                    if (index < input.length && (input[index] == '+' || input[index] == '-')) index++
                    if (index >= input.length || input[index] !in '0'..'9') {
                        throw IllegalArgumentException("Invalid exponent at $index")
                    }
                    while (index < input.length && input[index] in '0'..'9') index++
                }
                val rawNum = input.substring(start, index)
                return if (isDecimal) rawNum.toDouble() else rawNum.toLongOrNull() ?: rawNum.toDouble()
            }

            private fun parseLiteral(literal: String, value: Any?): Any? {
                if (!input.startsWith(literal, index)) {
                    throw IllegalArgumentException("Unexpected literal at $index")
                }
                index += literal.length
                return value
            }

            private fun expect(expected: Char) {
                if (index >= input.length || input[index] != expected) {
                    throw IllegalArgumentException("Expected '$expected' at $index")
                }
                index++
            }

            private fun peek(expected: Char): Boolean = index < input.length && input[index] == expected
        }

        fun shouldRetryUpload(
            error: Throwable,
            bodyFullySent: Boolean,
            attempt: Int,
            maxAttempts: Int
        ): Boolean {
            if (attempt >= maxAttempts) return false
            if (bodyFullySent) return false
            return when (error) {
                is CloudinaryUploadException -> error.isRetryableBeforeBodySent
                is UnknownHostException,
                is ConnectException,
                is SocketTimeoutException,
                is SocketException,
                is EOFException -> true
                else -> false
            }
        }
    }
}
