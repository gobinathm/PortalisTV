package io.github.gobinathm.portalistv.core.designsystem.component

import androidx.annotation.DrawableRes
import androidx.compose.ui.graphics.Color
import io.github.gobinathm.portalistv.core.designsystem.R

/**
 * A language as its own speakers write it: [native] for tiles, [short] (a letter or two) where
 * there is room for little more than an initial. [art] is its picture, for the languages that have one.
 */
data class Language(val native: String, val short: String, val art: LanguageArt? = null)

/**
 * A white silhouette of something the language's region is known for, never a flag, and the
 * colours of the tile behind it.
 */
data class LanguageArt(@DrawableRes val picture: Int, val light: Color, val dark: Color)

private val EnglishArt = LanguageArt(R.drawable.ic_language_english, Color(0xFF2F5D9B), Color(0xFF14233F))
private val HindiArt = LanguageArt(R.drawable.ic_language_hindi, Color(0xFFB4552D), Color(0xFF42170F))
private val PunjabiArt = LanguageArt(R.drawable.ic_language_punjabi, Color(0xFFB8861B), Color(0xFF40290A))
private val TamilArt = LanguageArt(R.drawable.ic_language_tamil, Color(0xFFA8324A), Color(0xFF390F1C))
private val TeluguArt = LanguageArt(R.drawable.ic_language_telugu, Color(0xFF7A3FA0), Color(0xFF27123A))
private val MalayalamArt = LanguageArt(R.drawable.ic_language_malayalam, Color(0xFF1E8062), Color(0xFF0A2C24))
private val KannadaArt = LanguageArt(R.drawable.ic_language_kannada, Color(0xFFB03A2E), Color(0xFF3B110F))
private val MarathiArt = LanguageArt(R.drawable.ic_language_marathi, Color(0xFFC26A1C), Color(0xFF42200A))
private val GujaratiArt = LanguageArt(R.drawable.ic_language_gujarati, Color(0xFF1F7F9A), Color(0xFF0A2A36))
private val BengaliArt = LanguageArt(R.drawable.ic_language_bengali, Color(0xFF3E54A8), Color(0xFF141C40))
private val OdiaArt = LanguageArt(R.drawable.ic_language_odia, Color(0xFF8C4A2A), Color(0xFF2E150C))

/**
 * Languages portals name categories after, by the English words they use for them. Only whole
 * words count, so "ARABIA" or "THAILAND" don't match.
 */
private val Languages: Map<String, Language> = buildMap {
    fun add(native: String, short: String, vararg words: String, art: LanguageArt? = null) =
        words.forEach { put(it, Language(native, short, art)) }
    // South Asia
    add("हिन्दी", "हि", "hindi", art = HindiArt)
    add("தமிழ்", "த", "tamil", art = TamilArt)
    add("తెలుగు", "తె", "telugu", art = TeluguArt)
    add("മലയാളം", "മ", "malayalam", art = MalayalamArt)
    add("ಕನ್ನಡ", "ಕ", "kannada", art = KannadaArt)
    add("বাংলা", "বা", "bengali", "bangla", art = BengaliArt)
    add("मराठी", "म", "marathi", art = MarathiArt)
    add("ગુજરાતી", "ગુ", "gujarati", art = GujaratiArt)
    add("ਪੰਜਾਬੀ", "ਪੰ", "punjabi", art = PunjabiArt)
    add("ଓଡ଼ିଆ", "ଓ", "odia", "oriya", art = OdiaArt)
    add("සිංහල", "සි", "sinhala", "sinhalese")
    add("नेपाली", "ने", "nepali")
    add("اردو", "ار", "urdu")
    // Middle East and Asia
    add("العربية", "ع", "arabic")
    add("فارسی", "ف", "persian", "farsi")
    add("עברית", "ע", "hebrew")
    add("中文", "中", "chinese", "mandarin", "cantonese")
    add("日本語", "日", "japanese")
    add("한국어", "한", "korean")
    add("ไทย", "ไท", "thai")
    add("Tiếng Việt", "Vi", "vietnamese")
    // Europe
    add("English", "En", "english", art = EnglishArt)
    add("Русский", "Ру", "russian")
    add("Українська", "Ук", "ukrainian")
    add("Ελληνικά", "Ελ", "greek")
    add("Türkçe", "Tr", "turkish")
    add("Français", "Fr", "french")
    add("Español", "Es", "spanish")
    add("Deutsch", "De", "german")
    add("Italiano", "It", "italian")
    add("Português", "Pt", "portuguese")
    add("Polski", "Pl", "polish")
    add("Nederlands", "Nl", "dutch")
    add("Română", "Ro", "romanian")
}

/** The first language named among [words] (lowercase), if any. */
internal fun languageIn(words: List<String>): Language? = words.firstNotNullOfOrNull { Languages[it] }
