package io.github.stephenjoy98.medicrx

import io.github.stephenjoy98.medicrx.ui.Pull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** How far a swiped card follows the finger. */
class PullTest {
    private val hold = 100f

    @Test fun `the card lags a little behind the finger, and much more once its button is in view`() {
        val pull = Pull().apply { start(0f, hold) }
        assertEquals(-40f, pull.by(-50f, hold), 0.01f)
        assertEquals(-100f, pull.by(-75f, hold), 0.01f)
        assertEquals(-110f, pull.by(-50f, hold), 0.01f)
        assertEquals(-115f, pull.by(-900f, hold), 0.01f)
    }

    @Test fun `closing an open card never opens its other side`() {
        val pull = Pull().apply { start(-hold, hold) }
        assertEquals(0f, pull.by(500f, hold), 0.01f)
        assertEquals(0f, pull.by(500f, hold), 0.01f)
        assertTrue("turning round opens the same side again", pull.by(-50f, hold) < 0f)
    }

    @Test fun `a drag that starts to the right stays on the right`() {
        val pull = Pull().apply { start(0f, hold) }
        assertEquals(24f, pull.by(30f, hold), 0.01f)
        assertEquals(0f, pull.by(-300f, hold), 0.01f)
    }

    @Test fun `a new drag can go the other way`() {
        val pull = Pull().apply { start(0f, hold); by(30f, hold); start(0f, hold) }
        assertEquals(-24f, pull.by(-30f, hold), 0.01f)
    }

    @Test fun `taking hold of a moving card doesn't make it jump`() {
        for (at in listOf(-110f, -60f, 0f, 35f, 100f)) assertEquals(at, Pull().apply { start(at, hold) }.by(0f, hold), 0.01f)
    }
}
