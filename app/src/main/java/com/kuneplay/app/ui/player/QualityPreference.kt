package com.kuneplay.app.ui.player

import com.kuneplay.app.ui.details.downloads.DownloadTokens

/**
 * Maps the "Default stream quality" preference ("Auto", "1080p", "720p", "480p", ...)
 * to a target vertical resolution, defaulting "Auto" to 1080 to match auto-play scoring.
 */
fun qualityPreferenceHeight(pref: String): Int = when {
    pref.contains("4K", ignoreCase = true) || pref.contains("2160", ignoreCase = true) -> 2160
    pref.contains("1440", ignoreCase = true) || pref.contains("2K", ignoreCase = true) -> 1440
    pref.contains("720", ignoreCase = true) -> 720
    pref.contains("480", ignoreCase = true) -> 480
    pref.contains("360", ignoreCase = true) -> 360
    else -> 1080
}

/**
 * Explicit target height from "Default stream quality", or null when set to "Auto".
 */
fun explicitQualityPreferenceHeight(pref: String): Int? =
    if (pref.isBlank() || pref.equals("Auto", ignoreCase = true)) null else qualityPreferenceHeight(pref)

/**
 * Resolves a stream's vertical height using the hardened resolution extractor and
 * boundary-safe parser (ignoring noise like "1440MB", "4KHDHub", "DS4K", and "HDR").
 */
internal fun streamHeightFromMetadata(
    quality: String?,
    fallbackName: String? = null,
    fallbackTitle: String? = null
): Int {
    val combinedFallback = listOfNotNull(fallbackName, fallbackTitle)
        .filter { it.isNotBlank() }
        .joinToString(" ")
        .takeIf { it.isNotBlank() }
    val resolvedLabel = DownloadTokens.extractResolution(quality, combinedFallback)
        ?: combinedFallback
        ?: quality
        ?: return 0
    return parseResolutionHeightFromMeta(resolvedLabel)
}
