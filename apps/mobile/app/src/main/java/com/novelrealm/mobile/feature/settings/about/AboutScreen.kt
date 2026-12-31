// Adapted from Mihon (https://github.com/mihonapp/mihon), Apache License 2.0.
package com.novelrealm.mobile.feature.settings.about

import android.content.ClipData
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.toClipEntry
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.res.stringResource
import androidx.navigation3.runtime.NavKey
import com.novelrealm.mobile.BuildConfig
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.ui.crash.debugInfo
import com.novelrealm.mobile.core.designsystem.button.NrIconButton
import com.novelrealm.mobile.core.designsystem.button.NrIconButtonSpec
import com.novelrealm.mobile.core.designsystem.frame.NrTopBarSpec
import com.novelrealm.mobile.core.designsystem.preference.PreferenceOptions
import com.novelrealm.mobile.core.designsystem.preferencescreen.Preference
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.ui.date.rememberDateFormatter
import com.novelrealm.mobile.core.ui.opening.openInBrowser
import com.novelrealm.mobile.core.ui.settings.PreferenceScaffold
import com.novelrealm.mobile.feature.settings.group.QuillHeader
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

private const val DISCORD = "https://discord.gg/dSVEQmu8nW"
private const val GITHUB = "https://github.com/novel-realm/Novel-Realm"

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

@Composable
internal fun aboutPreferences(onLicenses: () -> Unit, updateStatus: String?, onCheckUpdate: () -> Unit):
    List<Preference> {
    val context = LocalContext.current
    val version = InstalledVersion(BuildConfig.VERSION_NAME, BuildConfig.RELEASE_DATE)
    val discord = stringResource(R.string.settings_discord_label)
    val github = stringResource(R.string.settings_github_label)

    return buildList {
        add(Preference.Custom(stringResource(R.string.app_name)) { QuillHeader() })
        add(versionPreference(version))
        add(Preference.Text(stringResource(R.string.settings_check_updates_label), PreferenceOptions(updateStatus),
            onClick = onCheckUpdate))

        version.notesUrl?.let { url ->
            add(Preference.Text(stringResource(R.string.settings_whats_new_label),
                onClick = { context.openInBrowser(url) }))
        }

        add(Preference.Text(stringResource(R.string.settings_open_source_licenses_label), onClick = onLicenses))
        add(Preference.Custom("$discord $github") { CommunityLinks(discord, github) })
    }
}

internal class InstalledVersion(private val name: String, private val date: String) {
    val notesUrl = if (date.isEmpty()) null else "$GITHUB/releases/tag/v$name"

    fun label(formatter: DateTimeFormatter): String =
        if (date.isEmpty()) name else "$name (${LocalDate.parse(date).format(formatter)})"
}

@Composable
private fun versionPreference(version: InstalledVersion): Preference.Text {
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val title = stringResource(R.string.settings_version_label)

    return Preference.Text(title, PreferenceOptions(version.label(rememberDateFormatter())), onClick = {
        scope.launch { clipboard.setClipEntry(ClipData.newPlainText(title, debugInfo()).toClipEntry()) }
    })
}

@Composable
private fun CommunityLinks(discord: String, github: String) {
    val context = LocalContext.current

    Row(Modifier.fillMaxWidth().padding(vertical = NrSpace.lg),
        horizontalArrangement = Arrangement.spacedBy(NrSpace.sm, Alignment.CenterHorizontally)) {
        NrIconButton(NrIconButtonSpec(discord, ImageVector.vectorResource(R.drawable.ic_discord)),
            { context.openInBrowser(DISCORD) })
        NrIconButton(NrIconButtonSpec(github, ImageVector.vectorResource(R.drawable.ic_github)),
            { context.openInBrowser(GITHUB) })
    }
}
