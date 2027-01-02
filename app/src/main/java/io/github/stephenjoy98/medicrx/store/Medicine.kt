package io.github.stephenjoy98.medicrx.store

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.TypeConverter
import org.json.JSONArray
import org.json.JSONObject
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** One of the active ingredients in a product, with how much of it there is ("200 mg", "160 mg/5 mL", or empty). */
data class Ingredient(val name: String, val strength: String = "") {
    override fun toString() = "$name $strength".trim()
}

/** Ingredients as JSON in one column: they're only ever read with their package. */
class IngredientConverter {
    @TypeConverter
    fun write(list: List<Ingredient>): String = JSONArray(list.map { JSONObject().put("name", it.name).put("strength", it.strength) }).toString()

    @TypeConverter
    fun read(json: String): List<Ingredient> = JSONArray(json).let { a ->
        (0 until a.length()).map { i -> a.getJSONObject(i).let { Ingredient(it.getString("name"), it.optString("strength")) } }
    }
}

/** One package at home. The same product can be here several times, each with its own expiry date and count. */
@Entity(tableName = "packages", indices = [Index("upc"), Index("expiry")])
data class MedPackage(
    @PrimaryKey val id: String,
    val name: String,
    /** What's in it; empty for things like needles or test strips. */
    val ingredients: List<Ingredient> = emptyList(),
    /** Canada's Drug Identification Number: 8 digits, or empty. */
    val din: String = "",
    /** The product's barcode number, or empty. Never a pharmacy's own number. */
    val upc: String = "",
    /** File name in [Meds.pictures], or null. */
    val image: String? = null,
    val size: Double,
    @ColumnInfo(name = "quantity_left") val left: Double,
    val unit: String,
    /** The last day it's good, as an ISO date, which also sorts right as text. */
    val expiry: String,
    val lot: String = "",
    /** Low at this many or fewer. 0 turns the low mark off until it's empty. */
    @ColumnInfo(name = "low_at") val lowAt: Double,
    val notes: String = "",
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
    // When each reminder may come (again), epoch ms: 0 = not told yet, TOLD = told, else "Remind me in a week". Apart from
    // each other, so putting off a refill doesn't also silence the expiry.
    @ColumnInfo(name = "quiet_soon") val quietSoon: Long = 0,
    @ColumnInfo(name = "quiet_expired") val quietExpired: Long = 0,
    @ColumnInfo(name = "quiet_low") val quietLow: Long = 0,
    /** Other barcode numbers of the same product (its carton's, a newer box's), with spaces between them. */
    @ColumnInfo(defaultValue = "") val codes: String = "",
    /** Names it had before, or has elsewhere, one on each line: searching finds it by them too. */
    @ColumnInfo(name = "other_names", defaultValue = "") val otherNames: String = "",
    /** When it was discarded with its history kept for My stats, epoch ms; 0 for one that's here. Only the stats and the backup see those. */
    @ColumnInfo(defaultValue = "0") val gone: Long = 0,
    /** At least this many hours between two, as the person confirmed from the box or typed in; 0 = not set, so never asked. The same on every box of a product. */
    @ColumnInfo(name = "apart_hours", defaultValue = "0") val apart: Double = 0.0,
    /** At most this many in 24 hours, in the same way. */
    @ColumnInfo(name = "most_in_day", defaultValue = "0") val most: Double = 0.0,
    /** How the box puts [apart]: "every 4 to 6 hours". Empty when it was typed in. */
    @ColumnInfo(defaultValue = "") val directions: String = "",
) {
    /** Whether a scan of [gtin] means this product. */
    fun hasCode(gtin: String) = gtin.isNotEmpty() && (gtin == upc || gtin in codes.split(' '))

    /** Named [new] from now on, still found by its old name. */
    fun renamed(new: String) = if (new == name) this else copy(name = new, otherNames = (otherNames.lines() + name).filter { it.isNotBlank() && it != new }.distinct().joinToString("\n"))

    val expiryDate: LocalDate get() = LocalDate.parse(expiry)

    /** Days until its last good day: 0 on that day, negative once expired. */
    fun daysLeft(today: LocalDate): Long = ChronoUnit.DAYS.between(today, expiryDate)

    /** Expired from the day after the printed date. */
    fun isExpired(today: LocalDate) = daysLeft(today) < 0

    fun isSoon(today: LocalDate, days: Int) = daysLeft(today) in 0..days.toLong()

    val isLow get() = left <= lowAt

    /** Whether [other] is another package of the same product. */
    fun sameProduct(other: MedPackage) = id != other.id &&
        (other.hasCode(upc) || hasCode(other.upc) || (din.isNotEmpty() && din == other.din && size == other.size))
}

/** A reminder that came and isn't to come again. */
const val TOLD = Long.MAX_VALUE

/** Something that changed a package's count: [amount] used, or the count put right ([kind] CORRECTED, [amount] = the change). */
@Entity(
    tableName = "uses", indices = [Index("package_id")],
    foreignKeys = [ForeignKey(entity = MedPackage::class, parentColumns = ["id"], childColumns = ["package_id"], onDelete = ForeignKey.CASCADE)],
)
data class Use(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "package_id") val packageId: String,
    val amount: Double,
    val at: Long,
    val kind: String = USED,
) {
    companion object {
        const val USED = "used"
        const val CORRECTED = "corrected"
    }
}

/** Amounts as people write them. */
object Amounts {
    /** The units offered, most likely first. */
    val UNITS = listOf("tablets", "capsules", "mL", "g", "doses", "puffs", "drops", "patches", "sachets", "pens", "needles", "vials", "sensors", "pods", "pieces")

    /** What a product called [name] is counted in, when only its number is known: "Dexcom G7 Sensor" in sensors. */
    fun unitOf(name: String): String = when {
        Regex("""(?i)\bsensors?\b""").containsMatchIn(name) -> "sensors"
        Regex("""(?i)\bpods?\b""").containsMatchIn(name) -> "pods"
        Regex("""(?i)\bvials?\b""").containsMatchIn(name) -> "vials"
        else -> "pieces"
    }

    /** "12", "2.5": no needless zeros, two decimals at most. */
    fun show(v: Double): String = BigDecimal.valueOf(v).setScale(2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()

    /** What's typed, with a comma or a point; null when it isn't a number of 0 or more. */
    fun read(s: String): Double? = s.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() && it in 0.0..100_000.0 }

    /** "1 tablet", "2 tablets", "5 mL". */
    fun show(v: Double, unit: String): String = "${show(v)} ${unit(v, unit)}"

    fun unit(v: Double, unit: String): String = when {
        v != 1.0 || !unit.endsWith("s") -> unit
        unit == "patches" -> "patch"
        else -> unit.dropLast(1)
    }
}
