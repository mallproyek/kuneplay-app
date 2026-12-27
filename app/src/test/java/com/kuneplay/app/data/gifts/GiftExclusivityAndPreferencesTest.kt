package com.kuneplay.app.data.gifts

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.kuneplay.app.core.sync.supabase.CloudUserProfile
import com.kuneplay.app.data.preferences.PreferencesRepository
import com.kuneplay.app.data.profile.DEFAULT_AVATAR_ID
import com.kuneplay.app.data.profile.ProfileManager
import com.kuneplay.app.data.profile.UserProfile
import com.kuneplay.app.data.profile.defaultAvatarPresets
import com.kuneplay.app.data.profile.normalizeProfileAvatarId
import com.kuneplay.app.data.sync.supabase.SyncEfficiencyPolicy
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class GiftExclusivityAndPreferencesTest {

    private lateinit var context: Context
    private lateinit var prefs: PreferencesRepository
    private lateinit var profileManager: ProfileManager

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("kuneplay_profiles", Context.MODE_PRIVATE).edit().clear().commit()
        prefs = PreferencesRepository.getInstance(context)
        profileManager = ProfileManager.getInstance(context)
    }

    @Test
    fun `default avatar catalog has 15 presets and supports hide plus reset roundtrip`() = runBlocking {
        assertEquals(15, defaultAvatarPresets.size)
        assertEquals(
            (1..5).map { "anime_$it" } +
                (1..5).map { "donghua_$it" } +
                (1..5).map { "film_$it" },
            defaultAvatarPresets.map { it.id },
        )
        assertEquals("anime_1", DEFAULT_AVATAR_ID)
        assertEquals("profiles/asset_avatar_anime_1.webp", com.kuneplay.app.data.profile.DEFAULT_AVATAR_ASSET_PATH)
        defaultAvatarPresets.forEach { preset ->
            assertEquals("profiles/asset_avatar_${preset.id}.webp", preset.assetPath)
            assertEquals(
                preset.assetPath,
                com.kuneplay.app.data.profile.getProfileAvatarAssetPath(preset.id),
            )
        }
        prefs.resetHiddenDefaultAvatars()
        assertTrue(prefs.hiddenDefaultAvatarIds.first().isEmpty())

        prefs.setDefaultAvatarHidden("anime_2", true)
        prefs.setDefaultAvatarHidden("donghua_4", true)
        prefs.setDefaultAvatarHidden("film_5", true)
        assertEquals(setOf("anime_2", "donghua_4", "film_5"), prefs.hiddenDefaultAvatarIds.first())

        val exported = prefs.getAllSyncableSettings()
        assertEquals("anime_2,donghua_4,film_5", exported["hidden_default_avatar_ids"])

        prefs.resetHiddenDefaultAvatars()
        assertTrue(prefs.hiddenDefaultAvatarIds.first().isEmpty())

        prefs.applySyncableSettings(exported, isInitialRestore = false)
        assertEquals(setOf("anime_2", "donghua_4", "film_5"), prefs.hiddenDefaultAvatarIds.first())
    }

    @Test
    fun `gifted avatar and pixel banner strictly stay exclusive to 1 profile at a time`() {
        val profA = profileManager.profiles.value.firstOrNull() ?: profileManager.addProfile("Alex", DEFAULT_AVATAR_ID)
        val profB = profileManager.addProfile("Sam", "film_2")

        // Equip gifted avatar & pixel banner onto Profile A
        assertTrue(profileManager.equipGiftedAvatarExclusive(profA.id, "gift:neon_fox"))
        assertTrue(profileManager.equipCosmeticExclusive(profA.id, "pixel_banner", "pixel.neon_skyline"))

        assertEquals(profA.id, profileManager.findProfileWearingAvatar("gift:neon_fox")?.id)
        assertEquals(profA.id, profileManager.findProfileWearingCosmetic("pixel_banner", "pixel.neon_skyline")?.id)

        // Transfer BOTH to Profile B -> Profile A cleanly reverts avatar to default1 and drops banner
        assertTrue(profileManager.equipGiftedAvatarExclusive(profB.id, "gift:neon_fox"))
        assertTrue(profileManager.equipCosmeticExclusive(profB.id, "pixel_banner", "pixel.neon_skyline"))

        val reloadedA = profileManager.profiles.value.first { it.id == profA.id }
        val reloadedB = profileManager.profiles.value.first { it.id == profB.id }

        assertEquals(DEFAULT_AVATAR_ID, reloadedA.avatarId)
        assertNull(reloadedA.equippedPixelBannerKey())
        assertEquals("gift:neon_fox", reloadedB.avatarId)
        assertEquals("pixel.neon_skyline", reloadedB.equippedPixelBannerKey())
    }

    @Test
    fun `legacy default and numeric avatar ids migrate safely to anime_1 without losing custom or gifted avatars`() {
        assertEquals("anime_1", normalizeProfileAvatarId("avatar_1"))
        assertEquals("anime_1", normalizeProfileAvatarId("avatar_5"))
        assertEquals("anime_1", normalizeProfileAvatarId("noir"))
        assertEquals("anime_1", normalizeProfileAvatarId(""))
        assertEquals("anime_1", normalizeProfileAvatarId(null))
        assertEquals("anime_1", normalizeProfileAvatarId("default1"))
        assertEquals("anime_1", normalizeProfileAvatarId("default8"))
        assertEquals("anime_1", normalizeProfileAvatarId("Default4"))
        assertEquals("anime_1", normalizeProfileAvatarId("unknown_avatar"))
        assertEquals("custom:photo.png", normalizeProfileAvatarId("custom:photo.png"))
        assertEquals("gift:neon_fox", normalizeProfileAvatarId("gift:neon_fox"))
    }

    @Test
    fun `new 15 preset ids, legacy asset filenames and typo normalize to canonical ids`() {
        defaultAvatarPresets.forEach { preset ->
            assertEquals(preset.id, normalizeProfileAvatarId(preset.id))
            assertEquals(preset.id, normalizeProfileAvatarId("profiles/${preset.assetPath.substringAfterLast('/')}"))
            val fileName = "asset_avatar_${preset.id}"
            assertEquals(preset.id, normalizeProfileAvatarId(fileName))
            assertEquals(preset.id, normalizeProfileAvatarId("$fileName.webp"))
            assertEquals(preset.id, normalizeProfileAvatarId("$fileName.png"))
            assertEquals(preset.id, normalizeProfileAvatarId("profiles/$fileName.webp"))
            assertEquals(preset.id, normalizeProfileAvatarId(preset.id.uppercase()))
        }
        // Typo present in the original avatar asset archive.
        assertEquals("donghua_5", normalizeProfileAvatarId("asset_avatat_donghua_5"))
        assertEquals("donghua_5", normalizeProfileAvatarId("asset_avatat_donghua_5.webp"))
        assertEquals("donghua_5", normalizeProfileAvatarId("profiles/asset_avatat_donghua_5"))
        // Other preserved avatar formats.
        assertEquals("file:///tmp/me.jpg", normalizeProfileAvatarId("file:///tmp/me.jpg"))
        assertEquals("content://media/1", normalizeProfileAvatarId("content://media/1"))
        assertEquals("/data/avatar.png", normalizeProfileAvatarId("/data/avatar.png"))
    }

    @Test
    fun `restoreProfiles normalizes legacy avatars while preserving new presets, custom and gifted`() {
        profileManager.restoreProfiles(
            listOf(
                UserProfile(id = "default_user", name = "OldPreset", avatarId = "avatar_3", avatarPresetId = "avatar_3"),
                UserProfile(id = "legacy_user", name = "Legacy", avatarId = "noir", avatarPresetId = "noir"),
                UserProfile(id = "new_user", name = "NewPick", avatarId = "donghua_5", avatarPresetId = "donghua_5"),
                UserProfile(id = "file_user", name = "FromFile", avatarId = "profiles/asset_avatat_donghua_5.webp", avatarPresetId = "profiles/asset_avatat_donghua_5.webp"),
                UserProfile(id = "film_user", name = "Film", avatarId = "film_3", avatarPresetId = "film_3"),
                UserProfile(id = "custom_user", name = "Custom", avatarId = "custom:me.jpg", avatarPresetId = "custom:me.jpg"),
                UserProfile(id = "gift_user", name = "Gifted", avatarId = "gift:neon_fox", avatarPresetId = "gift:neon_fox"),
            )
        )
        val migrated = profileManager.profiles.value.associateBy { it.id }
        assertEquals("anime_1", migrated.getValue("default_user").avatarId)
        assertEquals("anime_1", migrated.getValue("default_user").avatarPresetId)
        assertEquals("anime_1", migrated.getValue("legacy_user").avatarId)
        assertEquals("donghua_5", migrated.getValue("new_user").avatarId)
        assertEquals("donghua_5", migrated.getValue("file_user").avatarId)
        assertEquals("film_3", migrated.getValue("film_user").avatarId)
        assertEquals("custom:me.jpg", migrated.getValue("custom_user").avatarId)
        assertEquals("gift:neon_fox", migrated.getValue("gift_user").avatarId)
        // Cinema default profile uses a film preset.
        val cinema = migrated.values.firstOrNull { it.id == "cinema_user" }
        if (cinema != null) {
            assertEquals("film_1", cinema.avatarId)
        }
    }

    @Test
    fun `mergeRemoteProfiles deduplicates gifted cosmetics and stripLockedCosmetics spares custom photos`() {
        val customProf = CloudUserProfile(
            profileId = "default_user",
            userId = "u1",
            name = "Primary",
            profileType = "ADMIN",
            avatarId = "custom:my_photo.jpg",
            equippedCosmetics = mapOf("pixel_banner" to "pixel.starlight_arcade"),
        )
        val duplicateGiftedProf = CloudUserProfile(
            profileId = "guest_1",
            userId = "u1",
            name = "Guest",
            profileType = "STANDARD",
            avatarId = "gift:golden_koi",
            equippedCosmetics = mapOf("pixel_banner" to "pixel.starlight_arcade"),
        )
        val thirdProf = CloudUserProfile(
            profileId = "guest_2",
            userId = "u1",
            name = "Kid",
            profileType = "KIDS",
            avatarId = "gift:golden_koi",
            equippedCosmetics = emptyMap(),
        )

        profileManager.mergeRemoteProfiles(listOf(customProf, duplicateGiftedProf, thirdProf), allowRemotePinClear = true)

        val current = profileManager.profiles.value
        val bannerOwners = current.filter { it.equippedPixelBannerKey() == "pixel.starlight_arcade" }
        val koiOwners = current.filter { it.avatarId == "gift:golden_koi" }
        assertEquals(1, bannerOwners.size)
        assertEquals(1, koiOwners.size)

        // Revoke/sign out -> stripLockedCosmetics clears gift:* & pixel.* but preserves custom: photo!
        profileManager.stripLockedCosmetics(unlockedAvatarKeys = emptySet(), unlockedBannerKeys = emptySet())
        val afterSignOut = profileManager.profiles.value
        assertEquals("custom:my_photo.jpg", afterSignOut.first { it.id == "default_user" }.avatarId)
        assertEquals(0, afterSignOut.count { it.avatarId == "gift:golden_koi" })
        assertEquals(0, afterSignOut.count { it.equippedPixelBannerKey() == "pixel.starlight_arcade" })
    }

    @Test
    fun `profile hash detects equippedCosmetics change for upstream sync`() {
        val p1 = listOf(CloudUserProfile("default_user", "u1", "Primary", "ADMIN", equippedCosmetics = emptyMap()))
        val p2 = listOf(
            CloudUserProfile(
                "default_user",
                "u1",
                "Primary",
                "ADMIN",
                equippedCosmetics = mapOf("pixel_banner" to "pixel.midnight_cinema")
            )
        )
        assertNotEquals(SyncEfficiencyPolicy.hashProfiles(p1), SyncEfficiencyPolicy.hashProfiles(p2))
        assertFalse(p2.first().equippedCosmetics.isEmpty())
    }

    @Test
    fun `mergeRemoteProfiles preserves equippedCosmetics when remote RPC omits field`() {
        val prof = profileManager.profiles.value.first()
        assertTrue(profileManager.equipCosmeticExclusive(prof.id, "pixel_banner", "pixel.midnight_tram"))

        val legacyRemote = CloudUserProfile(
            profileId = prof.id,
            userId = "u1",
            name = prof.name,
            profileType = prof.type.name,
            avatarId = "anime_1",
            equippedCosmetics = emptyMap(),
            hasRemoteEquippedCosmetics = false,
        )
        profileManager.mergeRemoteProfiles(listOf(legacyRemote), allowRemotePinClear = false)
        assertEquals(
            "pixel.midnight_tram",
            profileManager.profiles.value.first { it.id == prof.id }.equippedPixelBannerKey(),
        )

        val explicitClearRemote = legacyRemote.copy(hasRemoteEquippedCosmetics = true)
        profileManager.mergeRemoteProfiles(listOf(explicitClearRemote), allowRemotePinClear = false)
        assertNull(profileManager.profiles.value.first { it.id == prof.id }.equippedPixelBannerKey())
    }

    @Test
    fun `addProfile transferring cosmetics immediately refreshes activeProfile without switching`() {
        val activeId = profileManager.activeProfileId.value
        assertTrue(profileManager.equipGiftedAvatarExclusive(activeId, "gift:neon_fox"))
        assertTrue(profileManager.equipCosmeticExclusive(activeId, "pixel_banner", "pixel.neon_skyline"))

        assertEquals("gift:neon_fox", profileManager.activeProfile.value.avatarId)
        assertEquals("pixel.neon_skyline", profileManager.activeProfile.value.equippedPixelBannerKey())

        val second = profileManager.addProfile(
            name = "Second",
            avatarPresetId = "gift:neon_fox",
            equippedCosmetics = mapOf("pixel_banner" to "pixel.neon_skyline"),
        )

        assertEquals(activeId, profileManager.activeProfile.value.id)
        assertEquals(DEFAULT_AVATAR_ID, profileManager.activeProfile.value.avatarId)
        assertEquals(DEFAULT_AVATAR_ID, profileManager.activeProfile.value.avatarPresetId)
        assertNull(profileManager.activeProfile.value.equippedPixelBannerKey())
        assertEquals(second.id, profileManager.findProfileWearingAvatar("gift:neon_fox")?.id)
        assertEquals(second.id, profileManager.findProfileWearingCosmetic("pixel_banner", "pixel.neon_skyline")?.id)
    }
}
