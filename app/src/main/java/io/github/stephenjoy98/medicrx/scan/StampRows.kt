package io.github.stephenjoy98.medicrx.scan

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.tan

/**
 * Finds the stamped rows beside "LOT" and "EXP", or away from them, and reads them with [StampNet]. The text reader finds those words but
 * often not what's stamped beside them, or takes it for something else. This follows tools/stamps/read.py step by step, where it was tried out: change
 * one and the other has to follow. Pure Kotlin, no Android.
 */
class StampRows(private val net: StampNet) {
    /** A line the text reader found, with how it leans in degrees (down to the right is more). */
    data class Word(val left: Float, val top: Float, val right: Float, val bottom: Float, val lean: Float, val text: String) {
        val height get() = bottom - top
        val middle get() = (top + bottom) / 2
    }

    /** One row as read. [whole]: it isn't cut off before something else on the row. [beside]: it's beside "LOT" or "EXP". */
    data class Read(val line: Line, val whole: Boolean, val beside: Boolean, val at: Word? = null)

    /** What one picture gave: a [lot], and a [date] with how it's printed; [certain] when it's beside a word for expiry. */
    data class Found(val lot: String? = null, val date: Pair<java.time.LocalDate, String>? = null, val certain: Boolean = false)

    /** A row in [strip]: rows [top] until [bottom] and columns [left] until [right] of it. In the picture it starts at ([x], [y]) and is [high]. */
    private class Row(val strip: Shades, val top: Int, val bottom: Int, val left: Int, val right: Int, val whole: Boolean, val x: Float, val y: Float, val high: Float)

    /** Every row found in [g] (0 is black, 1 white), with what it says; [Line.sure] is the mean over the cuts it was read in. */
    fun read(g: Shades, words: List<Word>): List<Read> {
        val (grey, all) = upright(g, words.map { it.copy(text = it.text.trim().uppercase()) })
        val heads = all.filter { HEAD.matches(it.text) }
        val got = mutableListOf<Read>()
        if (heads.isNotEmpty()) {
            val first = heads.firstOrNull { it.text[0] in "LB(" && !it.text.startsWith("BEST") } ?: heads[0]
            val most = heads.maxOf { it.height }
            val column = heads.filter { abs(it.left - first.left) <= 2 * most && abs(it.top - first.top) <= 6 * most }
            val high = column.maxOf { it.height }
            if (high >= 8) {
                fun level(a: Word, b: Word) = abs(a.middle - b.middle) < 0.8f * high
                // "EXP … LOT …" on one line: each has its own piece, up to the next word.
                val line = heads.filter { w -> heads.any { it !== w && level(it, w) } }
                for (w in line) {
                    val end = heads.filter { it.left > w.right && level(it, w) }.minOfOrNull { it.left - 0.3f * high } ?: (grey.w - 1f)
                    if (end - w.right > 2 * high) rows(grey, w.right + 0.1f * high, w.middle, min(32 * high, end - w.right), 1.4f * high, w.lean, high).take(3).filter { !other(it, all) }.mapTo(got) { look(it, true) }
                }
                val from = column.maxOf { it.right } + 0.2f * high
                val top = column.minOf { it.top }; val bottom = column.maxOf { it.bottom }
                val wide = min(32 * high, grey.w - from)
                if (line.isEmpty() && wide > 3 * high) rows(grey, from, (top + bottom) / 2, wide, (bottom - top) / 2 + 2.2f * high, column.map { it.lean }.average().toFloat(), high).filter { !other(it, all) }.mapTo(got) { look(it, true) }
            }
        }
        // Away from its words, as on a bottle: where the text reader saw figures.
        if (got.none { isDate(it.line.text) } || got.none { it.whole && isLot(it.line.text) }) for (w in all) {
            if (w.text.count(Char::isDigit) < 3 || HEAD.matches(w.text) || w.height < 8) continue
            val h = w.height
            rows(grey, w.left - 0.4f * h, w.middle, w.right - w.left + 0.9f * h, 0.95f * h, w.lean, h).firstOrNull()?.let { got += look(it, false).copy(at = w) }
        }
        return got
    }

    /**
     * Whether [row] is something else that's printed there: the end of a line that starts further left, such as "DIN 02273357" right above "LOT", or a line
     * that says what its number is.
     */
    private fun other(row: Row, words: List<Word>) = words.any { w ->
        val x = row.x + 1.5f * row.high
        x > w.left && x < w.right && !HEADED.containsMatchIn(w.text) &&
            abs(w.middle + (row.x - (w.left + w.right) / 2) * tan(Math.toRadians(w.lean.toDouble())).toFloat() - row.y) < 0.5f * max(row.high, w.height) &&
            (w.left < row.x - 0.7f * row.high || LABEL.containsMatchIn(w.text))
    }

    /** One row read in five cuts, as a letter that's cut close is easily taken for another. */
    private fun look(row: Row, beside: Boolean): Read {
        val n = row.bottom - row.top; val got = LinkedHashMap<String, Float>(); val doubts = HashMap<String, MutableList<Float>>()
        for ((i, cut) in CUTS.withIndex()) {
            val (up, down, side) = cut
            val y0 = max(0, (row.top - up * n).toInt()); val y1 = min(row.strip.h, (row.bottom + down * n).toInt() + 1)
            val x0 = max(0, (row.left - side * n).toInt()); val x1 = min(row.strip.w, (row.right + side * n).toInt() + 1)
            val piece = Shades(x1 - x0, y1 - y0).also { p -> for (y in 0 until p.h) System.arraycopy(row.strip.v, (y0 + y) * row.strip.w + x0, p.v, y * p.w, p.w) }
            val line = net.read(StampNet.even(piece))
            got.merge(line.text, line.sure / CUTS.size, Float::plus); doubts.getOrPut(line.text) { mutableListOf() } += line.doubt
            // Most rows are paper or print: no need to go on once it can't get sure enough any more. What does get there has been read in all cuts.
            if (got.values.max() + (CUTS.size - 1 - i) / CUTS.size.toFloat() < SURE) break
        }
        return got.maxBy { it.value }.let { (text, sure) ->
            val doubt = doubts.getValue(text).average().toFloat()
            Read(Line(text, if (doubt > Q_OR_0 && isLot(text)) min(sure, 0.5f) else sure, doubt), row.whole, beside)
        }
    }

    /** The picture and its words turned so that "LOT" and "EXP" stand upright, when they're printed sideways. */
    private fun upright(g: Shades, words: List<Word>): Pair<Shades, List<Word>> {
        val leans = words.filter { HEAD.matches(it.text) }.map { it.lean }.sorted()
        val lean = if (leans.isEmpty()) 0f else (leans[(leans.size - 1) / 2] + leans[leans.size / 2]) / 2
        var grey = g; var all = words
        repeat(Math.floorMod((lean / 90).roundToInt(), 4)) {
            val old = grey
            grey = Shades(old.h, old.w).also { n -> for (y in 0 until n.h) for (x in 0 until n.w) n.v[y * n.w + x] = old.v[x * old.w + old.w - 1 - y] }
            all = all.map { Word(it.top, old.w - it.right, it.bottom, old.w - it.left, it.lean - 90, it.text) }
        }
        return grey to all.map { it.copy(lean = (it.lean + 180).mod(360f) - 180) }
    }

    /**
     * The likeliest rows right of ([x0], [y0]) in a strip [wide] long and [half] up and down, beside words [high] tall that lean by [lean]
     * degrees; the best first. [again]: also what's there without a barcode beside them.
     */
    private fun rows(g: Shades, x0: Float, y0: Float, wide: Float, half: Float, lean: Float, high: Float, again: Boolean = true): List<Row> {
        val k = min(1.5f, TALL / high)
        var strip = strip(g, x0, y0, wide, half, lean, k) ?: return emptyList(); var ink = ink(strip)
        val w = ink.w; val h = ink.h
        // Straight is where the ink is gathered in the fewest heights.
        val more = (-10..10).map { it / 2f }.maxBy { d ->
            val slope = tan(Math.toRadians(d.toDouble())); val at = FloatArray(h)
            for (x in 0 until w) { val off = Math.rint(slope * x).toInt(); for (y in max(0, -off) until min(h, h - off)) at[y] += ink.v[(y + off) * w + x] }
            var sum = 0f; var square = 0f
            for (v in at) { sum += v; square += v * v }
            square / (sum * sum + 1e-6f) * (1 - 0.01f * abs(d))
        }
        strip = strip(g, x0, y0, wide, half, lean + more, k)!!; ink = ink(strip)
        val at = FloatArray(h); for (y in 0 until h) for (x in 0 until w) at[y] += ink.v[y * w + x]
        val upTo = FloatArray(h + 1); for (y in 0 until h) upTo[y + 1] = upTo[y] + at[y]
        fun mean(from: Int, to: Int) = (upTo[to] - upTo[from]) / (to - from)
        class Band(val good: Float, val top: Int, val bottom: Int) { val high get() = bottom - top }
        val found = mutableListOf<Band>()
        for (part in HEIGHTS) {
            val n = (part * TALL).toInt(); val e = max(2, n / 7)
            for (y in e until h - n - e) {
                val edge = ((upTo[y] - upTo[y - e]) + (upTo[y + n + e] - upTo[y + n])) / 2 / e
                // A row has ink up to its edges and none past them.
                found += Band(min(mean(y, y + n), min(mean(y, y + e), mean(y + n - e, y + n)) * 1.5f) - edge, y, y + n)
            }
        }
        found.sortWith(compareByDescending<Band> { it.good }.thenByDescending { it.top }.thenByDescending { it.bottom })
        val best = found.firstOrNull()?.good ?: 0f
        fun choose(some: List<Band>, most: Int): List<Band> {
            val new = mutableListOf<Band>()
            for (b in some) {
                if (b.good < best * 0.22f || new.size == most) break
                if (new.none { min(b.bottom, it.bottom) - max(b.top, it.top) > 0.45f * min(b.high, it.high) }) new += b
            }
            return new
        }
        val bands = choose(found, 5).toMutableList()
        // One machine stamps the lot and the date, so also the rows as tall as the best one: two that nearly touch come apart by this.
        bands.firstOrNull()?.high?.let { n -> bands += choose(found.filter { it.high / n.toFloat() > 0.85f && it.high / n.toFloat() < 1.18f }, 4).filter { it !in bands } }
        val out = mutableListOf<Row>()
        val a = Math.toRadians((lean + more).toDouble()); val c = cos(a).toFloat(); val s = sin(a).toFloat()
        fun row(b: Band, xs: List<Int>, whole: Boolean): Row {
            val dx = xs.first() / k; val dy = (b.top + b.bottom) / 2f / k - half
            return Row(strip, b.top, b.bottom, xs.first(), xs.last() + 1, whole, x0 + dx * c - dy * s, y0 + dx * s + dy * c, b.high / k)
        }
        for (b in bands) {
            val n = b.high; val sums = FloatArray(w)
            for (y in b.top until b.bottom) for (x in 0 until w) sums[x] += ink.v[y * w + x]
            val xs = (0 until w).filter { sums[it] > 0.06f * n }
            if (xs.isEmpty()) continue
            // From the first letter on, up to where there's nothing for the width of two and a half.
            val part = parts(xs, 2.5f * n).maxBy { it.size }
            // One that runs off the strip may have lost its last letters: nothing is better than half a lot.
            if (part.last() >= w - 2) continue
            if (part.last() - part.first() > 1.2f * n) out += row(b, part, true)
            // Something else may stand behind a date. A date's shape shows that it's whole, a lot's doesn't, so this end is for dates only.
            val less = parts(part, 0.9f * n).first()
            if (less.size < part.size && less.last() - less.first() > 2.5f * n) out += row(b, less, false)
        }
        // A barcode beside the rows gets taken for one: also what's there without it.
        val code = if (again) block(ink) else null
        if (code != null && code > 3 * TALL) out += rows(g, x0, y0, (code + 2) / k, half, lean, high, false)
        return out
    }

    /** [xs] split where two in a row are more than [gap] apart. */
    private fun parts(xs: List<Int>, gap: Float): List<List<Int>> {
        val cuts = listOf(0) + (1 until xs.size).filter { xs[it] - xs[it - 1] > gap } + xs.size
        return cuts.zipWithNext { a, b -> xs.subList(a, b) }
    }

    /** What's right of ([x0], [y0]), set straight and [k] times as large; null when that's nothing. */
    private fun strip(g: Shades, x0: Float, y0: Float, wide: Float, half: Float, lean: Float, k: Float): Shades? {
        val w = (wide * k).toInt(); val h = (2 * half * k).toInt()
        if (w < 4 || h < 4) return null
        val a = Math.toRadians(lean.toDouble()); val c = cos(a).toFloat(); val s = sin(a).toFloat()
        val out = Shades(w, h)
        for (j in 0 until h) for (i in 0 until w) {
            val dx = i / k; val dy = j / k - half
            // Past the picture's edge, the edge goes on.
            val x = (x0 + dx * c - dy * s).coerceIn(0f, g.w - 1.001f); val y = (y0 + dx * s + dy * c).coerceIn(0f, g.h - 1.001f)
            val xi = x.toInt(); val yi = y.toInt(); val fx = x - xi; val fy = y - yi; val p = yi * g.w + xi
            out.v[j * w + i] = (g.v[p] * (1 - fx) + g.v[p + 1] * fx) * (1 - fy) + (g.v[p + g.w] * (1 - fx) + g.v[p + g.w + 1] * fx) * fy
        }
        return out
    }

    /** How much each pixel differs from the paper around it: 0 to 1. Pressed letters have no ink, but edges. */
    private fun ink(p: Shades): Shades {
        val paper = around(around(p, TALL, true), TALL, false); val soft = around(around(p, 1, true), 1, false)
        val d = FloatArray(p.v.size) { abs(soft.v[it] - paper.v[it]) }
        val top = StampNet.share(d.sortedArray(), 0.995f)
        return Shades(p.w, p.h, FloatArray(d.size) { ((d[it] - 0.25f * top) / (0.5f * top + 1e-6f)).coerceIn(0f, 1f) })
    }

    /** The mean within [r] pixels, up and [down] or across. */
    private fun around(a: Shades, r: Int, down: Boolean): Shades {
        val out = Shades(a.w, a.h)
        val n = if (down) a.h else a.w; val lines = if (down) a.w else a.h; val step = if (down) a.w else 1; val next = if (down) 1 else a.w
        for (l in 0 until lines) {
            var sum = 0.0; val o = l * next
            for (i in 0 until min(n, r)) sum += a.v[o + i * step]
            for (i in 0 until n) {
                if (i + r < n) sum += a.v[o + (i + r) * step]
                if (i - r > 0) sum -= a.v[o + (i - r - 1) * step]
                out.v[o + i * step] = (sum / (min(n, i + r + 1) - max(0, i - r))).toFloat()
            }
        }
        return out
    }

    /** Where a square barcode starts in [m]: ink all the way down 2.6 [TALL], for the width of one. Null when there's none. */
    private fun block(m: Shades): Int? {
        val n = max(2, (0.52f * TALL).toInt()); val w = m.w
        if (m.h < 5 * n || w < TALL) return null
        val d = around(around(m, n / 2, true), TALL / 2, false)
        val x = (0 until w).firstOrNull { c -> (0..m.h - 5 * n).any { y -> (0 until 5).all { d.v[(y + n / 2 + it * n) * w + c] > 0.25f } } } ?: return null
        // Its smoothed edge is about half a height off, so the emptiest column near it.
        val a = max(0, x - TALL / 2); val b = min(w, x + TALL)
        val sums = Shades(w, 1); for (y in 0 until m.h) for (c in 0 until w) sums.v[c] += m.v[y * w + c]
        val s = around(sums, 1, false).v; val least = (a until b).minOf { s[it] }
        val empty = (a until b).filter { s[it] <= least + 0.3f }
        return (empty[(empty.size - 1) / 2] + empty[empty.size / 2]) / 2
    }

    companion object {
        /**
         * What's sure enough in [reads] of a box with [words] on it. A date counts only beside or below a word for expiry; one printed away from it is
         * for the person to say. None at all when there's a date of making too, or two dates, as it can't be told which is which here.
         */
        fun found(reads: List<Read>, words: List<Word>, notLots: Set<String> = emptySet()): Found {
            val sure = reads.filter { it.line.sure >= SURE }
            val dates = sure.filter { isDate(it.line.text) }
            val date = dates.maxByOrNull { it.line.sure }?.takeIf { d -> words.none { MADE.containsMatchIn(it.text.uppercase()) } && dates.all { LabelText.date(it.line.text)?.first == LabelText.date(d.line.text)?.first } }
            // Any number with a few figures looks like a lot. Away from "LOT" it's only the one printed right above or below the date.
            fun near(w: Word) = dates.any { d -> d.at != null && d.at !== w && w.left < d.at.right && w.right > d.at.left && abs(w.middle - d.at.middle) <= 2 * max(w.height, d.at.height) }
            // Two different ones: one of them is something else, and it can't be told which.
            val lot = sure.filter { it.whole && isLot(it.line.text) && notLots.none { n -> same(n, it.line.text) } && (it.beside || it.at != null && !LABEL.containsMatchIn(it.at.text.uppercase()) && near(it.at)) }.distinctBy { it.line.text }.singleOrNull()
            val expires = words.any { EXPIRES.containsMatchIn(it.text.trim().uppercase()) }
            return Found(lot?.line?.text, date?.let { LabelText.date(it.line.text) }, date != null && expires && dates.any { it.beside })
        }

        /** Whether [lot] is [number], or that with a figure or two lost at an end. */
        private fun same(number: String, lot: String) = number == lot || lot.length >= 5 && lot.length >= number.length - 2 && lot in number

        private val MADE = Regex("""\b(?:MFG|MFD|MAN|FAB|PROD|MADE|MANUF[A-Z]*)\b""")
        /** A line that starts with one of these is no other line, even when the text reader ran it together with its value. */
        private val HEADED = Regex("""^(?:EXP|USE|BEST|LOT|BATCH|\(L\))""")
        private val LABEL = Regex("""\b(?:DIN|NPN|UPC|NDC|GTIN|REF|TEL|RX)\b""")
        private val EXPIRES = Regex("""^(?:EXP|USE|BEST)""")

        /** From this much doubt between a 0 and a Q on, a lot isn't sure. Dates have no Q. From tools/stamps/read.py, where it was picked. */
        private const val Q_OR_0 = 0.01f

        /** A reading counts from here on. */
        const val SURE = 0.6f

        /** How tall the words are made, at most half as large again as they are. */
        private const val TALL = 30

        /** How tall a row can be, as parts of the words' height. */
        private val HEIGHTS = floatArrayOf(0.62f, 0.75f, 0.9f, 1.08f, 1.3f, 1.55f, 1.85f, 2.2f)

        /** How each row is cut out: paper above and below, and left and right, as parts of its height. */
        private val CUTS = listOf(Triple(0.12f, 0.12f, 0.2f), Triple(0.02f, 0.2f, 0.1f), Triple(0.22f, 0.04f, 0.3f), Triple(0.28f, 0.28f, 0.4f), Triple(0f, 0f, 0.15f))

        private val HEAD = Regex("""^(?:EXP(?:IRY|IRES|IRATION|IRE)?(?:\s+DATE)?|USE\s+BY|BEST\s+BEFORE|LOT|BATCH|\(L\))(?:\s*(?:NO|NUMBER|#|DATE))?[\s.:#]*$""")
        private val LOT = Regex("[A-Z0-9]{4,12}")

        /** Whether this is a date and nothing but one. */
        fun isDate(s: String) = LabelText.date(s)?.first?.year in 2020..2049 && LabelText.date(s)?.second?.length == s.length

        /** Whether this can be a lot: 4 to 12 letters and figures, mostly figures, and no date. */
        fun isLot(s: String) = LOT.matches(s) && s.count(Char::isDigit) * 2 > s.length && !isDate(s)
    }
}
