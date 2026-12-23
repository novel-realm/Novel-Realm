package com.novelrealm.mobile.feature.socialfeed.timeline

import android.content.Intent
import android.graphics.Bitmap
import androidx.navigation3.runtime.NavKey
import com.novelrealm.client.model.SocialPostResponse
import com.novelrealm.mobile.core.data.communitybook.CommunityNovel
import com.novelrealm.mobile.core.designsystem.hidingheader.NrHidingBarState
import com.novelrealm.mobile.core.ui.notification.NotificationBellSpec
import com.novelrealm.mobile.feature.socialfeed.post.PostRoute
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.serialization.Serializable

@Serializable
data object FeedRoute : NavKey

/**
 * Where the Fil leads, and what it borrows from La Forge: [readers] opens the search for readers, from the search of
 * the bar and from the end of « Abonnements »; [printCard] prints a post's card so many pixels wide; [share]
 * prepares the share sheet of a post's card or images at full size, and [save] puts them in the phone's gallery.
 * [send] opens « Envoyer en message » on a post, [message] the conversation with a reader the Fil suggests, and
 * [editPost] the composer on a failed post of the outbox. In the shell, the bar shows its [bell] and the count of
 * conversations with [unreadMessages]; [scrollToTop] brings the tab shown to its top, from the Fil's entry of the
 * bottom bar, and the shell's [bottomBar] slides away with the header.
 */
data class FeedNavigation(
    val readers: () -> Unit,
    val messages: () -> Unit,
    val member: (Long) -> Unit,
    val novel: (CommunityNovel) -> Unit,
    val post: (PostRoute) -> Unit,
    val media: (SocialPostResponse, Int) -> Unit,
    val compose: () -> Unit = {},
    val editPost: (String) -> Unit = {},
    val printCard: suspend (SocialPostResponse, Int) -> Bitmap? = { _, _ -> null },
    val share: suspend (SocialPostResponse) -> Intent? = { null },
    val save: suspend (SocialPostResponse) -> Boolean = { false },
    val send: (SocialPostResponse) -> Unit = {},
    val message: (Long) -> Unit = {},
    val bell: () -> NotificationBellSpec? = { null },
    val unreadMessages: () -> Long = { 0L },
    val scrollToTop: Flow<Unit> = emptyFlow(),
    val bottomBar: NrHidingBarState? = null,
)
