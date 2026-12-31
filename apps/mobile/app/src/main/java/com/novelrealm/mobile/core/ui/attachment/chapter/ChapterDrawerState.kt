package com.novelrealm.mobile.core.ui.attachment.chapter

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.novelrealm.mobile.core.designsystem.choice.foldSearchText
import com.novelrealm.mobile.core.preference.chapter.ChapterFlagChange
import com.novelrealm.mobile.core.preference.chapter.ChapterSettings
import com.novelrealm.mobile.core.ui.attachment.drawer.LocalSearch
import com.novelrealm.mobile.core.ui.attachment.drawer.SelectedChapter
import com.novelrealm.mobile.core.ui.attachment.drawer.rememberDrawer
import com.novelrealm.mobile.core.ui.novel.attachmentChapterLine
import com.novelrealm.mobile.core.ui.novel.formatChapterNumber
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow

private const val BEFORE_CURRENT = 3

internal class ChapterOption(val chapter: SelectedChapter, val read: Boolean) {
    val number = chapter.number?.let(::formatChapterNumber)
    val title = chapter.name.foldSearchText()
    val label = attachmentChapterLine(chapter.name, chapter.number)
}

internal class ChapterIndex(val reading: Long?, val ordered: (ChapterSettings) -> List<ChapterOption>) {
    private var applied: ChapterSettings? = null
    private var chapters = emptyList<ChapterOption>()

    @Synchronized
    fun find(settings: ChapterSettings, query: String): ChapterMatches {
        if (applied != settings) {
            chapters = ordered(settings)
            applied = settings
        }

        return ChapterMatches(chapters, query.trim().foldSearchText(), reading)
    }
}

/** Keep the sorted snapshot. Index exact numbers first, then prefixes, then matches anywhere. */
internal class ChapterMatches(private val chapters: List<ChapterOption>, val term: String, val reading: Long?) {
    private val positions = if (term.isEmpty()) null else IntArray(chapters.size)
    val size: Int = positions?.let(::match) ?: chapters.size

    operator fun get(index: Int): ChapterOption = chapters[positions?.get(index) ?: index]

    val opening = if (term.isNotEmpty() || reading == null) 0 else
        (chapters.indexOfFirst { it.chapter.chapterId == reading } - BEFORE_CURRENT).coerceAtLeast(0)

    private fun match(found: IntArray): Int {
        val number = term.replace(',', '.')
        var count = 0

        chapters.forEachIndexed { index, row ->
            if (row.number == number) found[count++] = index
        }

        chapters.forEachIndexed { index, row ->
            if (row.number != number && row.number?.startsWith(number) == true) found[count++] = index
        }

        chapters.forEachIndexed { index, row ->
            if (row.number?.startsWith(number) != true && (row.number?.contains(number) == true || term in row.title)) {
                found[count++] = index
            }
        }

        return count
    }
}

private val defaultOrder = ChapterSettings(ChapterSettings.CHAPTER_SORTING_NUMBER)

internal class ChapterDrawerChoices {
    private val choices = mutableMapOf<Long, ChapterSettings>()

    fun forNovel(id: Long) = ChapterDrawerOptions(choices[id] ?: defaultOrder) { choices[id] = it }
}

internal class ChapterDrawerOptions(val initial: ChapterSettings = defaultOrder,
    val save: (ChapterSettings) -> Unit = {})

@Stable
internal class ChapterDrawerState(scope: CoroutineScope, worker: CoroutineDispatcher = Dispatchers.Default,
    load: Flow<ChapterIndex>, private val choices: ChapterDrawerOptions = ChapterDrawerOptions()) {
    var settings by mutableStateOf(choices.initial)
        private set
    val search = LocalSearch(scope, worker, load) { index, text -> index.find(settings, text) }

    fun change(change: ChapterFlagChange) {
        settings = ChapterSettings(settings.changed(change))
        choices.save(settings)
        search.update(search.query)
    }
}

@Composable
internal fun rememberChapterDrawerState(load: Flow<ChapterIndex>, choices: ChapterDrawerOptions) =
    rememberDrawer { ChapterDrawerState(it, load = load, choices = choices) }
