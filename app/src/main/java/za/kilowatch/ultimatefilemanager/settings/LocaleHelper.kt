package za.kilowatch.ultimatefilemanager.settings

import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import android.os.LocaleList
import androidx.core.os.ConfigurationCompat
import java.util.Locale

/**
 * Helper to manage and apply the app-wide locale (language) preference.
 */
object LocaleHelper {

    private const val PREFS = "ufm_prefs"
    private const val KEY_LOCALE = "app_locale"

    const val LOCALE_EN = "en"
    const val LOCALE_DE = "de"
    const val LOCALE_JA = "ja"
    const val LOCALE_AR = "ar"
    const val LOCALE_ES = "es"
    const val LOCALE_FR = "fr"
    const val LOCALE_HI = "hi"
    const val LOCALE_ID = "id"
    const val LOCALE_KO = "ko"
    const val LOCALE_PT = "pt"
    const val LOCALE_RU = "ru"
    const val LOCALE_TR = "tr"
    const val LOCALE_UK = "uk"
    const val LOCALE_IT = "it"
    const val LOCALE_NL = "nl"
    const val LOCALE_ZH = "zh"
    const val LOCALE_SV = "sv"
    const val LOCALE_PL = "pl"
    const val LOCALE_DEFAULT = "system"

    /**
     * Set to true when the language changes.
     * Activities check this in onResume and call recreate() if needed.
     */
    var restartPending: Boolean = false

    /**
     * In-memory cache for the saved locale code.
     * Populated on the first [getSavedLocale] call; invalidated on every [save].
     * This prevents [getSharedPreferences] from being called on the main thread
     * in the [android.app.Application.ActivityLifecycleCallbacks] hot path,
     * which caused lock contention with Firebase's background SharedPreferences
     * access and resulted in main-thread ANRs.
     */
    @Volatile private var cachedLocale: String? = null

    fun getSavedLocale(context: Context): String {
        cachedLocale?.let { return it }
        val value = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_LOCALE, LOCALE_DEFAULT) ?: LOCALE_DEFAULT
        cachedLocale = value
        return value
    }

    fun save(context: Context, localeCode: String) {
        cachedLocale = localeCode   // update cache synchronously before the write
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LOCALE, localeCode)
            .apply()
    }

    /**
     * Resolves a single BCP-47 / POSIX language tag to the default app language:
     * any Chinese variant (`zh`, `zh-CN`, `zh-TW`, `zh-HK`, `zh-Hans`, `zh-Hant`, etc.)
     * maps to Simplified Chinese ([LOCALE_ZH]); English and every other language map to [LOCALE_EN].
     * Pure helper safe for plain JVM unit tests.
     */
    fun resolvePrimaryLanguageFromTag(rawTag: String?): String {
        if (rawTag.isNullOrBlank()) return LOCALE_EN
        val primary = rawTag.trim().replace('_', '-').lowercase(Locale.ROOT).substringBefore('-')
        return if (primary == LOCALE_ZH) LOCALE_ZH else LOCALE_EN
    }

    /**
     * Normalizes a locale/language code to its lowercase primary subtag,
     * fixing Java's legacy ISO code for Indonesian (`in` -> `id`).
     */
    fun normalizeLanguageCode(code: String?): String {
        if (code.isNullOrBlank()) return LOCALE_EN
        val primary = code.trim().replace('_', '-').lowercase(Locale.ROOT).substringBefore('-')
        return if (primary == "in") LOCALE_ID else primary
    }

    /**
     * Reads ONLY index 0 of the system locale list (never scanning secondary fallback locales)
     * and maps it to [LOCALE_ZH] or [LOCALE_EN].
     */
    fun resolveSystemPrimaryLanguage(): String {
        val primaryLocale = try {
            ConfigurationCompat.getLocales(Resources.getSystem().configuration)[0]
                ?: Locale.getDefault()
        } catch (_: Exception) {
            Locale.getDefault()
        }
        val tag = primaryLocale?.toLanguageTag()?.takeIf { it.isNotBlank() && it != "und" }
            ?: primaryLocale?.language
        return resolvePrimaryLanguageFromTag(tag)
    }

    /**
     * Returns the effective language code currently active for [context]:
     * follows only the system's first preferred locale when saved preference is [LOCALE_DEFAULT],
     * or honors the user's explicit in-app selection otherwise.
     */
    fun resolveEffectiveLanguage(context: Context): String {
        val saved = getSavedLocale(context)
        return if (saved == LOCALE_DEFAULT) {
            resolveSystemPrimaryLanguage()
        } else {
            normalizeLanguageCode(saved)
        }
    }

    /** Converts a resolved language code into a concrete [Locale]. */
    fun resolveLocale(languageCode: String): Locale {
        val normalized = normalizeLanguageCode(languageCode)
        return if (normalized == LOCALE_ZH) {
            Locale.SIMPLIFIED_CHINESE
        } else {
            // forLanguageTag treats the code as BCP-47, so "id" stays "id" and correctly
            // resolves to the values-id resource folder instead of legacy Java "in".
            Locale.forLanguageTag(normalized)
        }
    }

    /** Returns the normalized primary language currently applied to [context]'s configuration. */
    fun getContextLanguage(context: Context): String {
        val locale = ConfigurationCompat.getLocales(context.resources.configuration)[0]
        return normalizeLanguageCode(locale?.language)
    }

    /**
     * Returns a new [Context] with the effective [Locale] explicitly applied as a single-entry
     * [LocaleList], preventing Android from scanning secondary system locales (e.g. falling
     * through `[en-US, zh-CN]` to `values-zh`).
     * Pass the result to [super.attachBaseContext].
     */
    fun applyTo(context: Context): Context {
        val effectiveLang = resolveEffectiveLanguage(context)
        val locale = resolveLocale(effectiveLang)

        val config = Configuration(context.resources.configuration)
        config.setLocale(locale)
        config.setLocales(LocaleList(locale))

        return context.createConfigurationContext(config)
    }

    /**
     * Convenience to wrap the context for both Font Size and Locale.
     */
    fun wrap(context: Context): Context {
        return applyTo(FontSizeHelper.applyTo(context))
    }
}
