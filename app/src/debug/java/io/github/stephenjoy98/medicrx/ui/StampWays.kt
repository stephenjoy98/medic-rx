package io.github.stephenjoy98.medicrx.ui

import android.graphics.Bitmap
import android.graphics.Color
import android.util.Log
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Logs what ML Kit reads in a stamp of separate dots after each of many ways to join them, to see which one works. */
object StampWays {
    private class Gray(val w: Int, val h: Int, val v: FloatArray) {
        fun at(x: Int, y: Int) = v[y.coerceIn(0, h - 1) * w + x.coerceIn(0, w - 1)]
        fun map(f: (Int, Int) -> Float) = Gray(w, h, FloatArray(w * h) { f(it % w, it / w) })
        fun darkest(r: Int) = map { x, y -> (-r..r).minOf { at(x + it, y) } }.let { a -> a.map { x, y -> (-r..r).minOf { a.at(x, y + it) } } }
        fun lightest(r: Int) = map { x, y -> (-r..r).maxOf { at(x + it, y) } }.let { a -> a.map { x, y -> (-r..r).maxOf { a.at(x, y + it) } } }
        fun blur(r: Int): Gray {
            fun once(g: Gray) = g.map { x, y -> (-r..r).sumOf { g.at(x + it, y).toDouble() }.toFloat() / (2 * r + 1) }.let { a -> a.map { x, y -> (-r..r).sumOf { a.at(x, y + it).toDouble() }.toFloat() / (2 * r + 1) } }
            return once(once(this))
        }
        fun bitmap(): Bitmap = Bitmap.createBitmap(IntArray(w * h) { val g = v[it].roundToInt().coerceIn(0, 255); Color.rgb(g, g, g) }, w, h, Bitmap.Config.ARGB_8888)
    }

    private fun gray(b: Bitmap): Gray {
        val p = IntArray(b.width * b.height); b.getPixels(p, 0, b.width, 0, 0, b.width, b.height)
        return Gray(b.width, b.height, FloatArray(p.size) { 0.3f * Color.red(p[it]) + 0.59f * Color.green(p[it]) + 0.11f * Color.blue(p[it]) })
    }

    private fun Bitmap.sized(x: Float, y: Float) = Bitmap.createScaledBitmap(this, (width * x).roundToInt(), (height * y).roundToInt(), true)

    /** The rows of print moved [gap] apart, by where there's (nearly) no ink between them. */
    private fun apart(g: Gray, gap: Int): Bitmap {
        val paper = g.v.sorted()[g.v.size * 3 / 4]
        val ink = FloatArray(g.h) { y -> (0 until g.w).sumOf { max(0f, paper - g.at(it, y) - 40).toDouble() }.toFloat() }
        val rows = mutableListOf<IntRange>()
        var start = -1
        for (y in 0..g.h) { val on = y < g.h && ink[y] > ink.max() * 0.12f; if (on && start < 0) start = y; if (!on && start >= 0) { if (y - start > 8) rows += start until y; start = -1 } }
        val h = max(1, rows.sumOf { it.last - it.first + 1 + 2 * gap })
        val out = FloatArray(g.w * h) { paper }
        var at = 0
        for (r in rows) { at += gap; for (y in r) { for (x in 0 until g.w) out[at * g.w + x] = g.at(x, y); at++ }; at += gap }
        return Gray(g.w, h, out).bitmap()
    }

    fun log(name: String, whole: Bitmap) {
        val reader = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        reader.process(InputImage.fromBitmap(whole, 0)).addOnSuccessListener { t ->
            val heads = t.textBlocks.flatMap { it.lines }.filter { Regex("(?i)(LOT|EXP).*").matches(it.text) }.mapNotNull { it.boundingBox }
            if (heads.isEmpty()) { Log.i("StampWays", "$name: no words"); return@addOnSuccessListener }
            val h = heads.maxOf { it.height() }
            val x0 = max(0, heads.maxOf { it.right } + h / 4); val y0 = max(0, heads.minOf { it.top } - 2 * h)
            val x1 = min(whole.width, x0 + 14 * h); val y1 = min(whole.height, heads.maxOf { it.bottom } + 2 * h)
            val crop = Bitmap.createBitmap(whole, x0, y0, x1 - x0, y1 - y0)
            val g = gray(crop)
            Log.i("StampWays", "$name: words ${h}px high, crop ${crop.width}x${crop.height}")
            val ways = buildList<Pair<String, () -> Bitmap>> {
                add("crop" to { crop })
                for (s in listOf(0.75f, 0.5f, 0.35f, 0.25f)) { add("whole x$s" to { whole.sized(s, s) }); add("crop x$s" to { crop.sized(s, s) }) }
                for (r in listOf(1, 2, 3, 4, 6)) {
                    add("blur $r" to { g.blur(r).bitmap() })
                    add("dark $r" to { g.darkest(r).bitmap() })
                    add("close $r" to { g.darkest(r).lightest(r).bitmap() })
                    add("close $r blur 2" to { g.darkest(r).lightest(r).blur(2).bitmap() })
                    add("close $r blur 2 x0.5" to { g.darkest(r).lightest(r).blur(2).bitmap().sized(0.5f, 0.5f) })
                    add("close $r narrow" to { g.darkest(r).lightest(r).blur(2).bitmap().sized(0.45f, 0.65f) })
                    add("close $r apart" to { apart(g.darkest(r).lightest(r).blur(1), h) })
                    add("close $r apart narrow" to { apart(g.darkest(r).lightest(r).blur(1), h).sized(0.65f, 1f) })
                    add("close $r apart x0.5" to { apart(g.darkest(r).lightest(r).blur(1), h).sized(0.5f, 0.5f) })
                }
            }
            fun next(i: Int) {
                if (i == ways.size) { Log.i("StampWays", "$name: done"); reader.close(); return }
                val b = runCatching { ways[i].second() }.getOrNull()?.takeIf { it.width >= 32 && it.height >= 32 }
                if (b == null) return next(i + 1)
                reader.process(InputImage.fromBitmap(b, 0)).addOnCompleteListener { r ->
                    Log.i("StampWays", "$name: ${ways[i].first}: ${if (r.isSuccessful) r.result.text.replace("\n", " | ") else r.exception.toString()}")
                    next(i + 1)
                }
            }
            next(0)
        }
    }
}
