package com.example.data.bulkimport

import com.example.data.model.Artist
import java.text.Normalizer
import java.util.Locale

enum class ArtistMatchConfidence(val label: String) {
    HIGH("High"),
    MEDIUM("Medium"),
    LOW("Low"),
    NONE("Missing")
}

enum class ArtistMatchSource(val label: String) {
    ARTIST_CODE("Artist ID"),
    CATALOGUE_EXACT_PREFIX("Catalogue Name"),
    CATALOGUE_ALIAS("Catalogue Alias"),
    SEPARATOR_PATTERN("Filename Separator"),
    BATCH_DEFAULT("Batch Default"),
    ADMIN_SELECTED("Admin Selected"),
    CSV_COLUMN("CSV Column"),
    NONE("Unmatched")
}

data class ParsedAudioFilename(
    val originalFilename: String,
    val title: String,
    val artistName: String,
    val matchedArtistId: String? = null,
    val matchedArtistCode: String? = null,
    val confidence: ArtistMatchConfidence = ArtistMatchConfidence.NONE,
    val matchSource: ArtistMatchSource = ArtistMatchSource.NONE,
    val needsReview: Boolean = false,
    val removedSuffixes: List<String> = emptyList(),
    val candidateArtists: List<Artist> = emptyList(),
    val note: String? = null
)

private data class IndexedArtistAlias(
    val artist: Artist,
    val tokens: List<String>,
    val compactSlug: String,
    val isPrimaryName: Boolean
)

/**
 * Intelligent audio filename parser supporting hyphen-, underscore-, and space-separated
 * filenames. Recognizes artists strictly against the existing VISHIFY Artist catalogue
 * (permanent artist codes, normalized names, slugs, and parenthetical aliases) instead of
 * blindly assuming the first N words are always the artist.
 */
object BulkFilenameParser {

    private val artistCodeRegex = Regex("^art\\d{3,}$", RegexOption.IGNORE_CASE)
    private val knownAudioExtensions = setOf(
        "mp3", "m4a", "wav", "ogg", "flac", "aac", "opus", "wma", "webm", "alac", "aiff"
    )
    private val trailingSuffixPatterns: List<List<String>> = listOf(
        listOf("official", "music", "video"),
        listOf("official", "lyric", "video"),
        listOf("official", "lyrics", "video"),
        listOf("official", "audio"),
        listOf("official", "video"),
        listOf("official", "visualizer"),
        listOf("official", "visualiser"),
        listOf("official", "hd"),
        listOf("music", "video"),
        listOf("lyric", "video"),
        listOf("lyrics", "video"),
        listOf("full", "audio"),
        listOf("hd", "audio"),
        listOf("hq", "audio"),
        listOf("official"),
        listOf("lyrics"),
        listOf("lyric"),
        listOf("audio"),
        listOf("visualizer"),
        listOf("visualiser")
    )

    private val lowercaseTitleWords = setOf(
        "a", "an", "and", "as", "at", "by", "for", "from", "in", "of", "on", "or", "the", "to", "with", "ft", "feat"
    )

    private val parenthesisContentRegex = Regex("\\(([^)]+)\\)|\\[([^\\]]+)]")
    private val trackNumberPrefixRegex = Regex("^\\d{1,3}[.\\s_-]+")

    fun parseAudioFilename(
        fileName: String,
        existingArtists: List<Artist>,
        defaultArtist: String = "",
        defaultArtistOverride: Artist? = null
    ): ParsedAudioFilename {
        val trimmedRaw = fileName.trim()
        val stem = stripAudioExtension(trimmedRaw)
            .replace(trackNumberPrefixRegex, "")
            .trim()

        if (stem.isBlank()) {
            return ParsedAudioFilename(
                originalFilename = trimmedRaw,
                title = "",
                artistName = "",
                confidence = ArtistMatchConfidence.NONE,
                matchSource = ArtistMatchSource.NONE,
                needsReview = true,
                note = "Filename is empty after removing extension."
            )
        }

        val aliases = buildArtistAliasIndex(existingArtists)
        val normalizedExplicitDefault = defaultArtistOverride?.name?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: defaultArtist.trim()
        val resolvedDefaultArtistObj = defaultArtistOverride
            ?: resolveUniqueArtistByNormalizedName(normalizedExplicitDefault, existingArtists)

        // 1. Check explicit " - " (space-hyphen-space) pattern first, e.g. "John Blaq - Follow (Official Audio).mp3"
        val dashParts = stem.split(Regex("\\s+-\\s+"), limit = 2)
        if (dashParts.size == 2 && dashParts[0].isNotBlank() && dashParts[1].isNotBlank()) {
            val rawLeft = dashParts[0].trim()
            val rawRight = dashParts[1].trim()
            val leftTokens = tokenize(rawLeft)
            val rightStripped = stripTrailingNoiseSuffixes(tokenize(rawRight))
            val leftCodeArtist = leftTokens.singleOrNull()?.let { tok ->
                if (artistCodeRegex.matches(tok)) {
                    existingArtists.firstOrNull { it.artistCode.equals(tok, ignoreCase = true) }
                } else null
            }
            if (leftCodeArtist != null) {
                return ParsedAudioFilename(
                    originalFilename = trimmedRaw,
                    title = formatTitle(rightStripped.first),
                    artistName = leftCodeArtist.name.trim(),
                    matchedArtistId = leftCodeArtist.id,
                    matchedArtistCode = leftCodeArtist.artistCode,
                    confidence = ArtistMatchConfidence.HIGH,
                    matchSource = ArtistMatchSource.ARTIST_CODE,
                    needsReview = false,
                    removedSuffixes = rightStripped.second
                )
            }
            val leftMatches = matchExactAlias(leftTokens, aliases)
            if (leftMatches.size == 1) {
                val m = leftMatches.first()
                return ParsedAudioFilename(
                    originalFilename = trimmedRaw,
                    title = formatTitle(rightStripped.first),
                    artistName = m.artist.name.trim(),
                    matchedArtistId = m.artist.id,
                    matchedArtistCode = m.artist.artistCode,
                    confidence = ArtistMatchConfidence.HIGH,
                    matchSource = if (m.isPrimaryName) ArtistMatchSource.CATALOGUE_EXACT_PREFIX else ArtistMatchSource.CATALOGUE_ALIAS,
                    needsReview = false,
                    removedSuffixes = rightStripped.second
                )
            } else if (leftMatches.size > 1) {
                val uniqueArtists = leftMatches.map { it.artist }.distinctBy { it.id }
                return ParsedAudioFilename(
                    originalFilename = trimmedRaw,
                    title = formatTitle(rightStripped.first),
                    artistName = uniqueArtists.first().name.trim(),
                    confidence = ArtistMatchConfidence.LOW,
                    matchSource = ArtistMatchSource.CATALOGUE_ALIAS,
                    needsReview = true,
                    removedSuffixes = rightStripped.second,
                    candidateArtists = uniqueArtists,
                    note = "Multiple artists match '$rawLeft'. Select the correct artist."
                )
            } else {
                // Unknown artist in explicit "Artist - Title" format: flag for admin review rather than silently guessing.
                return ParsedAudioFilename(
                    originalFilename = trimmedRaw,
                    title = formatTitle(rightStripped.first),
                    artistName = formatTitle(leftTokens),
                    confidence = ArtistMatchConfidence.MEDIUM,
                    matchSource = ArtistMatchSource.SEPARATOR_PATTERN,
                    needsReview = true,
                    removedSuffixes = rightStripped.second,
                    candidateArtists = suggestFuzzyArtists(leftTokens, existingArtists),
                    note = "Artist '$rawLeft' not found in catalogue. Review or pick an existing artist."
                )
            }
        }

        // 2. Tokenize full stem across hyphens, underscores, dots, brackets, and whitespace.
        val rawTokens = tokenize(stem)
        val (cleanTokens, removedSuffixes) = stripTrailingNoiseSuffixes(rawTokens)
        if (cleanTokens.isEmpty()) {
            return ParsedAudioFilename(
                originalFilename = trimmedRaw,
                title = "",
                artistName = resolvedDefaultArtistObj?.name ?: normalizedExplicitDefault,
                matchedArtistId = resolvedDefaultArtistObj?.id,
                matchedArtistCode = resolvedDefaultArtistObj?.artistCode,
                confidence = if (normalizedExplicitDefault.isNotBlank()) ArtistMatchConfidence.MEDIUM else ArtistMatchConfidence.NONE,
                matchSource = if (normalizedExplicitDefault.isNotBlank()) ArtistMatchSource.BATCH_DEFAULT else ArtistMatchSource.NONE,
                needsReview = true,
                removedSuffixes = removedSuffixes,
                note = "No title remained after removing suffixes."
            )
        }

        // 3. Check leading permanent Artist Code token (e.g., ART001-eyali-owange.mp3)
        if (cleanTokens.size >= 2 && artistCodeRegex.matches(cleanTokens.first())) {
            val code = cleanTokens.first().uppercase(Locale.US)
            val matchedByCode = existingArtists.firstOrNull { it.artistCode.equals(code, ignoreCase = true) }
            if (matchedByCode != null) {
                val titleTokens = cleanTokens.drop(1)
                return ParsedAudioFilename(
                    originalFilename = trimmedRaw,
                    title = formatTitle(titleTokens),
                    artistName = matchedByCode.name.trim(),
                    matchedArtistId = matchedByCode.id,
                    matchedArtistCode = matchedByCode.artistCode,
                    confidence = ArtistMatchConfidence.HIGH,
                    matchSource = ArtistMatchSource.ARTIST_CODE,
                    needsReview = false,
                    removedSuffixes = removedSuffixes
                )
            }
        }

        // 4. Match longest existing VISHIFY Artist prefix (supports john-blaq-*, john_blaq_*, john blaq *, johnblaq-*)
        val prefixMatch = findLongestArtistPrefixMatch(cleanTokens, aliases)
        if (prefixMatch != null) {
            val (matches, consumedTokenCount) = prefixMatch
            val titleTokens = cleanTokens.drop(consumedTokenCount)
            val uniqueArtists = matches.map { it.artist }.distinctBy { it.id }

            if (uniqueArtists.size == 1 && titleTokens.isNotEmpty()) {
                val best = matches.first()
                return ParsedAudioFilename(
                    originalFilename = trimmedRaw,
                    title = formatTitle(titleTokens),
                    artistName = best.artist.name.trim(),
                    matchedArtistId = best.artist.id,
                    matchedArtistCode = best.artist.artistCode,
                    confidence = ArtistMatchConfidence.HIGH,
                    matchSource = if (best.isPrimaryName) ArtistMatchSource.CATALOGUE_EXACT_PREFIX else ArtistMatchSource.CATALOGUE_ALIAS,
                    needsReview = false,
                    removedSuffixes = removedSuffixes
                )
            }

            if (uniqueArtists.size > 1 && titleTokens.isNotEmpty()) {
                return ParsedAudioFilename(
                    originalFilename = trimmedRaw,
                    title = formatTitle(titleTokens),
                    artistName = uniqueArtists.first().name.trim(),
                    confidence = ArtistMatchConfidence.LOW,
                    matchSource = ArtistMatchSource.CATALOGUE_ALIAS,
                    needsReview = true,
                    removedSuffixes = removedSuffixes,
                    candidateArtists = uniqueArtists,
                    note = "Ambiguous artist prefix matched ${uniqueArtists.size} artists. Please select one."
                )
            }
        }

        // 5. Fallback: if filename has NO exact catalogue match, check explicit batch default artist first!
        //    (Never overrides a valid artist detected in steps 1–4.)
        if (normalizedExplicitDefault.isNotBlank()) {
            val titleText = formatTitle(cleanTokens)
            return ParsedAudioFilename(
                originalFilename = trimmedRaw,
                title = titleText,
                artistName = resolvedDefaultArtistObj?.name?.trim() ?: normalizedExplicitDefault,
                matchedArtistId = resolvedDefaultArtistObj?.id,
                matchedArtistCode = resolvedDefaultArtistObj?.artistCode,
                confidence = ArtistMatchConfidence.MEDIUM,
                matchSource = ArtistMatchSource.BATCH_DEFAULT,
                needsReview = false,
                removedSuffixes = removedSuffixes,
                candidateArtists = suggestPrefixFuzzyArtists(cleanTokens, existingArtists),
                note = "Used batch default artist (no catalogue artist prefix matched filename)."
            )
        }

        // 6. Fuzzy prefix suggestions (e.g., minor spelling error like "john-blak-follow.mp3") -> Review required!
        val fuzzySuggestion = findBestFuzzyPrefixSuggestion(cleanTokens, aliases)
        if (fuzzySuggestion != null) {
            val (suggestedArtist, consumedCount) = fuzzySuggestion
            val titleTokens = cleanTokens.drop(consumedCount)
            if (titleTokens.isNotEmpty()) {
                return ParsedAudioFilename(
                    originalFilename = trimmedRaw,
                    title = formatTitle(titleTokens),
                    artistName = suggestedArtist.name.trim(),
                    confidence = ArtistMatchConfidence.LOW,
                    matchSource = ArtistMatchSource.CATALOGUE_ALIAS,
                    needsReview = true,
                    removedSuffixes = removedSuffixes,
                    candidateArtists = listOf(suggestedArtist),
                    note = "Possible match for '${suggestedArtist.name}'. Confirm or pick the right artist."
                )
            }
        }

        // 7. No reliable artist found — do NOT blindly assume the first two words are the artist!
        return ParsedAudioFilename(
            originalFilename = trimmedRaw,
            title = formatTitle(cleanTokens),
            artistName = "",
            confidence = ArtistMatchConfidence.NONE,
            matchSource = ArtistMatchSource.NONE,
            needsReview = true,
            removedSuffixes = removedSuffixes,
            candidateArtists = suggestPrefixFuzzyArtists(cleanTokens, existingArtists),
            note = "No artist recognized in filename. Select an artist or set a batch default."
        )
    }

    internal fun stripAudioExtension(fileName: String): String {
        val lastDot = fileName.lastIndexOf('.')
        if (lastDot <= 0) return fileName
        val ext = fileName.substring(lastDot + 1).lowercase(Locale.US)
        return if (ext in knownAudioExtensions || ext.length in 2..4) {
            fileName.substring(0, lastDot)
        } else {
            fileName
        }
    }

    internal fun tokenize(raw: String): List<String> {
        val folded = foldToAsciiLower(raw)
            .replace("'", "")
            .replace("\u2019", "")
            .replace("&", " and ")
            .replace(Regex("[^a-z0-9]+"), " ")
            .trim()
        if (folded.isEmpty()) return emptyList()
        return folded.split(Regex("\\s+")).filter { it.isNotBlank() }
    }

    internal fun stripTrailingNoiseSuffixes(tokens: List<String>): Pair<List<String>, List<String>> {
        val remaining = tokens.toMutableList()
        val removed = mutableListOf<String>()
        var changed = true
        while (changed && remaining.isNotEmpty()) {
            changed = false
            for (pattern in trailingSuffixPatterns) {
                if (remaining.size > pattern.size) {
                    val tail = remaining.subList(remaining.size - pattern.size, remaining.size)
                    if (tail == pattern) {
                        removed.add(0, tail.joinToString(" "))
                        repeat(pattern.size) { remaining.removeAt(remaining.lastIndex) }
                        changed = true
                        break
                    }
                }
            }
        }
        return remaining to removed
    }

    private fun buildArtistAliasIndex(artists: List<Artist>): List<IndexedArtistAlias> {
        val index = mutableListOf<IndexedArtistAlias>()
        artists.forEach { artist ->
            val rawName = artist.name.trim()
            if (rawName.isBlank()) return@forEach

            // Primary name without parenthetical aliases
            val primaryBase = rawName.replace(parenthesisContentRegex, " ").trim()
            val primaryTokens = tokenize(if (primaryBase.isNotBlank()) primaryBase else rawName)
            if (primaryTokens.isNotEmpty()) {
                index.add(
                    IndexedArtistAlias(
                        artist = artist,
                        tokens = primaryTokens,
                        compactSlug = primaryTokens.joinToString(""),
                        isPrimaryName = true
                    )
                )
            }

            // Full name with parenthetical content flattened (if different)
            val fullTokens = tokenize(rawName)
            if (fullTokens.isNotEmpty() && fullTokens != primaryTokens) {
                index.add(
                    IndexedArtistAlias(
                        artist = artist,
                        tokens = fullTokens,
                        compactSlug = fullTokens.joinToString(""),
                        isPrimaryName = false
                    )
                )
            }

            // Parenthetical aliases (e.g., "John Blaq (JB)" -> "jb")
            parenthesisContentRegex.findAll(rawName).forEach { match ->
                val aliasText = (match.groupValues[1].ifBlank { match.groupValues[2] }).trim()
                val aliasTokens = tokenize(aliasText)
                if (aliasTokens.isNotEmpty()) {
                    index.add(
                        IndexedArtistAlias(
                            artist = artist,
                            tokens = aliasTokens,
                            compactSlug = aliasTokens.joinToString(""),
                            isPrimaryName = false
                        )
                    )
                }
            }

            // Also index slug with common leading "the" dropped (e.g., "The Band" -> "band")
            if (primaryTokens.size >= 2 && primaryTokens.first() == "the") {
                val dropped = primaryTokens.drop(1)
                index.add(
                    IndexedArtistAlias(
                        artist = artist,
                        tokens = dropped,
                        compactSlug = dropped.joinToString(""),
                        isPrimaryName = false
                    )
                )
            }
        }
        return index.sortedByDescending { it.tokens.size }
    }

    private fun matchExactAlias(
        tokens: List<String>,
        aliases: List<IndexedArtistAlias>
    ): List<IndexedArtistAlias> {
        if (tokens.isEmpty()) return emptyList()
        val compact = tokens.joinToString("")
        return aliases.filter { it.tokens == tokens || (compact.length >= 4 && it.compactSlug == compact) }
    }

    private fun findLongestArtistPrefixMatch(
        fileTokens: List<String>,
        aliases: List<IndexedArtistAlias>
    ): Pair<List<IndexedArtistAlias>, Int>? {
        if (fileTokens.size < 2) return null

        // 1. Multi-token / single-token exact prefix (longest match wins, leaving >= 1 title token)
        val maxPrefix = fileTokens.size - 1
        for (len in maxPrefix downTo 1) {
            val prefix = fileTokens.subList(0, len)
            val compactPrefix = prefix.joinToString("")
            val matches = aliases.filter { alias ->
                (alias.tokens.size == len && alias.tokens == prefix) ||
                    (compactPrefix.length >= 4 && alias.compactSlug == compactPrefix)
            }
            if (matches.isNotEmpty()) {
                return matches to len
            }
        }
        return null
    }

    private fun findBestFuzzyPrefixSuggestion(
        fileTokens: List<String>,
        aliases: List<IndexedArtistAlias>
    ): Pair<Artist, Int>? {
        if (fileTokens.size < 2) return null
        val maxPrefix = minOf(4, fileTokens.size - 1)
        var best: Triple<Artist, Int, Int>? = null // artist, tokenCount, distance
        for (len in maxPrefix downTo 1) {
            val prefixCompact = fileTokens.subList(0, len).joinToString("")
            if (prefixCompact.length < 5) continue
            for (alias in aliases) {
                if (kotlin.math.abs(alias.compactSlug.length - prefixCompact.length) > 1) continue
                val dist = levenshtein(prefixCompact, alias.compactSlug)
                val maxAllowed = if (alias.compactSlug.length >= 8) 2 else 1
                if (dist in 1..maxAllowed) {
                    if (best == null || dist < best.third) {
                        best = Triple(alias.artist, len, dist)
                    }
                }
            }
        }
        return best?.let { it.first to it.second }
    }

    private fun suggestFuzzyArtists(
        queryTokens: List<String>,
        artists: List<Artist>
    ): List<Artist> {
        val compact = queryTokens.joinToString("")
        if (compact.length < 2) return emptyList()
        return artists
            .mapNotNull { artist ->
                val aCompact = tokenize(artist.name).joinToString("")
                if (aCompact.isEmpty()) return@mapNotNull null
                val score = when {
                    aCompact.contains(compact) || compact.contains(aCompact) -> 0
                    else -> levenshtein(compact, aCompact)
                }
                if (score <= 3) artist to score else null
            }
            .sortedBy { it.second }
            .take(5)
            .map { it.first }
    }

    private fun suggestPrefixFuzzyArtists(
        fileTokens: List<String>,
        artists: List<Artist>
    ): List<Artist> {
        val probe = fileTokens.take(2)
        return suggestFuzzyArtists(probe, artists)
    }

    fun resolveUniqueArtistByNormalizedName(name: String, existingArtists: List<Artist>): Artist? {
        val target = tokenize(name)
        if (target.isEmpty()) return null
        val compact = target.joinToString("")
        val matches = existingArtists.filter {
            val aTokens = tokenize(it.name)
            aTokens == target || (compact.length >= 4 && aTokens.joinToString("") == compact)
        }
        return matches.singleOrNull()
    }

    private fun formatTitle(tokens: List<String>): String {
        if (tokens.isEmpty()) return ""
        return tokens.mapIndexed { idx, tok ->
            val lower = tok.lowercase(Locale.US)
            if (idx > 0 && idx < tokens.lastIndex && lower in lowercaseTitleWords) {
                lower
            } else {
                lower.replaceFirstChar { ch ->
                    if (ch.isLowerCase()) ch.titlecase(Locale.US) else ch.toString()
                }
            }
        }.joinToString(" ").take(120)
    }

    private fun foldToAsciiLower(raw: String): String {
        val decomposed = Normalizer.normalize(raw, Normalizer.Form.NFD)
        return decomposed
            .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
            .lowercase(Locale.US)
    }

    private fun levenshtein(a: String, b: String): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length
        var prev = IntArray(b.length + 1) { it }
        var curr = IntArray(b.length + 1)
        for (i in 1..a.length) {
            curr[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                curr[j] = minOf(
                    curr[j - 1] + 1,
                    prev[j] + 1,
                    prev[j - 1] + cost
                )
            }
            val tmp = prev
            prev = curr
            curr = tmp
        }
        return prev[b.length]
    }
}
