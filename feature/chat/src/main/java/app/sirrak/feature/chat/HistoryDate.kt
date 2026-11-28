package app.sirrak.feature.chat

import java.text.DateFormat
import java.util.Date
import java.util.Locale

/**
 * C3-O1.3: the date on a library row. The row says when the conversation last changed, never when it
 * was created, and the format is the platform's locale-aware date in the one style the app already
 * uses for human timestamps (the privacy ledger's short date). Keeping it on the platform formatter
 * means a locale that writes Arabic-Indic digits is right for the system, not hand-rolled here;
 * C5-O1 replaces this with the shared number/date helper when that helper lands.
 */
internal fun historyDate(epochMs: Long, locale: Locale = Locale.getDefault()): String =
    DateFormat.getDateInstance(DateFormat.MEDIUM, locale).format(Date(epochMs))
