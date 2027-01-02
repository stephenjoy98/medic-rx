package io.github.stephenjoy98.medicrx.scan

import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** One line of print and where it is in the picture, in pixels. */
data class Print(val text: String, val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val height get() = bottom - top
    val middle get() = (top + bottom) / 2
}

/**
 * Puts together what belongs together on a box but is read as separate lines, by where it's printed, so [LabelText] can read it:
 *
 *     LOT:   497090          20  coated caplets
 *            2028-JA             safety sealed
 *     EXP:
 *
 * The values are stamped on later, so they're often not level with their words. When a column of words has as many values
 * beside it, they go together in that order; otherwise only a value level with its word counts. A word without a sure
 * value gets none, rather than whichever line was read next. Pure Kotlin, no Android.
 */
object Layout {
    private val HEADING = Regex("""^(?:EXP(?:IRY|IRES|IRATION|IRE)?(?:\s+DATE)?|USE\s+BY|BEST\s+BEFORE|LOT|BATCH|MFG|MFD|MAN|FAB|PROD|\(L\))(?:\s*(?:NO|NUMBER|#|DATE))?[\s.:#]*$""")
    private val NUMBER = Regex("""^\d{1,4}$""")
    private val COUNTED = Regex("""^(?:[A-Z-]+[®™©]*\s+){0,2}(?:${LabelText.COUNTED})\b""")
    /** A number with one word after it, which may be a name for the tablets. */
    private val NAMED = Regex("""^\d{2,4}\s+([A-Z-]{3,})[®™]?$""")
    private val NOT_COUNT = Regex("""MCG|UNITS?|MMOL|HOURS?|HRS?|HEURES?|DAYS?|JOURS?|NIGHTS?|NUITS?|WEEKS?|SEMAINES?|MONTHS?|MOIS|YEARS?|ANS|DOSES?|MIN|MINUTES?|TIMES|FOIS""")
    private val ONLY = Regex("""^(?:${LabelText.COUNTED})$""")
    /** What makes the number beside it a strength. */
    private val STRENGTH = Regex("""^(?:MG|MCG|UG|G|ML|IU|UNITS?|MM|CM|%)(?![A-Z])""")

    private val EXPIRES = Regex("""^(?:EXP|USE|BEST)""")
    private val LOT = Regex("""^(?:LOT|BATCH|\(L\))""")
    private val MADE = Regex("""^(?:MFG|MFD|MAN|FAB|PROD|MADE|MANUF[A-Z]*)\b""")
    private val NUMBERED = Regex("""^[A-Z0-9-]{4,20}$""")

    /** Stands where a word has no sure value: with something after it, [LabelText] doesn't look on the next line. */
    private const val NONE = " ?"

    /** All of [prints] as text for [LabelText.read], one line each, with the values after their words. */
    fun text(prints: List<Print>): String {
        val all = prints.map { it.copy(text = it.text.trim().uppercase()) }.filter { it.text.isNotEmpty() }
        val headings = all.filter { HEADING.matches(it.text) }
        val others = whole(all - headings.toSet())
        val values = values(headings, others).mapValues { (_, v) -> v.copy(text = closed(v.text)) }.toMutableMap()
        val away = away(headings, others, values)
        away?.second?.let { (word, number) -> values[word] = number }
        val lines = all.map { p -> if (p in headings) p.text + (values[p]?.let { " " + it.text } ?: NONE) else p.text }
        return (lines + counts(all) + listOfNotNull(away?.first ?: later(all)?.let { LabelText.LATER + it.second })).joinToString("\n")
    }

    /**
     * A date printed away from its word, as on a bottle whose label has "LOT" and "EXP" in one corner and what's printed later in
     * another. It has to be the only date in view, with a word for expiry that has no value and none for when it was made. That's not
     * sure enough to use, so [LabelText.read] gives it as a question. With it, when "LOT" has no value either, the one number printed
     * right above or below the date: the person is asked about a lot anyway.
     */
    private fun away(headings: List<Print>, others: List<Print>, values: Map<Print, Print>): Pair<String, Pair<Print, Print>?>? {
        if (headings.any { MADE.containsMatchIn(it.text) } || others.any { MADE.containsMatchIn(it.text) }) return null
        if (headings.none { EXPIRES.containsMatchIn(it.text) && it !in values }) return null
        // Printed with room between the figures, it's read with spaces.
        fun plain(p: Print) = p.text.replace('Ø', '0').let { t -> if (t.all { it.isDigit() || it in " /.-" }) t.replace(" ", "") else t }
        val dates = others.filter { p -> p !in values.values && LabelText.date(plain(p))?.second == plain(p) }
        val date = dates.singleOrNull() ?: return null
        val number = others.filter { p ->
            p != date && p !in values.values && NUMBERED.matches(plain(p)) && plain(p).any(Char::isDigit) && p.left < date.right && p.right > date.left &&
                abs(p.middle - date.middle) <= 2 * max(p.height, date.height) && min(p.height, date.height) * 2 >= max(p.height, date.height)
        }.singleOrNull()
        val lot = headings.singleOrNull { LOT.containsMatchIn(it.text) && it !in values }
        return LabelText.AWAY + plain(date) to if (number != null && lot != null) lot to number.copy(text = plain(number)) else null
    }

    private val WHOLE_DATE = Regex("""(?<!\d)20\d\d[-./]\d\d[-./]\d\d(?!\d)""")
    private val WORD = Regex("""\b(?:EXP(?:IRY|IRES|IRATION|IRE)?|USE BY|BEST BEFORE)\b""")

    /**
     * The later of two dates printed together, with its line. Medical devices have pictures in place of words: a factory for when it was made,
     * an hourglass for the expiry date. The camera's reader doesn't see those, so this is only ever a question. The two have to be whole
     * dates of the same print near each other, the earlier one past and the later one to come, with no other date and no word for expiry in view.
     */
    private fun later(all: List<Print>, today: LocalDate = LocalDate.now()): Pair<Print, String>? {
        if (all.any { WORD.containsMatchIn(it.text) || "(17)" in it.text }) return null
        val dates = all.flatMap { p -> WHOLE_DATE.findAll(p.text).mapNotNull { m -> LabelText.date(m.value)?.let { Triple(p, it.first, m.value) } } }.distinctBy { it.second }.sortedBy { it.second }
        val (a, b) = dates.takeIf { it.size == 2 } ?: return null
        val high = max(a.first.height, b.first.height)
        val apart = max(max(a.first.left - b.first.right, b.first.left - a.first.right), max(a.first.top - b.first.bottom, b.first.top - a.first.bottom))
        return (b.first to b.third).takeIf { a.second <= today && b.second > today && min(a.first.height, b.first.height) * 3 >= high * 2 && apart <= 6 * high }
    }

    /** [prints] with a single letter that stands apart put back with the number left of it ("10523", "K"), as stamps leave much room. */
    private fun whole(prints: List<Print>): List<Print> {
        val used = mutableSetOf<Print>()
        val out = prints.map { v ->
            val end = if (v.text.length < 5 || v.text.none(Char::isDigit)) null else prints.firstOrNull { e -> e.text.length == 1 && e.text[0].isLetterOrDigit() && e.left - v.right in -v.height / 4..2 * v.height && abs(e.middle - v.middle) <= v.height * 0.6f }
            if (end == null) v else { used += end; Print("${v.text} ${end.text}", v.left, v.top, end.right, v.bottom) }
        }
        return out - used
    }

    /** "1 0 5 2 3 K", "10523 K" and "1052 3K" → "10523K". A date that can be read as it is stays so. */
    private fun closed(s: String): String {
        val parts = s.split(' ')
        return if (parts.size < 2 || LabelText.date(s) != null || parts.none { it.length == 1 } && !Regex("\\d[A-Z]").matches(parts.last()) || parts.any { p -> p.any { !it.isLetterOrDigit() && it !in "-/." } }) s else s.replace(" ", "")
    }

    /**
     * [before] without what was made of the same letters as something in [anew], which was read off a stamp drawn again. The two seldom have
     * the very same place, so it's enough that the middle of one is within the other.
     */
    fun without(before: List<Print>, anew: List<Print>): List<Print> = before.filter { p -> anew.none { it.left < p.right && p.left < it.right && (p.middle in it.top..it.bottom || it.middle in p.top..p.bottom) } }

    private val DIN = Regex("""\bDIN\b(?!-)""")
    private val AMOUNT = Regex("""^\d{1,4}\s+(?:[A-Z-]+\s+){0,2}(?:${LabelText.COUNTED})\b|^\d{2,4}\s?(?:ML|G)$|^(?:${LabelText.PACKED})""")

    /** Where the words for each thing are, read or not: the DIN, the lot and the expiry date with what's beside them, and the count. */
    fun seen(prints: List<Print>): Map<Look, Print> {
        val all = prints.map { it.copy(text = LabelText.units(it.text.trim().uppercase())) }.filter { it.text.isNotEmpty() }
        val headings = all.filter { HEADING.matches(it.text) }
        val values = values(headings, all - headings.toSet())
        /** The word of [kind], also when its value is on the same line. Not "BEST BEFORE BED". */
        fun word(kind: Regex) = all.firstOrNull { p -> kind.containsMatchIn(p.text) && (p in headings || heading(p.text.split(' ')) > 0 && (p.text.any(Char::isDigit) || p.text[0] !in "BU")) }
        fun Print.with(v: Print?) = if (v == null) this else copy(left = min(left, v.left), top = min(top, v.top), right = max(right, v.right), bottom = max(bottom, v.bottom))
        val found = mutableMapOf<Look, Print>()
        all.firstOrNull { DIN.containsMatchIn(it.text) }?.let { found[Look.DIN] = it }
        word(LOT)?.let { found[Look.LOT] = it.with(values[it]) }
        word(EXPIRES)?.let { found[Look.EXPIRY] = it.with(values[it]) }
        if (Look.EXPIRY !in found) later(all)?.let { found[Look.EXPIRY] = it.first }
        val amount = all.firstOrNull { AMOUNT.containsMatchIn(it.text) }
            ?: all.filter { NUMBER.matches(it.text) }.firstOrNull { n -> besides(listOf(n) + all.filter { it != n && !NUMBER.matches(it.text) }).isNotEmpty() }
        amount?.let { found[Look.SIZE] = it }
        return found
    }

    /** The words ("LOT:", "EXP:") in [prints] when one of them has no value: there may be a stamp that wasn't read ([Stamp]). */
    fun unanswered(prints: List<Print>): List<Print> {
        val all = prints.map { it.copy(text = it.text.trim().uppercase()) }
        val headings = all.filter { HEADING.matches(it.text) }
        val values = values(headings, all - headings.toSet())
        // Words of the same column only, as the stamp is beside those.
        return columns(headings).firstOrNull { c -> c.any { it !in values } }.orEmpty()
    }

    /**
     * The words to look beside for a stamp: those of [unanswered], else a column with "LOT" in it, as what the text reader made of the
     * stamp may be wrong.
     */
    fun words(prints: List<Print>): List<Print> = unanswered(prints).ifEmpty {
        columns(prints.map { it.copy(text = it.text.trim().uppercase()) }.filter { HEADING.matches(it.text) }).firstOrNull { c -> c.any { LOT.containsMatchIn(it.text) } }.orEmpty()
    }

    /** How many of the first [words] of a line are a heading ("LOT:" of "LOT: 497090"), 0 for none or when the line is no more than that. */
    fun heading(words: List<String>): Int = (words.size - 1 downTo 1).firstOrNull { HEADING.matches(words.take(it).joinToString(" ").trim().uppercase()) } ?: 0

    private fun values(headings: List<Print>, others: List<Print>): Map<Print, Print> {
        val found = mutableMapOf<Print, Print>()
        for (column in columns(headings)) {
            val beside = beside(column, others)
            if (beside.size == column.size && column.zip(beside).all { (h, v) -> abs(h.middle - v.middle) <= max(h.height, v.height) }) found += column.zip(beside)
            else for (h in column) beside.singleOrNull { abs(h.middle - it.middle) <= min(h.height, it.height) / 2 }?.let { found[h] = it }
        }
        // Under its word instead, as in a small table with the words on top. Never one that's taken.
        for (h in headings) if (h !in found) {
            val under = (others + headings).filter { it != h && it.top >= h.middle && it.top - h.bottom <= h.height && it.left < h.right && it.right > h.left }.minByOrNull { it.top }
            if (under != null && under !in headings && under !in found.values && beside(listOf(h), others).none { abs(h.middle - it.middle) <= h.height / 2 }) found[h] = under
        }
        // One value for two words is nobody's.
        return found.filterValues { v -> found.values.count { it == v } == 1 }
    }

    /** Words printed under each other, top to bottom. */
    private fun columns(headings: List<Print>): List<List<Print>> {
        val columns = mutableListOf<MutableList<Print>>()
        for (h in headings.sortedBy { it.top }) {
            val c = columns.firstOrNull { c -> c.last().let { abs(it.left - h.left) <= 2 * h.height && h.top >= it.middle && h.top - it.bottom <= 4 * h.height } }
            if (c != null) c += h else columns += mutableListOf(h)
        }
        return columns
    }

    /** The column of values right of [column], top to bottom: the nearest line with a digit, and those that start where it does. */
    private fun beside(column: List<Print>, others: List<Print>): List<Print> {
        val h = column.maxOf { it.height }
        val right = column.maxOf { it.right }
        val near = others.filter { v ->
            v.text.any(Char::isDigit) && v.left >= right - h / 2 && v.left - right <= 12 * h && v.middle in column.first().top - h..column.last().bottom + h
        }
        val first = near.minByOrNull { it.left } ?: return emptyList()
        return near.filter { it.left - first.left <= 2 * max(h, first.height) }.sortedBy { it.middle }
    }

    /** "20" in big print with "coated caplets" beside or under it → "20 COATED CAPLETS". */
    private fun counts(prints: List<Print>): List<String> = prints.map { it.copy(text = LabelText.units(it.text)) }.let { split(it) + besides(it) }

    /** "120 FaciliT" with "comprimés" right above or below it → "120 FACILIT TABLETS". Not "24 hour" or "50 mg". */
    private fun split(all: List<Print>): List<String> = all.filter { n -> NAMED.find(n.text)?.let { m -> !NOT_COUNT.matches(m.groupValues[1]) && !COUNTED.containsMatchIn(m.groupValues[1]) } == true }.mapNotNull { n ->
        all.singleOrNull { u -> ONLY.matches(u.text) && u.left < n.right && u.right > n.left && (abs(n.top - u.bottom) <= n.height / 2 || abs(u.top - n.bottom) <= n.height / 2) }?.let { "${n.text} ${it.text}" }
    }

    private fun besides(all: List<Print>): List<String> = all.filter { NUMBER.matches(it.text) }.mapNotNull { n ->
        val beside = all.filter { it != n && it.middle in n.top..n.bottom && it.left >= n.right - n.height / 4 && it.left - n.right <= n.height }
        val under = all.filter { it != n && it.top >= n.middle && it.top - n.bottom <= n.height / 2 && it.left < n.right && it.right > n.left }
        // "50 mg" with "tablets" near it is how strong they are.
        if ((beside + under).any { STRENGTH.containsMatchIn(it.text) }) null
        else (beside + under).distinct().singleOrNull { COUNTED.containsMatchIn(it.text) }?.let { "${n.text} ${it.text}" }
    }
}
