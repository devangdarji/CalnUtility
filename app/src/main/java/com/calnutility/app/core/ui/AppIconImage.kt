package com.calnutility.app.core.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.util.LruCache
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap

private object AppIconMemoryCache {
    private val cache = LruCache<String, ImageBitmap>(160)

    fun getOrCreate(key: String?, drawable: Drawable?): ImageBitmap? {
        if (drawable == null) return null
        if (key != null) {
            cache.get(key)?.let { return it }
        }
        val w = drawable.intrinsicWidth.coerceIn(1, 192)
        val h = drawable.intrinsicHeight.coerceIn(1, 192)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        drawable.setBounds(0, 0, canvas.width, canvas.height)
        drawable.draw(canvas)
        val img = bmp.asImageBitmap()
        if (key != null) cache.put(key, img)
        return img
    }
}

@Composable
fun AppIconImage(
    drawable: Drawable?,
    cacheKey: String? = null,
    modifier: Modifier = Modifier
) {
    val bitmap = remember(cacheKey, drawable) {
        AppIconMemoryCache.getOrCreate(cacheKey, drawable)
    }
    if (bitmap != null) {
        androidx.compose.foundation.Image(
            bitmap = bitmap,
            contentDescription = null,
            modifier = modifier
        )
    } else {
        Icon(Icons.Default.Security, contentDescription = null, modifier = modifier)
    }
}
