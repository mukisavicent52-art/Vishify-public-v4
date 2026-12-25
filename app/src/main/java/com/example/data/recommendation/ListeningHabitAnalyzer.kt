package com.example.data.recommendation

import com.example.data.model.LikedTrack
import com.example.data.model.ListeningHistoryEntry
import com.example.data.model.RecentSearch
import com.example.data.model.Track

data class SuggestedTrack(
    val track: Track,
    val reason: String,
    val isLocalAsset: Boolean,
    val isDownloaded: Boolean,
    val matchPercent: Int
)

data class SuggestedForYouState(
    val topGenres: List<String> = emptyList(),
    val topArtists: List<String> = emptyList(),
    val localTrackCount: Int = 0,
    val hasHabitSignals: Boolean = false,
    val suggestions: List<SuggestedTrack> = emptyList()
)

object ListeningHabitAnalyzer {

    private val localUgandanGenres = setOf(
        "afrobeat",
        "kadongo kamu",
        "gospel",
        "dancehall",
        "hip-hop",
        "lugaflow",
        "amapiano",
        "ugandan"
    )

    private data class ScoredCandidate(
        val track: Track,
        val score: Double,
        val reason: String,
        val isLocalAsset: Boolean,
        val isDownloaded: Boolean,
        val habitMatchSignal: Double
    )

    fun analyze(
        publicTracks: List<Track>,
        userUploads: List<Track>,
        downloadedTracks: List<Track>,
        downloadedIds: Set<String>,
        listeningHistory: List<ListeningHistoryEntry>,
        likedTracks: List<LikedTrack>,
        recentSearches: List<RecentSearch>,
        currentUserId: String,
        selectedGenre: String = "All",
        limit: Int = 10
    ): SuggestedForYouState {
        val mergedPool = (downloadedTracks + userUploads + publicTracks)
            .distinctBy { it.id }
        if (mergedPool.isEmpty()) return SuggestedForYouState()

        val trackById = mergedPool.associateBy { it.id }
        val sortedHistory = listeningHistory
            .sortedByDescending { it.playedAt?.toDate()?.time ?: 0L }

        val genreScores = mutableMapOf<String, Double>()
        val genreDisplayNames = mutableMapOf<String, String>()
        val artistScores = mutableMapOf<String, Double>()
        val artistDisplayNames = mutableMapOf<String, String>()

        fun addGenreWeight(rawGenre: String?, weight: Double) {
            val clean = rawGenre?.trim().orEmpty()
            if (clean.isEmpty()) return
            val key = clean.lowercase()
            genreScores[key] = (genreScores[key] ?: 0.0) + weight
            genreDisplayNames.putIfAbsent(key, clean)
        }

        fun addArtistWeight(rawArtist: String?, weight: Double) {
            val clean = rawArtist?.trim().orEmpty()
            if (clean.isEmpty()) return
            val key = clean.lowercase()
            artistScores[key] = (artistScores[key] ?: 0.0) + weight
            artistDisplayNames.putIfAbsent(key, clean)
        }

        sortedHistory.forEachIndexed { index, entry ->
            val recencyWeight = when {
                index < 3 -> 4.0
                index < 8 -> 2.5
                else -> 1.2
            }
            addArtistWeight(entry.artistName, recencyWeight)
            addGenreWeight(trackById[entry.trackId]?.genre, recencyWeight)
        }

        likedTracks.forEach { liked ->
            addGenreWeight(liked.genre, 3.5)
            addArtistWeight(liked.artistName, 3.5)
        }

        val searchTokens = recentSearches
            .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
            .mapNotNull { it.query.trim().lowercase().takeIf { q -> q.length >= 2 } }
            .distinct()
            .take(8)

        val hasHabitSignals = sortedHistory.isNotEmpty() || likedTracks.isNotEmpty() || searchTokens.isNotEmpty()
        val veryRecentTrackIds = sortedHistory.take(2).map { it.trackId }.toSet()

        val filteredCandidates = mergedPool.filter { track ->
            val playable = track.audioUrl.isNotBlank() || track.id in downloadedIds
            val matchesGenre = selectedGenre.equals("All", ignoreCase = true) ||
                track.genre.equals(selectedGenre, ignoreCase = true)
            playable && matchesGenre
        }
        if (filteredCandidates.isEmpty()) {
            return SuggestedForYouState(
                topGenres = genreScores.entries.sortedByDescending { it.value }.take(3).mapNotNull { genreDisplayNames[it.key] },
                topArtists = artistScores.entries.sortedByDescending { it.value }.take(2).mapNotNull { artistDisplayNames[it.key] },
                hasHabitSignals = hasHabitSignals
            )
        }

        val scored = filteredCandidates.map { track ->
            val isDownloaded = track.id in downloadedIds
            val isUserUpload = currentUserId.isNotBlank() && track.uploaderId == currentUserId
            val isFileUri = track.audioUrl.startsWith("file://") || track.audioUrl.startsWith("/")
            val isLocalAsset = isDownloaded || isUserUpload || isFileUri

            val genreKey = track.genre.trim().lowercase()
            val artistKey = track.artistName.trim().lowercase()

            val genreAffinity = (genreScores[genreKey] ?: 0.0) * 3.0
            val artistAffinity = (artistScores[artistKey] ?: 0.0) * 3.5
            val searchMatched = searchTokens.any { token ->
                track.title.contains(token, ignoreCase = true) ||
                    track.artistName.contains(token, ignoreCase = true) ||
                    track.genre.contains(token, ignoreCase = true)
            }
            val searchBoost = if (searchMatched) 4.0 else 0.0

            val localPriorityBoost = when {
                isDownloaded -> 5.0
                isUserUpload -> 4.0
                isFileUri -> 3.5
                genreKey in localUgandanGenres -> 1.8
                else -> 0.5
            }
            val editorialBoost = (if (track.featured) 1.0 else 0.0) + (if (track.trending) 1.0 else 0.0)
            val noveltyAdjustment = when {
                !hasHabitSignals -> 0.0
                filteredCandidates.size > 3 && track.id in veryRecentTrackIds -> -3.5
                track.id !in veryRecentTrackIds -> 2.0
                else -> 0.0
            }

            val habitSignal = genreAffinity + artistAffinity + searchBoost
            val totalScore = habitSignal + localPriorityBoost + editorialBoost + noveltyAdjustment

            val cleanGenre = track.genre.trim().ifEmpty { "Local" }
            val reason = when {
                isDownloaded && artistAffinity > 0.0 -> "Offline track • Frequent ${track.artistName} listener"
                isDownloaded && genreAffinity > 0.0 -> "Saved offline • Fits your $cleanGenre habit"
                isUserUpload && genreAffinity > 0.0 -> "Your upload • Matches $cleanGenre habit"
                artistAffinity > 0.0 && genreAffinity > 0.0 -> "Inspired by your ${track.artistName} plays"
                artistAffinity > 0.0 -> "Because you listen to ${track.artistName}"
                genreAffinity > 0.0 -> "Matches your $cleanGenre listening habit"
                searchMatched -> "Related to your recent search"
                isDownloaded -> "Saved locally on your device"
                isUserUpload -> "From your local uploads"
                else -> "Local $cleanGenre pick"
            }

            ScoredCandidate(
                track = track,
                score = totalScore,
                reason = reason,
                isLocalAsset = isLocalAsset,
                isDownloaded = isDownloaded,
                habitMatchSignal = habitSignal
            )
        }.sortedWith(
            compareByDescending<ScoredCandidate> { it.score }
                .thenByDescending { it.isLocalAsset }
                .thenByDescending { it.track.featured || it.track.trending }
                .thenByDescending { it.track.createdAt?.toDate()?.time ?: 0L }
        ).take(limit)

        val maxHabitSignal = scored.maxOfOrNull { it.habitMatchSignal }?.coerceAtLeast(1.0) ?: 1.0

        val suggestions = scored.map { candidate ->
            val pct = if (!hasHabitSignals || candidate.habitMatchSignal <= 0.0) {
                0
            } else {
                val ratio = (candidate.habitMatchSignal / maxHabitSignal).coerceIn(0.0, 1.0)
                (74 + (ratio * 25.0)).toInt().coerceIn(74, 99)
            }
            SuggestedTrack(
                track = candidate.track,
                reason = candidate.reason,
                isLocalAsset = candidate.isLocalAsset,
                isDownloaded = candidate.isDownloaded,
                matchPercent = pct
            )
        }

        val topGenres = genreScores.entries
            .sortedByDescending { it.value }
            .take(3)
            .mapNotNull { genreDisplayNames[it.key] }

        val topArtists = artistScores.entries
            .sortedByDescending { it.value }
            .take(2)
            .mapNotNull { artistDisplayNames[it.key] }

        return SuggestedForYouState(
            topGenres = topGenres,
            topArtists = topArtists,
            localTrackCount = suggestions.count { it.isLocalAsset },
            hasHabitSignals = hasHabitSignals,
            suggestions = suggestions
        )
    }
}
