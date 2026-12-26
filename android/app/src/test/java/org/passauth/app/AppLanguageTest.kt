package org.passauth.app

import org.junit.Assert.assertEquals
import org.junit.Test

class AppLanguageTest {
    @Test
    fun usesSupportedSystemLanguageWhenNoSavedChoiceExists() {
        assertEquals("ru", AppLanguage.resolve(null, "ru-RU"))
        assertEquals("de", AppLanguage.resolve(null, "de-DE"))
        assertEquals("kk", AppLanguage.resolve(null, "kk-KZ"))
        assertEquals("en", AppLanguage.resolve(null, "en-GB"))
    }

    @Test
    fun fallsBackToEnglishForUnsupportedSystemLanguage() {
        assertEquals("en", AppLanguage.resolve(null, "fr-FR"))
        assertEquals("en", AppLanguage.resolve(null, "und"))
    }

    @Test
    fun savedChoiceOverridesTheSystemLanguage() {
        assertEquals("de", AppLanguage.resolve("de", "ru-RU"))
        assertEquals("kk", AppLanguage.resolve("kk", "en-US"))
    }

    @Test
    fun invalidSavedChoiceUsesSupportedSystemLanguageOrEnglish() {
        assertEquals("ru", AppLanguage.resolve("fr", "ru-RU"))
        assertEquals("en", AppLanguage.resolve("invalid", "fr-FR"))
    }
}
