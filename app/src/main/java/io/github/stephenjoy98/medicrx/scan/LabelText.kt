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
    /** The only date in view when "EXP" stands somewhere else on the label: the person is asked whether it's the expiry date. */
    val maybe: Pair<LocalDate, String>? = null,
    /** [maybe] is the later of two dates printed together without a word, as on boxes with a factory and an hourglass beside them. */
    val later: Boolean = false,
    /** What each of [size] holds: "3 mL" on a box of "5 x 3 mL pens". */
    val each: String? = null,
    /** How far apart two are, from the directions. */
    val apart: Apart? = null,
    /** The most in 24 hours, with its unit, from the directions. */
    val most: Pair<Double, String>? = null,
)

/** "Every 4 to 6 hours": [from] and [to] are the same when the box gives one number. */
data class Apart(val from: Int, val to: Int) {
    val printed get() = if (from == to) "every $from hours" else "every $from to $to hours"
}

/**
 * Finds the expiry date, lot, DIN and package size in the text the camera read. **It never guesses**: a date counts only when it's next to
 * a word for expiry and can be read in one way. "03/04/2028" (March or April?) and "09/28" (year or day?) are left for the
 * person to pick. Pure Kotlin, no Android.
 */
object LabelText {
    private val EXPIRY = Regex("""\b(?:EXP(?:IRY|IRES|IRATION|IRE)?(?:\s+DATE)?|USE\s+BY|BEST\s+BEFORE)\b[\s.:/]*(?:EXP\b[\s.:]*)?""")

    /** Words that start something other than the expiry date: what follows them isn't it. */
    private val OTHER = Regex("""\b(?:LOT|BATCH|MFG|MFD|MAN|FAB|PROD|DIN|NPN|UPC|SN)\b|\(L\)""")

    /** A last letter may stand apart ("10523 K"), as stamped ones are printed with room between them. After LOT or BATCH, "(L)" or "L:" anywhere, or a bare L that starts a line with something long enough to be a number. */
    private val LOT = Regex("""(?:\b(?:LOT|BATCH)(?:\s*(?:NO|NUMBER|#))?[\s.:#]*|\(L\)[\s.:]*|(?<![A-Z0-9])L\s?:\s*|^L\s+(?=[A-Z0-9-]{5}))([A-Z0-9][A-Z0-9-]{2,19}(?: [A-Z](?=$|\s+EXP))?)\b""")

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

    private val ZERO_MONTH = Regex("""(?<![A-Z0-9])(?:0C|0CT|N0|N0V)(?![A-Z0-9])""")

    /** What's counted in a package, as printed: plurals only. */
    internal const val COUNTED = "TABLETS|TABS|CAPLETS|CAPSULES|GELCAPS|SOFTGELS|GUMMIES|LOZENGES|PATCHES|SACHETS|NEEDLES|VIALS|PENS|PODS|SENSORS"

    /** A line that says only how many there are, in English or both languages. Plural and 5 or more: "Take 2 tablets" is a dose. */
    private val COUNT = Regex("""^\d{1,4}\s+(?!(?:ML|UNITS?)\b)(?:[A-Z-]+\s+){0,2}(?:${COUNTED.removeSuffix("|PODS|SENSORS")})[\s®™©]*(?:/.*)?$""")

    /**
     * "10 Omnipod DASH Pods", "1 sensor": devices, which nobody takes a dose of, so one is enough. Not "10-day sensor" or "200 unit pods",
     * nor a number that's part of the name ([NAMES]).
     */
    private val DEVICES = Regex("""^(\d{1,3})\s+(?:(?!(?:DAYS?|JOURS?|HOURS?|HRS?|WEEKS?|UNITS?|ML|MM|CM|MG|X)\b)[A-Z][A-Z0-9-]*[®™©]*\s+){0,3}(SENSOR|POD)S?[\s®™©]*(?:/.*)?$""")
    /** Names that end in a number: "FreeStyle Libre 3" and "Omnipod 5", also when that's on a line of its own. */
    private val NAMES = listOf(Regex("""\bLIBRE\b""") to 2..3, Regex("""\bOMNIPOD\b(?![®™©]*\s+DASH)""") to 5..5)

    /** The numbers GS1 gives to the fields of its code, when they're printed beside it: "(17) 271031" and "(10) 1826144009". */
    private val PRINTED_EXPIRY = Regex("""\(17\)\s?(\d{6})(?!\d)""")
    private val PRINTED_LOT = Regex("""\(10\)\s?([A-Z0-9][A-Z0-9-]{2,19})(?![A-Z0-9-])""")

    /** A line that's only a bottle's or tube's content: "350 mL", "30 g". Not less than 50 mL or 15 g: "15 mL" is a dose. */
    private val CONTENT = Regex("""^(\d{2,4})\s?(ML|G)(?:\s*[/℮E].*)?$""")

    /** "5 x 3 mL SoloSTAR Injection Pens": how many, and what each holds. What they are may be on the next line. */
    private val PACK = Regex("""^(?:$PACKED)(.*)$""")
    internal const val PACKED = """(?<![\d.,])(\d{1,3})\s?[X×]\s?(\d{1,4}(?:[.,]\d{1,2})?)\s?ML\b"""
    private val CONTAINERS = listOf(Regex("""\b(?:KWIK|FLEX|TEMPO)?PENS?\b(?!\s+NEEDLE)|\bSTYLOS?\b""") to "pens", Regex("""\b(?:VIAL|FIOLE)S?\b""") to "vials")

    /** The unit for the containers named in [s]; null when there are none, or more than one kind. */
    internal fun container(s: String): String? = CONTAINERS.filter { it.first.containsMatchIn(s) }.singleOrNull()?.second

    private fun packs(lines: List<String>): List<Pair<Pair<Double, String>, String>> = lines.mapIndexedNotNull { i, l ->
        val m = PACK.find(l) ?: return@mapIndexedNotNull null
        val unit = container(m.groupValues[3]) ?: container(lines.getOrNull(i + 1).orEmpty())
        val n = m.groupValues[1].toDouble()
        if (unit == null || n == 0.0) null else (n to unit) to "${m.groupValues[2].replace(',', '.')} mL"
    }

    /** Directions run over several lines, so these look at all of them as one. Canadian boxes say it in French as well. */
    private val EVERY = Regex("""\b(?:EVERY|TOUTES\s+LES)\s+(\d{1,2})(?:\s*(?:TO|OR|À|A|OU|-|–)\s*(\d{1,2}))?\s*(?:HOURS?|HRS?|HEURES?|H)\b""")
    private val MOST = Regex("""\b(?:MORE\s+THAN|EXCEED|MAXIMUM(?:\s+OF)?|MAX\.?)\s+(\d{1,3}\s+(?:[A-Z-]+\s+)?(?:TABLETS?|TABS?|CAPLETS?|CAPSULES?|GELCAPS?|SOFTGELS?|GUMMIES|LOZENGES?|PUFFS?|DROPS?|DOSES?|ML))\s+(?:IN|PER|WITHIN|EVERY|A)\s+(?:ANY\s+)?(?:24\s*-?(?:HOURS?|HRS?|H)\b|(?:ONE\s+)?DAY\b)""")

    /** Only when the whole text says it one way: directions for children beside those for adults are for the person to read. */
    private fun apart(s: String): Apart? = EVERY.findAll(s).map { m -> m.groupValues[1].toInt().let { Apart(it, m.groupValues[2].toIntOrNull() ?: it) } }.distinct().singleOrNull()?.takeIf { it.from in 1..it.to && it.to <= 72 }
    private fun most(s: String): Pair<Double, String>? = MOST.findAll(s).mapNotNull { m ->
        val words = m.groupValues[1].trim()
        val n = words.substringBefore(' ').toDouble()
        when (val last = words.substringAfterLast(' ')) { "ML" -> "mL"; else -> MOST_UNITS.entries.firstOrNull { last.startsWith(it.key) }?.value }?.let { n to it }
    }.distinct().singleOrNull()?.takeIf { it.first > 0 }
    private val MOST_UNITS = mapOf("TAB" to "tablets", "CAPLET" to "tablets", "CAPSULE" to "capsules", "GELCAP" to "capsules", "SOFTGEL" to "capsules", "GUMM" to "pieces", "LOZENGE" to "pieces", "PUFF" to "puffs", "DROP" to "drops", "DOSE" to "doses")

    /** Before a date that's printed away from its word, by [Layout]. No box has it. */
    internal const val AWAY = "\u0001EXP "
    /** Before the later of two dates without a word, by [Layout]. */
    internal const val LATER = "\u0001TWO "

    /** "eZTABS" and "comprimés" are tablets. */
    internal fun units(s: String) = s.replace(BRANDED, "TABS").replace(FRENCH, "TABLETS")
    private val BRANDED = Regex("""(?<![A-Z])[A-Z]{1,3}[ -]?TABS(?![A-Z])""")
    private val FRENCH = Regex("""COMPRIM[ÉE]S""")

    /** Reads everything it can be sure of in [text] (one or more lines). */
    fun read(text: String, today: LocalDate = LocalDate.now()): Label {
        val lines = text.uppercase().lines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith(AWAY) && !it.startsWith(LATER) }
        val away = text.uppercase().lines().filter { it.startsWith(AWAY) }.mapNotNull { date(it.removePrefix(AWAY)) }
        val later = text.uppercase().lines().filter { it.startsWith(LATER) }.mapNotNull { date(it.removePrefix(LATER)) }.singleOrNull()
        val printed = lines.flatMap { l -> PRINTED_EXPIRY.findAll(l).mapNotNull { m -> Gs1.date(m.groupValues[1])?.let { it to m.value } } }
        val found = (lines.indices.flatMap { i -> expiriesIn(lines, i) } + printed).filter { (d, _) -> d.year in today.year - 20..today.year + 15 }
        // Two different expiry dates in view: two packages, or a misread. Not for the app to choose.
        val expiry = found.firstOrNull()?.takeIf { f -> found.all { it.first == f.first } }
        // A date isn't a lot: when a value is missed, the other one may be next to the wrong word.
        // Every one on a line: "LOT/EXP" can come first, with the number after an "(L)" further on.
        val lots = lines.flatMap { l -> (LOT.findAll(l) + PRINTED_LOT.findAll(l)).filter { it.groupValues[1].any(Char::isDigit) && date(it.groupValues[1]) == null } }.distinctBy { it.groupValues[1] }
        val dins = lines.mapNotNull { DIN.find(it)?.groupValues?.get(1) }.distinct()
        val sizes = lines.map(::units).filter(COUNT::matches).mapNotNull { l -> Titles.size(l.substringBefore('/'))?.let { (n, unit) -> unit?.takeIf { n >= 5 }?.let { n to it } } }.let { s -> s + devices(lines) + packs(lines).map { it.first } }.distinct()
        val contents = lines.mapNotNull { CONTENT.find(it) }.map { it.groupValues[1].toDouble() to if (it.groupValues[2] == "G") "g" else "mL" }.filter { (n, unit) -> n >= if (unit == "g") 15 else 50 }.distinct()
        return Label(expiry?.first, expiry?.second, lots.singleOrNull()?.groupValues?.get(1)?.replace(" ", ""), lots.singleOrNull()?.let { it.value.removeSuffix(it.groupValues[1]) + it.groupValues[1].replace(" ", "") }?.trim(), dins.singleOrNull(), if (sizes.isEmpty()) contents.singleOrNull() else sizes.singleOrNull(),
            (away.singleOrNull() ?: later)?.takeIf { found.isEmpty() && it.first.year in today.year - 20..today.year + 15 }, away.isEmpty() && later != null,
            packs(lines).distinct().singleOrNull()?.takeIf { sizes.size == 1 }?.second,
            lines.joinToString(" ").let(::apart), lines.joinToString(" ").let(::most))
    }

    private fun devices(lines: List<String>): List<Pair<Double, String>> = lines.mapNotNull { DEVICES.find(it) }.filter { m ->
        NAMES.none { (name, numbers) -> m.groupValues[1].toInt() in numbers && lines.any { name.containsMatchIn(it) } } && m.groupValues[1].toInt() > 0
    }.map { it.groupValues[1].toDouble() to it.groupValues[2].lowercase() + "s" }

    /** Dates after each word for expiry in line [i]; when a line has nothing after it, the start of the next line. */
    private fun expiriesIn(lines: List<String>, i: Int): List<Pair<LocalDate, String>> = EXPIRY.findAll(lines[i]).mapNotNull { m ->
        val rest = lines[i].substring(m.range.last + 1)
        val after = rest.ifBlank { lines.getOrNull(i + 1).orEmpty() }
        // Only up to the next heading: "EXP LOT 2028 SE" isn't read, as the date could belong to either.
        val part = OTHER.find(after)?.let { after.substring(0, it.range.first) } ?: after
        date(part.trim())
    }.toList()

    /** The date [s] starts with, if it can only be read one way, with the text it was read from. */
    fun date(printed: String): Pair<LocalDate, String>? {
        // Stamps have one shape for the letter O and the zero. No number has a C or T in it, and no month a zero: "2027-0C" is October.
        val s = printed.replace(ZERO_MONTH) { it.value.replace('0', 'O') }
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
