package com.novelrealm.mobile.feature.reader.passage.social

import com.novelrealm.mobile.core.data.anchor.AnchorTrio
import com.novelrealm.mobile.core.data.anchor.ChapterAnchors
import com.novelrealm.mobile.core.data.anchor.StoredAnchor
import com.novelrealm.mobile.core.data.passage.blockActivity
import com.novelrealm.mobile.core.data.passage.chapterActivity
import com.novelrealm.mobile.core.data.passage.emojiTally
import com.novelrealm.mobile.core.data.passage.passageActivity
import com.novelrealm.mobile.core.data.passage.passageReaction
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.ui.comment.discussion.DiscussionUiState
import com.novelrealm.mobile.feature.reader.passage.text.NO_BLOCK
import org.junit.Assert.assertEquals
import org.junit.Test

private const val FIRE = "🔥"
private const val TEARS = "😢"

/** The marks of a chapter placed by the anchors of their passages on the text the reader shows. */
class BlockActivityMapTest {

    private val written = chapter(ALPHA, BRAVO, CHARLIE, DELTA, ECHO)

    @Test
    fun aMarkIsDrawnOnTheParagraphItsPassageMovedTo() {
        val passage = passageActivity(2, written.anchorAt(2), commentCount = 3)
        val now = chapter("Foreword.", ALPHA, BRAVO, CHARLIE, DELTA, ECHO)

        val state = PassageSocialUiState().withActivity(chapterActivity(passages = listOf(passage)), now)

        assertEquals(mapOf(3 to blockActivity(3, commentCount = 3)), state.activity)
        assertEquals(mapOf(3 to listOf(passage)), state.placed)
        assertEquals(emptySet<Int>(), state.changed)
    }

    @Test
    fun passagesLandingOnOneParagraphAddUpTheirComments() {
        val edited = chapter(ALPHA, BRAVO, "Charlie, edited.", DELTA, ECHO)
        val former = passageActivity(2, written.anchorAt(2), commentCount = 2, listOf(emojiTally(FIRE, 1)))
        val current = passageActivity(2, edited.anchorAt(2), commentCount = 1,
            listOf(emojiTally(TEARS, 2), emojiTally(FIRE, 2)))

        val state = PassageSocialUiState().withActivity(chapterActivity(passages = listOf(former, current)), edited)

        val reactions = listOf(emojiTally(FIRE, 3), emojiTally(TEARS, 2))
        assertEquals(blockActivity(2, commentCount = 3, reactions = reactions), state.activity[2])
        assertEquals(setOf(2), state.changed)
        assertEquals(listOf(stored(2, edited.anchorAt(2)), stored(2, written.anchorAt(2))),
            state.threadAnchors(2, edited))
    }

    @Test
    fun theCommentsOfAPassageGoneFromTheTextAreCountedApartWithItsAnchor() {
        val gone = passageActivity(2, written.anchorAt(2), commentCount = 4, listOf(emojiTally(FIRE, 1)))
        val now = chapter(ALPHA, BRAVO, DELTA, ECHO)

        val state = PassageSocialUiState().withActivity(chapterActivity(passages = listOf(gone)), now)

        assertEquals(emptyMap<Int, Any>(), state.activity)
        assertEquals(4L, state.orphanedComments)
        assertEquals(listOf(stored(2, written.anchorAt(2))), state.orphans)
    }

    @Test
    fun withoutTheHashesOfTheTextTheMarksStayWhereTheServerPlacedThem() {
        val blocks = listOf(blockActivity(1, commentCount = 2))
        val activity = chapterActivity(blocks, orphanedComments = 1, listOf(passageActivity(2, written.anchorAt(2))))

        val state = PassageSocialUiState().withActivity(activity, anchors = null)

        assertEquals(mapOf(1 to blocks.single()), state.activity)
        assertEquals(1L, state.orphanedComments)
    }

    @Test
    fun theThreadOfAPassageGoneIsMadeOfItsOwnAnchors() {
        val gone = StoredAnchor(7, "a1", "b2", "c3")
        val state = PassageSocialUiState(threadBlock = NO_BLOCK, moved = MovedPassage(listOf(gone), "Charlie."),
            discussion = DiscussionUiState(draft = "Bonjour", input = passageField(NO_BLOCK, null, {}) {}.input))

        assertEquals(listOf(gone), state.threadAnchors(NO_BLOCK, written))
        assertEquals(false, state.discussion.canSend)
        assertEquals(true, state.discussion.copy(input = passageField(2, null, {}) {}.input).canSend)
    }

    @Test
    fun identicalLinesKeepApartTheThreadsOfTheIndexesTheyWereWrittenAt() {
        val run = chapter(DING, DING, DING, DING, DING, CHARLIE)
        val second = passageActivity(1, run.anchorAt(1), commentCount = 1)
        val fourth = passageActivity(3, run.anchorAt(3), commentCount = 1)

        val state = PassageSocialUiState().withActivity(chapterActivity(passages = listOf(second, fourth)), run)

        assertEquals(listOf(stored(1, run.anchorAt(1))), state.threadAnchors(1, run))
        assertEquals(listOf(stored(2, run.anchorAt(2))), state.threadAnchors(2, run))
        assertEquals(listOf(stored(3, run.anchorAt(3))), state.threadAnchors(3, run))
    }

    @Test
    fun theThreadALinkOpenedHoldsItsPassageBeforeTheMarksArrive() {
        val charlie = written.anchorAt(2)
        val landed = StoredAnchor(2, charlie.textHash, "former", charlie.nextHash, excerpt = "Charlie.")
        val edited = chapter(ALPHA, "Bravo, edited.", CHARLIE, DELTA, ECHO)
        val state = PassageSocialUiState(threadBlock = 2, landed = landed)

        assertEquals(listOf(stored(2, edited.anchorAt(2)), landed), state.threadAnchors(2, edited))
        assertEquals(listOf(stored(1, edited.anchorAt(1))), state.threadAnchors(1, edited))
    }

    @Test
    fun aReactionOfTheMemberOnAFormerTextIsRemovedByItsStoredAnchorAndAnotherIsAddedOnTheTextNow() {
        val edited = chapter(ALPHA, BRAVO, "Charlie, edited.", DELTA, ECHO)
        val former = passageActivity(2, written.anchorAt(2), reactions = listOf(emojiTally(FIRE, 2)))
            .copy(myReactions = listOf(FIRE))
        val state = PassageSocialUiState().withActivity(chapterActivity(passages = listOf(former)), edited)

        assertEquals(listOf(stored(2, written.anchorAt(2))), state.reactionAnchors(2, FIRE, edited))
        assertEquals(listOf(stored(2, edited.anchorAt(2))), state.reactionAnchors(2, TEARS, edited))
        assertEquals(emptyList<StoredAnchor>(), PassageSocialUiState().reactionAnchors(2, FIRE, anchors = null))
    }

    @Test
    fun theAnswerOfOnePassageKeepsTheCountsOfTheOthersOnItsParagraph() {
        val edited = chapter(ALPHA, BRAVO, "Charlie, edited.", DELTA, ECHO)
        val former = passageActivity(2, written.anchorAt(2), reactions = listOf(emojiTally(FIRE, 2)))
            .copy(myReactions = listOf(FIRE))
        val current = passageActivity(2, edited.anchorAt(2), reactions = listOf(emojiTally(TEARS, 1)))
        val state = PassageSocialUiState().withActivity(chapterActivity(passages = listOf(former, current)), edited)
        val removed = passageReaction(2, reactions = listOf(emojiTally(FIRE, 1)))
            .copy(textHash = former.textHash, prevHash = former.prevHash, nextHash = former.nextHash)

        val after = state.afterReactions(2, FIRE, listOf(ApiResult.Success(removed)))

        val reactions = listOf(emojiTally(FIRE, 1), emojiTally(TEARS, 1))
        assertEquals(blockActivity(2, reactions = reactions), after.activity[2])
        assertEquals(listOf(former.copy(reactions = removed.reactions, myReactions = emptyList()), current),
            after.placed[2])
    }

    private fun stored(index: Int, anchor: AnchorTrio) =
        StoredAnchor(index, anchor.textHash, anchor.previousHash, anchor.nextHash)

    private fun chapter(vararg paragraphs: String): ChapterAnchors = ChapterAnchors(paragraphs.joinToString("\n"))

    private companion object {
        const val ALPHA = "Alpha."
        const val BRAVO = "Bravo."
        const val CHARLIE = "Charlie."
        const val DELTA = "Delta."
        const val ECHO = "Echo."
        const val DING = "[Ding!]"
    }
}
