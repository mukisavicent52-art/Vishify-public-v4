package com.example.data.coverfinder

import android.content.Context
import android.net.Uri
import com.example.data.remote.CloudinaryMediaUploader
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.URLEncoder
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

enum class CoverMatchConfidence(val label: String) {
    HIGH("High Confidence"),
    UNCERTAIN("Needs Review"),
    LOW("Low Confidence")
}

enum class CoverProvider(val displayName: String) {
    ITUNES("iTunes Search"),
    MUSICBRAINZ_CAA("MusicBrainz + Cover Art Archive")
}

data class CoverSearchCandidate(
    val id: String,
    val title: String,
    val artistName: String,
    val albumName: String,
    val artworkUrl: String,
    val thumbnailUrl: String,
    val sourceUrl: String,
    val provider: CoverProvider,
    val attribution: String,
    val releaseYear: String? = null,
    val confidenceScore: Int = 0,
    val confidence: CoverMatchConfidence = CoverMatchConfidence.UNCERTAIN
)

sealed interface CoverSearchResult {
    data class Success(
        val candidates: List<CoverSearchCandidate>,
        val sourcesChecked: List<String>,
        val warnings: List<String> = emptyList()
    ) : CoverSearchResult

    data class Failure(val message: String, val isOffline: Boolean = false) : CoverSearchResult
}

data class ApprovedCoverUploadResult(
    val finalCoverUrl: String,
    val coverPublicId: String?,
    val sourceUrl: String,
    val provider: String,
    val attribution: String,
    val uploadedToCloudinary: Boolean
)

class SongCoverFinder(
    private val httpClient: OkHttpClient = defaultClient()
) {
    suspend fun searchArtwork(
        title: String,
        primaryArtist: String,
        featuredArtists: List<String> = emptyList(),
        albumName: String = ""
    ): CoverSearchResult = withContext(Dispatchers.IO) {
        val cleanTitle = title.trim()
        val cleanPrimary = primaryArtist.trim()
        val cleanAlbum = albumName.trim()
        if (cleanTitle.isBlank()) {
            return@withContext CoverSearchResult.Failure("Enter a song title before searching for cover artwork.")
        }
        if (cleanPrimary.isBlank() && featuredArtists.isEmpty()) {
            return@withContext CoverSearchResult.Failure("Select at least one artist before searching for cover artwork.")
        }

        val candidates = mutableListOf<CoverSearchCandidate>()
        val sourcesChecked = mutableListOf<String>()
        val warnings = mutableListOf<String>()
        var sawOffline = false

        // 1. iTunes Search API (official album/single artwork, no API key required)
        try {
            sourcesChecked += CoverProvider.ITUNES.displayName
            val query = listOfNotNull(
                cleanTitle,
                cleanPrimary.takeIf { it.isNotBlank() },
                cleanAlbum.takeIf { it.isNotBlank() }
            ).joinToString(" ")
            candidates += searchItunes(query, cleanTitle, cleanPrimary, featuredArtists, cleanAlbum)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: UnknownHostException) {
            sawOffline = true
            warnings += "iTunes Search unreachable (offline)."
        } catch (e: Exception) {
            warnings += "iTunes Search failed: ${e.message ?: "network error"}"
        }

        // 2. MusicBrainz + Cover Art Archive
        try {
            sourcesChecked += CoverProvider.MUSICBRAINZ_CAA.displayName
            candidates += searchMusicBrainzAndCaa(cleanTitle, cleanPrimary, featuredArtists, cleanAlbum)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: UnknownHostException) {
            sawOffline = true
            warnings += "MusicBrainz unreachable (offline)."
        } catch (e: Exception) {
            warnings += "MusicBrainz lookup skipped: ${e.message ?: "unavailable"}"
        }

        val deduped = deduplicateAndRank(candidates)
        if (deduped.isEmpty() && sawOffline && warnings.size >= sourcesChecked.size) {
            return@withContext CoverSearchResult.Failure(
                message = "No internet connection. Connect to the internet and retry Cover Finder.",
                isOffline = true
            )
        }

        CoverSearchResult.Success(
            candidates = deduped,
            sourcesChecked = sourcesChecked,
            warnings = warnings
        )
    }

    private fun searchItunes(
        query: String,
        targetTitle: String,
        primaryArtist: String,
        featuredArtists: List<String>,
        albumName: String
    ): List<CoverSearchCandidate> {
        val encoded = URLEncoder.encode(query, Charsets.UTF_8.name())
        val url = "https://itunes.apple.com/search?term=$encoded&media=music&entity=song&limit=10"
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .build()

        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("HTTP ${response.code}")
            }
            val body = response.body?.string().orEmpty()
            if (body.isBlank()) return emptyList()
            val root = JSONObject(body)
            val results = root.optJSONArray("results") ?: return emptyList()
            val list = mutableListOf<CoverSearchCandidate>()

            for (i in 0 until results.length()) {
                val item = results.optJSONObject(i) ?: continue
                val trackName = item.optString("trackName").trim()
                val artistName = item.optString("artistName").trim()
                val collectionName = item.optString("collectionName").trim()
                val thumb100 = item.optString("artworkUrl100").trim()
                if (thumb100.isBlank() || (!thumb100.startsWith("https://") && !thumb100.startsWith("http://"))) {
                    continue
                }
                val highRes = thumb100
                    .replace("100x100bb", "600x600bb")
                    .replace("http://", "https://")
                val trackViewUrl = item.optString("trackViewUrl").trim().ifBlank { highRes }
                val releaseDate = item.optString("releaseDate").trim().take(4).takeIf { it.length == 4 }

                val score = scoreMatch(
                    targetTitle = targetTitle,
                    primaryArtist = primaryArtist,
                    featuredArtists = featuredArtists,
                    targetAlbum = albumName,
                    candidateTitle = trackName,
                    candidateArtist = artistName,
                    candidateAlbum = collectionName
                )
                list += CoverSearchCandidate(
                    id = "itunes_${item.optLong("trackId", i.toLong())}",
                    title = trackName,
                    artistName = artistName,
                    albumName = collectionName,
                    artworkUrl = highRes,
                    thumbnailUrl = thumb100.replace("http://", "https://"),
                    sourceUrl = trackViewUrl,
                    provider = CoverProvider.ITUNES,
                    attribution = "Artwork via iTunes Search API ($artistName — ${collectionName.ifBlank { trackName }})",
                    releaseYear = releaseDate,
                    confidenceScore = score,
                    confidence = classifyConfidence(score)
                )
            }
            return list
        }
    }

    private fun searchMusicBrainzAndCaa(
        targetTitle: String,
        primaryArtist: String,
        featuredArtists: List<String>,
        targetAlbum: String
    ): List<CoverSearchCandidate> {
        val lucene = buildString {
            append("recording:\"").append(escapeLucene(targetTitle)).append("\"")
            if (primaryArtist.isNotBlank()) {
                append(" AND artist:\"").append(escapeLucene(primaryArtist)).append("\"")
            }
        }
        val encoded = URLEncoder.encode(lucene, Charsets.UTF_8.name())
        val mbUrl = "https://musicbrainz.org/ws/2/recording/?query=$encoded&fmt=json&limit=6"
        val req = Request.Builder()
            .url(mbUrl)
            .header("User-Agent", USER_AGENT)
            .header("Accept", "application/json")
            .build()

        val found = mutableListOf<CoverSearchCandidate>()
        httpClient.newCall(req).execute().use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("HTTP ${response.code}")
            }
            val body = response.body?.string().orEmpty()
            if (body.isBlank()) return emptyList()
            val root = JSONObject(body)
            val recordings = root.optJSONArray("recordings") ?: return emptyList()
            val checkedReleaseIds = mutableSetOf<String>()

            for (i in 0 until recordings.length()) {
                val rec = recordings.optJSONObject(i) ?: continue
                val recTitle = rec.optString("title").trim()
                val credits = rec.optJSONArray("artist-credit")
                val artistNames = buildList {
                    if (credits != null) {
                        for (c in 0 until credits.length()) {
                            val name = credits.optJSONObject(c)?.optString("name")?.trim().orEmpty()
                            if (name.isNotBlank()) add(name)
                        }
                    }
                }
                val combinedArtist = artistNames.joinToString(", ")
                val releases = rec.optJSONArray("releases") ?: continue

                for (r in 0 until minOf(releases.length(), 2)) {
                    val release = releases.optJSONObject(r) ?: continue
                    val releaseId = release.optString("id").trim()
                    if (releaseId.isBlank() || !checkedReleaseIds.add(releaseId)) continue
                    val releaseTitle = release.optString("title").trim()
                    val year = release.optString("date").trim().take(4).takeIf { it.length == 4 }

                    val caaUrl = "https://coverartarchive.org/release/$releaseId/front-500"
                    if (!isImageAvailable(caaUrl)) continue

                    val score = scoreMatch(
                        targetTitle = targetTitle,
                        primaryArtist = primaryArtist,
                        featuredArtists = featuredArtists,
                        targetAlbum = targetAlbum,
                        candidateTitle = recTitle,
                        candidateArtist = combinedArtist,
                        candidateAlbum = releaseTitle
                    )
                    found += CoverSearchCandidate(
                        id = "mb_$releaseId",
                        title = recTitle,
                        artistName = combinedArtist,
                        albumName = releaseTitle,
                        artworkUrl = caaUrl,
                        thumbnailUrl = caaUrl,
                        sourceUrl = "https://musicbrainz.org/release/$releaseId",
                        provider = CoverProvider.MUSICBRAINZ_CAA,
                        attribution = "Artwork via Cover Art Archive / MusicBrainz ($combinedArtist — $releaseTitle)",
                        releaseYear = year,
                        confidenceScore = score,
                        confidence = classifyConfidence(score)
                    )
                    if (found.size >= 4) return found
                }
            }
        }
        return found
    }

    private fun isImageAvailable(url: String): Boolean = runCatching {
        val req = Request.Builder()
            .url(url)
            .head()
            .header("User-Agent", USER_AGENT)
            .build()
        httpClient.newCall(req).execute().use { resp ->
            resp.isSuccessful && (resp.header("Content-Type")?.startsWith("image/", ignoreCase = true) != false)
        }
    }.getOrDefault(false)

    /**
     * Downloads an approved external cover image, validates its format & size, and uploads it
     * through the existing unsigned CloudinaryMediaUploader preset (never exposes secret keys).
     */
    suspend fun approveAndUploadCover(
        context: Context,
        candidate: CoverSearchCandidate,
        trackId: String,
        trackTitle: String,
        cloudinaryUploader: CloudinaryMediaUploader = CloudinaryMediaUploader(context.applicationContext),
        onProgress: (Float) -> Unit = {}
    ): Result<ApprovedCoverUploadResult> = withContext(Dispatchers.IO) {
        val stagingDir = File(context.cacheDir, "cover_finder/$trackId").apply { mkdirs() }
        var tempFile: File? = null
        try {
            val cleanUrl = candidate.artworkUrl.trim()
            if (!cleanUrl.startsWith("https://", ignoreCase = true)) {
                return@withContext Result.failure(IllegalArgumentException("Artwork URL must use HTTPS."))
            }

            val req = Request.Builder()
                .url(cleanUrl)
                .header("User-Agent", USER_AGENT)
                .build()

            val downloaded = httpClient.newCall(req).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext Result.failure(
                        IllegalStateException("Failed to download artwork (HTTP ${response.code}).")
                    )
                }
                val contentType = response.header("Content-Type")?.substringBefore(';')?.trim()?.lowercase().orEmpty()
                val ext = when {
                    contentType.contains("png") || cleanUrl.endsWith(".png", true) -> "png"
                    contentType.contains("webp") || cleanUrl.endsWith(".webp", true) -> "webp"
                    contentType.contains("jpeg") || contentType.contains("jpg") || cleanUrl.endsWith(".jpg", true) || cleanUrl.endsWith(".jpeg", true) -> "jpg"
                    contentType.isBlank() || contentType.startsWith("image/") -> "jpg"
                    else -> return@withContext Result.failure(
                        IllegalArgumentException("Unsupported artwork format: $contentType")
                    )
                }
                val bytes = response.body?.bytes()
                    ?: return@withContext Result.failure(IllegalStateException("Downloaded artwork was empty."))
                if (bytes.isEmpty() || bytes.size > CloudinaryMediaUploader.MAX_COVER_BYTES) {
                    return@withContext Result.failure(IllegalStateException("Artwork file size is invalid or exceeds 10 MB."))
                }
                val dest = File(stagingDir, "cover_${System.currentTimeMillis()}.$ext")
                FileOutputStream(dest).use { it.write(bytes) }
                dest
            }
            tempFile = downloaded

            // Attempt upload through existing Cloudinary configuration.
            val uploadResult = runCatching {
                cloudinaryUploader.uploadCover(
                    uri = Uri.fromFile(downloaded),
                    trackId = trackId,
                    trackTitle = trackTitle,
                    onProgress = onProgress
                )
            }

            if (uploadResult.isSuccess) {
                val uploaded = uploadResult.getOrThrow()
                Result.success(
                    ApprovedCoverUploadResult(
                        finalCoverUrl = uploaded.secureUrl,
                        coverPublicId = uploaded.publicId,
                        sourceUrl = candidate.sourceUrl,
                        provider = candidate.provider.displayName,
                        attribution = candidate.attribution,
                        uploadedToCloudinary = true
                    )
                )
            } else {
                // Keep legitimate HTTPS source URL if Cloudinary is unreachable or offline during review
                Result.success(
                    ApprovedCoverUploadResult(
                        finalCoverUrl = cleanUrl,
                        coverPublicId = null,
                        sourceUrl = candidate.sourceUrl,
                        provider = candidate.provider.displayName,
                        attribution = candidate.attribution,
                        uploadedToCloudinary = false
                    )
                )
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            runCatching { tempFile?.delete() }
            runCatching { stagingDir.deleteRecursively() }
        }
    }

    /**
     * Generates a CSV report of tracks missing cover artwork for admin review/export.
     */
    fun buildMissingArtworkReportCsv(
        rows: List<Triple<String, String, String>> // (songCodeOrId, title, artist)
    ): String {
        val sb = StringBuilder()
        sb.append("song_id,title,artist,cover_status\n")
        for ((id, title, artist) in rows) {
            sb.append('"').append(id.replace("\"", "\"\"")).append("\",")
            sb.append('"').append(title.replace("\"", "\"\"")).append("\",")
            sb.append('"').append(artist.replace("\"", "\"\"")).append("\",")
            sb.append("\"missing_artwork\"\n")
        }
        return sb.toString()
    }

    companion object {
        private const val USER_AGENT = "VishifyUG/3.1 (https://vishify.ug; cover-finder)"

        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .build()

        internal fun normalizeForCompare(raw: String): String = raw
            .lowercase()
            .replace(Regex("""\([^)]*\)|\[[^\]]*]"""), " ")
            .replace(Regex("""\b(feat\.?|ft\.?|official|audio|video|remix|lyrics?)\b"""), " ")
            .replace(Regex("""[^a-z0-9]+"""), " ")
            .trim()

        internal fun scoreMatch(
            targetTitle: String,
            primaryArtist: String,
            featuredArtists: List<String>,
            targetAlbum: String,
            candidateTitle: String,
            candidateArtist: String,
            candidateAlbum: String
        ): Int {
            val tTarget = normalizeForCompare(targetTitle)
            val tCand = normalizeForCompare(candidateTitle)
            val aTarget = normalizeForCompare(primaryArtist)
            val aCand = normalizeForCompare(candidateArtist)
            val albTarget = normalizeForCompare(targetAlbum)
            val albCand = normalizeForCompare(candidateAlbum)

            var score = 0
            // Title matching (up to 50 points)
            if (tTarget.isNotEmpty() && tCand.isNotEmpty()) {
                when {
                    tTarget == tCand -> score += 50
                    tCand.contains(tTarget) || tTarget.contains(tCand) -> score += 36
                    else -> {
                        val tTokens = tTarget.split(" ").filter { it.length > 1 }.toSet()
                        val cTokens = tCand.split(" ").filter { it.length > 1 }.toSet()
                        if (tTokens.isNotEmpty()) {
                            val overlap = tTokens.count { it in cTokens }.toFloat() / tTokens.size.toFloat()
                            score += (overlap * 32f).roundToInt()
                        }
                    }
                }
            }

            // Primary artist matching (up to 38 points)
            if (aTarget.isNotEmpty() && aCand.isNotEmpty()) {
                when {
                    aTarget == aCand -> score += 38
                    aCand.contains(aTarget) || aTarget.contains(aCand) -> score += 28
                    else -> {
                        val aTokens = aTarget.split(" ").filter { it.length > 1 }.toSet()
                        val cTokens = aCand.split(" ").filter { it.length > 1 }.toSet()
                        if (aTokens.isNotEmpty()) {
                            val overlap = aTokens.count { it in cTokens }.toFloat() / aTokens.size.toFloat()
                            score += (overlap * 24f).roundToInt()
                        }
                    }
                }
            }

            // Featured artists bonus (up to 6 points)
            if (featuredArtists.isNotEmpty()) {
                val matchedFeat = featuredArtists.count { feat ->
                    val nf = normalizeForCompare(feat)
                    nf.isNotBlank() && (aCand.contains(nf) || candidateTitle.lowercase().contains(nf))
                }
                if (matchedFeat > 0) score += minOf(6, matchedFeat * 3)
            }

            // Album bonus (up to 10 points)
            if (albTarget.isNotEmpty() && albCand.isNotEmpty()) {
                when {
                    albTarget == albCand -> score += 10
                    albCand.contains(albTarget) || albTarget.contains(albCand) -> score += 6
                }
            }

            return score.coerceIn(0, 100)
        }

        internal fun classifyConfidence(score: Int): CoverMatchConfidence = when {
            score >= 82 -> CoverMatchConfidence.HIGH
            score >= 52 -> CoverMatchConfidence.UNCERTAIN
            else -> CoverMatchConfidence.LOW
        }

        internal fun deduplicateAndRank(candidates: List<CoverSearchCandidate>): List<CoverSearchCandidate> {
            val seenUrls = mutableSetOf<String>()
            val seenMeta = mutableSetOf<String>()
            return candidates
                .sortedByDescending { it.confidenceScore }
                .filter { cand ->
                    val urlKey = cand.artworkUrl.trim().lowercase()
                    val metaKey = "${normalizeForCompare(cand.title)}|${normalizeForCompare(cand.artistName)}|${cand.provider.name}"
                    seenUrls.add(urlKey) && seenMeta.add(metaKey)
                }
        }

        private fun escapeLucene(raw: String): String =
            raw.replace("\\", "\\\\").replace("\"", "\\\"")
    }
}
