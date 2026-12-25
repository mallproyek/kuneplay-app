package com.kuneplay.app.ui.details

import androidx.compose.ui.graphics.Color
import com.kuneplay.app.core.model.MediaItem
import com.kuneplay.app.core.model.MediaType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MoreLikeThisHelpersTest {

    private fun sampleItem(id: String, poster: String? = null, backdrop: String? = null) = MediaItem(
        id = id,
        title = "Title $id",
        url = "tmdb://$id",
        posterUrl = poster,
        backdropUrl = backdrop,
        type = MediaType.MOVIE
    )

    @Test
    fun whiteFallbackTintMapsToCoolSlateWhileColoredTintIsPreserved() {
        val slate = resolveAiAmbientTintColor(Color.White)
        assertEquals(Color(0xFF8C9BB5), slate)

        val amber = Color(0xFFD98B3E)
        assertEquals(amber, resolveAiAmbientTintColor(amber))
    }

    @Test
    fun backFanPosterPrefersDistinctRecommendationThenBackdropThenNull() {
        val recs = listOf(
            sampleItem("1", poster = "https://img/front.jpg"),
            sampleItem("2", poster = "https://img/rec2.jpg")
        )
        assertEquals(
            "https://img/rec2.jpg",
            resolveBackFanPosterUrl("https://img/front.jpg", "https://img/backdrop.jpg", recs)
        )
        assertEquals(
            "https://img/backdrop.jpg",
            resolveBackFanPosterUrl("https://img/front.jpg", "https://img/backdrop.jpg", emptyList())
        )
        assertNull(
            resolveBackFanPosterUrl("https://img/front.jpg", "https://img/front.jpg", emptyList())
        )
    }

    @Test
    fun sceneBackdropModeGuardsAgainstCopiedPosterUrlsAndMissingArt() {
        assertEquals(
            SceneBackdropMode.LANDSCAPE,
            resolveSceneBackdropMode("https://img/wide.jpg", "https://img/poster.jpg")
        )
        assertEquals(
            SceneBackdropMode.PORTRAIT_FALLBACK,
            resolveSceneBackdropMode("https://img/same.jpg", "https://img/same.jpg")
        )
        assertEquals(
            SceneBackdropMode.PORTRAIT_FALLBACK,
            resolveSceneBackdropMode(null, "https://img/poster.jpg")
        )
        assertEquals(
            SceneBackdropMode.EMPTY,
            resolveSceneBackdropMode(" ", null)
        )
    }

    @Test
    fun subMetaOmitsInvalidYearsAndJoinsCleanly() {
        assertEquals("2024 · Film", formatRelatedSubMeta(2024, "Film"))
        assertEquals("Series", formatRelatedSubMeta(null, "Series"))
        assertEquals("Anime", formatRelatedSubMeta(0, "Anime"))
        assertEquals("2025", formatRelatedSubMeta(2025, ""))
    }

    @Test
    fun sceneCardLogoOnlyShowsOnLandscapeCardsWhenAvailableAndHealthy() {
        assertTrue(shouldShowSceneCardLogo(SceneBackdropMode.LANDSCAPE, "https://img/logo.png", false))
        assertFalse(shouldShowSceneCardLogo(SceneBackdropMode.LANDSCAPE, "https://img/logo.png", true))
        assertFalse(shouldShowSceneCardLogo(SceneBackdropMode.LANDSCAPE, " ", false))
        assertFalse(shouldShowSceneCardLogo(SceneBackdropMode.PORTRAIT_FALLBACK, "https://img/logo.png", false))
        assertFalse(shouldShowSceneCardLogo(SceneBackdropMode.EMPTY, "https://img/logo.png", false))
    }
}
