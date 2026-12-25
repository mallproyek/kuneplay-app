package com.kuneplay.app.data.common

import com.kuneplay.app.core.gifts.SupporterConfig

/**
 * App-level alias over shared [SupporterConfig] so Mobile, TV, and future
 * Desktop editions share identical provider URLs and Option A tier constants.
 */
object DonationConfig {
    const val DONATIONS_ENABLED: Boolean = SupporterConfig.DONATIONS_ENABLED

    const val BUY_ME_A_COFFEE_URL = SupporterConfig.BUY_ME_A_COFFEE_URL
    const val KOFI_URL = SupporterConfig.KOFI_URL
    const val GITHUB_SPONSORS_URL = SupporterConfig.GITHUB_SPONSORS_URL
    const val RAZORPAY_SUPPORT_URL = SupporterConfig.RAZORPAY_SUPPORT_URL
    const val COOLDOWN_MS = SupporterConfig.COOLDOWN_MS

    fun isRazorpayConfigured(): Boolean = SupporterConfig.isRazorpayConfigured()

    fun buildBmacUrl(): String = SupporterConfig.buildBmacUrl()

    fun buildKofiUrl(): String = SupporterConfig.buildKofiUrl()

    fun buildGithubSponsorsUrl(): String = SupporterConfig.buildGithubSponsorsUrl()

    fun buildRazorpayUrl(email: String? = null): String = SupporterConfig.buildRazorpayUrl(email)
}
