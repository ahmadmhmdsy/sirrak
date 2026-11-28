package app.sirrak.downloads

import app.sirrak.core.design.SirrakFormat
import java.math.RoundingMode
import java.text.NumberFormat
import java.util.Locale

/**
 * M3a 3.4: the pure arithmetic and formatting behind a running download's speed and ETA.
 *
 * No Android type and no string resource is used here. The localized unit words and ETA templates come
 * from the caller (the Library row/chip pass Compose resources, the foreground notification passes its
 * service resources), which is what lets the same numbers render in Arabic and English and lets the JVM
 * tests pin the arithmetic without a Context. Every number goes through [SirrakFormat] so the app's
 * Latin-digit policy holds in both languages; a value that cannot be measured honestly is `null`,
 * never a zero that would read as "0 s left".
 */
object DownloadEta {

    /** One minute in seconds; also the point where the ETA switches from seconds to minutes. */
    const val SECONDS_PER_MINUTE = 60L

    /** The scale a speed is printed in; the caller supplies the localized unit word for each one. */
    enum class SpeedUnit { MEGABYTES, KILOBYTES, BYTES }

    /** A compact number ("2.4", "950", "320") plus the scale it is printed in. */
    data class Speed(val value: String, val unit: SpeedUnit)

    enum class DurationUnit { SECONDS, MINUTES }

    /** A compact ETA ("45" s, "3" min), already rounded up so a promise is never early. */
    data class Duration(val amount: Long, val unit: DurationUnit)

    /**
     * The localized words this formatter needs, owned by the caller so the formatter stays resource-free.
     * [seconds] and [minutes] are templates with one `%1$s` placeholder for the already-formatted
     * number ("~%1$s s" / "~%1$s د").
     */
    data class Units(
        val megabytePerSecond: String,
        val kilobytePerSecond: String,
        val bytePerSecond: String,
        val seconds: String,
        val minutes: String,
    )

    /**
     * A measured speed, or null when there is no measurement ([bytesPerSecond] <= 0). MB/s keeps one
     * decimal ("2.4"), kB/s and B/s are whole numbers: the precision shown is the precision measured.
     */
    fun speed(bytesPerSecond: Long, locale: Locale = Locale.getDefault()): Speed? {
        if (bytesPerSecond <= 0L) return null
        return when {
            bytesPerSecond >= 1_000_000L ->
                Speed(decimal(bytesPerSecond / 1_000_000.0, 1, locale), SpeedUnit.MEGABYTES)
            bytesPerSecond >= 1_000L ->
                Speed(decimal(bytesPerSecond / 1_000.0, 0, locale), SpeedUnit.KILOBYTES)
            else -> Speed(SirrakFormat.count(bytesPerSecond, locale), SpeedUnit.BYTES)
        }
    }

    /**
     * Whole seconds until the transfer finishes, rounded up, or null when it cannot be known: no
     * measured speed, no total size, or nothing left to fetch. Never a guessed zero.
     */
    fun secondsRemaining(bytesDownloaded: Long, totalBytes: Long, bytesPerSecond: Long): Long? {
        if (bytesPerSecond <= 0L || totalBytes <= 0L || bytesDownloaded < 0L) return null
        val remaining = totalBytes - bytesDownloaded
        if (remaining <= 0L) return null
        return (remaining + bytesPerSecond - 1L) / bytesPerSecond
    }

    /** Seconds become minutes only at a whole minute, rounded up (61 s is "~2 min", never "~1"). */
    fun duration(seconds: Long?): Duration? {
        if (seconds == null || seconds <= 0L) return null
        return if (seconds < SECONDS_PER_MINUTE) {
            Duration(seconds, DurationUnit.SECONDS)
        } else {
            Duration(
                (seconds + SECONDS_PER_MINUTE - 1L) / SECONDS_PER_MINUTE,
                DurationUnit.MINUTES,
            )
        }
    }

    /** The ETA in display form, or null when it cannot be known. */
    fun eta(bytesDownloaded: Long, totalBytes: Long, bytesPerSecond: Long): Duration? =
        duration(secondsRemaining(bytesDownloaded, totalBytes, bytesPerSecond))

    /**
     * The one compact line the Downloads row, the header chip and the foreground notification share:
     * "2.4 MB/s · ~3 min" (Arabic: "2٫4 م.ب/ث · ~3 د" — Latin digits, the locale's decimal mark). Null
     * when the speed or the remaining time cannot be measured; the caller then shows only the bytes it
     * already has, never a fake ETA.
     */
    fun line(
        bytesDownloaded: Long,
        totalBytes: Long,
        bytesPerSecond: Long,
        units: Units,
        locale: Locale = Locale.getDefault(),
    ): String? {
        val speed = speed(bytesPerSecond, locale) ?: return null
        val eta = eta(bytesDownloaded, totalBytes, bytesPerSecond) ?: return null
        val speedText = speed.value + " " + when (speed.unit) {
            SpeedUnit.MEGABYTES -> units.megabytePerSecond
            SpeedUnit.KILOBYTES -> units.kilobytePerSecond
            SpeedUnit.BYTES -> units.bytePerSecond
        }
        val etaText = when (eta.unit) {
            DurationUnit.SECONDS -> template(units.seconds, SirrakFormat.count(eta.amount, locale))
            DurationUnit.MINUTES -> template(units.minutes, SirrakFormat.count(eta.amount, locale))
        }
        return speedText + " · " + etaText
    }

    /**
     * The queue percent for the row, chip and notification: the same truncated value as
     * [app.sirrak.core.models.DownloadProgress.percent] (never rounded up, so a running transfer can
     * never read 100% before it is done) with the ASCII percent sign and ASCII digits in every locale.
     */
    fun percent(fraction: Float, locale: Locale = Locale.getDefault()): String {
        val points = (fraction.coerceIn(0f, 1f) * 100f).toInt().toLong()
        return SirrakFormat.count(points, locale) + "%"
    }

    private fun template(template: String, value: String): String =
        template.replace("%1\$s", value)

    /** Locale decimal mark, ASCII digits (SirrakFormat policy); formatter-style half-up rounding. */
    private fun decimal(value: Double, decimals: Int, locale: Locale): String {
        val format = NumberFormat.getNumberInstance(locale)
        format.isGroupingUsed = false
        format.minimumFractionDigits = decimals
        format.maximumFractionDigits = decimals
        format.roundingMode = RoundingMode.HALF_UP
        return SirrakFormat.latinDigits(format.format(value))
    }
}
