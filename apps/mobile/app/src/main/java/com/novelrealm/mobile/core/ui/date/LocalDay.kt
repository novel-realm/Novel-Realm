package com.novelrealm.mobile.core.ui.date

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.text.SimpleDateFormat
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

internal data class LocalDay(val date: LocalDate, val zone: ZoneId, val formatter: DateTimeFormatter =
    longDateFormatter, val patterns: DatePatterns = defaultPatterns(formatter.locale)) {
    companion object {
        fun from(clock: Clock) = LocalDay(LocalDate.now(clock), clock.zone)
    }
}

@Composable
internal fun rememberLocalDay(): LocalDay {
    val context = LocalContext.current

    fun currentDay() = LocalDay.from(Clock.systemDefaultZone())

    var day by remember { mutableStateOf(currentDay()) }

    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) { day = currentDay() }
        }

        val filter = IntentFilter(Intent.ACTION_DATE_CHANGED).apply {
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
        }

        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        day = currentDay()
        onDispose { context.unregisterReceiver(receiver) }
    }

    val formatter = rememberDateFormatter()
    val patterns = rememberDatePatterns()

    return remember(day, formatter, patterns) { day.copy(formatter = formatter, patterns = patterns) }
}

@Composable
internal fun systemDateFormatter(): DateTimeFormatter {
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    val pattern = (DateFormat.getDateFormat(context) as? SimpleDateFormat)?.toPattern()

    return remember(pattern, locale) {
        if (pattern == null) DateTimeFormatter.ofLocalizedDate(FormatStyle.SHORT).withLocale(locale)
        else DateTimeFormatter.ofPattern(pattern, locale)
    }
}

@Composable
internal fun rememberDateFormatter(): DateTimeFormatter {
    val owner = LocalContext.current.applicationContext as? DateFormatOwner
    val choice = owner?.dateFormat?.collectAsStateWithLifecycle()?.value ?: CalendarDateFormat.SYSTEM
    val system = systemDateFormatter()

    return remember(choice, system) { choice.formatter(system) }
}
