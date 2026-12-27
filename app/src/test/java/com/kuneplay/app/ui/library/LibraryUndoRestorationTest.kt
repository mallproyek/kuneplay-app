package com.kuneplay.app.ui.library

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.kuneplay.app.core.model.MediaType
import com.kuneplay.app.data.local.AppDatabase
import com.kuneplay.app.data.local.PlaybackHistoryEntity
import com.kuneplay.app.data.local.WatchlistEntity
import com.kuneplay.app.data.preferences.PreferencesRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LibraryUndoRestorationTest {

    private lateinit var context: Application

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
    }

    @Test
    fun testLibraryViewModel_removeFromCurrentFilterWithUndo_restoresWatchlistAndHistoryAndFavorites() = runBlocking {
        val db = AppDatabase.getInstance(context)
        val watchlistDao = db.watchlistDao()
        val historyDao = db.playbackHistoryDao()
        val prefRepo = PreferencesRepository.getInstance(context)

        watchlistDao.deleteBatch(listOf("test_m1", "test_m2"), "default_user")
        historyDao.deleteBatch(listOf("default_user::test::test_m1", "default_user::test::test_m2"))

        watchlistDao.insert(
            WatchlistEntity(
                mediaId = "test_m1",
                profileId = "default_user",
                title = "Test Movie 1",
                posterUrl = "http://example.com/p1.jpg",
                backdropUrl = null,
                mediaType = "MOVIE",
                rating = 8.5,
                year = 2024,
                status = "TO_BE_WATCHED"
            )
        )
        historyDao.upsert(
            PlaybackHistoryEntity(
                id = "default_user::test::test_m2",
                mediaId = "test_m2",
                title = "Test Series 2",
                episodeTitle = "Ep 1",
                seasonNumber = 1,
                episodeNumber = 1,
                posterUrl = "http://example.com/p2.jpg",
                backdropUrl = null,
                currentPositionMs = 50000L,
                durationMs = 120000L,
                isCompleted = false,
                provider = "test",
                mediaType = "TV_SERIES"
            )
        )

        if ("test_m1" !in prefRepo.favoriteMediaIds.first()) {
            prefRepo.toggleFavorite("test_m1")
        }

        val viewModel = LibraryViewModel(context)
        val item1 = LibraryItem(
            id = "test_m1", mediaId = "test_m1", title = "Test Movie 1",
            posterUrl = "http://example.com/p1.jpg", backdropUrl = null,
            mediaType = MediaType.MOVIE, rating = 8.5, year = 2024,
            isWatchlist = true, isHistory = false, isFavorite = true
        )
        val item2 = LibraryItem(
            id = "default_user::test::test_m2", mediaId = "test_m2", title = "Test Series 2",
            episodeTitle = "Ep 1", seasonNumber = 1, episodeNumber = 1,
            posterUrl = "http://example.com/p2.jpg", backdropUrl = null,
            mediaType = MediaType.TV_SERIES, rating = null, year = null,
            currentPositionMs = 50000L, durationMs = 120000L,
            isWatchlist = false, isHistory = true, isFavorite = false
        )

        var undoCallback: (() -> Unit)? = null
        viewModel.removeFromCurrentFilterWithUndo(listOf(item1, item2)) { undoCallback = it }
        assertNotNull(undoCallback)

        val deleteStart = System.currentTimeMillis()
        while (("test_m1" in prefRepo.favoriteMediaIds.first() || watchlistDao.countWatchlist("test_m1", "default_user") > 0) &&
            (System.currentTimeMillis() - deleteStart < 3000L)
        ) {
            ShadowLooper.idleMainLooper()
            Thread.sleep(20L)
            ShadowLooper.idleMainLooper()
        }

        assertEquals(0, watchlistDao.countWatchlist("test_m1", "default_user"))
        assertEquals(null, historyDao.getProgress("default_user::test::test_m2"))
        assertFalse(prefRepo.favoriteMediaIds.first().contains("test_m1"))

        undoCallback?.invoke()

        val undoStart = System.currentTimeMillis()
        while (("test_m1" !in prefRepo.favoriteMediaIds.first() || watchlistDao.countWatchlist("test_m1", "default_user") == 0) &&
            (System.currentTimeMillis() - undoStart < 3000L)
        ) {
            ShadowLooper.idleMainLooper()
            Thread.sleep(20L)
            ShadowLooper.idleMainLooper()
        }

        assertEquals(1, watchlistDao.countWatchlist("test_m1", "default_user"))
        val restoredHistory = historyDao.getProgress("default_user::test::test_m2")
        assertNotNull(restoredHistory)
        assertEquals(50000L, restoredHistory?.currentPositionMs)
        assertTrue(prefRepo.favoriteMediaIds.first().contains("test_m1"))
    }

    @Test
    fun testLibraryViewModel_watchlistFilterDeletion_doesNotCorruptFavoritesOnUndo() = runBlocking {
        val db = AppDatabase.getInstance(context)
        val watchlistDao = db.watchlistDao()
        val prefRepo = PreferencesRepository.getInstance(context)

        val testMediaId = "test_non_fav_m1"
        watchlistDao.deleteBatch(listOf(testMediaId), "default_user")
        prefRepo.setFavorite(testMediaId, false)

        watchlistDao.insert(
            WatchlistEntity(
                mediaId = testMediaId,
                profileId = "default_user",
                title = "Non Favorite Item",
                posterUrl = null,
                backdropUrl = null,
                mediaType = "MOVIE",
                rating = 7.0,
                year = 2024,
                status = "TO_BE_WATCHED"
            )
        )

        val viewModel = LibraryViewModel(context)
        viewModel.selectFilter(LibraryFilter.WATCHLIST)

        val libraryItem = LibraryItem(
            id = testMediaId, mediaId = testMediaId, title = "Non Favorite Item",
            posterUrl = null, backdropUrl = null, mediaType = MediaType.MOVIE,
            rating = 7.0, year = 2024, isWatchlist = true, isHistory = false, isFavorite = false
        )

        var undoCallback: (() -> Unit)? = null
        viewModel.removeFromCurrentFilterWithUndo(listOf(libraryItem)) { undoCallback = it }

        val deleteStart = System.currentTimeMillis()
        while (watchlistDao.countWatchlist(testMediaId, "default_user") > 0 &&
            (System.currentTimeMillis() - deleteStart < 3000L)
        ) {
            ShadowLooper.idleMainLooper()
            Thread.sleep(20L)
            ShadowLooper.idleMainLooper()
        }
        assertEquals(0, watchlistDao.countWatchlist(testMediaId, "default_user"))
        assertFalse(prefRepo.favoriteMediaIds.first().contains(testMediaId))

        undoCallback?.invoke()
        val undoStart = System.currentTimeMillis()
        while (watchlistDao.countWatchlist(testMediaId, "default_user") == 0 &&
            (System.currentTimeMillis() - undoStart < 3000L)
        ) {
            ShadowLooper.idleMainLooper()
            Thread.sleep(20L)
            ShadowLooper.idleMainLooper()
        }

        assertEquals(1, watchlistDao.countWatchlist(testMediaId, "default_user"))
        assertFalse(prefRepo.favoriteMediaIds.first().contains(testMediaId))
    }

    @Test
    fun testSelectFilterWatchingAndToBeWatchedStayInSavedSection() = runBlocking {
        val viewModel = LibraryViewModel(context)
        viewModel.selectSection(LibrarySection.PLAYLIST)
        assertEquals(LibrarySection.PLAYLIST, viewModel.selectedSection.value)

        viewModel.selectFilter(LibraryFilter.WATCHING)
        assertEquals(LibraryFilter.WATCHING, viewModel.selectedFilter.value)
        assertEquals(LibrarySection.SAVED, viewModel.selectedSection.value)

        viewModel.selectSection(LibrarySection.PLAYLIST)
        viewModel.selectFilter(LibraryFilter.TO_BE_WATCHED)
        assertEquals(LibraryFilter.TO_BE_WATCHED, viewModel.selectedFilter.value)
        assertEquals(LibrarySection.SAVED, viewModel.selectedSection.value)

        // Both filters remain valid when switching back to the Saved section
        viewModel.selectSection(LibrarySection.SAVED)
        assertEquals(LibraryFilter.TO_BE_WATCHED, viewModel.selectedFilter.value)
    }
}
