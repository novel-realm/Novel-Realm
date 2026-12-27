package com.novelrealm.mobile.feature.socialfeed.bubble

import androidx.lifecycle.Lifecycle
import com.novelrealm.client.model.GifResponse
import com.novelrealm.client.model.MentionResponse
import com.novelrealm.client.model.PostBookResponse
import com.novelrealm.client.model.PostGifResponse
import com.novelrealm.client.model.PostMediaResponse
import com.novelrealm.client.model.SocialPostKind
import com.novelrealm.client.model.UpdateSocialPostRequest
import com.novelrealm.mobile.core.data.communitypick.LinkAnswer
import com.novelrealm.mobile.core.data.composer.PostDraft
import com.novelrealm.mobile.core.data.publication.PostChange
import com.novelrealm.mobile.core.data.publication.after
import com.novelrealm.mobile.core.data.publication.gifPost
import com.novelrealm.mobile.core.data.publication.socialPost
import com.novelrealm.mobile.core.ui.attachment.drawer.SelectedChapter
import com.novelrealm.mobile.core.ui.bookcard.displayNumber
import com.novelrealm.mobile.core.ui.bookcard.heading
import com.novelrealm.mobile.feature.socialfeed.timeline.FeedUiState
import com.novelrealm.mobile.feature.socialfeed.timeline.applied
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

internal class BubbleViewModelEditTest : BubbleViewModelBaseTest() {
    private val book = PostBookResponse("Bram Stoker", 301, 3, null, "Arrival", coverImageUrl = null,
        novelId = 30, novelRef = null, title = "Dracula")
    private val note = socialPost(3, text = "Hello @Kaito").let {
        it.copy(author = it.author.copy(id = 7), mine = true, book = book, spoiler = true,
            content = it.content?.copy(mentions = listOf(MentionResponse("Kaito", "Renamed", 9))))
    }

    private val entry = BubbleNavigation.Edit(note)

    @Test
    fun editingAGifDoesNotAttachItsStillAsAnExtraPhoto() {
        val post = gifPost().copy(author = note.author, mine = true)
        val draft = model(BubbleNavigation.Edit(post)).uiState.value.draft

        assertEquals("dance.gif", draft.gif?.url)
        assertTrue(draft.images.isEmpty())
    }

    @Test
    fun editsResumeIndependentlyOfTheNewPostAndTheCrossDiscardsOnlyTheEdit() {
        val waiting = PostDraft(text = "Waiting", gif = GifResponse(2, "dance", "preview", "url", 3))
        drafts().save(waiting)

        val edit = model(entry)
        val before = edit.uiState.value.draft
        edit.onAction(BubbleAction.Write("Again @Kaito", before.mentions))
        edit.onAction(BubbleAction.ToggleSpoiler)
        edit.onAction(BubbleAction.PickChapter(null))
        edit.onAction(BubbleAction.Close)

        val restored = model(entry)
        val draft = restored.uiState.value.draft
        restored.onAction(BubbleAction.CancelEdit)

        assertEquals(mapOf(9L to "Kaito"), before.mentions)
        assertEquals(301L, before.book?.serverChapterId)
        assertEquals("Again @Kaito", draft.text)
        assertTrue(draft.book!!.wholeNovel)
        assertFalse(draft.spoiler)
        assertEquals(before.text, model(entry).uiState.value.draft.text)
        assertEquals(waiting, kept())
    }

    @Test
    fun cancellingAnUnchangedSecondPostKeepsTheFirstEditButANewerVersionTakesPrecedence() {
        val edit = model(entry)
        edit.onAction(BubbleAction.Write("Unfinished"))
        edit.onAction(BubbleAction.Close)

        val second = model(BubbleNavigation.Edit(note.copy(id = 5)))
        second.onAction(BubbleAction.CancelEdit)

        val updated = note.copy(updatedAt = "2030-01-01T00:00:00Z", content = note.content?.copy(text = "Changed"))
        val old = note.copy(updatedAt = "2026-01-01T00:00:00Z")

        assertEquals("Unfinished", model(entry).uiState.value.draft.text)
        assertEquals("Changed", model(BubbleNavigation.Edit(updated)).uiState.value.draft.text)
        assertEquals(updated, updated.after(PostChange.Edited(old)))
    }

    @Test
    fun offlineRollsBackTheVisiblePostAndOffersTheWordsForExplicitRetryWithoutQueuing() {
        val edit = model(entry)
        val other = socialPost(5, text = "Newer")
        var feed = FeedUiState(posts = listOf(other, note.copy(replyCount = 4, reactionCount = 8)))
        val changes = CoroutineScope(dispatcher.dispatcher).launch { posts.changes.collect { feed = feed.applied(it) } }

        offline = true
        gate = CompletableDeferred()
        edit.onAction(BubbleAction.Write("Revised"))
        edit.onAction(BubbleAction.Publish)
        edit.onAction(BubbleAction.Publish)

        val pending = feed.visible.last()
        val closing = edit.uiState.value
        gate?.complete(Unit)

        assertEquals(1, updates.size)
        assertEquals(Lifecycle.State.STARTED, closing.pageLifecycle(blocked = true))
        assertEquals(Lifecycle.State.RESUMED, closing.pageLifecycle(blocked = false))
        assertEquals(Lifecycle.State.CREATED, edit.uiState.value.pageLifecycle(blocked = true))
        assertEquals("Revised", pending.content?.text)
        assertTrue(pending.edited)
        assertEquals(other, feed.visible.first())
        assertNull(feed.sentId)
        assertEquals(note.content, feed.visible.last().content)
        assertFalse(feed.visible.last().edited)
        assertTrue(edit.uiState.value.active)
        assertNotNull(edit.uiState.value.message)
        assertEquals("Revised", edit.uiState.value.draft.text)
        assertTrue(outbox.posts.value.isEmpty())

        offline = false
        edit.onAction(BubbleAction.Publish)
        changes.cancel()

        assertEquals(2, updates.size)
        assertEquals("Revised", feed.visible.last().content?.text)
        assertEquals(4L to 8L, feed.visible.last().run { replyCount to reactionCount })
        assertFalse(edit.uiState.value.active || edit.uiState.value.published)
        assertEquals(note.content?.text, model(entry).uiState.value.draft.text)
    }

    @Test
    fun aNewChapterUsesTheLinkLaneAndThePatchReplacesTheMarkAndMentions() {
        val edit = model(entry)

        edit.onAction(BubbleAction.PickBook(novel))
        edit.onAction(BubbleAction.PickChapter(SelectedChapter(7, "End", 7.0)))
        edit.onAction(BubbleAction.Write("Hi @Nox", mapOf(10L to "Nox")))
        edit.onAction(BubbleAction.ToggleSpoiler)
        edit.onAction(BubbleAction.Publish)

        assertEquals(UpdateSocialPostRequest(text = "Hi @Nox", spoiler = false, novelId = 30, chapterId = 333,
            mentionedUserIds = listOf(10L)), updates.single())
        assertNull(kept())
        assertTrue(requests.isEmpty())
    }

    @Test
    fun thePostShowsTheChosenChapterWhileItsLinkIsPending() {
        for (number in listOf(3.5, null)) {
            val edit = model(entry)
            linkGate = CompletableDeferred()

            var visible = note
            val changes = CoroutineScope(dispatcher.dispatcher).launch {
                posts.changes.collect { visible = checkNotNull(visible.after(it)) }
            }

            edit.onAction(BubbleAction.PickChapter(SelectedChapter(7, "Interlude", number)))
            edit.onAction(BubbleAction.Publish)

            val preview = visible.book
            linkGate?.complete(Unit)
            changes.cancel()

            assertEquals(number, preview?.displayNumber?.toDouble())
            assertNotNull(preview?.heading(null)?.chapter)
        }
    }

    @Test
    fun aChapterThatCannotBeLinkedNeverSilentlyBecomesAWholeNovel() {
        val edit = model(entry)
        linked = LinkAnswer(null)
        linkGate = CompletableDeferred()

        var visible = note
        val changes = CoroutineScope(dispatcher.dispatcher).launch {
            posts.changes.collect { visible = checkNotNull(visible.after(it)) }
        }

        edit.onAction(BubbleAction.Write("New words"))
        edit.onAction(BubbleAction.PickChapter(SelectedChapter(7, "End", 7.0)))
        edit.onAction(BubbleAction.Publish)

        assertEquals("New words", visible.content?.text)
        assertTrue(visible.edited)
        linkGate?.complete(Unit)
        changes.cancel()

        assertEquals(note, visible)
        assertNotNull(edit.uiState.value.message)
        assertTrue(updates.isEmpty())

        edit.onAction(BubbleAction.RemoveBook)
        edit.onAction(BubbleAction.Publish)

        assertNull(updates.single().novelId)
        assertNull(updates.single().chapterId)
    }

    @Test
    fun aQuoteAndAReviewKeepTheirBookAndChapterEvenWhenTheCaptionIsCleared() {
        val quote = note.copy(kind = SocialPostKind.QUOTE, content = note.content?.copy(quoteId = 5, quotedText = "Hi"))
        val review = note.copy(kind = SocialPostKind.REVIEW, content = note.content?.copy(reviewId = 4, rating = 5))

        for (post in listOf(quote, review)) {
            val edit = model(BubbleNavigation.Edit(post))

            edit.onAction(BubbleAction.RemoveReview)
            edit.onAction(BubbleAction.RemoveCard)
            edit.onAction(BubbleAction.PickBook(novel))
            edit.onAction(BubbleAction.PickChapter(null))
            edit.onAction(BubbleAction.Write(""))

            assertFalse(edit.uiState.value.canAnchor)
            assertTrue(edit.uiState.value.canPublish)

            edit.onAction(BubbleAction.Publish)
        }

        assertEquals(List(2) { 30L to 301L }, updates.map { it.novelId to it.chapterId })
        assertEquals(listOf(null, null), updates.map { it.text })
    }

    @Test
    fun picturesAndGifAreFixedAndACaptionMayBeEmptyOnlyWithContent() {
        val gif = PostGifResponse(10, null, "preview", "url", 20)
        val photo = PostMediaResponse("Wave", 0, 10, "/image", 20)

        val photoPost = note.content?.copy(media = listOf(photo))

        for (content in listOf(note.content?.copy(gif = gif), photoPost, note.content)) {
            val edit = model(BubbleNavigation.Edit(note.copy(content = content)))
            val before = edit.uiState.value

            edit.onAction(BubbleAction.RemoveImage(0))
            edit.onAction(BubbleAction.PickGif(null))
            edit.onAction(BubbleAction.Write(""))

            val after = edit.uiState.value
            assertFalse(after.canAddCard || after.canAddGif || after.canAddImages)
            assertEquals(before.draft.gif, after.draft.gif)
            assertEquals(before.draft.images, after.draft.images)
            assertEquals(content != note.content, after.canPublish)
            assertEquals(BubbleStage.Writing, after.stage)
        }
    }

    @Test
    fun aPreviewRemovedPostOrModeratedPostCannotBeEditedAndALateEditDoesNotRestoreIt() {
        val edited = PostChange.Edited(note.copy(edited = true))

        for (post in listOf(note.copy(mine = false), note.copy(deleted = true), note.copy(takenDown = true))) {
            assertFalse(model(BubbleNavigation.Edit(post)).uiState.value.active)
            assertEquals(post, post.after(edited))
        }
    }

    @Test
    fun changingAccountsDoesNotOpenOrSubmitThePreviousMembersEdit() {
        val edit = model(entry)
        edit.onAction(BubbleAction.Write("Mine"))
        account = 8

        edit.onAction(BubbleAction.Publish)

        assertTrue(updates.isEmpty())
        assertFalse(model(entry).uiState.value.active)
        assertNull(kept())

        account = 7
        assertEquals("Mine", model(entry).uiState.value.draft.text)
    }
}
