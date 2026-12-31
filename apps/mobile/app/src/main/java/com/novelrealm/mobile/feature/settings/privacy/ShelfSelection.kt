package com.novelrealm.mobile.feature.settings.privacy

internal class ShelfSelection(original: List<Long>, shelves: List<ShareableShelf>, draft: LongArray?) {
    private val shared = original.toSet()
    private val visible = shelves.map { it.id }.toSet()
    val ids = (shared - visible) + (draft?.toSet() ?: shared).intersect(visible)

    fun canApply(enabling: Boolean): Boolean = ids.isNotEmpty() && (enabling || ids != shared)
}
