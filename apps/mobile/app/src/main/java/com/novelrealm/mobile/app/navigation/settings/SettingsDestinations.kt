package com.novelrealm.mobile.app.navigation.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.novelrealm.mobile.core.ui.visibility.CHOSEN_SHELVES
import com.novelrealm.mobile.core.ui.visibility.DRAFT_SHELVES
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.novelrealm.mobile.app.update.AboutUpdateScreen
import com.novelrealm.mobile.core.designsystem.spacing.isTabletLayout
import com.novelrealm.mobile.core.ui.backstack.RouteStack
import com.novelrealm.mobile.core.ui.navigation.EntryNavigator
import com.novelrealm.mobile.core.ui.navigation.dialogScreen
import com.novelrealm.mobile.core.ui.navigation.screen
import com.novelrealm.mobile.core.ui.settings.PREFERENCE_PANE
import com.novelrealm.mobile.core.ui.settings.PREFERENCE_TARGET
import com.novelrealm.mobile.feature.account.security.AccountNavigation
import com.novelrealm.mobile.feature.account.security.AccountRoute
import com.novelrealm.mobile.feature.account.security.AccountScreen
import com.novelrealm.mobile.feature.appearance.language.AppLanguageRoute
import com.novelrealm.mobile.feature.download.queue.DownloadQueueNavigation
import com.novelrealm.mobile.feature.download.queue.DownloadQueueRoute
import com.novelrealm.mobile.feature.download.queue.DownloadQueueScreen
import com.novelrealm.mobile.feature.explore.repositories.RepositoriesRoute
import com.novelrealm.mobile.feature.appearance.theme.AppearanceNavigation
import com.novelrealm.mobile.feature.appearance.theme.AppearanceRoute
import com.novelrealm.mobile.feature.appearance.theme.AppearanceScreen
import com.novelrealm.mobile.feature.library.category.CategoryRoute
import com.novelrealm.mobile.feature.messages.settings.MessageSettingsRoute
import com.novelrealm.mobile.feature.novel.overview.NovelRoute
import com.novelrealm.mobile.feature.profile.edit.EditProfileRoute
import com.novelrealm.mobile.feature.profile.visit.PublicProfileRoute
import com.novelrealm.mobile.feature.reader.settings.ReaderSettingsNavigation
import com.novelrealm.mobile.feature.reader.settings.ReaderSettingsRoute
import com.novelrealm.mobile.feature.reader.settings.ReaderSettingsScreen
import com.novelrealm.mobile.feature.settings.about.AboutRoute
import com.novelrealm.mobile.feature.settings.about.LicenseTextNavigation
import com.novelrealm.mobile.feature.settings.about.LicenseTextRoute
import com.novelrealm.mobile.feature.settings.about.LicenseTextScreen
import com.novelrealm.mobile.feature.settings.about.LicensesRoute
import com.novelrealm.mobile.feature.settings.about.LicensesScreen
import com.novelrealm.mobile.feature.settings.advanced.AdvancedSettingsRoute
import com.novelrealm.mobile.feature.settings.advanced.AdvancedSettingsScreen
import com.novelrealm.mobile.feature.settings.cleardatabase.ClearDatabaseNavigation
import com.novelrealm.mobile.feature.settings.cleardatabase.ClearDatabaseRoute
import com.novelrealm.mobile.feature.settings.cleardatabase.ClearDatabaseScreen
import com.novelrealm.mobile.feature.settings.blocked.BlockedMembersNavigation
import com.novelrealm.mobile.feature.settings.blocked.BlockedMembersRoute
import com.novelrealm.mobile.feature.settings.blocked.BlockedMembersScreen
import com.novelrealm.mobile.feature.settings.downloads.DownloadSettingsNavigation
import com.novelrealm.mobile.feature.settings.downloads.DownloadSettingsRoute
import com.novelrealm.mobile.feature.settings.downloads.DownloadSettingsScreen
import com.novelrealm.mobile.feature.settings.explore.ExploreSettingsNavigation
import com.novelrealm.mobile.feature.settings.explore.ExploreSettingsRoute
import com.novelrealm.mobile.feature.settings.explore.ExploreSettingsScreen
import com.novelrealm.mobile.feature.settings.hub.SettingsNavigation
import com.novelrealm.mobile.feature.settings.hub.SettingsRoute
import com.novelrealm.mobile.feature.settings.hub.SettingsScreen
import com.novelrealm.mobile.feature.settings.more.MoreNavigation
import com.novelrealm.mobile.feature.settings.more.MoreRoute
import com.novelrealm.mobile.feature.settings.more.MoreScreen
import com.novelrealm.mobile.feature.settings.library.SettingsLibraryNavigation
import com.novelrealm.mobile.feature.settings.library.SettingsLibraryRoute
import com.novelrealm.mobile.feature.settings.library.SettingsLibraryScreen
import com.novelrealm.mobile.feature.settings.notifications.NotificationSettingsRoute
import com.novelrealm.mobile.feature.settings.notifications.NotificationSettingsScreen
import com.novelrealm.mobile.feature.settings.privacy.PrivacyNavigation
import com.novelrealm.mobile.feature.settings.privacy.PrivacyRoute
import com.novelrealm.mobile.feature.settings.privacy.PrivacyScreen
import com.novelrealm.mobile.feature.settings.privacy.ProfileVisibilityNavigation
import com.novelrealm.mobile.feature.settings.privacy.ProfileVisibilityRoute
import com.novelrealm.mobile.feature.settings.privacy.ProfileVisibilityScreen
import com.novelrealm.mobile.feature.settings.privacy.SharedShelvesNavigation
import com.novelrealm.mobile.feature.settings.privacy.SharedShelvesRoute
import com.novelrealm.mobile.feature.settings.privacy.SharedShelvesScreen
import com.novelrealm.mobile.feature.settings.search.SettingsSearchNavigation
import com.novelrealm.mobile.feature.settings.search.SettingsSearchRoute
import com.novelrealm.mobile.feature.settings.search.SettingsSearchScreen
import com.novelrealm.mobile.feature.settings.storage.StorageSettingsNavigation
import com.novelrealm.mobile.feature.settings.storage.StorageSettingsRoute
import com.novelrealm.mobile.feature.settings.storage.StorageSettingsScreen

/** The settings, Mihon's way: the list of categories, its search, and the category screens, which the root opens. */
internal fun EntryProviderScope<NavKey>.preferenceDestinations(stack: RouteStack, onLogout: () -> Unit) {
    screen<MoreRoute>(stack) { nav -> MoreScreen(MoreNavigation(nav.back) { nav.navigate(it.route()) }) }

    screen<SettingsRoute>(stack) { nav ->
        val navigation = SettingsNavigation(nav.back, { page -> nav.navigate(page.route()) },
            { nav.navigate(SettingsSearchRoute) })

        SettingsScreen(navigation) { page -> SettingsPane(page, nav, onLogout) }
    }

    screen<SettingsSearchRoute>(stack) { nav ->
        val twoPane = isTabletLayout()
        val navigation = SettingsSearchNavigation(nav.back) { page, key -> nav.openFound(page, key, twoPane) }

        SettingsSearchScreen(navigation) { page -> settingsPreferences(page) }
    }

    privacyDestinations(stack)

    screen<NotificationSettingsRoute>(stack) { nav -> NotificationSettingsScreen(nav.back) }

    screen<DownloadSettingsRoute>(stack) { nav -> DownloadSettingsScreen(DownloadSettingsNavigation(nav.back)) }
    screen<ExploreSettingsRoute>(stack) { nav -> ExploreSettingsScreen(nav.exploreNavigation(nav.back)) }
    screen<StorageSettingsRoute>(stack) { nav -> StorageSettingsScreen(nav.storageNavigation(nav.back)) }

    screen<DownloadQueueRoute>(stack) { nav ->
        DownloadQueueScreen(DownloadQueueNavigation(nav.back) { nav.navigate(DownloadSettingsRoute) })
    }

    screen<AdvancedSettingsRoute>(stack) { nav ->
        AdvancedSettingsScreen(nav.back, { nav.navigate(ClearDatabaseRoute) })
    }

    screen<ClearDatabaseRoute>(stack) { nav -> ClearDatabaseScreen(ClearDatabaseNavigation(nav.back)) }

    screen<AboutRoute>(stack) { nav ->
        AboutUpdateScreen(nav.back, { nav.navigate(LicensesRoute) })
    }

    screen<LicensesRoute>(stack) { nav ->
        LicensesScreen(nav.back, { entry -> nav.navigate(LicenseTextRoute(entry)) })
    }

    screen<LicenseTextRoute>(stack) { nav ->
        LicenseTextScreen(nav.route(), LicenseTextNavigation(nav.back))
    }
}

private fun EntryProviderScope<NavKey>.privacyDestinations(stack: RouteStack) {
    screen<PrivacyRoute>(stack) { nav ->
        PrivacyScreen(nav.privacyNavigation(nav.back))
    }

    screen<ProfileVisibilityRoute>(stack) { nav ->
        ProfileVisibilityScreen(ProfileVisibilityNavigation(nav.back,
            { id -> nav.navigate(PublicProfileRoute(id, preview = true)) },
            { enable -> nav.navigate(SharedShelvesRoute(enable)) }))
    }

    dialogScreen<SharedShelvesRoute>(stack) { nav ->
        val parent = remember(nav) { stack.handleOf(stack.routes.lastIndex - 1) }

        SharedShelvesScreen(nav.route(), SharedShelvesNavigation(nav.back, parent[DRAFT_SHELVES]) { ids ->
            nav.move {
                parent[CHOSEN_SHELVES] = ids.toLongArray()
                pop()
            }
        })
    }

    screen<BlockedMembersRoute>(stack) { nav ->
        BlockedMembersScreen(BlockedMembersNavigation(nav.back) { id -> nav.navigate(PublicProfileRoute(id)) })
    }
}

/** A category beside the list on a tablet: Mihon shows it without a way back, the list being there. */
@Composable
private fun SettingsPane(page: SettingsNavigation.Page, nav: EntryNavigator, onLogout: () -> Unit) {
    when (page) {
        SettingsNavigation.Page.Appearance -> AppearanceScreen(AppearanceNavigation(null) {
            nav.navigate(AppLanguageRoute)
        })
        SettingsNavigation.Page.Library ->
            SettingsLibraryScreen(SettingsLibraryNavigation(null) { nav.navigate(CategoryRoute) })
        SettingsNavigation.Page.Downloads -> DownloadSettingsScreen(DownloadSettingsNavigation(null))
        SettingsNavigation.Page.Explore -> ExploreSettingsScreen(nav.exploreNavigation(null))
        SettingsNavigation.Page.Storage -> StorageSettingsScreen(nav.storageNavigation(null))

        SettingsNavigation.Page.Reader -> ReaderSettingsScreen(ReaderSettingsNavigation(null))
        SettingsNavigation.Page.Account -> AccountScreen(AccountNavigation(null, nav.back, onLogout,
            { nav.navigate(EditProfileRoute) }))
        SettingsNavigation.Page.Notifications -> NotificationSettingsScreen(null)
        SettingsNavigation.Page.Privacy -> PrivacyScreen(nav.privacyNavigation(null))
        SettingsNavigation.Page.Advanced -> AdvancedSettingsScreen(null, { nav.navigate(ClearDatabaseRoute) })
        SettingsNavigation.Page.About -> AboutUpdateScreen(null, { nav.navigate(LicensesRoute) })
    }
}

private fun EntryNavigator.exploreNavigation(back: (() -> Unit)?) =
    ExploreSettingsNavigation(back) { navigate(RepositoriesRoute) }

private fun EntryNavigator.storageNavigation(back: (() -> Unit)?) =
    StorageSettingsNavigation(back) { navigate(NovelRoute(it, fromSource = false)) }

private fun EntryNavigator.privacyNavigation(back: (() -> Unit)?) = PrivacyNavigation(back,
    { navigate(ProfileVisibilityRoute) },
    { navigate(BlockedMembersRoute()) }, { navigate(BlockedMembersRoute(muted = true)) },
    { navigate(MessageSettingsRoute) })

/**
 * Opens the category of a setting the search found, in place of the search, and has it brought in view. On a tablet
 * the list of the settings is under the search and shows the category beside it.
 */
private fun EntryNavigator.openFound(page: SettingsNavigation.Page, key: String, twoPane: Boolean) = move {
    if (twoPane) {
        pop()
        handleOf(routes.lastIndex)[PREFERENCE_PANE] = page.name
    } else {
        popTo(SettingsSearchRoute::class, inclusive = true)
        push(page.route())
    }

    handleOf(routes.lastIndex)[PREFERENCE_TARGET] = key
}

private fun SettingsNavigation.Page.route(): NavKey = when (this) {
    SettingsNavigation.Page.Appearance -> AppearanceRoute
    SettingsNavigation.Page.Library -> SettingsLibraryRoute
    SettingsNavigation.Page.Downloads -> DownloadSettingsRoute
    SettingsNavigation.Page.Explore -> ExploreSettingsRoute
    SettingsNavigation.Page.Storage -> StorageSettingsRoute
    SettingsNavigation.Page.Reader -> ReaderSettingsRoute
    SettingsNavigation.Page.Account -> AccountRoute
    SettingsNavigation.Page.Notifications -> NotificationSettingsRoute
    SettingsNavigation.Page.Privacy -> PrivacyRoute
    SettingsNavigation.Page.Advanced -> AdvancedSettingsRoute
    SettingsNavigation.Page.About -> AboutRoute
}

private fun MoreNavigation.Page.route(): NavKey = when (this) {
    MoreNavigation.Page.Queue -> DownloadQueueRoute
    MoreNavigation.Page.Categories -> CategoryRoute
    MoreNavigation.Page.Storage -> StorageSettingsRoute
    MoreNavigation.Page.Settings -> SettingsRoute
    MoreNavigation.Page.About -> AboutRoute
}
