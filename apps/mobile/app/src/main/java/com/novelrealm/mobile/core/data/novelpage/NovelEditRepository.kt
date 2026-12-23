package com.novelrealm.mobile.core.data.novelpage

import com.novelrealm.mobile.core.data.category.Category
import com.novelrealm.mobile.core.data.library.favorite.ToggleFavorite
import com.novelrealm.mobile.core.data.novel.Novel
import com.novelrealm.mobile.core.data.novel.NovelRepository
import com.novelrealm.mobile.core.data.novel.NovelUpdate
import com.novelrealm.mobile.core.preference.checkbox.CheckboxChoice
import com.novelrealm.mobile.core.preference.checkbox.mapAsCheckboxChoice
import kotlin.time.Clock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * The member's writes on a novel from its screen, each one local transaction that the screen sees through its flows:
 * the heart, the categories, the notes and the fetch interval. The time the screen closed is written on [scope], which
 * outlives the screen.
 */
class NovelEditRepository internal constructor(
    private val interactors: NovelInteractors,
    private val novels: NovelRepository,
    private val scope: CoroutineScope,
    private val clock: Clock = Clock.System,
) {

    /** Removes a confirmed favorite or adds a novel after the duplicate and category checks. */
    suspend fun toggleFavorite(novel: Novel, checkDuplicate: Boolean = true): ToggleFavorite.Result =
        interactors.toggleFavorite.await(novel, checkDuplicate)

    /** Whether the heart of [novel], out of the library, asks before adding it, so that the screen can tell ahead. */
    suspend fun addingAsks(novel: Novel): Boolean = interactors.toggleFavorite.asks(novel)

    /** Adds [novel] to the library in [categoryIds], the default category when there are none. */
    suspend fun addToLibrary(novel: Novel, categoryIds: List<Long>) {
        val categories = interactors.getCategories.await().filter { it.id in categoryIds }

        interactors.toggleFavorite.add(novel, categories)
    }

    /** The categories of the library, those holding [novelId] checked, for Mihon's category dialog. */
    suspend fun categoryChoices(novelId: Long): List<CheckboxChoice<Category>> {
        val holding = interactors.getCategories.await(novelId).mapTo(HashSet()) { it.id }

        return interactors.getCategories.await().filterNot(Category::isSystemCategory)
            .mapAsCheckboxChoice { it.id in holding }
    }

    suspend fun setCategories(novelId: Long, categoryIds: List<Long>) =
        interactors.setNovelCategories.await(novelId, categoryIds)

    suspend fun setNotes(novelId: Long, notes: String) = interactors.updateNovelNotes(novelId, notes)

    /** Writes [notes] on the app's scope, as Mihon does, so the last edit is kept when its screen closes. */
    fun keepNotes(novelId: Long, notes: String) {
        scope.launch { setNotes(novelId, notes) }
    }

    /** Mihon's custom interval, stored negative; 0 goes back to the interval estimated from the chapters. */
    suspend fun setFetchInterval(novel: Novel, days: Int) =
        interactors.updateNovel.awaitUpdateFetchInterval(novel.copy(fetchInterval = -days))

    /** Writes when the member last left the novel's screen, for the recent novels of the migration and the search. */
    fun markClosed(novelId: Long) {
        scope.launch { novels.update(NovelUpdate(novelId) { lastOpenedAt = clock.now() }) }
    }
}
