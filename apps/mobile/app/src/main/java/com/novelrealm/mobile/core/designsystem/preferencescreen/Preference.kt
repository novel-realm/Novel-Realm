// Adapted from Mihon (https://github.com/mihonapp/mihon), Apache License 2.0.
package com.novelrealm.mobile.core.designsystem.preferencescreen

import androidx.compose.runtime.Composable
import com.novelrealm.mobile.core.designsystem.preference.PreferenceOptions
import com.novelrealm.mobile.core.designsystem.settingsitem.SliderSetting

/**
 * A setting as Mihon declares it: [PreferenceScreen] draws the list, and the search of the settings reads the same
 * list, so a setting is found exactly where it is shown. An item that is not [visible] keeps its place and folds away.
 */
sealed interface Preference {
    val title: String
    val visible: Boolean

    /** A row of a screen; its [subtitle] is searched along with its title. */
    sealed interface Item : Preference {
        val subtitle: String?
    }

    data class Group(override val title: String, val items: List<Item>, override val visible: Boolean = true) :
        Preference

    data class Text(override val title: String, val options: PreferenceOptions = PreferenceOptions(),
        override val visible: Boolean = true, val onClick: (() -> Unit)? = null) : Item {
        override val subtitle: String? get() = options.subtitle
    }

    data class Switch(override val title: String, val checked: Boolean, val onChange: (Boolean) -> Unit,
        val options: PreferenceOptions = PreferenceOptions(), override val visible: Boolean = true) : Item {
        override val subtitle: String? get() = options.subtitle
    }

    /** A value picked in a dialog of radio buttons; its subtitle is the label of [value] unless [options] has one. */
    data class Choice<T>(override val title: String, val value: T, val entries: Map<T, String>,
        val onChange: (T) -> Unit, val options: PreferenceOptions = PreferenceOptions(),
        override val visible: Boolean = true) : Item {
        override val subtitle: String? get() = options.subtitle ?: entries[value]
    }

    /** Several values picked in a dialog of checkboxes; its subtitle is their labels, or [none] without any. */
    data class MultiChoice(override val title: String, val values: Set<String>, val entries: Map<String, String>,
        val onChange: (Set<String>) -> Unit, val none: String, override val visible: Boolean = true) : Item {
        override val subtitle: String get() = entries.filterKeys { it in values }.values.joinToString().ifEmpty { none }
    }

    data class Slider(val setting: SliderSetting, val value: Int, val onChange: (Int) -> Unit,
        override val visible: Boolean = true) : Item {
        override val title: String get() = setting.title
        override val subtitle: String? get() = setting.subtitle
    }

    /** A text typed in a dialog; a [secret], such as a password, is never shown, nor found by the search. */
    data class EditText(override val title: String, val value: String, val onChange: (String) -> Unit,
        val secret: Boolean = false, override val visible: Boolean = true) : Item {
        override val subtitle: String? get() = value.takeUnless { secret }
    }

    /** A note under the settings it explains; the search skips it. */
    data class Info(override val title: String, override val visible: Boolean = true) : Item {
        override val subtitle: String? get() = null
    }

    /** A row drawn by [content]: [title] and [subtitle] only name it for the search and the highlight. */
    data class Custom(override val title: String, override val subtitle: String? = null,
        override val visible: Boolean = true, val content: @Composable () -> Unit) : Item
}
