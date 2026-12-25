package com.kuneplay.app.core.gifts

import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.descriptors.buildClassSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonEncoder
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

@Serializable
enum class GiftCategory(val wireName: String) {
    @SerialName("community")
    COMMUNITY("community"),

    @SerialName("goodwill")
    GOODWILL("goodwill"),

    @SerialName("supporter")
    SUPPORTER("supporter");

    companion object {
        fun fromWire(value: String?): GiftCategory =
            entries.firstOrNull { it.wireName.equals(value?.trim(), ignoreCase = true) } ?: GOODWILL
    }
}

@Serializable
enum class GiftStatus(val wireName: String) {
    @SerialName("unopened")
    UNOPENED("unopened"),

    @SerialName("active")
    ACTIVE("active"),

    @SerialName("revoked")
    REVOKED("revoked");

    companion object {
        fun fromWire(value: String?): GiftStatus =
            entries.firstOrNull { it.wireName.equals(value?.trim(), ignoreCase = true) } ?: UNOPENED
    }
}

@Serializable
enum class CosmeticSlot(val wireName: String) {
    @SerialName("avatar_preset")
    AVATAR_PRESET("avatar_preset"),

    @SerialName("pixel_banner")
    PIXEL_BANNER("pixel_banner");

    companion object {
        fun fromWire(value: String?): CosmeticSlot? =
            entries.firstOrNull { it.wireName.equals(value?.trim(), ignoreCase = true) }
    }
}

@Serializable
data class GiftPresentation(
    @SerialName("accent_hex") val accentHex: String? = null,
    @SerialName("badge_text") val badgeText: String? = null,
    @SerialName("style") val style: String? = null,
    @SerialName("hero_art_url") val heroArtUrl: String? = null,
)

@Serializable(with = GiftEntitlementSerializer::class)
sealed interface GiftEntitlement {
    val kind: String
    val key: String
    val minAppBuild: Int?
    val maxAppBuild: Int?

    data class FeatureUnlock(
        override val key: String,
        val label: String = "",
        override val minAppBuild: Int? = null,
        override val maxAppBuild: Int? = null,
        val meta: JsonObject = JsonObject(emptyMap()),
    ) : GiftEntitlement {
        override val kind: String = KIND
        companion object {
            const val KIND = "feature"
        }
    }

    data class CosmeticUnlock(
        val slot: CosmeticSlot,
        override val key: String,
        val label: String = "",
        val artUrl: String? = null,
        val thumbnailUrl: String? = null,
        val exclusivePerProfile: Boolean = true,
        override val minAppBuild: Int? = null,
        override val maxAppBuild: Int? = null,
        val meta: JsonObject = JsonObject(emptyMap()),
    ) : GiftEntitlement {
        override val kind: String = KIND
        companion object {
            const val KIND = "cosmetic"
        }
    }

    data class QuotaOverride(
        override val key: String,
        val limit: Int,
        val label: String = "",
        override val minAppBuild: Int? = null,
        override val maxAppBuild: Int? = null,
    ) : GiftEntitlement {
        override val kind: String = KIND
        companion object {
            const val KIND = "quota"
        }
    }

    data class BadgeGrant(
        override val key: String,
        val label: String = "",
        val iconKey: String? = null,
        override val minAppBuild: Int? = null,
        override val maxAppBuild: Int? = null,
    ) : GiftEntitlement {
        override val kind: String = KIND
        companion object {
            const val KIND = "badge"
        }
    }

    data class CustomFlag(
        override val key: String,
        val payload: JsonObject = JsonObject(emptyMap()),
        val label: String = "",
        override val minAppBuild: Int? = null,
        override val maxAppBuild: Int? = null,
    ) : GiftEntitlement {
        override val kind: String = KIND
        companion object {
            const val KIND = "custom_flag"
        }
    }

    data class Unknown(
        override val kind: String,
        override val key: String = "",
        override val minAppBuild: Int? = null,
        override val maxAppBuild: Int? = null,
        val rawJson: JsonObject = JsonObject(emptyMap()),
    ) : GiftEntitlement
}

object GiftEntitlementSerializer : KSerializer<GiftEntitlement> {
    override val descriptor: SerialDescriptor = buildClassSerialDescriptor("GiftEntitlement")

    override fun deserialize(decoder: Decoder): GiftEntitlement {
        val jsonDecoder = decoder as? JsonDecoder
            ?: error("GiftEntitlementSerializer requires JsonDecoder")
        val obj = jsonDecoder.decodeJsonElement().jsonObject
        val kind = obj.stringOrNull("kind")?.lowercase().orEmpty()
        val key = obj.stringOrNull("key").orEmpty()
        val label = obj.stringOrNull("label").orEmpty()
        val minBuild = obj["min_app_build"]?.jsonPrimitive?.intOrNull
        val maxBuild = obj["max_app_build"]?.jsonPrimitive?.intOrNull

        return when (kind) {
            GiftEntitlement.FeatureUnlock.KIND -> GiftEntitlement.FeatureUnlock(
                key = key,
                label = label,
                minAppBuild = minBuild,
                maxAppBuild = maxBuild,
                meta = obj["meta"] as? JsonObject ?: JsonObject(emptyMap()),
            )
            GiftEntitlement.CosmeticUnlock.KIND -> {
                val slot = CosmeticSlot.fromWire(obj.stringOrNull("slot"))
                    ?: return GiftEntitlement.Unknown(
                        kind = kind,
                        key = key,
                        minAppBuild = minBuild,
                        maxAppBuild = maxBuild,
                        rawJson = obj,
                    )
                GiftEntitlement.CosmeticUnlock(
                    slot = slot,
                    key = key,
                    label = label,
                    artUrl = obj.stringOrNull("art_url"),
                    thumbnailUrl = obj.stringOrNull("thumbnail_url"),
                    exclusivePerProfile = obj["exclusive_per_profile"]?.jsonPrimitive?.booleanOrNull ?: true,
                    minAppBuild = minBuild,
                    maxAppBuild = maxBuild,
                    meta = obj["meta"] as? JsonObject ?: JsonObject(emptyMap()),
                )
            }
            GiftEntitlement.QuotaOverride.KIND -> GiftEntitlement.QuotaOverride(
                key = key,
                limit = obj["limit"]?.jsonPrimitive?.intOrNull ?: 0,
                label = label,
                minAppBuild = minBuild,
                maxAppBuild = maxBuild,
            )
            GiftEntitlement.BadgeGrant.KIND -> GiftEntitlement.BadgeGrant(
                key = key,
                label = label,
                iconKey = obj.stringOrNull("icon_key"),
                minAppBuild = minBuild,
                maxAppBuild = maxBuild,
            )
            GiftEntitlement.CustomFlag.KIND -> GiftEntitlement.CustomFlag(
                key = key,
                payload = obj["payload"] as? JsonObject ?: JsonObject(emptyMap()),
                label = label,
                minAppBuild = minBuild,
                maxAppBuild = maxBuild,
            )
            else -> GiftEntitlement.Unknown(
                kind = kind.ifEmpty { "unknown" },
                key = key,
                minAppBuild = minBuild,
                maxAppBuild = maxBuild,
                rawJson = obj,
            )
        }
    }

    override fun serialize(encoder: Encoder, value: GiftEntitlement) {
        val jsonEncoder = encoder as? JsonEncoder
            ?: error("GiftEntitlementSerializer requires JsonEncoder")
        val element = when (value) {
            is GiftEntitlement.Unknown -> value.rawJson
            else -> buildJsonObject {
                put("kind", value.kind)
                put("key", value.key)
                value.minAppBuild?.let { put("min_app_build", it) }
                value.maxAppBuild?.let { put("max_app_build", it) }
                when (value) {
                    is GiftEntitlement.FeatureUnlock -> {
                        if (value.label.isNotEmpty()) put("label", value.label)
                        if (value.meta.isNotEmpty()) put("meta", value.meta)
                    }
                    is GiftEntitlement.CosmeticUnlock -> {
                        put("slot", value.slot.wireName)
                        if (value.label.isNotEmpty()) put("label", value.label)
                        value.artUrl?.let { put("art_url", it) }
                        value.thumbnailUrl?.let { put("thumbnail_url", it) }
                        put("exclusive_per_profile", value.exclusivePerProfile)
                        if (value.meta.isNotEmpty()) put("meta", value.meta)
                    }
                    is GiftEntitlement.QuotaOverride -> {
                        put("limit", value.limit)
                        if (value.label.isNotEmpty()) put("label", value.label)
                    }
                    is GiftEntitlement.BadgeGrant -> {
                        if (value.label.isNotEmpty()) put("label", value.label)
                        value.iconKey?.let { put("icon_key", it) }
                    }
                    is GiftEntitlement.CustomFlag -> {
                        if (value.label.isNotEmpty()) put("label", value.label)
                        if (value.payload.isNotEmpty()) put("payload", value.payload)
                    }
                    is GiftEntitlement.Unknown -> Unit
                }
            }
        }
        jsonEncoder.encodeJsonElement(element)
    }

    private fun JsonObject.stringOrNull(name: String): String? {
        val prim = this[name] as? JsonPrimitive ?: return null
        return if (prim.isString) prim.content else null
    }
}

@Serializable
data class GiftGrantRecord(
    val id: String,
    @SerialName("definition_id") val definitionId: String? = null,
    @SerialName("campaign_id") val campaignId: String? = null,
    @SerialName("gift_category") val giftCategory: String = GiftCategory.GOODWILL.wireName,
    val source: String = "direct_drop",
    val status: String = GiftStatus.UNOPENED.wireName,
    val title: String = "Creator Gift",
    @SerialName("creator_note") val creatorNote: String? = null,
    @SerialName("sender_label") val senderLabel: String = "From the Creator",
    @SerialName("presentation") val presentation: GiftPresentation = GiftPresentation(),
    val entitlements: List<GiftEntitlement> = emptyList(),
    @SerialName("pending_slot_choices") val pendingSlotChoices: Map<String, Int>? = null,
    @SerialName("duration_seconds") val durationSeconds: Int? = null,
    @SerialName("granted_at_ms") val grantedAtMs: Long = 0L,
    @SerialName("unboxed_at_ms") val unboxedAtMs: Long? = null,
    @SerialName("expires_at_ms") val expiresAtMs: Long? = null,
    @SerialName("revoked_at_ms") val revokedAtMs: Long? = null,
    @SerialName("revoke_reason") val revokeReason: String? = null,
) {
    val categoryEnum: GiftCategory get() = GiftCategory.fromWire(giftCategory)
    val statusEnum: GiftStatus get() = GiftStatus.fromWire(status)
    val hasPendingChoices: Boolean get() = pendingSlotChoices?.values?.any { it > 0 } == true

    fun isCurrentlyEffective(nowMs: Long): Boolean =
        statusEnum == GiftStatus.ACTIVE && (expiresAtMs == null || expiresAtMs > nowMs)
}

@Serializable
data class GiftSyncResponse(
    @SerialName("entitlement_version") val entitlementVersion: Int = 0,
    @SerialName("server_now_ms") val serverNowMs: Long = 0L,
    val grants: List<GiftGrantRecord> = emptyList(),
)

@Serializable
data class SignedReceiptGrant(
    @SerialName("grant_id") val grantId: String,
    @SerialName("gift_category") val giftCategory: String = GiftCategory.GOODWILL.wireName,
    @SerialName("granted_at_ms") val grantedAtMs: Long = 0L,
    @SerialName("expires_at_ms") val expiresAtMs: Long? = null,
    val entitlements: List<GiftEntitlement> = emptyList(),
)

@Serializable
data class SignedGiftReceipt(
    val v: Int = 1,
    val kid: String = "",
    val aud: String = "",
    val sub: String = "",
    val ver: Int = 0,
    @SerialName("iat_ms") val iatMs: Long = 0L,
    @SerialName("refresh_after_ms") val refreshAfterMs: Long = 0L,
    @SerialName("exp_ms") val expMs: Long = 0L,
    @SerialName("active_grants") val activeGrants: List<SignedReceiptGrant> = emptyList(),
)

@Serializable
data class MintGiftReceiptEnvelope(
    @SerialName("payload_b64") val payloadB64: String,
    @SerialName("signature_b64") val signatureB64: String,
    val kid: String = "",
    @SerialName("entitlement_version") val entitlementVersion: Int = 0,
)

@Serializable
data class CosmeticCatalogEntry(
    val slot: String,
    @SerialName("cosmetic_key") val cosmeticKey: String,
    val label: String,
    @SerialName("art_url") val artUrl: String? = null,
    @SerialName("thumbnail_url") val thumbnailUrl: String? = null,
    @SerialName("exclusive_per_profile") val exclusivePerProfile: Boolean = true,
)

@Serializable
data class BmacSupporterEntry(
    val id: String = "",
    @SerialName("display_name") val displayName: String = "Euthopiar Supporter",
    @SerialName("supporter_kind") val supporterKind: String = "donation",
    @SerialName("tier_label") val tierLabel: String = "Supporter",
    @SerialName("badge_key") val badgeKey: String? = null,
    @SerialName("accent_hex") val accentHex: String? = null,
    @SerialName("public_note") val publicNote: String? = null,
    @SerialName("avatar_url") val avatarUrl: String? = null,
    val provider: String = "bmac",
    @SerialName("is_featured") val isFeatured: Boolean = false,
    @SerialName("supported_at_ms") val supportedAtMs: Long = 0L,
    @SerialName("expires_at_ms") val expiresAtMs: Long? = null,
) {
    val isMembership: Boolean get() = supporterKind.equals("membership", ignoreCase = true)
}

@Serializable
data class BmacSupportersWallResponse(
    @SerialName("server_now_ms") val serverNowMs: Long = 0L,
    @SerialName("members_count") val membersCount: Int = 0,
    @SerialName("donators_count") val donatorsCount: Int = 0,
    val supporters: List<BmacSupporterEntry> = emptyList(),
) {
    val members: List<BmacSupporterEntry> get() = supporters.filter { it.isMembership }
    val donators: List<BmacSupporterEntry> get() = supporters.filter { !it.isMembership }
}

@Serializable
data class UnlockedCosmeticItem(
    val slot: CosmeticSlot,
    val key: String,
    val label: String,
    val artUrl: String? = null,
    val thumbnailUrl: String? = null,
    val exclusivePerProfile: Boolean = true,
    val sourceTitle: String = "",
    val grantCategory: GiftCategory = GiftCategory.GOODWILL,
    val expiresAtMs: Long? = null,
)

data class EntitlementSnapshot(
    val userId: String? = null,
    val entitlementVersion: Int = 0,
    val unlockedFeatures: Set<String> = emptySet(),
    val unlockedBadges: List<GiftEntitlement.BadgeGrant> = emptyList(),
    val cosmeticsBySlot: Map<CosmeticSlot, List<UnlockedCosmeticItem>> = emptyMap(),
    val quotaOverrides: Map<String, Int> = emptyMap(),
    val customFlags: Map<String, GiftEntitlement.CustomFlag> = emptyMap(),
    val unopenedCount: Int = 0,
    val verifiedAtMs: Long = 0L,
    val receiptExpiresAtMs: Long? = null,
    val isOfflineDegraded: Boolean = false,
) {
    val hasCreatorAllAccess: Boolean get() = CREATOR_ALL_ACCESS_FEATURE in unlockedFeatures

    val hasAllCosmeticsAccess: Boolean
        get() = hasCreatorAllAccess || ALL_COSMETICS_ACCESS_FEATURE in unlockedFeatures

    val hasAnyCosmetics: Boolean
        get() = hasAllCosmeticsAccess || cosmeticsBySlot.values.any { it.isNotEmpty() }

    fun hasFeature(key: String): Boolean = key in unlockedFeatures || hasCreatorAllAccess

    fun hasBadge(key: String): Boolean = unlockedBadges.any { it.key == key }

    fun unlockedCosmetics(slot: CosmeticSlot): List<UnlockedCosmeticItem> =
        cosmeticsBySlot[slot].orEmpty().distinctBy {
            CosmeticSanitizer.sanitizeCosmeticKey(it.key) ?: it.key.trim().lowercase()
        }

    fun unlockedAvatars(): List<UnlockedCosmeticItem> = unlockedCosmetics(CosmeticSlot.AVATAR_PRESET)

    fun unlockedPixelBanners(): List<UnlockedCosmeticItem> = unlockedCosmetics(CosmeticSlot.PIXEL_BANNER)

    fun hasCosmetic(slot: CosmeticSlot, key: String): Boolean =
        unlockedCosmetics(slot).any { it.key == key }

    fun findCosmetic(slot: CosmeticSlot, key: String?): UnlockedCosmeticItem? =
        if (key.isNullOrBlank()) null else unlockedCosmetics(slot).firstOrNull { it.key == key }

    /**
     * When a verified server-signed receipt carries [CREATOR_ALL_ACCESS_FEATURE] or
     * [ALL_COSMETICS_ACCESS_FEATURE], ensures all bundled cosmetics in the running app build
     * (including newly added ones not yet in DB) are available alongside any server-granted items.
     * Never grants anything to standard users.
     */
    fun withBundledCatalogIfAllAccess(
        bundledCosmetics: Map<CosmeticSlot, List<UnlockedCosmeticItem>>,
    ): EntitlementSnapshot {
        if (!hasAllCosmeticsAccess || bundledCosmetics.isEmpty()) return this
        val merged = LinkedHashMap<CosmeticSlot, List<UnlockedCosmeticItem>>(cosmeticsBySlot.size + bundledCosmetics.size)
        for (slot in CosmeticSlot.entries) {
            val existing = cosmeticsBySlot[slot].orEmpty()
            val extras = bundledCosmetics[slot].orEmpty()
            if (extras.isEmpty()) {
                if (existing.isNotEmpty()) merged[slot] = existing
                continue
            }
            val combined = ArrayList<UnlockedCosmeticItem>(existing.size + extras.size)
            val seenKeys = HashSet<String>(existing.size + extras.size)
            for (item in existing) {
                val clean = CosmeticSanitizer.sanitizeCosmeticKey(item.key) ?: continue
                if (seenKeys.add(clean)) combined.add(item)
            }
            for (item in extras) {
                val clean = CosmeticSanitizer.sanitizeCosmeticKey(item.key) ?: continue
                if (seenKeys.add(clean)) {
                    combined.add(item.copy(key = clean))
                }
            }
            if (combined.isNotEmpty()) merged[slot] = combined
        }
        return copy(cosmeticsBySlot = merged)
    }

    companion object {
        const val CREATOR_ALL_ACCESS_FEATURE = "creator_all_access"
        const val ALL_COSMETICS_ACCESS_FEATURE = "all_cosmetics_access"
        val EMPTY = EntitlementSnapshot()
    }
}
