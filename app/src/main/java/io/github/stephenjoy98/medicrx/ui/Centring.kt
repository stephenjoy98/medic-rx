package io.github.stephenjoy98.medicrx.ui

import kotlin.math.abs

/**
 * Where a picture's middle may be when it's fitted in a square, one direction at a time. Everything is in parts of the square's side, from the square's own
 * middle: 0 is centred, 0.5 is on the edge.
 */
internal object Centring {
    /** This close to the middle the picture is pulled there: about 10 dp on a phone. */
    const val NEAR = 0.03f

    /**
     * How far the middle can go either way with a picture of [size]. A bigger picture never leaves a gap at an edge, a smaller one never sticks out.
     */
    fun room(size: Float): Float = abs(size - 1f) / 2

    /** Where the finger has brought a picture of [size], before it's pulled anywhere. */
    fun held(at: Float, size: Float): Float = room(size).let { at.coerceIn(-it, it) }

    /**
     * Where the picture is shown when it's [held] there. Keep what's held as well: if each small move started from the pulled place, a slow drag would never
     * get away from the middle.
     */
    fun shown(held: Float): Float = if (abs(held) <= NEAR) 0f else held
}
