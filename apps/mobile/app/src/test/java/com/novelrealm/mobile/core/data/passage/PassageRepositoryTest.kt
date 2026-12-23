package com.novelrealm.mobile.core.data.passage

import com.novelrealm.client.api.PassageActivityApi
import com.novelrealm.client.api.PassageCommentApi
import com.novelrealm.client.model.CreatePassageCommentRequest
import com.novelrealm.client.model.ReactToPassageRequest
import com.novelrealm.mobile.core.data.anchor.AnchorTrio
import com.novelrealm.mobile.core.data.anchor.PASSAGE_HASH_MISMATCH
import com.novelrealm.mobile.core.data.anchor.StoredAnchor
import com.novelrealm.mobile.core.data.anchor.refusal
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.network.dataOrNull
import com.novelrealm.mobile.testing.ServerStub
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

private const val BASE_URL = "http://localhost/"
private const val CHAPTER_ID = 7L
private const val BLOCK_INDEX = 4
private const val FIRE = "🔥"
private const val COMMENT_JSON = """{"id":1,"userId":2,"pseudo":"Lia","avatarUrl":null,"body":"Quelle scène",
"spoiler":false,"mine":true,"createdAt":"2026-01-01T00:00:00Z","mentions":[],"gifUrl":null,
"gifPreviewUrl":null,"gifId":null,"gifWidth":null,"gifHeight":null,"reactions":[],"myReactions":[],"likes":0,"dislikes":0,"myVote":0,"replies":[]}"""
private const val UNPROCESSABLE = 422
private const val REACTION_JSON = """{"blockIndex":4,"reactions":[],"myReactions":[],"textHash":"a1","prevHash":null,
"nextHash":"c3"}"""
private const val ACTIVITY_JSON = """{"blocks":[{"blockIndex":4,"commentCount":2,"reactions":[{"emoji":"🔥","count":3}],
"myReactions":["🔥"]}],"orphanedComments":1,"passages":[]}"""

/** What the repository sends through the generated client, checked on the wire, and what it reads back. */
class PassageRepositoryTest {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    @Test
    fun aCommentAlwaysSendsItsSpoilerFlagAndLeavesOutAnAbsentParent() = runTest {
        val server = ServerStub(COMMENT_JSON)
        val request = CreatePassageCommentRequest(blockIndex = BLOCK_INDEX, body = "Quelle scène", spoiler = false)

        repository(server).comment(CHAPTER_ID, request, "draft")

        val sent = Json.parseToJsonElement(server.body()).jsonObject
        assertEquals("POST /api/chapters/7/passages/comments", server.line())
        assertEquals(JsonPrimitive(false), sent["spoiler"])
        assertFalse(sent.containsKey("parentId"))
    }

    @Test
    fun theActivityOfEveryBlockIsReadInOneCall() = runTest {
        val server = ServerStub(ACTIVITY_JSON)

        val activity = repository(server).activity(CHAPTER_ID).dataOrNull()

        assertEquals("GET /api/chapters/7/activity", server.line())

        val expected = blockActivity(BLOCK_INDEX, 2, listOf(emojiTally(FIRE, 3)), listOf(FIRE))
        assertEquals(expected, activity?.blocks?.single())
        assertEquals(1L, activity?.orphanedComments)
    }

    @Test
    fun aReactionSendsTheAnchorOfItsParagraph() = runTest {
        val server = ServerStub(REACTION_JSON)

        repository(server).react(CHAPTER_ID, BLOCK_INDEX, EmojiGesture(FIRE, true), AnchorTrio("a1", null, "c3"))

        val sent = Json.parseToJsonElement(server.body()).jsonObject
        assertEquals("PUT /api/chapters/7/passages/reactions", server.line())
        assertEquals(JsonPrimitive("a1"), sent["textHash"])
        assertEquals(JsonPrimitive("c3"), sent["nextHash"])
        assertEquals(JsonPrimitive(true), sent["active"])
        assertFalse(sent.containsKey("prevHash"))
    }

    @Test
    fun aThreadNamedByAnchorsGathersTheCommentsOfEachOldestFirstEachAtItsStoredIndex() = runTest {
        val comments = FakePassageCommentApi()
        val current = StoredAnchor(BLOCK_INDEX, "a1", "b2", "c3")
        val former = StoredAnchor(BLOCK_INDEX - 1, "f6", "b2", "c3")
        comments.onThread = {
            if (comments.threadAnchors.last() == current.trio) listOf(passageComment(5)) else listOf(passageComment(2))
        }

        val thread = PassageRepository(FakePassageActivityApi(), comments)
            .thread(CHAPTER_ID, BLOCK_INDEX, listOf(current, former)).dataOrNull()

        assertEquals(listOf(current.trio, former.trio), comments.threadAnchors)
        assertEquals(listOf(BLOCK_INDEX, BLOCK_INDEX - 1), comments.threadBlocks)
        assertEquals(listOf(2L, 5L), thread?.map { it.id })
    }

    @Test
    fun aReactionOnSeveralStoredPassagesSendsEachAtItsStoredIndex() = runTest {
        val activity = FakePassageActivityApi()
        val sent = mutableListOf<ReactToPassageRequest>()
        activity.onReact = { body ->
            sent += body
            passageReaction(body.blockIndex)
        }

        val targets = listOf(StoredAnchor(BLOCK_INDEX, "a1", "b2", "c3"), StoredAnchor(9, "f6", null, "c3"))

        val answers = PassageRepository(activity, FakePassageCommentApi())
            .react(CHAPTER_ID, BLOCK_INDEX, EmojiGesture(FIRE, true), targets)

        assertEquals(listOf(BLOCK_INDEX, 9), sent.map { it.blockIndex })
        assertEquals(listOf("a1", "f6"), sent.map { it.textHash })
        assertEquals(2, answers.size)
    }

    @Test
    fun aThreadWithoutAnchorIsAskedByTheIndexOfItsParagraph() = runTest {
        val comments = FakePassageCommentApi()

        PassageRepository(FakePassageActivityApi(), comments).thread(CHAPTER_ID, BLOCK_INDEX, emptyList())

        assertEquals(listOf(null), comments.threadAnchors)
    }

    @Test
    fun aHashTheServerRefusesIsLoggedAndAnsweredAsItsTypedError() = runTest {
        val logged = mutableListOf<String>()
        val comments = FakePassageCommentApi()
        comments.onComment = { throw refusal(UNPROCESSABLE, PASSAGE_HASH_MISMATCH) }

        val request = CreatePassageCommentRequest(blockIndex = BLOCK_INDEX, body = "Quelle scène", spoiler = false)

        val result = PassageRepository(FakePassageActivityApi(), comments, logged::add)
            .comment(CHAPTER_ID, request, "draft")

        assertEquals(PASSAGE_HASH_MISMATCH, (result as? ApiResult.Error)?.reason)
        assertEquals(listOf("Passage hash mismatch on chapter 7 block 4"), logged)
    }

    @Test
    fun anotherRefusalIsNotLoggedAsAHashMismatch() = runTest {
        val logged = mutableListOf<String>()
        val activity = FakePassageActivityApi()
        activity.onReact = { throw refusal(UNPROCESSABLE, "ANCHOR_INVALID") }

        PassageRepository(activity, FakePassageCommentApi(), logged::add)
            .react(CHAPTER_ID, BLOCK_INDEX, EmojiGesture(FIRE, true), null)

        assertEquals(emptyList<String>(), logged)
    }

    private fun repository(server: ServerStub): PassageRepository {
        val retrofit = Retrofit.Builder()
            .baseUrl(BASE_URL)
            .client(OkHttpClient.Builder().addInterceptor(server).build())
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
        return PassageRepository(
            retrofit.create(PassageActivityApi::class.java),
            retrofit.create(PassageCommentApi::class.java),
        )
    }
}
