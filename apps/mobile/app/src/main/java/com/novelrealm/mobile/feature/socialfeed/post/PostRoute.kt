package com.novelrealm.mobile.feature.socialfeed.post

import androidx.navigation3.runtime.NavKey
import com.novelrealm.mobile.core.ui.lifecycle.Arrival
import com.novelrealm.mobile.core.ui.lifecycle.ReadAgain
import com.novelrealm.mobile.feature.socialfeed.timeline.FeedNavigation
import kotlinx.serialization.Serializable

/**
 * A post and its replies; [focusReply] opens it with the reply bar focused and the keyboard up, and [replyId] on that
 * reply.
 */
@Serializable
data class PostRoute(val postId: Long, val revealed: Boolean = false, val focusReply: Boolean = false,
    val replyId: Long? = null) : NavKey

class PostNavigation(val feed: FeedNavigation, val back: () -> Unit, val readAgain: ReadAgain = ReadAgain.Never,
    val reply: Arrival = Arrival.None)
