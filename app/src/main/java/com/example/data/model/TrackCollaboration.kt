package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.firestore.IgnoreExtraProperties

enum class ArtistRole(val value: String, val label: String) {
    PRIMARY("primary", "Primary Artist"),
    FEATURED("featured", "Featured Artist"),
    COLLABORATOR("collaborator", "Collaborating Artist");

    companion object {
        fun fromRaw(raw: String?): ArtistRole {
            val cleaned = raw?.trim()?.lowercase().orEmpty()
            return entries.firstOrNull {
                it.value == cleaned ||
                    it.name.equals(cleaned, ignoreCase = true) ||
                    (cleaned.startsWith("feat") && it == FEATURED) ||
                    (cleaned.startsWith("collab") && it == COLLABORATOR)
            } ?: PRIMARY
        }
    }
}

@Keep
@IgnoreExtraProperties
data class TrackArtistCredit(
    val artistId: String = "",
    val artistName: String = "",
    val artistRole: String = ArtistRole.PRIMARY.value,
    val displayOrder: Int = 0,
    val artistCode: String? = null
) {
    val parsedRole: ArtistRole
        get() = ArtistRole.fromRaw(artistRole)

    val isPrimary: Boolean
        get() = parsedRole == ArtistRole.PRIMARY

    fun toMap(): Map<String, Any> = buildMap {
        put("artistId", artistId.trim().take(128))
        put("artistName", artistName.trim().take(100))
        put("artistRole", parsedRole.value)
        put("displayOrder", displayOrder.coerceAtLeast(0))
        artistCode?.trim()?.takeIf { it.isNotBlank() }?.let {
            put("artistCode", it.uppercase().take(32))
        }
    }

    companion object {
        fun fromMap(map: Map<*, *>): TrackArtistCredit? {
            val id = (map["artistId"] as? String).orEmpty().trim()
            val name = (map["artistName"] as? String).orEmpty().trim()
            if (id.isBlank() && name.isBlank()) return null
            val role = ArtistRole.fromRaw(map["artistRole"] as? String).value
            val order = (map["displayOrder"] as? Number)?.toInt() ?: 0
            val code = (map["artistCode"] as? String)?.trim()?.takeIf { it.isNotBlank() }
            return TrackArtistCredit(
                artistId = id,
                artistName = name,
                artistRole = role,
                displayOrder = order.coerceAtLeast(0),
                artistCode = code
            )
        }
    }
}

object TrackArtistFormatter {

    /**
     * Ensures:
     * - No duplicate artist IDs (or duplicate normalized names when ID is empty).
     * - Exactly one PRIMARY artist when list is non-empty.
     * - Primary artist always placed at displayOrder 0, followed by collaborators and featured artists.
     */
    fun normalizeCredits(rawCredits: List<TrackArtistCredit>): List<TrackArtistCredit> {
        if (rawCredits.isEmpty()) return emptyList()
        val deduped = LinkedHashMap<String, TrackArtistCredit>()
        for (credit in rawCredits) {
            val key = credit.artistId.trim().lowercase().ifBlank {
                "name:${credit.artistName.trim().lowercase()}"
            }
            if (key == "name:" || key.isBlank()) continue
            if (!deduped.containsKey(key)) {
                deduped[key] = credit
            }
        }
        val items = deduped.values.toMutableList()
        if (items.isEmpty()) return emptyList()

        val primaryIdx = items.indexOfFirst { it.isPrimary }.takeIf { it >= 0 } ?: 0
        val primary = items[primaryIdx].copy(artistRole = ArtistRole.PRIMARY.value)
        val others = items.mapIndexedNotNull { idx, item ->
            if (idx == primaryIdx) null
            else if (item.isPrimary) item.copy(artistRole = ArtistRole.COLLABORATOR.value)
            else item
        }.sortedWith(
            compareBy<TrackArtistCredit> {
                if (it.parsedRole == ArtistRole.COLLABORATOR) 0 else 1
            }.thenBy { it.displayOrder }
        )

        return (listOf(primary) + others).mapIndexed { index, credit ->
            credit.copy(displayOrder = index)
        }
    }

    /**
     * Formats multi-artist credits cleanly:
     * - Single artist: "Artist One"
     * - Primary + Featured: "Artist One feat. Artist Two"
     * - Primary + Collaborator(s): "Artist One & Artist Two" or "Artist One, Artist Two & Artist Three"
     * - Primary + Collaborator + Featured: "Artist One, Artist Two feat. Artist Three"
     */
    fun formatDisplayNames(
        credits: List<TrackArtistCredit>,
        fallbackArtistName: String = ""
    ): String {
        val normalized = normalizeCredits(credits).filter { it.artistName.isNotBlank() }
        if (normalized.isEmpty()) return fallbackArtistName.trim()

        val primary = normalized.first()
        val collaborators = normalized.drop(1).filter { it.parsedRole == ArtistRole.COLLABORATOR }
        val featured = normalized.drop(1).filter { it.parsedRole == ArtistRole.FEATURED }

        val baseNames = (listOf(primary.artistName.trim()) + collaborators.map { it.artistName.trim() })
        val featuredNames = featured.map { it.artistName.trim() }

        val basePart = when {
            featuredNames.isNotEmpty() -> baseNames.joinToString(", ")
            else -> joinWithAmpersand(baseNames)
        }
        return if (featuredNames.isEmpty()) {
            basePart
        } else {
            "$basePart feat. ${joinWithAmpersand(featuredNames)}"
        }
    }

    private fun joinWithAmpersand(names: List<String>): String = when (names.size) {
        0 -> ""
        1 -> names[0]
        2 -> "${names[0]} & ${names[1]}"
        else -> names.dropLast(1).joinToString(", ") + " & " + names.last()
    }

    /**
     * Resolves a single or multi-artist track's effective credit list without modifying IDs.
     */
    fun creditsForTrack(track: Track): List<TrackArtistCredit> {
        if (track.artists.isNotEmpty()) {
            return normalizeCredits(track.artists)
        }
        val legacyId = track.primaryArtistId?.takeIf { it.isNotBlank() }
            ?: track.artistId?.takeIf { it.isNotBlank() }
            ?: ""
        val legacyName = track.artistName.trim()
        if (legacyId.isBlank() && legacyName.isBlank()) return emptyList()
        return listOf(
            TrackArtistCredit(
                artistId = legacyId,
                artistName = legacyName,
                artistRole = ArtistRole.PRIMARY.value,
                displayOrder = 0,
                artistCode = track.artistCode
            )
        )
    }

    /**
     * Returns true if the given artist is associated with the track as Primary, Featured, or Collaborator.
     * Supports backward compatibility for legacy single-artist tracks stored only by artistId or artistName.
     */
    fun trackIncludesArtist(
        track: Track,
        artistId: String?,
        artistName: String?
    ): Boolean {
        val cleanId = artistId?.trim().orEmpty()
        val cleanName = artistName?.trim()?.lowercase().orEmpty()

        if (cleanId.isNotEmpty()) {
            if (track.primaryArtistId?.trim() == cleanId || track.artistId?.trim() == cleanId) return true
            if (track.artists.any { it.artistId.trim() == cleanId }) return true
        }
        if (cleanName.isNotEmpty()) {
            if (track.artistName.trim().lowercase() == cleanName) return true
            if (track.artists.any { it.artistName.trim().lowercase() == cleanName }) return true
            // Fallback for legacy comma/feat. strings when artistId wasn't stored
            val normalizedTrackArtist = track.artistName.lowercase()
            if (track.artists.isEmpty() && track.artistId.isNullOrBlank()) {
                val tokens = splitLegacyCollaboratorNames(normalizedTrackArtist)
                if (tokens.any { it == cleanName }) return true
            }
        }
        return false
    }

    /**
     * Promotes a specific artist to PRIMARY role while demoting the previous primary to COLLABORATOR.
     */
    fun setPrimaryArtist(
        credits: List<TrackArtistCredit>,
        targetArtistId: String
    ): List<TrackArtistCredit> {
        if (credits.isEmpty()) return emptyList()
        val updated = credits.map { credit ->
            when {
                credit.artistId == targetArtistId -> credit.copy(artistRole = ArtistRole.PRIMARY.value)
                credit.isPrimary -> credit.copy(artistRole = ArtistRole.COLLABORATOR.value)
                else -> credit
            }
        }
        return normalizeCredits(updated)
    }

    /**
     * Changes an artist's role. Assigning PRIMARY automatically demotes the previous primary.
     */
    fun changeArtistRole(
        credits: List<TrackArtistCredit>,
        targetArtistId: String,
        newRole: ArtistRole
    ): List<TrackArtistCredit> {
        if (newRole == ArtistRole.PRIMARY) {
            return setPrimaryArtist(credits, targetArtistId)
        }
        val target = credits.firstOrNull { it.artistId == targetArtistId } ?: return credits
        // Prevent removing the sole primary without assigning another primary first
        if (target.isPrimary && credits.count { it.isPrimary } <= 1) {
            return credits
        }
        return normalizeCredits(
            credits.map { credit ->
                if (credit.artistId == targetArtistId) credit.copy(artistRole = newRole.value) else credit
            }
        )
    }

    /**
     * Parses semicolon, pipe, comma, or ampersand separated artist names from CSV columns
     * such as featured_artists or collaborating_artists.
     */
    fun parseCsvArtistList(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.split(Regex("""[;|,]|\s+&\s+|\s+feat\.?\s+|\s+ft\.?\s+""", RegexOption.IGNORE_CASE))
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinctBy { it.lowercase() }
    }

    private fun splitLegacyCollaboratorNames(raw: String): List<String> =
        raw.split(Regex("""\s+(?:feat\.?|ft\.?|x|&|and)\s+|,""", RegexOption.IGNORE_CASE))
            .map { it.trim() }
            .filter { it.isNotBlank() }
}
