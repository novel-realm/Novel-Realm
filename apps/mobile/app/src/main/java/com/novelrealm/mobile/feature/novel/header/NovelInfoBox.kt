// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, MangaInfoBox of app/src/main/java/eu/kanade/presentation/manga/components/
// MangaInfoHeader.kt.
// Modified for Novel Realm: the header of the novel page of main, NovelHeader, retyped to the phone's novel row, whose
// cover the image loader fetches as Mihon's, its custom cover first.
@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.novelrealm.mobile.feature.novel.header

import android.content.ClipData
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.AttachMoney
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Done
import androidx.compose.material.icons.outlined.DoneAll
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.toClipEntry
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.novel.Novel
import com.novelrealm.mobile.core.data.novel.asNovelCover
import com.novelrealm.mobile.core.data.novel.fetchable
import com.novelrealm.mobile.core.data.source.novel.SNovel
import com.novelrealm.mobile.core.designsystem.icon.NrIcon
import com.novelrealm.mobile.core.designsystem.icon.NrIconSpec
import com.novelrealm.mobile.core.designsystem.shape.NrShape
import com.novelrealm.mobile.core.designsystem.spacing.NrNovelGeometry
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextOptions
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.ui.novel.CoverFrame
import com.novelrealm.mobile.core.ui.novel.NovelCover
import com.novelrealm.mobile.core.ui.bookcard.BookBackdrop
import com.novelrealm.mobile.core.ui.bookcard.BookSurface
import kotlinx.coroutines.launch

private const val WIDE_COVER_WIDTH = 0.65f
private const val SECONDARY_OPACITY = 0.78f
private const val SOURCE_SEPARATOR = "•"

/**
 * The site of a novel as its header shows it: the source's [name], whether it is a [stub] (Mihon's source that is not
 * installed), and the novel's page there.
 */
@Immutable
data class NovelSiteLine(
    val sourceId: Long,
    val name: String?,
    val stub: Boolean,
    val webUrl: String?,
)

/** What a tap on the header does: open the cover, or search a title or an author. */
internal class NovelInfoActions(val onCoverClick: () -> Unit, val onSearch: (String) -> Unit)

/** Where the header sits: [top] below the bar, and [wide] in the pane of a tablet, its cover above its title. */
internal data class InfoPlacement(val top: Dp, val wide: Boolean)

@Composable
internal fun NovelInfoBox(novel: Novel, site: NovelSiteLine?, placement: InfoPlacement, actions: NovelInfoActions) {
    val top = placement.top
    val wide = placement.wide

    BookBackdrop(novel.asNovelCover().fetchable(), BookSurface.Novel, Modifier.fillMaxWidth()) {
        val inset = Modifier.fillMaxWidth().padding(start = NrSpace.lg, end = NrSpace.lg, top = top + NrSpace.lg)

        if (wide) {
            Column(inset, horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(NrSpace.lg)) {
                HeaderCover(novel, actions.onCoverClick, Modifier.fillMaxWidth(WIDE_COVER_WIDTH))
                NovelIdentity(novel, site, actions.onSearch, centered = true)
            }
        } else {
            Row(inset, horizontalArrangement = Arrangement.spacedBy(NrSpace.lg),
                verticalAlignment = Alignment.CenterVertically) {
                HeaderCover(novel, actions.onCoverClick,
                    Modifier.width(NrNovelGeometry.headerCover).align(Alignment.Top))
                NovelIdentity(novel, site, actions.onSearch)
            }
        }
    }
}

@Composable
private fun HeaderCover(novel: Novel, onClick: () -> Unit, modifier: Modifier = Modifier) {
    NovelCover(novel.asNovelCover().fetchable(), stringResource(R.string.novel_cover_description),
        modifier.clickable(onClick = onClick),
        CoverFrame(shape = NrShape.tiny, fallbackTitle = novel.title, artworkKey = "${novel.id}"))
}

@Composable
private fun NovelIdentity(novel: Novel, site: NovelSiteLine?, search: (String) -> Unit, centered: Boolean = false) {
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val titleLabel = stringResource(R.string.novel_title_label)
    val authorLabel = stringResource(R.string.novel_author_label)
    val author = novel.author?.takeIf { it.isNotBlank() }
    val shownAuthor = author ?: stringResource(R.string.novel_unknown_author_label)
    val copy = { label: String, value: String ->
        scope.launch { clipboard.setClipEntry(ClipData.newPlainText(label, value).toClipEntry()) }
    }

    Column(verticalArrangement = Arrangement.spacedBy(NrSpace.hair),
        horizontalAlignment = if (centered) Alignment.CenterHorizontally else Alignment.Start) {
        NrText(NrTextRole.Title, novel.title, Modifier.combinedClickable(onClick = { search(novel.title) },
                onLongClick = { copy(titleLabel, novel.title) }),
            NrTextOptions(textAlign = if (centered) TextAlign.Center else TextAlign.Start))
        Spacer(Modifier.height(NrSpace.hair))
        HeaderFact(Icons.Outlined.PersonOutline, shownAuthor, Modifier.combinedClickable(enabled = author != null,
            onClick = { author?.let(search) }, onLongClick = { author?.let { copy(authorLabel, it) } }))
        Spacer(Modifier.height(NrSpace.hair))
        StatusLine(novel.status, site)
    }
}

/** Mihon's line of the status and of the source, with a warning before a source that is not installed. */
@Composable
private fun StatusLine(status: Long, site: NovelSiteLine?) {
    val known = SNovel.Status.entries.getOrElse(status.toInt()) { SNovel.Status.UNKNOWN }

    Row(Modifier.alpha(SECONDARY_OPACITY), horizontalArrangement = Arrangement.spacedBy(NrSpace.xs),
        verticalAlignment = Alignment.CenterVertically) {
        NrIcon(NrIconSpec(statusIcon(known), null), Modifier.size(NrSize.iconMeta))
        NrText(NrTextRole.Item, stringResource(statusLabel(known)), options = NrTextOptions(maxLines = 1))

        // Mihon names a stub source it has no row of by its id
        val name = site?.let { it.name ?: it.sourceId.toString() } ?: return@Row

        NrText(NrTextRole.Item, SOURCE_SEPARATOR)

        if (site.stub) {
            NrIcon(NrIconSpec(Icons.Filled.Warning, stringResource(R.string.novel_source_not_installed_description)),
                Modifier.size(NrSize.iconMeta), tint = MaterialTheme.colorScheme.error)
        }

        NrText(NrTextRole.Item, name, options = NrTextOptions(maxLines = 1, overflow = TextOverflow.Ellipsis))
    }
}

@Composable
private fun HeaderFact(icon: ImageVector, label: String, modifier: Modifier = Modifier) {
    Row(modifier.alpha(SECONDARY_OPACITY), horizontalArrangement = Arrangement.spacedBy(NrSpace.xs),
        verticalAlignment = Alignment.CenterVertically) {
        NrIcon(NrIconSpec(icon, null), Modifier.size(NrSize.iconMeta))
        NrText(NrTextRole.Item, label)
    }
}

private fun statusIcon(status: SNovel.Status): ImageVector = when (status) {
    SNovel.Status.ONGOING -> Icons.Outlined.Schedule
    SNovel.Status.COMPLETED -> Icons.Outlined.DoneAll
    SNovel.Status.LICENSED -> Icons.Outlined.AttachMoney
    SNovel.Status.PUBLISHING_FINISHED -> Icons.Outlined.Done
    SNovel.Status.CANCELLED -> Icons.Outlined.Close
    SNovel.Status.ON_HIATUS -> Icons.Outlined.Pause
    SNovel.Status.UNKNOWN -> Icons.Outlined.Block
}

private fun statusLabel(status: SNovel.Status): Int = when (status) {
    SNovel.Status.ONGOING -> R.string.novel_status_ongoing
    SNovel.Status.COMPLETED -> R.string.novel_status_completed
    SNovel.Status.LICENSED -> R.string.novel_status_licensed
    SNovel.Status.PUBLISHING_FINISHED -> R.string.novel_status_publishing_finished
    SNovel.Status.CANCELLED -> R.string.novel_status_cancelled
    SNovel.Status.ON_HIATUS -> R.string.novel_status_on_hiatus
    SNovel.Status.UNKNOWN -> R.string.novel_status_unknown
}
