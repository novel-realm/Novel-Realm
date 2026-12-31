// Adapted from Mihon (https://github.com/mihonapp/mihon), Apache License 2.0.
package com.novelrealm.mobile.feature.settings.advanced

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import com.novelrealm.mobile.R
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.novelrealm.mobile.core.ui.crash.crashReportChooser
import com.novelrealm.mobile.core.designsystem.frame.NrTopBarSpec
import com.novelrealm.mobile.core.designsystem.notice.NrToast
import com.novelrealm.mobile.core.designsystem.notice.showNrToast
import com.novelrealm.mobile.core.designsystem.preference.PreferenceOptions
import com.novelrealm.mobile.core.designsystem.preferencescreen.Preference
import com.novelrealm.mobile.core.sitenetwork.dns.DohProvider
import com.novelrealm.mobile.core.ui.settings.PreferenceScaffold
import java.io.IOException
import kotlinx.coroutines.launch

private const val DONT_KILL_MY_APP = "https://dontkillmyapp.com/"

/**
 * What the system does to the app in the background, links to its settings and help, as Mihon's Advanced has, and
 * the clean-up of the database, which Mihon's data group opens.
 */
internal data class BackgroundActivity(val optimized: Boolean, val onBattery: () -> Unit, val onHelp: () -> Unit,
    val onClearDatabase: () -> Unit = {})

@Composable
internal fun AdvancedSettingsScreen(onBack: (() -> Unit)?, onClearDatabase: () -> Unit, modifier: Modifier = Modifier,
    viewModel: AdvancedSettingsViewModel = viewModel(factory = AdvancedSettingsViewModel.Factory)) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    NrToast(state.notices) { viewModel.onAction(AdvancedSettingsAction.NoticeShown(it)) }

    PreferenceScaffold(NrTopBarSpec(stringResource(R.string.settings_advanced_title), onBack),
        advancedPreferences(backgroundActivity(onClearDatabase), state, viewModel::onAction), modifier)
}

@Composable
internal fun advancedSearchScreen(
    viewModel: AdvancedSettingsViewModel = viewModel(factory = AdvancedSettingsViewModel.Factory),
): List<Preference> {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    return advancedPreferences(backgroundActivity {}, state) {}
}

@Composable
internal fun advancedPreferences(background: BackgroundActivity, network: AdvancedSettingsUiState,
    onAction: (AdvancedSettingsAction) -> Unit): List<Preference> = listOf(
    crashReportPreference(),
    Preference.Switch(stringResource(R.string.settings_verbose_logging_label), network.verboseLogging,
        { onAction(AdvancedSettingsAction.SetVerboseLogging(it)) },
        PreferenceOptions(stringResource(R.string.settings_verbose_logging_summary))),
    Preference.Group(stringResource(R.string.settings_background_activity_title), listOf(
        Preference.Text(stringResource(R.string.settings_disable_battery_optimization_label), PreferenceOptions(
            if (background.optimized) stringResource(R.string.settings_battery_optimization_summary)
            else stringResource(R.string.settings_battery_optimization_disabled_state)),
            onClick = background.onBattery),
        Preference.Text(stringResource(R.string.settings_manufacturer_restrictions_title), PreferenceOptions(
            stringResource(R.string.settings_manufacturer_restrictions_message)), onClick = background.onHelp),
    )),
    Preference.Group(stringResource(R.string.settings_data_title), listOf(
        Preference.Text(stringResource(R.string.settings_clear_database_label), PreferenceOptions(
            stringResource(R.string.settings_clear_database_summary)), onClick = background.onClearDatabase),
    )),
    networkPreferences(network, onAction),
    Preference.Group(stringResource(R.string.settings_library_title), listOf(
        Preference.Text(stringResource(R.string.settings_refresh_covers_label),
            onClick = { onAction(AdvancedSettingsAction.RefreshCovers) }),
    )),
)

@Composable
private fun crashReportPreference(): Preference.Text {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var preparing by remember { mutableStateOf(false) }

    return Preference.Text(stringResource(R.string.settings_share_crash_logs_label),
        PreferenceOptions(stringResource(R.string.settings_share_crash_logs_summary)), onClick = {
            if (!preparing) {
                preparing = true
                scope.launch {
                    context.shareCrashReport()
                    preparing = false
                }
            }
        })
}

private suspend fun Context.shareCrashReport() {
    try {
        startActivity(crashReportChooser())
    } catch (_: IOException) {
        showNrToast(getString(R.string.settings_crash_report_failed_message))
    } catch (_: ActivityNotFoundException) {
        showNrToast(getString(R.string.settings_crash_report_failed_message))
    }
}

@Composable
private fun networkPreferences(state: AdvancedSettingsUiState, onAction: (AdvancedSettingsAction) -> Unit) =
    Preference.Group(stringResource(R.string.settings_network_title), listOf(
        Preference.Text(stringResource(R.string.settings_clear_cookies_label),
            onClick = { onAction(AdvancedSettingsAction.ClearCookies) }),
        Preference.Text(stringResource(R.string.settings_clear_webview_data_label),
            onClick = { onAction(AdvancedSettingsAction.ClearWebViewData) }),
        Preference.Choice(stringResource(R.string.settings_doh_label), state.doh, dohEntries(),
            { onAction(AdvancedSettingsAction.ChooseDoh(it)) }),
        Preference.EditText(stringResource(R.string.settings_user_agent_label), state.userAgent,
            { onAction(AdvancedSettingsAction.EditUserAgent(it)) }),
        Preference.Text(stringResource(R.string.settings_user_agent_reset_label), visible = state.customUserAgent,
            onClick = { onAction(AdvancedSettingsAction.ResetUserAgent) }),
    ))

@Composable
@ReadOnlyComposable
private fun dohEntries(): Map<DohProvider?, String> =
    mapOf<DohProvider?, String>(null to stringResource(R.string.settings_doh_disabled_label)) +
        DohProvider.entries.associateWith { it.label }

@Composable
private fun backgroundActivity(onClearDatabase: () -> Unit): BackgroundActivity {
    val context = LocalContext.current
    val uri = LocalUriHandler.current
    var optimized by remember { mutableStateOf(context.batteryOptimized()) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { optimized = context.batteryOptimized() }

    val disabled = stringResource(R.string.settings_battery_optimization_disabled_state)

    return BackgroundActivity(optimized, {
        if (optimized) context.openBatterySettings() else context.showNrToast(disabled)
    }, { uri.openUri(DONT_KILL_MY_APP) }, onClearDatabase)
}

private fun Context.batteryOptimized(): Boolean =
    getSystemService(PowerManager::class.java)?.isIgnoringBatteryOptimizations(packageName) != true

private fun Context.openBatterySettings() {
    try {
        startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
    } catch (_: ActivityNotFoundException) {
        startActivity(Intent(Settings.ACTION_SETTINGS))
    }
}
