package com.example.data.export

import com.example.data.bulkimport.BulkCsvParser
import com.example.data.idmanagement.LyricsRecord
import com.example.data.lyrics.LyricsManagementUtils
import com.example.data.model.Artist
import com.example.data.model.Track
import com.example.data.model.TrackStatus
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.util.zip.ZipInputStream
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element
import org.w3c.dom.Node

object AiResultImportParser {

    private const val MAX_ENTRY_BYTES = 16 * 1024 * 1024

    fun parseAndValidate(
        bytes: ByteArray,
        fileName: String,
        tracks: List<Track>,
        artistsById: Map<String, Artist>,
        lyricsBySongDocId: Map<String, LyricsRecord>
    ): Result<AiImportValidationSummary> {
        val ext = fileName.substringAfterLast('.', "").lowercase()
        val format = when (ext) {
            "xlsx" -> ExportFormat.XLSX
            "json" -> ExportFormat.JSON
            else -> ExportFormat.CSV
        }
        return runCatching {
            val rawRows = when (format) {
                ExportFormat.XLSX -> parseXlsxRows(ByteArrayInputStream(bytes))
                ExportFormat.CSV -> parseCsvRows(bytes.toString(Charsets.UTF_8))
                ExportFormat.JSON -> parseJsonRows(bytes.toString(Charsets.UTF_8))
            }
            if (rawRows.isEmpty()) {
                error("The selected ${format.extension.uppercase()} file contains no importable records.")
            }
            validateRecords(
                rawRows = rawRows,
                sourceFileName = fileName,
                sourceFormat = format,
                tracks = tracks,
                artistsById = artistsById,
                lyricsBySongDocId = lyricsBySongDocId
            )
        }
    }

    internal fun validateRecords(
        rawRows: List<Map<String, String>>,
        sourceFileName: String,
        sourceFormat: ExportFormat,
        tracks: List<Track>,
        artistsById: Map<String, Artist>,
        lyricsBySongDocId: Map<String, LyricsRecord>
    ): AiImportValidationSummary {
        val tracksBySongCode = tracks
            .filter { !it.songCode.isNullOrBlank() }
            .groupBy { it.songCode!!.trim().uppercase() }

        val songIdCounts = rawRows
            .mapNotNull { firstValue(it, "song_id", "songid", "song_code", "songcode").trim().uppercase().takeIf { v -> v.isNotBlank() } }
            .groupingBy { it }
            .eachCount()

        val previews = mutableListOf<AiImportRowPreview>()
        var matched = 0
        var rejected = 0
        var duplicates = 0
        var manualVerifications = 0
        var protectedApprovedFields = 0

        rawRows.forEachIndexed { idx, row ->
            val rowNum = idx + 1
            val rawSongId = firstValue(row, "song_id", "songid", "song_code", "songcode").trim().uppercase()
            val rawArtistId = firstValue(row, "artist_id", "artistid", "artist_code", "artistcode").trim().uppercase()
            val sourceLabel = "Row $rowNum" + if (rawSongId.isNotBlank()) " ($rawSongId)" else ""

            if (rawSongId.isBlank()) {
                rejected++
                previews.add(
                    AiImportRowPreview(
                        rowKey = "row_${rowNum}_missing_id",
                        sourceLabel = sourceLabel,
                        rawSongId = "",
                        rawArtistId = rawArtistId,
                        verificationStatus = "REJECTED",
                        error = "Missing permanent song_id. Title-only matching is disabled."
                    )
                )
                return@forEachIndexed
            }

            if ((songIdCounts[rawSongId] ?: 0) > 1) {
                duplicates++
                rejected++
                previews.add(
                    AiImportRowPreview(
                        rowKey = "row_${rowNum}_dup_$rawSongId",
                        sourceLabel = sourceLabel,
                        rawSongId = rawSongId,
                        rawArtistId = rawArtistId,
                        verificationStatus = "DUPLICATE_ID",
                        isDuplicate = true,
                        error = "Duplicate song_id '$rawSongId' appears ${songIdCounts[rawSongId]} times in this import file."
                    )
                )
                return@forEachIndexed
            }

            val candidates = tracksBySongCode[rawSongId].orEmpty()
            if (candidates.isEmpty()) {
                rejected++
                previews.add(
                    AiImportRowPreview(
                        rowKey = "row_${rowNum}_unknown_$rawSongId",
                        sourceLabel = sourceLabel,
                        rawSongId = rawSongId,
                        rawArtistId = rawArtistId,
                        verificationStatus = "UNKNOWN_ID",
                        error = "Unknown song_id '$rawSongId' — not found in catalogue."
                    )
                )
                return@forEachIndexed
            }
            if (candidates.size > 1) {
                duplicates++
                rejected++
                previews.add(
                    AiImportRowPreview(
                        rowKey = "row_${rowNum}_ambig_$rawSongId",
                        sourceLabel = sourceLabel,
                        rawSongId = rawSongId,
                        rawArtistId = rawArtistId,
                        verificationStatus = "AMBIGUOUS_ID",
                        isDuplicate = true,
                        error = "Ambiguous song_id '$rawSongId' matched ${candidates.size} database tracks."
                    )
                )
                return@forEachIndexed
            }

            val track = candidates.first()
            val expectedArtistCode = CatalogueExportEngine.resolveArtistCode(track, artistsById)
            if (rawArtistId.isBlank()) {
                rejected++
                previews.add(
                    AiImportRowPreview(
                        rowKey = "row_${rowNum}_missing_artist_id_$rawSongId",
                        sourceLabel = sourceLabel,
                        rawSongId = rawSongId,
                        rawArtistId = "",
                        matchedTrack = track,
                        verificationStatus = "MISSING_ARTIST_ID",
                        error = "Missing permanent artist_id. Both song_id and artist_id are required; title or song-only matching is not sufficient."
                    )
                )
                return@forEachIndexed
            }
            if (expectedArtistCode.isBlank()) {
                rejected++
                previews.add(
                    AiImportRowPreview(
                        rowKey = "row_${rowNum}_catalogue_artist_id_missing_$rawSongId",
                        sourceLabel = sourceLabel,
                        rawSongId = rawSongId,
                        rawArtistId = rawArtistId,
                        matchedTrack = track,
                        verificationStatus = "CATALOGUE_ARTIST_ID_MISSING",
                        error = "The matched catalogue record has no verifiable permanent artist_id. Repair its Artist ID before importing AI changes."
                    )
                )
                return@forEachIndexed
            }
            if (!rawArtistId.equals(expectedArtistCode, ignoreCase = true)) {
                rejected++
                previews.add(
                    AiImportRowPreview(
                        rowKey = "row_${rowNum}_artist_mismatch_$rawSongId",
                        sourceLabel = sourceLabel,
                        rawSongId = rawSongId,
                        rawArtistId = rawArtistId,
                        matchedTrack = track,
                        verificationStatus = "ARTIST_ID_MISMATCH",
                        error = "artist_id mismatch: file has '$rawArtistId', catalogue has '$expectedArtistCode'."
                    )
                )
                return@forEachIndexed
            }

            val existingLyrics = lyricsBySongDocId[track.id]
            val isApprovedTrack = track.parsedStatus == TrackStatus.APPROVED && track.publicAccess
            val rowVerificationStatus = firstValue(row, "verification_status", "verificationstatus").trim()
            val rowNeedsManual = rowVerificationStatus.contains(CatalogueExportEngine.MANUAL_VERIFICATION_SENTINEL, ignoreCase = true) ||
                row.values.any { it.contains(CatalogueExportEngine.MANUAL_VERIFICATION_SENTINEL, ignoreCase = true) }

            val changes = mutableListOf<AiImportFieldChange>()

            fun addChangeIfDifferent(
                fieldName: String,
                label: String,
                originalRaw: String,
                proposedRaw: String,
                warning: String? = null,
                isAlreadyApproved: Boolean = false
            ) {
                val orig = originalRaw.trim()
                val prop = proposedRaw.trim()
                if (prop.isEmpty() || prop == orig) return
                val isSentinel = prop.equals(CatalogueExportEngine.MANUAL_VERIFICATION_SENTINEL, ignoreCase = true) ||
                    prop.contains(CatalogueExportEngine.MANUAL_VERIFICATION_SENTINEL, ignoreCase = true)
                val finalWarning = warning ?: if (isSentinel) "Marked $MANUAL_HINT — review manually before applying." else null
                if (isAlreadyApproved) protectedApprovedFields++
                changes.add(
                    AiImportFieldChange(
                        fieldName = fieldName,
                        label = label,
                        originalValue = orig,
                        proposedValue = prop,
                        isApprovedField = isAlreadyApproved,
                        isAccepted = !isAlreadyApproved && finalWarning == null && !isSentinel,
                        verificationStatus = if (isSentinel) CatalogueExportEngine.MANUAL_VERIFICATION_SENTINEL else "READY",
                        validationWarning = finalWarning
                    )
                )
            }

            val proposedTitle = stripLeadingFormulaEscape(firstValue(row, "song_title", "title"))
            addChangeIfDifferent(
                fieldName = "song_title",
                label = "Song Title",
                originalRaw = track.title,
                proposedRaw = proposedTitle,
                warning = if (proposedTitle.length > 120) "Song title exceeds 120 characters." else null,
                isAlreadyApproved = isApprovedTrack && track.title.isNotBlank()
            )

            val proposedArtistName = stripLeadingFormulaEscape(firstValue(row, "artist_name", "artist"))
            addChangeIfDifferent(
                fieldName = "artist_name",
                label = "Artist Name",
                originalRaw = track.artistName,
                proposedRaw = proposedArtistName,
                warning = if (proposedArtistName.length > 100) "Artist name exceeds 100 characters." else null,
                isAlreadyApproved = isApprovedTrack && track.artistName.isNotBlank()
            )

            val proposedGenre = stripLeadingFormulaEscape(firstValue(row, "current_genre", "genre"))
            addChangeIfDifferent(
                fieldName = "genre",
                label = "Genre",
                originalRaw = track.genre,
                proposedRaw = proposedGenre,
                warning = if (proposedGenre.length > 60) "Genre exceeds 60 characters." else null,
                isAlreadyApproved = isApprovedTrack && track.genre.isNotBlank()
            )

            val proposedAlbum = stripLeadingFormulaEscape(firstValue(row, "album_name", "album"))
            addChangeIfDifferent(
                fieldName = "album_name",
                label = "Album",
                originalRaw = track.album,
                proposedRaw = proposedAlbum,
                warning = if (proposedAlbum.length > 120) "Album name exceeds 120 characters." else null,
                isAlreadyApproved = isApprovedTrack && track.album.isNotBlank()
            )

            val proposedYear = firstValue(row, "release_year", "release_date", "releasedate").trim()
            val currentYearOrDate = track.releaseDate.orEmpty().trim()
            val yearWarning = when {
                proposedYear.isBlank() -> null
                proposedYear.equals(CatalogueExportEngine.MANUAL_VERIFICATION_SENTINEL, true) -> null
                !Regex("^\\d{4}(-\\d{2}-\\d{2})?$").matches(proposedYear) -> "Release year must be YYYY or YYYY-MM-DD."
                else -> null
            }
            if (proposedYear.isNotBlank() && proposedYear != CatalogueExportEngine.extractReleaseYear(currentYearOrDate) && proposedYear != currentYearOrDate) {
                addChangeIfDifferent(
                    fieldName = "release_year",
                    label = "Release Year",
                    originalRaw = currentYearOrDate,
                    proposedRaw = proposedYear,
                    warning = yearWarning,
                    isAlreadyApproved = isApprovedTrack && currentYearOrDate.isNotBlank()
                )
            }

            val proposedCover = firstValue(row, "cover_url", "current_cover_url", "new_cover_url", "cover_artwork_url").trim()
            if (proposedCover.isNotBlank() && proposedCover != track.coverUrl.orEmpty().trim()) {
                val coverWarning = if (!proposedCover.equals(CatalogueExportEngine.MANUAL_VERIFICATION_SENTINEL, true) &&
                    !CatalogueExportEngine.isValidStrictHttpsUrl(proposedCover)
                ) {
                    "Cover URL must be a valid https:// URL without spaces or unsafe schemes."
                } else if (proposedCover.length > 800) {
                    "Cover URL exceeds 800 characters."
                } else {
                    null
                }
                addChangeIfDifferent(
                    fieldName = "cover_url",
                    label = "Cover Artwork URL",
                    originalRaw = track.coverUrl.orEmpty(),
                    proposedRaw = proposedCover,
                    warning = coverWarning,
                    isAlreadyApproved = isApprovedTrack && CatalogueExportEngine.isValidStrictHttpsUrl(track.coverUrl)
                )
            }

            val proposedLyrics = stripLeadingFormulaEscape(firstValue(row, "lyrics", "lyrics_lrc", "content"))
            val origLyrics = (existingLyrics?.content?.takeIf { it.isNotBlank() } ?: track.lyrics.orEmpty()).trim()
            if (proposedLyrics.isNotBlank() && proposedLyrics != origLyrics) {
                val isSentinel = proposedLyrics.equals(CatalogueExportEngine.MANUAL_VERIFICATION_SENTINEL, true) ||
                    proposedLyrics.contains(CatalogueExportEngine.MANUAL_VERIFICATION_SENTINEL, true)
                val lyricsValidation = if (!isSentinel) LyricsManagementUtils.validateLyrics(proposedLyrics, null) else null
                val lyricsWarning = when {
                    isSentinel -> null
                    track.instrumental -> "Track is marked instrumental; review before adding lyrics."
                    lyricsValidation != null && !lyricsValidation.isValid -> lyricsValidation.message ?: "Lyrics failed validation."
                    else -> null
                }
                addChangeIfDifferent(
                    fieldName = "lyrics",
                    label = "Lyrics (Original Language)",
                    originalRaw = origLyrics,
                    proposedRaw = proposedLyrics,
                    warning = lyricsWarning,
                    isAlreadyApproved = (existingLyrics?.published == true) || (isApprovedTrack && origLyrics.isNotBlank())
                )
            }

            val proposedLang = stripLeadingFormulaEscape(firstValue(row, "lyrics_language", "language", "lang"))
            val origLang = existingLyrics?.language.orEmpty()
            addChangeIfDifferent(
                fieldName = "lyrics_language",
                label = "Lyrics Language",
                originalRaw = origLang,
                proposedRaw = proposedLang,
                warning = if (proposedLang.length > 40) "Language exceeds 40 characters." else null,
                isAlreadyApproved = existingLyrics?.published == true && origLang.isNotBlank()
            )

            if (rowNeedsManual) manualVerifications++
            matched++
            previews.add(
                AiImportRowPreview(
                    rowKey = "row_${rowNum}_$rawSongId",
                    sourceLabel = sourceLabel,
                    rawSongId = rawSongId,
                    rawArtistId = rawArtistId.ifBlank { expectedArtistCode },
                    matchedTrack = track,
                    verificationStatus = when {
                        rowNeedsManual -> CatalogueExportEngine.MANUAL_VERIFICATION_SENTINEL
                        changes.isEmpty() -> "NO_CHANGES"
                        changes.any { it.validationWarning != null } -> "NEEDS_REVIEW"
                        else -> "READY"
                    },
                    fieldChanges = changes,
                    needsManualVerification = rowNeedsManual
                )
            )
        }

        return AiImportValidationSummary(
            sourceFileName = sourceFileName,
            sourceFormat = sourceFormat,
            totalRows = rawRows.size,
            matchedRows = matched,
            rejectedRows = rejected,
            duplicateRows = duplicates,
            manualVerificationRows = manualVerifications,
            protectedApprovedFields = protectedApprovedFields,
            previews = previews
        )
    }

    private fun firstValue(map: Map<String, String>, vararg keys: String): String {
        for (k in keys) {
            val normalized = normalizeKey(k)
            val value = map.entries.firstOrNull {
                normalizeKey(it.key) == normalized
            }?.value
            if (!value.isNullOrBlank()) return value
        }
        return ""
    }

    private fun normalizeKey(raw: String): String =
        raw.trim().lowercase().replace(Regex("[^a-z0-9]"), "")

    private fun stripLeadingFormulaEscape(raw: String): String {
        val trimmed = raw.trim()
        return if (trimmed.length >= 2 && trimmed[0] == '\'' &&
            (trimmed[1] == '=' || trimmed[1] == '+' || trimmed[1] == '-' || trimmed[1] == '@')
        ) {
            trimmed.substring(1)
        } else {
            trimmed
        }
    }

    private fun parseCsvRows(csvText: String): List<Map<String, String>> {
        val table = BulkCsvParser.parseCsvRecords(csvText)
        if (table.size < 2) return emptyList()
        val headers = table.first().map { normalizeKey(it) }
        return table.drop(1)
            .filter { row -> row.any { it.isNotBlank() } }
            .map { row ->
                val map = linkedMapOf<String, String>()
                headers.forEachIndexed { idx, key ->
                    if (key.isNotEmpty() && idx in row.indices) {
                        map[key] = row[idx]
                    }
                }
                map
            }
    }

    internal fun parseXlsxRows(inputStream: InputStream): List<Map<String, String>> {
        val sharedStrings = mutableListOf<String>()
        var sheetXml: String? = null
        ZipInputStream(inputStream).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                if (!entry.isDirectory) {
                    val lower = entry.name.replace('\\', '/').lowercase()
                    when (lower) {
                        "xl/sharedstrings.xml" -> {
                            val bytes = readBounded(zip)
                            sharedStrings.addAll(parseSharedStringsDom(bytes))
                        }
                        "xl/worksheets/sheet1.xml" -> {
                            val bytes = readBounded(zip)
                            sheetXml = bytes.toString(Charsets.UTF_8)
                        }
                    }
                }
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }
        val xml = sheetXml ?: error("Could not locate sheet1.xml inside the XLSX workbook.")
        val matrix = parseWorksheetDom(xml.toByteArray(Charsets.UTF_8), sharedStrings)
        if (matrix.size < 2) return emptyList()
        val headers = matrix.first().map { normalizeKey(it) }
        return matrix.drop(1)
            .filter { row -> row.any { it.isNotBlank() } }
            .map { row ->
                val map = linkedMapOf<String, String>()
                headers.forEachIndexed { idx, key ->
                    if (key.isNotEmpty() && idx in row.indices) {
                        map[key] = row[idx]
                    }
                }
                map
            }
    }

    private fun readBounded(zip: ZipInputStream): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0
        while (true) {
            val n = zip.read(buf)
            if (n <= 0) break
            total += n
            if (total > MAX_ENTRY_BYTES) error("XLSX entry exceeds the 16 MB safety limit.")
            out.write(buf, 0, n)
        }
        return out.toByteArray()
    }

    private fun secureDocumentBuilderFactory(): DocumentBuilderFactory {
        return DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = true
            isExpandEntityReferences = false
            runCatching { setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true) }
            runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
            runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
            runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
        }
    }

    private fun parseSharedStringsDom(bytes: ByteArray): List<String> {
        val doc = secureDocumentBuilderFactory().newDocumentBuilder().parse(ByteArrayInputStream(bytes))
        val siNodes = doc.getElementsByTagNameNS("*", "si")
        val result = ArrayList<String>(siNodes.length)
        for (i in 0 until siNodes.length) {
            val si = siNodes.item(i) as? Element ?: continue
            val tNodes = si.getElementsByTagNameNS("*", "t")
            val sb = StringBuilder()
            for (j in 0 until tNodes.length) {
                sb.append(tNodes.item(j).textContent.orEmpty())
            }
            result.add(sb.toString())
        }
        return result
    }

    private fun parseWorksheetDom(bytes: ByteArray, sharedStrings: List<String>): List<List<String>> {
        val doc = secureDocumentBuilderFactory().newDocumentBuilder().parse(ByteArrayInputStream(bytes))
        val rowNodes = doc.getElementsByTagNameNS("*", "row")
        val result = mutableListOf<List<String>>()
        for (i in 0 until rowNodes.length) {
            val rowEl = rowNodes.item(i) as? Element ?: continue
            val cellNodes = rowEl.childNodes
            val entries = mutableListOf<Pair<Int, String>>()
            for (j in 0 until cellNodes.length) {
                val node = cellNodes.item(j)
                if (node.nodeType != Node.ELEMENT_NODE || node.localName != "c") continue
                val cellEl = node as Element
                val type = cellEl.getAttribute("t")
                val ref = cellEl.getAttribute("r")
                val colIdx = columnIndexFromRef(ref)
                val value = when (type) {
                    "s" -> {
                        val vText = childText(cellEl, "v").trim()
                        vText.toIntOrNull()?.let { sharedStrings.getOrNull(it) }.orEmpty()
                    }
                    "inlineStr" -> {
                        val isNode = firstChildElement(cellEl, "is")
                        if (isNode != null) childText(isNode, "t") else ""
                    }
                    else -> childText(cellEl, "v")
                }
                entries.add(colIdx to value)
            }
            if (entries.isNotEmpty()) {
                val maxCol = entries.maxOf { it.first }
                val dense = MutableList(maxCol + 1) { "" }
                entries.forEach { (col, value) -> if (col in dense.indices) dense[col] = value }
                result.add(dense)
            }
        }
        return result
    }

    private fun firstChildElement(parent: Element, localName: String): Element? {
        val children = parent.childNodes
        for (i in 0 until children.length) {
            val n = children.item(i)
            if (n.nodeType == Node.ELEMENT_NODE && n.localName == localName) {
                return n as Element
            }
        }
        return null
    }

    private fun childText(parent: Element, localName: String): String {
        val el = firstChildElement(parent, localName) ?: return ""
        return el.textContent.orEmpty()
    }

    private fun columnIndexFromRef(ref: String?): Int {
        if (ref.isNullOrBlank()) return 0
        var result = 0
        for (ch in ref) {
            when (ch) {
                in 'A'..'Z' -> result = result * 26 + (ch - 'A' + 1)
                in 'a'..'z' -> result = result * 26 + (ch - 'a' + 1)
                else -> break
            }
        }
        return (result - 1).coerceAtLeast(0)
    }

    /**
     * Pure-Kotlin JSON parser supporting raw arrays, {"records":[...]}, {"items":[...]},
     * {"songs":[...]}, or a single JSON object. Zero org.json dependency so plain JVM tests pass.
     */
    internal fun parseJsonRows(rawText: String): List<Map<String, String>> {
        val parsed = MiniJsonParser(rawText.removePrefix("\uFEFF")).parse()
        val list: List<*> = when (parsed) {
            is List<*> -> parsed
            is Map<*, *> -> {
                (parsed["records"] as? List<*>)
                    ?: (parsed["items"] as? List<*>)
                    ?: (parsed["songs"] as? List<*>)
                    ?: (parsed["data"] as? List<*>)
                    ?: listOf(parsed)
            }
            else -> emptyList<Any>()
        }
        return list.mapNotNull { item ->
            val obj = item as? Map<*, *> ?: return@mapNotNull null
            val row = linkedMapOf<String, String>()
            obj.forEach { (k, v) ->
                val normKey = normalizeKey(k.toString())
                if (normKey.isEmpty()) return@forEach
                row[normKey] = when (v) {
                    null -> ""
                    is List<*> -> v.filterNotNull().joinToString("; ")
                    is Map<*, *> -> CatalogueExportEngine.toJsonString(v, 0)
                    else -> v.toString()
                }
            }
            row
        }
    }

    private class MiniJsonParser(private val src: String) {
        private var pos = 0

        fun parse(): Any? {
            skipWs()
            val v = readValue()
            skipWs()
            return v
        }

        private fun skipWs() {
            while (pos < src.length && src[pos].isWhitespace()) pos++
        }

        private fun readValue(): Any? {
            skipWs()
            if (pos >= src.length) error("Unexpected end of JSON input.")
            return when (src[pos]) {
                '{' -> readObject()
                '[' -> readArray()
                '"' -> readString()
                't' -> expectLiteral("true", true)
                'f' -> expectLiteral("false", false)
                'n' -> expectLiteral("null", null)
                else -> readNumber()
            }
        }

        private fun readObject(): Map<String, Any?> {
            val map = linkedMapOf<String, Any?>()
            pos++ // '{'
            skipWs()
            if (pos < src.length && src[pos] == '}') {
                pos++
                return map
            }
            while (pos < src.length) {
                skipWs()
                if (pos >= src.length || src[pos] != '"') error("Expected string key at index $pos.")
                val key = readString()
                skipWs()
                if (pos >= src.length || src[pos] != ':') error("Expected ':' at index $pos.")
                pos++
                map[key] = readValue()
                skipWs()
                when {
                    pos < src.length && src[pos] == ',' -> pos++
                    pos < src.length && src[pos] == '}' -> {
                        pos++
                        return map
                    }
                    else -> error("Expected ',' or '}' in JSON object at index $pos.")
                }
            }
            error("Unterminated JSON object.")
        }

        private fun readArray(): List<Any?> {
            val list = mutableListOf<Any?>()
            pos++ // '['
            skipWs()
            if (pos < src.length && src[pos] == ']') {
                pos++
                return list
            }
            while (pos < src.length) {
                list.add(readValue())
                skipWs()
                when {
                    pos < src.length && src[pos] == ',' -> pos++
                    pos < src.length && src[pos] == ']' -> {
                        pos++
                        return list
                    }
                    else -> error("Expected ',' or ']' in JSON array at index $pos.")
                }
            }
            error("Unterminated JSON array.")
        }

        private fun readString(): String {
            pos++ // '"'
            val sb = StringBuilder()
            while (pos < src.length) {
                val ch = src[pos++]
                when (ch) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        if (pos >= src.length) error("Unterminated escape sequence.")
                        val esc = src[pos++]
                        when (esc) {
                            '"' -> sb.append('"')
                            '\\' -> sb.append('\\')
                            '/' -> sb.append('/')
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'u' -> {
                                if (pos + 4 > src.length) error("Incomplete unicode escape.")
                                val hex = src.substring(pos, pos + 4)
                                sb.append(hex.toInt(16).toChar())
                                pos += 4
                            }
                            else -> sb.append(esc)
                        }
                    }
                    else -> sb.append(ch)
                }
            }
            error("Unterminated JSON string.")
        }

        private fun expectLiteral(lit: String, value: Any?): Any? {
            if (!src.startsWith(lit, pos)) error("Expected '$lit' at index $pos.")
            pos += lit.length
            return value
        }

        private fun readNumber(): Number {
            val start = pos
            if (pos < src.length && src[pos] == '-') pos++
            while (pos < src.length && src[pos].isDigit()) pos++
            var isFloat = false
            if (pos < src.length && src[pos] == '.') {
                isFloat = true
                pos++
                while (pos < src.length && src[pos].isDigit()) pos++
            }
            if (pos < src.length && (src[pos] == 'e' || src[pos] == 'E')) {
                isFloat = true
                pos++
                if (pos < src.length && (src[pos] == '+' || src[pos] == '-')) pos++
                while (pos < src.length && src[pos].isDigit()) pos++
            }
            val token = src.substring(start, pos)
            return if (isFloat) token.toDouble() else token.toLongOrNull() ?: token.toDouble()
        }
    }

    private const val MANUAL_HINT = "NEEDS_MANUAL_VERIFICATION"
}
