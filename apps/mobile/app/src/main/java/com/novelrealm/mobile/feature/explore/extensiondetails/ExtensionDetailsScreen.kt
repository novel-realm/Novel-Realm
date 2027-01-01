// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, app/src/main/java/eu/kanade/presentation/browse/ExtensionDetailsScreen.kt
// (ExtensionDetailsScreen, ExtensionDetails and SourceSwitchPreference) and
// app/src/main/java/eu/kanade/tachiyomi/ui/browse/extension/details/ExtensionDetailsScreen.kt.
// Modified for Novel Realm: the frame of the Nr* kit; the bar opens the site in the WebView beside Mihon's overflow,
// whose « Enable all » and « Disable all » show only for a site with sources and « Clear cookies » for one with an
// address; the warning of an orphaned extension also tells why an extension is not loaded, Mihon's dialog of an
// extension not loaded.
package com.novelrealm.mobile.feature.explore.extensiondetails

import androidx.annotation.StringRes
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.source.definition.ContentRating
import com.novelrealm.mobile.core.data.source.extensions.ExtensionItem
import com.novelrealm.mobile.core.data.source.index.UnavailableExtension
import com.novelrealm.mobile.core.data.source.sources.ExtensionSource
import com.novelrealm.mobile.core.data.source.sources.label
import com.novelrealm.mobile.core.designsystem.button.NrIconButton
import com.novelrealm.mobile.core.designsystem.button.NrIconButtonSpec
import com.novelrealm.mobile.core.designsystem.frame.NrFrame
import com.novelrealm.mobile.core.designsystem.frame.NrMessage
import com.novelrealm.mobile.core.designsystem.frame.NrPhase
import com.novelrealm.mobile.core.designsystem.frame.NrScreen
import com.novelrealm.mobile.core.designsystem.frame.NrScreenFeedback
import com.novelrealm.mobile.core.designsystem.frame.NrTopBarSpec
import com.novelrealm.mobile.core.designsystem.menu.NrMenu
import com.novelrealm.mobile.core.designsystem.menu.NrMenuItemSpec
import com.novelrealm.mobile.core.designsystem.menu.NrMenuSpec
import com.novelrealm.mobile.core.designsystem.preference.PreferenceOptions
import com.novelrealm.mobile.core.designsystem.preference.SwitchPreferenceWidget
import com.novelrealm.mobile.core.designsystem.preference.TogglePreference
import com.novelrealm.mobile.feature.explore.languages.sourceLanguageName

/**
 * Mihon's details of an extension: its header with its removal, then a switch per source, which shows or hides it in
 * the Sources tab. The screen closes once the extension is removed.
 */
@Composable
fun ExtensionDetailsScreen(navigation: ExtensionDetailsNavigation, modifier: Modifier = Modifier,
    viewModel: ExtensionDetailsViewModel = viewModel(factory = ExtensionDetailsViewModel.Factory)) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val onAction = viewModel::onAction
    val extension = state.extension

    SideEffect(state.removed) { if (state.removed) navigation.onBack() }

    val bar = NrTopBarSpec(stringResource(R.string.explore_extension_details_title), navigation.onBack) {
        if (extension != null) DetailsActions(extension, state.sources.isNotEmpty(), navigation, onAction)
    }

    NrScreen(NrFrame.Detail(bar), detailsFeedback(state), modifier) { padding ->
        if (extension != null) {
            LazyColumn(contentPadding = padding) {
                item(key = "header", contentType = "header") {
                    ExtensionDetailsHeader(extension) { onAction(ExtensionDetailsAction.Remove) }
                }

                items(state.sources, key = { it.source.id }, contentType = { "source" }) { source ->
                    SourceSwitch(source, state.labelAsName, SourceSwitchActions(
                        toggle = { onAction(ExtensionDetailsAction.ToggleSource(source.source.id)) },
                        openSettings = { navigation.onOpenSettings(source.source.id) },
                    ), Modifier.animateItem())
                }
            }
        }
    }
}

/** The WebView of the site and Mihon's overflow, whose items show only where the site has sources or an address. */
@Composable
private fun DetailsActions(extension: ExtensionItem, hasSources: Boolean, navigation: ExtensionDetailsNavigation,
    onAction: (ExtensionDetailsAction) -> Unit) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val switches = listOf(
        NrMenuItemSpec(stringResource(R.string.explore_extension_enable_all_label),
            { onAction(ExtensionDetailsAction.SetAllSources(enabled = true)) }),
        NrMenuItemSpec(stringResource(R.string.explore_extension_disable_all_label),
            { onAction(ExtensionDetailsAction.SetAllSources(enabled = false)) }),
    )

    val cookies = NrMenuItemSpec(stringResource(R.string.common_clear_cookies_label),
        { onAction(ExtensionDetailsAction.ClearCookies) })
    val actions = switches.takeIf { hasSources }.orEmpty() + listOfNotNull(cookies.takeIf { extension.baseUrl != null })

    extension.baseUrl?.let { url ->
        NrIconButton(NrIconButtonSpec(stringResource(R.string.explore_open_webview_label), Icons.Outlined.Public),
            { navigation.onOpenSite(url, extension) })
    }

    if (actions.isEmpty()) return

    NrMenu(NrMenuSpec(expanded, actions), { expanded = false }) {
        NrIconButton(NrIconButtonSpec(stringResource(R.string.common_more_options_description),
            Icons.Outlined.MoreVert), { expanded = true })
    }
}

private data class SourceSwitchActions(val toggle: () -> Unit, val openSettings: () -> Unit)

/** Mihon's `SourceSwitchPreference`: the source by its name or its language, its settings, and whether it shows. */
@Composable
private fun SourceSwitch(source: ExtensionSource, labelAsName: Boolean, actions: SourceSwitchActions,
    modifier: Modifier = Modifier) {
    val title = if (labelAsName) source.source.name else sourceLanguageName(source.source.lang)
    val settings = @Composable {
        NrIconButton(NrIconButtonSpec(stringResource(R.string.explore_extension_settings_description),
            Icons.Rounded.Settings), actions.openSettings)
    }

    SwitchPreferenceWidget(TogglePreference(title, source.enabled, PreferenceOptions(widget =
        settings.takeIf { source.configurable })), { actions.toggle() }, modifier)
}

@Composable
private fun detailsFeedback(state: ExtensionDetailsUiState): NrScreenFeedback {
    val phase = if (state.extension == null) NrPhase.Loading() else NrPhase.Content

    return NrScreenFeedback(phase = phase, banner = state.extension?.let { notLoadedWarning(it) })
}

/** What an extension holds, in the words of Mihon's content warnings. */
@get:StringRes
private val ContentRating.reason: Int
    get() = when (this) {
        ContentRating.SAFE -> R.string.explore_extension_safe_message
        ContentRating.MIXED -> R.string.explore_extension_mixed_message
        ContentRating.ADULT -> R.string.explore_extension_adult_message
    }

/** Mihon's warning of an obsolete extension, and the reason an extension is not loaded. */
@Composable
private fun notLoadedWarning(extension: ExtensionItem): NrMessage? {
    val failure = extension.failure

    return when {
        extension.filtered -> NrMessage(stringResource(R.string.explore_extension_filtered_label),
            stringResource(R.string.explore_extension_filtered_message, stringResource(extension.rating.reason),
                stringResource(extension.rating.label)))
        failure != null -> NrMessage(stringResource(R.string.explore_extension_broken_label), failure)
        extension.obsolete -> NrMessage(stringResource(R.string.explore_extension_obsolete_label), stringResource(
            if (extension.runs) R.string.explore_extension_unlisted_message
            else R.string.explore_extension_obsolete_message))
        extension.unavailable == UnavailableExtension.Reason.NEEDS_NEWER_APP ->
            NrMessage(stringResource(R.string.explore_extension_needs_update_label),
                stringResource(R.string.explore_extension_needs_update_message))
        extension.unavailable == UnavailableExtension.Reason.BROKEN ->
            NrMessage(stringResource(R.string.explore_extension_broken_label),
                stringResource(R.string.explore_extension_broken_message))
        else -> null
    }
}
