package org.passauth.app

import android.content.Context
import android.content.res.Configuration
import java.util.Locale

internal object AppLanguage {
    private const val PREFERENCES = "passauth_preferences"
    private const val LANGUAGE_KEY = "interface_language"
    val supportedCodes = listOf("en", "ru", "de", "kk")

    fun resolve(savedCode: String?, systemLanguageTag: String): String {
        savedCode?.lowercase(Locale.ROOT)?.takeIf(supportedCodes::contains)?.let { return it }
        val systemCode = Locale.forLanguageTag(systemLanguageTag).language.lowercase(Locale.ROOT)
        return systemCode.takeIf(supportedCodes::contains) ?: "en"
    }

    fun wrap(context: Context): Context {
        val systemTag = context.resources.configuration.locales[0].toLanguageTag()
        val language = resolve(savedLanguage(context), systemTag)
        Locale.setDefault(Locale.forLanguageTag(language))
        return context.createConfigurationContext(configuration(context.resources.configuration, language))
    }

    fun savedLanguage(context: Context): String? =
        context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE).getString(LANGUAGE_KEY, null)

    fun saveLanguage(context: Context, languageCode: String) {
        require(languageCode in supportedCodes)
        context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
            .edit()
            .putString(LANGUAGE_KEY, languageCode)
            .apply()
    }

    fun applyTo(context: Context, languageCode: String) {
        val locale = Locale.forLanguageTag(languageCode)
        Locale.setDefault(locale)
        @Suppress("DEPRECATION")
        context.resources.updateConfiguration(
            configuration(context.resources.configuration, languageCode),
            context.resources.displayMetrics
        )
        val application = context.applicationContext
        @Suppress("DEPRECATION")
        application.resources.updateConfiguration(
            configuration(application.resources.configuration, languageCode),
            application.resources.displayMetrics
        )
    }

    private fun configuration(current: Configuration, languageCode: String): Configuration {
        val updated = Configuration(current)
        val locale = Locale.forLanguageTag(languageCode)
        updated.setLocale(locale)
        updated.setLayoutDirection(locale)
        return updated
    }
}
