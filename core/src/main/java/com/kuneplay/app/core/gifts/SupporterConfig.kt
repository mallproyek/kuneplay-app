package com.kuneplay.app.core.gifts

import com.kuneplay.app.core.BuildConfig
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.net.URLEncoder
import java.util.Locale

enum class SupportProviderId(
    val wireKey: String,
    val shortTag: String,
) {
    BMAC("bmac", "BMAC"),
    KOFI("kofi", "KO-FI"),
    GITHUB_SPONSORS("github", "GH SPONSORS"),
    RAZORPAY("razorpay", "UPI"),
}

@Serializable
data class SupportProviderSpec(
    val id: String,
    val name: String,
    @SerialName("short_name") val shortName: String = name,
    val url: String = "",
    @SerialName("short_url") val shortUrl: String? = null,
    val region: String = "global",
    @SerialName("fee_note") val feeNote: String? = null,
    @SerialName("zero_fee") val zeroFee: Boolean = false,
    val enabled: Boolean = true,
    @SerialName("supports_membership") val supportsMembership: Boolean = true,
    @SerialName("supports_one_time") val supportsOneTime: Boolean = true,
    @SerialName("supports_auto_verify") val supportsAutoVerify: Boolean = true,
    @SerialName("payment_methods") val paymentMethods: List<String> = emptyList(),
    @SerialName("brand_style") val brandStyle: String = "neutral",
    @SerialName("display_order") val displayOrder: Int = 50,
    @SerialName("qr_path") val qrPath: String? = null,
)

@Serializable
data class RemoteSupportConfigPayload(
    val version: Int = 1,
    val providers: List<SupportProviderSpec> = emptyList(),
)

data class SupporterTierSpec(
    val id: String,
    val priceTag: String,
    val title: String,
    val hint: String?,
    val oneTimeMinUsd: Double,
    val oneTimeMaxExclusiveUsd: Double?,
    val includesMembership: Boolean,
)

data class SupporterMembershipSpec(
    val id: String,
    val priceTag: String,
    val title: String,
    val hint: String?,
    val monthlyUsd: Double,
    val annualUsd: Double,
)

/**
 * Single cross-platform source of truth for Euthopiar supporter providers,
 * URLs, Option A tier pricing, verified payment method tags, and display helpers.
 * Shared across Mobile, Android TV, and future Desktop editions.
 */
object SupporterConfig {
    const val DONATIONS_ENABLED: Boolean = false

    const val BUY_ME_A_COFFEE_URL = "https://buymeacoffee.com/TheARCreactorGUY"
    const val KOFI_URL = "https://ko-fi.com/thearcreactorguy"
    const val KOFI_SHORT_URL = "https://ko-fi.com/X6W22CJH5X"
    const val GITHUB_SPONSORS_URL = "https://github.com/sponsors/TheARCreactorGUY"
    const val RAZORPAY_SUPPORT_URL = ""
    val GIFT_WORKER_BASE_URL: String = BuildConfig.GIFT_WORKER_BASE_URL.trim().trimEnd('/')
    val SUPPORT_CONFIG_ENDPOINT: String = if (GIFT_WORKER_BASE_URL.isNotBlank()) {
        "$GIFT_WORKER_BASE_URL/support/config"
    } else {
        ""
    }
    const val COOLDOWN_MS = 6L * 60L * 60L * 1000L

    const val TIER_LEGEND_PRICE_TAG = "\$25+"
    const val TIER_SUPPORTER_PLUS_PRICE_TAG = "\$10–\$24.99"
    const val TIER_SUPPORTER_PRICE_TAG = "\$3–\$9.99"
    const val MEMBERSHIP_MEMBER_PRICE_TAG = "\$5/mo"
    const val MEMBERSHIP_MEMBER_PLUS_PRICE_TAG = "\$10/mo"

    // Legacy constant aliases kept for source compatibility
    const val TIER_FULL_VAULT_PRICE_TAG = TIER_LEGEND_PRICE_TAG
    const val TIER_CURATOR_PRICE_TAG = TIER_SUPPORTER_PLUS_PRICE_TAG
    const val TIER_STARTER_PRICE_TAG = TIER_SUPPORTER_PRICE_TAG

    val DEFAULT_PROVIDERS: List<SupportProviderSpec> = listOf(
        SupportProviderSpec(
            id = "kofi",
            name = "Ko-fi",
            shortName = "Ko-fi",
            url = KOFI_URL,
            shortUrl = KOFI_SHORT_URL,
            region = "global",
            feeNote = "0% tip fee",
            zeroFee = true,
            enabled = true,
            supportsMembership = true,
            supportsOneTime = true,
            supportsAutoVerify = true,
            paymentMethods = listOf("paypal"),
            brandStyle = "kofi",
            displayOrder = 10,
            qrPath = "screenshots/kofi-qr.png",
        ),
        SupportProviderSpec(
            id = "bmac",
            name = "Buy Me a Coffee",
            shortName = "BMAC",
            url = BUY_ME_A_COFFEE_URL,
            region = "global",
            feeNote = "Cards and Link",
            zeroFee = false,
            enabled = true,
            supportsMembership = true,
            supportsOneTime = true,
            supportsAutoVerify = true,
            paymentMethods = listOf("visa", "mastercard", "amex", "discover", "link"),
            brandStyle = "bmac",
            displayOrder = 20,
            qrPath = "screenshots/bmc-qr.png",
        ),
        SupportProviderSpec(
            id = "github",
            name = "GitHub Sponsors",
            shortName = "GitHub Sponsors",
            url = GITHUB_SPONSORS_URL,
            region = "global",
            feeNote = "0% fees",
            zeroFee = true,
            enabled = true,
            supportsMembership = true,
            supportsOneTime = true,
            supportsAutoVerify = true,
            paymentMethods = listOf("visa", "mastercard", "amex", "discover"),
            brandStyle = "github",
            displayOrder = 30,
            qrPath = null,
        ),
        SupportProviderSpec(
            id = "razorpay",
            name = "Razorpay",
            shortName = "Razorpay",
            url = RAZORPAY_SUPPORT_URL,
            region = "in",
            feeNote = "India",
            zeroFee = false,
            enabled = isRazorpayConfigured(),
            supportsMembership = true,
            supportsOneTime = true,
            supportsAutoVerify = true,
            paymentMethods = listOf("upi", "visa", "mastercard", "rupay"),
            brandStyle = "razorpay",
            displayOrder = 40,
            qrPath = null,
        ),
    )

    val DEFAULT_TIERS: List<SupporterTierSpec> = listOf(
        SupporterTierSpec(
            id = "tier3",
            priceTag = TIER_LEGEND_PRICE_TAG,
            title = "Legend",
            hint = "Forever",
            oneTimeMinUsd = 25.0,
            oneTimeMaxExclusiveUsd = null,
            includesMembership = false,
        ),
        SupporterTierSpec(
            id = "tier2",
            priceTag = TIER_SUPPORTER_PLUS_PRICE_TAG,
            title = "Supporter Plus",
            hint = "Pick yours",
            oneTimeMinUsd = 10.0,
            oneTimeMaxExclusiveUsd = 25.0,
            includesMembership = false,
        ),
        SupporterTierSpec(
            id = "tier1",
            priceTag = TIER_SUPPORTER_PRICE_TAG,
            title = "Supporter",
            hint = null,
            oneTimeMinUsd = 0.0,
            oneTimeMaxExclusiveUsd = 10.0,
            includesMembership = false,
        ),
    )

    val DEFAULT_MEMBERSHIPS: List<SupporterMembershipSpec> = listOf(
        SupporterMembershipSpec(
            id = "member",
            priceTag = MEMBERSHIP_MEMBER_PRICE_TAG,
            title = "Member",
            hint = "Active pass",
            monthlyUsd = 5.0,
            annualUsd = 50.0,
        ),
        SupporterMembershipSpec(
            id = "member_plus",
            priceTag = MEMBERSHIP_MEMBER_PLUS_PRICE_TAG,
            title = "Member Plus",
            hint = "Early access",
            monthlyUsd = 10.0,
            annualUsd = 100.0,
        ),
    )

    fun isRazorpayConfigured(): Boolean = RAZORPAY_SUPPORT_URL.isNotBlank()

    fun buildBmacUrl(): String = BUY_ME_A_COFFEE_URL

    fun buildKofiUrl(): String = KOFI_URL

    fun buildGithubSponsorsUrl(): String = GITHUB_SPONSORS_URL

    fun buildRazorpayUrl(email: String? = null): String {
        val base = RAZORPAY_SUPPORT_URL.trim()
        if (base.isEmpty()) return ""
        val cleanEmail = email?.trim().orEmpty()
        if (cleanEmail.isEmpty()) return base
        val sep = if ('?' in base) '&' else '?'
        return "${base}${sep}email=${URLEncoder.encode(cleanEmail, "UTF-8")}"
    }

    fun activeDefaultProviders(): List<SupportProviderSpec> =
        DEFAULT_PROVIDERS
            .filter { it.enabled && it.url.trim().startsWith("https://", ignoreCase = true) }
            .sortedBy { it.displayOrder }

    fun mergeRemoteProviders(remote: List<SupportProviderSpec>): List<SupportProviderSpec> {
        val defaultsById = DEFAULT_PROVIDERS.associateBy { it.id.trim().lowercase(Locale.US) }
        val seenIds = LinkedHashSet<String>()
        val merged = ArrayList<SupportProviderSpec>(remote.size)

        for (raw in remote) {
            val cleanId = raw.id.trim().lowercase(Locale.US)
            if (cleanId.isEmpty() || !seenIds.add(cleanId)) continue
            if (!raw.enabled) continue
            val cleanUrl = raw.url.trim()
            if (!cleanUrl.startsWith("https://", ignoreCase = true)) continue

            val fallback = defaultsById[cleanId]
            val resolvedName = raw.name.trim().ifEmpty { fallback?.name ?: cleanId }
            val resolvedShortName = raw.shortName.trim().ifEmpty { fallback?.shortName ?: resolvedName }
            val resolvedMethods = raw.paymentMethods
                .map { it.trim().lowercase(Locale.US) }
                .filter { it.isNotEmpty() }
                .ifEmpty { fallback?.paymentMethods.orEmpty() }
            val resolvedBrandStyle = raw.brandStyle.trim().lowercase(Locale.US).let { style ->
                if (style.isEmpty() || (style == "neutral" && fallback != null)) {
                    fallback?.brandStyle ?: "neutral"
                } else {
                    style
                }
            }
            val resolvedFeeNote = raw.feeNote?.trim()?.ifEmpty { null } ?: fallback?.feeNote
            val resolvedDisplayOrder = if (raw.displayOrder == 50 && fallback != null) {
                fallback.displayOrder
            } else {
                raw.displayOrder
            }
            val resolvedQrPath = raw.qrPath?.trim()?.ifEmpty { null } ?: fallback?.qrPath

            merged.add(
                raw.copy(
                    id = cleanId,
                    name = resolvedName,
                    shortName = resolvedShortName,
                    url = cleanUrl,
                    shortUrl = raw.shortUrl?.trim()?.ifEmpty { null } ?: fallback?.shortUrl,
                    region = raw.region.trim().lowercase(Locale.US).ifEmpty { fallback?.region ?: "global" },
                    feeNote = resolvedFeeNote,
                    paymentMethods = resolvedMethods,
                    brandStyle = resolvedBrandStyle,
                    displayOrder = resolvedDisplayOrder,
                    qrPath = resolvedQrPath,
                )
            )
        }

        return merged.sortedBy { it.displayOrder }.ifEmpty { activeDefaultProviders() }
    }

    fun buildCheckoutUrl(provider: SupportProviderSpec, email: String? = null): String {
        val cleanUrl = provider.url.trim()
        if (!cleanUrl.startsWith("https://", ignoreCase = true)) return ""
        val cleanId = provider.id.trim().lowercase(Locale.US)
        val cleanEmail = email?.trim().orEmpty()
        if (cleanId == "razorpay" && cleanEmail.isNotEmpty()) {
            val sep = if ('?' in cleanUrl) '&' else '?'
            return "${cleanUrl}${sep}email=${URLEncoder.encode(cleanEmail, "UTF-8")}"
        }
        return cleanUrl
    }

    fun formatProviderShortTag(provider: String?): String? = when (provider?.trim()?.lowercase(Locale.US)) {
        "bmac", "buymeacoffee" -> SupportProviderId.BMAC.shortTag
        "kofi", "ko-fi" -> SupportProviderId.KOFI.shortTag
        "github", "github_sponsors", "github-sponsors" -> SupportProviderId.GITHUB_SPONSORS.shortTag
        "razorpay", "upi" -> SupportProviderId.RAZORPAY.shortTag
        "patreon" -> "PATREON"
        else -> null
    }

    /**
     * Identifies Associate / High-tier supporters on the Supporters Wall.
     * Explicitly preserves legacy "supporter_tier3" / "legend" / "tier 3" entries
     * so existing grandfathered supporters never lose top billing.
     */
    fun isHighTierSupporter(supporter: BmacSupporterEntry): Boolean {
        val tierLower = supporter.tierLabel.lowercase(Locale.US)
        val badgeLower = supporter.badgeKey.orEmpty().lowercase(Locale.US)
        return supporter.isFeatured ||
            badgeLower == "supporter_tier3" ||
            badgeLower == "member_plus" ||
            tierLower.contains("member plus") ||
            tierLower.contains("tier 3") ||
            tierLower.contains("legend") ||
            tierLower.contains("full vault") ||
            tierLower.contains("executive")
    }
}
