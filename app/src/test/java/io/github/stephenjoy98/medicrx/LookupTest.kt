package io.github.stephenjoy98.medicrx

import io.github.stephenjoy98.medicrx.lookup.HealthCanada
import io.github.stephenjoy98.medicrx.lookup.Titles
import io.github.stephenjoy98.medicrx.lookup.UpcItemDb
import io.github.stephenjoy98.medicrx.store.Ingredient
import org.junit.Assert.*
import org.junit.Test

/** Reading what the services answer. The Health Canada answers are real ones, for DIN 02273357. */
class LookupTest {
    @Test fun aStrengthIsNoSize() {
        assertEquals(null, Titles.size("Famotidine 20 mg Tablets"))
        assertEquals(80.0 to "tablets", Titles.size("Famotidine 20 mg Tablets, 80 Tablets"))
    }

    @Test fun drug() {
        val json = """[{"drug_code":75884,"class_name":"Human","drug_identification_number":"02273357","brand_name":"MAXIMUM STRENGTH PEPCID AC","descriptor":"FILM-COATED"}]"""
        assertEquals(75884 to "Maximum Strength Pepcid AC", HealthCanada.parseDrug(json))
        assertNull(HealthCanada.parseDrug("[]"))
    }

    @Test fun ingredients() {
        val one = """[{"dosage_unit":"","dosage_value":"","drug_code":75884,"ingredient_name":"FAMOTIDINE","strength":"20","strength_unit":"MG"}]"""
        assertEquals(listOf(Ingredient("Famotidine", "20 mg")), HealthCanada.parseIngredients(one))
        val syrup = """[{"dosage_unit":"ML","dosage_value":"5","ingredient_name":"ACETAMINOPHEN","strength":"160","strength_unit":"MG"}]"""
        assertEquals(listOf(Ingredient("Acetaminophen", "160 mg/5 mL")), HealthCanada.parseIngredients(syrup))
        val two = """[{"ingredient_name":"IBUPROFEN","strength":"200","strength_unit":"MG"},{"ingredient_name":"PSEUDOEPHEDRINE HYDROCHLORIDE","strength":"30","strength_unit":"MG"}]"""
        assertEquals(listOf(Ingredient("Ibuprofen", "200 mg"), Ingredient("Pseudoephedrine Hydrochloride", "30 mg")), HealthCanada.parseIngredients(two))
    }

    @Test fun product() {
        val p = UpcItemDb.parse("""{"code":"OK","total":1,"items":[{"title":"Maximum Strength Pepcid AC, 80 Tablets","images":["http://a/1.jpg","https://b/2.jpg"]}]}""")!!
        assertEquals(80.0, p.size!!, 0.0)
        assertEquals("tablets", p.unit)
        assertEquals(listOf("https://b/2.jpg"), p.images)
        assertNull(UpcItemDb.parse("""{"code":"OK","total":0,"items":[]}"""))
    }

    @Test fun sizes() {
        assertEquals(80.0 to "tablets", Titles.size("Pepcid AC 20 mg 80 Tablets"))
        assertEquals(100.0 to "tablets", Titles.size("Advil 200mg 100 Coated Caplets"))
        assertEquals(100.0 to null, Titles.size("Vitamin D 100 Count"))
        assertEquals(250.0 to "mL", Titles.size("Benylin DM 250ml"))
        assertNull(Titles.size("Tylenol 500 mg"))
        assertNull(Titles.size("Pepcid 25 Tablets or 80 Tablets"))
    }
}
