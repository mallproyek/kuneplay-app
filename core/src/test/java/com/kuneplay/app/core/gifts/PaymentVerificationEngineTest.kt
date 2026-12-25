package com.kuneplay.app.core.gifts

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PaymentVerificationEngineTest {

    private fun grant(
        id: String,
        category: String = GiftCategory.SUPPORTER.wireName,
        status: String = GiftStatus.UNOPENED.wireName,
        source: String = "kofi_auto",
        grantedAtMs: Long = 10_000L,
        expiresAtMs: Long? = null,
    ) = GiftGrantRecord(
        id = id,
        giftCategory = category,
        status = status,
        source = source,
        title = "Full Vault",
        grantedAtMs = grantedAtMs,
        expiresAtMs = expiresAtMs,
    )

    @Test
    fun detectsNewSupporterGrantFromAnyProvider() {
        val existing = grant(id = "g1", status = GiftStatus.ACTIVE.wireName, source = "bmac_auto")
        val baseline = PaymentVerificationEngine.captureBaseline(
            grants = listOf(existing),
            providerId = "stripe",
            providerName = "Stripe",
            nowMs = 20_000L,
        )

        val incoming = grant(id = "g2", status = GiftStatus.UNOPENED.wireName, source = "stripe_auto", grantedAtMs = 25_000L)
        val result = PaymentVerificationEngine.detectConfirmation(baseline, listOf(existing, incoming))
        assertTrue(result is PaymentDetectionResult.ConfirmedNewGrant)
        assertEquals("g2", (result as PaymentDetectionResult.ConfirmedNewGrant).grant.id)
    }

    @Test
    fun ignoresUnchangedRevokedOrGoodwillGrants() {
        val existing = grant(id = "g1", status = GiftStatus.ACTIVE.wireName)
        val baseline = PaymentVerificationEngine.captureBaseline(listOf(existing), "kofi", "Ko-fi", 10_000L)

        val revoked = grant(id = "g2", status = GiftStatus.REVOKED.wireName, grantedAtMs = 15_000L)
        val goodwill = grant(id = "g3", category = GiftCategory.GOODWILL.wireName, grantedAtMs = 16_000L)
        val result = PaymentVerificationEngine.detectConfirmation(baseline, listOf(existing, revoked, goodwill))
        assertEquals(PaymentDetectionResult.Pending, result)
    }

    @Test
    fun detectsMembershipRenewalWhenExpiryExtends() {
        val existing = grant(id = "m1", status = GiftStatus.ACTIVE.wireName, source = "kofi_auto", expiresAtMs = 1_000_000L)
        val baseline = PaymentVerificationEngine.captureBaseline(listOf(existing), "kofi", "Ko-fi", 900_000L)

        val renewed = existing.copy(expiresAtMs = 3_600_000L)
        val result = PaymentVerificationEngine.detectConfirmation(baseline, listOf(renewed))
        assertTrue(result is PaymentDetectionResult.ConfirmedRenewal)
        val r = result as PaymentDetectionResult.ConfirmedRenewal
        assertEquals(1_000_000L, r.previousExpiryMs)
        assertEquals(3_600_000L, r.newExpiryMs)
    }
}
