package com.example.data.lyrics

import com.example.data.bulkimport.BulkCsvParser
import com.example.data.idmanagement.CatalogueAuditRow
import com.example.data.idmanagement.IdConflictReport
import com.example.data.idmanagement.IdEntityType
import com.example.data.idmanagement.LyricsRecord
import com.example.data.idmanagement.LyricsStatus
import com.example.data.model.Artist
import com.example.data.model.Track
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.InputStream
import java.io.StringReader
import java.util.zip.ZipInputStream

data class LyricsImportCandidate(
    val key: String,
    val sourceLabel: String,
    val rawSongId: String? = null,
    val rawTitle: String? = null,
    val rawArtist: String? = null,
    val content: String = "",
    val detectedFormat: String = "plain",
    val language: String? = null,
    val source: String? = null,
    val rightsStatus: String? = null,
    val matchedTrack: Track? = null,
    val validationError: String? = null,
    val hasExistingLyrics: Boolean = false,
    val isAmbiguous: Boolean = false
) {
    val isValidAndMatched: Boolean
        get() = matchedTrack != null && validationError == null && !isAmbiguous
}

data class LyricsValidationResult(
    val isValid: Boolean,
    val detectedFormat: String,
    val status: LyricsStatus,
    val message: String?
)

object LyricsManagementUtils {

    private val lrcTimestampRegex = Regex("\\[\\d{1,2}:\\d{2}(?:[.:]\\d{1,3})?]")
    private val songCodeRegex = Regex("\\bSNG\\d{3,}\\b", RegexOption.IGNORE_CASE)

    const val LYRICS_CSV_TEMPLATE =
        "song_id,title,artist,format,lyrics\n" +
            "\"SNG001\",\"Example Song\",\"Example Artist\",\"lrc\",\"[00:00.00] First synchronized line\n[00:05.50] Second synchronized line\"\n"

    fun detectFormat(content: String): String =
        if (lrcTimestampRegex.containsMatchIn(content)) "lrc" else "plain"

    fun validateLyrics(content: String, declaredFormat: String? = null): LyricsValidationResult {
        val clean = content.trim()
        if (clean.isEmpty()) {
            return LyricsValidationResult(false, "plain", LyricsStatus.MISSING, "Lyrics content is empty.")
        }
        if (clean.length > 20_000) {
            return LyricsValidationResult(false, detectFormat(clean), LyricsStatus.NEEDS_REVIEW, "Lyrics exceed 20,000 characters.")
        }
        val detected = detectFormat(clean)
        val format = when {
            declaredFormat.equals("lrc", true) -> "lrc"
            declaredFormat.equals("plain", true) -> if (detected == "lrc") "lrc" else "plain"
            else -> detected
        }

        if (format == "lrc") {
            val lines = clean.lines().filter { it.isNotBlank() }
            val timedLines = lines.count { lrcTimestampRegex.containsMatchIn(it) }
            if (timedLines == 0) {
                return LyricsValidationResult(
                    false,
                    "lrc",
                    LyricsStatus.NEEDS_REVIEW,
                    "Declared as LRC but contains no valid [mm:ss.xx] timestamps."
                )
            }
            val lyricTextLines = lines.map { it.replace(lrcTimestampRegex, "").trim() }
            if (lyricTextLines.all { it.isBlank() }) {
                return LyricsValidationResult(
                    false,
                    "lrc",
                    LyricsStatus.NEEDS_REVIEW,
                    "LRC file has timestamps only and no readable lyrics text."
                )
            }
        } else if (clean.length < 10) {
            return LyricsValidationResult(
                false,
                "plain",
                LyricsStatus.NEEDS_REVIEW,
                "Lyrics text is too short to be complete (minimum 10 characters)."
            )
        }

        return LyricsValidationResult(true, format, LyricsStatus.AVAILABLE, null)
    }

    fun matchTrack(
        rawSongId: String?,
        rawTitle: String?,
        rawArtist: String?,
        tracks: List<Track>
    ): Pair<Track?, String?> {
        val cleanId = rawSongId?.trim()?.uppercase().orEmpty()
        if (cleanId.isNotEmpty()) {
            val matches = tracks.filter {
                it.songCode?.equals(cleanId, ignoreCase = true) == true ||
                    it.id.equals(rawSongId?.trim(), ignoreCase = false)
            }
            return when {
                matches.size == 1 -> matches.first() to null
                matches.size > 1 -> null to "Ambiguous Song ID '$cleanId' matched ${matches.size} songs."
                else -> null to "Song ID '$cleanId' was not found in the catalogue."
            }
        }

        val cleanTitle = normalize(rawTitle)
        val cleanArtist = normalize(rawArtist)
        if (cleanTitle.isEmpty()) {
            return null to "Missing Song ID and song title."
        }
        // Per specification: NEVER match by title alone.
        if (cleanArtist.isEmpty()) {
            return null to "Missing Song ID and artist name (title-only matching is disabled)."
        }

        val matches = tracks.filter {
            normalize(it.title) == cleanTitle && normalize(it.artistName) == cleanArtist
        }
        return when {
            matches.size == 1 -> matches.first() to null
            matches.size > 1 -> null to "Ambiguous match: ${matches.size} songs share '$rawTitle' by '$rawArtist'."
            else -> null to "No unique match found for '$rawTitle' by '$rawArtist'."
        }
    }

    fun parseLyricsCsv(
        csvContent: String,
        tracks: List<Track>,
        existingLyricsBySongDocId: Map<String, LyricsRecord>
    ): Result<List<LyricsImportCandidate>> {
        val records = BulkCsvParser.parseCsvRecords(csvContent)
        if (records.isEmpty()) {
            return Result.failure(IllegalArgumentException("The selected lyrics CSV is empty."))
        }
        val headers = records.first().mapIndexed { i, h ->
            h.trim().lowercase().replace(Regex("[^a-z0-9]"), "") to i
        }.toMap()

        val hasLyrics = headers.containsKey("lyrics") || headers.containsKey("content") || headers.containsKey("lyricslrc")
        if (!hasLyrics) {
            return Result.failure(IllegalArgumentException("CSV must include a 'lyrics', 'lyrics_lrc', or 'content' column."))
        }

        fun get(row: List<String>, vararg keys: String): String {
            for (k in keys) {
                val idx = headers[k]
                if (idx != null && idx in row.indices) return row[idx].trim()
            }
            return ""
        }

        val candidates = mutableListOf<LyricsImportCandidate>()
        records.drop(1).forEachIndexed { idx, row ->
            if (row.all { it.isBlank() }) return@forEachIndexed
            val rowNum = idx + 2
            val rawSongId = get(row, "songid", "songcode", "id").takeIf { it.isNotBlank() }
            val rawTitle = get(row, "title", "songtitle").takeIf { it.isNotBlank() }
            val rawArtist = get(row, "artist", "artistname").takeIf { it.isNotBlank() }
            val declaredFormat = get(row, "format").takeIf { it.isNotBlank() }
            val language = get(row, "language", "lang").takeIf { it.isNotBlank() }
            val source = get(row, "source", "origin").takeIf { it.isNotBlank() }
            val rightsStatus = get(row, "rights", "rightsstatus", "license").takeIf { it.isNotBlank() }
            val content = get(row, "lyrics", "lyricslrc", "content")

            val (matched, matchErr) = matchTrack(rawSongId, rawTitle, rawArtist, tracks)
            val validation = validateLyrics(content, declaredFormat)
            val err = matchErr ?: validation.message
            val existing = matched?.let { existingLyricsBySongDocId[it.id] }
            val hasExisting = existing?.content?.isNotBlank() == true || !matched?.lyrics.isNullOrBlank()
            val contentHash = content.trim().hashCode().toUInt().toString(16)
            val dedupeKey = "csv_${matched?.id ?: rawSongId ?: "${normalize(rawTitle)}_${normalize(rawArtist)}"}_$contentHash".take(150)

            candidates.add(
                LyricsImportCandidate(
                    key = dedupeKey,
                    sourceLabel = "Row $rowNum",
                    rawSongId = rawSongId,
                    rawTitle = rawTitle,
                    rawArtist = rawArtist,
                    content = content,
                    detectedFormat = validation.detectedFormat,
                    language = language,
                    source = source,
                    rightsStatus = rightsStatus,
                    matchedTrack = matched,
                    validationError = err,
                    hasExistingLyrics = hasExisting,
                    isAmbiguous = matchErr?.contains("Ambiguous", ignoreCase = true) == true
                )
            )
        }

        if (candidates.isEmpty()) {
            return Result.failure(IllegalArgumentException("No lyrics rows found beneath the CSV header."))
        }
        return Result.success(markInBatchDuplicates(candidates))
    }

    /**
     * Parses a standard XLSX workbook (sheet1.xml + sharedStrings.xml) using only Android's
     * built-in ZipInputStream and XmlPullParser — no external spreadsheet libraries required.
     */
    fun parseLyricsXlsx(
        inputStream: InputStream,
        tracks: List<Track>,
        existingLyricsBySongDocId: Map<String, LyricsRecord>
    ): Result<List<LyricsImportCandidate>> {
        return runCatching {
            val sharedStrings = mutableListOf<String>()
            var sheetXml: String? = null

            ZipInputStream(inputStream).use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    if (!entry.isDirectory) {
                        val name = entry.name.replace('\\', '/').lowercase()
                        when {
                            name == "xl/sharedstrings.xml" -> {
                                val xml = zip.readBytes().toString(Charsets.UTF_8)
                                sharedStrings.addAll(parseSharedStringsXml(xml))
                            }
                            name == "xl/worksheets/sheet1.xml" -> {
                                sheetXml = zip.readBytes().toString(Charsets.UTF_8)
                            }
                        }
                    }
                    zip.closeEntry()
                    entry = zip.nextEntry
                }
            }

            val xml = sheetXml ?: error("Could not locate sheet1.xml inside the XLSX workbook.")
            val rows = parseWorksheetRowsXml(xml, sharedStrings)
            if (rows.isEmpty()) error("The selected XLSX worksheet is empty.")

            val csvEquivalent = rows.joinToString("\n") { row ->
                row.joinToString(",") { cell ->
                    "\"${cell.replace("\"", "\"\"")}\""
                }
            }
            parseLyricsCsv(csvEquivalent, tracks, existingLyricsBySongDocId).getOrThrow()
        }
    }

    fun parseLyricsZip(
        inputStream: InputStream,
        tracks: List<Track>,
        existingLyricsBySongDocId: Map<String, LyricsRecord>
    ): Result<List<LyricsImportCandidate>> {
        return runCatching {
            val candidates = mutableListOf<LyricsImportCandidate>()
            var totalBytesRead = 0L
            val maxTotalBytes = 20L * 1024L * 1024L

            ZipInputStream(inputStream).use { zip ->
                var entry = zip.nextEntry
                var index = 0
                while (entry != null) {
                    val entryName = entry.name.substringAfterLast('/').substringAfterLast('\\')
                    val lower = entryName.lowercase()
                    if (!entry.isDirectory && !entryName.startsWith(".") && (lower.endsWith(".txt") || lower.endsWith(".lrc"))) {
                        index++
                        val rawBytes = readEntryBounded(zip, 256 * 1024)
                        totalBytesRead += rawBytes.size
                        if (totalBytesRead > maxTotalBytes) {
                            error("ZIP archive exceeds the 20 MB uncompressed lyrics safety limit.")
                        }
                        val content = rawBytes.toString(Charsets.UTF_8).removePrefix("\uFEFF")
                        val baseName = entryName.substringBeforeLast('.')
                        val songCodeMatch = songCodeRegex.find(baseName)?.value?.uppercase()
                        val (rawArtist, rawTitle) = if (songCodeMatch == null && baseName.contains(" - ")) {
                            val parts = baseName.split(" - ", limit = 2)
                            parts[0].trim() to parts[1].trim()
                        } else {
                            null to (if (songCodeMatch == null) baseName.trim() else null)
                        }

                        val (matched, matchErr) = matchTrack(songCodeMatch, rawTitle, rawArtist, tracks)
                        val declaredFormat = if (lower.endsWith(".lrc")) "lrc" else null
                        val validation = validateLyrics(content, declaredFormat)
                        val existing = matched?.let { existingLyricsBySongDocId[it.id] }
                        val hasExisting = existing?.content?.isNotBlank() == true || !matched?.lyrics.isNullOrBlank()

                        candidates.add(
                            LyricsImportCandidate(
                                key = "zip_${index}_${entryName.take(80)}",
                                sourceLabel = entryName,
                                rawSongId = songCodeMatch,
                                rawTitle = rawTitle,
                                rawArtist = rawArtist,
                                content = content,
                                detectedFormat = validation.detectedFormat,
                                matchedTrack = matched,
                                validationError = matchErr ?: validation.message,
                                hasExistingLyrics = hasExisting,
                                isAmbiguous = matchErr?.contains("Ambiguous", ignoreCase = true) == true
                            )
                        )
                    }
                    zip.closeEntry()
                    entry = zip.nextEntry
                }
            }

            if (candidates.isEmpty()) {
                error("No .txt or .lrc lyrics files were found inside the ZIP archive.")
            }
            markInBatchDuplicates(candidates)
        }
    }

    /**
     * Inspects an entire incoming lyrics batch and flags every candidate that shares the same
     * target track (or same explicit Song ID) with another row in the same batch so conflicting
     * records are never silently overwritten or published.
     */
    fun markInBatchDuplicates(candidates: List<LyricsImportCandidate>): List<LyricsImportCandidate> {
        val validCandidates = candidates.filter { it.isValidAndMatched }
        val countsByTrackId = validCandidates
            .mapNotNull { it.matchedTrack?.id }
            .groupingBy { it }
            .eachCount()
        val countsByRawSongId = validCandidates
            .mapNotNull { it.rawSongId?.trim()?.uppercase()?.takeIf { id -> id.isNotBlank() } }
            .groupingBy { it }
            .eachCount()

        return candidates.map { cand ->
            val dupTrackCount = cand.matchedTrack?.id?.let { countsByTrackId[it] } ?: 0
            val dupSongCodeCount = cand.rawSongId?.trim()?.uppercase()?.let { countsByRawSongId[it] } ?: 0
            if (cand.isValidAndMatched && (dupTrackCount > 1 || dupSongCodeCount > 1)) {
                val targetLabel = cand.matchedTrack?.songCode?.takeIf { it.isNotBlank() }
                    ?: cand.rawSongId?.uppercase()
                    ?: cand.matchedTrack?.title
                    ?: cand.sourceLabel
                val conflictNote = "Duplicate target in batch ($targetLabel appears ${maxOf(dupTrackCount, dupSongCodeCount)} times) — review required."
                cand.copy(
                    isAmbiguous = true,
                    validationError = cand.validationError?.takeIf { it.contains("Duplicate target", true) }
                        ?: listOfNotNull(conflictNote, cand.validationError).joinToString(" • ")
                )
            } else {
                cand
            }
        }
    }

    fun detectIdConflicts(tracks: List<Track>, artists: List<Artist>): List<IdConflictReport> {
        val conflicts = mutableListOf<IdConflictReport>()
        tracks.filter { !it.songCode.isNullOrBlank() }
            .groupBy { it.songCode!!.trim().uppercase() }
            .filter { it.value.size > 1 }
            .forEach { (code, dupes) ->
                conflicts.add(
                    IdConflictReport(
                        entityType = IdEntityType.SONG,
                        code = code,
                        conflictingDocIds = dupes.map { it.id },
                        descriptions = dupes.map { "${it.title} — ${it.artistName} (${it.id})" }
                    )
                )
            }
        artists.filter { !it.artistCode.isNullOrBlank() }
            .groupBy { it.artistCode!!.trim().uppercase() }
            .filter { it.value.size > 1 }
            .forEach { (code, dupes) ->
                conflicts.add(
                    IdConflictReport(
                        entityType = IdEntityType.ARTIST,
                        code = code,
                        conflictingDocIds = dupes.map { it.id },
                        descriptions = dupes.map { "${it.name} (${it.id})" }
                    )
                )
            }
        return conflicts
    }

    fun evaluateTrackLyricsStatus(track: Track, record: LyricsRecord?): Pair<LyricsStatus, String> {
        if (record != null) {
            val contentValidation = validateLyrics(record.content, record.format)
            return when {
                record.parsedStatus == LyricsStatus.NEEDS_REVIEW || !contentValidation.isValid ->
                    LyricsStatus.NEEDS_REVIEW to (record.validationNotes ?: contentValidation.message ?: "Needs review")
                record.published && record.parsedStatus == LyricsStatus.AVAILABLE ->
                    LyricsStatus.AVAILABLE to "Published (${record.format.uppercase()}, v${record.version})"
                else ->
                    LyricsStatus.DRAFT to "Draft lyrics (${record.format.uppercase()}, v${record.version})"
            }
        }
        if (track.instrumental) {
            return LyricsStatus.AVAILABLE to "Instrumental track (no lyrics required)"
        }
        val legacy = track.lyrics?.trim().orEmpty()
        if (legacy.isBlank()) {
            return LyricsStatus.MISSING to "No lyrics stored"
        }
        val check = validateLyrics(legacy, null)
        return if (check.isValid) {
            LyricsStatus.AVAILABLE to "Embedded track lyrics (${check.detectedFormat.uppercase()})"
        } else {
            LyricsStatus.NEEDS_REVIEW to (check.message ?: "Embedded lyrics need review")
        }
    }

    /**
     * Single source of truth for dashboard Missing Lyrics KPI, Lyrics screen, and Catalogue Audit.
     * Excludes instrumental tracks and evaluates linked lyricsRecords before legacy inline lyrics.
     */
    fun countMissingLyricsForPublishedTracks(
        tracks: List<Track>,
        lyricsBySongDocId: Map<String, LyricsRecord>
    ): Int = tracks.count { track ->
        track.isPublishedPublicTrack &&
            !track.instrumental &&
            evaluateTrackLyricsStatus(track, lyricsBySongDocId[track.id]).first == LyricsStatus.MISSING
    }

    fun buildAuditRow(track: Track, record: LyricsRecord?): CatalogueAuditRow {
        val (status, reason) = evaluateTrackLyricsStatus(track, record)
        return CatalogueAuditRow(
            trackDocId = track.id,
            songCode = track.songCode?.takeIf { it.isNotBlank() } ?: "UNMIGRATED",
            title = track.title,
            artistName = track.artistName,
            status = status,
            isTrackPublished = track.isPublishedPublicTrack,
            reason = reason
        )
    }

    private fun parseSharedStringsXml(xml: String): List<String> {
        val result = mutableListOf<String>()
        val parser = XmlPullParserFactory.newInstance().newPullParser()
        parser.setInput(StringReader(xml))
        var inSi = false
        var inText = false
        val current = StringBuilder()
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> when (parser.name.substringAfterLast(':')) {
                    "si" -> { inSi = true; current.clear() }
                    "t" -> if (inSi) inText = true
                }
                XmlPullParser.TEXT -> if (inSi && inText) current.append(parser.text)
                XmlPullParser.END_TAG -> when (parser.name.substringAfterLast(':')) {
                    "t" -> inText = false
                    "si" -> { inSi = false; result.add(current.toString()) }
                }
            }
            event = parser.next()
        }
        return result
    }

    private fun parseWorksheetRowsXml(xml: String, sharedStrings: List<String>): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        val parser = XmlPullParserFactory.newInstance().newPullParser()
        parser.setInput(StringReader(xml))
        var currentRow: MutableList<Pair<Int, String>>? = null
        var cellType: String? = null
        var cellColIndex = 0
        var inValue = false
        var inInlineText = false
        val buffer = StringBuilder()

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> when (parser.name.substringAfterLast(':')) {
                    "row" -> currentRow = mutableListOf()
                    "c" -> {
                        cellType = parser.getAttributeValue(null, "t")
                        val cellRef = parser.getAttributeValue(null, "r")
                        cellColIndex = columnIndexFromRef(cellRef)
                        buffer.clear()
                    }
                    "v" -> inValue = true
                    "t" -> inInlineText = true
                }
                XmlPullParser.TEXT -> if (inValue || inInlineText) buffer.append(parser.text)
                XmlPullParser.END_TAG -> when (parser.name.substringAfterLast(':')) {
                    "v" -> inValue = false
                    "t" -> inInlineText = false
                    "c" -> {
                        val raw = buffer.toString()
                        val resolved = if (cellType == "s") {
                            raw.toIntOrNull()?.let { sharedStrings.getOrNull(it) }.orEmpty()
                        } else {
                            raw
                        }
                        currentRow?.add(cellColIndex to resolved)
                    }
                    "row" -> {
                        currentRow?.let { entries ->
                            if (entries.isNotEmpty()) {
                                val maxCol = entries.maxOf { it.first }
                                val dense = MutableList(maxCol + 1) { "" }
                                entries.forEach { (col, value) -> if (col in dense.indices) dense[col] = value }
                                rows.add(dense)
                            }
                        }
                        currentRow = null
                    }
                }
            }
            event = parser.next()
        }
        return rows
    }

    private fun columnIndexFromRef(ref: String?): Int {
        if (ref.isNullOrBlank()) return 0
        var result = 0
        for (ch in ref) {
            if (ch in 'A'..'Z') {
                result = result * 26 + (ch - 'A' + 1)
            } else if (ch in 'a'..'z') {
                result = result * 26 + (ch - 'a' + 1)
            } else {
                break
            }
        }
        return (result - 1).coerceAtLeast(0)
    }

    private fun readEntryBounded(zip: ZipInputStream, maxBytes: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(4096)
        var total = 0
        while (true) {
            val n = zip.read(buf)
            if (n <= 0) break
            total += n
            if (total > maxBytes) error("A single lyrics file in the ZIP exceeds 256 KB.")
            out.write(buf, 0, n)
        }
        return out.toByteArray()
    }

    private fun normalize(raw: String?): String =
        raw?.trim()?.lowercase()?.replace(Regex("\\s+"), " ").orEmpty()
}
