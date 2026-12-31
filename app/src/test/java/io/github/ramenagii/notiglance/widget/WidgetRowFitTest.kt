package io.github.ramenagii.notiglance.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetRowFitTest {
    private fun fit(h: Float, n: Int, compact: Boolean = false, hidden: Boolean = false, scale: Float = 1f) =
        WidgetRowFit.compute(h, n, hidden, compact, scale)

    @Test
    fun `short widget hides whole categories and says so`() {
        val f = fit(210f, 5)
        assertEquals(3, f.rows)
        assertTrue(f.showOverflow)
    }

    @Test
    fun `tall widget shows every category`() {
        val f = fit(360f, 6)
        assertEquals(6, f.rows)
        assertFalse(f.showOverflow)
    }

    @Test
    fun `spare room becomes extra summary lines`() {
        assertEquals(3, fit(210f, 2).extraLines)
    }

    @Test
    fun `larger system font shows fewer rows`() {
        assertTrue(fit(310f, 6, scale = 1.5f).rows < fit(310f, 6).rows)
    }

    @Test
    fun `at least one row is always shown`() {
        assertEquals(1, fit(110f, 3, compact = true, hidden = true, scale = 2f).rows)
    }
}
