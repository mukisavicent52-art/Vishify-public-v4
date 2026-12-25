package com.example.data.bulkimport

import com.example.data.model.Artist
import com.example.data.model.Track

object BulkCsvParser {

    const val SONGS_CSV_TEMPLATE =
        "song_id,title,primary_artist,featured_artists,collaborating_artists,album,genre,cover_artwork_url,audio_https_url,lyrics_lrc,release_date,published,downloadable,featured,trending,instrumental,public_access\n" +
            "\"\",\"Example Song Title\",\"Example Primary Artist\",\"Example Feat Artist\",\"\",\"Single\",\"Afrobeat\",\"https://res.cloudinary.com/example/image/upload/cover.jpg\",\"https://res.cloudinary.com/example/video/upload/song.mp3\",\"[00:00.00] Sample lyric line\",\"2026-01-15\",true,true,false,false,false,true\n"

    const val ARTISTS_CSV_TEMPLATE =
        "artist_id,name,primary_genre,artist_photo_url,biography,country,published,verified,popular\n" +
            "\"\",\"Example Artist Name\",\"Afrobeat\",\"https://res.cloudinary.com/example/image/upload/artist.jpg\",\"Short artist biography\",\"Uganda\",true,false,false\n"

    val songTemplateColumns = listOf(
        "song_id",
        "title",
        "primary_artist",
        "featured_artists",
        "collaborating_artists",
        "album",
        "genre",
        "cover_artwork_url",
        "audio_https_url",
        "lyrics_lrc",
        "release_date",
        "published",
        "downloadable",
        "featured",
        "trending",
        "instrumental",
        "public_access"
    )

    val artistTemplateColumns = listOf(
        "artist_id",
        "name",
        "primary_genre",
        "artist_photo_url",
        "biography",
        "country",
        "published",
        "verified",
        "popular"
    )

    fun parseSongsCsv(
        csvContent: String,
        stagedAudioFiles: List<StagedAudioFile>,
        existingTracks: List<Track>,
        defaultGenre: String,
        defaultPublished: Boolean,
        defaultDownloadable: Boolean,
        existingArtists: List<Artist> = emptyList(),
        defaultArtist: String = "",
        defaultArtistOverride: Artist? = null
    ): Result<List<BulkSongRow>> {
        val records = parseCsvRecords(csvContent)
        if (records.isEmpty()) {
            return Result.failure(IllegalArgumentException("The selected songs CSV file is empty."))
        }
        val headerMap = buildHeaderMap(records.first())
        val hasTitleCol = headerMap.containsKey("title") || headerMap.containsKey("songtitle")
        val hasArtistCol = headerMap.containsKey("artist") ||
            headerMap.containsKey("artistname") ||
            headerMap.containsKey("primaryartist")
        if (!hasTitleCol) {
            return Result.failure(
                IllegalArgumentException("Songs CSV must include at least a 'title' column.")
            )
        }
        if (!hasArtistCol && stagedAudioFiles.isEmpty() && defaultArtist.isBlank() && defaultArtistOverride == null) {
            return Result.failure(
                IllegalArgumentException("Songs CSV must include an 'artist' or 'primary_artist' column or provide a batch default artist.")
            )
        }

        val audioByNormalizedName = stagedAudioFiles.associateBy { normalizeFileName(it.displayName) }
        val existingByKey = existingTracks.associateBy {
            normalizeSongKey(it.title, it.artistName)
        }
        val existingByCode = existingTracks
            .filter { !it.songCode.isNullOrBlank() }
            .associateBy { it.songCode!!.trim().uppercase() }

        val dataRows = records.drop(1)
        val parsed = mutableListOf<BulkSongRow>()
        val seenInSheet = mutableSetOf<String>()
        val seenCodesInSheet = mutableSetOf<String>()

        dataRows.forEachIndexed { idx, cols ->
            if (cols.all { it.isBlank() }) return@forEachIndexed
            val rowNum = idx + 2

            fun col(vararg aliases: String): String = lookup(cols, headerMap, *aliases).trim()

            val rawSongId = col("songid", "songcode", "sngid").uppercase().takeIf { it.isNotBlank() }
            val rawTitle = col("title", "songtitle")
            val rawPrimaryArtist = col("primaryartist", "artist", "artistname")
            val rawFeaturedArtists = col("featuredartists", "featured", "feat")
            val rawCollabArtists = col("collaboratingartists", "collaborators", "collabartists")
            val rawArtistIds = col("artistids", "artistid", "primaryartistid")
            val rawArtist = rawPrimaryArtist
            val album = col("album")
            val genre = col("genre").ifBlank { defaultGenre.trim().ifBlank { "Afrobeat" } }
            val coverUrl = col("coverartworkurl", "coverurl", "artworkurl", "cover")
                .takeIf { it.isNotBlank() }
            val rawAudioRef = col("audiohttpsurl", "audiourl", "audiofile", "filename", "audio")
            val lyrics = col("lyricslrc", "lyrics").takeIf { it.isNotBlank() }
            val releaseDate = col("releasedate", "release").takeIf { it.isNotBlank() }

            val publishedRaw = col("published", "status")
            val published = when {
                publishedRaw.isBlank() -> defaultPublished
                publishedRaw.equals("draft", true) ||
                    publishedRaw.equals("unpublished", true) ||
                    publishedRaw.equals("private", true) ||
                    publishedRaw.equals("pending", true) -> false
                publishedRaw.equals("approved", true) ||
                    publishedRaw.equals("published", true) -> true
                else -> parseBoolean(publishedRaw, defaultPublished)
            }
            val publicAccessRaw = col("publicaccess", "public")
            val publicAccess = if (publicAccessRaw.isBlank()) published else parseBoolean(publicAccessRaw, published)
            val downloadable = parseBoolean(col("downloadable"), defaultDownloadable)
            val featuredColRaw = col("featured")
            val featured = if (headerMap.containsKey("featuredartists")) {
                parseBoolean(col("isfeatured"), false)
            } else {
                parseBoolean(featuredColRaw, false)
            }
            val trending = parseBoolean(col("trending"), false)
            val instrumental = parseBoolean(col("instrumental"), false)

            val matchedAudio = when {
                rawAudioRef.startsWith("https://", ignoreCase = true) -> null
                rawAudioRef.isNotBlank() -> findMatchingAudio(rawAudioRef, audioByNormalizedName)
                else -> null
            }
            val resolvedAudioUrl = if (rawAudioRef.startsWith("https://", ignoreCase = true)) rawAudioRef else ""

            // Fallback to smart filename matching when embedded/CSV artist or title is blank.
            val fallbackParsed = if (rawArtist.isBlank() || rawTitle.isBlank()) {
                val nameSource = matchedAudio?.displayName ?: rawAudioRef.substringAfterLast('/').substringAfterLast('\\')
                if (nameSource.isNotBlank()) {
                    BulkFilenameParser.parseAudioFilename(
                        fileName = nameSource,
                        existingArtists = existingArtists,
                        defaultArtist = defaultArtist,
                        defaultArtistOverride = defaultArtistOverride
                    )
                } else null
            } else null

            val title = rawTitle.ifBlank { fallbackParsed?.title.orEmpty() }
            val primaryArtistText = rawArtist.ifBlank {
                fallbackParsed?.artistName
                    ?: defaultArtistOverride?.name?.trim()
                    ?: defaultArtist.trim()
            }

            // Resolve existing artists only (never auto-create artists during bulk import)
            val resolvedArtistObj = if (rawArtistIds.isNotBlank()) {
                val firstId = com.example.data.model.TrackArtistFormatter.parseCsvArtistList(rawArtistIds).firstOrNull().orEmpty()
                existingArtists.firstOrNull {
                    it.id.equals(firstId, ignoreCase = true) ||
                        it.artistCode.orEmpty().equals(firstId, ignoreCase = true)
                }
            } else {
                null
            } ?: if (rawArtist.isNotBlank()) {
                BulkFilenameParser.resolveUniqueArtistByNormalizedName(rawArtist, existingArtists)
            } else {
                fallbackParsed?.matchedArtistId?.let { id -> existingArtists.firstOrNull { it.id == id } }
                    ?: BulkFilenameParser.resolveUniqueArtistByNormalizedName(primaryArtistText, existingArtists)
            }

            val credits = mutableListOf<com.example.data.model.TrackArtistCredit>()
            val unmatched = mutableListOf<String>()
            if (resolvedArtistObj != null) {
                credits += com.example.data.model.TrackArtistCredit(
                    artistId = resolvedArtistObj.id,
                    artistName = resolvedArtistObj.name,
                    artistRole = com.example.data.model.ArtistRole.PRIMARY.value,
                    displayOrder = 0,
                    artistCode = resolvedArtistObj.artistCode
                )
            } else if (primaryArtistText.isNotBlank() && existingArtists.isNotEmpty() && (rawFeaturedArtists.isNotBlank() || rawCollabArtists.isNotBlank())) {
                unmatched += "$primaryArtistText (primary)"
            }

            val featuredTokens = if (headerMap.containsKey("featuredartists") || headerMap.containsKey("feat")) {
                com.example.data.model.TrackArtistFormatter.parseCsvArtistList(rawFeaturedArtists)
            } else emptyList()
            val collabTokens = com.example.data.model.TrackArtistFormatter.parseCsvArtistList(rawCollabArtists)

            fun resolveExtraRole(tokens: List<String>, role: com.example.data.model.ArtistRole) {
                tokens.forEach { token ->
                    val found = existingArtists.firstOrNull {
                        it.id.equals(token, ignoreCase = true) ||
                            it.artistCode.orEmpty().equals(token, ignoreCase = true)
                    } ?: BulkFilenameParser.resolveUniqueArtistByNormalizedName(token, existingArtists)
                    if (found != null) {
                        if (credits.none { it.artistId == found.id }) {
                            credits += com.example.data.model.TrackArtistCredit(
                                artistId = found.id,
                                artistName = found.name,
                                artistRole = role.value,
                                displayOrder = credits.size,
                                artistCode = found.artistCode
                            )
                        }
                    } else if (existingArtists.isNotEmpty()) {
                        unmatched += "$token (${role.label})"
                    }
                }
            }
            resolveExtraRole(collabTokens, com.example.data.model.ArtistRole.COLLABORATOR)
            resolveExtraRole(featuredTokens, com.example.data.model.ArtistRole.FEATURED)

            val normalizedCredits = com.example.data.model.TrackArtistFormatter.normalizeCredits(credits)
            val artist = if (normalizedCredits.isNotEmpty()) {
                com.example.data.model.TrackArtistFormatter.formatDisplayNames(normalizedCredits, primaryArtistText)
            } else {
                primaryArtistText
            }

            val matchConfidence = when {
                unmatched.isNotEmpty() -> ArtistMatchConfidence.LOW
                rawArtist.isNotBlank() -> ArtistMatchConfidence.HIGH
                fallbackParsed != null -> fallbackParsed.confidence
                artist.isNotBlank() -> ArtistMatchConfidence.MEDIUM
                else -> ArtistMatchConfidence.NONE
            }
            val matchSource = when {
                rawArtist.isNotBlank() -> ArtistMatchSource.CSV_COLUMN
                fallbackParsed != null -> fallbackParsed.matchSource
                artist.isNotBlank() -> ArtistMatchSource.BATCH_DEFAULT
                else -> ArtistMatchSource.NONE
            }
            val rowNeedsReview = unmatched.isNotEmpty() || (rawArtist.isBlank() && (fallbackParsed?.needsReview == true || artist.isBlank()))
            val combinedNote = buildList {
                fallbackParsed?.note?.takeIf { it.isNotBlank() }?.let(::add)
                if (unmatched.isNotEmpty()) {
                    add("Unmatched artist(s) not in database: ${unmatched.joinToString(", ")}. Assign existing artists manually.")
                }
            }.joinToString(" ").takeIf { it.isNotBlank() }

            val validationError = validateSongRow(
                title = title,
                artist = artist,
                album = album,
                genre = genre,
                coverUrl = coverUrl,
                audioUrl = resolvedAudioUrl,
                rawAudioRef = rawAudioRef,
                matchedAudio = matchedAudio,
                lyrics = lyrics,
                releaseDate = releaseDate
            )

            val key = normalizeSongKey(title, artist)
            val matchedByCode = rawSongId?.let { existingByCode[it] }
            val matchedByKey = if (key.isNotBlank()) existingByKey[key] else null
            val existingMatch = matchedByCode ?: matchedByKey
            val duplicateCodeInSheet = rawSongId != null && !seenCodesInSheet.add(rawSongId)
            val duplicateKeyInSheet = key.isNotBlank() && !seenInSheet.add(key)
            val isDuplicate = existingMatch != null || duplicateCodeInSheet || duplicateKeyInSheet

            parsed.add(
                BulkSongRow(
                    rowNumber = rowNum,
                    title = title,
                    artist = artist,
                    album = album,
                    genre = genre,
                    coverArtworkUrl = coverUrl,
                    audioHttpsUrl = resolvedAudioUrl,
                    matchedAudioUri = matchedAudio?.uri,
                    matchedAudioName = matchedAudio?.displayName,
                    lyricsLrc = lyrics,
                    releaseDate = releaseDate,
                    published = published,
                    downloadable = downloadable,
                    featured = featured,
                    trending = trending,
                    instrumental = instrumental,
                    publicAccess = publicAccess && published,
                    validationError = validationError,
                    isDuplicate = isDuplicate,
                    sourceLabel = if (matchedAudio != null) "CSV + Audio" else "CSV",
                    songId = rawSongId ?: existingMatch?.songCode,
                    existingTrackId = existingMatch?.id,
                    matchedArtistId = resolvedArtistObj?.id ?: fallbackParsed?.matchedArtistId,
                    matchedArtistCode = resolvedArtistObj?.artistCode ?: fallbackParsed?.matchedArtistCode,
                    artistMatchConfidence = matchConfidence,
                    artistMatchSource = matchSource,
                    needsReview = rowNeedsReview,
                    approved = !rowNeedsReview,
                    matchNote = combinedNote,
                    candidateArtists = fallbackParsed?.candidateArtists.orEmpty(),
                    removedSuffixes = fallbackParsed?.removedSuffixes.orEmpty(),
                    primaryArtistId = resolvedArtistObj?.id ?: fallbackParsed?.matchedArtistId,
                    artistCredits = normalizedCredits,
                    featuredArtistsRaw = rawFeaturedArtists,
                    collaboratingArtistsRaw = rawCollabArtists,
                    unmatchedArtists = unmatched,
                    coverApproved = !coverUrl.isNullOrBlank()
                )
            )
        }

        if (parsed.isEmpty()) {
            return Result.failure(IllegalArgumentException("No song data rows were found under the CSV header."))
        }
        return Result.success(parsed)
    }

    fun buildRowsFromAudioFiles(
        stagedAudioFiles: List<StagedAudioFile>,
        existingTracks: List<Track>,
        defaultArtist: String,
        defaultGenre: String,
        defaultAlbum: String,
        defaultPublished: Boolean,
        defaultDownloadable: Boolean,
        existingArtists: List<Artist> = emptyList(),
        defaultArtistOverride: Artist? = null
    ): List<BulkSongRow> {
        val existingKeys = existingTracks.mapTo(mutableSetOf()) {
            normalizeSongKey(it.title, it.artistName)
        }
        val seenKeys = mutableSetOf<String>()
        val cleanDefaultArtist = defaultArtist.trim()
        val cleanGenre = defaultGenre.trim().ifBlank { "Afrobeat" }
        val cleanAlbum = defaultAlbum.trim()

        return stagedAudioFiles.mapIndexed { idx, file ->
            val parsed = BulkFilenameParser.parseAudioFilename(
                fileName = file.displayName,
                existingArtists = existingArtists,
                defaultArtist = cleanDefaultArtist,
                defaultArtistOverride = defaultArtistOverride
            )
            val title = parsed.title
            val artist = parsed.artistName
            val validationError = when {
                title.isBlank() -> "Missing song title."
                title.length > 120 -> "Title exceeds 120 characters."
                artist.isBlank() -> "Select an artist or set a batch default artist."
                artist.length > 100 -> "Artist exceeds 100 characters."
                cleanGenre.length > 60 -> "Genre exceeds 60 characters."
                else -> null
            }
            val key = normalizeSongKey(title, artist)
            val isDuplicate = key.isNotBlank() && (key in existingKeys || !seenKeys.add(key))
            val sourceLabel = when (parsed.matchSource) {
                ArtistMatchSource.ARTIST_CODE -> "ID Match"
                ArtistMatchSource.CATALOGUE_EXACT_PREFIX -> "Catalogue Match"
                ArtistMatchSource.CATALOGUE_ALIAS -> "Alias Match"
                ArtistMatchSource.SEPARATOR_PATTERN -> "Filename"
                ArtistMatchSource.BATCH_DEFAULT -> "Batch Default"
                ArtistMatchSource.ADMIN_SELECTED -> "Admin Selected"
                else -> "Audio file"
            }

            BulkSongRow(
                rowNumber = idx + 1,
                title = title,
                artist = artist,
                album = cleanAlbum,
                genre = cleanGenre,
                matchedAudioUri = file.uri,
                matchedAudioName = file.displayName,
                published = defaultPublished,
                downloadable = defaultDownloadable,
                publicAccess = defaultPublished,
                validationError = validationError,
                isDuplicate = isDuplicate,
                sourceLabel = sourceLabel,
                matchedArtistId = parsed.matchedArtistId,
                matchedArtistCode = parsed.matchedArtistCode,
                artistMatchConfidence = parsed.confidence,
                artistMatchSource = parsed.matchSource,
                needsReview = parsed.needsReview,
                approved = !parsed.needsReview && validationError == null,
                matchNote = parsed.note,
                candidateArtists = parsed.candidateArtists,
                removedSuffixes = parsed.removedSuffixes
            )
        }
    }

    fun parseArtistsCsv(
        csvContent: String,
        existingArtists: List<Artist>,
        defaultGenre: String,
        defaultPublished: Boolean
    ): Result<List<BulkArtistRow>> {
        val records = parseCsvRecords(csvContent)
        if (records.isEmpty()) {
            return Result.failure(IllegalArgumentException("The selected artists CSV file is empty."))
        }
        val headerMap = buildHeaderMap(records.first())
        if (!headerMap.containsKey("name") && !headerMap.containsKey("artistname")) {
            return Result.failure(
                IllegalArgumentException("Artists CSV must include at least a 'name' column.")
            )
        }

        val existingByName = existingArtists.associateBy { normalizeName(it.name) }
        val existingByCode = existingArtists
            .filter { !it.artistCode.isNullOrBlank() }
            .associateBy { it.artistCode!!.trim().uppercase() }
        val seenInSheet = mutableSetOf<String>()
        val seenCodesInSheet = mutableSetOf<String>()
        val parsed = mutableListOf<BulkArtistRow>()

        records.drop(1).forEachIndexed { idx, cols ->
            if (cols.all { it.isBlank() }) return@forEachIndexed
            val rowNum = idx + 2

            fun col(vararg aliases: String): String = lookup(cols, headerMap, *aliases).trim()

            val rawArtistId = col("artistid", "artistcode", "artid").uppercase().takeIf { it.isNotBlank() }
            val name = col("name", "artistname", "artist")
            val primaryGenre = col("primarygenre", "genre").ifBlank { defaultGenre.trim().ifBlank { "Afrobeat" } }
            val photoUrl = col("artistphotourl", "imageurl", "photourl", "avatarurl", "photo")
                .takeIf { it.isNotBlank() }
            val biography = col("biography", "bio")
            val country = col("country").takeIf { it.isNotBlank() }
            val published = parseBoolean(col("published"), defaultPublished)
            val verified = parseBoolean(col("verified"), false)
            val popular = parseBoolean(col("popular", "trending"), false)

            val validationError = when {
                name.isBlank() -> "Artist name is required."
                name.length > 100 -> "Artist name exceeds 100 characters."
                primaryGenre.length > 60 -> "Primary genre exceeds 60 characters."
                biography.length > 2000 -> "Biography exceeds 2,000 characters."
                photoUrl != null && !photoUrl.startsWith("https://", ignoreCase = true) ->
                    "Artist photo URL must start with https://."
                photoUrl != null && photoUrl.length > 600 ->
                    "Artist photo URL exceeds 600 characters."
                country != null && country.length > 80 ->
                    "Country exceeds 80 characters."
                else -> null
            }

            val norm = normalizeName(name)
            val existingMatch = rawArtistId?.let { existingByCode[it] } ?: existingByName[norm]
            val duplicateCodeInSheet = rawArtistId != null && !seenCodesInSheet.add(rawArtistId)
            val duplicateInsideSheet = norm.isNotBlank() && !seenInSheet.add(norm)
            val finalError = validationError ?: when {
                duplicateCodeInSheet -> "Duplicate artist_id '$rawArtistId' appears earlier in this CSV."
                duplicateInsideSheet -> "Duplicate artist name appears earlier in this CSV."
                else -> null
            }

            parsed.add(
                BulkArtistRow(
                    rowNumber = rowNum,
                    name = name,
                    primaryGenre = primaryGenre,
                    artistPhotoUrl = photoUrl,
                    biography = biography,
                    country = country,
                    published = published,
                    verified = verified,
                    popular = popular,
                    existingArtistId = existingMatch?.id,
                    validationError = finalError,
                    artistId = rawArtistId,
                    existingArtistCode = existingMatch?.artistCode
                )
            )
        }

        if (parsed.isEmpty()) {
            return Result.failure(IllegalArgumentException("No artist data rows were found under the CSV header."))
        }
        return Result.success(parsed)
    }

    /**
     * RFC 4180 CSV parser supporting UTF-8 BOM, CRLF/LF, quoted fields, escaped quotes (""),
     * commas inside quotes, and multi-line fields (such as lyrics or artist biographies).
     */
    internal fun parseCsvRecords(rawInput: String): List<List<String>> {
        val text = rawInput.removePrefix("\uFEFF")
        if (text.isBlank()) return emptyList()

        val rows = mutableListOf<List<String>>()
        var currentRow = mutableListOf<String>()
        val field = StringBuilder()
        var inQuotes = false
        var i = 0

        while (i < text.length) {
            val ch = text[i]
            if (inQuotes) {
                if (ch == '"') {
                    if (i + 1 < text.length && text[i + 1] == '"') {
                        field.append('"')
                        i += 2
                        continue
                    } else {
                        inQuotes = false
                        i++
                        continue
                    }
                } else {
                    field.append(ch)
                    i++
                    continue
                }
            }

            when (ch) {
                '"' -> {
                    if (field.isEmpty()) {
                        inQuotes = true
                    } else {
                        field.append(ch)
                    }
                    i++
                }
                ',' -> {
                    currentRow.add(field.toString())
                    field.clear()
                    i++
                }
                '\r' -> {
                    currentRow.add(field.toString())
                    field.clear()
                    rows.add(currentRow)
                    currentRow = mutableListOf()
                    i += if (i + 1 < text.length && text[i + 1] == '\n') 2 else 1
                }
                '\n' -> {
                    currentRow.add(field.toString())
                    field.clear()
                    rows.add(currentRow)
                    currentRow = mutableListOf()
                    i++
                }
                else -> {
                    field.append(ch)
                    i++
                }
            }
        }

        if (field.isNotEmpty() || currentRow.isNotEmpty()) {
            currentRow.add(field.toString())
            rows.add(currentRow)
        }
        return rows
    }

    private fun validateSongRow(
        title: String,
        artist: String,
        album: String,
        genre: String,
        coverUrl: String?,
        audioUrl: String,
        rawAudioRef: String,
        matchedAudio: StagedAudioFile?,
        lyrics: String?,
        releaseDate: String?
    ): String? {
        return when {
            title.isBlank() -> "Title is required."
            title.length > 120 -> "Title exceeds 120 characters."
            artist.isBlank() -> "Artist is required."
            artist.length > 100 -> "Artist exceeds 100 characters."
            album.length > 120 -> "Album exceeds 120 characters."
            genre.isBlank() -> "Genre is required."
            genre.length > 60 -> "Genre exceeds 60 characters."
            releaseDate != null && releaseDate.length > 40 -> "Release date exceeds 40 characters."
            lyrics != null && lyrics.length > 20_000 -> "Lyrics exceed 20,000 characters."
            coverUrl != null && !coverUrl.startsWith("https://", ignoreCase = true) ->
                "Cover artwork URL must start with https://."
            coverUrl != null && coverUrl.length > 800 -> "Cover artwork URL exceeds 800 characters."
            audioUrl.length > 1000 -> "Audio HTTPS URL exceeds 1,000 characters."
            matchedAudio == null && audioUrl.isBlank() -> {
                if (rawAudioRef.isNotBlank()) {
                    "No staged audio file matched '$rawAudioRef', and it is not an https:// URL."
                } else {
                    "Provide an audio_https_url or stage a matching audio file."
                }
            }
            else -> null
        }
    }

    private fun findMatchingAudio(
        reference: String,
        byNormalizedName: Map<String, StagedAudioFile>
    ): StagedAudioFile? {
        val clean = normalizeFileName(reference)
        byNormalizedName[clean]?.let { return it }
        val baseOnly = normalizeFileName(reference.substringAfterLast('/').substringAfterLast('\\'))
        byNormalizedName[baseOnly]?.let { return it }
        val withoutExt = baseOnly.substringBeforeLast('.', baseOnly)
        return byNormalizedName.entries.firstOrNull { (key, _) ->
            key.substringBeforeLast('.', key) == withoutExt
        }?.value
    }

    private fun buildHeaderMap(headerRow: List<String>): Map<String, Int> {
        val map = mutableMapOf<String, Int>()
        headerRow.forEachIndexed { index, raw ->
            val key = normalizeHeader(raw)
            if (key.isNotEmpty() && key !in map) {
                map[key] = index
            }
        }
        return map
    }

    private fun lookup(row: List<String>, headerMap: Map<String, Int>, vararg aliases: String): String {
        for (alias in aliases) {
            val idx = headerMap[alias]
            if (idx != null && idx in row.indices) {
                return row[idx]
            }
        }
        return ""
    }

    private fun normalizeHeader(raw: String): String =
        raw.trim().lowercase().replace(Regex("[^a-z0-9]"), "")

    private fun normalizeFileName(raw: String): String =
        raw.trim().lowercase().substringAfterLast('/').substringAfterLast('\\')

    private fun normalizeName(raw: String): String =
        raw.trim().lowercase().replace(Regex("\\s+"), " ")

    internal fun normalizeSongKey(title: String, artist: String): String {
        val t = normalizeName(title)
        val a = normalizeName(artist)
        return if (t.isBlank() && a.isBlank()) "" else "$t|$a"
    }

    fun parseBoolean(raw: String, defaultValue: Boolean): Boolean {
        return when (raw.trim().lowercase()) {
            "" -> defaultValue
            "true", "1", "yes", "y", "on", "enabled" -> true
            "false", "0", "no", "n", "off", "disabled" -> false
            else -> defaultValue
        }
    }
}
