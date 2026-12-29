package io.github.stephenjoy98.medicrx

import io.github.stephenjoy98.medicrx.store.Ingredient
import io.github.stephenjoy98.medicrx.store.MedPackage
import io.github.stephenjoy98.medicrx.store.PackageJson
import io.github.stephenjoy98.medicrx.store.Use
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PackageJsonTest {
    private val pepcid = MedPackage(
        id = "a", name = "Pepcid \"AC\"", ingredients = listOf(Ingredient("Famotidine", "20 mg"), Ingredient("Other")), din = "02273357", upc = "062600388926",
        image = "a-1.jpg", size = 80.0, left = 52.5, unit = "tablets", expiry = "2028-09-30", lot = "K23A17", lowAt = 10.0, notes = "Two\nlines", createdAt = 1, updatedAt = 2,
    )

    @Test fun `comes back as it was, with its history`() {
        val uses = listOf(Use(packageId = "a", amount = 2.5, at = 5), Use(packageId = "a", amount = -1.0, at = 6, kind = Use.CORRECTED))
        assertEquals(pepcid to uses, PackageJson.read(PackageJson.write(pepcid, uses)))
        val bare = pepcid.copy(ingredients = emptyList(), image = null, din = "")
        assertEquals(bare to emptyList<Use>(), PackageJson.read(PackageJson.write(bare, emptyList())))
    }

    @Test fun `which reminders came stays on the phone`() =
        assertEquals(pepcid, PackageJson.read(PackageJson.write(pepcid.copy(quietSoon = 9, quietLow = 9), emptyList()))!!.first)

    @Test fun `what can't be read is no package`() {
        assertNull(PackageJson.read("{}"))
        assertNull(PackageJson.read(PackageJson.write(pepcid.copy(expiry = "soon"), emptyList())))
    }
}
