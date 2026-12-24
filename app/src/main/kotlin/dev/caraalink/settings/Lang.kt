package dev.caraalink.settings

import android.content.Context
import android.content.res.Configuration
import androidx.annotation.StringRes
import java.util.Locale

/** The app's own language choice; many phones have no Kurdish in their system settings. */
enum class Lang(val tag: String, val label: String) {
    ARABIC("ar", "العربية"), ENGLISH("en", "English"), KURDISH("ckb", "کوردی");

    companion object {
        /** Null follows the phone. */
        fun chosen(context: Context): Lang? = AppSettings.languageTag(context).let { tag -> values().firstOrNull { it.tag == tag } }

        /** The language on screen now. */
        fun current(context: Context): Lang = chosen(context)
            ?: values().firstOrNull { it.tag == context.resources.configuration.locales[0].language } ?: ENGLISH

        /** For attachBaseContext, and for any context that doesn't go through it. */
        fun wrap(base: Context): Context {
            val lang = chosen(base) ?: return base
            return base.createConfigurationContext(Configuration().apply { setLocale(Locale.forLanguageTag(lang.tag)) })
        }

        /** Car screens get a fresh display context from Android, which drops the choice. */
        fun text(context: Context, @StringRes id: Int): String = wrap(context).getString(id)
    }
}
