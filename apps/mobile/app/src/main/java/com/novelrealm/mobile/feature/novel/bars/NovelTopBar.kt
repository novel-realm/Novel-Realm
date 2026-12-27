// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, the actions of app/src/main/java/eu/kanade/presentation/manga/components/
// MangaToolbar.kt.
// Modified for Novel Realm: the bar of the novel page of main, NovelTopBar, on the phone's novel, with its download
// menu, hidden while the novel's source is missing.
package com.novelrealm.mobile.feature.novel.bars

import android.content.Intent
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.novel.Novel
import com.novelrealm.mobile.core.designsystem.appbar.NrCoverBar
import com.novelrealm.mobile.core.designsystem.appbar.SelectionAppBar
import com.novelrealm.mobile.core.designsystem.appbar.SelectionScopeActions
import com.novelrealm.mobile.core.designsystem.button.NrIconButton
import com.novelrealm.mobile.core.designsystem.button.NrIconButtonSpec
import com.novelrealm.mobile.core.designsystem.menu.NrMenuButton
import com.novelrealm.mobile.core.designsystem.menu.NrMenuItemSpec
import com.novelrealm.mobile.core.ui.download.DownloadAmount

/** What the bar of a novel's page does; [webUrl] is the page the share sends, when the source tells it. */
internal class NovelBarActions(
    val onBack: () -> Unit,
    val onFilter: () -> Unit,
    val onRefresh: () -> Unit,
    val onEditCategories: () -> Unit,
    val onMigrate: () -> Unit,
    val onEditNotes: () -> Unit,
)

/**
 * What the bar shows: the novel, its page's address, whether its filters hide chapters, how many are selected, and
 * whether its chapters can be [downloadable], which they cannot while its source is missing, as Mihon's stub source.
 */
internal class NovelBarFacts(
    val novel: Novel,
    val webUrl: String?,
    val filtered: Boolean,
    val selected: Int,
    val list: LazyListState?,
    val downloadable: Boolean = true,
)

/** What the selection bar does to the selection. */
internal class SelectionBarActions(val onClear: () -> Unit, val onSelectAll: () -> Unit, val onInvert: () -> Unit)

/**
 * Mihon's one bar: the selection's while chapters are selected, the novel's with its downloads, its filter and its
 * overflow otherwise. [onDownload] receives a choice of the download menu and the number typed for the custom one.
 */
@Composable
internal fun NovelTopBar(facts: NovelBarFacts, actions: NovelBarActions, selection: SelectionBarActions,
    onDownload: (DownloadAmount, Int) -> Unit) {
    if (facts.selected > 0) {
        SelectionAppBar(facts.selected, selection.onClear) {
            SelectionScopeActions(selection.onSelectAll, onInvert = selection.onInvert)
        }

        return
    }

    NrCoverBar(facts.novel.title, facts.list, actions.onBack) {
        if (facts.downloadable) DownloadMenu(onRequest = onDownload)

        NrIconButton(NrIconButtonSpec(stringResource(R.string.common_filter_label), Icons.Outlined.FilterList,
            highlighted = facts.filtered), actions.onFilter)
        NovelOverflow(facts, actions)
    }
}

@Composable
private fun NovelOverflow(facts: NovelBarFacts, actions: NovelBarActions) {
    val context = LocalContext.current
    val items = listOfNotNull(
        NrMenuItemSpec(stringResource(R.string.novel_refresh_label), actions.onRefresh),
        NrMenuItemSpec(stringResource(R.string.novel_manage_shelves_label), actions.onEditCategories)
            .takeIf { facts.novel.favorite },
        NrMenuItemSpec(stringResource(R.string.migration_migrate_label), actions.onMigrate)
            .takeIf { facts.novel.favorite },
        facts.webUrl?.let { url ->
            NrMenuItemSpec(stringResource(R.string.common_share), { context.share(facts.novel.title, url) })
        },
        NrMenuItemSpec(stringResource(R.string.novel_edit_notes_label), actions.onEditNotes),
    )

    NrMenuButton(items)
}

/** Mihon's share of a manga: its page on the site, through the system's sheet. */
private fun android.content.Context.share(title: String, url: String) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_SUBJECT, title)
        .putExtra(Intent.EXTRA_TEXT, url)

    startActivity(Intent.createChooser(send, null))
}
