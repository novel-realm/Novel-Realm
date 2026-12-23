// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, app/src/main/java/mihon/feature/migration/list/
// MigrationListScreenContent.kt (MigrationListItem, MigrationListItemResult, MigrationListItemAction).
// Modified for Novel Realm: the covers and the badge of the Nr* kit; the reason a move failed shows under its row.
package com.novelrealm.mobile.feature.explore.migrationlist

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.novel.NovelCover as NovelCoverData
import com.novelrealm.mobile.core.data.novel.asNovelCover
import com.novelrealm.mobile.core.data.novel.fetchable
import com.novelrealm.mobile.core.designsystem.badge.Badge
import com.novelrealm.mobile.core.designsystem.badge.BadgeGroup
import com.novelrealm.mobile.core.designsystem.button.NrIconButton
import com.novelrealm.mobile.core.designsystem.button.NrIconButtonSpec
import com.novelrealm.mobile.core.designsystem.icon.NrIcon
import com.novelrealm.mobile.core.designsystem.icon.NrIconSpec
import com.novelrealm.mobile.core.designsystem.menu.NrMenu
import com.novelrealm.mobile.core.designsystem.menu.NrMenuItemSpec
import com.novelrealm.mobile.core.designsystem.menu.NrMenuSpec
import com.novelrealm.mobile.core.designsystem.placeholder.NrProgress
import com.novelrealm.mobile.core.designsystem.spacing.NrNovelGeometry
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.spacing.padding
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextOptions
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.designsystem.text.resolve
import com.novelrealm.mobile.core.ui.novel.COVER_RATIO_BOOK
import com.novelrealm.mobile.core.ui.novel.NovelCover
import com.novelrealm.mobile.core.ui.novel.formatChapterNumber

private const val SIDE_WEIGHT = 0.2f

/** A novel on either side of a row: its cover, title and count of chapters, its source and its latest number. */
internal data class MigrationSide(val title: String, val cover: NovelCoverData?, val chapterCount: Long,
    val source: String, val latestNumber: Float?)

/** What a row of the list does. */
internal data class MigrationRowActions(
    val openCurrent: () -> Unit,
    val openMatch: () -> Unit,
    val searchManually: () -> Unit,
    val onAction: (MigrationListAction) -> Unit,
)

/** Mihon's row of the list: the novel, an arrow, the match, and what may be done with it. */
@Composable
internal fun MigrationRow(item: MigratingNovel, actions: MigrationRowActions, modifier: Modifier = Modifier) {
    Column(modifier) {
        Row(Modifier.fillMaxWidth().padding(start = MaterialTheme.padding.medium, end = MaterialTheme.padding.small)
            .height(IntrinsicSize.Min), horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically) {
            MigrationSideItem(MigrationSide(item.novel.title, item.cover, item.chapterCount, item.sourceName,
                item.latestNumber), actions.openCurrent, Modifier.weight(1f).align(Alignment.Top).fillMaxHeight())

            NrIcon(NrIconSpec(Icons.AutoMirrored.Rounded.ArrowForward, null), Modifier.weight(SIDE_WEIGHT))

            MigrationResult(item.result, actions.openMatch, Modifier.weight(1f).align(Alignment.Top).fillMaxHeight())

            MigrationRowMenu(item, actions, Modifier.weight(SIDE_WEIGHT))
        }

        item.error?.let { error ->
            NrText(NrTextRole.Detail, error.resolve(), Modifier.padding(horizontal = MaterialTheme.padding.medium),
                NrTextOptions(color = MaterialTheme.colorScheme.error))
        }
    }
}

@Composable
private fun MigrationSideItem(side: MigrationSide, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.widthIn(max = NrNovelGeometry.comparisonCover).fillMaxWidth().clickable(onClick = onClick)
        .padding(NrSpace.xs)) {
        Box(Modifier.fillMaxWidth()) {
            NovelCover(side.cover, side.title, Modifier.fillMaxWidth())
            BadgeGroup(Modifier.padding(NrSpace.xs)) { Badge("${side.chapterCount}") }
        }

        Column(Modifier.padding(NrSpace.xs), verticalArrangement = Arrangement.spacedBy(NrSpace.hair)) {
            NrText(NrTextRole.Meta, side.title,
                options = NrTextOptions(maxLines = 2, overflow = TextOverflow.Ellipsis))
            NrText(NrTextRole.Item, side.source,
                options = NrTextOptions(maxLines = 1, overflow = TextOverflow.Ellipsis))

            val latest = side.latestNumber?.let(::formatChapterNumber)
                ?: stringResource(R.string.migration_unknown_latest_label)

            NrText(NrTextRole.Secondary, stringResource(R.string.migration_latest_label, latest),
                options = NrTextOptions(maxLines = 1, overflow = TextOverflow.Ellipsis))
        }
    }
}

@Composable
private fun MigrationResult(result: MatchResult, openMatch: () -> Unit, modifier: Modifier = Modifier) {
    Box(modifier.height(IntrinsicSize.Min)) {
        when (result) {
            MatchResult.Searching -> Box(Modifier.widthIn(max = NrNovelGeometry.comparisonCover).fillMaxSize()
                .aspectRatio(COVER_RATIO_BOOK), contentAlignment = Alignment.Center) {
                NrProgress()
            }
            MatchResult.NotFound -> Column(Modifier.widthIn(max = NrNovelGeometry.comparisonCover).fillMaxSize()
                .padding(NrSpace.xs)) {
                NovelCover(null, null, Modifier.fillMaxWidth())
                NrText(NrTextRole.Item, stringResource(R.string.migration_no_match_label),
                    Modifier.padding(MaterialTheme.padding.extraSmall))
            }
            is MatchResult.Found -> {
                val candidate = result.candidate

                MigrationSideItem(MigrationSide(candidate.novel.title, candidate.novel.asNovelCover().fetchable(),
                    candidate.chapterCount, candidate.sourceName, candidate.latestNumber?.toFloat()), openMatch,
                    Modifier.fillMaxSize())
            }
        }
    }
}

@Composable
private fun MigrationRowMenu(item: MigratingNovel, actions: MigrationRowActions, modifier: Modifier = Modifier) {
    var open by rememberSaveable { mutableStateOf(false) }
    val act: (() -> Unit) -> () -> Unit = { action ->
        {
            open = false
            action()
        }
    }

    val send = { action: MigrationListAction -> act { actions.onAction(action) } }

    Box(modifier) {
        if (item.result == MatchResult.Searching) {
            NrIconButton(NrIconButtonSpec(stringResource(R.string.migration_skip_label), Icons.Rounded.Close),
                { actions.onAction(MigrationListAction.Skip(item.id)) })

            return@Box
        }

        val found = item.result is MatchResult.Found
        val entries = listOfNotNull(
            NrMenuItemSpec(stringResource(R.string.migration_search_manually_label), act(actions.searchManually)),
            NrMenuItemSpec(stringResource(R.string.migration_skip_label), send(MigrationListAction.Skip(item.id))),
            NrMenuItemSpec(stringResource(R.string.migration_migrate_now_label),
                send(MigrationListAction.MigrateNow(item.id, copy = false))).takeIf { found },
            NrMenuItemSpec(stringResource(R.string.migration_copy_now_label),
                send(MigrationListAction.MigrateNow(item.id, copy = true))).takeIf { found },
        )

        NrMenu(NrMenuSpec(open, entries), { open = false }) {
            NrIconButton(NrIconButtonSpec(stringResource(R.string.common_more_options_description),
                Icons.Rounded.MoreVert), { open = true })
        }
    }
}
