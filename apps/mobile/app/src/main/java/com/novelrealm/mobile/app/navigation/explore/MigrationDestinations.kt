package com.novelrealm.mobile.app.navigation.explore

import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.novelrealm.mobile.core.ui.backstack.RouteStack
import com.novelrealm.mobile.core.ui.navigation.EntryNavigator
import com.novelrealm.mobile.core.ui.navigation.dialogScreen
import com.novelrealm.mobile.core.ui.navigation.screen
import com.novelrealm.mobile.feature.explore.migratedialog.MigrateDialogNavigation
import com.novelrealm.mobile.feature.explore.migratedialog.MigrateDialogRoute
import com.novelrealm.mobile.feature.explore.migratedialog.MigrateDialogScreen
import com.novelrealm.mobile.feature.explore.migratenovels.MigrateNovelsNavigation
import com.novelrealm.mobile.feature.explore.migratenovels.MigrateNovelsRoute
import com.novelrealm.mobile.feature.explore.migratenovels.MigrateNovelsScreen
import com.novelrealm.mobile.feature.explore.migratesearch.MigrateSearchNavigation
import com.novelrealm.mobile.feature.explore.migratesearch.MigrateSearchRoute
import com.novelrealm.mobile.feature.explore.migratesearch.MigrateSearchScreen
import com.novelrealm.mobile.feature.explore.migrationconfig.MigrationConfigNavigation
import com.novelrealm.mobile.feature.explore.migrationconfig.MigrationConfigRoute
import com.novelrealm.mobile.feature.explore.migrationconfig.MigrationConfigScreen
import com.novelrealm.mobile.feature.explore.migrationlist.MigrationListNavigation
import com.novelrealm.mobile.feature.explore.migrationlist.MigrationListRoute
import com.novelrealm.mobile.feature.explore.migrationlist.MigrationListScreen
import com.novelrealm.mobile.feature.explore.sourcebrowse.BrowseSourceRoute
import com.novelrealm.mobile.feature.novel.overview.NovelRoute

private const val PICKED_NOVEL = "migration_picked_novel"

/**
 * Mihon's migration: the novels of a source, the choice of the target sources, then the list of the novels and their
 * matches, or the manual search of a single novel, and the dialog of one migration, which the duplicates open too. The
 * choice gives way to what it leads to, as in Mihon.
 */
internal fun EntryProviderScope<NavKey>.migrationDestinations(stack: RouteStack) {
    screen<MigrateNovelsRoute>(stack) { nav ->
        MigrateNovelsScreen(MigrateNovelsNavigation(nav.back,
            onOpenNovel = { nav.navigate(NovelRoute(it, fromSource = false)) },
            onContinue = { nav.navigate(MigrationConfigRoute(it)) }))
    }

    screen<MigrationConfigRoute>(stack) { nav ->
        MigrationConfigScreen(nav.route(), MigrationConfigNavigation(nav.back,
            onSearch = { id -> nav.replace(MigrateSearchRoute(id)) },
            onStart = { ids, extraQuery -> nav.replace(MigrationListRoute(ids, extraQuery)) }))
    }

    screen<MigrationListRoute>(stack) { nav -> MigrationListScreen(nav.migrationList()) }

    screen<MigrateSearchRoute>(stack) { nav -> MigrateSearchScreen(nav.migrateSearch()) }

    dialogScreen<MigrateDialogRoute>(stack) { nav -> MigrateDialogScreen(nav.migrateDialog()) }
}

internal fun EntryNavigator.migrationList() = MigrationListNavigation(back,
    onOpenNovel = { navigate(NovelRoute(it, fromSource = false)) },
    onOpenSourceNovel = { navigate(NovelRoute(it, fromSource = true)) },
    onSearchManually = { navigate(MigrateSearchRoute(it, fromList = true)) },
    takePick = { handle.remove<LongArray>(PICKED_NOVEL) })

internal fun EntryNavigator.migrateSearch(): MigrateSearchNavigation {
    val novelId = route<MigrateSearchRoute>().novelId

    return MigrateSearchNavigation(back,
        onOpenSourceNovel = { navigate(NovelRoute(it, fromSource = true)) },
        onMigrate = { navigate(MigrateDialogRoute(novelId, it, fromSearch = true)) },
        onOpenSource = { source, query -> navigate(BrowseSourceRoute(source, query = query)) })
}

/** A pick in a source goes straight to the list that requested it, closing both searches in one move. */
internal fun RouteStack.migrationPick(nav: EntryNavigator): ((Long) -> Unit)? {
    val search = routes.getOrNull(routes.lastIndexOf(nav.key) - 1) as? MigrateSearchRoute ?: return null

    return { target ->
        if (search.fromList) {
            nav.move {
                popTo(MigrationListRoute::class)
                handleOf(routes.lastIndex)[PICKED_NOVEL] = longArrayOf(search.novelId, target)
            }
        } else {
            nav.navigate(MigrateDialogRoute(search.novelId, target, fromSearch = true))
        }
    }
}

/**
 * As Mihon: from a search, « Show » opens the target and the page of the target takes the place of the search once the
 * novel moved; from a duplicate, « Show » opens the novel of the library and the screen under the dialog stays.
 */
internal fun EntryNavigator.migrateDialog(): MigrateDialogNavigation {
    val route = route<MigrateDialogRoute>()

    return if (route.fromSearch) {
        MigrateDialogNavigation(onShow = { replace(NovelRoute(route.toNovelId, fromSource = true)) }, onMigrated = {
            move {
                popTo(MigrateSearchRoute::class, inclusive = true)
                push(NovelRoute(route.toNovelId, fromSource = false))
            }
        })
    } else {
        MigrateDialogNavigation(onShow = { replace(NovelRoute(route.fromNovelId, fromSource = false)) }, back)
    }
}

private fun EntryNavigator.replace(route: NavKey) = move {
    pop()
    push(route)
}
