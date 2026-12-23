// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, app/src/main/java/eu/kanade/presentation/history/components/HistoryItem.kt.
// Modified for Novel Realm: manga renamed novel; drawn with the design kit and the row of main's HistoryList; the
// taps reported as one HistoryRowTap.
package com.novelrealm.mobile.feature.history.rows

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.history.HistoryWithRelations
import com.novelrealm.mobile.core.data.novel.fetchable
import com.novelrealm.mobile.core.designsystem.button.NrIconButton
import com.novelrealm.mobile.core.designsystem.button.NrIconButtonSpec
import com.novelrealm.mobile.core.designsystem.shape.NrShape
import com.novelrealm.mobile.core.designsystem.spacing.NrNovelGeometry
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.spacing.padding
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextOptions
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.ui.novel.COVER_RATIO_BOOK
import com.novelrealm.mobile.core.ui.novel.CoverFrame
import com.novelrealm.mobile.core.ui.novel.NovelCover
import com.novelrealm.mobile.core.ui.novel.formatChapterNumber

/**
 * A reading as Mihon's HistoryItem: the cover, which opens the novel, the title and the chapter with the time it was
 * read, a heart while the novel is not in the library, and the removal. A tap on the row resumes the novel.
 */
@Composable
internal fun HistoryItem(history: HistoryWithRelations, readAt: String, onTap: (HistoryRowTap) -> Unit,
    modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().clickable(onClickLabel = stringResource(R.string.history_resume_description)) {
        onTap(HistoryRowTap.Resume(history))
    }.height(NrNovelGeometry.historyRow).padding(horizontal = MaterialTheme.padding.medium,
        vertical = MaterialTheme.padding.small), verticalAlignment = Alignment.CenterVertically) {
        val frame = CoverFrame(COVER_RATIO_BOOK, NrShape.tiny, fallbackTitle = history.title,
            artworkKey = history.novelId.toString())

        NovelCover(history.coverData.fetchable(), stringResource(R.string.history_cover_description, history.title),
            Modifier.fillMaxHeight().clip(NrShape.tiny).clickable(role = Role.Button,
                onClickLabel = stringResource(R.string.common_open_novel)) {
                onTap(HistoryRowTap.Cover(history.novelId))
            }, frame)

        Column(Modifier.weight(1f).padding(start = MaterialTheme.padding.medium, end = MaterialTheme.padding.small)) {
            val style = MaterialTheme.typography.bodyMedium

            NrText(NrTextRole.Inherit, history.title,
                options = NrTextOptions(fontWeight = FontWeight.SemiBold, maxLines = 2,
                    overflow = TextOverflow.Ellipsis, style = style))
            NrText(NrTextRole.Inherit, historySubtitle(history.chapterNumber, readAt),
                Modifier.padding(top = NrSpace.xs), NrTextOptions(style = style))
        }

        if (!history.coverData.isNovelFavorite) {
            NrIconButton(NrIconButtonSpec(stringResource(R.string.history_add_to_library_description),
                Icons.Rounded.FavoriteBorder), { onTap(HistoryRowTap.Favorite(history.novelId)) })
        }

        NrIconButton(NrIconButtonSpec(stringResource(R.string.common_delete), Icons.Rounded.DeleteOutline),
            { onTap(HistoryRowTap.Delete(history)) })
    }
}

/** Mihon's « Ch. 12 - 14:05 », or the time alone for a chapter of no number. */
@Composable
private fun historySubtitle(chapterNumber: Double, readAt: String): String {
    if (chapterNumber < 0) return readAt

    val chapter = stringResource(R.string.common_chapter_number_short, formatChapterNumber(chapterNumber))

    return stringResource(R.string.history_chapter_time_subtitle, chapter, readAt)
}
