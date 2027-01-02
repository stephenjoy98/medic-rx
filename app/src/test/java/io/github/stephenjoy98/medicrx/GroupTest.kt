package io.github.stephenjoy98.medicrx

import io.github.stephenjoy98.medicrx.remind.About
import io.github.stephenjoy98.medicrx.remind.ReminderRules
import io.github.stephenjoy98.medicrx.remind.Reminders
import io.github.stephenjoy98.medicrx.scan.ScanState
import io.github.stephenjoy98.medicrx.store.Group
import io.github.stephenjoy98.medicrx.store.MedPackage
import io.github.stephenjoy98.medicrx.store.Order
import io.github.stephenjoy98.medicrx.store.SortBy
import io.github.stephenjoy98.medicrx.store.TOLD
import io.github.stephenjoy98.medicrx.ui.Draft
import io.github.stephenjoy98.medicrx.ui.EachBox
import io.github.stephenjoy98.medicrx.ui.Need
import io.github.stephenjoy98.medicrx.ui.inList
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

/** Which packages share a card, and what's said about them together. */
class GroupTest {
    private val today = LocalDate.of(2027, 1, 2)
    private fun p(id: String, expiry: String, left: Double = 1.0, upc: String = "099999123456", din: String = "", size: Double = 1.0, unit: String = "vials", lowAt: Double = 1.0, codes: String = "", added: Long = 0) =
        MedPackage(id = id, name = "Vial $id", upc = upc, din = din, size = size, left = left, unit = unit, expiry = expiry, lowAt = lowAt, codes = codes, createdAt = added, updatedAt = added)
    private fun ids(groups: List<Group>) = groups.map { g -> g.packages.joinToString("") { it.id } }

    @Test fun oneCardForAProduct() {
        val all = listOf(p("a", "2029-07-31"), p("b", "2028-07-31"), p("c", "2028-01-01", upc = "088888123457"))
        assertEquals(listOf("c", "ba"), ids(Group.of(all, today)))
        val g = Group.of(all, today)[1]
        assertEquals(2.0, g.left, 0.0); assertEquals("2028-07-31", g.first.expiry)
    }

    @Test fun togetherThroughAThird() {
        // a and c have nothing in common but b.
        val all = listOf(p("a", "2028-01-01", upc = "1"), p("b", "2029-01-01", upc = "2", codes = "1"), p("c", "2030-01-01", upc = "2"))
        assertEquals(listOf("abc"), ids(Group.of(all, today)))
    }

    @Test fun apart() {
        assertEquals("no numbers at all", 2, Group.of(listOf(p("a", "2028-01-01", upc = ""), p("b", "2028-01-01", upc = "")), today).size)
        assertEquals("the same DIN in another size", 2, Group.of(listOf(p("a", "2028-01-01", upc = "1", din = "02273357", size = 30.0), p("b", "2028-01-01", upc = "2", din = "02273357", size = 80.0)), today).size)
        assertEquals("another unit", 2, Group.of(listOf(p("a", "2028-01-01"), p("b", "2028-01-01", unit = "pieces")), today).size)
    }

    @Test fun expiredOnesAreApart() {
        val (old, good) = Group.of(listOf(p("a", "2026-12-31"), p("b", "2028-07-31", left = 5.0)), today)
        assertEquals("a", old.packages.single().id); assertEquals(5.0, good.left, 0.0)
        assertFalse("there are good ones, so the expired one needs no refill", old.isLow)
        assertTrue("without those it does", Group.of(listOf(p("a", "2026-12-31")), today).single().isLow)
    }

    @Test fun anEmptyOneHasNothingToExpire() {
        val g = Group.of(listOf(p("a", "2027-02-01", left = 0.0), p("b", "2028-07-31")), today).single()
        assertEquals("b", g.first.id); assertEquals(listOf("b"), g.usable.map { it.id })
        assertEquals("a", Group.of(listOf(p("a", "2027-02-01", left = 0.0)), today).single().first.id)
    }

    @Test fun lowTogetherAndToldOnce() {
        val rules = ReminderRules(soon = true, soonDays = 60, expired = true, low = true)
        fun due(g: Group) = g.packages.map { Reminders.due(it, today, 1_000, rules, g) }
        // Each is at its level of 1, but there are two.
        val two = Group.of(listOf(p("a", "2028-07-31"), p("b", "2029-07-31")), today).single()
        assertFalse(two.isLow); assertEquals(listOf(emptySet<About>(), emptySet()), due(two))
        val one = Group.of(listOf(p("a", "2028-07-31", left = 0.0), p("b", "2029-07-31")), today).single()
        assertTrue(one.isLow); assertEquals(listOf(emptySet(), setOf(About.LOW)), due(one))
        assertEquals("told already", listOf(emptySet<About>(), emptySet()), due(Group(one.packages.map { if (it.id == "a") it.copy(quietLow = TOLD) else it })))
    }

    @Test fun sorted() {
        val groups = Group.of(listOf(p("a", "2029-07-31", added = 1), p("b", "2028-07-31", added = 9), p("c", "2028-09-01", upc = "088888123457", added = 5)), today)
        assertEquals(listOf("ba", "c"), ids(Order().sortGroups(groups)))
        assertEquals(listOf("c", "ba"), ids(Order(SortBy.EXPIRY, reversed = true).sortGroups(groups)))
        assertEquals("by the newest of each", listOf("ba", "c"), ids(Order(SortBy.ADDED).sortGroups(groups)))
    }

    @Test fun theKeyStays() {
        val a = p("a", "2029-07-31", added = 1)
        assertEquals(Group(listOf(a)).key, Group.of(listOf(a, p("0", "2028-07-31", added = 2)), today).single().key)
    }

    @Test fun scannedToUse() {
        val groups = Group.of(listOf(p("a", "2026-12-31"), p("b", "2028-07-31"), p("c", "2028-09-01", upc = "", codes = "088888123457")), today)
        assertEquals("the good one, not the expired one", "b", inList(groups, "099999123456")?.first?.id)
        assertEquals("by another code", "c", inList(groups, "088888123457")?.first?.id)
        assertNull(inList(groups, "077777123458"))
    }

    @Test fun severalBoxes() {
        val d = Draft(name = "Vials", size = "1", lowAt = "1", unit = "vials", upc = "099999123456", boxes = listOf(EachBox(today.plusDays(900), "B3318"), EachBox(null, "A1204")))
        assertFalse("box 2 has no date", d.canSave); assertTrue(Need.EXPIRY in d.needs)
        val ok = d.copy(boxes = d.boxes.map { it.copy(expiry = it.expiry ?: today.plusDays(500)) })
        assertTrue(ok.canSave)
        assertFalse("more left than fits", ok.copy(boxes = ok.boxes.map { it.copy(left = "2") }).canSave)
        val saved = ok.toPackages()
        assertEquals(2, saved.map { it.id }.toSet().size)
        assertEquals(listOf("B3318", "A1204"), saved.map { it.lot }); assertEquals(listOf(1.0, 1.0), saved.map { it.left })
        assertEquals("one card", 1, Group.of(saved, today).size)
    }

    @Test fun boxesToCheck() {
        val one = EachBox(today.plusDays(900), "B3318"); val two = EachBox(today.plusDays(500), "A1204")
        assertEquals(emptyList<EachBox>(), ScanState(expiry = today).forCheck())
        assertEquals("all read", listOf(one, two), ScanState(boxes = 2, read = listOf(one, two)).forCheck())
        assertEquals("the third is still to be typed in", listOf(one, two, EachBox()), ScanState(boxes = 3, read = listOf(one, two)).forCheck())
        assertEquals("with what's read of the second", listOf(one, two, EachBox()), ScanState(boxes = 3, read = listOf(one), expiry = two.expiry, lot = two.lot).forCheck())
        assertEquals(1, ScanState(boxes = 2, read = listOf(one, two)).sooner)
        assertNull("both the same", ScanState(boxes = 2, read = listOf(one, one)).sooner)
    }
}
