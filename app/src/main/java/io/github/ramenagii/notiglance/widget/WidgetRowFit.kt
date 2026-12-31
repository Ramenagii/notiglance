package io.github.ramenagii.notiglance.widget

/** The header owns overflow so every action gets at least 48dp, even on a 110dp widget. */
internal data class WidgetRowFit(
    val rows: Int,
    val columns: Int,
    val height: Int,
    val showPreview: Boolean,
    val extraLines: Int
) {
    companion object {
        const val TARGET = 48
        const val VERTICAL_INSET = 6

        fun compute(
            widthDp: Float,
            heightDp: Float,
            categories: Int,
            previews: Boolean,
            fontScale: Float
        ): WidgetRowFit {
            val scale = fontScale.coerceAtLeast(1f)
            val available = (heightDp - 2 * VERTICAL_INSET - TARGET).toInt().coerceAtLeast(TARGET)
            val columns = if (!previews && widthDp >= 280 && scale <= 1.1f && categories > 1) 2 else 1
            val minimum = maxOf(TARGET, kotlin.math.ceil(39 * scale).toInt())
            val showPreview = previews && minimum <= available && (widthDp >= 280 || scale <= 1.25f)
            val base = if (showPreview) minimum else TARGET
            val bands = minOf(available / base, (categories + columns - 1) / columns)
            val rows = minOf(categories, bands * columns)
            val perBand = available / bands.coerceAtLeast(1)
            val second = kotlin.math.ceil(18 * scale).toInt()
            val extra = if (showPreview && perBand >= base + second) rows else 0
            return WidgetRowFit(rows, columns, minOf(perBand, base + (if (extra > 0) second else 0) + 14), showPreview, extra)
        }
    }
}
