package io.github.stephenjoy98.medicrx.store

import java.text.Collator

/** What the list can be sorted by; [ways] are the words for its own way round and for the reverse, [lines] the same as said above the list. */
enum class SortBy(val label: String, val ways: Pair<String, String>, val lines: Pair<String, String>) {
    EXPIRY("Expiry date", "Soonest first" to "Latest first", "Soonest expiry first" to "Latest expiry first"),
    NAME("Name", "A to Z" to "Z to A", "Name, A to Z" to "Name, Z to A"),
    ADDED("Date added", "Newest first" to "Oldest first", "Newest first" to "Oldest first"),
}

/** The list's order: [by] what, and whether that's [reversed]. Kept as [key]. */
data class Order(val by: SortBy = SortBy.EXPIRY, val reversed: Boolean = false) {
    val way get() = if (reversed) by.ways.second else by.ways.first
    val line get() = if (reversed) by.lines.second else by.lines.first
    val key get() = by.name + if (reversed) " reversed" else ""

    /** After a tap on [on]: the one already picked is reversed, another one starts its own way round. */
    fun tapped(on: SortBy) = if (on == by) copy(reversed = !reversed) else Order(on)

    /** [packages] in this order. Among equals the soonest expiry always comes first, whichever way round: that one should be used first. */
    fun sort(packages: List<MedPackage>): List<MedPackage> {
        // As people read names: capitals and accents don't matter.
        val letters = Collator.getInstance().apply { strength = Collator.PRIMARY }
        val first: Comparator<MedPackage> = when (by) {
            SortBy.EXPIRY -> compareBy { it.expiryDate }
            SortBy.NAME -> Comparator { a, b -> letters.compare(a.name, b.name) }
            SortBy.ADDED -> compareByDescending { it.createdAt }
        }
        return packages.sortedWith((if (reversed) first.reversed() else first).thenBy { it.expiryDate }.then { a, b -> letters.compare(a.name, b.name) })
    }

    /** [groups] in this order: each by its soonest date, and by when its newest package was added. */
    fun sortGroups(groups: List<Group>): List<Group> {
        val of = groups.associateBy { it.key }
        return sort(groups.map { g -> g.face.copy(id = g.key, expiry = g.first.expiry, createdAt = g.packages.maxOf { it.createdAt }) }).map { of.getValue(it.id) }
    }

    companion object {
        /** The order kept as [key]; the usual one for anything else. */
        fun of(key: String?): Order = SortBy.entries.firstOrNull { it.name == key?.substringBefore(' ') }?.let { Order(it, key!!.endsWith(" reversed")) } ?: Order()
    }
}
