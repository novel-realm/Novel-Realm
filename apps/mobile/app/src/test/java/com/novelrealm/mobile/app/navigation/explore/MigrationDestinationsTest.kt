package com.novelrealm.mobile.app.navigation.explore

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.navigation3.runtime.NavKey
import com.novelrealm.mobile.app.shell.ShellRoute
import com.novelrealm.mobile.core.ui.backstack.EntryHandles
import com.novelrealm.mobile.core.ui.backstack.RouteStack
import com.novelrealm.mobile.core.ui.navigation.EntryNavigator
import com.novelrealm.mobile.feature.explore.globalsearch.GlobalSearchRoute
import com.novelrealm.mobile.feature.explore.migratedialog.MigrateDialogRoute
import com.novelrealm.mobile.feature.explore.migratesearch.MigrateSearchRoute
import com.novelrealm.mobile.feature.explore.migrationlist.MigrationListRoute
import com.novelrealm.mobile.feature.explore.sourcebrowse.BrowseSourceRoute
import com.novelrealm.mobile.feature.novel.overview.NovelRoute
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MigrationDestinationsTest {
    private val stack = RouteStack(mutableListOf(ShellRoute), EntryHandles())
    private val resumed = object : LifecycleOwner {
        override val lifecycle = LifecycleRegistry.createUnsafe(this).apply { currentState = Lifecycle.State.RESUMED }
    }

    private fun navigator() =
        EntryNavigator(stack, stack.top, resumed.lifecycle, stack.handleOf(stack.routes.lastIndex))

    @Test
    fun aSourceOpenedOutsideMigrationStillOpensNovelsNormally() {
        stack.push(GlobalSearchRoute("Moon"))
        stack.push(BrowseSourceRoute(3, query = "Moon"))

        assertNull(stack.migrationPick(navigator()))
    }

    @Test
    fun aPickForOneNovelOpensTheDialogOverTheSourceAndFinishingClosesBothSearches() {
        stack.push(MigrateSearchRoute(12))
        navigator().migrateSearch().onOpenSource(3, "Moon")

        assertEquals(BrowseSourceRoute(3, query = "Moon"), stack.top)
        checkNotNull(stack.migrationPick(navigator()))(15)
        assertEquals(MigrateDialogRoute(12, 15, fromSearch = true), stack.top)

        navigator().migrateDialog().onMigrated()

        assertEquals(listOf<NavKey>(ShellRoute, NovelRoute(15, fromSource = false)), stack.routes)
    }

    @Test
    fun aPickForAListReturnsStraightToTheListWithBothNovelIdsOnce() {
        val list = MigrationListRoute(listOf(12, 13), "")

        stack.push(list)

        val navigation = navigator().migrationList()

        navigation.onSearchManually(13)
        navigator().migrateSearch().onOpenSource(3, "Moon")
        checkNotNull(stack.migrationPick(navigator()))(15)

        assertEquals(listOf<NavKey>(ShellRoute, list), stack.routes)
        assertEquals(listOf(13L, 15L), navigation.takePick()?.toList())
        assertNull(navigator().migrationList().takePick())
    }

    @Test
    fun leavingTheSourceWithoutPickingReturnsToTheManualSearch() {
        val list = MigrationListRoute(listOf(12, 13), "")
        val manual = MigrateSearchRoute(12, fromList = true)

        stack.push(list)

        val navigation = navigator().migrationList()

        navigation.onSearchManually(12)
        navigator().migrateSearch().onOpenSource(3, "Moon")
        navigator().back()

        assertEquals(manual, stack.top)
        assertNull(navigation.takePick())
    }
}
