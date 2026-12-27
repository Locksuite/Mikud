package org.mikud.app.util

import android.content.Context
import androidx.annotation.StringRes

/**
 * Access to localized strings from code that has no [Context] at hand (pure policy objects,
 * data classes). Resolves against the locale-wrapped application context (Hebrew or English).
 */
object AppText {
    @Volatile
    private var appContext: Context? = null

    fun init(context: Context) {
        val base = context.applicationContext ?: context
        appContext = try {
            LocaleManager.wrap(base)
        } catch (_: Throwable) {
            base
        }
    }

    fun get(@StringRes id: Int, vararg args: Any): String = try {
        val ctx = appContext
        when {
            ctx == null -> ""
            args.isEmpty() -> ctx.getString(id)
            else -> ctx.getString(id, *args)
        }
    } catch (_: Exception) {
        ""
    }
}
