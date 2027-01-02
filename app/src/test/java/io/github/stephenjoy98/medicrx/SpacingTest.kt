package io.github.stephenjoy98.medicrx

import io.github.stephenjoy98.medicrx.scan.Apart
import io.github.stephenjoy98.medicrx.scan.LabelText
import io.github.stephenjoy98.medicrx.store.*
import org.junit.Assert.*
import org.junit.Test

/** When something used is too soon, and reading that from the directions on a box. */
class SpacingTest {
    private val hour = Spacing.HOUR
    private val now = 1_800_000_000_000
    private fun pack(id: String, din: String = "1", ingredient: String = "", apart: Double = 0.0, most: Double = 0.0, gone: Long = 0) = MedPackage(
        id = id, name = "Box $id", ingredients = if (ingredient.isEmpty()) emptyList() else listOf(Ingredient(ingredient)), din = din, size = 20.0, left = 10.0, unit = "tablets",
        expiry = "2030-01-31", lowAt = 1.0, createdAt = 1, updatedAt = 1, gone = gone, apart = apart, most = most,
    )
    private var n = 0L
    private fun use(id: String, hoursAgo: Double, amount: Double = 1.0, kind: String = Use.USED) = Use(++n, id, amount, now - (hoursAgo * hour).toLong(), kind)

    @Test fun nothingIsAskedUnlessSet() = assertTrue(Spacing(listOf(pack("a", ingredient = "X"), pack("b", "2", "X")), listOf(use("a", 0.1), use("b", 0.1))).check("a", 50.0, now).isEmpty())

    @Test fun tooSoonAfterTheLast() {
        val s = Spacing(listOf(pack("a", apart = 6.0)), listOf(use("a", 20.0), use("a", 4.0), use("a", 1.0, kind = Use.CORRECTED)))
        val w = s.check("a", 1.0, now).single() as TooSoon.Apart
        assertEquals(4 * hour, w.gap); assertEquals(now + 2 * hour, w.until)
        assertTrue(s.check("a", 1.0, now + 2 * hour).isEmpty())
        // Noted later for a time before the last one: only what came before it counts.
        assertTrue(s.check("a", 1.0, now - 5 * hour).isEmpty())
    }

    @Test fun anotherBoxOfTheSameCounts() {
        assertEquals(1, Spacing(listOf(pack("a", apart = 6.0), pack("b")), listOf(use("b", 2.0))).check("a", 1.0, now).size)
        assertEquals(1, Spacing(listOf(pack("a", apart = 6.0), pack("b", gone = 5)), listOf(use("b", 2.0))).check("a", 1.0, now).size)
        // The rest of a dose from a second box, a minute later; but not twice from the same.
        assertTrue(Spacing(listOf(pack("a", apart = 6.0), pack("b")), listOf(use("b", 0.02))).check("a", 1.0, now).isEmpty())
        assertEquals(1, Spacing(listOf(pack("a", apart = 6.0), pack("b")), listOf(use("a", 0.02))).check("a", 1.0, now).size)
    }

    @Test fun mostInADay() {
        val s = Spacing(listOf(pack("a", most = 8.0)), listOf(use("a", 24.0, 5.0), use("a", 23.0, 4.0), use("a", 5.0, 2.0)))
        assertEquals(6.0, s.inDay("a", now), 0.0)
        assertTrue(s.check("a", 2.0, now).isEmpty())
        assertEquals(TooSoon.Most(6.0, 9.0, 8.0), s.check("a", 3.0, now).single())
    }

    @Test fun sameIngredient() {
        val both = listOf(pack("a", "1", "ACETAMINOPHEN (500 MG)", apart = 6.0), pack("b", "2", "Acetaminophen"), pack("c", "3", "Ibuprofen"))
        assertEquals("b", (Spacing(both, listOf(use("b", 2.0))).check("a", 1.0, now).single() as TooSoon.Same).other.id)
        // Either one's time counts.
        assertTrue(Spacing(both, listOf(use("a", 2.0))).check("b", 1.0, now).single() is TooSoon.Same)
        assertTrue(Spacing(both, listOf(use("b", 7.0), use("c", 1.0))).check("a", 1.0, now).isEmpty())
    }

    @Test fun marksWhatWasUsedAnyway() {
        val first = use("a", 4.0); val second = use("a", 0.0)
        val s = Spacing(listOf(pack("a", apart = 6.0)), listOf(second, first))
        assertTrue(s.check(first).isEmpty()); assertEquals(4 * hour, (s.check(second).single() as TooSoon.Apart).gap)
    }

    @Test fun directions() {
        val l = LabelText.read("Directions\nAdults: take 1 to 2 tablets\nevery 4 to 6 hours as needed.\nDo not take more than\n8 tablets in 24 hours.")
        assertEquals(Apart(4, 6), l.apart); assertEquals(8.0 to "tablets", l.most); assertEquals("every 4 to 6 hours", l.apart!!.printed)
        assertNull(l.size)
        assertEquals(Apart(8, 8), LabelText.read("2 caplets every 8 hours").apart)
        assertEquals(Apart(4, 6), LabelText.read("1 comprimé toutes les 4 à 6 heures").apart)
        assertEquals(12.0 to "tablets", LabelText.read("maximum 12 caplets per day").most)
        assertEquals(120.0 to "mL", LabelText.read("Do not exceed 120 mL in 24 hours").most)
        // In both languages, it's the same.
        assertEquals(Apart(4, 6), LabelText.read("every 4-6 hours\ntoutes les 4 à 6 heures").apart)
    }

    @Test fun unclearDirectionsAreLeftAlone() {
        assertNull(LabelText.read("Adults: every 4 hours. Children: every 8 hours").apart)
        assertNull(LabelText.read("every 6 to 4 hours").apart)
        assertNull(LabelText.read("Relief for 12 hours").apart)
        assertNull(LabelText.read("Change the sensor every 10 days").apart)
        assertNull(LabelText.read("8 tablets in 24 hours").most)
        assertNull(LabelText.read("Take 1 tablet. Do not use for more than 5 days").most)
    }

    @Test fun backup() {
        val p = pack("a", apart = 4.5, most = 8.0).copy(directions = "every 4 to 6 hours")
        assertEquals(p, PackageJson.read(PackageJson.write(p, emptyList()))!!.first)
    }
}
