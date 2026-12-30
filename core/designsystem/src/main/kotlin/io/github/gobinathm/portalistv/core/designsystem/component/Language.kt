package io.github.gobinathm.portalistv.core.designsystem.component

import androidx.annotation.DrawableRes
import androidx.compose.ui.graphics.Color
import io.github.gobinathm.portalistv.core.designsystem.R

/**
 * A language: [native] is its name as its own speakers write it, [art] its picture.
 */
data class Language(val native: String, val art: LanguageArt)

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
private val SinhalaArt = LanguageArt(R.drawable.ic_language_sinhala, Color(0xFFA65A1E), Color(0xFF38190A))
private val NepaliArt = LanguageArt(R.drawable.ic_language_nepali, Color(0xFF35608F), Color(0xFF10213A))
private val UrduArt = LanguageArt(R.drawable.ic_language_urdu, Color(0xFF2B7A55), Color(0xFF0C2B1F))
private val ArabicArt = LanguageArt(R.drawable.ic_language_arabic, Color(0xFFB07A2A), Color(0xFF3C260B))
private val PersianArt = LanguageArt(R.drawable.ic_language_persian, Color(0xFF2A7F86), Color(0xFF0B2C30))
private val HebrewArt = LanguageArt(R.drawable.ic_language_hebrew, Color(0xFF4B6FA8), Color(0xFF17243F))
private val ChineseArt = LanguageArt(R.drawable.ic_language_chinese, Color(0xFFB2342C), Color(0xFF3C0F0D))
private val JapaneseArt = LanguageArt(R.drawable.ic_language_japanese, Color(0xFFB0476A), Color(0xFF3A1424))
private val KoreanArt = LanguageArt(R.drawable.ic_language_korean, Color(0xFF3F6FA0), Color(0xFF142338))
private val ThaiArt = LanguageArt(R.drawable.ic_language_thai, Color(0xFF8A4BA0), Color(0xFF2B1535))
private val VietnameseArt = LanguageArt(R.drawable.ic_language_vietnamese, Color(0xFF1F8077), Color(0xFF0A2B29))
private val RussianArt = LanguageArt(R.drawable.ic_language_russian, Color(0xFF8E3B4C), Color(0xFF2E1119))
private val UkrainianArt = LanguageArt(R.drawable.ic_language_ukrainian, Color(0xFF3C6DB0), Color(0xFF13233E))
private val GreekArt = LanguageArt(R.drawable.ic_language_greek, Color(0xFF2C74A8), Color(0xFF0D263A))
private val TurkishArt = LanguageArt(R.drawable.ic_language_turkish, Color(0xFFB4513F), Color(0xFF3B1813))
private val FrenchArt = LanguageArt(R.drawable.ic_language_french, Color(0xFF4A5BA6), Color(0xFF171D3B))
private val SpanishArt = LanguageArt(R.drawable.ic_language_spanish, Color(0xFFB5602A), Color(0xFF3D1D0B))
private val GermanArt = LanguageArt(R.drawable.ic_language_german, Color(0xFF6B6A3C), Color(0xFF232312))
private val ItalianArt = LanguageArt(R.drawable.ic_language_italian, Color(0xFF3B7F4E), Color(0xFF122C1A))
private val PortugueseArt = LanguageArt(R.drawable.ic_language_portuguese, Color(0xFF1F7F8E), Color(0xFF0A2B31))
private val PolishArt = LanguageArt(R.drawable.ic_language_polish, Color(0xFFA83E55), Color(0xFF38131C))
private val DutchArt = LanguageArt(R.drawable.ic_language_dutch, Color(0xFFB8682A), Color(0xFF3E200B))
private val RomanianArt = LanguageArt(R.drawable.ic_language_romanian, Color(0xFF6A4A9C), Color(0xFF231735))

/**
 * Languages portals name categories after, by the English words they use for them. Only whole
 * words count, so "ARABIA" or "THAILAND" don't match.
 */
private val Languages: Map<String, Language> = buildMap {
    fun add(native: String, vararg words: String, art: LanguageArt) =
        words.forEach { put(it, Language(native, art)) }
    // South Asia
    add("हिन्दी", "hindi", art = HindiArt)
    add("தமிழ்", "tamil", art = TamilArt)
    add("తెలుగు", "telugu", art = TeluguArt)
    add("മലയാളം", "malayalam", art = MalayalamArt)
    add("ಕನ್ನಡ", "kannada", art = KannadaArt)
    add("বাংলা", "bengali", "bangla", art = BengaliArt)
    add("मराठी", "marathi", art = MarathiArt)
    add("ગુજરાતી", "gujarati", art = GujaratiArt)
    add("ਪੰਜਾਬੀ", "punjabi", art = PunjabiArt)
    add("ଓଡ଼ିଆ", "odia", "oriya", art = OdiaArt)
    add("සිංහල", "sinhala", "sinhalese", art = SinhalaArt)
    add("नेपाली", "nepali", art = NepaliArt)
    add("اردو", "urdu", art = UrduArt)
    // Middle East and Asia
    add("العربية", "arabic", art = ArabicArt)
    add("فارسی", "persian", "farsi", art = PersianArt)
    add("עברית", "hebrew", art = HebrewArt)
    add("中文", "chinese", "mandarin", "cantonese", art = ChineseArt)
    add("日本語", "japanese", art = JapaneseArt)
    add("한국어", "korean", art = KoreanArt)
    add("ไทย", "thai", art = ThaiArt)
    add("Tiếng Việt", "vietnamese", art = VietnameseArt)
    // Europe
    add("English", "english", art = EnglishArt)
    add("Русский", "russian", art = RussianArt)
    add("Українська", "ukrainian", art = UkrainianArt)
    add("Ελληνικά", "greek", art = GreekArt)
    add("Türkçe", "turkish", art = TurkishArt)
    add("Français", "french", art = FrenchArt)
    add("Español", "spanish", art = SpanishArt)
    add("Deutsch", "german", art = GermanArt)
    add("Italiano", "italian", art = ItalianArt)
    add("Português", "portuguese", art = PortugueseArt)
    add("Polski", "polish", art = PolishArt)
    add("Nederlands", "dutch", art = DutchArt)
    add("Română", "romanian", art = RomanianArt)
}

/** The first language named among [words] (lowercase), if any. */
internal fun languageIn(words: List<String>): Language? = words.firstNotNullOfOrNull { Languages[it] }
