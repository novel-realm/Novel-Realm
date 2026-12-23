package com.novelrealm.mobile.feature.profile.similar

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.novelrealm.mobile.core.ui.person.MemberMenuItem
import com.novelrealm.mobile.core.ui.person.PersonCarousel
import com.novelrealm.mobile.core.ui.person.SuggestionEvents
import com.novelrealm.mobile.feature.profile.overview.ProfileAction
import com.novelrealm.mobile.feature.profile.overview.ProfileNavigation
import com.novelrealm.mobile.feature.profile.visit.PublicProfileRoute

/** “Suggestions for you” under a profile just followed: readers close to it, as cards. */
@Composable
internal fun ProfileSimilarPanel(args: ProfileSimilarArgs, modifier: Modifier = Modifier,
    viewModel: ProfileSimilarViewModel = viewModel(key = "profile-similar-${args.memberId}",
        factory = ProfileSimilarViewModel.factory(args.memberId))) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val send = viewModel::onAction
    val events = SuggestionEvents(
        open = { args.navigation.onOpen(PublicProfileRoute(it.id)) },
        follow = { send(ProfileSimilarAction.Follow(it)) },
        dismiss = { send(ProfileSimilarAction.Dismiss(it)) },
        seeAll = args.navigation.onFindReaders,
        failed = { failure ->
            args.onAction(ProfileAction.SuggestionError(failure))
            send(ProfileSimilarAction.NoticeHandled(failure.id))
        },
        menu = listOf(MemberMenuItem.StopSuggesting),
        pick = { person, _ -> send(ProfileSimilarAction.Dismiss(person.id)) },
    )

    PersonCarousel(state, events, modifier, close = { args.onAction(ProfileAction.CloseSimilar) })
}

/** Where the carousel of a profile leads, and how it folds away. */
internal data class ProfileSimilarArgs(val memberId: Long, val navigation: ProfileNavigation,
    val onAction: (ProfileAction) -> Unit)
