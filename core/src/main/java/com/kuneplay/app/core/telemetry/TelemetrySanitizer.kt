package com.kuneplay.app.core.telemetry

/**
 * Privacy-first sanitizer & screen-breadcrumb ring buffer for crash & feedback telemetry.
 *
 * Guarantees:
 * - Zero emails, Bearer/JWT tokens, query-param secrets, or local user paths leave the device.
 * - Navigation breadcrumbs strip dynamic media/user IDs so watch history is never captured.
 */
object TelemetrySanitizer {
    private val EMAIL_REGEX = Regex("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}")
    private val BEARER_REGEX = Regex("(?i)\\bBearer\\s+[A-Za-z0-9._~+/=-]+")
    private val QUERY_SECRET_REGEX = Regex(
        "(?i)([?&](?:api_key|apikey|token|access_token|refresh_token|key|secret|auth|password|sig|signature)=)[^&\\s]+"
    )
    private val DATA_PATH_REGEX = Regex("/data/user/\\d+/[^\\s/:]+")

    fun sanitize(raw: String?, maxLength: Int = 20_000): String {
        if (raw.isNullOrBlank()) return ""
        var cleaned = EMAIL_REGEX.replace(raw, "[email-redacted]")
        cleaned = BEARER_REGEX.replace(cleaned, "Bearer [redacted]")
        cleaned = QUERY_SECRET_REGEX.replace(cleaned, "$1[redacted]")
        cleaned = DATA_PATH_REGEX.replace(cleaned, "/app")
        val trimmed = cleaned.trim()
        return if (trimmed.length > maxLength) {
            trimmed.take(maxLength - 1) + "…"
        } else {
            trimmed
        }
    }

    /**
     * Converts a Jetpack Navigation route (e.g. `details/movie/550?title=Fight+Club`)
     * into a clean, privacy-safe screen name (`details`) with zero watch-history identifiers.
     */
    fun sanitizeRouteName(route: String?): String? {
        if (route.isNullOrBlank()) return null
        val withoutQuery = route.substringBefore('?').trim().trim('/')
        if (withoutQuery.isBlank()) return null
        val segments = withoutQuery.split('/').filter { it.isNotBlank() }
        if (segments.isEmpty()) return null
        return when (segments.first().lowercase()) {
            "settings" -> if (segments.size >= 2) "settings/${segments[1].take(32)}" else "settings"
            "player" -> "player"
            "details" -> "details"
            "home" -> "home"
            "search" -> "search"
            "library" -> "library"
            "profile" -> "profile"
            "recommender" -> "discover"
            "onboarding" -> "onboarding"
            else -> segments.first().take(32).replace(Regex("[^A-Za-z0-9_-]"), "")
        }.takeIf { it.isNotBlank() }
    }
}

/**
 * Thread-safe bounded ring buffer of recent screen transitions (max 10 entries).
 */
object CrashBreadcrumbTracker {
    private const val MAX_ITEMS = 10
    private val lock = Any()
    private val ring = ArrayDeque<String>(MAX_ITEMS + 1)

    fun recordRoute(route: String?) {
        val label = TelemetrySanitizer.sanitizeRouteName(route) ?: return
        record(label)
    }

    fun record(label: String) {
        val clean = label.trim().take(48)
        if (clean.isEmpty()) return
        synchronized(lock) {
            if (ring.lastOrNull() == clean) return
            if (ring.size >= MAX_ITEMS) {
                ring.removeFirst()
            }
            ring.addLast(clean)
        }
    }

    fun snapshot(): List<String> = synchronized(lock) { ring.toList() }

    fun clear() = synchronized(lock) { ring.clear() }
}
