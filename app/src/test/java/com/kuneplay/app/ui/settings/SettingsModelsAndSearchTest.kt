package com.kuneplay.app.ui.settings

import androidx.compose.ui.graphics.vector.ImageVector
import com.kuneplay.app.R
import com.kuneplay.app.data.profile.UserProfile
import com.kuneplay.app.ui.settings.models.SettingsCategory
import com.kuneplay.app.ui.settings.models.SettingsPage
import com.kuneplay.app.ui.settings.models.SettingsSearchEntry
import com.kuneplay.app.ui.settings.models.isVisibleFor
import com.kuneplay.app.ui.settings.search.getAllSettingsSearchEntries
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsModelsAndSearchTest {

    @Test
    fun `all settings page routes are unique and resolvable`() {
        val routes = SettingsPage.entries.map { it.route }
        assertEquals(routes.size, routes.distinct().size)
        SettingsPage.entries.forEach { page ->
            assertEquals(page, SettingsPage.fromRoute(page.route))
        }
        assertNull(SettingsPage.fromRoute("settings/does_not_exist"))
    }

    @Test
    fun `master spec 3_4 categories are present and pages map to visible categories`() {
        val required = listOf(
            SettingsCategory.Account,
            SettingsCategory.Appearance,
            SettingsCategory.Playback,
            SettingsCategory.Downloads,
            SettingsCategory.Notifications,
            SettingsCategory.Assistant,
            SettingsCategory.Privacy,
            SettingsCategory.Language,
            SettingsCategory.Storage,
            SettingsCategory.About,
        )
        required.forEach { category ->
            assertTrue("Missing category $category", SettingsCategory.entries.contains(category))
        }
        val adult = UserProfile(id = "u1", name = "Adult")
        val visiblePages = SettingsPage.entries.filter { it.isVisibleFor(adult) }.map { it.route }.toSet()
        visiblePages.forEach { route ->
            val page = SettingsPage.fromRoute(route)
            assertNotNull(page)
            assertNotNull(page!!.category)
        }
        assertEquals(visiblePages, SettingsPage.entries.map { it.route }.toSet())
    }

    @Test
    fun `kids profile hides ecosystem ecosystem pages but keeps core settings categories`() {
        val kids = UserProfile(id = "k1", name = "Kid", isKids = true)
        assertFalse(SettingsPage.Integrations.isVisibleFor(kids))
        assertFalse(SettingsPage.Plugins.isVisibleFor(kids))
        assertFalse(SettingsPage.TvCompanion.isVisibleFor(kids))
        assertTrue(SettingsPage.Playback.isVisibleFor(kids))
        assertTrue(SettingsPage.Appearance.isVisibleFor(kids))
        assertTrue(SettingsPage.Downloads.isVisibleFor(kids))
        assertTrue(SettingsPage.Notifications.isVisibleFor(kids))
        assertTrue(SettingsPage.Assistant.isVisibleFor(kids))
        assertTrue(SettingsPage.Privacy.isVisibleFor(kids))
        assertTrue(SettingsPage.Language.isVisibleFor(kids))
        assertTrue(SettingsPage.Storage.isVisibleFor(kids))
        assertTrue(SettingsPage.About.isVisibleFor(kids))
    }

    @Test
    fun `search entries include new phase 10 settings categories and reference valid pages`() {
        val entries = getAllSettingsSearchEntries()
        val ids = entries.map { it.id }
        assertEquals(ids.size, ids.distinct().size)
        entries.forEach { entry ->
            assertTrue("Unknown page for ${entry.id}", SettingsPage.entries.contains(entry.page))
            assertNotNull("Missing icon for ${entry.id}", entry.icon as ImageVector?)
            assertNotNull("Missing category for ${entry.id}", entry.category)
            assertNotNull("Missing title for ${entry.id}", entry.titleRes)
            assertTrue("Empty title for ${entry.id}", entry.title.length > 2)
            assertNotNull("Missing description for ${entry.id}", entry.description)
            assertNotNull("Missing keywords for ${entry.id}", entry.keywords)
        }
        assertTrue(entries.any { it.page == SettingsPage.Downloads })
        assertTrue(entries.any { it.page == SettingsPage.Notifications })
        assertTrue(entries.any { it.page == SettingsPage.Assistant })
        assertTrue(entries.any { it.page == SettingsPage.Privacy })
        assertTrue(entries.any { it.page == SettingsPage.Language })
        assertTrue(entries.any { it.page == SettingsPage.Storage })
    }
}
