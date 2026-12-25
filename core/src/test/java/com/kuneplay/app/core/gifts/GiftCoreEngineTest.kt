package com.kuneplay.app.core.gifts

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigInteger
import java.security.KeyPairGenerator
import java.security.Signature
import java.security.interfaces.ECPrivateKey
import java.security.spec.ECGenParameterSpec
import java.util.Base64

class GiftCoreEngineTest {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
    }

    @Test
    fun `GiftEntitlementSerializer parses known types and preserves unknown future types safely`() {
        val raw = """
            [
              {"kind":"feature","key":"supporter_showcase_aura","label":"Glow","min_app_build":10},
              {"kind":"cosmetic","slot":"pixel_banner","key":"pixel.neon_skyline","label":"Neon Skyline","art_url":"https://raw.githubusercontent.com/TheARCreactorGUY/Euthopiar/main/art.png","exclusive_per_profile":true},
              {"kind":"cosmetic","slot":"avatar_preset","key":"gift:neon_fox","label":"Neon Fox"},
              {"kind":"cosmetic","slot":"future_hologram","key":"holo.1"},
              {"kind":"badge","key":"og_pioneer","label":"OG Pioneer"},
              {"kind":"quota","key":"cloud_slots","limit":25},
              {"kind":"custom_flag","key":"beta_flag","payload":{"enabled":true}},
              {"kind":"neural_theme_v9","key":"future_only","nested":{"a":1}}
            ]
        """.trimIndent()

        val parsed = json.decodeFromString<List<GiftEntitlement>>(raw)
        assertEquals(8, parsed.size)
        assertTrue(parsed[0] is GiftEntitlement.FeatureUnlock)
        assertTrue(parsed[1] is GiftEntitlement.CosmeticUnlock)
        assertEquals(CosmeticSlot.PIXEL_BANNER, (parsed[1] as GiftEntitlement.CosmeticUnlock).slot)
        assertEquals(CosmeticSlot.AVATAR_PRESET, (parsed[2] as GiftEntitlement.CosmeticUnlock).slot)
        // Unknown slot gracefully becomes Unknown rather than crashing older app builds
        assertTrue(parsed[3] is GiftEntitlement.Unknown)
        assertTrue(parsed[4] is GiftEntitlement.BadgeGrant)
        assertEquals(25, (parsed[5] as GiftEntitlement.QuotaOverride).limit)
        assertTrue(parsed[6] is GiftEntitlement.CustomFlag)
        assertTrue(parsed[7] is GiftEntitlement.Unknown)
        assertEquals("neural_theme_v9", parsed[7].kind)
    }

    @Test
    fun `CosmeticSanitizer blocks unsafe art URLs and normalizes Crockford codes`() {
        assertNull(CosmeticSanitizer.sanitizeRemoteArtUrl("javascript:alert(1)"))
        assertNull(CosmeticSanitizer.sanitizeRemoteArtUrl("file:///sdcard/evil.png"))
        assertNull(CosmeticSanitizer.sanitizeRemoteArtUrl("http://raw.githubusercontent.com/a/b.png"))
        assertNull(CosmeticSanitizer.sanitizeRemoteArtUrl("https://evil-attacker.example.com/pixel.png"))
        assertNull(CosmeticSanitizer.sanitizeRemoteArtUrl("https://192.168.1.5/pixel.png"))

        val validGitHub = "https://raw.githubusercontent.com/TheARCreactorGUY/Euthopiar/main/pixel.png"
        val validSupabase = "https://abcdefg.supabase.co/storage/v1/object/public/gifts/banner.png"
        assertEquals(validGitHub, CosmeticSanitizer.sanitizeRemoteArtUrl(validGitHub))
        assertEquals(validSupabase, CosmeticSanitizer.sanitizeRemoteArtUrl(validSupabase))

        assertEquals("EUTH-7K9P-M2XQ-4VTR", CosmeticSanitizer.normalizeGiftCode("  euth 7k9p m2xq 4vtr "))
        assertEquals("EUTH-7K9P-M2XQ", CosmeticSanitizer.normalizeGiftCode("7k9p-m2xq"))
        assertEquals("#46D2FF", CosmeticSanitizer.sanitizeHexColor("#46D2FF"))
        assertEquals("#46D2FF", CosmeticSanitizer.sanitizeHexColor("red;color:blue", "#46D2FF"))
    }

    @Test
    fun `Es256ReceiptVerifier verifies WebCrypto P1363 ES256 signature and rejects tamper or wrong user`() {
        val kpg = KeyPairGenerator.getInstance("EC").apply {
            initialize(ECGenParameterSpec("secp256r1"))
        }
        val kp = kpg.generateKeyPair()
        val spkiB64 = Base64.getEncoder().encodeToString(kp.public.encoded)
        val verifier = Es256ReceiptVerifier(spkiB64)

        val nowMs = 1_796_500_000_000L
        val receipt = SignedGiftReceipt(
            v = 1,
            kid = "test-k1",
            aud = "euthopiar",
            sub = "user-google-123",
            ver = 7,
            iatMs = nowMs - 10_000L,
            refreshAfterMs = nowMs + 21_600_000L,
            expMs = nowMs + 14L * 86_400_000L,
            activeGrants = listOf(
                SignedReceiptGrant(
                    grantId = "g1",
                    giftCategory = "supporter",
                    grantedAtMs = nowMs - 20_000L,
                    expiresAtMs = nowMs + 30L * 86_400_000L,
                    entitlements = listOf(
                        GiftEntitlement.CosmeticUnlock(
                            slot = CosmeticSlot.PIXEL_BANNER,
                            key = "pixel.starlight_arcade",
                            label = "Starlight Arcade",
                        ),
                        GiftEntitlement.CosmeticUnlock(
                            slot = CosmeticSlot.AVATAR_PRESET,
                            key = "gift:golden_koi",
                            label = "Golden Koi",
                        ),
                        GiftEntitlement.BadgeGrant(key = "creator_supporter", label = "Supporter"),
                        GiftEntitlement.FeatureUnlock(key = "future_feature", minAppBuild = 999),
                    )
                )
            )
        )

        val payloadJson = json.encodeToString(SignedGiftReceipt.serializer(), receipt)
        val payloadB64 = Base64.getUrlEncoder().withoutPadding()
            .encodeToString(payloadJson.toByteArray(Charsets.UTF_8))

        val signer = Signature.getInstance("SHA256withECDSA").apply {
            initSign(kp.private as ECPrivateKey)
            update(payloadB64.toByteArray(Charsets.US_ASCII))
        }
        val derSig = signer.sign()
        val raw64Sig = derToP1363(derSig)
        val sigB64 = Base64.getUrlEncoder().withoutPadding().encodeToString(raw64Sig)

        val envelope = MintGiftReceiptEnvelope(
            payloadB64 = payloadB64,
            signatureB64 = sigB64,
            kid = "test-k1",
            entitlementVersion = 7,
        )

        val verified = verifier.verify(envelope, expectedUserId = "user-google-123", nowMs = nowMs)
        assertTrue("Expected verified receipt but got $verified", verified is ReceiptVerificationResult.Verified)
        val parsedReceipt = (verified as ReceiptVerificationResult.Verified).receipt
        assertEquals(7, parsedReceipt.ver)

        // Wrong user must be rejected
        val wrongUser = verifier.verify(envelope, expectedUserId = "other-user", nowMs = nowMs)
        assertEquals(ReceiptVerificationResult.Rejected("USER_MISMATCH"), wrongUser)

        // Tampered payload must fail ECDSA verification
        val tamperedPayloadB64 = payloadB64.dropLast(1) + if (payloadB64.last() == 'A') 'B' else 'A'
        val tampered = verifier.verify(envelope.copy(payloadB64 = tamperedPayloadB64), "user-google-123", nowMs)
        assertTrue(tampered is ReceiptVerificationResult.Rejected)

        // Expired receipt must fail even with valid signature
        val expired = verifier.verify(envelope, expectedUserId = "user-google-123", nowMs = receipt.expMs + 1L)
        assertEquals(ReceiptVerificationResult.Rejected("RECEIPT_EXPIRED"), expired)

        // Entitlement resolution filters by app build & extracts cosmetics cleanly
        val snapshot = GiftEntitlementResolver.resolveFromReceipt(
            receipt = parsedReceipt,
            currentAppBuild = 16,
            nowMs = nowMs,
            unopenedCount = 2,
        )
        assertEquals(2, snapshot.unopenedCount)
        assertTrue(snapshot.hasCosmetic(CosmeticSlot.PIXEL_BANNER, "pixel.starlight_arcade"))
        assertTrue(snapshot.hasCosmetic(CosmeticSlot.AVATAR_PRESET, "gift:golden_koi"))
        assertTrue(snapshot.hasBadge("creator_supporter"))
        assertFalse(snapshot.hasFeature("future_feature"))
    }

    @Test
    fun `Creator all-access receipt unlocks any future feature and merges bundled catalog while regular users stay restricted`() {
        val nowMs = 1_796_500_000_000L
        val bundled = mapOf(
            CosmeticSlot.AVATAR_PRESET to listOf(
                UnlockedCosmeticItem(CosmeticSlot.AVATAR_PRESET, "gift:premium_avatar_1", "Premium Avatar 1"),
                UnlockedCosmeticItem(CosmeticSlot.AVATAR_PRESET, "gift:future_avatar_99", "Future Avatar 99"),
            ),
            CosmeticSlot.PIXEL_BANNER to listOf(
                UnlockedCosmeticItem(CosmeticSlot.PIXEL_BANNER, "pixel.midnight_tram", "Midnight Tram"),
                UnlockedCosmeticItem(CosmeticSlot.PIXEL_BANNER, "pixel.future_horizon", "Future Horizon"),
            ),
        )

        val standardReceipt = SignedGiftReceipt(
            sub = "user-standard",
            ver = 1,
            iatMs = nowMs - 1000L,
            refreshAfterMs = nowMs + 1000L,
            expMs = nowMs + 10000L,
            activeGrants = emptyList(),
        )
        val standardSnapshot = GiftEntitlementResolver.resolveFromReceipt(
            receipt = standardReceipt,
            currentAppBuild = 16,
            nowMs = nowMs,
        ).withBundledCatalogIfAllAccess(bundled)

        assertFalse(standardSnapshot.hasCreatorAllAccess)
        assertFalse(standardSnapshot.hasFeature("future_pro_perk"))
        assertTrue(standardSnapshot.unlockedAvatars().isEmpty())
        assertTrue(standardSnapshot.unlockedPixelBanners().isEmpty())

        val vipReceipt = SignedGiftReceipt(
            sub = "user-creator-vip",
            ver = 2,
            iatMs = nowMs - 1000L,
            refreshAfterMs = nowMs + 1000L,
            expMs = nowMs + 10000L,
            activeGrants = listOf(
                SignedReceiptGrant(
                    grantId = "vip-pass-id",
                    giftCategory = "goodwill",
                    entitlements = listOf(
                        GiftEntitlement.FeatureUnlock(EntitlementSnapshot.CREATOR_ALL_ACCESS_FEATURE, "Creator All-Access"),
                        GiftEntitlement.BadgeGrant("creator_vip", "Creator"),
                        GiftEntitlement.CosmeticUnlock(CosmeticSlot.AVATAR_PRESET, "gift:premium_avatar_1", "Server Label Avatar 1"),
                    ),
                )
            ),
        )
        val vipSnapshot = GiftEntitlementResolver.resolveFromReceipt(
            receipt = vipReceipt,
            currentAppBuild = 16,
            nowMs = nowMs,
        ).withBundledCatalogIfAllAccess(bundled)

        assertTrue(vipSnapshot.hasCreatorAllAccess)
        assertTrue(vipSnapshot.hasFeature("any_future_feature_key"))
        assertTrue(vipSnapshot.hasBadge("creator_vip"))
        assertEquals(2, vipSnapshot.unlockedAvatars().size)
        assertEquals("Server Label Avatar 1", vipSnapshot.findCosmetic(CosmeticSlot.AVATAR_PRESET, "gift:premium_avatar_1")?.label)
        assertTrue(vipSnapshot.hasCosmetic(CosmeticSlot.AVATAR_PRESET, "gift:future_avatar_99"))
        assertTrue(vipSnapshot.hasCosmetic(CosmeticSlot.PIXEL_BANNER, "pixel.midnight_tram"))
        assertTrue(vipSnapshot.hasCosmetic(CosmeticSlot.PIXEL_BANNER, "pixel.future_horizon"))
    }

    @Test
    fun `GiftClockGuard detects backward clock rollback and advances effective time monotonically`() {
        val t0 = 1_800_000_000_000L
        val anchor = ClockAnchor(
            lastKnownServerNowMs = t0,
            lastKnownWallMs = t0,
            lastElapsedRealtimeMs = 100_000L,
        )
        // User sets system date 10 days backward while elapsedRealtime increased by 1 hour
        val eval = GiftClockGuard.evaluate(
            anchor = anchor,
            currentWallMs = t0 - 10L * 86_400_000L,
            currentElapsedRealtimeMs = 100_000L + 3_600_000L,
            receiptIatMs = t0,
            receiptRefreshAfterMs = t0 + 21_600_000L,
            receiptExpMs = t0 + 14L * 86_400_000L,
        )
        assertTrue(eval.isClockTampered)
        assertTrue(eval.needsServerRefresh)
        assertTrue(eval.effectiveNowMs >= t0 + 3_600_000L)
        assertFalse(eval.isOfflineGraceExpired)
    }

    @Test
    fun `All cosmetics access feature unlocks all bundled cosmetics without granting creator staff features`() {
        val nowMs = 1_796_500_000_000L
        val bundled = mapOf(
            CosmeticSlot.AVATAR_PRESET to listOf(
                UnlockedCosmeticItem(CosmeticSlot.AVATAR_PRESET, "gift:neon_fox", "Neon Fox"),
            ),
            CosmeticSlot.PIXEL_BANNER to listOf(
                UnlockedCosmeticItem(CosmeticSlot.PIXEL_BANNER, "pixel.neon_skyline", "Neon Skyline"),
            ),
        )
        val tier3Receipt = SignedGiftReceipt(
            sub = "user-tier3",
            ver = 3,
            iatMs = nowMs - 1000L,
            refreshAfterMs = nowMs + 1000L,
            expMs = nowMs + 10000L,
            activeGrants = listOf(
                SignedReceiptGrant(
                    grantId = "tier3-grant",
                    giftCategory = "supporter",
                    entitlements = listOf(
                        GiftEntitlement.FeatureUnlock(EntitlementSnapshot.ALL_COSMETICS_ACCESS_FEATURE, "All Cosmetics"),
                    ),
                )
            ),
        )
        val snapshot = GiftEntitlementResolver.resolveFromReceipt(
            receipt = tier3Receipt,
            currentAppBuild = 16,
            nowMs = nowMs,
        ).withBundledCatalogIfAllAccess(bundled)

        assertFalse(snapshot.hasCreatorAllAccess)
        assertTrue(snapshot.hasAllCosmeticsAccess)
        assertTrue(snapshot.hasAnyCosmetics)
        assertFalse(snapshot.hasFeature("internal_creator_tool"))
        assertTrue(snapshot.hasCosmetic(CosmeticSlot.AVATAR_PRESET, "gift:neon_fox"))
        assertTrue(snapshot.hasCosmetic(CosmeticSlot.PIXEL_BANNER, "pixel.neon_skyline"))

        val pendingGrant = GiftGrantRecord(
            id = "tier2-choice",
            status = "unopened",
            pendingSlotChoices = mapOf("avatar_preset" to 5, "pixel_banner" to 5),
        )
        assertTrue(pendingGrant.hasPendingChoices)
    }

    @Test
    fun `BmacSupportersWallResponse partitions active BMAC members and donators cleanly`() {
        val response = BmacSupportersWallResponse(
            serverNowMs = 1_800_000_000_000L,
            membersCount = 1,
            donatorsCount = 2,
            supporters = listOf(
                BmacSupporterEntry(
                    id = "s1",
                    displayName = "Alex",
                    supporterKind = "membership",
                    tierLabel = "BMAC Member",
                    isFeatured = true,
                    supportedAtMs = 1_799_999_000_000L,
                ),
                BmacSupporterEntry(
                    id = "s2",
                    displayName = "Sam",
                    supporterKind = "donation",
                    tierLabel = "Tier 3 Legend",
                    supportedAtMs = 1_799_998_000_000L,
                ),
                BmacSupporterEntry(
                    id = "s3",
                    displayName = "Maya",
                    supporterKind = "donation",
                    tierLabel = "Tier 2 Supporter",
                    supportedAtMs = 1_799_997_000_000L,
                ),
            ),
        )
        assertEquals(1, response.members.size)
        assertEquals(2, response.donators.size)
        assertEquals("Alex", response.members.first().displayName)
        assertTrue(response.members.first().isMembership)
        assertFalse(response.donators.first().isMembership)
    }

    private fun derToP1363(der: ByteArray): ByteArray {
        var idx = 2
        if (der[1].toInt() and 0x80 != 0) idx += (der[1].toInt() and 0x7f)
        require(der[idx++] == 0x02.toByte())
        val rLen = der[idx++].toInt() and 0xff
        val rBytes = der.copyOfRange(idx, idx + rLen)
        idx += rLen
        require(der[idx++] == 0x02.toByte())
        val sLen = der[idx++].toInt() and 0xff
        val sBytes = der.copyOfRange(idx, idx + sLen)

        val out = ByteArray(64)
        copyUnsigned32(BigInteger(1, rBytes).toByteArray(), out, 0)
        copyUnsigned32(BigInteger(1, sBytes).toByteArray(), out, 32)
        return out
    }

    private fun copyUnsigned32(src: ByteArray, dst: ByteArray, dstOffset: Int) {
        val clean = if (src.size > 32 && src[0] == 0.toByte()) src.copyOfRange(1, src.size) else src
        val start = dstOffset + (32 - clean.size)
        System.arraycopy(clean, 0, dst, start, clean.size)
    }
}
