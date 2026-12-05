package com.example.util

import android.content.Context
import com.example.R
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

object Formatters {
    private const val ONE_MEGABYTE = 1024L * 1024L
    private const val ONE_KILOBYTE = 1024L

    fun formatFileSize(context: Context, sizeBytes: Long): String {
        val safeBytes = sizeBytes.coerceAtLeast(0L)
        return if (safeBytes < ONE_MEGABYTE) {
            val kb = (safeBytes / ONE_KILOBYTE).coerceAtLeast(if (safeBytes > 0L) 1L else 0L)
            context.getString(R.string.size_kb, kb)
        } else {
            val mb = safeBytes.toDouble() / ONE_MEGABYTE.toDouble()
            context.getString(R.string.size_mb, mb)
        }
    }

    fun formatFileSizeRaw(sizeBytes: Long): String {
        val safeBytes = sizeBytes.coerceAtLeast(0L)
        return if (safeBytes < ONE_MEGABYTE) {
            val kb = (safeBytes / ONE_KILOBYTE).coerceAtLeast(if (safeBytes > 0L) 1L else 0L)
            "$kb KB"
        } else {
            val mb = safeBytes.toDouble() / ONE_MEGABYTE.toDouble()
            String.format(Locale.getDefault(), "%.1f MB", mb)
        }
    }

    fun formatRelativeDate(context: Context, timestampMillis: Long, nowMillis: Long = System.currentTimeMillis()): String {
        val targetCal = Calendar.getInstance().apply { timeInMillis = timestampMillis }
        val nowCal = Calendar.getInstance().apply { timeInMillis = nowMillis }

        if (isSameDay(targetCal, nowCal)) {
            return context.getString(R.string.date_today)
        }
        val yesterdayCal = (nowCal.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -1) }
        if (isSameDay(targetCal, yesterdayCal)) {
            return context.getString(R.string.date_yesterday)
        }
        val formatter = SimpleDateFormat("d MMM yyyy", Locale.getDefault())
        return formatter.format(Date(timestampMillis))
    }

    private fun isSameDay(a: Calendar, b: Calendar): Boolean {
        return a.get(Calendar.ERA) == b.get(Calendar.ERA) &&
            a.get(Calendar.YEAR) == b.get(Calendar.YEAR) &&
            a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR)
    }

    fun formatPageCount(context: Context, pages: Int): String {
        return context.resources.getQuantityString(R.plurals.page_count, pages, pages)
    }

    fun formatFileMetadata(
        context: Context,
        sizeBytes: Long,
        timestampMillis: Long
    ): String {
        val sizeStr = formatFileSize(context, sizeBytes)
        val dateStr = formatRelativeDate(context, timestampMillis)
        return context.getString(R.string.metadata_two_parts, sizeStr, dateStr)
    }

    /**
     * Parses 1-based page ranges like "1-3, 7" into a sorted, distinct list of 0-based page indices.
     * Returns null if input is malformed or out of bounds.
     */
    fun parsePageRanges(input: String, totalPages: Int): List<Int>? {
        if (totalPages <= 0) return null
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return null
        val result = linkedSetOf<Int>()
        val parts = trimmed.split(",")
        for (rawPart in parts) {
            val part = rawPart.trim()
            if (part.isEmpty()) return null
            if (part.contains("-")) {
                val bounds = part.split("-")
                if (bounds.size != 2) return null
                val start = bounds[0].trim().toIntOrNull() ?: return null
                val end = bounds[1].trim().toIntOrNull() ?: return null
                if (start < 1 || end < start || end > totalPages) return null
                for (p in start..end) {
                    result.add(p - 1)
                }
            } else {
                val page = part.toIntOrNull() ?: return null
                if (page < 1 || page > totalPages) return null
                result.add(page - 1)
            }
        }
        return if (result.isEmpty()) null else result.toList()
    }

    fun normalizeRotation(currentDegrees: Int, deltaDegrees: Int): Int {
        return ((currentDegrees + deltaDegrees) % 360 + 360) % 360
    }

    fun validateNewPassword(password: String, confirm: String): PasswordValidationResult {
        if (password.length < 6) return PasswordValidationResult.TooShort
        if (password != confirm) return PasswordValidationResult.Mismatch
        return PasswordValidationResult.Valid
    }
}

enum class PasswordValidationResult {
    Valid,
    TooShort,
    Mismatch
}
