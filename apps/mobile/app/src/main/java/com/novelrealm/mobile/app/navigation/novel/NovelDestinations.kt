package com.novelrealm.mobile.app.navigation.novel

import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.EntryProviderScope
import com.novelrealm.mobile.app.navigation.explore.searchGenre
import com.novelrealm.mobile.core.ui.backstack.RouteStack
import com.novelrealm.mobile.core.ui.navigation.EntryNavigator
import com.novelrealm.mobile.core.ui.navigation.screen
import com.novelrealm.mobile.feature.explore.globalsearch.GlobalSearchRoute
import com.novelrealm.mobile.feature.explore.migratedialog.MigrateDialogRoute
import com.novelrealm.mobile.feature.explore.migrationconfig.MigrationConfigRoute
import com.novelrealm.mobile.feature.library.category.CategoryRoute
import com.novelrealm.mobile.feature.novel.notes.NovelNotesNavigation
import com.novelrealm.mobile.feature.novel.notes.NovelNotesRoute
import com.novelrealm.mobile.feature.novel.notes.NovelNotesScreen
import com.novelrealm.mobile.feature.novel.overview.NovelNavigation
import com.novelrealm.mobile.feature.novel.overview.NovelRoute
import com.novelrealm.mobile.feature.novel.overview.NovelScreen
import com.novelrealm.mobile.feature.reader.chapter.ReaderRoute
import com.novelrealm.mobile.feature.review.overview.ReviewsRoute
import com.novelrealm.mobile.feature.webview.page.WebViewRoute

/** The one page of a novel, and its notes. */
internal fun EntryProviderScope<NavKey>.novelDestinations(stack: RouteStack) {
    screen<NovelRoute>(stack) { nav -> NovelScreen(novelNavigation(stack, nav)) }
    screen<NovelNotesRoute>(stack) { nav -> NovelNotesScreen(NovelNotesNavigation(nav.back)) }
}

internal fun novelNavigation(stack: RouteStack, nav: EntryNavigator) = NovelNavigation(
    onBack = nav.back,
    onOpenChapter = { nav.navigate(ReaderRoute(it)) },
    onGenre = { sourceId, genre -> stack.searchGenre(sourceId, genre) },
    onSearch = { nav.navigate(GlobalSearchRoute(it)) },
    onWebView = { url, novel -> nav.navigate(WebViewRoute(url, novel?.title, novel?.source)) },
    onReviews = { nav.navigate(ReviewsRoute(it)) },
    onMigrate = { nav.navigate(MigrationConfigRoute(listOf(it))) },
    onMigrateDuplicate = { from, to -> nav.navigate(MigrateDialogRoute(from, to)) },
    onNotes = { nav.navigate(NovelNotesRoute(it)) },
    onEditCategories = { nav.navigate(CategoryRoute) },
    onOpenNovel = { nav.navigate(NovelRoute(it, fromSource = false)) },
)
