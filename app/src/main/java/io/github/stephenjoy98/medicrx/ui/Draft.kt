package io.github.stephenjoy98.medicrx.ui

import io.github.stephenjoy98.medicrx.cloud.Listed
import io.github.stephenjoy98.medicrx.data.Prefs
import io.github.stephenjoy98.medicrx.lookup.Fact
import io.github.stephenjoy98.medicrx.lookup.Facts
import io.github.stephenjoy98.medicrx.store.Amounts
import io.github.stephenjoy98.medicrx.store.Ingredient
import io.github.stephenjoy98.medicrx.store.MedPackage
import io.github.stephenjoy98.medicrx.store.Meds
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import java.io.File
import java.time.LocalDate
import java.util.UUID

/** The fields that say under them where their value came from. */
enum class From { NAME, INGREDIENTS, EXPIRY, SIZE, DIN }

/** Boxes on the form that want the person's attention, and so are yellow. */
enum class Need { NAME, EXPIRY, SIZE, LEFT, DIN, LOT }

/** One of several boxes of a product that are added in one go: what differs from box to box. [left] is null while it's as many as are in a box; [printed] is how its date was printed, if it was read. */
data class EachBox(val expiry: LocalDate? = null, val lot: String = "", val printed: String? = null, val left: String? = null)

/**
 * A package as it's being checked or typed in. Numbers are kept as typed. [expiry] is null until it's read from the box or
 * picked: nothing ever fills it in with a guess.
 */
data class Draft(
    val id: String = UUID.randomUUID().toString(),
    /** The package being edited, null for a new one. */
    val editing: MedPackage? = null,
    /** Came from the camera, so there's something to check it against. */
    val scanned: Boolean = false,
    val name: String = "", val ingredients: List<Ingredient> = emptyList(),
    val din: String = "", val upc: String = "", val lot: String = "", val notes: String = "",
    /** How the lot was printed ("(L) 7K2041"), while nobody has said yet that it is the lot. */
    val lotAsk: String? = null,
    val expiry: LocalDate? = null,
    val size: String = "", val unit: String = Amounts.UNITS.first(), val left: String = "", val lowAt: String = Prefs.usualLow.value,
    /** Until "Left now" is typed in, it follows the package's size. */
    val leftTouched: Boolean = false,
    val picture: File? = null,
    /** Health Canada hadn't answered about the DIN when the scan ended, so the form asks again by itself. */
    val askDin: Boolean = false,
    val from: Map<From, String> = emptyMap(),
    val changed: Boolean = false,
    /** What the shared list says about it, to see what the person put right. */
    val listed: Listed? = null,
    /** The other barcodes on the box that are this product's too. */
    val codes: List<String> = emptyList(),
    /** Several boxes at once: then these have the dates, lots and counts, and [expiry], [lot] and [left] aren't used. */
    val boxes: List<EachBox> = emptyList(),
    /** Hours between two and the most in 24 hours, 0 when not set, and how the box puts it. */
    val apart: Double = 0.0, val most: Double = 0.0, val directions: String = "",
) {
    val sizeValue get() = Amounts.read(size)?.takeIf { it > 0 }
    val leftValue get() = Amounts.read(left)
    val lowValue get() = if (lowAt.isBlank()) 0.0 else Amounts.read(lowAt)
    val tooMany get() = (leftValue ?: 0.0) > (sizeValue ?: Double.MAX_VALUE)
    /** What's left in box [b], null when it isn't a number or more than fits. */
    fun leftIn(b: EachBox): Double? = Amounts.read(b.left ?: size)?.takeIf { it <= (sizeValue ?: Double.MAX_VALUE) }

    val dinOk get() = din.isEmpty() || (din.length == 8 && din.all { it in '0'..'9' })

    /** What may go to the shared list: about the product, nothing about this package. */
    val facts get() = Facts(name, ingredients, sizeValue, unit, din)

    /** What's different here from the shared list. */
    val corrected: List<Fact> get() = listed?.let { l -> facts.texts().filter { (f, v) -> l.texts[f]?.let { Facts.plain(f, it) == Facts.plain(f, v) } != true }.keys.toList() }.orEmpty()

    val needs: Set<Need> get() = buildSet {
        if (name.isBlank()) add(Need.NAME)
        if (if (boxes.isEmpty()) expiry == null else boxes.any { it.expiry == null }) add(Need.EXPIRY)
        if (sizeValue == null) add(Need.SIZE)
        // Without a size, "Left now" is empty too, but only as it follows it.
        else if (if (boxes.isEmpty()) leftValue == null else boxes.any { leftIn(it) == null }) add(Need.LEFT)
        if (!dinOk) add(Need.DIN)
        if (boxes.isEmpty() && lotAsk != null && lot.isNotBlank()) add(Need.LOT)
    }

    /** Everything a package can't do without is there. */
    val canSave: Boolean get() = name.isNotBlank() && sizeValue != null && lowValue != null && dinOk &&
        if (boxes.isEmpty()) expiry != null && leftValue != null && !tooMany else boxes.all { it.expiry != null && leftIn(it) != null }

    /** A package for each box, or the one there is. */
    fun toPackages(): List<MedPackage> = if (boxes.isEmpty()) listOf(toPackage()) else boxes.mapIndexed { i, b ->
        copy(id = if (i == 0) id else UUID.randomUUID().toString(), expiry = b.expiry, lot = b.lot, left = b.left ?: size, boxes = emptyList()).toPackage()
    }

    fun toPackage(): MedPackage {
        val now = System.currentTimeMillis()
        val date = checkNotNull(expiry).toString()
        val old = editing
        val p = MedPackage(
            id = id, name = name.trim(), ingredients = ingredients, din = din, upc = upc.trim(),
            image = if (picture == null) null else old?.image, size = checkNotNull(sizeValue), left = checkNotNull(leftValue), unit = unit, expiry = date, lot = lot.trim(),
            lowAt = checkNotNull(lowValue), notes = notes.trim(), codes = codes.filter { it != upc.trim() }.distinct().joinToString(" "), otherNames = old?.otherNames.orEmpty(), createdAt = old?.createdAt ?: now, updatedAt = now,
            apart = apart, most = most, directions = if (apart > 0) directions else "",
        )
        // A new date is told about anew; the same one isn't told twice. The same goes for the low level.
        return if (old == null) p else p.copy(
            quietSoon = if (old.expiry == date) old.quietSoon else 0, quietExpired = if (old.expiry == date) old.quietExpired else 0,
            quietLow = if (p.isLow) old.quietLow else 0,
        )
    }

    companion object {
        fun of(p: MedPackage) = Draft(
            id = p.id, editing = p, name = p.name, ingredients = p.ingredients, din = p.din, upc = p.upc, lot = p.lot,
            notes = p.notes, expiry = p.expiryDate, size = Amounts.show(p.size), unit = p.unit, left = Amounts.show(p.left),
            lowAt = Amounts.show(p.lowAt), leftTouched = true, picture = Meds.picture(p), codes = p.codes.split(' ').filter { it.isNotEmpty() },
            apart = p.apart, most = p.most, directions = p.directions,
        )
    }
}

/** The draft on the "New package" page. Held here, so turning the phone doesn't lose it. */
object Drafts {
    val current = MutableStateFlow<Draft?>(null)

    /** Applies an edit by the person: the values are theirs now, so "From the barcode" goes from the [touched] field. */
    fun edit(touched: From? = null, change: Draft.() -> Draft) = current.update { d ->
        d?.change()?.let { it.copy(changed = true, from = if (touched == null) it.from else it.from - touched) }
    }
}
