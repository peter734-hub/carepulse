package com.example.util

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class CareDate(val year: Int, val month: Int, val day: Int) : Comparable<CareDate> {
    fun toIso(): String = String.format(Locale.US, "%04d-%02d-%02d", year, month, day)

    fun toMonthKey(): String = String.format(Locale.US, "%04d-%02d", year, month)

    fun toDisplayDate(): String {
        val cal = toCalendar()
        return SimpleDateFormat("EEE, MMM d, yyyy", Locale.getDefault()).format(cal.time)
    }

    fun toShortDate(): String {
        val cal = toCalendar()
        return SimpleDateFormat("MMM d", Locale.getDefault()).format(cal.time)
    }

    fun toMonthTitle(): String {
        val cal = toCalendar()
        return SimpleDateFormat("MMMM yyyy", Locale.getDefault()).format(cal.time)
    }

    fun daysInMonth(): Int {
        val cal = toCalendar()
        return cal.getActualMaximum(Calendar.DAY_OF_MONTH)
    }

    fun firstDayOfWeekOffset(): Int {
        // 0 = Sunday .. 6 = Saturday
        val cal = Calendar.getInstance().apply {
            set(year, month - 1, 1, 0, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.get(Calendar.DAY_OF_WEEK) - Calendar.SUNDAY
    }

    fun plusMonths(delta: Int): CareDate {
        val cal = Calendar.getInstance().apply {
            set(year, month - 1, 1, 0, 0, 0)
            add(Calendar.MONTH, delta)
        }
        val maxDay = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        val clampedDay = day.coerceAtMost(maxDay)
        return CareDate(
            year = cal.get(Calendar.YEAR),
            month = cal.get(Calendar.MONTH) + 1,
            day = clampedDay
        )
    }

    fun plusDays(delta: Int): CareDate {
        val cal = toCalendar().apply { add(Calendar.DAY_OF_MONTH, delta) }
        return CareDate(
            year = cal.get(Calendar.YEAR),
            month = cal.get(Calendar.MONTH) + 1,
            day = cal.get(Calendar.DAY_OF_MONTH)
        )
    }

    fun daysUntil(other: CareDate): Int {
        val msPerDay = 86_400_000L
        val diff = other.toEpochMillisStartOfDay() - toEpochMillisStartOfDay()
        return (diff / msPerDay).toInt()
    }

    fun toEpochMillisStartOfDay(): Long = toCalendar().timeInMillis

    fun toCalendar(): Calendar = Calendar.getInstance().apply {
        set(year, month - 1, day, 0, 0, 0)
        set(Calendar.MILLISECOND, 0)
    }

    override fun compareTo(other: CareDate): Int {
        if (year != other.year) return year.compareTo(other.year)
        if (month != other.month) return month.compareTo(other.month)
        return day.compareTo(other.day)
    }

    companion object {
        fun today(): CareDate {
            val cal = Calendar.getInstance()
            return CareDate(
                year = cal.get(Calendar.YEAR),
                month = cal.get(Calendar.MONTH) + 1,
                day = cal.get(Calendar.DAY_OF_MONTH)
            )
        }

        fun parseOrNull(iso: String): CareDate? {
            val parts = iso.trim().split("-")
            if (parts.size != 3) return null
            val y = parts[0].toIntOrNull() ?: return null
            val m = parts[1].toIntOrNull() ?: return null
            val d = parts[2].toIntOrNull() ?: return null
            if (m !in 1..12 || d !in 1..31) return null
            return CareDate(y, m, d)
        }
    }
}

fun formatTime12Hour(hour: Int, minute: Int): String {
    val amPm = if (hour < 12) "AM" else "PM"
    val h12 = when (val mod = hour % 12) {
        0 -> 12
        else -> mod
    }
    return String.format(Locale.getDefault(), "%d:%02d %s", h12, minute, amPm)
}

fun formatEpochDateTime(millis: Long): String {
    return SimpleDateFormat("MMM d, yyyy · h:mm a", Locale.getDefault()).format(Date(millis))
}
