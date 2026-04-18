package com.ncu.acadamichub.util

import android.content.Context
import android.graphics.Typeface
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.ncu.acadamichub.R
import com.ncu.acadamichub.data.AppNotification
import java.text.DateFormat
import java.util.Date
import java.util.Locale

fun formatNotificationTime(createdAtMillis: Long): String {
    if (createdAtMillis <= 0L) return ""
    return DateFormat.getDateTimeInstance(
        DateFormat.MEDIUM,
        DateFormat.SHORT,
        Locale.getDefault()
    ).format(Date(createdAtMillis))
}

/** Bold title, time under title, then message body. */
fun LinearLayout.addNotificationTitleTimeMessage(ctx: Context, n: AppNotification) {
    addView(
        TextView(ctx).apply {
            text = n.title
            textSize = 15f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(ContextCompat.getColor(ctx, R.color.navy_900))
        }
    )
    val time = formatNotificationTime(n.createdAt)
    if (time.isNotEmpty()) {
        addView(
            TextView(ctx).apply {
                text = time
                textSize = 12f
                setTextColor(ContextCompat.getColor(ctx, R.color.gray_500))
            }
        )
    }
    addView(
        TextView(ctx).apply {
            text = n.message
            textSize = 13f
            setTextColor(ContextCompat.getColor(ctx, R.color.gray_700))
        }
    )
}
