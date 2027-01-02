package io.github.stephenjoy98.medicrx.lookup

import io.github.stephenjoy98.medicrx.scan.LabelText
import io.github.stephenjoy98.medicrx.BuildConfig
import io.github.stephenjoy98.medicrx.store.Ingredient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** A product as a barcode service knows it. [size] and [unit] are read from its title, when it says so. */
data class ProductInfo(val title: String, val size: Double? = null, val unit: String? = null, val images: List<String> = emptyList())

/** A medicine as Health Canada knows it. */
data class DrugInfo(val din: String, val brand: String, val ingredients: List<Ingredient>)

/** The outcome of asking a service: not knowing the product is an answer, not reaching the service isn't. */
sealed interface Answer<out T> {
    data class Found<T>(val value: T) : Answer<T>
    data object Unknown : Answer<Nothing>
    data class Failed(val why: String) : Answer<Nothing>
}

/**
 * A service that knows products by their barcode number. Swap the provider in [Lookups.products]. One that needs an API key
 * (Go-UPC does) must sit behind a small server of our own that keeps the key: anything in the app or this repo is public.
 */
interface ProductLookup {
    val name: String

    /** Only ever called with a product number that [io.github.stephenjoy98.medicrx.scan.Codes] accepted. */
    suspend fun byGtin(gtin: String): Answer<ProductInfo>
}

/** The services in use. */
object Lookups {
    val products: ProductLookup = UpcItemDb
}

/** [UPCitemdb](https://www.upcitemdb.com)'s free plan: no key, about 100 questions a day from one network address. */
object UpcItemDb : ProductLookup {
    override val name = "UPCitemdb"

    override suspend fun byGtin(gtin: String): Answer<ProductInfo> = ask("https://api.upcitemdb.com/prod/trial/lookup?upc=$gtin", ::parse)

    /** Null when it doesn't know the product. */
    fun parse(json: String): ProductInfo? {
        val item = JSONObject(json).optJSONArray("items")?.optJSONObject(0) ?: return null
        val title = item.optString("title").trim().ifEmpty { return null }
        val images = item.optJSONArray("images")?.let { a -> (0 until a.length()).map { a.getString(it) } }.orEmpty()
        val (size, unit) = Titles.size(title) ?: (null to null)
        return ProductInfo(title, size, unit, images.filter { it.startsWith("https://") })
    }
}

/** Health Canada's [Drug Product Database](https://health-products.canada.ca/api/documentation/dpd-documentation-en.html). Read-only, no key. */
object HealthCanada {
    /** Only a debug build in the emulator test changes this (see DebugScan). */
    @Volatile var api = "https://health-products.canada.ca/api/drug"

    /** The medicine with this DIN: its brand name, then its ingredients with their strengths, which take a second question. */
    suspend fun byDin(din: String): Answer<DrugInfo> {
        require(din.length == 8 && din.all { it in '0'..'9' }) { "A DIN is 8 digits" }
        return when (val drug = ask("$api/drugproduct/?din=$din&lang=en&type=json", ::parseDrug)) {
            is Answer.Found -> when (val parts = ask("$api/activeingredient/?id=${drug.value.first}&lang=en&type=json", ::parseIngredients)) {
                is Answer.Found -> Answer.Found(DrugInfo(din, drug.value.second, parts.value))
                Answer.Unknown -> Answer.Found(DrugInfo(din, drug.value.second, emptyList()))
                is Answer.Failed -> parts
            }
            Answer.Unknown -> Answer.Unknown
            is Answer.Failed -> drug
        }
    }

    /** The API answers with a list or, for some questions, a single object. */
    private fun rows(json: String): List<JSONObject> = when (val v = JSONTokener(json).nextValue()) {
        is JSONArray -> (0 until v.length()).mapNotNull { v.optJSONObject(it) }
        is JSONObject -> listOf(v)
        else -> emptyList()
    }

    /** The drug's number inside the database, and its brand name. */
    fun parseDrug(json: String): Pair<Int, String>? = rows(json).firstOrNull { it.optInt("drug_code") > 0 }
        ?.let { it.getInt("drug_code") to Titles.nice(it.optString("brand_name")) }

    /** Every active ingredient with its strength as shown: "20 mg", or "160 mg/5 mL" for a liquid. Null when there are none. */
    fun parseIngredients(json: String): List<Ingredient>? = rows(json).filter { it.optString("ingredient_name").isNotBlank() }.map { r ->
        val per = listOf(r.optString("dosage_value"), Titles.unit(r.optString("dosage_unit"))).filter { it.isNotBlank() }.joinToString(" ")
        val amount = listOf(r.optString("strength"), Titles.unit(r.optString("strength_unit"))).filter { it.isNotBlank() }.joinToString(" ")
        Ingredient(Titles.nice(r.getString("ingredient_name")), if (per.isEmpty()) amount else "$amount/$per")
    }.distinct().ifEmpty { null }
}

/** Tidies names and finds the package size in them. Pure Kotlin. */
object Titles {
    private val UNITS = mapOf(
        "TABLET" to "tablets", "TAB" to "tablets", "CAPLET" to "tablets", "CAPSULE" to "capsules", "GELCAP" to "capsules", "SOFTGEL" to "capsules",
        "GUMMIES" to "pieces", "LOZENGE" to "pieces", "ML" to "mL", "G" to "g", "PATCH" to "patches", "PATCHE" to "patches", "SACHET" to "sachets", "NEEDLE" to "needles", "VIAL" to "vials", "PEN" to "pens",
    )
    private val PACK = Regex(LabelText.PACKED)
    private val SIZE = Regex("""(?<![\d.])(\d{1,4}(?:\.\d+)?)\s*-?\s*(?:(?!(?:MG|MCG|UG|G|ML|IU|UNITS?|MM|CM)\b)[A-Z-]+\s+)?(TABLET|TAB|CAPLET|CAPSULE|GELCAP|SOFTGEL|GUMMIES|LOZENGE|PATCHE?|SACHET|NEEDLE|VIAL|PEN|ML|G|COUNT|CT)S?\b""")

    /** "Pepcid AC, 80 Tablets" → 80, tablets. "80 count" has a number only, and "20 mg tablets" is a strength. Null when two sizes are named: not ours to choose. */
    fun size(title: String): Pair<Double, String?>? {
        // "Pens 5 x 3 mL" are 5 pens, not 3 mL.
        PACK.findAll(title.uppercase()).map { it.groupValues[1].toDouble() }.distinct().toList().let { if (it.size == 1) return it[0] to LabelText.container(title.uppercase()) else if (it.isNotEmpty()) return null }
        val hits = SIZE.findAll(title.uppercase()).map { it.groupValues[1].toDouble() to UNITS[it.groupValues[2]] }.distinct().toList()
        if (hits.map { it.first }.distinct().size != 1) return null
        return hits.first().first to hits.firstNotNullOfOrNull { it.second }
    }

    /** "MAXIMUM STRENGTH PEPCID AC" → "Maximum Strength Pepcid AC". A name that isn't all capitals stays as it is. */
    fun nice(name: String): String {
        val n = name.trim().replace(Regex("\\s+"), " ")
        if (n != n.uppercase()) return n
        // Two letters are usually an abbreviation (AC, XR), and a word with a digit a strength or a code.
        return n.split(' ').joinToString(" ") { w ->
            if (w.count(Char::isLetter) <= 2 || w.any(Char::isDigit)) w else w.lowercase().replace(Regex("""(^|[(\-/])([a-z])""")) { it.groupValues[1] + it.groupValues[2].uppercase() }
        }
    }

    /** "MG" → "mg", "ML" → "mL", "UNIT" stays readable in lower case. */
    fun unit(u: String): String = when (val x = u.trim().uppercase()) {
        "ML" -> "mL"
        "L" -> "L"
        "IU" -> "IU"
        "%" -> "%"
        else -> x.lowercase()
    }
}

/** Asks [url] and reads the answer with [read]; 404 and an answer without the thing asked for are both [Answer.Unknown]. */
private suspend fun <T : Any> ask(url: String, read: (String) -> T?): Answer<T> = withContext(Dispatchers.IO) {
    try {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 8_000
        c.readTimeout = 10_000
        c.setRequestProperty("Accept", "application/json")
        c.setRequestProperty("User-Agent", "MedicRx/${BuildConfig.VERSION_NAME}")
        try {
            when (val code = c.responseCode) {
                200 -> read(c.inputStream.bufferedReader().use { it.readText() })?.let { Answer.Found(it) } ?: Answer.Unknown
                400, 404 -> Answer.Unknown
                429 -> Answer.Failed("It's had too many questions today")
                else -> Answer.Failed("It answered with error $code")
            }
        } finally {
            c.disconnect()
        }
    } catch (_: IOException) {
        Answer.Failed("No connection to it")
    } catch (_: org.json.JSONException) {
        Answer.Failed("Its answer couldn't be read")
    }
}
