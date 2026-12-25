package com.kuneplay.app.core.util

import com.kuneplay.app.core.addons.ImdbSuggestionClient
import com.kuneplay.app.core.model.MediaType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FuzzySearchAndImdbSuggestionTest {

    @Test
    fun fuzzyMatcherHandlesMissingSpacesAndPunctuation() {
        assertEquals(6, FuzzySearchMatcher.matchTier("Breaking Bad", "breakingbad"))
        assertEquals(6, FuzzySearchMatcher.matchTier("3 Idiots", "3idiots"))
        assertEquals(6, FuzzySearchMatcher.matchTier("Stranger Things", "strangerthings"))
        assertEquals(6, FuzzySearchMatcher.matchTier("Spider-Man", "spiderman"))
        assertTrue(FuzzySearchMatcher.matchTier("K.G.F: Chapter 2", "kgf") >= 4)
    }

    @Test
    fun fuzzyMatcherHandlesTyposAndTranspositions() {
        assertTrue(FuzzySearchMatcher.matches("Breaking Bad", "braking bad"))
        assertTrue(FuzzySearchMatcher.matches("Avengers: Doomsday", "avngers"))
        assertTrue(FuzzySearchMatcher.matches("Interstellar", "interstelar"))
        assertTrue(FuzzySearchMatcher.matches("The Dark Knight", "the dark knigt"))
        assertTrue(FuzzySearchMatcher.matches("Jujutsu Kaisen", "jujutsu kisen"))
        assertTrue(FuzzySearchMatcher.matches("Baahubali: The Beginning", "bahubali"))
        assertTrue(FuzzySearchMatcher.matches("Oppenheimer", "oppenhiemer"))
    }

    @Test
    fun fuzzyMatcherFoldsDiacriticsAndRejectsUnrelatedTitles() {
        assertEquals(6, FuzzySearchMatcher.matchTier("Eşref Tek", "esref tek"))
        assertEquals(6, FuzzySearchMatcher.matchTier("Amélie", "amelie"))
        assertFalse(FuzzySearchMatcher.matches("Inception", "batman"))
        assertFalse(FuzzySearchMatcher.matches("War", "saw"))
    }

    @Test
    fun imdbSuggestionClientParsesFiltersAndNormalizesCorrection() {
        val samplePayload = """
            {
              "d": [
                {
                  "id": "in0000274",
                  "l": "Breaking Bad",
                  "s": "Franchise"
                },
                {
                  "id": "nm0186505",
                  "l": "Bryan Cranston",
                  "s": "Actor"
                },
                {
                  "id": "tt0903747",
                  "l": "Breaking Bad",
                  "qid": "tvSeries",
                  "y": 2008,
                  "i": {
                    "imageUrl": "https://m.media-amazon.com/images/M/MV5BTEST._V1_.jpg"
                  }
                },
                {
                  "id": "tt9243946",
                  "l": "El Camino: A Breaking Bad Movie",
                  "qid": "movie",
                  "y": 2019,
                  "i": {
                    "imageUrl": "https://m.media-amazon.com/images/M/MV5BELCAMINO._V1_.jpg"
                  }
                },
                {
                  "id": "tt9999999",
                  "l": "Breaking Bad: The Game",
                  "qid": "videoGame",
                  "y": 2019
                }
              ]
            }
        """.trimIndent()

        val result = ImdbSuggestionClient.parseSuggestions(samplePayload, "braking bad")
        assertEquals(2, result.items.size)
        assertEquals("tt0903747", result.items[0].id)
        assertEquals(MediaType.TV_SERIES, result.items[0].type)
        assertEquals("https://m.media-amazon.com/images/M/MV5BTEST._V1_UX500_.jpg", result.items[0].posterUrl)
        assertEquals("tt9243946", result.items[1].id)
        assertEquals(MediaType.MOVIE, result.items[1].type)
        assertEquals("Breaking Bad", result.suggestedQuery)

        assertNotNull(ImdbSuggestionClient.buildSuggestionUrl("Eşref Tek"))
        assertEquals(
            "https://v3.sg.media-imdb.com/suggestion/e/esref%20tek.json",
            ImdbSuggestionClient.buildSuggestionUrl("Eşref Tek")
        )
    }
}
