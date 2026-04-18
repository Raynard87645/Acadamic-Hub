package com.ncu.acadamichub.ui

import android.util.TypedValue
import android.widget.ImageButton
import android.widget.LinearLayout
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import com.ncu.acadamichub.R

internal fun Fragment.dp(px: Int): Int =
    (resources.displayMetrics.density * px).toInt()

internal fun Fragment.actionIconButton(
    @DrawableRes iconRes: Int,
    @StringRes contentDescriptionRes: Int,
    sizeDp: Int = 48,
    iconPaddingDp: Int = 8,
    onClick: () -> Unit
): ImageButton {
    val ctx = requireContext()
    return ImageButton(ctx).apply {
        layoutParams = LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp))
        val p = dp(iconPaddingDp)
        setPadding(p, p, p, p)
        scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
        setImageResource(iconRes)
        contentDescription = ctx.getString(contentDescriptionRes)
        val tv = TypedValue()
        ctx.theme.resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, tv, true)
        background = ContextCompat.getDrawable(ctx, tv.resourceId)
        setOnClickListener { onClick() }
    }
}

/** Compact row actions (courses / office hour templates). */
internal fun Fragment.rowEditIcon(onClick: () -> Unit) =
    actionIconButton(R.drawable.ic_edit, R.string.cd_edit, sizeDp = 34, iconPaddingDp = 4, onClick = onClick)

internal fun Fragment.rowDeleteIcon(onClick: () -> Unit) =
    actionIconButton(R.drawable.ic_delete, R.string.cd_delete, sizeDp = 34, iconPaddingDp = 4, onClick = onClick)

internal fun Fragment.editIcon(onClick: () -> Unit) =
    actionIconButton(R.drawable.ic_edit, R.string.cd_edit, onClick = onClick)

internal fun Fragment.deleteIcon(onClick: () -> Unit) =
    actionIconButton(R.drawable.ic_delete, R.string.cd_delete, onClick = onClick)
