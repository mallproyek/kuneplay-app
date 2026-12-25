package com.kuneplay.app.data.gifts

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.kuneplay.app.core.gifts.CosmeticSlot
import com.kuneplay.app.core.gifts.EntitlementSnapshot
import com.kuneplay.app.core.gifts.GiftEntitlement
import com.kuneplay.app.core.gifts.GiftGrantRecord
import com.kuneplay.app.core.gifts.UnlockedCosmeticItem
import com.kuneplay.app.ui.gifts.hasEquippableCosmetics
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class GiftBoxAndFeatureGateTest {

    private lateinit var context: Context
    private lateinit var giftManager: GiftManager

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        giftManager = GiftManager.getInstance(context)
    }

    @Test
    fun `FeatureGate and EntitlementSnapshot evaluate features quotas and cosmetics cleanly`() {
        val snapshot = EntitlementSnapshot(
            userId = "google-u1",
            entitlementVersion = 3,
            unlockedFeatures = setOf("supporter_showcase_aura"),
            quotaOverrides = mapOf("cloud_backup_slots" to 20),
            cosmeticsBySlot = mapOf(
                CosmeticSlot.AVATAR_PRESET to listOf(
                    UnlockedCosmeticItem(CosmeticSlot.AVATAR_PRESET, "gift:neon_fox", "Neon Fox")
                ),
                CosmeticSlot.PIXEL_BANNER to listOf(
                    UnlockedCosmeticItem(CosmeticSlot.PIXEL_BANNER, "pixel.neon_skyline", "Neon Skyline")
                ),
            ),
            unlockedBadges = listOf(GiftEntitlement.BadgeGrant(key = "og_pioneer", label = "OG Pioneer")),
        )

        assertTrue(FeatureGate.isEnabled(snapshot, "supporter_showcase_aura"))
        assertFalse(FeatureGate.isEnabled(snapshot, "unowned_feature"))
        assertEquals(20, FeatureGate.quotaLimit(snapshot, "cloud_backup_slots", defaultLimit = 5))
        assertEquals(5, FeatureGate.quotaLimit(snapshot, "unknown_quota", defaultLimit = 5))
        assertTrue(snapshot.hasCosmetic(CosmeticSlot.AVATAR_PRESET, "gift:neon_fox"))
        assertTrue(snapshot.hasCosmetic(CosmeticSlot.PIXEL_BANNER, "pixel.neon_skyline"))
        assertTrue(snapshot.hasBadge("og_pioneer"))
    }

    @Test
    fun `Deferred claim stashes pending code while signed out and clears after consumption`() = runBlocking {
        giftManager.clearPendingGiftCode()
        assertNull(giftManager.pendingGiftCode.value)

        val outcome = giftManager.redeemCodeOrStash(
            giftClient = null,
            rawCode = "EUTH-7K9P-M2XQ-4VTR",
            currentUserId = null,
        )
        if (!com.kuneplay.app.data.common.DonationConfig.DONATIONS_ENABLED) {
            assertTrue(outcome is GiftRedeemOutcome.Failed)
            assertEquals("GIFTS_DISABLED", (outcome as GiftRedeemOutcome.Failed).errorCode)
            assertNull(giftManager.pendingGiftCode.value)
        } else {
            assertTrue(outcome is GiftRedeemOutcome.StashedPendingSignIn)
            assertEquals("EUTH-7K9P-M2XQ-4VTR", giftManager.pendingGiftCode.value)

            giftManager.clearPendingGiftCode()
            assertNull(giftManager.pendingGiftCode.value)
        }
    }

    @Test
    fun `PixelArtCatalog generates crisp bitmaps for all starter keys and future unknown keys`() {
        val animatedAssets = mapOf(
            "pixel.neon_skyline" to "banners/pixel_neon_skyline_180x40_24f.png",
            "pixel.midnight_cinema" to "banners/pixel_midnight_cinema_180x40_24f.png",
            "pixel.starlight_arcade" to "banners/pixel_starlight_arcade_180x40_24f.png",
            "pixel.sunset_overdrive" to "banners/pixel_sunset_overdrive_180x40_24f.png",
            "pixel.midnight_tram" to "banners/pixel_midnight_tram_180x40_24f.png",
            "pixel.rooftop_cinema" to "banners/pixel_rooftop_cinema_180x40_24f.png",
            "pixel.ocean_observatory" to "banners/pixel_ocean_observatory_180x40_24f.png",
            "pixel.alpine_station" to "banners/pixel_alpine_station_180x40_24f.png",
            "pixel.zen_courtyard" to "banners/pixel_zen_courtyard_180x40_24f.png",
        )
        assertEquals(animatedAssets.size, PixelArtCatalog.bundledBannerKeys.size)
        assertTrue(animatedAssets.keys.all { it in PixelArtCatalog.bundledBannerKeys })
        PixelArtCatalog.bundledBannerKeys.forEach { key ->
            val banner = PixelArtCatalog.resolveBanner(key)
            val expectedAsset = animatedAssets[key]
            assertNotNull(expectedAsset)
            assertEquals(180, banner.bitmap.width)
            assertEquals(40, banner.bitmap.height)
            assertEquals(24, banner.frameCount)
            assertEquals(100, banner.frameDurationMs)
            assertEquals(expectedAsset, banner.spriteSheetAssetPath)
            assertNotNull(banner.title)
        }
        val unknownBanner = PixelArtCatalog.resolveBanner("pixel.future_season_drop", "Future Scene")
        assertEquals(64, unknownBanner.bitmap.width)
        assertEquals("Future Scene", unknownBanner.title)

        PixelArtCatalog.bundledAvatarKeys.forEach { key ->
            val avatar = PixelArtCatalog.resolveAvatar(key)
            assertEquals(16, avatar.bitmap.width)
            assertEquals(16, avatar.bitmap.height)
            assertNotNull(PixelArtCatalog.resolveBundledAvatarAssetUri(key))
        }
        assertEquals(
            "file:///android_asset/profiles/gift_neon_fox.webp",
            PixelArtCatalog.resolveBundledAvatarAssetUri("gift:neon_fox"),
        )
        assertEquals(
            "file:///android_asset/profiles/gift_astral_bot.webp",
            PixelArtCatalog.resolveBundledAvatarAssetUri("gift:astral_bot"),
        )
        assertEquals(
            "file:///android_asset/profiles/gift_crimson_oni.webp",
            PixelArtCatalog.resolveBundledAvatarAssetUri("gift:crimson_oni"),
        )
        assertEquals(
            "file:///android_asset/profiles/gift_golden_koi.webp",
            PixelArtCatalog.resolveBundledAvatarAssetUri("gift:golden_koi"),
        )
        val unknownAvatar = PixelArtCatalog.resolveAvatar("gift:future_pet")
        assertEquals(16, unknownAvatar.bitmap.width)
        assertNull(PixelArtCatalog.resolveBundledAvatarAssetUri("gift:future_pet"))

        for (index in 1..10) {
            assertEquals(
                "file:///android_asset/profiles/gift_premium_avatar_${index}.webp",
                PixelArtCatalog.resolveBundledAvatarAssetUri("gift:premium_avatar_$index"),
            )
        }
    }

    @Test
    fun `Creator all-access snapshot unlocks full bundled PixelArtCatalog and future features while EMPTY stays locked`() {
        val catalog = PixelArtCatalog.allBundledCosmeticDescriptors()
        val avatars = catalog[CosmeticSlot.AVATAR_PRESET].orEmpty()
        val banners = catalog[CosmeticSlot.PIXEL_BANNER].orEmpty()

        assertEquals(
            PixelArtCatalog.bundledAnimatedAvatarKeys.size + PixelArtCatalog.bundledAvatarKeys.size + 10,
            avatars.size
        )
        assertEquals(avatars.size, avatars.map { it.key }.distinct().size)
        assertEquals(PixelArtCatalog.bundledBannerKeys.size, banners.size)
        assertTrue(banners.any { it.key == "pixel.zen_courtyard" })
        assertTrue(avatars.any { it.key == "gift:premium_avatar_10" })
        assertTrue(avatars.any { it.key == "gift:pixel_cyber_cat" })
        assertTrue(avatars.any { it.key == "gift:pixel_cinema_bot" })
        assertTrue(avatars.any { it.key == "gift:pixel_sky_owl" })
        assertTrue(avatars.any { it.key == "gift:pixel_mint_shiba" })
        PixelArtCatalog.bundledAnimatedAvatarKeys.forEach { key ->
            assertTrue(PixelArtCatalog.isAnimatedAvatar(key))
            assertEquals(key, com.kuneplay.app.core.gifts.CosmeticSanitizer.sanitizeCosmeticKey(key))
        }
        assertFalse(PixelArtCatalog.isAnimatedAvatar("gift:neon_fox"))

        val normal = EntitlementSnapshot.EMPTY.withBundledCatalogIfAllAccess(catalog)
        assertTrue(normal.unlockedAvatars().isEmpty())
        assertTrue(normal.unlockedPixelBanners().isEmpty())
        assertFalse(FeatureGate.isEnabled(normal, "future_vip_perk"))

        val creatorVip = EntitlementSnapshot(
            userId = "creator-google-id",
            unlockedFeatures = setOf(EntitlementSnapshot.CREATOR_ALL_ACCESS_FEATURE),
        ).withBundledCatalogIfAllAccess(catalog)

        assertEquals(avatars.size, creatorVip.unlockedAvatars().size)
        assertEquals(banners.size, creatorVip.unlockedPixelBanners().size)
        assertTrue(creatorVip.hasCosmetic(CosmeticSlot.PIXEL_BANNER, "pixel.rooftop_cinema"))
        assertTrue(creatorVip.hasCosmetic(CosmeticSlot.PIXEL_BANNER, "pixel.ocean_observatory"))
        assertTrue(creatorVip.hasCosmetic(CosmeticSlot.PIXEL_BANNER, "pixel.alpine_station"))
        assertTrue(creatorVip.hasCosmetic(CosmeticSlot.PIXEL_BANNER, "pixel.zen_courtyard"))
        assertTrue(FeatureGate.isEnabled(creatorVip, "future_vip_perk"))

        assertFalse(EntitlementSnapshot.EMPTY.hasAnyCosmetics)
        assertTrue(
            EntitlementSnapshot(
                unlockedFeatures = setOf(EntitlementSnapshot.ALL_COSMETICS_ACCESS_FEATURE),
            ).withBundledCatalogIfAllAccess(catalog).let { tier3 ->
                tier3.hasAnyCosmetics && !tier3.hasCreatorAllAccess && tier3.unlockedAvatars().size == avatars.size
            }
        )
        assertTrue(GiftManager.humanizeGiftError("TRANSFER_COOLDOWN_ACTIVE", null).contains("7 days"))
        assertTrue(GiftManager.humanizeGiftError("CLAIM_OWNED_BY_OTHER_ACCOUNT", null).contains("another Google account"))
    }

    @Test
    fun `GiftGrantRecord hasEquippableCosmetics detects cosmetics and all-cosmetics grants while skipping badge-only grants`() {
        val avatarGrant = GiftGrantRecord(
            id = "g-avatar",
            entitlements = listOf(
                GiftEntitlement.CosmeticUnlock(
                    slot = CosmeticSlot.AVATAR_PRESET,
                    key = "gift:neon_fox",
                    label = "Neon Fox",
                )
            ),
        )
        val bannerGrant = GiftGrantRecord(
            id = "g-banner",
            entitlements = listOf(
                GiftEntitlement.CosmeticUnlock(
                    slot = CosmeticSlot.PIXEL_BANNER,
                    key = "pixel.neon_skyline",
                    label = "Neon Skyline",
                )
            ),
        )
        val allCosmeticsGrant = GiftGrantRecord(
            id = "g-tier3",
            entitlements = listOf(
                GiftEntitlement.FeatureUnlock(
                    key = EntitlementSnapshot.ALL_COSMETICS_ACCESS_FEATURE,
                    label = "All Cosmetics",
                )
            ),
        )
        val creatorAllAccessGrant = GiftGrantRecord(
            id = "g-vip",
            entitlements = listOf(
                GiftEntitlement.FeatureUnlock(
                    key = EntitlementSnapshot.CREATOR_ALL_ACCESS_FEATURE,
                    label = "Creator All-Access",
                )
            ),
        )
        val badgeOnlyGrant = GiftGrantRecord(
            id = "g-badge",
            entitlements = listOf(
                GiftEntitlement.BadgeGrant(
                    key = "og_pioneer",
                    label = "OG Pioneer",
                )
            ),
        )

        assertTrue(avatarGrant.hasEquippableCosmetics())
        assertTrue(bannerGrant.hasEquippableCosmetics())
        assertTrue(allCosmeticsGrant.hasEquippableCosmetics())
        assertTrue(creatorAllAccessGrant.hasEquippableCosmetics())
        assertFalse(badgeOnlyGrant.hasEquippableCosmetics())
    }
}
