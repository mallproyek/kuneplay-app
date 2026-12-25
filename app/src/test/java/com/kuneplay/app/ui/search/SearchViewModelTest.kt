package com.kuneplay.app.ui.search

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.kuneplay.app.core.model.MediaItem
import com.kuneplay.app.core.model.MediaType
import com.kuneplay.app.data.preferences.PreferencesRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SearchViewModelTest {

    private lateinit var app: Application
    private lateinit var prefsRepo: PreferencesRepository

    @Before
    fun setup() {
        app = ApplicationProvider.getApplicationContext()
        prefsRepo = PreferencesRepository.getInstance(app)
    }

    @Test
    fun testRecentSearchesAddClearAndRestore() = runBlocking {
        prefsRepo.clearRecentSearches()
        prefsRepo.addRecentSearch("Batman")
        prefsRepo.addRecentSearch("Superman")

        val recents = prefsRepo.recentSearches.first()
        assertTrue(recents.contains("Superman"))
        assertTrue(recents.contains("Batman"))

        // Simulate "Clear all"
        val savedBackup = recents
        prefsRepo.clearRecentSearches()
        val emptyRecents = prefsRepo.recentSearches.first()
        assertTrue(emptyRecents.isEmpty())

        // Simulate "Undo" via restoreRecentSearches
        prefsRepo.restoreRecentSearches(savedBackup)
        val restoredRecents = prefsRepo.recentSearches.first()
        assertEquals(savedBackup, restoredRecents)
    }

    @Test
    fun testRecentSearchesSingleItemRemoval() = runBlocking {
        prefsRepo.clearRecentSearches()
        prefsRepo.addRecentSearch("Inception")
        prefsRepo.addRecentSearch("Interstellar")

        val recentsBefore = prefsRepo.recentSearches.first()
        assertEquals(2, recentsBefore.size)

        // Remove "Inception"
        prefsRepo.removeRecentSearch("Inception")
        val recentsAfter = prefsRepo.recentSearches.first()
        assertEquals(1, recentsAfter.size)
        assertFalse(recentsAfter.contains("Inception"))
        assertTrue(recentsAfter.contains("Interstellar"))
    }

    @Test
    fun testPreviouslyReservedKeywordsBehaveAsStandardQueries() {
        val vm = SearchViewModel(app)
        vm.onQueryChange("::private")
        assertEquals("::private", vm.currentQuery.value)

        vm.onQueryChange("::vault")
        assertEquals("::vault", vm.currentQuery.value)
    }

    @Test
    fun testClearQueryMaintainsResultsActiveStateWhenInResultsMode() {
        val vm = SearchViewModel(app)
        vm.isResultsActive.value = true
        vm.onQueryChange("Dune")
        assertEquals("Dune", vm.currentQuery.value)

        vm.clearQuery()
        assertEquals("", vm.currentQuery.value)
        assertTrue("Results mode must stay active when clearQuery() is called in results mode", vm.isResultsActive.value)
        assertFalse(vm.isRefining.value)
        val state = vm.uiState.value
        assertTrue("uiState must be Results with empty list when query is cleared in results mode", state is SearchUiState.Results && state.items.isEmpty())
    }

    @Test
    fun testOnQueryChangeBlankClearsResultsInResultsMode() {
        val vm = SearchViewModel(app)
        vm.isResultsActive.value = true
        vm.onQueryChange("Batman")
        assertEquals("Batman", vm.currentQuery.value)

        // Backspacing to blank
        vm.onQueryChange("")
        assertEquals("", vm.currentQuery.value)
        assertTrue(vm.isResultsActive.value)
        assertFalse(vm.isRefining.value)
        val state = vm.uiState.value
        assertTrue("uiState must be Results with empty list when query is blank in results mode", state is SearchUiState.Results && state.items.isEmpty())
    }

    @Test
    fun testBackToSearchResetsResultsActiveAndRefining() {
        val vm = SearchViewModel(app)
        vm.isResultsActive.value = true
        vm.isRefining.value = true

        vm.backToSearch()
        assertFalse(vm.isResultsActive.value)
        assertFalse(vm.isRefining.value)
    }

    @Test
    fun testOnQueryChangeDoesNotSearchOnlineUntilSubmitted() = runBlocking {
        val searchCalls = java.util.concurrent.atomic.AtomicInteger(0)
        val fakeRepo = object : com.kuneplay.app.core.repository.ProviderRepository(com.kuneplay.app.core.registry.PluginRegistry()) {
            override fun searchGlobalProgressive(query: String): kotlinx.coroutines.flow.Flow<com.kuneplay.app.core.repository.GlobalSearchSnapshot> {
                searchCalls.incrementAndGet()
                return kotlinx.coroutines.flow.flowOf(
                    com.kuneplay.app.core.repository.GlobalSearchSnapshot(
                        items = listOf(
                            MediaItem(
                                id = "66732",
                                title = "Stranger Things",
                                url = "tmdb://66732",
                                posterUrl = "https://image.tmdb.org/t/p/w780/st.jpg",
                                type = MediaType.TV_SERIES,
                                year = 2016,
                                rating = "8.6"
                            )
                        ),
                        isRefining = false
                    )
                )
            }
        }

        val vm = SearchViewModel(app, fakeRepo)
        vm.onQueryChange("stranger")
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        kotlinx.coroutines.delay(700L)
        org.robolectric.shadows.ShadowLooper.idleMainLooper()

        assertEquals(0, searchCalls.get())
        assertFalse(vm.isResultsActive.value)

        vm.submitImmediateSearch("stranger")
        val deadline = System.currentTimeMillis() + 2000L
        while (searchCalls.get() == 0 && System.currentTimeMillis() < deadline) {
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            kotlinx.coroutines.delay(20L)
        }
        org.robolectric.shadows.ShadowLooper.idleMainLooper()

        assertEquals(1, searchCalls.get())
        assertTrue(vm.isResultsActive.value)
        assertEquals("stranger", vm.submittedQuery.value)
    }

    @Test
    fun testRankSearchResultsBestMatchOrdersExactPrefixLatestAndDemotesUnratedStubs() {
        val items = listOf(
            MediaItem(
                id = "stub",
                title = "Dune: Messiah",
                url = "tmdb://stub",
                posterUrl = null,
                type = MediaType.MOVIE,
                year = 2027,
                rating = null,
                releaseDate = "2027-12-01"
            ),
            MediaItem(
                id = "old_prefix",
                title = "Dune: Frank Herbert",
                url = "tmdb://old",
                posterUrl = "https://image.tmdb.org/t/p/w780/old.jpg",
                type = MediaType.TV_SERIES,
                year = 2000,
                rating = "7.4",
                releaseDate = "2000-12-03"
            ),
            MediaItem(
                id = "new_prefix",
                title = "Dune: Part Two",
                url = "tmdb://new",
                posterUrl = "https://image.tmdb.org/t/p/w780/new.jpg",
                type = MediaType.MOVIE,
                year = 2024,
                rating = "8.3",
                releaseDate = "2024-02-27"
            ),
            MediaItem(
                id = "exact_old",
                title = "Dune",
                url = "tmdb://1984",
                posterUrl = "https://image.tmdb.org/t/p/w780/1984.jpg",
                type = MediaType.MOVIE,
                year = 1984,
                rating = "6.3",
                releaseDate = "1984-12-14"
            ),
            MediaItem(
                id = "exact_new",
                title = "Dune",
                url = "tmdb://2021",
                posterUrl = "https://image.tmdb.org/t/p/w780/2021.jpg",
                type = MediaType.MOVIE,
                year = 2021,
                rating = "7.8",
                releaseDate = "2021-09-15"
            ),
            MediaItem(
                id = "contains",
                title = "Jodorowsky's Dune",
                url = "tmdb://doc",
                posterUrl = "https://image.tmdb.org/t/p/w780/doc.jpg",
                type = MediaType.MOVIE,
                year = 2013,
                rating = "8.0",
                releaseDate = "2013-05-18"
            )
        )

        val ranked = rankSearchResultsBestMatch(items, "dune")
        assertEquals(
            listOf("exact_new", "exact_old", "new_prefix", "old_prefix", "stub", "contains"),
            ranked.map { it.id }
        )
    }
}
