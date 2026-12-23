package com.novelrealm.mobile.core.data.library.favorite

import com.novelrealm.mobile.core.data.category.Category
import com.novelrealm.mobile.core.data.novel.DuplicateNovel
import com.novelrealm.mobile.core.data.novel.asNovelCover
import com.novelrealm.mobile.core.data.novel.fetchable
import com.novelrealm.mobile.core.data.sourcedb.StoredSource
import com.novelrealm.mobile.core.preference.checkbox.CheckboxChoice
import com.novelrealm.mobile.core.ui.category.CategoryOption
import com.novelrealm.mobile.core.ui.category.DuplicateNovelCard
import com.novelrealm.mobile.core.ui.category.DuplicateSource

/**
 * The duplicate as the sheet that warns of it shows it, under the cover the library draws and the name of its
 * [source]: the key of a source known by it alone, or the number of one the phone never stored.
 */
fun DuplicateNovel.toCard(source: StoredSource?): DuplicateNovelCard {
    val sourceName = source?.name?.ifBlank { source.key } ?: novel.source.toString()

    return DuplicateNovelCard(novel.id, novel.title, novel.asNovelCover().fetchable(), novel.author, novel.artist,
        novel.status, chapterCount, DuplicateSource(sourceName, installed = source?.installed == true))
}

/** The choice of a category as the dialog of the categories shows it. */
fun CheckboxChoice<Category>.toOption(): CheckboxChoice<CategoryOption> {
    val option = CategoryOption(value.id, value.name)

    return when (this) {
        is CheckboxChoice.State.Checked -> CheckboxChoice.State.Checked(option)
        is CheckboxChoice.State.None -> CheckboxChoice.State.None(option)
        is CheckboxChoice.TriState.Include -> CheckboxChoice.TriState.Include(option)
        is CheckboxChoice.TriState.Exclude -> CheckboxChoice.TriState.Exclude(option)
        is CheckboxChoice.TriState.None -> CheckboxChoice.TriState.None(option)
    }
}
