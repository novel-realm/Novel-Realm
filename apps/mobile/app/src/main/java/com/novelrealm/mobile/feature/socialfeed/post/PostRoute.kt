package com.novelrealm.mobile.feature.socialfeed.post

import androidx.navigation3.runtime.NavKey
import com.novelrealm.mobile.core.ui.emoji.palette.ReactionPalette
import com.novelrealm.mobile.core.ui.lifecycle.Arrival
import com.novelrealm.mobile.core.ui.lifecycle.ReadAgain
import com.novelrealm.mobile.feature.socialfeed.timeline.FeedNavigation
import kotlinx.serialization.Serializable

/**
 * [focusReply] opens the comments. A notification identifies the message to unfold by [replyId].
 */
@Serializable
data class PostRoute(val postId: Long, val revealed: Boolean = false, val focusReply: Boolean = false,
    val replyId: Long? = null) : NavKey

class PostNavigation(val feed: FeedNavigation, val back: () -> Unit, val readAgain: ReadAgain = ReadAgain.Never,
    val reply: Arrival = Arrival.None, val palette: ReactionPalette = ReactionPalette())
