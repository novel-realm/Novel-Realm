package com.novelrealm.mobile.feature.reader.passage.social

import com.novelrealm.client.model.BlockActivityResponse
import com.novelrealm.client.model.CommentReactionsResponse
import com.novelrealm.client.model.CommentVotesResponse
import com.novelrealm.client.model.PassageCommentResponse
import com.novelrealm.mobile.core.data.passage.blockActivity
import com.novelrealm.mobile.core.data.passage.emojiTally
import com.novelrealm.mobile.core.data.passage.passageComment
import com.novelrealm.mobile.core.data.passage.passageReaction
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.ui.comment.discussion.withReactions
import com.novelrealm.mobile.core.ui.comment.discussion.withVotes
import com.novelrealm.mobile.core.ui.comment.thread.toThreadComment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

private const val BLOCK = 4
private const val FIRE = "🔥"
private const val HEART = "❤️"
private const val SERVER_ERROR = 500

class PassageSocialUiStateUpdatesTest {

    @Test
    fun aReactionOnABlockWithoutActivityAddsTheBlock() {
        val reaction = passageReaction(BLOCK, listOf(FIRE), listOf(emojiTally(FIRE, 1)))

        val state = PassageSocialUiState().afterReactions(BLOCK, FIRE, listOf(ApiResult.Success(reaction)))

        val expected = blockActivity(BLOCK, reactions = listOf(emojiTally(FIRE, 1)), myReactions = listOf(FIRE))
        assertEquals(mapOf(BLOCK to expected), state.activity)
    }

    @Test
    fun removingTheLastReactionOfABlockWithoutCommentsDropsItsMark() {
        val fire = blockActivity(BLOCK, reactions = listOf(emojiTally(FIRE, 1)))
        val before = PassageSocialUiState(activity = mapOf(BLOCK to fire))

        val after = before.afterReactions(BLOCK, FIRE, listOf(ApiResult.Success(passageReaction(BLOCK))))

        assertEquals(emptyMap<Int, BlockActivityResponse>(), after.activity)
    }

    @Test
    fun aReactionKeepsTheCommentCountOfTheBlock() {
        val block = blockActivity(BLOCK, commentCount = 2, reactions = listOf(emojiTally(FIRE, 1)))
        val before = PassageSocialUiState(activity = mapOf(BLOCK to block))

        val after = before.afterReactions(BLOCK, FIRE, listOf(ApiResult.Success(passageReaction(BLOCK))))

        assertEquals(mapOf(BLOCK to blockActivity(BLOCK, commentCount = 2)), after.activity)
    }

    @Test
    fun aReactionIsAddedOnlyWhenTheEmojiWasNotTheReadersBefore() {
        val mine = PassageSocialUiState(activity = mapOf(BLOCK to blockActivity(BLOCK, myReactions = listOf(FIRE))))
        val answer = listOf(ApiResult.Success(passageReaction(BLOCK, myReactions = listOf(FIRE, HEART))))
        val none = listOf(ApiResult.Success(passageReaction(BLOCK)))

        assertEquals(HEART, mine.afterReactions(BLOCK, HEART, answer).celebration)
        assertNull(mine.afterReactions(BLOCK, FIRE, answer).celebration)
        assertNull(PassageSocialUiState().afterReactions(BLOCK, HEART, none).celebration)
    }

    @Test
    fun aFailedTouchShowsItsErrorAndKeepsTheMark() {
        val before = PassageSocialUiState(activity = mapOf(BLOCK to blockActivity(BLOCK, myReactions = listOf(FIRE))))

        val after = before.afterReactions(BLOCK, FIRE, listOf(ApiResult.Error(SERVER_ERROR, "Down")))

        assertEquals(before.activity, after.activity)
        assertNotNull(after.reactionError)
    }

    @Test
    fun theCommentCountNeverGoesBelowZeroAndAnEmptyBlockLeaves() {
        val before = mapOf(BLOCK to blockActivity(BLOCK, commentCount = 2))

        assertEquals(mapOf(BLOCK to blockActivity(BLOCK, commentCount = 3)), before.withCommentCountChange(BLOCK, 1))
        assertEquals(emptyMap<Int, BlockActivityResponse>(), before.withCommentCountChange(BLOCK, -5))
    }

    @Test
    fun reactionsReplaceThoseOfTheTargetedReplyOnly() {
        val thread = listOf(comment(1, replies = listOf(comment(2), comment(3))))
        val tallies = listOf(emojiTally(HEART, 4))

        val answer = CommentReactionsResponse(commentId = 3, reactions = tallies, myReactions = listOf(HEART))

        val updated = thread.map { it.toThreadComment() }.withReactions(answer)

        val expected = listOf(
            comment(1, replies = listOf(comment(2), comment(3).copy(reactions = tallies, myReactions = listOf(HEART)))),
        )

        assertEquals(expected.map { it.toThreadComment() }, updated)
    }

    @Test
    fun votesReplaceThoseOfTheTargetedRoot() {
        val thread = listOf(comment(1), comment(5, replies = listOf(comment(6))))

        val updated = thread.map { it.toThreadComment() }
            .withVotes(CommentVotesResponse(commentId = 5, likes = 3, dislikes = 1, myVote = 1))

        val expected = listOf(
            comment(1),
            comment(5, replies = listOf(comment(6))).copy(likes = 3, dislikes = 1, myVote = 1),
        )

        assertEquals(expected.map { it.toThreadComment() }, updated)
    }
}

internal fun comment(id: Long, replies: List<PassageCommentResponse> = emptyList()): PassageCommentResponse =
    passageComment(id, replies = replies)

internal fun commentBy(id: Long, userId: Long, pseudo: String, mine: Boolean = false): PassageCommentResponse =
    passageComment(id).copy(userId = userId, pseudo = pseudo, mine = mine)
