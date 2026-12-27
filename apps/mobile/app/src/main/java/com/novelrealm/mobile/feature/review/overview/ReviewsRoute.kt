package com.novelrealm.mobile.feature.review.overview

import androidx.navigation3.runtime.NavKey
import com.novelrealm.client.model.ReviewResponse
import com.novelrealm.mobile.R
import kotlinx.serialization.Serializable

@Serializable
data class ReviewsRoute(val novelId: Long, val reviewId: Long? = null, val novelTitle: String? = null,
    val novelCover: String? = null) : NavKey

data class ReviewsNavigation(val onBack: () -> Unit,
    val openPost: (Long) -> Unit = {}, val openMember: (Long) -> Unit = {},
    val share: (ReviewResponse, String?) -> Unit = { _, _ -> })

internal val ReviewsUiState.editButtonLabel: Int
    get() = if (myReview == null) R.string.review_overview_write_label else R.string.review_overview_edit_label
