// Adapted from Mihon (https://github.com/mihonapp/mihon), Apache License 2.0.
package com.novelrealm.mobile.feature.settings.about

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.navigation3.runtime.NavKey
import com.novelrealm.mobile.BuildConfig
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.frame.NrTopBarSpec
import com.novelrealm.mobile.core.designsystem.preference.PreferenceOptions
import com.novelrealm.mobile.core.designsystem.preferencescreen.Preference
import com.novelrealm.mobile.core.ui.settings.PreferenceScaffold
import com.novelrealm.mobile.feature.settings.group.QuillHeader
import kotlinx.serialization.Serializable

@Serializable
data object AboutRoute : NavKey

@Serializable
data object LicensesRoute : NavKey

@Serializable
data class LicenseTextRoute(val entry: String) : NavKey

data class LicenseTextNavigation(val onBack: () -> Unit)

/** [onBack] is null beside the list of the settings on a tablet, which has no way back. */
data class AboutNavigation(val onBack: (() -> Unit)?, val onLicenses: () -> Unit, val onCheckUpdate: () -> Unit)

/** [updateStatus] tells what the last "Rechercher une mise à jour" found, under that row. */
@Composable
internal fun AboutScreen(navigation: AboutNavigation, updateStatus: String?, modifier: Modifier = Modifier) {
    PreferenceScaffold(NrTopBarSpec(stringResource(R.string.settings_about_title), navigation.onBack),
        aboutPreferences(navigation.onLicenses, updateStatus, navigation.onCheckUpdate), modifier)
}

@Composable
internal fun aboutSearchScreen(): List<Preference> = aboutPreferences({}, null) {}

/** Mihon's About: the quill over a divider, the version, then the licences of what the app is built with. */
@Composable
internal fun aboutPreferences(onLicenses: () -> Unit, updateStatus: String?, onCheckUpdate: () -> Unit):
    List<Preference> = listOf(
    Preference.Custom(stringResource(R.string.app_name)) { QuillHeader() },
    Preference.Text(stringResource(R.string.settings_version_label), PreferenceOptions(BuildConfig.VERSION_NAME)),
    Preference.Text(stringResource(R.string.settings_check_updates_label), PreferenceOptions(updateStatus),
        onClick = onCheckUpdate),
    Preference.Text(stringResource(R.string.settings_open_source_licenses_label), onClick = onLicenses),
)
