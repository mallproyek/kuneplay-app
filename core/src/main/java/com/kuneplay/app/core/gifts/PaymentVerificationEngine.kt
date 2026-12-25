package com.kuneplay.app.core.gifts

/**
 * Snapshot of supporter grants taken right before opening any external payment provider.
 * Used to detect genuine new grants or membership renewals upon returning to the app.
 */
data class CheckoutBaseline(
    val grantIds: Set<String>,
    val expiryByGrantId: Map<String, Long?>,
    val startedAtMs: Long,
    val providerId: String,
    val providerName: String,
)

sealed interface PaymentDetectionResult {
    data class ConfirmedNewGrant(val grant: GiftGrantRecord) : PaymentDetectionResult
    data class ConfirmedRenewal(
        val grant: GiftGrantRecord,
        val previousExpiryMs: Long?,
        val newExpiryMs: Long,
    ) : PaymentDetectionResult
    data object Pending : PaymentDetectionResult
}

/**
 * Pure, provider-agnostic payment verification diff engine shared across Mobile, TV, and Desktop.
 * Works identically for Ko-fi, Buy Me a Coffee, GitHub Sponsors, Razorpay, and any future provider
 * that writes supporter grants to Supabase.
 */
object PaymentVerificationEngine {
    /** 5-step cancellable polling backoff schedule across ~16 seconds on app return. */
    val VERIFICATION_BACKOFF_DELAYS_MS: List<Long> = listOf(0L, 2_500L, 3_500L, 4_500L, 5_500L)

    fun captureBaseline(
        grants: List<GiftGrantRecord>,
        providerId: String,
        providerName: String,
        nowMs: Long,
    ): CheckoutBaseline = CheckoutBaseline(
        grantIds = grants.mapTo(LinkedHashSet(grants.size)) { it.id },
        expiryByGrantId = grants.associate { it.id to it.expiresAtMs },
        startedAtMs = nowMs,
        providerId = providerId,
        providerName = providerName,
    )

    fun detectConfirmation(
        baseline: CheckoutBaseline,
        latestGrants: List<GiftGrantRecord>,
    ): PaymentDetectionResult {
        val newSupporterGrant = latestGrants
            .asSequence()
            .filter { grant ->
                grant.categoryEnum == GiftCategory.SUPPORTER &&
                    grant.statusEnum != GiftStatus.REVOKED &&
                    grant.id !in baseline.grantIds
            }
            .sortedWith(
                compareBy<GiftGrantRecord> { if (it.statusEnum == GiftStatus.UNOPENED) 0 else 1 }
                    .thenByDescending { it.grantedAtMs }
            )
            .firstOrNull()

        if (newSupporterGrant != null) {
            return PaymentDetectionResult.ConfirmedNewGrant(newSupporterGrant)
        }

        val renewedGrant = latestGrants
            .asSequence()
            .filter { grant ->
                grant.categoryEnum == GiftCategory.SUPPORTER &&
                    grant.statusEnum != GiftStatus.REVOKED &&
                    grant.id in baseline.grantIds &&
                    grant.expiresAtMs != null &&
                    grant.expiresAtMs > (baseline.expiryByGrantId[grant.id] ?: 0L)
            }
            .maxByOrNull { it.expiresAtMs ?: 0L }

        if (renewedGrant != null) {
            val newExpiry = renewedGrant.expiresAtMs!!
            return PaymentDetectionResult.ConfirmedRenewal(
                grant = renewedGrant,
                previousExpiryMs = baseline.expiryByGrantId[renewedGrant.id],
                newExpiryMs = newExpiry,
            )
        }

        return PaymentDetectionResult.Pending
    }
}
