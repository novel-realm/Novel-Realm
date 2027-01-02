package com.novelrealm.mobile.app.navigation.explore

import androidx.compose.runtime.remember
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.novelrealm.mobile.core.data.source.extensions.ExtensionItem
import com.novelrealm.mobile.core.ui.backstack.RouteStack
import com.novelrealm.mobile.core.ui.navigation.EntryNavigator
import com.novelrealm.mobile.core.ui.navigation.screen
import com.novelrealm.mobile.feature.explore.catalog.ExploreNavigation
import com.novelrealm.mobile.feature.explore.extensiondetails.ExtensionDetailsNavigation
import com.novelrealm.mobile.feature.explore.extensiondetails.ExtensionDetailsRoute
import com.novelrealm.mobile.feature.explore.extensiondetails.ExtensionDetailsScreen
import com.novelrealm.mobile.feature.explore.globalsearch.GlobalSearchNavigation
import com.novelrealm.mobile.feature.explore.globalsearch.GlobalSearchRoute
import com.novelrealm.mobile.feature.explore.globalsearch.GlobalSearchScreen
import com.novelrealm.mobile.feature.explore.languages.LanguageFilterNavigation
import com.novelrealm.mobile.feature.explore.languages.LanguageFilterRoute
import com.novelrealm.mobile.feature.explore.languages.LanguageFilterScreen
import com.novelrealm.mobile.feature.explore.migratedialog.MigrateDialogRoute
import com.novelrealm.mobile.feature.explore.migratenovels.MigrateNovelsRoute
import com.novelrealm.mobile.feature.explore.repositories.RepositoriesNavigation
import com.novelrealm.mobile.feature.explore.repositories.RepositoriesRoute
import com.novelrealm.mobile.feature.explore.repositories.RepositoriesScreen
import com.novelrealm.mobile.feature.explore.sourcebrowse.BrowseSourceNavigation
import com.novelrealm.mobile.feature.explore.sourcebrowse.BrowseSourceRoute
import com.novelrealm.mobile.feature.explore.sourcebrowse.BrowseSourceScreen
import com.novelrealm.mobile.feature.explore.sourcesettings.SourceSettingsNavigation
import com.novelrealm.mobile.feature.explore.sourcesettings.SourceSettingsRoute
import com.novelrealm.mobile.feature.explore.sourcesettings.SourceSettingsScreen
import com.novelrealm.mobile.feature.library.category.CategoryRoute
import com.novelrealm.mobile.feature.novel.overview.NovelRoute
import com.novelrealm.mobile.feature.webview.page.WebViewRoute

/** The link that opened the app to add a repository, on the entry of the page that asks whether to. */
internal const val OFFERED_REPOSITORY = "offered_repository"

/**
 * The screens Explorer opens over the tabs: a source, the global search, the languages, the repositories, the details
 * of an extension and the settings of its source. A novel of a site opens its page on the phone's database; a duplicate
 * opens the dialog that migrates the novel of the library to it.
 */
internal fun EntryProviderScope<NavKey>.exploreDestinations(stack: RouteStack) {
    screen<BrowseSourceRoute>(stack) { nav ->
        BrowseSourceScreen(remember(nav) { stack.browseSource(nav) })
    }

    screen<GlobalSearchRoute>(stack) { nav ->
        GlobalSearchScreen(GlobalSearchNavigation(nav.back,
            onOpenNovel = { novel -> nav.navigate(NovelRoute(novel.id, fromSource = true)) },
            onOpenSource = { sourceId, query -> nav.navigate(BrowseSourceRoute(sourceId, query = query)) }))
    }

    screen<LanguageFilterRoute>(stack) { nav -> LanguageFilterScreen(LanguageFilterNavigation(nav.back)) }

    screen<RepositoriesRoute>(stack) { nav ->
        val navigation = remember(nav) {
            RepositoriesNavigation(nav.back, nav.handle.getStateFlow(OFFERED_REPOSITORY, null)) {
                nav.handle[OFFERED_REPOSITORY] = null
            }
        }

        RepositoriesScreen(navigation)
    }

    screen<ExtensionDetailsRoute>(stack) { nav ->
        ExtensionDetailsScreen(ExtensionDetailsNavigation(nav.back,
            onOpenSite = { url, extension -> nav.navigate(siteRoute(url, extension)) },
            onOpenSettings = { sourceId -> nav.navigate(SourceSettingsRoute(sourceId)) }))
    }

    screen<SourceSettingsRoute>(stack) { nav -> SourceSettingsScreen(SourceSettingsNavigation(nav.back)) }
}

internal fun RouteStack.browseSource(nav: EntryNavigator) = BrowseSourceNavigation(nav.back,
    onOpenNovel = { novelId -> nav.navigate(NovelRoute(novelId, fromSource = true)) },
    onOpenWebView = { url, source -> nav.navigate(WebViewRoute(url, source.name, source.id)) },
    onMigrate = { fromNovelId, toNovelId -> nav.navigate(MigrateDialogRoute(fromNovelId, toNovelId)) },
    onEditCategories = { nav.navigate(CategoryRoute) },
    onPick = migrationPick(nav))

/** The screens the two pages of Explorer open over the shell, through [open]. */
internal fun exploreNavigation(open: (Any) -> Unit) = ExploreNavigation(
    onOpenSource = { sourceId, latest -> open(BrowseSourceRoute(sourceId, latest)) },
    onGlobalSearch = { open(GlobalSearchRoute()) },
    onLanguages = { sources -> open(LanguageFilterRoute(sources)) },
    onOpenSite = { url, extension -> open(siteRoute(url, extension)) },
    onMigrateSource = { siteKey -> open(MigrateNovelsRoute(siteKey)) },
    onExtensionDetails = { key -> open(ExtensionDetailsRoute(key)) },
    onRepositories = { open(RepositoriesRoute) },
)

private fun siteRoute(url: String, extension: ExtensionItem) =
    WebViewRoute(url, extension.name, extension.sourceId)

/**
 * Mihon's link of a store: the page of the repositories, which asks whether to add the one at [link]. It opens over the
 * page shown, unless it is that page already and nothing has [covered] it.
 */
internal fun RouteStack.offerRepository(link: String, covered: Boolean) {
    if (covered || top != RepositoriesRoute) push(RepositoriesRoute)

    handleOf(routes.lastIndex)[OFFERED_REPOSITORY] = link
}

/**
 * Mihon's genre tap: over the browse of the same source, the page closes and that browse searches the genre in its
 * place; otherwise a browse of the source opens on it.
 */
internal fun RouteStack.searchGenre(sourceId: Long, genre: String) {
    val below = routes.getOrNull(routes.lastIndex - 1)

    if (below is BrowseSourceRoute && below.sourceId == sourceId) {
        pop()
        pop()
    }

    push(BrowseSourceRoute(sourceId, query = genre, genre = true))
}
