package io.github.ramenagii.notiglance.widget

/** How many rows fit, so the widget hides whole categories instead of clipping text. Heights in dp. */
data class WidgetRowFit(val rows: Int, val showOverflow: Boolean, val extraLines: Int) {
    companion object {
        const val SINGLE_LINE_ROW = 20f
        const val TWO_LINE_ROW = 41f
        private const val EXTRA_LINE = 17f
        private const val OVERFLOW_LINE = 17f
        private const val COMPACT_CHROME = 50f // padding + header
        private const val REGULAR_CHROME = 64f

        fun compute(
            heightDp: Float,
            categories: Int,
            hasHiddenCategories: Boolean,
            compact: Boolean,
            fontScale: Float
        ): WidgetRowFit {
            val scale = fontScale.coerceAtLeast(1f)
            val row = (if (compact) SINGLE_LINE_ROW else TWO_LINE_ROW) * scale
            val space = heightDp - if (compact) COMPACT_CHROME else REGULAR_CHROME
            if (!hasHiddenCategories && categories * row <= space) {
                val spare = space - categories * row
                return WidgetRowFit(categories, false, if (compact) 0 else (spare / (EXTRA_LINE * scale)).toInt())
            }
            val withOverflow = ((space - OVERFLOW_LINE * scale) / row).toInt().coerceIn(0, categories)
            // Too short for a row plus the "more" line: a row is worth more
            if (withOverflow == 0) return WidgetRowFit(minOf(1, categories), false, 0)
            return WidgetRowFit(withOverflow, true, 0)
        }
    }
}
