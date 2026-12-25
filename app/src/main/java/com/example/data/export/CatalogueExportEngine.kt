package com.example.data.export

import com.example.data.idmanagement.LyricsRecord
import com.example.data.idmanagement.LyricsStatus
import com.example.data.lyrics.LyricsManagementUtils
import com.example.data.model.Artist
import com.example.data.model.Track
import com.example.data.model.TrackStatus
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

data class ExportSheet(
    val name: String,
    val headers: List<String>,
    val rows: List<List<String>>
)

object CatalogueExportEngine {

    const val MANUAL_VERIFICATION_SENTINEL = "NEEDS_MANUAL_VERIFICATION"

    val AI_CONTENT_INSTRUCTIONS: List<String> = listOf(
        "A. Verify the song and artist identity using the permanent song_id and artist_id. Do not alter or invent IDs.",
        "B. Verify song title spelling and artist name formatting against verified public releases; preserve original casing if uncertain.",
        "C. Classify genre conservatively using standard music genres. Mark uncertain classifications clearly.",
        "D. Provide ORIGINAL-LANGUAGE lyrics ONLY. Never translate, paraphrase, or fabricate missing lyrics. If authentic original-language lyrics cannot be verified, return $MANUAL_VERIFICATION_SENTINEL.",
        "E. Create a unique, tasteful album cover-art concept prompt reflecting the song title, mood, and genre. Do NOT assume artist photographs, misleading artist portraits, or copyrighted album artwork reproductions.",
        "F. Return every record linked strictly to its original song_id and artist_id so changes can be reviewed safely in VISHIFY UG. Never drop song_id or artist_id.",
        "G. If any field cannot be reliably verified, set that field's value or verification note to $MANUAL_VERIFICATION_SENTINEL rather than guessing."
    )

    private val yearRegex = Regex("\\b(19|20)\\d{2}\\b")
    private val knownGenres = setOf(
        "afrobeat", "afrobeats", "afropop", "ugandan pop", "dancehall", "hip hop", "hip-hop",
        "rap", "r&b", "rnb", "gospel", "reggae", "kidandali", "kadongo kamu", "lugaflow",
        "amapiano", "pop", "rock", "jazz", "soul", "electronic", "edm", "acoustic",
        "traditional", "folk", "bongo flava", "gengetone", "soukous", "rumba", "instrumental"
    )

    fun currentIsoDate(nowMs: Long = System.currentTimeMillis()): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        fmt.timeZone = TimeZone.getTimeZone("UTC")
        return fmt.format(Date(nowMs))
    }

    fun buildExportFileName(
        category: ExportCategory,
        format: ExportFormat,
        dateIso: String = currentIsoDate()
    ): String = "${category.filePrefix}_${dateIso}.${format.extension}"

    fun resolveArtistCode(track: Track, artistsById: Map<String, Artist>): String {
        track.artistCode?.trim()?.takeIf { it.isNotBlank() }?.let { return it.uppercase() }
        track.artistId?.let { id ->
            artistsById[id]?.artistCode?.trim()?.takeIf { it.isNotBlank() }?.let { return it.uppercase() }
        }
        return ""
    }

    fun resolveArtistName(track: Track, artistsById: Map<String, Artist>): String {
        val stored = track.artistName.trim()
        if (stored.isNotBlank() && !stored.equals("unknown", true) && !stored.equals("unknown artist", true)) return stored
        return track.artistId?.let { artistsById[it]?.name?.trim() }.orEmpty()
    }

    private fun isPlaceholderTitle(title: String): Boolean {
        val value = title.trim()
        return value.isBlank() || value.length < 2 || value.equals("untitled", true) ||
            value.equals("unknown", true) || value.startsWith("track_", true) ||
            value.startsWith("unknown track", true)
    }

    private fun isPlaceholderArtist(name: String): Boolean {
        val value = name.trim()
        return value.isBlank() || value.equals("unknown", true) || value.equals("unknown artist", true)
    }

    fun extractReleaseYear(releaseDate: String?): String {
        if (releaseDate.isNullOrBlank()) return ""
        return yearRegex.find(releaseDate)?.value.orEmpty()
    }

    fun isValidStrictHttpsUrl(raw: String?): Boolean {
        val clean = raw?.trim().orEmpty()
        if (clean.isEmpty()) return false
        if (clean.length > 1000) return false
        if (!clean.startsWith("https://", ignoreCase = true)) return false
        if (clean.any { it.isWhitespace() || it.code < 0x20 || it.code == 0x7F }) return false
        val afterScheme = clean.substring(8)
        val host = afterScheme.substringBefore('/').substringBefore('?').substringBefore('#')
        return host.isNotBlank() && host.contains('.') && !host.startsWith('.') && !host.endsWith('.')
    }

    fun classifyLyricsStatus(
        track: Track,
        lyricsRecord: LyricsRecord?
    ): ExportLyricsStatus {
        if (track.instrumental) return ExportLyricsStatus.AVAILABLE
        val content = lyricsRecord?.content?.takeIf { it.isNotBlank() } ?: track.lyrics?.trim().orEmpty()
        if (content.isBlank()) return ExportLyricsStatus.MISSING

        if (lyricsRecord != null && lyricsRecord.parsedStatus == LyricsStatus.NEEDS_REVIEW) {
            return ExportLyricsStatus.NEEDS_REVIEW
        }

        val validation = LyricsManagementUtils.validateLyrics(content, lyricsRecord?.format)
        if (!validation.isValid) {
            return if (content.length < 40) ExportLyricsStatus.INCOMPLETE else ExportLyricsStatus.NEEDS_REVIEW
        }
        // Heuristic: short single-stanza lyric blocks are flagged as incomplete for review.
        val nonEmptyLines = content.lines().count { it.isNotBlank() }
        if (content.length < 60 || nonEmptyLines < 3) {
            return ExportLyricsStatus.INCOMPLETE
        }
        return ExportLyricsStatus.AVAILABLE
    }

    fun classifyCoverStatus(
        track: Track,
        mediaAuditResults: Map<String, String> = emptyMap()
    ): ExportCoverStatus {
        val coverUrl = track.coverUrl?.trim().orEmpty()
        if (coverUrl.isEmpty()) return ExportCoverStatus.MISSING
        if (!isValidStrictHttpsUrl(coverUrl)) return ExportCoverStatus.INVALID_URL

        val auditNote = mediaAuditResults[track.id].orEmpty().lowercase(Locale.US)
        if (auditNote.contains("cover") &&
            (auditNote.contains("error") ||
                auditNote.contains("404") ||
                auditNote.contains("broken") ||
                auditNote.contains("failed") ||
                auditNote.contains("invalid") ||
                auditNote.contains("unreachable") ||
                auditNote.contains("timeout") ||
                auditNote.contains("http 4") ||
                auditNote.contains("http 5"))
        ) {
            return ExportCoverStatus.BROKEN_URL
        }
        return ExportCoverStatus.AVAILABLE
    }

    fun buildCoverGenerationPrompt(track: Track, artist: Artist?): String {
        val title = track.title.trim().ifBlank { "Untitled Track" }
        val artistName = track.artistName.trim().ifBlank { artist?.name?.trim().orEmpty() }
        val genre = track.genre.trim().ifBlank { artist?.primaryGenre?.trim().orEmpty() }.ifBlank { "contemporary" }
        val year = extractReleaseYear(track.releaseDate)
        val moodHint = when {
            track.instrumental -> "atmospheric instrumental texture, clean minimal focal point"
            genre.contains("gospel", true) -> "uplifting golden light, serene horizon, reverent modern aesthetic"
            genre.contains("afro", true) || genre.contains("kidandali", true) -> "vibrant warm sunset palette, rhythmic geometric patterns, contemporary East African editorial feel"
            genre.contains("hip", true) || genre.contains("rap", true) || genre.contains("lugaflow", true) -> "bold urban contrast, moody neon-amber lighting, sleek modern graphic design"
            genre.contains("reggae", true) || genre.contains("dancehall", true) -> "deep emerald and warm amber lighting, dynamic wave motifs, energetic modern style"
            genre.contains("r&b", true) || genre.contains("soul", true) -> "soft midnight gradients, intimate warm lighting, velvety minimal aesthetic"
            else -> "rich modern lighting, cohesive abstract visual storytelling, crisp editorial composition"
        }
        val contextParts = buildList {
            add("original square album cover artwork (1:1, 3000x3000)")
            add("inspired by the $genre track \"$title\"" + if (artistName.isNotBlank()) " by $artistName" else "")
            if (track.album.isNotBlank()) add("from the release \"${track.album.trim()}\"")
            if (year.isNotBlank()) add("($year era feel)")
        }
        return "${contextParts.joinToString(" ")}. Visual direction: $moodHint. " +
            "Use abstract typography-free imagery, symbolic objects, or atmospheric scenery only. " +
            "No artist portrait or photograph assumed, no watermark, no copyrighted logos or reproduced album covers, no embedded text."
    }

    fun buildMissingLyricsRows(
        tracks: List<Track>,
        artistsById: Map<String, Artist>,
        lyricsBySongDocId: Map<String, LyricsRecord>,
        filter: ExportFilter = ExportFilter(),
        selectedTrackIds: Set<String> = emptySet(),
        scope: ExportScope = ExportScope.ALL_IN_CATEGORY
    ): List<MissingLyricsExportRow> {
        val eligible = tracks.mapNotNull { track ->
            if (track.instrumental) return@mapNotNull null
            val rec = lyricsBySongDocId[track.id]
            val status = classifyLyricsStatus(track, rec)
            val include = when (status) {
                ExportLyricsStatus.MISSING -> true
                ExportLyricsStatus.INCOMPLETE, ExportLyricsStatus.NEEDS_REVIEW -> filter.includeIncompleteLyrics
                ExportLyricsStatus.AVAILABLE -> false
            }
            if (!include) return@mapNotNull null

            val artist = track.artistId?.let { artistsById[it] }
            val resolvedArtistName = resolveArtistName(track, artistsById)
            val missing = buildList {
                if (status == ExportLyricsStatus.MISSING) add("lyrics")
                if (status == ExportLyricsStatus.INCOMPLETE) add("complete_lyrics")
                if (status == ExportLyricsStatus.NEEDS_REVIEW) add("verified_lyrics")
                if (rec?.language.isNullOrBlank()) add("lyrics_language")
                if (track.songCode.isNullOrBlank()) add("song_id")
                if (resolveArtistCode(track, artistsById).isBlank()) add("artist_id")
            }
            val notes = buildList {
                add("Original-language lyrics only")
                if (track.parsedStatus == TrackStatus.APPROVED && track.publicAccess) add("Published track")
                if (rec?.validationNotes?.isNotBlank() == true) add(rec.validationNotes)
                if (track.songCode.isNullOrBlank()) add("Needs legacy SNG ID migration")
            }.joinToString(" | ")

            MissingLyricsExportRow(
                trackDocId = track.id,
                songId = track.songCode?.trim()?.uppercase().orEmpty(),
                artistId = resolveArtistCode(track, artistsById),
                artistName = resolvedArtistName,
                songTitle = track.title.trim(),
                currentGenre = track.genre.trim(),
                audioUrl = track.audioUrl.trim(),
                coverUrl = track.coverUrl?.trim().orEmpty(),
                lyrics = (rec?.content?.takeIf { it.isNotBlank() } ?: track.lyrics.orEmpty()).trim(),
                lyricsLanguage = rec?.language?.trim().orEmpty(),
                albumName = track.album.trim(),
                releaseYear = extractReleaseYear(track.releaseDate),
                missingFields = missing,
                adminNotes = notes,
                lyricsStatus = status
            )
        }

        return applyScopeAndFilter(
            items = eligible,
            scope = scope,
            selectedTrackIds = selectedTrackIds,
            trackIdOf = { it.trackDocId },
            matchesFilter = { row ->
                matchesCommonFilter(
                    artistName = row.artistName,
                    songTitle = row.songTitle,
                    songId = row.songId,
                    genre = row.currentGenre,
                    language = row.lyricsLanguage,
                    releaseYear = row.releaseYear,
                    filter = filter
                )
            }
        )
    }

    fun buildMissingCoverRows(
        tracks: List<Track>,
        artistsById: Map<String, Artist>,
        mediaAuditResults: Map<String, String> = emptyMap(),
        filter: ExportFilter = ExportFilter(),
        selectedTrackIds: Set<String> = emptySet(),
        scope: ExportScope = ExportScope.ALL_IN_CATEGORY
    ): List<MissingCoverExportRow> {
        val eligible = tracks.mapNotNull { track ->
            val coverStatus = classifyCoverStatus(track, mediaAuditResults)
            val include = when (coverStatus) {
                ExportCoverStatus.MISSING -> filter.includeMissingCovers
                ExportCoverStatus.BROKEN_URL -> filter.includeBrokenCovers
                ExportCoverStatus.INVALID_URL -> filter.includeInvalidCovers
                ExportCoverStatus.AVAILABLE -> false
            }
            if (!include) return@mapNotNull null

            val artist = track.artistId?.let { artistsById[it] }
            val missing = buildList {
                when (coverStatus) {
                    ExportCoverStatus.MISSING -> add("cover_url")
                    ExportCoverStatus.BROKEN_URL -> add("working_cover_url")
                    ExportCoverStatus.INVALID_URL -> add("valid_https_cover_url")
                    ExportCoverStatus.AVAILABLE -> Unit
                }
                if (track.songCode.isNullOrBlank()) add("song_id")
                if (resolveArtistCode(track, artistsById).isBlank()) add("artist_id")
            }
            val auditMsg = mediaAuditResults[track.id]?.takeIf { it.isNotBlank() }
            val notes = buildList {
                when (coverStatus) {
                    ExportCoverStatus.MISSING -> add("No cover artwork attached")
                    ExportCoverStatus.BROKEN_URL -> add("Broken cover URL detected")
                    ExportCoverStatus.INVALID_URL -> add("Invalid non-HTTPS or malformed cover URL")
                    ExportCoverStatus.AVAILABLE -> Unit
                }
                if (auditMsg != null) add(auditMsg.take(120))
            }.joinToString(" | ")

            MissingCoverExportRow(
                trackDocId = track.id,
                songId = track.songCode?.trim()?.uppercase().orEmpty(),
                artistId = resolveArtistCode(track, artistsById),
                artistName = track.artistName.trim().ifBlank { artist?.name.orEmpty() },
                songTitle = track.title.trim(),
                genre = track.genre.trim(),
                albumName = track.album.trim(),
                releaseYear = extractReleaseYear(track.releaseDate),
                audioUrl = track.audioUrl.trim(),
                currentCoverUrl = track.coverUrl?.trim().orEmpty(),
                coverStatus = coverStatus,
                missingFields = missing,
                coverGenerationPrompt = buildCoverGenerationPrompt(track, artist),
                adminNotes = notes
            )
        }

        return applyScopeAndFilter(
            items = eligible,
            scope = scope,
            selectedTrackIds = selectedTrackIds,
            trackIdOf = { it.trackDocId },
            matchesFilter = { row ->
                matchesCommonFilter(
                    artistName = row.artistName,
                    songTitle = row.songTitle,
                    songId = row.songId,
                    genre = row.genre,
                    language = "",
                    releaseYear = row.releaseYear,
                    filter = filter
                )
            }
        )
    }

    fun buildCatalogueAuditRows(
        tracks: List<Track>,
        artistsById: Map<String, Artist>,
        lyricsBySongDocId: Map<String, LyricsRecord>,
        mediaAuditResults: Map<String, String> = emptyMap(),
        availableGenreNames: Set<String> = emptySet(),
        filter: ExportFilter = ExportFilter(),
        selectedTrackIds: Set<String> = emptySet(),
        scope: ExportScope = ExportScope.ALL_IN_CATEGORY
    ): List<CatalogueAuditExportRow> {
        val eligible = tracks.mapNotNull { track ->
            val artist = track.artistId?.let { artistsById[it] }
            val lyricsRec = lyricsBySongDocId[track.id]
            val lyricsStatus = classifyLyricsStatus(track, lyricsRec)
            val coverStatus = classifyCoverStatus(track, mediaAuditResults)
            val missing = mutableListOf<String>()
            val notes = mutableListOf<String>()

            val resolvedArtistName = resolveArtistName(track, artistsById)
            if (isPlaceholderArtist(resolvedArtistName)) missing.add("artist_name")
            if (track.artistId.isNullOrBlank() || artist == null) missing.add("artist_record_link")
            if (isPlaceholderTitle(track.title)) missing.add("song_title")
            val cleanGenre = track.genre.trim()
            val genreCatalogue = availableGenreNames.map { it.trim().lowercase(Locale.US) }.filter { it.isNotBlank() }.toSet()
            if (cleanGenre.isBlank()) {
                missing.add("genre")
            } else if (genreCatalogue.isNotEmpty() && cleanGenre.lowercase(Locale.US) !in genreCatalogue) {
                missing.add("uncertain_genre")
                notes.add("Genre '$cleanGenre' is not in the active Firebase genre catalogue; verify classification")
            } else if (genreCatalogue.isEmpty() && cleanGenre.lowercase(Locale.US) !in knownGenres) {
                missing.add("uncertain_genre")
                notes.add("Genre '$cleanGenre' is not in the fallback genre list; verify classification")
            }
            val year = extractReleaseYear(track.releaseDate)
            if (year.isBlank()) {
                missing.add("release_year")
            }
            if (track.album.isBlank()) {
                missing.add("album_name")
            }
            if (!isValidStrictHttpsUrl(track.audioUrl)) {
                missing.add("audio_url")
                notes.add("Audio URL missing or invalid HTTPS")
            }
            if (coverStatus != ExportCoverStatus.AVAILABLE) {
                missing.add("cover_url")
                notes.add("Cover status: ${coverStatus.value}")
            }
            if (!track.instrumental && lyricsStatus != ExportLyricsStatus.AVAILABLE) {
                missing.add("lyrics")
                notes.add("Lyrics status: ${lyricsStatus.value}")
            }
            if (track.songCode.isNullOrBlank()) {
                missing.add("song_id")
            }
            if (resolveArtistCode(track, artistsById).isBlank()) {
                missing.add("artist_id")
            }

            if (missing.isEmpty()) return@mapNotNull null

            val criticalMissing = missing.count {
                it in setOf("artist_name", "artist_record_link", "song_title", "audio_url", "song_id", "artist_id")
            }
            val confidence = when {
                criticalMissing >= 2 || missing.contains("audio_url") -> MetadataConfidence.NEEDS_MANUAL_VERIFICATION
                criticalMissing == 1 || missing.size >= 5 -> MetadataConfidence.LOW
                missing.size >= 3 -> MetadataConfidence.MEDIUM
                else -> MetadataConfidence.HIGH
            }
            if (track.parsedStatus == TrackStatus.APPROVED && track.publicAccess) {
                notes.add("Approved metadata protected — do not overwrite without review")
            }

            CatalogueAuditExportRow(
                trackDocId = track.id,
                songId = track.songCode?.trim()?.uppercase().orEmpty(),
                artistId = resolveArtistCode(track, artistsById),
                artistName = resolvedArtistName,
                songTitle = track.title.trim(),
                currentGenre = cleanGenre,
                albumName = track.album.trim(),
                releaseYear = year,
                audioUrl = track.audioUrl.trim(),
                coverUrl = track.coverUrl?.trim().orEmpty(),
                lyricsStatus = lyricsStatus,
                coverStatus = coverStatus,
                metadataConfidence = confidence,
                missingFields = missing,
                adminNotes = notes.joinToString(" | ")
            )
        }

        return applyScopeAndFilter(
            items = eligible,
            scope = scope,
            selectedTrackIds = selectedTrackIds,
            trackIdOf = { it.trackDocId },
            matchesFilter = { row ->
                matchesCommonFilter(
                    artistName = row.artistName,
                    songTitle = row.songTitle,
                    songId = row.songId,
                    genre = row.currentGenre,
                    language = lyricsBySongDocId[row.trackDocId]?.language.orEmpty(),
                    releaseYear = row.releaseYear,
                    filter = filter
                )
            }
        )
    }

    fun buildChatGptPrepRecords(
        tracks: List<Track>,
        artistsById: Map<String, Artist>,
        lyricsBySongDocId: Map<String, LyricsRecord>,
        mediaAuditResults: Map<String, String> = emptyMap(),
        availableGenreNames: Set<String> = emptySet(),
        filter: ExportFilter = ExportFilter(),
        selectedTrackIds: Set<String> = emptySet(),
        scope: ExportScope = ExportScope.ALL_IN_CATEGORY
    ): List<ChatGptPrepRecord> {
        val eligible = tracks.mapNotNull { track ->
            val artist = track.artistId?.let { artistsById[it] }
            val lyricsRec = lyricsBySongDocId[track.id]
            val lyricsStatus = classifyLyricsStatus(track, lyricsRec)
            val coverStatus = classifyCoverStatus(track, mediaAuditResults)
            val missing = mutableListOf<String>()
            val actions = mutableListOf<String>()

            if (!track.instrumental && lyricsStatus != ExportLyricsStatus.AVAILABLE) {
                missing.add("lyrics")
                actions.add("FIND_ORIGINAL_LANGUAGE_LYRICS")
            }
            if (coverStatus != ExportCoverStatus.AVAILABLE) {
                missing.add("cover_url")
                actions.add("GENERATE_UNIQUE_COVER_PROMPT")
            }
            val resolvedArtistName = resolveArtistName(track, artistsById)
            val genreCatalogue = availableGenreNames.map { it.trim().lowercase(Locale.US) }.filter { it.isNotBlank() }.toSet()
            val genreKnown = if (genreCatalogue.isNotEmpty()) {
                track.genre.trim().lowercase(Locale.US) in genreCatalogue
            } else {
                track.genre.trim().lowercase(Locale.US) in knownGenres
            }
            if (track.genre.isBlank() || !genreKnown) {
                missing.add("genre")
                actions.add("VERIFY_GENRE_CLASSIFICATION")
            }
            if (!isValidStrictHttpsUrl(track.audioUrl)) {
                missing.add("audio_url")
                actions.add("VERIFY_AUDIO_SOURCE")
            }
            if (track.songCode.isNullOrBlank()) {
                missing.add("song_id")
                actions.add("REVIEW_PERMANENT_SONG_ID")
            }
            if (resolveArtistCode(track, artistsById).isBlank()) {
                missing.add("artist_id")
                actions.add("REVIEW_PERMANENT_ARTIST_ID")
            }
            if (track.artistId.isNullOrBlank() || artist == null) {
                missing.add("artist_record_link")
                actions.add("LINK_TO_EXISTING_ARTIST_RECORD")
            }
            if (isPlaceholderArtist(resolvedArtistName)) {
                missing.add("artist_name")
                actions.add("VERIFY_ARTIST_IDENTITY")
            }
            if (isPlaceholderTitle(track.title)) {
                missing.add("song_title")
                actions.add("VERIFY_SONG_TITLE")
            }
            if (extractReleaseYear(track.releaseDate).isBlank()) {
                missing.add("release_year")
                actions.add("VERIFY_RELEASE_YEAR")
            }
            if (track.album.isBlank()) {
                missing.add("album_name")
                actions.add("VERIFY_ALBUM_NAME")
            }
            if (isPlaceholderArtist(resolvedArtistName) || isPlaceholderTitle(track.title)) {
                missing.add("identity_metadata")
                actions.add("VERIFY_TITLE_AND_ARTIST")
            }

            // Include all selected tracks when scope is SELECTED, otherwise tracks needing prep.
            if (scope != ExportScope.SELECTED && missing.isEmpty()) return@mapNotNull null

            val effectiveActions = if (actions.isEmpty()) listOf("VERIFY_METADATA_ONLY") else actions
            track.id to ChatGptPrepRecord(
                songId = track.songCode?.trim()?.uppercase().orEmpty(),
                artistId = resolveArtistCode(track, artistsById),
                artistName = resolvedArtistName,
                songTitle = track.title.trim(),
                currentGenre = track.genre.trim(),
                albumName = track.album.trim(),
                releaseYear = extractReleaseYear(track.releaseDate),
                audioUrl = track.audioUrl.trim(),
                coverUrl = track.coverUrl?.trim().orEmpty(),
                lyrics = (lyricsRec?.content?.takeIf { it.isNotBlank() } ?: track.lyrics.orEmpty()).trim(),
                lyricsLanguage = lyricsRec?.language?.trim().orEmpty(),
                missingFields = missing,
                requestedActions = effectiveActions,
                coverGenerationPrompt = buildCoverGenerationPrompt(track, artist),
                adminNotes = if (track.parsedStatus == TrackStatus.APPROVED && track.publicAccess) {
                    "Approved record — return suggestions linked to song_id & artist_id; never guess missing data ($MANUAL_VERIFICATION_SENTINEL)."
                } else {
                    "Return suggestions linked to song_id & artist_id; use $MANUAL_VERIFICATION_SENTINEL when uncertain."
                } + if (track.songCode.isNullOrBlank() || resolveArtistCode(track, artistsById).isBlank()) {
                    " Permanent IDs are missing: do not invent them; this record cannot be safely reimported until an administrator assigns/repairs IDs."
                } else ""
            )
        }

        return applyScopeAndFilter(
            items = eligible,
            scope = scope,
            selectedTrackIds = selectedTrackIds,
            trackIdOf = { it.first },
            matchesFilter = { (_, rec) ->
                matchesCommonFilter(
                    artistName = rec.artistName,
                    songTitle = rec.songTitle,
                    songId = rec.songId,
                    genre = rec.currentGenre,
                    language = rec.lyricsLanguage,
                    releaseYear = rec.releaseYear,
                    filter = filter
                )
            }
        ).map { it.second }
    }

    fun exportMissingLyrics(
        rows: List<MissingLyricsExportRow>,
        format: ExportFormat,
        scope: ExportScope,
        exportDate: String = currentIsoDate()
    ): ExportPackageResult {
        val fileName = buildExportFileName(ExportCategory.MISSING_LYRICS, format, exportDate)
        val headers = listOf(
            "song_id", "artist_id", "artist_name", "song_title", "current_genre",
            "audio_url", "cover_url", "lyrics", "lyrics_language", "album_name",
            "release_year", "missing_fields", "admin_notes", "lyrics_status"
        )
        val dataRows = rows.map {
            listOf(
                it.songId, it.artistId, it.artistName, it.songTitle, it.currentGenre,
                it.audioUrl, it.coverUrl, it.lyrics, it.lyricsLanguage, it.albumName,
                it.releaseYear, it.missingFields.joinToString("; "), it.adminNotes, it.lyricsStatus.value
            )
        }
        val bytes = when (format) {
            ExportFormat.XLSX -> buildXlsxBytes(
                listOf(
                    ExportSheet("Missing Lyrics", headers, dataRows),
                    buildMetadataSheet(ExportCategory.MISSING_LYRICS, exportDate, rows.size)
                )
            )
            ExportFormat.CSV -> buildCsvBytes(headers, dataRows)
            ExportFormat.JSON -> buildStructuredJsonBytes(
                category = ExportCategory.MISSING_LYRICS,
                exportDate = exportDate,
                records = rows.map {
                    linkedMapOf<String, Any?>(
                        "song_id" to it.songId,
                        "artist_id" to it.artistId,
                        "artist_name" to it.artistName,
                        "song_title" to it.songTitle,
                        "current_genre" to it.currentGenre,
                        "audio_url" to it.audioUrl,
                        "cover_url" to it.coverUrl,
                        "lyrics" to it.lyrics,
                        "lyrics_language" to it.lyricsLanguage,
                        "album_name" to it.albumName,
                        "release_year" to it.releaseYear,
                        "missing_fields" to it.missingFields,
                        "admin_notes" to it.adminNotes,
                        "lyrics_status" to it.lyricsStatus.value
                    )
                }
            )
        }
        return ExportPackageResult(
            category = ExportCategory.MISSING_LYRICS,
            format = format,
            scope = scope,
            fileName = fileName,
            exportDate = exportDate,
            recordCount = rows.size,
            bytes = bytes,
            summaryNote = "${rows.size} lyrics record(s) exported as ${format.extension.uppercase()}"
        )
    }

    fun exportMissingCovers(
        rows: List<MissingCoverExportRow>,
        format: ExportFormat,
        scope: ExportScope,
        exportDate: String = currentIsoDate()
    ): ExportPackageResult {
        val fileName = buildExportFileName(ExportCategory.MISSING_COVERS, format, exportDate)
        val headers = listOf(
            "song_id", "artist_id", "artist_name", "song_title", "genre",
            "album_name", "release_year", "audio_url", "current_cover_url",
            "cover_status", "missing_fields", "cover_generation_prompt", "admin_notes"
        )
        val dataRows = rows.map {
            listOf(
                it.songId, it.artistId, it.artistName, it.songTitle, it.genre,
                it.albumName, it.releaseYear, it.audioUrl, it.currentCoverUrl,
                it.coverStatus.value, it.missingFields.joinToString("; "),
                it.coverGenerationPrompt, it.adminNotes
            )
        }
        val bytes = when (format) {
            ExportFormat.XLSX -> buildXlsxBytes(
                listOf(
                    ExportSheet("Missing Covers", headers, dataRows),
                    buildMetadataSheet(ExportCategory.MISSING_COVERS, exportDate, rows.size)
                )
            )
            ExportFormat.CSV -> buildCsvBytes(headers, dataRows)
            ExportFormat.JSON -> buildStructuredJsonBytes(
                category = ExportCategory.MISSING_COVERS,
                exportDate = exportDate,
                records = rows.map {
                    linkedMapOf<String, Any?>(
                        "song_id" to it.songId,
                        "artist_id" to it.artistId,
                        "artist_name" to it.artistName,
                        "song_title" to it.songTitle,
                        "genre" to it.genre,
                        "album_name" to it.albumName,
                        "release_year" to it.releaseYear,
                        "audio_url" to it.audioUrl,
                        "current_cover_url" to it.currentCoverUrl,
                        "cover_status" to it.coverStatus.value,
                        "missing_fields" to it.missingFields,
                        "cover_generation_prompt" to it.coverGenerationPrompt,
                        "admin_notes" to it.adminNotes
                    )
                }
            )
        }
        return ExportPackageResult(
            category = ExportCategory.MISSING_COVERS,
            format = format,
            scope = scope,
            fileName = fileName,
            exportDate = exportDate,
            recordCount = rows.size,
            bytes = bytes,
            summaryNote = "${rows.size} cover record(s) exported as ${format.extension.uppercase()}"
        )
    }

    fun exportCatalogueAudit(
        rows: List<CatalogueAuditExportRow>,
        format: ExportFormat,
        scope: ExportScope,
        exportDate: String = currentIsoDate()
    ): ExportPackageResult {
        val fileName = buildExportFileName(ExportCategory.CATALOGUE_AUDIT, format, exportDate)
        val headers = listOf(
            "song_id", "artist_id", "artist_name", "song_title", "current_genre",
            "album_name", "release_year", "audio_url", "cover_url", "lyrics_status",
            "cover_status", "metadata_confidence", "missing_fields", "admin_notes"
        )
        val dataRows = rows.map {
            listOf(
                it.songId, it.artistId, it.artistName, it.songTitle, it.currentGenre,
                it.albumName, it.releaseYear, it.audioUrl, it.coverUrl, it.lyricsStatus.value,
                it.coverStatus.value, it.metadataConfidence.value,
                it.missingFields.joinToString("; "), it.adminNotes
            )
        }
        val bytes = when (format) {
            ExportFormat.XLSX -> buildXlsxBytes(
                listOf(
                    ExportSheet("Catalogue Audit", headers, dataRows),
                    buildMetadataSheet(ExportCategory.CATALOGUE_AUDIT, exportDate, rows.size)
                )
            )
            ExportFormat.CSV -> buildCsvBytes(headers, dataRows)
            ExportFormat.JSON -> buildStructuredJsonBytes(
                category = ExportCategory.CATALOGUE_AUDIT,
                exportDate = exportDate,
                records = rows.map {
                    linkedMapOf<String, Any?>(
                        "song_id" to it.songId,
                        "artist_id" to it.artistId,
                        "artist_name" to it.artistName,
                        "song_title" to it.songTitle,
                        "current_genre" to it.currentGenre,
                        "album_name" to it.albumName,
                        "release_year" to it.releaseYear,
                        "audio_url" to it.audioUrl,
                        "cover_url" to it.coverUrl,
                        "lyrics_status" to it.lyricsStatus.value,
                        "cover_status" to it.coverStatus.value,
                        "metadata_confidence" to it.metadataConfidence.value,
                        "missing_fields" to it.missingFields,
                        "admin_notes" to it.adminNotes
                    )
                }
            )
        }
        return ExportPackageResult(
            category = ExportCategory.CATALOGUE_AUDIT,
            format = format,
            scope = scope,
            fileName = fileName,
            exportDate = exportDate,
            recordCount = rows.size,
            bytes = bytes,
            summaryNote = "${rows.size} audit record(s) exported as ${format.extension.uppercase()}"
        )
    }

    fun exportChatGptPrep(
        records: List<ChatGptPrepRecord>,
        format: ExportFormat,
        scope: ExportScope,
        exportDate: String = currentIsoDate()
    ): ExportPackageResult {
        val fileName = buildExportFileName(ExportCategory.CHATGPT_READY, format, exportDate)
        val headers = listOf(
            "song_id", "artist_id", "artist_name", "song_title", "current_genre",
            "album_name", "release_year", "audio_url", "cover_url", "lyrics",
            "lyrics_language", "missing_fields", "requested_actions",
            "cover_generation_prompt", "admin_notes"
        )
        val dataRows = records.map {
            listOf(
                it.songId, it.artistId, it.artistName, it.songTitle, it.currentGenre,
                it.albumName, it.releaseYear, it.audioUrl, it.coverUrl, it.lyrics,
                it.lyricsLanguage, it.missingFields.joinToString("; "),
                it.requestedActions.joinToString("; "), it.coverGenerationPrompt, it.adminNotes
            )
        }
        val bytes = when (format) {
            ExportFormat.XLSX -> buildXlsxBytes(
                listOf(
                    ExportSheet("ChatGPT Prep", headers, dataRows),
                    buildMetadataSheet(ExportCategory.CHATGPT_READY, exportDate, records.size)
                )
            )
            ExportFormat.CSV -> buildCsvBytes(headers, dataRows)
            ExportFormat.JSON -> buildStructuredJsonBytes(
                category = ExportCategory.CHATGPT_READY,
                exportDate = exportDate,
                records = records.map {
                    linkedMapOf<String, Any?>(
                        "song_id" to it.songId,
                        "artist_id" to it.artistId,
                        "artist_name" to it.artistName,
                        "song_title" to it.songTitle,
                        "current_genre" to it.currentGenre,
                        "album_name" to it.albumName,
                        "release_year" to it.releaseYear,
                        "audio_url" to it.audioUrl,
                        "cover_url" to it.coverUrl,
                        "lyrics" to it.lyrics,
                        "lyrics_language" to it.lyricsLanguage,
                        "missing_fields" to it.missingFields,
                        "requested_actions" to it.requestedActions,
                        "cover_generation_prompt" to it.coverGenerationPrompt,
                        "admin_notes" to it.adminNotes
                    )
                }
            )
        }
        return ExportPackageResult(
            category = ExportCategory.CHATGPT_READY,
            format = format,
            scope = scope,
            fileName = fileName,
            exportDate = exportDate,
            recordCount = records.size,
            bytes = bytes,
            summaryNote = "${records.size} ChatGPT-ready record(s) exported as ${format.extension.uppercase()}"
        )
    }

    private fun buildMetadataSheet(
        category: ExportCategory,
        exportDate: String,
        recordCount: Int
    ): ExportSheet = ExportSheet(
        name = "Export Info & AI Rules",
        headers = listOf("Field", "Value"),
        rows = listOf(
            listOf("platform", "VISHIFY UG"),
            listOf("export_category", category.code),
            listOf("export_date", exportDate),
            listOf("record_count", recordCount.toString()),
            listOf("manual_verification_sentinel", MANUAL_VERIFICATION_SENTINEL),
            listOf("id_preservation_rule", "Never change or remove song_id or artist_id."),
            listOf("lyrics_policy", "Original-language lyrics only. Never fabricate or translate.")
        ) + AI_CONTENT_INSTRUCTIONS.mapIndexed { idx, rule ->
            listOf("ai_instruction_${idx + 1}", rule)
        }
    )

    private fun <T> applyScopeAndFilter(
        items: List<T>,
        scope: ExportScope,
        selectedTrackIds: Set<String>,
        trackIdOf: (T) -> String,
        matchesFilter: (T) -> Boolean
    ): List<T> = when (scope) {
        ExportScope.SELECTED -> items.filter { trackIdOf(it) in selectedTrackIds }
        ExportScope.FILTERED -> items.filter(matchesFilter)
        ExportScope.ALL_IN_CATEGORY -> items
    }

    private fun matchesCommonFilter(
        artistName: String,
        songTitle: String,
        songId: String,
        genre: String,
        language: String,
        releaseYear: String,
        filter: ExportFilter
    ): Boolean {
        if (filter.artistQuery.isNotBlank() && !artistName.contains(filter.artistQuery.trim(), ignoreCase = true)) {
            return false
        }
        if (filter.genre.isNotBlank() && !genre.equals(filter.genre.trim(), ignoreCase = true)) {
            return false
        }
        if (filter.language.isNotBlank() && !language.equals(filter.language.trim(), ignoreCase = true)) {
            return false
        }
        if (filter.releaseYear.isNotBlank() && releaseYear != filter.releaseYear.trim()) {
            return false
        }
        val q = filter.searchQuery.trim()
        if (q.isNotEmpty()) {
            val hit = songTitle.contains(q, true) ||
                artistName.contains(q, true) ||
                songId.contains(q, true) ||
                genre.contains(q, true)
            if (!hit) return false
        }
        return true
    }

    /**
     * Formula-injection safe RFC 4180 CSV serialization (UTF-8).
     * Never mutates permanent IDs or valid HTTPS URLs.
     */
    fun buildCsvBytes(headers: List<String>, rows: List<List<String>>): ByteArray {
        val out = ByteArrayOutputStream()
        writeCsv(headers, rows, out)
        return out.toByteArray()
    }

    fun writeCsv(headers: List<String>, rows: List<List<String>>, outputStream: OutputStream) {
        val writer = outputStream.bufferedWriter(Charsets.UTF_8)
        // UTF-8 BOM improves Excel compatibility for Luganda / diacritic lyrics.
        writer.write("\uFEFF")
        writer.write(headers.joinToString(",") { escapeCsvCell(it, sanitizeFormula = false) })
        writer.write("\r\n")
        for (row in rows) {
            writer.write(row.joinToString(",") { escapeCsvCell(it, sanitizeFormula = true) })
            writer.write("\r\n")
        }
        writer.flush()
    }

    internal fun escapeCsvCell(raw: String, sanitizeFormula: Boolean): String {
        val safe = if (sanitizeFormula && needsFormulaNeutralization(raw)) {
            "'$raw"
        } else {
            raw
        }
        val escaped = safe.replace("\"", "\"\"")
        return "\"$escaped\""
    }

    private fun needsFormulaNeutralization(value: String): Boolean {
        if (value.isEmpty()) return false
        val first = value[0]
        return first == '=' || first == '+' || first == '-' || first == '@' || first == '\t' || first == '\r'
    }

    /**
     * Standards-compliant pure-Kotlin OOXML (.xlsx) writer using inline strings (`t="inlineStr"`)
     * so there are zero external dependencies (works on Android API 24+ and JVM tests).
     */
    fun buildXlsxBytes(sheets: List<ExportSheet>): ByteArray {
        val out = ByteArrayOutputStream()
        writeXlsx(sheets, out)
        return out.toByteArray()
    }

    fun writeXlsx(sheets: List<ExportSheet>, outputStream: OutputStream) {
        require(sheets.isNotEmpty()) { "At least one worksheet is required for XLSX export." }
        ZipOutputStream(outputStream).use { zip ->
            writeZipEntry(zip, "[Content_Types].xml", buildContentTypesXml(sheets.size))
            writeZipEntry(zip, "_rels/.rels", ROOT_RELS_XML)
            writeZipEntry(zip, "xl/workbook.xml", buildWorkbookXml(sheets))
            writeZipEntry(zip, "xl/_rels/workbook.xml.rels", buildWorkbookRelsXml(sheets.size))
            writeZipEntry(zip, "xl/styles.xml", MINIMAL_STYLES_XML)
            sheets.forEachIndexed { index, sheet ->
                writeZipEntry(zip, "xl/worksheets/sheet${index + 1}.xml", buildWorksheetXml(sheet))
            }
        }
    }

    private fun writeZipEntry(zip: ZipOutputStream, path: String, content: String) {
        zip.putNextEntry(ZipEntry(path))
        zip.write(content.toByteArray(Charsets.UTF_8))
        zip.closeEntry()
    }

    private fun buildContentTypesXml(sheetCount: Int): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">""")
        append("""<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>""")
        append("""<Default Extension="xml" ContentType="application/xml"/>""")
        append("""<Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>""")
        append("""<Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>""")
        for (i in 1..sheetCount) {
            append("""<Override PartName="/xl/worksheets/sheet$i.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>""")
        }
        append("</Types>")
    }

    private fun buildWorkbookXml(sheets: List<ExportSheet>): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">""")
        append("<sheets>")
        sheets.forEachIndexed { idx, sheet ->
            val safeName = sanitizeSheetName(sheet.name, idx + 1)
            append("""<sheet name="${escapeXml(safeName)}" sheetId="${idx + 1}" r:id="rId${idx + 1}"/>""")
        }
        append("</sheets></workbook>")
    }

    private fun buildWorkbookRelsXml(sheetCount: Int): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""")
        for (i in 1..sheetCount) {
            append("""<Relationship Id="rId$i" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet$i.xml"/>""")
        }
        append("""<Relationship Id="rId${sheetCount + 1}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>""")
        append("</Relationships>")
    }

    private fun buildWorksheetXml(sheet: ExportSheet): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData>""")
        var rowIndex = 1
        append(buildXmlRow(rowIndex++, sheet.headers, styleIndex = 1, sanitizeFormula = false))
        for (row in sheet.rows) {
            append(buildXmlRow(rowIndex++, row, styleIndex = 0, sanitizeFormula = true))
        }
        append("</sheetData></worksheet>")
    }

    private fun buildXmlRow(
        rowNumber: Int,
        cells: List<String>,
        styleIndex: Int,
        sanitizeFormula: Boolean
    ): String = buildString {
        append("""<row r="$rowNumber">""")
        cells.forEachIndexed { colIdx, raw ->
            val colRef = "${columnLetters(colIdx)}$rowNumber"
            val capped = raw.take(32_000)
            val safe = if (sanitizeFormula && needsFormulaNeutralization(capped)) "'$capped" else capped
            val preservedSpace = if (safe.startsWith(" ") || safe.endsWith(" ") || safe.contains('\n')) {
                """ xml:space="preserve""""
            } else {
                ""
            }
            append("""<c r="$colRef" s="$styleIndex" t="inlineStr"><is><t$preservedSpace>${escapeXml(safe)}</t></is></c>""")
        }
        append("</row>")
    }

    private fun sanitizeSheetName(raw: String, fallbackIndex: Int): String {
        val cleaned = raw.replace(Regex("[\\\\/*?:\\[\\]]"), " ").trim().take(31)
        return cleaned.ifBlank { "Sheet$fallbackIndex" }
    }

    internal fun columnLetters(zeroBasedIndex: Int): String {
        var idx = zeroBasedIndex
        val sb = StringBuilder()
        while (idx >= 0) {
            sb.append(('A' + (idx % 26)))
            idx = (idx / 26) - 1
        }
        return sb.reverse().toString()
    }

    internal fun escapeXml(raw: String): String = buildString(raw.length + 16) {
        for (ch in raw) {
            when (ch) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&apos;")
                '\n', '\r', '\t' -> append(ch)
                else -> if (ch.code >= 0x20) append(ch)
            }
        }
    }

    /**
     * Structured JSON envelope containing metadata, explicit AI instructions (A–G),
     * and the actual database records (never mock/illustrative records or admin PII).
     */
    fun buildStructuredJsonBytes(
        category: ExportCategory,
        exportDate: String,
        records: List<Map<String, Any?>>
    ): ByteArray {
        val envelope = linkedMapOf<String, Any?>(
            "platform" to "VISHIFY UG",
            "export_category" to category.code,
            "export_date" to exportDate,
            "record_count" to records.size,
            "manual_verification_sentinel" to MANUAL_VERIFICATION_SENTINEL,
            "ai_instructions" to AI_CONTENT_INSTRUCTIONS,
            "records" to records
        )
        return toJsonString(envelope, indent = 0).toByteArray(Charsets.UTF_8)
    }

    internal fun toJsonString(value: Any?, indent: Int): String {
        val pad = "  ".repeat(indent)
        val childPad = "  ".repeat(indent + 1)
        return when (value) {
            null -> "null"
            is Boolean, is Number -> value.toString()
            is String -> quoteJsonString(value)
            is List<*> -> {
                if (value.isEmpty()) "[]"
                else buildString {
                    append("[\n")
                    value.forEachIndexed { idx, item ->
                        append(childPad)
                        append(toJsonString(item, indent + 1))
                        if (idx < value.lastIndex) append(",")
                        append("\n")
                    }
                    append(pad).append("]")
                }
            }
            is Map<*, *> -> {
                if (value.isEmpty()) "{}"
                else buildString {
                    append("{\n")
                    val entries = value.entries.toList()
                    entries.forEachIndexed { idx, (k, v) ->
                        append(childPad)
                        append(quoteJsonString(k.toString()))
                        append(": ")
                        append(toJsonString(v, indent + 1))
                        if (idx < entries.lastIndex) append(",")
                        append("\n")
                    }
                    append(pad).append("}")
                }
            }
            else -> quoteJsonString(value.toString())
        }
    }

    private fun quoteJsonString(raw: String): String = buildString(raw.length + 2) {
        append('"')
        for (ch in raw) {
            when (ch) {
                '"' -> append("\\\"")
                '\\' -> append("\\\\")
                '\b' -> append("\\b")
                '\u000C' -> append("\\f")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> if (ch.code < 0x20) {
                    append(String.format(Locale.US, "\\u%04x", ch.code))
                } else {
                    append(ch)
                }
            }
        }
        append('"')
    }

    private const val ROOT_RELS_XML =
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
            """<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""" +
            """<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>""" +
            """</Relationships>"""

    private const val MINIMAL_STYLES_XML =
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
            """<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">""" +
            """<fonts count="2"><font><sz val="11"/><name val="Calibri"/></font><font><b/><sz val="11"/><name val="Calibri"/></font></fonts>""" +
            """<fills count="2"><fill><patternFill patternType="none"/></fill><fill><patternFill patternType="solid"><fgColor rgb="FFD9F7EE"/></patternFill></fill></fills>""" +
            """<borders count="1"><border><left/><right/><top/><bottom/><diagonal/></border></borders>""" +
            """<cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>""" +
            """<cellXfs count="2">""" +
            """<xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0" applyAlignment="1"><alignment wrapText="1" vertical="top"/></xf>""" +
            """<xf numFmtId="0" fontId="1" fillId="1" borderId="0" xfId="0" applyFont="1" applyFill="1" applyAlignment="1"><alignment wrapText="1" vertical="center"/></xf>""" +
            """</cellXfs>""" +
            """</styleSheet>"""
}
