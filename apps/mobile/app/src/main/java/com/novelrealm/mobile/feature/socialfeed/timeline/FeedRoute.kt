package com.novelrealm.mobile.feature.socialfeed.timeline

import android.content.Intent
import android.net.Uri
import androidx.navigation3.runtime.NavKey
import com.novelrealm.client.model.SocialPostResponse
import com.novelrealm.mobile.core.data.card.shown.ShownCard
import com.novelrealm.mobile.core.data.communitybook.CommunityNovel
import com.novelrealm.mobile.core.designsystem.hidingheader.NrHidingBarState
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.ui.notification.NotificationBellSpec
import com.novelrealm.mobile.feature.socialfeed.bubble.BubbleDock
import com.novelrealm.mobile.feature.socialfeed.post.PostRoute
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.serialization.Serializable

@Serializable
data object FeedRoute : NavKey

data class FeedNavigation(
    val readers: () -> Unit,
    val messages: () -> Unit,
    val member: (Long) -> Unit,
    val novel: (CommunityNovel) -> Unit,
    val post: (PostRoute) -> Unit,
    val media: (SocialPostResponse, Int) -> Unit,
    val correct: (String) -> Unit = {},
    val editPost: (SocialPostResponse) -> Unit = {},
    val shareCard: (ShownCard) -> Unit = {},
    val share: suspend (SocialPostResponse) -> Intent? = { null },
    val save: suspend (SocialPostResponse, Uri?) -> UiText? = { _, _ -> null },
    val send: (SocialPostResponse) -> Unit = {},
    val message: (Long) -> Unit = {},
    val bell: () -> NotificationBellSpec? = { null },
    val unreadMessages: () -> Long = { 0L },
    val scrollToTop: Flow<Unit> = emptyFlow(),
    val bottomBar: NrHidingBarState? = null,
    val localNovel: (Long) -> Unit = {},
    val migrate: (Long, Long) -> Unit = { _, _ -> },
    val editCategories: () -> Unit = {},
    val dock: BubbleDock? = null,
)
