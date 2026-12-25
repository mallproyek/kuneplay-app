package com.kuneplay.app.data.recommender

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.util.Locale

/**
 * Pure-Kotlin dynamic model catalog & ranker for Google AI Studio (Gemini API v1beta).
 *
 * Future-proof across all Gemini generations (2.x, 3.x including 3.8 Flash, 4.x including
 * Hydrogen / Helium / Carbon / Flash / Pro, and beyond):
 * 1. Never hardcodes model names — parses live `/v1beta/models` payloads.
 * 2. Excludes non-chat media/embedding/audio/robotics/legacy 1.x models only.
 * 3. Prioritizes newest generations when selecting live probe candidates so new models
 *    like `gemini-3.8-flash` or `gemini-4-hydrogen` are ALWAYS probed and surfaced when active.
 * 4. Detects paid-only `limit: 0` quota responses cleanly during per-key probing.
 */
object GeminiModelCatalog {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private val VERSION_REGEX = Regex("""gemini-(\d+)(?:\.(\d+))?""", RegexOption.IGNORE_CASE)
    private val EXCLUDED_KEYWORDS = listOf(
        "embedding",
        "aqa",
        "imagen",
        "veo",
        "tts",
        "audio",
        "live",
        "robotics",
        "computer-use",
        "vision",
        "deep-research",
        "bison",
        "gecko",
        "gemma",
        "learnlm",
        "tuning",
        "image-generation",
        "-image"
    )

    data class RawApiModel(
        val rawName: String,
        val displayName: String,
        val description: String,
        val supportedMethods: List<String>,
        val inputTokenLimit: Int
    )

    fun parseAndRankModelsJson(responseBody: String): List<GeminiModelOption> {
        if (responseBody.isBlank()) return emptyList()
        val root = try {
            json.parseToJsonElement(responseBody).jsonObject
        } catch (_: Exception) {
            return emptyList()
        }
        val modelsArray = root["models"]?.jsonArray ?: return emptyList()
        val rawModels = modelsArray.mapNotNull { elem ->
            val obj = elem as? JsonObject ?: return@mapNotNull null
            val rawName = obj["name"]?.jsonPrimitive?.contentOrNull?.trim() ?: return@mapNotNull null
            val displayName = obj["displayName"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            val description = obj["description"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            val methods = obj["supportedGenerationMethods"]?.jsonArray
                ?.mapNotNull { it.jsonPrimitive.contentOrNull }
                ?: emptyList()
            val inputLimit = obj["inputTokenLimit"]?.jsonPrimitive?.intOrNull ?: 0
            RawApiModel(
                rawName = rawName,
                displayName = displayName,
                description = description,
                supportedMethods = methods,
                inputTokenLimit = inputLimit
            )
        }
        return rankRawModels(rawModels)
    }

    fun rankRawModels(rawModels: List<RawApiModel>): List<GeminiModelOption> {
        val rawIdsLower = rawModels.map { it.rawName.removePrefix("models/").trim().lowercase(Locale.US) }.toSet()

        val candidates = rawModels.mapNotNull { raw ->
            if (!raw.supportedMethods.any { it.equals("generateContent", ignoreCase = true) }) {
                return@mapNotNull null
            }
            val id = raw.rawName.removePrefix("models/").trim()
            val lower = id.lowercase(Locale.US)

            if (!lower.startsWith("gemini-")) return@mapNotNull null
            if (EXCLUDED_KEYWORDS.any { lower.contains(it) }) return@mapNotNull null

            // Only drop pinned `-001` / `-002` / dated `-05-20` snapshots if the cleaner unpinned base ID also exists!
            val unpinned = lower
                .replace(Regex("""-\d{2}-\d{2}$"""), "")
                .replace(Regex("""-\d{3}$"""), "")
            if (unpinned != lower && unpinned in rawIdsLower) return@mapNotNull null

            val versionMatch = VERSION_REGEX.find(lower)
            val isLatestAlias = lower.endsWith("-latest")
            val major = when {
                versionMatch != null -> versionMatch.groupValues[1].toIntOrNull() ?: 0
                isLatestAlias -> 99
                else -> 0
            }
            val minor = when {
                versionMatch != null -> versionMatch.groupValues.getOrNull(2)?.toIntOrNull() ?: 0
                else -> 0
            }
            if (major == 0) return@mapNotNull null

            val variant = when {
                lower.contains("flash-lite") ||
                    Regex("""(?:^|-)lite(?:-|$)""").containsMatchIn(lower) ||
                    Regex("""(?:^|-)mini(?:-|$)""").containsMatchIn(lower) ||
                    Regex("""(?:^|-)nano(?:-|$)""").containsMatchIn(lower) -> "flash-lite"
                lower.contains("hydrogen") -> "hydrogen"
                lower.contains("helium") -> "helium"
                lower.contains("flash") -> "flash"
                lower.contains("carbon") -> "carbon"
                Regex("""(?:^|-)pro(?:-|$)""").containsMatchIn(lower) ||
                    Regex("""(?:^|-)ultra(?:-|$)""").containsMatchIn(lower) -> "pro"
                else -> "other"
            }

            val isPreview = lower.contains("preview") || lower.contains("exp") || lower.contains("experimental")
            val isFreeFriendly = variant in setOf("flash", "flash-lite", "hydrogen", "helium", "other")

            val cleanDisplay = raw.displayName
                .takeIf { it.isNotBlank() && !it.equals(id, ignoreCase = true) }
                ?.replace(Regex("""\s+Experimental.*""", RegexOption.IGNORE_CASE), " Preview")
                ?: prettifyModelId(id)

            val badge = when {
                variant == "hydrogen" -> "Fast"
                variant == "helium" -> "Balanced"
                variant == "carbon" -> "Reasoning"
                variant == "flash" && !isPreview -> "Fast"
                variant == "flash" && isPreview -> "Preview"
                variant == "pro" && !isPreview -> "Pro"
                variant == "pro" && isPreview -> "Pro Preview"
                variant == "flash-lite" -> "Lightest"
                isPreview -> "Preview"
                else -> "Gemini"
            }

            val summary = when (variant) {
                "hydrogen" -> "Next-gen fast Gemini 4 model"
                "helium" -> "Next-gen balanced Gemini 4 model"
                "carbon" -> "Heavy reasoning Gemini 4 model"
                "flash" -> "Fast & well-rounded recommendations"
                "flash-lite" -> "Fastest responses & highest free limit"
                "pro" -> "Deepest reasoning for nuanced picks"
                else -> "Live Gemini model on your key"
            }

            GeminiModelOption(
                id = id,
                displayName = cleanDisplay,
                badge = badge,
                summary = summary,
                majorVersion = major,
                minorVersion = minor,
                variant = variant,
                isPreview = isPreview,
                isFreeFriendly = isFreeFriendly,
                inputTokenLimit = raw.inputTokenLimit,
                verifiedOnKey = false
            )
        }.distinctBy { it.id }

        if (candidates.isEmpty()) return emptyList()

        // Drop obsolete 1.x generations when 2.0+ exist
        val hasModernGen = candidates.any { it.majorVersion in 2..98 }
        val modern = if (hasModernGen) candidates.filter { it.majorVersion >= 2 } else candidates
        val concrete = modern.filter { it.majorVersion < 99 }
        val pool = if (concrete.isNotEmpty()) concrete else modern

        return sortAndTagBest(pool)
    }

    fun sortAndTagBest(models: List<GeminiModelOption>): List<GeminiModelOption> {
        if (models.isEmpty()) return emptyList()
        return models.distinctBy { it.id }.sortedWith(
            compareByDescending<GeminiModelOption> { scoreForAutoSelection(it) }
                .thenByDescending { it.majorVersion }
                .thenByDescending { it.minorVersion }
                .thenBy { it.isPreview }
                .thenBy { it.id }
        ).mapIndexed { index, option ->
            if (index == 0) {
                option.copy(badge = "Best")
            } else if (option.badge == "Best") {
                option.copy(
                    badge = when (option.variant) {
                        "flash-lite" -> "Lightest"
                        "pro" -> "Pro"
                        "carbon" -> "Reasoning"
                        "hydrogen" -> "Fast"
                        else -> "Fast"
                    }
                )
            } else {
                option
            }
        }
    }

    /**
     * Selects up to [limit] candidates to probe live against the user's key, strictly
     * prioritizing the NEWEST generations first (4.x Hydrogen/Helium/Carbon, 3.8/3.x Flash/Pro,
     * 2.5 Flash/Lite/Pro, 2.0) so new Gemini releases are NEVER starved out of probing.
     */
    fun selectProbeCandidates(allCandidates: List<GeminiModelOption>, limit: Int = 24): List<GeminiModelOption> {
        if (allCandidates.size <= limit) return allCandidates
        val prioritized = allCandidates.sortedWith(
            compareByDescending<GeminiModelOption> { it.majorVersion }
                .thenByDescending { it.minorVersion }
                .thenByDescending { it.isFreeFriendly }
                .thenBy { it.isPreview }
                .thenBy { it.id }
        )
        return prioritized.take(limit)
    }

    /**
     * Detects Google AI Studio's exact paid-only / zero-free-quota response (`limit: 0`)
     * vs a transient per-minute rate limit.
     */
    fun isZeroQuotaOrUnavailableForTier(httpCode: Int, responseBody: String): Boolean {
        if (httpCode == 404 || httpCode == 403) return true
        if (httpCode != 429) return false
        val lower = responseBody.lowercase(Locale.US)
        return lower.contains("limit: 0") ||
            lower.contains("limit:0") ||
            lower.contains("quota value 0") ||
            (lower.contains("free_tier") && Regex("""limit[:\s]+0\b""").containsMatchIn(lower)) ||
            lower.contains("not available in your") ||
            lower.contains("billing")
    }

    sealed interface ThinkingMode {
        data object None : ThinkingMode
        data class Budget(val tokens: Int) : ThinkingMode
        data class Level(val level: String) : ThinkingMode
    }

    /**
     * Calibrated fast thinking mode used ONLY for generation (never during probes!):
     * - Gemini 2.5 Flash: `thinkingBudget = 256` (brief curation reasoning for accurate vibe/subgenre matching in ~2.5s)
     * - Gemini 2.5 Flash-Lite: `thinkingBudget = 0` (ultra-fast fallback)
     * - Gemini 2.5 Pro: `thinkingBudget = 256`
     * - Gemini 3.x: `thinkingLevel = "LOW"`
     * - Gemini 4.x / 2.0: omit thinkingConfig so newer/older APIs never reject unknown fields
     */
    fun resolveFastThinkingMode(model: GeminiModelOption): ThinkingMode {
        return when {
            model.majorVersion == 3 -> ThinkingMode.Level("LOW")
            model.majorVersion == 2 && model.minorVersion >= 5 -> {
                if (model.variant == "flash-lite") ThinkingMode.Budget(0) else ThinkingMode.Budget(256)
            }
            else -> ThinkingMode.None
        }
    }

    internal fun scoreForAutoSelection(model: GeminiModelOption): Int {
        // Newer generations (4.x > 3.8 > 3.5 > 3.0 > 2.5 > 2.0) lead clearly
        val versionScore = (model.majorVersion.coerceAtMost(20) * 1000) + (model.minorVersion.coerceAtMost(99) * 100)
        val variantBonus = when (model.variant) {
            "hydrogen" -> 340
            "flash" -> 320
            "helium" -> 260
            "flash-lite" -> 210
            "pro", "carbon" -> 120
            else -> 180
        }
        val stabilityBonus = if (model.isPreview) -70 else 75
        val expPenalty = if (model.id.contains("-exp", ignoreCase = true)) -90 else 0
        return versionScore + variantBonus + stabilityBonus + expPenalty
    }

    fun resolveEffectiveModel(
        availableModels: List<GeminiModelOption>,
        preferredModelId: String
    ): GeminiModelOption? {
        if (availableModels.isEmpty()) return null
        if (preferredModelId.isBlank() || preferredModelId == GeminiVaultSnapshot.AUTO_MODEL_ID) {
            return availableModels.firstOrNull()
        }
        return availableModels.firstOrNull { it.id.equals(preferredModelId, ignoreCase = true) }
            ?: availableModels.firstOrNull()
    }

    fun buildExecutionOrder(
        availableModels: List<GeminiModelOption>,
        preferredModelId: String,
        maxAttempts: Int = 5
    ): List<GeminiModelOption> {
        if (availableModels.isEmpty()) return emptyList()
        val ordered = LinkedHashSet<GeminiModelOption>()
        resolveEffectiveModel(availableModels, preferredModelId)?.let { ordered.add(it) }

        val fallbacks = availableModels.sortedWith(
            compareByDescending<GeminiModelOption> { it.verifiedOnKey }
                .thenByDescending { it.isFreeFriendly }
                .thenByDescending { it.majorVersion }
                .thenByDescending { it.minorVersion }
                .thenBy { it.isPreview }
        )
        for (model in fallbacks) {
            ordered.add(model)
            if (ordered.size >= maxAttempts) break
        }
        return ordered.toList()
    }

    fun prettifyModelId(modelId: String): String {
        val clean = modelId.removePrefix("models/").trim()
        if (clean.isBlank()) return "Gemini"
        return clean.split("-").joinToString(" ") { part ->
            when (part.lowercase(Locale.US)) {
                "gemini" -> "Gemini"
                "pro" -> "Pro"
                "flash" -> "Flash"
                "lite" -> "Lite"
                "hydrogen" -> "Hydrogen"
                "helium" -> "Helium"
                "carbon" -> "Carbon"
                "preview" -> "Preview"
                "exp" -> "Preview"
                "latest" -> "Latest"
                else -> part.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.US) else it.toString() }
            }
        }
    }
}
