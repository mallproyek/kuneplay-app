package com.kuneplay.app.core.gifts

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SupporterConfigTest {

    @Test
    fun urlBuildersReturnCanonicalUrls() {
        assertEquals("https://buymeacoffee.com/TheARCreactorGUY", SupporterConfig.buildBmacUrl())
        assertEquals("https://ko-fi.com/thearcreactorguy", SupporterConfig.buildKofiUrl())
        assertEquals("https://github.com/sponsors/TheARCreactorGUY", SupporterConfig.buildGithubSponsorsUrl())
        assertFalse(SupporterConfig.isRazorpayConfigured())
        assertEquals("", SupporterConfig.buildRazorpayUrl("fan@example.com"))
    }

    @Test
    fun defaultTiersAndMembershipsMatchRebalancedLadder() {
        assertEquals(listOf("tier3", "tier2", "tier1"), SupporterConfig.DEFAULT_TIERS.map { it.id })
        val legend = SupporterConfig.DEFAULT_TIERS.first { it.id == "tier3" }
        assertEquals("Legend", legend.title)
        assertEquals(25.0, legend.oneTimeMinUsd, 0.001)
        assertFalse(legend.includesMembership)
        assertEquals("\$25+", legend.priceTag)

        val supporterPlus = SupporterConfig.DEFAULT_TIERS.first { it.id == "tier2" }
        assertEquals("Supporter Plus", supporterPlus.title)
        assertEquals(10.0, supporterPlus.oneTimeMinUsd, 0.001)
        assertEquals(25.0, supporterPlus.oneTimeMaxExclusiveUsd!!, 0.001)
        assertEquals("\$10–\$24.99", supporterPlus.priceTag)

        val supporter = SupporterConfig.DEFAULT_TIERS.first { it.id == "tier1" }
        assertEquals("Supporter", supporter.title)
        assertEquals(0.0, supporter.oneTimeMinUsd, 0.001)
        assertEquals(10.0, supporter.oneTimeMaxExclusiveUsd!!, 0.001)
        assertEquals("\$3–\$9.99", supporter.priceTag)

        assertEquals(listOf("member", "member_plus"), SupporterConfig.DEFAULT_MEMBERSHIPS.map { it.id })
        val member = SupporterConfig.DEFAULT_MEMBERSHIPS.first { it.id == "member" }
        assertEquals(5.0, member.monthlyUsd, 0.001)
        assertEquals(50.0, member.annualUsd, 0.001)
        val memberPlus = SupporterConfig.DEFAULT_MEMBERSHIPS.first { it.id == "member_plus" }
        assertEquals(10.0, memberPlus.monthlyUsd, 0.001)
        assertEquals(100.0, memberPlus.annualUsd, 0.001)
    }

    @Test
    fun formatProviderShortTagSupportsAllProviders() {
        assertEquals("BMAC", SupporterConfig.formatProviderShortTag("bmac"))
        assertEquals("BMAC", SupporterConfig.formatProviderShortTag("buymeacoffee"))
        assertEquals("KO-FI", SupporterConfig.formatProviderShortTag("kofi"))
        assertEquals("GH SPONSORS", SupporterConfig.formatProviderShortTag("github"))
        assertEquals("GH SPONSORS", SupporterConfig.formatProviderShortTag("github_sponsors"))
        assertEquals("UPI", SupporterConfig.formatProviderShortTag("razorpay"))
        assertEquals("PATREON", SupporterConfig.formatProviderShortTag("patreon"))
        assertNull(SupporterConfig.formatProviderShortTag("unknown"))
    }

    @Test
    fun cooldownIsSixHours() {
        assertEquals(6L * 60L * 60L * 1000L, SupporterConfig.COOLDOWN_MS)
    }

    @Test
    fun defaultProvidersExposeVerifiedPaymentMethods() {
        val byId = SupporterConfig.DEFAULT_PROVIDERS.associateBy { it.id }
        assertEquals(listOf("paypal"), byId.getValue("kofi").paymentMethods)
        assertEquals(listOf("visa", "mastercard", "amex", "discover", "link"), byId.getValue("bmac").paymentMethods)
        assertEquals(listOf("visa", "mastercard", "amex", "discover"), byId.getValue("github").paymentMethods)
        assertEquals(listOf("upi", "visa", "mastercard", "rupay"), byId.getValue("razorpay").paymentMethods)
        // Razorpay disabled by default until URL is set
        assertEquals(listOf("kofi", "bmac", "github"), SupporterConfig.activeDefaultProviders().map { it.id })
    }

    @Test
    fun mergeRemoteProvidersSupportsFutureOptionsAndRejectsInsecureUrls() {
        val merged = SupporterConfig.mergeRemoteProviders(
            listOf(
                SupportProviderSpec(
                    id = "bmac",
                    name = "Buy Me a Coffee",
                    url = "https://buymeacoffee.com/TheARCreactorGUY",
                    paymentMethods = emptyList(), // should inherit default verified list
                ),
                SupportProviderSpec(
                    id = "stripe",
                    name = "Stripe",
                    url = "https://buy.stripe.com/live-example",
                    paymentMethods = listOf("visa", "link"),
                    displayOrder = 25,
                ),
                SupportProviderSpec(
                    id = "insecure",
                    name = "Bad",
                    url = "http://example.com/pay",
                ),
            ),
        )
        assertEquals(listOf("bmac", "stripe"), merged.map { it.id })
        assertEquals(listOf("visa", "mastercard", "amex", "discover", "link"), merged[0].paymentMethods)
        assertEquals("bmac", merged[0].brandStyle)
        assertEquals(listOf("visa", "link"), merged[1].paymentMethods)

        // Fallback safely when remote returns nothing usable
        val fallback = SupporterConfig.mergeRemoteProviders(emptyList())
        assertEquals(SupporterConfig.activeDefaultProviders(), fallback)
    }

    @Test
    fun isHighTierSupporterGrandfathersExistingTier3Legend() {
        val existingLegend = BmacSupporterEntry(
            id = "legacy-1",
            displayName = "Early Backer",
            supporterKind = "donation",
            tierLabel = "Tier 3 Legend",
            provider = "bmac",
            isFeatured = false,
        )
        assertTrue(SupporterConfig.isHighTierSupporter(existingLegend))

        val starter = BmacSupporterEntry(
            id = "new-1",
            displayName = "New Fan",
            supporterKind = "donation",
            tierLabel = "Tier 1 Supporter",
            provider = "kofi",
            isFeatured = false,
        )
        assertFalse(SupporterConfig.isHighTierSupporter(starter))

        val executive = BmacSupporterEntry(
            id = "gh-1",
            displayName = "octofan",
            supporterKind = "membership",
            tierLabel = "Executive Producer",
            provider = "github",
            isFeatured = false,
        )
        assertTrue(SupporterConfig.isHighTierSupporter(executive))
        val memberPlus = BmacSupporterEntry(
            id = "mp-1",
            displayName = "Nova",
            supporterKind = "membership",
            tierLabel = "Member Plus",
            badgeKey = "member_plus",
            provider = "kofi",
            isFeatured = false,
        )
        assertTrue(SupporterConfig.isHighTierSupporter(memberPlus))
    }
}
