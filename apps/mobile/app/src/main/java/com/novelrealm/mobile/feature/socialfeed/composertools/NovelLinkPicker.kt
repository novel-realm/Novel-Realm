package com.novelrealm.mobile.feature.socialfeed.composertools

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.TextFieldValue
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.communitypick.PickChapter
import com.novelrealm.mobile.core.data.communitypick.PickNovel
import com.novelrealm.mobile.core.designsystem.field.NrSearchEvents
import com.novelrealm.mobile.core.designsystem.field.NrSearchField
import com.novelrealm.mobile.core.designsystem.field.NrSearchOptions
import com.novelrealm.mobile.core.designsystem.placeholder.NrSkeleton
import com.novelrealm.mobile.core.designsystem.placeholder.NrSkeletonPattern
import com.novelrealm.mobile.core.designsystem.row.ListGroupHeader
import com.novelrealm.mobile.core.designsystem.row.NrListRow
import com.novelrealm.mobile.core.designsystem.row.NrRowSpec
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextOptions
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.designsystem.text.resolve
import com.novelrealm.mobile.core.ui.date.parseInstant
import com.novelrealm.mobile.core.ui.date.relativeTimeLabel
import com.novelrealm.mobile.core.ui.date.rememberDatePatterns
import com.novelrealm.mobile.core.ui.novel.chapterReference
import java.time.Clock
import java.time.format.DateTimeFormatter

/**
 * What « Lier un roman » lists, from the phone: the novels read last, null while they load, or the novels [found] once
 * the member searches, and the library for a member who read nothing yet.
 */
data class NovelLinkChoices(val recent: List<PickNovel>?, val found: List<PickNovel>?)

/** What the sheet does: search as the member types, link a novel read lately or one found. */
data class NovelLinkEvents(
    val search: (String) -> Unit,
    val pickNovel: (PickNovel) -> Unit,
)

/**
 * The content of « Lier un roman »: a pill search, then « Lus récemment », each novel at the chapter read last and
 * when, and the line that says what a tap links.
 */
@Composable
fun NovelLinkPicker(choices: NovelLinkChoices, events: NovelLinkEvents, modifier: Modifier = Modifier) {
    var query by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue()) }

    Column(modifier) {
        NrSearchField(query, NrSearchEvents(stringResource(R.string.feed_search_novel_hint), {
            query = it
            events.search(it.text)
        }), Modifier.padding(horizontal = NrSpace.lg), NrSearchOptions(pill = true))

        NovelLinkList(choices, events)
    }
}

@Composable
private fun NovelLinkList(choices: NovelLinkChoices, events: NovelLinkEvents) {
    val found = choices.found
    val recent = choices.recent

    LazyColumn(Modifier.fillMaxWidth().padding(top = NrSpace.sm)) {
        when {
            found != null -> items(found, key = { it.novelId }) { novel ->
                NrListRow(NrRowSpec(novel.title, foundLine(novel)?.resolve(),
                    onClick = { events.pickNovel(novel) },
                    clickLabel = stringResource(R.string.feed_link_novel_description)),
                    leading = { BookThumb(novel.cover) })
            }

            recent == null -> item { NrSkeleton(NrSkeletonPattern.Row) }
            else -> {
                item { ListGroupHeader(stringResource(R.string.feed_recently_read_header)) }
                items(recent, key = { it.novelId }) { read ->
                    val line = recentLine(read, readLabel(read.readAt.toString(), rememberDatePatterns().day))

                    NrListRow(NrRowSpec(read.title, line.resolve(),
                        onClick = { events.pickNovel(read) },
                        clickLabel = stringResource(R.string.feed_link_novel_description)),
                        leading = { BookThumb(read.cover) })
                }
            }
        }

        item {
            NrText(NrTextRole.Detail, stringResource(R.string.feed_link_novel_hint),
                Modifier.padding(horizontal = NrSpace.lg, vertical = NrSpace.sm),
                NrTextOptions(color = MaterialTheme.colorScheme.onSurfaceVariant))
        }
    }
}

/** « Ch. 12 · lu hier », or « Prologue · lu hier » for a chapter without a number. */
internal fun recentLine(novel: PickNovel, read: UiText): UiText = novel.lastRead?.let {
    UiText.Resource(R.string.feed_book_chapter_title, listOf(it.reference(), read))
} ?: read

private fun PickChapter.reference(): UiText = chapterReference(name, number)

/** « Ch. 12 · Auteur » or « Prologue · Auteur » for a novel the member read, the author alone otherwise. */
internal fun foundLine(novel: PickNovel): UiText? {
    val chapter = novel.lastRead?.reference()
    val author = novel.author?.takeIf { it.isNotBlank() }

    return when {
        chapter != null && author != null -> UiText.Resource(R.string.feed_book_chapter_title, listOf(chapter, author))
        author != null -> UiText.Raw(author)
        else -> chapter
    }
}

/** « lu il y a 2 h » today, « lu hier », then « lu le 2 déc. ». */
internal fun readLabel(iso: String, dateFormat: DateTimeFormatter, clock: Clock = Clock.systemDefaultZone()): UiText {
    val day = parseInstant(iso)?.atZone(clock.zone)?.toLocalDate() ?: return UiText.Resource(R.string.ui_read_label)
    val today = clock.instant().atZone(clock.zone).toLocalDate()

    return when {
        !day.isBefore(today) -> UiText.Resource(R.string.ui_read_relative_label, listOf(relativeTimeLabel(iso, clock)))
        day == today.minusDays(1) -> UiText.Resource(R.string.ui_read_yesterday_label)
        else -> UiText.Resource(R.string.ui_read_date_label, listOf(day.format(dateFormat)))
    }
}
