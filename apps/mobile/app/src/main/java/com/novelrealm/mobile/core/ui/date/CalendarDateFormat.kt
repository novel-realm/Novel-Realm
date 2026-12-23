package com.novelrealm.mobile.core.ui.date

import java.time.format.DateTimeFormatter
import kotlinx.coroutines.flow.StateFlow

/** What the application implements: the format of dates the account chose, which any line of text may write one in. */
interface DateFormatOwner {
    val dateFormat: StateFlow<CalendarDateFormat>
}

enum class CalendarDateFormat(val pattern: String?) {
    SYSTEM(null), SHORT("dd/MM"), NUMERIC("dd/MM/yyyy"), ISO("yyyy-MM-dd"), LONG("d MMMM yyyy");

    fun formatter(system: DateTimeFormatter): DateTimeFormatter =
        pattern?.let { DateTimeFormatter.ofPattern(it, system.locale) } ?: system

    companion object {
        internal const val KEY = "calendar_date_format"
    }
}
