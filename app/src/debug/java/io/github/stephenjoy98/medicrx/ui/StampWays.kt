package io.github.stephenjoy98.medicrx.ui

import android.graphics.Bitmap
import android.graphics.Color
import android.util.Log
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlin.math.max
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

    /** The paper made evenly white: every pixel by the lightest near it, so shade goes and thin grey words get darker. */
    private fun even(g: Gray): Gray {
        // Looked for in a small copy, as the lightest of a wide area takes long.
        val k = 8
        val small = Gray(g.w / k + 1, g.h / k + 1, FloatArray((g.w / k + 1) * (g.h / k + 1)) { i -> val x = i % (g.w / k + 1) * k; val y = i / (g.w / k + 1) * k; (0 until k).maxOf { g.at(x + it, y + it) } }).lightest(4).blur(4)
        val raw = g.map { x, y -> (g.at(x, y) / max(20f, small.at(x / k, y / k))).coerceAtMost(1f) }
        val dark = raw.v.sorted()[raw.v.size / 200]
        return raw.map { x, y -> ((raw.at(x, y) - dark) / max(0.1f, 0.92f - dark)).coerceIn(0f, 1f) * 255 }
    }

    fun log(name: String, original: Bitmap) {
        val reader = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        val tries = buildList<Pair<String, () -> Bitmap>> {
            for (zoom in listOf(1f, 0.75f, 0.5f)) {
                val b = original.sized(zoom, zoom); val g = gray(b); val e = even(g)
                fun way(n: String, make: () -> Bitmap) = add("at $zoom, $n" to make)
                way("as it is") { b }
                way("even") { e.bitmap() }
                for (s in listOf(0.75f, 0.6f, 0.5f, 0.4f, 0.33f, 0.25f)) { way("x$s") { b.sized(s, s) }; way("even x$s") { e.bitmap().sized(s, s) } }
                for (r in 1..4) {
                    way("close $r") { g.darkest(r).lightest(r).bitmap() }
                    way("even close $r") { e.darkest(r).lightest(r).bitmap() }
                    way("even close $r blur 1") { e.darkest(r).lightest(r).blur(1).bitmap() }
                    way("even close $r x0.5") { e.darkest(r).lightest(r).blur(1).bitmap().sized(0.5f, 0.5f) }
                    way("even close $r narrow") { e.darkest(r).lightest(r).blur(1).bitmap().sized(0.6f, 0.8f) }
                }
                way("even x0.5 close 1") { gray(e.bitmap().sized(0.5f, 0.5f)).darkest(1).lightest(1).bitmap() }
                way("even x0.5 close 2") { gray(e.bitmap().sized(0.5f, 0.5f)).darkest(2).lightest(2).bitmap() }
            }
        }
        fun next(i: Int) {
            if (i == tries.size) { Log.i("StampWays", "$name: done"); reader.close(); return }
            val began = System.nanoTime()
            val b = tries[i].second()
            val made = (System.nanoTime() - began) / 1_000_000
            reader.process(InputImage.fromBitmap(b, 0)).addOnCompleteListener { r ->
                val text = if (r.isSuccessful) r.result.text.replace("\n", " | ") else r.exception.toString()
                val marks = (if ("497090" in text) "L" else "-") + (if (Regex("2028 ?-? ?JA").containsMatchIn(text)) "D" else "-") + (if ("LOT" in text && "EXP" in text) "W" else "-")
                Log.i("StampWays", "$name: $marks ${tries[i].first} (${made} ms): $text")
                next(i + 1)
            }
        }
        next(0)
    }
}
