package com.novelrealm.mobile.feature.settings.privacy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ShelfSelectionTest {
    private val shelves = listOf(ShareableShelf(1L, "Favorites", 1L))

    @Test
    fun aShelfMissingOnThisPhoneIsUnchangedEvenWhenTheVisibleSelectionChanges() {
        val original = listOf(2L)
        val untouched = ShelfSelection(original, shelves, null)
        val edited = ShelfSelection(original, shelves, longArrayOf(1L, 3L))

        assertFalse(untouched.canApply(enabling = false))
        assertTrue(edited.canApply(enabling = false))
        assertEquals(setOf(1L, 2L), edited.ids)
    }

    @Test
    fun anEmptyLibraryCannotBeSharedInitiallyOrByRemovingTheLastShelf() {
        assertFalse(ShelfSelection(emptyList(), shelves, null).canApply(enabling = true))
        assertFalse(ShelfSelection(listOf(1L), shelves, longArrayOf()).canApply(enabling = false))
        assertTrue(ShelfSelection(emptyList(), shelves, longArrayOf(1L)).canApply(enabling = true))
    }
}
