// Adapted from Mihon (https://github.com/mihonapp/mihon), Apache License 2.0.
package com.novelrealm.mobile.feature.settings.more

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.button.NrIconButton
import com.novelrealm.mobile.core.designsystem.button.NrIconButtonSpec
import com.novelrealm.mobile.core.designsystem.preference.PreferenceOptions
import com.novelrealm.mobile.core.designsystem.preference.SwitchPreferenceWidget
import com.novelrealm.mobile.core.designsystem.preference.TextPreferenceWidget
import com.novelrealm.mobile.core.designsystem.preference.TogglePreference
import com.novelrealm.mobile.core.designsystem.scaffold.Scaffold
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.surface.NrDivider
import com.novelrealm.mobile.feature.settings.group.QuillHeader
import com.novelrealm.mobile.feature.settings.more.MoreNavigation.Page

@Composable
internal fun MoreScreen(navigation: MoreNavigation, modifier: Modifier = Modifier,
    viewModel: MoreViewModel = viewModel(factory = MoreViewModel.Factory)) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val title = stringResource(R.string.settings_more_title)

    Scaffold(modifier.semantics { paneTitle = title }) { inset ->
        LazyColumn(Modifier.padding(inset)) {
            item {
                MoreHeader(navigation.onBack)
            }

            item {
                SwitchPreferenceWidget(TogglePreference(stringResource(R.string.settings_downloaded_only_label),
                    state.downloadedOnly, PreferenceOptions(
                        stringResource(R.string.settings_filter_library_novels_label), Icons.Outlined.CloudOff)),
                    { viewModel.onAction(MoreAction.DownloadedOnly(it)) })
            }

            item {
                SwitchPreferenceWidget(TogglePreference(stringResource(R.string.reader_private_label),
                    state.privateReading, PreferenceOptions(stringResource(R.string.settings_private_reading_summary),
                        eyeglasses)), { viewModel.onAction(MoreAction.PrivateReading(it)) })
            }

            item { NrDivider() }

            item {
                TextPreferenceWidget(stringResource(R.string.settings_download_queue_title),
                    options = PreferenceOptions(queueSummary(state.queue), Icons.Outlined.Download)) {
                    navigation.onOpen(Page.Queue)
                }
            }

            shortcuts(navigation.onOpen)
        }
    }
}

@Composable
@ReadOnlyComposable
private fun queueSummary(queue: QueueSummary): String? {
    if (queue.queued == 0) return null

    val remaining = pluralStringResource(R.plurals.settings_download_remaining, queue.queued, queue.queued)

    return if (queue.paused) stringResource(R.string.settings_download_paused_message, remaining) else remaining
}

@Composable
private fun MoreHeader(onBack: () -> Unit) {
    Box {
        QuillHeader()
        NrIconButton(NrIconButtonSpec(stringResource(R.string.common_back),
            Icons.AutoMirrored.Outlined.ArrowBack), onBack,
            Modifier.padding(start = NrSpace.xs, top = NrSpace.sm))
    }
}

private fun LazyListScope.shortcuts(onOpen: (Page) -> Unit) {
    item {
        TextPreferenceWidget(stringResource(R.string.settings_shelves_title),
            options = PreferenceOptions(icon = Icons.AutoMirrored.Outlined.Label)) {
            onOpen(Page.Categories)
        }
    }

    item {
        TextPreferenceWidget(stringResource(R.string.settings_storage_title),
            options = PreferenceOptions(icon = Icons.Outlined.Storage)) { onOpen(Page.Storage) }
    }

    item { NrDivider() }

    item {
        TextPreferenceWidget(stringResource(R.string.settings_title),
            options = PreferenceOptions(icon = Icons.Outlined.Settings)) { onOpen(Page.Settings) }
    }

    item {
        TextPreferenceWidget(stringResource(R.string.settings_about_title),
            options = PreferenceOptions(icon = Icons.Outlined.Info)) { onOpen(Page.About) }
    }
}
