package com.pocketreo.app.core

import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat

/** The app's languages. [native] is how speakers write the language's name; it is shown untranslated in the picker. */
enum class Lang(val tag: String, val native: String, val english: String) {
    English("en", "English", "English"),
    Hindi("hi", "हिन्दी", "Hindi"),
    Bengali("bn", "বাংলা", "Bengali"),
    Telugu("te", "తెలుగు", "Telugu"),
    Marathi("mr", "मराठी", "Marathi"),
    Tamil("ta", "தமிழ்", "Tamil"),
    Urdu("ur", "اردو", "Urdu"),
    Gujarati("gu", "ગુજરાતી", "Gujarati"),
    Kannada("kn", "ಕನ್ನಡ", "Kannada"),
    Malayalam("ml", "മലയാളം", "Malayalam"),
    Punjabi("pa", "ਪੰਜਾਬੀ", "Punjabi");

    companion object {
        /** null = follow the phone's language. */
        fun current(): Lang? = AppCompatDelegate.getApplicationLocales().takeIf { !it.isEmpty }?.get(0)?.language
            ?.let { l -> entries.firstOrNull { it.tag == l } }
        fun set(l: Lang?) = AppCompatDelegate.setApplicationLocales(if (l == null) LocaleListCompat.getEmptyLocaleList() else LocaleListCompat.forLanguageTags(l.tag))
    }
}
