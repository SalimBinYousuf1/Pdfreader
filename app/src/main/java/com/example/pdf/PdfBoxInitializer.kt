package com.example.pdf

import android.content.Context
import com.example.util.AppLogger
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader

object PdfBoxInitializer {
    @Volatile
    private var initialized = false

    fun ensureInitialized(context: Context) {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            try {
                PDFBoxResourceLoader.init(context.applicationContext)
                initialized = true
            } catch (t: Throwable) {
                AppLogger.e("PDFBoxResourceLoader init failed", t)
            }
        }
    }
}
