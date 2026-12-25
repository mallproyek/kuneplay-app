package com.kuneplay.app.data.recommender

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GeminiModelCatalogTest {

    @Test
    fun parseAndRankModels_discoversGemini4HydrogenAnd38Flash_andExcludesMediaModels() {
        val samplePayload = """
            {
              "models": [
                {"name":"models/text-embedding-004","displayName":"Text Embedding 004","supportedGenerationMethods":["embedContent"]},
                {"name":"models/imagen-3.0-generate-002","displayName":"Imagen 3","supportedGenerationMethods":["generateContent"]},
                {"name":"models/gemini-2.5-flash-preview-tts","displayName":"Gemini 2.5 Flash TTS","supportedGenerationMethods":["generateContent"]},
                {"name":"models/gemini-1.5-flash","displayName":"Gemini 1.5 Flash","supportedGenerationMethods":["generateContent"]},
                {"name":"models/gemini-2.0-flash","displayName":"Gemini 2.0 Flash","supportedGenerationMethods":["generateContent"]},
                {"name":"models/gemini-2.5-flash","displayName":"Gemini 2.5 Flash","supportedGenerationMethods":["generateContent"]},
                {"name":"models/gemini-2.5-pro","displayName":"Gemini 2.5 Pro","supportedGenerationMethods":["generateContent"]},
                {"name":"models/gemini-3.8-flash","displayName":"Gemini 3.8 Flash","supportedGenerationMethods":["generateContent"]},
                {"name":"models/gemini-4-hydrogen","displayName":"Gemini 4 Hydrogen","supportedGenerationMethods":["generateContent"]},
                {"name":"models/gemini-4-carbon","displayName":"Gemini 4 Carbon","supportedGenerationMethods":["generateContent"]},
                {"name":"models/gemma-3-27b-it","displayName":"Gemma 3 27B","supportedGenerationMethods":["generateContent"]}
              ]
            }
        """.trimIndent()

        val ranked = GeminiModelCatalog.parseAndRankModelsJson(samplePayload)
        val ids = ranked.map { it.id }

        assertFalse(ids.any { it.contains("embedding") })
        assertFalse(ids.any { it.contains("imagen") })
        assertFalse(ids.any { it.contains("tts") })
        assertFalse(ids.any { it.contains("gemma") })
        assertFalse(ids.any { it.contains("1.5") })

        assertEquals("gemini-4-hydrogen", ranked.first().id)
        assertEquals("Best", ranked.first().badge)
        assertTrue(ids.contains("gemini-3.8-flash"))
        assertTrue(ids.contains("gemini-4-carbon"))

        val probeList = GeminiModelCatalog.selectProbeCandidates(ranked, limit = 24).map { it.id }
        assertTrue("Gemini 4 Hydrogen must be probed", probeList.contains("gemini-4-hydrogen"))
        assertTrue("Gemini 3.8 Flash must be probed", probeList.contains("gemini-3.8-flash"))
    }

    @Test
    fun detectZeroQuotaPaidOnlyResponses_andResolveFastThinkingModes() {
        val paidOnlyBody = """{"error":{"code":429,"message":"Quota exceeded for metric: generate_content_free_tier_requests, limit: 0"}}"""
        assertTrue(GeminiModelCatalog.isZeroQuotaOrUnavailableForTier(429, paidOnlyBody))
        assertTrue(GeminiModelCatalog.isZeroQuotaOrUnavailableForTier(404, "not found"))

        val transientRpmBody = """{"error":{"code":429,"message":"Resource has been exhausted (e.g. check quota). Try again in 30s."}}"""
        assertFalse(GeminiModelCatalog.isZeroQuotaOrUnavailableForTier(429, transientRpmBody))

        val models = GeminiModelCatalog.parseAndRankModelsJson(
            """
            {
              "models": [
                {"name":"models/gemini-4-hydrogen","displayName":"Gemini 4 Hydrogen","supportedGenerationMethods":["generateContent"]},
                {"name":"models/gemini-3.8-flash","displayName":"Gemini 3.8 Flash","supportedGenerationMethods":["generateContent"]},
                {"name":"models/gemini-2.5-flash","displayName":"Gemini 2.5 Flash","supportedGenerationMethods":["generateContent"]},
                {"name":"models/gemini-2.5-pro","displayName":"Gemini 2.5 Pro","supportedGenerationMethods":["generateContent"]},
                {"name":"models/gemini-2.0-flash","displayName":"Gemini 2.0 Flash","supportedGenerationMethods":["generateContent"]}
              ]
            }
            """.trimIndent()
        ).associateBy { it.id }

        assertEquals(GeminiModelCatalog.ThinkingMode.None, GeminiModelCatalog.resolveFastThinkingMode(models.getValue("gemini-4-hydrogen")))
        assertEquals(GeminiModelCatalog.ThinkingMode.Level("LOW"), GeminiModelCatalog.resolveFastThinkingMode(models.getValue("gemini-3.8-flash")))
        assertEquals(GeminiModelCatalog.ThinkingMode.Budget(256), GeminiModelCatalog.resolveFastThinkingMode(models.getValue("gemini-2.5-flash")))
        assertEquals(GeminiModelCatalog.ThinkingMode.Budget(256), GeminiModelCatalog.resolveFastThinkingMode(models.getValue("gemini-2.5-pro")))
        assertEquals(GeminiModelCatalog.ThinkingMode.None, GeminiModelCatalog.resolveFastThinkingMode(models.getValue("gemini-2.0-flash")))
    }

    @Test
    fun buildExecutionOrder_respectsUserPreferredModelAndIncludesFreeFriendlyFallbacks() {
        val models = GeminiModelCatalog.parseAndRankModelsJson(
            """
            {
              "models": [
                {"name":"models/gemini-2.5-pro","displayName":"Gemini 2.5 Pro","supportedGenerationMethods":["generateContent"]},
                {"name":"models/gemini-2.5-flash","displayName":"Gemini 2.5 Flash","supportedGenerationMethods":["generateContent"]},
                {"name":"models/gemini-2.5-flash-lite","displayName":"Gemini 2.5 Flash-Lite","supportedGenerationMethods":["generateContent"]}
              ]
            }
            """.trimIndent()
        )

        val autoResolved = GeminiModelCatalog.resolveEffectiveModel(models, GeminiVaultSnapshot.AUTO_MODEL_ID)
        assertNotNull(autoResolved)
        assertEquals("gemini-2.5-flash", autoResolved?.id)

        val proQueue = GeminiModelCatalog.buildExecutionOrder(models, preferredModelId = "gemini-2.5-pro")
        assertEquals("gemini-2.5-pro", proQueue.first().id)
        assertTrue(proQueue.drop(1).any { it.id == "gemini-2.5-flash" })
    }

    @Test
    fun parsePicksFromResponse_handlesThinkingPartsAndFencedJson() {
        val client = GeminiApiClient()
        val apiBody = """
            {
              "candidates": [
                {
                  "content": {
                    "parts": [
                      {"thought": true, "text": "Internal reasoning..."},
                      {"text": "```json\n{\"picks\":[{\"title\":\"Prisoners\",\"year\":2013,\"media_type\":\"movie\",\"reason\":\"Patient, rain-soaked moral dread with unforgettable performances.\",\"color_hint\":\"#6C8088\"}]}\n```"}
                    ]
                  }
                }
              ]
            }
        """.trimIndent()

        val picks = client.parsePicksFromResponse(apiBody)
        assertEquals(1, picks.size)
        assertEquals("Prisoners", picks[0].title)
        assertEquals(2013, picks[0].year)
        assertEquals("Patient, rain-soaked moral dread with unforgettable performances.", picks[0].reason)
        assertEquals("#6C8088", picks[0].color_hint)
    }

    @Test
    fun parsePicksFromResponse_survivesAlternateWrapperKeysAndStringYearRanges() {
        val client = GeminiApiClient()
        val apiBody = """
            {
              "candidates": [
                {
                  "content": {
                    "parts": [
                      {"text": "{\"recommendations\":[{\"name\":\"Dark\",\"year\":\"2017–2020\",\"type\":\"tv\",\"why\":\"Labyrinthine German sci-fi mystery soaked in rain and fate.\"}]}"}
                    ]
                  }
                }
              ]
            }
        """.trimIndent()

        val picks = client.parsePicksFromResponse(apiBody)
        assertEquals(1, picks.size)
        assertEquals("Dark", picks[0].title)
        assertEquals(2017, picks[0].year)
        assertEquals("tv", picks[0].media_type)
        assertTrue(picks[0].reason.contains("German sci-fi"))
    }

    @Test
    fun buildUserPrompt_prioritizesSeedDnaAndOmitsUntouchedDefaultMoodSliders() {
        val client = GeminiApiClient()
        val seed = SeedMediaItem(id = "216015", title = "Fifty Shades of Grey", year = 2015)
        val ctx = SeedEnrichedContext(
            seed = seed,
            genres = listOf("Drama", "Romance", "Thriller"),
            contentRating = "R",
            synopsis = "A literature student enters an intense sensual relationship with a wealthy billionaire.",
            tmdbSimilarTitles = listOf("365 Days (2020)", "Secretary (2002)", "After (2019)")
        )
        val mood = RecommenderMoodState(seeds = listOf(seed), moodFieldTouched = false)
        val profile = UserTasteProfile(
            completedTitles = listOf(TasteTitle(mediaId = "1", title = "Toy Story", isCompleted = true))
        )

        val prompt = client.buildUserPrompt(
            mood = mood,
            tasteProfile = profile,
            previouslyShownTitles = emptySet(),
            dismissedTitles = setOf("the notebook"),
            refinementShift = null,
            seedContexts = listOf(ctx)
        )

        assertTrue(prompt.contains("PRIORITY 1"))
        assertTrue(prompt.contains("Fifty Shades of Grey (2015) [R]"))
        assertTrue(prompt.contains("365 Days (2020)"))
        assertTrue(prompt.indexOf("Fifty Shades of Grey") < prompt.indexOf("Toy Story"))
        assertFalse("Untouched default mood pad must not dilute explicit seed picks", prompt.contains("PRIORITY 2"))
    }
}
