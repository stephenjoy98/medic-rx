package io.github.stephenjoy98.medicrx

import io.github.stephenjoy98.medicrx.ui.blanksBefore
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.DayOfWeek
import java.time.YearMonth

class ExpiryTest {
    @Test
    fun startsTheMonthOnTheRightDay() {
        val sep = YearMonth.of(2028, 9) // The 1st is a Friday.
        assertEquals(5, blanksBefore(sep, DayOfWeek.SUNDAY))
        assertEquals(4, blanksBefore(sep, DayOfWeek.MONDAY))
        assertEquals(0, blanksBefore(sep, DayOfWeek.FRIDAY))
    }
}
