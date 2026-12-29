package io.github.stephenjoy98.medicrx

import io.github.stephenjoy98.medicrx.scan.Grey
import io.github.stephenjoy98.medicrx.scan.LabelText
import io.github.stephenjoy98.medicrx.scan.Layout
import io.github.stephenjoy98.medicrx.scan.Print
import io.github.stephenjoy98.medicrx.scan.Stamp
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

class StampTest {
    private val dots = mapOf(
        '0' to "01110 10001 10001 10001 10001 10001 01110", '2' to "01110 10001 00001 00010 00100 01000 11111",
        '4' to "00010 00110 01010 10010 11111 00010 00010", '7' to "11111 00001 00010 00100 00100 01000 01000",
        '8' to "01110 10001 10001 01110 10001 10001 01110", '9' to "01110 10001 10001 01111 00001 00001 01110",
        '-' to "00000 00000 00000 01110 00000 00000 00000", 'J' to "00111 00010 00010 00010 00010 10010 01100",
        'A' to "01110 10001 10001 11111 10001 10001 10001",
    )
    private val lot = Print("LOT:", 160, 252, 236, 281)
    private val exp = Print("EXP:", 160, 356, 240, 385)

    /** Rows of dots right of the words, darker to the left, turned by [lean] degrees about the words' end. */
    private fun box(rows: List<Pair<String, Int>>, lean: Double = 0.0, wide: Int = 10, dot: Float = 3.4f): Grey {
        val g = Grey(1000, 640)
        for (y in 0 until g.h) for (x in 0 until g.w) g.v[y * g.w + x] = 130 + x / 10
        val c = cos(Math.toRadians(lean)); val s = sin(Math.toRadians(lean))
        for ((text, top) in rows) text.forEachIndexed { i, ch ->
            dots.getValue(ch).split(" ").forEachIndexed { r, line -> line.forEachIndexed { k, on ->
                if (on == '1') {
                    val x = 140.0 + i * 6.6 * wide + k * wide; val y = top - 318.0 + r * 8
                    val cx = 240 + x * c - y * s; val cy = 318 + x * s + y * c
                    for (yy in (cy - 5).toInt()..(cy + 5).toInt()) for (xx in (cx - 5).toInt()..(cx + 5).toInt()) if (hypot(xx - cx, yy - cy) <= dot) g.v[yy * g.w + xx] = 30
                }
            } }
        }
        return g
    }

    /** How many separate letters are drawn in [row] of the picture. */
    private fun letters(s: Stamp.Ready, row: Int): Int {
        val ink = (0 until s.picture.w).map { x -> s.rows[row].any { s.picture.v[it * s.picture.w + x] < 128 } }
        return ink.zipWithNext().count { (a, b) -> !a && b }
    }

    @Test fun rowsThatNearlyTouch() {
        for (lean in listOf(0.0, 1.5, -4.0)) for (wide in listOf(8, 10)) {
            val s = Stamp.ready(box(listOf("497090" to 243, "2028-JA" to 304), lean, wide), listOf(lot, exp), lean.toFloat())
            assertNotNull("lean $lean wide $wide", s)
            assertEquals("lean $lean wide $wide", listOf(6, 7), s!!.rows.indices.map { letters(s, it) })
        }
    }

    /** What's read in the prepared picture goes back to its place on the box, so it's put with the right word. */
    @Test fun withTheirWords() {
        val s = Stamp.ready(box(listOf("497090" to 243, "2028-JA" to 304), 1.5), listOf(lot, exp), 1.5f)!!
        val read = listOf("497090", "2028-JA").mapIndexed { i, t -> s.place((s.rows[i].first + s.rows[i].last) / 2)!!.copy(text = t) }
        val label = LabelText.read(Layout.text(listOf(lot, exp) + read))
        assertEquals("497090", label.lot)
        assertEquals(LocalDate.of(2028, 1, 31), label.expiry)
    }

    @Test fun oneRowStaysOne() = assertEquals(6, Stamp.ready(box(listOf("497090" to 243)), listOf(lot), 0f)!!.let { assertEquals(1, it.rows.size); letters(it, 0) })

    @Test fun nothingThere() = assertNull(Stamp.ready(box(emptyList()), listOf(lot, exp), 0f))

    @Test fun onlyForWordsWithoutValue() {
        assertEquals(2, Layout.unanswered(listOf(lot, exp)).size)
        assertTrue(Layout.unanswered(listOf(lot, Print("K23A17", 260, 252, 400, 281))).isEmpty())
        assertTrue(Layout.unanswered(listOf(Print("80 TABLETS", 10, 10, 200, 40))).isEmpty())
    }
}
