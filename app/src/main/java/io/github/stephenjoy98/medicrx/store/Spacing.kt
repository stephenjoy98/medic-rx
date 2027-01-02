package io.github.stephenjoy98.medicrx.store

import java.util.Locale

/** Why using some now is worth a question. Each says only what was noted and what the person's own box says; never how much to take. */
sealed interface TooSoon {
    /** [last] was less than [hours] ago. */
    data class Apart(val last: Use, val gap: Long, val hours: Double, val until: Long) : TooSoon
    /** With this one it's [total] in 24 hours, [before] of them already used, and the box says at most [most]. */
    data class Most(val before: Double, val total: Double, val most: Double) : TooSoon
    /** [last] was of [other], another medicine with [ingredient] in it. */
    data class Same(val last: Use, val other: MedPackage, val ingredient: String, val gap: Long) : TooSoon
}

/**
 * Compares what was used with the time between two that the person set, from their own box. Without that there are no questions at all.
 * Pure Kotlin; [packages] has the discarded ones too, as something used from a box that's gone was used all the same.
 */
class Spacing(packages: List<MedPackage>, uses: List<Use>) {
    private val products = Group.products(packages)
    private val productOf: Map<String, List<MedPackage>> = products.flatMap { l -> l.map { it.id to l } }.toMap()
    private val byId = packages.associateBy { it.id }
    private val used = uses.filter { it.kind == Use.USED && it.packageId in byId }.sortedWith(compareBy({ it.at }, { it.id }))

    /** The boxes of the same product as package [id]. */
    fun product(id: String): List<MedPackage> = productOf[id].orEmpty()

    /** How much of the product of package [id] was used in the 24 hours up to [at]. */
    fun inDay(id: String, at: Long): Double = product(id).map { it.id }.toSet().let { ids -> used.filter { it.packageId in ids && it.at > at - DAY && it.at <= at }.sumOf { it.amount } }

    /** What there is to ask when [amount] of package [id] is used at [at]. */
    fun check(id: String, amount: Double, at: Long): List<TooSoon> = check(id, amount, at, used.filter { it.at <= at })

    /** The same about [u], which was noted already. */
    fun check(u: Use): List<TooSoon> = check(u.packageId, u.amount, u.at, used.takeWhile { it.id != u.id })

    private fun check(id: String, amount: Double, at: Long, before: List<Use>): List<TooSoon> = buildList {
        val mine = product(id)
        val ids = mine.map { it.id }.toSet()
        val hours = hours(mine); val most = most(mine)
        // The rest of a dose from a second box, when the first ran out, isn't another one.
        val last = before.lastOrNull { it.packageId in ids && (it.packageId == id || at - it.at >= SAME_DOSE) }
        if (hours > 0 && last != null && at - last.at < hours * HOUR) add(TooSoon.Apart(last, at - last.at, hours, last.at + (hours * HOUR).toLong()))
        if (most > 0) before.filter { it.packageId in ids && it.at > at - DAY }.sumOf { it.amount }.let { if (it + amount > most) add(TooSoon.Most(it, it + amount, most)) }

        val inside = mine.flatMap { it.ingredients }.associateBy { plain(it.name) } - ""
        if (inside.isEmpty()) return@buildList
        for (u in before.asReversed()) {
            if (at - u.at >= LONGEST) break
            if (u.packageId in ids) continue
            val other = byId.getValue(u.packageId)
            val theirs = product(other.id)
            val shared = other.ingredients.firstNotNullOfOrNull { inside[plain(it.name)] } ?: continue
            if (at - u.at < maxOf(reach(mine), reach(theirs))) { add(TooSoon.Same(u, other, shared.name, at - u.at)); break }
        }
    }

    /** For how long one of [product] counts for another medicine with the same ingredient, in ms: as long as the person's own rules do. */
    private fun reach(product: List<MedPackage>): Double = if (most(product) > 0) DAY.toDouble() else hours(product) * HOUR

    companion object {
        const val HOUR = 3_600_000L
        private const val DAY = 24 * HOUR
        private const val SAME_DOSE = 10 * 60_000L

        /** The longest time between two that can be set, in hours. */
        const val MOST_HOURS = 168
        private const val LONGEST = MOST_HOURS * HOUR

        /** What's set for a product: on any of its boxes, as setting it writes all of them. */
        fun hours(product: List<MedPackage>): Double = product.maxOfOrNull { it.apart } ?: 0.0
        fun most(product: List<MedPackage>): Double = product.filter { it.most > 0 }.minOfOrNull { it.most } ?: 0.0

        /** "ACETAMINOPHEN (500 MG)" and "Acetaminophen" are one. */
        private fun plain(name: String) = name.lowercase(Locale.ROOT).substringBefore('(').trim()
    }
}
