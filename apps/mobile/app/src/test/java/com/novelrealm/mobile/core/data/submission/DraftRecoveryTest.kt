package com.novelrealm.mobile.core.data.submission

import com.novelrealm.mobile.core.data.composer.LocalDraftStore
import com.novelrealm.mobile.core.network.ApiResult
import java.io.File
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.serializer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

private const val SLOT = "new"

@Serializable
private data class TextDraft(val text: String) : UnsentDraft {
    override val isEmpty: Boolean get() = text.isBlank()
}

/** The same draft shown by two screens, the first of which still waits for the answer of the server. */
@OptIn(ExperimentalCoroutinesApi::class)
class DraftRecoveryTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val answers = listOf(ApiResult.Success(Unit), ApiResult.Error(null, "Gone", reason = "RESOURCE_GONE"))

    private fun TestScope.screen(drafts: LocalDraftStore, place: String = "chapter-7") =
        DraftRecovery(drafts.open(), backgroundScope, DraftFormat(place, TextDraft.serializer(), String.serializer()))

    private fun TestScope.drafts() = LocalDraftStore(backgroundScope, { folder.root }) { 1L }

    private fun TestScope.saved(drafts: LocalDraftStore): String? {
        var text: String? = null
        screen(drafts).resume(SLOT) { text = it.text }
        runCurrent()

        return text
    }

    @Test
    fun aLateAnswerLeavesWhatAnotherScreenDidSince() = runTest {
        for ((answer, since) in answers.flatMap { answer -> listOf("Sent, and more", "").map { answer to it } }) {
            val drafts = drafts()
            val pending = CompletableDeferred<ApiResult<Unit>>()
            launch { screen(drafts).send(SLOT, "Sent", TextDraft("Sent")) { pending.await() } }
            runCurrent()

            screen(drafts).keep(SLOT, TextDraft(since))
            pending.complete(answer)
            runCurrent()

            assertEquals(since.ifEmpty { null }, saved(drafts))
        }
    }

    @Test
    fun aFailedKeyWriteCannotLeaveARetryableCommentThatAlreadyReachedTheServer() = runTest {
        val first = screen(drafts())
        val draft = TextDraft("My reply")
        val accepted = mutableSetOf<String>()
        val lost: suspend (String) -> ApiResult<Unit> = { key ->
            accepted += key
            ApiResult.Error(null, "Lost answer")
        }

        first.keep(SLOT, draft)
        runCurrent()

        val original = folder.root.walk().single(File::isFile)
        val blocked = File(original.path + ".tmp")
        assertTrue(blocked.mkdir())
        assertNull(first.send(SLOT, draft.text, draft, lost))
        assertTrue(accepted.isEmpty())
        assertTrue(blocked.delete())

        val restarted = screen(drafts())
        restarted.resume(SLOT) { assertEquals(draft, it) }
        runCurrent()
        restarted.send(SLOT, draft.text, draft, lost)

        assertEquals(1, accepted.size)
    }

    @Test
    fun aDraftMovedAfterARestartSendsTheUnconfirmedRequestAgainUnderTheSameKey() = runTest {
        val drafts = drafts()
        val keys = mutableListOf<String>()
        val offline: suspend (String) -> ApiResult<Unit> = { key ->
            keys += key
            ApiResult.Error(null, "Offline")
        }

        screen(drafts).send(SLOT, "Sent", TextDraft("Sent"), offline)

        val after = screen(drafts)
        after.resume(SLOT) { after.keep("reply", it, movedFrom = SLOT) }
        runCurrent()
        after.send("reply", "Sent", TextDraft("Sent"), offline)

        assertEquals(listOf(keys.first(), keys.first()), keys)
        assertNull(saved(drafts))
    }

    @Test
    fun aScreenHearsOfTheDraftOfItsPlaceThatAnotherOneSent() = runTest {
        val drafts = drafts()
        val sender = screen(drafts)
        val heard = mutableSetOf<String>()

        for ((name, listener) in listOf("behind" to screen(drafts), "sender" to sender,
            "another chapter" to screen(drafts, place = "chapter-70"))) {
            backgroundScope.launch { listener.clearsElsewhere.collect { heard += name } }
        }

        runCurrent()
        sender.lastWritten.set(SLOT, null)
        sender.send(SLOT, "Sent", TextDraft("Sent")) { ApiResult.Success(Unit) }
        runCurrent()

        assertEquals(setOf("behind"), heard)
        assertNull(saved(drafts))
    }
}
