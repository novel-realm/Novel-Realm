package com.novelrealm.mobile.core.ui.date

import java.time.format.DateTimeFormatter
import kotlinx.coroutines.flow.StateFlow

/** What the application implements: the format of dates the account chose, which any line of text may write one in. */
interface DateFormatOwner {
    val dateFormat: StateFlow<CalendarDateFormat>
}

enum class CalendarDateFormat(val pattern: String?) {
    SYSTEM(null),
    MONTH_FIRST("MM/dd/yy"),
    DAY_FIRST("dd/MM/yy"),
    ISO("yyyy-MM-dd"),
    DAY_MONTH_NAME("dd MMM yyyy"),
    MONTH_NAME_FIRST("MMM dd, yyyy");

    fun formatter(system: DateTimeFormatter): DateTimeFormatter =
        pattern?.let { DateTimeFormatter.ofPattern(it, system.locale) } ?: system

    companion object {
        internal const val KEY = "calendar_date_format"

        internal fun fromStoredName(name: String): CalendarDateFormat = when (name) {
            "SHORT", "NUMERIC" -> DAY_FIRST
            "LONG" -> DAY_MONTH_NAME
            else -> entries.firstOrNull { it.name == name } ?: SYSTEM
        }
    }
}
