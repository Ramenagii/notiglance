package io.github.ramenagii.notiglance.widget

import androidx.annotation.DrawableRes
import io.github.ramenagii.notiglance.R
import io.github.ramenagii.notiglance.domain.model.CategoryId

/** Resource IDs work in RemoteViews without rendering or parceling bitmaps on every refresh. */
@get:DrawableRes
val CategoryId.widgetIconRes: Int
    get() = when (this) {
        CategoryId.PEOPLE -> R.drawable.widget_people
        CategoryId.WORK -> R.drawable.widget_work
        CategoryId.MONEY -> R.drawable.widget_money
        CategoryId.DELIVERIES -> R.drawable.widget_deliveries
        CategoryId.UPDATES -> R.drawable.widget_updates
        CategoryId.OTHERS -> R.drawable.widget_others
    }
