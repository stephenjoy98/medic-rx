package io.github.stephenjoy98.medicrx

import io.github.stephenjoy98.medicrx.localization.DateFormat
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.util.Locale

class DateFormatTest {
    private fun all(d: LocalDate) = DateFormat.entries.map { it.show(d, Locale.CANADA) }

    @Test fun `each format`() = assertEquals(
        listOf("2028-01-31", "31 January, 2028", "2028, January 31", "Jan 31, 2028", "31 Jan, 2028", "2028, Jan 31"), all(LocalDate.of(2028, 1, 31)),
    )

    @Test fun `a zero before a single digit only beside a short month`() = assertEquals(
        listOf("2027-09-05", "5 September, 2027", "2027, September 5", "Sep 05, 2027", "05 Sep, 2027", "2027, Sep 05"), all(LocalDate.of(2027, 9, 5)),
    )

    @Test fun `June and July aren't cut short`() {
        assertEquals("June 05, 2027", DateFormat.MON_DAY_YEAR.show(LocalDate.of(2027, 6, 5), Locale.US))
        assertEquals("31 July, 2027", DateFormat.DAY_MON_YEAR.show(LocalDate.of(2027, 7, 31), Locale.UK))
    }

    @Test fun `digits stay the same in every language`() =
        assertEquals("2028-01-31", DateFormat.ISO.show(LocalDate.of(2028, 1, 31), Locale.forLanguageTag("ar-EG")))
}
