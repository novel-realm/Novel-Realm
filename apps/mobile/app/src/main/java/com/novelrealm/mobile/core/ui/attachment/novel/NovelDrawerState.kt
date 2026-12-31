package com.novelrealm.mobile.core.ui.attachment.novel

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import com.novelrealm.mobile.core.designsystem.choice.foldSearchText
import com.novelrealm.mobile.core.preference.library.titleCollator
import com.novelrealm.mobile.core.ui.attachment.drawer.LocalSearch
import com.novelrealm.mobile.core.ui.attachment.drawer.SelectedNovel
import com.novelrealm.mobile.core.ui.attachment.drawer.rememberDrawer
import kotlin.time.Instant
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flow

private const val RECENT_COUNT = 5

internal class NovelOption(val book: SelectedNovel, val artwork: Any?,
    val favorite: Boolean, val readAt: Instant?) {
    val terms = (book.title + " " + book.author.orEmpty()).foldSearchText(ignorePunctuation = true)
}

internal class NovelGroups(val recent: List<NovelOption>, val library: List<NovelOption>, val searching: Boolean)

internal class NovelIndex(books: List<NovelOption>) {
    private val recent = books.filter { it.readAt != null }.sortedByDescending { it.readAt }.take(RECENT_COUNT)
    private val others = (books - recent.toSet()).sortedWith(compareBy(titleCollator()) { it.book.title })
    private val groups = NovelGroups(recent, others.filter { it.favorite }, searching = false)

    fun find(query: String): NovelGroups {
        val term = query.trim().foldSearchText(ignorePunctuation = true)

        if (term.isEmpty()) return groups

        val matches = (recent.asSequence() + others.asSequence()).filter { term in it.terms }

        return NovelGroups(emptyList(), matches.toList(), searching = true)
    }
}

@Stable
internal class NovelDrawerState(scope: CoroutineScope, worker: CoroutineDispatcher = Dispatchers.Default,
    load: suspend () -> List<NovelOption>) {
    val search = LocalSearch(scope, worker, flow { emit(NovelIndex(load())) }, NovelIndex::find)
}

@Composable
internal fun rememberNovelDrawerState(load: suspend () -> List<NovelOption>) =
    rememberDrawer { NovelDrawerState(it, load = load) }
