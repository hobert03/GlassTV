package blbl.cat3399.aerial.ui

import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import java.util.Locale

/**
 * Pure configuration-context locale manager for Android TV ROMs.
 *
 * Uses [Context.createConfigurationContext] instead of `AppCompatDelegate.setApplicationLocales`
 * to guarantee consistent behavior on stripped-down Android TV / AOSP firmware.
 */
object LocaleHelper {
    const val LANG_ZH_HK = "zh-HK"
    const val LANG_ZH_TW = "zh-TW"
    const val LANG_ZH_CN = "zh-CN"
    const val LANG_EN = "en"
    const val DEFAULT_LANGUAGE = LANG_ZH_HK

    data class LanguageOption(
        val tag: String,
        val nativeLabel: String,
        val locale: Locale,
    )

    val supportedOptions: List<LanguageOption> = listOf(
        LanguageOption(LANG_ZH_HK, "繁體中文（香港）", Locale("zh", "HK")),
        LanguageOption(LANG_ZH_TW, "繁體中文（台灣）", Locale("zh", "TW")),
        LanguageOption(LANG_ZH_CN, "简体中文", Locale("zh", "CN")),
        LanguageOption(LANG_EN, "English", Locale.ENGLISH),
    )

    /**
     * Normalizes a persisted or external language tag into one of the 4 supported tags.
     * Always defaults to [LANG_ZH_HK] when blank or unrecognized (never falls back to zh-CN).
     */
    fun normalizeLanguageTag(raw: String?): String {
        val cleaned = raw?.trim()?.replace('_', '-')?.lowercase(Locale.US).orEmpty()
        if (cleaned.isEmpty()) return DEFAULT_LANGUAGE
        return when {
            cleaned == "zh-hk" || cleaned == "zh-hant-hk" || cleaned == "yue-hk" -> LANG_ZH_HK
            cleaned == "zh-tw" || cleaned == "zh-hant-tw" || cleaned == "zh-hant" -> LANG_ZH_TW
            cleaned == "zh-cn" || cleaned == "zh-hans" || cleaned == "zh-hans-cn" || cleaned == "zh-sg" -> LANG_ZH_CN
            cleaned == "en" || cleaned.startsWith("en-") -> LANG_EN
            else -> DEFAULT_LANGUAGE
        }
    }

    fun toLocale(tag: String?): Locale {
        val normalized = normalizeLanguageTag(tag)
        return supportedOptions.firstOrNull { it.tag == normalized }?.locale ?: Locale("zh", "HK")
    }

    fun displayLabel(tag: String?): String {
        val normalized = normalizeLanguageTag(tag)
        return supportedOptions.firstOrNull { it.tag == normalized }?.nativeLabel ?: "繁體中文（香港）"
    }

    /**
     * Reads the persisted app language (defaulting to [LANG_ZH_HK]) and returns a
     * configuration-wrapped [Context] for use in `Activity.attachBaseContext`.
     */
    fun wrap(base: Context): Context {
        val tag = readLanguageSafe(base)
        return wrapWithTag(base, tag)
    }

    fun wrapWithTag(base: Context, tag: String): Context {
        val locale = toLocale(tag)
        Locale.setDefault(locale)
        val config = Configuration(base.resources.configuration)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            val list = LocaleList(locale)
            LocaleList.setDefault(list)
            config.setLocales(list)
            config.setLocale(locale)
        } else {
            @Suppress("DEPRECATION")
            config.locale = locale
        }
        config.setLayoutDirection(locale)
        return base.createConfigurationContext(config)
    }

    private fun readLanguageSafe(context: Context): String {
        return runCatching {
            val prefs = context.getSharedPreferences(AerialPrefs.PREFS_FILE_NAME, Context.MODE_PRIVATE)
            normalizeLanguageTag(prefs.getString(AerialPrefs.KEY_APP_LANGUAGE, DEFAULT_LANGUAGE))
        }.getOrDefault(DEFAULT_LANGUAGE)
    }
}
