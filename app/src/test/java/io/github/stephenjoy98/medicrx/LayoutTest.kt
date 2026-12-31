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

    @Test fun readAnewALittleOffItsPlace() {
        val wrong = Print("49POSO", 372, 470, 640, 540)
        // Its middle is above the new reading, but the new reading's middle is within it.
        val anew = Print("497090", 370, 508, 647, 560)
        assertEquals(emptyList<Print>(), Layout.without(listOf(wrong), listOf(anew)))
        val above = Print("TABLETS", 372, 400, 640, 440)
        assertEquals(listOf(above), Layout.without(listOf(above), listOf(anew)))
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

    /** Pressed into the box with much room between the letters: the last one is often read as a line of its own. */
    @Test fun lastLetterApart() {
        val a = Print("LOT", 135, 740, 210, 770); val b = Print("EXP", 130, 820, 210, 850); val d = Print("2028-05", 290, 800, 680, 850)
        for (n in listOf(listOf(Print("10527", 290, 715, 540, 760), Print("K", 570, 705, 608, 745)), listOf(Print("10527 K", 290, 710, 608, 760)), listOf(Print("1 0 5 2 7 K", 290, 710, 608, 760)), listOf(Print("1052 7K", 290, 710, 608, 760)), listOf(Print("1052 7 K", 290, 710, 608, 760)))) {
            val l = read(a, b, d, *n.toTypedArray())
            assertEquals("10527K", l.lot); assertEquals("LOT 10527K", l.lotText)
            assertEquals(LocalDate.of(2028, 5, 31), l.expiry)
        }
        assertEquals("10527K", read(Print("LOT 10527 K", 135, 740, 610, 770)).lot)
        assertEquals("10527", read(Print("LOT 10527 KEEP DRY", 135, 740, 610, 770)).lot)
    }

    /** Boxes that name their tablets, in English and French. */
    @Test fun namedTablets() {
        val name = Print("120 FaciliT", 280, 620, 765, 705); val mg = Print("325 mg chacun", 290, 710, 705, 780)
        assertEquals(120.0 to "tablets", read(Print("comprimés", 483, 580, 730, 620), name, mg).size)
        assertEquals(120.0 to "tablets", read(Print("120 eZ TABS®", 255, 600, 740, 695), Print("325 mg each", 300, 695, 655, 760)).size)
        assertEquals(120.0 to "tablets", read(Print("120 eZTABS", 255, 600, 740, 695)).size)
        assertNull(read(Print("comprimés", 483, 580, 730, 620), Print("24 heures", 280, 620, 765, 705)).size)
        assertNull(read(Print("tablets", 483, 580, 730, 620), Print("325 mg", 280, 620, 765, 705)).size)
        assertNull(read(name, mg).size)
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

    /** A factory and an hourglass in place of words. The later date is a question, never taken. */
    @Test fun twoDatesWithoutWords() {
        val now = LocalDate.now()
        val made = Print("${now.minusMonths(6)}", 300, 200, 560, 235); val until = Print("${now.plusMonths(18)}", 300, 260, 560, 295)
        for (l in listOf(read(made, until), read(until, made), read(until.copy(text = "X ${until.text}"), made, Print("LOT", 100, 140, 160, 175), Print("AB1C0628", 300, 140, 560, 175)), read(Print("${until.text} ${made.text}", 100, 200, 700, 235)))) {
            assertNull(l.expiry)
            assertEquals(now.plusMonths(18) to until.text, l.maybe)
            assertTrue(l.later)
        }
        // One date, three, both to come, both past, far apart, another print, or a word for one of them.
        assertNull(read(until).maybe)
        assertNull(read(made, until, Print("${now.plusMonths(3)}", 300, 320, 560, 355)).maybe)
        assertNull(read(made.copy(text = "${now.plusDays(3)}"), until).maybe)
        assertNull(read(made, until.copy(text = "${now.minusDays(3)}")).maybe)
        assertNull(read(made, until.copy(top = 900, bottom = 935)).maybe)
        assertNull(read(made, until.copy(bottom = 330)).maybe)
        assertFalse(read(made, until, Print("EXP", 100, 700, 160, 735)).later)
    }

    @Test fun podsBesideTheirNumber() = assertEquals(10.0 to "pods", read(Print("10", 90, 330, 200, 460), Print("Omnipod® DASH® Pods", 220, 350, 700, 390)).size)
}
