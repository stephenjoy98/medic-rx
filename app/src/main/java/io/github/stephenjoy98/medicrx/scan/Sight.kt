package io.github.stephenjoy98.medicrx.scan

/** Why words that are in view can't be read, with what helps. */
enum class Problem(val help: String) {
    DARK("Too dark: turn on the light"), SMALL("Too small: move closer"), GLARE("Tilt it: there's glare"), BLURRY("Blurry: hold still")
}

/** Where the words for one thing are in the camera's picture, as shares of its width and height, and what's in the way of reading them. */
data class Sighting(val left: Float, val top: Float, val right: Float, val bottom: Float, val problem: Problem? = null)

/** Everything seen in one picture, with the picture's shape: its width over its height. */
data class InView(val shape: Float, val seen: Map<Look, Sighting>)

/**
 * Tells what's wrong with a piece of a picture that has words in it. Only said when it's plain to see: a wrong hint is worse than none,
 * as people would move a box that was fine. Pure Kotlin, no Android.
 */
object Sight {
    /** What's wrong with [g], the part of the picture around words [height] pixels tall. */
    fun problem(g: Grey, height: Int): Problem? {
        if (g.w < 8 || g.h < 8) return Problem.SMALL
        val many = IntArray(256); for (v in g.v) many[v.coerceIn(0, 255)]++
        /** The brightness that this share of the picture is darker than. */
        fun at(share: Float): Int { var n = 0; for (i in many.indices) { n += many[i]; if (n >= share * g.v.size) return i }; return 255 }
        val dark = at(0.05f); val light = at(0.95f)
        if (light < 70) return Problem.DARK
        if (height < SMALL) return Problem.SMALL
        // A patch of pure white on paper that isn't: a light shining on it. White paper in good light is all the same.
        val white = (250..255).sumOf { many[it] } / g.v.size.toFloat()
        if (white in 0.12f..0.7f && at((1 - white) * 0.75f) < 205) return Problem.GLARE
        // How much of the way from ink to paper the sharpest edges go within 2 pixels. Hardly any contrast says nothing.
        if (light - dark < 40) return null
        val steps = IntArray(256)
        for (y in 0 until g.h - 2) for (x in 0 until g.w - 2) {
            val v = g.v[y * g.w + x]
            steps[maxOf(kotlin.math.abs(v - g.v[y * g.w + x + 2]), kotlin.math.abs(v - g.v[(y + 2) * g.w + x])).coerceAtMost(255)]++
        }
        var n = 0; var edge = 255
        while (edge > 0) { n += steps[edge]; if (n >= g.v.size / 200) break; edge-- }
        return Problem.BLURRY.takeIf { edge < 0.4f * (light - dark) }
    }

    /** Letters less tall than this, in pixels, are seldom read right. */
    private const val SMALL = 16
}
