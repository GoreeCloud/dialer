package com.goreecloud.dialer

import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

/** Plain words for the call list. */
internal object RecentText {
    fun length(seconds: Long): String? = when {
        seconds <= 0 -> null
        seconds < 60 -> "$seconds sec"
        seconds < 3600 -> "${seconds / 60} min"
        else -> "${seconds / 3600} h" + if (seconds / 60 % 60 > 0) " ${seconds / 60 % 60} min" else ""
    }

    fun day(date: LocalDate, today: LocalDate, locale: Locale = Locale.getDefault()): String = when {
        date == today -> "Today"
        date == today.minusDays(1) -> "Yesterday"
        date.isAfter(today.minusDays(7)) && date.isBefore(today) -> date.dayOfWeek.getDisplayName(TextStyle.FULL, locale)
        else -> date.month.getDisplayName(TextStyle.FULL, locale) + " " + date.dayOfMonth + if (date.year != today.year) ", ${date.year}" else ""
    }
}
