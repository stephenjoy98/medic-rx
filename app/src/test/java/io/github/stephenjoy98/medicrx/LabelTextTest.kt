package io.github.stephenjoy98.medicrx

import io.github.stephenjoy98.medicrx.lookup.Titles
import io.github.stephenjoy98.medicrx.scan.LabelText
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

/** Reading print: what's sure is read, the rest is left alone. */
class LabelTextTest {
    private val today = LocalDate.of(2026, 12, 28)
    private fun expiry(s: String) = LabelText.read(s, today).expiry
    private fun day(y: Int, m: Int, d: Int) = LocalDate.of(y, m, d)

    @Test fun sureDates() {
        val sept = day(2028, 9, 30)
        for (s in listOf("EXP 2028 SE", "EXP: 2028/SE", "EXP 2028-09", "Exp. 09/2028", "EXP SEP 2028", "EXPIRY DATE: SEPT 2028", "EXP 2028SE30",
            "EXP 30 SEP 2028", "EXP SEP 30, 2028", "EXP 2028-09-30", "EXP 30/09/2028", "EXP 09/30/2028", "EXP 20280930", "EXP\n2028 SE", "LOT AB12 EXP 2028 SE",
            "EXP 2028 SE LOT AB12", "USE BY 2028-09-30")) assertEquals(s, sept, expiry(s))
        assertEquals(day(2028, 3, 15), expiry("EXP 2028 MR 15"))
        assertEquals(day(2028, 5, 31), expiry("EXP 2028 MA"))
        assertEquals(day(2028, 4, 4), expiry("EXP 04/04/2028"))
    }

    @Test fun neverGuesses() {
        for (s in listOf("EXP 03/04/2028", "EXP 09/28", "EXP 28 09", "EXP SEP 28", "2028 SE", "MFG 2028 SE", "EXP LOT 2028 SE", "EXP 2028", "EXP 2028-13", "EXP 31 FEB 2028",
            "EXPERT 2028 SE", "EXP 2028 SE\nEXP 2029 SE", "EXP 2098 SE", "EXP 2O28 SE", "BEST TAKEN 2028 SE", "")) assertNull(s, expiry(s))
    }

    @Test fun saysWhatWasPrinted() = assertEquals("2028 SE", LabelText.read("LOT: K23A EXP: 2028 SE", today).expiryText)

    @Test fun packageSize() {
        fun size(s: String) = LabelText.read(s, today).size
        for (s in listOf("80 TABLETS", "80 Film-Coated Tablets", "80 TABLETS / COMPRIMÉS", "PEPCID AC\n80 tablets\nEXP 2028 SE")) assertEquals(s, 80.0 to "tablets", size(s))
        for (s in listOf("350 mL", "350mL", "UPSET STOMACH\n350 ML\n350 mL")) assertEquals(s, 350.0 to "mL", size(s))
        assertEquals(30.0 to "g", size("30 g"))
        for (s in listOf("15 mL", "35.2 mg per mL", "TAKE 100 ML", "350 mL\n200 mL")) assertNull(s, size(s))
        assertEquals(100.0 to "needles", size("100 PEN NEEDLES"))
        for (s in listOf("20 MG TABLETS", "2 TABLETS", "TAKE 8 TABLETS", "4MM NEEDLES", "80 TABLETS\n40 TABLETS", "DO NOT TAKE MORE THAN 8 TABLETS", "80")) assertNull(s, size(s))
    }

    @Test fun lotHoweverItsPrinted() {
        fun lot(s: String) = LabelText.read(s, today).let { it.lot to it.lotText }
        assertEquals("7K2041" to "(L) 7K2041", lot("(L) 7K2041"))
        assertEquals("7K2041" to "(L)7K2041", lot("EXP 2028 SE (l)7k2041"))
        assertEquals("7K2041" to "L: 7K2041", lot("L: 7K2041"))
        assertEquals("7K2041" to "L 7K2041", lot("L 7K2041"))
        assertEquals("7K2041" to "BATCH NO. 7K2041", lot("Batch No. 7K2041"))
        assertEquals("7K2041" to "LOT 7K2041", lot("Lot 7K2041\n(L) 7K2041"))
        for (s in listOf("(L)", "L 500", "5 L 12345", "GEL 7K2041", "L: EXP", "LOT EXP", "TOTAL: 12345")) assertNull(s, lot(s).first)
        // The date after an "(L)" could belong to the lot.
        assertNull(expiry("EXP (L) 2028 SE"))
        assertEquals(day(2028, 9, 30), expiry("EXP 2028 SE (L) 7K2041"))
    }

    @Test fun lotAndDin() {
        val l = LabelText.read("DIN 02273357\nLOT: K23A\nEXP 2028 SE", today)
        assertEquals("02273357", l.din)
        assertEquals("K23A", l.lot)
        assertNull(LabelText.read("DIN-HM 80012345", today).din)
        assertNull(LabelText.read("DIN 0227335", today).din)
        assertNull(LabelText.read("RX 1234567 DIN 022733571", today).din)
        assertNull(LabelText.read("LOT EXP", today).lot)
        assertNull(LabelText.read("LOT A123\nLOT B456", today).lot)
    }

    /** Stamps have one shape for O and 0. */
    @Test fun zeroForO() {
        fun expiry(t: String) = LabelText.read("EXP: $t", today).expiry
        for (t in listOf("2027-0C", "2027-OC", "0CT 2027", "2027 0CT")) assertEquals(t, LocalDate.of(2027, 10, 31), expiry(t))
        for (t in listOf("2027-N0", "N0V 2027")) assertEquals(t, LocalDate.of(2027, 11, 30), expiry(t))
        assertEquals(LocalDate.of(2027, 6, 30), expiry("2027-06"))
        assertEquals("2027-OC", LabelText.read("EXP: 2027-0C", today).expiryText)
    }

    @Test fun pensWithWhatEachHolds() {
        val front = "100 units / unités / mL\nFor single patient use only /\n5 x 3 mL SoloSTAR® Injection Pens /\n5 stylos injecteurs SoloSTAR® de 3 mL"
        for (s in listOf(front, "5 × 3mL pens", "5 x 3 mL\nKwikPens", "5 x 3 mL stylos")) LabelText.read(s).let { assertEquals(s, 5.0 to "pens", it.size); assertEquals(s, "3 mL", it.each) }
        LabelText.read("1 x 10 mL vial").let { assertEquals(1.0 to "vials", it.size); assertEquals("10 mL", it.each) }
        assertEquals(5.0 to "pens", LabelText.read("5 prefilled pens").size)
        // What they are isn't said, two kinds, a strength, a dose, and two boxes in view.
        for (s in listOf("5 x 3 mL", "5 x 3 mL\npen needles not included", "5 x 3 mL pens and vials", "100 units pens", "2 pens", "5 x 3 mL pens\n10 x 3 mL pens")) assertNull(s, LabelText.read(s).size)
        assertEquals(5.0 to "pens", Titles.size("Example Insulin Pens 5 x 3 mL"))
        assertEquals(100.0 to "needles", Titles.size("Example Pen Needles, 100 Pen Needles"))
    }

    @Test fun devicesAndVials() {
        fun size(s: String) = LabelText.read(s, today).size
        for (s in listOf("10 Omnipod DASH Pods", "10 OMNIPOD® DASH® PODS", "10 pods")) assertEquals(s, 10.0 to "pods", size(s))
        for (s in listOf("1 sensor", "1 Dexcom G7 Sensor", "1 Sensor / 1 Capteur")) assertEquals(s, 1.0 to "sensors", size(s))
        assertEquals(3.0 to "sensors", size("3 sensors"))
        assertEquals(10.0 to "vials", size("10 VIALS"))
        // How long one is worn, how much is in it, a name with a number, and a dose.
        for (s in listOf("10 day sensor", "15-DAY SENSOR", "200 UNIT PODS", "10 mL vials", "G7 SENSOR", "FreeStyle Libre 3 Sensor", "FreeStyle Libre\n3 Sensor", "Omnipod\n5 Pods", "0 PODS", "2 VIALS", "10 PODS\n5 PODS")) assertNull(s, size(s))
    }

    @Test fun fieldsPrintedBesideTheCode() {
        val l = LabelText.read("(01) 00099999123457\n(11) 260501\n(17) 271031\n(10) 4471200016\n(21) 900112233445\n(30) 1", today)
        assertEquals(day(2027, 10, 31), l.expiry)
        assertEquals("(17) 271031", l.expiryText)
        assertEquals("4471200016", l.lot)
        assertEquals(day(2027, 10, 31), LabelText.read("(01)00099999123457(11)260501(17)271031", today).expiry)
        for (s in listOf("(11) 260501", "(17) 271331", "(17) 2710311", "(17) 271031\n(17) 281031", "(10X)", "(10)")) LabelText.read(s, today).let { assertNull(s, it.expiry); assertNull(s, it.lot) }
    }
}
