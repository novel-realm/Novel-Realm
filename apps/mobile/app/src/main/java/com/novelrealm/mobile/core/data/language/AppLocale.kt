package com.novelrealm.mobile.core.data.language

import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import android.os.Build
import android.os.LocaleList
import androidx.core.content.edit
import java.util.Locale

private const val LANGUAGE_PREFERENCES = "app-language"
private const val LANGUAGE_KEY = "tag"

/**
 * The language of the app, chosen in the app as in Mihon, or the system's. Android 13 and later keep the choice
 * themselves (`LocaleManager`), recreate the activity and apply it to the whole process; below, the app keeps it and
 * wraps the contexts it creates. The app has no AppCompat, whose `setApplicationLocales` does the same.
 */
object AppLocale {

    /** The languages of `res/xml/locales_config.xml`, in the same order. */
    val SUPPORTED: List<String> = listOf("en", "fr")

    /** The member's choice, or null for the system's language. */
    fun chosen(context: Context): String? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.getSystemService(LocaleManager::class.java).applicationLocales.takeUnless { it.isEmpty }
                ?.get(0)?.toLanguageTag()
        } else {
            context.getSharedPreferences(LANGUAGE_PREFERENCES, Context.MODE_PRIVATE).getString(LANGUAGE_KEY, null)
        }

    /**
     * Keeps [tag], or the system's language when null. Android 13 and later recreate the activity on their own; below,
     * the caller recreates it.
     */
    fun choose(context: Context, tag: String?) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.getSystemService(LocaleManager::class.java).applicationLocales =
                tag?.let(LocaleList::forLanguageTags) ?: LocaleList.getEmptyLocaleList()
        } else {
            context.getSharedPreferences(LANGUAGE_PREFERENCES, Context.MODE_PRIVATE)
                .edit { putString(LANGUAGE_KEY, tag) }
        }
    }

    /**
     * Android can load the English fallback strings but still choose quantities with the phone's plural rules.
     * Give the activity, notifications and workers the language of the strings in that case too.
     */
    fun wrap(base: Context): Context {
        applyDefault(base)

        val chosen = forced(base)
        val locales = base.resources.configuration.locales

        if (chosen == null && locales[0].language in SUPPORTED) return base

        val tag = chosen ?: supportedLanguage(locales.toLanguageTags())
        val configuration = Configuration().apply { setLocale(Locale.forLanguageTag(tag)) }

        return base.createConfigurationContext(configuration)
    }

    /**
     * The default locale of the process in the app's language, which formatters and the `Accept-Language` of the API
     * read, from the start of the process and before any activity. Below Android 13 the process keeps the default it
     * was last given, so going back to the system's language sets the system's locale again; Android 13 and later
     * keep it in step with the app's language themselves.
     */
    fun applyDefault(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) return

        val chosen = forced(context)?.let(Locale::forLanguageTag)

        Locale.setDefault(chosen ?: Resources.getSystem().configuration.locales[0])
    }

    private fun forced(context: Context): String? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) null else chosen(context)
}

/** This context in the app's language: see [AppLocale.wrap]. */
fun Context.localized(): Context = AppLocale.wrap(this)
