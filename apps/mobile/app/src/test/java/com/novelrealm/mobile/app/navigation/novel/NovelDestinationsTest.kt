package com.novelrealm.mobile.app.navigation.novel

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.navigation3.runtime.NavKey
import com.novelrealm.mobile.app.shell.ShellRoute
import com.novelrealm.mobile.core.ui.backstack.EntryHandles
import com.novelrealm.mobile.core.ui.backstack.RouteStack
import com.novelrealm.mobile.core.ui.navigation.EntryNavigator
import com.novelrealm.mobile.feature.explore.migrationconfig.MigrationConfigRoute
import com.novelrealm.mobile.feature.novel.overview.NovelRoute
import org.junit.Assert.assertEquals
import org.junit.Test

class NovelDestinationsTest {

    private val resumed = object : LifecycleOwner {
        override val lifecycle = LifecycleRegistry.createUnsafe(this).apply { currentState = Lifecycle.State.RESUMED }
    }

    @Test
    fun theMigrationOfANovelStartsFromItsPageWithTheChoiceOfTheSources() {
        val page = NovelRoute(7, fromSource = false)
        val stack = RouteStack(mutableListOf(ShellRoute, page), EntryHandles())

        novelNavigation(stack, EntryNavigator(stack, page, resumed.lifecycle)).onMigrate(7)

        assertEquals(listOf<NavKey>(ShellRoute, page, MigrationConfigRoute(listOf(7))), stack.routes)
    }
}
