package io.github.stephenjoy98.medicrx.store

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.vector.PathParser
import java.io.File

/** What a part of a drawing is painted with: the colour that was picked, its darker shade, or one that's always the same. */
enum class Ink { MAIN, SHADE, WHITE, GREY, STEEL }

/** One shape of a drawing, as SVG path data on a 52 x 52 field; filled, or drawn as a line [stroke] wide. */
class Part(data: String, val ink: Ink, val alpha: Float = 1f, val stroke: Float = 0f) {
    val path by lazy { PathParser().parsePathString(data).toPath().asAndroidPath() }
}

/**
 * The drawn pictures a package can have instead of a photo (mockup: docs/design/product-picture-mockup.png). [tilted] ones
 * are drawn upright and turned by 45 degrees. The order is the order they're offered in.
 */
enum class Kind(val label: String, private val tilted: Boolean, private val parts: List<Part>) {
    BOX("Box", false, listOf(
        Part("M7 18h38v22a3 3 0 0 1-3 3H10a3 3 0 0 1-3-3z", Ink.MAIN),
        Part("M7 18l5-7h28l5 7z", Ink.SHADE),
        Part("M14 24h16a2 2 0 0 1 2 2v0a2 2 0 0 1 -2 2h-16a2 2 0 0 1 -2 -2v-0a2 2 0 0 1 2 -2z", Ink.WHITE),
        Part("M13.5 31h10a1.5 1.5 0 0 1 1.5 1.5v0a1.5 1.5 0 0 1 -1.5 1.5h-10a1.5 1.5 0 0 1 -1.5 -1.5v-0a1.5 1.5 0 0 1 1.5 -1.5z", Ink.WHITE, alpha = 0.7f),
    )),
    BOTTLE("Pill bottle", false, listOf(
        Part("M18.5 6h15a2.5 2.5 0 0 1 2.5 2.5v4a2.5 2.5 0 0 1 -2.5 2.5h-15a2.5 2.5 0 0 1 -2.5 -2.5v-4a2.5 2.5 0 0 1 2.5 -2.5z", Ink.SHADE),
        Part("M18 15h16a5 5 0 0 1 5 5v21a5 5 0 0 1 -5 5h-16a5 5 0 0 1 -5 -5v-21a5 5 0 0 1 5 -5z", Ink.MAIN),
        Part("M13 22h26v15h-26z", Ink.WHITE, alpha = 0.94f),
        Part("M17 27h14M17 32h9", Ink.MAIN, stroke = 2.4f),
    )),
    STRIP("Pill strip", false, listOf(
        Part("M14 6h24a5 5 0 0 1 5 5v30a5 5 0 0 1 -5 5h-24a5 5 0 0 1 -5 -5v-30a5 5 0 0 1 5 -5z", Ink.SHADE, alpha = 0.35f),
        Part("M14 14a5 5 0 1 0 10 0a5 5 0 1 0 -10 0z", Ink.MAIN),
        Part("M16.3 12.4a1.3 1.3 0 1 0 2.6 0a1.3 1.3 0 1 0 -2.6 0z", Ink.WHITE, alpha = 0.8f),
        Part("M14 26a5 5 0 1 0 10 0a5 5 0 1 0 -10 0z", Ink.MAIN),
        Part("M16.3 24.4a1.3 1.3 0 1 0 2.6 0a1.3 1.3 0 1 0 -2.6 0z", Ink.WHITE, alpha = 0.8f),
        Part("M14 38a5 5 0 1 0 10 0a5 5 0 1 0 -10 0z", Ink.MAIN),
        Part("M16.3 36.4a1.3 1.3 0 1 0 2.6 0a1.3 1.3 0 1 0 -2.6 0z", Ink.WHITE, alpha = 0.8f),
        Part("M28 14a5 5 0 1 0 10 0a5 5 0 1 0 -10 0z", Ink.MAIN),
        Part("M30.3 12.4a1.3 1.3 0 1 0 2.6 0a1.3 1.3 0 1 0 -2.6 0z", Ink.WHITE, alpha = 0.8f),
        Part("M28 26a5 5 0 1 0 10 0a5 5 0 1 0 -10 0z", Ink.MAIN),
        Part("M30.3 24.4a1.3 1.3 0 1 0 2.6 0a1.3 1.3 0 1 0 -2.6 0z", Ink.WHITE, alpha = 0.8f),
        Part("M28 38a5 5 0 1 0 10 0a5 5 0 1 0 -10 0z", Ink.MAIN),
        Part("M30.3 36.4a1.3 1.3 0 1 0 2.6 0a1.3 1.3 0 1 0 -2.6 0z", Ink.WHITE, alpha = 0.8f),
    )),
    CAPSULE("Capsule", true, listOf(
        Part("M26 5h0a9 9 0 0 1 9 9v24a9 9 0 0 1 -9 9h-0a9 9 0 0 1 -9 -9v-24a9 9 0 0 1 9 -9z", Ink.MAIN),
        Part("M17 26h18v12a9 9 0 0 1-18 0z", Ink.WHITE),
        Part("M17 26h18v12a9 9 0 0 1-18 0z", Ink.MAIN, stroke = 2f),
    )),
    TABLET("Tablet", false, listOf(
        Part("M8 26a18 18 0 1 0 36 0a18 18 0 1 0 -36 0z", Ink.SHADE),
        Part("M8 24a18 18 0 1 0 36 0a18 18 0 1 0 -36 0z", Ink.MAIN),
        Part("M14 34L38 14", Ink.WHITE, stroke = 2.6f, alpha = 0.85f),
    )),
    VIAL("Small bottle", false, listOf(
        Part("M20.5 8h11a1.5 1.5 0 0 1 1.5 1.5v3a1.5 1.5 0 0 1 -1.5 1.5h-11a1.5 1.5 0 0 1 -1.5 -1.5v-3a1.5 1.5 0 0 1 1.5 -1.5z", Ink.SHADE),
        Part("M21 14h10v4h-10z", Ink.GREY),
        Part("M19 18h14a4 4 0 0 1 4 4v19a4 4 0 0 1 -4 4h-14a4 4 0 0 1 -4 -4v-19a4 4 0 0 1 4 -4z", Ink.MAIN, alpha = 0.3f),
        Part("M15 27h22v14a4 4 0 0 1-4 4H19a4 4 0 0 1-4-4z", Ink.MAIN),
        Part("M19 30h14a1 1 0 0 1 1 1v6a1 1 0 0 1 -1 1h-14a1 1 0 0 1 -1 -1v-6a1 1 0 0 1 1 -1z", Ink.WHITE),
    )),
    PEN("Insulin pen", true, listOf(
        Part("M25 -3h2v8h-2z", Ink.STEEL),
        Part("M23.5 4h5a1 1 0 0 1 1 1v4a1 1 0 0 1 -1 1h-5a1 1 0 0 1 -1 -1v-4a1 1 0 0 1 1 -1z", Ink.GREY),
        Part("M20 10h12v13h-12z", Ink.MAIN, alpha = 0.35f),
        Part("M24 10h4v13h-4z", Ink.SHADE),
        Part("M21 23h10a2 2 0 0 1 2 2v19a2 2 0 0 1 -2 2h-10a2 2 0 0 1 -2 -2v-19a2 2 0 0 1 2 -2z", Ink.MAIN),
        Part("M23 28h6a1 1 0 0 1 1 1v4a1 1 0 0 1 -1 1h-6a1 1 0 0 1 -1 -1v-4a1 1 0 0 1 1 -1z", Ink.WHITE),
        Part("M23 46h6a2 2 0 0 1 2 2v3a2 2 0 0 1 -2 2h-6a2 2 0 0 1 -2 -2v-3a2 2 0 0 1 2 -2z", Ink.SHADE),
    )),
    SYRINGE("Syringe", true, listOf(
        Part("M25.2 -3h1.6v13h-1.6z", Ink.STEEL),
        Part("M23 8h6v4h-6z", Ink.SHADE),
        Part("M22 12h8a2 2 0 0 1 2 2v22a2 2 0 0 1 -2 2h-8a2 2 0 0 1 -2 -2v-22a2 2 0 0 1 2 -2z", Ink.WHITE),
        Part("M22 12h8a2 2 0 0 1 2 2v22a2 2 0 0 1 -2 2h-8a2 2 0 0 1 -2 -2v-22a2 2 0 0 1 2 -2z", Ink.MAIN, stroke = 2f),
        Part("M21 19h10v13h-10z", Ink.MAIN),
        Part("M24.5 32h3v16h-3z", Ink.SHADE),
        Part("M17.5 37h17a1.5 1.5 0 0 1 1.5 1.5v0a1.5 1.5 0 0 1 -1.5 1.5h-17a1.5 1.5 0 0 1 -1.5 -1.5v-0a1.5 1.5 0 0 1 1.5 -1.5z", Ink.MAIN),
        Part("M21.7 47h8.6a1.7 1.7 0 0 1 1.7 1.7v0.1a1.7 1.7 0 0 1 -1.7 1.7h-8.6a1.7 1.7 0 0 1 -1.7 -1.7v-0.1a1.7 1.7 0 0 1 1.7 -1.7z", Ink.SHADE),
    )),
    SYRUP("Syrup", false, listOf(
        Part("M22 4h8a2 2 0 0 1 2 2v3a2 2 0 0 1 -2 2h-8a2 2 0 0 1 -2 -2v-3a2 2 0 0 1 2 -2z", Ink.SHADE),
        Part("M21 11h10v5q8 3 8 10v16q0 5-5 5H18q-5 0-5-5V26q0-7 8-10z", Ink.MAIN),
        Part("M13 27h26v13h-26z", Ink.WHITE, alpha = 0.94f),
        Part("M26 29q4 5 0 8q-4-3 0-8", Ink.MAIN),
    )),
    DROPS("Drops", false, listOf(
        Part("M22 4h8v9h-8z", Ink.SHADE),
        Part("M20 13h12v5H20z", Ink.SHADE),
        Part("M21 18h10a6 6 0 0 1 6 6v16a6 6 0 0 1 -6 6h-10a6 6 0 0 1 -6 -6v-16a6 6 0 0 1 6 -6z", Ink.MAIN),
        Part("M26 24c5 6 6 8 6 11a6 6 0 0 1-12 0c0-3 1-5 6-11z", Ink.WHITE),
    )),
    TUBE("Tube", false, listOf(
        Part("M12 6h28l-4 32H16z", Ink.MAIN),
        Part("M12.5 4h27a1.5 1.5 0 0 1 1.5 1.5v2a1.5 1.5 0 0 1 -1.5 1.5h-27a1.5 1.5 0 0 1 -1.5 -1.5v-2a1.5 1.5 0 0 1 1.5 -1.5z", Ink.SHADE),
        Part("M21 39h10a2 2 0 0 1 2 2v4a2 2 0 0 1 -2 2h-10a2 2 0 0 1 -2 -2v-4a2 2 0 0 1 2 -2z", Ink.SHADE),
        Part("M19 17h14M20 23h9", Ink.WHITE, stroke = 3f),
    )),
    INHALER("Inhaler", false, listOf(
        Part("M20 4h7a3 3 0 0 1 3 3v10a3 3 0 0 1 -3 3h-7a3 3 0 0 1 -3 -3v-10a3 3 0 0 1 3 -3z", Ink.GREY),
        Part("M14 16h19v17h9q3 0 3 3v8q0 3-3 3H20q-6 0-6-6z", Ink.MAIN),
        Part("M42 33h1a2 2 0 0 1 2 2v10a2 2 0 0 1 -2 2h-1a2 2 0 0 1 -2 -2v-10a2 2 0 0 1 2 -2z", Ink.SHADE),
        Part("M19.5 23h7a1.5 1.5 0 0 1 1.5 1.5v4a1.5 1.5 0 0 1 -1.5 1.5h-7a1.5 1.5 0 0 1 -1.5 -1.5v-4a1.5 1.5 0 0 1 1.5 -1.5z", Ink.WHITE, alpha = 0.9f),
    ));

    /** Draws it in [colour], filling a square of [side] px at the top left of [canvas], on its light tile. */
    fun draw(canvas: Canvas, side: Float, colour: Int) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
        canvas.save()
        canvas.drawColor(TILE)
        // 3 units of room on every side.
        canvas.scale(side / 58f, side / 58f)
        canvas.translate(3f, 3f)
        if (tilted) canvas.rotate(45f, 26f, 26f)
        for (p in parts) {
            paint.color = when (p.ink) {
                Ink.MAIN -> colour
                Ink.SHADE -> Color.rgb((Color.red(colour) * SHADE).toInt(), (Color.green(colour) * SHADE).toInt(), (Color.blue(colour) * SHADE).toInt())
                Ink.WHITE -> Color.WHITE
                Ink.GREY -> 0xFFC2C7CB.toInt()
                Ink.STEEL -> 0xFF9AA0A4.toInt()
            }
            paint.alpha = (p.alpha * 255).toInt()
            paint.style = if (p.stroke > 0) Paint.Style.STROKE else Paint.Style.FILL
            paint.strokeWidth = p.stroke
            canvas.drawPath(p.path, paint)
        }
        canvas.restore()
    }

    /** Saves it as an ordinary picture, so a package needs nothing else to show it, and a backup later nothing special. */
    fun save(dst: File, colour: Int) {
        val bmp = Bitmap.createBitmap(SIDE, SIDE, Bitmap.Config.ARGB_8888)
        draw(Canvas(bmp), SIDE.toFloat(), colour)
        dst.parentFile?.mkdirs()
        dst.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 95, it) }
        bmp.recycle()
    }

    companion object {
        private const val SHADE = 0.68f
        private const val SIDE = 480

        /** Behind every drawing, in the dark theme too: the shades and the white need it. */
        const val TILE = 0xFFECECEC.toInt()

        /** The colours offered, with their names for people who can't see them. */
        val COLOURS = listOf(
            0xFFD93A34 to "Red", 0xFFF26B3A to "Coral", 0xFFF2A41F to "Orange", 0xFFE9CB2C to "Yellow", 0xFF8BBF3D to "Lime",
            0xFF2E9E5B to "Green", 0xFF17908A to "Teal", 0xFF27A5D6 to "Sky blue", 0xFF1F62C4 to "Blue", 0xFF3B3FA6 to "Indigo",
            0xFF7B4FB0 to "Purple", 0xFFC04BA6 to "Magenta", 0xFFEE7FA5 to "Pink", 0xFF8A5A3C to "Brown", 0xFF5F6B76 to "Grey",
        ).map { (c, name) -> c.toInt() to name }

        /** The one to start with for something counted in [unit]. */
        fun likely(unit: String): Kind = when (unit) {
            "tablets" -> STRIP
            "capsules" -> CAPSULE
            "mL" -> SYRUP
            "drops" -> DROPS
            "puffs" -> INHALER
            "g" -> TUBE
            "pens" -> PEN
            else -> BOX
        }
    }
}
