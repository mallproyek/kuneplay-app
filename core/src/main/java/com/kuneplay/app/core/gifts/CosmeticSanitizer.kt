package com.kuneplay.app.core.gifts

import java.net.URI

object CosmeticSanitizer {
    private val HEX_COLOR_REGEX = Regex("^#[0-9A-Fa-f]{6}([0-9A-Fa-f]{2})?$")
    private val KEY_REGEX = Regex("^[a-z0-9][a-z0-9._:-]{1,62}[a-z0-9]$")
    private val IPV4_LITERAL_REGEX = Regex("^\\d{1,3}(\\.\\d{1,3}){3}$")

    private val ALLOWED_REMOTE_HOSTS: Set<String> = buildSet {
        add("raw.githubusercontent.com")
        listOf(
            com.kuneplay.app.core.BuildConfig.STATIC_CATALOG_BASE_URL,
            com.kuneplay.app.core.BuildConfig.GIFT_WORKER_BASE_URL,
        ).forEach { raw ->
            val h = runCatching { if (raw.isBlank()) "" else URI(raw.trim()).host.orEmpty() }
                .getOrDefault("").lowercase().trimEnd('.')
            if (h.isNotEmpty()) add(h)
        }
    }

    private val ALLOWED_REMOTE_HOST_SUFFIXES = listOf(
        ".supabase.co",
    )

    fun sanitizeHexColor(raw: String?, fallback: String = "#46D2FF"): String {
        val trimmed = raw?.trim().orEmpty()
        return if (HEX_COLOR_REGEX.matches(trimmed)) trimmed else fallback
    }

    fun sanitizeCosmeticKey(raw: String?): String? {
        val clean = raw?.trim()?.lowercase().orEmpty()
        return if (KEY_REGEX.matches(clean)) clean else null
    }

    fun sanitizeRemoteArtUrl(raw: String?): String? {
        val clean = raw?.trim().orEmpty()
        if (clean.isEmpty() || clean.length > 512) return null
        val uri = runCatching { URI(clean) }.getOrNull() ?: return null
        if (!uri.scheme.equals("https", ignoreCase = true)) return null
        if (!uri.userInfo.isNullOrEmpty()) return null
        val host = uri.host?.lowercase()?.trimEnd('.') ?: return null
        if (host.isEmpty() || host == "localhost" || IPV4_LITERAL_REGEX.matches(host) || host.contains(":")) {
            return null
        }
        val allowed = host in ALLOWED_REMOTE_HOSTS ||
            ALLOWED_REMOTE_HOST_SUFFIXES.any { suffix -> host.endsWith(suffix) && host.length > suffix.length }
        return if (allowed) clean else null
    }

    fun normalizeGiftCode(raw: String?): String {
        val upper = raw.orEmpty().uppercase().trim()
        val alnum = buildString(upper.length) {
            for (ch in upper) {
                when {
                    ch in 'A'..'Z' || ch in '0'..'9' -> append(ch)
                    ch == '-' -> Unit
                }
            }
        }
        if (alnum.length < 6) return alnum
        val body = if (alnum.startsWith("EUTH")) alnum.removePrefix("EUTH") else alnum
        return "EUTH-" + body.chunked(4).joinToString("-")
    }
}
