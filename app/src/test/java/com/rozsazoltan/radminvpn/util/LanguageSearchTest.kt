package com.rozsazoltan.radminvpn.util

import com.rozsazoltan.radminvpn.model.AppSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LanguageSearchTest {
    @Test fun emptyQueryMatchesEveryLanguage() {
        assertTrue(languageMatches("hu", "Magyar", ""))
        assertTrue(languageMatches("sr", "Српски", "   "))
    }

    @Test fun findsHungarianByEnglishAndNativeNames() {
        assertTrue(languageMatches("hu", "Magyar", "hungarian"))
        assertTrue(languageMatches("hu", "Magyar", "magyar"))
        assertTrue(languageMatches("hu", "Magyar", "HUNGARIAN"))
    }

    @Test fun matchesEnglishNamesAndNativeNamesWithoutDiacritics() {
        assertTrue(languageMatches("ro", "Română", "romanian"))
        assertTrue(languageMatches("ro", "Română", "romana"))
        assertTrue(languageMatches("de", "Deutsch", "german"))
        assertTrue(languageMatches("pl", "Polski", "polish"))
        assertTrue(languageMatches("zh", "简体中文", "chinese"))
        assertTrue(languageMatches("sr", "Српски", "serbian"))
        assertTrue(languageMatches("sr", "Српски", "srpski"))
        assertTrue(languageMatches("es", "Español", "spanish"))
        assertTrue(languageMatches("es", "Español", "espanol"))
        assertTrue(languageMatches("es", "Español", "castellano"))
        assertTrue(languageMatches("fr", "Français", "french"))
        assertTrue(languageMatches("fr", "Français", "francais"))
        assertTrue(languageMatches("it", "Italiano", "italian"))
        assertTrue(languageMatches("it", "Italiano", "italiano"))
        assertTrue(languageMatches("ja", "日本語", "japanese"))
        assertTrue(languageMatches("ja", "日本語", "nihongo"))
        assertTrue(languageMatches("ko", "한국어", "korean"))
        assertTrue(languageMatches("ko", "한국어", "hangul"))
    }

    @Test fun languageOrderPutsEnglishAndGermanFirst() {
        assertEquals(
            listOf("system", "en", "de", "fr", "hu", "it", "ja", "ko", "pl", "pt", "ro", "ru", "sr", "es", "vi", "zh"),
            AppSettings.LANGUAGES,
        )
    }

    @Test fun acceptsMultipleTermsAndRejectsUnknownQueries() {
        assertTrue(languageMatches("zh", "简体中文", "simplified chinese"))
        assertFalse(languageMatches("hu", "Magyar", "polish"))
        assertFalse(languageMatches("hu", "Magyar", "zzz"))
    }
}
