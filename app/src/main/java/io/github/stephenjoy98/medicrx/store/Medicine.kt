package io.github.stephenjoy98.medicrx.store

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** One package at home. The same product can be here several times, each with its own expiry date and count. */
@Entity(tableName = "packages", indices = [Index("upc"), Index("expiry")])
data class MedPackage(
    @PrimaryKey val id: String,
    val name: String,
    val ingredient: String = "",
    val strength: String = "",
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
    // What the person was already told, so each reminder comes once (see remind/Reminders).
    @ColumnInfo(name = "told_soon") val toldSoon: Boolean = false,
    @ColumnInfo(name = "told_expired") val toldExpired: Boolean = false,
    @ColumnInfo(name = "told_low") val toldLow: Boolean = false,
    /** "Remind me in a week": quiet until then (epoch ms). */
    @ColumnInfo(name = "quiet_until") val quietUntil: Long = 0,
) {
    val expiryDate: LocalDate get() = LocalDate.parse(expiry)

    /** Days until its last good day: 0 on that day, negative once expired. */
    fun daysLeft(today: LocalDate): Long = ChronoUnit.DAYS.between(today, expiryDate)

    /** Expired from the day after the printed date. */
    fun isExpired(today: LocalDate) = daysLeft(today) < 0

    fun isSoon(today: LocalDate, days: Int) = daysLeft(today) in 0..days.toLong()

    val isLow get() = left <= lowAt

    /** Whether [other] is another package of the same product. */
    fun sameProduct(other: MedPackage) = id != other.id &&
        ((upc.isNotEmpty() && upc == other.upc) || (din.isNotEmpty() && din == other.din && size == other.size))
}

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
    val UNITS = listOf("tablets", "capsules", "mL", "g", "doses", "puffs", "drops", "patches", "sachets", "pieces")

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
