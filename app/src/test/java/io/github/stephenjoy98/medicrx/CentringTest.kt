package io.github.stephenjoy98.medicrx

import io.github.stephenjoy98.medicrx.ui.Centring
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CentringTest {
    @Test fun `close to the middle is the middle, on both sides`() {
        assertEquals(0f, Centring.shown(0.02f), 0f)
        assertEquals(0f, Centring.shown(-0.04f), 0f)
        assertEquals(0.05f, Centring.shown(0.05f), 0f)
        assertEquals(-0.05f, Centring.shown(-0.05f), 0f)
    }

    @Test fun `a slow drag gets away from the middle`() {
        var held = 0f
        repeat(10) { held = Centring.held(held + 0.01f, 2f) }
        assertEquals(0.1f, Centring.shown(held), 0.001f)
    }

    @Test fun `a big picture leaves no gap`() {
        assertEquals(0.5f, Centring.held(3f, 2f), 0f)
        assertEquals(-0.5f, Centring.held(-3f, 2f), 0f)
    }

    @Test fun `a small picture moves inside the square`() {
        assertEquals(0.25f, Centring.held(3f, 0.5f), 0f)
        assertEquals(0.1f, Centring.held(0.1f, 0.5f), 0f)
    }

    @Test fun `a picture that just fits is always centred`() {
        assertTrue(Centring.shown(Centring.held(0.4f, 1f)) == 0f)
    }
}
