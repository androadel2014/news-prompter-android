package com.andrewmetry.newsprompter.util

import android.text.format.DateUtils
import java.text.DateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

object Format {
    fun duration(ms: Long): String {
        val totalSeconds = (ms / 1000).coerceAtLeast(0)
        val h = totalSeconds / 3600
        val m = (totalSeconds % 3600) / 60
        val s = totalSeconds % 60
        return if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, s)
        else String.format(Locale.US, "%02d:%02d", m, s)
    }

    fun size(bytes: Long): String {
        if (bytes <= 0) return "0 MB"
        val mb = bytes / (1024.0 * 1024.0)
        return if (mb >= 1024) String.format(Locale.US, "%.2f GB", mb / 1024)
        else if (mb >= 10) String.format(Locale.US, "%.0f MB", mb)
        else String.format(Locale.US, "%.1f MB", mb)
    }

    /** "Today, 2:37 PM", "Yesterday, 9:02 AM" or "Dec 3, 2:37 PM". */
    fun dateTime(time: Long): String {
        val timePart = DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(time))
        val day = when {
            DateUtils.isToday(time) -> "Today"
            DateUtils.isToday(time + DateUtils.DAY_IN_MILLIS) -> "Yesterday"
            else -> {
                val cal = Calendar.getInstance().apply { timeInMillis = time }
                val sameYear = cal.get(Calendar.YEAR) == Calendar.getInstance().get(Calendar.YEAR)
                val pattern = if (sameYear) "MMM d" else "MMM d, yyyy"
                java.text.SimpleDateFormat(pattern, Locale.getDefault()).format(Date(time))
            }
        }
        return "$day, $timePart"
    }
}
