package com.kuneplay.app.core.gifts

object GiftEntitlementResolver {

    fun resolveFromReceipt(
        receipt: SignedGiftReceipt,
        currentAppBuild: Int,
        nowMs: Long,
        grantMetadataById: Map<String, GiftGrantRecord> = emptyMap(),
        unopenedCount: Int = 0,
        isOfflineDegraded: Boolean = false,
    ): EntitlementSnapshot {
        val features = LinkedHashSet<String>()
        val badgesByKey = LinkedHashMap<String, GiftEntitlement.BadgeGrant>()
        val cosmeticsBySlot = LinkedHashMap<CosmeticSlot, LinkedHashMap<String, UnlockedCosmeticItem>>()
        val quotas = LinkedHashMap<String, Int>()
        val customFlags = LinkedHashMap<String, GiftEntitlement.CustomFlag>()

        for (grant in receipt.activeGrants) {
            if (grant.expiresAtMs != null && grant.expiresAtMs <= nowMs) {
                continue
            }
            val metaRecord = grantMetadataById[grant.grantId]
            val category = GiftCategory.fromWire(grant.giftCategory)
            val sourceTitle = metaRecord?.title ?: when (category) {
                GiftCategory.COMMUNITY -> "Community Drop"
                GiftCategory.SUPPORTER -> "Supporter Perk"
                GiftCategory.GOODWILL -> "Creator Gift"
            }

            for (ent in grant.entitlements) {
                if (!isBuildEligible(ent, currentAppBuild)) continue
                when (ent) {
                    is GiftEntitlement.FeatureUnlock -> {
                        if (ent.key.isNotBlank()) features.add(ent.key)
                    }
                    is GiftEntitlement.CosmeticUnlock -> {
                        val cleanKey = CosmeticSanitizer.sanitizeCosmeticKey(ent.key) ?: continue
                        val cleanArt = CosmeticSanitizer.sanitizeRemoteArtUrl(ent.artUrl)
                        val cleanThumb = CosmeticSanitizer.sanitizeRemoteArtUrl(ent.thumbnailUrl)
                        val slotMap = cosmeticsBySlot.getOrPut(ent.slot) { LinkedHashMap() }
                        val existing = slotMap[cleanKey]
                        val candidate = UnlockedCosmeticItem(
                            slot = ent.slot,
                            key = cleanKey,
                            label = ent.label.ifBlank { cleanKey },
                            artUrl = cleanArt,
                            thumbnailUrl = cleanThumb,
                            exclusivePerProfile = ent.exclusivePerProfile,
                            sourceTitle = sourceTitle,
                            grantCategory = category,
                            expiresAtMs = grant.expiresAtMs,
                        )
                        if (existing == null || shouldReplaceCosmetic(existing, candidate)) {
                            slotMap[cleanKey] = candidate
                        }
                    }
                    is GiftEntitlement.BadgeGrant -> {
                        if (ent.key.isNotBlank()) {
                            badgesByKey[ent.key] = ent
                        }
                    }
                    is GiftEntitlement.QuotaOverride -> {
                        if (ent.key.isNotBlank() && ent.limit > 0) {
                            val prev = quotas[ent.key] ?: 0
                            if (ent.limit > prev) quotas[ent.key] = ent.limit
                        }
                    }
                    is GiftEntitlement.CustomFlag -> {
                        if (ent.key.isNotBlank()) {
                            customFlags[ent.key] = ent
                        }
                    }
                    is GiftEntitlement.Unknown -> {
                        // Intentionally ignored so newer server gift types never break older app builds.
                    }
                }
            }
        }

        return EntitlementSnapshot(
            userId = receipt.sub,
            entitlementVersion = receipt.ver,
            unlockedFeatures = features,
            unlockedBadges = badgesByKey.values.toList(),
            cosmeticsBySlot = cosmeticsBySlot.mapValues { (_, items) -> items.values.toList() },
            quotaOverrides = quotas,
            customFlags = customFlags,
            unopenedCount = unopenedCount,
            verifiedAtMs = nowMs,
            receiptExpiresAtMs = receipt.expMs,
            isOfflineDegraded = isOfflineDegraded,
        )
    }

    private fun isBuildEligible(ent: GiftEntitlement, appBuild: Int): Boolean {
        val min = ent.minAppBuild
        val max = ent.maxAppBuild
        if (min != null && appBuild < min) return false
        if (max != null && appBuild > max) return false
        return true
    }

    private fun shouldReplaceCosmetic(existing: UnlockedCosmeticItem, candidate: UnlockedCosmeticItem): Boolean {
        if (candidate.expiresAtMs == null && existing.expiresAtMs != null) return true
        if (candidate.expiresAtMs != null && existing.expiresAtMs != null && candidate.expiresAtMs > existing.expiresAtMs) {
            return true
        }
        return existing.artUrl == null && candidate.artUrl != null
    }
}
