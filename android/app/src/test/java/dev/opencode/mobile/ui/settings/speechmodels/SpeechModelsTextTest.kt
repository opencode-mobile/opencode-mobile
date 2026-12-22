package dev.opencode.mobile.ui.settings.speechmodels

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

class SpeechModelsTextTest {
    @Test
    fun aLanguageNameIsLowerCaseInsideAFrenchSentenceAndCapitalisedOnItsOwn() {
        assertEquals("anglais", languageName("en", Locale.FRENCH, capitalized = false))
        assertEquals("Anglais", languageName("en", Locale.FRENCH))
    }

    @Test
    fun aLineKeepsTheNameLowerCaseInsideAndCapitalisesItsStart() {
        val inside = languageName("en", Locale.FRENCH, capitalized = false)
        assertEquals("Dictée en anglais", startOfLine("Dictée en %s".format(inside), Locale.FRENCH))

        val first = languageName("en", Locale.ITALIAN, capitalized = false)
        assertEquals("Inglese non supportato", startOfLine("%s non supportato".format(first), Locale.ITALIAN))
    }

    @Test
    fun englishNamesAreCapitalisedEitherWay() {
        assertEquals("English", languageName("en", Locale.ENGLISH, capitalized = false))
        assertEquals("No English model for Android yet", startOfLine("No %s model for Android yet".format("English"), Locale.ENGLISH))
    }

    @Test
    fun anUnknownCodeFallsBackToTheCode() {
        assertEquals("Qaa", languageName("qaa", Locale.ENGLISH))
    }
}
