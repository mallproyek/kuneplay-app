package com.kuneplay.app.data.preferences

import android.content.Context
import android.graphics.Typeface
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.ui.text.font.FontFamily
import com.kuneplay.app.ui.theme.AppFontRuntime
import com.kuneplay.app.ui.theme.InterFontFamily
import com.kuneplay.app.ui.theme.JetBrainsSansFontFamily
import com.kuneplay.app.ui.theme.OswaldFontFamily
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale
import java.util.UUID

enum class AppFontPreset(
    val id: String,
    val label: String,
    val tag: String,
    val description: String,
    val defaultUseOswald: Boolean
) {
    CINEMA_MIX(
        id = "cinema",
        label = "Cinema Mix",
        tag = "v1.9.5",
        description = "JetBrains Sans with Oswald condensed metadata (v1.9.5)",
        defaultUseOswald = true
    ),
    INTER_CLASSIC(
        id = "inter",
        label = "Inter Classic",
        tag = "Pre-v1.9",
        description = "Restores the balanced Inter typeface from earlier versions",
        defaultUseOswald = false
    ),
    JETBRAINS_PURE(
        id = "jetbrains",
        label = "JetBrains Pure",
        tag = "Clean",
        description = "JetBrains Sans everywhere across titles, labels, and body",
        defaultUseOswald = false
    ),
    EDITORIAL_SERIF(
        id = "serif",
        label = "Editorial Serif",
        tag = "Classic",
        description = "Refined system serif pairing for cinema-journal character",
        defaultUseOswald = true
    ),
    DEVICE_SYSTEM(
        id = "system",
        label = "Device System",
        tag = "Default",
        description = "Uses Android's default sans-serif with zero extra font memory",
        defaultUseOswald = false
    );

    fun toFontFamily(): FontFamily = when (this) {
        CINEMA_MIX -> JetBrainsSansFontFamily
        INTER_CLASSIC -> InterFontFamily
        JETBRAINS_PURE -> JetBrainsSansFontFamily
        EDITORIAL_SERIF -> FontFamily.Serif
        DEVICE_SYSTEM -> FontFamily.SansSerif
    }

    companion object {
        fun fromId(id: String?): AppFontPreset =
            entries.firstOrNull { it.id == id } ?: DEVICE_SYSTEM
    }
}

enum class AppTextScale(
    val id: String,
    val label: String,
    val factor: Float
) {
    COMPACT("compact", "Compact", 0.94f),
    STANDARD("standard", "Standard", 1.0f),
    LARGE("large", "Large", 1.08f);

    companion object {
        fun fromId(id: String?): AppTextScale =
            entries.firstOrNull { it.id == id } ?: STANDARD
    }
}

enum class CustomFontScope(
    val id: String,
    val label: String
) {
    WHOLE_APP("all", "Whole app"),
    HEADINGS("headings", "Headings"),
    BODY_ONLY("body", "Body only");

    companion object {
        fun fromId(id: String?): CustomFontScope =
            entries.firstOrNull { it.id == id } ?: WHOLE_APP
    }
}

data class CustomFontRecord(
    val id: String,
    val displayName: String,
    val fileName: String,
    val extension: String,
    val sizeBytes: Long,
    val isSingleWeight: Boolean
) {
    val sizeLabel: String
        get() {
            val kb = (sizeBytes / 1024L).coerceAtLeast(1L)
            return if (kb >= 1024L) {
                String.format(Locale.US, "%.1f MB", kb / 1024f)
            } else {
                "$kb KB"
            }
        }

    val summaryLine: String
        get() {
            val weightNote = if (isSingleWeight) "Single weight" else "Variable weights"
            return "${extension.uppercase(Locale.US)} · $sizeLabel · $weightNote"
        }
}

data class TypographyPreferencesState(
    val selectedFontId: String = AppFontPreset.DEVICE_SYSTEM.id,
    val useCondensedMetadata: Boolean = false,
    val textScale: AppTextScale = AppTextScale.STANDARD,
    val customFontScope: CustomFontScope = CustomFontScope.WHOLE_APP,
    val customFonts: List<CustomFontRecord> = emptyList(),
    val displayNormalizeEnabled: Boolean = true
) {
    val activeCustomFont: CustomFontRecord?
        get() = if (selectedFontId.startsWith(CUSTOM_ID_PREFIX)) {
            customFonts.firstOrNull { it.id == selectedFontId }
        } else {
            null
        }

    val activePreset: AppFontPreset
        get() = if (activeCustomFont != null) {
            AppFontPreset.CINEMA_MIX
        } else {
            AppFontPreset.fromId(selectedFontId)
        }

    fun activeSummaryLabel(): String {
        val base = activeCustomFont?.displayName ?: activePreset.label
        return if (useCondensedMetadata) "$base + Oswald" else base
    }

    companion object {
        const val CUSTOM_ID_PREFIX = "custom:"
    }
}

/**
 * Pure JVM-testable binary validator for user-imported `.ttf` / `.otf` font files.
 */
object FontFileValidator {
    const val MAX_FONT_BYTES: Long = 8L * 1024L * 1024L
    private val ALLOWED_EXTENSIONS = setOf("ttf", "otf")

    sealed class ValidationResult {
        data class Valid(val extension: String, val isSingleWeight: Boolean) : ValidationResult()
        data class Invalid(val reason: String) : ValidationResult()
    }

    fun extractExtension(fileName: String?): String =
        fileName.orEmpty().substringAfterLast('.', "").trim().lowercase(Locale.ROOT)

    fun validateBytes(fileName: String?, bytes: ByteArray): ValidationResult {
        val ext = extractExtension(fileName)
        if (ext !in ALLOWED_EXTENSIONS) {
            return ValidationResult.Invalid("Only .ttf and .otf font files are supported.")
        }
        if (bytes.size < 12) {
            return ValidationResult.Invalid("This font file appears empty or truncated.")
        }
        if (bytes.size.toLong() > MAX_FONT_BYTES) {
            return ValidationResult.Invalid("Font files must be 8 MB or smaller.")
        }
        val b0 = bytes[0].toInt() and 0xFF
        val b1 = bytes[1].toInt() and 0xFF
        val b2 = bytes[2].toInt() and 0xFF
        val b3 = bytes[3].toInt() and 0xFF
        val sig = (b0 shl 24) or (b1 shl 16) or (b2 shl 8) or b3
        val isTrueType = sig == 0x00010000 || sig == 0x74727565 // 'true'
        val isOpenTypeCff = sig == 0x4F54544F // 'OTTO'
        val isType1Sfnt = sig == 0x74797031 // 'typ1'
        val isCollection = sig == 0x74746366 // 'ttcf'
        if (!isTrueType && !isOpenTypeCff && !isType1Sfnt && !isCollection) {
            return ValidationResult.Invalid("Header check failed. Select a valid .ttf or .otf font file.")
        }
        val hasFvar = hasSfntTable(bytes, "fvar") && !isCollection
        return ValidationResult.Valid(extension = ext, isSingleWeight = !hasFvar)
    }

    private fun hasSfntTable(bytes: ByteArray, targetTag: String): Boolean {
        if (bytes.size < 12) return false
        val numTables = ((bytes[4].toInt() and 0xFF) shl 8) or (bytes[5].toInt() and 0xFF)
        val tableCount = numTables.coerceIn(0, 128)
        for (i in 0 until tableCount) {
            val offset = 12 + i * 16
            if (offset + 4 > bytes.size) break
            val tag = String(bytes, offset, 4, Charsets.US_ASCII)
            if (tag == targetTag) return true
        }
        return false
    }

    fun cleanDisplayName(fileName: String?): String {
        val raw = fileName.orEmpty()
            .substringAfterLast('/')
            .substringAfterLast('\\')
            .substringBeforeLast('.')
            .replace(Regex("[-_]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        return raw.ifBlank { "Custom Font" }.take(32)
    }
}

sealed class FontImportResult {
    data class Success(val record: CustomFontRecord) : FontImportResult()
    data class Failure(val message: String) : FontImportResult()
}

object AppFontManager {
    private const val SYNC_PREFS = "kuneplay_typography_sync"
    private const val KEY_FONT_ID = "font_id"
    private const val KEY_USE_OSWALD = "use_oswald"
    private const val KEY_TEXT_SCALE = "text_scale"
    private const val KEY_SCOPE = "scope"
    private const val KEY_CUSTOM_FONTS = "custom_fonts"
    private const val KEY_NORMALIZE = "display_normalize"
    private const val FONTS_DIR = "fonts"

    private fun fontsDir(context: Context): File =
        File(context.filesDir, FONTS_DIR).apply { if (!exists()) mkdirs() }

    fun encodeRecords(records: List<CustomFontRecord>): String {
        val arr = JSONArray()
        records.forEach { rec ->
            arr.put(
                JSONObject().apply {
                    put("id", rec.id)
                    put("displayName", rec.displayName)
                    put("fileName", rec.fileName)
                    put("extension", rec.extension)
                    put("sizeBytes", rec.sizeBytes)
                    put("isSingleWeight", rec.isSingleWeight)
                }
            )
        }
        return arr.toString()
    }

    fun decodeRecords(json: String?): List<CustomFontRecord> {
        if (json.isNullOrBlank()) return emptyList()
        return try {
            val arr = JSONArray(json)
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id").takeIf { it.isNotBlank() } ?: continue
                    val fileName = obj.optString("fileName").takeIf { it.isNotBlank() } ?: continue
                    add(
                        CustomFontRecord(
                            id = id,
                            displayName = obj.optString("displayName", "Custom Font"),
                            fileName = fileName,
                            extension = obj.optString("extension", "ttf"),
                            sizeBytes = obj.optLong("sizeBytes", 0L),
                            isSingleWeight = obj.optBoolean("isSingleWeight", true)
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun readSyncState(context: Context): TypographyPreferencesState {
        val prefs = context.getSharedPreferences(SYNC_PREFS, Context.MODE_PRIVATE)
        return TypographyPreferencesState(
            selectedFontId = prefs.getString(KEY_FONT_ID, AppFontPreset.DEVICE_SYSTEM.id)
                ?: AppFontPreset.DEVICE_SYSTEM.id,
            useCondensedMetadata = prefs.getBoolean(KEY_USE_OSWALD, false),
            textScale = AppTextScale.fromId(prefs.getString(KEY_TEXT_SCALE, AppTextScale.STANDARD.id)),
            customFontScope = CustomFontScope.fromId(prefs.getString(KEY_SCOPE, CustomFontScope.WHOLE_APP.id)),
            customFonts = decodeRecords(prefs.getString(KEY_CUSTOM_FONTS, null)),
            displayNormalizeEnabled = prefs.getBoolean(KEY_NORMALIZE, true)
        )
    }

    fun saveSyncState(context: Context, state: TypographyPreferencesState) {
        context.getSharedPreferences(SYNC_PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_FONT_ID, state.selectedFontId)
            .putBoolean(KEY_USE_OSWALD, state.useCondensedMetadata)
            .putString(KEY_TEXT_SCALE, state.textScale.id)
            .putString(KEY_SCOPE, state.customFontScope.id)
            .putString(KEY_CUSTOM_FONTS, encodeRecords(state.customFonts))
            .putBoolean(KEY_NORMALIZE, state.displayNormalizeEnabled)
            .apply()
    }

    fun restoreSync(context: Context): TypographyPreferencesState {
        val state = readSyncState(context)
        applyTypography(context, state)
        return state
    }

    fun loadCustomFontFamily(context: Context, record: CustomFontRecord): FontFamily? {
        return runCatching {
            val file = File(fontsDir(context), record.fileName)
            if (!file.exists() || file.length() <= 12L) return null
            val typeface = Typeface.createFromFile(file) ?: return null
            FontFamily(typeface)
        }.getOrNull()
    }

    /**
     * Resolves and applies typography live to [AppFontRuntime] across all 470+ UI call sites.
     * Returns true if fallback was triggered because a custom font file was unreadable.
     */
    fun applyTypography(context: Context, state: TypographyPreferencesState): Boolean {
        var fellBack = false
        val customRecord = state.activeCustomFont
        val resolvedSelectedFamily = if (customRecord != null) {
            loadCustomFontFamily(context, customRecord) ?: run {
                fellBack = true
                AppFontPreset.DEVICE_SYSTEM.toFontFamily()
            }
        } else {
            state.activePreset.toFontFamily()
        }

        val headingFamily: FontFamily
        val bodyFamily: FontFamily
        if (customRecord != null && !fellBack) {
            when (state.customFontScope) {
                CustomFontScope.WHOLE_APP -> {
                    headingFamily = resolvedSelectedFamily
                    bodyFamily = resolvedSelectedFamily
                }
                CustomFontScope.HEADINGS -> {
                    headingFamily = resolvedSelectedFamily
                    bodyFamily = JetBrainsSansFontFamily
                }
                CustomFontScope.BODY_ONLY -> {
                    headingFamily = JetBrainsSansFontFamily
                    bodyFamily = resolvedSelectedFamily
                }
            }
        } else {
            headingFamily = resolvedSelectedFamily
            bodyFamily = resolvedSelectedFamily
        }

        val metaFamily = if (state.useCondensedMetadata) {
            OswaldFontFamily
        } else {
            bodyFamily
        }

        AppFontRuntime.apply(
            heading = headingFamily,
            primary = bodyFamily,
            meta = metaFamily
        )
        return fellBack
    }

    fun resolveDisplayFileName(context: Context, uri: Uri): String {
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) {
                        val name = c.getString(idx)
                        if (!name.isNullOrBlank()) return name
                    }
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/') ?: "custom_font.ttf"
    }

    fun importCustomFont(context: Context, uri: Uri): FontImportResult {
        val rawName = resolveDisplayFileName(context, uri)
        val bytes = try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                val out = java.io.ByteArrayOutputStream()
                val buf = ByteArray(16 * 1024)
                var total = 0L
                while (true) {
                    val read = input.read(buf)
                    if (read <= 0) break
                    total += read
                    if (total > FontFileValidator.MAX_FONT_BYTES) {
                        return FontImportResult.Failure("Font files must be 8 MB or smaller.")
                    }
                    out.write(buf, 0, read)
                }
                out.toByteArray()
            } ?: return FontImportResult.Failure("Could not open the selected font file.")
        } catch (_: Exception) {
            return FontImportResult.Failure("Could not read the selected font file.")
        }

        val validation = FontFileValidator.validateBytes(rawName, bytes)
        if (validation is FontFileValidator.ValidationResult.Invalid) {
            return FontImportResult.Failure(validation.reason)
        }
        val valid = validation as FontFileValidator.ValidationResult.Valid

        val shortId = UUID.randomUUID().toString().replace("-", "").take(10)
        val safeFileName = "font_${shortId}.${valid.extension}"
        val destFile = File(fontsDir(context), safeFileName)
        return try {
            destFile.writeBytes(bytes)
            // Verify Android's native Typeface parser accepts the binary before persisting.
            val typeface = Typeface.createFromFile(destFile)
            if (typeface == null) {
                destFile.delete()
                return FontImportResult.Failure("Android could not decode this font file.")
            }
            val record = CustomFontRecord(
                id = "${TypographyPreferencesState.CUSTOM_ID_PREFIX}$shortId",
                displayName = FontFileValidator.cleanDisplayName(rawName),
                fileName = safeFileName,
                extension = valid.extension,
                sizeBytes = bytes.size.toLong(),
                isSingleWeight = valid.isSingleWeight
            )
            FontImportResult.Success(record)
        } catch (_: Exception) {
            runCatching { destFile.delete() }
            FontImportResult.Failure("This font file appears corrupt or incompatible.")
        }
    }

    fun deleteCustomFontFile(context: Context, record: CustomFontRecord) {
        runCatching {
            val file = File(fontsDir(context), record.fileName)
            if (file.exists()) file.delete()
        }
    }
}
