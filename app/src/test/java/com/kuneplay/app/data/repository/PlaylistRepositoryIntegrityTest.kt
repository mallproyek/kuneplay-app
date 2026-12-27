package com.kuneplay.app.data.repository

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.kuneplay.app.data.auth.AuthAccessGate
import com.kuneplay.app.data.auth.AuthMode
import com.kuneplay.app.data.local.AtomicJsonStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PlaylistRepositoryIntegrityTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        PlaylistRepository.resetForTesting()
        AuthAccessGate.setAuthMode(AuthMode.AUTHENTICATED)
        AuthAccessGate.dismissPrompt()
        AuthAccessGate.consumeStatusBanner()
        context = ApplicationProvider.getApplicationContext()
        val storageFile = File(context.filesDir, "user_playlists.json")
        if (storageFile.exists()) {
            storageFile.delete()
        }
    }

    @Test
    fun testStartupDoesNotOverwriteExistingDiskPlaylists() = runBlocking {
        // Pre-populate disk file with existing playlists
        val storageFile = File(context.filesDir, "user_playlists.json")
        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
        val diskPlaylists = listOf(
            Playlist(id = "disk_pl_1", title = "Favorites 2023", items = emptyList()),
            Playlist(id = "disk_pl_2", title = "Anime Watchlist", items = emptyList())
        )
        val initialStore = AtomicJsonStore(
            file = storageFile,
            serializer = ListSerializer(Playlist.serializer()),
            default = emptyList<Playlist>()
        )
        initialStore.write(diskPlaylists)

        // Instantiate repository (simulates app startup)
        val repo = PlaylistRepository.getInstance(context)

        // Immediately create a new playlist before waiting
        val created = repo.createPlaylist("Startup Added Playlist")
        assertNotNull(created)

        // Give coroutines a brief moment to complete serialization
        kotlinx.coroutines.delay(200)

        // Verify in-memory state
        val inMemory = repo.userPlaylists.value
        assertTrue("Must contain newly created playlist", inMemory.any { it.id == created.id })
        assertTrue("Must retain disk playlist 1", inMemory.any { it.id == "disk_pl_1" })
        assertTrue("Must retain disk playlist 2", inMemory.any { it.id == "disk_pl_2" })
        assertEquals(3, inMemory.size)

        // Verify disk state
        val onDisk = initialStore.read()
        assertTrue("Disk must contain newly created playlist", onDisk.any { it.id == created.id })
        assertTrue("Disk must retain disk playlist 1", onDisk.any { it.id == "disk_pl_1" })
        assertTrue("Disk must retain disk playlist 2", onDisk.any { it.id == "disk_pl_2" })
        assertEquals(3, onDisk.size)
    }

    @Test
    fun testAddItemAndRemoveItemSerialization() = runBlocking {
        val repo = PlaylistRepository.getInstance(context)
        val playlist = repo.createPlaylist("Test Items Playlist")

        val item1 = PlaylistItem(
            mediaId = "movie_101",
            title = "Movie 101",
            posterUrl = "https://example.com/p1.jpg"
        )
        val item2 = PlaylistItem(
            mediaId = "tv_202",
            title = "TV Show 202",
            seasonNumber = 1,
            episodeNumber = 1,
            episodeTitle = "Pilot"
        )

        repo.addItemToPlaylist(playlist.id, item1)
        repo.addItemToPlaylist(playlist.id, item2)
        kotlinx.coroutines.delay(200)

        val updated = repo.userPlaylists.value.first { it.id == playlist.id }
        assertEquals(2, updated.items.size)
        assertTrue(updated.items.any { it.mediaId == "movie_101" })
        assertTrue(updated.items.any { it.mediaId == "tv_202" })

        // Remove item 1
        repo.removeItemFromPlaylist(playlist.id, item1.uniqueKey)
        kotlinx.coroutines.delay(200)

        val afterRemove = repo.userPlaylists.value.first { it.id == playlist.id }
        assertEquals(1, afterRemove.items.size)
        assertEquals("tv_202", afterRemove.items[0].mediaId)

        // Delete playlist
        repo.deletePlaylist(playlist.id)
        kotlinx.coroutines.delay(200)

        val afterDelete = repo.userPlaylists.value
        assertTrue(afterDelete.none { it.id == playlist.id })
    }

    @Test
    fun testLastPlayedOrderingAndEpisodeUniqueKeysAndTitleSanitization() = runBlocking {
        val repo = PlaylistRepository.getInstance(context)
        val pl1 = repo.createPlaylist("Playlist 1")
        val pl2 = repo.createPlaylist("Playlist 2")
        repo.updateLastPlayed(pl1.id)

        val all = repo.allPlaylists.first()
        assertTrue(all.indexOfFirst { it.id == pl1.id } < all.indexOfFirst { it.id == pl2.id })

        val ep1 = PlaylistItem(mediaId = "series_1", title = "Spider-Man:+No+Way+Home", seasonNumber = 1, episodeNumber = 1)
        val ep2 = PlaylistItem(mediaId = "series_1", title = "Spider-Man:+No+Way+Home", seasonNumber = 1, episodeNumber = 2)
        repo.addItemToPlaylist(pl1.id, ep1)
        repo.addItemToPlaylist(pl1.id, ep2)

        val updated = repo.userPlaylists.value.first { it.id == pl1.id }
        assertEquals(2, updated.items.size)
        assertEquals("Spider-Man: No Way Home", updated.items.first().title)
        assertEquals("series_1_s1e1", ep1.uniqueKey)
        assertEquals("series_1_s1e2", ep2.uniqueKey)

        repo.removeItemFromPlaylist(pl1.id, ep1.uniqueKey)
        val remaining = repo.userPlaylists.value.first { it.id == pl1.id }
        assertEquals(1, remaining.items.size)
        assertEquals(2, remaining.items.first().episodeNumber)

        assertEquals("Simple Title", com.kuneplay.app.ui.library.sanitizeTitle("  Simple+Title  "))
        assertEquals("", com.kuneplay.app.ui.library.sanitizeTitle(null))
    }

    @Test
    fun testRenamePlaylistValidatesTitleDuplicatesAndSystemPlaylists() = runBlocking {
        val repo = PlaylistRepository.getInstance(context)
        val pl1 = repo.createPlaylist("First Playlist")
        val pl2 = repo.createPlaylist("Second Playlist")

        val before = repo.userPlaylists.value.first { it.id == pl1.id }

        // Blank, too long, duplicate (case-insensitive) and unknown ids are rejected
        assertTrue(!repo.renamePlaylist(pl1.id, "   "))
        assertTrue(!repo.renamePlaylist(pl1.id, "x".repeat(41)))
        assertTrue(!repo.renamePlaylist(pl1.id, "second playlist"))
        assertTrue(!repo.renamePlaylist("missing_playlist", "New Name"))

        // Valid rename sanitizes '+' and updates title + clientUpdatedAtMs
        assertTrue(repo.renamePlaylist(pl1.id, "  My+Favorites  "))
        kotlinx.coroutines.delay(200)
        val renamed = repo.userPlaylists.value.first { it.id == pl1.id }
        assertEquals("My Favorites", renamed.title)
        assertTrue(renamed.clientUpdatedAtMs > before.clientUpdatedAtMs)

        // Renaming to its own title (ignoring case) is allowed
        val beforeSelfRename = repo.userPlaylists.value.first { it.id == pl1.id }
        assertTrue(repo.renamePlaylist(pl1.id, "my favorites"))
        val afterSelfRename = repo.userPlaylists.value.first { it.id == pl1.id }
        assertEquals("my favorites", afterSelfRename.title)
        assertTrue(afterSelfRename.clientUpdatedAtMs > beforeSelfRename.clientUpdatedAtMs)

        // System playlists cannot be renamed
        repo.updateLastPlayed(pl2.id)
        val system = repo.allPlaylists.first().first { it.isSystem }
        assertTrue(!repo.renamePlaylist(system.id, "Renamed System"))
        assertEquals(system.title, repo.allPlaylists.first().first { it.id == system.id }.title)
    }

    @Test
    fun testReorderPlaylistItemsMovesItemAndUpdatesTimestamp() = runBlocking {
        val repo = PlaylistRepository.getInstance(context)
        val playlist = repo.createPlaylist("Reorder Playlist")
        val a = PlaylistItem(mediaId = "m_a", title = "Alpha")
        val b = PlaylistItem(mediaId = "m_b", title = "Beta")
        val c = PlaylistItem(mediaId = "m_c", title = "Gamma")
        repo.addItemToPlaylist(playlist.id, a)
        repo.addItemToPlaylist(playlist.id, b)
        repo.addItemToPlaylist(playlist.id, c)
        kotlinx.coroutines.delay(200)

        val before = repo.userPlaylists.value.first { it.id == playlist.id }
        assertEquals(listOf("m_a", "m_b", "m_c"), before.items.map { it.mediaId })

        // Out-of-range and no-op moves are rejected
        assertTrue(!repo.reorderPlaylistItems(playlist.id, 0, 3))
        assertTrue(!repo.reorderPlaylistItems(playlist.id, -1, 1))
        assertTrue(!repo.reorderPlaylistItems(playlist.id, 1, 1))
        assertTrue(!repo.reorderPlaylistItems("missing", 0, 1))

        // Move first item to the end
        assertTrue(repo.reorderPlaylistItems(playlist.id, 0, 2))
        kotlinx.coroutines.delay(200)
        val reordered = repo.userPlaylists.value.first { it.id == playlist.id }
        assertEquals(listOf("m_b", "m_c", "m_a"), reordered.items.map { it.mediaId })
        assertTrue(reordered.clientUpdatedAtMs > before.clientUpdatedAtMs)

        // Persisted to disk as well
        kotlinx.coroutines.delay(200)
        val onDisk = AtomicJsonStore(
            file = File(context.filesDir, "user_playlists.json"),
            serializer = ListSerializer(Playlist.serializer()),
            default = emptyList<Playlist>()
        ).read()
        assertEquals(listOf("m_b", "m_c", "m_a"), onDisk.first { it.id == playlist.id }.items.map { it.mediaId })
    }
}
