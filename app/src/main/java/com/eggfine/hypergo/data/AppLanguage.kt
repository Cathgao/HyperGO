package com.eggfine.hypergo.data

import android.app.LocaleManager
import android.content.Context
import android.os.LocaleList
import java.util.Locale

/**
 * Interface languages offered in Settings. The platform stores the choice, so it is the same one
 * shown on the system's per-app language page.
 *
 * [autonym] is the language's own name and is never translated, so that everyone can find theirs.
 */
enum class AppLanguage(val tag: String?, val autonym: String?) {
    SYSTEM(null, null),
    CHINESE_SIMPLIFIED("zh-Hans", "简体中文"),
    ENGLISH("en", "English"),
    JAPANESE("ja", "日本語"),
    KOREAN("ko", "한국어"),
    GERMAN("de", "Deutsch"),
    FRENCH("fr", "Français"),
    ARABIC("ar", "العربية");

    fun applyTo(context: Context) {
        context.getSystemService(LocaleManager::class.java).applicationLocales =
            if (tag == null) LocaleList.getEmptyLocaleList() else LocaleList.forLanguageTags(tag)
    }

    companion object {
        /** The language of the real status bar, whatever language HyperGO itself is shown in. */
        fun systemLocale(context: Context): Locale =
            context.getSystemService(LocaleManager::class.java).systemLocales.get(0) ?: Locale.getDefault()

        fun current(context: Context): AppLanguage {
            val locales = context.getSystemService(LocaleManager::class.java).applicationLocales
            if (locales.isEmpty) return SYSTEM
            val language = locales[0].language
            return entries.firstOrNull { it.tag != null && Locale.forLanguageTag(it.tag).language == language }
                ?: SYSTEM
        }
    }
}
