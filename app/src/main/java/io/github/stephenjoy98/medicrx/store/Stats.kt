package io.github.stephenjoy98.medicrx.store

import java.time.Instant
import java.time.LocalDate
import java.time.Period
import java.time.ZoneId

/**
 * One that was used: from [start] until the next of its product was, or still in use. [days] is null for that one, when several were used at
 * once, and when it's so long that one in between was most likely never noted ([unsure]).
 */
data class Span(val use: Use, val pack: MedPackage, val start: Long, val end: Long?, val unsure: Boolean, private val typical: Long?) {
    val days: Double? = if (end == null || unsure || use.amount != 1.0) null else (end - start) / DAY_MS

    /** Until when it's drawn: an [unsure] one as long as they usually last, with nothing noted after that. */
    fun drawnTo(now: Long): Long = if (unsure && typical != null) minOf(end ?: now, start + typical) else end ?: now
}

/** A lot of a [Lasting] product: how many were used of it, and how long each that's known of lasted. */
data class LotStat(val lot: String, val pack: MedPackage, val used: Double, val days: List<Double>) {
    val average: Double? = days.ifEmpty { null }?.average()
}

/** A product that's used one at a time, each until the next: pods, sensors, vials, pens. [spans] are oldest first. */
data class Lasting(val packages: List<MedPackage>, val spans: List<Span>) {
    val face: MedPackage = packages.maxBy { it.updatedAt }
    val picture: MedPackage = if (face.image != null) face else packages.firstOrNull { it.image != null } ?: face
    val unit: String get() = face.unit
    val used: Double = spans.sumOf { it.use.amount }
    val days: List<Double> = spans.mapNotNull { it.days }
    val average: Double? = days.ifEmpty { null }?.average()
    val lots: List<LotStat> = spans.groupBy { it.pack.lot.trim() }.map { (lot, l) -> LotStat(lot, l.last().pack, l.sumOf { it.use.amount }, l.mapNotNull { it.days }) }
}

/** What's counted but doesn't last, such as tablets: how many were used of how many products. */
data class Counted(val unit: String, val used: Double, val products: Int)

/** Everything on the page My stats, worked out from what was noted. Pure, so it can be tested. */
class Stats(packages: List<MedPackage>, uses: List<Use>, now: Long) {
    /** The first thing that was noted, or null when there's nothing. */
    val since: Long?
    val lasting: List<Lasting>
    val counted: List<Counted>
    val packagesAdded: Int = packages.size
    val lots: Int = Group.products(packages).sumOf { p -> p.map { it.lot.trim() }.filter { it.isNotEmpty() }.toSet().size }

    init {
        // A correction says the count was off, not that something was used.
        val used = uses.filter { it.kind == Use.USED && it.amount > 0 && it.at <= now }.sortedWith(compareBy({ it.at }, { it.id })).groupBy { it.packageId }
        since = (packages.map { it.createdAt } + used.values.flatten().map { it.at }).minOrNull()
        val products = Group.products(packages).map { p -> p to p.flatMap { one -> used[one.id].orEmpty().map { it to one } }.sortedWith(compareBy({ it.first.at }, { it.first.id })) }.filter { it.second.isNotEmpty() }
        val (last, count) = products.partition { it.first[0].unit in LASTING }
        lasting = last.map { (p, l) -> Lasting(p, spans(l, now)) }.sortedWith(compareBy({ LASTING.indexOf(it.unit) }, { it.face.name.lowercase() }))
        counted = count.groupBy { it.first[0].unit }.map { (unit, l) -> Counted(unit, l.sumOf { (_, u) -> u.sumOf { it.first.amount } }, l.size) }.sortedByDescending { it.used }
    }

    private fun spans(l: List<Pair<Use, MedPackage>>, now: Long): List<Span> {
        val ends = l.indices.map { i -> l.getOrNull(i + 1)?.first?.at }
        val long = l.indices.mapNotNull { i -> ends[i]?.takeIf { l[i].first.amount == 1.0 }?.minus(l[i].first.at) }.sorted()
        // With fewer there's no telling what's usual.
        val typical = if (long.size < 3) null else long[(long.size - 1) / 2]
        val most = typical?.times(MOST.getValue(l[0].second.unit))
        return l.mapIndexed { i, (u, p) -> Span(u, p, u.at, ends[i], most != null && (ends[i] ?: now) - u.at > most, typical) }
    }

    companion object {
        /** In the order of their columns. */
        val LASTING = listOf("pods", "sensors", "vials", "pens")

        /** How many times longer than usual one can have lasted. Pods and sensors stop by themselves, so twice as long is one that wasn't noted. */
        private val MOST = mapOf("pods" to 1.8, "sensors" to 1.8, "vials" to 2.5, "pens" to 2.5)

        /** "2 months, 18 days", "5 days", "Less than a day". */
        fun howLong(from: Long, now: Long, zone: ZoneId): String {
            fun day(ms: Long): LocalDate = Instant.ofEpochMilli(ms).atZone(zone).toLocalDate()
            val p = Period.between(day(from), day(now))
            fun n(v: Int, what: String) = if (v == 0) null else "$v $what${if (v == 1) "" else "s"}"
            return listOfNotNull(n(p.years, "year"), n(p.months, "month"), n(p.days, "day")).take(2).joinToString(", ").ifEmpty { "Less than a day" }
        }
    }
}

const val DAY_MS = 86_400_000.0
