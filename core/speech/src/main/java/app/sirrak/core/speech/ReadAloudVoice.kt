package app.sirrak.core.speech

/**
 * One installed system speech voice, reduced to the facts the read-aloud route is allowed to decide
 * on. Android's `Voice` type is deliberately not named here, so the offline-only rule stays a plain
 * JVM unit test (docs/59 §4.4).
 */
data class SystemVoice(
    /** BCP-47 language tag of the voice, e.g. "ar" or "ar-SA". */
    val languageTag: String,
    /** Whether this voice needs a network connection to synthesize speech. */
    val needsNetwork: Boolean,
)

/**
 * docs/59 §4.4: Sirrak is offline-first, so system speech is used only from a voice installed on the
 * device. Of the installed voices, the first Arabic one that does not need a network connection is
 * chosen; when there is none the read-aloud action is unavailable (never a cloud voice, never a
 * silent fallback to one).
 */
fun chooseOfflineArabicVoice(voices: List<SystemVoice>): SystemVoice? =
    voices.firstOrNull { voice ->
        voice.languageTag.substringBefore('-').lowercase() == "ar" && !voice.needsNetwork
    }

/** Whether any installed voice speaks Arabic, so Settings can name the exact obstacle. */
fun hasArabicVoice(voices: List<SystemVoice>): Boolean =
    voices.any { it.languageTag.substringBefore('-').lowercase() == "ar" }
