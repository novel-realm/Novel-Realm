package com.novelrealm.mobile.feature.reader.passage.social

import com.novelrealm.client.model.BlockActivityResponse
import com.novelrealm.client.model.PassageActivityResponse
import com.novelrealm.mobile.core.data.anchor.StoredAnchor
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.ui.comment.discussion.DiscussionUiState
import com.novelrealm.mobile.feature.reader.passage.text.NO_BLOCK
import kotlinx.serialization.Serializable

/**
 * Passages gone from the text of the chapter, by their [anchors] as stored, whose comments show apart with what they
 * kept of the text, [excerpt], when one of them names it.
 */
@Serializable
data class MovedPassage(val anchors: List<StoredAnchor>, val excerpt: String? = null)

data class PassageSocialUiState(
    /** Keyed by the index of the paragraph shown, where the anchors of the passages place their marks. */
    val activity: Map<Int, BlockActivityResponse> = emptyMap(),
    /** Comments whose passage left the chapter: they are reported at the end of the chapter. */
    val orphanedComments: Long = 0,
    /** The anchors of the commented passages gone from the text, whose thread the end of the chapter opens. */
    val orphans: List<StoredAnchor> = emptyList(),
    /**
     * The passages placed on each paragraph, as the server lists them: their comments make its thread, and the
     * reactions of the member on them are removed by their anchors.
     */
    val placed: Map<Int, List<PassageActivityResponse>> = emptyMap(),
    /** The paragraphs holding a passage edited since, or placed beside one of its neighbours only. */
    val changed: Set<Int> = emptySet(),
    /** The paragraph of the open thread, `NO_BLOCK` for the thread of the passage [moved] out of the text. */
    val threadBlock: Int? = null,
    val moved: MovedPassage? = null,
    /** The passage a link opened the thread for, whose comments the thread holds before the marks place it. */
    val landed: StoredAnchor? = null,
    val discussion: DiscussionUiState = DiscussionUiState(isLoading = false,
        input = PassageInput),
    val celebration: String? = null,
    val reactionError: UiText? = null,
) {
    val threadCommentCount: Long
        get() = if (moved != null) discussion.total else activity[threadBlock]?.commentCount ?: 0L

    val threadChanged: Boolean
        get() = moved == null && threadBlock in changed

    internal fun withPendingRemovals(): PassageSocialUiState {
        val block = threadBlock ?: return this
        val preview = discussion.withPendingRemovals()
        val change = preview.total - discussion.total

        return if (preview === discussion) this else withCount(block, change.toInt()).copy(discussion = preview)
    }

    internal fun withCount(block: Int, change: Int): PassageSocialUiState =
        if (block == NO_BLOCK) copy(orphanedComments = (orphanedComments + change).coerceAtLeast(0))
        else copy(activity = activity.withCommentCountChange(block, change))
}
