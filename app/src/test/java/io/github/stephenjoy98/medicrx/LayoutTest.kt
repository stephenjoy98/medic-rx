package io.github.stephenjoy98.medicrx

import io.github.stephenjoy98.medicrx.scan.LabelText
import io.github.stephenjoy98.medicrx.scan.Layout
import io.github.stephenjoy98.medicrx.scan.Print
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

/** Print that belongs together but is read as separate lines. Places are left, top, right, bottom. */
class LayoutTest {
    private val today = LocalDate.of(2026, 12, 28)
    private fun read(vararg p: Print) = LabelText.read(Layout.text(p.toList()), today)

    private val lot = Print("LOT:", 226, 535, 285, 560)
    private val exp = Print("EXP:", 226, 605, 284, 630)
    private val number = Print("497090", 368, 530, 620, 565)
    private val date = Print("2028-JA", 370, 568, 647, 607)

    /** The user's Sleep-Eze box, 2026-12-28: the stamped lines sit higher than their words. */
    @Test fun stampedBesideTheirWords() {
        for (l in listOf(read(lot, exp, number, date), read(number, date, lot, exp), read(date, exp, number, lot), read(Print("LOT: 497090", 226, 530, 620, 565), date, exp))) {
            assertEquals(LocalDate.of(2028, 1, 31), l.expiry)
            assertEquals("2028-JA", l.expiryText)
            assertEquals("497090", l.lot)
        }
    }

    @Test fun oneMissedIsNotGuessed() {
        // Which word the one value belongs to can't be told.
        assertNull(read(lot, exp, date).expiry)
        assertNull(read(lot, exp, date).lot)
        assertNull(read(lot, exp, number).expiry)
        assertNull(read(exp, number).expiry)
        // The word for expiry wasn't read.
        assertNull(read(lot, number, date).expiry)
        assertNull(read(lot, date).lot)
        assertNull(read(lot, exp).expiry)
    }

    @Test fun madeOnIsNotExpiry() {
        val mfg = Print("MFG:", 226, 535, 285, 560)
        val made = Print("2025-JA", 370, 530, 647, 565)
        // In the order they're read, the date after "EXP:" is when it was made.
        assertEquals(LocalDate.of(2028, 1, 31), read(mfg, exp, made, date).expiry)
        assertNull(read(mfg, exp, made).expiry)
        assertNull(read(mfg, made).expiry)
    }

    /** A bottle with "LOT" and "EXP" in one corner and what's printed later in another: a question, never taken. */
    @Test fun awayFromTheirWords() {
        val a = Print("LOT", 620, 380, 690, 415)
        val b = Print("EXP", 860, 374, 930, 409)
        val on = Print("09/2027", 210, 150, 560, 200)
        val no = Print("5263181940", 170, 225, 650, 275)
        val l = read(a, b, on, no)
        assertNull(l.expiry)
        assertEquals(LocalDate.of(2027, 9, 30) to "09/2027", l.maybe)
        assertEquals("5263181940", l.lot)
        assertEquals("09/2027", read(a, b, on.copy(text = "0 9 / 2 0 2 7"), no).maybe?.second)
        // Two dates, a word for when it was made, no word for expiry, or one that has its value.
        assertNull(read(a, b, on, Print("09/2025", 210, 80, 560, 130)).maybe)
        assertNull(read(a, b, on, no, Print("MFG", 400, 374, 470, 409)).maybe)
        assertNull(read(a, on, no).maybe)
        assertNull(read(lot, exp, number, date, Print("09/2027", 210, 50, 560, 100)).maybe)
        // Two numbers near the date: which one is the lot can't be told.
        assertNull(read(a, b, on, no, Print("778812", 210, 90, 560, 140)).lot)
    }

    @Test fun underTheirWords() {
        val a = Print("LOT", 100, 100, 160, 130)
        val b = Print("EXP", 400, 100, 460, 130)
        val l = read(a, b, Print("K23A17", 100, 140, 230, 170), Print("2028 SE", 400, 140, 520, 170))
        assertEquals(LocalDate.of(2028, 9, 30), l.expiry)
        assertEquals("K23A17", l.lot)
        assertEquals(LocalDate.of(2028, 9, 30), read(Print("EXP", 100, 100, 160, 130), Print("2028 SE", 100, 140, 230, 170)).expiry)
    }

    @Test fun oneLineStaysAsItIs() {
        val l = read(Print("LOT: K23A17", 70, 100, 400, 150), Print("EXP: 2028 SE", 70, 170, 400, 220), Print("80 TABLETS", 70, 20, 400, 70))
        assertEquals(LocalDate.of(2028, 9, 30), l.expiry)
        assertEquals("K23A17", l.lot)
        assertEquals(80.0 to "tablets", l.size)
    }

    @Test fun bigNumberWithItsWords() {
        val n = Print("20", 168, 597, 268, 668)
        val words = Print("coated caplets / comprimés enrobés", 282, 596, 727, 624)
        val sealed = Print("safety sealed / indicateur d'effraction", 282, 637, 737, 664)
        assertEquals(20.0 to "tablets", read(n, words, sealed).size)
        assertEquals(20.0 to "tablets", read(sealed, words, n).size)
        assertEquals(20.0 to "tablets", read(n, Print("CAPLETS", 150, 675, 300, 700)).size)
        // How strong they are, a dose, and words somewhere else.
        assertNull(read(Print("50", 168, 597, 268, 668), Print("mg", 275, 640, 310, 668), Print("tablets", 168, 680, 290, 705)).size)
        assertNull(read(Print("2", 168, 597, 200, 668), words).size)
        assertNull(read(n, Print("caplets", 168, 900, 290, 930)).size)
        assertNull(read(n, sealed).size)
    }
}
