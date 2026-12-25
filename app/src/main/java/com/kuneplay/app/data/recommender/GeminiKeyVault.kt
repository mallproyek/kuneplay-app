package com.kuneplay.app.data.recommender

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private val Context.geminiVaultDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "kuneplay_ai_vault"
)

/**
 * Local-only encrypted vault for the user's Google AI Studio API key
 * and live-verified Gemini model list.
 *
 * Stored encrypted with Android Keystore AES-256-GCM in an isolated local DataStore;
 * never synced to Supabase and never logged.
 */
class GeminiKeyVault private constructor(context: Context) {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    companion object {
        private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
        private const val KEY_ALIAS = "kuneplay_gemini_byok_aes_v1"
        private const val CIPHER_TRANSFORM = "AES/GCM/NoPadding"
        private const val GCM_TAG_BITS = 128
        private const val PREFIX_ENC = "enc_v1:"
        private const val PREFIX_RAW = "raw_v1:"
        private const val MAX_DISMISSED = 80

        private val KEY_ENCRYPTED_API_KEY = stringPreferencesKey("encrypted_api_key")
        private val KEY_MASKED_KEY = stringPreferencesKey("masked_key")
        private val KEY_PREFERRED_MODEL = stringPreferencesKey("preferred_model_id")
        private val KEY_CACHED_MODELS_JSON = stringPreferencesKey("cached_models_json")
        private val KEY_MODELS_FETCHED_AT = longPreferencesKey("models_fetched_at_ms")
        private val KEY_DISMISSED_JSON = stringPreferencesKey("dismissed_titles_json")
        private val KEY_CATALOG_SCHEMA_VER = intPreferencesKey("catalog_schema_ver")
        private val KEY_SEASON_THEME = stringPreferencesKey("recommender_season_theme")

        @Volatile
        private var instance: GeminiKeyVault? = null

        fun getInstance(context: Context): GeminiKeyVault {
            return instance ?: synchronized(this) {
                instance ?: GeminiKeyVault(context).also { instance = it }
            }
        }

        fun maskKey(rawKey: String): String {
            val clean = rawKey.trim()
            if (clean.length <= 8) return "••••••••"
            return "${clean.take(4)}••••${clean.takeLast(4)}"
        }
    }

    val vaultFlow: Flow<GeminiVaultSnapshot> = appContext.geminiVaultDataStore.data.map { prefs ->
        val rawBlob = prefs[KEY_ENCRYPTED_API_KEY].orEmpty()
        val hasKey = rawBlob.isNotBlank()
        val masked = prefs[KEY_MASKED_KEY].orEmpty()
        val preferred = prefs[KEY_PREFERRED_MODEL].orEmpty().ifBlank { GeminiVaultSnapshot.AUTO_MODEL_ID }
        val schemaVer = prefs[KEY_CATALOG_SCHEMA_VER] ?: 0
        // Ignore stale pre-v2 unverified model lists until refreshed via live probe
        val models = if (schemaVer >= GeminiVaultSnapshot.CURRENT_SCHEMA_VERSION) {
            decodeModels(prefs[KEY_CACHED_MODELS_JSON])
        } else {
            emptyList()
        }
        val fetchedAt = prefs[KEY_MODELS_FETCHED_AT] ?: 0L
        val dismissed = decodeDismissed(prefs[KEY_DISMISSED_JSON])
        val season = RecommenderSeason.fromId(prefs[KEY_SEASON_THEME])
        GeminiVaultSnapshot(
            hasKey = hasKey,
            maskedKey = masked,
            preferredModelId = preferred,
            availableModels = models,
            lastSyncedAtMs = fetchedAt,
            dismissedTitleKeys = dismissed,
            catalogSchemaVersion = schemaVer,
            season = season
        )
    }

    val vaultState: StateFlow<GeminiVaultSnapshot> = vaultFlow.stateIn(
        scope = scope,
        started = SharingStarted.Eagerly,
        initialValue = GeminiVaultSnapshot()
    )

    suspend fun getDecryptedApiKey(): String? = withContext(Dispatchers.IO) {
        val prefs = appContext.geminiVaultDataStore.data.first()
        val blob = prefs[KEY_ENCRYPTED_API_KEY].orEmpty()
        if (blob.isBlank()) return@withContext null
        val decrypted = decryptSecret(blob)?.trim()?.takeIf { it.isNotBlank() }
        if (decrypted == null) {
            // Self-heal stale Keystore blobs (e.g. after device backup restore) so UI never shows a false connected state
            clearKey()
        }
        decrypted
    }

    suspend fun saveVerifiedConnection(
        apiKey: String,
        models: List<GeminiModelOption>,
        preferredModelId: String? = null
    ) = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        val encrypted = encryptSecret(cleanKey)
        val masked = maskKey(cleanKey)
        val encodedModels = encodeModels(models)
        val now = System.currentTimeMillis()
        appContext.geminiVaultDataStore.edit { prefs ->
            prefs[KEY_ENCRYPTED_API_KEY] = encrypted
            prefs[KEY_MASKED_KEY] = masked
            prefs[KEY_CACHED_MODELS_JSON] = encodedModels
            prefs[KEY_MODELS_FETCHED_AT] = now
            prefs[KEY_CATALOG_SCHEMA_VER] = GeminiVaultSnapshot.CURRENT_SCHEMA_VERSION
            val existingPref = prefs[KEY_PREFERRED_MODEL].orEmpty()
            val validExisting = existingPref.isNotBlank() &&
                (existingPref == GeminiVaultSnapshot.AUTO_MODEL_ID || models.any { it.id.equals(existingPref, ignoreCase = true) })
            prefs[KEY_PREFERRED_MODEL] = when {
                preferredModelId != null -> preferredModelId.ifBlank { GeminiVaultSnapshot.AUTO_MODEL_ID }
                validExisting -> existingPref
                else -> GeminiVaultSnapshot.AUTO_MODEL_ID
            }
        }
    }

    suspend fun updateDiscoveredModels(models: List<GeminiModelOption>) = withContext(Dispatchers.IO) {
        val encodedModels = encodeModels(models)
        val now = System.currentTimeMillis()
        appContext.geminiVaultDataStore.edit { prefs ->
            prefs[KEY_CACHED_MODELS_JSON] = encodedModels
            prefs[KEY_MODELS_FETCHED_AT] = now
            prefs[KEY_CATALOG_SCHEMA_VER] = GeminiVaultSnapshot.CURRENT_SCHEMA_VERSION
            val existingPref = prefs[KEY_PREFERRED_MODEL].orEmpty()
            if (existingPref.isNotBlank() &&
                existingPref != GeminiVaultSnapshot.AUTO_MODEL_ID &&
                models.none { it.id.equals(existingPref, ignoreCase = true) }
            ) {
                prefs[KEY_PREFERRED_MODEL] = GeminiVaultSnapshot.AUTO_MODEL_ID
            }
        }
    }

    suspend fun setPreferredModelId(modelId: String) = withContext(Dispatchers.IO) {
        val clean = modelId.trim().ifBlank { GeminiVaultSnapshot.AUTO_MODEL_ID }
        appContext.geminiVaultDataStore.edit { prefs ->
            prefs[KEY_PREFERRED_MODEL] = clean
        }
    }

    suspend fun setSeason(season: RecommenderSeason) = withContext(Dispatchers.IO) {
        appContext.geminiVaultDataStore.edit { prefs ->
            prefs[KEY_SEASON_THEME] = season.id
        }
    }

    suspend fun clearKey() = withContext(Dispatchers.IO) {
        appContext.geminiVaultDataStore.edit { prefs ->
            prefs.remove(KEY_ENCRYPTED_API_KEY)
            prefs.remove(KEY_MASKED_KEY)
            prefs.remove(KEY_CACHED_MODELS_JSON)
            prefs.remove(KEY_MODELS_FETCHED_AT)
            prefs.remove(KEY_CATALOG_SCHEMA_VER)
            prefs[KEY_PREFERRED_MODEL] = GeminiVaultSnapshot.AUTO_MODEL_ID
        }
    }

    suspend fun dismissTitle(normalizedTitle: String) = withContext(Dispatchers.IO) {
        val key = normalizedTitle.trim().lowercase()
        if (key.isBlank()) return@withContext
        appContext.geminiVaultDataStore.edit { prefs ->
            val current = decodeDismissed(prefs[KEY_DISMISSED_JSON]).toMutableList()
            current.remove(key)
            current.add(key)
            val trimmed = if (current.size > MAX_DISMISSED) current.takeLast(MAX_DISMISSED) else current
            prefs[KEY_DISMISSED_JSON] = try {
                json.encodeToString(trimmed)
            } catch (_: Exception) {
                "[]"
            }
        }
    }

    suspend fun restoreDismissedTitle(normalizedTitle: String) = withContext(Dispatchers.IO) {
        val key = normalizedTitle.trim().lowercase()
        if (key.isBlank()) return@withContext
        appContext.geminiVaultDataStore.edit { prefs ->
            val current = decodeDismissed(prefs[KEY_DISMISSED_JSON]).toMutableList()
            if (current.remove(key)) {
                prefs[KEY_DISMISSED_JSON] = try {
                    json.encodeToString(current)
                } catch (_: Exception) {
                    "[]"
                }
            }
        }
    }

    private fun decodeModels(raw: String?): List<GeminiModelOption> {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            json.decodeFromString<List<GeminiModelOption>>(raw)
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun encodeModels(models: List<GeminiModelOption>): String {
        return try {
            json.encodeToString(models)
        } catch (_: Exception) {
            "[]"
        }
    }

    private fun decodeDismissed(raw: String?): Set<String> {
        if (raw.isNullOrBlank()) return emptySet()
        return try {
            json.decodeFromString<List<String>>(raw).toSet()
        } catch (_: Exception) {
            emptySet()
        }
    }

    private fun getOrCreateKeystoreSecret(): SecretKey? {
        return try {
            val ks = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
            val existing = ks.getKey(KEY_ALIAS, null) as? SecretKey
            if (existing != null) return existing
            val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
            val spec = KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
            keyGenerator.init(spec)
            keyGenerator.generateKey()
        } catch (_: Exception) {
            null
        }
    }

    private fun encryptSecret(plain: String): String {
        val secretKey = getOrCreateKeystoreSecret()
        if (secretKey != null) {
            try {
                val cipher = Cipher.getInstance(CIPHER_TRANSFORM)
                cipher.init(Cipher.ENCRYPT_MODE, secretKey)
                val iv = cipher.iv
                val cipherBytes = cipher.doFinal(plain.toByteArray(StandardCharsets.UTF_8))
                val combined = ByteArray(1 + iv.size + cipherBytes.size)
                combined[0] = iv.size.toByte()
                System.arraycopy(iv, 0, combined, 1, iv.size)
                System.arraycopy(cipherBytes, 0, combined, 1 + iv.size, cipherBytes.size)
                return PREFIX_ENC + Base64.encodeToString(combined, Base64.NO_WRAP)
            } catch (_: Exception) {
            }
        }
        return PREFIX_RAW + Base64.encodeToString(plain.toByteArray(StandardCharsets.UTF_8), Base64.NO_WRAP)
    }

    private fun decryptSecret(blob: String): String? {
        return when {
            blob.startsWith(PREFIX_ENC) -> {
                val secretKey = getOrCreateKeystoreSecret() ?: return null
                try {
                    val combined = Base64.decode(blob.removePrefix(PREFIX_ENC), Base64.NO_WRAP)
                    if (combined.size < 14) return null
                    val ivLen = combined[0].toInt() and 0xFF
                    if (ivLen <= 0 || combined.size <= 1 + ivLen) return null
                    val iv = combined.copyOfRange(1, 1 + ivLen)
                    val cipherBytes = combined.copyOfRange(1 + ivLen, combined.size)
                    val cipher = Cipher.getInstance(CIPHER_TRANSFORM)
                    cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_BITS, iv))
                    String(cipher.doFinal(cipherBytes), StandardCharsets.UTF_8)
                } catch (_: Exception) {
                    null
                }
            }
            blob.startsWith(PREFIX_RAW) -> {
                try {
                    String(Base64.decode(blob.removePrefix(PREFIX_RAW), Base64.NO_WRAP), StandardCharsets.UTF_8)
                } catch (_: Exception) {
                    null
                }
            }
            else -> null
        }
    }
}
