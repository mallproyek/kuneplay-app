package com.kuneplay.app.data.recommender

import com.kuneplay.app.core.network.DohDns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Direct REST client for Google AI Studio (Gemini API v1beta) using Bring-Your-Own-Key.
 *
 * - Fetches ALL paginated models from `/v1beta/models`.
 * - Probes up to 24 newest candidates (including 4.x Hydrogen, 3.8 Flash, 3.x, 2.5, 2.0)
 *   using a schema-free minimal ping (`maxOutputTokens = 16`, zero `thinkingConfig`) gated by
 *   a concurrency semaphore so new Gemini models NEVER fail a probe on schema mismatches and
 *   paid-only `limit: 0` models are cleanly excluded for free-tier keys.
 * - Uses fast generation settings with automatic fallback if a model rejects `thinkingConfig`
 *   or hits a temporary rate limit.
 */
class GeminiApiClient(
    private val client: OkHttpClient = defaultGeminiHttpClient,
    private val probeClient: OkHttpClient = fastProbeHttpClient
) {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    companion object {
        private const val BASE_URL = "https://generativelanguage.googleapis.com/v1beta"
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        private val defaultGeminiHttpClient: OkHttpClient by lazy {
            DohDns.metadataClient.newBuilder()
                .connectTimeout(12, TimeUnit.SECONDS)
                .readTimeout(28, TimeUnit.SECONDS)
                .writeTimeout(12, TimeUnit.SECONDS)
                .retryOnConnectionFailure(true)
                .build()
        }

        private val fastProbeHttpClient: OkHttpClient by lazy {
            DohDns.metadataClient.newBuilder()
                .connectTimeout(10, TimeUnit.SECONDS)
                .readTimeout(12, TimeUnit.SECONDS)
                .writeTimeout(10, TimeUnit.SECONDS)
                .build()
        }
    }

    sealed interface GenerationResult {
        data class Success(
            val usedModel: GeminiModelOption,
            val picks: List<GeminiRawPick>
        ) : GenerationResult

        data class Failure(
            val message: String,
            val isAuthError: Boolean = false,
            val isRateLimited: Boolean = false
        ) : GenerationResult
    }

    private sealed interface ProbeOutcome {
        data class Usable(val model: GeminiModelOption) : ProbeOutcome
        data class PaidOnlyOrUnavailable(val model: GeminiModelOption) : ProbeOutcome
        data class TransientRateLimited(val model: GeminiModelOption, val message: String) : ProbeOutcome
        data class AuthInvalid(val message: String) : ProbeOutcome
        data class Failed(val message: String) : ProbeOutcome
    }

    /**
     * Fetches ALL paginated candidate models from `/v1beta/models` (up to 3 pages / 300 entries).
     */
    suspend fun fetchRawCandidateModels(apiKey: String): Result<List<GeminiModelOption>> = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        if (cleanKey.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Paste your Google AI Studio key first."))
        }
        try {
            val collected = mutableListOf<GeminiModelOption>()
            var pageToken: String? = null
            var pages = 0

            while (pages < 3) {
                pages++
                val url = buildString {
                    append("$BASE_URL/models?pageSize=100")
                    if (!pageToken.isNullOrBlank()) {
                        append("&pageToken=")
                        append(java.net.URLEncoder.encode(pageToken, "UTF-8"))
                    }
                }
                val request = Request.Builder()
                    .url(url)
                    .get()
                    .header("x-goog-api-key", cleanKey)
                    .header("Accept", "application/json")
                    .build()

                probeClient.newCall(request).execute().use { response ->
                    val body = response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        val friendly = parseApiErrorMessage(response.code, body)
                        return@withContext Result.failure(ApiHttpException(response.code, friendly))
                    }
                    collected.addAll(GeminiModelCatalog.parseAndRankModelsJson(body))
                    pageToken = try {
                        json.parseToJsonElement(body).jsonObject["nextPageToken"]?.jsonPrimitive?.contentOrNull
                    } catch (_: Exception) {
                        null
                    }
                }
                if (pageToken.isNullOrBlank()) break
            }

            val merged = GeminiModelCatalog.sortAndTagBest(collected)
            if (merged.isEmpty()) {
                Result.failure(IllegalStateException("No compatible Gemini models were found for this key."))
            } else {
                Result.success(merged)
            }
        } catch (_: UnknownHostException) {
            Result.failure(IOException("No internet connection. Check your connection and try again."))
        } catch (_: SocketTimeoutException) {
            Result.failure(IOException("Google AI Studio took too long to respond. Try again."))
        } catch (e: ApiHttpException) {
            Result.failure(e)
        } catch (_: Exception) {
            Result.failure(IOException("Could not reach Google AI Studio. Try again in a moment."))
        }
    }

    /**
     * Probing engine: discovers ALL live models from `/v1beta/models` (including Gemini 3.8 Flash,
     * Gemini 4 Hydrogen, etc.), tests up to 24 newest candidates with clean minimal pings,
     * drops paid-only `limit: 0` models, and keeps every working model on this exact key.
     */
    suspend fun verifyKeyAndDiscoverModels(apiKey: String): KeyVerificationResult = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        if (cleanKey.length < 16) {
            return@withContext KeyVerificationResult.Failure(
                message = "That doesn't look like a complete Google AI Studio key.",
                isAuthError = true
            )
        }

        val candidatesRes = fetchRawCandidateModels(cleanKey)
        if (candidatesRes.isFailure) {
            val ex = candidatesRes.exceptionOrNull()
            val code = (ex as? ApiHttpException)?.statusCode ?: 0
            return@withContext KeyVerificationResult.Failure(
                message = ex?.message ?: "Could not verify your API key.",
                isAuthError = code in listOf(400, 401, 403),
                isRateLimited = code == 429
            )
        }

        val allCandidates = candidatesRes.getOrThrow()
        val toProbe = GeminiModelCatalog.selectProbeCandidates(allCandidates, limit = 24)
        val gate = Semaphore(permits = 5)

        val outcomes = coroutineScope {
            toProbe.map { candidate ->
                async(Dispatchers.IO) {
                    gate.withPermit { probeModelOnKey(cleanKey, candidate) }
                }
            }.awaitAll()
        }

        outcomes.firstOrNull { it is ProbeOutcome.AuthInvalid }?.let { authErr ->
            return@withContext KeyVerificationResult.Failure(
                message = (authErr as ProbeOutcome.AuthInvalid).message,
                isAuthError = true
            )
        }

        val verifiedOk = outcomes.mapNotNull { (it as? ProbeOutcome.Usable)?.model?.copy(verifiedOnKey = true) }
        // Keep transiently burst-throttled free-friendly models too (they are NOT limit: 0 paid-only!)
        val transientFree = outcomes
            .mapNotNull { (it as? ProbeOutcome.TransientRateLimited)?.model }
            .filter { it.isFreeFriendly }
        val paidOnlyCount = outcomes.count { it is ProbeOutcome.PaidOnlyOrUnavailable }

        val usable = (verifiedOk + transientFree).distinctBy { it.id }

        if (usable.isNotEmpty()) {
            val rankedUsable = GeminiModelCatalog.sortAndTagBest(usable)
            return@withContext KeyVerificationResult.Success(
                activeModel = rankedUsable.first(),
                models = rankedUsable,
                filteredOutPaidCount = paidOnlyCount,
                totalDiscoveredCount = toProbe.size
            )
        }

        if (paidOnlyCount > 0) {
            return@withContext KeyVerificationResult.Failure(
                message = "Google returned 0 free quota on all models for this key. Try a fresh key in a new AI Studio project, or turn off VPN if active.",
                isRateLimited = true
            )
        }

        val lastMsg = outcomes.filterIsInstance<ProbeOutcome.Failed>().firstOrNull()?.message
            ?: "Could not connect to any Gemini model on this key right now."
        KeyVerificationResult.Failure(message = lastMsg)
    }

    suspend fun fetchVerifiedWorkingModels(apiKey: String): Result<List<GeminiModelOption>> {
        return when (val res = verifyKeyAndDiscoverModels(apiKey)) {
            is KeyVerificationResult.Success -> Result.success(res.models)
            is KeyVerificationResult.Failure -> Result.failure(IOException(res.message))
        }
    }

    /**
     * Clean, universal minimal ping with ZERO `thinkingConfig` so every Gemini generation
     * (2.0, 2.5, 3.x, 3.8, 4.x Hydrogen/Helium/Carbon) passes accurately without 400 mismatches.
     */
    private fun probeModelOnKey(apiKey: String, model: GeminiModelOption): ProbeOutcome {
        val payload = buildJsonObject {
            put(
                "contents",
                buildJsonArray {
                    add(
                        buildJsonObject {
                            put("role", "user")
                            put(
                                "parts",
                                buildJsonArray {
                                    add(buildJsonObject { put("text", "1") })
                                }
                            )
                        }
                    )
                }
            )
            put(
                "generationConfig",
                buildJsonObject {
                    put("maxOutputTokens", 16)
                }
            )
        }.toString()

        val req = Request.Builder()
            .url("$BASE_URL/models/${model.id}:generateContent")
            .post(payload.toRequestBody(JSON_MEDIA_TYPE))
            .header("x-goog-api-key", apiKey)
            .header("Accept", "application/json")
            .build()

        return try {
            probeClient.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (resp.isSuccessful) {
                    return ProbeOutcome.Usable(model)
                }
                val lower = body.lowercase(Locale.US)
                val isKeyBad = resp.code == 401 ||
                    lower.contains("api_key_invalid") ||
                    lower.contains("api key not valid") ||
                    lower.contains("api key expired")
                if (isKeyBad) {
                    return ProbeOutcome.AuthInvalid(parseApiErrorMessage(resp.code, body))
                }
                if (GeminiModelCatalog.isZeroQuotaOrUnavailableForTier(resp.code, body)) {
                    return ProbeOutcome.PaidOnlyOrUnavailable(model)
                }
                if (resp.code == 429) {
                    return ProbeOutcome.TransientRateLimited(model, parseApiErrorMessage(resp.code, body))
                }
                ProbeOutcome.Failed(parseApiErrorMessage(resp.code, body))
            }
        } catch (_: UnknownHostException) {
            ProbeOutcome.Failed("No internet connection.")
        } catch (_: SocketTimeoutException) {
            ProbeOutcome.Failed("Timed out.")
        } catch (_: Exception) {
            ProbeOutcome.Failed("Connection failed.")
        }
    }

    suspend fun generateRecommendations(
        apiKey: String,
        availableModels: List<GeminiModelOption>,
        preferredModelId: String,
        mood: RecommenderMoodState,
        tasteProfile: UserTasteProfile,
        previouslyShownTitles: Set<String>,
        dismissedTitles: Set<String>,
        refinementShift: RefinementShift? = null,
        seedContexts: List<SeedEnrichedContext> = emptyList()
    ): GenerationResult = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        if (cleanKey.isBlank()) {
            return@withContext GenerationResult.Failure(
                message = "Connect your Google AI Studio key first.",
                isAuthError = true
            )
        }

        val modelPool = availableModels.ifEmpty {
            when (val verified = verifyKeyAndDiscoverModels(cleanKey)) {
                is KeyVerificationResult.Success -> verified.models
                is KeyVerificationResult.Failure -> {
                    return@withContext GenerationResult.Failure(
                        message = verified.message,
                        isAuthError = verified.isAuthError,
                        isRateLimited = verified.isRateLimited
                    )
                }
            }
        }

        val executionQueue = GeminiModelCatalog.buildExecutionOrder(
            availableModels = modelPool,
            preferredModelId = preferredModelId,
            maxAttempts = 8
        )

        val systemInstruction = buildSystemPrompt()
        val userPrompt = buildUserPrompt(
            mood = mood,
            tasteProfile = tasteProfile,
            previouslyShownTitles = previouslyShownTitles,
            dismissedTitles = dismissedTitles,
            refinementShift = refinementShift,
            seedContexts = seedContexts
        )
        // Tighter temperature when explicit seeds or vibe note are given so picks stay laser-faithful!
        val hasExplicitAnchor = mood.seeds.isNotEmpty() || mood.whisperPrompt.isNotBlank()
        val temperature = if (hasExplicitAnchor) {
            (0.64 + mood.discoveryDepth * 0.12 + mood.mindBend * 0.06).coerceIn(0.62, 0.78)
        } else {
            (0.70 + mood.discoveryDepth * 0.12 + mood.mindBend * 0.08).coerceIn(0.68, 0.84)
        }

        var sawRateLimit = false
        var lastError = "Couldn't get recommendations right now. Please try again."

        for (model in executionQueue) {
            val usesThinkingCfg = GeminiModelCatalog.resolveFastThinkingMode(model) !is GeminiModelCatalog.ThinkingMode.None
            var result = tryGenerateWithModel(
                apiKey = cleanKey,
                model = model,
                systemPrompt = systemInstruction,
                userPrompt = userPrompt,
                temperature = temperature,
                includeThinkingConfig = usesThinkingCfg,
                includeSafetySettings = true
            )

            // Retry once on transient connection drops (e.g. stale HTTP/2 keep-alive on repeat waves)
            if (result is CallAttempt.NetworkFailure && !result.isOffline) {
                result = tryGenerateWithModel(
                    apiKey = cleanKey,
                    model = model,
                    systemPrompt = systemInstruction,
                    userPrompt = userPrompt,
                    temperature = temperature,
                    includeThinkingConfig = usesThinkingCfg,
                    includeSafetySettings = true
                )
            }

            when (result) {
                is CallAttempt.Success -> {
                    val picks = parsePicksFromResponse(result.body)
                    if (picks.isNotEmpty()) {
                        return@withContext GenerationResult.Success(usedModel = model, picks = picks)
                    }
                    lastError = "Unexpected response from ${model.displayName}."
                    continue
                }
                is CallAttempt.HttpFailure -> {
                    // Retry cleanly once without optional thinkingConfig/safetySettings on ANY non-auth 400
                    if (result.code == 400 && !result.isApiKeyInvalid) {
                        val retry = tryGenerateWithModel(
                            apiKey = cleanKey,
                            model = model,
                            systemPrompt = systemInstruction,
                            userPrompt = userPrompt,
                            temperature = temperature,
                            includeThinkingConfig = false,
                            includeSafetySettings = false
                        )
                        if (retry is CallAttempt.Success) {
                            val picks = parsePicksFromResponse(retry.body)
                            if (picks.isNotEmpty()) {
                                return@withContext GenerationResult.Success(usedModel = model, picks = picks)
                            }
                        }
                    }

                    if (result.isApiKeyInvalid || result.code == 401) {
                        return@withContext GenerationResult.Failure(
                            message = result.friendlyMessage,
                            isAuthError = true
                        )
                    }
                    if (result.code == 429) {
                        sawRateLimit = true
                        lastError = result.friendlyMessage
                        continue
                    }
                    lastError = result.friendlyMessage
                    continue
                }
                is CallAttempt.NetworkFailure -> {
                    if (result.isOffline) {
                        return@withContext GenerationResult.Failure(message = result.friendlyMessage)
                    }
                    lastError = result.friendlyMessage
                    continue
                }
            }
        }

        GenerationResult.Failure(
            message = if (sawRateLimit) {
                "Your key hit Google's free per-minute limit. Wait a few seconds or switch models in key settings."
            } else {
                lastError
            },
            isRateLimited = sawRateLimit
        )
    }

    private sealed interface CallAttempt {
        data class Success(val body: String) : CallAttempt
        data class HttpFailure(
            val code: Int,
            val friendlyMessage: String,
            val isApiKeyInvalid: Boolean
        ) : CallAttempt

        data class NetworkFailure(
            val friendlyMessage: String,
            val isOffline: Boolean = false
        ) : CallAttempt
    }

    private fun tryGenerateWithModel(
        apiKey: String,
        model: GeminiModelOption,
        systemPrompt: String,
        userPrompt: String,
        temperature: Double,
        includeThinkingConfig: Boolean,
        includeSafetySettings: Boolean
    ): CallAttempt {
        val payloadJson = buildGenerateRequestJson(
            model = model,
            systemPrompt = systemPrompt,
            userPrompt = userPrompt,
            temperature = temperature,
            includeThinkingConfig = includeThinkingConfig,
            includeSafetySettings = includeSafetySettings
        )

        val request = Request.Builder()
            .url("$BASE_URL/models/${model.id}:generateContent")
            .post(payloadJson.toRequestBody(JSON_MEDIA_TYPE))
            .header("x-goog-api-key", apiKey)
            .header("Accept", "application/json")
            .build()

        return try {
            client.newCall(request).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (resp.isSuccessful) {
                    CallAttempt.Success(body)
                } else {
                    val lower = body.lowercase(Locale.US)
                    val isKeyBad = resp.code == 401 ||
                        lower.contains("api_key_invalid") ||
                        lower.contains("api key not valid") ||
                        lower.contains("api key expired")
                    CallAttempt.HttpFailure(
                        code = resp.code,
                        friendlyMessage = parseApiErrorMessage(resp.code, body),
                        isApiKeyInvalid = isKeyBad
                    )
                }
            }
        } catch (_: UnknownHostException) {
            CallAttempt.NetworkFailure("You appear to be offline. Connect to the internet and try again.", isOffline = true)
        } catch (_: SocketTimeoutException) {
            CallAttempt.NetworkFailure("Request timed out. Try again or pick a faster model.", isOffline = false)
        } catch (_: Exception) {
            CallAttempt.NetworkFailure("Connection was interrupted. Please try again.", isOffline = false)
        }
    }

    private fun buildGenerateRequestJson(
        model: GeminiModelOption,
        systemPrompt: String,
        userPrompt: String,
        temperature: Double,
        includeThinkingConfig: Boolean,
        includeSafetySettings: Boolean
    ): String {
        return buildJsonObject {
            put(
                "systemInstruction",
                buildJsonObject {
                    put(
                        "parts",
                        buildJsonArray {
                            add(buildJsonObject { put("text", systemPrompt) })
                        }
                    )
                }
            )
            put(
                "contents",
                buildJsonArray {
                    add(
                        buildJsonObject {
                            put("role", "user")
                            put(
                                "parts",
                                buildJsonArray {
                                    add(buildJsonObject { put("text", userPrompt) })
                                }
                            )
                        }
                    )
                }
            )
            if (includeSafetySettings) {
                // Allow normal commercial R/NC-17/TV-MA film catalog curation (erotic romance, horror, dark thrillers)
                put(
                    "safetySettings",
                    buildJsonArray {
                        listOf(
                            "HARM_CATEGORY_SEXUALLY_EXPLICIT",
                            "HARM_CATEGORY_HARASSMENT",
                            "HARM_CATEGORY_HATE_SPEECH",
                            "HARM_CATEGORY_DANGEROUS_CONTENT"
                        ).forEach { category ->
                            add(
                                buildJsonObject {
                                    put("category", category)
                                    put("threshold", "BLOCK_NONE")
                                }
                            )
                        }
                    }
                )
            }
            put(
                "generationConfig",
                buildJsonObject {
                    put("temperature", temperature)
                    put("maxOutputTokens", 4096)
                    put("responseMimeType", "application/json")
                    if (includeThinkingConfig) {
                        when (val mode = GeminiModelCatalog.resolveFastThinkingMode(model)) {
                            GeminiModelCatalog.ThinkingMode.None -> Unit
                            is GeminiModelCatalog.ThinkingMode.Budget -> {
                                put("thinkingConfig", buildJsonObject { put("thinkingBudget", mode.tokens) })
                            }
                            is GeminiModelCatalog.ThinkingMode.Level -> {
                                put("thinkingConfig", buildJsonObject { put("thinkingLevel", mode.level) })
                            }
                        }
                    }
                }
            )
        }.toString()
    }

    private fun buildSystemPrompt(): String = """
        You are an honest, deeply knowledgeable movie, TV, and anime curator recommending real, commercially released titles from TMDB.
        Return ONLY valid JSON with EXACTLY 10 ranked recommendations (strongest, most faithful matches FIRST).
        
        JSON format:
        {
          "picks": [
            {
              "title": "Exact TMDB title",
              "year": 2014,
              "media_type": "movie",
              "reason": "One vivid, honest, spoiler-free sentence (max 22 words) explaining why it nails what the user wants.",
              "color_hint": "#8C9EA3"
            }
          ]
        }
        
        Strict curation rules:
        - Follow PRIORITY ORDER strictly: (1) User's Similar-to seed titles, typed note, and active filters FIRST; (2) Explicit mood direction SECOND; (3) Watch history is a light tiebreaker ONLY and must NEVER override Priority 1.
        - Match the EXACT core appeal, subgenre, emotional heat, and maturity rating (including R, NC-17, TV-MA commercial cinema such as erotic romance, sensual thrillers, dark horror, gritty crime, or adult comedy) when the seed title or user note calls for it.
        - NEVER sanitize, tone down, or substitute safe PG-13 prestige dramas when the user asks for something like Fifty Shades of Grey, 365 Days, Secretary, Saw, or Euphoria.
        - If real TMDB viewer-matched neighbor titles are provided, anchor heavily in that exact audience & subgenre while mixing in your strongest equally faithful picks (max 1 direct sequel from the same franchise).
        - `media_type` must be `"movie"`, `"tv"`, or `"anime"`.
        - Never invent fake titles or repeat any seed or excluded title.
        - Keep `reason` direct and human — never mention algorithms, prompts, or sliders.
        - Output pure JSON only, no extra text.
    """.trimIndent()

    internal fun buildUserPrompt(
        mood: RecommenderMoodState,
        tasteProfile: UserTasteProfile,
        previouslyShownTitles: Set<String>,
        dismissedTitles: Set<String>,
        refinementShift: RefinementShift?,
        seedContexts: List<SeedEnrichedContext> = emptyList()
    ): String = buildString {
        appendLine("=== PRIORITY 1 (NON-NEGOTIABLE) ===")
        appendLine("- Format: ${mood.format.promptHint}")
        appendLine("- Era: ${mood.era.promptHint}")
        appendLine("- Runtime: ${mood.runtime.promptHint}")

        if (seedContexts.isNotEmpty()) {
            appendLine("- Match the EXACT subgenre, intensity, maturity level, and audience appeal of these selected title(s):")
            seedContexts.forEach { ctx ->
                val yr = ctx.seed.year?.let { " ($it)" } ?: ""
                val rating = ctx.contentRating?.takeIf { it.isNotBlank() }?.let { " [$it]" } ?: ""
                val genres = ctx.genres.take(4).takeIf { it.isNotEmpty() }?.joinToString("/")?.let { " — $it" } ?: ""
                appendLine("  * ${ctx.seed.title}$yr$rating$genres")
                ctx.synopsis?.takeIf { it.isNotBlank() }?.let { syn ->
                    appendLine("    Premise: ${syn.take(155)}")
                }
            }
            val neighborPool = seedContexts
                .flatMap { it.tmdbSimilarTitles }
                .distinctBy { it.lowercase(Locale.US) }
                .take(18)
            if (neighborPool.isNotEmpty()) {
                appendLine("- Real TMDB viewers who watched this also loved (use as strong DNA reference & pick best matches): ${neighborPool.joinToString(", ")}")
            }
        } else if (mood.seeds.isNotEmpty()) {
            val seedStr = mood.seeds.joinToString(", ") { s ->
                val yr = s.year?.let { " ($it)" } ?: ""
                "${s.title}$yr"
            }
            appendLine("- Match the EXACT subgenre, intensity, maturity level, and audience appeal of: $seedStr")
        }

        if (mood.whisperPrompt.isNotBlank()) {
            appendLine("- User's exact request: \"${mood.whisperPrompt.trim()}\"")
        }

        if (refinementShift != null) {
            appendLine("- Active direction shift (overrides conflicting older tone): ${refinementShift.promptInstruction}")
        }

        val hasExplicitRequest = mood.seeds.isNotEmpty() || mood.whisperPrompt.isNotBlank()
        val includeMoodPad = mood.moodFieldTouched || !hasExplicitRequest
        val includeMindBend = mood.mindBend > 0.58f || mood.mindBend < 0.18f
        val includeDiscovery = mood.discoveryDepth > 0.62f || mood.discoveryDepth < 0.22f

        if (includeMoodPad || includeMindBend || includeDiscovery) {
            appendLine()
            appendLine("=== PRIORITY 2 (MOOD & STYLE) ===")
            if (includeMoodPad) {
                appendLine("- Emotional tone: ${describeWarmth(mood.warmth)}")
                appendLine("- Pacing & tension: ${describePace(mood.pace)}")
            }
            if (includeMindBend) {
                val style = if (mood.mindBend > 0.58f) "Twisty, surreal, psychological, or mind-bending" else "Grounded, realistic, straightforward storytelling"
                appendLine("- Storytelling style: $style")
            }
            if (includeDiscovery) {
                val depth = if (mood.discoveryDepth > 0.62f) "Overlooked hidden gems, international & cult favorites (avoid obvious top-10 clichés)" else "Widely beloved, iconic mainstream hits"
                appendLine("- Popularity: $depth")
            }
        }

        if (mood.blendWatchHistory && tasteProfile.totalHistorySignals > 0) {
            val finished = (tasteProfile.completedTitles + tasteProfile.recentWatched)
                .map { it.title }
                .distinct()
                .take(if (hasExplicitRequest) 6 else 10)
            val saved = tasteProfile.savedWatchlist
                .map { it.title }
                .distinct()
                .take(if (hasExplicitRequest) 5 else 8)
            if (finished.isNotEmpty() || saved.isNotEmpty()) {
                appendLine()
                appendLine("=== PRIORITY 3 (LIGHT TASTE TIEBREAKER ONLY — NEVER OVERRIDE PRIORITY 1) ===")
                if (finished.isNotEmpty()) appendLine("- Titles user finished & enjoyed: ${finished.joinToString(", ")}")
                if (saved.isNotEmpty()) appendLine("- Titles user saved to watchlist: ${saved.joinToString(", ")}")
            }
        }

        if (dismissedTitles.isNotEmpty()) {
            appendLine()
            appendLine("- User explicitly rejected/hid these vibes (avoid similar mismatches): ${dismissedTitles.take(12).joinToString(", ")}")
        }

        val avoid = LinkedHashSet<String>()
        mood.seeds.forEach { avoid.add(it.title) }
        previouslyShownTitles.toList().takeLast(18).forEach { avoid.add(it) }
        dismissedTitles.take(16).forEach { avoid.add(it) }
        if (mood.excludeAlreadyWatched) {
            tasteProfile.completedTitles.take(18).forEach { avoid.add(it.title) }
            tasteProfile.recentWatched.take(10).forEach { avoid.add(it.title) }
        }

        if (avoid.isNotEmpty()) {
            appendLine("- Do NOT output any of these titles: ${avoid.take(45).joinToString(", ")}")
        }
    }

    private fun describeWarmth(warmth: Float): String = when {
        warmth <= 0.22f -> "Very dark, brooding, tense, raw, or haunting"
        warmth <= 0.42f -> "Moody, shadowy, dramatic, or emotionally charged"
        warmth <= 0.62f -> "Balanced emotional blend — bittersweet, nuanced, or human"
        warmth <= 0.80f -> "Warm, uplifting, charming, or heartfelt"
        else -> "Bright, joyful, feel-good, witty, or comforting"
    }

    private fun describePace(pace: Float): String = when {
        pace <= 0.24f -> "Patient, hypnotic, atmospheric slow-burn"
        pace <= 0.45f -> "Deliberate, immersive character-driven pacing"
        pace <= 0.68f -> "Smooth, engaging, well-paced momentum"
        pace <= 0.84f -> "Fast, gripping, tightly plotted page-turner"
        else -> "Relentless, high-adrenaline, propulsive energy"
    }

    internal fun parsePicksFromResponse(rawResponseBody: String): List<GeminiRawPick> {
        if (rawResponseBody.isBlank()) return emptyList()
        val text = extractCandidateText(rawResponseBody) ?: return emptyList()
        val cleaned = extractJsonObjectString(text)
        if (cleaned != null) {
            val resilient = parsePicksLeniently(cleaned)
            if (resilient.isNotEmpty()) return resilient
            try {
                val payload = json.decodeFromString<GeminiRawRecommendationPayload>(cleaned)
                val valid = payload.picks.filter { it.title.isNotBlank() }
                if (valid.isNotEmpty()) return valid
            } catch (_: Exception) {
            }
        }
        val arrayOnly = extractJsonArrayString(text) ?: return emptyList()
        val resilientArr = parsePicksLeniently(arrayOnly)
        if (resilientArr.isNotEmpty()) return resilientArr
        return try {
            json.decodeFromString<List<GeminiRawPick>>(arrayOnly).filter { it.title.isNotBlank() }
        } catch (_: Exception) {
            emptyList()
        }
    }

    /**
     * Tolerant DOM JSON parser that survives common Gemini follow-up quirks:
     * - Alternate wrapper keys (`recommendations`, `movies`, `titles`, `results`, `items`)
     * - String years (`"2019"`, `"2019–2023"`) instead of integer `2019`
     * - Alternate reason keys (`why`, `why_for_you`, `description`, `pitch`)
     */
    private fun parsePicksLeniently(jsonSlice: String): List<GeminiRawPick> {
        return try {
            val root = json.parseToJsonElement(jsonSlice)
            val array = when {
                root is kotlinx.serialization.json.JsonArray -> root
                root is kotlinx.serialization.json.JsonObject -> {
                    val preferredKeys = listOf("picks", "recommendations", "movies", "titles", "results", "items")
                    preferredKeys.firstNotNullOfOrNull { k ->
                        root[k] as? kotlinx.serialization.json.JsonArray
                    } ?: root.values.firstOrNull { it is kotlinx.serialization.json.JsonArray } as? kotlinx.serialization.json.JsonArray
                }
                else -> null
            } ?: return emptyList()

            val yearRegex = Regex("""\b(19\d{2}|20\d{2})\b""")
            array.mapNotNull { elem ->
                val obj = elem as? kotlinx.serialization.json.JsonObject ?: return@mapNotNull null
                val title = (obj["title"] ?: obj["name"])?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                if (title.isBlank()) return@mapNotNull null

                val rawYear = obj["year"]?.jsonPrimitive?.contentOrNull?.trim()
                val year = rawYear?.toIntOrNull()
                    ?: rawYear?.let { yearRegex.find(it)?.groupValues?.getOrNull(1)?.toIntOrNull() }

                val mediaType = (obj["media_type"] ?: obj["type"] ?: obj["mediaType"])
                    ?.jsonPrimitive?.contentOrNull?.trim().orEmpty().ifBlank { "movie" }
                val reason = (obj["reason"] ?: obj["why_for_you"] ?: obj["why"] ?: obj["description"] ?: obj["pitch"])
                    ?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                val colorHint = (obj["color_hint"] ?: obj["accent"] ?: obj["color"])
                    ?.jsonPrimitive?.contentOrNull?.trim()

                GeminiRawPick(
                    title = title,
                    year = year,
                    media_type = mediaType,
                    reason = reason,
                    color_hint = colorHint
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun extractCandidateText(rawResponseBody: String): String? {
        return try {
            val root = json.parseToJsonElement(rawResponseBody).jsonObject
            val candidates = root["candidates"]?.jsonArray ?: return null
            val firstCandidate = candidates.firstOrNull()?.jsonObject ?: return null
            val parts = firstCandidate["content"]?.jsonObject?.get("parts")?.jsonArray ?: return null
            parts.mapNotNull { part ->
                val obj = part.jsonObject
                val isThought = obj["thought"]?.jsonPrimitive?.contentOrNull?.equals("true", ignoreCase = true) == true
                if (isThought) null else obj["text"]?.jsonPrimitive?.contentOrNull
            }.joinToString("\n").trim().takeIf { it.isNotBlank() }
        } catch (_: Exception) {
            null
        }
    }

    private fun extractJsonObjectString(raw: String): String? {
        val unfenced = raw
            .replace(Regex("""^```(?:json)?\s*""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\s*```$"""), "")
            .trim()
        val start = unfenced.indexOf('{')
        val end = unfenced.lastIndexOf('}')
        if (start >= 0 && end > start) {
            return unfenced.substring(start, end + 1)
        }
        return null
    }

    private fun extractJsonArrayString(raw: String): String? {
        val start = raw.indexOf('[')
        val end = raw.lastIndexOf(']')
        if (start >= 0 && end > start) {
            return raw.substring(start, end + 1)
        }
        return null
    }

    private fun parseApiErrorMessage(code: Int, body: String): String {
        val apiMsg = try {
            json.parseToJsonElement(body).jsonObject["error"]
                ?.jsonObject?.get("message")?.jsonPrimitive?.contentOrNull
        } catch (_: Exception) {
            null
        }
        val lower = (apiMsg ?: body).lowercase(Locale.US)
        return when {
            lower.contains("api_key_invalid") || lower.contains("api key not valid") ->
                "Google didn't recognize that API key. Copy the full key from Google AI Studio and try again."
            lower.contains("api key expired") ->
                "This API key has expired. Create a fresh free key in Google AI Studio."
            GeminiModelCatalog.isZeroQuotaOrUnavailableForTier(code, body) ->
                "This model isn't included on the free tier for your key. Tap Refresh in key settings."
            code == 403 ->
                "This key doesn't have permission for Gemini. Check it in Google AI Studio."
            code == 429 || lower.contains("resource_exhausted") || lower.contains("quota") ->
                "Free-tier rate limit reached right now. Wait a few seconds and try again."
            code in 500..599 ->
                "Google AI Studio is momentarily busy. Try again in a moment."
            else -> apiMsg?.take(140) ?: "Google AI Studio returned an error ($code). Try again."
        }
    }

    private class ApiHttpException(val statusCode: Int, message: String) : IOException(message)
}
