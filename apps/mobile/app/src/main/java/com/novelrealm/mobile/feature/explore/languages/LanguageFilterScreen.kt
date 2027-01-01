// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, app/src/main/java/eu/kanade/presentation/browse/SourcesFilterScreen.kt and
// ExtensionFilterScreen.kt.
// Modified for Novel Realm: one screen for both filters; a source shows the initial of its name for an icon. The list
// of the sources has Mihon's fast scroller, that of the languages of the extensions its plain list.
package com.novelrealm.mobile.feature.explore.languages

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.state.ToggleableState
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.source.definition.ContentRating
import com.novelrealm.mobile.core.designsystem.appbar.AppBar
import com.novelrealm.mobile.core.designsystem.appbar.AppBarOptions
import com.novelrealm.mobile.core.designsystem.choice.NrCheckRow
import com.novelrealm.mobile.core.designsystem.choice.NrChoiceRow
import com.novelrealm.mobile.core.designsystem.placeholder.LoadingScreen
import com.novelrealm.mobile.core.designsystem.preference.CheckboxPreferenceWidget
import com.novelrealm.mobile.core.designsystem.preference.InfoWidget
import com.novelrealm.mobile.core.designsystem.preference.PreferenceGroupHeader
import com.novelrealm.mobile.core.designsystem.preference.PreferenceOptions
import com.novelrealm.mobile.core.designsystem.preference.SwitchPreferenceWidget
import com.novelrealm.mobile.core.designsystem.preference.TextPreferenceWidget
import com.novelrealm.mobile.core.designsystem.preference.TogglePreference
import com.novelrealm.mobile.core.designsystem.scaffold.Scaffold
import com.novelrealm.mobile.core.designsystem.scaffold.ScaffoldBars
import com.novelrealm.mobile.core.designsystem.scroll.VerticalFastScroller
import com.novelrealm.mobile.core.ui.avatar.SourceIcon


@Composable
fun LanguageFilterScreen(navigation: LanguageFilterNavigation, modifier: Modifier = Modifier,
    viewModel: LanguageFilterViewModel = viewModel(factory = LanguageFilterViewModel.Factory)) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val title = stringResource(if (state.sources) R.string.explore_sources_tab_label
        else R.string.explore_extensions_tab_label)

    Scaffold(modifier, bars = ScaffoldBars(topBar = { scroll ->
        AppBar(title, options = AppBarOptions(navigateUp = navigation.onBack, scrollBehavior = scroll))
    })) { padding ->
        if (state.isLoading) LoadingScreen(Modifier.padding(padding))
        else LanguageList(state, padding, navigation.onRepositories, viewModel::onAction)
    }
}

/** Mihon's FastScrollLazyColumn of the sources by language, and its plain LazyColumn of the extension languages. */
@Composable
private fun LanguageList(state: LanguageFilterUiState, padding: PaddingValues, onRepositories: () -> Unit,
    onAction: (LanguageFilterAction) -> Unit) {
    val list = rememberLazyListState()
    val content = @Composable {
        LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = padding) {
            browseOptions(state, onRepositories, onAction)

            if (state.groups.isNotEmpty()) {
                item { PreferenceGroupHeader(stringResource(R.string.explore_languages_description)) }
            }

            state.groups.forEach { languageGroup(it, onAction) }
        }
    }

    if (state.sources) {
        VerticalFastScroller(list, Modifier.fillMaxSize(), topContentPadding = padding.calculateTopPadding(), content)
    } else {
        content()
    }
}

private fun LazyListScope.browseOptions(state: LanguageFilterUiState, onRepositories: () -> Unit,
    onAction: (LanguageFilterAction) -> Unit) {
    if (state.sources) {
        item {
            SwitchPreferenceWidget(TogglePreference(stringResource(R.string.explore_hide_library_label),
                state.hideInLibraryItems, PreferenceOptions(stringResource(R.string.explore_hide_library_summary))),
                { onAction(LanguageFilterAction.ToggleHideInLibrary) })
        }

        item {
            TextPreferenceWidget(stringResource(R.string.explore_repositories_title), options = PreferenceOptions(
                pluralStringResource(R.plurals.explore_repositories_count, state.repositories, state.repositories)),
                onPreferenceClick = onRepositories)
        }
    }

    item { PreferenceGroupHeader(stringResource(R.string.explore_content_header)) }

    items(ContentRating.entries, key = { "rating-$it" }) { rating ->
        val label = when (rating) {
            ContentRating.SAFE -> R.string.explore_safe_label
            ContentRating.MIXED -> R.string.explore_mixed_label
            ContentRating.ADULT -> R.string.explore_adult_label
        }

        CheckboxPreferenceWidget(stringResource(label), rating !in state.hiddenRatings,
            onCheckedChange = { onAction(LanguageFilterAction.ToggleRating(rating)) })
    }

    item { InfoWidget(stringResource(R.string.explore_content_summary)) }
}

private fun LazyListScope.languageGroup(group: LanguageGroup, onAction: (LanguageFilterAction) -> Unit) {
    item(key = group.language, contentType = "language") {
        SwitchPreferenceWidget(TogglePreference(sourceLanguageName(group.language), group.enabled, PreferenceOptions()),
            { onAction(LanguageFilterAction.ToggleLanguage(group.language)) }, Modifier.animateItem())
    }

    items(group.sources, key = { "source-${it.source.id}" }, contentType = { "source" }) { row ->
        val source = row.source

        NrCheckRow(NrChoiceRow(source.name, leading = { SourceIcon(source.name, source.icon) }),
            ToggleableState(row.shown), { onAction(LanguageFilterAction.ToggleSource(source.id)) },
            Modifier.animateItem())
    }
}
