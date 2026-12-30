package com.novelrealm.mobile.feature.reader.passage.social

import com.novelrealm.mobile.core.data.anchor.StoredAnchor
import com.novelrealm.mobile.core.ui.comment.discussion.DiscussionAction
import kotlinx.serialization.Serializable

sealed interface PassageSocialAction {

    /** The server decides between adding and removing the emoji; the rain plays only when it is added. */
    data class ReactToBlock(val blockIndex: Int, val emoji: String) : PassageSocialAction

    sealed interface Notice : PassageSocialAction

    data object ReactionErrorShown : Notice

    data object CelebrationShown : Notice

    /**
     * Opens the thread of a passage, with [highlight] a comment to bring into view and highlight: of the paragraph at
     * [blockIndex], or of the passage [moved] out of the text, its index then `NO_BLOCK`. [landed] is the passage a
     * link placed on that paragraph, whose comments the thread holds even before the marks of the chapter arrive.
     */
    @Serializable
    data class OpenThread(
        val blockIndex: Int,
        val highlight: Long? = null,
        val moved: MovedPassage? = null,
        val landed: StoredAnchor? = null,
    ) : PassageSocialAction

    data object CloseThread : PassageSocialAction

    data object QuoteThreadBlock : PassageSocialAction

    data class Comment(val action: DiscussionAction) : PassageSocialAction
}
