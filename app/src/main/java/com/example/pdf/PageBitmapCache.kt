package com.example.pdf

import android.graphics.Bitmap
import android.os.Build
import android.util.LruCache

class PageBitmapCache {
    private val maxMemoryKb = (Runtime.getRuntime().maxMemory() / 1024L).toInt()
    private val cacheSizeKb = (maxMemoryKb / 8).coerceAtLeast(4096)

    private val cache = object : LruCache<String, Bitmap>(cacheSizeKb) {
        override fun sizeOf(key: String, value: Bitmap): Int {
            return (value.byteCount / 1024).coerceAtLeast(1)
        }

        override fun entryRemoved(
            evicted: Boolean,
            key: String?,
            oldValue: Bitmap?,
            newValue: Bitmap?
        ) {
            if (evicted && oldValue != null && oldValue != newValue && !oldValue.isRecycled) {
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
                    oldValue.recycle()
                }
            }
        }
    }

    fun get(key: String): Bitmap? = cache.get(key)?.takeIf { !it.isRecycled }

    fun put(key: String, bitmap: Bitmap) {
        if (!bitmap.isRecycled) {
            cache.put(key, bitmap)
        }
    }

    fun evictAll() {
        cache.evictAll()
    }
}
