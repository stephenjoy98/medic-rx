package io.github.stephenjoy98.medicrx

import io.github.stephenjoy98.medicrx.scan.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The hints beside the coloured boxes, and where those boxes go. */
class SightTest {
    /** Strokes 6 pixels wide on paper, blurred [soft] times. */
    private fun words(paper: Int = 215, ink: Int = 40, soft: Int = 0, shine: Boolean = false): Grey {
        val g = Grey(300, 60)
        for (i in g.v.indices) { val x = i % 300; val y = i / 300; g.v[i] = if (shine && x in 100..199) 255 else if (y in 15..45 && x % 24 < 6 && x > 20) ink else paper }
        repeat(soft) {
            val from = g.v.copyOf()
            for (i in g.v.indices) { val x = i % 300; val y = i / 300; var sum = 0; var n = 0; for (b in y - 2..y + 2) for (a in x - 2..x + 2) if (a in 0..299 && b in 0..59) { sum += from[b * 300 + a]; n++ }; g.v[i] = sum / n }
        }
        return g
    }

    @Test fun nothingWrong() { assertNull(Sight.problem(words(), 30)); assertNull(Sight.problem(words(paper = 255), 30)); assertNull(Sight.problem(words(soft = 1), 30)) }
    @Test fun dark() = assertEquals(Problem.DARK, Sight.problem(words(paper = 50, ink = 12), 30))
    @Test fun small() = assertEquals(Problem.SMALL, Sight.problem(words(), 11))
    @Test fun glare() = assertEquals(Problem.GLARE, Sight.problem(words(paper = 170, shine = true), 30))
    @Test fun blurry() = assertEquals(Problem.BLURRY, Sight.problem(words(soft = 6), 30))

    @Test fun where() {
        val din = Print("DIN 02273357", 100, 100, 400, 140); val lot = Print("LOT:", 100, 200, 180, 230); val number = Print("497090", 240, 195, 420, 235)
        val exp = Print("EXP: 2028 SE", 100, 260, 420, 300); val n = Print("80 Tablets", 100, 340, 360, 380)
        val seen = Layout.seen(listOf(din, lot, number, exp, n, Print("Best taken with 250 mL water", 100, 400, 500, 430)))
        assertEquals(Look.entries.toSet(), seen.keys)
        assertEquals(listOf(100, 195, 420, 235), seen.getValue(Look.LOT).let { listOf(it.left, it.top, it.right, it.bottom) })
        assertEquals(260, seen.getValue(Look.EXPIRY).top); assertEquals(340, seen.getValue(Look.SIZE).top)
        assertEquals(emptySet<Look>(), Layout.seen(listOf(Print("BEST BEFORE BED", 0, 0, 200, 30), Print("Take 1 tablet every 4 hours", 0, 50, 300, 80))).keys)
    }
}
