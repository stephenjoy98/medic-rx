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

    /**
     * How the letters are drawn: as thick as they're stamped, or with a line through their middle ([line] is half its width, 0 is
     * as stamped); and how [wide] most are for their height.
     */
    enum class Pen(val line: Float, val wide: Float) { DOTS(0f, 0.65f), LINE(2.6f, 0.65f), WIDE(2.6f, 0.9f), FINE(1.8f, 0.8f) }

    /** How high the letters are drawn, and the white around them. */
    private const val LETTER = 44
    private const val ROOM = 40

    /** What's beside [words] ("LOT:", "EXP:"), which lean by [lean] degrees (down to the right is more), or null when there's no stamp. */
    fun ready(whole: Grey, words: List<Print>, lean: Float, pen: Pen = Pen.DOTS): Ready? {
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

        return draw(marks, wide, 2 * half, high, lean + more, ox, oy, half, pen)
    }

    /** What [raised] made: [picture], and where something read in it is on the box. */
    class Raised(val picture: Grey, private val scale: Float, private val ox: Float, private val oy: Float, private val half: Int, lean: Float) {
        private val c = cos(Math.toRadians(lean.toDouble())).toFloat(); private val s = sin(Math.toRadians(lean.toDouble())).toFloat()

        /** [text] read at this place of the picture, level with its word as in [Ready]. */
        fun place(text: String, left: Int, top: Int, right: Int, bottom: Int): Print {
            val x = left / scale; val y = (top + bottom) / 2 / scale - half; val tall = (bottom - top) / scale
            val cx = ox + x * c - y * s; val cy = oy + y * c
            return Print(text, cx.roundToInt(), (cy - tall / 2).roundToInt(), (cx + (right - left) / scale).roundToInt(), (cy + tall / 2).roundToInt())
        }
    }

    /**
     * What's beside [words], for letters that are pressed into the box and have no ink: only their edges show, one side lit and the other in
     * the shade. It's set straight, and what differs from the paper around it is made to stand out, faint letters as much as clear ones.
     */
    fun raised(whole: Grey, words: List<Print>, lean: Float): Raised? {
        if (words.isEmpty()) return null
        val high = words.maxOf { it.height }
        if (high < 8) return null
        val ox = words.maxOf { it.right } + high * 0.3f; val oy = (words.minOf { it.top } + words.maxOf { it.bottom }) / 2f
        val half = ((words.maxOf { it.bottom } - words.minOf { it.top }) / 2f + 1.3f * high).roundToInt()
        val wide = min(20 * high, (whole.w - ox).toInt())
        if (wide < 3 * high) return null
        val scale = LETTER / high.toFloat(); val w = (wide * scale).toInt(); val h = (2 * half * scale).toInt()
        val a = Math.toRadians(lean.toDouble()); val c = cos(a).toFloat(); val s = sin(a).toFloat()
        val g = IntArray(w * h)
        // Eight times finer than a byte, or the blurs below would round the faintest edges away.
        for (y in 0 until h) for (x in 0 until w) { val dx = x / scale; val dy = y / scale - half; g[y * w + x] = (whole.at(ox + dx * c - dy * s, oy + dx * s + dy * c) * 8).roundToInt() }
        val soft = blur(g, w, h, 1)
        val paper = blur(blur(g, w, h, LETTER / 2), w, h, LETTER / 2)
        val off = IntArray(w * h) { soft[it] - paper[it] }
        // How much letters around here differ from the paper; at least a third of what the clearest do, or the paper's own grain would show.
        val near = blur(most(IntArray(off.size) { abs(off[it]) }, w, h, LETTER / 2) { p, q -> p > q }, w, h, LETTER / 2)
        val least = max(24, near.sorted()[near.size * 95 / 100] / 3)
        return Raised(Grey(w, h, IntArray(w * h) { (175 + off[it] * 150 / max(least, near[it])).coerceIn(0, 255) }), scale, ox, oy, half, lean)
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
     * The lines [y] of [all] with their dots joined: a short line wherever two bits of ink are at most a seventh of the height ([gap])
     * apart and aren't connected near there already. Between letters there's more. Nothing else is filled: the loops of a small 4 or
     * 9 would close, and a 9 without its loop is read as an S.
     */
    private fun join(all: BooleanArray, w: Int, h: Int, y: IntRange, gap: Int = ((y.last - y.first) * 0.15f).roundToInt()): BooleanArray {
        val ink = BooleanArray(w * h) { all[it] && it / w in y }
        fun on(x: Int, j: Int) = x in 0 until w && j in y && ink[j * w + x]
        // What's connected to a pixel within this far of it.
        val r = gap * 3 / 2 + 2; val side = 2 * r + 1
        val seen = IntArray(side * side); var turn = 0; val stack = IntArray(side * side)
        val near = IntArray(w * h) { -1 }
        val mark = numbered(ink, w, y)
        for (p in ink.indices) {
            val x = p % w; val j = p / w
            // Only the edges of the ink can be the nearest.
            if (!ink[p] || on(x - 1, j) && on(x + 1, j) && on(x, j - 1) && on(x, j + 1)) continue
            turn++; var n = 0; stack[n++] = r * side + r; seen[r * side + r] = turn
            while (n > 0) {
                val c = stack[--n]
                for (b in max(0, c / side - 1)..min(side - 1, c / side + 1)) for (a in max(0, c % side - 1)..min(side - 1, c % side + 1)) {
                    val at = b * side + a
                    if (seen[at] != turn && on(x + a - r, j + b - r)) { seen[at] = turn; stack[n++] = at }
                }
            }
            var best = gap * gap + 1
            for (dy in -gap..gap) for (dx in -gap..gap) {
                val far = dx * dx + dy * dy
                if (far < best && on(x + dx, j + dy) && seen[(dy + r) * side + dx + r] != turn) { best = far; near[p] = (j + dy) * w + x + dx }
            }
        }
        val out = ink.copyOf(); val thick = max(1, (y.last - y.first) / 24)
        fun far(p: Int, q: Int) = (p % w - q % w) * (p % w - q % w) + (p / w - q / w) * (p / w - q / w)
        // Between two separate marks where they're nearest; within one, points that are each other's nearest. Not a fan of lines.
        val nearest = HashMap<Long, Int>()
        for (p in near.indices) { val q = near[p]; if (q >= 0 && mark[p] != mark[q]) nearest.merge(min(mark[p], mark[q]).toLong() shl 32 or max(mark[p], mark[q]).toLong(), p) { a, b -> if (far(a, near[a]) <= far(b, near[b])) a else b } }
        val across = nearest.values.toSet()
        for (p in near.indices) {
            val q = near[p]
            // A loop is left open at its corners. Straight down are two rows of a 5, which would get a box on top and be read as a 3.
            if (q < 0 || p !in across && (abs(p % w - q % w) * 2 < abs(p / w - q / w) || near[q] < 0 || abs(near[q] % w - p % w) > 1 || abs(near[q] / w - p / w) > 1)) continue
            for (k in 0..gap) {
                val t = k / gap.toFloat()
                val x = (p % w + t * (q % w - p % w)).roundToInt(); val j = (p / w + t * (q / w - p / w)).roundToInt()
                for (b in j - thick..j + thick) for (a in x - thick..x + thick) if (a in 0 until w && b in y) out[b * w + a] = true
            }
        }
        return out
    }

    /** Each pixel of [ink] in the lines [y] with the number of the separate mark it's in, 0 for paper. */
    private fun numbered(ink: BooleanArray, w: Int, y: IntRange): IntArray {
        val mark = IntArray(ink.size); var marks = 0; val stack = IntArray(ink.size)
        for (start in ink.indices) if (ink[start] && mark[start] == 0) {
            var n = 0; stack[n++] = start; mark[start] = ++marks
            while (n > 0) {
                val p = stack[--n]
                for (j in max(y.first, p / w - 1)..min(y.last, p / w + 1)) for (i in max(0, p % w - 1)..min(w - 1, p % w + 1)) { val q = j * w + i; if (ink[q] && mark[q] == 0) { mark[q] = marks; stack[n++] = q } }
            }
        }
        return mark
    }

    /** How wide most letters are in the lines [y] of [ink], or 0 when there are none. */
    private fun usual(ink: BooleanArray, w: Int, y: IntRange): Float {
        val letters = mutableListOf<Int>(); var n = 0; val tall = y.last - y.first + 1
        for (x in 0..w) if (x < w && y.any { ink[it * w + x] }) n++ else if (n > 0) { letters += n; n = 0 }
        return letters.filter { it > tall / 3 && it < tall * 1.6f }.sorted().let { if (it.isEmpty()) 0f else it[it.size / 2].toFloat() }
    }

    /** Draws the rows of [marks] apart, with their dots joined, each as high as ordinary letters and as wide. */
    private fun draw(marks: List<Mark>, w: Int, h: Int, high: Int, lean: Float, ox: Float, oy: Float, half: Int, pen: Pen): Ready? {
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
            Row(r, first..last, (pen.wide * tall / usual).coerceIn(0.45f, 1f))
        }
        if (found.isEmpty()) return null
        val scale = found.map { LETTER.toFloat() / (it.y.last - it.y.first + 1) }
        val out = Grey(found.indices.maxOf { ((found[it].x.last - found[it].x.first + 1) * scale[it] * found[it].narrow).roundToInt() } + 2 * ROOM, found.size * (LETTER + ROOM) + ROOM)
        val places = mutableListOf<Print>(); val at = mutableListOf<IntRange>()
        val a = Math.toRadians(lean.toDouble()); val c = cos(a).toFloat(); val s = sin(a).toFloat()
        found.forEachIndexed { i, r ->
            val top = ROOM + i * (LETTER + ROOM); val sx = 1 / (scale[i] * r.narrow); val sy = 1 / scale[i]
            if (pen.line > 0) {
                val thin = thin(ink, w, r.y, r.x)
                val reach = kotlin.math.ceil(pen.line + 1).toInt()
                for (yy in r.y) for (xx in r.x) if (thin[yy * w + xx]) {
                    val px = ROOM + (xx - r.x.first + 0.5f) / sx; val py = top + (yy - r.y.first + 0.5f) / sy
                    for (j in py.toInt() - reach..py.toInt() + reach) for (k in px.toInt() - reach..px.toInt() + reach) if (j in 0 until out.h && k in 0 until out.w) {
                        val far = kotlin.math.hypot(k + 0.5f - px, j + 0.5f - py)
                        val v = 31 + ((far - pen.line + 0.5f).coerceIn(0f, 1f) * 224).roundToInt()
                        if (v < out.v[j * out.w + k]) out.v[j * out.w + k] = v
                    }
                }
            } else for (y in -4 until LETTER + 4) for (x in 0 until ((r.x.last - r.x.first + 1) / sx).roundToInt()) {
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

    /** The middle line of the strokes of [ink] in this part of it, one pixel wide (Zhang and Suen's thinning). */
    private fun thin(ink: BooleanArray, w: Int, ys: IntRange, xs: IntRange): BooleanArray {
        val on = BooleanArray(ink.size); for (y in ys) for (x in xs) on[y * w + x] = ink[y * w + x]
        fun at(x: Int, y: Int) = x in xs && y in ys && on[y * w + x]
        val away = ArrayList<Int>()
        do {
            var changed = false
            for (second in listOf(false, true)) {
                away.clear()
                for (y in ys) for (x in xs) if (on[y * w + x]) {
                    val n = at(x, y - 1); val ne = at(x + 1, y - 1); val e = at(x + 1, y); val se = at(x + 1, y + 1)
                    val s = at(x, y + 1); val sw = at(x - 1, y + 1); val o = at(x - 1, y); val nw = at(x - 1, y - 1)
                    val around = booleanArrayOf(n, ne, e, se, s, sw, o, nw)
                    if (around.count { it } !in 2..6 || (0..7).count { !around[it] && around[(it + 1) % 8] } != 1) continue
                    if (if (second) !(n && e && o) && !(n && s && o) else !(n && e && s) && !(e && s && o)) away += y * w + x
                }
                for (p in away) on[p] = false
                if (away.isNotEmpty()) changed = true
            }
        } while (changed)
        return on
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
