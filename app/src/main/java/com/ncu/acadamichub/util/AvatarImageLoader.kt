package com.ncu.acadamichub.util

import android.graphics.BitmapFactory
import android.util.Log
import android.widget.ImageView
import com.ncu.acadamichub.R
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

object AvatarImageLoader {

    private val executor = Executors.newFixedThreadPool(2)
    private const val TAG = "AvatarImageLoader"

    fun load(into: ImageView, url: String?, placeholderRes: Int = R.drawable.ic_avatar_placeholder) {
        if (url.isNullOrBlank()) {
            into.setImageResource(placeholderRes)
            return
        }
        executor.execute {
            try {
                val connection = URL(url.trim()).openConnection() as HttpURLConnection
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
                            into.setImageResource(placeholderRes)
                        }
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Avatar load failed: ${e.message}")
                into.post { into.setImageResource(placeholderRes) }
            }
        }
    }
}
