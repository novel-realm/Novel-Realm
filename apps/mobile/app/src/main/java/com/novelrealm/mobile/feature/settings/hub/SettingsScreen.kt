// Adapted from Mihon (https://github.com/mihonapp/mihon), Apache License 2.0.
package com.novelrealm.mobile.feature.settings.hub

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.novelrealm.mobile.BuildConfig
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.appbar.AppBar
import com.novelrealm.mobile.core.designsystem.appbar.AppBarOptions
import com.novelrealm.mobile.core.designsystem.button.NrIconButton
import com.novelrealm.mobile.core.designsystem.button.NrIconButtonSpec
import com.novelrealm.mobile.core.designsystem.color.NrPigment
import com.novelrealm.mobile.core.designsystem.color.paneColor
import com.novelrealm.mobile.core.designsystem.preference.PreferenceOptions
import com.novelrealm.mobile.core.designsystem.preference.TextPreferenceWidget
import com.novelrealm.mobile.core.designsystem.scaffold.Scaffold
import com.novelrealm.mobile.core.designsystem.scaffold.ScaffoldBars
import com.novelrealm.mobile.core.designsystem.scaffold.ScaffoldOptions
import com.novelrealm.mobile.core.designsystem.scaffold.TwoPanelBox
import com.novelrealm.mobile.core.designsystem.shape.NrShape
import com.novelrealm.mobile.core.designsystem.spacing.isTabletLayout
import com.novelrealm.mobile.core.designsystem.spacing.padding
import com.novelrealm.mobile.core.ui.opening.Opening
import com.novelrealm.mobile.core.ui.opening.ReportOpened
import com.novelrealm.mobile.core.ui.settings.preferencePane
import com.novelrealm.mobile.feature.settings.hub.SettingsNavigation.Page
import com.novelrealm.mobile.feature.settings.sync.SyncLineAction
import com.novelrealm.mobile.feature.settings.sync.SyncLineViewModel
import com.novelrealm.mobile.feature.settings.sync.syncLines

/** Mihon's settings: the sync, the categories, and on a tablet the one picked shown by [detail] beside them. */
@Composable
internal fun SettingsScreen(navigation: SettingsNavigation, modifier: Modifier = Modifier,
    viewModel: SyncLineViewModel = viewModel(factory = SyncLineViewModel.Factory),
    detail: @Composable (Page) -> Unit) {
    ReportOpened(Opening.Settings, ready = true)

    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val sync: LazyListScope.() -> Unit = {
        syncLines(state, { viewModel.onAction(SyncLineAction.SyncNow) }, navigation.onNovel)
    }

    if (!isTabletLayout()) {
        SettingsList(navigation, sync, modifier)

        return
    }

    val pane = preferencePane()
    val page = pane.name?.let(Page::valueOf) ?: Page.Appearance
    TwoPanelBox({ SettingsList(navigation.copy(onOpen = { pane.select(it.name) }), sync, selected = page) },
        { detail(page) }, modifier)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsList(navigation: SettingsNavigation, sync: LazyListScope.() -> Unit,
    modifier: Modifier = Modifier, selected: Page? = null) {
    val twoPane = selected != null
    val container = if (twoPane) paneColor() else NrPigment.inherit
    Scaffold(modifier, bars = ScaffoldBars(topBar = { scroll ->
        AppBar(stringResource(R.string.settings_title), options = AppBarOptions(navigateUp = navigation.onBack,
            scrollBehavior = scroll, actions = { NrIconButton(NrIconButtonSpec(
                stringResource(R.string.settings_search_label), Icons.Rounded.Search), navigation.onSearch) }))
    }), options = ScaffoldOptions(containerColor = container)) { inset ->
        LazyColumn(contentPadding = inset) {
            sync()
            items(settingsDirectory, key = { it.page.name }) { entry ->
                CategoryRow(entry, if (twoPane) entry.page == selected else null) { navigation.onOpen(entry.page) }
            }
        }
    }
}

/** A category; [selected] is null on a phone, and on a tablet marks the category shown beside the list. */
@Composable
private fun CategoryRow(entry: SettingsEntry, selected: Boolean?, onClick: () -> Unit) {
    val shape = NrShape.hero
    val modifier = when (selected) {
        null -> Modifier
        true -> Modifier.padding(horizontal = MaterialTheme.padding.small).clip(shape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
        false -> Modifier.padding(horizontal = MaterialTheme.padding.small).clip(shape)
    }

    val subtitle = entry.subtitle?.let { stringResource(it) }
        ?: "${stringResource(R.string.app_name)} ${BuildConfig.VERSION_NAME}"

    TextPreferenceWidget(stringResource(entry.label), modifier, PreferenceOptions(subtitle, entry.icon), onClick)
}
