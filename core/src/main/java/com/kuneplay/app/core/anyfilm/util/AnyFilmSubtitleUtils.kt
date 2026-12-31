package com.kuneplay.app.core.anyfilm.util

/** Subtitle language mapper migrated from AnyFilm 4.11 `PlayerScreen.kt`. */
object AnyFilmSubtitleUtils {
    fun mapLanguageCodeToName(raw: String): String {
        val clean = raw.trim().lowercase()
        val code = clean.substringBefore("-").substringBefore("_").trim()
        return when (code) {
            "en", "eng", "english" -> "English"
            "bn", "ben", "bangla", "bengali" -> "বাংলা"
            "ar", "ara", "arabic" -> "العَرَبِيةُ"
            "ur", "urd", "urdu" -> "اُردُو"
            "hi", "hin", "hindi" -> "हिन्दी"
            "pa", "pan", "punjabi" -> "ਪੰਜਾਬੀ"
            "ta", "tam", "tamil" -> "தமிழ்"
            "te", "tel", "telugu" -> "తెలుగు"
            "kn", "kan", "kannada" -> "ಕನ್ನಡ"
            "ml", "mal", "malayalam" -> "മലയാളം"
            "gu", "guj", "gujarati" -> "ગુજરાતી"
            "fil", "tl", "tgl", "tagalog", "filipino" -> "Filipino"
            "fr", "fra", "fre", "french" -> "Français"
            "id", "ind", "indonesian" -> "Indonesian"
            "ms", "may", "msa", "malay" -> "Malay"
            "pt", "por", "portuguese" -> "Português"
            "ru", "rus", "russian" -> "Русский"
            "th", "tha", "thai" -> "ภาษาไทย"
            "vi", "vie", "vietnamese" -> "tiếng Việt"
            "zh", "zho", "chi", "chinese" -> "中文"
            "ja", "jpn", "japanese" -> "日本語"
            "ko", "kor", "korean" -> "한국어"
            "es", "spa", "spanish" -> "Español"
            "de", "deu", "ger", "german" -> "Deutsch"
            "it", "ita", "italian" -> "Italiano"
            "tr", "tur", "turkish" -> "Türkçe"
            "el", "ell", "greek" -> "Ελληνικά"
            "he", "heb", "hebrew" -> "עברית"
            "pl", "pol", "polish" -> "Polski"
            "nl", "nld", "dut", "dutch" -> "Nederlands"
            "in" -> "Indonesian"
            else -> raw.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
        }
    }
}
