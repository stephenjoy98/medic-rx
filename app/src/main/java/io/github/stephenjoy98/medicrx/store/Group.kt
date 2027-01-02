package io.github.stephenjoy98.medicrx.store

import java.time.LocalDate

/**
 * The packages of one product, soonest expiry first, which share a card in the list. Expired ones are a group of their own: they're to be discarded,
 * and what's in them doesn't count as something to use.
 *
 * @param replaced these have expired and there are good ones of the same product, so nothing is running low here
 */
data class Group(val packages: List<MedPackage>, private val replaced: Boolean = false) {
    /** Stays the same while packages are added or used. */
    val key: String = packages.minWith(compareBy({ it.createdAt }, { it.id })).id

    /** The one with the newest details: its name is the card's. */
    val face: MedPackage = packages.maxBy { it.updatedAt }
    val picture: MedPackage = if (face.image != null) face else packages.firstOrNull { it.image != null } ?: face
    val left: Double = packages.sumOf { it.left }
    val size: Double = packages.sumOf { it.size }
    val unit: String get() = face.unit

    /** Those with something in them; the first is the one that expires first. */
    val usable: List<MedPackage> = packages.filter { it.left > 0 }

    /** What the card and a reminder are about: an empty package has nothing left to expire. */
    val first: MedPackage = usable.firstOrNull() ?: packages.first()

    /** Low is about all of them together, at the highest of their levels. */
    val lowAt: Double = packages.maxOf { it.lowAt }
    val isLow: Boolean get() = !replaced && left <= lowAt

    /** When it was last told that they run low, or is to be told again: as [MedPackage.quietLow], the latest of them. */
    val quietLow: Long = packages.maxOf { it.quietLow }

    companion object {
        /** All packages in groups. Two belong together by a barcode number, or by DIN and size; so do two that each belong with a third. */
        fun of(all: List<MedPackage>, today: LocalDate): List<Group> {
            return products(all).flatMap { same ->
                val (gone, good) = same.partition { it.isExpired(today) }
                listOfNotNull(gone.ifEmpty { null }?.let { Group(it, replaced = good.isNotEmpty()) }, good.ifEmpty { null }?.let { Group(it) })
            }
        }

        /** [all] by product, each soonest expiry first. */
        fun products(all: List<MedPackage>): List<List<MedPackage>> {
            val order = compareBy<MedPackage>({ it.expiry }, { it.createdAt }, { it.id })
            val rest = all.sortedWith(order).toMutableList()
            return buildList {
                while (rest.isNotEmpty()) {
                    val same = mutableListOf(rest.removeAt(0))
                    var i = 0
                    while (i < same.size) {
                        // Amounts in different units can't be added up.
                        val more = rest.filter { it.unit == same[i].unit && it.sameProduct(same[i]) }
                        same += more; rest -= more.toSet(); i++
                    }
                    add(same.sortedWith(order))
                }
            }
        }

        /** The group [p] is in. */
        fun with(p: MedPackage, all: List<MedPackage>, today: LocalDate): Group = of(all, today).firstOrNull { g -> g.packages.any { it.id == p.id } } ?: Group(listOf(p))
    }
}
