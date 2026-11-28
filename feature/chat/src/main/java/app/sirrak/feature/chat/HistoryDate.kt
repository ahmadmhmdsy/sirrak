package app.sirrak.feature.chat

import app.sirrak.core.design.SirrakFormat
import java.util.Locale

/**
 * C3-O1.3: the date on a library row. The row says when the conversation last changed, never when it
 * was created. C5-O1: the date is the platform's locale-aware MEDIUM style in the reader's locale
 * (localised month wording and field order kept), with ASCII digits through [SirrakFormat] — the app
 * does not show Arabic-Indic digits anywhere.
 */
internal fun historyDate(epochMs: Long, locale: Locale = Locale.getDefault()): String =
    SirrakFormat.mediumDate(epochMs, locale)
