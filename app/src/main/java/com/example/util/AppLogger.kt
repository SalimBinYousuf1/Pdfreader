package com.example.util

import android.util.Log
import com.example.BuildConfig

object AppLogger {
    private const val TAG = "SaWLim"

    fun d(message: String) {
        if (BuildConfig.DEBUG) {
            Log.d(TAG, message)
        }
    }

    fun e(message: String, throwable: Throwable? = null) {
        // Never log URIs, file names, or passwords. In release, log static error category only.
        if (BuildConfig.DEBUG) {
            Log.e(TAG, message, throwable)
        } else {
            Log.e(TAG, message)
        }
    }
}
