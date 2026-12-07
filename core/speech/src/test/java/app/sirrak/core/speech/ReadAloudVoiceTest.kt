package app.sirrak.core.speech

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** docs/59 §4.4: the system-voice route must never use a network voice. */
class ReadAloudVoiceTest {

    @Test
    fun selectsAnOfflineArabicVoice() {
        val chosen = chooseOfflineArabicVoice(
            listOf(
                SystemVoice("en-US", needsNetwork = false),
                SystemVoice("ar-SA", needsNetwork = false),
            ),
        )
        assertEquals(SystemVoice("ar-SA", needsNetwork = false), chosen)
    }

    @Test
    fun matchesTheArabicLanguageTagNotOnlyTheExactTag() {
        val chosen = chooseOfflineArabicVoice(listOf(SystemVoice("ar", needsNetwork = false)))
        assertEquals("ar", chosen?.languageTag)
    }

    @Test
    fun refusesANetworkOnlyArabicVoice() {
        val voices = listOf(SystemVoice("ar-EG", needsNetwork = true))
        assertNull(chooseOfflineArabicVoice(voices))
        assertTrue(hasArabicVoice(voices))
    }

    @Test
    fun skipsANetworkArabicVoiceAndTakesAnOfflineOne() {
        val chosen = chooseOfflineArabicVoice(
            listOf(
                SystemVoice("ar-EG", needsNetwork = true),
                SystemVoice("ar-SA", needsNetwork = false),
            ),
        )
        assertEquals("ar-SA", chosen?.languageTag)
    }

    @Test
    fun returnsNullWhenNoVoiceIsArabic() {
        val voices = listOf(SystemVoice("en-US", needsNetwork = false), SystemVoice("fr-FR", needsNetwork = false))
        assertNull(chooseOfflineArabicVoice(voices))
        assertFalse(hasArabicVoice(voices))
    }

    @Test
    fun returnsNullForNoVoices() {
        assertNull(chooseOfflineArabicVoice(emptyList()))
        assertFalse(hasArabicVoice(emptyList()))
    }
}
