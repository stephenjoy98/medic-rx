package io.github.stephenjoy98.medicrx

import io.github.stephenjoy98.medicrx.store.DAY_MS
import io.github.stephenjoy98.medicrx.store.MedPackage
import io.github.stephenjoy98.medicrx.store.PackageJson
import io.github.stephenjoy98.medicrx.store.Stats
import io.github.stephenjoy98.medicrx.store.Use
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset

/** What My stats makes of what was noted. */
class StatsTest {
    private fun day(d: Double) = (d * DAY_MS).toLong()
    private fun pack(id: String, unit: String = "pods", upc: String = "099999123456", lot: String = "A1", gone: Long = 0) =
        MedPackage(id = id, name = "Example", upc = upc, size = 10.0, left = 5.0, unit = unit, expiry = "2028-01-01", lot = lot, lowAt = 1.0, createdAt = 0, updatedAt = 0, gone = gone)
    private fun uses(p: String, vararg at: Double) = at.map { Use(id = (it * 10).toLong(), packageId = p, amount = 1.0, at = day(it)) }

    @Test fun eachLastsUntilTheNext() {
        val s = Stats(listOf(pack("a"), pack("b", lot = "B2", gone = 9)), uses("a", 0.0, 3.0) + uses("b", 6.5, 9.5), day(10.0))
        val pods = s.lasting.single()
        assertEquals(listOf(3.0, 3.5, 3.0), pods.days); assertEquals(4.0, pods.used, 0.0)
        assertNull("still in use", pods.spans.last().end)
        // The lot is that of the one that was started, not of the one after it.
        assertEquals(listOf("A1" to listOf(3.0, 3.5), "B2" to listOf(3.0)), pods.lots.map { it.lot to it.days })
        assertEquals(2, s.packagesAdded); assertEquals(2, s.lots)
    }

    @Test fun oneThatWasntNoted() {
        val pods = Stats(listOf(pack("a")), uses("a", 0.0, 3.0, 6.0, 12.0, 15.0), day(30.0)).lasting.single()
        // Six days is two pods: it isn't counted, and is drawn for three.
        assertEquals(listOf(3.0, 3.0, 3.0), pods.days)
        assertTrue(pods.spans[2].unsure); assertEquals(day(9.0), pods.spans[2].drawnTo(day(30.0)))
        assertTrue("not in use for 15 days either", pods.spans.last().unsure); assertEquals(day(18.0), pods.spans.last().drawnTo(day(30.0)))
        // A vial can last that much longer.
        assertEquals(listOf(3.0, 3.0, 6.0, 3.0), Stats(listOf(pack("a", "vials")), uses("a", 0.0, 3.0, 6.0, 12.0, 15.0), day(16.0)).lasting.single().days)
        assertEquals("too few to tell what's usual", listOf(3.0, 20.0), Stats(listOf(pack("a")), uses("a", 0.0, 3.0, 23.0), day(24.0)).lasting.single().days)
    }

    @Test fun severalAtOnce() {
        val two = uses("a", 0.0, 3.0, 6.0).toMutableList().also { it[1] = it[1].copy(amount = 2.0) }
        val pods = Stats(listOf(pack("a")), two, day(7.0)).lasting.single()
        assertEquals("nobody knows how long each of the two lasted", listOf(3.0), pods.days); assertEquals(4.0, pods.used, 0.0)
    }

    @Test fun apartAndCounted() {
        val other = pack("c", upc = "088888123457")
        val s = Stats(listOf(pack("a"), other, pack("t", "tablets", upc = ""), pack("m", "tablets", upc = ""), pack("x", "sensors", upc = "1")),
            uses("a", 0.0, 3.0) + uses("c", 1.0) + uses("t", 1.0, 2.0) + uses("m", 2.0) + Use(packageId = "t", amount = 7.0, at = 5, kind = Use.CORRECTED), day(4.0))
        assertEquals("each product has its own row of them", listOf(3.0), s.lasting.single { it.packages[0].id == "a" }.days)
        assertEquals("one that was never used isn't here", 2, s.lasting.size)
        val t = s.counted.single(); assertEquals(3.0, t.used, 0.0); assertEquals(2, t.products)
    }

    @Test fun nothing() { val s = Stats(emptyList(), emptyList(), 5); assertNull(s.since); assertTrue(s.lasting.isEmpty() && s.counted.isEmpty()) }

    @Test fun howLong() {
        fun ms(y: Int, m: Int, d: Int) = LocalDateTime.of(y, m, d, 12, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
        val utc: ZoneId = ZoneOffset.UTC
        assertEquals("2 months, 18 days", Stats.howLong(ms(2026, 10, 15), ms(2027, 1, 2), utc))
        assertEquals("1 year, 1 day", Stats.howLong(ms(2026, 1, 1), ms(2027, 1, 2), utc))
        assertEquals("Less than a day", Stats.howLong(ms(2027, 1, 2), ms(2027, 1, 2), utc))
    }

    @Test fun discardedInTheBackup() {
        assertEquals(7L, PackageJson.read(PackageJson.write(pack("a", gone = 7), emptyList()))!!.first.gone)
        assertFalse("\"gone\"" in PackageJson.write(pack("a"), emptyList()))
    }
}
