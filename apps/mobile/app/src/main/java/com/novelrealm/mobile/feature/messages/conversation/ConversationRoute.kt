package com.novelrealm.mobile.feature.messages.conversation

import androidx.navigation3.runtime.NavKey
import com.novelrealm.mobile.core.ui.emoji.palette.ReactionPalette
import com.novelrealm.mobile.core.data.communitybook.CommunityChapter
import com.novelrealm.mobile.core.data.communitybook.CommunityNovel
import com.novelrealm.mobile.core.ui.attachment.drawer.AttachmentPanel
import com.novelrealm.mobile.core.ui.lifecycle.Arrival
import com.novelrealm.mobile.feature.messages.sharing.MessageCardNavigation
import kotlinx.serialization.Serializable

/** A conversation, by its id or by its member's; [messageId] opens it on that message. */
@Serializable
data class ConversationRoute(val conversationId: Long = 0, val memberId: Long = 0, val messageId: Long? = null) :
    NavKey

data class ConversationNavigation(
    val onBack: () -> Unit,
    val onMember: (Long) -> Unit,
    val onNovel: (CommunityNovel) -> Unit,
    /** Opens a chapter, at the passage of a quote when it carries its `StoredAnchor`, placed by the reader. */
    val onChapter: (CommunityChapter) -> Unit,
    val onRead: (Long) -> Unit,
    val cards: MessageCardNavigation,
    val attachments: AttachmentPanel,
    val onSettings: () -> Unit = {},
    val onPost: (postId: Long, revealed: Boolean) -> Unit = { _, _ -> },
    val onLeave: (Long) -> Unit = {},
    val onRequestViewed: (Long, Long) -> Unit = { _, _ -> },
    val message: Arrival = Arrival.None,
    val palette: ReactionPalette = ReactionPalette(),
)
