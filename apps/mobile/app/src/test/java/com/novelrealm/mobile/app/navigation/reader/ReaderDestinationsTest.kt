package com.novelrealm.mobile.app.navigation.reader

import androidx.navigation3.runtime.NavKey
import com.novelrealm.mobile.app.shell.ShellRoute
import com.novelrealm.mobile.core.ui.backstack.EntryHandles
import com.novelrealm.mobile.core.ui.backstack.RouteStack
import com.novelrealm.mobile.feature.novel.overview.NovelRoute
import com.novelrealm.mobile.feature.reader.chapter.ReaderRoute
import org.junit.Assert.assertEquals
import org.junit.Test

class ReaderDestinationsTest {
    private fun fromReaderOver(vararg under: NavKey): List<NavKey> {
        val stack = RouteStack(mutableListOf(ShellRoute, *under, ReaderRoute(10)), EntryHandles())
        stack.openNovelRead(7)

        return stack.routes.drop(1)
    }

    @Test
    fun theTitleOfTheReaderComesBackToThePageOfItsNovelJustUnderIt() {
        val page = NovelRoute(7, fromSource = true)

        assertEquals(listOf<NavKey>(page), fromReaderOver(page))
    }

    @Test
    fun theTitleOfTheReaderOpensThePageOfItsNovelOverTheChapterOtherwise() {
        val page = NovelRoute(7, fromSource = false)
        val other = NovelRoute(8, fromSource = false)

        assertEquals(listOf<NavKey>(ReaderRoute(10), page), fromReaderOver())
        assertEquals(listOf<NavKey>(other, ReaderRoute(10), page), fromReaderOver(other))
    }
}
