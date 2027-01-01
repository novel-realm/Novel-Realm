// Adapted from Mihon (https://github.com/mihonapp/mihon), Apache License 2.0.
package com.novelrealm.mobile.core.designsystem.preferencescreen

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.novelrealm.mobile.core.designsystem.theme.preferenceTitle
import com.novelrealm.mobile.core.designsystem.preference.InfoWidget
import com.novelrealm.mobile.core.designsystem.preference.ListPreference
import com.novelrealm.mobile.core.designsystem.preference.ListPreferenceWidget
import com.novelrealm.mobile.core.designsystem.preference.PreferenceOptions
import com.novelrealm.mobile.core.designsystem.preference.SwitchPreferenceWidget
import com.novelrealm.mobile.core.designsystem.preference.TextPreferenceWidget
import com.novelrealm.mobile.core.designsystem.preference.TogglePreference
import com.novelrealm.mobile.core.designsystem.preferencedialog.EditTextPreferenceWidget
import com.novelrealm.mobile.core.designsystem.preferencedialog.MultiSelectListPreferenceWidget
import com.novelrealm.mobile.core.designsystem.preferencedialog.TextPreference
import com.novelrealm.mobile.core.designsystem.settingsitem.BaseSliderItem
import com.novelrealm.mobile.core.designsystem.spacing.padding

/** One [item] of a [PreferenceScreen], folding in and out with its visibility as Mihon's rows do. */
@Composable
internal fun PreferenceRow(item: Preference.Item, highlighted: Boolean, modifier: Modifier = Modifier) {
    AnimatedVisibility(item.visible, modifier, enter = expandVertically() + fadeIn(),
        exit = shrinkVertically() + fadeOut()) {
        PreferenceHighlight(highlighted) { PreferenceWidget(item) }
    }
}

@Composable
private fun PreferenceWidget(item: Preference.Item) {
    when (item) {
        is Preference.Text -> TextPreferenceWidget(item.title, options = item.options, onPreferenceClick = item.onClick)
        is Preference.Switch -> SwitchPreferenceWidget(TogglePreference(item.title, item.checked, item.options),
            item.onChange)
        is Preference.Choice<*> -> ChoiceWidget(item)
        is Preference.MultiChoice -> MultiSelectListPreferenceWidget(ListPreference(item.title, item.entries,
            PreferenceOptions(item.subtitle)), item.values, onChange = item.onChange)
        is Preference.Slider -> BaseSliderItem(item.setting.copy(labelStyle = MaterialTheme.typography.preferenceTitle),
            item.value, item.onChange, Modifier.padding(MaterialTheme.padding.medium))
        is Preference.EditText -> EditTextPreferenceWidget(TextPreference(item.title, item.value, item.secret),
            item.onChange)
        is Preference.Info -> InfoWidget(item.title)
        is Preference.Custom -> item.content()
    }
}

@Composable
private fun <T> ChoiceWidget(item: Preference.Choice<T>) {
    ListPreferenceWidget(ListPreference(item.title, item.entries, item.options), item.value, item.onChange)
}
