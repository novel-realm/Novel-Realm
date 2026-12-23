package com.novelrealm.mobile.feature.socialfeed.composertools

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.novelrealm.mobile.core.data.communitypick.PickChapter
import com.novelrealm.mobile.core.designsystem.icon.NrIcon
import com.novelrealm.mobile.core.designsystem.icon.NrIconSpec
import com.novelrealm.mobile.core.designsystem.placeholder.NrSkeleton
import com.novelrealm.mobile.core.designsystem.placeholder.NrSkeletonPattern
import com.novelrealm.mobile.core.designsystem.row.NrListRow
import com.novelrealm.mobile.core.designsystem.row.NrRowSpec
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.text.resolve
import com.novelrealm.mobile.core.ui.novel.chapterLine

/**
 * The content of the chapter sheet: « Roman entier » first, then every chapter, the list opened on the chapter named
 * now, which a check marks. A tap names it and closes the sheet.
 */
@Composable
fun ChapterPicker(choices: ChapterChoices, pick: (PickChapter?) -> Unit, modifier: Modifier = Modifier) {
    val chapters = choices.chapters

    if (chapters == null) {
        NrSkeleton(NrSkeletonPattern.Row, modifier)

        return
    }

    val list = rememberLazyListState(openingIndex(chapters, choices.current))

    LazyColumn(modifier.fillMaxWidth(), list) {
        item(key = WHOLE) {
            NrListRow(NrRowSpec(stringResource(com.novelrealm.mobile.R.string.feed_whole_novel_label),
                onClick = { pick(null) }),
                trailing = { Picked(choices.current == null) })
        }

        items(chapters, key = { it.chapterId }) { chapter ->
            val line = chapterLine(chapter.name, chapter.number, short = true)

            NrListRow(NrRowSpec(line.resolve(), onClick = { pick(chapter) }),
                trailing = { Picked(chapter.chapterId == choices.current) })
        }
    }
}

/** The chapters of the novel named, null while they load, and the chapter named now, null for the whole novel. */
data class ChapterChoices(val chapters: List<PickChapter>?, val current: Long?)

@Composable
private fun Picked(picked: Boolean) {
    if (picked) {
        NrIcon(
            NrIconSpec(Icons.Outlined.Check, stringResource(com.novelrealm.mobile.R.string.common_selected_state)),
            Modifier.size(NrSize.iconAction), tint = MaterialTheme.colorScheme.primary)
    }
}

/** The list opens with the chapter named now a few rows down, « Roman entier » being the first row. */
internal fun openingIndex(chapters: List<PickChapter>, current: Long?): Int {
    val index = chapters.indexOfFirst { it.chapterId == current }

    return if (index < 0) 0 else (index + 1 - ROWS_ABOVE).coerceAtLeast(0)
}

private const val WHOLE = "whole"
private const val ROWS_ABOVE = 2
