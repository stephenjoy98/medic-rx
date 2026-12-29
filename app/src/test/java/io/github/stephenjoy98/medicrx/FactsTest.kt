package io.github.stephenjoy98.medicrx

import io.github.stephenjoy98.medicrx.lookup.Fact
import io.github.stephenjoy98.medicrx.lookup.Facts
import io.github.stephenjoy98.medicrx.scan.Code
import io.github.stephenjoy98.medicrx.scan.Codes
import io.github.stephenjoy98.medicrx.scan.Symbology
import io.github.stephenjoy98.medicrx.store.Ingredient
import org.junit.Assert.*
import org.junit.Test

class FactsTest {
    private val pepcid = Facts("Pepcid AC", listOf(Ingredient("Famotidine", "20 mg")), 80.0, "tablets", "02273357")

    @Test fun thereAndBack() {
        assertEquals(pepcid, Facts.of(pepcid.texts()))
        assertEquals("80 tablets", pepcid.texts()[Fact.SIZE])
        assertEquals("2.5 mL", Facts("Drops", size = 2.5, unit = "mL").texts()[Fact.SIZE])
    }

    @Test fun onlyWhatsKnown() {
        assertEquals(setOf(Fact.NAME), Facts(" Needles ", size = null, unit = "pieces", din = "123").texts().keys)
        assertTrue(Facts("").texts().isEmpty())
    }

    @Test fun sameValueSameIdea() {
        assertEquals(Facts.ideaId(Fact.NAME, "Pepcid AC"), Facts.ideaId(Fact.NAME, "PEPCID  a.c."))
        assertNotEquals(Facts.ideaId(Fact.NAME, "Pepcid AC"), Facts.ideaId(Fact.NAME, "Pepcid"))
        assertNotEquals(Facts.plain(Fact.SIZE, "2.5 mL"), Facts.plain(Fact.SIZE, "25 mL"))
        val two = listOf(Ingredient("Ibuprofen", "200 mg"), Ingredient("Pseudoephedrine", "30 mg"))
        val a = Facts("Cold", two).texts().getValue(Fact.PARTS)
        val b = Facts("Cold", two.reversed().map { it.copy(strength = it.strength.replace(" ", "")) }).texts().getValue(Fact.PARTS)
        assertEquals(Facts.plain(Fact.PARTS, a), Facts.plain(Fact.PARTS, b))
        assertNotEquals(Facts.plain(Fact.PARTS, a), Facts.plain(Fact.PARTS, a.replace("30", "60")))
    }

    /** firestore.rules works the same hash out: tools/rules_test.mjs checks that side with Node's. */
    @Test fun hashIsPlainSha256() = assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", Facts.hash("abc"))

    @Test fun onlyProductsAreShared() {
        assertTrue(Facts.shareable("062600388926"))
        assertFalse(Facts.shareable("062600388927"))
        assertFalse(Facts.shareable("212345678909"))
        assertFalse(Facts.shareable(""))
    }

    @Test fun cartons() {
        assertTrue(Codes.sameItem("062600388926", "10062600388923"))
        assertFalse(Codes.sameItem("062600388926", "075137017429"))
        assertEquals(Code.Product("10062600388923"), Codes.read(Symbology.ITF, "10062600388923"))
        assertEquals(Code.Private, Codes.read(Symbology.ITF, "123456"))
    }

    @Test fun sites() {
        assertEquals("example.ca", Codes.site("https://www.example.ca/p/rx?id=1234567"))
        assertNull(Codes.site("RX1234567"))
        assertNull(Codes.site("https://user:secret@example.ca/"))
    }
}
