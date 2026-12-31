package com.novelrealm.mobile.feature.reader.settings

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.preferencescreen.Preference
import com.novelrealm.mobile.core.designsystem.settingsitem.SliderSetting
import com.novelrealm.mobile.core.preference.reader.ReaderSettings
import com.novelrealm.mobile.feature.reader.style.ReaderSettingsUpdate
import com.novelrealm.mobile.feature.reader.style.ReaderSlider
import com.novelrealm.mobile.feature.reader.style.oneDecimal
import kotlin.math.roundToInt

@Composable
internal fun readerLayoutSliders(prefs: ReaderSettings, update: ReaderSettingsUpdate): List<Preference.Slider> {
    val locale = LocalConfiguration.current.locales[0]
    val pill = MaterialTheme.colorScheme.surfaceContainerHighest

    fun slider(control: ReaderSlider, label: String, value: String): Preference.Slider {
        val intervals = control.steps + 1
        val step = (control.range.endInclusive - control.range.start) / intervals
        val position = ((control.read(prefs) - control.range.start) / step).roundToInt()
        val setting = SliderSetting(label, 0..intervals, valueText = value, pillColor = pill)

        return Preference.Slider(setting, position, { index ->
            update { control.write(it, control.range.start + index * step) }
        })
    }

    return listOf(
        slider(ReaderSlider.FONT_SIZE, stringResource(R.string.reader_settings_text_size_label),
            stringResource(R.string.reader_settings_text_size_value, prefs.fontSize)),
        slider(ReaderSlider.LINE_HEIGHT, stringResource(R.string.reader_settings_line_spacing_label),
            oneDecimal(prefs.lineHeight, locale)),
        slider(ReaderSlider.PARAGRAPH_GAP, stringResource(R.string.reader_settings_paragraph_spacing_label),
            stringResource(R.string.reader_settings_paragraph_spacing_value, oneDecimal(prefs.paragraphGap, locale))),
        slider(ReaderSlider.MARGIN, stringResource(R.string.reader_settings_margins_label),
            stringResource(R.string.reader_settings_margins_value, prefs.margin)),
    )
}
