package com.kuneplay.app.data.profile

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.ui.graphics.Color
import com.kuneplay.app.R
import com.kuneplay.app.ui.theme.PureWhite
import com.kuneplay.app.ui.theme.StarGold
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID

/**
 * Profile role types available in Euthopiar.
 */
@Serializable
enum class ProfileType(val displayName: String, val description: String) {
    ADMIN("Master", "Full administrative access & settings"),
    STANDARD("Standard", "Personal watchlists & recommendations"),
    KIDS("Kids", "Curated family & age-filtered catalog"),
    GUEST("Guest", "Temporary session without history"),
}

/**
 * Avatar preset definition for the 15-avatar profile selector
 * (5 anime, 5 donghua, 5 film).
 */
data class ProfileAvatarPreset(
    val id: String,
    val label: String,
    val assetPath: String = "profiles/asset_avatar_$id.webp",
    val drawableRes: Int = R.drawable.avatar_retro_cinephile,
)

const val DEFAULT_AVATAR_ASSET_PATH = "profiles/asset_avatar_anime_1.webp"
const val DEFAULT_AVATAR_ID = "anime_1"

val defaultAvatarPresets = listOf(
    ProfileAvatarPreset("anime_1", "Anime 1", "profiles/asset_avatar_anime_1.webp"),
    ProfileAvatarPreset("anime_2", "Anime 2", "profiles/asset_avatar_anime_2.webp"),
    ProfileAvatarPreset("anime_3", "Anime 3", "profiles/asset_avatar_anime_3.webp"),
    ProfileAvatarPreset("anime_4", "Anime 4", "profiles/asset_avatar_anime_4.webp"),
    ProfileAvatarPreset("anime_5", "Anime 5", "profiles/asset_avatar_anime_5.webp"),
    ProfileAvatarPreset("donghua_1", "Donghua 1", "profiles/asset_avatar_donghua_1.webp"),
    ProfileAvatarPreset("donghua_2", "Donghua 2", "profiles/asset_avatar_donghua_2.webp"),
    ProfileAvatarPreset("donghua_3", "Donghua 3", "profiles/asset_avatar_donghua_3.webp"),
    ProfileAvatarPreset("donghua_4", "Donghua 4", "profiles/asset_avatar_donghua_4.webp"),
    ProfileAvatarPreset("donghua_5", "Donghua 5", "profiles/asset_avatar_donghua_5.webp"),
    ProfileAvatarPreset("film_1", "Film 1", "profiles/asset_avatar_film_1.webp"),
    ProfileAvatarPreset("film_2", "Film 2", "profiles/asset_avatar_film_2.webp"),
    ProfileAvatarPreset("film_3", "Film 3", "profiles/asset_avatar_film_3.webp"),
    ProfileAvatarPreset("film_4", "Film 4", "profiles/asset_avatar_film_4.webp"),
    ProfileAvatarPreset("film_5", "Film 5", "profiles/asset_avatar_film_5.webp"),
)

private val VALID_DEFAULT_AVATAR_IDS = defaultAvatarPresets.map { it.id }.toSet()

private val LEGACY_AVATAR_FILE_ALIASES = mapOf(
    "asset_avatar_donghua_1" to "donghua_1",
    "asset_avatar_donghua_2" to "donghua_2",
    "asset_avatar_donghua_3" to "donghua_3",
    "asset_avatar_donghua_4" to "donghua_4",
    "asset_avatar_donghua_5" to "donghua_5",
    // Typo present in the original avatar asset zip.
    "asset_avatat_donghua_5" to "donghua_5",
    "asset_avatar_anime_1" to "anime_1",
    "asset_avatar_anime_2" to "anime_2",
    "asset_avatar_anime_3" to "anime_3",
    "asset_avatar_anime_4" to "anime_4",
    "asset_avatar_anime_5" to "anime_5",
    "asset_avatar_film_1" to "film_1",
    "asset_avatar_film_2" to "film_2",
    "asset_avatar_film_3" to "film_3",
    "asset_avatar_film_4" to "film_4",
    "asset_avatar_film_5" to "film_5",
)

/**
 * Normalizes a profile avatar ID onto the current 15-preset asset set
 * (`anime_1..5`, `donghua_1..5`, `film_1..5`).
 * Preserves custom user photos (`custom:`, `file://`, `content://`, `/`) and Creator Gift avatars (`gift:`).
 * Falls back old/unknown default IDs (`default1..default8`, `avatar_1..avatar_8`, legacy names, blank)
 * safely to [DEFAULT_AVATAR_ID].
 */
fun normalizeProfileAvatarId(rawId: String?): String {
    val trimmed = rawId?.trim().orEmpty()
    if (trimmed.isEmpty()) return DEFAULT_AVATAR_ID
    if (trimmed.startsWith("custom:") ||
        trimmed.startsWith("file://") ||
        trimmed.startsWith("content://") ||
        trimmed.startsWith("/") ||
        trimmed.startsWith("gift:")
    ) {
        return trimmed
    }
    val lower = trimmed
        .removePrefix("profiles/")
        .removeSuffix(".png")
        .removeSuffix(".webp")
        .lowercase()
    val mapped = LEGACY_AVATAR_FILE_ALIASES[lower]
        ?: lower.removePrefix("asset_avatar_")
        ?: lower
    return if (mapped in VALID_DEFAULT_AVATAR_IDS) mapped else DEFAULT_AVATAR_ID
}

/**
 * Resolves the bundled asset path for any profile avatar ID (preset or fallback).
 */
fun getProfileAvatarAssetPath(rawId: String?): String {
    val id = normalizeProfileAvatarId(rawId)
    return defaultAvatarPresets.firstOrNull { it.id == id }?.assetPath ?: DEFAULT_AVATAR_ASSET_PATH
}

/**
 * Legacy avatar presets for backwards compatibility.
 */
enum class AvatarPreset(val id: String, val title: String, val drawableRes: Int) {
    NOIR("noir", "Noir Detective", R.drawable.avatar_noir),
    CYBER_PILOT("pilot", "Cyber Pilot", R.drawable.avatar_cyber_pilot),
    ANIME_HERO("anime", "Anime Hero", R.drawable.avatar_anime_hero),
    DIRECTOR("director", "Film Director", R.drawable.avatar_classic_director),
    PHANTOM("phantom", "Masked Phantom", R.drawable.avatar_phantom_warrior),
    CINEPHILE("cinephile", "3D Cinephile", R.drawable.avatar_retro_cinephile);

    companion object {
        fun fromId(id: String?): AvatarPreset {
            return entries.firstOrNull { it.id == id } ?: NOIR
        }
    }
}

/**
 * Avatar glow color helper mapping avatar preset IDs to vibrant ambient colors.
 */
fun getAvatarGlowColor(avatarId: String): Color {
    return when (normalizeProfileAvatarId(avatarId)) {
        "anime_1" -> Color(0xFFE50914)
        "anime_2" -> Color(0xFFFF4081)
        "anime_3" -> Color(0xFF00E5FF)
        "anime_4" -> Color(0xFF3D5AFE)
        "anime_5" -> Color(0xFF7C4DFF)
        "donghua_1" -> Color(0xFFFF9100)
        "donghua_2" -> Color(0xFF00E676)
        "donghua_3" -> Color(0xFF00BFA5)
        "donghua_4" -> Color(0xFFE040FB)
        "donghua_5" -> Color(0xFFD500F9)
        "film_1" -> Color(0xFFFFD700)
        "film_2" -> Color(0xFFFFAB40)
        "film_3" -> Color(0xFFD4AF37)
        "film_4" -> Color(0xFF8D6E63)
        "film_5" -> Color(0xFFFF6D00)
        else -> Color(0xFFD4AF37) // Custom or gifted avatar ambient gold
    }
}

/**
 * SHA-256 PIN hashing helper for secure PIN storage.
 */
fun hashPin(pin: String): String {
    val digest = java.security.MessageDigest.getInstance("SHA-256")
        .digest(pin.toByteArray(Charsets.UTF_8))
    return digest.joinToString("") { "%02x".format(it) }
}

/**
 * Unified User Profile model for Euthopiar.
 */
@Serializable
data class UserProfile(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val type: ProfileType = ProfileType.STANDARD,
    val isLocked: Boolean = false,
    val pin: String? = null,
    val pinHash: String? = null,
    val avatarId: String = DEFAULT_AVATAR_ID,
    val avatarPresetId: String = DEFAULT_AVATAR_ID,
    val avatarColorIndex: Int = 0,
    val isKids: Boolean = false,
    val equippedCosmetics: Map<String, String> = emptyMap(),
) {
    fun equippedPixelBannerKey(): String? =
        equippedCosmetics["pixel_banner"]?.takeIf { it.isNotBlank() }

    fun giftedAvatarKey(): String? =
        avatarId.takeIf { it.startsWith("gift:") }
            ?: avatarPresetId.takeIf { it.startsWith("gift:") }
    val isKidsProfile: Boolean get() = isKids || type == ProfileType.KIDS
    val isPinLocked: Boolean get() = isLocked && (!pin.isNullOrBlank() || !pinHash.isNullOrBlank())

    val avatarPreset: ProfileAvatarPreset
        get() = defaultAvatarPresets.find { it.id == avatarId } ?: defaultAvatarPresets.first()

    val legacyAvatarPreset: AvatarPreset
        get() = AvatarPreset.fromId(avatarPresetId)

    fun getAvatarColor(): Color = getAvatarGlowColor(avatarId)

    val initials: String
        get() = name.trim().split(" ")
            .filter { it.isNotEmpty() }
            .take(2)
            .map { it.first().uppercase() }
            .joinToString("")
            .ifEmpty { "U" }
}

/**
 * Core ProfileManager managing profile state and persistence.
 */
class ProfileManager private constructor(context: Context) {

    private val appContext: Context = context.applicationContext
    private val prefs: SharedPreferences = appContext.getSharedPreferences("kuneplay_profiles", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }

    private fun notifyProfileSync() {
        runCatching {
            com.kuneplay.app.data.sync.supabase.SupabaseSyncManager.getInstance(appContext).scheduleSync()
        }
    }

    fun getPendingDeletedProfileIds(): Set<String> {
        return prefs.getStringSet(KEY_DELETED_PROFILE_IDS, emptySet())?.toSet() ?: emptySet()
    }

    fun clearPendingDeletedProfileIds(ids: Set<String>) {
        if (ids.isEmpty()) return
        val updated = getPendingDeletedProfileIds() - ids
        prefs.edit().putStringSet(KEY_DELETED_PROFILE_IDS, updated).apply()
    }

    private fun addPendingDeletedProfileId(id: String) {
        if (id.isBlank() || id == "default_user") return
        val updatedDeleted = getPendingDeletedProfileIds() + id
        val updatedSynced = getSyncedProfileIds() - id
        prefs.edit()
            .putStringSet(KEY_DELETED_PROFILE_IDS, updatedDeleted)
            .putStringSet(KEY_SYNCED_PROFILE_IDS, updatedSynced)
            .apply()
    }

    private fun removePendingDeletedProfileId(id: String) {
        if (id.isBlank()) return
        val current = getPendingDeletedProfileIds()
        if (id in current) {
            prefs.edit().putStringSet(KEY_DELETED_PROFILE_IDS, current - id).apply()
        }
    }

    fun getSyncedProfileIds(): Set<String> {
        return prefs.getStringSet(KEY_SYNCED_PROFILE_IDS, emptySet())?.toSet() ?: emptySet()
    }

    fun markProfilesSynced(activeIds: Set<String>) {
        prefs.edit().putStringSet(KEY_SYNCED_PROFILE_IDS, activeIds.toSet()).apply()
    }

    private val _profiles = MutableStateFlow<List<UserProfile>>(emptyList())
    val profiles: StateFlow<List<UserProfile>> = _profiles.asStateFlow()

    private val _activeProfile = MutableStateFlow(
        UserProfile(id = "default_user", name = "Primary", avatarId = DEFAULT_AVATAR_ID, avatarPresetId = DEFAULT_AVATAR_ID, type = ProfileType.ADMIN)
    )
    val activeProfile: StateFlow<UserProfile> = _activeProfile.asStateFlow()

    private val _activeProfileId = MutableStateFlow("default_user")
    val activeProfileId: StateFlow<String> = _activeProfileId.asStateFlow()

    private val _unlockedProfileIds = MutableStateFlow<Set<String>>(emptySet())
    val unlockedProfileIds: StateFlow<Set<String>> = _unlockedProfileIds.asStateFlow()

    fun isProfileUnlocked(profileId: String): Boolean {
        val profile = _profiles.value.firstOrNull { it.id == profileId } ?: return true
        if (!profile.isPinLocked) return true
        return _unlockedProfileIds.value.contains(profileId)
    }

    fun unlockProfile(profileId: String) {
        _unlockedProfileIds.value = _unlockedProfileIds.value + profileId
    }

    fun lockProfile(profileId: String) {
        _unlockedProfileIds.value = _unlockedProfileIds.value - profileId
    }

    init {
        loadProfiles()
    }

    private fun loadProfiles() {
        val storedJson = prefs.getString(KEY_PROFILES, null)
        val rawList = if (!storedJson.isNullOrBlank()) {
            try {
                json.decodeFromString<List<UserProfile>>(storedJson)
            } catch (_: Exception) {
                defaultProfiles()
            }
        } else {
            defaultProfiles()
        }
        val normalizedList = rawList.map { prof ->
            val normProfileId = if (prof.id == "primary_profile") "default_user" else prof.id
            val normAvatar = normalizeProfileAvatarId(prof.avatarId.ifBlank { prof.avatarPresetId })
            prof.copy(
                id = normProfileId,
                avatarId = normAvatar,
                avatarPresetId = normAvatar,
            )
        }
        if (normalizedList != rawList) {
            saveProfiles(normalizedList)
        } else {
            _profiles.value = normalizedList
        }

        val activeId = (prefs.getString(KEY_ACTIVE_ID, normalizedList.firstOrNull()?.id ?: "default_user") ?: "default_user").let { if (it == "primary_profile") "default_user" else it }
        _activeProfileId.value = activeId
        _activeProfile.value = normalizedList.firstOrNull { it.id == activeId } ?: normalizedList.firstOrNull() ?: defaultProfiles().first()
    }

    private fun defaultProfiles(): List<UserProfile> {
        val defaults = listOf(
            UserProfile(id = "default_user", name = "Primary", avatarId = DEFAULT_AVATAR_ID, avatarPresetId = DEFAULT_AVATAR_ID, type = ProfileType.ADMIN),
            UserProfile(id = "cinema_user", name = "Cinema", avatarId = "film_1", avatarPresetId = "film_1", type = ProfileType.STANDARD)
        )
        saveProfiles(defaults)
        return defaults
    }

    private fun saveProfiles(list: List<UserProfile>) {
        prefs.edit().putString(KEY_PROFILES, json.encodeToString(list)).apply()
        val normalizedList = list.map { if (it.id == "primary_profile") it.copy(id = "default_user") else it }
        _profiles.value = normalizedList
    }

    fun switchProfile(profileId: String): Boolean {
        val target = _profiles.value.firstOrNull { it.id == profileId } ?: return false
        val previousId = _activeProfileId.value
        if (previousId != profileId) {
            _unlockedProfileIds.value = _unlockedProfileIds.value - previousId
        }
        _activeProfileId.value = profileId
        _activeProfile.value = target
        prefs.edit().putString(KEY_ACTIVE_ID, profileId).apply()
        return true
    }

    fun selectProfile(profileId: String): Boolean = switchProfile(profileId)

    fun findProfileWearingAvatar(avatarKey: String, excludeProfileId: String? = null): UserProfile? {
        if (!avatarKey.startsWith("gift:")) return null
        return _profiles.value.firstOrNull {
            it.id != excludeProfileId && (it.avatarId == avatarKey || it.avatarPresetId == avatarKey)
        }
    }

    fun findProfileWearingCosmetic(slot: String, key: String, excludeProfileId: String? = null): UserProfile? {
        if (key.isBlank()) return null
        if (slot == "avatar_preset") return findProfileWearingAvatar(key, excludeProfileId)
        return _profiles.value.firstOrNull {
            it.id != excludeProfileId && it.equippedCosmetics[slot] == key
        }
    }

    fun equipGiftedAvatarExclusive(profileId: String, avatarKey: String): Boolean {
        val current = _profiles.value
        val target = current.firstOrNull { it.id == profileId } ?: return false
        return updateProfile(
            target.copy(
                avatarId = avatarKey,
                avatarPresetId = avatarKey
            )
        )
    }

    fun equipCosmeticExclusive(profileId: String, slot: String, cosmeticKey: String?): Boolean {
        if (slot == "avatar_preset") {
            return if (cosmeticKey.isNullOrBlank()) {
                val target = _profiles.value.firstOrNull { it.id == profileId } ?: return false
                if (!target.avatarId.startsWith("gift:")) return true
                updateProfile(target.copy(avatarId = DEFAULT_AVATAR_ID, avatarPresetId = DEFAULT_AVATAR_ID))
            } else {
                equipGiftedAvatarExclusive(profileId, cosmeticKey)
            }
        }
        val target = _profiles.value.firstOrNull { it.id == profileId } ?: return false
        val updatedMap = target.equippedCosmetics.toMutableMap()
        if (cosmeticKey.isNullOrBlank()) {
            updatedMap.remove(slot)
        } else {
            updatedMap[slot] = cosmeticKey
        }
        return updateProfile(target.copy(equippedCosmetics = updatedMap))
    }

    fun stripLockedCosmetics(
        unlockedAvatarKeys: Set<String>,
        unlockedBannerKeys: Set<String>,
    ): Boolean {
        val current = _profiles.value
        var changed = false
        val cleaned = current.map { prof ->
            val cleanAvatar = if (prof.avatarId.startsWith("gift:") && prof.avatarId !in unlockedAvatarKeys) {
                changed = true
                DEFAULT_AVATAR_ID
            } else {
                prof.avatarId
            }
            val cleanPreset = if (prof.avatarPresetId.startsWith("gift:") && prof.avatarPresetId !in unlockedAvatarKeys) {
                changed = true
                DEFAULT_AVATAR_ID
            } else {
                prof.avatarPresetId
            }
            val banner = prof.equippedCosmetics["pixel_banner"]
            val cleanCosmetics = if (!banner.isNullOrBlank() && banner !in unlockedBannerKeys) {
                changed = true
                prof.equippedCosmetics - "pixel_banner"
            } else {
                prof.equippedCosmetics
            }
            if (cleanAvatar != prof.avatarId || cleanPreset != prof.avatarPresetId || cleanCosmetics != prof.equippedCosmetics) {
                prof.copy(
                    avatarId = cleanAvatar,
                    avatarPresetId = cleanPreset,
                    equippedCosmetics = cleanCosmetics,
                )
            } else {
                prof
            }
        }
        if (!changed) return false
        saveProfiles(cleaned)
        cleaned.firstOrNull { it.id == _activeProfileId.value }?.let { _activeProfile.value = it }
        notifyProfileSync()
        return true
    }

    private fun enforceCosmeticExclusivity(
        list: List<UserProfile>,
        winnerProfileId: String? = null,
    ): List<UserProfile> {
        val claimedAvatars = HashSet<String>()
        val claimedSlotKeys = HashSet<Pair<String, String>>()

        // Process winner first so their newly chosen cosmetic stays on them and transfers away from others.
        val ordered = if (winnerProfileId != null) {
            val winner = list.filter { it.id == winnerProfileId }
            val others = list.filter { it.id != winnerProfileId }
            winner + others
        } else {
            list
        }

        val resolvedById = LinkedHashMap<String, UserProfile>(list.size)
        for (prof in ordered) {
            val avatarGift = prof.giftedAvatarKey()
            val cleanAvatarId: String
            val cleanPresetId: String
            if (avatarGift != null) {
                if (!claimedAvatars.add(avatarGift)) {
                    cleanAvatarId = DEFAULT_AVATAR_ID
                    cleanPresetId = DEFAULT_AVATAR_ID
                } else {
                    cleanAvatarId = prof.avatarId
                    cleanPresetId = prof.avatarPresetId
                }
            } else {
                val norm = normalizeProfileAvatarId(prof.avatarId.ifBlank { prof.avatarPresetId })
                cleanAvatarId = norm
                cleanPresetId = norm
            }

            val keptCosmetics = LinkedHashMap<String, String>()
            for ((slot, key) in prof.equippedCosmetics) {
                if (key.isNotBlank() && claimedSlotKeys.add(slot to key)) {
                    keptCosmetics[slot] = key
                }
            }
            resolvedById[prof.id] = prof.copy(
                avatarId = cleanAvatarId,
                avatarPresetId = cleanPresetId,
                equippedCosmetics = keptCosmetics,
            )
        }
        return list.map { resolvedById[it.id] ?: it }
    }

    fun updateProfile(updated: UserProfile): Boolean {
        if (!com.kuneplay.app.data.auth.AuthAccessGate.requireAuthenticated(com.kuneplay.app.data.auth.ProtectedAction.EDIT_PROFILE)) {
            return false
        }
        val currentList = _profiles.value
        val index = currentList.indexOfFirst { it.id == updated.id }
        if (index == -1) return false
        val finalProfile = if (!updated.pin.isNullOrBlank()) {
            updated.copy(
                pin = null,
                pinHash = hashPin(updated.pin),
                isLocked = true
            )
        } else if (!updated.isLocked) {
            updated.copy(
                pin = null,
                pinHash = null,
                isLocked = false
            )
        } else {
            updated
        }
        val newList = currentList.toMutableList()
        newList[index] = finalProfile
        val exclusiveList = enforceCosmeticExclusivity(newList, winnerProfileId = finalProfile.id)
        val winnerUpdated = exclusiveList.firstOrNull { it.id == finalProfile.id } ?: finalProfile
        saveProfiles(exclusiveList)
        removePendingDeletedProfileId(winnerUpdated.id)
        exclusiveList.firstOrNull { it.id == _activeProfile.value.id }?.let { activeUpdated ->
            _activeProfile.value = activeUpdated
            if (activeUpdated.isPinLocked && activeUpdated.id == winnerUpdated.id) {
                unlockProfile(activeUpdated.id)
            }
        }
        notifyProfileSync()
        return true
    }

    fun addProfile(
        name: String,
        avatarPresetId: String,
        avatarColorIndex: Int = 0,
        pin: String? = null,
        pinHash: String? = null,
        isKids: Boolean = false,
        type: ProfileType = if (isKids) ProfileType.KIDS else ProfileType.STANDARD,
        equippedCosmetics: Map<String, String> = emptyMap(),
    ): UserProfile {
        if (!com.kuneplay.app.data.auth.AuthAccessGate.requireAuthenticated(com.kuneplay.app.data.auth.ProtectedAction.EDIT_PROFILE)) {
            return _activeProfile.value
        }
        val finalPinHash = if (!pin.isNullOrBlank()) hashPin(pin) else pinHash
        val newProfile = UserProfile(
            id = UUID.randomUUID().toString(),
            name = name.trim().ifEmpty { "Profile" },
            avatarId = avatarPresetId,
            avatarPresetId = avatarPresetId,
            avatarColorIndex = avatarColorIndex,
            pin = null,
            pinHash = finalPinHash,
            isLocked = !finalPinHash.isNullOrBlank(),
            type = type,
            isKids = isKids || type == ProfileType.KIDS,
            equippedCosmetics = equippedCosmetics
        )
        val updated = enforceCosmeticExclusivity(_profiles.value + newProfile, winnerProfileId = newProfile.id)
        saveProfiles(updated)
        updated.firstOrNull { it.id == _activeProfileId.value }?.let { activeUpdated ->
            _activeProfile.value = activeUpdated
        }
        removePendingDeletedProfileId(newProfile.id)
        notifyProfileSync()
        return newProfile
    }

    fun addProfile(profile: UserProfile): UserProfile {
        if (!com.kuneplay.app.data.auth.AuthAccessGate.requireAuthenticated(com.kuneplay.app.data.auth.ProtectedAction.EDIT_PROFILE)) {
            return _activeProfile.value
        }
        val finalProfile = if (!profile.pin.isNullOrBlank()) {
            profile.copy(
                pin = null,
                pinHash = hashPin(profile.pin),
                isLocked = true
            )
        } else {
            profile
        }
        val previousId = _activeProfileId.value
        if (previousId != finalProfile.id) {
            _unlockedProfileIds.value = _unlockedProfileIds.value - previousId
        }
        val updated = enforceCosmeticExclusivity(_profiles.value + finalProfile, winnerProfileId = finalProfile.id)
        saveProfiles(updated)
        removePendingDeletedProfileId(finalProfile.id)
        val activeAfter = updated.firstOrNull { it.id == finalProfile.id } ?: finalProfile
        _activeProfileId.value = activeAfter.id
        _activeProfile.value = activeAfter
        if (finalProfile.isPinLocked) {
            unlockProfile(finalProfile.id)
        }
        prefs.edit().putString(KEY_ACTIVE_ID, finalProfile.id).apply()
        notifyProfileSync()
        return finalProfile
    }

    /**
     * Sets the user-created profile during Act 2 onboarding as the initial main profile,
     * preserving any additional sub-profiles restored from cloud sync.
     */
    fun setInitialPrimaryProfile(
        name: String,
        avatarId: String,
        type: ProfileType,
        isLocked: Boolean,
        pin: String?,
        pinHash: String? = null,
        pixelBannerKey: String? = null
    ): UserProfile {
        val existingPrimary = _profiles.value.firstOrNull { it.id == "default_user" }
        val finalPinHash = when {
            !pin.isNullOrBlank() -> hashPin(pin)
            !pinHash.isNullOrBlank() -> pinHash
            isLocked -> existingPrimary?.pinHash
            else -> null
        }
        val cleanAvatarId = normalizeProfileAvatarId(avatarId)
        val cleanBannerKey = pixelBannerKey?.trim()?.takeIf { it.isNotEmpty() }
        val mergedCosmetics = (existingPrimary?.equippedCosmetics ?: emptyMap()).toMutableMap().apply {
            if (cleanBannerKey != null) {
                put("pixel_banner", cleanBannerKey)
            } else {
                remove("pixel_banner")
            }
        }
        val mainProfile = UserProfile(
            id = "default_user",
            name = name.trim().ifEmpty { existingPrimary?.name ?: "Cinephile" },
            type = type,
            isLocked = isLocked && !finalPinHash.isNullOrBlank(),
            pin = null,
            pinHash = finalPinHash,
            avatarId = cleanAvatarId,
            avatarPresetId = cleanAvatarId,
            isKids = (type == ProfileType.KIDS),
            equippedCosmetics = mergedCosmetics
        )
        // Preserve any cloud-restored non-default sub-profiles (excluding the default placeholder "cinema_user" if unedited)
        val additionalProfiles = _profiles.value
            .filter { it.id != "default_user" && it.id != "cinema_user" }
            .map { other ->
                var updated = other
                if (cleanAvatarId.startsWith("gift:") && updated.giftedAvatarKey() == cleanAvatarId) {
                    updated = updated.copy(avatarId = DEFAULT_AVATAR_ID, avatarPresetId = DEFAULT_AVATAR_ID)
                }
                if (cleanBannerKey != null && updated.equippedPixelBannerKey() == cleanBannerKey) {
                    updated = updated.copy(equippedCosmetics = updated.equippedCosmetics - "pixel_banner")
                }
                updated
            }
        saveProfiles(listOf(mainProfile) + additionalProfiles)
        _activeProfileId.value = mainProfile.id
        _activeProfile.value = mainProfile
        prefs.edit().putString(KEY_ACTIVE_ID, mainProfile.id).apply()
        return mainProfile
    }

    /**
     * Merges remote profiles pulled from Supabase Cloud Sync with local profiles.
     */
    fun mergeRemoteProfiles(
        remoteProfiles: List<com.kuneplay.app.core.sync.supabase.CloudUserProfile>,
        allowRemotePinClear: Boolean = false
    ) {
        if (remoteProfiles.isEmpty()) return
        val currentMap = _profiles.value.associateBy { it.id }.toMutableMap()
        val pendingDeleted = getPendingDeletedProfileIds()
        val previouslySynced = getSyncedProfileIds()
        val remoteIds = mutableSetOf<String>()
        val remoteActiveIds = mutableSetOf<String>()

        for (remote in remoteProfiles) {
            val normId = if (remote.profileId == "primary_profile") "default_user" else remote.profileId
            remoteIds.add(normId)
            if (remote.isDeleted) {
                if (normId != "default_user") {
                    currentMap.remove(normId)
                }
                continue
            }
            if (normId != "default_user" && normId in pendingDeleted) {
                continue
            }
            remoteActiveIds.add(normId)
            val existing = currentMap[normId]
            val role = try {
                ProfileType.valueOf(remote.profileType.uppercase())
            } catch (_: Exception) {
                existing?.type ?: if (normId == "default_user") ProfileType.ADMIN else ProfileType.STANDARD
            }
            val resolvedAvatarId = normalizeProfileAvatarId(remote.avatarId.ifBlank { existing?.avatarId })
            val resolvedPinHash = if (allowRemotePinClear) {
                remote.pinHash?.takeIf { it.isNotBlank() }
            } else {
                remote.pinHash?.takeIf { it.isNotBlank() } ?: existing?.pinHash
            }
            currentMap[normId] = UserProfile(
                id = normId,
                name = remote.name.ifBlank { existing?.name ?: "Primary" },
                type = role,
                isLocked = !resolvedPinHash.isNullOrBlank(),
                pin = null,
                pinHash = resolvedPinHash,
                avatarId = resolvedAvatarId,
                avatarPresetId = resolvedAvatarId,
                avatarColorIndex = existing?.avatarColorIndex ?: 0,
                isKids = (role == ProfileType.KIDS),
                equippedCosmetics = if (remote.hasRemoteEquippedCosmetics) {
                    remote.equippedCosmetics
                } else {
                    existing?.equippedCosmetics ?: emptyMap()
                }
            )
        }
        // Fallback reconciliation if server filtered out deleted profiles instead of returning tombstones
        for (syncedId in previouslySynced) {
            if (syncedId != "default_user" && syncedId !in remoteIds) {
                currentMap.remove(syncedId)
            }
        }
        markProfilesSynced(remoteActiveIds)

        val finalList = enforceCosmeticExclusivity(currentMap.values.toList().ifEmpty { defaultProfiles() })
        saveProfiles(finalList)
        val currentActiveId = _activeProfileId.value
        val resolvedActive = finalList.firstOrNull { it.id == currentActiveId } ?: finalList.first()
        _activeProfile.value = resolvedActive
        if (currentActiveId != resolvedActive.id) {
            _activeProfileId.value = resolvedActive.id
            prefs.edit().putString(KEY_ACTIVE_ID, resolvedActive.id).apply()
        }
    }

    /**
     * Atomically restores user profiles from a validated configuration backup.
     */
    fun restoreProfiles(list: List<UserProfile>, activeId: String? = null) {
        if (list.isEmpty()) return
        val normalized = list.map { prof ->
            val normAvatar = normalizeProfileAvatarId(prof.avatarId.ifBlank { prof.avatarPresetId })
            prof.copy(avatarId = normAvatar, avatarPresetId = normAvatar)
        }
        saveProfiles(normalized)
        val targetActive = if (activeId != null && normalized.any { it.id == activeId }) {
            activeId
        } else {
            normalized.first().id
        }
        switchProfile(targetActive)
    }

    fun deleteProfile(profileId: String): Boolean {
        if (!com.kuneplay.app.data.auth.AuthAccessGate.requireAuthenticated(com.kuneplay.app.data.auth.ProtectedAction.EDIT_PROFILE)) {
            return false
        }
        if (_profiles.value.size <= 1) return false
        val normId = if (profileId == "primary_profile") "default_user" else profileId
        if (_profiles.value.none { it.id == normId }) return false
        val updated = _profiles.value.filter { it.id != normId }
        saveProfiles(updated)
        if (normId != "default_user") {
            addPendingDeletedProfileId(normId)
        }
        if (_activeProfile.value.id == normId) {
            switchProfile(updated.first().id)
        }
        notifyProfileSync()
        return true
    }

    fun verifyPin(profile: UserProfile, enteredPin: String): Boolean {
        if (!profile.isPinLocked) return true
        if (!profile.pinHash.isNullOrBlank()) {
            return hashPin(enteredPin) == profile.pinHash
        }
        if (!profile.pin.isNullOrBlank()) {
            return profile.pin == enteredPin
        }
        return false
    }

    companion object {
        private const val KEY_PROFILES = "profiles_list"
        private const val KEY_ACTIVE_ID = "active_profile_id"
        private const val KEY_DELETED_PROFILE_IDS = "deleted_profile_ids"
        private const val KEY_SYNCED_PROFILE_IDS = "synced_profile_ids"

        @Volatile
        private var instance: ProfileManager? = null

        fun getInstance(context: Context): ProfileManager {
            return instance ?: synchronized(this) {
                instance ?: ProfileManager(context.applicationContext).also {
                    instance = it
                    ProfileRepository.bindManager(it)
                }
            }
        }
    }
}

/**
 * Singleton repository matching Detroit's ProfileRepository API.
 */
object ProfileRepository {
    private var manager: ProfileManager? = null

    private val fallbackProfiles = listOf(
        UserProfile(id = "default_user", name = "Primary", avatarId = DEFAULT_AVATAR_ID, avatarPresetId = DEFAULT_AVATAR_ID)
    )
    private val _profiles = MutableStateFlow(fallbackProfiles)
    val profiles: StateFlow<List<UserProfile>>
        get() = manager?.profiles ?: _profiles.asStateFlow()

    private val _activeProfileId = MutableStateFlow("default_user")
    val activeProfileId: StateFlow<String>
        get() = manager?.activeProfileId ?: _activeProfileId.asStateFlow()

    fun bindManager(profileManager: ProfileManager) {
        manager = profileManager
    }

    fun initialize(context: Context) {
        ProfileManager.getInstance(context)
    }

    fun selectProfile(id: String) {
        manager?.switchProfile(id)
    }

    fun addProfile(profile: UserProfile) {
        manager?.addProfile(profile)
    }

    fun updateProfile(updated: UserProfile) {
        manager?.updateProfile(updated)
    }

    fun findProfileWearingAvatar(avatarKey: String, excludeProfileId: String? = null): UserProfile? =
        manager?.findProfileWearingAvatar(avatarKey, excludeProfileId)

    fun findProfileWearingCosmetic(slot: String, key: String, excludeProfileId: String? = null): UserProfile? =
        manager?.findProfileWearingCosmetic(slot, key, excludeProfileId)

    fun equipGiftedAvatarExclusive(profileId: String, avatarKey: String): Boolean =
        manager?.equipGiftedAvatarExclusive(profileId, avatarKey) ?: false

    fun equipCosmeticExclusive(profileId: String, slot: String, cosmeticKey: String?): Boolean =
        manager?.equipCosmeticExclusive(profileId, slot, cosmeticKey) ?: false

    fun deleteProfile(id: String) {
        manager?.deleteProfile(id)
    }

    fun getActiveProfile(): UserProfile {
        return manager?.activeProfile?.value ?: fallbackProfiles.first()
    }

    fun getProfile(id: String): UserProfile? {
        return profiles.value.find { it.id == id }
    }

    val unlockedProfileIds: StateFlow<Set<String>>
        get() = manager?.unlockedProfileIds ?: MutableStateFlow(emptySet<String>()).asStateFlow()

    fun isProfileUnlocked(id: String): Boolean {
        return manager?.isProfileUnlocked(id) ?: true
    }

    fun unlockProfile(id: String) {
        manager?.unlockProfile(id)
    }

    fun lockProfile(id: String) {
        manager?.lockProfile(id)
    }

    fun verifyPin(profileId: String, pin: String): Boolean {
        val p = getProfile(profileId) ?: return false
        return manager?.verifyPin(p, pin) ?: (!p.isPinLocked || (!p.pinHash.isNullOrBlank() && hashPin(pin) == p.pinHash) || (!p.pin.isNullOrBlank() && p.pin == pin))
    }
}
