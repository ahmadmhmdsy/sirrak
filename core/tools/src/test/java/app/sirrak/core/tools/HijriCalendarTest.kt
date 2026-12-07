package app.sirrak.core.tools

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class HijriCalendarTest {
    @Test
    fun convertsKnownTabularDates() {
        // Arithmetic (civil) tabular calendar; these anchors are computed from the same rule, not
        // from Umm al-Qura tables, so they test the implementation, not a sighting calendar.
        assertEquals(HijriCalendar.Date(2023, 7, 19), HijriCalendar.hijriToGregorian(1445, 1, 1))
        assertEquals(HijriCalendar.Date(2024, 7, 8), HijriCalendar.hijriToGregorian(1446, 1, 1))
        assertEquals(HijriCalendar.Date(2025, 6, 27), HijriCalendar.hijriToGregorian(1447, 1, 1))
        assertEquals(HijriCalendar.Date(2025, 3, 1), HijriCalendar.hijriToGregorian(1446, 9, 1))
        assertEquals(HijriCalendar.Date(1445, 1, 1), HijriCalendar.gregorianToHijri(2023, 7, 19))
    }

    @Test
    fun roundTripsEveryMonthAcrossTheSupportedRange() {
        for (year in HijriCalendar.MIN_HIJRI_YEAR..HijriCalendar.MAX_HIJRI_YEAR step 7) {
            for (month in 1..12) {
                val gregorian = HijriCalendar.hijriToGregorian(year, month, 1)
                assertEquals(
                    HijriCalendar.Date(year, month, 1),
                    HijriCalendar.gregorianToHijri(gregorian.year, gregorian.month, gregorian.day),
                )
            }
        }
    }

    @Test
    fun rejectsDaysThatDoNotExistAndOutOfRangeYears() {
        assertThrows(IllegalArgumentException::class.java) {
            HijriCalendar.hijriToGregorian(1445, 2, 30)
        }
        assertThrows(IllegalArgumentException::class.java) {
            HijriCalendar.hijriToGregorian(1445, 13, 1)
        }
        assertThrows(IllegalArgumentException::class.java) {
            HijriCalendar.gregorianToHijri(2023, 2, 30)
        }
        assertThrows(IllegalArgumentException::class.java) {
            HijriCalendar.hijriToGregorian(1339, 1, 1)
        }
        assertThrows(IllegalArgumentException::class.java) {
            HijriCalendar.hijriToGregorian(1501, 1, 1)
        }
        assertThrows(IllegalArgumentException::class.java) {
            HijriCalendar.gregorianToHijri(1920, 1, 1)
        }
    }

    @Test
    fun dateToolFormatsAsciiDates() {
        val request = ToolRequest.DateConversion(CalendarKind.GREGORIAN, "2023-07-19")
        assertEquals("1445-01-01", DateTool.execute(request))
        assertEquals(
            "1445-01-01",
            DateTool.execute(ToolRequest.DateConversion(CalendarKind.GREGORIAN, "٢٠٢٣-٠٧-١٩")),
        )
        assertEquals(
            "2023-07-19",
            DateTool.execute(ToolRequest.DateConversion(CalendarKind.HIJRI, "1445-01-01")),
        )
    }

    @Test
    fun dateToolRejectsMalformedInput() {
        assertThrows(IllegalArgumentException::class.java) {
            DateTool.execute(ToolRequest.DateConversion(CalendarKind.GREGORIAN, "19/07/2023"))
        }
        assertThrows(IllegalArgumentException::class.java) {
            DateTool.execute(ToolRequest.DateConversion(CalendarKind.GREGORIAN, "2023-13-01"))
        }
    }
}
