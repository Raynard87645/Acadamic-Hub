package com.ncu.acadamichub.util

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.util.Log
import android.widget.ImageView
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

/**
 * Loads [avatarUrl] when non-blank; otherwise shows initials from [displayName].
 */
object UserAvatarLoader {

    private val executor = Executors.newFixedThreadPool(2)
    private const val TAG = "UserAvatarLoader"

    fun load(into: ImageView, avatarUrl: String?, displayName: String) {
        val url = avatarUrl?.trim().orEmpty()
        if (url.isEmpty()) {
            applyInitials(into, displayName)
            return
        }
        executor.execute {
            try {
                val connection = URL(url).openConnection() as HttpURLConnection
                connection.connectTimeout = 8000
                connection.readTimeout = 8000
                connection.instanceFollowRedirects = true
                connection.connect()
                connection.inputStream.use { stream ->
                    val bmp = BitmapFactory.decodeStream(stream)
                    into.post {
                        if (bmp != null) {
                            into.setImageBitmap(bmp)
                        } else {
                            applyInitials(into, displayName)
                        }
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Avatar URL failed: ${e.message}")
                into.post { applyInitials(into, displayName) }
            }
        }
    }

    private fun applyInitials(into: ImageView, displayName: String) {
        val initials = initialsFromDisplayName(displayName.ifBlank { "?" })
        val size = (72 * into.resources.displayMetrics.density).toInt().coerceAtLeast(96)
        into.setImageBitmap(createInitialsAvatarBitmap(size, initials))
    }

    private fun initialsFromDisplayName(name: String): String {
        val parts = name.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        if (parts.isEmpty()) return "?"
        return parts.map { it.first().uppercaseChar() }.joinToString("").take(3)
    }

    private fun createInitialsAvatarBitmap(sizePx: Int, initials: String): Bitmap {
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#112E55") }
        val rect = RectF(0f, 0f, sizePx.toFloat(), sizePx.toFloat())
        canvas.drawOval(rect, bgPaint)
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#FFFFFF")
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
            textSize = sizePx * (if (initials.length <= 2) 0.38f else 0.28f)
        }
        val fm = textPaint.fontMetrics
        val y = sizePx / 2f - (fm.ascent + fm.descent) / 2f
        canvas.drawText(initials, sizePx / 2f, y, textPaint)
        return bmp
    }
}
