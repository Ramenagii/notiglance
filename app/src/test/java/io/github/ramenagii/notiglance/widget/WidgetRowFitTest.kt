package io.github.ramenagii.notiglance.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetRowFitTest {
    private fun fit(h: Float, n: Int, previews: Boolean = true, scale: Float = 1f) =
        WidgetRowFit.compute(280f, h, n, previews, scale)

    @Test fun shortWidgetShowsThreeWholeCategories() {
        assertEquals(3, fit(210f, 5).rows)
    }

    @Test fun tallWidgetShowsEveryCategory() {
        assertEquals(6, fit(360f, 6).rows)
    }

    @Test fun spareRoomBecomesExtraSummaryLines() {
        assertEquals(2, fit(210f, 2).extraLines)
    }

    @Test fun largerFontsShowFewerRows() {
        assertTrue(fit(310f, 6, scale = 1.5f).rows < fit(310f, 6).rows)
    }

    @Test fun privacyModeUsesColumnsWithoutPreviews() {
        val fit = fit(210f, 5, previews = false)
        assertEquals(2, fit.columns)
        assertEquals(5, fit.rows)
        assertEquals(0, fit.extraLines)
    }

    @Test fun smallestLayoutAlwaysHasOneRow() {
        assertEquals(1, fit(110f, 3, scale = 2f).rows)
    }

    @Test fun allSizesReserveFullTouchTargetsWithoutOverflow() {
        for (w in listOf(180f, 280f)) for (h in 110..360 step 50) {
            for (s in listOf(1f, 1.15f, 1.5f, 2f)) for (previews in listOf(false, true)) {
                val fit = WidgetRowFit.compute(w, h.toFloat(), 6, previews, s)
                val bands = (fit.rows + fit.columns - 1) / fit.columns
                assertTrue(fit.height >= 48)
                assertTrue(48 + 12 + bands * fit.height <= h)
            }
        }
    }
}
