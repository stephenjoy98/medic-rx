package io.github.stephenjoy98.medicrx.scan

import io.github.stephenjoy98.medicrx.lookup.Titles
import java.time.LocalDate
import java.time.YearMonth

/** What was read from the words printed on a package. [expiryText] is the date exactly as printed. */
data class Label(
    val expiry: LocalDate? = null, val expiryText: String? = null,
    /** What may be the lot, and all of it as printed: "(L) 7K2041". The person is asked whether it is. */
    val lot: String? = null, val lotText: String? = null,
    val din: String? = null,
    /** How many are in the package, with their unit: "80 TABLETS". */
    val size: Pair<Double, String>? = null,
)

/**
 * Finds the expiry date, lot, DIN and package size in the text the camera read. **It never guesses**: a date counts only when it's next to
 * a word for expiry and can be read in one way. "03/04/2028" (March or April?) and "09/28" (year or day?) are left for the
 * person to pick. Pure Kotlin, no Android.
 */
object LabelText {
    private val EXPIRY = Regex("""\b(?:EXP(?:IRY|IRES|IRATION|IRE)?(?:\s+DATE)?|USE\s+BY|BEST\s+BEFORE)\b[\s.:/]*(?:EXP\b[\s.:]*)?""")

    /** Words that start something other than the expiry date: what follows them isn't it. */
    private val OTHER = Regex("""\b(?:LOT|BATCH|MFG|MFD|MAN|FAB|PROD|DIN|NPN|UPC|SN)\b|\(L\)""")

    /** After LOT or BATCH, "(L)" or "L:" anywhere, or a bare L that starts a line with something long enough to be a number. */
    private val LOT = Regex("""(?:\b(?:LOT|BATCH)(?:\s*(?:NO|NUMBER|#))?[\s.:#]*|\(L\)[\s.:]*|(?<![A-Z0-9])L\s?:\s*|^L\s+(?=[A-Z0-9-]{5}))([A-Z0-9][A-Z0-9-]{2,19})\b""")

    /** DIN-HM (homeopathic) and NPN numbers are in other registers, so only a plain DIN counts. */
    private val DIN = Regex("""\bDIN(?![A-Z-])[\s.:#]*(\d{8})(?!\d)""")

    /** Health Canada's two-letter months, the same in English and French, and the usual names. */
    private val MONTHS: Map<String, Int> = buildMap {
        listOf("JA", "FE", "MR", "AL", "MA", "JN", "JL", "AU", "SE", "OC", "NO", "DE").forEachIndexed { i, m -> put(m, i + 1) }
        listOf("JAN", "FEB", "MAR", "APR", "MAY", "JUN", "JUL", "AUG", "SEP", "OCT", "NOV", "DEC").forEachIndexed { i, m -> put(m, i + 1) }
        listOf("JANUARY", "FEBRUARY", "MARCH", "APRIL", "MAY", "JUNE", "JULY", "AUGUST", "SEPTEMBER", "OCTOBER", "NOVEMBER", "DECEMBER")
            .forEachIndexed { i, m -> put(m, i + 1) }
        put("SEPT", 9)
    }
    private val NAME = MONTHS.keys.sortedByDescending { it.length }.joinToString("|")
    private const val SEP = """[\s./·–—-]*"""
    private const val END = """(?![A-Z0-9])"""

    private val YEAR_NAME = Regex("""^(20\d\d)$SEP($NAME)(?:$SEP(\d{1,2}))?$END""")
    private val NAME_YEAR = Regex("""^($NAME)$SEP(20\d\d)$END""")
    private val DAY_NAME_YEAR = Regex("""^(\d{1,2})$SEP($NAME)$SEP(20\d\d)$END""")
    private val NAME_DAY_YEAR = Regex("""^($NAME)$SEP(\d{1,2})[\s./,-]+(20\d\d)$END""")
    private val YEAR_MONTH_DAY = Regex("""^(20\d\d)\s?[./-]\s?(\d{1,2})(?:\s?[./-]\s?(\d{1,2}))?$END""")
    private val MONTH_YEAR = Regex("""^(\d{1,2})\s?[./-]\s?(20\d\d)$END""")
    private val TWO_AND_YEAR = Regex("""^(\d{1,2})\s?[./-]\s?(\d{1,2})\s?[./-]\s?(20\d\d)$END""")
    private val COMPACT = Regex("""^(20\d\d)(\d\d)(\d\d)$END""")

    /** What's counted in a package, as printed: plurals only. */
    internal const val COUNTED = "TABLETS|CAPLETS|CAPSULES|GELCAPS|SOFTGELS|GUMMIES|LOZENGES|PATCHES|SACHETS|NEEDLES"

    /** A line that says only how many there are, in English or both languages. Plural and 5 or more: "Take 2 tablets" is a dose. */
    private val COUNT = Regex("""^\d{1,4}\s+(?:[A-Z-]+\s+){0,2}(?:$COUNTED)(?:\s*/.*)?$""")

    /** Reads everything it can be sure of in [text] (one or more lines). */
    fun read(text: String, today: LocalDate = LocalDate.now()): Label {
        val lines = text.uppercase().lines().map { it.trim() }.filter { it.isNotEmpty() }
        val found = lines.indices.flatMap { i -> expiriesIn(lines, i) }.filter { (d, _) -> d.year in today.year - 20..today.year + 15 }
        // Two different expiry dates in view: two packages, or a misread. Not for the app to choose.
        val expiry = found.firstOrNull()?.takeIf { f -> found.all { it.first == f.first } }
        // A date isn't a lot: when a value is missed, the other one may be next to the wrong word.
        // Every one on a line: "LOT/EXP" can come first, with the number after an "(L)" further on.
        val lots = lines.flatMap { l -> LOT.findAll(l).filter { it.groupValues[1].any(Char::isDigit) && date(it.groupValues[1]) == null } }.distinctBy { it.groupValues[1] }
        val dins = lines.mapNotNull { DIN.find(it)?.groupValues?.get(1) }.distinct()
        val sizes = lines.filter(COUNT::matches).mapNotNull { l -> Titles.size(l.substringBefore('/'))?.let { (n, unit) -> unit?.takeIf { n >= 5 }?.let { n to it } } }.distinct()
        return Label(expiry?.first, expiry?.second, lots.singleOrNull()?.groupValues?.get(1), lots.singleOrNull()?.value?.trim(), dins.singleOrNull(), sizes.singleOrNull())
    }

    /** Dates after each word for expiry in line [i]; when a line has nothing after it, the start of the next line. */
    private fun expiriesIn(lines: List<String>, i: Int): List<Pair<LocalDate, String>> = EXPIRY.findAll(lines[i]).mapNotNull { m ->
        val rest = lines[i].substring(m.range.last + 1)
        val after = rest.ifBlank { lines.getOrNull(i + 1).orEmpty() }
        // Only up to the next heading: "EXP LOT 2028 SE" isn't read, as the date could belong to either.
        val part = OTHER.find(after)?.let { after.substring(0, it.range.first) } ?: after
        date(part.trim())
    }.toList()

    /** The date [s] starts with, if it can only be read one way, with the text it was read from. */
    fun date(s: String): Pair<LocalDate, String>? {
        fun day(y: String, m: Int, d: Int?): LocalDate? = runCatching {
            val ym = YearMonth.of(y.toInt(), m)
            // Only a month is printed: good to its last day.
            if (d == null) ym.atEndOfMonth() else ym.atDay(d)
        }.getOrNull()

        fun hit(r: Regex, read: (List<String>) -> LocalDate?): Pair<LocalDate, String>? =
            r.find(s)?.let { m -> read(m.groupValues)?.let { it to m.value.trim() } }

        return hit(YEAR_NAME) { day(it[1], MONTHS.getValue(it[2]), it[3].toIntOrNull()) }
            ?: hit(DAY_NAME_YEAR) { day(it[3], MONTHS.getValue(it[2]), it[1].toInt()) }
            ?: hit(NAME_DAY_YEAR) { day(it[3], MONTHS.getValue(it[1]), it[2].toInt()) }
            ?: hit(NAME_YEAR) { day(it[2], MONTHS.getValue(it[1]), null) }
            ?: hit(COMPACT) { day(it[1], it[2].toInt(), it[3].toInt()) }
            ?: hit(YEAR_MONTH_DAY) { day(it[1], it[2].toInt(), it[3].toIntOrNull()) }
            ?: hit(TWO_AND_YEAR) {
                val a = it[1].toInt()
                val b = it[2].toInt()
                when {
                    a == b -> day(it[3], a, b)
                    a > 12 && b <= 12 -> day(it[3], b, a)
                    b > 12 && a <= 12 -> day(it[3], a, b)
                    else -> null
                }
            }
            ?: hit(MONTH_YEAR) { day(it[2], it[1].toInt(), null) }
    }
}
