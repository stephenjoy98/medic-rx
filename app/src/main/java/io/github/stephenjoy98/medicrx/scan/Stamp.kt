package io.github.stephenjoy98.medicrx.scan

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/** A grey picture: [v] has a byte's worth (0 is black) for each pixel, row after row. */
class Grey(val w: Int, val h: Int, val v: IntArray = IntArray(w * h) { 255 }) {
    /** Between the pixels too; white outside. */
    fun at(x: Float, y: Float): Float {
        val x0 = kotlin.math.floor(x).toInt(); val y0 = kotlin.math.floor(y).toInt()
        fun p(i: Int, j: Int) = if (i in 0 until w && j in 0 until h) v[j * w + i] else 255
        val a = x - x0; val b = y - y0
        return (p(x0, y0) * (1 - a) + p(x0 + 1, y0) * a) * (1 - b) + (p(x0, y0 + 1) * (1 - a) + p(x0 + 1, y0 + 1) * a) * b
    }
}

/**
 * Makes a lot and date stamped in separate dots readable. The text reader finds "LOT:" and "EXP:" on such a box and
 * nothing beside them: the dots don't touch, the two rows nearly do, the letters are wide, and it's all a little askew.
 * So what's beside the words is set straight and made black on white, its dots are joined, and its rows are put apart as
 * ordinary letters. Nothing is recognised here: that stays the reader's work. Pure Kotlin, no Android.
 */
object Stamp {
    /** The rows found, drawn in [picture], and where each is there ([rows], top to bottom) and on the box ([places]). */
    class Ready(val picture: Grey, val rows: List<IntRange>, val places: List<Print>) {
        /** The row that something read at height [y] of the picture belongs to. */
        fun place(y: Int): Print? = rows.indexOfFirst { y in it }.takeIf { it >= 0 }?.let { places[it] }
    }

    /** How high the letters are drawn, and the white around them. */
    private const val LETTER = 44
    private const val ROOM = 40

    /** What's beside [words] ("LOT:", "EXP:"), which lean by [lean] degrees (down to the right is more), or null when there's no stamp. */
    fun ready(whole: Grey, words: List<Print>, lean: Float): Ready? {
        if (words.isEmpty()) return null
        val high = words.maxOf { it.height }
        if (high < 8) return null
        // Turned about the middle of the words' right side, which is (0, middle) in the cut-out.
        val ox = words.maxOf { it.right }.toFloat(); val oy = (words.minOf { it.top } + words.maxOf { it.bottom }) / 2f
        val half = ((words.maxOf { it.bottom } - words.minOf { it.top }) / 2f + 1.6f * high).roundToInt()
        val wide = min(24 * high, ((whole.w - ox) * 1.02f).toInt())
        if (wide < 3 * high) return null
        fun cut(degrees: Float): Grey {
            val a = Math.toRadians(degrees.toDouble()); val c = cos(a).toFloat(); val s = sin(a).toFloat()
            return Grey(wide, 2 * half).also { g -> for (y in 0 until g.h) for (x in 0 until wide) { val dy = (y - half).toFloat(); g.v[y * wide + x] = whole.at(ox + x * c - dy * s, oy + x * s + dy * c).roundToInt() } }
        }
        fun ink(degrees: Float) = marks(ink(cut(degrees), high), wide, 2 * half, high)
        val level = ink(lean)
        if (level.size < 4) return null
        // The stamp may lean otherwise than the words: straight is where its rows are the clearest.
        val more = (-16..16).map { it / 4f }.maxBy { d -> clear(level, d, half) - abs(d) * 1e-3f }
        val marks = if (abs(more) < 0.2f) level else ink(lean + more)
        if (marks.size < 4) return null

        return draw(marks, wide, 2 * half, high, lean + more, ox, oy, half)
    }

    /** Which pixels are ink: clearly darker than the lightest near them, so shade doesn't matter. */
    private fun ink(g: Grey, high: Int): BooleanArray {
        val paper = blur(most(g.v, g.w, g.h, high / 2) { a, b -> a > b }, g.w, g.h, high / 2)
        val part = FloatArray(g.v.size) { g.v[it] / max(30f, paper[it].toFloat()) }
        // Halfway between the paper and the darkest print (of 300 pixels, not a single speck).
        val dark = part.sorted()[min(part.size - 1, max(20, part.size / 200))]
        val limit = min(0.72f, (dark + 1f) / 2)
        return BooleanArray(part.size) { part[it] < limit }
    }

    private class Mark(val pixels: IntArray, val left: Int, val top: Int, val right: Int, val bottom: Int) {
        val x get() = (left + right) / 2f
        val y get() = (top + bottom) / 2f
        val size get() = max(right - left, bottom - top) + 1
    }

    /**
     * The separate marks, without specks, what's too big for print or cut off (the edge of the box, a picture), or the
     * end of the word on the left.
     */
    private fun marks(ink: BooleanArray, w: Int, h: Int, high: Int): List<Mark> {
        val seen = BooleanArray(ink.size); val out = mutableListOf<Mark>(); val stack = IntArray(ink.size)
        for (start in ink.indices) if (ink[start] && !seen[start]) {
            var n = 0; var at = 0; stack[n++] = start; seen[start] = true
            var l = w; var t = h; var r = 0; var b = 0
            while (at < n) {
                val p = stack[at++]; val x = p % w; val y = p / w
                l = min(l, x); r = max(r, x); t = min(t, y); b = max(b, y)
                for (j in max(0, y - 1)..min(h - 1, y + 1)) for (i in max(0, x - 1)..min(w - 1, x + 1)) { val q = j * w + i; if (ink[q] && !seen[q]) { seen[q] = true; stack[n++] = q } }
            }
            if (n >= 4 && r > high / 3 && l > 0 && t > 0 && r < w - 1 && b < h - 1 && b - t <= 4 * high && r - l <= 6 * high) out += Mark(stack.copyOf(n), l, t, r, b)
        }
        return out
    }

    /** How well [marks] fall into rows when turned by [degrees]: the sum of squares of what's at each height. */
    private fun clear(marks: List<Mark>, degrees: Float, half: Int): Float {
        val t = Math.tan(Math.toRadians(degrees.toDouble())).toFloat()
        val rows = FloatArray(4 * half + 1)
        for (m in marks) { val y = (m.y - m.x * t).roundToInt() + half; if (y in rows.indices) rows[y] += min(m.pixels.size, 400).toFloat() }
        val soft = FloatArray(rows.size) { i -> (max(0, i - 1)..min(rows.size - 1, i + 1)).sumOf { rows[it].toDouble() }.toFloat() }
        val all = rows.sum()
        return if (all == 0f) 0f else soft.sumOf { (it / all) * (it / all).toDouble() }.toFloat()
    }

    /**
     * The lines [y] of [all] with their dots joined: every gap up to a tenth of the height ([gap]) filled, across, down and both
     * ways askew, as dots of a round corner only meet askew. Between letters there's more.
     */
    private fun join(all: BooleanArray, w: Int, h: Int, y: IntRange, gap: Int = (y.last - y.first) / 10 + 1): BooleanArray {
        val ink = BooleanArray(w * h) { all[it] && it / w in y }
        val out = ink.copyOf()
        for (j in y) for (i in 0 until w) if (ink[j * w + i]) for ((dx, dy) in WAYS) {
            // From this pixel to the next ink that way, if it's near enough.
            for (n in 1..gap + 1) {
                val x = i + dx * n; val yy = j + dy * n
                if (x !in 0 until w || yy !in y) break
                if (ink[yy * w + x]) { for (k in 1 until n) out[(j + dy * k) * w + i + dx * k] = true; break }
            }
        }
        return out
    }

    private val WAYS = listOf(1 to 0, 0 to 1, 1 to 1, -1 to 1)

    /** How wide most letters are in the lines [y] of [ink], or 0 when there are none. */
    private fun usual(ink: BooleanArray, w: Int, y: IntRange): Float {
        val letters = mutableListOf<Int>(); var n = 0; val tall = y.last - y.first + 1
        for (x in 0..w) if (x < w && y.any { ink[it * w + x] }) n++ else if (n > 0) { letters += n; n = 0 }
        return letters.filter { it > tall / 3 && it < tall * 1.6f }.sorted().let { if (it.isEmpty()) 0f else it[it.size / 2].toFloat() }
    }

    /** Draws the rows of [marks] apart, with their dots joined, each as high as ordinary letters and as wide. */
    private fun draw(marks: List<Mark>, w: Int, h: Int, high: Int, lean: Float, ox: Float, oy: Float, half: Int): Ready? {
        val dots = BooleanArray(w * h); for (m in marks) for (p in m.pixels) dots[p] = true
        // Joined row by row, as joining would tie rows that nearly touch together.
        val ink = BooleanArray(w * h)
        val rows = split(dots, w, h, high)
        for (r in rows) join(dots, w, h, r).forEachIndexed { i, on -> if (on) ink[i] = true }
        if (rows.isEmpty() || rows.size > 4) return null
        class Row(val y: IntRange, val x: IntRange, val narrow: Float)
        val found = rows.mapNotNull { r ->
            val down = BooleanArray(w) { x -> r.any { ink[it * w + x] } }
            val first = down.indexOfFirst { it }; val last = down.indexOfLast { it }
            if (first < 0) return@mapNotNull null
            // Letters are about 0.65 as wide as they're high; stamped ones are often wider.
            val tall = r.last - r.first + 1
            val usual = usual(ink, w, r).let { if (it == 0f) 0.65f * tall else it }
            Row(r, first..last, (0.65f * tall / usual).coerceIn(0.45f, 1f))
        }
        if (found.isEmpty()) return null
        val scale = found.map { LETTER.toFloat() / (it.y.last - it.y.first + 1) }
        val out = Grey(found.indices.maxOf { ((found[it].x.last - found[it].x.first + 1) * scale[it] * found[it].narrow).roundToInt() } + 2 * ROOM, found.size * (LETTER + ROOM) + ROOM)
        val places = mutableListOf<Print>(); val at = mutableListOf<IntRange>()
        val a = Math.toRadians(lean.toDouble()); val c = cos(a).toFloat(); val s = sin(a).toFloat()
        found.forEachIndexed { i, r ->
            val top = ROOM + i * (LETTER + ROOM); val sx = 1 / (scale[i] * r.narrow); val sy = 1 / scale[i]
            for (y in -4 until LETTER + 4) for (x in 0 until ((r.x.last - r.x.first + 1) / sx).roundToInt()) {
                // The part of this pixel that's ink, looked at in 16 places.
                var n = 0
                for (j in 0..3) for (k in 0..3) {
                    val yy = kotlin.math.floor(r.y.first + (y + (j + 0.5f) / 4) * sy).toInt(); val xx = (r.x.first + (x + (k + 0.5f) / 4) * sx).toInt()
                    if (yy in r.y && xx in 0 until w && ink[yy * w + xx]) n++
                }
                out.v[(top + y) * out.w + ROOM + x] = 255 - n * 14
            }
            at += top - ROOM / 2 until top + LETTER + ROOM / 2
            // Where it is on the box, as the words are measured: at the height of its left end, which is what's level with them.
            val my = (r.y.first + r.y.last) / 2f - half; val x0 = r.x.first.toFloat()
            val cx = ox + x0 * c - my * s; val cy = oy + my * c; val tall = r.y.last - r.y.first + 1
            places += Print("", cx.roundToInt(), (cy - tall / 2f).roundToInt(), (cx + (r.x.last - r.x.first)).roundToInt(), (cy + tall / 2f).roundToInt())
        }
        return Ready(out, at, places)
    }

    /** The heights at which there's a row of print, by how much of the [dots] there is on each line. Low ones aren't print. */
    private fun split(dots: BooleanArray, w: Int, h: Int, high: Int): List<IntRange> {
        val all = IntArray(h) { y -> (0 until w).count { dots[y * w + it] } }
        // A busy line of a row, not the busiest: an underline would be that.
        val busy = all.filter { it > 0 }.sorted().let { if (it.isEmpty()) return emptyList() else it[it.size * 3 / 4] }
        val runs = mutableListOf<IntRange>(); var start = -1
        // Between two rows of dots there may be nothing; between two of letters there's more of it.
        val space = max(1, high / 9)
        for (y in 0..h) {
            val on = y < h && (y - space..y).maxOf { all.getOrElse(it) { 0 } } > busy * 0.18f
            if (on && start < 0) start = y
            if (!on && start >= 0) { if (y - start >= high * 0.6f) runs += start until y; start = -1 }
        }
        return runs.flatMap { cut(it, all, dots, w, h) }.map { r -> r.dropWhile { all[it] == 0 }.let { if (it.isEmpty()) r else it.first()..it.last { y -> all[y] > 0 } } }
    }

    /** [run] as two rows (or more) if it's as high as that: cut where there's the least ink over the height of a dot. */
    private fun cut(run: IntRange, own: IntArray, dots: BooleanArray, w: Int, h: Int): List<IntRange> {
        val tall = run.last - run.first + 1
        if (tall < 16) return listOf(run)
        val reach = max(1, tall / 28)
        val at = (run.first + tall * 3 / 10..run.last - tall * 3 / 10).minByOrNull { y -> (y - reach..y + reach).sumOf { own.getOrElse(it) { 0 } } * 100 + abs(2 * y - run.first - run.last) } ?: return listOf(run)
        val halves = listOf(run.first until at, at..run.last)
        // Letters are up to 1.8 times as high as they're wide. Higher than that, it's two rows.
        val letter = (halves + listOf(run)).maxOf { r -> usual(join(dots, w, h, r, max(2, tall / 14)), w, r) }
        val whole = letter > 0 && tall / letter >= 1.95f
        return if (whole) halves.flatMap { cut(it, own, dots, w, h) } else listOf(run)
    }

    /** Each pixel by the greatest (as [better] says) within [r] of it, in both directions. */
    private inline fun most(v: IntArray, w: Int, h: Int, r: Int, better: (Int, Int) -> Boolean): IntArray {
        val a = IntArray(v.size)
        for (y in 0 until h) for (x in 0 until w) { var m = v[y * w + x]; for (i in max(0, x - r)..min(w - 1, x + r)) { val p = v[y * w + i]; if (better(p, m)) m = p }; a[y * w + x] = m }
        val b = IntArray(v.size)
        for (y in 0 until h) for (x in 0 until w) { var m = a[y * w + x]; for (j in max(0, y - r)..min(h - 1, y + r)) { val p = a[j * w + x]; if (better(p, m)) m = p }; b[y * w + x] = m }
        return b
    }

    private fun blur(v: IntArray, w: Int, h: Int, r: Int): IntArray {
        val a = IntArray(v.size)
        for (y in 0 until h) for (x in 0 until w) { var s = 0; var n = 0; for (i in max(0, x - r)..min(w - 1, x + r)) { s += v[y * w + i]; n++ }; a[y * w + x] = s / n }
        val b = IntArray(v.size)
        for (y in 0 until h) for (x in 0 until w) { var s = 0; var n = 0; for (j in max(0, y - r)..min(h - 1, y + r)) { s += a[j * w + x]; n++ }; b[y * w + x] = s / n }
        return b
    }
}
