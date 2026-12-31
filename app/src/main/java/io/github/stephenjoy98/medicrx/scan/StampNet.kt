package io.github.stephenjoy98.medicrx.scan

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/** A grey picture of [w] x [h], with room for shades finer than a byte. */
class Shades(val w: Int, val h: Int, val v: FloatArray = FloatArray(w * h))

/**
 * What a line says, and how [sure] that is of its least sure letter: 0 to 1. [doubt]: how likely a Q still is where a 0 was read, or a 0 where
 * a Q was, at the likeliest place. A stamp's Q may differ from its 0 by a single dot.
 */
data class Line(val text: String, val sure: Float, val doubt: Float = 0f)

/**
 * The small network that reads one stamped line. It has convolutions only, so this page of code runs it and no library is needed. The file
 * says what the layers and the letters are (tools/stamps/export.py writes it and explains the format), so a newer one can have more of either.
 * An O is always read as a zero: stamps draw both alike. Pure Kotlin, no Android.
 */
class StampNet(file: ByteArray) {
    private class Layer(val from: Int, val to: Int, val h: Int, val w: Int, val padY: Int, val padX: Int, val cut: Boolean, val poolY: Int, val poolX: Int, val add: FloatArray, val k: FloatArray)

    private val letters: String
    private val layers: List<Layer>

    init {
        val b = ByteBuffer.wrap(file).order(ByteOrder.LITTLE_ENDIAN)
        require(String(ByteArray(4).also(b::get), Charsets.US_ASCII) == "STMP" && b.int == 1) { "Not a stamp model this app knows" }
        letters = String(ByteArray(b.int).also(b::get), Charsets.US_ASCII)
        layers = List(b.int) {
            val n = IntArray(9) { b.int }
            val scale = FloatArray(n[1]) { b.float }; val add = FloatArray(n[1]) { b.float }
            val one = n[0] * n[2] * n[3]
            Layer(n[0], n[1], n[2], n[3], n[4], n[5], n[6] == 1, n[7], n[8], add, FloatArray(n[1] * one) { b.get() * scale[it / one] })
        }
        require(!b.hasRemaining() && layers.last().to == letters.length + 1) { "The stamp model is damaged" }
    }

    /** What [line] says, as [even] makes it: [HIGH] pixels high. */
    fun read(line: Shades): Line {
        var x = line.v; var h = line.h; var w = line.w
        for (l in layers) {
            val oh = h + 2 * l.padY - l.h + 1; val ow = w + 2 * l.padX - l.w + 1
            val ph = oh / l.poolY; val pw = ow / l.poolX
            val out = FloatArray(l.to * ph * pw); val now = FloatArray(oh * ow)
            for (o in 0 until l.to) {
                now.fill(l.add[o])
                for (i in 0 until l.from) for (ky in 0 until l.h) for (kx in 0 until l.w) {
                    val k = l.k[((o * l.from + i) * l.h + ky) * l.w + kx]
                    if (k == 0f) continue
                    // Outside the picture is nothing, so only where the kernel's place is in it.
                    val x0 = max(0, l.padX - kx); val n = min(ow, w + l.padX - kx) - x0
                    for (y in max(0, l.padY - ky) until min(oh, h + l.padY - ky)) add(now, y * ow + x0, x, (i * h + y + ky - l.padY) * w + x0 + kx - l.padX, n, k)
                }
                if (l.cut) for (j in now.indices) if (now[j] < 0f) now[j] = 0f
                for (y in 0 until ph) for (c in 0 until pw) {
                    var most = Float.NEGATIVE_INFINITY
                    for (j in 0 until l.poolY) for (m in 0 until l.poolX) most = max(most, now[(y * l.poolY + j) * ow + c * l.poolX + m])
                    out[(o * ph + y) * pw + c] = most
                }
            }
            x = out; h = ph; w = pw
        }
        return text(x, w)
    }

    /** By itself, so that the phone's compiler can do several numbers at a time. */
    private fun add(to: FloatArray, t: Int, from: FloatArray, f: Int, n: Int, k: Float) { for (j in 0 until n) to[t + j] += from[f + j] * k }

    /** The likeliest letter of each column; the same one in a row counts once, and "no letter" (0) between two sets them apart. */
    private fun text(scores: FloatArray, w: Int): Line {
        val n = letters.length + 1; val zero = letters.indexOf('0') + 1; val q = letters.indexOf('Q') + 1; var doubt = 0f
        val out = StringBuilder(); val sure = mutableListOf<Float>(); var before = 0
        for (c in 0 until w) {
            var best = 0
            for (i in 1 until n) if (scores[i * w + c] > scores[best * w + c]) best = i
            var sum = 0f
            for (i in 0 until n) sum += exp(scores[i * w + c] - scores[best * w + c])
            // A model that doesn't know Q has no doubt about it either.
            if (q > 0 && (best == zero || best == q)) doubt = max(doubt, exp(scores[(zero + q - best) * w + c] - scores[best * w + c]) / sum)
            if (best != 0 && best == before) sure[sure.lastIndex] = max(sure.last(), 1 / sum)
            else if (best != 0) { out.append(letters[best - 1]); sure += 1 / sum }
            before = best
        }
        return Line(out.toString(), sure.minOrNull() ?: 0f, doubt)
    }

    companion object {
        /** How high a line goes in. */
        const val HIGH = 32

        /** [g] as the network was taught lines look: [HIGH] pixels high in its own shape, its light and contrast evened out. */
        fun even(g: Shades): Shades {
            val w = (g.w * HIGH / g.h.toFloat()).toInt().coerceIn(40, 400)
            val a = resized(g, w, HIGH)
            val s = a.v.sortedArray(); val low = share(s, 0.03f); val high = share(s, 0.97f)
            val middle = (low + high) / 2; val half = max(high - low, 0.03f) / 2
            for (i in a.v.indices) a.v[i] = ((a.v[i] - middle) / half).coerceIn(-2f, 2f)
            return a
        }

        /** What [share] of the sorted numbers are below, between two of them if need be. */
        fun share(sorted: FloatArray, share: Float): Float {
            val at = share * (sorted.size - 1); val i = floor(at).toInt()
            return sorted[i] + (sorted[min(i + 1, sorted.lastIndex)] - sorted[i]) * (at - i)
        }

        /** Each new pixel is the mean of those it covers, or lies between them when [g] is less high than [h]. */
        private fun resized(g: Shades, w: Int, h: Int): Shades {
            val smooth = g.h < h
            val across = Shades(w, g.h)
            spread(g.w, w, smooth) { x, from, part -> for (y in 0 until g.h) { var s = 0f; for (i in part.indices) s += g.v[y * g.w + from + i] * part[i]; across.v[y * w + x] = s } }
            val out = Shades(w, h)
            spread(g.h, h, smooth) { y, from, part -> for (i in part.indices) for (x in 0 until w) out.v[y * w + x] += across.v[(from + i) * w + x] * part[i] }
            return out
        }

        /** For each of [new] pixels in place of [old]: the first old one it's made of, and how much of it and those after it. */
        private inline fun spread(old: Int, new: Int, smooth: Boolean, use: (Int, Int, FloatArray) -> Unit) {
            val step = old / new.toFloat(); val wide = max(step, 1f); val reach = if (smooth) wide else wide / 2
            for (i in 0 until new) {
                val middle = (i + 0.5f) * step
                val from = max(0, (middle - reach + 0.5f).toInt()); val to = min(old, (middle + reach + 0.5f).toInt())
                val part = FloatArray(to - from) { val d = (from + it + 0.5f - middle) / wide; if (smooth) max(0f, 1 - kotlin.math.abs(d)) else if (d > -0.5f && d <= 0.5f) 1f else 0f }
                val sum = part.sum()
                for (j in part.indices) part[j] /= sum
                use(i, from, part)
            }
        }
    }
}
