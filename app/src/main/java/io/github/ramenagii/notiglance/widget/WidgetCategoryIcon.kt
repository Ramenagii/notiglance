package io.github.ramenagii.notiglance.widget

import androidx.annotation.DrawableRes
import io.github.ramenagii.notiglance.R
import io.github.ramenagii.notiglance.domain.model.CategoryId

/** Resource IDs work in RemoteViews without rendering or parceling bitmaps on every refresh. */
@DrawableRes
fun CategoryId.iconRes(monochrome: Boolean): Int = when (this) {
    CategoryId.PEOPLE -> if (monochrome) R.drawable.mono_people else R.drawable.widget_people
    CategoryId.WORK -> if (monochrome) R.drawable.mono_work else R.drawable.widget_work
    CategoryId.MONEY -> if (monochrome) R.drawable.mono_money else R.drawable.widget_money
    CategoryId.DELIVERIES -> if (monochrome) R.drawable.mono_deliveries else R.drawable.widget_deliveries
    CategoryId.UPDATES -> if (monochrome) R.drawable.mono_updates else R.drawable.widget_updates
    CategoryId.OTHERS -> if (monochrome) R.drawable.mono_others else R.drawable.widget_others
}
