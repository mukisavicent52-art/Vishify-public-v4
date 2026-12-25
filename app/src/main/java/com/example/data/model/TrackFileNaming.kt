package com.example.data.model

import android.content.Context
import com.example.R

object TrackFileNaming {
    const val DEFAULT_APP_NAME = "Vishify UG"

    fun resolveAppName(context: Context): String {
        return runCatching { context.getString(R.string.app_name) }
            .getOrNull()
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: DEFAULT_APP_NAME
    }

    fun buildBrandedAudioFileName(
        appName: String = DEFAULT_APP_NAME,
        title: String?,
        artistName: String? = null,
        extension: String = "mp3",
        fallbackFileName: String? = null
    ): String {
        val cleanApp = sanitizeSegment(appName, maxLen = 32).ifBlank { DEFAULT_APP_NAME }
        val rawFallbackTitle = fallbackFileName
            ?.substringAfterLast('/')
            ?.substringAfterLast('\\')
            ?.substringBeforeLast('.')
            ?.replace('_', ' ')
            ?.trim()
        val rawTitle = title?.trim()?.takeIf { it.isNotEmpty() }
            ?: rawFallbackTitle?.takeIf { it.isNotEmpty() }
            ?: "Track"
        val cleanTitle = sanitizeSegment(rawTitle, maxLen = 56).ifBlank { "Track" }
        val cleanArtist = sanitizeSegment(artistName.orEmpty(), maxLen = 40)

        val prefixedBase = if (startsWithAppBrand(cleanTitle, cleanApp)) {
            cleanTitle
        } else {
            "$cleanApp - $cleanTitle"
        }

        val fullBase = if (cleanArtist.isNotBlank() && !containsSegment(prefixedBase, cleanArtist)) {
            "$prefixedBase - $cleanArtist"
        } else {
            prefixedBase
        }

        val cleanExt = normalizeExtension(extension, defaultExt = "mp3")
        return "$fullBase.$cleanExt"
    }

    fun buildBrandedCoverFileName(
        appName: String = DEFAULT_APP_NAME,
        title: String?,
        extension: String = "jpg",
        fallbackFileName: String? = null
    ): String {
        val cleanApp = sanitizeSegment(appName, maxLen = 32).ifBlank { DEFAULT_APP_NAME }
        val rawFallbackTitle = fallbackFileName
            ?.substringAfterLast('/')
            ?.substringAfterLast('\\')
            ?.substringBeforeLast('.')
            ?.replace('_', ' ')
            ?.trim()
        val rawTitle = title?.trim()?.takeIf { it.isNotEmpty() }
            ?: rawFallbackTitle?.takeIf { it.isNotEmpty() }
            ?: "Cover"
        val cleanTitle = sanitizeSegment(rawTitle, maxLen = 52).ifBlank { "Cover" }
        val prefixedBase = if (startsWithAppBrand(cleanTitle, cleanApp)) {
            cleanTitle
        } else {
            "$cleanApp - $cleanTitle"
        }
        val cleanExt = normalizeExtension(extension, defaultExt = "jpg")
        return "$prefixedBase Cover.$cleanExt"
    }

    fun sanitizeMultipartSafeFileName(fileName: String): String {
        val dotIdx = fileName.lastIndexOf('.')
        val hasExt = dotIdx > 0 && dotIdx < fileName.length - 1
        val rawBase = if (hasExt) fileName.substring(0, dotIdx) else fileName
        val rawExt = if (hasExt) fileName.substring(dotIdx + 1) else ""

        val safeBase = rawBase
            .replace(Regex("[^A-Za-z0-9 ._()-]"), "_")
            .replace(Regex("\\s+"), " ")
            .trim(' ', '.', '_')
            .take(100)
            .ifBlank { "${DEFAULT_APP_NAME} - Track" }

        val safeExt = rawExt
            .lowercase()
            .replace(Regex("[^a-z0-9]"), "")
            .take(8)

        return if (safeExt.isNotEmpty()) "$safeBase.$safeExt" else safeBase
    }

    fun extractFileNameFromPath(path: String?): String? {
        val trimmed = path?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val normalized = trimmed.substringBefore('?').substringBefore('#')
        val candidate = normalized.substringAfterLast('/').substringAfterLast('\\').trim()
        return candidate.takeIf { it.isNotEmpty() }
    }

    private fun startsWithAppBrand(value: String, appName: String): Boolean {
        return value.equals(appName, ignoreCase = true) ||
            value.startsWith("$appName -", ignoreCase = true) ||
            value.startsWith("${appName}_", ignoreCase = true)
    }

    private fun containsSegment(haystack: String, needle: String): Boolean {
        return haystack.contains(needle, ignoreCase = true)
    }

    private fun sanitizeSegment(raw: String, maxLen: Int): String {
        return raw
            .replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim(' ', '.', '-', '_')
            .take(maxLen)
            .trim()
    }

    private fun normalizeExtension(rawExt: String?, defaultExt: String): String {
        val cleaned = rawExt.orEmpty()
            .trim()
            .removePrefix(".")
            .lowercase()
            .replace(Regex("[^a-z0-9]"), "")
            .take(8)
        return cleaned.ifBlank { defaultExt }
    }
}
