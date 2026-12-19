package com.novelrealm.mobile.app.root

import androidx.compose.runtime.Composable
import androidx.lifecycle.ViewModelStoreOwner
import com.novelrealm.mobile.feature.review.overview.ReviewsNavigation
import com.novelrealm.mobile.feature.review.overview.ReviewsRoute
import com.novelrealm.mobile.feature.review.overview.ReviewsScreen

@Composable
internal fun ReviewDestination(route: ReviewsRoute, owner: ViewModelStoreOwner, back: () -> Unit,
    openPost: (Long) -> Unit) {

    ReviewsScreen(ReviewsNavigation(back, route, owner, openPost))
}
