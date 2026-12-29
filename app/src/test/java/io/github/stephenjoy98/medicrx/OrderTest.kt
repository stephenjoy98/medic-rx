package io.github.stephenjoy98.medicrx

import io.github.stephenjoy98.medicrx.store.MedPackage
import io.github.stephenjoy98.medicrx.store.Order
import io.github.stephenjoy98.medicrx.store.SortBy
import org.junit.Assert.assertEquals
import org.junit.Test

/** The orders of the list. */
class OrderTest {
    private fun pack(name: String, expiry: String, added: Long) = MedPackage(id = "$name $expiry", name = name, size = 1.0, left = 1.0, unit = "tablets", expiry = expiry, lowAt = 0.0, createdAt = added, updatedAt = 0)
    private val list = listOf(pack("ibuprofen", "2027-05-31", 3), pack("Élavil", "2028-01-31", 1), pack("Pepcid", "2026-11-30", 2), pack("Pepcid", "2026-01-31", 4))

    private fun names(order: Order) = order.sort(list).map { "${it.name} ${it.expiry.take(7)}" }

    @Test fun `expiry, both ways`() {
        assertEquals(listOf("Pepcid 2026-01", "Pepcid 2026-11", "ibuprofen 2027-05", "Élavil 2028-01"), names(Order()))
        assertEquals(names(Order()).reversed(), names(Order(SortBy.EXPIRY, reversed = true)))
    }

    @Test fun `names go by letter, whatever their capitals and accents, and the same medicine keeps the soonest expiry first`() {
        assertEquals(listOf("Élavil 2028-01", "ibuprofen 2027-05", "Pepcid 2026-01", "Pepcid 2026-11"), names(Order(SortBy.NAME)))
        assertEquals(listOf("Pepcid 2026-01", "Pepcid 2026-11", "ibuprofen 2027-05", "Élavil 2028-01"), names(Order(SortBy.NAME, reversed = true)))
    }

    @Test fun `the newest is first, then the oldest`() {
        assertEquals(listOf(4L, 3L, 2L, 1L), Order(SortBy.ADDED).sort(list).map { it.createdAt })
        assertEquals(listOf(1L, 2L, 3L, 4L), Order(SortBy.ADDED, reversed = true).sort(list).map { it.createdAt })
    }

    @Test fun `a tap picks an order, and one more reverses it`() {
        val name = Order().tapped(SortBy.NAME)
        assertEquals("Name, A to Z", name.line)
        assertEquals("Name, Z to A", name.tapped(SortBy.NAME).line)
        assertEquals(name, name.tapped(SortBy.NAME).tapped(SortBy.NAME))
        assertEquals("another one starts its own way round", Order(SortBy.EXPIRY), name.tapped(SortBy.NAME).tapped(SortBy.EXPIRY))
    }

    @Test fun `it's remembered, and rubbish is the usual order`() {
        for (by in SortBy.entries) for (back in listOf(false, true)) assertEquals(Order(by, back), Order.of(Order(by, back).key))
        for (bad in listOf(null, "", "SIZE", " reversed")) assertEquals(Order(), Order.of(bad))
    }
}
