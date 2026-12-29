package com.novelrealm.mobile.core.designsystem.count

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.designsystem.text.resolve
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import java.util.Locale

/** A public count as every screen draws it, short from a thousand on; TalkBack reads the exact number instead. */
@Composable
fun compactCount(count: Long): String = compactCount(count, LocalConfiguration.current.locales[0]).resolve()

private const val THOUSAND = 1_000L
private const val MILLION = 1_000_000L
private const val DECIMAL_LIMIT = 10

internal fun compactCount(count: Long, locale: Locale): UiText {
    val number = NumberFormat.getNumberInstance(locale)

    if (count < THOUSAND) return UiText.Raw(number.format(count))

    val unit = if (count < MILLION) THOUSAND else MILLION
    val scaled = BigDecimal.valueOf(count).divide(BigDecimal.valueOf(unit))
    number.maximumFractionDigits = if (scaled < BigDecimal.valueOf(DECIMAL_LIMIT.toLong())) 1 else 0
    number.roundingMode = RoundingMode.DOWN

    val resource = if (unit == THOUSAND) R.plurals.ui_action_thousand_count else R.plurals.ui_action_million_count

    return UiText.Plural(resource, (count / unit).coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
        listOf(number.format(scaled)))
}
