package io.github.stephenjoy98.medicrx

import io.github.stephenjoy98.medicrx.remind.About
import io.github.stephenjoy98.medicrx.remind.ReminderRules
import io.github.stephenjoy98.medicrx.remind.Reminders
import io.github.stephenjoy98.medicrx.store.Amounts
import io.github.stephenjoy98.medicrx.store.Ingredient
import io.github.stephenjoy98.medicrx.store.IngredientConverter
import io.github.stephenjoy98.medicrx.store.MedPackage
import io.github.stephenjoy98.medicrx.store.TOLD
import io.github.stephenjoy98.medicrx.ui.Draft
import io.github.stephenjoy98.medicrx.ui.Need
import io.github.stephenjoy98.medicrx.ui.Mark
import io.github.stephenjoy98.medicrx.ui.matches
import io.github.stephenjoy98.medicrx.ui.substance
import io.github.stephenjoy98.medicrx.ui.whenExpires
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

/** When a package is expired, soon or low, and when that's told. */
class PackageTest {
    private val today = LocalDate.of(2026, 12, 28)
    private val rules = ReminderRules(soon = true, soonDays = 60, expired = true, low = true)
    private fun pack(expiry: LocalDate, left: Double = 40.0) = MedPackage(
        id = "a", name = "Pepcid AC", ingredients = listOf(Ingredient("Famotidine", "20 mg")), din = "02273357", upc = "062600388926",
        size = 80.0, left = left, unit = "tablets", expiry = expiry.toString(), lowAt = 10.0, createdAt = 0, updatedAt = 0,
    )
    private fun due(p: MedPackage) = Reminders.due(p, today, 1_000, rules)

    @Test fun goodThroughItsLastDay() {
        assertEquals(setOf(Mark.SOON), Mark.of(pack(today), today, 60))
        assertEquals(setOf(Mark.EXPIRED), Mark.of(pack(today.minusDays(1)), today, 60))
        assertEquals(setOf(Mark.SOON), Mark.of(pack(today.plusDays(60)), today, 60))
        assertEquals(emptySet<Mark>(), Mark.of(pack(today.plusDays(61)), today, 60))
        assertEquals(setOf(Mark.LOW), Mark.of(pack(today.plusDays(400), left = 10.0), today, 60))
    }

    @Test fun toldOnce() {
        val soon = pack(today.plusDays(34))
        assertEquals(setOf(About.SOON), due(soon))
        assertEquals(emptySet<About>(), due(soon.copy(quietSoon = TOLD)))
        assertEquals(emptySet<About>(), due(soon.copy(quietSoon = 2_000)))
        // Expiry is news again even when "soon" was told.
        assertEquals(setOf(About.EXPIRED), due(pack(today.minusDays(3)).copy(quietSoon = TOLD)))
        // Putting off the refill leaves the expiry alone.
        assertEquals(setOf(About.SOON), due(pack(today.plusDays(5), left = 3.0).copy(quietLow = 2_000)))
        assertEquals(setOf(About.LOW), due(pack(today.minusDays(3), left = 0.0)))
        assertEquals(emptySet<About>(), Reminders.due(soon, today, 1_000, rules.copy(soon = false)))
    }

    @Test fun nothingIsSavedWithoutADate() {
        val d = Draft(name = "Pepcid", size = "80", left = "80", lowAt = "10")
        assertFalse(d.canSave)
        assertTrue(d.copy(expiry = today).canSave)
        assertFalse(d.copy(expiry = today, left = "81").canSave)
        assertFalse(d.copy(expiry = today, din = "123").canSave)
        assertFalse(d.copy(expiry = today, name = " ").canSave)
    }

    @Test fun ingredientsAreAList() {
        val two = listOf(Ingredient("Ibuprofen", "200 mg"), Ingredient("Pseudoephedrine", "30 mg"))
        val c = IngredientConverter()
        for (list in listOf(two, two.take(1), emptyList(), listOf(Ingredient("Zinc \"Zn\"")))) assertEquals(list, c.read(c.write(list)))
        assertEquals("Ibuprofen 200 mg + Pseudoephedrine 30 mg", substance(pack(today).copy(ingredients = two)))
        assertEquals("", substance(pack(today).copy(ingredients = emptyList())))
        assertTrue(matches(pack(today).copy(ingredients = two), "pseudo"))
    }

    @Test fun amounts() {
        assertEquals("12", Amounts.show(12.0))
        assertEquals("2.5", Amounts.show(2.5))
        assertEquals("100", Amounts.show(100.0))
        assertEquals("1 tablet", Amounts.show(1.0, "tablets"))
        assertEquals("1 patch", Amounts.show(1.0, "patches"))
        assertEquals("0 mL", Amounts.show(0.0, "mL"))
        assertEquals(2.5, Amounts.read("2,5")!!, 0.0)
        for (bad in listOf("", "-1", "abc", "NaN", "Infinity")) assertNull(bad, Amounts.read(bad))
    }

    @Test fun words() {
        assertEquals("In 34 days", whenExpires(today.plusDays(34), today))
        assertEquals("1 day ago", whenExpires(today.minusDays(1), today))
        assertEquals("Today is its last day", whenExpires(today, today))
        assertEquals("In 15 months", whenExpires(today.plusMonths(15), today))
        assertTrue(matches(pack(today), "famo 0227"))
        assertFalse(matches(pack(today), "advil"))
    }

    @Test fun boxesThatNeedALook() {
        val new = Draft(lowAt = "10")
        assertEquals(setOf(Need.NAME, Need.EXPIRY, Need.SIZE), new.needs)
        val full = new.copy(name = "Pepcid", expiry = java.time.LocalDate.of(2028, 9, 30), size = "80", left = "80")
        assertEquals(emptySet<Need>(), full.needs)
        assertTrue(full.canSave)
        assertEquals(setOf(Need.LEFT), full.copy(left = "").needs)
        assertEquals(setOf(Need.DIN), full.copy(din = "0227").needs)
        // A lot nobody has confirmed is pointed out, but it isn't needed to save.
        val asked = full.copy(lot = "7K2041", lotAsk = "(L) 7K2041")
        assertEquals(setOf(Need.LOT), asked.needs)
        assertTrue(asked.canSave)
        // Taking the picture off is remembered when it's saved.
        assertNull(full.copy(editing = full.toPackage().copy(image = "a.jpg")).toPackage().image)
    }

    @Test fun unitFromTheName() {
        assertEquals("sensors", Amounts.unitOf("Dexcom G7 Sensor"))
        assertEquals("pods", Amounts.unitOf("Omnipod DASH Pods, 10 pack"))
        assertEquals("vials", Amounts.unitOf("Insulin vial"))
        assertEquals("pieces", Amounts.unitOf("iPod stand, Omnipod"))
        assertEquals("1 vial", Amounts.show(1.0, "vials"))
    }
}
