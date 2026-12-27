package com.novelrealm.mobile.feature.reader.passage.social

import com.novelrealm.mobile.core.data.account.MentionPlace
import com.novelrealm.mobile.core.data.anchor.AnchorTrio
import com.novelrealm.mobile.core.data.anchor.ChapterAnchors
import com.novelrealm.mobile.core.data.anchor.StoredAnchor
import com.novelrealm.mobile.feature.reader.passage.text.NO_BLOCK

/** A paragraph can carry comments anchored to an earlier version of its text. */
internal fun PassageSocialUiState.threadAnchors(block: Int, anchors: ChapterAnchors?): List<StoredAnchor> {
    moved?.takeIf { block == NO_BLOCK }?.let { return it.anchors }

    val current = anchors.anchorOf(block)?.let { StoredAnchor(block, it.textHash, it.previousHash, it.nextHash) }
    val linked = landed?.takeIf { block == threadBlock }

    return (listOfNotNull(current) + placed[block].orEmpty().map { it.stored } + listOfNotNull(linked))
        .distinctBy { it.blockIndex to it.trio }
}

internal fun PassageSocialUiState.threadReplacedIn(after: PassageSocialUiState, anchors: ChapterAnchors?): Int? {
    val block = threadBlock?.takeIf { it == after.threadBlock } ?: return null

    val before = threadAnchors(block, anchors).map { anchor -> anchor.blockIndex to anchor.trio }
    val now = after.threadAnchors(block, anchors).map { anchor -> anchor.blockIndex to anchor.trio }

    return block.takeIf { before != now }
}

/** When several anchors share a paragraph, ask for suggestions on the busiest one. */
internal fun PassageSocialUiState.mentionPlace(chapterId: Long, anchors: ChapterAnchors?, replyTo: Long?):
    MentionPlace? =
    threadBlock?.let { block ->
        val mostCommented = placed[block].orEmpty().filter { it.commentCount > 0 }.maxByOrNull { it.commentCount }
        val passage = mostCommented?.stored ?: threadAnchors(block, anchors).firstOrNull()

        MentionPlace.Passage(chapterId, passage?.blockIndex ?: block, replyTo, passage?.trio)
    }

internal fun ChapterAnchors?.anchorOf(block: Int): AnchorTrio? =
    this?.takeIf { block in it.hashes.indices }?.anchorAt(block)
