package io.github.stephenjoy98.medicrx

import io.github.stephenjoy98.medicrx.scan.Line
import io.github.stephenjoy98.medicrx.scan.LotVote
import io.github.stephenjoy98.medicrx.scan.StampRows
import io.github.stephenjoy98.medicrx.scan.StampRows.Read
import io.github.stephenjoy98.medicrx.scan.StampRows.Word
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** What counts of the rows that were read on a box. */
class StampRowsTest {
    private fun word(text: String, top: Float = 100f, left: Float = 50f) = Word(left, top, left + 100, top + 30, 0f, text)
    private fun read(text: String, sure: Float = 0.9f, whole: Boolean = true, at: Word? = null) = Read(Line(text, sure), whole, at == null, at)
    private val both = listOf(word("LOT:"), word("EXP:", 150f))

    @Test fun besideTheirWords() {
        val f = StampRows.found(listOf(read("497090"), read("2028-JA")), both)
        assertEquals("497090", f.lot); assertEquals(LocalDate.of(2028, 1, 31), f.date?.first); assertTrue(f.certain)
    }

    @Test fun notSureEnough() = assertEquals(StampRows.Found(), StampRows.found(listOf(read("497090", 0.59f), read("2028-JA", 0.5f)), both))

    @Test fun halfALot() = assertNull(StampRows.found(listOf(read("497090", whole = false)), both).lot)

    @Test fun twoLots() = assertNull(StampRows.found(listOf(read("497090"), read("K23A17", 0.7f)), both).lot)

    /** It can't be told which of two is the expiry date, nor whether one is the date it was made. */
    @Test fun twoDates() {
        assertNull(StampRows.found(listOf(read("2026-01"), read("2028-01", 0.7f)), both).date)
        assertNull(StampRows.found(listOf(read("2026-01")), both + word("MFG 2026-01", 200f)).date)
    }

    @Test fun withoutAWordForExpiry() {
        val f = StampRows.found(listOf(read("2028-JA")), both.take(1))
        assertEquals(LocalDate.of(2028, 1, 31), f.date?.first); assertFalse(f.certain)
    }

    @Test fun awayFromItsWord() {
        val date = word("09/2027", 300f); val lot = word("5263181940", 340f)
        val f = StampRows.found(listOf(read("09/2027", at = date), read("5263181940", at = lot), read("18002657323", at = word("1-800-265-7323", 600f))), both + date + lot)
        assertEquals("5263181940", f.lot); assertFalse(f.certain)
    }

    /** Any 8 figures look like a lot. */
    @Test fun aNumberSomewhereElse() {
        val din = word("DIN 02273357", 600f)
        assertNull(StampRows.found(listOf(read("02273357", at = din)), both + din).lot)
        assertNull(StampRows.found(listOf(read("02273357")), both, setOf("02273357")).lot)
        // Right below the date, but it says itself what it is.
        val date = word("09/2027", 300f); val below = word("DIN 99052758", 340f)
        assertNull(StampRows.found(listOf(read("09/2027", at = date), read("DIN99052758", at = below)), both + date + below).lot)
        assertNull(StampRows.found(listOf(read("2273357")), both, setOf("02273357")).lot)
    }

    @Test fun datesAndLots() {
        assertTrue(StampRows.isDate("2027-0C")); assertTrue(StampRows.isDate("07/2027")); assertFalse(StampRows.isDate("2027-13")); assertFalse(StampRows.isDate("2027"))
        assertTrue(StampRows.isLot("10523K")); assertFalse(StampRows.isLot("ABC12")); assertFalse(StampRows.isLot("2028-JA"))
    }

    @Test fun letterO() {
        assertEquals("OB1234", LotVote.withLetterO("0B1234", listOf("OB1234")))
        assertEquals("497090", LotVote.withLetterO("497090", listOf("497O9O", "4970SO")))
        assertEquals("497090", LotVote.withLetterO("497090", emptyList()))
    }
}
