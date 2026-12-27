package org.mikud.app.util

import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import java.util.Locale

/**
 * In-app language selector for Mikud:
 *  - [LANG_AUTO]: follows system language (Hebrew for Hebrew or any non-English locale; English for English).
 *  - [LANG_HE]: forces Hebrew (RTL).
 *  - [LANG_EN]: forces English (LTR).
 *
 * Stored in device-protected (DE) storage so it is safely readable even during Direct Boot.
 */
object LocaleManager {
    private const val PREFS_NAME = "mikud_locale_prefs"
    private const val KEY_LANG = "app_lang"

    const val LANG_AUTO = "auto"
    const val LANG_HE = "he"
    const val LANG_EN = "en"

    private fun prefs(context: Context) = try {
        val storageCtx = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            context.createDeviceProtectedStorageContext()
        } else {
            context
        }
        storageCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    } catch (_: Throwable) {
        null
    }

    fun getSavedLanguage(context: Context): String =
        prefs(context)?.getString(KEY_LANG, LANG_AUTO) ?: LANG_AUTO

    fun setSavedLanguage(context: Context, lang: String) {
        val normalized = when (lang) {
            LANG_HE, "iw" -> LANG_HE
            LANG_EN -> LANG_EN
            else -> LANG_AUTO
        }
        prefs(context)?.edit()?.putString(KEY_LANG, normalized)?.commit()
        AppText.init(wrap(context.applicationContext ?: context))
    }

    /** Cycles or toggles between Hebrew and English based on the currently effective language. */
    fun isCurrentlyHebrew(context: Context): Boolean =
        effectiveLanguageCode(context) != LANG_EN

    fun setLanguageOverride(context: Context, lang: String) {
        setSavedLanguage(context, lang)
    }

    fun toggleHebrewEnglish(context: Context): String {
        val current = effectiveLanguageCode(context)
        val next = if (current == LANG_EN) LANG_HE else LANG_EN
        setSavedLanguage(context, next)
        return next
    }

    fun effectiveLanguageCode(context: Context): String {
        when (getSavedLanguage(context)) {
            LANG_HE -> return LANG_HE
            LANG_EN -> return LANG_EN
        }
        val sysLang = try {
            val cfg = context.resources.configuration
            val loc = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && !cfg.locales.isEmpty) {
                cfg.locales[0]
            } else {
                @Suppress("DEPRECATION")
                cfg.locale
            }
            loc?.language?.lowercase(Locale.ROOT) ?: ""
        } catch (_: Throwable) {
            Locale.getDefault().language.lowercase(Locale.ROOT)
        }
        return if (sysLang.startsWith("en")) LANG_EN else LANG_HE
    }

    fun wrap(base: Context): Context {
        val code = effectiveLanguageCode(base)
        val target = if (code == LANG_EN) Locale.ENGLISH else Locale("he", "IL")
        val config = Configuration(base.resources.configuration)
        Locale.setDefault(target)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            config.setLocales(LocaleList(target))
        } else {
            @Suppress("DEPRECATION")
            config.locale = target
        }
        config.setLayoutDirection(target)
        return base.createConfigurationContext(config)
    }
}
